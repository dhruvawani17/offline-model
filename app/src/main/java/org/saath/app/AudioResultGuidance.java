package org.saath.app;

import android.content.res.AssetManager;
import org.saath.detector.Detector;
import org.saath.detector.Verdict;

/** Audio coverage and recovery copy; never overrides the detector's warning level. */
final class AudioResultGuidance {
    static final int CLIP_LIMIT_SECONDS = 120;
    static final String CLIP_LIMIT =
        "Audio after " + CLIP_LIMIT_SECONDS + " seconds was not checked. " +
        "For a later request, choose a short excerpt that includes what was said before it.";

    private AudioResultGuidance(){}

    static String recovery(Detector.Quality quality){
        switch(quality){
            case INSUFFICIENT_AUDIO:
                return "There wasn't enough audible speech to check. Try a clearer excerpt that includes the request.";
            case NO_TRANSCRIPT:
                return "Saath couldn't transcribe the speech. Check the selected speech language or try a clearer excerpt.";
            case LIMITED_EVIDENCE:
                return "The recognized words gave limited evidence. Check the transcript and the selected speech language.";
            default:
                return "";
        }
    }

    static String recordingQuality(boolean clipped){
        return clipped ? "The recording level was very high. If words are distorted, try a clearer copy."
            : "The speech level was low. If words are hard to hear, try a clearer copy.";
    }
}
