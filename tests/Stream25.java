package org.saath.detector;

import java.io.*;
import java.nio.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.stream.Stream;

/** Synthetic scripts only. Accelerated, lossless CallSession replay on the host. */
public final class Stream25 {
    private static final int PACKET = 320;
    private static final Path WORK = Path.of(".local-build/ml/v25");

    static void run(Detector detector, Path file, String variant) throws Exception {
        byte[] bytes = Files.readAllBytes(file);
        if (bytes.length != 40 * Detector.RATE) throw new IOException("Expected 20 seconds");
        ShortBuffer samples = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer();
        BlockingQueue<Detector.Result> results = new LinkedBlockingQueue<>();
        CountDownLatch error = new CountDownLatch(1);
        short[] packet = new short[PACKET];
        try (CallSession session = new CallSession(detector, results::add, error::countDown)) {
            for (int frame=1; samples.hasRemaining(); frame++) {
                samples.get(packet);
                long start = System.nanoTime();
                if (!session.offer(packet, packet.length)) throw new IOException("Skipped window");
                if (frame < 400 || frame % 200 != 0) continue;
                Detector.Result r = results.poll(30, TimeUnit.SECONDS);
                long elapsed = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);
                if (r == null || error.getCount() == 0) throw new IOException("Inference failed");
                System.out.printf(Locale.ROOT,"%s\t%s\t%d\t%d\t%s\t%b\t%s%n",
                    variant, file.getFileName(), frame*20, elapsed, r.finding.level, r.contextUsed, r.quality);
                // Let the executor finish clearing occupied before accelerated input resumes.
                Thread.sleep(5);
            }
        }
    }

    public static void main(String[] args) throws Exception {
        Path temp = Files.createTempDirectory(WORK, "runtime-");
        try (InputStream pack = Files.newInputStream(Path.of("out/packs/hi-en.saath"));
             Stream<Path> stream = Files.list(WORK.resolve("stream"))) {
            LanguagePack selected = LanguagePack.install(temp.toFile(),
                Files.readAllBytes(WORK.resolve("model/packs.der")), pack);
            if (!"hi-en".equals(selected.language)) throw new IOException("Unexpected pack");
            List<Path> paths = stream.sorted().toList();
            if (paths.size() != 20) throw new IOException("Unexpected fixture count");
            for (String variant : List.of("v21/assets", "v25/model")) {
                try (Detector detector = new Detector(null, ".local-build/ml/"+variant+"/", selected, true)) {
                    for (Path path : paths) run(detector, path, variant.substring(0,3));
                }
            }
        } finally {
            try (Stream<Path> files = Files.walk(temp)) {
                for (Path item : files.sorted(Comparator.reverseOrder()).toList()) Files.delete(item);
            }
        }
    }
}
