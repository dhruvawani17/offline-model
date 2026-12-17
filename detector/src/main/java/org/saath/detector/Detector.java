package org.saath.detector;

import android.content.res.AssetManager;
import ai.onnxruntime.*;
import com.k2fsa.sherpa.onnx.*;
import java.io.*;
import java.nio.FloatBuffer;
import java.util.*;

/** One instance per worker. No capture, persistence, telemetry or network. */
public final class Detector implements AutoCloseable {
    public static final int RATE = 16000, MAX_SAMPLES = 24 * RATE, FRAME = 64600;
    private final OfflineRecognizer speech;
    private final String selected;
    private final IntentModel intent;
    public enum Quality { INSUFFICIENT_AUDIO, NO_TRANSCRIPT, LIMITED_EVIDENCE, ANALYZED }
    private final OrtSession acoustic;
    private final StreamingVad vad;
    private boolean closed;
    public static final class Result {
        public final Pressure.Finding finding;
        public final String language, transcript, modelVersion;
        /** English speech or the secondary translation that triggered review. Use transcript for native scripts. */
        @Deprecated public final String translation;
        public final Set<String> languages;
        public final Quality quality;
        public final double risk;
        public final boolean contextUsed, translationReview;
        // Research diagnostic only. This model is not calibrated for callers.
        public final float medianSpoofMargin;
        public final int windows;
        /** Provisional abstention band. This is a raw logit difference, not a likelihood. */
        public boolean hasSyntheticSignal() { return windows>0 && medianSpoofMargin>=3.0f; }
        private Result(String text, String lang, float margin, int n, IntentModel.Score score, boolean context, boolean audible) {
            this(text,lang,margin,n,score,context,audible,"");
        }
        private Result(String text,String lang,float margin,int n,IntentModel.Score score,boolean context,boolean audible,String fallback) {
            transcript=text; translation=lang.equals("en") ? text : fallback; language=lang;
            translationReview=!fallback.isEmpty();
            modelVersion=score.version; risk=score.enoughEvidence?score.risk:Double.NaN;
            finding=score.finding; contextUsed=context;
            LinkedHashSet<String> ids=new LinkedHashSet<>();
            if (!lang.isEmpty()) {
                if (lang.equals("hi-en")) { ids.add("hi");ids.add("en"); }
                else ids.add(lang);
            }
            if (!lang.isEmpty() && !lang.equals("en") && text.matches(".*[a-zA-Z]{2,}.*")) ids.add("en");
            languages=Collections.unmodifiableSet(ids);
            quality=!audible ? Quality.INSUFFICIENT_AUDIO : text.isEmpty() ? Quality.NO_TRANSCRIPT :
                    score.enoughEvidence ? Quality.ANALYZED : Quality.LIMITED_EVIDENCE;
            medianSpoofMargin=margin; windows=n;
        }
    }
    public Detector(AssetManager assets) throws Exception { this(Objects.requireNonNull(assets),"",null); }
    public Detector(AssetManager assets,LanguagePack pack) throws Exception {
        this(Objects.requireNonNull(assets),"",pack);
    }
    Detector(AssetManager assets,String dir) throws Exception {this(assets,dir,null);}
    public Detector(AssetManager assets,LanguagePack pack,boolean trial) throws Exception {
        this(Objects.requireNonNull(assets),"",pack,trial);
    }
    Detector(AssetManager assets,String dir,LanguagePack pack) throws Exception {this(assets,dir,pack,false);}
    /** Conversation risk only. The research voice model is neither opened nor evaluated. */
    public static Detector forScamDetection(AssetManager assets, LanguagePack pack, boolean trial) throws Exception {
        return new Detector(Objects.requireNonNull(assets),"",pack,trial,false);
    }
    /** Experimental conversation risk with Silero streaming VAD gate. */
    static Detector forScamDetectionWithVad(AssetManager assets, LanguagePack pack, boolean trial, String vadModelPath) throws Exception {
        StreamingVad v = new StreamingVad(Objects.requireNonNull(vadModelPath), 0.30f, 0.25f, 0.10f);
        try {
            return new Detector(Objects.requireNonNull(assets), "", pack, trial, false, v);
        } catch (Exception | Error e) {
            v.close();
            throw e;
        }
    }
    Detector(AssetManager assets,String dir,LanguagePack pack,boolean trial) throws Exception {
        this(assets,dir,pack,trial,true);
    }
    Detector(AssetManager assets,String dir,LanguagePack pack,boolean trial,boolean voiceDiagnostic) throws Exception {
        this(assets,dir,pack,trial,voiceDiagnostic,null);
    }
    Detector(AssetManager assets,String dir,LanguagePack pack,boolean trial,boolean voiceDiagnostic,StreamingVad vad) throws Exception {
        this.vad=vad;
        selected=pack==null ? "" : pack.language;
        OfflineRecognizerConfig cfg = new OfflineRecognizerConfig();
        OfflineModelConfig model = cfg.getModelConfig();
        if(pack==null){
            model.setWhisper(new OfflineWhisperModelConfig(dir+"base-encoder.int8.onnx",
                    dir+"base-decoder.int8.onnx","","transcribe",-1));
            model.setTokens(dir+"base-tokens.txt");
            model.setModelType("whisper");
        }else{
            String root=pack.directory.getAbsolutePath()+File.separator;
            model.setTokens(root+"tokens.txt");
            if(selected.equals("hi-en")){
                model.setWhisper(new OfflineWhisperModelConfig(root+"encoder.int8.onnx",
                        root+"decoder.int8.onnx","hi","transcribe",-1));
                model.setModelType("whisper");
            }else model.setNemo(new OfflineNemoEncDecCtcModelConfig(root+"model.int8.onnx"));
        }
        model.setNumThreads(3);
        model.setDebug(false);
        acoustic = voiceDiagnostic ? openAcoustic(assets,dir) : null;
        try { intent=new IntentModel(assets,dir,trial); }
        catch(Exception | Error e){if(acoustic!=null)acoustic.close();if(this.vad!=null)this.vad.close();throw e;}
        try { speech = new OfflineRecognizer(pack==null?assets:null,cfg); }
        catch(RuntimeException | Error e) { intent.close();if(acoustic!=null)acoustic.close();if(this.vad!=null)this.vad.close();throw e; }
    }
    private static OrtSession openAcoustic(AssetManager assets,String dir) throws IOException,OrtException {
        OrtEnvironment environment = OrtEnvironment.getEnvironment();
        try (OrtSession.SessionOptions opts = new OrtSession.SessionOptions();
             InputStream stream = assets == null ? new FileInputStream(dir+"aasist.onnx") : assets.open("aasist.onnx")) {
            opts.setIntraOpNumThreads(2);
            opts.setInterOpNumThreads(1);
            byte[] block = new byte[32768];
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            for(int n; (n=stream.read(block))!=-1;) bytes.write(block,0,n);
            return environment.createSession(bytes.toByteArray(), opts);
        }
    }
    // Only the host profiler supplies a timer. No audio, text or identifiers.
    static final class Timings {
        long diagnosticNs, speechNs, intentNs;
    }
    /** Synchronous. Supply 16 kHz mono float PCM at [-1,1]. Do not call on UI or audio threads. */
    public synchronized Result analyze(float[] pcm) throws OrtException {
        return analyze(pcm,null);
    }
    synchronized Result analyze(float[] pcm,Timings timings) throws OrtException {
        return analyze(pcm,timings,false);
    }
    synchronized Result analyze(float[] pcm,Timings timings,boolean bypassAudibleGate) throws OrtException {
        if (closed) throw new IllegalStateException("Closed");
        if (pcm.length>MAX_SAMPLES) throw new IllegalArgumentException("Maximum window is 24 seconds");
        for (float sample : pcm)
            if (!Float.isFinite(sample) || Math.abs(sample)>1.001f)
                throw new IllegalArgumentException("Expected normalized PCM");
        boolean minDuration = vad != null ? pcm.length < StreamingVad.FRAME : pcm.length < 2 * RATE;
        boolean speechPresent = !minDuration && (bypassAudibleGate || (vad != null ? vadGate(vad, pcm) : audible(pcm, 0, pcm.length)));
        if (!speechPresent) return new Result("","",Float.NaN,0,intent.inspect(""),false,false);
        long start=timings==null ? 0 : System.nanoTime();
        int n=0;
        float median=Float.NaN;
        if(acoustic!=null) {
            OrtEnvironment environment=OrtEnvironment.getEnvironment();
            List<Float> margins = new ArrayList<>();
            // Only real, audible windows. Never pad, loop or score silence.
            for (int pos=0; pos+FRAME<=pcm.length; pos+=FRAME/2) {
                if (!audible(pcm,pos,FRAME)) continue;
                try (OnnxTensor x = OnnxTensor.createTensor(environment,
                        FloatBuffer.wrap(pcm,pos,FRAME).slice(),new long[] {1,FRAME});
                     OrtSession.Result out = acoustic.run(Collections.singletonMap("wav",x))) {
                    float[] logits=((float[][])out.get(0).getValue())[0];
                    float margin = logits[0]-logits[1];
                    if(Float.isFinite(margin)) margins.add(margin);
                }
            }
            Collections.sort(margins);
            n=margins.size();
            median = n==0 ? Float.NaN : (margins.get((n-1)/2)+margins.get(n/2))/2;
        }
        if(timings!=null) {
            long now=System.nanoTime();
            timings.diagnosticNs=now-start;
            start=now;
        }
        OfflineRecognizerResult r=decode(pcm);
        String text=r.getText().trim(),lang=selected.isEmpty()?r.getLang():selected;
        if(timings!=null) {
            long now=System.nanoTime();
            timings.speechNs=now-start;
            start=now;
        }
        IntentModel.Score primary=intent.inspect(text);
        if(timings!=null)timings.intentNs=System.nanoTime()-start;
        // Reuse the loaded Whisper weights. Translation can only request review.
        if(selected.isEmpty() && !lang.equals("en") && primary.finding.level==Pressure.Level.INCONCLUSIVE) {
            OfflineRecognizerConfig cfg=speech.getConfig();
            try {
                cfg.getModelConfig().getWhisper().setTask("translate");
                speech.setConfig(cfg);
                String alternate=decode(pcm).getText().trim();
                Pressure.Finding rule=Pressure.inspect(alternate);
                if(rule.level!=Pressure.Level.INCONCLUSIVE){
                    EnumSet<Pressure.Cue> evidence=EnumSet.noneOf(Pressure.Cue.class);
                    evidence.addAll(rule.cues);
                    IntentModel.Score review=new IntentModel.Score(
                        new Pressure.Finding(Pressure.Level.REVIEW,evidence),Double.NaN,primary.version,false);
                    return new Result(text,lang,median,n,review,false,true,alternate);
                }
            } finally {
                cfg.getModelConfig().getWhisper().setTask("transcribe");
                speech.setConfig(cfg);
            }
        }
        return new Result(text,lang,median,n,primary,false,true);
    }
    private OfflineRecognizerResult decode(float[] pcm) {
        OfflineStream stream=speech.createStream();
        try {
            stream.acceptWaveform(pcm,RATE);
            speech.decode(stream);
            return speech.getResult(stream);
        } finally { stream.release(); }
    }
    public synchronized IntentModel.Score analyzeText(String text)throws OrtException{
        if(closed)throw new IllegalStateException("Closed");
        return intent.inspect(text);
    }
    synchronized Result withHistory(Result current,String previous)throws OrtException{
        if(previous.isEmpty() || current.transcript.isEmpty() ||
                current.finding.level==Pressure.Level.WARNING)return current;
        IntentModel.Score combined=analyzeText(previous+" "+current.transcript);
        if(combined.finding.level.compareTo(current.finding.level)<=0)return current;
        // Old statements alone must not produce repeat alerts on an unrelated turn.
        if(combined.finding.level.compareTo(analyzeText(previous).finding.level)<=0)return current;
        return new Result(current.transcript,current.language,current.medianSpoofMargin,current.windows,combined,true,true);
    }
    private static boolean audible(float[] x,int start,int count) {
        int active=0;
        for(int i=start;i+320<=start+count;i+=320) {
            double sum=0;
            for(int j=i;j<i+320;j++) sum+=x[j]*x[j];
            if (sum/320>0.00001) active++;
        }
        return active>=35;
    }
    private static boolean vadGate(StreamingVad v, float[] x) {
        v.reset();
        for (int pos = 0; pos < x.length; pos += 320) {
            v.accept(x, pos, Math.min(320, x.length - pos));
        }
        return v.finishWindow();
    }
    @Override public synchronized void close() throws OrtException {
        if (!closed) {
            closed=true;
            try { speech.release(); } finally {
                try { intent.close(); } finally {
                    try { if(acoustic!=null)acoustic.close(); } finally {
                        if(vad!=null)vad.close();
                    }
                }
            }
        }
    }
}
