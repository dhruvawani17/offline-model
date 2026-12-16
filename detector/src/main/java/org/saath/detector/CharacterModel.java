package org.saath.detector;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Word-boundary character TF-IDF. Optional offline lab model, no per-message persistence. */
final class CharacterModel {
    private final Map<String,Integer> index=new HashMap<>();
    private final float[] idf,weight;
    private final double bias;
    CharacterModel(InputStream stream)throws IOException {
        try(DataInputStream input=new DataInputStream(new BufferedInputStream(stream))){
            if(input.readInt()!=0x53413231)throw new IOException("Unknown format");
            int n=input.readInt();
            if(n<=0 || n>50000)throw new IOException("Unexpected table size");
            bias=input.readDouble();
            idf=new float[n];weight=new float[n];
            for(int i=0;i<n;i++){
                byte[] key=new byte[input.readUnsignedByte()];
                input.readFully(key);index.put(new String(key,StandardCharsets.UTF_8),i);
                idf[i]=input.readFloat();weight[i]=input.readFloat();
                if(!Float.isFinite(idf[i]) || !Float.isFinite(weight[i]))throw new IOException();
            }
            if(!Double.isFinite(bias)||index.size()!=n||input.read()!=-1)throw new IOException("Malformed table");
        }
    }
    double score(String normalized){
        Map<Integer,Integer> counts=new HashMap<>();
        for(String word:normalized.split(" ")){
            if(word.isEmpty())continue;
            int[] text=(" "+word+" ").codePoints().toArray();
            for(int n=2;n<=5;n++){
                int size=Math.min(text.length,n);
                for(int i=0;i+size<=text.length;i++){
                    Integer j=index.get(new String(text,i,size));
                    if(j!=null)counts.merge(j,1,Integer::sum);
                }
                if(size==text.length)break;
            }
        }
        double dot=0,norm=0;
        for(Map.Entry<Integer,Integer> e:counts.entrySet()){
            int j=e.getKey();
            double tfidf=(1.0+Math.log(e.getValue()))*idf[j];
            dot+=tfidf*weight[j];norm+=tfidf*tfidf;
        }
        return 1.0/(1.0+Math.exp(-bias-(norm>0?dot/Math.sqrt(norm):0)));
    }
}
