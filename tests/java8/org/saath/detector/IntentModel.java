package org.saath.detector;

/** Minimal compile-time double for Java 8 host tests; not packaged in the app or SDK. */
public final class IntentModel {
    public static final class Score {
        public final Pressure.Finding finding;
        public final double risk;
        public final String version;
        public final boolean enoughEvidence;

        public Score(Pressure.Finding finding, double risk, String version, boolean enoughEvidence) {
            this.finding = finding;
            this.risk = risk;
            this.version = version == null ? "" : version;
            this.enoughEvidence = enoughEvidence;
        }
    }
}
