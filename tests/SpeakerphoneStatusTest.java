package org.saath.app;

/** Host test: compile with the shared verdict contract and run org.saath.app.SpeakerphoneStatusTest. */
public final class SpeakerphoneStatusTest {
    private static final long T0 = 1_000_000L;

    private static void has(String fragment,String text){
        if(text==null || !text.contains(fragment))throw new AssertionError("Expected "+fragment+" in "+text);
    }
    private static void lacks(String fragment,String text){
        if(text!=null && text.toLowerCase(java.util.Locale.ROOT).contains(fragment.toLowerCase(java.util.Locale.ROOT)))
            throw new AssertionError("Unexpected "+fragment+" in "+text);
    }
    private static void noUnsafeClaims(String text){
        for(String forbidden:new String[]{"verified caller","protected"})lacks(forbidden,text);
        if(java.util.regex.Pattern.compile("\\bsafe\\b",java.util.regex.Pattern.CASE_INSENSITIVE)
                .matcher(text).find())throw new AssertionError("Bare safe wording in "+text);
    }

    public static void main(String[] args){
        SpeakerphoneStatus stopped=new SpeakerphoneStatus();
        has("Preparing",stopped.message());
        stopped.finish();
        has("Insufficient speech",stopped.message());
        noUnsafeClaims(stopped.message());
        if(!stopped.cleared())throw new AssertionError("Stop cleared verdict references");

        SpeakerphoneStatus silent=new SpeakerphoneStatus();
        silent.start();
        has("Waiting for clear speech",silent.message());
        silent.result(0,false);
        silent.finish();
        has("Insufficient speech",silent.message());
        noUnsafeClaims(silent.message());

        SpeakerphoneStatus clear=new SpeakerphoneStatus();
        clear.start();
        clear.result(0,true);
        clear.finish();
        has("Assessed without indicators",clear.message());
        has("does not verify who is calling",clear.message());
        lacks("Strong fraud evidence",clear.message());
        lacks("don’t pay",clear.message());
        noUnsafeClaims(clear.message());

        SpeakerphoneStatus partial=new SpeakerphoneStatus();
        partial.start();
        partial.result(0,false);
        partial.result(0,true);
        partial.finish();
        has("Assessed without indicators",partial.message());
        has("Coverage gap",partial.coverage());
        lacks("Strong fraud evidence",partial.message());

        SpeakerphoneStatus failed=new SpeakerphoneStatus();
        failed.start();
        failed.result(0,true);
        failed.fail();
        failed.finish();
        has("Input unavailable",failed.message());
        has("unavailable",failed.coverage());
        noUnsafeClaims(failed.message());

        long[] now={T0};
        SpeakerphoneStatus reviewed=new SpeakerphoneStatus(()->now[0]);
        reviewed.result(1,true);
        String reviewMessage=reviewed.message();
        has("Suspicious evidence",reviewMessage);
        has("Pause and verify",reviewMessage);
        has("official app",reviewMessage);
        reviewed.result(1,true);
        if(!reviewed.message().equals(reviewMessage))
            throw new AssertionError("Repeated review should keep stable copy");
        now[0]+=5000;
        reviewed.result(0,false);
        String lowered=reviewed.message();
        has("Earlier in this call at",lowered);
        has("Suspicious evidence",lowered);
        has("Current check: Insufficient speech",lowered);
        reviewed.finish();
        if(reviewed.level()!=1)throw new AssertionError("Review was downgraded");
        has("Earlier in this call at",reviewed.message());
        has("Current check: Insufficient speech",reviewed.message());
        noUnsafeClaims(reviewed.message());
        if(!reviewed.cleared())throw new AssertionError("Review references retained at session end");

        SpeakerphoneStatus warning=new SpeakerphoneStatus(()->now[0]);
        warning.result(1,true);
        warning.result(2,true);
        String warningMessage=warning.message();
        has("Strong fraud evidence",warningMessage);
        has("Possible scam",warningMessage);
        has("Stop before you act",warningMessage);
        warning.result(2,true);
        warning.result(0,false);
        warning.fail();
        warning.finish();
        if(warning.level()!=2)throw new AssertionError("Warning was downgraded");
        has("Earlier in this call at",warning.message());
        has("Strong fraud evidence",warning.message());
        has("Current check: Input unavailable",warning.message());
        has("unavailable",warning.coverage());
        noUnsafeClaims(warning.message());
        if(!warning.cleared())throw new AssertionError("Warning references retained at session end");

        // A new call session must not inherit a prior warning.
        SpeakerphoneStatus next=new SpeakerphoneStatus(()->now[0]);
        next.start();
        next.result(0,false);
        lacks("Strong fraud evidence",next.message());
        lacks("Earlier in this call",next.message());
        next.finish();
        if(!next.cleared())throw new AssertionError("Next session not cleared");

        System.out.println("9 speakerphone status and retained-warning checks passed");
    }
}
