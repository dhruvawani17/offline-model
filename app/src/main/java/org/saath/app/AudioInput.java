package org.saath.app;

import android.content.ContentResolver;
import android.content.res.AssetFileDescriptor;
import android.media.*;
import android.net.Uri;
import android.os.SystemClock;
import org.saath.detector.Detector;
import java.io.*;
import java.nio.*;
import java.util.Arrays;
import java.util.function.BooleanSupplier;

final class AudioInput {
    private AudioInput() {}
    static final int RATE=Detector.RATE, LIMIT=Detector.MAX_SAMPLES;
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
        final boolean truncated;
        final Quality quality;
        Clip(float[] data, boolean cut) {
            samples=data; truncated=cut; quality=measure(data);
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
    static void microphone(android.content.Context context, BooleanSupplier stop, org.saath.detector.CallSession session, Runnable gap) throws IOException {
        if(context.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)!=android.content.pm.PackageManager.PERMISSION_GRANTED)
            throw new IOException("Microphone permission unavailable");
        int min=AudioRecord.getMinBufferSize(RATE,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT);
        if (min<0) throw new IOException();
        AudioRecord mic=new AudioRecord(MediaRecorder.AudioSource.MIC,RATE,AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,Math.max(8192,min));
        short[] part=new short[800];
        try {
            mic.startRecording();
            if(mic.getRecordingState()!=AudioRecord.RECORDSTATE_RECORDING) throw new IOException();
            while(!stop.getAsBoolean()) {
                int n=mic.read(part,0,part.length);
                if(n<=0) throw new IOException();
                if(!session.offer(part,n)) gap.run();
            }
        } finally {
            mic.release();
            Arrays.fill(part,(short)0);
        }
    }
    // Never pass an intent-supplied path or URL to a decoder.
    static Clip read(ContentResolver resolver, Uri uri) throws Exception {
        if(uri==null || !"content".equals(uri.getScheme())) throw new IOException();
        MediaExtractor source=new MediaExtractor();
        try(AssetFileDescriptor fd=resolver.openAssetFileDescriptor(uri,"r")) {
            if(fd==null) throw new IOException();
            source.setDataSource(fd);
            for(int i=0;i<source.getTrackCount();i++){
                MediaFormat f=source.getTrackFormat(i);
                String mime=f.getString(MediaFormat.KEY_MIME);
                if(mime==null || !mime.startsWith("audio/")) continue;
                source.selectTrack(i);
                MediaCodec codec=MediaCodec.createDecoderByType(mime);
                try {
                    codec.configure(f,null,null,0);
                    codec.start();
                    return decode(source,codec);
                } finally { codec.release(); }
            }
            throw new IOException();
        } finally { source.release(); }
    }
    private static Clip decode(MediaExtractor src,MediaCodec codec) throws Exception {
        MediaCodec.BufferInfo info=new MediaCodec.BufferInfo();
        boolean eos=false,done=false;
        int rate=0,channels=0,count=0;
        float[] raw=null;
        long limit=SystemClock.elapsedRealtime()+30000;
        while(!done){
            if(Thread.currentThread().isInterrupted() || SystemClock.elapsedRealtime()>limit) throw new IOException();
            if(!eos) {
                int in=codec.dequeueInputBuffer(5000);
                if(in>=0){
                    ByteBuffer b=codec.getInputBuffer(in); b.clear();
                    int n=src.readSampleData(b,0);
                    if(n<0) { eos=true; codec.queueInputBuffer(in,0,0,0,MediaCodec.BUFFER_FLAG_END_OF_STREAM); }
                    else { codec.queueInputBuffer(in,0,n,src.getSampleTime(),0); src.advance(); }
                }
            }
            int out=codec.dequeueOutputBuffer(info,5000);
            if(out<0) continue;
            try {
                done=(info.flags&MediaCodec.BUFFER_FLAG_END_OF_STREAM)!=0;
                if(info.size==0) continue;
                MediaFormat f=codec.getOutputFormat(out);
                int hz=f.getInteger(MediaFormat.KEY_SAMPLE_RATE), ch=f.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
                if(hz<8000 || hz>96000 || ch<1 || ch>8 || (rate!=0 && (rate!=hz || channels!=ch))) throw new IOException();
                rate=hz; channels=ch;
                if(raw==null) raw=new float[rate*24+1];
                int enc=f.containsKey(MediaFormat.KEY_PCM_ENCODING)?f.getInteger(MediaFormat.KEY_PCM_ENCODING):AudioFormat.ENCODING_PCM_16BIT;
                if(enc!=AudioFormat.ENCODING_PCM_16BIT && enc!=AudioFormat.ENCODING_PCM_FLOAT) throw new IOException();
                ByteBuffer b=codec.getOutputBuffer(out).order(ByteOrder.LITTLE_ENDIAN);
                b.position(info.offset); b.limit(info.offset+info.size);
                while(b.remaining()>=ch*(enc==AudioFormat.ENCODING_PCM_FLOAT?4:2)){
                    float sum=0;
                    for(int c=0;c<ch;c++) sum+=enc==AudioFormat.ENCODING_PCM_FLOAT?b.getFloat():b.getShort()/32768f;
                    raw[count++]=Math.max(-1,Math.min(1,sum/ch));
                    if(count==raw.length){ done=true; break; }
                }
            } finally { codec.releaseOutputBuffer(out,false); }
        }
        if(count==0) throw new IOException();
        int n=(int)Math.min(LIMIT,(long)count*RATE/rate);
        float[] pcm=new float[n];
        // Windowed sinc low-pass preserves the speech band when downsampling.
        if(rate==RATE) System.arraycopy(raw,0,pcm,0,n);
        else {
            double cutoff=Math.min(1.0,(double)RATE/rate)*0.95;
            int radius=24;
            for(int i=0;i<n;i++){
                double center=(double)i*rate/RATE,sum=0,weight=0;
                for(int j=Math.max(0,(int)center-radius+1);j<=Math.min(count-1,(int)center+radius);j++){
                    double d=center-j;
                    double x=Math.PI*cutoff*d;
                    double w=(x==0?1:Math.sin(x)/x)*(0.5+0.5*Math.cos(Math.PI*d/radius));
                    sum+=w*raw[j];weight+=w;
                }
                pcm[i]=(float)Math.max(-1,Math.min(1,sum/weight));
            }
        }
        Arrays.fill(raw,0);
        return new Clip(pcm,count>24*rate);
    }
}
