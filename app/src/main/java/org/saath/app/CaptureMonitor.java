package org.saath.app;

import java.util.function.LongSupplier;
import org.saath.detector.Verdict;

/**
 * Pure-Java capture state machine and no-data watchdog.
 *
 * <p>Source type is recorded independently from the recording state. Microphone
 * input is always tagged as {@link Verdict.SourceType#SPEAKERPHONE_MICROPHONE};
 * it never proves what a remote caller said or heard.</p>
 *
 * <p>Timeout choices: zero-read periods up to {@link #ORDINARY_PAUSE_MS} are
 * treated as ordinary scheduler/startup pauses. Longer gaps stay in
 * {@link InputState#WAITING_FOR_INPUT} with bounded exponential backoff
 * ({@link #BACKOFF_INITIAL_MS} doubling to {@link #BACKOFF_MAX_MS}) so the poll
 * loop cannot spin. A monotonic no-data period of {@link #WATCHDOG_MS} marks
 * input stalled. That matches the pre-existing three-second availability
 * timeout in the system call monitor and bounds how long an unavailable input
 * can be presented as active. Framework client silencing is reported
 * separately when API 29+ configuration is available and does not advance the
 * stall watchdog; resuming input restarts the watchdog anchor. Missing
 * configuration is treated as unknown, never as silence. Low-quality audio
 * (quiet or clipped PCM) is tracked as a quality flag, not as a stalled or
 * silenced input.</p>
 *
 * <p>The monitor stores no audio or transcript, and ignores observations after
 * {@link #stop()} so stale callbacks cannot revive a finished capture.</p>
 */
final class CaptureMonitor {
    static final long ORDINARY_PAUSE_MS = 250L;
    static final long BACKOFF_INITIAL_MS = 10L;
    static final long BACKOFF_MAX_MS = 250L;
    static final long WATCHDOG_MS = 3000L;
    static final int QUALITY_EVAL_SAMPLES = 16000;
    static final double ACTIVE_ENERGY = 0.00001;
    static final double QUIET_RMS = 0.006;
    static final float CLIP_PEAK = 0.98f;

    enum RecordingState { NOT_STARTED, RECORDING, STOPPED }

    enum InputState {
        IDLE, RECORDING, ORDINARY_PAUSE, WAITING_FOR_INPUT, SILENCED,
        STALLED, ROUTING_CHANGED, PERMISSION_REVOKED, LOW_QUALITY, STOPPED
    }

    enum Decision { RETRY, STALLED, STOPPED }

    interface Listener { void onState(CaptureMonitor monitor, InputState state); }

    private static final Listener NONE = (monitor, state) -> {};

    private final Verdict.SourceType sourceType;
    private final LongSupplier clock;
    private final Listener listener;
    private RecordingState recordingState = RecordingState.NOT_STARTED;
    private InputState state = InputState.IDLE;
    private long startedAtMillis, lastDataAtMillis, lastRetryDelayMillis;
    private int zeroReads, routingChanges;
    private long backoffMillis;
    private boolean silenced, configMissing, permissionRevoked, stalled;
    private String lastRoute = "";

    // Bounded quality accumulators; never store PCM.
    private int qualitySamples, qualityFrames, activeFrames;
    private double frameEnergy, qualityEnergy;
    private float qualityPeak;
    private boolean lowQuality, clipped;

    CaptureMonitor(Verdict.SourceType sourceType) {
        this(sourceType, () -> System.nanoTime() / 1_000_000L, NONE);
    }

    CaptureMonitor(Verdict.SourceType sourceType, LongSupplier clock, Listener listener) {
        this.sourceType = java.util.Objects.requireNonNull(sourceType, "sourceType");
        this.clock = java.util.Objects.requireNonNull(clock, "clock");
        this.listener = listener == null ? NONE : listener;
    }

    synchronized void start() {
        if (recordingState == RecordingState.STOPPED) return;
        long now = clock.getAsLong();
        recordingState = RecordingState.RECORDING;
        startedAtMillis = now;
        lastDataAtMillis = now;
        zeroReads = 0;
        backoffMillis = 0;
        silenced = false;
        stalled = false;
        configMissing = false;
        permissionRevoked = false;
        lowQuality = false;
        clipped = false;
        routingChanges = 0;
        clearQualityCounters();
        setState(InputState.IDLE);
    }

    synchronized void stop() {
        if (recordingState == RecordingState.STOPPED) return;
        recordingState = RecordingState.STOPPED;
        zeroReads = 0;
        backoffMillis = 0;
        clearQualityCounters();
        lastRoute = "";
        // Preserve a terminal unavailable state so the UI can still explain why
        // capture ended; an ordinary stop transitions to STOPPED.
        if (state != InputState.SILENCED && state != InputState.STALLED
                && state != InputState.PERMISSION_REVOKED) {
            setState(InputState.STOPPED);
        }
    }

    Verdict.SourceType sourceType() { return sourceType; }

    synchronized RecordingState recordingState() { return recordingState; }

    synchronized InputState state() { return state; }

    synchronized boolean isStopped() { return recordingState == RecordingState.STOPPED; }

    synchronized boolean silenced() { return silenced; }

    synchronized boolean configMissing() { return configMissing; }

    synchronized boolean permissionRevoked() { return permissionRevoked; }

    synchronized boolean lowQuality() { return lowQuality; }

    synchronized boolean clipped() { return clipped; }

    synchronized boolean stalled() { return stalled; }

    synchronized int routingChanges() { return routingChanges; }

    synchronized int zeroReads() { return zeroReads; }

    synchronized long lastRetryDelayMillis() { return lastRetryDelayMillis; }

    synchronized long elapsedSinceDataMillis(long now) {
        return Math.max(0L, now - lastDataAtMillis);
    }

    synchronized long elapsedSinceDataMillis() {
        return elapsedSinceDataMillis(clock.getAsLong());
    }

    /** Machine-stable reason matching Verdict.REASON_* for the current unavailable capture state. */
    synchronized String unavailableReason() {
        if (permissionRevoked) return Verdict.REASON_PERMISSION_REVOKED;
        if (silenced) return Verdict.REASON_SILENCED;
        if (stalled) return Verdict.REASON_STALLED;
        if (state == InputState.ROUTING_CHANGED) return Verdict.REASON_ROUTE_CHANGED;
        return Verdict.REASON_CAPTURE_FAILED;
    }

    synchronized void onPermissionRevoked() {
        if (isStopped() || permissionRevoked) return;
        permissionRevoked = true;
        setState(InputState.PERMISSION_REVOKED);
    }

    synchronized void onConfigMissing() {
        if (isStopped()) return;
        configMissing = true;
        // Missing configuration is unknown, never evidence of framework silence.
        if (silenced) {
            silenced = false;
            lastDataAtMillis = clock.getAsLong();
            zeroReads = 0;
            backoffMillis = 0;
            setState(InputState.RECORDING);
        }
    }

    synchronized void onConfigPresent() {
        if (isStopped()) return;
        configMissing = false;
    }

    /** Apply one API 29+ recording-configuration observation. Missing config stays unknown. */
    synchronized void onRecordingConfig(boolean present, boolean clientSilenced) {
        onRecordingConfig(present, clientSilenced, null);
    }

    synchronized void onRecordingConfig(boolean present, boolean clientSilenced, String route) {
        if (isStopped()) return;
        if (!present) {
            onConfigMissing();
            return;
        }
        configMissing = false;
        if (route != null && !route.isEmpty()) observeRoute(route);
        onSilenced(clientSilenced);
    }

    synchronized void onSilenced(boolean nowSilenced) {
        if (isStopped()) return;
        if (silenced == nowSilenced) return;
        silenced = nowSilenced;
        if (silenced) {
            setState(InputState.SILENCED);
        } else {
            // Do not charge the silenced interval against the no-data watchdog.
            lastDataAtMillis = clock.getAsLong();
            zeroReads = 0;
            backoffMillis = 0;
            setState(InputState.RECORDING);
        }
    }

    synchronized void onRoutingChanged(String route) {
        if (isStopped()) return;
        String next = route == null ? "" : route;
        if (!lastRoute.isEmpty() && lastRoute.equals(next)) return;
        lastRoute = next;
        routingChanges++;
        setState(InputState.ROUTING_CHANGED);
    }

    /** Polled route fallback for API 26-28 or missing configuration. First observation is baseline. */
    synchronized void onRouteObserved(String route) {
        if (isStopped()) return;
        if (route == null || route.isEmpty()) return;
        observeRoute(route);
    }

    /** Polled configuration route: the first observed route is a baseline, not a change. */
    private void observeRoute(String route) {
        if (lastRoute.isEmpty()) {
            lastRoute = route;
        } else if (!lastRoute.equals(route)) {
            lastRoute = route;
            routingChanges++;
            setState(InputState.ROUTING_CHANGED);
        }
    }

    synchronized String lastRoute() { return lastRoute; }

    /** Called on a non-zero read or any delivered data unit. */
    synchronized void onData() {
        if (isStopped() || permissionRevoked) return;
        long now = clock.getAsLong();
        lastDataAtMillis = now;
        zeroReads = 0;
        backoffMillis = 0;
        stalled = false;
        if (silenced) setState(InputState.SILENCED);
        else if (state != InputState.RECORDING) setState(InputState.RECORDING);
    }

    /** Track bounded quality statistics without retaining the samples. */
    synchronized void onSamples(short[] samples, int count) {
        if (isStopped() || permissionRevoked || samples == null || count <= 0) return;
        onData();
        int limit = Math.min(count, samples.length);
        for (int i = 0; i < limit; i++) {
            float sample = samples[i] / 32768f;
            float abs = Math.abs(sample);
            if (abs > qualityPeak) qualityPeak = abs;
            double energy = sample * sample;
            frameEnergy += energy;
            qualityEnergy += energy;
            qualitySamples++;
            if (qualitySamples % 320 == 0) {
                qualityFrames++;
                if (frameEnergy / 320.0 > ACTIVE_ENERGY) activeFrames++;
                frameEnergy = 0;
            }
            if (qualitySamples >= QUALITY_EVAL_SAMPLES) evaluateQuality();
        }
    }

    private void evaluateQuality() {
        if (qualityFrames == 0 || qualitySamples == 0) return;
        double rms = Math.sqrt(qualityEnergy / qualitySamples);
        boolean quiet = activeFrames * 20 < qualityFrames || rms < QUIET_RMS;
        boolean nowClipped = qualityPeak >= CLIP_PEAK;
        boolean changed = quiet != lowQuality || nowClipped != clipped;
        lowQuality = quiet;
        clipped = nowClipped;
        clearQualityCounters();
        // Quality is a separate flag/event; it never replaces the recording state.
        if (changed) notifyEvent(InputState.LOW_QUALITY);
    }

    private void clearQualityCounters() {
        qualitySamples = 0;
        qualityFrames = 0;
        activeFrames = 0;
        frameEnergy = 0;
        qualityEnergy = 0;
        qualityPeak = 0;
    }

    /** Handle one zero-length non-blocking read and return the next poll action. */
    synchronized Decision onZeroRead() {
        if (isStopped() || permissionRevoked) {
            lastRetryDelayMillis = 0;
            return Decision.STOPPED;
        }
        long now = clock.getAsLong();
        zeroReads++;
        if (silenced) {
            lastRetryDelayMillis = nextBackoff();
            setState(InputState.SILENCED);
            return Decision.RETRY;
        }
        long elapsed = Math.max(0L, now - lastDataAtMillis);
        if (elapsed >= WATCHDOG_MS) {
            lastRetryDelayMillis = 0;
            stalled = true;
            setState(InputState.STALLED);
            return Decision.STALLED;
        }
        lastRetryDelayMillis = nextBackoff();
        setState(elapsed <= ORDINARY_PAUSE_MS ? InputState.ORDINARY_PAUSE : InputState.WAITING_FOR_INPUT);
        return Decision.RETRY;
    }

    /** Monotonic watchdog check independent of how many zero reads occurred. */
    synchronized boolean watchdogExpired() {
        if (isStopped() || silenced) return false;
        long now = clock.getAsLong();
        if (now - lastDataAtMillis >= WATCHDOG_MS) {
            stalled = true;
            setState(InputState.STALLED);
            return true;
        }
        return false;
    }

    synchronized long nextBackoffMillis() {
        return nextBackoff();
    }

    private long nextBackoff() {
        if (backoffMillis < BACKOFF_INITIAL_MS) backoffMillis = BACKOFF_INITIAL_MS;
        long delay = backoffMillis;
        backoffMillis = Math.min(BACKOFF_MAX_MS, backoffMillis * 2);
        return delay;
    }

    private void setState(InputState next) {
        if (state == next) return;
        state = next;
        notifyEvent(next);
    }

    private void notifyEvent(InputState next) {
        try {
            listener.onState(this, next);
        } catch (RuntimeException ignored) {
            // A status observer must never break capture.
        }
    }
}
