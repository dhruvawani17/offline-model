package org.saath.detector;

import android.content.Context;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.*;
import java.security.spec.X509EncodedKeySpec;
import java.util.*;
import java.util.zip.*;

/** Authenticated, offline-only pack import. Never interpret an entry name as a path. */
public final class LanguagePack {
    public static final List<String> SUPPORTED=Collections.unmodifiableList(Arrays.asList(
        "hi","hi-en","mr","ta","te","bn","kn","ml","gu"));
    public final String language;
    final File directory;
    private LanguagePack(String lang,File root){language=lang;directory=root;}
    private static File root(Context c){return new File(c.getNoBackupFilesDir(),"speech-v1");}
    public static List<String> installed(Context c){
        List<String> out=new ArrayList<>();
        for(String l:SUPPORTED) if(new File(root(c),l).isDirectory())out.add(l);
        return out;
    }
    public static LanguagePack open(Context c,String lang)throws IOException {
        if(!SUPPORTED.contains(lang)) throw new IOException("Unsupported language");
        File dir=new File(root(c),lang);
        if(!dir.isDirectory()) throw new IOException("Pack unavailable");
        return new LanguagePack(lang,dir);
    }
    public static LanguagePack install(Context c,InputStream input)throws Exception {
        try(InputStream key=c.getAssets().open("packs.der")){
            return install(root(c),limited(key,1024),input);
        }
    }
    private static byte[] limited(InputStream in,int max)throws IOException{
        ByteArrayOutputStream b=new ByteArrayOutputStream();
        for(int i;(i=in.read())!=-1;){
            if(b.size()>=max)throw new IOException("Oversize metadata");
            b.write(i);
        }
        return b.toByteArray();
    }
    private static void entry(ZipInputStream in,String name)throws IOException{
        ZipEntry e=in.getNextEntry();
        if(e==null || !name.equals(e.getName()) || e.getMethod()!=ZipEntry.STORED)
            throw new IOException("Invalid entry");
    }
    static synchronized LanguagePack install(File parent,byte[] key,InputStream input)throws Exception {
        try(ZipInputStream zin=new ZipInputStream(new BufferedInputStream(input))){
            entry(zin,"manifest");byte[] manifest=limited(zin,1024);
            entry(zin,"signature");byte[] sig=limited(zin,128);
            Signature verifier=Signature.getInstance("SHA256withECDSA");
            verifier.initVerify(KeyFactory.getInstance("EC").generatePublic(new X509EncodedKeySpec(key)));
            verifier.update(manifest);
            if(!verifier.verify(sig))throw new SignatureException("Unknown pack signature");
            String[] lines=new String(manifest,StandardCharsets.US_ASCII).split("\n");
            if(lines.length<4 || !"saath-1".equals(lines[0]) || !SUPPORTED.contains(lines[1]))
                throw new IOException("Unsupported pack");
            String lang=lines[1];
            String[] names=lang.equals("hi-en") ? new String[]{"encoder.int8.onnx","decoder.int8.onnx","tokens.txt"}:
                new String[]{"model.int8.onnx","tokens.txt"};
            if(lines.length!=2+names.length)throw new IOException();
            Files.createDirectories(parent.toPath());
            File target=new File(parent,lang);
            if(target.exists())throw new IOException("Already installed");
            File staging=Files.createTempDirectory(parent.toPath(),".pending").toFile();
            try{
                long total=0;
                byte[] buf=new byte[65536];
                for(int i=0;i<names.length;i++){
                    String name=names[i];
                    String[] rule=lines[i+2].split(" ");
                    if(rule.length!=3 || !name.equals(rule[0]))throw new IOException();
                    long size=Long.parseLong(rule[1]);
                    if(size<1 || size>250000000 || (total+=size)>250000000)throw new IOException();
                    entry(zin,name);
                    MessageDigest digest=MessageDigest.getInstance("SHA-256");
                    try(OutputStream stream=new FileOutputStream(new File(staging,name))){
                        for(int n;(n=zin.read(buf))!=-1;){
                            if((size-=n)<0)throw new IOException();
                            digest.update(buf,0,n);stream.write(buf,0,n);
                        }
                    }
                    StringBuilder hex=new StringBuilder();
                    for(byte b:digest.digest())hex.append(String.format(Locale.ROOT,"%02x",b&255));
                    if(size!=0 || !rule[2].contentEquals(hex))throw new IOException("Pack checksum mismatch");
                }
                if(zin.getNextEntry()!=null)throw new IOException("Unexpected file");
                Files.move(staging.toPath(),target.toPath(),StandardCopyOption.ATOMIC_MOVE);
                return new LanguagePack(lang,target);
            }finally{
                if(staging.exists()){
                    for(String n:names)Files.deleteIfExists(new File(staging,n).toPath());
                    Files.deleteIfExists(staging.toPath());
                }
            }
        }
    }
}
