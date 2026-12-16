package org.saath.detector;
import java.io.*;
import java.nio.file.*;
import java.util.*;

/** Public speech tests only. Never pass private calls to this test. */
public class Benchmark {
    public static void main(String[] args)throws Exception {
        String dir=args[0]+"/",lang=args[2];
        LanguagePack chosen=null;
        if(!lang.equals("auto")){
            File dest=Files.createTempDirectory(Path.of(args[1]),"import-").toFile();
            byte[] key=Files.readAllBytes(Path.of(dir,"packs.der"));
            Path file=Path.of("out/packs",lang+".saath");
            try(InputStream in=Files.newInputStream(file)){
                chosen=LanguagePack.install(dest,key,in);
            }
            if(!chosen.language.equals(lang))throw new AssertionError();
            if(lang.equals("hi")){
                try(InputStream bad=new ByteArrayInputStream(new byte[]{1,2,3})){
                    LanguagePack.install(dest,key,bad);throw new AssertionError("Malformed accepted");
                }catch(IOException expected){}
                try(InputStream in=Files.newInputStream(file)){
                    byte[] wrong=key.clone();wrong[wrong.length-1]^=1;
                    LanguagePack.install(dest,wrong,in);throw new AssertionError("Wrong key accepted");
                }catch(java.security.GeneralSecurityException expected){}
            }
        }
        try(Detector model=new Detector(null,dir,chosen,Boolean.getBoolean("saath.trial"))){
            for(int i=3;i<args.length;i++){
                Path f=Path.of(args[i]);float[] pcm=Baseline.load(f);
                long t=System.nanoTime();
                Detector.Result r=model.analyze(pcm);
                System.out.printf(Locale.ROOT,"%s\t%s\t%s\t%s\t%s\t%.3f\t%.1f\t%.5f\t%s\t%s%n",
                    lang,f.getParent().getFileName(),f.getFileName(),r.language,r.finding.level,r.medianSpoofMargin,
                    (System.nanoTime()-t)/1e6,r.risk,r.translationReview?"TRANSLATION_REVIEW":r.quality,r.transcript.replaceAll("\\s+"," "));
            }
        }finally{
            if(chosen!=null){
                for(File f:Objects.requireNonNull(chosen.directory.listFiles()))Files.delete(f.toPath());
                Files.delete(chosen.directory.toPath());Files.delete(chosen.directory.getParentFile().toPath());
            }
        }
    }
}
