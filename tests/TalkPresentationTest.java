package org.saath.talk;

public final class TalkPresentationTest {
    public static void main(String[] args){
        TalkPresentation s=new TalkPresentation();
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
        expect(s.title().equals("No clear speech yet"),"empty result is not no-alert");
        s.finding(0,true);
        expect(s.title().equals("No alert in speech checked"),"no alert is limited to checked speech");
        expect(s.detail().contains("safety are unknown"),"no safety verdict");

        s.finding(1,true);
        expect(s.title().equals("Verify this request"),"review");
        s.coverageGap();
        expect(s.hasGap() && s.severity()==1,"coverage is separate from alert");
        s.finding(2,true);
        String title=s.title(), detail=s.detail();
        s.finding(0,false);
        s.finding(1,true);
        expect(s.severity()==2 && s.title().equals(title) && s.detail().equals(detail),"warning remains and copy is stable");

        s.micStopped();
        expect(!s.isMicActive() && s.isAudioActive(),"microphone stop leaves remote audio state alone");
        s.ended();
        expect(!s.detail().startsWith("End the call"),"ended warning omits irrelevant action");
        expect(s.severity()==2 && !s.isMicActive() && !s.isAudioActive(),"stop media, retain warning");
        s.connected();
        expect(!s.isAudioActive(),"duplicate connection cannot reopen ended call");
        s.waiting();
        expect(!s.hasGap() && s.severity()==0 && !s.isMicActive(),"new call has clean state");
        s.connected();
        s.ended();
        expect(s.title().equals("No clear speech checked"),"end without evidence is explicit");
        System.out.println("19 Talk presentation checks passed");
    }

    private static void expect(boolean pass,String detail){
        if(!pass)throw new AssertionError(detail);
    }
}
