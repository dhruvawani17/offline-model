package org.saath.app;

import java.util.HashSet;
import java.util.Set;
import org.saath.detector.Pressure;

public final class ResultGuidanceTest {
    public static void main(String[] args) {
        check(Pressure.Level.WARNING, ResultGuidance.WARNING, "Possible scam", "Stop");
        check(Pressure.Level.REVIEW, ResultGuidance.REVIEW, "Verify this request", "Pause");
        check(Pressure.Level.INCONCLUSIVE, ResultGuidance.INCONCLUSIVE, "Not enough evidence",
            "cannot tell if the request is safe");

        Set<String> titles = new HashSet<>();
        for (Pressure.Level level : Pressure.Level.values()) {
            if (!titles.add(ResultGuidance.forLevel(level).title)) {
                throw new AssertionError("Results must not rely on tint to distinguish levels");
            }
        }
        for (String cue : new String[]{"Do not send money", "share codes", "official app", "number you already trust"}) {
            if (!ResultGuidance.VERIFY.contains(cue)) {
                throw new AssertionError("Missing next step: " + cue);
            }
        }
        System.out.println(titles.size() + " distinct result statuses and their protective action passed");
    }

    private static void check(Pressure.Level level, ResultGuidance expected, String title, String actionCue) {
        ResultGuidance actual = ResultGuidance.forLevel(level);
        if (actual != expected || !actual.title.equals(title) || !actual.action.contains(actionCue)) {
            throw new AssertionError("Unexpected result guidance for " + level);
        }
    }
}
