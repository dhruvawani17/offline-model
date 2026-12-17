package org.saath.app;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.os.*;
import org.saath.detector.*;
import java.util.Arrays;
import java.io.*;
import java.nio.*;

/** Runs in the target process. Require a public, eight-second PCM fixture. Emit metrics only. */
public final class OfflineBenchmark extends Instrumentation {
    private String language;
    private int loops;
    @Override public void onCreate(Bundle args){
        super.onCreate(args);
        language=args.getString("pack","auto");
        loops=Math.max(20, Math.min(1000,Integer.parseInt(args.getString("loops","30"))));
        start();
    }
    private static double p95(long[] values){
        Arrays.sort(values);
        return values[(int)Math.ceil(values.length*.95)-1]/1e6;
    }
    private static long now(){return SystemClock.elapsedRealtimeNanos();}
    @Override public void onStart(){
        Bundle metrics=new Bundle();
        Context app=getTargetContext();
        PowerManager power=app.getSystemService(PowerManager.class);
        BatteryManager battery=app.getSystemService(BatteryManager.class);
        try {
            byte[] input=new byte[8*Detector.RATE*2];
            try(DataInputStream in=new DataInputStream(app.openFileInput("benchmark.pcm"))){
                in.readFully(input);
                if(in.read()!=-1)throw new IOException();
            }
            ShortBuffer shorts=ByteBuffer.wrap(input).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer();
            float[] x=new float[8*Detector.RATE];
            for(int i=0;i<x.length;i++)x[i]=shorts.get()/32768f;
            long start=now();
            LanguagePack pack="auto".equals(language)?null:LanguagePack.open(app,language);
            try(Detector d=Detector.forScamDetection(app.getAssets(),pack,app.getPackageName().endsWith(".lab"))){
                metrics.putDouble("init_ms",(now()-start)/1e6);
                start=now();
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
            }
            finish(Activity.RESULT_OK,metrics);
        }catch(Exception | LinkageError error){
            metrics.putString("error_type",error.getClass().getSimpleName());
            finish(Activity.RESULT_CANCELED,metrics);
        }
    }
}
