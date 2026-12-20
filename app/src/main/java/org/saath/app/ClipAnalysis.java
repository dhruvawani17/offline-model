package org.saath.app;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;
import org.saath.detector.CallSession;
import org.saath.detector.Detector;
import org.saath.detector.Verdict;

/**
 * Feeds a decoded local clip through the same bounded eight-second/four-second
 * windowing as a live session. Never sends more than one window's PCM to the
 * detector at a time, and merges overlapping evidence without losing a later
 * cue. All work is local and synchronous from the caller's worker thread.
 */
final class ClipAnalysis {
    private static final int STEP = 4 * Detector.RATE;

    private ClipAnalysis() {}

    static final class Outcome {
        final Verdict verdict;
        final Detector.Result strongest;
        final Verdict.Coverage coverage;

        Outcome(Verdict verdict, Detector.Result strongest, Verdict.Coverage coverage) {
            this.verdict = verdict;
            this.strongest = strongest;
            this.coverage = coverage;
        }
    }

    static Outcome run(Detector detector, float[] pcm, Verdict.SourceType source, BooleanSupplier stop)
            throws Exception {
        return run(detector, pcm, source, stop, -1d, false);
    }

    static Outcome run(Detector detector, float[] pcm, Verdict.SourceType source, BooleanSupplier stop,
                       double declaredTotalSeconds, boolean decodeTruncated) throws Exception {
        final List<Verdict> verdicts = Collections.synchronizedList(new ArrayList<Verdict>());
        final List<Detector.Result> results = Collections.synchronizedList(new ArrayList<Detector.Result>());
        final AtomicInteger failures = new AtomicInteger();
        Verdict.Coverage coverage;
        try (CallSession session = new CallSession(detector, result -> {
            verdicts.add(Verdict.fromResult(result, source, null, null,
                System.currentTimeMillis(), null, null, Verdict.Coverage.unknown()));
            results.add(result);
        }, failures::incrementAndGet)) {
            int offset = 0;
            while (offset < pcm.length) {
                if (stop.getAsBoolean()) break;
                int length = Math.min(STEP, pcm.length - offset);
                short[] chunk = new short[length];
                try {
                    for (int i = 0; i < length; i++) {
                        float sample = Math.max(-1f, Math.min(1f, pcm[offset + i]));
                        chunk[i] = (short) Math.round(sample * 32767f);
                    }
                    // The queue is drained after every chunk; a false return is still
                    // represented in coverage as a dropped analysis window.
                    session.offer(chunk, length);
                } finally {
                    java.util.Arrays.fill(chunk, (short) 0);
                }
                offset += length;
                session.awaitIdle();
            }
            session.finishInput();
            coverage = session.coverage(stop.getAsBoolean());
        }
        if (declaredTotalSeconds > 0d
                && (coverage.totalSeconds == null || declaredTotalSeconds > coverage.totalSeconds + 0.05d)) {
            coverage = coverage.withTotal(declaredTotalSeconds, decodeTruncated);
        } else if (decodeTruncated) {
            coverage = new Verdict.Coverage(coverage.totalSeconds, coverage.checkedSeconds,
                true, true, coverage.cancelled, coverage.droppedWindows, coverage.droppedIntervals);
        }
        Verdict combined = Verdict.aggregate(verdicts, source, System.currentTimeMillis(), coverage);
        Detector.Result strongest = null;
        synchronized (verdicts) {
            for (int i = 0; i < verdicts.size() && i < results.size(); i++) {
                Verdict candidate = verdicts.get(i);
                if (candidate.state == combined.state) {
                    strongest = results.get(i);
                    break;
                }
            }
            if (strongest == null && !results.isEmpty()) strongest = results.get(0);
        }
        return new Outcome(combined, strongest, coverage);
    }
}
