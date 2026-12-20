package org.saath.talk;

import java.util.EnumSet;
import java.util.function.LongSupplier;
import org.saath.detector.CallVerdictLog;
import org.saath.detector.Pressure;
import org.saath.detector.Verdict;

/**
 * A single Saath Talk call's UI state. Update on the UI thread; never retains
 * speech, audio or peer details beyond the active call. Microphone and remote
 * audio states are tracked separately from the source type and from severity.
 * Earlier supported warnings stay visible with their first timestamp while the
 * current state is shown separately. Ending the call clears verdict references.
 */
final class TalkPresentation {
    private enum Phase { WAITING, CONNECTED, ENDED }

    private final LongSupplier clock;
    private final CallVerdictLog log;
    private Phase phase = Phase.WAITING;
    private boolean remoteAudio, mic, gap, gotResult, clearSpeech;
    private int severity;
    private String endedTitle = "", endedDetail = "";

    TalkPresentation() {
        this(System::currentTimeMillis);
    }

    TalkPresentation(LongSupplier clock) {
        this.clock = java.util.Objects.requireNonNull(clock);
        this.log = new CallVerdictLog(clock);
    }

    void waiting() {
        log.end();
        phase = Phase.WAITING;
        remoteAudio = false;
        mic = false;
        gap = false;
        gotResult = false;
        clearSpeech = false;
        severity = 0;
        endedTitle = endedDetail = "";
    }

    void connected() {
        if (phase == Phase.WAITING) phase = Phase.CONNECTED;
    }

    /** Call only after remote samples are observed. It does not establish local microphone use. */
    void audioStarted() {
        if (phase == Phase.CONNECTED) remoteAudio = true;
    }

    /** Optional: call only after recording is confirmed by the microphone owner. */
    void micStarted() {
        if (phase == Phase.CONNECTED) mic = true;
    }

    void micStopped() {
        mic = false;
    }

    void coverageGap() {
        if (phase == Phase.CONNECTED) gap = true;
    }

    /** 0: inconclusive; 1: review; 2: warning. A later window never lowers an earlier alert. */
    void finding(int rank, boolean speech) {
        if (phase != Phase.CONNECTED) return;
        if (rank < 0 || rank > 2) throw new IllegalArgumentException("Unknown finding level");
        remoteAudio = true;
        gotResult = true;
        clearSpeech |= speech;
        long now = clock.getAsLong();
        Verdict verdict;
        if (rank == 0 && !speech) {
            verdict = Verdict.insufficientSpeech(Verdict.SourceType.REMOTE_AUDIO, now,
                Verdict.Coverage.unknown(), "");
        } else {
            verdict = Verdict.fromRank(rank, true, Verdict.SourceType.REMOTE_AUDIO, now);
        }
        record(verdict);
    }

    /** Record a shared detector verdict without rewriting its state or evidence. */
    void record(Verdict verdict) {
        if (phase != Phase.CONNECTED || verdict == null) return;
        remoteAudio = true;
        gotResult = true;
        if (!verdict.transcript.isEmpty()
                || verdict.state == Verdict.State.ASSESSED_WITHOUT_INDICATORS
                || verdict.isRisk()) clearSpeech = true;
        log.present(verdict);
        severity = Math.max(severity, log.severity());
    }

    void ended() {
        if (phase == Phase.ENDED) return;
        if (log.current() == null && !log.hasRetainedWarning()) {
            if (!gotResult || !clearSpeech) {
                Verdict insufficient = Verdict.insufficientSpeech(Verdict.SourceType.REMOTE_AUDIO,
                    clock.getAsLong(), Verdict.Coverage.unknown(), "");
                endedTitle = Verdict.Copy.title(insufficient);
                endedDetail = Verdict.Copy.detail(insufficient);
            } else if (gap) {
                Verdict unavailable = Verdict.inputUnavailable(Verdict.SourceType.REMOTE_AUDIO,
                    Verdict.REASON_CANCELLED, clock.getAsLong(), Verdict.Coverage.unknown());
                endedTitle = Verdict.Copy.title(unavailable);
                endedDetail = Verdict.Copy.detail(unavailable);
            }
        } else {
            CallVerdictLog.Display display = log.snapshot();
            endedTitle = display.title();
            endedDetail = display.detail();
        }
        severity = Math.max(severity, log.severity());
        phase = Phase.ENDED;
        mic = false;
        // Call ended: drop every verdict, warning, gap and transcript reference.
        log.end();
    }

    boolean isAudioActive() { return phase == Phase.CONNECTED && remoteAudio; }
    boolean isMicActive() { return phase == Phase.CONNECTED && mic; }
    boolean hasGap() { return gap; }
    int severity() {
        if (phase == Phase.ENDED) return severity;
        return Math.max(severity, log.severity());
    }

    // Stable copy lets callers suppress duplicate live-region announcements.
    String title() {
        if (phase == Phase.ENDED) return endedTitle;
        if (phase == Phase.WAITING) return "Local checks not started";
        if (!remoteAudio) return "Waiting for remote audio";
        if (!gotResult) return "Checking remote speech";
        CallVerdictLog.Display display = log.snapshot();
        return display.title();
    }

    String detail() {
        if (phase == Phase.ENDED) return endedDetail;
        if (phase == Phase.WAITING) return "Speech checks begin only after both people join.";
        if (!gotResult) {
            return remoteAudio
                ? "Checking the remote audio that arrived. Caller identity and safety are unknown. Voice cloning is not checked."
                : "Caller identity and safety are unknown. Voice cloning is not checked.";
        }
        CallVerdictLog.Display display = log.snapshot();
        return display.detail();
    }
}
