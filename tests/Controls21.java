package org.saath.detector;
import java.nio.file.*;
import java.util.*;
public final class Controls21 {
    public static void main(String[] args)throws Exception{
        Path v=Path.of(".local-build/ml/v21");
        CharacterModel m=new CharacterModel(Files.newInputStream(v.resolve("asr21.bin")));
        double max=0;
        for(String line:Files.readAllLines(v.resolve("adapt-parity.tsv"))){
            String[] parts=line.split("\t");
            max=Math.max(max,Math.abs(m.score(parts[0])-Double.parseDouble(parts[1])));
        }
        if(max>.00001)throw new AssertionError("Adapted score parity");
        TreeMap<String,int[]> outcomes=new TreeMap<>();
        List<String> lines=Files.readAllLines(v.resolve("control.tsv"));
        if(lines.size()!=108)throw new AssertionError("Expected 108 controls");
        try(IntentModel original=new IntentModel(null,v.resolve("assets")+"/");
            IntentModel lab=new IntentModel(null,v.resolve("assets")+"/",true)){
            for(String line:lines){
                String[] r=line.split("\t",-1);
                int[] by=outcomes.computeIfAbsent(r[0],k->new int[5]);by[0]++;
                var a=original.inspect(r[9]);var b=lab.inspect(r[9]);
                boolean flag=a.finding.level!=Pressure.Level.INCONCLUSIVE;
                if(flag)by[1]++;
                if(b.finding.level!=Pressure.Level.INCONCLUSIVE)by[2]++;
                if(flag || ((!a.enoughEvidence || (a.risk>=.15 && a.risk<=.85))
                        && m.score(IntentModel.normalize(r[9]))>=.8))by[3]++;
                if(!a.enoughEvidence)by[4]++;
            }
        }
        if(outcomes.size()!=9)throw new AssertionError();
        System.out.println("pack,n,v2_alerts,lab_alerts,adapted_alerts,v2_limited");
        int[] total=new int[5];
        for(var x:outcomes.entrySet()){
            int[] a=x.getValue();if(a[0]!=12)throw new AssertionError();
            for(int i=0;i<a.length;i++)total[i]+=a[i];
            System.out.printf("%s,%d,%d,%d,%d,%d%n",x.getKey(),a[0],a[1],a[2],a[3],a[4]);
        }
        System.out.printf("total,%d,%d,%d,%d,%d%n",total[0],total[1],total[2],total[3],total[4]);
    }
}
