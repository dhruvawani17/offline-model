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
import java.util.*;
import java.util.concurrent.*;

public final class MainActivity extends Activity {
    private static final int INK=0xff103c34, DIM=0xff45645e, GREEN=0xff105849, BG=0xfff7f8f4,
        RED=0xff902d19, GOLD=0xff744409;
    private final ExecutorService work=Executors.newSingleThreadExecutor();
    private LinearLayout page;
    private ScrollView scroll;
    private Detector engine;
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
        note("Automatic uses the built-in multilingual model. For Indian languages, choose a matching pack for better transcription. Import its signed .saath file from your phone.");
        action("Automatic",selection.isEmpty(),()->changePack(""));
        for(String l:LanguagePack.installed(this)){
            String name=l.equals("hi-en")?"Hinglish":Locale.forLanguageTag(l).getDisplayLanguage(Locale.ENGLISH);
            action(name,selection.equals(l),()->changePack(l));
        }
        action("Import offline pack",false,()->{
            try{startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType("*/*").putExtra(Intent.EXTRA_LOCAL_ONLY,true),3);}
            catch(ActivityNotFoundException e){error("No file picker available.");}
        });
        action("Back",false,this::home);
    }
    private void install(Uri uri){
        if(!"content".equals(uri.getScheme())){error("Select a local file.");return;}
        startPage("Checking pack…");add(new ProgressBar(this),32);
        work.execute(()->{
            try(java.io.InputStream in=getContentResolver().openInputStream(uri)){
                LanguagePack pack=LanguagePack.install(this,in);
                runOnUiThread(()->{if(!disposed)changePack(pack.language);});
            }catch(Exception e){fail("Could not install this pack. Check the version, free space and installed languages.");}
        });
    }
    private volatile boolean stop, disposed;
    private boolean recording;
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
        v.setLineSpacing(dp(3),1); v.setTypeface(Typeface.create(bold?"sans-serif-medium":"sans-serif",0));
        v.setSaveEnabled(false);v.setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG);
        return add(v,gap);
    }
    private void note(String s){text(s,16,DIM,10,false);}
    private Button action(String msg,boolean primary,Runnable fn){
        Button b=new Button(this);b.setText(msg);b.setAllCaps(false);b.setTextSize(17);
        b.setTextColor(primary?Color.WHITE:GREEN);b.setMinHeight(dp(58));
        b.setPadding(dp(14),dp(13),dp(14),dp(13));b.setElevation(0);b.setStateListAnimator(null);
        GradientDrawable bg=box(primary?GREEN:Color.WHITE,16);
        if(!primary)bg.setStroke(dp(1),0xffb7cec4);
        b.setBackground(new android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(0x30000000),bg,null));
        b.setOnClickListener(v->fn.run());return add(b,13);
    }
    private void startPage(String title) {
        page.removeAllViews();scroll.scrollTo(0,0);
        text(BuildConfig.SAATH_LAB?"Saath Lab 2.1   /   On device":"Saath     /     On device",16,GREEN,0,true);
        TextView heading=text(title,31,INK,24,true);
        heading.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        heading.setLetterSpacing(-0.024f);
    }
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        scroll=new ScrollView(this);scroll.setBackgroundColor(BG);scroll.setFillViewport(true);
        page=new LinearLayout(this);page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(22),dp(25),dp(22),dp(36));scroll.addView(page);
        scroll.setOnApplyWindowInsetsListener((v,i)->{
            if(Build.VERSION.SDK_INT>=35){
                Insets b=i.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
                v.setPadding(b.left,b.top,b.right,b.bottom);
            }
            return i;
        });
        selection=getPreferences(MODE_PRIVATE).getString("speech","");
        if(!LanguagePack.installed(this).contains(selection))selection="";
        setContentView(scroll);home();
        Intent share=getIntent(); setIntent(new Intent());
        if(state==null && Intent.ACTION_SEND.equals(share.getAction())){
            try{
                if("text/plain".equals(share.getType())){
                    CharSequence t=share.getCharSequenceExtra(Intent.EXTRA_TEXT);
                    if(t!=null && t.length()<=8192) checkText(t.toString());
                    else error("Share a message up to 8,192 characters.");
                } else {
                    Uri uri=share.getParcelableExtra(Intent.EXTRA_STREAM);
                    if(uri!=null) analyze(uri);
                }
            }catch(RuntimeException bad){error("Couldn’t open the shared item.");}
        }
    }
    private void home(){
        startPage("Check for scams");
        if(BuildConfig.SAATH_LAB)note("Experimental build for controlled testing only. Scams can be missed and ordinary requests can trigger alerts.");
        note("Look for pressure to send money, reveal a code or stay on the line. Speech is transcribed and checked on this phone.");
        TextView panel=text("Audio and text stay on this phone\nUp to 24 seconds per check",17,GREEN,24,true);
        panel.setPadding(dp(18),dp(18),dp(18),dp(18));panel.setBackground(box(0xffdff2e7,18));
        action(selectedName()+"  ▾",false,this::language);
        action("Choose audio",true,()->{
            try {startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE).setType("audio/*")
                .putExtra(Intent.EXTRA_LOCAL_ONLY,true),1);}
            catch(ActivityNotFoundException e){error("No file picker is available.");}
        });
        action("Record a short sample",false,()->{
            new AlertDialog.Builder(this).setTitle("Record a sample?")
                .setMessage("Only record with consent. The microphone stops after 24 seconds or when you leave. This cannot capture the other side of a phone call.")
                .setNegativeButton("Cancel",null).setPositiveButton("Continue",(d,w)->{
                    if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED) analyze(null);
                    else requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},2);
                }).show();
        });
        action("Check text or a link",false,this::message);
        text("What this can tell you",18,INK,28,true);
        note("This test build misses scams in several languages. It cannot verify identity. Call back using a number you already know.");
        note("No account, internet permission or saved history. You can also share audio or text to Saath.");
    }
    private void message(){
        startPage("Check a message");
        note("Paste a message or link. Links stay offline and won’t open. Accuracy varies by language. Leave out private codes and account details.");
        EditText input=new EditText(this);
        input.setHint("Message or link to check"); input.setMinLines(5); input.setGravity(Gravity.TOP|Gravity.START);
        input.setTextColor(INK);input.setTextSize(18);
        input.setSaveEnabled(false);input.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        input.setImeOptions(android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        input.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        add(input,20);
        action("Check message",true,()->{
            if(input.length()>8192){input.setError("Use up to 8,192 characters.");return;}
            ((android.view.inputmethod.InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(input.getWindowToken(),0);
            checkText(input.getText().toString());
        });
        action("Cancel",false,this::home);
    }
    private void checkText(String s){
        if(s.trim().isEmpty()){error("No text to check.");return;}
        startPage("Checking message…");add(new ProgressBar(this),32);
        work.execute(()->{
            try(IntentModel model=new IntentModel(getAssets(),BuildConfig.SAATH_LAB)){
                IntentModel.Score score=model.inspect(s);
                runOnUiThread(()->{if(!disposed)show(score.finding,null,false);});
            }catch(Exception | LinkageError e){fail("The local classifier is unavailable.");}
        });
    }
    @Override protected void onActivityResult(int code,int result,Intent data) {
        super.onActivityResult(code,result,data);
        if(code==3 && result==RESULT_OK && data!=null && data.getData()!=null)install(data.getData());
        if(code==1 && result==RESULT_OK && data!=null && data.getData()!=null) analyze(data.getData());
    }
    @Override public void onRequestPermissionsResult(int code,String[] p,int[] r){
        super.onRequestPermissionsResult(code,p,r);
        if(code==2 && r.length>0 && r[0]==PackageManager.PERMISSION_GRANTED) analyze(null);
    }
    private void progress(){
        startPage("Checking audio…");
        add(new ProgressBar(this),32);
        note("Running speech and intent checks locally. Longer clips can take a few moments.");
    }
    private void analyze(Uri uri) {
        stop=false; recording=uri==null;
        if(recording){
            startPage("Recording");
            Chronometer time=new Chronometer(this);
            time.setTextSize(40);time.setTextColor(RED);add(time,30);time.start();
            note("Speak clearly for at least five seconds.");
            action("Stop and check",true,()->{stop=true;progress();});
        }else progress();
        work.execute(()->{
            AudioInput.Clip clip=null;
            try {
                clip=uri==null ? AudioInput.microphone(()->stop) : AudioInput.read(getContentResolver(),uri);
                if(disposed) return;
                if(uri==null) runOnUiThread(()->{recording=false;if(!disposed)progress();});
                if(clip.samples.length<2*Detector.RATE) {fail("Too short. Try a longer clip.");return;}
                if(engine==null) engine=Detector.forScamDetection(getAssets(),selection.isEmpty()?null:LanguagePack.open(this,selection),BuildConfig.SAATH_LAB);
                Detector.Result r=engine.analyze(clip.samples);
                boolean cut=clip.truncated;
                runOnUiThread(()->{if(!disposed)show(r.finding,r,cut);});
            }catch(Exception | LinkageError e){fail("Couldn’t check this audio. Try a local WAV, MP3 or AAC file with clear speech.");}
            finally {if(clip!=null)Arrays.fill(clip.samples,0);}
        });
    }
    private void fail(String msg){runOnUiThread(()->{recording=false;if(!disposed)error(msg);});}
    private void error(String msg){
        startPage("Unable to check");note(msg);action("Back",true,this::home);
    }
    private String cue(Pressure.Cue c){
        switch(c){
            case LANGUAGE_PATTERN:return "Experimental language check. Similar wording can occur in ordinary messages.";
            case LINK:return "Link needs independent verification";
            case JOB_FEE:return "Upfront fee connected to a job offer";
            case MOVE_CHAT:return "Request to switch messaging apps";
            case INSTALL_APP:return "App installation or APK link";
            case COLLECT_REQUEST:return "Payment action presented as receiving money";
            case PAYMENT: return "Money or payment";
            case CREDENTIALS:return "Request for a private code";
            case URGENCY:return "Time pressure";
            case ISOLATION:return "Pressure to keep quiet or stay connected";
            case EMERGENCY:return "Emergency claim";
            case AUTHORITY:return "Reference to an authority";
            case REMOTE_ACCESS:return "Request for device or screen access";
            case NEW_NUMBER:return "Change of phone number";
            default:return "";
        }
    }
    private void show(Pressure.Finding f,Detector.Result r,boolean cut){
        boolean warning=f.level==Pressure.Level.WARNING,review=f.level==Pressure.Level.REVIEW;
        startPage(warning?"Possible scam":review?"Check the request":"Inconclusive");
        if(cut)text("Only the first 24 seconds were checked.",16,RED,12,true);
        if(!warning && !review)note("There isn’t enough evidence to judge this request. A scam is still possible.");
        if(!f.cues.isEmpty()) {
            StringBuilder evidence=new StringBuilder();
            for(Pressure.Cue c:f.cues) evidence.append("•  ").append(cue(c)).append('\n');
            TextView cues=text(evidence.toString().trim(),17,warning?RED:GOLD,16,true);
            cues.setPadding(dp(16),dp(14),dp(16),dp(14));cues.setBackground(box(0xfffff0db,14));
        }
        if(f.cues.contains(Pressure.Cue.LINK) || f.cues.contains(Pressure.Cue.INSTALL_APP))
            note("Leave the link closed. Open the official app yourself to check the request.");
        if(f.cues.contains(Pressure.Cue.COLLECT_REQUEST))
            note("Stop and check who would receive the payment before approving anything.");
        note("Pause before sending money. Don’t share codes. Verify through a number you already know.");
        if(r!=null){
            if(r.translationReview)note("A second check using an offline translation suggested a possible request. Translation errors can cause false alarms.");
            note("This check cannot tell whether a voice was cloned or who is speaking.");
            if(r.quality==Detector.Quality.LIMITED_EVIDENCE && !r.translationReview)
                note("The model recognized too little relevant language to assess this reliably. Check the transcript and the selected language.");
            String language=r.language.isEmpty()?"Unknown":r.language.equals("hi-en")?"Hinglish":Locale.forLanguageTag(r.language).getDisplayLanguage(Locale.ENGLISH);
            text("Transcript · "+language,18,INK,22,true);
            note(r.transcript.isEmpty()?"Speech could not be understood.":"Speech recognition can invent details or miss instructions. Never use it for account details, amounts or phone numbers.");
            if(!r.transcript.isEmpty())text(r.transcript,17,INK,10,false);
        }else note("Local checks only. Links were not opened or verified. No voice was analyzed.");
        action("Clear and start again",true,this::home);
    }
    @Override protected void onPause(){if(recording)stop=true;super.onPause();}
    @Override protected void onDestroy(){
        disposed=true;stop=true;
        work.execute(()->{if(engine!=null)try{engine.close();}catch(Exception ignored){}});
        work.shutdown();
        super.onDestroy();
    }
}
