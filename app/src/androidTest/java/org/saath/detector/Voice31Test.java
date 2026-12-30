package org.saath.detector;

import android.content.res.AssetManager;
import android.os.Bundle;
import android.os.SystemClock;
import java.io.*;
import java.nio.*;
import java.util.*;
import ai.onnxruntime.OrtSession;

/** Android parity of Dhwani, with the same frame offsets and silence gate as HindiLite. */
public final class Voice31Test {
    public static void run(AssetManager assets, AssetManager test, Bundle results)throws Exception{
        String[] files=test.list("voice31");
        if(files==null || files.length!=181)throw new IOException("Voice holdout incomplete");
        Arrays.sort(files);
        Map<String,int[]> counts=new TreeMap<>();
        long start=SystemClock.elapsedRealtime();
        try(OrtSession net=Detector.openAcoustic(assets,"",1)){
            if(net==null)throw new IOException("Build with -Pdhwani=true");
            byte[] raw=new byte[256000];
            float[] pcm=new float[128000];
            for(String file:files){
                String group=file.substring(0,file.indexOf('_'));
                int[] stats=counts.computeIfAbsent(group,k->new int[3]);
                try(DataInputStream in=new DataInputStream(test.open("voice31/"+file))){
                    in.readFully(raw);
                    if(in.read()!=-1)throw new IOException("Length mismatch");
                }
                ShortBuffer words=ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer();
                for(int i=0;i<pcm.length;i++)pcm[i]=words.get()/32768f;
                float a=Detector.scoreFrame(net,pcm,0),b=Detector.scoreFrame(net,pcm,Detector.FRAME/2);
                float score=!Float.isFinite(a)?b:!Float.isFinite(b)?a:(a+b)/2;
                stats[0]++;
                if(Float.isFinite(score)){stats[1]++;if(score>=3)stats[2]++;}
            }
        }
        for(Map.Entry<String,int[]> item:counts.entrySet())results.putString(item.getKey(),Arrays.toString(item.getValue()));
        results.putLong("voice31_ms",SystemClock.elapsedRealtime()-start);
    }
}
