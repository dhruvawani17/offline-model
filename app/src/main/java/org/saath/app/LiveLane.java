package org.saath.app;

import android.content.res.AssetManager;
import java.util.Arrays;
import java.util.concurrent.ArrayBlockingQueue;
import org.saath.detector.LiveHindi;

/** Never block the downlink. Reset context if a packet was dropped. */
final class LiveLane implements AutoCloseable {
    private final ArrayBlockingQueue<float[]> queue=new ArrayBlockingQueue<>(2);
    private float[] block=new float[LiveHindi.STEP];
    private int used;
    private volatile boolean closed,gap;
    LiveLane(AssetManager assets,Runnable warn,Runnable failure){
        new Thread(()->{
            try(LiveHindi model=new LiveHindi(assets)){
                while(!closed){
                    float[] next=queue.take();
                    if(closed)break;
                    if(gap){gap=false;model.reset();}
                    try{if(model.step(next)&&!closed)warn.run();}
                    finally{Arrays.fill(next,0);}
                }
            }catch(Exception|LinkageError e){if(!closed)failure.run();}
            finally{closed=true;clear();}
        },"saath-hindi").start();
    }
    void offer(short[] pcm,int length){
        if(closed)return;
        for(int i=0;i<length;i++){
            block[used++]=pcm[i]/32768f;
            if(used==block.length){
                if(!queue.offer(block)){clear();gap=true;queue.offer(block);}
                block=new float[LiveHindi.STEP];used=0;
            }
        }
    }
    private void clear(){
        float[] f;
        while((f=queue.poll())!=null)Arrays.fill(f,0);
    }
    public void close(){closed=true;clear();Arrays.fill(block,0);queue.offer(new float[0]);}
}
