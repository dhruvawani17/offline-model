package org.saath.talk;

import android.app.Activity;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.net.*;
import java.util.*;
import org.saath.detector.*;

public final class Talk extends Activity {
    private Link active;
    private LinearLayout body;
    private TextView status,warning,coverage;
    private String local;
    private TextView text(String s,int size){
        TextView t=new TextView(this);
        t.setText(s);t.setTextSize(size);t.setTextColor(0xff103d35);t.setPadding(0,18,0,18);
        body.addView(t);return t;
    }
    private Button button(String title,Runnable action){
        Button b=new Button(this);b.setText(title);b.setAllCaps(false);
        b.setTextColor(0xffffffff);b.setBackgroundTintList(android.content.res.ColorStateList.valueOf(0xff105849));
        b.setOnClickListener(v->action.run());body.addView(b);return b;
    }
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        ScrollView scroll=new ScrollView(this);
        body=new LinearLayout(this);body.setOrientation(LinearLayout.VERTICAL);
        int p=(int)(24*getResources().getDisplayMetrics().density);
        body.setPadding(p,2*p,p,2*p);scroll.addView(body);setContentView(scroll);
        home("");
    }
    private void home(String message){
        body.removeAllViews();
        text("Saath Talk",30);
        if(!message.isEmpty())text(message,17);
        text("Private Wi-Fi calls",21);
        text("Both phones need Saath Talk open on the same trusted network. Remote speech is checked on each phone. No call recording. Leaving this screen ends the call.",16);
        if(checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)!=android.content.pm.PackageManager.PERMISSION_GRANTED){
            button("Allow microphone",()->requestPermissions(new String[]{android.Manifest.permission.RECORD_AUDIO},1));
            return;
        }
        TextView address=text("Looking for a local address…",17);
        Button host=button("Receive a call",()->begin(null));
        host.setEnabled(false);
        new Thread(()->{
            try{
                for(NetworkInterface net:Collections.list(NetworkInterface.getNetworkInterfaces())){
                    if(!net.isUp()||!net.getName().startsWith("wlan"))continue;
                    for(InetAddress a:Collections.list(net.getInetAddresses())){
                        if(a instanceof Inet4Address && a.isSiteLocalAddress()){
                            runOnUiThread(()->{local=a.getHostAddress();address.setText("Your address   "+local);host.setEnabled(true);});
                            return;
                        }
                    }
                }
            }catch(Exception ignored){}
            runOnUiThread(()->address.setText("Connect to Wi-Fi with a private IPv4 address."));
        }).start();
        EditText ip=new EditText(this);ip.setHint("Other phone’s Wi-Fi address");
        ip.setInputType(android.text.InputType.TYPE_CLASS_PHONE);body.addView(ip);
        button("Call this address",()->begin(ip.getText().toString().trim()));
        text("Experimental scam alerts may miss requests or flag ordinary speech. Voice cloning is unchecked.",15);
    }
    @Override public void onRequestPermissionsResult(int request,String[] p,int[] r){
        super.onRequestPermissionsResult(request,p,r);home("");
    }
    private void update(Link link,Runnable task){
        runOnUiThread(()->{if(active==link)task.run();});
    }
    private void begin(String ip){
        Link link=new Link();active=link;
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        body.removeAllViews();
        text("Saath Talk",27);
        status=text(ip==null?"Waiting at "+local:"Connecting…",19);
        warning=text("",20);
        coverage=text("Microphone off",16);
        Button confirm=button("Codes match · Join call",()->{});
        confirm.setVisibility(View.GONE);
        button("End call",()->end("Call ended"));
        String here=local;
        new Thread(()->{
            String failure="Could not connect. Check both addresses and Wi-Fi.";
            try(Link ignored=link){
                if(ip==null)link.listen(Link.address(here),Link.PORT);
                String code=link.connect(ip==null?null:Link.address(ip),Link.PORT,"saath-talk");
                update(link,()->{
                    status.setText("Compare all six groups with the other person in person or over a trusted channel. End if different.");
                    warning.setText(code);
                    confirm.setVisibility(View.VISIBLE);
                    confirm.setOnClickListener(v->{confirm.setVisibility(View.GONE);status.setText("Preparing local checks…");link.approve();});
                });
                failure="Call cancelled or confirmation timed out.";
                link.awaitBoth();
                failure="Local speech detector unavailable.";
                try(Detector detector=Detector.forScamDetection(getAssets(),null,false)){
                    int[] highest={0};
                    Runnable gap=()->update(link,()->coverage.setText("Microphone on · Some speech could not be checked."));
                    try(CallSession session=new CallSession(detector,r->{
                        int rank=r.finding.level==Pressure.Level.WARNING?2:r.finding.level==Pressure.Level.REVIEW?1:0;
                        if(rank<highest[0])return;
                        highest[0]=rank;
                        update(link,()->{
                            warning.setTextColor(rank==2?0xffa13318:0xff103d35);
                            warning.setText(rank==2?"Possible scam. End the call and verify independently. Do not send money or codes.":
                                rank==1?"Pause and verify this request.":r.transcript.trim().isEmpty()?"No clear speech detected.":"Listening · Caller identity unknown");
                        });
                    },gap)){
                        failure="Call ended or audio interrupted.";
                        update(link,()->{
                            status.setText("Connected · encrypted");
                            warning.setText("Checking first 8 seconds…");
                            coverage.setText("Microphone on · Voice cloning unchecked");
                        });
                        try{Media.talk(this,link,session,gap);}finally{session.finishInput();}
                    }
                }
            }catch(Exception|LinkageError e){
                String message=failure;
                update(link,()->end(message));
            }
        }).start();
    }
    private void end(String message){
        Link link=active;active=null;
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if(link!=null)new Thread(link::close).start();
        home(message);
    }
    @Override protected void onPause(){
        if(active!=null)end("Call ended when Saath left the foreground.");
        super.onPause();
    }
}
