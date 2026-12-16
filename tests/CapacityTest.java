package org.saath.detector;
import java.nio.file.*;
import java.util.*;

public class CapacityTest {
    public static void main(String[] args)throws Exception{
        Path folder=Path.of(args[1]);
        try(IntentModel nano=new IntentModel(null,args[0]+"/");
            ResearchCascade m=new ResearchCascade(nano,Files.readAllBytes(folder.resolve("model.onnx")),
                    Files.newInputStream(folder.resolve("vocab.txt")),Double.parseDouble(args[2]))){
            double max=0;List<Long> duration=new ArrayList<>();int second=0,extra=0;
            for(String line:Files.readAllLines(folder.resolve("parity.tsv"))){
                String[] row=line.split("\t");
                long start=System.nanoTime();
                long[] tokens=m.encode(row[0]);
                double p=m.predict(tokens);
                duration.add(System.nanoTime()-start);
                if(!Arrays.equals(tokens,Arrays.stream(row[1].split(" ")).mapToLong(Long::parseLong).toArray()))
                    throw new AssertionError("Token mismatch at "+duration.size());
                max=Math.max(max,Math.abs(p-Double.parseDouble(row[2])));
                var result=m.inspect(row[0]);
                if(Double.isFinite(result.secondary))second++;
                if(result.wouldAddReview)extra++;
            }
            Collections.sort(duration);
            if(max>.002)throw new AssertionError("Score mismatch");
            System.out.printf(Locale.ROOT,"%s,%d,%.9f,%.3f,%d,%d%n",folder.getFileName(),duration.size(),
                max,duration.get((int)Math.ceil(.95*duration.size())-1)/1e6,second,extra);
        }
    }
}
