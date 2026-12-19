package org.saath.detector;

import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;

/**
 * For a host with legitimate access to its own audio. One session per call.
 * Caller retains the detector and closes it after close() returns.
 * Results arrive on a worker, never on the host audio thread.
 */
public final class CallSession implements AutoCloseable {
    private static final int WINDOW = 8*Detector.RATE, STEP = WINDOW/2;
    private final Detector detector;
    private final Consumer<Detector.Result> onResult;
    private final Runnable onUnavailable;
    private final Consumer<Detector.Result> earlyWarning;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final float[] buffer = new float[WINDOW+STEP];
    private volatile boolean closed;
    private int pending;
    private long submittedFullWindows,submittedTailWindows,droppedFullWindows;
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
        final long start,wall;
        final String text;
        Turn(long s,String t){start=s;text=t;wall=System.nanoTime();}
    }
    private synchronized String recent(long end){
        long now=System.nanoTime();
        while(!history.isEmpty() && (end-history.peek().start>60L*Detector.RATE ||
                now-history.peek().wall>=60_000_000_000L))history.removeFirst();
        StringBuilder b=new StringBuilder();
        for(Turn x:history)b.append(x.text).append(' ');
        return b.substring(Math.max(0,b.length()-3600));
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
        public final long submittedFullWindows,submittedTailWindows,droppedFullWindows;
        public final long completedAnalyses,analysisFailures,maxQueueNanos,maxAnalysisNanos;

        private Diagnostics(CallSession session) {
            submittedFullWindows=session.submittedFullWindows;
            submittedTailWindows=session.submittedTailWindows;
            droppedFullWindows=session.droppedFullWindows;
            completedAnalyses=session.completedAnalyses;
            analysisFailures=session.analysisFailures;
            maxQueueNanos=session.maxQueueNanos;
            maxAnalysisNanos=session.maxAnalysisNanos;
        }
    }
    /**
     * Snapshot of regular inference windows; research previews and acoustic prework are not counted.
     * Queue time starts after copying PCM. Analysis time includes history, but not host callbacks.
     * A refused flush is retryable and is not a drop. Work skipped on close is not completed or failed.
     */
    public synchronized Diagnostics diagnostics() { return new Diagnostics(this); }

    /** Signed mono 16 kHz samples. Return false on backpressure so the host can mark a gap. */
    public synchronized boolean offer(short[] samples, int length) {
        if (closed) throw new IllegalStateException("Session ended");
        if (length<0 || length>samples.length || length>STEP) throw new IllegalArgumentException();
        for (int i=0;i<length;i++) buffer[size++]=samples[i]/32768f;
        fresh+=length;received+=length;
        if(earlyWarning!=null && received-length<STEP && received>=STEP && size>=STEP){
            float[] prefix=Arrays.copyOf(buffer,STEP);
            worker.execute(()->{
                try{
                    if(closed)return;
                    Detector.Result r=detector.analyze(prefix);
                    if(!closed && r.finding.level==Pressure.Level.WARNING)earlyWarning.accept(r);
                }catch(Exception ignored){ /* The regular eight-second path still runs. */ }
                finally{Arrays.fill(prefix,0);}
            });
        }
        // Start each complete 4.04 s acoustic frame while the rest of the speech arrives.
        // Same FIFO worker as ASR, so prepared scores are visible before the full window.
        if(detector.pipelineVoice && pending<2){
            while(scheduled<scores.length && size>=Detector.FRAME+scheduled*(Detector.FRAME/2)){
                int index=scheduled++, start=index*(Detector.FRAME/2);
                float[] frame=Arrays.copyOfRange(buffer,start,start+Detector.FRAME);
                Float[] target=scores;
                worker.execute(()->{
                    try{if(!closed)target[index]=detector.scoreFrame(frame,0);}
                    catch(Exception ignored){ /* retry in the full-window path */ }
                    finally{Arrays.fill(frame,0);}
                });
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
        long end=received-size+count;
        long queuedAt=System.nanoTime();
        worker.execute(()->{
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
                        if(!closed && !result.transcript.isEmpty())
                            history.addLast(new Turn(end-count,result.transcript));
                    }
                    if(!closed)onResult.accept(result);
                }
            } catch (Exception | LinkageError error) {
                if(started && !analyzed){
                    analysisNanos=System.nanoTime()-workerStarted;
                    failed=true;
                }
                if (!closed) onUnavailable.run();
            } finally {
                Arrays.fill(input,0);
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
        });
        return true;
    }
    /** Submit the remaining speech after the current callback. Retry if busy. */
    public synchronized boolean flush() {
        if (closed) throw new IllegalStateException("Session ended");
        if (pending!=0) return false;
        if (fresh>0 && size>=2*Detector.RATE) submit(size);
        Arrays.fill(buffer,0);
        fresh=size=0;
        scores=new Float[2];scheduled=0;
        return true;
    }
    /** Only call from the capture worker after the final offer, never from a callback. */
    public synchronized void finishInput() throws InterruptedException {
        while (pending!=0) wait();
        flush();
        while (pending!=0) wait();
    }
    /** Discard unprocessed audio. A callback already in progress may complete. */
    @Override public synchronized void close() {
        closed=true;history.clear();
        idleWindow=null;
        Arrays.fill(buffer,0);
        worker.shutdown();
    }
}
