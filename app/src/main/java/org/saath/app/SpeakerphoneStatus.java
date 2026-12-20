package org.saath.app;

import java.util.EnumSet;
import java.util.function.LongSupplier;
import org.saath.detector.CallVerdictLog;
import org.saath.detector.Pressure;
import org.saath.detector.Verdict;

/**
 * Speakerphone presentation state only. Called on the UI thread; never stores
 * speech, audio or a transcript, and never changes a detector verdict. Earlier
 * supported warnings remain visible with their first timestamp while a lower
 * or unavailable current state is shown separately. The call session's verdict
 * log is cleared on {@link #finish()}.
 */
final class SpeakerphoneStatus {
    private final LongSupplier clock;
    private final CallVerdictLog log;
    private boolean started, hasSpeech, gap, failed, finished;
    private int level;
    private String endedMessage = "", endedCoverage = "";
    private CaptureMonitor.InputState captureState = CaptureMonitor.InputState.IDLE;
    private boolean lowQuality, clipped;
    private int routingChanges;
    private Verdict.Coverage coverage = Verdict.Coverage.unknown();

    SpeakerphoneStatus() {
        this(System::currentTimeMillis);
    }

    SpeakerphoneStatus(LongSupplier clock) {
        this.clock = java.util.Objects.requireNonNull(clock);
        this.log = new CallVerdictLog(clock);
    }

    synchronized void start() {
        log.end();
        started = true;
        hasSpeech = gap = failed = finished = false;
        level = 0;
        endedMessage = endedCoverage = "";
        captureState = CaptureMonitor.InputState.IDLE;
        lowQuality = clipped = false;
        routingChanges = 0;
        coverage = Verdict.Coverage.unknown();
    }

    /** Update the bounded coverage snapshot without changing the current finding. */
    synchronized void coverage(Verdict.Coverage next) {
        if (finished || next == null) return;
        coverage = next;
    }

    synchronized void markGap() {
        if (finished) return;
        gap = true;
    }

    synchronized void fail() {
        if (finished) return;
        failed = true;
    }

    /** Unsupported legacy entry point retained for callers; delegates to one shared contract. */
    synchronized void result(int nextLevel, boolean clearSpeech) {
        if (finished) return;
        if (nextLevel < 0 || nextLevel > 2) throw new IllegalArgumentException("Unknown finding level");
        if (clearSpeech) hasSpeech = true;
        else gap = true;
        long now = clock.getAsLong();
        Verdict verdict;
        if (nextLevel == 0 && !clearSpeech) {
            verdict = Verdict.insufficientSpeech(Verdict.SourceType.SPEAKERPHONE_MICROPHONE,
                now, Verdict.Coverage.unknown(), "");
        } else {
            verdict = Verdict.fromRank(nextLevel, true, Verdict.SourceType.SPEAKERPHONE_MICROPHONE, now);
        }
        record(verdict);
    }

    /** Record a shared detector verdict without rewriting its state or evidence. */
    synchronized void record(Verdict verdict) {
        if (finished || verdict == null) return;
        log.present(verdict);
        if (!verdict.transcript.isEmpty()
                || verdict.state == Verdict.State.ASSESSED_WITHOUT_INDICATORS
                || verdict.isRisk()) hasSpeech = true;
        level = Math.max(level, log.severity());
    }

    /** Observe capture reliability events; stale events after finish are ignored. */
    synchronized void capture(CaptureMonitor monitor, CaptureMonitor.InputState event) {
        if (finished || monitor == null || event == null) return;
        if (monitor.sourceType() != Verdict.SourceType.SPEAKERPHONE_MICROPHONE)
            throw new IllegalArgumentException("Speakerphone status only accepts microphone input");
        captureState = monitor.state();
        lowQuality = monitor.lowQuality();
        clipped = monitor.clipped();
        routingChanges = monitor.routingChanges();
        switch (event) {
            case SILENCED:
                record(Verdict.inputUnavailable(Verdict.SourceType.SPEAKERPHONE_MICROPHONE,
                    Verdict.REASON_SILENCED, clock.getAsLong(), Verdict.Coverage.unknown()));
                break;
            case STALLED:
                record(Verdict.inputUnavailable(Verdict.SourceType.SPEAKERPHONE_MICROPHONE,
                    Verdict.REASON_STALLED, clock.getAsLong(), Verdict.Coverage.unknown()));
                break;
            case PERMISSION_REVOKED:
                record(Verdict.inputUnavailable(Verdict.SourceType.SPEAKERPHONE_MICROPHONE,
                    Verdict.REASON_PERMISSION_REVOKED, clock.getAsLong(), Verdict.Coverage.unknown()));
                break;
            case ROUTING_CHANGED:
                gap = true;
                record(Verdict.inputUnavailable(Verdict.SourceType.SPEAKERPHONE_MICROPHONE,
                    Verdict.REASON_ROUTE_CHANGED, clock.getAsLong(), Verdict.Coverage.unknown()));
                break;
            case ORDINARY_PAUSE:
            case WAITING_FOR_INPUT:
            case LOW_QUALITY:
            default:
                break;
        }
    }

    synchronized int level() {
        if (finished) return level;
        return Math.max(level, log.severity());
    }

    synchronized Verdict current() {
        return finished ? null : log.current();
    }

    /** True when no verdict, warning or transcript reference remains in the call log. */
    synchronized boolean cleared() {
        return log.current() == null && log.retainedWarnings().isEmpty() && log.gapCount() == 0;
    }

    private String liveMessage() {
        CallVerdictLog.Display display = log.snapshot();
        Verdict retained = display.earlierWarningRetained ? display.retained : null;
        Verdict current = display.current;
        Verdict primary = retained != null ? retained : current;
        StringBuilder out = new StringBuilder();
        if (primary == null) {
            if (!started) return "Preparing detector…";
            String reason = "";
            if (captureState == CaptureMonitor.InputState.SILENCED) reason = Verdict.REASON_SILENCED;
            else if (captureState == CaptureMonitor.InputState.STALLED) reason = Verdict.REASON_STALLED;
            else if (captureState == CaptureMonitor.InputState.PERMISSION_REVOKED) reason = Verdict.REASON_PERMISSION_REVOKED;
            else if (captureState == CaptureMonitor.InputState.ROUTING_CHANGED) reason = Verdict.REASON_ROUTE_CHANGED;
            else if (coverage.cancelled) reason = Verdict.REASON_CANCELLED;
            if (!reason.isEmpty()) {
                Verdict unavailable = Verdict.inputUnavailable(Verdict.SourceType.SPEAKERPHONE_MICROPHONE,
                    reason, clock.getAsLong(), coverage);
                return Verdict.Copy.title(unavailable) + "\n" + Verdict.Copy.detail(unavailable);
            }
            return "Waiting for clear speech to check…";
        }
        if (retained != null) {
            out.append(Verdict.Copy.retainedLine(retained, display.retainedTimestampMillis)).append('\n');
            out.append(Verdict.Copy.detail(retained));
            String action = Verdict.Copy.action(retained);
            if (!action.isEmpty()) out.append(' ').append(action);
            if (current != null && !sameVerdict(current, retained)) {
                out.append("\nCurrent check: ").append(Verdict.Copy.title(current))
                    .append(" — ").append(Verdict.Copy.detail(current));
                String currentAction = Verdict.Copy.action(current);
                if (!currentAction.isEmpty()) out.append(' ').append(currentAction);
            }
        } else {
            out.append(Verdict.Copy.title(current)).append('\n').append(Verdict.Copy.detail(current));
            String action = Verdict.Copy.action(current);
            if (!action.isEmpty()) out.append(' ').append(action);
        }
        if (lowQuality || clipped) {
            out.append('\n').append(clipped
                ? "Microphone level clipped. Try a clearer microphone position."
                : "Low microphone level. Some speech may not be audible to the check.");
        }
        return out.toString();
    }

    private static boolean sameVerdict(Verdict a, Verdict b) {
        return a.state == b.state && a.evidenceCodes.equals(b.evidenceCodes) && a.rank() == b.rank();
    }

    synchronized String message() {
        if (finished) return endedMessage;
        return liveMessage();
    }

    private String liveCoverage() {
        StringBuilder out = new StringBuilder();
        if (failed) {
            out.append("The microphone or detector became unavailable. Some or all audio was not checked.");
        } else if (captureState == CaptureMonitor.InputState.STALLED) {
            out.append("No microphone data arrived for 3 seconds. Some or all audio was not checked.");
        } else if (captureState == CaptureMonitor.InputState.SILENCED) {
            out.append("Android is silencing microphone input. Some or all audio was not checked.");
        } else if (captureState == CaptureMonitor.InputState.PERMISSION_REVOKED) {
            out.append("Microphone permission is no longer available. Some or all audio was not checked.");
        } else if (captureState == CaptureMonitor.InputState.ROUTING_CHANGED && gap) {
            out.append("The microphone route changed. Some audio may not have been checked.");
        } else if (gap) {
            out.append("Coverage gap. Some audio could not be checked.");
        }
        String bounded = Verdict.Copy.coverageLine(coverage);
        if (!bounded.isEmpty()) {
            if (out.length() > 0) out.append(' ');
            out.append(bounded);
        }
        if (out.length() == 0) {
            out.append("The microphone may miss the caller. No alert does not confirm the caller’s legitimacy.");
        }
        if (lowQuality || clipped) {
            out.append(clipped
                ? " The microphone level was clipped."
                : " The microphone level was low.");
        }
        return out.toString();
    }

    synchronized String coverage() {
        if (finished) return endedCoverage;
        return liveCoverage();
    }

    synchronized void finish() {
        finish(coverage, coverage != null && coverage.cancelled);
    }

    /**
     * End the call with the final bounded coverage. A cancellation with no
     * completed result is unavailable, not "insufficient speech"; a completed
     * warning or assessment remains visible with its partial coverage.
     */
    synchronized void finish(Verdict.Coverage finalCoverage, boolean cancelled) {
        if (finished) return;
        if (finalCoverage != null) coverage = finalCoverage;
        if (cancelled) coverage = coverage.withCancelled(true);
        if (failed) {
            String reason = captureState == CaptureMonitor.InputState.PERMISSION_REVOKED
                ? Verdict.REASON_PERMISSION_REVOKED
                : captureState == CaptureMonitor.InputState.SILENCED
                ? Verdict.REASON_SILENCED
                : captureState == CaptureMonitor.InputState.STALLED
                ? Verdict.REASON_STALLED : Verdict.REASON_CAPTURE_FAILED;
            log.present(Verdict.inputUnavailable(Verdict.SourceType.SPEAKERPHONE_MICROPHONE,
                reason, clock.getAsLong(), coverage));
        } else if (log.current() == null) {
            if (cancelled) {
                log.present(Verdict.inputUnavailable(Verdict.SourceType.SPEAKERPHONE_MICROPHONE,
                    Verdict.REASON_CANCELLED, clock.getAsLong(), coverage));
            } else if (!hasSpeech) {
                log.present(Verdict.insufficientSpeech(Verdict.SourceType.SPEAKERPHONE_MICROPHONE,
                    clock.getAsLong(), coverage, ""));
            } else if (!gap) {
                log.present(Verdict.fromRank(0, true, Verdict.SourceType.SPEAKERPHONE_MICROPHONE,
                    clock.getAsLong()).withCoverage(coverage));
            } else {
                log.present(Verdict.inputUnavailable(Verdict.SourceType.SPEAKERPHONE_MICROPHONE,
                    Verdict.REASON_CAPTURE_FAILED, clock.getAsLong(), coverage));
            }
        } else {
            // Preserve the current finding but attach the final checked/total metadata.
            log.present(log.current().withCoverage(coverage));
        }
        level = Math.max(level, log.severity());
        endedMessage = liveMessage();
        endedCoverage = liveCoverage();
        finished = true;
        // Call session ended: drop every verdict, warning, gap and transcript reference.
        log.end();
    }
}
