package org.saath.app;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.os.*;
import org.saath.detector.*;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.locks.LockSupport;
import java.io.*;
import java.nio.*;

/** Runs in the target process. Require a public, eight-second PCM fixture. Emit metrics only. */
public final class OfflineBenchmark extends Instrumentation {
    private static final long FRAME_NS=20_000_000L;
    private static final long SAMPLE_NS=5_000_000_000L;
    private Bundle arguments;
    @Override public void onCreate(Bundle args){
        super.onCreate(args);
        arguments=args==null ? new Bundle() : args;
        start();
    }
    private static double p95(long[] values){
        Arrays.sort(values);
        return values[(int)Math.ceil(values.length*.95)-1]/1e6;
    }
    private static long now(){return SystemClock.elapsedRealtimeNanos();}
    private static void pace(Bundle metrics, Detector detector, ShortBuffer fixture, int seconds,
                             PowerManager power) throws InterruptedException {
        int samplesPerFrame=Detector.RATE/50;
        int fixtureFrames=fixture.capacity()/samplesPerFrame;
        int frameCount=seconds*50;
        short[] frame=new short[samplesPerFrame];
        int sourceHitches=0, rejected=0;
        long maxLateness=0;
        long peakPss=Math.max(0,Debug.getPss());
        int thermal=Build.VERSION.SDK_INT>=29 && power!=null ? power.getCurrentThermalStatus() : -1;
        AtomicInteger speechWindows=new AtomicInteger();
        AtomicLong firstCallback=new AtomicLong(-1);
        try(CallSession session=new CallSession(detector,r->{
            firstCallback.compareAndSet(-1,now());
            if(!r.transcript.trim().isEmpty())speechWindows.incrementAndGet();
        },()->{})){
            long began=now(), due=began+FRAME_NS, sampleAt=began+SAMPLE_NS;
            for(int i=0;i<frameCount;i++){
                fixture.position((i%fixtureFrames)*samplesPerFrame);
                fixture.get(frame);
                long offered, remaining;
                while((remaining=due-(offered=now()))>0){
                    LockSupport.parkNanos(remaining);
                    if(Thread.interrupted())throw new InterruptedException();
                }
                long late=offered-due;
                maxLateness=Math.max(maxLateness,late);
                if(late>=FRAME_NS){
                    sourceHitches++;
                    // Resume real-time pacing after a missed slot; do not burst queued PCM.
                    due=offered;
                }
                if(!session.offer(frame,frame.length))rejected++;
                due+=FRAME_NS;
                if(offered>=sampleAt){
                    peakPss=Math.max(peakPss,Debug.getPss());
                    if(Build.VERSION.SDK_INT>=29 && power!=null)
                        thermal=Math.max(thermal,power.getCurrentThermalStatus());
                    sampleAt=offered+SAMPLE_NS;
                }
            }
            long sourceEnd=now();
            session.finishInput();
            long drainEnd=now();
            CallSession.Diagnostics d=session.diagnostics();
            peakPss=Math.max(peakPss,Debug.getPss());
            if(Build.VERSION.SDK_INT>=29 && power!=null)
                thermal=Math.max(thermal,power.getCurrentThermalStatus());

            metrics.putInt("stream_seconds",seconds);
            metrics.putInt("stream_frames",frameCount);
            metrics.putInt("source_hitches_ge_20ms",sourceHitches);
            metrics.putDouble("source_max_lateness_ms",maxLateness/1e6);
            metrics.putDouble("source_elapsed_ms",(sourceEnd-began)/1e6);
            metrics.putDouble("drain_ms",(drainEnd-sourceEnd)/1e6);
            metrics.putLong("submitted_full_windows",d.submittedFullWindows);
            metrics.putLong("submitted_tail_windows",d.submittedTailWindows);
            metrics.putLong("dropped_full_windows",d.droppedFullWindows);
            metrics.putLong("completed_analyses",d.completedAnalyses);
            metrics.putLong("analysis_failures",d.analysisFailures);
            metrics.putInt("speech_windows",speechWindows.get());
            metrics.putDouble("max_queue_ms",d.maxQueueNanos/1e6);
            metrics.putDouble("max_analysis_ms",d.maxAnalysisNanos/1e6);
            if(firstCallback.get()>=0)
                metrics.putDouble("first_sdk_callback_ms",(firstCallback.get()-began)/1e6);
            if(peakPss>0)metrics.putLong("max_sampled_pss_kib",peakPss);
            if(thermal>=0)metrics.putInt("max_thermal_status",thermal);

            // Keep all instrumentation failures/drops visible, and fail if accounting is inconsistent.
            if(d.droppedFullWindows!=rejected
                    || d.submittedFullWindows+d.droppedFullWindows!=1+(seconds-8)/4
                    || d.submittedTailWindows!=((seconds-8)%4==0 ? 0 : 1)
                    || d.completedAnalyses+d.analysisFailures!=d.submittedFullWindows+d.submittedTailWindows
                    || d.analysisFailures!=0 || speechWindows.get()==0)
                throw new IllegalStateException();
        }finally{
            Arrays.fill(frame,(short)0);
        }
    }
    @Override public void onStart(){
        if ("true".equals(arguments.getString("lid_smoke"))) {
            Bundle report=new Bundle();
            int status=Activity.RESULT_CANCELED;
            // Test-only synthetic Hindi speech supplied to the debug app's cache.
            File fixture=new File(getTargetContext().getCacheDir(),"lid-test.f32");
            try (ai.saath.lid.SaathLid lid=LanguageAssets.open(getTargetContext().getAssets())) {
                if(fixture.length()<128000 || fixture.length()>4*16000*30)throw new IOException();
                FloatBuffer data=ByteBuffer.wrap(java.nio.file.Files.readAllBytes(fixture.toPath()))
                    .order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer();
                float[] pcm=new float[data.remaining()];
                data.get(pcm);
                java.util.List<ai.saath.lid.SaathLid.Candidate> scores=lid.rank(pcm);
                if(scores.size()!=107 || !"hi".equals(scores.get(0).code)
                    || !lid.rank(new float[32000]).isEmpty())throw new IllegalStateException();
                report.putString("lid_smoke","passed");
                status=Activity.RESULT_OK;
            } catch(Exception | LinkageError e) {
                report.putString("lid_error",e.getClass().getSimpleName());
                status=Activity.RESULT_CANCELED;
            }
            finish(status,report);
            return;
        }
        if ("true".equals(arguments.getString("consent_smoke"))) {
            ConsentSmoke.run(this);
            return;
        }
        String shareSmoke=arguments.getString("share_entry_smoke");
        if ("true".equals(shareSmoke) || "recreate".equals(shareSmoke)) {
            ShareEntrySmoke.run(this, "recreate".equals(shareSmoke));
            return;
        }

        Bundle metrics=new Bundle();
        Context app=getTargetContext();
        PowerManager power=app.getSystemService(PowerManager.class);
        BatteryManager battery=app.getSystemService(BatteryManager.class);
        byte[] input=new byte[8*Detector.RATE*2];
        int result=Activity.RESULT_CANCELED;
        try {
            String language=arguments.getString("pack","auto");
            int loops=Math.max(20,Math.min(1000,Integer.parseInt(arguments.getString("loops","30"))));
            int streamSeconds=Integer.parseInt(arguments.getString("stream_seconds","0"));
            if(streamSeconds!=0 && (streamSeconds<8 || streamSeconds>1800))
                throw new IllegalArgumentException();
            try(DataInputStream in=new DataInputStream(app.openFileInput("benchmark.pcm"))){
                in.readFully(input);
                if(in.read()!=-1)throw new IOException();
            }
            ShortBuffer shorts=ByteBuffer.wrap(input).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer();
            long start=now();
            LanguagePack pack="auto".equals(language)?null:LanguagePack.open(app,language);
            try(Detector d=Detector.forScamDetection(app.getAssets(),pack,app.getPackageName().endsWith(".lab"))){
                metrics.putDouble("init_ms",(now()-start)/1e6);
                if(streamSeconds>0)pace(metrics,d,shorts,streamSeconds,power);
                else serial(metrics,d,shorts,loops,power,battery);
            }
            result=Activity.RESULT_OK;
        }catch(Exception | LinkageError error){
            metrics.putString("error_type",error.getClass().getSimpleName());
        }finally{
            Arrays.fill(input,(byte)0);
        }
        finish(result,metrics);
    }
    private static void serial(Bundle metrics, Detector d, ShortBuffer shorts, int loops,
                               PowerManager power, BatteryManager battery) throws ai.onnxruntime.OrtException {
        float[] x=new float[8*Detector.RATE];
        for(int i=0;i<x.length;i++)x[i]=shorts.get()/32768f;
        try{
            long start=now();
            if(d.analyze(x).transcript.isEmpty())throw new IllegalStateException();
            metrics.putDouble("first_8s_ms",(now()-start)/1e6);
            long[] text=new long[200],audio=new long[loops];
            String[] messages={"क्या आपको भुगतान प्राप्त हुआ","mummy hospital mein hai abhi paise bhejo",
                "Never share a PIN","கட்டணம் செலுத்துங்கள்","OTP कोणालाही सांगू नका"};
            for(int i=0;i<text.length;i++){
                start=now();d.analyzeText(messages[i%messages.length]);text[i]=now()-start;
            }
            metrics.putDouble("text_p95_ms",p95(text));
            long pss=Debug.getPss();int thermal=-1,slow=0;
            metrics.putInt("start_charge_uAh",battery.getIntProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER));
            for(int i=0;i<loops;i++){
                start=now();d.analyze(x);audio[i]=now()-start;
                if(audio[i]>4_000_000_000L)slow++;
                pss=Math.max(pss,Debug.getPss());
                if(Build.VERSION.SDK_INT>=29)thermal=Math.max(thermal,power.getCurrentThermalStatus());
            }
            metrics.putInt("end_charge_uAh",battery.getIntProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER));
            metrics.putLong("max_sampled_pss_kib",pss);
            metrics.putInt("max_thermal_status",thermal);
            metrics.putInt("over_4s",slow);
            metrics.putInt("windows",loops);
            metrics.putDouble("audio_p95_ms",p95(audio));
        }finally{
            Arrays.fill(x,0f);
        }
    }
}
