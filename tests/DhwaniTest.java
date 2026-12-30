package org.saath.detector;

import ai.onnxruntime.OrtSession;
import java.io.*;
import java.nio.*;
import java.nio.file.*;
import java.util.*;

/** Host-only Dhwani regression. Prints aggregates, never PCM or individual identifiers. */
public final class DhwaniTest {
    public static void main(String[] args) throws Exception {
        if(Detector.FRAME!=48000)throw new AssertionError();
        float[] x=new float[48001];
        for(int i=1;i<x.length;i++)x[i]=(i%2==0?.75f:-.25f);
        float[] normalized=Detector.normalizeDhwani(x,1);
        if(Math.abs(normalized[0]+.5/Math.sqrt(.25+1e-5))>1e-6 || x[1]!=-.25f)
            throw new AssertionError();
        try(OrtSession model=Detector.openAcoustic(null,"",2)){
            if(model==null)throw new IOException("Set -Dsaath.dhwani to the verified ONNX file");
            if(!Float.isNaN(Detector.scoreFrame(model,new float[48000],0)))throw new AssertionError();
            float[] tone=new float[48000];
            for(int i=0;i<tone.length;i++)tone[i]=(float)(.2*Math.sin(2*Math.PI*440*i/16000));
            float margin=Detector.scoreFrame(model,tone,0);
            if(!Float.isFinite(margin))throw new AssertionError();
            System.out.println("Synthetic tone fake minus real = "+margin);
            if(args.length==0)return;
            Map<String,int[]> counts=new TreeMap<>();
            List<Long> times=new ArrayList<>();
            File[] files=new File(args[0]).listFiles((dir,name)->name.endsWith(".pcm"));
            if(files==null || files.length!=181)throw new IOException("Expected 181 regression clips");
            Arrays.sort(files);
            for(File f:files){
                int[] row=counts.computeIfAbsent(f.getName().split("_")[0],k->new int[3]);
                ShortBuffer raw=ByteBuffer.wrap(Files.readAllBytes(f.toPath())).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer();
                float[] pcm=new float[raw.remaining()];
                for(int i=0;i<pcm.length;i++)pcm[i]=raw.get()/32768f;
                double sum=0;
                int n=0;
                for(int pos=0;pos<=Detector.FRAME/2;pos+=Detector.FRAME/2){
                    long t=System.nanoTime();
                    float score=Detector.scoreFrame(model,pcm,pos);
                    if(Float.isFinite(score)){
                        times.add(System.nanoTime()-t);
                        sum+=score;
                        n++;
                    }
                }
                row[0]++;
                if(n>0){row[1]++;if(sum/n>=3)row[2]++;}
            }
            counts.forEach((key,value)->System.out.println(key+" "+Arrays.toString(value)));
            Collections.sort(times);
            System.out.println("Scored frames "+times.size()+" median ms "+times.get(times.size()/2)/1e6);
        }
    }
}
