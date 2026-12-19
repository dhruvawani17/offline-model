package org.saath.app;

import android.os.*;
import android.telecom.*;
import android.view.*;
import android.widget.*;

public final class CallActivity extends PhonePage {
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        if(Build.VERSION.SDK_INT>=27){setShowWhenLocked(true);setTurnScreenOn(true);}
        else getWindow().addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED|WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON);
        page();
    }
    @Override protected void onStart(){
        super.onStart();
        PhoneService.redraw=this::render;
        render();
    }
    @Override protected void onStop(){PhoneService.redraw=null;super.onStop();}
    private void render(){
        PhoneService phone=PhoneService.current;
        if(phone==null||phone.calls.isEmpty()){finishAndRemoveTask();return;}
        body.removeAllViews();
        label("SAATH    /    CALL",15);
        for(int i=phone.calls.size()-1;i>=0;i--){
            Call c=phone.calls.get(i);
            Call.Details d=c.getDetails();
            int state=c.getState();
            String number=ScreenService.number(d);
            label(switch(state){
                case Call.STATE_RINGING -> "Incoming call";
                case Call.STATE_ACTIVE -> "Connected";
                case Call.STATE_HOLDING -> "On hold";
                case Call.STATE_DISCONNECTED -> "Call ended";
                case Call.STATE_SELECT_PHONE_ACCOUNT -> "Choose SIM";
                default -> "Connecting";
            },18);
            label(number.isEmpty()?"Private number":number,27);
            if(state==Call.STATE_DISCONNECTED)continue;
            label(phone.detail(c),18);
            if(state==Call.STATE_RINGING){
                button("Answer",()->c.answer(VideoProfile.STATE_AUDIO_ONLY));
                button("Decline",()->c.reject(false,null));
                continue;
            }
            if(state==Call.STATE_SELECT_PHONE_ACCOUNT && d.getIntentExtras()!=null){
                java.util.ArrayList<PhoneAccountHandle> accounts=d.getIntentExtras().getParcelableArrayList(Call.AVAILABLE_PHONE_ACCOUNTS);
                if(accounts!=null)for(PhoneAccountHandle handle:accounts){
                    PhoneAccount account=getSystemService(TelecomManager.class).getPhoneAccount(handle);
                    if(account!=null)button(account.getLabel().toString(),()->c.phoneAccountSelected(handle,false));
                }
            }
            button("End call",c::disconnect);
            if(d.can(Call.Details.CAPABILITY_HOLD)){
                if(state==Call.STATE_HOLDING)button("Resume",c::unhold);
                if(state==Call.STATE_ACTIVE)button("Hold",c::hold);
            }
            if(state==Call.STATE_ACTIVE)button("Keypad",()->tones(c));
        }
        CallAudioState audio=phone.getCallAudioState();
        if(audio!=null){
            button(audio.isMuted()?"Unmute":"Mute",()->phone.setMuted(!audio.isMuted()));
            boolean loud=audio.getRoute()==CallAudioState.ROUTE_SPEAKER;
            button(loud?"Turn off speaker":"Speaker",()->phone.setAudioRoute(loud?CallAudioState.ROUTE_WIRED_OR_EARPIECE:CallAudioState.ROUTE_SPEAKER));
            if((audio.getSupportedRouteMask()&CallAudioState.ROUTE_BLUETOOTH)!=0)
                button("Bluetooth",()->phone.setAudioRoute(CallAudioState.ROUTE_BLUETOOTH));
        }
        label(BuildConfig.SYSTEM_PHONE?"Research build · Voice scores cannot confirm identity or cloning.":"Caller ID only. Speech and voice authenticity are unchecked.",15);
    }
    private void tones(Call c){
        GridLayout grid=new GridLayout(this);
        grid.setColumnCount(3);
        for(char digit:"123456789*0#".toCharArray()){
            Button key=new Button(this);
            key.setText(String.valueOf(digit));
            key.setOnClickListener(v->{c.playDtmfTone(digit);key.postDelayed(c::stopDtmfTone,180);});
            grid.addView(key);
        }
        new android.app.AlertDialog.Builder(this).setView(grid).setPositiveButton("Done",null).show();
    }
}
