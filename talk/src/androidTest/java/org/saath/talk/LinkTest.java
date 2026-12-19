package org.saath.talk;

import android.app.*;
import android.os.Bundle;
import java.io.*;
import java.net.*;
import java.nio.*;
import java.util.concurrent.*;
import org.saath.detector.*;

public final class LinkTest extends Instrumentation {
    @Override public void onCreate(Bundle b){super.onCreate(b);start();}
    @Override public void onStart(){
        Bundle out=new Bundle();
        ExecutorService pool=Executors.newCachedThreadPool();
        int result=Activity.RESULT_CANCELED;
        try(Link a=new Link();Link b=new Link()){
            for(String invalid:new String[]{"8.8.8.8","localhost","192.168.1.999","127.0.0.1"}){
                try{Link.address(invalid);throw new AssertionError();}catch(IOException expected){}
            }
            InetAddress local=InetAddress.getLoopbackAddress();
            a.listen(local,0);
            Future<String> first=pool.submit(()->a.connect(null,0,"test-a"));
            Future<String> second=pool.submit(()->b.connect(local,a.port(),"test-b"));
            String code;
            try{code=first.get(20,TimeUnit.SECONDS);}
            catch(ExecutionException e){
                Throwable root=e;
                while(root.getCause()!=null)root=root.getCause();
                out.putString("server",root.toString());
                second.get(15,TimeUnit.SECONDS);throw e;
            }
            if(!code.equals(second.get()))throw new AssertionError();
            out.putBoolean("pair_match",true);
            a.approve();
            Future<Void> accepting=pool.submit(()->{a.awaitBoth();return null;});
            try{a.output();throw new AssertionError();}catch(IOException expected){}
            b.approve();b.awaitBoth();accepting.get(5,TimeUnit.SECONDS);
            out.putBoolean("media_gate",true);
            byte[] raw=new byte[8*16000*4];
            try(InputStream in=getContext().getAssets().open("en.pcm")){
                int offset=0,n;
                while(offset<raw.length&&(n=in.read(raw,offset,raw.length-offset))>0)offset+=n;
                if(offset==0)throw new IOException();
            }
            ByteBuffer data=ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN);
            ByteBuffer pcm=ByteBuffer.allocate(raw.length/2).order(ByteOrder.LITTLE_ENDIAN);
            while(data.hasRemaining())pcm.putShort((short)(Math.max(-1f,Math.min(1f,data.getFloat()))*32767));
            CompletableFuture<Detector.Result> hit=new CompletableFuture<>();
            try(Detector detector=Detector.forScamDetection(getTargetContext().getAssets(),null,false);
                CallSession session=new CallSession(detector,hit::complete,()->hit.completeExceptionally(new IOException()))){
                Future<Void> receiving=pool.submit(()->{
                    try{Media.receive(a,session,null,()->hit.completeExceptionally(new IOException()));}
                    catch(IOException e){if(!hit.isDone())hit.completeExceptionally(e);}
                    return null;
                });
                OutputStream stream=b.output();
                for(int i=0;i<pcm.capacity();i+=640)stream.write(pcm.array(),i,640);
                Detector.Result r=hit.get(45,TimeUnit.SECONDS);
                out.putString("level",r.finding.level.name());
                if(r.transcript.trim().isEmpty())throw new AssertionError("empty ASR");
                out.putBoolean("speech",true);
                b.close();receiving.get(5,TimeUnit.SECONDS);
                session.finishInput();
                result=Activity.RESULT_OK;
            }
        }catch(Throwable e){out.putString("failure",android.util.Log.getStackTraceString(e).substring(0,Math.min(1200,android.util.Log.getStackTraceString(e).length())));}
        finally{pool.shutdownNow();finish(result,out);}
    }
}
