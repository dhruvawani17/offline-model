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

    static Result compute(double declaredSeconds, double checkedSeconds, double capSeconds,
                          boolean capReached, boolean endOfStream) {
        double checked = Math.max(0d, Math.min(checkedSeconds, Math.max(0d, capSeconds)));
        double total;
        boolean truncated;
        if (declaredSeconds > 0d && Double.isFinite(declaredSeconds)) {
            total = Math.max(declaredSeconds, checked);
            truncated = total > checked + TOLERANCE_SECONDS;
        } else if (capReached && !endOfStream) {
            // The decoder hit its defensive cap without seeing end-of-stream.
            total = checked;
            truncated = true;
        } else {
            total = checked;
            truncated = false;
        }
        return new Result(total, checked, truncated);
    }
}
