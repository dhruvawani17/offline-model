package org.saath.app;

import java.io.IOException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

public final class MicrophoneLoopTest {
    public static void main(String[] args) throws IOException {
        cancelledBeforeCaptureNeverReads();
        zeroMeansIdleAndPartialFrameIsAccepted();
        stopDuringReadDiscardsFrameAndWipes();
        stopDuringReadDoesNotReportDeviceError();
        activeReadErrorIsReportedAndWipes();
        interruptionWipesWithoutClearingStatus();
        System.out.println("PASS: 6 microphone polling and lifecycle cases");
    }

    private static void cancelledBeforeCaptureNeverReads() throws IOException {
        MicrophoneLoop.capture(()->true, frame->{throw new AssertionError("read after stop");},
            (frame,n)->{throw new AssertionError("published after stop");},
            ()->{throw new AssertionError("idle after stop");});
    }

    private static void zeroMeansIdleAndPartialFrameIsAccepted() throws IOException {
        AtomicBoolean stop=new AtomicBoolean();
        AtomicInteger reads=new AtomicInteger(), idles=new AtomicInteger(), receives=new AtomicInteger();
        short[][] borrowed=new short[1][];
        MicrophoneLoop.capture(stop::get,frame->{
            borrowed[0]=frame;
            if(reads.incrementAndGet()==1)return 0;
            frame[0]=72;
            return 1;
        },(frame,n)->{
            if(n!=1 || frame[0]!=72)throw new AssertionError("Incorrect partial frame");
            receives.incrementAndGet();
            stop.set(true);
        },idles::incrementAndGet);
        if(reads.get()!=2 || idles.get()!=1 || receives.get()!=1)throw new AssertionError("Wrong loop counts");
        wiped(borrowed[0]);
    }

    private static void stopDuringReadDiscardsFrameAndWipes() throws IOException {
        AtomicBoolean stop=new AtomicBoolean();
        short[][] borrowed=new short[1][];
        MicrophoneLoop.capture(stop::get,frame->{
            borrowed[0]=frame;
            frame[0]=-66;
            stop.set(true);
            return 1;
        },(frame,n)->{throw new AssertionError("Published stopped frame");},()->{});
        wiped(borrowed[0]);
    }

    private static void stopDuringReadDoesNotReportDeviceError() throws IOException {
        AtomicBoolean stop=new AtomicBoolean();
        MicrophoneLoop.capture(stop::get,frame->{stop.set(true);return -6;},
            (frame,n)->{throw new AssertionError("Unexpected audio");},()->{});
    }

    private static void activeReadErrorIsReportedAndWipes() {
        short[][] borrowed=new short[1][];
        try {
            MicrophoneLoop.capture(()->false,frame->{borrowed[0]=frame;frame[0]=91;return -6;},
                (frame,n)->{throw new AssertionError("Unexpected audio");},()->{});
            throw new AssertionError("Recorder failure missing");
        } catch(IOException expected) {
            wiped(borrowed[0]);
        }
    }

    private static void interruptionWipesWithoutClearingStatus() throws IOException {
        short[][] borrowed=new short[1][];
        try {
            MicrophoneLoop.capture(()->false,frame->{
                borrowed[0]=frame;
                frame[0]=8;
                Thread.currentThread().interrupt();
                return 1;
            },(frame,n)->{throw new AssertionError("Published interrupted frame");},()->{});
            if(!Thread.currentThread().isInterrupted())throw new AssertionError("Interrupt was lost");
            wiped(borrowed[0]);
        } finally {Thread.interrupted();}
    }

    private static void wiped(short[] frame) {
        for(short sample:frame)if(sample!=0)throw new AssertionError("Uncleared frame");
    }
}
