package org.saath.detector;

import java.io.*;
import java.nio.*;
import java.nio.file.*;
import java.util.*;
import java.security.MessageDigest;

/**
 * Aggregate-only scoring for approved, de-identified call excerpts.
 * No transcript, file name, score, speaker or call ID leaves this worker.
 */
public final class FieldAudit {
    private static final class Count {
        final int[][] bins=new int[2][3];
        int low;
        void tally(int target,Detector.Result r){
            bins[target][r.finding.level.ordinal()]++;
            if(r.quality!=Detector.Quality.ANALYZED)low++;
        }
        void emit(String language){
            for(int y=0;y<2;y++)System.out.printf(Locale.ROOT,"%s\t%d\t%d\t%d\t%d%n",
                language,y,bins[y][0],bins[y][1],bins[y][2]);
            System.err.printf(Locale.ROOT,"%s insufficient or limited evidence %d%n",language,low);
        }
    }
    static Detector open(String assets,String pack,Path dir)throws Exception{
        if(pack.equals("auto"))return new Detector(null,assets+"/");
        if(!LanguagePack.SUPPORTED.contains(pack))throw new IOException();
        try(InputStream in=Files.newInputStream(Path.of("out/packs",pack+".saath"))){
            LanguagePack p=LanguagePack.install(dir.toFile(),Files.readAllBytes(Path.of(assets,"packs.der")),in);
            if(!pack.equals(p.language))throw new IOException();
            return new Detector(null,assets+"/",p);
        }
    }
    public static void main(String[] args){
        try{run(args);}catch(Exception | LinkageError error){
            System.err.println("Audit failed. Check manifest, runtime, duplicates, pack and PCM format.");
            System.exit(1);
        }
    }
    private static void run(String[] args)throws Exception{
        Path root=Path.of(args[1]).toRealPath();
        Set<String> groups=new HashSet<>(),digests=new HashSet<>();
        Map<String,Count> stats=new TreeMap<>();
        Path temp=Files.createTempDirectory(Path.of(".local-build"),"audit-");
        try(Detector detector=open(args[0],args[2],temp)){
            for(String line:Files.readAllLines(root.resolve("audit.tsv"))){
                String[] r=line.split("\t",-1);
                if(r.length!=4 || !r[0].matches("[0-9a-f]{32}") || !groups.add(r[0])
                        || !r[1].matches("(?:en|hi|bn|ta|te|mr|gu|kn|ml)(?:-en)?")
                        || !r[2].matches("[01]") || !r[3].matches("[a-zA-Z0-9_-]+[.]pcm"))throw new IOException();
                Path file=root.resolve(r[3]).toRealPath();
                long size=Files.size(file);
                if(!file.getParent().equals(root) || size<64000 || size>2L*Detector.MAX_SAMPLES || size%2!=0)throw new IOException();
                byte[] bytes=Files.readAllBytes(file);
                if(!digests.add(Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-256").digest(bytes))))
                    throw new IOException();
                ShortBuffer samples=ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer();
                float[] audio=new float[samples.remaining()];
                for(int i=0;i<audio.length;i++)audio[i]=samples.get()/32768f;
                stats.computeIfAbsent(r[1],k->new Count()).tally(Integer.parseInt(r[2]),detector.analyze(audio));
                Arrays.fill(bytes,(byte)0);Arrays.fill(audio,0);
            }
        }finally{
            try(var files=Files.walk(temp)){
                for(Path path:files.sorted(Comparator.reverseOrder()).toList())Files.delete(path);
            }
        }
        if(stats.isEmpty())throw new IOException();
        System.out.println("language\ttarget\tinconclusive\treview\twarning");
        stats.forEach((language,count)->count.emit(language));
    }
}
