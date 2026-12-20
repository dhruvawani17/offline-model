package org.saath.talk;

import org.saath.detector.Verdict;

public final class TalkPresentationTest {
    public static void main(String[] args){
        long[] now={2_000_000L};
        TalkPresentation s=new TalkPresentation(()->now[0]);
        expect(s.title().equals("Local checks not started"),"waiting");
        s.finding(2,true);
        expect(s.severity()==0 && !s.isAudioActive(),"ignore preconnection callbacks");

        s.connected();
        expect(s.title().equals("Waiting for remote audio"),"connected is not a successful check");
        expect(!s.isMicActive() && !s.isAudioActive(),"no media claims on connect");
        s.audioStarted();
        expect(!s.isMicActive() && s.isAudioActive(),"remote audio is not local mic");
        expect(s.title().equals("Checking remote speech"),"first audio is not a result");
        s.micStarted();
        expect(s.isMicActive(),"confirmed local mic");
        s.finding(0,false);
        expect(s.title().equals("Insufficient speech"),"empty result is not an assessment");
        expect(!s.detail().toLowerCase().contains("don’t pay"),"insufficient speech shows no payment advice");
        s.finding(0,true);
        expect(s.title().equals("Assessed without indicators"),"no indicators is explicit");
        expect(s.detail().contains("does not verify who is calling"),"no safety verdict");
        noUnsafeClaims(s.title()+" "+s.detail());

        s.finding(1,true);
        expect(s.title().equals("Suspicious evidence"),"review");
        s.coverageGap();
        expect(s.hasGap() && s.severity()==1,"coverage is separate from alert");
        now[0]+=3000;
        s.finding(2,true);
        String title=s.title(), detail=s.detail();
        expect(title.equals("Strong fraud evidence"),"strong warning title");
        expect(detail.contains("Possible scam") && detail.contains("Stop before you act"),"strong warning copy");
        noUnsafeClaims(title+" "+detail);
        s.finding(0,false);
        expect(s.severity()==2 && s.title().equals(title),"warning remains after unavailable later window");
        expect(s.detail().contains("Earlier in this call at") && s.detail().contains("Current check: Insufficient speech"),
            "retained warning timestamp and current state distinguished");
        s.finding(1,true);
        expect(s.severity()==2 && s.title().equals("Strong fraud evidence"),"warning remains and title stable");
        expect(s.detail().contains("Current check: Suspicious evidence"),"current check stays separate");
        String reviewDetail=s.detail();
        s.finding(1,true);
        expect(s.detail().equals(reviewDetail),"duplicate current review copy stays stable");

        s.micStopped();
        expect(!s.isMicActive() && s.isAudioActive(),"microphone stop leaves remote audio state alone");
        s.ended();
        expect(!s.detail().startsWith("End the call"),"ended warning omits irrelevant action");
        expect(s.severity()==2 && !s.isMicActive() && !s.isAudioActive(),"stop media, retain warning");
        expect(s.title().equals("Strong fraud evidence"),"ending keeps strongest supported warning");
        noUnsafeClaims(s.title()+" "+s.detail());
        s.connected();
        expect(!s.isAudioActive(),"duplicate connection cannot reopen ended call");
        s.waiting();
        expect(!s.hasGap() && s.severity()==0 && !s.isMicActive(),"new call has clean state");
        s.connected();
        s.finding(0,true);
        s.ended();
        expect(s.title().equals("Assessed without indicators"),"end with a completed assessment stays explicit");
        s.waiting();
        s.connected();
        s.ended();
        expect(s.title().equals("Insufficient speech"),"end without evidence is explicit");

        // Shared verdicts with evidence flow through unchanged and retain timestamps.
        s.waiting();
        s.connected();
        s.audioStarted();
        org.saath.detector.Pressure.Finding finding=org.saath.detector.Pressure.inspect("OTP batao");
        expect(finding.level==org.saath.detector.Pressure.Level.WARNING,"fixture must be a warning");
        Verdict warning=Verdict.fromFinding(finding,true,0.9,"m1",
            Verdict.SourceType.REMOTE_AUDIO,now[0]);
        now[0]+=1000;
        s.record(warning);
        expect(s.title().equals("Strong fraud evidence"),"shared strong verdict");
        expect(s.detail().toLowerCase().contains("code"),"matching credential action");
        expect(!s.detail().toLowerCase().contains("pay"),"no unmatched payment action");
        expect(!s.isMicActive(),"remote audio does not claim local microphone");
        now[0]+=4000;
        s.finding(0,false);
        expect(s.detail().contains("Earlier in this call at"),"shared warning retained with timestamp");
        expect(s.detail().contains("Current check: Insufficient speech"),"shared current state distinguished");
        s.ended();
        expect(s.title().equals("Strong fraud evidence"),"ended shared warning retained in display only");
        System.out.println("26 Talk presentation checks passed");
    }

    private static void noUnsafeClaims(String text){
        String lower=text.toLowerCase(java.util.Locale.ROOT);
        for(String forbidden:new String[]{"verified caller","protected"})
            if(lower.contains(forbidden))throw new AssertionError("Unsafe wording: "+forbidden);
        if(java.util.regex.Pattern.compile("\\bsafe\\b").matcher(lower).find())
            throw new AssertionError("Bare safe wording: "+text);
    }

    private static void expect(boolean pass,String detail){
        if(!pass)throw new AssertionError(detail);
    }
}
