package org.saath.detector;

import ai.onnxruntime.*;
import java.util.*;
import java.nio.LongBuffer;
import java.nio.charset.StandardCharsets;
import java.io.*;

/** Lab-only shadow inference on the host's own packaged weights. Never overrides the app decision. */
public final class ResearchCascade implements AutoCloseable {
    private final OrtEnvironment env=OrtEnvironment.getEnvironment();
    private final OrtSession session;
    private final Map<String,Integer> vocab=new HashMap<>();
    private final IntentModel first;
    private final double temperature;
    public static final class Comparison {
        public final IntentModel.Score original;
        public final double secondary;
        public final boolean wouldAddReview;
        Comparison(IntentModel.Score primary,double value){
            original=primary;secondary=value;
            wouldAddReview=value>=.8 && primary.finding.level==Pressure.Level.INCONCLUSIVE;
        }
    }
    /** Caller owns Nano. Use only a trusted, packaged model and its matching vocabulary. */
    public ResearchCascade(IntentModel nano,byte[] model,InputStream words,double t)throws Exception{
        first=Objects.requireNonNull(nano);
        if(!Double.isFinite(t)||t<=0)throw new IllegalArgumentException();
        temperature=t;
        try(BufferedReader in=new BufferedReader(new InputStreamReader(words,StandardCharsets.UTF_8))){
            for(String line;(line=in.readLine())!=null;)vocab.put(line,vocab.size());
        }
        if(!Integer.valueOf(0).equals(vocab.get("[PAD]")) || !vocab.containsKey("[UNK]") ||
                !vocab.containsKey("[CLS]") || !vocab.containsKey("[SEP]"))throw new IOException("Wrong vocabulary");
        try(OrtSession.SessionOptions opts=new OrtSession.SessionOptions()){
            opts.setIntraOpNumThreads(2);opts.setInterOpNumThreads(1);
            session=env.createSession(model,opts);
        }
    }
    // Greedy word-piece segmentation of V2-normalized text. Truncate including [CLS]/[SEP].
    long[] encode(String text){
        long[] ids=new long[48];int n=0;ids[n++]=vocab.get("[CLS]");
        for(String w:IntentModel.normalize(text).split(" ")){
            if(w.isEmpty())continue;
            if(n==47)break;
            int[] cs=w.codePoints().toArray();
            int[] pieces=new int[Math.min(100,cs.length)];
            int count=0;
            if(cs.length<=100){
                for(int i=0;i<cs.length;){
                    int end=cs.length;Integer found=null;
                    while(end>i){
                        found=vocab.get((i>0?"##":"")+new String(cs,i,end-i));
                        if(found!=null)break;
                        end--;
                    }
                    if(found==null){count=0;break;}
                    pieces[count++]=found;i=end;
                }
            }
            if(count==0)ids[n++]=vocab.get("[UNK]");
            for(int i=0;i<count && n<47;i++)ids[n++]=pieces[i];
        }
        ids[n]=vocab.get("[SEP]");return ids;
    }
    double predict(long[] ids)throws OrtException {
        try(OnnxTensor x=OnnxTensor.createTensor(env,LongBuffer.wrap(ids),new long[]{1,48});
            OrtSession.Result out=session.run(Collections.singletonMap("ids",x))){
            return 1/(1+Math.exp(-((float[])out.get(0).getValue())[0]/temperature));
        }
    }
    /** INCONCLUSIVE remains inconclusive. Compare the suggested review offline. */
    public synchronized Comparison inspect(String text)throws OrtException{
        IntentModel.Score primary=first.inspect(text);
        boolean second=primary.finding.level!=Pressure.Level.WARNING &&
                (!primary.enoughEvidence || (primary.risk>=.15 && primary.risk<=.85));
        return new Comparison(primary,second && !IntentModel.normalize(text).isEmpty()?predict(encode(text)):Double.NaN);
    }
    public synchronized void close()throws OrtException{session.close();}
}
