package org.saath.app;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.*;
import android.text.*;
import android.view.*;
import android.widget.*;
import org.saath.detector.*;
import ai.saath.lid.SaathLid;
import java.util.*;
import java.util.concurrent.*;

public final class MainActivity extends Activity {
    private static final int INK=0xff103c34, DIM=0xff45645e, GREEN=0xff105849, BG=0xfff7f8f4,
        RED=0xff902d19, GOLD=0xff744409;
    private final ExecutorService work=Executors.newSingleThreadExecutor();
    private LinearLayout page, liveFooter;
    private ScrollView scroll;
    // Detector sessions are owned only by the serial worker.
    private Detector engine;
    private IntentModel textEngine;
    private String selection;
    private String selectedName(){
        if(selection.isEmpty())return "Automatic · multilingual";
        return selection.equals("hi-en")?"Hinglish":Locale.forLanguageTag(selection).getDisplayLanguage(Locale.ENGLISH);
    }
    private void changePack(String lang){
        selection=lang;
        getPreferences(MODE_PRIVATE).edit().putString("speech",lang).apply();
        work.execute(()->{
            if(engine!=null)try{engine.close();}catch(Exception ignored){}
            engine=null;
        });
        home();
    }
    private void language(){
        startPage("Speech language");
        note("This changes speech recognition, not the app language. Automatic uses the built-in multilingual model. For Indian languages, import a matching signed .saath file for better transcription.");
        languageChoice("Automatic (multilingual)", "");
        for(String l:LanguagePack.installed(this)){
            String name=l.equals("hi-en")?"Hinglish":Locale.forLanguageTag(l).getDisplayLanguage(Locale.ENGLISH);
            languageChoice(name, l);
        }
        action("Import offline pack",false,()->{
            try{startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType("*/*").putExtra(Intent.EXTRA_LOCAL_ONLY,true),3);}
            catch(ActivityNotFoundException e){error("No file picker available.");}
        });
        action("Back",false,this::home);
    }
    private void languageChoice(String name,String tag){
        boolean current=selection.equals(tag);
        action(current?"Selected: "+name:name,current,()->changePack(tag));
    }
    private void install(Uri uri){
        if(!isContentDocument(uri)){error("Select an offline pack from a file provider.");return;}
        startPage("Checking pack…");add(new ProgressBar(this),32);
        work.execute(()->{
            try(java.io.InputStream in=getContentResolver().openInputStream(uri)){
                LanguagePack pack=LanguagePack.install(this,in);
                runOnUiThread(()->{if(!disposed)changePack(pack.language);});
            }catch(Exception e){fail("Could not install this pack. Check the version, free space and installed languages.");}
        });
    }
    private enum SourceMode { FILE, SHARED_VOICE_NOTE, SPEAKERPHONE }
    private volatile boolean stop, disposed;
    private boolean recording;
    private Runnable concealTranscript;
    private boolean fromShare;
    private int dp(int d){return Math.round(d*getResources().getDisplayMetrics().density);}
    private GradientDrawable box(int fill,int radius) {
        GradientDrawable g=new GradientDrawable();
        g.setCornerRadius(dp(radius)); g.setColor(fill);return g;
    }
    private <T extends View> T add(T v,int gap) {
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);
        lp.topMargin=dp(gap); page.addView(v,lp);return v;
    }
    private TextView text(String msg,int size,int color,int gap,boolean bold) {
        TextView v=new TextView(this);
        v.setText(msg);v.setTextSize(size);v.setTextColor(color);
        v.setLineSpacing(dp(3),1); v.setTypeface(Typeface.create(bold?"sans-serif-medium":"sans-serif",Typeface.NORMAL));
        v.setSaveEnabled(false);v.setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG);
        return add(v,gap);
    }
    private void note(String s){text(s,16,DIM,10,false);}
    private Button action(String msg,boolean primary,Runnable fn){
        return add(newAction(msg,primary,fn),13);
    }
    private Button newAction(String msg,boolean primary,Runnable fn){
        Button b=new Button(this);b.setText(msg);b.setAllCaps(false);b.setTextSize(17);
        b.setTextColor(primary?Color.WHITE:GREEN);b.setMinHeight(dp(56));
        b.setSingleLine(false);b.setEllipsize(null);
        b.setPadding(dp(24),dp(12),dp(24),dp(12));b.setElevation(0);b.setStateListAnimator(null);
        GradientDrawable bg=box(primary?GREEN:BG,32);
        if(!primary)bg.setStroke(dp(1),0xff748b82);
        b.setBackground(new android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(primary?0x33ffffff:0x22105849),bg,null));
        b.setOnClickListener(v->fn.run());return b;
    }
    private void clearLiveFooter() {
        liveFooter.removeAllViews();
        liveFooter.setVisibility(View.GONE);
    }
    private void finishLiveFooter(Button button) {
        button.setVisibility(View.GONE);
        if(button.getParent()==liveFooter)clearLiveFooter();
    }
    private void startPage(String title) {
        if(concealTranscript!=null){concealTranscript.run();concealTranscript=null;}
        clearLiveFooter();
        page.removeAllViews();scroll.scrollTo(0,0);
        text(BuildConfig.SAATH_LAB?"Saath Lab 2.1":"Saath",20,INK,0,true);
        TextView heading=text(title,32,INK,28,false);
        heading.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        if(Build.VERSION.SDK_INT>=28)heading.setAccessibilityHeading(true);
        heading.setLetterSpacing(-0.015f);
    }
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        LinearLayout screen=new LinearLayout(this);screen.setOrientation(LinearLayout.VERTICAL);
        screen.setBackgroundColor(BG);
        scroll=new ScrollView(this);scroll.setFillViewport(true);
        page=new LinearLayout(this);page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(22),dp(25),dp(22),dp(36));scroll.addView(page);
        screen.addView(scroll,new LinearLayout.LayoutParams(-1,0,1f));
        liveFooter=new LinearLayout(this);liveFooter.setOrientation(LinearLayout.VERTICAL);
        liveFooter.setPadding(dp(22),dp(8),dp(22),dp(12));liveFooter.setVisibility(View.GONE);
        screen.addView(liveFooter,new LinearLayout.LayoutParams(-1,-2));
        screen.setOnApplyWindowInsetsListener((v,i)->{
            if(Build.VERSION.SDK_INT>=35){
                Insets b=i.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());
                v.setPadding(b.left,b.top,b.right,b.bottom);
            }
            return i;
        });
        selection=getPreferences(MODE_PRIVATE).getString("speech","");
        if(!LanguagePack.installed(this).contains(selection))selection="";
        setContentView(screen);
        Intent share=getIntent();
        boolean freshShare=state==null && share!=null && Intent.ACTION_SEND.equals(share.getAction());
        fromShare=freshShare || (state!=null && state.getBoolean("saath.fromShare",false));
        setIntent(new Intent());
        if(fromShare && !freshShare){
            error("This check wasn’t kept. Share the item again to recheck.");
            return;
        }
        home();
        if(freshShare){
            try{
                switch(SharedInput.kind(share.getType())){
                    case TEXT:
                        CharSequence t=share.getCharSequenceExtra(Intent.EXTRA_TEXT);
                        if(t!=null && t.length()<=8192) checkText(t.toString());
                        else error("Share a message up to 8,192 characters.");
                        break;
                    case AUDIO:
                        Uri uri=share.getParcelableExtra(Intent.EXTRA_STREAM);
                        checkAudioDocument(uri,SourceMode.SHARED_VOICE_NOTE);
                        break;
                    default:
                        error("Share plain text or a voice note.");
                }
            }catch(RuntimeException bad){error("Couldn’t open the shared item.");}
        }
    }
    private android.graphics.drawable.Drawable homeIcon(int kind,int background,int ink){
        Path glyph=new Path();
        if(kind==0){
            glyph.moveTo(20,8);glyph.lineTo(30,12);glyph.lineTo(30,20);
            glyph.quadTo(29,27,20,32);glyph.quadTo(11,27,10,20);glyph.lineTo(10,12);glyph.close();
            glyph.moveTo(15,20);glyph.lineTo(19,24);glyph.lineTo(25,17);
        } else if(kind==1){
            glyph.moveTo(11,12);glyph.lineTo(29,12);glyph.lineTo(29,25);
            glyph.lineTo(18,25);glyph.lineTo(11,29);glyph.close();
            glyph.moveTo(15,17);glyph.lineTo(25,17);glyph.moveTo(15,21);glyph.lineTo(22,21);
        } else if(kind==2){
            for(int i=0;i<5;i++){
                int height=12-4*Math.abs(i-2),x=10+i*5;
                glyph.moveTo(x,20-height/2f);glyph.lineTo(x,20+height/2f);
            }
        } else {
            glyph.addRoundRect(16,10,24,23,4,4,Path.Direction.CW);
            glyph.addArc(12,15,28,29,0,180);
            glyph.moveTo(20,29);glyph.lineTo(20,32);
        }
        android.graphics.drawable.Drawable icon=new android.graphics.drawable.Drawable(){
            private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
            private int alpha=255;
            @Override public void draw(Canvas canvas){
                Rect b=getBounds();
                int save=canvas.save();
                canvas.translate(b.left,b.top);
                canvas.scale(b.width()/40f,b.height()/40f);
                paint.setColor(background);paint.setAlpha(alpha);paint.setStyle(Paint.Style.FILL);
                canvas.drawCircle(20,20,20,paint);
                paint.setColor(ink);paint.setAlpha(alpha);paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(2);paint.setStrokeCap(Paint.Cap.ROUND);paint.setStrokeJoin(Paint.Join.ROUND);
                canvas.drawPath(glyph,paint);
                canvas.restoreToCount(save);
            }
            @Override public void setAlpha(int value){alpha=value;invalidateSelf();}
            @Override public void setColorFilter(ColorFilter filter){paint.setColorFilter(filter);invalidateSelf();}
            @Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
        };
        icon.setBounds(0,0,dp(40),dp(40));
        return icon;
    }

    private void homeAction(String label,String detail,int kind,boolean primary,Runnable run){
        Button button=action(label,primary,run);
        SpannableString copy=new SpannableString(label+"\n"+detail);
        copy.setSpan(new android.text.style.StyleSpan(Typeface.BOLD),0,label.length(),Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        copy.setSpan(new android.text.style.RelativeSizeSpan(0.82f),label.length()+1,copy.length(),Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        copy.setSpan(new android.text.style.ForegroundColorSpan(primary?0xffe1f3eb:DIM),
            label.length()+1,copy.length(),Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        button.setText(copy);
        button.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
        button.setLineSpacing(dp(3),1);
        button.setMinHeight(dp(76));
        button.setPadding(dp(15),dp(13),dp(16),dp(13));
        button.setCompoundDrawablePadding(dp(16));
        button.setCompoundDrawablesRelative(homeIcon(kind,primary?0xffd9f2e6:0xffdcece3,GREEN),null,null,null);
        button.setBackground(new android.graphics.drawable.RippleDrawable(
            android.content.res.ColorStateList.valueOf(primary?0x31ffffff:0x180b4a37),
            box(primary?0xff155b48:0xffeff4f0,24),null));
    }
    private void home(){
        if(concealTranscript!=null){concealTranscript.run();concealTranscript=null;}
        clearLiveFooter();
        page.removeAllViews();scroll.scrollTo(0,0);
        TextView brand=text(BuildConfig.SAATH_LAB?"Saath Lab 2.1":"Saath",21,INK,0,true);
        brand.setCompoundDrawablePadding(dp(10));
        brand.setCompoundDrawablesRelative(homeIcon(0,0xffd9f2e6,GREEN),null,null,null);
        brand.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);

        TextView status=text("OFFLINE  ·  ON THIS PHONE",12,GREEN,22,true);
        status.setLetterSpacing(.10f);
        TextView hero=text("Check while you talk",42,INK,6,false);
        hero.setLetterSpacing(-.035f);
        if(Build.VERSION.SDK_INT>=28)hero.setAccessibilityHeading(true);
        text("Keep Saath open to check what the microphone hears on speakerphone.",17,DIM,6,false);
        homeAction("Start speakerphone check","Manual microphone check · Experimental",3,true,this::speakerphoneConsent);
        text("Android may block the mic during calls. No alert does not confirm the call is legitimate.",14,DIM,8,false);
        if(BuildConfig.SAATH_LAB)note("Experimental build for controlled testing only.");

        resultSection("Check a message",28);
        text("Paste here or share a message from another app. Links stay closed.",15,DIM,6,false);
        messageComposer();
        homeAction("Check a voice note or audio file","Choose a file stored on this phone",2,false,this::pickAudio);
        action("Try a practice check",false,this::practice);
        action("Protection settings",false,this::checkSettings);
        // Don't pop up the keyboard or focus the editor while opening the app.
        page.setFocusableInTouchMode(true);
        page.requestFocus();
    }

    private void pickAudio(){
        try {startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE).setType("audio/*")
            .putExtra(Intent.EXTRA_LOCAL_ONLY,true),1);}
        catch(ActivityNotFoundException e){error("No file picker is available.");}
    }

    private void speakerphoneConsent(){
        new AlertDialog.Builder(this).setTitle("Check a speakerphone call?")
            .setMessage("Get everyone’s consent before starting. Switching apps or locking the phone stops this microphone check. Android may block it even on speakerphone. No alert does not confirm the call is legitimate. Stop Saath when the call ends.")
            .setNegativeButton("Cancel",null).setPositiveButton("Start microphone",(d,w)->{
                if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED) analyze(null,SourceMode.SPEAKERPHONE);
                else requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},2);
            }).show();
    }

    private void practice(){
        startPage("Practice check");
        note("Fictional example only. No message, payment or call is sent.");
        resultCard("“To get your refund, approve this payment request first.”",
                20,INK,0xffe4f1e9,0xffb6d3c9,18);
        resultSection("What would you do?",20);
        action("Approve the request",false,()->practiceResult(false));
        action("Open my payment app myself",false,()->practiceResult(true));
        action("Exit practice",false,this::home);
    }

    private void practiceResult(boolean verifiedIndependently){
        startPage("Practice result");
        resultSection(verifiedIndependently?"That’s the safer choice":"Pause before approving",20);
        resultCard("Approving a payment request can send money. A refund should not require you to approve a debit.",
                18,INK,0xffe4f1e9,0xffb6d3c9,12);
        resultSection("What to do",20);
        note("Open your payment app yourself and check who would receive the money. Don’t approve a request to receive a refund.");
        note("This was a guided example, not an AI accuracy test.");
        action("Back to checks",true,this::home);
    }

    private String callerScreeningStatus(){
        if(Build.VERSION.SDK_INT<29)return "Android’s screening role is not available on this version.";
        try {
            android.app.role.RoleManager roles=getSystemService(android.app.role.RoleManager.class);
            if(roles==null || !roles.isRoleAvailable(android.app.role.RoleManager.ROLE_CALL_SCREENING))
                return "The screening role is unavailable on this device.";
            if(roles.isRoleHeld(android.app.role.RoleManager.ROLE_CALL_SCREENING))
                return "On for eligible calls. Checks caller information, not speech.";
            return "Not enabled. Optional in Phone and caller ID settings.";
        } catch(RuntimeException unavailable){
            return "Unable to confirm whether caller screening is on.";
        }
    }

    private void checkSettings(){
        startPage("Protection settings");
        resultSection("Caller ID screening",18);
        note(callerScreeningStatus());
        resultSection("Call speech",18);
        note(checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED
            ?"Manual speakerphone only in this screen. The microphone stays off until you start a check."
            :"Manual speakerphone only in this screen. Saath asks for the microphone after consent.");
        resultSection("Messages and audio files",18);
        note("Ready offline when you paste, share, or choose a file. No microphone needed.");
        note("These checks can miss scams. They do not verify voice or video authenticity.");
        action("Speech language: "+selectedName(),false,this::language);
        action("Phone and caller ID settings",false,
                ()->startActivity(new Intent(this,PhoneActivity.class)));
        action("Back to checks",true,this::home);
    }

    private void messageComposer(){
        TextView label=text("Message or link",15,INK,12,true);
        EditText input=new EditText(this);
        int inputId=View.generateViewId();
        input.setId(inputId);
        label.setLabelFor(inputId);
        input.setHint("Paste text or a link"); input.setGravity(Gravity.TOP|Gravity.START);
        input.setTextColor(INK);input.setHintTextColor(DIM);input.setTextSize(18);
        GradientDrawable editor=box(0xffeef3ee,24);
        editor.setStroke(dp(1),0xff748b82);
        GradientDrawable activeEditor=box(0xffeef3ee,24);
        activeEditor.setStroke(dp(2),GREEN);
        android.graphics.drawable.StateListDrawable editorStates=new android.graphics.drawable.StateListDrawable();
        editorStates.addState(new int[]{android.R.attr.state_focused},activeEditor);
        editorStates.addState(new int[]{},editor);
        input.setBackground(editorStates);
        input.setPadding(dp(16),dp(16),dp(16),dp(16));
        input.setSaveEnabled(false);input.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        if(Build.VERSION.SDK_INT>=Build.VERSION_CODES.R)input.setImportantForContentCapture(View.IMPORTANT_FOR_CONTENT_CAPTURE_NO);
        input.setImeOptions(android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        input.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        input.setMinLines(2); input.setMaxLines(5);
        add(input,8);
        text("Up to 8,192 characters. Leave out private codes and account details.",14,DIM,8,false);
        action("Check message",true,()->{
            CharSequence value=input.getText();
            String problem=MessageInput.validationError(value);
            if(problem!=null){
                input.requestFocus();
                input.setError(problem);
                return;
            }
            android.view.inputmethod.InputMethodManager keyboard=getSystemService(android.view.inputmethod.InputMethodManager.class);
            if(keyboard!=null)keyboard.hideSoftInputFromWindow(input.getWindowToken(),0);
            runMessageCheck(value.toString());
        });
    }
    private void checkText(String s){
        String problem=MessageInput.validationError(s);
        if(problem!=null){error(problem);return;}
        runMessageCheck(s);
    }
    private void runMessageCheck(String s){
        startPage("Checking message…");add(new ProgressBar(this),32);
        work.execute(()->{
            if(disposed)return;
            try{
                IntentModel.Score score;
                if(engine!=null)score=engine.analyzeText(s);
                else{
                    if(textEngine==null)textEngine=new IntentModel(getAssets(),BuildConfig.SAATH_LAB);
                    score=textEngine.inspect(s);
                }
                Verdict verdict=Verdict.fromText(score,Verdict.SourceType.TEXT,System.currentTimeMillis());
                runOnUiThread(()->{if(!disposed)show(verdict,null,verdict.coverage,null,null,null);});
            }catch(Exception | LinkageError e){
                closeTextEngine();
                fail("The local classifier is unavailable.");
            }
        });
    }
    private void closeTextEngine(){
        IntentModel model=textEngine;
        textEngine=null;
        if(model!=null)try{model.close();}catch(Exception | LinkageError ignored){}
    }
    private void readyAudio() throws Exception{
        if(engine!=null)return;
        LanguagePack pack=selection.isEmpty()?null:LanguagePack.open(this,selection);
        closeTextEngine();
        engine=Detector.forScamDetection(getAssets(),pack,BuildConfig.SAATH_LAB);
    }
    @Override protected void onActivityResult(int code,int result,Intent data) {
        super.onActivityResult(code,result,data);
        if(result!=RESULT_OK)return;
        if(code==3)install(data==null?null:data.getData());
        if(code==1)checkAudioDocument(data==null?null:data.getData(),SourceMode.FILE);
    }
    private static boolean isContentDocument(Uri uri){
        return uri!=null && SharedInput.isContentDocument(uri.getScheme(),uri.getAuthority());
    }
    private void checkAudioDocument(Uri uri,SourceMode mode){
        if(!isContentDocument(uri)){error("Choose or share an audio file from a file provider.");return;}
        analyze(uri,mode);
    }
    @Override public void onRequestPermissionsResult(int code,String[] p,int[] r){
        super.onRequestPermissionsResult(code,p,r);
        if(code!=2)return;
        if(r.length>0 && r[0]==PackageManager.PERMISSION_GRANTED) analyze(null,SourceMode.SPEAKERPHONE);
        else error("Check not started. Microphone access is off. You can still check messages and audio files.");
    }
    private void progress(){
        startPage("Checking audio…");
        add(new ProgressBar(this),32);
        note("Running speech and intent checks locally. Longer clips can take a few moments.");
    }
    private void analyze(Uri uri, SourceMode mode) {
        stop=false; recording=uri==null;
        if(recording){
            startPage("Speakerphone check");
            TextView indicator=text("PREPARING MICROPHONE",15,Color.WHITE,12,true);
            indicator.setPadding(dp(14),dp(10),dp(14),dp(10));
            indicator.setBackground(box(GOLD,24));
            LinearLayout.LayoutParams indicatorParams=(LinearLayout.LayoutParams)indicator.getLayoutParams();
            indicatorParams.width=ViewGroup.LayoutParams.WRAP_CONTENT;
            indicator.setLayoutParams(indicatorParams);
            indicator.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
            SpeakerphoneStatus state=new SpeakerphoneStatus();
            resultSection("Live assessment",22);
            TextView status=text(state.message(),22,INK,8,true);
            status.setPadding(dp(20),dp(18),dp(20),dp(18));
            status.setBackground(box(0xffe8f0eb,24));
            status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
            // Keep the only microphone stop action reachable as warnings grow or scroll.
            Button end=newAction("Cancel check",true,()->{
                stop=true;
                indicator.setText("STOPPING CHECK");
            });
            liveFooter.addView(end,new LinearLayout.LayoutParams(-1,-2));
            liveFooter.setVisibility(View.VISIBLE);
            TextView coverage=text(state.coverage(),16,DIM,12,false);
            note("Stopping Saath does not end your phone call.");
            Chronometer time=new Chronometer(this);
            time.setTextSize(24);time.setTextColor(DIM);add(time,13);
            Runnable refresh=()->{
                int level=state.level();
                String message=state.message();
                if(!TextUtils.equals(status.getText(),message)){
                    status.setTextColor(level==2?RED:level==1?GOLD:INK);
                    status.setBackground(box(level==2?0xffffe9e4:level==1?0xfffff0db:0xffe8f0eb,24));
                    if(level==2){
                        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_ASSERTIVE);
                        if(!stop && end.getVisibility()==View.VISIBLE)
                            status.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
                    }
                    status.setText(message);
                }
                if(!TextUtils.equals(coverage.getText(),state.coverage()))coverage.setText(state.coverage());
            };
            final CaptureMonitor monitor=new CaptureMonitor(Verdict.SourceType.SPEAKERPHONE_MICROPHONE,
                ()->System.nanoTime()/1_000_000L,
                (m,event)->runOnUiThread(()->{
                    if(!disposed){state.capture(m,event);refresh.run();}
                }));
            final Verdict.Coverage[] finalCoverage={Verdict.Coverage.unknown()};
            final CallSession[] sessionRef={null};
            work.execute(()->{
                try {
                    if(stop || disposed)return;
                    readyAudio();
                    Runnable onGap=()->runOnUiThread(()->{
                        if(!disposed){state.markGap();refresh.run();}
                    });
                    Runnable onUnavailable=()->{
                        CallSession active=sessionRef[0];
                        Verdict.Coverage at=active==null?finalCoverage[0]:active.coverage(stop);
                        finalCoverage[0]=at;
                        runOnUiThread(()->{
                            if(!disposed){
                                state.markGap();
                                state.coverage(at);
                                state.record(Verdict.inputUnavailable(Verdict.SourceType.SPEAKERPHONE_MICROPHONE,
                                    Verdict.REASON_ANALYSIS_UNAVAILABLE,System.currentTimeMillis(),at));
                                refresh.run();
                            }
                        });
                    };
                    try(CallSession session=new CallSession(engine,r->{
                        CallSession active=sessionRef[0];
                        Verdict.Coverage at=active==null?finalCoverage[0]:active.coverage(stop);
                        finalCoverage[0]=at;
                        Verdict verdict=Verdict.fromResult(r,Verdict.SourceType.SPEAKERPHONE_MICROPHONE,
                            null,null,System.currentTimeMillis(),null,null,at);
                        runOnUiThread(()->{
                            if(!disposed){state.coverage(at);state.record(verdict);refresh.run();}
                        });
                    },onUnavailable)){
                        sessionRef[0]=session;
                        try {
                            if(!stop){
                                AudioInput.microphone(this,()->stop || disposed,session,onGap,
                                    ()->runOnUiThread(()->{
                                        if(disposed || stop)return;
                                        indicator.setText("MICROPHONE CHECK ON");
                                        indicator.setBackground(box(GREEN,24));
                                        end.setText("Stop Saath check");
                                        time.setBase(SystemClock.elapsedRealtime());
                                        time.start();
                                        state.start();
                                        state.capture(monitor,monitor.state());
                                        refresh.run();
                                    }),monitor);
                            }
                        } finally {
                            runOnUiThread(()->{
                                if(disposed)return;
                                time.stop();
                                finishLiveFooter(end);
                                indicator.setBackground(box(DIM,24));
                                indicator.setText("MICROPHONE OFF · FINISHING CHECK");
                            });
                            try { session.finishInput(); }
                            finally { finalCoverage[0]=session.coverage(stop); }
                        }
                    }
                }catch(Exception | LinkageError e){
                    runOnUiThread(()->{if(!disposed)state.fail();});
                }finally {runOnUiThread(()->{
                    recording=false;time.stop();
                    state.coverage(finalCoverage[0]);
                    state.finish(finalCoverage[0],stop);
                    if(disposed)return;
                    indicator.setBackground(box(DIM,24));
                    indicator.setText("MICROPHONE OFF");
                    finishLiveFooter(end);
                    refresh.run();
                    action("Back to home",true,this::home);
                });}
            });
            return;
        }
        progress();
        work.execute(()->{
            AudioInput.Clip clip=null;
            try {
                clip=AudioInput.read(getContentResolver(),uri,()->disposed);
                if(disposed) return;
                readyAudio();
                ClipAnalysis.Outcome outcome=ClipAnalysis.run(engine,clip.samples,sourceType(mode),
                    ()->disposed || stop,clip.totalSeconds,clip.truncated);
                Verdict verdict=outcome.verdict;
                Detector.Result r=outcome.strongest;
                Verdict.Coverage coverage=outcome.coverage;
                AudioInput.Quality q=clip.quality;
                CompletableFuture<String> hint=new CompletableFuture<>();
                runOnUiThread(()->{if(!disposed)show(verdict,r,coverage,mode,q,hint);});
                // Publish the safety result first. No audio enters the UI callback.
                hint.complete(languageHint(clip.samples,r));
            }catch(Exception | LinkageError e){fail("Couldn’t check this audio. Try a local WAV, MP3, M4A, OGG or AAC file with clear speech.");}
            finally {if(clip!=null)Arrays.fill(clip.samples,0);}
        });
    }
    private String languageHint(float[] samples, Detector.Result result) {
        if(disposed || stop || result==null || result.transcript.trim().isEmpty()
                || !SaathLid.usable(samples)) return null;
        try(SaathLid lid=LanguageAssets.open(getAssets())){
            if(disposed || stop)return null;
            List<SaathLid.Candidate> ranked=lid.rank(samples);
            if(ranked.isEmpty())return null;
            String name=Locale.forLanguageTag(ranked.get(0).code).getDisplayLanguage(Locale.ENGLISH);
            return name.isEmpty()?null:name;
        }catch(Exception | LinkageError unavailable){
            // Preserve the transcript, manual language selection and verdict.
            return null;
        }
    }
    private static Verdict.SourceType sourceType(SourceMode mode){
        if(mode==null)return Verdict.SourceType.TEXT;
        switch(mode){
            case SPEAKERPHONE:return Verdict.SourceType.SPEAKERPHONE_MICROPHONE;
            case SHARED_VOICE_NOTE:return Verdict.SourceType.SHARED_VOICE_NOTE;
            case FILE:
            default:return Verdict.SourceType.FILE;
        }
    }
    private void fail(String msg){runOnUiThread(()->{recording=false;if(!disposed)error(msg);});}
    private void error(String msg){
        startPage("Unable to check");note(msg);
        if(fromShare)action("Done",true,this::finish);
        else action("Back",true,this::home);
    }
    private void resultSection(String title,int gap){
        TextView heading=text(title,19,INK,gap,true);
        if(Build.VERSION.SDK_INT>=28)heading.setAccessibilityHeading(true);
    }

    private void resultCard(String copy,int size,int color,int surface,int border,int gap){
        TextView card=text(copy,size,color,gap,false);
        card.setPadding(dp(16),dp(14),dp(16),dp(14));
        GradientDrawable background=box(surface,16);
        background.setStroke(dp(1),border);
        card.setBackground(background);
    }

    private TextView resultSummaryText(String copy,int size,int color,boolean heading){
        TextView line=new TextView(this);
        line.setText(copy);line.setTextSize(size);line.setTextColor(color);
        line.setLineSpacing(dp(3),1f);line.setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG);
        line.setSaveEnabled(false);
        if(heading){
            line.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
            if(Build.VERSION.SDK_INT>=28)line.setAccessibilityHeading(true);
        }
        return line;
    }

    private void show(Verdict verdict,Detector.Result r,Verdict.Coverage coverage,SourceMode mode,AudioInput.Quality audioQuality,
                      CompletableFuture<String> hint){
        boolean warning=verdict.isWarning();
        boolean caution=verdict.isCaution();
        boolean cut=coverage!=null ? coverage.truncated : verdict.coverage.truncated;

        startPage("Check result");
        LinearLayout summary=new LinearLayout(this);
        summary.setOrientation(LinearLayout.VERTICAL);
        summary.setPadding(dp(20),dp(18),dp(20),dp(18));
        summary.setBackground(box(warning?0xffffede7:caution?0xfffff3dd:0xffeef5f1,24));
        add(summary,16);
        int accent=warning?RED:caution?GOLD:INK;
        summary.addView(resultSummaryText(Verdict.Copy.title(verdict),25,accent,true));
        TextView detailCopy=resultSummaryText(Verdict.Copy.detail(verdict),18,INK,false);
        detailCopy.setPadding(0,dp(12),0,0);summary.addView(detailCopy);
        String actionCopy=Verdict.Copy.action(verdict);
        if(!actionCopy.isEmpty()){
            TextView next=resultSummaryText(actionCopy,18,INK,true);
            next.setPadding(0,dp(12),0,0);summary.addView(next);
        }
        String coverageCopy=Verdict.Copy.coverageLine(verdict);
        if(!coverageCopy.isEmpty())resultCard(coverageCopy,16,GOLD,0xfffff3dd,0xffdcc088,12);
        String position=Verdict.Copy.evidencePosition(verdict);
        if(!position.isEmpty())note(position);

        resultSection("What was checked",22);
        note(Verdict.Copy.sourceLabel(verdict.sourceType));
        if(hint!=null && r!=null && !r.transcript.trim().isEmpty()){
            TextView suggestion=text("Checking spoken language on this device…",16,DIM,8,false);
            hint.thenAcceptAsync(name->{
                if(disposed)return;
                suggestion.setText(name==null?"Spoken language unclear. You can select a speech language manually."
                    :"Possible spoken language: "+name+". Based on up to the last 8 seconds of checked audio. Mixed speech can be misidentified.");
            },this::runOnUiThread);
        }
        if(mode==SourceMode.SPEAKERPHONE)
            note("Room echo and background noise can cause missed cues.");
        if(cut && coverage!=null && coverage.checkedSeconds!=null
                && coverage.checkedSeconds>=AudioResultGuidance.CLIP_LIMIT_SECONDS)
            resultCard(AudioResultGuidance.CLIP_LIMIT,16,GOLD,0xfffff3dd,0xffdcc088,10);
        if(r!=null){
            String recovery=AudioResultGuidance.recovery(r.quality);
            if(!recovery.isEmpty())note(recovery);
            if(audioQuality!=null && (audioQuality.clipped() || audioQuality.quiet()))
                note(AudioResultGuidance.recordingQuality(audioQuality.clipped()));
        }

        if(verdict.isRisk() && !verdict.evidenceCodes.isEmpty()) {
            resultSection("Signs Saath noticed",22);
            for(String code:verdict.evidenceCodes){
                String label=Verdict.Copy.evidenceLabel(code);
                if(!label.isEmpty())text("•  "+label,17,INK,6,false);
            }
        }
        if(r!=null){
            if(r.translationReview)note("A second check using an offline translation suggested a possible request. Translation errors can cause false alarms.");
            note("This check cannot tell whether a voice was cloned or who is speaking.");
            if(!r.transcript.isEmpty()){
                String language=r.language.isEmpty()?"Unknown":r.language.equals("hi-en")?"Hinglish":Locale.forLanguageTag(r.language).getDisplayLanguage(Locale.ENGLISH);
                resultSection("Transcript · "+language,22);
                note("Speech recognition can invent details or miss instructions. Never use it for account details, amounts or phone numbers.");
                addTranscriptControl(r.transcript);
            }
        }
        if(fromShare)action("Done",true,this::finish);
        else action("Clear and start again",true,this::home);
    }
    private void addTranscriptControl(String transcript){
        final class TranscriptControl {
            final Button toggle=action("Show transcript",false,this::toggle);
            final TextView preview=text("",17,INK,10,false);

            void toggle(){
                if(preview.getVisibility()==View.VISIBLE){hide();return;}
                preview.setText(transcript);
                preview.setVisibility(View.VISIBLE);
                toggle.setText("Hide transcript");
            }
            void hide(){
                preview.setText("");
                preview.setVisibility(View.GONE);
                toggle.setText("Show transcript");
            }
        }
        TranscriptControl control=new TranscriptControl();
        control.hide();
        concealTranscript=control::hide;
    }
    @Override protected void onSaveInstanceState(Bundle state){
        super.onSaveInstanceState(state);
        if(fromShare)state.putBoolean("saath.fromShare",true);
    }
    @Override protected void onPause(){
        if(recording)stop=true;
        if(concealTranscript!=null)concealTranscript.run();
        super.onPause();
    }
    @Override protected void onStop(){
        // Keep the text-only engine warm for repeated foreground checks, not while hidden.
        if(!disposed)work.execute(this::closeTextEngine);
        super.onStop();
    }
    @Override protected void onDestroy(){
        disposed=true;stop=true;
        work.execute(()->{
            closeTextEngine();
            if(engine!=null)try{engine.close();}catch(Exception | LinkageError ignored){}
            engine=null;
        });
        work.shutdown();
        super.onDestroy();
    }
}
