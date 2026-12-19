package org.saath.detector;

import java.nio.file.*;
import java.util.*;

/** Resample archived synthetic partials. No audio inference or wall-clock claims. */
public final class PartialReplay {
    public static void main(String[] args)throws Exception{
        for(String suite:List.of("voices","offsets")){
            Map<String,Integer> cue=new HashMap<>(),first=new HashMap<>();
            Set<String> positives=new HashSet<>();
            for(String row:Files.readAllLines(Path.of(".local-build/ml/v27/suites",suite,"manifest.tsv"))){
                String[] f=row.split("\t");
                cue.put(f[0],Integer.parseInt(f[2]));
                if(f[1].equals("1"))positives.add(f[0]);
            }
            Map<String,String> latest=new HashMap<>();
            Map<String,Pressure.Cue> pending=new HashMap<>();
            Map<String,Integer> count=new HashMap<>();
            for(String row:Files.readAllLines(Path.of(".local-build/ml/v29/chunks-"+suite+".tsv"))){
                String[] f=row.split("\t",-1);
                String id=f[0];
                int time=Integer.parseInt(f[1]);
                if(!f[10].isEmpty())latest.put(id,f[10].trim().replaceAll("\\s+"," "));
                if(time%400!=0)continue;
                count.merge(id,1,Integer::sum);
                String text=latest.getOrDefault(id,"");
                String tail=text.substring(Math.max(0,text.length()-160));
                Pressure.Cue signal=Boolean.getBoolean("lite")?LiveHindi.liteSignal(tail):LiveHindi.signal(tail);
                if(signal!=null && (pending.get(id)==signal || Boolean.getBoolean("single")))first.putIfAbsent(id,time);
                pending.put(id,signal);
            }
            if(!count.keySet().equals(cue.keySet()) || count.values().stream().anyMatch(n->n!=50))
                throw new AssertionError("Incomplete suite");
            int tp=0,fp=0,early=0,timely=0;
            for(String id:first.keySet()){
                int delay=first.get(id)-cue.get(id);
                if(!positives.contains(id)){fp++;System.out.println("False warning "+id+" at "+first.get(id));}
                else if(delay<0)early++;
                else {tp++;if(delay<=5000)timely++;}
            }
            System.out.printf("%s positives=%d benign=%d detected=%d timely=%d premature=%d false=%d%n",
                suite,positives.size(),cue.size()-positives.size(),tp,timely,early,fp);
        }
    }
}
