package org.saath.detector;

import java.nio.file.*;
import java.util.Locale;

/** Replays local benchmark vectors through the deterministic and Lab policy stacks. */
public final class Audit22 {
    public static void main(String[] args) throws Exception {
        try (IntentModel v2 = new IntentModel(null, args[0] + "/", false);
             IntentModel lab = new IntentModel(null, args[0] + "/", true)) {
            for (String line : Files.readAllLines(Path.of(args[1]))) {
                String[] p = line.split("\t", 3);
                IntentModel.Score a = v2.inspect(p[1]);
                IntentModel.Score b = lab.inspect(p[1]);
                System.out.printf(Locale.ROOT, "%s\t%.9f\t%s\t%s\t%s\t%s\t%.9f\t%s\t%s%n",
                        p[0], a.risk, a.finding.level, a.enoughEvidence,
                        Pressure.inspect(p[1]).level, Pressure.isBenign(p[1]),
                        b.risk, b.finding.level, b.enoughEvidence);
            }
        }
    }
}
