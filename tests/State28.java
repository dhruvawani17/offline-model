package org.saath.detector;

import java.nio.file.*;
import java.util.*;

/**
 * Stage 28 text-only paired multi-turn host harness.
 * Fixtures are authored local synthetic scripts; no audio or real calls.
 * Every script is reset and every prefix is scored sequentially without
 * access to later turns. Repeating a prefix as a standalone script must match.
 */
public final class State28 {
    static final int HISTORY_CHARS = 3600;
    static final class Row {
        final String id, pair, topic, category;
        final int label, cue;
        final List<String> turns;
        Row(String[] f) {
            if (f.length != 7) throw new IllegalArgumentException("Bad fields: " + Arrays.toString(f));
            id=f[0]; pair=f[1]; topic=f[2]; label=Integer.parseInt(f[3]);
            cue=Integer.parseInt(f[4]); category=f[5];
            if (label != 0 && label != 1) throw new IllegalArgumentException(id);
            turns = new ArrayList<>();
            for (String turn : f[6].split("\\|\\|")) {
                String t = turn.trim();
                if (t.isEmpty()) throw new IllegalArgumentException(id);
                turns.add(t);
            }
            if (turns.isEmpty()) throw new IllegalArgumentException(id);
            if (label == 1 && (cue < 1 || cue > turns.size()))
                throw new IllegalArgumentException("Bad cue: " + id);
            if (label == 0 && cue != 0) throw new IllegalArgumentException("Benign cue: " + id);
        }
    }
    static String cues(Pressure.Finding f) {
        if (f.cues.isEmpty()) return "NONE";
        StringBuilder b = new StringBuilder();
        for (Pressure.Cue c : f.cues) {
            if (b.length() > 0) b.append(',');
            b.append(c.name());
        }
        return b.toString();
    }
    static List<Row> rows(Path path) throws Exception {
        List<Row> out = new ArrayList<>();
        Map<String, Row> ids = new HashMap<>();
        Map<String, List<Row>> pairs = new LinkedHashMap<>();
        boolean first = true;
        for (String line : Files.readAllLines(path)) {
            if (line.isBlank()) continue;
            if (first && line.startsWith("id\t")) { first = false; continue; }
            first = false;
            Row row = new Row(line.split("\t", -1));
            if (ids.put(row.id, row) != null) throw new IllegalArgumentException("Duplicate " + row.id);
            out.add(row);
            pairs.computeIfAbsent(row.pair, k -> new ArrayList<>()).add(row);
        }
        for (Map.Entry<String, List<Row>> e : pairs.entrySet()) {
            if (e.getValue().size() != 2) throw new IllegalArgumentException("Pair size " + e.getKey());
            Row a = e.getValue().get(0), b = e.getValue().get(1);
            if (a.label == b.label) throw new IllegalArgumentException("Pair labels " + e.getKey());
            if (!a.turns.get(0).equals(b.turns.get(0)))
                throw new IllegalArgumentException("Pair opening drift " + e.getKey());
        }
        return out;
    }
    static IntentModel.Score historyScore(IntentModel model, String previous, String turn) throws Exception {
        IntentModel.Score current = model.inspect(turn);
        if (previous.isEmpty() || turn.isEmpty() || current.finding.level == Pressure.Level.WARNING)
            return current;
        IntentModel.Score combined = model.inspect(previous + " " + turn);
        if (combined.finding.level.compareTo(current.finding.level) <= 0) return current;
        IntentModel.Score before = model.inspect(previous);
        if (combined.finding.level.compareTo(before.finding.level) <= 0) return current;
        return combined;
    }
    static String appendHistory(String previous, String turn) {
        String joined = previous.isEmpty() ? turn : previous + " " + turn;
        return joined.length() > HISTORY_CHARS
            ? joined.substring(joined.length() - HISTORY_CHARS) : joined;
    }
    public static void main(String[] args) throws Exception {
        if (args.length != 4) throw new IllegalArgumentException(
            "Arguments: <model-dir> <fixtures.tsv> <results.tsv> <timings.tsv>");
        List<Row> scripts = rows(Path.of(args[1]));
        try (IntentModel model = new IntentModel(null, args[0], true)) {
            // Warm both the model and state helper before timing.
            for (int i = 0; i < 20; i++) model.inspect("Warmup bank OTP request " + i);
            for (Row r : scripts) {
                String previous = "";
                ConversationState state = new ConversationState(model);
                for (String turn : r.turns) {
                    model.inspect(turn);
                    historyScore(model, previous, turn);
                    state.analyze(turn);
                    previous = appendHistory(previous, turn);
                }
            }
            // Deterministic scoring pass. Each arm sees identical inputs.
            List<String> resultLines = new ArrayList<>();
            Map<String, String> sequentialState = new HashMap<>();
            for (Row r : scripts) {
                String previous = "";
                ConversationState state = new ConversationState(model);
                for (int i = 0; i < r.turns.size(); i++) {
                    String turn = r.turns.get(i);
                    IntentModel.Score single = model.inspect(turn);
                    IntentModel.Score history = historyScore(model, previous, turn);
                    IntentModel.Score candidate = state.analyze(turn);
                    int t = i + 1;
                    sequentialState.put(r.id + "#" + t, candidate.finding.level.name());
                    resultLines.add(String.join("\t",
                        r.id, r.pair, r.topic, Integer.toString(r.label), Integer.toString(r.cue),
                        r.category, Integer.toString(t),
                        single.finding.level.name(), String.format(Locale.ROOT, "%.6f", single.risk),
                        cues(single.finding),
                        history.finding.level.name(), cues(history.finding),
                        candidate.finding.level.name(), String.format(Locale.ROOT, "%.6f", candidate.risk),
                        cues(candidate.finding)));
                    previous = appendHistory(previous, turn);
                }
            }
            Files.write(Path.of(args[2]), resultLines);
            // Prefix isolation check: each prefix processed as its own conversation
            // must reproduce the sequential prefix decision (no future turns).
            for (Row r : scripts) {
                for (int len = 1; len <= r.turns.size(); len++) {
                    ConversationState isolated = new ConversationState(model);
                    Pressure.Level last = null;
                    for (int i = 0; i < len; i++) last = isolated.analyze(r.turns.get(i)).finding.level;
                    String expected = sequentialState.get(r.id + "#" + len);
                    if (!expected.equals(last.name()))
                        throw new AssertionError("Prefix leak " + r.id + "#" + len);
                }
            }
            // Timing pass after JIT warm-up. Host-only timings.
            List<String> timingLines = new ArrayList<>();
            for (int round = 0; round < 3; round++) {
                for (int armIdx = 0; armIdx < 3; armIdx++) {
                    int arm = (armIdx + round) % 3; // rotate arm order per round
                    String armName = arm == 0 ? "single" : arm == 1 ? "history" : "state";
                    for (Row r : scripts) {
                        String previous = "";
                        ConversationState state = arm == 2 ? new ConversationState(model) : null;
                        for (int i = 0; i < r.turns.size(); i++) {
                            String turn = r.turns.get(i);
                            long begin = System.nanoTime(), calls;
                            if (arm == 0) {
                                model.inspect(turn);
                                calls = 1;
                            } else if (arm == 1) {
                                IntentModel.Score current = model.inspect(turn);
                                calls = 1;
                                if (!previous.isEmpty() && current.finding.level != Pressure.Level.WARNING) {
                                    IntentModel.Score combined = model.inspect(previous + " " + turn);
                                    calls++;
                                    if (combined.finding.level.compareTo(current.finding.level) > 0) {
                                        model.inspect(previous);
                                        calls++;
                                    }
                                }
                            } else {
                                long before = state.modelCalls();
                                state.analyze(turn);
                                calls = state.modelCalls() - before;
                            }
                            long nanos = System.nanoTime() - begin;
                            timingLines.add(String.join("\t", armName, r.id,
                                Integer.toString(i + 1), Long.toString(nanos), Long.toString(calls)));
                            if (arm == 1) previous = appendHistory(previous, turn);
                        }
                    }
                }
            }
            Files.write(Path.of(args[3]), timingLines);
            System.out.printf(Locale.ROOT,
                "Scored %d scripts, %d prefixes; prefix isolation verified; %d timing rows%n",
                scripts.size(), resultLines.size(), timingLines.size());
        }
    }
}
