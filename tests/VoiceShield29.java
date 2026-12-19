package org.saath.detector;

import java.io.*;
import java.nio.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.stream.Stream;

/**
 * Local Voice Shield Lite 3-cohort benchmark (synthetic/simulated audio only).
 * Evaluates direct_pcm (CallSession 20 ms streaming), shared_media (compressed AAC roundtrip),
 * and speakerphone (simulated bandpass/echo/room-noise) through Detector.forScamDetection,
 * alongside a simple energy VAD pre-gate check.
 */
public final class VoiceShield29 {
    private static int activeFrames(float[] pcm) {
        int active = 0;
        for (int i = 0; i + 320 <= pcm.length; i += 320) {
            double sum = 0;
            for (int j = i; j < i + 320; j++) sum += pcm[j] * pcm[j];
            if (sum / 320.0 > 0.00001) active++;
        }
        return active;
    }

    private static String cues(Pressure.Finding f) {
        if (f.cues.isEmpty()) return "NONE";
        StringBuilder b = new StringBuilder();
        for (Pressure.Cue c : f.cues) {
            if (b.length() > 0) b.append(',');
            b.append(c.name());
        }
        return b.toString();
    }

    private static Detector.Result runStream(Detector detector, short[] shorts) throws Exception {
        BlockingQueue<Detector.Result> results = new LinkedBlockingQueue<>();
        CountDownLatch err = new CountDownLatch(1);
        try (CallSession session = new CallSession(detector, results::add, err::countDown)) {
            for (int pos = 0; pos < shorts.length; pos += 320) {
                int len = Math.min(320, shorts.length - pos);
                if (!session.offer(Arrays.copyOfRange(shorts, pos, pos + len), len))
                    throw new IOException("Session backpressure");
            }
            for (int wait = 0; wait < 500; wait++) {
                if (session.flush()) break;
                Thread.sleep(20);
            }
            Detector.Result latest = results.poll(30, TimeUnit.SECONDS);
            if (err.getCount() == 0 || latest == null) throw new IOException("CallSession failed");
            return latest;
        }
    }

    public static void main(String[] args) throws Exception {
        if (args.length != 3) throw new IllegalArgumentException(
            "Arguments: <assets-dir> <manifest.tsv> <results.tsv>");
        Path temp = Files.createTempDirectory(Path.of(".local-build/ml/v29"), "pack-");
        try (InputStream packIn = Files.newInputStream(Path.of("out/packs/hi-en.saath"))) {
            LanguagePack pack = LanguagePack.install(temp.toFile(),
                Files.readAllBytes(Path.of(args[0], "packs.der")), packIn);
            try (Detector detector = new Detector(null, args[0] + "/", pack, false, false)) {
                List<String> out = new ArrayList<>();
                for (String line : Files.readAllLines(Path.of(args[1]))) {
                    if (line.isBlank()) continue;
                    String[] f = line.split("\t", -1);
                    String id = f[0], cohort = f[1], voice = f[2], cat = f[3], label = f[4], dur = f[5];
                    byte[] raw = Files.readAllBytes(Path.of(f[6]));
                    ShortBuffer sb = ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer();
                    short[] shorts = new short[sb.remaining()];
                    sb.get(shorts);
                    float[] pcm = new float[shorts.length];
                    for (int i = 0; i < pcm.length; i++) pcm[i] = shorts[i] / 32768f;
                    int active = activeFrames(pcm);
                    boolean vadPass = active >= 35;
                    long begin = System.nanoTime();
                    Detector.Result r = cohort.equals("direct_pcm")
                        ? runStream(detector, shorts)
                        : detector.analyze(pcm);
                    double ms = (System.nanoTime() - begin) / 1e6;
                    out.add(String.join("\t", id, cohort, voice, cat, label, dur,
                        r.finding.level.name(), r.quality.name(), cues(r.finding),
                        Integer.toString(active), Boolean.toString(vadPass),
                        String.format(Locale.ROOT, "%.3f", ms)));
                }
                Files.write(Path.of(args[2]), out);
                System.out.println("Scored " + out.size() + " Voice Shield Lite clips");
            }
        } finally {
            try (Stream<Path> walk = Files.walk(temp)) {
                for (Path p : walk.sorted(Comparator.reverseOrder()).toList()) Files.delete(p);
            }
        }
    }
}
