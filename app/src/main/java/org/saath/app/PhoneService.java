package org.saath.app;

import android.app.*;
import android.content.*;
import android.telecom.*;
import java.util.*;

public final class PhoneService extends InCallService {
    static PhoneService current;
    static Runnable redraw;
    private final SimMonitor monitor=new SimMonitor(this);
    String detail(Call c){
        String info=ScreenService.check(this,c.getDetails());
        return BuildConfig.SYSTEM_PHONE && c.getState()==Call.STATE_ACTIVE?info+"\n"+monitor.status:info;
    }
    final List<Call> calls=new ArrayList<>();
    private final Call.Callback changes=new Call.Callback(){
        @Override public void onStateChanged(Call c,int state){refresh();}
        @Override public void onDetailsChanged(Call c,Call.Details d){refresh();}
    };
    @Override public void onCallAdded(Call c){
        current=this;
        calls.add(c);
        c.registerCallback(changes);
        refresh();
        if(c.getState()!=Call.STATE_RINGING) startActivity(open());
    }
    @Override public void onCallRemoved(Call c){
        c.unregisterCallback(changes);
        calls.remove(c);
        refresh();
    }
    @Override public void onCallAudioStateChanged(CallAudioState state){
        if(redraw!=null)redraw.run();
    }
    @Override public void onDestroy(){
        if(current==this){
            current=null;
            calls.clear();
            refresh();
        }
        super.onDestroy();
    }
    private Intent open(){
        return new Intent(this,CallActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    }
    void refresh(){
        if(BuildConfig.SYSTEM_PHONE)monitor.update(calls);
        if(redraw!=null)redraw.run();
        NotificationManager nm=getSystemService(NotificationManager.class);
        if(calls.isEmpty()){nm.cancel(41);return;}
        Call c=calls.get(calls.size()-1);
        for(Call other:calls)if(other.getState()==Call.STATE_RINGING)c=other;
        boolean ringing=c.getState()==Call.STATE_RINGING;
        String id=ringing?"incoming":"ongoing";
        NotificationChannel channel=new NotificationChannel(id,ringing?"Incoming calls":"Current call",
            ringing?NotificationManager.IMPORTANCE_HIGH:NotificationManager.IMPORTANCE_LOW);
        channel.setSound(null,null);
        nm.createNotificationChannel(channel);
        PendingIntent show=PendingIntent.getActivity(this,0,open(),PendingIntent.FLAG_IMMUTABLE);
        // A notification listener can receive private lock-screen notifications.
        // Keep caller numbers and risk details inside CallActivity, not in the posted payload.
        Notification.Builder n=new Notification.Builder(this,id).setSmallIcon(android.R.drawable.sym_action_call)
            .setCategory(Notification.CATEGORY_CALL).setVisibility(Notification.VISIBILITY_PRIVATE)
            .setContentTitle(ringing?"Incoming call":"Call in progress")
            .setContentText("Open Saath for caller details")
            .setContentIntent(show).setOngoing(true).setOnlyAlertOnce(!ringing);
        if(ringing)n.setFullScreenIntent(show,true);
        nm.notify(41,n.build());
    }
}
