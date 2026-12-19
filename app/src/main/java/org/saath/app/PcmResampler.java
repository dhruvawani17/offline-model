package org.saath.app;

import java.io.InterruptedIOException;
import java.util.Arrays;
import java.util.function.BooleanSupplier;

/** Device-independent resampling with bounded cancellation latency during file checks. */
final class PcmResampler {
    private PcmResampler() {}

    static void checkCancelled(BooleanSupplier stop) throws InterruptedIOException {
        if(Thread.currentThread().isInterrupted() || stop.getAsBoolean())
            throw new InterruptedIOException("Audio check stopped");
    }

    static float[] toSpeechRate(float[] raw,int count,int rate,int targetRate,int limit,
            BooleanSupplier stop) throws InterruptedIOException {
        checkCancelled(stop);
        int n=(int)Math.min(limit,(long)count*targetRate/rate);
        float[] pcm=new float[n];
        boolean finished=false;
        try {
            // Preserve the existing windowed-sinc low-pass in the speech band.
            if(rate==targetRate) System.arraycopy(raw,0,pcm,0,n);
            else {
                double cutoff=Math.min(1.0,(double)targetRate/rate)*0.95;
                int radius=24;
                for(int i=0;i<n;i++) {
                    if((i&255)==0) checkCancelled(stop);
                    double center=(double)i*rate/targetRate,sum=0,weight=0;
                    for(int j=Math.max(0,(int)center-radius+1);j<=Math.min(count-1,(int)center+radius);j++) {
                        double d=center-j;
                        double x=Math.PI*cutoff*d;
                        double w=(x==0?1:Math.sin(x)/x)*(0.5+0.5*Math.cos(Math.PI*d/radius));
                        sum+=w*raw[j];weight+=w;
                    }
                    pcm[i]=(float)Math.max(-1,Math.min(1,sum/weight));
                }
            }
            checkCancelled(stop);
            finished=true;
            return pcm;
        } finally {
            if(!finished) Arrays.fill(pcm,0);
        }
    }
}
