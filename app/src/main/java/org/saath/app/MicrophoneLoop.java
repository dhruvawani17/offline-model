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
    interface Sleeper { void sleep(long millis) throws InterruptedException; }
    /** Optional polled observer (for example API 29+ recording configuration). */
    interface Probe { void observe(CaptureMonitor monitor); }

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

    /**
     * Monitored polling loop. Zero reads use bounded exponential backoff from
     * {@link CaptureMonitor}; the monotonic watchdog ends unavailable capture,
     * and permission loss or stop discards any frame returned by the same read.
     * A stalled watch returns normally with the monitor in its STALLED state so
     * the host can present partial coverage instead of claiming a device error.
     */
    static void capture(BooleanSupplier stop, Reader reader, Receiver receiver,
                        CaptureMonitor monitor, BooleanSupplier permissionGranted,
                        Sleeper sleeper) throws IOException {
        capture(stop, reader, receiver, monitor, permissionGranted, sleeper, null);
    }

    static void capture(BooleanSupplier stop, Reader reader, Receiver receiver,
                        CaptureMonitor monitor, BooleanSupplier permissionGranted,
                        Sleeper sleeper, Probe probe) throws IOException {
        if (monitor == null) throw new NullPointerException("monitor");
        short[] part=new short[800];
        try {
            while(!stopped(stop)) {
                if(permissionGranted != null && !permissionGranted.getAsBoolean()) {
                    monitor.onPermissionRevoked();
                    break;
                }
                if(probe != null) {
                    try { probe.observe(monitor); }
                    catch (RuntimeException ignored) {
                        // Configuration observation must never break capture.
                    }
                }
                if(monitor.isStopped()) break;
                if(monitor.watchdogExpired()) break;
                int n=reader.read(part);
                // A stop, revocation or late frame after stop discards that frame.
                if(stopped(stop))break;
                if(permissionGranted != null && !permissionGranted.getAsBoolean()) {
                    monitor.onPermissionRevoked();
                    break;
                }
                if(n<0 || n>part.length)throw new IOException("Microphone read failed: "+n);
                if(n==0) {
                    CaptureMonitor.Decision decision=monitor.onZeroRead();
                    if(decision==CaptureMonitor.Decision.STOPPED
                            || decision==CaptureMonitor.Decision.STALLED) break;
                    long delay=monitor.lastRetryDelayMillis();
                    if(sleeper!=null) {
                        try { sleeper.sleep(delay); }
                        catch(InterruptedException interrupted) {
                            Thread.currentThread().interrupt();
                            break;
                        }
                    }
                } else {
                    monitor.onSamples(part,n);
                    if(monitor.isStopped() || monitor.permissionRevoked()) break;
                    receiver.accept(part,n);
                }
            }
        } finally {Arrays.fill(part,(short)0);}
    }

    private static boolean stopped(BooleanSupplier stop) {
        return Thread.currentThread().isInterrupted() || stop.getAsBoolean();
    }
}
