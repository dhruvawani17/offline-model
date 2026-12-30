package org.saath.detector;

import java.util.*;

/**
 * Immutable result contract shared by the app, Saath Talk, SDK hosts and samples.
 *
 * <p>Analysis availability is modelled separately from risk. A result that was not
 * analysed has a {@code null} score, never a zero risk score. Evidence codes are
 * only exposed for supported review/warning findings; inconclusive or unavailable
 * input never turns leftover rule cues into advice. Instances contain no audio and
 * are bounded to the metadata needed to present one check.</p>
 */
public final class Verdict {
    /** Short machine-stable reasons for presentation copy; never user input. */
    public static final String REASON_STALLED = "input stalled";
    public static final String REASON_SILENCED = "framework silenced";
    public static final String REASON_ROUTE_CHANGED = "microphone route changed";
    public static final String REASON_PERMISSION_REVOKED = "microphone permission revoked";
    public static final String REASON_CANCELLED = "check cancelled";
    public static final String REASON_ANALYSIS_UNAVAILABLE = "analysis unavailable";
    public static final String REASON_CAPTURE_FAILED = "capture failed";

    /** Stable user-facing state names. Keep the exact labels across all hosts. */
    public enum State {
        INPUT_UNAVAILABLE("Input unavailable"),
        INSUFFICIENT_SPEECH("Insufficient speech"),
        INCONCLUSIVE("Inconclusive"),
        ASSESSED_WITHOUT_INDICATORS("Assessed without indicators"),
        SUSPICIOUS_EVIDENCE("Suspicious evidence"),
        STRONG_FRAUD_EVIDENCE("Strong fraud evidence");

        public final String label;
        State(String label) { this.label = label; }
    }

    /** Whether analysis ran at all, separately from the risk assessment. */
    public enum Availability { UNAVAILABLE, INSUFFICIENT_SPEECH, ABSTAINED, ANALYZED }

    /** Risk bands used for presentation. Only SUSPICIOUS/STRONG carry advice. */
    public enum Risk { NONE, CAUTION, HIGH }

    /** Where the checked input came from. Never conflate local mic input with remote audio. */
    public enum SourceType { TEXT, FILE, SHARED_VOICE_NOTE, SPEAKERPHONE_MICROPHONE, REMOTE_AUDIO, HOST_AUDIO }

    /** Half-open interval of unchecked source audio in seconds. */
    public static final class Interval {
        public final double startSeconds;
        public final double endSeconds;

        public Interval(double startSeconds, double endSeconds) {
            if (!(endSeconds >= startSeconds) || Double.isNaN(startSeconds) || Double.isNaN(endSeconds))
                throw new IllegalArgumentException("Invalid interval");
            this.startSeconds = startSeconds;
            this.endSeconds = endSeconds;
        }

        public double durationSeconds() { return endSeconds - startSeconds; }
        @Override public String toString() {
            return String.format(Locale.ROOT, "%.2f-%.2fs", startSeconds, endSeconds);
        }
        @Override public boolean equals(Object other) {
            if (!(other instanceof Interval)) return false;
            Interval that = (Interval) other;
            return Double.compare(startSeconds, that.startSeconds) == 0
                && Double.compare(endSeconds, that.endSeconds) == 0;
        }
        @Override public int hashCode() { return Objects.hash(startSeconds, endSeconds); }
    }

    /** What was actually checked, including partial or cancelled coverage. */
    public static final class Coverage {
        /** Total input seconds, or null when the host did not supply a duration (for example text). */
        public final Double totalSeconds;
        /** Seconds that reached a completed assessment, or null when unknown. */
        public final Double checkedSeconds;
        public final boolean partial;
        public final boolean truncated;
        public final boolean cancelled;
        public final int droppedWindows;
        public final List<Interval> droppedIntervals;

        public Coverage(Double totalSeconds, Double checkedSeconds, boolean partial,
                        boolean truncated, boolean cancelled, int droppedWindows,
                        List<Interval> droppedIntervals) {
            this.totalSeconds = totalSeconds;
            this.checkedSeconds = checkedSeconds;
            this.partial = partial;
            this.truncated = truncated;
            this.cancelled = cancelled;
            this.droppedWindows = droppedWindows;
            List<Interval> copy = droppedIntervals == null
                ? Collections.<Interval>emptyList()
                : new ArrayList<Interval>(droppedIntervals);
            this.droppedIntervals = Collections.unmodifiableList(copy);
        }

        public static Coverage unknown() {
            return new Coverage(null, null, false, false, false, 0, Collections.emptyList());
        }
        public static Coverage full(double seconds) {
            return new Coverage(seconds, seconds, false, false, false, 0, Collections.emptyList());
        }
        public static Coverage partial(double totalSeconds, double checkedSeconds, boolean cancelled,
                                       boolean truncated, int droppedWindows, List<Interval> intervals) {
            return new Coverage(totalSeconds, checkedSeconds, true, truncated, cancelled,
                droppedWindows, intervals);
        }
        /** Keep checked/dropped details but use a larger source duration, for example after a decoder cap. */
        public Coverage withTotal(double totalSeconds, boolean wasTruncated) {
            return new Coverage(totalSeconds, checkedSeconds, true, wasTruncated, cancelled,
                droppedWindows, droppedIntervals);
        }
        public Coverage withCancelled(boolean value) {
            return new Coverage(totalSeconds, checkedSeconds, partial || value, truncated, value,
                droppedWindows, droppedIntervals);
        }
    }

    public final State state;
    public final Availability availability;
    public final Risk risk;
    /** Null only when no analysis ran (input unavailable or insufficient speech). */
    public final Pressure.Level warningLevel;
    /** Uncalibrated model score when enough evidence was available; null otherwise. Never synthesized as zero. */
    public final Double score;
    /** Supported evidence codes only (empty for inconclusive/assessed/unavailable results). */
    public final Set<String> evidenceCodes;
    public final Set<String> languageEstimates;
    public final String modelVersion;
    public final Detector.Quality audioQuality;
    public final SourceType sourceType;
    public final long observedAtMillis;
    public final Double windowStartSeconds;
    public final Double windowEndSeconds;
    public final Long windowStartMillis;
    public final Long windowEndMillis;
    public final Coverage coverage;
    /** In-memory transcript for the current check only. Callers clear it when the check ends. */
    public final String transcript;
    /** Optional short unavailable reason; never user input. */
    public final String reason;

    private Verdict(State state, Availability availability, Risk risk, Pressure.Level warningLevel,
                    Double score, Set<String> evidenceCodes, Set<String> languageEstimates,
                    String modelVersion, Detector.Quality audioQuality, SourceType sourceType,
                    long observedAtMillis, Double windowStartSeconds, Double windowEndSeconds,
                    Long windowStartMillis, Long windowEndMillis, Coverage coverage,
                    String transcript, String reason) {
        this.state = Objects.requireNonNull(state);
        this.availability = Objects.requireNonNull(availability);
        this.risk = Objects.requireNonNull(risk);
        this.warningLevel = warningLevel;
        this.score = score;
        this.evidenceCodes = Collections.unmodifiableSet(new LinkedHashSet<>(evidenceCodes));
        this.languageEstimates = Collections.unmodifiableSet(new LinkedHashSet<>(languageEstimates));
        this.modelVersion = modelVersion == null ? "" : modelVersion;
        this.audioQuality = audioQuality;
        this.sourceType = Objects.requireNonNull(sourceType);
        this.observedAtMillis = observedAtMillis;
        this.windowStartSeconds = windowStartSeconds;
        this.windowEndSeconds = windowEndSeconds;
        this.windowStartMillis = windowStartMillis;
        this.windowEndMillis = windowEndMillis;
        this.coverage = coverage == null ? Coverage.unknown() : coverage;
        this.transcript = transcript == null ? "" : transcript;
        this.reason = reason == null ? "" : reason;
    }

    /** Copy with no transcript reference, for bounded per-call presentation memory. */
    public Verdict withoutTranscript() {
        if (transcript.isEmpty()) return this;
        return new Verdict(state, availability, risk, warningLevel, score, evidenceCodes,
            languageEstimates, modelVersion, audioQuality, sourceType, observedAtMillis,
            windowStartSeconds, windowEndSeconds, windowStartMillis, windowEndMillis,
            coverage, "", reason);
    }

    /** Copy with updated coverage metadata; the finding, state and nullable score are unchanged. */
    public Verdict withCoverage(Coverage newCoverage) {
        return withCoverageAndEvidence(newCoverage, evidenceCodes);
    }

    /**
     * Copy with updated coverage and supported evidence codes. Aggregators must
     * only pass evidence codes for a risk verdict; non-risk states keep no advice.
     */
    public Verdict withCoverageAndEvidence(Coverage newCoverage, Set<String> codes) {
        return new Verdict(state, availability, risk, warningLevel, score,
            codes == null ? evidenceCodes : codes, languageEstimates, modelVersion,
            audioQuality, sourceType, observedAtMillis, windowStartSeconds, windowEndSeconds,
            windowStartMillis, windowEndMillis, newCoverage == null ? coverage : newCoverage,
            transcript, reason);
    }

    public boolean isWarning() { return state == State.STRONG_FRAUD_EVIDENCE; }
    public boolean isCaution() { return state == State.SUSPICIOUS_EVIDENCE; }
    public boolean isRisk() { return risk != Risk.NONE; }
    public int rank() { return risk == Risk.HIGH ? 2 : risk == Risk.CAUTION ? 1 : 0; }

    public static Verdict inputUnavailable(SourceType source, String reason, long observedAtMillis,
                                           Coverage coverage) {
        return new Verdict(State.INPUT_UNAVAILABLE, Availability.UNAVAILABLE, Risk.NONE, null,
            null, Collections.emptySet(), Collections.emptySet(), "", null,
            source == null ? SourceType.HOST_AUDIO : source, observedAtMillis, null, null, null, null,
            coverage, "", reason);
    }

    public static Verdict insufficientSpeech(SourceType source, long observedAtMillis, Coverage coverage,
                                             String reason) {
        return insufficientSpeech(null, source, null, null, observedAtMillis, null, null, coverage, reason);
    }

    public static Verdict insufficientSpeech(Detector.Result result, SourceType source,
                                             Double startSeconds, Double endSeconds,
                                             long observedAtMillis, Long startMillis, Long endMillis,
                                             Coverage coverage, String reason) {
        return new Verdict(State.INSUFFICIENT_SPEECH, Availability.INSUFFICIENT_SPEECH, Risk.NONE, null,
            null, Collections.emptySet(),
            result == null ? Collections.emptySet() : result.languages,
            result == null ? "" : result.modelVersion, result == null ? null : result.quality,
            source, observedAtMillis, startSeconds, endSeconds, startMillis, endMillis, coverage,
            result == null ? "" : result.transcript, reason);
    }

    /** Legacy adapter for hosts that only retained a risk rank (0/1/2) without cues. */
    public static Verdict fromRank(int rank, boolean enoughEvidence, SourceType source,
                                   long observedAtMillis) {
        if (rank < 0 || rank > 2) throw new IllegalArgumentException("Unknown finding level");
        if (rank == 2) {
            return new Verdict(State.STRONG_FRAUD_EVIDENCE, Availability.ANALYZED, Risk.HIGH,
                Pressure.Level.WARNING, null, Collections.emptySet(), Collections.emptySet(), "", null,
                source == null ? SourceType.HOST_AUDIO : source, observedAtMillis,
                null, null, null, null, Coverage.unknown(), "", "");
        }
        if (rank == 1) {
            return new Verdict(State.SUSPICIOUS_EVIDENCE, Availability.ANALYZED, Risk.CAUTION,
                Pressure.Level.REVIEW, null, Collections.emptySet(), Collections.emptySet(), "", null,
                source == null ? SourceType.HOST_AUDIO : source, observedAtMillis,
                null, null, null, null, Coverage.unknown(), "", "");
        }
        if (enoughEvidence) {
            return new Verdict(State.ASSESSED_WITHOUT_INDICATORS, Availability.ANALYZED, Risk.NONE,
                Pressure.Level.INCONCLUSIVE, null, Collections.emptySet(), Collections.emptySet(), "", null,
                source == null ? SourceType.HOST_AUDIO : source, observedAtMillis,
                null, null, null, null, Coverage.unknown(), "", "");
        }
        return new Verdict(State.INCONCLUSIVE, Availability.ABSTAINED, Risk.NONE,
            Pressure.Level.INCONCLUSIVE, null, Collections.emptySet(), Collections.emptySet(), "", null,
            source == null ? SourceType.HOST_AUDIO : source, observedAtMillis,
            null, null, null, null, Coverage.unknown(), "", "");
    }

    /** Convert a detector window result without inventing a score for missing evidence. */
    public static Verdict fromResult(Detector.Result result, SourceType source,
                                     Double startSeconds, Double endSeconds,
                                     long observedAtMillis, Long startMillis, Long endMillis,
                                     Coverage coverage) {
        if (result == null) return inputUnavailable(source, "analysis unavailable", observedAtMillis, coverage);
        if (result.quality == Detector.Quality.INSUFFICIENT_AUDIO
                || result.quality == Detector.Quality.NO_TRANSCRIPT
                || result.transcript == null
                || result.transcript.trim().isEmpty()) {
            return insufficientSpeech(result, source, startSeconds, endSeconds, observedAtMillis,
                startMillis, endMillis, coverage, "");
        }
        Pressure.Level level = result.finding == null ? Pressure.Level.INCONCLUSIVE : result.finding.level;
        State state;
        Availability availability;
        Risk risk;
        Pressure.Level warningLevel;
        Set<String> codes = new LinkedHashSet<>();
        if (level == Pressure.Level.WARNING) {
            state = State.STRONG_FRAUD_EVIDENCE; availability = Availability.ANALYZED;
            risk = Risk.HIGH; warningLevel = Pressure.Level.WARNING;
            addCues(codes, result.finding);
        } else if (level == Pressure.Level.REVIEW) {
            state = State.SUSPICIOUS_EVIDENCE; availability = Availability.ANALYZED;
            risk = Risk.CAUTION; warningLevel = Pressure.Level.REVIEW;
            addCues(codes, result.finding);
        } else if (result.quality == Detector.Quality.ANALYZED) {
            state = State.ASSESSED_WITHOUT_INDICATORS; availability = Availability.ANALYZED;
            risk = Risk.NONE; warningLevel = Pressure.Level.INCONCLUSIVE;
        } else {
            state = State.INCONCLUSIVE; availability = Availability.ABSTAINED;
            risk = Risk.NONE; warningLevel = Pressure.Level.INCONCLUSIVE;
        }
        Double score = Double.isFinite(result.risk) ? result.risk : null;
        return new Verdict(state, availability, risk, warningLevel, score, codes,
            result.languages, result.modelVersion, result.quality, source,
            observedAtMillis, startSeconds, endSeconds, startMillis, endMillis, coverage,
            result.transcript, "");
    }

    /** Convert a text model result using the same states and nullable score rules. */
    public static Verdict fromText(IntentModel.Score result, SourceType source, long observedAtMillis) {
        if (result == null) return inputUnavailable(source, "analysis unavailable", observedAtMillis, Coverage.unknown());
        Pressure.Level level = result.finding == null ? Pressure.Level.INCONCLUSIVE : result.finding.level;
        State state;
        Availability availability;
        Risk risk;
        Pressure.Level warningLevel;
        Set<String> codes = new LinkedHashSet<>();
        if (level == Pressure.Level.WARNING) {
            state = State.STRONG_FRAUD_EVIDENCE; availability = Availability.ANALYZED;
            risk = Risk.HIGH; warningLevel = Pressure.Level.WARNING;
            addCues(codes, result.finding);
        } else if (level == Pressure.Level.REVIEW) {
            state = State.SUSPICIOUS_EVIDENCE; availability = Availability.ANALYZED;
            risk = Risk.CAUTION; warningLevel = Pressure.Level.REVIEW;
            addCues(codes, result.finding);
        } else if (result.enoughEvidence) {
            state = State.ASSESSED_WITHOUT_INDICATORS; availability = Availability.ANALYZED;
            risk = Risk.NONE; warningLevel = Pressure.Level.INCONCLUSIVE;
        } else {
            state = State.INCONCLUSIVE; availability = Availability.ABSTAINED;
            risk = Risk.NONE; warningLevel = Pressure.Level.INCONCLUSIVE;
        }
        Double score = result.enoughEvidence && Double.isFinite(result.risk) ? result.risk : null;
        return new Verdict(state, availability, risk, warningLevel, score, codes,
            Collections.emptySet(), result.version, null, source, observedAtMillis,
            null, null, null, null, Coverage.unknown(), "", "");
    }

    /**
     * Build a verdict for adapters and tests from a finding without audio metadata.
     * Unsupported/no-evidence findings keep an empty evidence-code set.
     */
    public static Verdict fromFinding(Pressure.Finding finding, boolean enoughEvidence,
                                      double score, String modelVersion, SourceType source,
                                      long observedAtMillis) {
        if (finding == null) return inputUnavailable(source, "analysis unavailable", observedAtMillis, Coverage.unknown());
        State state;
        Availability availability;
        Risk risk;
        Pressure.Level warningLevel;
        Set<String> codes = new LinkedHashSet<>();
        if (finding.level == Pressure.Level.WARNING) {
            state = State.STRONG_FRAUD_EVIDENCE; availability = Availability.ANALYZED;
            risk = Risk.HIGH; warningLevel = Pressure.Level.WARNING; addCues(codes, finding);
        } else if (finding.level == Pressure.Level.REVIEW) {
            state = State.SUSPICIOUS_EVIDENCE; availability = Availability.ANALYZED;
            risk = Risk.CAUTION; warningLevel = Pressure.Level.REVIEW; addCues(codes, finding);
        } else if (enoughEvidence) {
            state = State.ASSESSED_WITHOUT_INDICATORS; availability = Availability.ANALYZED;
            risk = Risk.NONE; warningLevel = Pressure.Level.INCONCLUSIVE;
        } else {
            state = State.INCONCLUSIVE; availability = Availability.ABSTAINED;
            risk = Risk.NONE; warningLevel = Pressure.Level.INCONCLUSIVE;
        }
        Double nullableScore = enoughEvidence && Double.isFinite(score) ? score : null;
        return new Verdict(state, availability, risk, warningLevel, nullableScore, codes,
            Collections.emptySet(), modelVersion, null, source, observedAtMillis,
            null, null, null, null, Coverage.unknown(), "", "");
    }

    private static void addCues(Set<String> codes, Pressure.Finding finding) {
        if (finding == null || finding.cues == null) return;
        for (Pressure.Cue cue : finding.cues) codes.add(cue.name());
    }

    /**
     * Combine window verdicts from one clip or call into a single display result.
     * Supported risk evidence from windows in the same state is merged; a later
     * inconclusive window can never erase an earlier supported warning. The
     * supplied coverage is attached to the winning verdict.
     */
    public static Verdict aggregate(List<Verdict> verdicts, SourceType fallbackSource,
                                    long observedAtMillis, Coverage coverage) {
        Verdict best = null;
        if (verdicts != null) {
            for (Verdict candidate : verdicts) {
                if (candidate != null && (best == null || priority(candidate) > priority(best)))
                    best = candidate;
            }
        }
        if (best == null) {
            return inputUnavailable(fallbackSource, REASON_ANALYSIS_UNAVAILABLE,
                observedAtMillis, coverage);
        }
        Set<String> codes = new LinkedHashSet<>();
        if (best.isRisk() && verdicts != null) {
            for (Verdict candidate : verdicts) {
                if (candidate != null && candidate.state == best.state)
                    codes.addAll(candidate.evidenceCodes);
            }
        }
        return best.withCoverageAndEvidence(coverage, codes);
    }

    private static int priority(Verdict verdict) {
        switch (verdict.state) {
            case STRONG_FRAUD_EVIDENCE: return 6;
            case SUSPICIOUS_EVIDENCE: return 5;
            case ASSESSED_WITHOUT_INDICATORS: return 4;
            case INCONCLUSIVE: return 3;
            case INSUFFICIENT_SPEECH: return 2;
            case INPUT_UNAVAILABLE:
            default: return 1;
        }
    }

    /** Presentation copy shared by app, Talk and SDK sample. Centralized so states cannot drift. */
    public static final class Copy {
        private Copy() {}

        public static String title(Verdict verdict) {
            return verdict == null ? State.INPUT_UNAVAILABLE.label : verdict.state.label;
        }

        public static String detail(Verdict verdict) {
            if (verdict == null) return "Some or all audio was not checked. Caller identity is unknown.";
            switch (verdict.state) {
                case INPUT_UNAVAILABLE:
                    String base = "Some or all audio was not checked. Caller identity is unknown.";
                    String extra = reasonDetail(verdict.reason);
                    return extra.isEmpty() ? base : base + " " + extra;
                case INSUFFICIENT_SPEECH:
                    return "There wasn't enough audible speech to check. Caller identity is unknown.";
                case INCONCLUSIVE:
                    return "Not enough evidence to check this. This check cannot confirm whether the request is legitimate.";
                case ASSESSED_WITHOUT_INDICATORS:
                    return "Checked the supplied input. No scam indicators were found. This check can miss scams and does not verify who is calling.";
                case SUSPICIOUS_EVIDENCE:
                    return "Pause and verify before acting. Use an official app or a number you already trust.";
                case STRONG_FRAUD_EVIDENCE:
                    return "Possible scam. Stop before you act and verify independently.";
                default:
                    return "";
            }
        }

        /** Extra explanatory line for an unavailable-input reason; empty for unknown reasons. */
        public static String reasonDetail(String reason) {
            if (reason == null) return "";
            switch (reason) {
                case REASON_STALLED:
                    return "No microphone data arrived for 3 seconds.";
                case REASON_SILENCED:
                    return "Android is silencing microphone input.";
                case REASON_ROUTE_CHANGED:
                    return "The microphone route changed; some audio may be missing.";
                case REASON_PERMISSION_REVOKED:
                    return "Microphone permission is no longer available.";
                case REASON_CANCELLED:
                    return "The check was cancelled before the end.";
                case REASON_ANALYSIS_UNAVAILABLE:
                    return "Local analysis could not finish.";
                case REASON_CAPTURE_FAILED:
                    return "Microphone capture stopped.";
                default:
                    return "";
            }
        }

        /** Empty unless a supported risk finding has matching evidence. Never advice for inconclusive input. */
        public static String action(Verdict verdict) {
            if (verdict == null || !verdict.isRisk()) return "";
            Set<Pressure.Cue> cues = new LinkedHashSet<>();
            for (String code : verdict.evidenceCodes) {
                try { cues.add(Pressure.Cue.valueOf(code)); } catch (IllegalArgumentException ignored) {}
            }
            if (cues.isEmpty()) return verdict.isWarning()
                ? "Stop before you act and verify independently."
                : "Pause before you act and verify independently.";
            return nextStep(cues);
        }

        /** Shared one-step action. Legacy ResultGuidance.nextStep delegates here. */
        public static String nextStep(Set<Pressure.Cue> cues) {
            if (cues == null) cues = Collections.emptySet();
            if (cues.contains(Pressure.Cue.CREDENTIALS))
                return "Don’t share the code. Contact the organisation through its official app or a number you already trust.";
            if (cues.contains(Pressure.Cue.COLLECT_REQUEST))
                return "Don’t approve the request. Open your UPI app directly and check who would receive the payment.";
            if (cues.contains(Pressure.Cue.INSTALL_APP) || cues.contains(Pressure.Cue.REMOTE_ACCESS))
                return "Don’t install the app or give anyone access to your screen. Contact the organisation through its official app.";
            if (cues.contains(Pressure.Cue.PAYMENT) || cues.contains(Pressure.Cue.JOB_FEE))
                return "Don’t pay yet. Verify the request through the official app or a number you already trust.";
            if (cues.contains(Pressure.Cue.LINK))
                return "Leave the link closed. Open the official app yourself to check the request.";
            if (cues.contains(Pressure.Cue.NEW_NUMBER))
                return "Call the person on the number you already know before acting.";
            return "Do not send money or share codes. Use an official app or a number you already trust.";
        }

        public static String evidenceLabel(String code) {
            try {
                switch (Pressure.Cue.valueOf(code)) {
                    case LANGUAGE_PATTERN: return "Experimental language check. Similar wording can occur in ordinary messages.";
                    case LINK: return "Link needs independent verification";
                    case JOB_FEE: return "Upfront fee connected to a job offer";
                    case MOVE_CHAT: return "Request to switch messaging apps";
                    case INSTALL_APP: return "App installation or APK link";
                    case COLLECT_REQUEST: return "Payment action presented as receiving money";
                    case PAYMENT: return "Money or payment";
                    case CREDENTIALS: return "Request for a private code";
                    case URGENCY: return "Time pressure";
                    case ISOLATION: return "Pressure to keep quiet or stay connected";
                    case EMERGENCY: return "Emergency claim";
                    case AUTHORITY: return "Reference to an authority";
                    case REMOTE_ACCESS: return "Request for device or screen access";
                    case NEW_NUMBER: return "Change of phone number";
                    default: return "";
                }
            } catch (IllegalArgumentException ignored) {
                return "";
            }
        }

        public static String sourceLabel(SourceType source) {
            if (source == null) return "Local checks only";
            switch (source) {
                case SPEAKERPHONE_MICROPHONE:
                    return "Speakerphone microphone input only. This does not prove what the other caller said or heard.";
                case REMOTE_AUDIO:
                    return "Remote audio supplied by the host. Caller identity is unverified.";
                case SHARED_VOICE_NOTE:
                    return "Shared voice note · Offline check";
                case FILE:
                    return "Selected audio · Offline check";
                case TEXT:
                    return "Local text check. Links were not opened or verified. No voice was analyzed.";
                case HOST_AUDIO:
                default:
                    return "Host-supplied audio · Offline check";
            }
        }

        public static String coverageLine(Verdict verdict) {
            if (verdict == null) return "";
            return coverageLine(verdict.coverage);
        }

        public static String coverageLine(Coverage c) {
            if (c == null) return "";
            if (c.totalSeconds != null && c.checkedSeconds != null && c.partial) {
                String line = c.truncated && c.checkedSeconds >= c.totalSeconds
                    ? String.format(Locale.ROOT, "Partial coverage: checked about %.1f seconds.", c.checkedSeconds)
                    : String.format(Locale.ROOT,
                        "Partial coverage: about %.1f of %.1f seconds was checked.", c.checkedSeconds, c.totalSeconds);
                if (c.cancelled) line += " The check was cancelled before the end.";
                if (c.truncated) line += " Remaining audio was not checked.";
                if (c.droppedWindows > 0) line += " " + c.droppedWindows + " analysis window(s) were dropped.";
                line += droppedIntervalsText(c.droppedIntervals);
                return line;
            }
            if (c.cancelled) {
                String line = "The check was cancelled before the end.";
                if (c.truncated) line += " Remaining audio was not checked.";
                if (c.droppedWindows > 0) line += " " + c.droppedWindows + " analysis window(s) were dropped.";
                return line + droppedIntervalsText(c.droppedIntervals);
            }
            if (c.truncated) return "Only part of the audio was checked." + droppedIntervalsText(c.droppedIntervals);
            if (c.droppedWindows > 0)
                return c.droppedWindows + " analysis window(s) were dropped." + droppedIntervalsText(c.droppedIntervals);
            if (c.totalSeconds != null && c.checkedSeconds != null) {
                return String.format(Locale.ROOT,
                    "Checked about %.1f seconds of supplied audio.", c.checkedSeconds)
                    + droppedIntervalsText(c.droppedIntervals);
            }
            return droppedIntervalsText(c.droppedIntervals).trim();
        }

        /** Human-readable position of a supported finding inside a clip, or empty for live/text checks. */
        public static String evidencePosition(Verdict verdict) {
            if (verdict == null || !verdict.isRisk() || verdict.windowStartSeconds == null) return "";
            double start = verdict.windowStartSeconds;
            double end = verdict.windowEndSeconds == null ? start : verdict.windowEndSeconds;
            return String.format(Locale.ROOT, "Evidence around %.1f–%.1f seconds in the supplied audio.",
                start, end);
        }

        private static String droppedIntervalsText(List<Interval> intervals) {
            if (intervals == null || intervals.isEmpty()) return "";
            StringBuilder out = new StringBuilder(" Unchecked audio: ");
            int limit = Math.min(intervals.size(), 4);
            for (int i = 0; i < limit; i++) {
                if (i > 0) out.append(", ");
                out.append(intervals.get(i));
            }
            if (intervals.size() > limit) out.append(" and ").append(intervals.size() - limit).append(" more");
            return out.append('.').toString();
        }

        /** Format a recorded warning timestamp without locale-dependent punctuation. */
        public static String timestamp(long millis) {
            java.time.LocalTime t = java.time.Instant.ofEpochMilli(millis)
                .atZone(java.time.ZoneId.systemDefault()).toLocalTime();
            return String.format(Locale.ROOT, "%02d:%02d:%02d", t.getHour(), t.getMinute(), t.getSecond());
        }

        /** A retained-warning line that keeps the first timestamp and stays separate from current state. */
        public static String retainedLine(Verdict retained, long timestampMillis) {
            if (retained == null) return "";
            return "Earlier in this call at " + timestamp(timestampMillis) + " · " + title(retained);
        }
    }
}
