package org.saath.app;

import java.util.Collections;
import java.util.Set;
import org.saath.detector.Pressure;
import org.saath.detector.Verdict;

/** Legacy result copy adapter. All wording now comes from the central shared verdict contract. */
enum ResultGuidance {
    WARNING(Verdict.fromRank(2, true, Verdict.SourceType.TEXT, 0L)),
    REVIEW(Verdict.fromRank(1, true, Verdict.SourceType.TEXT, 0L)),
    INCONCLUSIVE(Verdict.fromRank(0, false, Verdict.SourceType.TEXT, 0L));

    static final String VERIFY = Verdict.Copy.nextStep(Collections.<Pressure.Cue>emptySet());

    static String nextStep(Set<Pressure.Cue> cues) {
        return Verdict.Copy.nextStep(cues);
    }

    final String title;
    final String action;

    ResultGuidance(Verdict verdict) {
        this.title = Verdict.Copy.title(verdict);
        String sharedAction = Verdict.Copy.action(verdict);
        this.action = sharedAction.isEmpty() ? Verdict.Copy.detail(verdict) : sharedAction;
    }

    static ResultGuidance forLevel(Pressure.Level level) {
        switch (level) {
            case WARNING: return WARNING;
            case REVIEW: return REVIEW;
            default: return INCONCLUSIVE;
        }
    }
}
