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
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final float[] buffer = new float[WINDOW+STEP];
    private volatile boolean closed;
    private boolean occupied;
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
        this.detector=java.util.Objects.requireNonNull(detector);
        this.onResult=java.util.Objects.requireNonNull(onResult);
        this.onUnavailable=java.util.Objects.requireNonNull(onUnavailable);
    }
    /** Signed mono 16 kHz samples. Return false on backpressure so the host can mark a gap. */
    public synchronized boolean offer(short[] samples, int length) {
        if (closed) throw new IllegalStateException("Session ended");
        if (length<0 || length>samples.length || length>STEP) throw new IllegalArgumentException();
        for (int i=0;i<length;i++) buffer[size++]=samples[i]/32768f;
        fresh+=length;received+=length;
        if (size<WINDOW) return true;
        boolean accepted=submit(WINDOW);
        System.arraycopy(buffer,STEP,buffer,0,size-STEP);
        size-=STEP;
        fresh=size-STEP;
        return accepted;
    }
    private boolean submit(int count) {
        if (occupied) return false;
        occupied=true;
        float[] input=Arrays.copyOf(buffer,count);
        long end=received-size+count;
        String previous=recent(end);
        worker.execute(()->{
            try {
                Detector.Result result=detector.analyze(input);
                if (!closed){
                    result=detector.withHistory(result,previous);
                    synchronized(this){
                        if(!closed && !result.transcript.isEmpty())
                            history.addLast(new Turn(end-count,result.transcript));
                    }
                    if(!closed)onResult.accept(result);
                }
            } catch (Exception | LinkageError error) {
                if (!closed) onUnavailable.run();
            } finally {
                Arrays.fill(input,0);
                synchronized (this) { occupied=false; }
            }
        });
        return true;
    }
    /** Submit the remaining speech after the current callback. Retry if busy. */
    public synchronized boolean flush() {
        if (closed) throw new IllegalStateException("Session ended");
        if (occupied) return false;
        if (fresh>0 && size>=2*Detector.RATE) submit(size);
        Arrays.fill(buffer,0);
        fresh=size=0;
        return true;
    }
    /** Discard unprocessed audio. A callback already in progress may complete. */
    @Override public synchronized void close() {
        closed=true;history.clear();
        Arrays.fill(buffer,0);
        worker.shutdown();
    }
}
