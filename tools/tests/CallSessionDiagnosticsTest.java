package org.saath.detector;

import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

/** Exercises the real CallSession via the host fake detector used by CallSessionReuseTest. */
public final class CallSessionDiagnosticsTest {
    private static final int STEP=4*Detector.RATE;

    public static void main(String[] args)throws Exception {
        coverageIncludesCurrentCallback();
        countsOneQueuedTwoDroppedAndOneTail();
        distinguishesDetectorAndHostCallbackFailures();
        System.out.println("PASS: per-session CallSession diagnostics");
    }

    private static void coverageIncludesCurrentCallback()throws Exception {
        CallSession[] active=new CallSession[1];
        double[] observed=new double[2];
        AtomicInteger count=new AtomicInteger();
        try(CallSession session=new CallSession(new Detector(), r->{
            observed[count.getAndIncrement()]=active[0].coverage(false).checkedSeconds;
        },()->{throw new AssertionError("Unexpected unavailable");})) {
            active[0]=session;
            for(int i=0;i<3;i++){
                session.offer(new short[STEP],STEP);
                session.awaitIdle();
            }
            require(count.get()==2 && observed[0]==8 && observed[1]==12,
                "Coverage must include current analysis without counting overlap twice");
        }
    }

    private static void countsOneQueuedTwoDroppedAndOneTail()throws Exception {
        Detector detector=new Detector();
        AtomicInteger callbacks=new AtomicInteger();
        try(CallSession session=new CallSession(detector,r->callbacks.incrementAndGet(),
                ()->{throw new AssertionError("Unexpected unavailable");})) {
            CountDownLatch occupied=new CountDownLatch(1), release=new CountDownLatch(1);
            worker(session).submit(()->{
                occupied.countDown();
                hold(release);
            });
            try {
                require(occupied.await(5,TimeUnit.SECONDS),"Worker gate not ready");
                require(session.offer(new short[STEP],STEP),"First input rejected");
                require(session.offer(new short[STEP],STEP),"Initial window rejected");
                require(!session.offer(new short[STEP],STEP),"Expected first backpressure gap");
                require(!session.offer(new short[STEP],STEP),"Expected second backpressure gap");
                require(!session.flush(),"Busy flush should be retryable");
                CallSession.Diagnostics busy=session.diagnostics();
                require(busy.submittedFullWindows==1 && busy.droppedFullWindows==2,
                    "Incorrect submitted/drop counts");
                require(busy.completedAnalyses==0 && busy.analysisFailures==0,
                    "Unstarted input should not count as analyzed");
                require(busy.submittedTailWindows==0,"Busy flush was counted");
            }finally{release.countDown();}
            idle(session);
            require(session.offer(new short[Detector.RATE],Detector.RATE),"Tail rejected");
            session.finishInput();
            CallSession.Diagnostics result=session.diagnostics();
            require(callbacks.get()==2 && result.completedAnalyses==2,"Incorrect synthesis/analysis count");
            require(result.submittedTailWindows==1 && result.droppedFullWindows==2,
                "Tail and drop counts should be separate");
            require(result.maxQueueNanos>0 && result.maxAnalysisNanos>0,
                "Timing missing after analysis");
            System.out.printf("Forced backlog: %d full submitted, %d dropped, %d tail, %d complete; max host queue %.3f ms, analysis %.3f ms%n",
                result.submittedFullWindows,result.droppedFullWindows,result.submittedTailWindows,
                result.completedAnalyses,result.maxQueueNanos/1_000_000.0,result.maxAnalysisNanos/1_000_000.0);
        }
    }

    private static void distinguishesDetectorAndHostCallbackFailures()throws Exception {
        Detector detector=new Detector();
        AtomicInteger failed=new AtomicInteger();
        detector.inspect=pcm->{if(failed.getAndIncrement()==0)throw new IllegalStateException("detector failure");};
        AtomicInteger unavailable=new AtomicInteger();
        try(CallSession session=new CallSession(detector,r->{throw new IllegalStateException("callback failure");},
                unavailable::incrementAndGet)) {
            session.offer(new short[STEP],STEP);
            require(session.offer(new short[STEP],STEP),"Expected first window");
            idle(session);
            require(session.offer(new short[STEP],STEP),"Expected second window");
            idle(session);
            CallSession.Diagnostics result=session.diagnostics();
            require(result.submittedFullWindows==2 && result.completedAnalyses==1 && result.analysisFailures==1,
                "Host delivery error should not become a detector failure");
            require(unavailable.get()==2,"Existing unavailable callback behavior changed");
        }
    }

    private static ExecutorService worker(CallSession session)throws Exception {
        var field=CallSession.class.getDeclaredField("worker");
        field.setAccessible(true);
        return (ExecutorService)field.get(session);
    }

    private static void idle(CallSession session)throws Exception {
        worker(session).submit(()->{}).get(5,TimeUnit.SECONDS);
    }

    private static void hold(CountDownLatch gate) {
        try{
            require(gate.await(5,TimeUnit.SECONDS),"Gate timed out");
        }catch(InterruptedException e){Thread.currentThread().interrupt();throw new AssertionError(e);}
    }

    private static void require(boolean ok,String message) {
        if(!ok)throw new AssertionError(message);
    }
}
