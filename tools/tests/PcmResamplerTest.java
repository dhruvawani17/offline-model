package org.saath.app;

import java.io.InterruptedIOException;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicInteger;

public final class PcmResamplerTest {
    public static void main(String[] args) throws Exception {
        checkClipBoundaries();
        sameRateRespectsLimitAndDoesNotMutateInput();
        sameRateChecksCancellationAfterCopy();
        highRateResamplePreservesConstantAndLimitsOutput();
        resamplePreservesPreviouslyUsedFilter();
        resampleChecksCancellationMidLoop();
        interruptedThreadPreservesSignal();
        System.out.println("PASS: PCM lifecycle, parity and file coverage boundaries");
    }

    private static void checkClipBoundaries() {
        if (!ClipCoverage.compute(30,120,120,120*16000+1,16000).truncated)
            throw new AssertionError("Short header concealed discarded audio");
        if (!ClipCoverage.compute(-1,120,120,120*96000+1,96000).truncated)
            throw new AssertionError("Last codec buffer concealed discarded audio");
        if (ClipCoverage.compute(-1,120,120,120*16000,16000).truncated)
            throw new AssertionError("Exact cap with no extra audio");
        if (ClipCoverage.compute(30,30,120,30*16000,16000).truncated)
            throw new AssertionError("Complete 30 second file");
        ClipCoverage.Result longClip=ClipCoverage.compute(121,120,120,120*16000+1,16000);
        if (!longClip.truncated || longClip.totalSeconds!=121 || longClip.checkedSeconds!=120)
            throw new AssertionError("Incorrect 121 second coverage");
    }

    private static void sameRateRespectsLimitAndDoesNotMutateInput() throws Exception {
        float[] input={-1f,0f,.5f,1f};
        float[] output=PcmResampler.toSpeechRate(input,4,16000,16000,3,()->false);
        if(!Arrays.equals(output,new float[]{-1f,0f,.5f})||input[3]!=1f)
            throw new AssertionError("Equal-rate copy altered samples");
    }

    private static void sameRateChecksCancellationAfterCopy() throws Exception {
        AtomicInteger checks=new AtomicInteger();
        cancelled(()->PcmResampler.toSpeechRate(new float[512],512,16000,16000,512,
                ()->checks.incrementAndGet()==2));
    }

    private static void highRateResamplePreservesConstantAndLimitsOutput() throws Exception {
        float[] input=new float[6144];
        Arrays.fill(input,.25f);
        float[] output=PcmResampler.toSpeechRate(input,input.length,96000,16000,1000,()->false);
        if(output.length!=1000) throw new AssertionError("Wrong resampled size");
        for(float sample:output) {
            if(Math.abs(sample-.25f)>0.000001f) throw new AssertionError("Unexpected constant sample");
        }
    }

    private static void resamplePreservesPreviouslyUsedFilter() throws Exception {
        float[] noise=new float[2048];
        java.util.Random random=new java.util.Random(19);
        for(int i=0;i<noise.length;i++) noise[i]=random.nextFloat()*2-1;
        for(int rate:new int[]{8000,22050,44100,48000,96000}) {
            float[] output=PcmResampler.toSpeechRate(noise,noise.length,rate,16000,2000,()->false);
            float[] before=previousResample(noise,noise.length,rate,16000,2000);
            if(!Arrays.equals(output,before)) throw new AssertionError("Output changed at "+rate+" Hz");
        }
    }

    private static float[] previousResample(float[] raw,int count,int rate,int target,int limit) {
        int n=(int)Math.min(limit,(long)count*target/rate);
        float[] pcm=new float[n];
        double cutoff=Math.min(1.0,(double)target/rate)*0.95;
        int radius=24;
        for(int i=0;i<n;i++){
            double center=(double)i*rate/target,sum=0,weight=0;
            for(int j=Math.max(0,(int)center-radius+1);j<=Math.min(count-1,(int)center+radius);j++){
                double d=center-j;
                double x=Math.PI*cutoff*d;
                double w=(x==0?1:Math.sin(x)/x)*(0.5+0.5*Math.cos(Math.PI*d/radius));
                sum+=w*raw[j];weight+=w;
            }
            pcm[i]=(float)Math.max(-1,Math.min(1,sum/weight));
        }
        return pcm;
    }

    private static void resampleChecksCancellationMidLoop() throws Exception {
        AtomicInteger checks=new AtomicInteger();
        float[] clip=new float[96000*24+1];
        cancelled(()->PcmResampler.toSpeechRate(clip,clip.length,96000,16000,16000*24,
                ()->checks.incrementAndGet()==4));
        if(checks.get()!=4) throw new AssertionError("Did not observe ongoing cancellation");
    }

    private static void interruptedThreadPreservesSignal() throws Exception {
        Thread.currentThread().interrupt();
        try {
            cancelled(()->PcmResampler.toSpeechRate(new float[480],480,48000,16000,160,()->false));
            if(!Thread.currentThread().isInterrupted()) throw new AssertionError("Thread state was lost");
        } finally {
            Thread.interrupted();
        }
    }

    private static void cancelled(Check check) throws Exception {
        try {
            check.run();
            throw new AssertionError("Expected audio check to stop");
        } catch(InterruptedIOException expected) { }
    }

    private interface Check { void run() throws Exception; }
}
