package org.saath.app;

/** Host test: compile with SpeakerphoneStatus.java and run org.saath.app.SpeakerphoneStatusTest. */
public final class SpeakerphoneStatusTest {
    private static void has(String fragment,String text){
        if(!text.contains(fragment))throw new AssertionError("Expected "+fragment+" in "+text);
    }

    public static void main(String[] args){
        SpeakerphoneStatus stopped=new SpeakerphoneStatus();
        has("Preparing",stopped.message());
        stopped.finish();
        has("No clear speech was checked",stopped.message());

        SpeakerphoneStatus silent=new SpeakerphoneStatus();
        silent.start();
        has("Waiting for clear speech",silent.message());
        silent.result(0,false);
        silent.finish();
        has("No clear speech was checked",silent.message());

        SpeakerphoneStatus clear=new SpeakerphoneStatus();
        clear.start();
        clear.result(0,true);
        clear.finish();
        has("No alert in the speech checked",clear.message());
        has("safety is unknown",clear.message());

        SpeakerphoneStatus partial=new SpeakerphoneStatus();
        partial.start();
        partial.result(0,false);
        partial.result(0,true);
        partial.finish();
        has("Check incomplete",partial.message());
        has("Coverage gap",partial.coverage());

        SpeakerphoneStatus failed=new SpeakerphoneStatus();
        failed.start();
        failed.result(0,true);
        failed.fail();
        failed.finish();
        has("Check interrupted",failed.message());
        has("unavailable",failed.coverage());

        SpeakerphoneStatus reviewed=new SpeakerphoneStatus();
        reviewed.result(1,true);
        String reviewMessage=reviewed.message();
        has("Pause and verify\n",reviewMessage);
        has("official app",reviewMessage);
        reviewed.result(1,true);
        reviewed.result(0,false);
        reviewed.finish();
        if(!reviewMessage.equals(reviewed.message()))throw new AssertionError("Review message changed on repeat or finish");
        has("Coverage gap",reviewed.coverage());

        SpeakerphoneStatus warning=new SpeakerphoneStatus();
        warning.result(1,true);
        warning.result(2,true);
        String warningMessage=warning.message();
        has("Possible scam\n",warningMessage);
        has("Hang up and call back",warningMessage);
        has("share codes",warningMessage);
        warning.result(2,true);
        warning.result(0,false);
        warning.fail();
        warning.finish();
        if(warning.level()!=2)throw new AssertionError("Warning was downgraded");
        if(!warningMessage.equals(warning.message()))throw new AssertionError("Warning message changed after interruption");
        has("unavailable",warning.coverage());

        System.out.println("7 speakerphone states passed");
    }
}
