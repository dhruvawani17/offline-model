package org.saath.talk;

import android.content.*;
import android.media.*;
import java.io.*;
import java.nio.*;
import java.util.Arrays;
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
    static void send(Context ctx,Link link){
        AudioRecord mic=null;
        byte[] audio=new byte[FRAME*2];
        try{
            if(ctx.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)!=android.content.pm.PackageManager.PERMISSION_GRANTED)return;
            int min=AudioRecord.getMinBufferSize(RATE,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT);
            mic=new AudioRecord(MediaRecorder.AudioSource.VOICE_COMMUNICATION,RATE,AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,Math.max(6400,min));
            OutputStream out=link.output();
            mic.startRecording();
            if(mic.getRecordingState()!=AudioRecord.RECORDSTATE_RECORDING)return;
            while(true){
                int n=mic.read(audio,0,audio.length);
                if(n<=0)break;
                out.write(audio,0,n);
            }
        }catch(IOException|RuntimeException ignored){
            // Closing the link also ends playback.
        }finally{
            if(mic!=null)mic.release();
            Arrays.fill(audio,(byte)0);
            link.close();
        }
    }
    static void talk(Context ctx,Link link,CallSession session,Runnable gap)throws Exception{
        AudioManager manager=ctx.getSystemService(AudioManager.class);
        int old=manager.getMode();
        AudioTrack speaker=null;
        Thread sender=new Thread(()->send(ctx,link));
        try{
            manager.setMode(AudioManager.MODE_IN_COMMUNICATION);
            speaker=new AudioTrack.Builder().setAudioAttributes(new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                .setAudioFormat(new AudioFormat.Builder().setSampleRate(RATE).setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                .setBufferSizeInBytes(Math.max(3200,AudioTrack.getMinBufferSize(RATE,AudioFormat.CHANNEL_OUT_MONO,AudioFormat.ENCODING_PCM_16BIT))).build();
            speaker.play();
            sender.start();
            receive(link,session,speaker,gap);
        }finally{
            link.close();
            if(speaker!=null)speaker.release();
            manager.setMode(old);
            sender.join(1500);
        }
    }
}
