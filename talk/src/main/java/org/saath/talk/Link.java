package org.saath.talk;

import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import javax.net.ssl.*;
import java.io.*;
import java.net.*;
import java.security.*;
import java.security.cert.CertificateException;
import java.security.cert.X509Certificate;
import java.util.*;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/** Single-use mutual TLS. Both users authenticate the pair of public keys before audio. */
final class Link implements Closeable {
    static final int PORT=45861;
    private final CountDownLatch consent=new CountDownLatch(1);
    private volatile boolean closed;
    private volatile Socket transport;
    private volatile ServerSocket listener;
    private SSLSocket tls;

    static InetAddress address(String ip) throws IOException {
        if(!ip.matches("[0-9]{1,3}(\\.[0-9]{1,3}){3}"))throw new IOException();
        byte[] bytes=new byte[4];
        int i=0;
        for(String part:ip.split("\\.")){
            int value=Integer.parseInt(part);
            if(value>255)throw new IOException();
            bytes[i++]=(byte)value;
        }
        InetAddress a=InetAddress.getByAddress(bytes);
        if(!a.isSiteLocalAddress())throw new IOException();
        return a;
    }

    // Restrict the key manager to this app's signing key. No TLS resumption across calls.
    private static synchronized SSLContext context(String name) throws Exception {
        String alias=name+"-tls2";
        KeyStore store=KeyStore.getInstance("AndroidKeyStore");
        store.load(null);
        if(!store.containsAlias(alias)){
            KeyPairGenerator generator=KeyPairGenerator.getInstance("EC","AndroidKeyStore");
            generator.initialize(new KeyGenParameterSpec.Builder(alias,KeyProperties.PURPOSE_SIGN|KeyProperties.PURPOSE_VERIFY)
                .setAlgorithmParameterSpec(new java.security.spec.ECGenParameterSpec("secp256r1"))
                // Conscrypt signs the already hashed TLS transcript with NONEwithECDSA.
                .setDigests(KeyProperties.DIGEST_NONE,KeyProperties.DIGEST_SHA256,KeyProperties.DIGEST_SHA384,KeyProperties.DIGEST_SHA512).build());
            generator.generateKeyPair();
        }
        PrivateKey key=(PrivateKey)store.getKey(alias,null);
        X509Certificate cert=(X509Certificate)store.getCertificate(alias);
        X509ExtendedKeyManager km=new X509ExtendedKeyManager(){
            public String[] getClientAliases(String type,Principal[] issuers){return new String[]{alias};}
            public String[] getServerAliases(String type,Principal[] issuers){return new String[]{alias};}
            public String chooseClientAlias(String[] types,Principal[] issuers,Socket s){return alias;}
            public String chooseServerAlias(String type,Principal[] issuers,Socket s){return "EC".equals(type)?alias:null;}
            public String chooseEngineClientAlias(String[] types,Principal[] issuers,SSLEngine engine){return chooseClientAlias(types,issuers,null);}
            public String chooseEngineServerAlias(String type,Principal[] issuers,SSLEngine engine){return chooseServerAlias(type,issuers,null);}
            public PrivateKey getPrivateKey(String a){return key;}
            public X509Certificate[] getCertificateChain(String a){return new X509Certificate[]{cert};}
        };
        X509TrustManager trust=new X509TrustManager(){
            private void verify(X509Certificate[] chain) throws CertificateException {
                if(chain==null||chain.length!=1||!"EC".equals(chain[0].getPublicKey().getAlgorithm()))
                    throw new CertificateException();
                try{chain[0].verify(chain[0].getPublicKey());}
                catch(GeneralSecurityException e){throw new CertificateException(e);}
            }
            public void checkClientTrusted(X509Certificate[] c,String type)throws CertificateException{verify(c);}
            public void checkServerTrusted(X509Certificate[] c,String type)throws CertificateException{verify(c);}
            public X509Certificate[] getAcceptedIssuers(){return new X509Certificate[0];}
        };
        SSLContext ctx=SSLContext.getInstance("TLS");
        ctx.init(new KeyManager[]{km},new TrustManager[]{trust},null);
        return ctx;
    }

    void listen(InetAddress local,int port)throws IOException{
        listener=new ServerSocket();
        if(closed){listener.close();throw new IOException();}
        listener.setReuseAddress(true);
        listener.bind(new InetSocketAddress(local,port));
        listener.setSoTimeout(90000);
    }
    int port(){return listener.getLocalPort();}
    String connect(InetAddress remote,int port,String alias)throws Exception{
        boolean client=remote!=null;
        if(client){
            transport=new Socket();
            if(closed){transport.close();throw new IOException();}
            transport.connect(new InetSocketAddress(remote,port),7000);
        }else{
            transport=listener.accept();
            listener.close();
        }
        if(closed){transport.close();throw new IOException();}
        InetAddress peer=transport.getInetAddress();
        if(!peer.isSiteLocalAddress()&&!peer.isLoopbackAddress())throw new IOException();
        transport.setTcpNoDelay(true);
        tls=(SSLSocket)context(alias).getSocketFactory().createSocket(transport,peer.getHostAddress(),transport.getPort(),true);
        tls.setUseClientMode(client);
        if(!client)tls.setNeedClientAuth(true);
        tls.setSoTimeout(12000);
        tls.startHandshake();
        SSLSession session=tls.getSession();
        byte[] mine=session.getLocalCertificates()[0].getPublicKey().getEncoded();
        byte[] theirs=session.getPeerCertificates()[0].getPublicKey().getEncoded();
        if(Arrays.equals(mine,theirs))throw new IOException();
        MessageDigest hash=MessageDigest.getInstance("SHA-256");
        hash.update(client?mine:theirs);
        byte[] pair=hash.digest(client?theirs:mine);
        StringBuilder code=new StringBuilder();
        for(int i=0;i<12;i++) code.append(String.format(Locale.ROOT,"%02X%s",pair[i],i%2==1?" ":""));
        return code.toString().trim();
    }
    void approve(){consent.countDown();}
    private volatile boolean ready;
    void awaitBoth()throws Exception{
        if(!consent.await(60,TimeUnit.SECONDS)||closed)throw new IOException();
        tls.setSoTimeout(60000);
        tls.getOutputStream().write(1);
        if(tls.getInputStream().read()!=1||closed)throw new IOException();
        tls.setSoTimeout(10000);
        ready=true;
    }
    DataInputStream input()throws IOException{
        if(!ready||closed)throw new IOException();
        return new DataInputStream(tls.getInputStream());
    }
    OutputStream output()throws IOException{
        if(!ready||closed)throw new IOException();
        return tls.getOutputStream();
    }
    public void close(){
        closed=true;
        consent.countDown();
        try{if(listener!=null)listener.close();}catch(IOException ignored){}
        try{if(transport!=null)transport.close();}catch(IOException ignored){}
    }
}
