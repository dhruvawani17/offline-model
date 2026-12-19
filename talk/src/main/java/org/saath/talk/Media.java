package org.saath.talk;

import android.content.*;
import android.media.*;
import java.io.*;
import java.nio.*;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicBoolean;
import org.saath.detector.*;

final class Media {
    static final int FRAME=320, RATE=16000;
    static void receive(Link link,CallSession session,AudioTrack speaker,Runnable gap)throws IOException{
        DataInputStream in=link.input();
        byte[] packet=new byte[FRAME*2];
        ShortBuffer view=ByteBuffer.wrap(packet).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer();
        short[] samples=new short[FRAME];
        try{
            while(true){
                in.readFully(packet);
                view.rewind();
                view.get(samples);
                if(!session.offer(samples,FRAME))gap.run();
                if(speaker!=null && speaker.write(samples,0,FRAME)!=FRAME)throw new IOException();
            }
        }finally{Arrays.fill(packet,(byte)0);Arrays.fill(samples,(short)0);}
    }
    private static void send(Context ctx,Link link,AtomicBoolean ended,Runnable onMicStarted,Runnable onMicStopped){
        AudioRecord mic=null;
        boolean started=false;
        try{
            if(ended.get())return;
            if(ctx.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)!=android.content.pm.PackageManager.PERMISSION_GRANTED)return;
            int min=AudioRecord.getMinBufferSize(RATE,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT);
            if(min<=0)throw new IOException("Microphone format unavailable");
            mic=new AudioRecord(MediaRecorder.AudioSource.VOICE_COMMUNICATION,RATE,AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,Math.max(6400,min));
            if(ended.get())return;
            if(mic.getState()!=AudioRecord.STATE_INITIALIZED)throw new IOException("Microphone unavailable");
            OutputStream out=link.output();
            if(ended.get())return;
            mic.startRecording();
            if(mic.getRecordingState()!=AudioRecord.RECORDSTATE_RECORDING || ended.get())return;
            started=true;
            onMicStarted.run();
            AudioRecord active=mic;
            MicPump.send(FRAME*2,ended::get,
                audio->active.read(audio,0,audio.length,AudioRecord.READ_NON_BLOCKING),
                out,()->android.os.SystemClock.sleep(10));
        }catch(IOException|RuntimeException ignored){
            // Closing the link also ends playback.
        }finally{
            try{
                // release() already stops AudioRecord before freeing its native resources.
                if(mic!=null)mic.release();
                if(started)onMicStopped.run();
            }finally{
                ended.set(true);
                link.close();
            }
        }
    }
    static void talk(Context ctx,Link link,CallSession session,Runnable gap)throws Exception{
        talk(ctx,link,session,gap,()->{},()->{});
    }
    /** Recording callbacks run on the sender; UI hosts must post to the main thread. */
    static void talk(Context ctx,Link link,CallSession session,Runnable gap,
                     Runnable onMicStarted,Runnable onMicStopped)throws Exception{
        AudioManager manager=ctx.getSystemService(AudioManager.class);
        int old=manager.getMode();
        AudioTrack speaker=null;
        AtomicBoolean ended=new AtomicBoolean();
        Thread sender=new Thread(()->send(ctx,link,ended,onMicStarted,onMicStopped),"Saath Talk microphone");
        try{
            manager.setMode(AudioManager.MODE_IN_COMMUNICATION);
            speaker=new AudioTrack.Builder().setAudioAttributes(new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                .setAudioFormat(new AudioFormat.Builder().setSampleRate(RATE).setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                .setBufferSizeInBytes(Math.max(3200,AudioTrack.getMinBufferSize(RATE,AudioFormat.CHANNEL_OUT_MONO,AudioFormat.ENCODING_PCM_16BIT))).build();
            if(speaker.getState()!=AudioTrack.STATE_INITIALIZED)throw new IOException("Audio output unavailable");
            speaker.play();
            if(speaker.getPlayState()!=AudioTrack.PLAYSTATE_PLAYING)throw new IOException("Audio output did not start");
            sender.start();
            receive(link,session,speaker,gap);
        }finally{
            ended.set(true);
            try{
                link.close();
                if(speaker!=null)speaker.release();
            }finally{
                try{manager.setMode(old);}finally{sender.join(1500);}
            }
        }
    }
}
