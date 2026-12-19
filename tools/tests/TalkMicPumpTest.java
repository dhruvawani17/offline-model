package org.saath.talk;

import java.io.*;
import java.util.Arrays;
import java.util.concurrent.atomic.*;

public final class TalkMicPumpTest {
    public static void main(String[] args)throws Exception{
        preCancelledNeverReads();
        zeroAndPartialReadPreserveByteStream();
        stopDuringReadDoesNotSend();
        outputFailureStillClearsPcm();
        interruptionDoesNotSendOrClearFlag();
        System.out.println("PASS: 5 Saath Talk mic pump framing, stop and cleanup cases");
    }

    private static void preCancelledNeverReads()throws IOException{
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        MicPump.send(640,()->true,pcm->{throw new AssertionError("Unexpected read");},out,()->{});
        if(out.size()!=0)throw new AssertionError("Unexpected output");
    }

    private static void zeroAndPartialReadPreserveByteStream()throws IOException{
        AtomicBoolean stop=new AtomicBoolean();
        AtomicInteger reads=new AtomicInteger(), idles=new AtomicInteger();
        byte[][] borrowed=new byte[1][];
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        MicPump.send(640,stop::get,pcm->{
            borrowed[0]=pcm;
            switch(reads.incrementAndGet()){
                case 1:return 0;
                case 2:pcm[0]=1;pcm[1]=2;return 2;
                case 3:pcm[0]=3;pcm[1]=4;pcm[2]=5;pcm[3]=6;return 4;
                default:stop.set(true);return 0;
            }
        },out,idles::incrementAndGet);
        if(idles.get()!=1 || !Arrays.equals(out.toByteArray(),new byte[]{1,2,3,4,5,6}))
            throw new AssertionError("PCM bytes changed or idle spun");
        wiped(borrowed[0]);
    }

    private static void stopDuringReadDoesNotSend()throws IOException{
        AtomicBoolean stop=new AtomicBoolean();
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        byte[][] borrowed=new byte[1][];
        MicPump.send(640,stop::get,pcm->{
            borrowed[0]=pcm;pcm[2]=44;stop.set(true);return 4;
        },out,()->{});
        if(out.size()!=0)throw new AssertionError("Captured bytes sent after stop");
        wiped(borrowed[0]);
    }

    private static void outputFailureStillClearsPcm(){
        byte[][] borrowed=new byte[1][];
        OutputStream out=new OutputStream(){
            public void write(int value)throws IOException{throw new IOException("synthetic disconnect");}
        };
        try{
            MicPump.send(640,()->false,pcm->{borrowed[0]=pcm;pcm[0]=11;return 2;},out,()->{});
            throw new AssertionError("Output failure ignored");
        }catch(IOException expected){wiped(borrowed[0]);}
    }

    private static void interruptionDoesNotSendOrClearFlag()throws IOException{
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        byte[][] borrowed=new byte[1][];
        try{
            MicPump.send(640,()->false,pcm->{
                borrowed[0]=pcm;pcm[1]=12;Thread.currentThread().interrupt();return 2;
            },out,()->{});
            if(out.size()!=0 || !Thread.currentThread().isInterrupted())
                throw new AssertionError("Interrupt lost or captured bytes sent");
            wiped(borrowed[0]);
        }finally{Thread.interrupted();}
    }

    private static void wiped(byte[] pcm){
        if(pcm==null)throw new AssertionError("Expected read buffer");
        for(byte value:pcm)if(value!=0)throw new AssertionError("PCM left behind");
    }
}
