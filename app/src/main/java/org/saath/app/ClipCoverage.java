package org.saath.app;

/**
 * Pure metadata calculation for a decoded audio clip. The checked duration is
 * what actually reached speech-rate analysis; the total comes from the media
 * header when present. Missing or contradictory headers stay conservative.
 */
final class ClipCoverage {
    static final double TOLERANCE_SECONDS = 0.05;

    private ClipCoverage() {}

    static final class Result {
        final double totalSeconds;
        final double checkedSeconds;
        final boolean truncated;

        Result(double totalSeconds, double checkedSeconds, boolean truncated) {
            this.totalSeconds = totalSeconds;
            this.checkedSeconds = checkedSeconds;
            this.truncated = truncated;
        }
    }

    static Result compute(double declaredSeconds, double checkedSeconds, int capSeconds,
                          int decodedFrames, int sampleRate) {
        double checked = Math.max(0d, Math.min(checkedSeconds, capSeconds));
        // A sample beyond the limit proves truncation even in the last codec
        // buffer and even when the duration tag is absent or understated.
        boolean discarded = decodedFrames > (long) sampleRate * capSeconds;
        double total = Double.isFinite(declaredSeconds) ? Math.max(declaredSeconds, checked) : checked;
        return new Result(total, checked, discarded || total > checked + TOLERANCE_SECONDS);
    }
}
