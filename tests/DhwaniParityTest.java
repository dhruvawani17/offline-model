package org.saath.detector;

import ai.onnxruntime.OrtSession;
import java.nio.*;
import java.nio.file.*;
import java.util.*;

/** Compare production Java inference to independent model-card results from ml/dhwani_audit.py. */
public final class DhwaniParityTest {
    public static void main(String[] args) throws Exception {
        Path root=Paths.get(".local-build/ml");
        List<String> rows=Files.readAllLines(root.resolve("dhwani/reference.tsv"));
        if(rows.size()!=45)throw new AssertionError("Incomplete regression reference");
        int gated=0, flips=0, thresholdFlips=0;
        double max=0;
        try(OrtSession model=Detector.openAcoustic(null,"",2)){
            if(model==null)throw new IllegalStateException("Dhwani missing");
            for(String row:rows){
                String[] fields=row.split("\t");
                Path path=root.resolve("v31/test").resolve(fields[0]);
                ShortBuffer data=ByteBuffer.wrap(Files.readAllBytes(path)).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer();
                float[] pcm=new float[data.remaining()];
                for(int i=0;i<pcm.length;i++)pcm[i]=data.get()/32768f;
                double expected=Double.parseDouble(fields[2]);
                double actual=Detector.scoreFrame(model,pcm,Integer.parseInt(fields[1]));
                if(Double.isNaN(expected)&&Double.isNaN(actual)){gated++;continue;}
                if(!Double.isFinite(actual)||!Double.isFinite(expected))throw new AssertionError("Gate mismatch");
                max=Math.max(max,Math.abs(actual-expected));
                if((actual>0)!=(expected>0))flips++;
                if((actual>=3)!=(expected>=3))thresholdFlips++;
            }
        }
        System.out.printf("rows=%d gated=%d maxAbsMarginError=%.8f classChanges=%d thresholdChanges=%d%n",
                rows.size(),gated,max,flips,thresholdFlips);
        if(gated==rows.size()||max>.01||flips!=0||thresholdFlips!=0)throw new AssertionError();
    }
}
