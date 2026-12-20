package org.saath.app;

import java.util.ArrayList;
import java.util.List;
import org.saath.detector.Verdict;

public final class CaptureMonitorTest {
    public static void main(String[] args) {
        backoffAndPauseClassification();
        watchdogAndReason();
        configMissingAndSilencing();
        routeChangesAndPermission();
        lowQualityIsSeparateFromCaptureState();
        stopIgnoresStaleCallbacks();
        System.out.println("PASS: capture monitor backoff, watchdog, silence, routes, permission, quality and stop");
    }

    private static void backoffAndPauseClassification() {
        long[] now = {0};
        List<CaptureMonitor.InputState> events = new ArrayList<>();
        CaptureMonitor m = new CaptureMonitor(Verdict.SourceType.SPEAKERPHONE_MICROPHONE,
            () -> now[0], (monitor, state) -> events.add(state));
        m.start();
        check(m.sourceType() == Verdict.SourceType.SPEAKERPHONE_MICROPHONE, "source type");
        check(m.state() == CaptureMonitor.InputState.IDLE, "initial state");
        now[0] = 100;
        check(m.onZeroRead() == CaptureMonitor.Decision.RETRY, "short pause retry");
        check(m.lastRetryDelayMillis() == 10, "first backoff");
        check(m.state() == CaptureMonitor.InputState.ORDINARY_PAUSE, "ordinary pause");
        now[0] = 300;
        long[] expected = {20, 40, 80, 160, 250, 250};
        for (long delay : expected) {
            check(m.onZeroRead() == CaptureMonitor.Decision.RETRY, "bounded retry");
            check(m.lastRetryDelayMillis() == delay, "backoff " + delay);
            check(m.state() == CaptureMonitor.InputState.WAITING_FOR_INPUT, "waiting state");
        }
        check(m.zeroReads() == 7, "zero read count");
        now[0] = 301;
        m.onSamples(new short[]{1000}, 1);
        check(m.state() == CaptureMonitor.InputState.RECORDING, "data resumes");
        check(m.zeroReads() == 0 && m.elapsedSinceDataMillis() == 0, "data resets watchdog anchor");
        check(m.onZeroRead() == CaptureMonitor.Decision.RETRY, "new pause");
        check(m.lastRetryDelayMillis() == 10, "backoff resets after data");
    }

    private static void watchdogAndReason() {
        long[] now = {1000};
        CaptureMonitor m = new CaptureMonitor(Verdict.SourceType.SPEAKERPHONE_MICROPHONE, () -> now[0], null);
        m.start();
        m.onData();
        now[0] = 3999;
        check(!m.watchdogExpired(), "watchdog must not fire early");
        now[0] = 4000;
        check(m.onZeroRead() == CaptureMonitor.Decision.STALLED, "stalled zero read");
        check(m.stalled() && m.state() == CaptureMonitor.InputState.STALLED, "stalled state");
        check(Verdict.REASON_STALLED.equals(m.unavailableReason()), "stalled reason");
        m.stop();
        check(m.recordingState() == CaptureMonitor.RecordingState.STOPPED, "recording stopped");
        check(m.state() == CaptureMonitor.InputState.STALLED, "terminal stall preserved for UI");
        check(Verdict.REASON_STALLED.equals(m.unavailableReason()), "stall reason after stop");
    }

    private static void configMissingAndSilencing() {
        long[] now = {0};
        CaptureMonitor m = new CaptureMonitor(Verdict.SourceType.SPEAKERPHONE_MICROPHONE, () -> now[0], null);
        m.start();
        m.onRecordingConfig(false, true, "route-1");
        check(m.configMissing() && !m.silenced(), "missing config is not silence");
        check(m.state() == CaptureMonitor.InputState.IDLE, "missing config leaves state unchanged");
        m.onSamples(new short[800], 800);
        check(m.state() == CaptureMonitor.InputState.RECORDING, "data works with missing config");
        m.onRecordingConfig(true, true, "route-1");
        check(!m.configMissing() && m.silenced(), "silenced observed");
        check(m.state() == CaptureMonitor.InputState.SILENCED, "silenced state");
        check(Verdict.REASON_SILENCED.equals(m.unavailableReason()), "silenced reason");
        now[0] = 60_000;
        check(!m.watchdogExpired(), "silence does not advance stall watchdog");
        check(m.onZeroRead() == CaptureMonitor.Decision.RETRY, "silenced zero read retries");
        check(m.state() == CaptureMonitor.InputState.SILENCED, "silence stays visible");
        check(m.lastRetryDelayMillis() == 10, "silenced retry backoff");
        m.onRecordingConfig(false, false, null);
        check(m.configMissing() && !m.silenced(), "config disappearing is unknown, not active");
        m.onRecordingConfig(true, true, "route-1");
        check(m.silenced(), "silenced again");
        now[0] = 70_000;
        m.onRecordingConfig(true, false, "route-1");
        check(!m.silenced() && m.state() == CaptureMonitor.InputState.RECORDING, "silence cleared");
        check(m.elapsedSinceDataMillis() == 0, "silence interval excluded from watchdog");
        now[0] = 72_999;
        check(!m.watchdogExpired(), "watchdog restarts after silence");
        now[0] = 73_000;
        check(m.watchdogExpired(), "watchdog after silence");
    }

    private static void routeChangesAndPermission() {
        long[] now = {0};
        CaptureMonitor m = new CaptureMonitor(Verdict.SourceType.SPEAKERPHONE_MICROPHONE, () -> now[0], null);
        m.start();
        m.onRecordingConfig(true, false, "dev1");
        check(m.routingChanges() == 0 && m.lastRoute().equals("dev1"), "first route is baseline");
        m.onRecordingConfig(true, false, "dev1");
        check(m.routingChanges() == 0, "same route is not a change");
        m.onRecordingConfig(true, false, "dev2");
        check(m.routingChanges() == 1 && m.state() == CaptureMonitor.InputState.ROUTING_CHANGED, "route change");
        check(Verdict.REASON_ROUTE_CHANGED.equals(m.unavailableReason()), "route reason");
        m.onData();
        check(m.state() == CaptureMonitor.InputState.RECORDING, "data resumes after route change");
        m.onRoutingChanged("dev2");
        check(m.routingChanges() == 1, "explicit duplicate route ignored");
        m.onRoutingChanged("dev3");
        check(m.routingChanges() == 2, "explicit new route counted");
        m.onPermissionRevoked();
        check(m.permissionRevoked() && m.state() == CaptureMonitor.InputState.PERMISSION_REVOKED, "permission revoked");
        m.onData();
        check(m.state() == CaptureMonitor.InputState.PERMISSION_REVOKED, "data ignored after revocation");
        m.stop();
        check(m.state() == CaptureMonitor.InputState.PERMISSION_REVOKED, "revoked state preserved");
        check(Verdict.REASON_PERMISSION_REVOKED.equals(m.unavailableReason()), "revocation reason");
        check(m.onZeroRead() == CaptureMonitor.Decision.STOPPED, "zero read after stop");
    }

    private static void lowQualityIsSeparateFromCaptureState() {
        long[] now = {0};
        List<CaptureMonitor.InputState> events = new ArrayList<>();
        CaptureMonitor m = new CaptureMonitor(Verdict.SourceType.SPEAKERPHONE_MICROPHONE,
            () -> now[0], (monitor, state) -> events.add(state));
        m.start();
        m.onSamples(new short[CaptureMonitor.QUALITY_EVAL_SAMPLES], CaptureMonitor.QUALITY_EVAL_SAMPLES);
        check(m.lowQuality() && !m.clipped(), "quiet audio flagged");
        check(m.state() == CaptureMonitor.InputState.RECORDING, "quality flag does not replace recording state");
        check(events.contains(CaptureMonitor.InputState.LOW_QUALITY), "quality event separate");
        check(!m.stalled() && !m.silenced(), "quality is not stall or silence");
        short[] loud = new short[CaptureMonitor.QUALITY_EVAL_SAMPLES];
        for (int i = 0; i < loud.length; i++) loud[i] = (short) ((i & 1) == 0 ? 32767 : -32768);
        m.onSamples(loud, loud.length);
        check(m.clipped(), "clipped audio flagged");
        check(!m.lowQuality(), "clipping is not quiet");
        check(m.state() == CaptureMonitor.InputState.RECORDING, "still recording");
    }

    private static void stopIgnoresStaleCallbacks() {
        long[] now = {0};
        List<CaptureMonitor.InputState> events = new ArrayList<>();
        CaptureMonitor m = new CaptureMonitor(Verdict.SourceType.SPEAKERPHONE_MICROPHONE,
            () -> now[0], (monitor, state) -> events.add(state));
        m.start();
        m.onData();
        m.stop();
        check(m.state() == CaptureMonitor.InputState.STOPPED, "ordinary stop");
        int before = events.size();
        now[0] = 99_999;
        m.onData();
        m.onZeroRead();
        m.onSilenced(true);
        m.onPermissionRevoked();
        m.onRoutingChanged("dev9");
        m.onRecordingConfig(true, true, "dev9");
        m.onSamples(new short[]{100}, 1);
        check(m.state() == CaptureMonitor.InputState.STOPPED, "stale callbacks ignored");
        check(!m.silenced() && !m.permissionRevoked() && !m.stalled(), "no stale flags");
        check(m.routingChanges() == 0 && m.zeroReads() == 0, "no stale counts");
        check(events.size() == before, "no events after stop");
        check(Verdict.REASON_CAPTURE_FAILED.equals(m.unavailableReason()), "stopped fallback reason");
    }

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }
}
