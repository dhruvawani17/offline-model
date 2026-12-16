package org.saath.detector;
import java.nio.file.*;
import java.util.Locale;
/** Reads local benchmark vectors. Output contains no transcripts. */
public final class Audit21 {
    public static void main(String[] args)throws Exception{
        try(IntentModel m=new IntentModel(null,args[0]+"/")){
            for(String line:Files.readAllLines(Path.of(args[1]))){
                String[] p=line.split("\t",3);
                var score=m.inspect(p[1]);
                System.out.printf(Locale.ROOT,"%s\t%.9f\t%s\t%s\t%s\t%s%n",
                    p[0],score.risk,score.finding.level,score.enoughEvidence,
                    Pressure.inspect(p[1]).level,IntentModel.normalize(p[1]).equals(p[2]));
            }
        }
    }
}
