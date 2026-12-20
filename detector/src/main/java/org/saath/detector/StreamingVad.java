package org.saath.detector;

import com.k2fsa.sherpa.onnx.*;
import java.util.*;

/**
 * Experimental streaming VAD wrapper over Sherpa-ONNX Silero VAD.
 * Evaluates 16 kHz mono float frames in 512-sample (32 ms) steps without
 * discarding partial frames across chunk boundaries.
 */
final class StreamingVad implements AutoCloseable {
    static final int FRAME = 512;
    private final Vad vad;
    private final float[] pending = new float[FRAME];
    private int pendingCount;
    private boolean speechSeen;
    private int segments;
    private boolean closed;

    StreamingVad(String modelPath, float threshold, float minSilenceSec, float minSpeechSec) {
        SileroVadModelConfig silero = new SileroVadModelConfig(
            Objects.requireNonNull(modelPath), threshold, minSilenceSec, minSpeechSec, FRAME, 30.0f);
        VadModelConfig cfg = new VadModelConfig(
            silero, new TenVadModelConfig(), Detector.RATE, 1, "cpu", false);
        this.vad = new Vad(null, cfg);
    }

    void accept(float[] samples, int offset, int length) {
        int end = offset + length;
        int pos = offset;
        while (pos < end) {
            int copy = Math.min(FRAME - pendingCount, end - pos);
            System.arraycopy(samples, pos, pending, pendingCount, copy);
            pendingCount += copy;
            pos += copy;
            if (pendingCount == FRAME) {
                vad.acceptWaveform(pending);
                if (vad.isSpeechDetected()) speechSeen = true;
                while (!vad.empty()) {
                    vad.pop();
                    segments++;
                    speechSeen = true;
                }
                pendingCount = 0;
            }
        }
    }

    boolean finishWindow() {
        if (pendingCount > 0) {
            Arrays.fill(pending, pendingCount, FRAME, 0f);
            vad.acceptWaveform(pending);
            if (vad.isSpeechDetected()) speechSeen = true;
            pendingCount = 0;
        }
        vad.flush();
        if (vad.isSpeechDetected()) speechSeen = true;
        while (!vad.empty()) {
            vad.pop();
            segments++;
            speechSeen = true;
        }
        return speechSeen || segments > 0;
    }

    int segments() { return segments; }

    void reset() {
        vad.reset();
        vad.clear();
        Arrays.fill(pending, 0f);
        pendingCount = 0;
        speechSeen = false;
        segments = 0;
    }

    @Override
    public void close() {
        if (!closed) {
            closed = true;
            vad.release();
        }
    }
}
