package org.saath.detector;

import java.util.Set;
import java.nio.*;
import java.nio.file.*;
import java.util.concurrent.*;

/** Host integration demonstration with synthetic fixtures, no real transactions. */
public final class HostDemo {
    public static void main(String[] args)throws Exception{
        var page=HostChecks.checkPage("https://test.invalid/login","Confirm account access",
                Set.of("bank.example"),true);
        if(page.level!=Pressure.Level.WARNING)throw new AssertionError();
        var prompt=HostChecks.paymentPrompt(page,true,false);
        System.out.println("Mock bank first-party origin mismatch, payment prompt "+prompt);
        try(Detector engine=new Detector(null,args[0]+"/",null,true)){
            var queue=new LinkedBlockingQueue<Detector.Result>();
            try(CallSession stream=new CallSession(engine,queue::add,()->{throw new AssertionError();})){
                FloatBuffer pcm=ByteBuffer.wrap(Files.readAllBytes(Path.of(args[1]))).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer();
                short[] packet=new short[320];
                for(int k=0;k<400;k++){
                    for(int j=0;j<packet.length;j++)packet[j]=(short)(pcm.hasRemaining()?Math.max(-1,Math.min(1,pcm.get()))*32767:0);
                    if(!stream.offer(packet,packet.length))throw new AssertionError();
                }
                var result=queue.poll(45,TimeUnit.SECONDS);
                if(result==null || result.finding.level!=Pressure.Level.WARNING)throw new AssertionError();
                Verdict verdict=Verdict.fromResult(result,Verdict.SourceType.HOST_AUDIO,
                    null,null,System.currentTimeMillis(),null,null,Verdict.Coverage.unknown());
                CallVerdictLog log=new CallVerdictLog();
                CallVerdictLog.Display display=log.present(verdict);
                if(!display.title().equals(Verdict.State.STRONG_FRAUD_EVIDENCE.label))
                    throw new AssertionError("Unexpected verdict title: "+display.title());
                System.out.println("Mock OEM stream, 400 synthetic 20 ms packets, "+display.title()
                    +" — "+Verdict.Copy.detail(verdict)+" "+Verdict.Copy.action(verdict));
                log.end();
            }
        }
    }
}
