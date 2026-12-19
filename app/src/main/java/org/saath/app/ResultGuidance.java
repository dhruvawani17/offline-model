package org.saath.app;

import org.saath.detector.Pressure;

/** Result copy only. Does not infer safety, identity, or a new verdict. */
enum ResultGuidance {
    WARNING("Possible scam", "Stop before you act."),
    REVIEW("Verify this request", "Pause before you act."),
    INCONCLUSIVE("Not enough evidence", "This check cannot tell if the request is safe.");

    static final String VERIFY = "Do not send money or share codes. Use an official app or call a number you already trust.";

    static String nextStep(java.util.Set<Pressure.Cue> cues) {
        // One safe action first. The other observed signs remain visible beneath it.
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
        return VERIFY;
    }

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
