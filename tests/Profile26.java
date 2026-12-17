package org.saath.detector;

import java.io.*;
import java.nio.*;
import java.nio.file.*;
import java.util.*;
import java.util.stream.Stream;

/** Stage 25 synthetic data only. Fixed order within each run, balanced across arms. */
public final class Profile26 {
    static final Path ROOT = Path.of(".local-build/ml/v25");
    static final String DIR = ROOT.resolve("model") + "/";
    static float[] samples(Path path, int end) throws IOException {
        byte[] data = Files.readAllBytes(path);
        if (data.length != 40 * Detector.RATE) throw new IOException("Fixture length");
        ShortBuffer pcm = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer();
        pcm.position((end - 8) * Detector.RATE);
        float[] audio = new float[8 * Detector.RATE];
        for(int i=0; i<audio.length; i++) audio[i]=pcm.get()/32768f;
        return audio;
    }
    static Detector.Result measure(Detector d, String variant, Path p, int end) throws Exception {
        float[] pcm=samples(p,end);
        Detector.Timings times=new Detector.Timings();
        long begin=System.nanoTime();
        Detector.Result r=d.analyze(pcm,times);
        long total=System.nanoTime()-begin;
        if (variant.equals("full")) {
            if (r.windows==0 || !Float.isFinite(r.medianSpoofMargin)) throw new AssertionError();
        } else if (r.windows!=0 || !Float.isNaN(r.medianSpoofMargin) || r.hasSyntheticSignal())
            throw new AssertionError();
        System.out.printf(Locale.ROOT,"%s\t%s\t%d\t%s\t%d\t%d\t%d\t%d%n",
            p.getFileName(), variant, end, r.finding.level,
            times.diagnosticNs,times.speechNs,times.intentNs,total);
        return r;
    }
    static void compare(Detector.Result a, Detector.Result b) {
        if(!a.transcript.equals(b.transcript) || a.finding.level!=b.finding.level ||
           !a.finding.cues.equals(b.finding.cues) || !a.language.equals(b.language) ||
           a.quality!=b.quality || Double.compare(a.risk,b.risk)!=0 ||
           a.translationReview!=b.translationReview) throw new AssertionError("Scam output drift");
    }
    public static void main(String[] args) throws Exception {
        Path temp = Files.createTempDirectory(Path.of(".local-build/ml/v26"), "pack-");
        try(InputStream pack=Files.newInputStream(Path.of("out/packs/hi-en.saath"));
            Stream<Path> paths=Files.list(ROOT.resolve("stream"))) {
            LanguagePack selected=LanguagePack.install(temp.toFile(),Files.readAllBytes(Path.of(DIR,"packs.der")),pack);
            if(!"hi-en".equals(selected.language)) throw new IOException();
            List<Path> cases=new ArrayList<>(paths.sorted().toList());
            if(cases.size()!=20) throw new IOException();
            Collections.shuffle(cases,new Random(2601));
            try(Detector full=new Detector(null,DIR,selected,true);
                Detector lean=new Detector(null,DIR,selected,true,false)) {
                // Exclude first-run initialization on both engines.
                float[] warmup=samples(cases.get(0),8);
                compare(full.analyze(warmup),lean.analyze(warmup));
                for(int i=0;i<cases.size();i++){
                    Path p=cases.get(i);
                    if(i%4<2)measure(lean,"early",p,11);
                    if(i%2==0)compare(measure(full,"full",p,12),measure(lean,"lean",p,12));
                    else compare(measure(lean,"lean",p,12),measure(full,"full",p,12));
                    if(i%4>=2)measure(lean,"early",p,11);
                }
            }
        } finally {
            try (Stream<Path> files=Files.walk(temp)) {
                for(Path file:files.sorted(Comparator.reverseOrder()).toList()) Files.delete(file);
            }
        }
    }
}
