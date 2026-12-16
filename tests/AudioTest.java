package org.saath.detector;

import java.nio.*;
import java.nio.file.*;
import java.util.*;

public class AudioTest {
    public static void main(String[] args)throws Exception {
        try (Detector engine = new Detector(null,args[0]+"/")) {
            assert engine.analyze(new float[80000]).windows==0;
            assert engine.analyze(new float[100]).finding.level==Pressure.Level.INCONCLUSIVE;
            for (int i=1;i<args.length;i++) {
                FloatBuffer b=ByteBuffer.wrap(Files.readAllBytes(Path.of(args[i]))).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer();
                float[] pcm=new float[b.remaining()]; b.get(pcm);
                for(int j=0;j<pcm.length;j++) pcm[j]=Math.max(-1,Math.min(1,pcm[j]));
                long t=System.nanoTime();
                Detector.Result r=engine.analyze(pcm);
                System.out.printf(Locale.ROOT,"%s %s %s %s %d windows %.3f %.0fms%n%s%n",
                    args[i],r.language,r.finding.level,r.finding.cues,r.windows,r.medianSpoofMargin,(System.nanoTime()-t)/1e6,r.transcript);
                assert r.windows==0 ? Float.isNaN(r.medianSpoofMargin) : Float.isFinite(r.medianSpoofMargin);
                assert !r.transcript.isBlank();
                if(args[i].endsWith("/normal.pcm")) assert r.finding.level==Pressure.Level.INCONCLUSIVE;
                if(args[i].endsWith("/en.pcm")) assert r.finding.level==Pressure.Level.WARNING;
            }
        }
    }
}
