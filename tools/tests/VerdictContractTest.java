package org.saath.detector;

import java.util.*;

public final class VerdictContractTest {
    public static void main(String[] args) {
        String unknownTail = Verdict.Copy.coverageLine(new Verdict.Coverage(
            120d,120d,true,true,false,0,null));
        require(unknownTail.contains("Remaining audio was not checked") && !unknownTail.contains(" of "),
            "Unknown duration must not look like full coverage");
        stateMappingAndCopy();
        nullableScoresAndTextMapping();
        audioResultMappingAndCoverage();
        retainedWarningsAndSessionEnd();
        System.out.println("PASS: shared verdict states, nullable scores, coverage and retained warnings");
    }

    private static void stateMappingAndCopy() {
        EnumSet<Pressure.Cue> payment = EnumSet.of(Pressure.Cue.PAYMENT);
        Pressure.Finding inconclusiveWithCues =
            new Pressure.Finding(Pressure.Level.INCONCLUSIVE, payment);
        Verdict inconclusive = Verdict.fromFinding(inconclusiveWithCues, false, 0.23,
            "test-v1", Verdict.SourceType.TEXT, 1000L);
        require(inconclusive.state == Verdict.State.INCONCLUSIVE, "inconclusive state");
        require(inconclusive.availability == Verdict.Availability.ABSTAINED, "abstained availability");
        require(inconclusive.risk == Verdict.Risk.NONE && inconclusive.rank() == 0, "inconclusive risk");
        require(inconclusive.evidenceCodes.isEmpty(), "inconclusive leaked evidence cues");
        require(Verdict.Copy.action(inconclusive).isEmpty(), "inconclusive showed an action");
        require(!Verdict.Copy.detail(inconclusive).toLowerCase(Locale.ROOT).contains("don’t pay"),
            "inconclusive showed payment advice");
        require(!Verdict.Copy.detail(inconclusive).toLowerCase(Locale.ROOT).contains("don't pay"),
            "inconclusive showed payment advice");

        Verdict assessed = Verdict.fromFinding(Pressure.inspect("The meeting is tomorrow"),
            true, 0.12, "test-v1", Verdict.SourceType.TEXT, 1001L);
        require(assessed.state == Verdict.State.ASSESSED_WITHOUT_INDICATORS, "assessed state");
        require(!assessed.isRisk() && Verdict.Copy.action(assessed).isEmpty(), "assessed has no warning");

        Verdict review = Verdict.fromFinding(
            new Pressure.Finding(Pressure.Level.REVIEW, EnumSet.of(Pressure.Cue.LINK)),
            true, 0.55, "test-v1", Verdict.SourceType.TEXT, 1002L);
        require(review.state == Verdict.State.SUSPICIOUS_EVIDENCE, "review state");
        require(review.isCaution() && !review.isWarning() && review.risk == Verdict.Risk.CAUTION,
            "review caution");
        require(review.evidenceCodes.equals(Set.of("LINK")), "review evidence");

        Verdict strongCredentials = Verdict.fromFinding(
            new Pressure.Finding(Pressure.Level.WARNING, EnumSet.of(Pressure.Cue.CREDENTIALS)),
            true, 0.91, "test-v1", Verdict.SourceType.TEXT, 1003L);
        require(strongCredentials.state == Verdict.State.STRONG_FRAUD_EVIDENCE, "strong state");
        require(strongCredentials.isWarning() && strongCredentials.risk == Verdict.Risk.HIGH, "strong risk");
        String credentialsCopy = (Verdict.Copy.detail(strongCredentials) + " "
            + Verdict.Copy.action(strongCredentials)).toLowerCase(Locale.ROOT);
        require(credentialsCopy.contains("code"), "matching credential advice");
        require(!credentialsCopy.contains("pay") && !credentialsCopy.contains("payment"),
            "strong credential verdict showed unmatched payment advice");
        require(!credentialsCopy.contains("verified caller") && !credentialsCopy.contains("protected"),
            "unqualified verification claim");
        require(!credentialsCopy.contains("safe"), "unsafe copy word 'safe'");

        Verdict insufficient = Verdict.fromFinding(
            new Pressure.Finding(Pressure.Level.INCONCLUSIVE, EnumSet.noneOf(Pressure.Cue.class)),
            false, Double.NaN, "test-v1", Verdict.SourceType.FILE, 1004L);
        // fromFinding with enoughEvidence=false is Inconclusive; insufficient is made from a result.
        require(insufficient.state == Verdict.State.INCONCLUSIVE, "missing-evidence state");
        Verdict unavailable = Verdict.inputUnavailable(Verdict.SourceType.FILE, "stalled", 1005L,
            Verdict.Coverage.unknown());
        require(unavailable.state == Verdict.State.INPUT_UNAVAILABLE, "unavailable state");
        require(unavailable.availability == Verdict.Availability.UNAVAILABLE, "unavailable availability");
        require(unavailable.warningLevel == null && unavailable.score == null, "unavailable must have null score/level");
        require(Verdict.Copy.action(unavailable).isEmpty(), "unavailable showed action");
        for (Verdict v : new Verdict[]{inconclusive, assessed, review, strongCredentials, unavailable}) {
            String all = (Verdict.Copy.title(v) + " " + Verdict.Copy.detail(v) + " "
                + Verdict.Copy.action(v)).toLowerCase(Locale.ROOT);
            require(!all.contains("verified caller"), "verified caller claim");
            require(!all.contains("protected"), "protected claim");
            require(!java.util.regex.Pattern.compile("\\bsafe\\b").matcher(all).find(),
                "bare safe wording: " + all);
        }
        require(Verdict.State.INPUT_UNAVAILABLE.label.equals("Input unavailable"), "label");
        require(Verdict.State.INSUFFICIENT_SPEECH.label.equals("Insufficient speech"), "label");
        require(Verdict.State.INCONCLUSIVE.label.equals("Inconclusive"), "label");
        require(Verdict.State.ASSESSED_WITHOUT_INDICATORS.label.equals("Assessed without indicators"), "label");
        require(Verdict.State.SUSPICIOUS_EVIDENCE.label.equals("Suspicious evidence"), "label");
        require(Verdict.State.STRONG_FRAUD_EVIDENCE.label.equals("Strong fraud evidence"), "label");
    }

    private static void nullableScoresAndTextMapping() {
        Verdict noEvidence = Verdict.fromFinding(
            new Pressure.Finding(Pressure.Level.INCONCLUSIVE, EnumSet.noneOf(Pressure.Cue.class)),
            false, 0.0, "test-v1", Verdict.SourceType.TEXT, 1L);
        require(noEvidence.score == null, "missing evidence must not expose zero score");
        Verdict zeroEvidence = Verdict.fromFinding(
            new Pressure.Finding(Pressure.Level.INCONCLUSIVE, EnumSet.noneOf(Pressure.Cue.class)),
            true, 0.0, "test-v1", Verdict.SourceType.TEXT, 1L);
        require(zeroEvidence.score != null && zeroEvidence.score == 0.0, "finite score retained");
        Verdict nanScore = Verdict.fromFinding(
            new Pressure.Finding(Pressure.Level.INCONCLUSIVE, EnumSet.noneOf(Pressure.Cue.class)),
            true, Double.NaN, "test-v1", Verdict.SourceType.TEXT, 1L);
        require(nanScore.score == null, "NaN score must become null");

        IntentModel.Score limited = new IntentModel.Score(
            new Pressure.Finding(Pressure.Level.INCONCLUSIVE, EnumSet.of(Pressure.Cue.PAYMENT)),
            0.0, "text-v1", false);
        Verdict v = Verdict.fromText(limited, Verdict.SourceType.TEXT, 9L);
        require(v.state == Verdict.State.INCONCLUSIVE && v.score == null, "text limited evidence score");
        require(v.evidenceCodes.isEmpty(), "text limited leaked cues");
        require(v.modelVersion.equals("text-v1") && v.observedAtMillis == 9L, "text metadata");
        IntentModel.Score assessed = new IntentModel.Score(
            new Pressure.Finding(Pressure.Level.INCONCLUSIVE, EnumSet.noneOf(Pressure.Cue.class)),
            0.3, "text-v1", true);
        Verdict av = Verdict.fromText(assessed, Verdict.SourceType.TEXT, 10L);
        require(av.state == Verdict.State.ASSESSED_WITHOUT_INDICATORS && av.score == 0.3, "text assessed");
    }

    private static void audioResultMappingAndCoverage() {
        Detector.Result silent = new Detector.Result("", "", Float.NaN, 0,
            new IntentModel.Score(new Pressure.Finding(Pressure.Level.INCONCLUSIVE,
                EnumSet.noneOf(Pressure.Cue.class)), Double.NaN, "m1", false),
            false, false);
        Verdict insufficient = Verdict.fromResult(silent, Verdict.SourceType.SHARED_VOICE_NOTE,
            0.0, 8.0, 55L, 10L, 20L, Verdict.Coverage.full(8.0));
        require(insufficient.state == Verdict.State.INSUFFICIENT_SPEECH, "insufficient speech");
        require(insufficient.availability == Verdict.Availability.INSUFFICIENT_SPEECH, "insufficient availability");
        require(insufficient.score == null && insufficient.warningLevel == null, "insufficient null score");
        require(insufficient.audioQuality == Detector.Quality.INSUFFICIENT_AUDIO, "quality exposed");
        require(insufficient.windowStartSeconds == 0.0 && insufficient.windowEndSeconds == 8.0
            && insufficient.windowStartMillis == 10L && insufficient.windowEndMillis == 20L, "timestamps");
        require(insufficient.sourceType == Verdict.SourceType.SHARED_VOICE_NOTE, "source type");

        Detector.Result limited = new Detector.Result("Speech words", "hi", Float.NaN, 0,
            new IntentModel.Score(new Pressure.Finding(Pressure.Level.INCONCLUSIVE,
                EnumSet.of(Pressure.Cue.PAYMENT)), Double.NaN, "m2", false),
            false, true);
        Verdict inconclusive = Verdict.fromResult(limited, Verdict.SourceType.FILE,
            4.0, 12.0, 56L, null, null,
            Verdict.Coverage.partial(90.0, 64.0, true, false, 2,
                List.of(new Verdict.Interval(48.0, 52.0))));
        require(inconclusive.state == Verdict.State.INCONCLUSIVE, "limited evidence state");
        require(inconclusive.score == null, "limited risk NaN null");
        require(inconclusive.evidenceCodes.isEmpty(), "limited evidence cues leaked");
        require(inconclusive.languageEstimates.contains("hi"), "language estimates");
        require(inconclusive.modelVersion.equals("m2"), "model version");
        require(inconclusive.coverage.partial && inconclusive.coverage.cancelled
            && inconclusive.coverage.totalSeconds == 90.0 && inconclusive.coverage.checkedSeconds == 64.0
            && inconclusive.coverage.droppedWindows == 2, "coverage exposed");
        String line = Verdict.Copy.coverageLine(inconclusive);
        require(line.contains("Partial coverage") && line.contains("cancelled")
            && line.contains("2 analysis window"), "coverage copy");

        Detector.Result analyzed = new Detector.Result("Checked speech", "en", 0.42f, 1,
            new IntentModel.Score(new Pressure.Finding(Pressure.Level.INCONCLUSIVE,
                EnumSet.noneOf(Pressure.Cue.class)), 0.42, "m3", true),
            false, true);
        Verdict assessed = Verdict.fromResult(analyzed, Verdict.SourceType.REMOTE_AUDIO,
            null, null, 57L, null, null, Verdict.Coverage.unknown());
        require(assessed.state == Verdict.State.ASSESSED_WITHOUT_INDICATORS, "analyzed no indicators");
        require(assessed.score != null && assessed.score == 0.42, "analyzed score");
        require(!assessed.isRisk(), "no-indicator state cannot carry risk");
    }

    private static void retainedWarningsAndSessionEnd() {
        CallVerdictLog log = new CallVerdictLog();
        Verdict warning = Verdict.fromFinding(
            new Pressure.Finding(Pressure.Level.WARNING, EnumSet.of(Pressure.Cue.CREDENTIALS)),
            true, 0.9, "m1", Verdict.SourceType.SPEAKERPHONE_MICROPHONE, 0L);
        Verdict review = Verdict.fromFinding(
            new Pressure.Finding(Pressure.Level.REVIEW, EnumSet.of(Pressure.Cue.LINK)),
            true, 0.5, "m1", Verdict.SourceType.SPEAKERPHONE_MICROPHONE, 0L);
        Verdict unavailable = Verdict.inputUnavailable(Verdict.SourceType.SPEAKERPHONE_MICROPHONE,
            "microphone stalled", 0L, Verdict.Coverage.unknown());
        CallVerdictLog.Display first = log.present(warning, 1000L);
        require(first.rank() == 2 && !first.earlierWarningRetained, "first warning display");
        CallVerdictLog.Display repeat = log.present(warning, 2000L);
        require(log.retainedWarnings().size() == 1, "duplicate warning was not deduplicated");
        require(repeat.retainedTimestampMillis == 1000L, "first timestamp should be preserved");
        CallVerdictLog.Display lower = log.present(review, 3000L);
        require(lower.retained.state == warning.state && lower.retained.evidenceCodes.equals(warning.evidenceCodes) && lower.retainedTimestampMillis == 1000L && lower.current == review && lower.earlierWarningRetained,
            "warning must be retained over later review");
        require(lower.rank() == 2 && lower.title().equals("Strong fraud evidence"), "retained title");
        String detail = lower.detail();
        require(detail.contains("Earlier in this call at") && detail.contains("Strong fraud evidence"),
            "retained line missing timestamp");
        require(detail.contains("Current check: Suspicious evidence"), "current state must stay visible");
        CallVerdictLog.Display gone = log.present(unavailable, 4000L);
        require(gone.retained == lower.retained && gone.current == unavailable && gone.earlierWarningRetained,
            "warning must be retained over unavailable input");
        require(gone.detail().contains("Current check: Input unavailable")
            && gone.detail().contains("Some or all audio was not checked"), "unavailable state hidden");
        log.markGap();
        require(log.gapCount() == 1, "coverage gap count");
        log.end();
        require(log.current() == null && log.retainedWarning() == null
            && log.retainedWarnings().isEmpty() && log.gapCount() == 0,
            "session end did not clear retained verdict references");
        CallVerdictLog.Display afterEnd = log.present(unavailable, 5000L);
        require(afterEnd.retained == null && afterEnd.current == unavailable
            && afterEnd.title().equals("Input unavailable"), "new session inherited old warning");
        CallVerdictLog.Display riskAgain = log.present(review, 6000L);
        require(riskAgain.retained == null && riskAgain.current == review && riskAgain.rank() == 1,
            "new session retained stale warning");
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
