package org.saath.talk;

import java.io.IOException;
import java.io.OutputStream;
import java.util.Arrays;
import java.util.function.BooleanSupplier;

/** Synchronous PCM transfer with bounded audio polling, independent of platform and link setup. */
final class MicPump {
    private MicPump(){}
    interface Reader { int read(byte[] pcm); }

    static void send(int bytes,BooleanSupplier stop,Reader source,OutputStream destination,Runnable idle)
            throws IOException {
        byte[] audio=new byte[bytes];
        try{
            while(!stopped(stop)){
                int n=source.read(audio);
                if(stopped(stop))break;
                if(n<0 || n>audio.length)throw new IOException("Microphone read failed: "+n);
                if(n==0)idle.run();
                else destination.write(audio,0,n);
            }
        }finally{Arrays.fill(audio,(byte)0);}
    }

    private static boolean stopped(BooleanSupplier stop){
        return Thread.currentThread().isInterrupted() || stop.getAsBoolean();
    }
}
