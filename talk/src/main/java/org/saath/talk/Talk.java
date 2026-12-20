package org.saath.talk;

import android.Manifest;
import android.app.Activity;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Insets;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.*;
import android.text.InputType;
import android.text.TextUtils;
import android.view.*;
import android.widget.*;
import java.net.*;
import java.util.*;
import org.saath.detector.*;

public final class Talk extends Activity {
    private static final int INK=0xff103d35, DIM=0xff405e57, GREEN=0xff105849, BG=0xfff7f8f4,
        RED=0xff902d19, GOLD=0xff744409, WHITE=0xffffffff;
    private Link active,workerBusy;
    private LinearLayout body,footer;
    private ScrollView scroll;
    private TextView status,codeLabel,consent,warning,coverage;
    private Button confirm,endButton;
    private TalkPresentation presentation;
    private String local;
    private int screen;
    private boolean destroyed;

    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private GradientDrawable box(int fill) {
        GradientDrawable bg=new GradientDrawable();
        bg.setColor(fill);bg.setCornerRadius(dp(14));return bg;
    }
    private <T extends View> T add(T view,int gap){
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);
        lp.topMargin=dp(gap);body.addView(view,lp);return view;
    }
    private TextView text(String label,int size,int color,int gap,boolean bold){
        TextView t=new TextView(this);
        t.setText(label);t.setTextSize(size);t.setTextColor(color);t.setSaveEnabled(false);
        t.setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG);
        t.setLineSpacing(dp(2),1);
        t.setTypeface(Typeface.create(bold?"sans-serif-medium":"sans-serif",Typeface.NORMAL));
        return add(t,gap);
    }
    private TextView heading(String label,int size,int gap){
        TextView t=text(label,size,INK,gap,true);
        if(Build.VERSION.SDK_INT>=28)t.setAccessibilityHeading(true);
        return t;
    }
    private void note(String label){text(label,16,DIM,9,false);}
    private TextView card(String label,int size,int color,int fill,int gap){
        TextView t=text(label,size,color,gap,true);
        t.setPadding(dp(15),dp(12),dp(15),dp(12));t.setBackground(box(fill));return t;
    }
    private Button button(String label,boolean primary,Runnable action){
        return add(makeButton(label,primary,action),10);
    }
    private Button makeButton(String label,boolean primary,Runnable action){
        Button b=new Button(this);
        styleButton(b,primary?GREEN:WHITE,primary?WHITE:GREEN);
        b.setText(label);b.setAllCaps(false);b.setTextSize(17);b.setMinHeight(dp(56));
        b.setSingleLine(false);b.setEllipsize(null);
        b.setPadding(dp(14),dp(12),dp(14),dp(12));b.setStateListAnimator(null);
        b.setOnClickListener(v->action.run());return b;
    }
    private void styleButton(Button b,int fill,int color){
        GradientDrawable bg=box(fill);
        if(fill==WHITE)bg.setStroke(dp(1),0xff9eb7ad);
        b.setBackground(new RippleDrawable(ColorStateList.valueOf(0x30000000),bg,null));
        b.setTextColor(new ColorStateList(new int[][]{
            new int[]{-android.R.attr.state_enabled},new int[]{}},
            new int[]{fill==WHITE?DIM:0xffd6e4de,color}));
    }
    private void startPage(String title){
        screen++;
        body.removeAllViews();footer.removeAllViews();footer.setVisibility(View.GONE);scroll.scrollTo(0,0);
        text("Saath Talk  /  Experimental",15,GREEN,0,true);
        heading(title,31,15);
    }
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        LinearLayout frame=new LinearLayout(this);
        frame.setOrientation(LinearLayout.VERTICAL);frame.setBackgroundColor(BG);
        if(Build.VERSION.SDK_INT>=30)
            frame.setImportantForContentCapture(View.IMPORTANT_FOR_CONTENT_CAPTURE_NO_EXCLUDE_DESCENDANTS);
        scroll=new ScrollView(this);scroll.setFillViewport(true);
        frame.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        footer=new LinearLayout(this);footer.setOrientation(LinearLayout.VERTICAL);
        footer.setBackgroundColor(BG);footer.setPadding(dp(20),dp(6),dp(20),dp(12));
        frame.addView(footer,new LinearLayout.LayoutParams(-1,-2));
        body=new LinearLayout(this);body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(20),dp(21),dp(20),dp(30));scroll.addView(body);
        frame.setOnApplyWindowInsetsListener((v,i)->{
            if(Build.VERSION.SDK_INT>=35){
                Insets bars=i.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
                Insets keyboard=i.getInsets(WindowInsets.Type.ime());
                v.setPadding(bars.left,bars.top,bars.right,Math.max(bars.bottom,keyboard.bottom));
            }
            return i;
        });
        setContentView(frame);home("");
    }
    private void home(String message){
        local=null;presentation=null;
        startPage("Wi-Fi calling");
        if(!message.isEmpty())card(message,16,GOLD,0xfffff0db,12);
        note("Call another Saath Talk phone on the same trusted Wi-Fi. Keep Talk open during the call. This does not monitor SIM calls.");
        card("Scam checks run on your phone. Call audio is sent to the other phone over Wi-Fi.",16,GREEN,0xffdff2e7,14);
        if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED){
            heading("Microphone access",19,20);
            note("Saath Talk needs your microphone for the call. It stays off until both phones confirm the codes.");
            button("Allow microphone",true,()->requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},1));
            return;
        }
        heading("Receive a call",19,20);
        note("Tell the other person your Wi-Fi address, then tap Receive.");
        TextView address=card("Looking for your Wi-Fi address…",17,INK,0xffe7efea,10);
        address.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        Button host=button("Receive",true,()->{if(local!=null)begin(null);});
        host.setEnabled(false);
        int current=screen;
        new Thread(()->{
            try{
                for(NetworkInterface net:Collections.list(NetworkInterface.getNetworkInterfaces())){
                    if(!net.isUp()||!net.getName().startsWith("wlan"))continue;
                    for(InetAddress a:Collections.list(net.getInetAddresses())){
                        if(a instanceof Inet4Address && a.isSiteLocalAddress()){
                            runOnUiThread(()->{
                                if(screen!=current || destroyed)return;
                                local=a.getHostAddress();
                                address.setText("Your Wi-Fi address: "+local);
                                host.setEnabled(true);
                            });
                            return;
                        }
                    }
                }
            }catch(Exception ignored){}
            runOnUiThread(()->{
                if(screen==current&&!destroyed)address.setText("Connect to a trusted Wi-Fi network with a private IPv4 address.");
            });
        }).start();

        heading("Make a call",19,20);
        EditText peer=new EditText(this);
        peer.setHint("Other phone’s Wi-Fi address");
        peer.setSingleLine(true);peer.setTextColor(INK);peer.setTextSize(18);
        peer.setTextDirection(View.TEXT_DIRECTION_LTR);
        peer.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_URI|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        peer.setSaveEnabled(false);peer.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        peer.setImeOptions(android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        add(peer,6);
        Runnable make=()->{
            String value=peer.getText().toString().trim();
            if(value.isEmpty()){
                peer.requestFocus();
                peer.setError("Enter the other phone’s Wi-Fi address.");
                return;
            }
            android.view.inputmethod.InputMethodManager keyboard=getSystemService(android.view.inputmethod.InputMethodManager.class);
            if(keyboard!=null)keyboard.hideSoftInputFromWindow(peer.getWindowToken(),0);
            begin(value);
        };
        button("Call this address",false,make);
        heading("Know the limits",19,20);
        note("Scam checks can miss risky requests or flag ordinary speech. They cannot verify the caller’s identity or detect voice cloning.");
    }
    @Override public void onRequestPermissionsResult(int request,String[] p,int[] r){
        super.onRequestPermissionsResult(request,p,r);
        if(request==1&&!destroyed)
            home(r.length!=0&&r[0]==PackageManager.PERMISSION_GRANTED?"":"Microphone access is required to make or receive a call.");
    }
    private void update(Link link,Runnable task){
        runOnUiThread(()->{if(active==link&&!destroyed)task.run();});
    }
    private void refreshCall(){
        TalkPresentation state=presentation;
        if(state==null)return;
        String title=state.title(),detail=state.detail();
        String message=detail.isEmpty()?title:title+"\n"+detail;
        if(!TextUtils.equals(warning.getText(),message)){
            int rank=state.severity();
            warning.setTextColor(rank==2?RED:rank==1?GOLD:INK);
            warning.setBackground(box(rank==2?0xffffe9e4:rank==1?0xfffff0db:0xffe7efea));
            warning.setText(message);
        }
        String mic=active==null&&workerBusy!=null?"Finishing audio cleanup…":
                state.isMicActive()?"Microphone on.":"Microphone off.";
        String limitations=state.hasGap()?" Some remote audio could not be checked.":"";
        if(!TextUtils.equals(coverage.getText(),mic+limitations))coverage.setText(mic+limitations);
    }
    private void begin(String ip){
        if(workerBusy!=null || active!=null || destroyed)return;
        Link link=new Link();active=link;workerBusy=link;
        TalkPresentation state=new TalkPresentation();
        presentation=state;state.waiting();
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        startPage(ip==null?"Receive a call":"Make a call");
        status=text(ip==null?"Waiting for the other phone…":"Connecting to the other phone…",18,INK,16,true);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        codeLabel=card("",24,INK,0xffe7efea,12);
        codeLabel.setTypeface(Typeface.MONOSPACE);codeLabel.setTextDirection(View.TEXT_DIRECTION_LTR);
        codeLabel.setVisibility(View.GONE);
        consent=text("",16,DIM,10,false);
        consent.setVisibility(View.GONE);
        confirm=button("Codes match · Join and allow checks",true,()->{});
        confirm.setVisibility(View.GONE);
        warning=card("",20,INK,0xffe7efea,14);
        warning.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        warning.setVisibility(View.GONE);
        endButton=makeButton("Cancel call",false,()->end("Call cancelled."));
        footer.addView(endButton,new LinearLayout.LayoutParams(-1,-2));
        footer.setVisibility(View.VISIBLE);
        coverage=text("Microphone off.",16,DIM,12,false);
        String here=local;
        new Thread(()->{
            String failure="Could not connect. Check both addresses and Wi-Fi.";
            try(Link ignored=link){
                if(ip==null)link.listen(Link.address(here),Link.PORT);
                String code=link.connect(ip==null?null:Link.address(ip),Link.PORT,"saath-talk");
                update(link,()->{
                    status.setText("Do all six code groups match?");
                    codeLabel.setText(code);
                    codeLabel.setVisibility(View.VISIBLE);
                    consent.setText("Compare codes in person or over a trusted channel. Cancel if any group differs. A match confirms the connection, not who is calling.\n\nJoin only if you agree to share microphone audio with the other phone and allow on-device scam checks.");
                    consent.setVisibility(View.VISIBLE);
                    confirm.setVisibility(View.VISIBLE);
                    confirm.setOnClickListener(v->{
                        confirm.setVisibility(View.GONE);
                        codeLabel.setVisibility(View.GONE);
                        codeLabel.setText("");
                        consent.setVisibility(View.GONE);
                        status.setText("Waiting for both phones to confirm…");
                        link.approve();
                    });
                });
                failure="Call cancelled or confirmation timed out.";
                link.awaitBoth();
                update(link,()->{
                    state.connected();
                    status.setText("Connection confirmed · Local Wi-Fi call");
                    endButton.setText("End call");
                    endButton.setOnClickListener(v->end("Call ended."));
                    styleButton(endButton,RED,WHITE);
                    warning.setVisibility(View.VISIBLE);
                    refreshCall();
                });
                failure="Local speech detector unavailable.";
                try(Detector detector=Detector.forScamDetection(getAssets(),null,false)){
                    Runnable gap=()->update(link,()->{state.coverageGap();refreshCall();});
                    Runnable unavailable=()->update(link,()->{
                        state.coverageGap();
                        state.record(Verdict.inputUnavailable(Verdict.SourceType.REMOTE_AUDIO,
                            Verdict.REASON_ANALYSIS_UNAVAILABLE,System.currentTimeMillis(),
                            Verdict.Coverage.unknown()));
                        refreshCall();
                    });
                    try(CallSession session=new CallSession(detector,r->{
                        org.saath.detector.Verdict verdict=org.saath.detector.Verdict.fromResult(r,
                            org.saath.detector.Verdict.SourceType.REMOTE_AUDIO,null,null,
                            System.currentTimeMillis(),null,null,
                            org.saath.detector.Verdict.Coverage.unknown());
                        update(link,()->{state.record(verdict);refreshCall();});
                    },unavailable)){
                        failure="Call ended or audio was interrupted.";
                        try{
                            Media.talk(this,link,session,gap,
                                ()->update(link,()->{state.micStarted();refreshCall();}),
                                ()->update(link,()->{state.micStopped();refreshCall();}));
                        }finally{session.finishInput();}
                    }
                }
                update(link,()->end("Call ended."));
            }catch(Exception|LinkageError e){
                String message=failure;
                update(link,()->end(message));
            }finally{
                runOnUiThread(()->{
                    if(workerBusy==link)workerBusy=null;
                    if(!destroyed && active==null && presentation==state){
                        endButton.setText("Back to Saath Talk");
                        endButton.setEnabled(true);
                        refreshCall();
                    }
                });
            }
        }).start();
    }
    private void end(String message){
        Link link=active;active=null;
        if(link==null)return;
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        new Thread(link::close).start();
        if(destroyed)return;
        TalkPresentation state=presentation;
        state.ended();
        status.setText(message);
        warning.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_NONE);
        codeLabel.setVisibility(View.GONE);
        codeLabel.setText("");
        consent.setVisibility(View.GONE);
        confirm.setVisibility(View.GONE);
        warning.setVisibility(View.VISIBLE);
        endButton.setText(workerBusy==link?"Ending call…":"Back to Saath Talk");
        endButton.setEnabled(workerBusy!=link);
        styleButton(endButton,GREEN,WHITE);
        endButton.setOnClickListener(v->home(""));
        refreshCall();
    }
    @Override protected void onPause(){
        if(active!=null)end("Call ended when Saath Talk left the foreground.");
        super.onPause();
    }
    @Override protected void onDestroy(){
        destroyed=true;
        if(active!=null)end("Call ended.");
        super.onDestroy();
    }
}
