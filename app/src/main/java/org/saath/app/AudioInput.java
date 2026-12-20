package org.saath.app;

import android.Manifest;
import android.content.ContentResolver;
import android.content.Context;
import android.content.pm.PackageManager;
import android.content.res.AssetFileDescriptor;
import android.media.*;
import android.net.Uri;
import android.os.Build;
import android.os.SystemClock;
import org.saath.detector.CallSession;
import org.saath.detector.Detector;
import java.io.*;
import java.nio.*;
import java.util.Arrays;
import java.util.function.BooleanSupplier;

final class AudioInput {
    private AudioInput() {}
    static final int RATE=Detector.RATE;
    /** Defensive cap for a local file. Longer audio is reported as partly unchecked. */
    static final int MAX_CLIP_SECONDS=120;
    static final int MAX_CLIP_SAMPLES=MAX_CLIP_SECONDS*RATE;
    private static final int MAX_RAW_FLOATS=12_000_000;
    static final class Quality {
        final float rms, peak;
        final int activeFrames, totalFrames;
        Quality(float r, float p, int active, int total) {
            rms=r; peak=p; activeFrames=active; totalFrames=total;
        }
        boolean clipped() { return peak>=0.98f; }
        boolean quiet() { return activeFrames<35 || rms<0.006f; }
    }
    static final class Clip {
        final float[] samples;
        final double totalSeconds, checkedSeconds;
        final boolean truncated;
        final Quality quality;
        Clip(float[] data, double total, double checked, boolean cut) {
            samples=data; totalSeconds=total; checkedSeconds=checked;
            truncated=cut; quality=measure(data);
        }
    }
    static Quality measure(float[] pcm) {
        double sq=0; float peak=0; int active=0, total=pcm.length/320;
        for(int i=0;i+320<=pcm.length;i+=320) {
            double frame=0;
            for(int j=i;j<i+320;j++) {
                float v=pcm[j];
                float abs=Math.abs(v);
                if(abs>peak) peak=abs;
                frame+=v*v;
            }
            sq+=frame;
            if(frame/320>0.00001) active++;
        }
        float rms=pcm.length==0?0:(float)Math.sqrt(sq/pcm.length);
        return new Quality(rms,peak,active,total);
    }

    static void microphone(Context context,BooleanSupplier stop,CallSession session,Runnable gap,Runnable onStarted)
            throws IOException {
        microphone(context,stop,session,gap,onStarted,new CaptureMonitor(
            org.saath.detector.Verdict.SourceType.SPEAKERPHONE_MICROPHONE));
    }

    /**
     * Consented foreground microphone capture. The source is always tagged as
     * speakerphone microphone input, never as remote-caller audio. API 29+
     * observes the active recording configuration and framework silencing;
     * older versions report missing configuration and only observe routes and
     * permission loss.
     */
    static void microphone(Context context,BooleanSupplier stop,CallSession session,Runnable gap,Runnable onStarted,
                           CaptureMonitor monitor) throws IOException {
        if(stop.getAsBoolean())return;
        if(context.checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED)
            throw new IOException("Microphone permission unavailable");
        int min=AudioRecord.getMinBufferSize(RATE,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT);
        if(min<=0) throw new IOException("Microphone format unavailable");
        AudioRecord mic=new AudioRecord(MediaRecorder.AudioSource.MIC,RATE,AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,Math.max(8192,min));
        try {
            if(stop.getAsBoolean())return;
            if(mic.getState()!=AudioRecord.STATE_INITIALIZED) throw new IOException("Microphone unavailable");
            mic.startRecording();
            if(mic.getRecordingState()!=AudioRecord.RECORDSTATE_RECORDING) throw new IOException("Microphone did not start");
            if(stop.getAsBoolean())return;
            monitor.start();
            onStarted.run();
            AudioManager audio=(AudioManager)context.getSystemService(Context.AUDIO_SERVICE);
            MicrophoneLoop.Probe probe=new DeviceProbe(audio,mic);
            MicrophoneLoop.capture(stop,
                part->mic.read(part,0,part.length,AudioRecord.READ_NON_BLOCKING),
                // CallSession.offer copies the borrowed frame synchronously.
                (part,n)->{if(!session.offer(part,n))gap.run();},
                monitor,
                ()->context.checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED,
                millis->{if(millis>0)Thread.sleep(millis);},
                probe);
        } finally {
            monitor.stop();
            // AudioRecord.release() stops capture before releasing native resources.
            mic.release();
        }
    }

    private static final class DeviceProbe implements MicrophoneLoop.Probe {
        private final AudioManager audio;
        private final AudioRecord mic;

        DeviceProbe(AudioManager audio, AudioRecord mic) {
            this.audio=audio;
            this.mic=mic;
        }

        @Override public void observe(CaptureMonitor monitor) {
            if(Build.VERSION.SDK_INT>=29) {
                AudioRecordingConfiguration config=null;
                try { config=mic.getActiveRecordingConfiguration(); }
                catch(RuntimeException ignored) { /* missing configuration stays unknown */ }
                if(config!=null) {
                    String route=deviceKey(config.getAudioDevice());
                    monitor.onRecordingConfig(true,config.isClientSilenced(),route);
                    return;
                }
            }
            monitor.onConfigMissing();
            monitor.onRouteObserved(fallbackRoute(audio));
        }

        private static String deviceKey(AudioDeviceInfo device) {
            if(device==null)return "";
            return "config:"+device.getId()+"|"+device.getType()+"|"+device.getProductName();
        }

        private static String fallbackRoute(AudioManager audio) {
            if(audio==null)return "";
            StringBuilder route=new StringBuilder();
            try {
                AudioDeviceInfo[] inputs=audio.getDevices(AudioManager.GET_DEVICES_INPUTS);
                if(inputs!=null) {
                    Arrays.sort(inputs,(a,b)->Integer.compare(a.getId(),b.getId()));
                    for(AudioDeviceInfo input:inputs)
                        route.append(input.getId()).append(':').append(input.getType()).append(',');
                }
            } catch(RuntimeException ignored) { /* route polling is best effort on older APIs */ }
            try {
                route.append("|sco=").append(audio.isBluetoothScoOn());
                route.append("|wired=").append(audio.isWiredHeadsetOn());
            } catch(RuntimeException ignored) { /* missing route details remain unknown */ }
            return route.toString();
        }
    }

    // Never pass an intent-supplied path or URL to a decoder.
    static Clip read(ContentResolver resolver, Uri uri) throws Exception {
        return read(resolver,uri,()->false);
    }
    static Clip read(ContentResolver resolver, Uri uri, BooleanSupplier stop) throws Exception {
        if(uri==null || !"content".equals(uri.getScheme())) throw new IOException();
        PcmResampler.checkCancelled(stop);
        MediaExtractor source=new MediaExtractor();
        try(AssetFileDescriptor fd=resolver.openAssetFileDescriptor(uri,"r")) {
            if(fd==null) throw new IOException();
            PcmResampler.checkCancelled(stop);
            source.setDataSource(fd);
            PcmResampler.checkCancelled(stop);
            for(int i=0;i<source.getTrackCount();i++){
                MediaFormat f=source.getTrackFormat(i);
                String mime=f.getString(MediaFormat.KEY_MIME);
                if(mime==null || !mime.startsWith("audio/")) continue;
                source.selectTrack(i);
                double declaredSeconds=f.containsKey(MediaFormat.KEY_DURATION)
                    ? f.getLong(MediaFormat.KEY_DURATION)/1_000_000.0 : -1d;
                MediaCodec codec=MediaCodec.createDecoderByType(mime);
                try {
                    codec.configure(f,null,null,0);
                    codec.start();
                    return decode(source,codec,stop,declaredSeconds);
                } finally { codec.release(); }
            }
            throw new IOException();
        } finally { source.release(); }
    }
    private static Clip decode(MediaExtractor src,MediaCodec codec,BooleanSupplier stop,double declaredSeconds)
            throws Exception {
        MediaCodec.BufferInfo info=new MediaCodec.BufferInfo();
        boolean done=false,inputEos=false,endOfStream=false,capReached=false;
        int rate=0,channels=0,count=0,maxRaw=0;
        float[] raw=null;
        long limit=SystemClock.elapsedRealtime()+120000;
        try {
            while(!done){
                PcmResampler.checkCancelled(stop);
                if(SystemClock.elapsedRealtime()>limit) throw new IOException();
                if(!inputEos) {
                    int in=codec.dequeueInputBuffer(5000);
                    if(in>=0){
                        ByteBuffer b=codec.getInputBuffer(in); b.clear();
                        int n=src.readSampleData(b,0);
                        if(n<0) { inputEos=true; codec.queueInputBuffer(in,0,0,0,MediaCodec.BUFFER_FLAG_END_OF_STREAM); }
                        else { codec.queueInputBuffer(in,0,n,src.getSampleTime(),0); src.advance(); }
                    }
                }
                int out=codec.dequeueOutputBuffer(info,5000);
                if(out<0) continue;
                try {
                    boolean end=(info.flags&MediaCodec.BUFFER_FLAG_END_OF_STREAM)!=0;
                    if(end) endOfStream=true;
                    if(info.size==0) {
                        if(end) done=true;
                        continue;
                    }
                    MediaFormat f=codec.getOutputFormat(out);
                    int hz=f.getInteger(MediaFormat.KEY_SAMPLE_RATE), ch=f.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
                    if(hz<8000 || hz>96000 || ch<1 || ch>8 || (rate!=0 && (rate!=hz || channels!=ch))) throw new IOException();
                    rate=hz; channels=ch;
                    if(raw==null) {
                        maxRaw=(int)Math.min(MAX_RAW_FLOATS,(long)rate*MAX_CLIP_SECONDS+1);
                        if(maxRaw<=0) throw new IOException();
                        raw=new float[Math.min(maxRaw,rate*24+1)];
                    }
                    int enc=f.containsKey(MediaFormat.KEY_PCM_ENCODING)?f.getInteger(MediaFormat.KEY_PCM_ENCODING):AudioFormat.ENCODING_PCM_16BIT;
                    if(enc!=AudioFormat.ENCODING_PCM_16BIT && enc!=AudioFormat.ENCODING_PCM_FLOAT) throw new IOException();
                    int frameBytes=ch*(enc==AudioFormat.ENCODING_PCM_FLOAT?4:2);
                    ByteBuffer b=codec.getOutputBuffer(out).order(ByteOrder.LITTLE_ENDIAN);
                    b.position(info.offset); b.limit(info.offset+info.size);
                    while(b.remaining()>=frameBytes){
                        if((count&4095)==0) PcmResampler.checkCancelled(stop);
                        if(count==raw.length) {
                            if(raw.length<maxRaw) {
                                int grownLength=(int)Math.min((long)maxRaw,(long)raw.length*2);
                                float[] grown=Arrays.copyOf(raw,grownLength);
                                Arrays.fill(raw,0);
                                raw=grown;
                            } else {
                                capReached=true;
                                done=true;
                                break;
                            }
                        }
                        float sum=0;
                        for(int c=0;c<ch;c++) sum+=enc==AudioFormat.ENCODING_PCM_FLOAT?b.getFloat():b.getShort()/32768f;
                        raw[count++]=Math.max(-1,Math.min(1,sum/ch));
                    }
                    if(end) done=true;
                } finally { codec.releaseOutputBuffer(out,false); }
            }
            if(count==0) throw new IOException();
            float[] speech=PcmResampler.toSpeechRate(raw,count,rate,RATE,MAX_CLIP_SAMPLES,stop);
            double checked=speech.length/(double)RATE;
            ClipCoverage.Result coverage=ClipCoverage.compute(declaredSeconds,checked,
                MAX_CLIP_SECONDS,capReached,endOfStream);
            return new Clip(speech,coverage.totalSeconds,coverage.checkedSeconds,coverage.truncated);
        } finally {
            if(raw!=null) Arrays.fill(raw,0);
        }
    }
}
