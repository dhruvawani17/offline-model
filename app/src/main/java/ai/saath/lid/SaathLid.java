package ai.saath.lid;

import ai.onnxruntime.*;
import java.io.*;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Java adaptation of SaathLidAndroid. Input is normalized mono 16 kHz audio. */
public final class SaathLid implements AutoCloseable {
    public static final String MODEL = "lid/lid-ecapa-voxlingua107.int8.onnx";
    public static final String LABELS = "lid/lid-labels.txt";
    private static final int RATE = 16000;
    private static final int WINDOW = RATE * 8;
    private final List<String> labels = new ArrayList<>();
    private final OrtEnvironment env = OrtEnvironment.getEnvironment();
    private final OrtSession session;
    private boolean closed;

    public SaathLid(ByteBuffer model, InputStream codes) throws IOException, OrtException {
        BufferedReader reader = new BufferedReader(new InputStreamReader(codes, StandardCharsets.UTF_8));
        for (String line; (line = reader.readLine()) != null;) {
            String code = line.trim();
            if (!code.matches("[a-z]{2,3}") || labels.contains(code))
                throw new IOException("Invalid language label");
            labels.add(code);
        }
        if (labels.size() != 107) throw new IOException("Incomplete language labels");
        try (OrtSession.SessionOptions opts = new OrtSession.SessionOptions()) {
            opts.setIntraOpNumThreads(2);
            session = env.createSession(model, opts);
        }
    }

    /** Reject short, constant, invalid and mostly silent tails before loading weights. */
    public static boolean usable(float[] pcm) {
        if (pcm.length < RATE * 2) return false;
        int active = 0;
        for (int i = Math.max(0, pcm.length - WINDOW); i < pcm.length;) {
            int count = Math.min(320, pcm.length - i);
            double sum = 0, squares = 0;
            for (int j = i; j < i + count; j++) {
                float v = pcm[j];
                if (!Float.isFinite(v) || Math.abs(v) > 1.001f) return false;
                sum += v;
                squares += v * v;
            }
            // Validate the entire inference tail, but count only complete activity frames.
            if (count == 320 && squares - sum * sum / 320 > 320 * 0.006 * 0.006) active++;
            i += count;
        }
        return active >= 35;
    }

    public static final class Candidate {
        public final String code;
        public final double score;
        Candidate(String code, double score) { this.code = code; this.score = score; }
    }

    /** Raw rankings are uncalibrated and must never determine fraud risk. */
    public synchronized List<Candidate> rank(float[] pcm) throws OrtException {
        if (closed) throw new IllegalStateException("Language session closed");
        if (!usable(pcm)) return Collections.emptyList();
        int n = Math.min(WINDOW, pcm.length);
        FloatBuffer tail = FloatBuffer.wrap(pcm, pcm.length - n, n).slice();
        try (OnnxTensor input = OnnxTensor.createTensor(env, tail, new long[]{1, n});
             OrtSession.Result result = session.run(Collections.singletonMap("wav", input))) {
            float[][] scores = (float[][]) result.get(0).getValue();
            if (scores.length != 1 || scores[0].length != labels.size())
                throw new IllegalStateException("Unexpected language output");
            List<Candidate> ranked = new ArrayList<>(labels.size());
            double total = 0;
            for (int i = 0; i < labels.size(); i++) {
                double score = Math.exp(scores[0][i]);
                total += score;
                ranked.add(new Candidate(labels.get(i), score));
            }
            if (!(total >= 0.99 && total <= 1.01)) throw new IllegalStateException("Invalid scores");
            ranked.sort((a,b) -> Double.compare(b.score, a.score));
            return ranked;
        }
    }

    @Override public synchronized void close() throws OrtException {
        if (!closed) { closed = true; session.close(); }
    }
}
