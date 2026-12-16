package org.saath.detector;
import java.nio.file.*;
import java.util.*;

public class CharacterTest {
    public static void main(String[] args)throws Exception{
        Path v=Path.of(args[1]);
        CharacterModel m=new CharacterModel(Files.newInputStream(Path.of(args[0],"saath21.bin")));
        try(IntentModel engine=new IntentModel(null,args[0]+"/",true)){
            List<String> vectors=Files.readAllLines(v.resolve("audit_input.tsv"));
            List<String> scores=Files.readAllLines(Path.of("reports/v21/decisions.csv"));
            Path policy=Path.of(args.length>2?args[2]:"reports/v22/policy.tsv");
            List<String> expected=Files.readAllLines(policy);
            if(expected.size()!=vectors.size()+1)throw new AssertionError("Policy snapshot rows: "+expected.size());
            double max=0;
            for(int i=0;i<vectors.size();i++){
                String[] input=vectors.get(i).split("\t"),col=scores.get(i+1).split(",");
                String[] p=expected.get(i+1).split("\t");
                if(Integer.parseInt(p[0])!=i)throw new AssertionError("Policy row order "+i);
                double charExpected=Double.parseDouble(col[13]);
                double pchar=m.score(IntentModel.normalize(input[1]));
                max=Math.max(max,Math.abs(pchar-charExpected));
                var actual=engine.inspect(input[1]);
                if(!actual.finding.level.name().equals(p[3]))throw new AssertionError("Stage 22 decision "+i+": "+actual.finding.level+" != "+p[3]);
            }
            if(max>.00001)throw new AssertionError(max);
            System.out.printf(Locale.ROOT,"Text parity %d, max score difference %.9f, Stage 22 policy decisions checked%n",vectors.size(),max);
            for(String mode:new String[]{"hi","hi-en","mr","bn","ta","te","kn","ml","gu","all-auto"}){
                int alerts=0,n=0;
                for(String row:Files.readAllLines(v.getParent().resolve("final-eval-"+mode+".tsv"))){
                    String[] r=row.split("\t",-1);
                    if(r[1].equals("speech"))continue;
                    n++;
                    if(engine.inspect(r[9]).finding.level!=Pressure.Level.INCONCLUSIVE || r[8].equals("TRANSLATION_REVIEW"))alerts++;
                }
                System.out.println(mode+","+n+","+alerts);
            }
        }
    }
}
