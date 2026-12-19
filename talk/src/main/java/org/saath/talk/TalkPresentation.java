package org.saath.talk;

/** A single call's UI state. Update on the UI thread; never retains speech or peer details. */
final class TalkPresentation {
    private enum Phase { WAITING, CONNECTED, ENDED }

    private Phase phase=Phase.WAITING;
    private boolean remoteAudio, mic, gap, gotResult, clearSpeech;
    private int severity;

    void waiting(){
        phase=Phase.WAITING;
        remoteAudio=false;
        mic=false;
        gap=false;
        gotResult=false;
        clearSpeech=false;
        severity=0;
    }

    void connected(){
        if(phase==Phase.WAITING)phase=Phase.CONNECTED;
    }

    /** Call only after remote samples are observed. It does not establish local microphone use. */
    void audioStarted(){
        if(phase==Phase.CONNECTED)remoteAudio=true;
    }

    /** Optional: call only after recording is confirmed by the microphone owner. */
    void micStarted(){
        if(phase==Phase.CONNECTED)mic=true;
    }

    void micStopped(){mic=false;}

    void coverageGap(){
        if(phase==Phase.CONNECTED)gap=true;
    }

    /** 0: inconclusive; 1: review; 2: warning. A later window never lowers an earlier alert. */
    void finding(int rank,boolean speech){
        if(phase!=Phase.CONNECTED)return;
        if(rank<0 || rank>2)throw new IllegalArgumentException("Unknown finding level");
        remoteAudio=true;
        gotResult=true;
        clearSpeech|=speech;
        severity=Math.max(severity,rank);
    }

    void ended(){phase=Phase.ENDED;mic=false;}

    boolean isAudioActive(){return phase==Phase.CONNECTED && remoteAudio;}
    boolean isMicActive(){return phase==Phase.CONNECTED && mic;}
    boolean hasGap(){return gap;}
    int severity(){return severity;}

    // Stable copy lets callers suppress duplicate live-region announcements.
    String title(){
        if(severity==2)return "Possible scam";
        if(severity==1)return "Verify this request";
        if(phase==Phase.WAITING)return "Local checks not started";
        if(phase==Phase.ENDED)return gotResult && clearSpeech ? "Check ended" : "No clear speech checked";
        if(!remoteAudio)return "Waiting for remote audio";
        if(!gotResult)return "Checking remote speech";
        if(!clearSpeech)return "No clear speech yet";
        return "No alert in speech checked";
    }

    String detail(){
        if(severity==2)return (phase==Phase.ENDED?"":"End the call. ")+
            "Verify using a number you already trust. Do not send money or share codes.";
        if(severity==1)return "Pause and verify independently before sending money or sharing codes.";
        if(phase==Phase.WAITING)return "Speech checks begin only after both people join.";
        if(gap)return "Some remote audio could not be checked. Caller identity and safety are unknown.";
        return "Caller identity and safety are unknown. Voice cloning is not checked.";
    }
}
