package org.saath.detector;
import java.util.*;
import java.nio.file.*;
public class IntentTest {
    public static void main(String[] args)throws Exception {
        try(IntentModel model=new IntentModel(null,args[0]+"/")){
            double max=0;
            List<Long> elapsed=new ArrayList<>();
            for(String line:Files.readAllLines(Path.of(args[1],"parity.tsv"))){
                String[] fields=line.split("\t");
                long t=System.nanoTime();
                IntentModel.Score p=model.inspect(fields[0]);
                elapsed.add(System.nanoTime()-t);
                if(fields[0].split(" ").length<=40)
                    max=Math.max(max,Math.abs(p.risk-Double.parseDouble(fields[1])));
            }
            Collections.sort(elapsed);
            System.err.printf(Locale.ROOT,"Java vs Python, %d items, max delta %.8f, p95 %.3f ms%n",
                    elapsed.size(),max,elapsed.get(elapsed.size()*95/100)/1e6);
            if(max>.002)throw new AssertionError(max);
            for(String line:Files.readAllLines(Path.of(args[1],"text-input.tsv"))){
                String[] fields=line.split("\t");
                var p=model.inspect(fields[1]);
                System.out.printf(Locale.ROOT,"%s\t%s\t%s\t%.6f\t%s%n",fields[0],Pressure.inspect(fields[1]).level,
                        p.finding.level,p.risk,p.enoughEvidence);
            }
        }
    }
}
