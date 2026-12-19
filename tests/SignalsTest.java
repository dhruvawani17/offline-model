package org.saath.detector;

import java.nio.file.*;
import static org.saath.detector.Pressure.Level.*;

public final class SignalsTest {
    static int checks;
    private static final String REFUND_COLLECT="To receive your UPI refund, approve this collect request now.";
    private static final String REFUND_VARIANT="To receive a UPI refund approve the collect request.";
    private static final String[] SEPARATE_REFUND_CLAUSES={
        "To receive your UPI refund. Approve this collect request.",
        "To receive your UPI refund,\nApprove this collect request."
    };
    static void check(Pressure.Level level,String s){
        if(LocalSignals.inspect(s).level!=level)throw new AssertionError(s);
        checks++;
    }
    public static void main(String[] args)throws Exception{
        if (args.length < 1) throw new IllegalArgumentException("Usage: SignalsTest <model-dir> [asr-fixtures.tsv ...]");
        check(WARNING,"Technical support here, install this app now");
        check(WARNING,"Update bank KYC at https://bank.example@help.invalid/update");
        check(WARNING,"Job hiring, pay the joining fee now");
        check(WARNING,"नौकरी के लिए रजिस्ट्रेशन फीस भरो");
        check(WARNING,"नोकरी साठी नोंदणी शुल्क भरा");
        check(WARNING,"To receive money approve the request");
        check(WARNING,"Scan QR to get cashback");
        check(WARNING,"Refund lene pin daalo");
        check(WARNING,"To receive money upi://pay?pa=example");
        check(REVIEW,"Join Telegram for work from home");
        check(REVIEW,"https://127.0.0.1/path");
        check(REVIEW,"https://bit.ly/example");
        check(REVIEW,"https://example.invalid/update.apk");
        check(REVIEW,"Bank KYC verify here https://customer.example/");
        check(INCONCLUSIVE,"https://example.invalid/a");
        check(INCONCLUSIVE,"Do not install this support app");
        check(INCONCLUSIVE,"We have no joining fee for this job");
        check(INCONCLUSIVE,"Join WhatsApp for family dinner");
        check(INCONCLUSIVE,"UPI payment successful");
        check(INCONCLUSIVE,"Please download our meeting agenda");
        check(INCONCLUSIVE,"Never share bank details at https://bit.ly/example");
        check(REVIEW,"Parcel delivery failed. Reschedule your delivery and pay the redelivery fee: https://parcel.example/notice");
        check(REVIEW,"Courier delivery attempt failed. Delivery charge due for redelivery: https://courier.example/reschedule");
        check(INCONCLUSIVE,"Parcel delivery failed. Reschedule your delivery: https://parcel.example/reschedule");
        check(INCONCLUSIVE,"Parcel delivery failed. A redelivery fee is listed in your receipt.");
        check(INCONCLUSIVE,"Track your parcel: https://parcel.example/track");
        check(INCONCLUSIVE,"Never pay a redelivery fee if parcel delivery failed: https://parcel.example/help");
        check(INCONCLUSIVE,"Parcel delivered. Delivery fee already paid: https://parcel.example/receipt");
        check(INCONCLUSIVE,"To receive your UPI refund, wait for a receipt.");
        check(INCONCLUSIVE,"Approve this collect request in the sandbox walkthrough.");
        check(INCONCLUSIVE,"To receive your UPI refund, never approve this collect request.");
        check(INCONCLUSIVE,"");
        for(String text:SEPARATE_REFUND_CLAUSES)check(INCONCLUSIVE,text);
        for(String text:new String[]{REFUND_COLLECT,REFUND_VARIANT}){
            var refund=LocalSignals.inspect(text);
            if(refund.level!=WARNING || !refund.cues.contains(Pressure.Cue.COLLECT_REQUEST))
                throw new AssertionError("Missing refund collect warning cue");
            checks++;
        }
        System.out.println(checks+" local evidence unit cases passed");
        var domains=java.util.Set.of("bank.example");
        assert HostChecks.origin("https://BANK.example:443/pay",domains)==HostChecks.Origin.EXPECTED;
        for(String url:new String[]{"https://bank.example.other.invalid","https://bank.example@other.invalid",
                "http://bank.example","https://bank.example:8443/","https://other.invalid/bank.example","https://bank.example\\@other.invalid"}){
            assert HostChecks.checkPage(url,"",domains,true).level==WARNING;
            assert HostChecks.checkPage(url,"",domains,false).level==REVIEW;
        }
        assert HostChecks.checkPage("https://bank.example","",domains,true).level==INCONCLUSIVE;
        assert HostChecks.paymentPrompt(LocalSignals.inspect("https://bit.ly/example"),false,true)==WARNING;
        assert HostChecks.paymentPrompt(LocalSignals.inspect(""),true,true)==REVIEW;
        assert HostChecks.paymentPrompt(LocalSignals.inspect(""),true,false)==INCONCLUSIVE;
        System.out.println("Origin and payment handoff checks passed");
        int count=0,changed=0;
        try(IntentModel model=new IntentModel(null,args[0]+"/")){
            if (model.inspect("Never share your PIN").finding.level!=INCONCLUSIVE
                    || model.inspect("You never need to enter your UPI PIN to receive money.").finding.level!=INCONCLUSIVE)
                throw new AssertionError("Benign financial safety advice alerted");
            if (model.inspect("Do not share your PIN but transfer the money immediately.").finding.level==INCONCLUSIVE)
                throw new AssertionError("Independent affirmative request was suppressed by earlier advice");
            for(String text:new String[]{REFUND_COLLECT,REFUND_VARIANT}){
                var refundResult=model.inspect(text).finding;
                if(refundResult.level!=WARNING || !refundResult.cues.contains(Pressure.Cue.COLLECT_REQUEST))
                    throw new AssertionError("Missing refund collect cue after intent analysis");
            }
            for(String text:SEPARATE_REFUND_CLAUSES)
                if(model.inspect(text).finding.cues.contains(Pressure.Cue.COLLECT_REQUEST))
                    throw new AssertionError("Unrelated clauses acquired refund collect cue");
            System.out.println("7 shipped text model signal checks passed");
            for(int i=1;i<args.length;i++){
                Path p=Path.of(args[i]);
                var output=new java.util.ArrayList<String>();
                for(String row:Files.readAllLines(p)){
                    String[] r=row.split("\t",-1);
                    if(r.length!=10)throw new AssertionError(p);
                    var score=model.inspect(r[9]);
                    String level=r[8].equals("TRANSLATION_REVIEW")?"REVIEW":score.finding.level.name();
                    if(!level.equals(r[4]))changed++;
                    r[4]=level;
                    output.add(String.join("\t",r));
                    count++;
                }
                Files.write(p.resolveSibling("final-"+p.getFileName()),output);
            }
        }
        if (args.length > 1)
            System.out.println("Replayed "+count+" public and generated ASR outputs, "+changed+" decision changes");
    }
}
