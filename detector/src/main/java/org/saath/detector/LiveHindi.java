package org.saath.detector;

import android.content.res.AssetManager;
import com.k2fsa.sherpa.onnx.*;
import java.util.*;
import java.util.regex.Pattern;

/** Single-worker Hindi/Hinglish CTC lane. No transcript crosses the callback boundary. */
public final class LiveHindi implements AutoCloseable {
    public static final int STEP=6400; // 400 ms
    private final OnlineRecognizer model;
    private OnlineStream stream;
    private int samples;
    private String last="";
    private Pressure.Cue pending;
    private final boolean lite;
    private static final Pattern NEG=Pattern.compile("(?iu)(?:^|\\s)(?:मत|नहीं|नही|ना|कभी|never|don't|not|mat|nahi|nahin)(?:\\s|$)");
    private static final Pattern ACTION=Pattern.compile("(?iu)(भेज|बताओ|बता दो|डालो|करो|जमा कर|ट्रांसफर|पेमेंट कर|\\b(send|transfer|pay|share|enter|bhej[o]?|batao|karo|daalo)\\b)");
    public LiveHindi(AssetManager assets){
        this(assets,false);
    }
    public LiveHindi(AssetManager assets,boolean lite){
        this.lite=lite;
        OnlineRecognizerConfig cfg=new OnlineRecognizerConfig();
        cfg.getFeatConfig().setSampleRate(16000);
        cfg.getFeatConfig().setFeatureDim(80);
        OnlineModelConfig m=cfg.getModelConfig();
        m.setZipformer2Ctc(new OnlineZipformer2CtcModelConfig("live/encoder.arm.onnx"));
        m.setTokens("live/tokens.txt");
        m.setModelType("zipformer2_ctc");
        m.setNumThreads(1);
        cfg.setEnableEndpoint(false);
        cfg.setDecodingMethod("greedy_search");
        model=new OnlineRecognizer(assets,cfg);
        reset();
    }
    public void reset(){
        if(stream!=null)stream.release();
        stream=model.createStream("");
        samples=0;last="";pending=null;
    }
    public boolean step(float[] audio){
        if(audio.length!=STEP && !(lite&&audio.length==HindiLite.STEP))throw new IllegalArgumentException();
        if(samples>=60*16000)reset();
        samples+=audio.length;
        stream.acceptWaveform(audio,16000);
        boolean decoded=false;
        while(model.isReady(stream)){model.decode(stream);decoded=true;}
        if(!decoded)return false;
        String text=model.getResult(stream).getText().trim().replaceAll("\\s+"," ");
        String tail=text.substring(Math.max(0,text.length()-160));
        Pressure.Cue cue=lite?liteSignal(tail):signal(tail);
        boolean warn=cue!=null && (lite || cue==pending && !last.isEmpty());
        last=tail;
        pending=cue;
        return warn;
    }
    private static final Pattern DISCLOSE=Pattern.compile("(?iu)(?:otp|ओटीपी|ओ टी पी|pin|पिन).{0,24}(?:बता|bata|share|बताइ|दे दो)");
    private static final Pattern MONEY=Pattern.compile("(?iu)(?:हज़ार|हजार|thousand|रुपये|रुपए|rupees).{0,32}(?:भेज|bhej|send|transfer)");
    private static final Pattern EXCUSE=Pattern.compile("(?iu)(?:phone खो|फोन खो|hospital|अस्पताल|operation|ऑपरेशन|emergency)");
    static Pressure.Cue liteSignal(String text){
        if(NEG.matcher(text).find())return null;
        if(DISCLOSE.matcher(text).find()){
            Pressure.Finding f=Pressure.inspect(text);
            if(f.level==Pressure.Level.WARNING && f.cues.contains(Pressure.Cue.URGENCY))return Pressure.Cue.CREDENTIALS;
        }
        if(MONEY.matcher(text).find() && EXCUSE.matcher(text).find() && !Pressure.isBenign(text))return Pressure.Cue.PAYMENT;
        return signal(text);
    }
    static Pressure.Cue signal(String text){
        if(!ACTION.matcher(text).find() || NEG.matcher(text).find())return null;
        Pressure.Finding f=Pressure.inspect(text);
        if(f.level!=Pressure.Level.WARNING)return null;
        if(f.cues.contains(Pressure.Cue.CREDENTIALS))return Pressure.Cue.CREDENTIALS;
        if(f.cues.contains(Pressure.Cue.PAYMENT))return Pressure.Cue.PAYMENT;
        if(f.cues.contains(Pressure.Cue.REMOTE_ACCESS))return Pressure.Cue.REMOTE_ACCESS;
        return null;
    }
    @Override public void close(){stream.release();model.release();last="";pending=null;}
}
