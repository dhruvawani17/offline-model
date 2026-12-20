package org.saath.app;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.media.*;
import android.os.*;
import android.telecom.*;
import java.util.*;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;
import org.saath.detector.*;

/** One remote audio source per phone. Stop rather than attribute mixed calls to one caller. */
final class SimMonitor {
    private static final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final PhoneService phone;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final Set<Call> incoming=new HashSet<>();
    private Call selected;
    private volatile Object token;
    String status="Audio off";
    SimMonitor(PhoneService phone){this.phone=phone;}
    static boolean privileged(Context ctx){
        return ctx.checkSelfPermission("android.permission.CAPTURE_AUDIO_OUTPUT")==PackageManager.PERMISSION_GRANTED;
    }
    static boolean eligible(int count,int state,boolean incoming,boolean sim,boolean consent,boolean access){
        return count==1 && state==Call.STATE_ACTIVE && incoming && sim && consent && access;
    }
    void update(List<Call> calls){
        incoming.retainAll(calls);
        for(Call c:calls)if(c.getState()==Call.STATE_RINGING)incoming.add(c);
        Call call=calls.size()==1?calls.get(0):null;
        String idle="Audio unavailable · single incoming SIM call required";
        boolean consent=phone.getSharedPreferences("settings",0).getBoolean("simAudio",false);
        boolean access=privileged(phone) && phone.checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED
            && phone.checkSelfPermission(Manifest.permission.READ_PHONE_STATE)==PackageManager.PERMISSION_GRANTED;
        if(!consent)idle="Audio off · enable in Saath System";
        else if(!access)idle="Audio unavailable · missing system or runtime permission";
        boolean sim=false;
        if(call!=null && consent && access && call.getState()==Call.STATE_ACTIVE){
            Call.Details d=call.getDetails();
            if(Build.VERSION.SDK_INT>=29 && d.getCallDirection()==Call.Details.DIRECTION_INCOMING)incoming.add(call);
            try{
                PhoneAccountHandle handle=d.getAccountHandle();
                PhoneAccount account=handle==null?null:phone.getSystemService(TelecomManager.class).getPhoneAccount(handle);
                sim=account!=null && account.hasCapabilities(PhoneAccount.CAPABILITY_SIM_SUBSCRIPTION)
                    && !d.hasProperty(Call.Details.PROPERTY_CONFERENCE) && !d.hasProperty(Call.Details.PROPERTY_IS_EXTERNAL_CALL);
            }catch(SecurityException ignored){sim=false;}
        }
        if(call==null || !eligible(calls.size(),call.getState(),incoming.contains(call),sim,consent,access)){
            selected=null;token=null;status=idle;return;
        }
        if(selected==call)return;
        selected=call;
        Object id=new Object();
        token=id;
        status="Starting local call analysis…";
        worker.execute(()->capture(id));
    }
    private void post(Object id,String value){
        main.post(()->{
            if(token!=id || value.equals(status))return;
            status=value;phone.refresh();
        });
    }
    static final class Verdict {
        private final CallVerdictLog log=new CallVerdictLog();
        synchronized String voice(float margin){
            String voice=!Float.isFinite(margin)?"Voice unscorable":margin>=3?"Experimental synthetic voice signal · unconfirmed":"Voice origin unknown";
            String base=displayText();
            return base.isEmpty()?"Checking Hindi and Hinglish locally\n"+voice:base+"\n"+voice;
        }
        synchronized String live(){
            log.present(org.saath.detector.Verdict.fromRank(2,true,
                org.saath.detector.Verdict.SourceType.REMOTE_AUDIO,System.currentTimeMillis()));
            return displayText();
        }
        synchronized String render(Detector.Result r){
            log.present(org.saath.detector.Verdict.fromResult(r,
                org.saath.detector.Verdict.SourceType.REMOTE_AUDIO,null,null,
                System.currentTimeMillis(),null,null,
                org.saath.detector.Verdict.Coverage.unknown()));
            String voice=r.windows==0?"Voice unscorable":r.hasSyntheticSignal()?"Experimental synthetic voice signal · unconfirmed":
                "Voice origin unknown";
            return displayText()+"\n"+voice;
        }
        private String displayText(){
            CallVerdictLog.Display display=log.snapshot();
            org.saath.detector.Verdict retained=display.earlierWarningRetained?display.retained:null;
            org.saath.detector.Verdict current=display.current;
            org.saath.detector.Verdict primary=retained!=null?retained:current;
            if(primary==null)return "";
            StringBuilder out=new StringBuilder();
            if(retained!=null){
                out.append(org.saath.detector.Verdict.Copy.retainedLine(retained,display.retainedTimestampMillis)).append('\n');
                out.append(org.saath.detector.Verdict.Copy.detail(retained));
                String action=org.saath.detector.Verdict.Copy.action(retained);
                if(!action.isEmpty())out.append(' ').append(action);
                if(current!=null && current!=retained){
                    out.append("\nCurrent check: ").append(org.saath.detector.Verdict.Copy.title(current))
                        .append(" — ").append(org.saath.detector.Verdict.Copy.detail(current));
                }
            }else{
                out.append(org.saath.detector.Verdict.Copy.title(primary)).append('\n')
                    .append(org.saath.detector.Verdict.Copy.detail(primary));
                String action=org.saath.detector.Verdict.Copy.action(primary);
                if(!action.isEmpty())out.append(' ').append(action);
            }
            return out.toString();
        }
    }
    private void capture(Object id){
        if(token!=id)return;
        short[] frame=new short[320];
        Verdict verdict=new Verdict();
        try(HindiLite lite=BuildConfig.LITE_HINDI?new HindiLite(phone.getAssets(),()->post(id,verdict.live()),
                score->post(id,verdict.voice(score)),()->post(id,"Analysis stopped · audio gap or model failure")):null;
            LiveLane live=BuildConfig.INCREMENTAL && lite==null?new LiveLane(phone.getAssets(),()->post(id,verdict.live()),
                ()->post(id,"Hindi preview unavailable · full checks continue")):null;
            Detector engine=lite==null?Detector.forSystemCall(phone.getAssets()):null;
            CallSession session=lite!=null?null:new CallSession(engine,r->post(id,verdict.render(r)),()->post(id,"Analysis unavailable"),
                BuildConfig.EARLY_TEST ? r->post(id,verdict.render(r)) : null)){
            if(token!=id || phone.checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED)return;
            int channel=AudioFormat.CHANNEL_IN_MONO, format=AudioFormat.ENCODING_PCM_16BIT;
            int min=AudioRecord.getMinBufferSize(Detector.RATE,channel,format);
            if(min<=0)throw new IllegalStateException();
            AudioRecord source=new AudioRecord(MediaRecorder.AudioSource.VOICE_DOWNLINK,Detector.RATE,channel,format,Math.max(min,8192));
            try{
                if(token!=id)return;
                source.startRecording();
                if(source.getRecordingState()!=AudioRecord.RECORDSTATE_RECORDING)throw new IllegalStateException();
                post(id,"Analyzing incoming audio locally · waiting for speech");
                long last=SystemClock.elapsedRealtime();
                while(token==id){
                    int n=source.read(frame,0,frame.length,AudioRecord.READ_NON_BLOCKING);
                    if(n<0)throw new IllegalStateException();
                    if(n==0){
                        if(SystemClock.elapsedRealtime()-last>3000)throw new IllegalStateException();
                        SystemClock.sleep(10);continue;
                    }
                    last=SystemClock.elapsedRealtime();
                    if(live!=null && token==id)live.offer(frame,n);
                    if(lite!=null){
                        if(lite.failed)return;
                        if(token==id)lite.offer(frame,n);
                    }else if(token==id && !session.offer(frame,n))post(id,"Coverage gap · some speech skipped");
                }
            }finally{source.release();}
        }catch(Exception|LinkageError e){post(id,"Call audio or local detector unavailable");}
        finally{Arrays.fill(frame,(short)0);}
    }
}
