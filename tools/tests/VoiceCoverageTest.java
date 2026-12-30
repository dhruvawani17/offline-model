package org.saath.app;
public final class VoiceCoverageTest {
    public static void main(String[] args){
        for(boolean installed:new boolean[]{false,true}){
            for(int windows:new int[]{1,4,5,19}){
                assert VoiceCoverage.frames(installed,windows,installed?2*windows:0);
                assert !VoiceCoverage.frames(installed,windows,installed?0:2*windows);
                assert !VoiceCoverage.frames(installed,windows,1);
            }
            assert VoiceCoverage.speech(installed,0,Float.NaN)!=installed;
            assert VoiceCoverage.speech(installed,2,0)==installed;
            assert !VoiceCoverage.speech(installed,0,0);
            assert !VoiceCoverage.speech(installed,1,Float.NaN);
            assert !VoiceCoverage.speech(installed,1,Float.POSITIVE_INFINITY);
        }
        assert VoiceCoverage.state(false,0).equals("unavailable");
        assert VoiceCoverage.state(true,0).equals("abstained");
        assert VoiceCoverage.state(true,1).equals("scored");
        System.out.println("Voice coverage checks passed");
    }
}
