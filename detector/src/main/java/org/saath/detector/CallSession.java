package org.saath.detector;

import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;

/**
 * For a host with legitimate access to its own audio. One session per call.
 * Caller retains the detector and closes it after close() returns.
 * Results arrive on a worker, never on the host audio thread.
 *
 * <p>Windows are eight seconds with a four-second step. At most one window is
 * queued (two when the experimental voice pipeline is enabled); a refused
 * window is counted as dropped and its interval is reported as unchecked.
 * Overlapping transcripts are merged before they enter the bounded 60-second
 * history, so the same words and evidence are not counted twice. The final
 * partial window is analysed even when it is shorter than two seconds; the
 * detector itself decides whether that window contains enough speech.</p>
 *
 * <p>The session retains no audio after close() and clears transcript history,
 * queued input arrays and the reusable window. Coverage snapshots contain only
 * durations, counts and unchecked intervals.</p>
 */
public final class CallSession implements AutoCloseable {
    private static final int WINDOW = 8*Detector.RATE, STEP = WINDOW/2;
    private static final long HISTORY_NANOS = 60_000_000_000L;
    private static final int HISTORY_SECONDS = 60;
    private static final int HISTORY_CHARS = 3600;
    private static final int HISTORY_TURNS = 16;
    private static final ThreadFactory THREADS = runnable -> {
        Thread thread = new Thread(runnable, "saath-call-session");
        thread.setDaemon(true);
        return thread;
    };

    private final Detector detector;
    private final Consumer<Detector.Result> onResult;
    private final Runnable onUnavailable;
    private final Consumer<Detector.Result> earlyWarning;
    private final ExecutorService worker = Executors.newSingleThreadExecutor(THREADS);
    private final float[] buffer = new float[WINDOW+STEP];
    private final Object callbackLock = new Object();
    private final Set<float[]> liveBuffers =
        Collections.newSetFromMap(new IdentityHashMap<float[],Boolean>());
    private final List<long[]> checkedIntervals = new ArrayList<>();
    private volatile boolean closed;
    private int pending;
    private long submittedFullWindows,submittedTailWindows,droppedFullWindows,droppedTailWindows;
    private long completedAnalyses,analysisFailures,maxQueueNanos,maxAnalysisNanos;
    // Only the standard path has a single in-flight window. Retain at most one wiped array.
    private float[] idleWindow;
    private Float[] scores=new Float[2];
    private int scheduled;
    private int size;
    private int fresh;
    private long received;
    private final Deque<Turn> history=new ArrayDeque<>();
    private static final class Turn {
        final long start;
        final long wall=System.nanoTime();
        final String text;
        Turn(long s,String t){start=s;text=t;}
    }
    private synchronized String recent(long end){
        long now=System.nanoTime();
        while(!history.isEmpty() && (end-history.peek().start>HISTORY_SECONDS*Detector.RATE ||
                now-history.peek().wall>=HISTORY_NANOS))history.removeFirst();
        while(history.size()>HISTORY_TURNS)history.removeFirst();
        String merged="";
        for(Turn x:history)merged=TranscriptDedup.merge(merged,x.text);
        return merged.length()<=HISTORY_CHARS?merged:
            merged.substring(merged.length()-HISTORY_CHARS);
    }
    public CallSession(Detector detector, Consumer<Detector.Result> onResult, Runnable onUnavailable) {
        this(detector,onResult,onUnavailable,null);
    }
    /** Optional research preview. No partial transcript enters conversation history. */
    public CallSession(Detector detector, Consumer<Detector.Result> onResult, Runnable onUnavailable,
                       Consumer<Detector.Result> earlyWarning) {
        this.earlyWarning=earlyWarning;
        this.detector=java.util.Objects.requireNonNull(detector);
        this.onResult=java.util.Objects.requireNonNull(onResult);
        this.onUnavailable=java.util.Objects.requireNonNull(onUnavailable);
    }
    /** Aggregate timing and counts for this session only. Contains no audio or transcript data. */
    public static final class Diagnostics {
        public final long submittedFullWindows,submittedTailWindows,droppedFullWindows,droppedTailWindows;
        public final long completedAnalyses,analysisFailures,maxQueueNanos,maxAnalysisNanos;

        private Diagnostics(CallSession session) {
            submittedFullWindows=session.submittedFullWindows;
            submittedTailWindows=session.submittedTailWindows;
            droppedFullWindows=session.droppedFullWindows;
            droppedTailWindows=session.droppedTailWindows;
            completedAnalyses=session.completedAnalyses;
            analysisFailures=session.analysisFailures;
            maxQueueNanos=session.maxQueueNanos;
            maxAnalysisNanos=session.maxAnalysisNanos;
        }

        public long droppedWindows() { return droppedFullWindows + droppedTailWindows; }
    }
    /**
     * Snapshot of regular inference windows; research previews and acoustic prework are not counted.
     * Queue time starts after copying PCM. Analysis time includes history, but not host callbacks.
     * A refused flush is retryable and is not a drop. Work skipped on close is not completed or failed.
     */
    public synchronized Diagnostics diagnostics() { return new Diagnostics(this); }

    /**
     * Coverage for presentation. Call after {@link #finishInput()} for a completed
     * clip, or before {@link #close()} after cancellation. The interval list is
     * the complement of completed analysis windows inside the received audio.
     */
    public synchronized Verdict.Coverage coverage(boolean cancelled) {
        double total = received/(double)Detector.RATE;
        List<long[]> merged = merge(checkedIntervals, received);
        long checkedSamples = 0;
        for (long[] interval : merged) checkedSamples += interval[1]-interval[0];
        double checked = Math.min(total, checkedSamples/(double)Detector.RATE);
        List<Verdict.Interval> unchecked = new ArrayList<>();
        long cursor = 0;
        for (long[] interval : merged) {
            if (interval[0] > cursor)
                unchecked.add(new Verdict.Interval(cursor/(double)Detector.RATE,
                    interval[0]/(double)Detector.RATE));
            cursor = Math.max(cursor, interval[1]);
        }
        if (cursor < received)
            unchecked.add(new Verdict.Interval(cursor/(double)Detector.RATE,
                received/(double)Detector.RATE));
        boolean partial = checked < total-0.05;
        return new Verdict.Coverage(total, checked, partial, false, cancelled,
            (int)Math.min(Integer.MAX_VALUE, droppedFullWindows + droppedTailWindows), unchecked);
    }

    /** Signed mono 16 kHz samples. Return false on backpressure so the host can mark a gap. */
    public synchronized boolean offer(short[] samples, int length) {
        if (closed) throw new IllegalStateException("Session ended");
        if (length<0 || length>samples.length || length>STEP) throw new IllegalArgumentException();
        for (int i=0;i<length;i++) buffer[size++]=samples[i]/32768f;
        fresh+=length;received+=length;
        if(earlyWarning!=null && received-length<STEP && received>=STEP && size>=STEP){
            float[] prefix=Arrays.copyOf(buffer,STEP);
            track(prefix);
            try {
                worker.execute(()->{
                    try{
                        if(closed)return;
                        Detector.Result r=detector.analyze(prefix);
                        if(!closed && r.finding.level==Pressure.Level.WARNING)emitEarly(r);
                    }catch(Exception ignored){ /* The regular eight-second path still runs. */ }
                    finally{Arrays.fill(prefix,0);untrack(prefix);}
                });
            } catch (RejectedExecutionException stopped) {
                Arrays.fill(prefix,0);
                untrack(prefix);
            }
        }
        // Start each complete 4.04 s acoustic frame while the rest of the speech arrives.
        // Same FIFO worker as ASR, so prepared scores are visible before the full window.
        if(detector.pipelineVoice && pending<2){
            while(scheduled<scores.length && size>=Detector.FRAME+scheduled*(Detector.FRAME/2)){
                int index=scheduled++, start=index*(Detector.FRAME/2);
                float[] frame=Arrays.copyOfRange(buffer,start,start+Detector.FRAME);
                track(frame);
                Float[] target=scores;
                try {
                    worker.execute(()->{
                        try{if(!closed)target[index]=detector.scoreFrame(frame,0);}
                        catch(Exception ignored){ /* retry in the full-window path */ }
                        finally{Arrays.fill(frame,0);untrack(frame);}
                    });
                } catch (RejectedExecutionException stopped) {
                    Arrays.fill(frame,0);
                    untrack(frame);
                }
            }
        }
        if (size<WINDOW) return true;
        boolean accepted=submit(WINDOW);
        if(!accepted)droppedFullWindows++;
        scores=new Float[2];scheduled=0;
        System.arraycopy(buffer,STEP,buffer,0,size-STEP);
        size-=STEP;
        fresh=size-STEP;
        return accepted;
    }
    private boolean submit(int count) {
        if (pending >= (detector.pipelineVoice?2:1)) return false;
        pending++;
        if(count==WINDOW)submittedFullWindows++; else submittedTailWindows++;
        Float[] prepared=scores;
        final boolean recyclable=count==WINDOW && earlyWarning==null && !detector.pipelineVoice;
        final float[] input;
        if(recyclable) {
            input=idleWindow==null ? new float[WINDOW] : idleWindow;
            idleWindow=null;
            System.arraycopy(buffer,0,input,0,count);
        } else input=Arrays.copyOf(buffer,count);
        track(input);
        long end=received-size+count;
        long start=end-count;
        long queuedAt=System.nanoTime();
        Runnable task=()->{
            long workerStarted=System.nanoTime();
            long analysisNanos=0;
            boolean started=false,analyzed=false,failed=false;
            try {
                if(closed)return;
                started=true;
                String previous=recent(end);
                Detector.Result result=detector.analyzeWindow(input,null,prepared);
                if (!closed){
                    result=detector.withHistory(result,previous);
                    analysisNanos=System.nanoTime()-workerStarted;
                    analyzed=true;
                    synchronized(this){
                        // Presentation reads coverage from the result callback.
                        if(!closed)checkedIntervals.add(new long[]{start,end});
                        if(!closed && !result.transcript.isEmpty())
                            history.addLast(new Turn(start,result.transcript));
                    }
                    if(!closed)emitResult(result);
                }
            } catch (Exception | LinkageError error) {
                if(started && !analyzed){
                    analysisNanos=System.nanoTime()-workerStarted;
                    failed=true;
                }
                if (!closed) emitUnavailable();
            } finally {
                Arrays.fill(input,0);
                untrack(input);
                synchronized (this) {
                    if(started)maxQueueNanos=Math.max(maxQueueNanos,workerStarted-queuedAt);
                    if(analyzed)completedAnalyses++;
                    if(failed)analysisFailures++;
                    if(analyzed || failed)maxAnalysisNanos=Math.max(maxAnalysisNanos,analysisNanos);
                    if(recyclable && !closed) idleWindow=input;
                    pending--;
                    notifyAll();
                }
            }
        };
        try {
            worker.execute(task);
            return true;
        } catch (RejectedExecutionException stopped) {
            Arrays.fill(input,0);
            untrack(input);
            pending--;
            notifyAll();
            return false;
        }
    }
    /** Submit the remaining speech after the current callback. Retry if busy. */
    public synchronized boolean flush() {
        if (closed) throw new IllegalStateException("Session ended");
        if (pending!=0) return false;
        if (fresh>0 && size>0) {
            if (!submit(size)) {
                droppedTailWindows++;
                return false;
            }
        }
        Arrays.fill(buffer,0);
        fresh=size=0;
        scores=new Float[2];scheduled=0;
        return true;
    }
    /** Wait for the current analysis queue to drain. Useful for offline clip feeding. */
    public synchronized void awaitIdle() throws InterruptedException {
        while (!closed && pending!=0) wait();
    }
    /** Only call from the capture worker after the final offer, never from a callback. */
    public synchronized void finishInput() throws InterruptedException {
        while (!closed) {
            while (!closed && pending!=0) wait();
            if (closed) return;
            if (flush()) break;
        }
        while (!closed && pending!=0) wait();
    }
    /** Discard unprocessed audio. A callback already in progress may complete. */
    @Override public void close() {
        List<float[]> wipe;
        synchronized (this) {
            if (closed) return;
            closed=true;
            history.clear();
            if (idleWindow != null) {
                Arrays.fill(idleWindow,0);
                idleWindow=null;
            }
            Arrays.fill(buffer,0);
            scores=new Float[2];
            scheduled=size=fresh=0;
            wipe=new ArrayList<>(liveBuffers);
            liveBuffers.clear();
            notifyAll();
        }
        for (float[] values : wipe) Arrays.fill(values,0);
        worker.shutdownNow();
        if (!isWorkerThread()) {
            // Wait for any callback that already started. The closed flag prevents a
            // new one, so no session result is delivered after close() returns.
            synchronized (callbackLock) { /* barrier only */ }
            try { worker.awaitTermination(2,TimeUnit.SECONDS); }
            catch (InterruptedException interrupted) { Thread.currentThread().interrupt(); }
        }
    }

    private void emitResult(Detector.Result result) {
        synchronized (callbackLock) {
            if (!closed) onResult.accept(result);
        }
    }

    private void emitEarly(Detector.Result result) {
        synchronized (callbackLock) {
            if (!closed) earlyWarning.accept(result);
        }
    }

    private void emitUnavailable() {
        synchronized (callbackLock) {
            if (closed) return;
            try { onUnavailable.run(); }
            catch (RuntimeException ignored) { /* Host callback failure must not stop cleanup. */ }
        }
    }

    private boolean isWorkerThread() {
        return "saath-call-session".equals(Thread.currentThread().getName());
    }

    private synchronized void track(float[] values) {
        if (values != null) liveBuffers.add(values);
    }

    private synchronized void untrack(float[] values) {
        if (values != null) liveBuffers.remove(values);
    }

    private static List<long[]> merge(List<long[]> source,long total) {
        List<long[]> sorted=new ArrayList<>();
        for(long[] interval:source)
            if(interval[1]>interval[0] && interval[0]<total)
                sorted.add(new long[]{Math.max(0,interval[0]),Math.min(total,interval[1])});
        sorted.sort(Comparator.comparingLong(interval->interval[0]));
        List<long[]> merged=new ArrayList<>();
        for(long[] interval:sorted){
            if(merged.isEmpty() || interval[0]>merged.get(merged.size()-1)[1])
                merged.add(new long[]{interval[0],interval[1]});
            else
                merged.get(merged.size()-1)[1]=Math.max(merged.get(merged.size()-1)[1],interval[1]);
        }
        return merged;
    }
}
