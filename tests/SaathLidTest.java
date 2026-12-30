package ai.saath.lid;

import java.io.*;
import java.nio.*;
import java.nio.channels.FileChannel;
import java.nio.file.*;
import java.util.*;

/** Run with assertions enabled and synthetic float32le 16 kHz fixtures. */
public final class SaathLidTest {
    private static float[] signal(int size) {
        float[] pcm = new float[size];
        for (int i=0; i<size; i++) pcm[i] = (i%2==0 ? 0.1f : -0.1f);
        return pcm;
    }

    private static void boundaries() {
        assert !SaathLid.usable(signal(31999));
        assert SaathLid.usable(signal(32000));
        for (int length : new int[]{32001,127999,128000,128001}) {
            float[] input = signal(length);
            for (float bad : new float[]{Float.NaN,Float.POSITIVE_INFINITY,-1.1f}) {
                input[length-1] = bad;
                assert !SaathLid.usable(input) : "Invalid final sample accepted at length "+length;
            }
        }
        float[] longClip = signal(128001);
        longClip[0] = Float.NaN;
        assert SaathLid.usable(longClip);
        longClip[1] = Float.NaN;
        assert !SaathLid.usable(longClip);
        assert !SaathLid.usable(Arrays.copyOf(signal(34*320),32000));
        assert SaathLid.usable(Arrays.copyOf(signal(35*320),32000));
    }

    public static void main(String[] args) throws Exception {
        if (!SaathLidTest.class.desiredAssertionStatus()) throw new IllegalStateException("Enable -ea");
        boundaries();
        Path assets = Paths.get("app/src/main/assets");
        float[] constant = new float[32000];
        Arrays.fill(constant, 0.4f);
        assert !SaathLid.usable(constant);
        assert !SaathLid.usable(new float[31999]);
        try (FileChannel model = FileChannel.open(assets.resolve(SaathLid.MODEL));
             InputStream labels = Files.newInputStream(assets.resolve(SaathLid.LABELS));
             SaathLid lid = new SaathLid(model.map(FileChannel.MapMode.READ_ONLY,0,model.size()),labels)) {
            assert lid.rank(new float[128000]).isEmpty();
            // Exercise the native model in CI without requiring recordings.
            assert lid.rank(signal(32001)).size()==107;
            for (String arg : args) {
                FloatBuffer samples = ByteBuffer.wrap(Files.readAllBytes(Paths.get(arg)))
                    .order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer();
                float[] pcm = new float[samples.remaining()];
                samples.get(pcm);
                List<SaathLid.Candidate> ranks = lid.rank(pcm);
                assert ranks.size() == 107;
                for (int i=1; i<ranks.size(); i++) assert ranks.get(i-1).score >= ranks.get(i).score;
                System.out.println(Paths.get(arg).getFileName()+" top suggestion "+ranks.get(0).code);
                float[] padded = Arrays.copyOf(pcm,pcm.length+128000);
                assert lid.rank(padded).isEmpty();
            }
        }
        System.out.println("PASS: language model inference and audio boundaries");
    }
}
