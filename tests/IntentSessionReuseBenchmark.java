package org.saath.detector;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;

/** Host-only cold-per-check versus one session. Does not run Android activity lifecycle. */
public final class IntentSessionReuseBenchmark {
    private static List<String> readInputs(Path path) throws Exception {
        List<String> values = new ArrayList<>();
        for (String row : Files.readAllLines(path, StandardCharsets.UTF_8)) {
            String[] columns = row.split("\t", 3);
            if (columns.length != 3 || columns[2].isBlank()) throw new IllegalArgumentException("Bad fixture");
            values.add(columns[2]);
        }
        if (values.isEmpty()) throw new IllegalArgumentException("No fixtures");
        return values;
    }

    private static void digest(MessageDigest out, IntentModel.Score score) {
        String fields = score.finding.level + "|" + score.finding.cues + "|" +
                score.enoughEvidence + "|" + score.version;
        byte[] bytes = fields.getBytes(StandardCharsets.UTF_8);
        out.update(ByteBuffer.allocate(12).putInt(bytes.length)
                .putLong(Double.doubleToRawLongBits(score.risk)).array());
        out.update(bytes);
    }

    private static String sample(String modelDir, List<String> inputs, boolean reuse, int rounds) throws Exception {
        var hash = MessageDigest.getInstance("SHA-256");
        long start = System.nanoTime();
        int opened = 0;
        if (reuse) {
            try (IntentModel engine = new IntentModel(null, modelDir)) {
                opened++;
                for (int i=0;i<rounds;i++) for (String input:inputs) digest(hash, engine.inspect(input));
            }
        } else {
            for (int i=0;i<rounds;i++) for (String input:inputs) {
                try (IntentModel engine = new IntentModel(null, modelDir)) {
                    opened++;
                    digest(hash, engine.inspect(input));
                }
            }
        }
        int checks = Math.multiplyExact(rounds, inputs.size());
        System.out.printf(Locale.ROOT, "%s checks=%d model_opens=%d ms_per_check=%.2f%n",
                reuse ? "one session" : "open per check", checks, opened,
                (System.nanoTime()-start)/1e6/checks);
        return HexFormat.of().formatHex(hash.digest());
    }

    public static void main(String[] args) throws Exception {
        if (args.length != 2) throw new IllegalArgumentException("Expected model dir and fixture file");
        String directory = Path.of(args[0]).toAbsolutePath() + java.io.File.separator;
        List<String> fixtures = readInputs(Path.of(args[1]));
        try (IntentModel warmed = new IntentModel(null, directory)) {
            for (String input:fixtures) warmed.inspect(input);
        }
        String baseline = sample(directory, fixtures, false, 2);
        for (boolean reuse : new boolean[] {true,true,false}) {
            if (!baseline.equals(sample(directory, fixtures, reuse, 2))) {
                throw new AssertionError("Detector result parity failed");
            }
        }
        System.out.println("Exact score parity passed for the fresh and reused session paths.");
    }
}
