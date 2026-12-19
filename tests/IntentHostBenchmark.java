package org.saath.detector;

import java.lang.management.ManagementFactory;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;

/** Host-only comparison on existing fixtures; never prints input or predictions. */
public final class IntentHostBenchmark {
    private static volatile long sink;

    private static List<String> fixtures(Path path) throws Exception {
        List<String> texts = new ArrayList<>();
        for (String row : Files.readAllLines(path, StandardCharsets.UTF_8)) {
            String[] parts = row.split("\t", 3);
            if (parts.length != 3 || parts[2].isBlank()) {
                throw new IllegalArgumentException("Invalid host fixture row");
            }
            texts.add(parts[2]);
        }
        if (texts.isEmpty()) throw new IllegalArgumentException("No host fixtures");
        return texts;
    }

    private static void checkOutput(Path assets, List<String> shorts, List<String> overlaps) throws Exception {
        List<String> all = new ArrayList<>(shorts);
        all.addAll(overlaps);
        all.addAll(List.of("", " .  ", "क\u200Dख ১২３ Test\u0301",
                "https://example.invalid www.example.invalid test@example.invalid",
                "abcdefghi abcdefghij abcdefghijk",
                "ab𐐀defghi ab𐐀defghij ab𐐀defghijk"));
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        try (IntentModel model = new IntentModel(null, assets + "/")) {
            for (String text : all) {
                var score = model.inspect(text);
                digest.update(IntentModel.normalize(text).getBytes(StandardCharsets.UTF_8));
                digest.update((byte) 0);
                digest.update((score.finding.level.name() + ":" + score.finding.cues + ":"
                        + score.enoughEvidence + ":" + score.version).getBytes(StandardCharsets.UTF_8));
                digest.update(ByteBuffer.allocate(8).putLong(Double.doubleToRawLongBits(score.risk)).array());
                digest.update((byte) 0);
                digest.update((byte) (IntentModel.hasRequest(text) ? 1 : 0));
            }
        }
        System.out.println(all.size() + " exact-output fixtures: " + HexFormat.of().formatHex(digest.digest()));
    }

    private static double usPercentile(long[] times, double q) {
        return times[(int) Math.ceil(times.length * q) - 1] / 1_000d;
    }

    private static void measure(IntentModel model, String label, List<String> inputs,
                                int warmRounds, int rounds) throws Exception {
        var base = ManagementFactory.getThreadMXBean();
        var bean = base instanceof com.sun.management.ThreadMXBean b
                && b.isThreadAllocatedMemorySupported() && b.isThreadAllocatedMemoryEnabled() ? b : null;
        long thread = Thread.currentThread().getId();
        for (int r = 0; r < warmRounds; r++) {
            for (String input : inputs) sink ^= Double.doubleToRawLongBits(model.inspect(input).risk);
        }
        long[] times = new long[Math.multiplyExact(rounds, inputs.size())];
        long allocated = 0;
        var os = ManagementFactory.getOperatingSystemMXBean();
        var processBean = os instanceof com.sun.management.OperatingSystemMXBean p ? p : null;
        int ix = 0;
        long cpuBefore = processBean == null ? -1 : processBean.getProcessCpuTime();
        for (int r = 0; r < rounds; r++) {
            for (String input : inputs) {
                long prev = bean == null ? 0 : bean.getThreadAllocatedBytes(thread);
                long start = System.nanoTime();
                var score = model.inspect(input);
                times[ix++] = System.nanoTime() - start;
                if (bean != null) allocated += bean.getThreadAllocatedBytes(thread) - prev;
                sink ^= Double.doubleToRawLongBits(score.risk);
            }
        }
        long cpuAfter = processBean == null ? -1 : processBean.getProcessCpuTime();
        String processCpu = cpuBefore < 0 || cpuAfter < cpuBefore ? "unsupported"
                : String.format(Locale.ROOT, "%.1f", (cpuAfter - cpuBefore) / 1_000d / times.length);
        Arrays.sort(times);
        System.out.printf(Locale.ROOT, "%s n=%d p50_us=%.1f p95_us=%.1f java_thread_bytes_per_inspect=%s process_cpu_us_per_inspect=%s%n",
                label, times.length, usPercentile(times, 0.5), usPercentile(times, 0.95),
                bean == null ? "unsupported" : String.format(Locale.ROOT, "%.0f", (double) allocated / times.length), processCpu);
    }

    public static void main(String[] args) throws Exception {
        if (args.length != 4) {
            throw new IllegalArgumentException("Usage: IntentHostBenchmark <model-dir> <fixture-tsv> <warm-rounds> <rounds>");
        }
        Path assets = Path.of(args[0]);
        List<String> shorts = fixtures(Path.of(args[1]));
        // Deterministic long inputs exercise overlap without adding labeled cases.
        List<String> overlaps = shorts.stream().map(s -> (s + " ").repeat(5) + s).toList();
        int warmRounds = Integer.parseInt(args[2]);
        int rounds = Integer.parseInt(args[3]);
        if (warmRounds < 1 || rounds < 1) throw new IllegalArgumentException("Rounds must be positive");
        checkOutput(assets, shorts, overlaps);
        try (IntentModel model = new IntentModel(null, assets + "/")) {
            measure(model, "short", shorts, warmRounds, rounds);
            measure(model, "overlap", overlaps, warmRounds, rounds);
        }
    }
}
