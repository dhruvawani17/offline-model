package org.saath.app;

/** Presentation state only. Called on the UI thread; never stores speech or changes a verdict. */
final class SpeakerphoneStatus {
    private int level;
    private boolean started, hasSpeech, gap, failed, finished;

    void start(){started=true;}
    void markGap(){gap=true;}
    void fail(){failed=true;}
    void finish(){finished=true;}
    void result(int nextLevel,boolean clearSpeech){
        level=Math.max(level,nextLevel);
        hasSpeech|=clearSpeech;
        if(!clearSpeech)markGap();
    }
    int level(){return level;}

    String message(){
        if(level==2)return "Possible scam\nHang up and call back using a number you know. Don’t send money or share codes.";
        if(level==1)return "Pause and verify\nUse an official app or a number you know before acting.";
        if(finished){
            if(failed)return "Check interrupted. Caller safety is unknown.";
            if(!hasSpeech)return "No clear speech was checked. Caller safety is unknown.";
            if(gap)return "Check incomplete. Caller safety is unknown.";
            return "No alert in the speech checked. Caller safety is unknown.";
        }
        if(!started)return "Preparing detector…";
        return hasSpeech?"Listening for scam requests…":"Waiting for clear speech to check…";
    }

    String coverage(){
        if(failed)return "The microphone or detector became unavailable. Some or all audio was not checked.";
        if(gap)return "Coverage gap. Some audio could not be checked.";
        return "The microphone may miss the caller. No alert does not mean safe.";
    }
}
