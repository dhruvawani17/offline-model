package org.saath.app;

import org.saath.detector.Detector;

/** Host test: compile with the app and detector classes, then run org.saath.app.AudioResultGuidanceTest. */
public final class AudioResultGuidanceTest {
    private static void contains(String expected,String actual){
        if(!actual.contains(expected))throw new AssertionError("Expected '"+expected+"' in '"+actual+"'");
    }

    public static void main(String[] args){
        // Files are streamed through multiple windows. The detector's single
        // inference limit is independent of the two-minute file limit.
        contains("after 120 seconds was not checked",AudioResultGuidance.CLIP_LIMIT);
        contains("what was said before it",AudioResultGuidance.CLIP_LIMIT);
        contains("wasn't enough audible speech",AudioResultGuidance.recovery(Detector.Quality.INSUFFICIENT_AUDIO));
        contains("couldn't transcribe",AudioResultGuidance.recovery(Detector.Quality.NO_TRANSCRIPT));
        contains("selected speech language",AudioResultGuidance.recovery(Detector.Quality.NO_TRANSCRIPT));
        contains("limited evidence",AudioResultGuidance.recovery(Detector.Quality.LIMITED_EVIDENCE));
        if(!AudioResultGuidance.recovery(Detector.Quality.ANALYZED).isEmpty())
            throw new AssertionError("Analyzed audio must not display an evidence failure");
        contains("level was very high",AudioResultGuidance.recordingQuality(true));
        contains("level was low",AudioResultGuidance.recordingQuality(false));
        System.out.println("9 audio recovery checks passed");
    }
}
