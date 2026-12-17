package org.saath.detector;

import com.k2fsa.sherpa.onnx.*;
import java.io.*;
import java.nio.*;
import java.nio.file.*;
import java.util.*;
import java.util.stream.Stream;

/**
 * Stage 27 host-only synthetic comparison.
 * Streams 20 s calls through a pinned Zipformer2 CTC recognizer in fixed
 * chunks and compares against the Stage 26 lean path on the same host,
 * policy, classifier and fixtures. No Android, real-call or network claims.
 * Writes local TSV files under the requested output directory.
 *
 * Arguments:
 *   <v25-work> <streaming-model> <signed-pack> <output-dir>
 *   [chunk-ms] [input-dir] [manifest]
 *
 * The optional manifest has three tab-separated columns:
 *   clip-name  label(0|1)  cue-ms
 * Without it, the 20 frozen Stage 25 fixtures are used with the cue at 8 s.
 */
public final class Stream27 {
    static final int RATE = 16000;
    static final int LENGTH = 20 * RATE;
    static final int SECOND_TURN = 8000;

    static final class Case {
        final Path file;
        final int label, cue;
        Case(Path file, int label, int cue) { this.file = file; this.label = label; this.cue = cue; }
    }

    static String clean(String s) {
        return s.replace('\t', ' ').replace('\r', ' ').replace('\n', ' ').trim();
    }

    static String cues(Pressure.Finding f) {
        if (f.cues.isEmpty()) return "NONE";
        StringBuilder b = new StringBuilder();
        for (Pressure.Cue cue : f.cues) {
            if (b.length() > 0) b.append(',');
            b.append(cue.name());
        }
        return b.toString();
    }

    static float[] pcm(Path file) throws IOException {
        byte[] data = Files.readAllBytes(file);
        if (data.length != LENGTH * 2) throw new IOException("Fixture length " + file);
        ShortBuffer in = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer();
        float[] x = new float[in.remaining()];
        for (int i = 0; i < x.length; i++) x[i] = in.get() / 32768f;
        return x;
    }

    static float[] window(float[] x, int endMs) {
        int end = endMs * RATE / 1000;
        return Arrays.copyOfRange(x, end - 8 * RATE, end);
    }

    static OnlineRecognizer recognizer(Path encodedir) {
        OnlineRecognizerConfig cfg = new OnlineRecognizerConfig();
        var feat = cfg.getFeatConfig();
        feat.setSampleRate(RATE);
        feat.setFeatureDim(80);
        var model = cfg.getModelConfig();
        model.setZipformer2Ctc(new OnlineZipformer2CtcModelConfig(
            encodedir.resolve("encoder.arm.onnx").toString()));
        model.setTokens(encodedir.resolve("tokens.txt").toString());
        model.setNumThreads(2);
        model.setModelType("zipformer2_ctc");
        cfg.setEnableEndpoint(false);
        cfg.setDecodingMethod("greedy_search");
        return new OnlineRecognizer(null, cfg);
    }

    static void warmStream(OnlineRecognizer rec, float[] x, int chunk) {
        OnlineStream s = rec.createStream("");
        try {
            for (int p = 0; p < 2 * RATE; p += chunk) {
                int end = Math.min(p + chunk, 2 * RATE);
                s.acceptWaveform(Arrays.copyOfRange(x, p, end), RATE);
                while (rec.isReady(s)) rec.decode(s);
            }
            rec.getResult(s);
        } finally {
            s.release();
        }
    }

    static List<Case> cases(Path input, Path manifest) throws IOException {
        List<Case> cases = new ArrayList<>();
        if (manifest != null) {
            for (String line : Files.readAllLines(manifest)) {
                if (line.isBlank()) continue;
                String[] fields = line.split("\t", -1);
                if (fields.length != 3) throw new IOException("Manifest fields: " + line);
                Path file = input.resolve(fields[0]);
                if (!Files.isRegularFile(file)) throw new IOException("Missing " + file);
                int label = Integer.parseInt(fields[1]);
                int cue = Integer.parseInt(fields[2]);
                if ((label != 0 && label != 1) || cue < 0 || cue > 12000)
                    throw new IOException("Manifest values: " + line);
                cases.add(new Case(file, label, cue));
            }
        } else {
            try (Stream<Path> st = Files.list(input)) {
                for (Path file : st.sorted().toList()) {
                    String name = file.getFileName().toString();
                    if (!name.endsWith(".pcm")) continue;
                    int label;
                    if (name.endsWith("-0.pcm")) label = 0;
                    else if (name.endsWith("-1.pcm")) label = 1;
                    else throw new IOException("Cannot infer label: " + name);
                    cases.add(new Case(file, label, SECOND_TURN));
                }
            }
        }
        if (cases.isEmpty()) throw new IOException("No fixtures");
        return cases;
    }

    public static void main(String[] args) throws Exception {
        if (args.length < 4 || args.length > 7) throw new IllegalArgumentException(
            "Arguments: <v25-work> <streaming-model> <signed-pack> <output-dir> "
            + "[chunk-ms] [input-dir] [manifest]");
        int chunkMs = args.length >= 5 ? Integer.parseInt(args[4]) : 500;
        if (chunkMs < 100 || chunkMs > 2000 || (RATE * chunkMs) % 1000 != 0)
            throw new IllegalArgumentException("Unsupported chunk size");
        int chunk = RATE * chunkMs / 1000;
        Path v25 = Path.of(args[0]);
        Path modelDir = v25.resolve("model");
        Path encodedir = Path.of(args[1]);
        Path packPath = Path.of(args[2]);
        Path out = Path.of(args[3]);
        Path input = args.length >= 6 ? Path.of(args[5]) : v25.resolve("stream");
        Path manifest = args.length >= 7 ? Path.of(args[6]) : null;
        Files.createDirectories(out);

        List<Case> cases = cases(input, manifest);
        Collections.shuffle(cases, new Random(2701));

        Path temp = Files.createTempDirectory(out, "pack-");
        try (InputStream pack = Files.newInputStream(packPath)) {
            LanguagePack selected = LanguagePack.install(
                temp.toFile(), Files.readAllBytes(modelDir.resolve("packs.der")), pack);
            if (!"hi-en".equals(selected.language)) throw new IOException("Unexpected pack");

            OnlineRecognizer rec = recognizer(encodedir);
            try (IntentModel intent = new IntentModel(null, modelDir + "/", true);
                 Detector lean = new Detector(null, modelDir + "/", selected, true, false);
                 BufferedWriter chunks = Files.newBufferedWriter(out.resolve("chunks.tsv"));
                 BufferedWriter offline = Files.newBufferedWriter(out.resolve("offline.tsv"))) {

                // Exclude model-init jitter from both arms, as in the Stage 26 profile.
                Case warm = cases.get(0);
                float[] warmPcm = pcm(warm.file);
                warmStream(rec, warmPcm, chunk);
                lean.analyze(window(warmPcm, Math.max(8000, warm.cue + 4000)));

                for (Case item : cases) {
                    String clip = item.file.getFileName().toString();
                    float[] x = pcm(item.file);
                    int offlineEnd = Math.max(8000, item.cue + 4000);
                    if (offlineEnd > 20000) throw new IOException("Offline window outside call");

                    // Offline Stage 26 lean path, one 8 s window ending four
                    // seconds after the cue, or at 8 s when the cue is early.
                    Detector.Timings times = new Detector.Timings();
                    long begin = System.nanoTime();
                    Detector.Result r = lean.analyze(window(x, offlineEnd), times);
                    long totalNs = System.nanoTime() - begin;
                    offline.write(String.join("\t",
                        clip, Integer.toString(item.label), Integer.toString(item.cue),
                        Integer.toString(offlineEnd), r.finding.level.name(),
                        Double.toString(r.risk), r.quality.name(), cues(r.finding),
                        r.contextUsed ? "true" : "false",
                        String.format(Locale.ROOT, "%.3f", times.speechNs / 1e6),
                        String.format(Locale.ROOT, "%.3f", times.intentNs / 1e6),
                        String.format(Locale.ROOT, "%.3f", totalNs / 1e6),
                        clean(r.transcript)) + "\n");

                    // Streaming Zipformer2 CTC in fixed chunks, reset per call.
                    OnlineStream stream = rec.createStream("");
                    String previous = "";
                    String lastText = "";
                    String lastLevel = "INCONCLUSIVE", lastRisk = "NaN", lastEnough = "false";
                    String lastBenign = "false", lastCues = "NONE";
                    try {
                        for (int pos = 0; pos < x.length; pos += chunk) {
                            int end = Math.min(pos + chunk, x.length);
                            int endMs = end * 1000 / RATE;
                            float[] block = Arrays.copyOfRange(x, pos, end);
                            long t0 = System.nanoTime();
                            stream.acceptWaveform(block, RATE);
                            while (rec.isReady(stream)) rec.decode(stream);
                            long decodeNs = System.nanoTime() - t0;
                            String text = rec.getResult(stream).getText().trim();
                            boolean scanned = false;
                            long intentNs = 0;
                            if (!text.isEmpty() && !text.equals(previous)) {
                                long t1 = System.nanoTime();
                                IntentModel.Score score = intent.inspect(text);
                                boolean benign = Pressure.isBenign(text);
                                intentNs = System.nanoTime() - t1;
                                scanned = true;
                                previous = text;
                                lastText = text;
                                lastLevel = score.finding.level.name();
                                lastRisk = Double.toString(score.risk);
                                lastEnough = score.enoughEvidence ? "true" : "false";
                                lastBenign = benign ? "true" : "false";
                                lastCues = cues(score.finding);
                            }
                            chunks.write(String.join("\t",
                                clip, Integer.toString(endMs),
                                scanned ? "true" : "false",
                                String.format(Locale.ROOT, "%.3f", decodeNs / 1e6),
                                String.format(Locale.ROOT, "%.3f", intentNs / 1e6),
                                lastLevel, lastRisk, lastEnough, lastBenign, lastCues,
                                scanned ? clean(lastText) : "") + "\n");
                        }
                    } finally {
                        stream.release();
                    }
                }
            } finally {
                rec.release();
            }
        } finally {
            try (Stream<Path> files = Files.walk(temp)) {
                for (Path p : files.sorted(Comparator.reverseOrder()).toList()) Files.delete(p);
            }
        }
    }
}
