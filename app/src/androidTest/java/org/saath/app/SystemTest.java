package org.saath.app;

import android.app.*;
import android.os.*;
import android.telecom.Call;
import java.io.*;
import java.nio.*;
import java.util.concurrent.*;
import org.saath.detector.*;

public final class SystemTest extends Instrumentation {
    private Bundle options;
    private boolean installed;
    @Override public void onCreate(Bundle args){super.onCreate(args);options=args;start();}
    @Override public void onStart(){
        Bundle metrics=new Bundle();
        int code=Activity.RESULT_CANCELED;
        try{
            installed=java.util.Arrays.asList(getTargetContext().getAssets().list("dhwani")).contains("best_model.onnx");
            metrics.putBoolean("voice_model_installed",installed);
            if(!BuildConfig.SYSTEM_PHONE)throw new AssertionError();
            if(options.containsKey("voice31")){
                Voice31Test.run(getTargetContext().getAssets(),getContext().getAssets(),metrics);
                finish(Activity.RESULT_OK,metrics);return;
            }
            if(options.containsKey("controls30")){
                controls(metrics);
                finish(Activity.RESULT_OK,metrics);return;
            }
            if(options.containsKey("lite")){
                lite(metrics);
                finish(Activity.RESULT_OK,metrics);return;
            }
            if(options.containsKey("paced")){
                paced(metrics);
                finish(Activity.RESULT_OK,metrics);return;
            }
            if(options.containsKey("live")){
                live(metrics);
                finish(Activity.RESULT_OK,metrics);return;
            }
            if(options.containsKey("preview")){
                preview(metrics);
                finish(Activity.RESULT_OK,metrics);return;
            }
            if(options.containsKey("early")){
                early(metrics);
                finish(Activity.RESULT_OK,metrics);return;
            }
            if(options.containsKey("stream")){
                stream(metrics);
                finish(Activity.RESULT_OK,metrics);return;
            }
            if(options.containsKey("padding")){
                int padding=Integer.parseInt(options.getString("padding"));
                int threads=Integer.parseInt(options.getString("threads","3"));
                try(Detector d=Detector.profileCall(getTargetContext().getAssets(),padding,threads)){
                    for(String name:options.getString("clips","en,hi,safe_english,safe_hi").split(",")){
                        byte[] raw=new byte[8*Detector.RATE*4];
                        try(InputStream in=getContext().getAssets().open(name+".pcm")){
                            int pos=0,n;
                            while(pos<raw.length&&(n=in.read(raw,pos,raw.length-pos))>0)pos+=n;
                        }
                        FloatBuffer floats=ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer();
                        float[] samples=new float[raw.length/4];
                        for(int i=0;i<samples.length;i++)samples[i]=(short)(32767*Math.max(-1f,Math.min(1f,floats.get())))/32768f;
                        Detector.Timings t=new Detector.Timings();
                        long begin=SystemClock.elapsedRealtime();
                        Detector.Result r=d.analyze(samples,t);
                        Bundle b=new Bundle();
                        b.putString("clip",name+" total="+(SystemClock.elapsedRealtime()-begin)+" voice="+t.diagnosticNs/1000000+" speech="+t.speechNs/1000000+" intent="+t.intentNs/1000000+" level="+r.finding.level+" voiceState="+VoiceCoverage.state(installed,r.windows)+(r.windows>0?" voiceSignal="+r.hasSyntheticSignal():""));
                        sendStatus(1,b);
                    }
                }
                finish(Activity.RESULT_OK,metrics);return;
            }
            metrics.putBoolean("privileged",SimMonitor.privileged(getTargetContext()));
            for(int mask=0;mask<64;mask++){
                boolean ok=SimMonitor.eligible((mask&1)!=0?1:2,(mask&2)!=0?Call.STATE_ACTIVE:Call.STATE_HOLDING,
                    (mask&4)!=0,(mask&8)!=0,(mask&16)!=0,(mask&32)!=0);
                if(ok!=(mask==63))throw new AssertionError();
            }
            metrics.putInt("gate_cases",64);
            byte[] bytes=new byte[Detector.RATE*8*4];
            try(InputStream in=getContext().getAssets().open("en.pcm")){
                int offset=0,n;
                while(offset<bytes.length && (n=in.read(bytes,offset,bytes.length-offset))>0)offset+=n;
                if(offset==0)throw new IOException();
            }
            FloatBuffer pcm=ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer();
            CompletableFuture<Detector.Result> done=new CompletableFuture<>();
            long start=SystemClock.elapsedRealtime();
            try(Detector detector=Detector.forSystemCall(getTargetContext().getAssets());
                CallSession session=new CallSession(detector,done::complete,()->done.completeExceptionally(new IOException()))){
                metrics.putLong("init_ms",SystemClock.elapsedRealtime()-start);
                short[] frame=new short[320];
                long begin=SystemClock.elapsedRealtime();
                while(pcm.hasRemaining()){
                    for(int i=0;i<frame.length;i++)frame[i]=(short)(32767*Math.max(-1f,Math.min(1f,pcm.get())));
                    SystemClock.sleep(20);
                    if(!session.offer(frame,frame.length))throw new AssertionError();
                }
                long sent=SystemClock.elapsedRealtime();
                Detector.Result r=done.get(60,TimeUnit.SECONDS);
                metrics.putLong("after_input_ms",SystemClock.elapsedRealtime()-sent);
                metrics.putLong("stream_ms",sent-begin);
                metrics.putString("risk",r.finding.level.name());
                metrics.putInt("voice_windows",r.windows);
                metrics.putFloat("voice_margin",r.medianSpoofMargin);
                metrics.putString("voice_state",VoiceCoverage.state(installed,r.windows));
                if(r.windows>0)metrics.putBoolean("voice_signal",r.hasSyntheticSignal());
                if(r.finding.level!=Pressure.Level.WARNING)throw new AssertionError();
                if(!VoiceCoverage.speech(installed,r.windows,r.medianSpoofMargin))
                    throw new AssertionError("Unexpected acoustic coverage");
                SimMonitor.Verdict v=new SimMonitor.Verdict();
                String warning=v.render(r);
                if(!warning.startsWith("Possible scam") || warning.contains("synthetic voice") ||
                        warning.contains("Voice unscorable") || warning.contains("Voice origin"))
                    throw new AssertionError("Unexpected call warning");
                Detector.Result quiet=detector.analyze(new float[8*Detector.RATE]);
                if(quiet.windows!=0 || !v.render(quiet).startsWith("Possible scam"))throw new AssertionError();
                metrics.putString("silence_voice_state",VoiceCoverage.state(installed,quiet.windows));
                if(installed)metrics.putBoolean("silence_abstention",true);
                code=Activity.RESULT_OK;
            }
        }catch(Throwable e){metrics.putString("failure",e.toString());}
        finish(code,metrics);
    }

    private void controls(Bundle metrics)throws Exception{
        if(!BuildConfig.LITE_HINDI)throw new AssertionError();
        String[] names=getContext().getAssets().list("controls30");
        if(names==null||names.length!=48)throw new IOException("Expected 48 public controls");
        java.util.Arrays.sort(names);
        for(String group:new String[]{"hi-","mix-"}){
            int count=0,warnings=0,positive=0,scored=0;
            long[] runtime=new long[24];
            for(String name:names){
                if(!name.startsWith(group))continue;
                byte[] raw=new byte[256000];
                try(DataInputStream in=new DataInputStream(getContext().getAssets().open("controls30/"+name))){
                    in.readFully(raw);
                    if(in.read()!=-1)throw new IOException("Unexpected length");
                }
                ShortBuffer pcm=ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer();
                boolean[] warn={false};
                float[] margin={Float.NaN};
                long start=SystemClock.elapsedRealtime();
                try(HindiLite lane=new HindiLite(getTargetContext().getAssets(),()->warn[0]=true,s->margin[0]=s,()->{})){
                    short[] frame=new short[320];
                    while(pcm.hasRemaining()){pcm.get(frame);lane.offer(frame,320);}
                    // Include slow cold starts in batch runtime. Never remove a failed clip.
                    while(lane.processed<32 && !lane.failed && SystemClock.elapsedRealtime()-start<60000)
                        SystemClock.sleep(10);
                    lane.drain();
                    if(lane.failed||lane.processed!=32||!VoiceCoverage.frames(installed,lane.windows,lane.frames)||lane.windows!=1)throw new AssertionError("Coverage "+name+" init="+lane.initMs+" processed="+lane.processed+" failed="+lane.failed);
                }
                runtime[count++]=SystemClock.elapsedRealtime()-start;
                if(warn[0])warnings++;
                if(Float.isFinite(margin[0])){scored++;if(margin[0]>=3)positive++;}
            }
            if(count!=24)throw new AssertionError();
            java.util.Arrays.sort(runtime);
            metrics.putString(group,"n="+count+" warnings="+warnings+" voice_state="+VoiceCoverage.state(installed,scored)+" voice_flags="+positive+" scorable="+scored+
                " batch_p50_ms="+(runtime[11]+runtime[12])/2+" batch_p95_ms="+runtime[22]);
            sendStatus(1,new Bundle(metrics));
        }
    }
    private void lite(Bundle metrics)throws Exception{
        if(!BuildConfig.LITE_HINDI)throw new AssertionError();
        java.util.concurrent.atomic.AtomicLong peak=new java.util.concurrent.atomic.AtomicLong();
        ScheduledExecutorService sampler=Executors.newSingleThreadScheduledExecutor();
        sampler.scheduleAtFixedRate(()->peak.accumulateAndGet(Debug.getPss(),Math::max),0,250,TimeUnit.MILLISECONDS);
        try{
            for(String id:options.getString("lite").split(",")){
                if(!id.matches("(Aman|Lekha)-(kyc|hospital|family|upi)-[01]"))throw new IllegalArgumentException();
                byte[] raw=new byte[640000];
                try(DataInputStream in=new DataInputStream(getContext().getAssets().open("early/"+id+".pcm"))){in.readFully(raw);}
                ShortBuffer pcm=ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer();
                int delay=Integer.parseInt(options.getString("delay","4"));
                if(delay<0||delay>60||delay%4!=0)throw new IllegalArgumentException();
                long start=SystemClock.elapsedRealtime();
                java.util.concurrent.atomic.AtomicLong first=new java.util.concurrent.atomic.AtomicLong(-1);
                try(HindiLite lane=new HindiLite(getTargetContext().getAssets(),
                        ()->first.compareAndSet(-1,SystemClock.elapsedRealtime()-start),score->{},()->first.set(-2))){
                    short[] frame=new short[320];
                    for(int i=0;i<1000+delay*50;i++){
                        if(i>=400&&i<400+delay*50)java.util.Arrays.fill(frame,(short)0);
                        else pcm.get(frame);
                        SystemClock.sleep(Math.max(0,start+20L*(i+1)-SystemClock.elapsedRealtime()));
                        lane.offer(frame,frame.length);
                    }
                    lane.drain();
                    long elapsed=SystemClock.elapsedRealtime()-start;
                    metrics.putString(id,"cue="+(8000+delay*1000)+" first="+first.get()+" blocks="+lane.processed+"/"+lane.offered+
                        " windows="+lane.windows+" frames="+lane.frames+" init="+lane.initMs+" elapsed="+elapsed+" peakKB="+peak.get());
                    if(lane.failed||lane.processed!=(20+delay)*4||lane.windows!=4+delay/4||!VoiceCoverage.frames(installed,lane.windows,lane.frames))
                        throw new AssertionError("coverage");
                }
            }
        }finally{sampler.shutdownNow();metrics.putLong("sampledPssKB",peak.get());}
    }
    private void paced(Bundle metrics)throws Exception{
        if(!BuildConfig.INCREMENTAL)throw new AssertionError();
        try(Detector d=Detector.forSystemCall(getTargetContext().getAssets())){
            for(String id:options.getString("paced").split(",")){
                if(!id.matches("(Aman|Lekha)-(kyc|hospital|family|upi)-[01]"))throw new IllegalArgumentException();
                byte[] raw=new byte[640000];
                try(DataInputStream in=new DataInputStream(getContext().getAssets().open("early/"+id+".pcm"))){in.readFully(raw);}
                ShortBuffer pcm=ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer();
                int extra=Integer.parseInt(options.getString("delay","0"));
                if(extra<0||extra>60)throw new IllegalArgumentException();
                long start=SystemClock.elapsedRealtime();
                java.util.concurrent.atomic.AtomicLong fast=new java.util.concurrent.atomic.AtomicLong(-1);
                StringBuffer baseline=new StringBuffer();
                int skips=0;
                try(LiveLane lane=new LiveLane(getTargetContext().getAssets(),
                        ()->fast.compareAndSet(-1,SystemClock.elapsedRealtime()-start),()->fast.set(-2));
                    CallSession session=new CallSession(d,r->baseline.append(r.finding.level).append("@")
                        .append(SystemClock.elapsedRealtime()-start).append(" "),()->baseline.append("FAIL "))){
                    short[] frame=new short[320];
                    for(int i=0;i<1000+extra*50;i++){
                        if(i>=400 && i<400+extra*50)java.util.Arrays.fill(frame,(short)0);
                        else pcm.get(frame);
                        SystemClock.sleep(Math.max(0,start+20L*(i+1)-SystemClock.elapsedRealtime()));
                        lane.offer(frame,frame.length);
                        if(!session.offer(frame,frame.length))skips++;
                    }
                    session.finishInput();
                    metrics.putString(id,"cue="+(8000+extra*1000)+" fast="+fast.get()+" baseline="+baseline+" skips="+skips);
                }
            }
        }
    }
    private void live(Bundle metrics)throws Exception{
        String[] files=getContext().getAssets().list("early");
        if(!BuildConfig.INCREMENTAL||files==null||files.length!=16)throw new AssertionError();
        java.util.List<Long> times=new java.util.ArrayList<>();
        try(LiveHindi model=new LiveHindi(getTargetContext().getAssets(),BuildConfig.LITE_HINDI)){
            for(String file:files){
                model.reset();
                int step=BuildConfig.LITE_HINDI?HindiLite.STEP:LiveHindi.STEP;
                int msPerBlock=step/16;
                byte[] raw=new byte[step*2];
                float[] block=new float[step];
                int first=-1;
                long lag=0;
                try(DataInputStream in=new DataInputStream(getContext().getAssets().open("early/"+file))){
                    for(int i=1;i<=20000/msPerBlock;i++){
                        in.readFully(raw);
                        ShortBuffer buf=ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer();
                        for(int j=0;j<block.length;j++)block[j]=buf.get()/32768f;
                        long t=SystemClock.elapsedRealtime();
                        boolean warning=model.step(block);
                        long ms=SystemClock.elapsedRealtime()-t;
                        times.add(ms);
                        lag=Math.max(0,lag-msPerBlock)+ms;
                        if(warning&&first<0)first=(int)(msPerBlock*i+lag);
                    }
                }
                metrics.putInt(file,first);
            }
        }
        java.util.Collections.sort(times);
        metrics.putLong("p95",times.get((int)Math.ceil(.95*times.size())-1));
        metrics.putLong("max",times.get(times.size()-1));
    }
    private void preview(Bundle metrics)throws Exception{
        if(!BuildConfig.EARLY_TEST)throw new AssertionError();
        try(Detector d=Detector.forSystemCall(getTargetContext().getAssets())){
            for(String id:new String[]{"Lekha-hospital-1","Aman-upi-0","Aman-upi-1"}){
                byte[] raw=new byte[16*Detector.RATE];
                try(DataInputStream in=new DataInputStream(getContext().getAssets().open("early/"+id+".pcm"))){
                    in.readFully(raw);in.readFully(raw);
                }
                ShortBuffer buf=ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer();
                long start=SystemClock.elapsedRealtime();
                long[] early={-1};
                CompletableFuture<Detector.Result> full=new CompletableFuture<>();
                try(CallSession session=new CallSession(d,full::complete,()->full.completeExceptionally(new IOException()),
                        r->early[0]=SystemClock.elapsedRealtime()-start)){
                    short[] frame=new short[320];
                    while(buf.hasRemaining()){
                        buf.get(frame);
                        SystemClock.sleep(Math.max(0,start+buf.position()/16-SystemClock.elapsedRealtime()));
                        if(!session.offer(frame,frame.length))throw new AssertionError();
                    }
                    Detector.Result result=full.get(40,TimeUnit.SECONDS);
                    metrics.putString(id,"earlyMs="+early[0]+" full="+result.finding.level+" windows="+result.windows);
                    if(!VoiceCoverage.speech(installed,result.windows,result.medianSpoofMargin) || (id.endsWith("-0") && early[0]>=0))throw new AssertionError();
                }
            }
        }
    }
    private void early(Bundle metrics)throws Exception{
        String[] files=getContext().getAssets().list("early");
        if(files==null || files.length!=16)throw new IOException("Missing synthetic pairs");
        int warned=0,fast=0,added=0,missed=0,fp=0,earlyFp=0;
        int prefix=Integer.parseInt(options.getString("early"));
        if(prefix<2000||prefix>4000)throw new IllegalArgumentException();
        try(Detector d=Detector.forSystemCall(getTargetContext().getAssets())){
            for(String file:files){
                byte[] raw=new byte[16*Detector.RATE];
                try(DataInputStream in=new DataInputStream(getContext().getAssets().open("early/"+file))){
                    in.readFully(raw);in.readFully(raw);
                }
                ShortBuffer buf=ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer();
                float[] samples=new float[8*Detector.RATE];
                for(int i=0;i<samples.length;i++)samples[i]=buf.get()/32768f;
                long start=SystemClock.elapsedRealtime();
                Detector.Result preview=d.analyze(java.util.Arrays.copyOf(samples,prefix*16));
                long ms=SystemClock.elapsedRealtime()-start;
                Detector.Result full=d.analyze(samples);
                boolean risk=file.endsWith("-1.pcm");
                boolean prior=full.finding.level==Pressure.Level.WARNING;
                boolean candidate=preview.finding.level==Pressure.Level.WARNING;
                if(risk){
                    if(prior)warned++;
                    if(candidate && ms+prefix<=5000)fast++;
                    if(candidate && !prior)added++;
                    if(!candidate && prior)missed++;
                }else{
                    if(prior)fp++;
                    if(candidate)earlyFp++;
                }
                Bundle b=new Bundle();
                b.putString("pair",file+" "+ms+" "+preview.finding.level+" "+full.finding.level+" "+full.hasSyntheticSignal());
                sendStatus(1,b);
            }
        }
        metrics.putString("counts","baseline="+warned+" fast="+fast+" added="+added+" late="+missed+" fp="+fp+" earlyFp="+earlyFp);
    }
    private void stream(Bundle metrics)throws Exception{
        String[] clips=options.getString("stream").split(",");
        short[] audio=new short[clips.length*8*Detector.RATE];
        for(int i=0;i<clips.length;i++){
            byte[] raw=new byte[8*Detector.RATE*4];
            try(InputStream in=getContext().getAssets().open(clips[i]+".pcm")){
                int pos=0,n;
                while(pos<raw.length&&(n=in.read(raw,pos,raw.length-pos))>0)pos+=n;
                if(pos==0)throw new IOException();
            }
            FloatBuffer pcm=ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer();
            for(int j=0;j<8*Detector.RATE;j++)audio[i*8*Detector.RATE+j]=(short)(32767*Math.max(-1f,Math.min(1f,pcm.get())));
        }
        java.util.Queue<Long> sent=new ConcurrentLinkedQueue<>();
        java.util.List<Long> elapsed=new java.util.ArrayList<>();
        StringBuilder levels=new StringBuilder();
        int skipped=0;
        try(Detector d=Detector.forSystemCall(getTargetContext().getAssets());
            CallSession session=new CallSession(d,r->{
                elapsed.add(SystemClock.elapsedRealtime()-sent.remove());
                levels.append(r.finding.level).append("/").append(r.windows).append(" ");
            },()->levels.append("FAIL "))){
            long start=SystemClock.elapsedRealtime();
            short[] frame=new short[320];
            for(int pos=0;pos<audio.length;pos+=320){
                System.arraycopy(audio,pos,frame,0,320);
                long due=start+(pos+320)/16;
                SystemClock.sleep(Math.max(0,due-SystemClock.elapsedRealtime()));
                boolean full=pos+320>=128000 && (pos+320)%64000==0;
                long timestamp=SystemClock.elapsedRealtime();
                if(full)sent.add(timestamp);
                if(!session.offer(frame,320)){skipped++;sent.remove(timestamp);}
            }
            session.finishInput();
            metrics.putString("latency_ms",elapsed.toString());
            metrics.putString("levels_windows",levels.toString());
            metrics.putInt("skipped",skipped);
            if(elapsed.size()!=2*clips.length-1 || skipped!=0)throw new AssertionError("coverage");
        }
    }
}
