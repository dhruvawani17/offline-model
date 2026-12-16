package org.saath.detector;
import java.nio.file.*;
public final class MessageTest {
    public static void main(String[] args)throws Exception{
        try(IntentModel model=new IntentModel(null,args[0]+"/")){
            for(String line:Files.readAllLines(Path.of(args[1]))){
                String[] r=line.split("\t",3);
                var result=model.inspect(r[2]);
                System.out.println(r[0]+"\t"+r[1]+"\t"+LocalSignals.inspect(r[2]).level+"\t"+result.finding.level);
            }
        }
    }
}
