package org.saath.app;

/** Acoustic counters are independent of conversation coverage. */
final class VoiceCoverage {
    static boolean frames(boolean installed,int windows,int frames){
        return windows>0 && frames==(installed?2*windows:0);
    }
    static boolean speech(boolean installed,int windows,float margin){
        return installed ? windows>0 && Float.isFinite(margin) : windows==0 && Float.isNaN(margin);
    }
    static String state(boolean installed,int windows){
        return !installed?"unavailable":windows==0?"abstained":"scored";
    }
}
