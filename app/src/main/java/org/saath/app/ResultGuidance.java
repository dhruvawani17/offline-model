package org.saath.app;

import org.saath.detector.Pressure;

/** Result copy only. Does not infer safety, identity, or a new verdict. */
enum ResultGuidance {
    WARNING("Possible scam", "Stop before you act."),
    REVIEW("Verify this request", "Pause before you act."),
    INCONCLUSIVE("Not enough evidence", "This check cannot tell if the request is safe.");

    static final String VERIFY = "Do not send money or share codes. Use an official app or call a number you already trust.";

    final String title;
    final String action;

    ResultGuidance(String title, String action) {
        this.title = title;
        this.action = action;
    }

    static ResultGuidance forLevel(Pressure.Level level) {
        switch (level) {
            case WARNING: return WARNING;
            case REVIEW: return REVIEW;
            default: return INCONCLUSIVE;
        }
    }
}
