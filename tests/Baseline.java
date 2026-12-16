package org.saath.detector;
import java.nio.*;
import java.nio.file.*;
import java.util.*;
/** V1 risk baseline on public evaluation recordings. Never print a transcript. */
public final class Baseline {
    public static float[] load(Path file)throws Exception{
        FloatBuffer b=ByteBuffer.wrap(Files.readAllBytes(file)).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer();
        float[] pcm=new float[b.remaining()]; b.get(pcm);
        for(int j=0;j<pcm.length;j++)pcm[j]=Math.max(-1,Math.min(1,pcm[j]));
        return pcm;
    }
    public static void main(String[] args)throws Exception {
        try (Detector engine=new Detector(null,args[0]+"/")) {
            for(int i=1;i<args.length;i++) {
                Path f=Path.of(args[i]);long t=System.nanoTime();
                Detector.Result r=engine.analyze(load(f));
                System.out.printf(Locale.ROOT,"%s\t%s\t%s\t%s\t%.3f\t%.1f%n",f.getParent().getFileName(),f.getFileName(),r.language,r.finding.level,r.medianSpoofMargin,(System.nanoTime()-t)/1e6);
            }
        }
    }
}
