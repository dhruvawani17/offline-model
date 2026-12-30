package org.saath.detector;

import android.content.res.AssetManager;
import ai.onnxruntime.OrtSession;
import java.util.Arrays;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.function.Consumer;

/** One recognizer, one bounded PCM queue. Voice frames match CallSession's 8 s / 4 s grid. */
public final class HindiLite implements AutoCloseable {
    public static final int STEP=4000;
    private static final android.os.Handler timer=new android.os.Handler(android.os.Looper.getMainLooper());
    private static LiveHindi spare;
    private static final Runnable expire=()->{
        LiveHindi old;
        synchronized(HindiLite.class){old=spare;spare=null;}
        if(old!=null)new Thread(old::close,"release-ctc").start();
    };
    private static LiveHindi take(AssetManager assets){
        synchronized(HindiLite.class){
            if(spare!=null){
                timer.removeCallbacks(expire);
                LiveHindi result=spare;spare=null;return result;
            }
        }
        return new LiveHindi(assets,true);
    }
    private static void recycle(LiveHindi model){
        model.reset();
        synchronized(HindiLite.class){
            if(spare==null){
                spare=model;
                timer.postDelayed(expire,30000);
                return;
            }
        }
        model.close();
    }
    // Bound startup buffering to 1.024 MB. Never hide overruns or mix discontinuous speech.
    private final ArrayBlockingQueue<float[]> queue=new ArrayBlockingQueue<>(64);
    private final Thread worker;
    private final Runnable failure;
    private final float[] stop=new float[0];
    private float[] block=new float[STEP];
    private int used;
    private volatile boolean closed;
    public volatile int offered,processed,frames,windows;
    public volatile long initMs;
    public volatile boolean failed;

    public HindiLite(AssetManager assets,Runnable warning,Consumer<Float> voice,Runnable failure){
        this.failure=failure;
        worker=new Thread(()->run(assets,warning,voice),"saath-lite");
        worker.start();
    }
    private void fail(){
        if(!closed){failed=true;closed=true;failure.run();}
    }
    public void offer(short[] pcm,int n){
        if(closed)return;
        for(int i=0;i<n;i++){
            block[used++]=pcm[i]/32768f;
            if(used==block.length){
                offered++;
                if(!queue.offer(block)){fail();return;}
                used=0;block=new float[STEP];
            }
        }
    }
    private void run(AssetManager assets,Runnable warning,Consumer<Float> voice){
        long start=System.nanoTime();
        float[] ring=new float[8*Detector.RATE];
        int size=0,index=0;
        float a=Float.NaN,b=Float.NaN;
        LiveHindi speech=null;
        try(OrtSession acoustic=Detector.openAcoustic(assets,"",1)){
            speech=take(assets);
            initMs=(System.nanoTime()-start)/1000000;
            while(!closed){
                float[] next=queue.take();
                if(next==stop)break;
                try{
                    if(speech.step(next)&&!closed)warning.run();
                    System.arraycopy(next,0,ring,size,next.length);
                    size+=next.length;
                    while(acoustic!=null && index<2 && size>=Detector.FRAME+index*(Detector.FRAME/2)){
                        float score=Detector.scoreFrame(acoustic,ring,index*Detector.FRAME/2);
                        if(index==0)a=score;else b=score;
                        index++;frames++;
                    }
                    if(size==ring.length){
                        if(acoustic!=null && !closed)voice.accept(!Float.isFinite(a)?b:!Float.isFinite(b)?a:(a+b)/2);
                        windows++;index=0;size/=2;
                        System.arraycopy(ring,size,ring,0,size);
                    }
                    processed++;
                }finally{Arrays.fill(next,0);}
            }
        }catch(Exception|LinkageError e){fail();}
        finally{
            Arrays.fill(ring,0);
            float[] f;
            while((f=queue.poll())!=null)Arrays.fill(f,0);
            if(speech!=null){
                if(failed)speech.close();else recycle(speech);
            }
        }
    }
    /** Test-only drain, after the last packet. */
    public void drain()throws InterruptedException{
        if(!closed && !queue.offer(stop,10,java.util.concurrent.TimeUnit.SECONDS))fail();
        worker.join(15000);
        if(worker.isAlive())fail();
    }
    @Override public void close(){
        closed=true;Arrays.fill(block,0);queue.offer(stop);
    }
}
