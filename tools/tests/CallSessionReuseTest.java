package org.saath.detector;

import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

/** Compiles the real CallSession against a fake, synchronous detector; no models or actual calls. */
public final class CallSessionReuseTest {
    private static final int RATE=Detector.RATE, STEP=4*RATE, WINDOW=8*RATE, TAIL=RATE;

    public static void main(String[] args) throws Exception {
        boolean baseline=args.length>0 && args[0].equals("baseline");
        checkThirtyMinutes(baseline);
        busyWindowIsNeverOverwritten(baseline);
        recorderCallbackFailureRecovers(baseline);
        System.out.println("PASS: standard CallSession coverage, backpressure, cleanup and recovery");
    }

    private static void checkThirtyMinutes(boolean baseline)throws Exception {
        Detector d=new Detector();
        AtomicInteger seen=new AtomicInteger();
        try(CallSession session=new CallSession(d,r->seen.incrementAndGet(),CallSessionReuseTest::unavailable)) {
            int samples=30*60*RATE;
            for(int start=0;start<samples;start+=STEP) {
                require(session.offer(chunk(start,STEP),STEP),"Unexpected loss in drained stream");
                workerIdle(session);
            }
            require(session.offer(chunk(samples,TAIL),TAIL),"Tail should be accepted");
            session.finishInput();
            int windows=(samples-WINDOW)/STEP+1;
            require(seen.get()==windows+1,"Unexpected result count");
            require(d.hashes.size()==windows+1,"Unexpected inference count");
            for(int i=0;i<windows;i++)
                require(d.hashes.get(i)==expectedHash(i*STEP,WINDOW),"PCM mismatch: "+i);
            require(d.hashes.get(windows)==expectedHash(samples-STEP,STEP+TAIL),"Tail PCM mismatch");
            int distinct=identityCount(d.buffers.subList(0,windows));
            require(distinct==(baseline?windows:1),"Unexpected full-window buffer allocations: "+distinct);
            require(d.buffers.get(windows).length==STEP+TAIL,"Tail was padded or truncated");
            for(float[] buffer:d.buffers)wiped(buffer);
            System.out.printf("%s: %d full windows use %d arrays; %d-byte exact tail; verified PCM hashes%n",
                baseline?"Baseline":"Patched",windows,distinct,(STEP+TAIL)*Float.BYTES);
        }
    }

    private static void busyWindowIsNeverOverwritten(boolean baseline)throws Exception {
        Detector d=new Detector();
        CountDownLatch entered=new CountDownLatch(1), release=new CountDownLatch(1);
        d.inspect=pcm->{
            if(d.buffers.size()==1) {
                entered.countDown();
                try { require(release.await(5,TimeUnit.SECONDS),"Test timed out"); }
                catch(InterruptedException e) {Thread.currentThread().interrupt();throw new AssertionError(e);}
            }
        };
        try(CallSession session=new CallSession(d,r->{},CallSessionReuseTest::unavailable)) {
            require(session.offer(chunk(0,STEP),STEP),"First packet lost");
            require(session.offer(chunk(STEP,STEP),STEP),"First window lost");
            try {
                require(entered.await(5,TimeUnit.SECONDS),"Worker did not enter fake detector");
                require(!session.offer(chunk(2*STEP,STEP),STEP),"Busy window not rejected");
            } finally {release.countDown();}
            workerIdle(session);
            require(d.hashes.get(0)==expectedHash(0,WINDOW),"Pending window was overwritten");
            require(session.offer(chunk(3*STEP,STEP),STEP),"Worker did not recover");
            workerIdle(session);
            require(d.hashes.equals(List.of(expectedHash(0,WINDOW),expectedHash(2*STEP,WINDOW))),
                "Rolling window changed under backpressure");
            require(identityCount(d.buffers)==(baseline?2:1),"Unexpected reuse after backpressure");
            d.buffers.forEach(CallSessionReuseTest::wiped);
        }
    }

    private static void recorderCallbackFailureRecovers(boolean baseline)throws Exception {
        Detector d=new Detector();
        AtomicInteger unavailable=new AtomicInteger(), callbacks=new AtomicInteger();
        try(CallSession session=new CallSession(d,r->{
            if(callbacks.incrementAndGet()==1)throw new IllegalStateException("test callback fails");
        },unavailable::incrementAndGet)) {
            session.offer(chunk(0,STEP),STEP);
            require(session.offer(chunk(STEP,STEP),STEP),"First window missing");
            workerIdle(session);
            require(unavailable.get()==1,"Callback error did not mark analysis unavailable");
            wiped(d.buffers.get(0));
            require(session.offer(chunk(2*STEP,STEP),STEP),"Failed callback retained busy state");
            workerIdle(session);
            require(callbacks.get()==2,"Callback did not recover");
            require(identityCount(d.buffers)==(baseline?2:1),"Unexpected reuse after failure");
            d.buffers.forEach(CallSessionReuseTest::wiped);
        }
    }

    private static short value(int i) { return (short)(i*31+11*(i%997)); }
    private static short[] chunk(int start,int count) {
        short[] packet=new short[count];
        for(int i=0;i<count;i++)packet[i]=value(start+i);
        return packet;
    }
    private static int expectedHash(int start,int count) {
        int hash=1;
        for(int i=0;i<count;i++)hash=31*hash+Float.floatToIntBits(value(start+i)/32768f);
        return hash;
    }
    private static void workerIdle(CallSession session)throws Exception {
        // A deterministic test barrier, not a product API or timing assertion.
        var field=CallSession.class.getDeclaredField("worker");
        field.setAccessible(true);
        ExecutorService worker=(ExecutorService)field.get(session);
        worker.submit(()->{}).get(5,TimeUnit.SECONDS);
    }
    private static int identityCount(List<float[]> inputs) {
        Set<float[]> identities=Collections.newSetFromMap(new IdentityHashMap<>());
        identities.addAll(inputs);
        return identities.size();
    }
    private static void wiped(float[] values) {
        for(float value:values)require(value==0,"Uncleared PCM");
    }
    private static void require(boolean condition,String message) {
        if(!condition)throw new AssertionError(message);
    }
    private static void unavailable() { throw new AssertionError("Unexpected unavailable"); }
}

// Host-only doubles covering the surfaces that CallSession itself calls. Only
// the test observes buffer identities; the actual detector consumes synchronously.
final class Detector {
    enum Quality { INSUFFICIENT_AUDIO, NO_TRANSCRIPT, LIMITED_EVIDENCE, ANALYZED }
    static final int RATE=16000, FRAME=64640;
    final boolean pipelineVoice=false;
    final List<float[]> buffers=new ArrayList<>();
    final List<Integer> hashes=new ArrayList<>();
    Consumer<float[]> inspect=ignored->{};
    static final class Result {
        final String transcript="";
        final Pressure.Finding finding=new Pressure.Finding(Pressure.Level.WARNING,EnumSet.of(Pressure.Cue.CREDENTIALS));
        final Quality quality=Quality.ANALYZED;
        final String modelVersion="",language="";
        final Set<String> languages=Collections.emptySet();
        final double risk=1;
        final boolean translationReview=false;
    }
    Result analyzeWindow(float[] samples,Object ignored,Float[] scores) {
        buffers.add(samples);
        inspect.accept(samples);
        hashes.add(Arrays.hashCode(samples));
        return new Result();
    }
    Result withHistory(Result result,String previous) { return result; }
    Result analyze(float[] samples) { throw new AssertionError("Research preview enabled"); }
    float scoreFrame(float[] samples,int offset) { throw new AssertionError("Voice pipeline enabled"); }
}
