package org.saath.detector;

import java.io.*;
import java.nio.*;
import java.nio.file.*;
import java.util.*;

/** Integration check for Detector wired with experimental StreamingVad. */
public final class VadDetectorTest {
    private static float[] readPcm(Path path) throws IOException {
        byte[] raw = Files.readAllBytes(path);
        ShortBuffer sb = ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer();
        float[] pcm = new float[sb.remaining()];
        for (int i = 0; i < pcm.length; i++) pcm[i] = sb.get() / 32768f;
        return pcm;
    }

    private static float[] firstOneSecondAroundPeak(float[] pcm) {
        int peakIdx = 0;
        float peak = 0;
        for (int i = 0; i < pcm.length; i++) {
            float a = Math.abs(pcm[i]);
            if (a > peak) { peak = a; peakIdx = i; }
        }
        int start = Math.max(0, Math.min(pcm.length - Detector.RATE, peakIdx - Detector.RATE / 4));
        return Arrays.copyOfRange(pcm, start, start + Detector.RATE);
    }

    private static void require(boolean ok, String msg) {
        if (!ok) throw new AssertionError(msg);
    }

    public static void main(String[] args) throws Exception {
        if (args.length != 3) throw new IllegalArgumentException(
            "Arguments: <assets-dir> <silero-vad.onnx> <pcm-dir>");
        Path assets = Path.of(args[0]);
        Path vadModel = Path.of(args[1]);
        Path pcmDir = Path.of(args[2]);
        Path temp = Files.createTempDirectory("vad-det-test-");
        try (InputStream packIn = Files.newInputStream(Path.of("out/packs/hi-en.saath"))) {
            LanguagePack pack = LanguagePack.install(temp.toFile(),
                Files.readAllBytes(assets.resolve("packs.der")), packIn);
            StreamingVad vad = new StreamingVad(vadModel.toString(), 0.30f, 0.25f, 0.10f);
            try (Detector base = new Detector(null, assets + "/", pack, false, false);
                 Detector gated = new Detector(null, assets + "/", pack, false, false, vad)) {
                Detector.Timings tBase = new Detector.Timings();
                Detector.Timings tVad = new Detector.Timings();

                float[] sil = readPcm(pcmDir.resolve("sil_digital.pcm"));
                Detector.Result rBaseSil = base.analyze(sil, tBase);
                Detector.Result rVadSil = gated.analyze(sil, tVad);
                require(tBase.speechNs == 0 && rBaseSil.transcript.isEmpty(), "base silence must skip ASR");
                require(tVad.speechNs == 0 && rVadSil.transcript.isEmpty(), "vad silence must skip ASR");

                float[] noise = readPcm(pcmDir.resolve("noise_m28.pcm"));
                tBase = new Detector.Timings();
                tVad = new Detector.Timings();
                base.analyze(noise, tBase);
                Detector.Result rVadNoise = gated.analyze(noise, tVad);
                require(tBase.speechNs > 0, "expected baseline energy gate to pass -28 dBFS noise");
                require(tVad.speechNs == 0 && rVadNoise.transcript.isEmpty(), "vad must skip -28 dBFS noise");

                float[] short05 = readPcm(pcmDir.resolve("short_0p5_en.pcm"));
                tBase = new Detector.Timings();
                tVad = new Detector.Timings();
                Detector.Result rBaseShort = base.analyze(short05, tBase);
                Detector.Result rVadShort = gated.analyze(short05, tVad);
                require(tBase.speechNs == 0 && rBaseShort.transcript.isEmpty(), "expected baseline to drop 0.5 s speech");
                require(tVad.speechNs > 0 && !rVadShort.transcript.isEmpty(), "vad must retain 0.5 s speech");

                float[] quiet36 = readPcm(pcmDir.resolve("quiet_en_36db.pcm"));
                tBase = new Detector.Timings();
                tVad = new Detector.Timings();
                Detector.Result rBaseQuiet = base.analyze(quiet36, tBase);
                Detector.Result rVadQuiet = gated.analyze(quiet36, tVad);
                require(tBase.speechNs == 0 && rBaseQuiet.transcript.isEmpty(), "expected baseline to drop -36 dB speech");
                require(tVad.speechNs > 0 && !rVadQuiet.transcript.isEmpty(), "vad must retain -36 dB speech");

                float[] sub2s = firstOneSecondAroundPeak(short05);
                tBase = new Detector.Timings();
                tVad = new Detector.Timings();
                base.analyze(sub2s, tBase);
                Detector.Result rVadSub2s = gated.analyze(sub2s, tVad);
                require(tBase.speechNs == 0, "baseline enforces 2 s minimum");
                require(tVad.speechNs > 0 && !rVadSub2s.transcript.isEmpty(), "vad must accept 1 s speech slice");

                tVad = new Detector.Timings();
                gated.analyze(new float[Detector.RATE], tVad);
                require(tVad.speechNs == 0, "vad must skip 1 s zeros");
            }
            vad.close(); // Verify idempotent close after Detector.close().
            System.out.println("VadDetectorTest passed: 6 integration assertions OK");
        } finally {
            try (var walk = Files.walk(temp)) {
                for (Path p : walk.sorted(Comparator.reverseOrder()).toList()) Files.delete(p);
            }
        }
    }
}
