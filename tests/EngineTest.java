package org.saath.detector;

import java.nio.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import static org.saath.detector.Pressure.Level.WARNING;

public final class EngineTest {
    public static void main(String[] args)throws Exception {
        if (args.length != 2) throw new IllegalArgumentException("Usage: EngineTest <model-dir> <audio-pcm>");
        TextEngineTest.run(args[0]);
        try(Detector d=new Detector(null,args[0]+"/")){
            for(float[] bad : new float[][]{new float[]{Float.NaN},new float[]{1.7f},new float[Detector.MAX_SAMPLES+1]}){
                try{d.analyze(bad);throw new AssertionError("Invalid input accepted");}
                catch(IllegalArgumentException expected){}
            }
            var x=ByteBuffer.wrap(Files.readAllBytes(Path.of(args[1]))).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer();
            var in=new short[Detector.RATE*8];
            for(int i=0;i<in.length && x.hasRemaining();i++)
                in[i]=(short)Math.round(32767*Math.max(-1,Math.min(1,x.get())));
            var results=new LinkedBlockingQueue<Detector.Result>();
            var session=new CallSession(d,results::add,()->{throw new AssertionError("Unavailable");});
            for(int i=0;i<in.length;i+=320) if(!session.offer(Arrays.copyOfRange(in,i,i+320),320))throw new AssertionError();
            var r=results.poll(30,TimeUnit.SECONDS);
            assert r!=null && r.finding.level==WARNING;
            System.out.println("8 s host stream in 20 ms packets: "+r.finding.level+" "+r.finding.cues);
            session.close();
            try{session.offer(in,100);throw new AssertionError();}catch(IllegalStateException expected){}
            // An unrelated second session must not inherit any earlier call content.
            try(var silent=new CallSession(d,results::add,()->{})){
                silent.offer(new short[48000],48000);
                assert silent.flush();
                var silence=results.poll(5,TimeUnit.SECONDS);
                assert silence!=null && silence.windows==0 && silence.finding.cues.isEmpty();
            }
            System.out.println("Invalid input, flush, silence, closure and call separation passed");
        }
    }
}
