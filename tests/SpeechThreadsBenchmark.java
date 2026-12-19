package org.saath.detector;

import android.content.res.AssetManager;
import java.lang.reflect.Constructor;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import com.sun.management.OperatingSystemMXBean;
import java.lang.management.ManagementFactory;

public final class SpeechThreadsBenchmark {
    private static void put(MessageDigest digest, String value){
        byte[] bytes=value.getBytes(java.nio.charset.StandardCharsets.UTF_8);
        digest.update(ByteBuffer.allocate(4).putInt(bytes.length).array());
        digest.update(bytes);
    }
    private static void outcome(MessageDigest digest, Detector.Result result) {
        put(digest,result.transcript); put(digest,result.language);
        put(digest,result.finding.level.name()); put(digest,result.finding.cues.toString());
        put(digest,result.quality.name()); put(digest,Long.toString(Double.doubleToRawLongBits(result.risk)));
        put(digest,Boolean.toString(result.translationReview)); put(digest,result.modelVersion);
    }
    public static void main(String[] args) throws Exception {
        int threads=Integer.parseInt(args[0]);
        String dir=Paths.get(args[1]).toAbsolutePath()+java.io.File.separator;
        List<float[]> clips=new ArrayList<>();
        for(int i=2;i<args.length;i++){
            byte[] data=Files.readAllBytes(Paths.get(args[i]));
            if(data.length!=8*Detector.RATE*4)throw new IllegalArgumentException("Expected exactly eight seconds");
            float[] samples=new float[8*Detector.RATE];
            ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer().get(samples);
            clips.add(samples);
        }
        var os=(OperatingSystemMXBean)ManagementFactory.getOperatingSystemMXBean();
        Constructor<Detector> ctor=Detector.class.getDeclaredConstructor(AssetManager.class,String.class,LanguagePack.class,
            boolean.class,boolean.class,int.class,int.class);
        ctor.setAccessible(true);
        var digest=MessageDigest.getInstance("SHA-256");
        var measured=new ArrayList<Long>(); int transcribed=0;
        try(Detector d=ctor.newInstance(null,dir,null,false,false,-1,threads)){
            for(float[] audio:clips)d.analyze(audio);
            long processCpu=os.getProcessCpuTime();
            for(int round=0;round<3;round++)for(float[] audio:clips){
                long start=System.nanoTime();
                Detector.Result result=d.analyze(audio);
                measured.add(System.nanoTime()-start);
                if(!result.transcript.isBlank())transcribed++;
                outcome(digest,result);
            }
            processCpu=os.getProcessCpuTime()-processCpu;
            Collections.sort(measured);
            System.out.printf(Locale.ROOT,"threads=%d n=%d nonempty=%d median_ms=%.2f process_cpu_ms_per_clip=%.2f parity=%s%n",
                threads,measured.size(),transcribed,
                (measured.get(measured.size()/2)+measured.get((measured.size()-1)/2))/2e6,processCpu/1e6/measured.size(),
                HexFormat.of().formatHex(digest.digest()));
        }
    }
}
