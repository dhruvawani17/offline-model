package org.saath.detector;

import java.io.*;
import java.nio.*;
import java.nio.file.*;
import java.util.*;

/**
 * Benchmarks Sherpa-ONNX Silero VAD operating points against Detector.audible()
 * across silence, steady noise, quiet speech, short utterances, Stage 25 streams,
 * and Voice Shield Lite cohorts.
 */
public final class VadBenchmark {
    private static float[] readPcm(Path path) throws IOException {
        byte[] raw = Files.readAllBytes(path);
        ShortBuffer sb = ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer();
        float[] pcm = new float[sb.remaining()];
        for (int i = 0; i < pcm.length; i++) pcm[i] = sb.get() / 32768f;
        return pcm;
    }

    private static boolean energyAudible(float[] x) {
        int active = 0;
        for (int i = 0; i + 320 <= x.length; i += 320) {
            double sum = 0;
            for (int j = i; j < i + 320; j++) sum += x[j] * x[j];
            if (sum / 320.0 > 0.00001) active++;
        }
        return active >= 35;
    }

    private static boolean runVad(StreamingVad vad, float[] pcm) {
        vad.reset();
        for (int pos = 0; pos < pcm.length; pos += 320) {
            int len = Math.min(320, pcm.length - pos);
            vad.accept(pcm, pos, len);
        }
        return vad.finishWindow();
    }

    public static void main(String[] args) throws Exception {
        if (args.length != 4) throw new IllegalArgumentException(
            "Arguments: <assets-dir> <silero-vad.onnx> <manifest.tsv> <out.tsv>");
        Path temp = Files.createTempDirectory(Path.of(".local-build/ml/vad"), "pack-");
        try (InputStream packIn = Files.newInputStream(Path.of("out/packs/hi-en.saath"));
             StreamingVad v50 = new StreamingVad(args[1], 0.50f, 0.25f, 0.25f);
             StreamingVad v30 = new StreamingVad(args[1], 0.30f, 0.25f, 0.10f);
             StreamingVad v20 = new StreamingVad(args[1], 0.20f, 0.25f, 0.064f)) {
            LanguagePack pack = LanguagePack.install(temp.toFile(),
                Files.readAllBytes(Path.of(args[0], "packs.der")), packIn);
            try (Detector detector = new Detector(null, args[0] + "/", pack, false, false)) {
                List<String> rows = new ArrayList<>();
                // Warm up both VAD and ASR before timing.
                float[] warm = new float[16000 * 4];
                runVad(v30, warm);
                detector.analyze(warm);
                for (String line : Files.readAllLines(Path.of(args[2]))) {
                    if (line.isBlank()) continue;
                    String[] f = line.split("\t", -1);
                    String id = f[0], group = f[1], isSpeech = f[2], label = f[3];
                    float[] pcm = readPcm(Path.of(f[4]));

                    long t0 = System.nanoTime();
                    boolean ePass = energyAudible(pcm);
                    double eMs = (System.nanoTime() - t0) / 1e6;

                    t0 = System.nanoTime();
                    boolean s50Pass = runVad(v50, pcm);
                    double s50Ms = (System.nanoTime() - t0) / 1e6;

                    t0 = System.nanoTime();
                    boolean s30Pass = runVad(v30, pcm);
                    double s30Ms = (System.nanoTime() - t0) / 1e6;

                    t0 = System.nanoTime();
                    boolean s20Pass = runVad(v20, pcm);
                    double s20Ms = (System.nanoTime() - t0) / 1e6;

                    Detector.Timings dt = new Detector.Timings();
                    t0 = System.nanoTime();
                    Detector.Result r = detector.analyze(pcm, dt, true);
                    double totalMs = (System.nanoTime() - t0) / 1e6;

                    rows.add(String.join("\t", id, group, isSpeech, label,
                        Boolean.toString(ePass), Boolean.toString(s50Pass),
                        Boolean.toString(s30Pass), Boolean.toString(s20Pass),
                        r.finding.level.name(),
                        String.format(Locale.ROOT, "%.3f", eMs),
                        String.format(Locale.ROOT, "%.3f", s50Ms),
                        String.format(Locale.ROOT, "%.3f", s30Ms),
                        String.format(Locale.ROOT, "%.3f", s20Ms),
                        String.format(Locale.ROOT, "%.3f", dt.speechNs / 1e6),
                        String.format(Locale.ROOT, "%.3f", totalMs)));
                }
                Files.write(Path.of(args[3]), rows);
                System.out.println("Benchmarked " + rows.size() + " clips across 4 VAD gates");
            }
        } finally {
            try (var walk = Files.walk(temp)) {
                for (Path p : walk.sorted(Comparator.reverseOrder()).toList()) Files.delete(p);
            }
        }
    }
}
