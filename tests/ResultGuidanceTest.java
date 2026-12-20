package org.saath.app;

import java.util.HashSet;
import java.util.Set;
import org.saath.detector.Pressure;

public final class ResultGuidanceTest {
    public static void main(String[] args) {
        check(Pressure.Level.WARNING, ResultGuidance.WARNING, "Strong fraud evidence", "Stop");
        check(Pressure.Level.REVIEW, ResultGuidance.REVIEW, "Suspicious evidence", "Pause");
        check(Pressure.Level.INCONCLUSIVE, ResultGuidance.INCONCLUSIVE, "Inconclusive",
            "Not enough evidence");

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
        next("Don’t share the code", Pressure.Cue.CREDENTIALS, Pressure.Cue.PAYMENT);
        next("Don’t approve the request", Pressure.Cue.COLLECT_REQUEST, Pressure.Cue.LINK);
        next("Don’t install the app", Pressure.Cue.INSTALL_APP, Pressure.Cue.LINK);
        next("Don’t pay yet", Pressure.Cue.PAYMENT, Pressure.Cue.LINK);
        next("Don’t pay yet", Pressure.Cue.JOB_FEE);
        next("Leave the link closed", Pressure.Cue.LINK);
        next("Call the person on the number you already know", Pressure.Cue.NEW_NUMBER);
        next("Do not send money");
        for (Pressure.Level level : Pressure.Level.values()) {
            ResultGuidance guidance = ResultGuidance.forLevel(level);
            String copy = (guidance.title + " " + guidance.action).toLowerCase();
            for (String forbidden : new String[]{"verified caller", "protected"}) {
                if (copy.contains(forbidden))
                    throw new AssertionError("Unsafe legacy guidance word: " + forbidden);
            }
            if (java.util.regex.Pattern.compile("\\bsafe\\b").matcher(copy).find())
                throw new AssertionError("Bare safe word in guidance: " + copy);
        }
        if (!ResultGuidance.INCONCLUSIVE.action.toLowerCase().contains("cannot confirm"))
            throw new AssertionError("Inconclusive guidance must not give payment advice");
        System.out.println(titles.size() + " distinct result statuses and their protective action passed");
    }

    private static void next(String expected, Pressure.Cue... cues) {
        java.util.EnumSet<Pressure.Cue> set = java.util.EnumSet.noneOf(Pressure.Cue.class);
        java.util.Collections.addAll(set,cues);
        if (!ResultGuidance.nextStep(set).startsWith(expected))
            throw new AssertionError("Unexpected first step for " + set);
    }

    private static void check(Pressure.Level level, ResultGuidance expected, String title, String actionCue) {
        ResultGuidance actual = ResultGuidance.forLevel(level);
        if (actual != expected || !actual.title.equals(title) || !actual.action.contains(actionCue)) {
            throw new AssertionError("Unexpected result guidance for " + level + ": " + actual.title + " / " + actual.action);
        }
    }
}
