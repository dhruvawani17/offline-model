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
    private final OrtEnvironment environment;
    private final OrtSession acoustic;
    private boolean closed;
    public static final class Result {
        public final Pressure.Finding finding;
        public final String language, translation;
        // Research diagnostic only. This model is not calibrated for callers.
        public final float medianSpoofMargin;
        public final int windows;
        /** Provisional abstention band. This is a raw logit difference, not a likelihood. */
        public boolean hasSyntheticSignal() { return windows>0 && medianSpoofMargin>=3.0f; }
        private Result(String text, String lang, float margin, int n) {
            translation=text; language=lang; finding=Pressure.inspect(text);
            medianSpoofMargin=margin; windows=n;
        }
    }
    public Detector(AssetManager assets) throws Exception { this(Objects.requireNonNull(assets), ""); }
    // Host test harness uses the exact same files in an unpacked directory.
    Detector(AssetManager assets, String dir) throws Exception {
        OfflineRecognizerConfig cfg = new OfflineRecognizerConfig();
        OfflineModelConfig model = cfg.getModelConfig();
        model.setWhisper(new OfflineWhisperModelConfig(dir+"base-encoder.int8.onnx",
                dir+"base-decoder.int8.onnx", "", "translate", -1));
        model.setTokens(dir+"base-tokens.txt");
        model.setModelType("whisper");
        model.setNumThreads(3);
        model.setDebug(false);
        environment = OrtEnvironment.getEnvironment();
        try (OrtSession.SessionOptions opts = new OrtSession.SessionOptions();
             InputStream stream = assets == null ? new FileInputStream(dir+"aasist.onnx") : assets.open("aasist.onnx")) {
            opts.setIntraOpNumThreads(2);
            opts.setInterOpNumThreads(1);
            byte[] block = new byte[32768];
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            for(int n; (n=stream.read(block))!=-1;) bytes.write(block,0,n);
            acoustic = environment.createSession(bytes.toByteArray(), opts);
        }
        try { speech = new OfflineRecognizer(assets,cfg); }
        catch(RuntimeException | Error e) { acoustic.close(); throw e; }
    }
    /** Synchronous. Supply 16 kHz mono float PCM at [-1,1]. Do not call on UI or audio threads. */
    public synchronized Result analyze(float[] pcm) throws OrtException {
        if (closed) throw new IllegalStateException("Closed");
        if (pcm.length>MAX_SAMPLES) throw new IllegalArgumentException("Maximum window is 24 seconds");
        for (float sample : pcm)
            if (!Float.isFinite(sample) || Math.abs(sample)>1.001f)
                throw new IllegalArgumentException("Expected normalized PCM");
        if (pcm.length<2*RATE || !audible(pcm,0,pcm.length)) return new Result("","",Float.NaN,0);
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
        int n=margins.size();
        float median = n==0 ? Float.NaN : (margins.get((n-1)/2)+margins.get(n/2))/2;
        OfflineStream stream = speech.createStream();
        try {
            stream.acceptWaveform(pcm,RATE);
            speech.decode(stream);
            OfflineRecognizerResult r=speech.getResult(stream);
            return new Result(r.getText().trim(),r.getLang(),median,n);
        } finally { stream.release(); }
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
    @Override public synchronized void close() throws OrtException {
        if (!closed) {
            closed=true;
            try { speech.release(); } finally { acoustic.close(); }
        }
    }
}
