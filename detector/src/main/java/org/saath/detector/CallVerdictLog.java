package org.saath.detector;

import java.util.*;
import java.util.function.LongSupplier;

/**
 * Per-call presentation memory. Keeps earlier supported warnings with timestamps
 * while making the latest state visible separately, and clears every reference
 * when the call session ends. Never stores audio or full transcripts.
 */
public final class CallVerdictLog {
    public static final class TimedVerdict {
        public final Verdict verdict;
        public final long timestampMillis;
        private TimedVerdict(Verdict verdict, long timestampMillis) {
            this.verdict = verdict;
            this.timestampMillis = timestampMillis;
        }
    }

    private final LongSupplier clock;
    private Verdict current;
    private final List<TimedVerdict> warnings = new ArrayList<>();
    private int gapCount;

    public CallVerdictLog() { this(System::currentTimeMillis); }
    public CallVerdictLog(LongSupplier clock) { this.clock = Objects.requireNonNull(clock); }

    /** Record the latest verdict and return a display snapshot for it. */
    public synchronized Display present(Verdict verdict) {
        return present(verdict, clock.getAsLong());
    }

    public synchronized Display present(Verdict verdict, long timestampMillis) {
        // Never retain a transcript or audio reference in per-call presentation memory.
        Verdict bounded = verdict == null ? null : verdict.withoutTranscript();
        current = bounded;
        if (bounded != null && bounded.isRisk()) {
            // Overlapping analysis windows repeat the same speech and evidence.
            // Merge overlapping evidence into one supported warning while keeping
            // its first recorded timestamp instead of stacking duplicate advice.
            int match = -1;
            for (int i = 0; i < warnings.size(); i++) {
                TimedVerdict existing = warnings.get(i);
                if (existing.verdict.state != bounded.state) continue;
                if (overlaps(existing.verdict.evidenceCodes, bounded.evidenceCodes)) {
                    match = i;
                    break;
                }
            }
            if (match >= 0) {
                TimedVerdict existing = warnings.remove(match);
                Set<String> merged = new LinkedHashSet<>(existing.verdict.evidenceCodes);
                merged.addAll(bounded.evidenceCodes);
                Verdict updated = existing.verdict.withCoverageAndEvidence(bounded.coverage, merged);
                current = updated;
                warnings.add(match, new TimedVerdict(updated, existing.timestampMillis));
            } else if (warnings.size() < 32) {
                warnings.add(new TimedVerdict(bounded, timestampMillis));
            }
            // Keep the strongest supported warning and its first recorded time.
            int keep = 0;
            for (int i = 1; i < warnings.size(); i++)
                if (warnings.get(i).verdict.rank() > warnings.get(keep).verdict.rank()) keep = i;
            if (keep != 0) {
                TimedVerdict strongest = warnings.get(keep);
                warnings.remove(keep);
                warnings.add(0, strongest);
            }
        }
        return snapshot();
    }

    private static boolean overlaps(Set<String> a, Set<String> b) {
        if (a.isEmpty() || b.isEmpty()) return true;
        for (String code : a) if (b.contains(code)) return true;
        return false;
    }

    public synchronized void markGap() { gapCount++; }

    public synchronized int gapCount() { return gapCount; }

    public synchronized Verdict current() { return current; }

    public synchronized Verdict retainedWarning() {
        return warnings.isEmpty() ? null : warnings.get(0).verdict;
    }

    public synchronized long retainedTimestampMillis() {
        return warnings.isEmpty() ? 0L : warnings.get(0).timestampMillis;
    }

    public synchronized List<TimedVerdict> retainedWarnings() {
        return Collections.unmodifiableList(new ArrayList<>(warnings));
    }

    /** True when an earlier supported warning must remain visible over the current lower state. */
    public synchronized boolean hasRetainedWarning() {
        if (warnings.isEmpty()) return false;
        Verdict retained = warnings.get(0).verdict;
        return current == null || retained.rank() > current.rank();
    }

    public synchronized int severity() {
        Verdict retained = retainedWarning();
        if (retained != null && (current == null || retained.rank() >= current.rank())) return retained.rank();
        return current == null ? 0 : current.rank();
    }

    public synchronized Display snapshot() {
        Verdict retained = retainedWarning();
        long at = retainedTimestampMillis();
        // A current warning is not "earlier"; its timestamp is still exposed on the Display.
        if (retained != null && current != null && current.isRisk()
                && current.rank() >= retained.rank() && current.state == retained.state
                && current.evidenceCodes.equals(retained.evidenceCodes)) {
            return new Display(current, null, at, false, gapCount);
        }
        boolean earlier = retained != null && (current == null || retained.rank() > current.rank()
                || !current.isRisk() || current.state != retained.state
                || !current.evidenceCodes.equals(retained.evidenceCodes));
        return new Display(current, earlier ? retained : null, at, earlier, gapCount);
    }

    /** End of call session: drop all verdict, warning and coverage references. */
    public synchronized void end() {
        current = null;
        warnings.clear();
        gapCount = 0;
    }

    /** Immutable UI snapshot with the current state kept distinct from an earlier warning. */
    public static final class Display {
        public final Verdict current;
        public final Verdict retained;
        public final long retainedTimestampMillis;
        public final boolean earlierWarningRetained;
        public final int gaps;

        private Display(Verdict current, Verdict retained, long retainedTimestampMillis,
                        boolean earlierWarningRetained, int gaps) {
            this.current = current;
            this.retained = retained;
            this.retainedTimestampMillis = retainedTimestampMillis;
            this.earlierWarningRetained = earlierWarningRetained;
            this.gaps = gaps;
        }

        public int rank() { return retained != null ? retained.rank() : current == null ? 0 : current.rank(); }

        public String title() {
            if (retained != null) return Verdict.Copy.title(retained);
            return Verdict.Copy.title(current);
        }

        public String detail() {
            if (retained != null) {
                String line = Verdict.Copy.detail(retained);
                String action = Verdict.Copy.action(retained);
                if (!action.isEmpty()) line += " " + action;
                if (earlierWarningRetained) {
                    line = Verdict.Copy.retainedLine(retained, retainedTimestampMillis) + "\n" + line;
                    String currentTitle = Verdict.Copy.title(current);
                    String currentLine = Verdict.Copy.detail(current);
                    if (current != null && !currentTitle.equals(Verdict.Copy.title(retained)))
                        line += "\nCurrent check: " + currentTitle + " — " + currentLine;
                }
                return line;
            }
            if (current == null) return Verdict.Copy.detail(null);
            String detail = Verdict.Copy.detail(current);
            String action = Verdict.Copy.action(current);
            return action.isEmpty() ? detail : detail + " " + action;
        }

        public String retainedLine() {
            return retained == null || !earlierWarningRetained ? ""
                : Verdict.Copy.retainedLine(retained, retainedTimestampMillis);
        }
    }
}
