package org.saath.detector;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Minimal compile-time double for Java 8 host tests of the shared verdict
 * contract and presentation adapters. It is never packaged in the APK/AAR and
 * never used in place of the real detector outside host unit tests.
 */
public final class Detector {
    public enum Quality { INSUFFICIENT_AUDIO, NO_TRANSCRIPT, LIMITED_EVIDENCE, ANALYZED }

    public static final class Result {
        public final Pressure.Finding finding;
        public final String language, transcript, modelVersion;
        public final Set<String> languages;
        public final Quality quality;
        public final double risk;
        public final boolean translationReview;

        Result(String text, String lang, float margin, int n, IntentModel.Score score,
               boolean context, boolean audible) {
            this(text, lang, margin, n, score, context, audible, "");
        }

        Result(String text, String lang, float margin, int n, IntentModel.Score score,
               boolean context, boolean audible, String fallback) {
            transcript = text == null ? "" : text;
            language = lang == null ? "" : lang;
            modelVersion = score.version == null ? "" : score.version;
            risk = score.enoughEvidence ? score.risk : Double.NaN;
            finding = score.finding;
            translationReview = fallback != null && !fallback.isEmpty();
            Set<String> ids = new LinkedHashSet<String>();
            if (!language.isEmpty()) {
                if (language.equals("hi-en")) {
                    ids.add("hi");
                    ids.add("en");
                } else {
                    ids.add(language);
                }
            }
            languages = Collections.unmodifiableSet(ids);
            quality = !audible ? Quality.INSUFFICIENT_AUDIO
                : transcript.isEmpty() ? Quality.NO_TRANSCRIPT
                : score.enoughEvidence ? Quality.ANALYZED : Quality.LIMITED_EVIDENCE;
        }
    }
}
