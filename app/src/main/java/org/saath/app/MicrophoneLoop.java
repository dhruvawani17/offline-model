package org.saath.app;

import java.io.IOException;
import java.util.Arrays;
import java.util.function.BooleanSupplier;

/** Bounded public microphone polling; never owns device permissions or an audio source. */
final class MicrophoneLoop {
    private MicrophoneLoop() {}

    interface Reader { int read(short[] target); }
    // The frame is borrowed for this synchronous call only. Do not retain it.
    interface Receiver { void accept(short[] samples,int count); }

    static void capture(BooleanSupplier stop,Reader reader,Receiver receiver,Runnable idle)
            throws IOException {
        short[] part=new short[800];
        try {
            while(!stopped(stop)) {
                int n=reader.read(part);
                // A stop during a read discards that frame, including a pending device error.
                if(stopped(stop))break;
                if(n<0 || n>part.length)throw new IOException("Microphone read failed: "+n);
                if(n==0)idle.run();
                else receiver.accept(part,n);
            }
        } finally {Arrays.fill(part,(short)0);}
    }

    private static boolean stopped(BooleanSupplier stop) {
        return Thread.currentThread().isInterrupted() || stop.getAsBoolean();
    }
}
