package org.saath.app;

import android.app.*;
import android.app.role.RoleManager;
import android.content.*;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.*;
import android.telecom.*;
import android.view.*;
import android.widget.*;

public final class PhoneActivity extends PhonePage {
    private EditText number;
    private TextView status;
    private Button role,screen,notifications;
    private TelecomManager telecom;
    @Override protected void onCreate(Bundle b){
        super.onCreate(b);
        telecom=getSystemService(TelecomManager.class);
        page();
        Intent launch=getIntent();
        boolean checkerFirst=!BuildConfig.SYSTEM_PHONE && Intent.ACTION_MAIN.equals(launch.getAction());
        if(checkerFirst){
            TextView heading=label("Saath",32);
            heading.setTypeface(heading.getTypeface(),android.graphics.Typeface.BOLD);
            if(Build.VERSION.SDK_INT>=28)heading.setAccessibilityHeading(true);
            Button checker=button("Check a message, audio or live call",
                ()->startActivity(new Intent(this,MainActivity.class)));
            checker.setTextSize(17);
            checker.setMinHeight(Math.round(56*getResources().getDisplayMetrics().density));
            label("Checks run on this phone. Live calls use a manual speakerphone check.",16);
            TextView phoneTools=label("Phone tools",20);
            if(Build.VERSION.SDK_INT>=28)phoneTools.setAccessibilityHeading(true);
        }else label("SAATH    /    PHONE",15);
        status=label("",22);
        notifications=button("Allow incoming call alerts",()->requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"},1));
        role=button("Set as default phone",()->{
            if(Build.VERSION.SDK_INT>=29) requestRole(RoleManager.ROLE_DIALER);
            else startActivityForResult(new Intent(TelecomManager.ACTION_CHANGE_DEFAULT_DIALER)
                .putExtra(TelecomManager.EXTRA_CHANGE_DEFAULT_DIALER_PACKAGE_NAME,getPackageName()),2);
        });
        screen=button("Enable caller ID & screening",()->{
            if(Build.VERSION.SDK_INT>=29)requestRole(RoleManager.ROLE_CALL_SCREENING);
        });
        if(BuildConfig.SYSTEM_PHONE){
            Switch opt=new Switch(this);
            opt.setText("Automatic SIM audio analysis · experimental");
            opt.setChecked(getSharedPreferences("settings",0).getBoolean("simAudio",false));
            opt.setOnCheckedChangeListener((v,on)->{
                getSharedPreferences("settings",0).edit().putBoolean("simAudio",on).apply();
                if(on)requestPermissions(new String[]{android.Manifest.permission.RECORD_AUDIO,
                    android.Manifest.permission.READ_PHONE_STATE},4);
                if(PhoneService.current!=null)PhoneService.current.refresh();
            });
            body.addView(opt);
            label(SimMonitor.privileged(this)?"Use only with consent. Incoming speech is analyzed locally. No recording is saved. Voice scores are experimental.":"System audio permission missing. Caller ID checks only.",15);
        }else label("Checks caller ID on this phone. Cellular speech, cloned voices and video are unavailable.",15);
        number=new EditText(this);
        number.setHint("Phone number");
        number.setInputType(android.text.InputType.TYPE_CLASS_PHONE);
        number.setTextSize(26);
        number.setId(R.id.dial_number);
        number.setSaveEnabled(false);
        number.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        if(Build.VERSION.SDK_INT>=29)
            number.setImportantForContentCapture(View.IMPORTANT_FOR_CONTENT_CAPTURE_NO);
        number.setImeOptions(android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        Intent clean=new Intent(this,PhoneActivity.class);
        if(checkerFirst)clean.setAction(Intent.ACTION_MAIN);
        setIntent(clean);
        if(b==null && Intent.ACTION_DIAL.equals(launch.getAction()) && "tel".equals(launch.getScheme()))
            number.setText(launch.getData().getSchemeSpecificPart());
        body.addView(number);
        button("Call",()->{
            String n=number.getText().toString().trim();
            if(!n.matches("[+0-9*# ().-]+")){number.setError("Enter a phone number");return;}
            if(checkSelfPermission(android.Manifest.permission.CALL_PHONE)!=PackageManager.PERMISSION_GRANTED){
                requestPermissions(new String[]{android.Manifest.permission.CALL_PHONE},3);return;
            }
            try{telecom.placeCall(Uri.fromParts("tel",n,null),new Bundle());}
            catch(SecurityException e){label("Call permission unavailable",16);}
        });
        button("Manage number warning",()->{
            String n=ScreenService.key(number.getText().toString());
            if(n.length()<5){number.setError("Enter a full number");return;}
            SharedPreferences flags=getSharedPreferences("flags",0);
            boolean marked=flags.getBoolean(n,false);
            new AlertDialog.Builder(this).setTitle(n).setMessage(marked?"Remove your local warning?":"Show a warning when this number calls? Calls can still ring.")
                .setPositiveButton(marked?"Remove":"Flag number",(d,w)->{
                    if(marked)flags.edit().remove(n).apply();else flags.edit().putBoolean(n,true).apply();
                    Toast.makeText(this,marked?"Warning removed":"Number flagged",Toast.LENGTH_SHORT).show();
                }).setNegativeButton("Cancel",null).show();
        });
        if(!checkerFirst)button("Messages, links & audio",()->startActivity(new Intent(this,MainActivity.class)));
        if(Build.VERSION.SDK_INT>=29){
            Switch quiet=new Switch(this);
            quiet.setText("Silence numbers I flagged when screened");
            quiet.setChecked(getSharedPreferences("settings",0).getBoolean("quiet",false));
            quiet.setOnCheckedChangeListener((v,on)->getSharedPreferences("settings",0).edit().putBoolean("quiet",on).apply());
            body.addView(quiet);
        }
    }
    private void requestRole(String name){
        if(Build.VERSION.SDK_INT<29)return;
        RoleManager roles=getSystemService(RoleManager.class);
        if(roles.isRoleAvailable(name))startActivityForResult(roles.createRequestRoleIntent(name),2);
        else label("Role unavailable on this device",16);
    }
    @Override protected void onResume(){
        super.onResume();
        boolean active=getPackageName().equals(telecom.getDefaultDialerPackage());
        boolean alerts=getSystemService(NotificationManager.class).areNotificationsEnabled();
        status.setText(!alerts?"Call alerts disabled":active?"Caller ID checks active":"Set up call protection");
        notifications.setVisibility(!alerts && Build.VERSION.SDK_INT>=33?View.VISIBLE:View.GONE);
        role.setVisibility(active?View.GONE:View.VISIBLE);
        screen.setVisibility(Build.VERSION.SDK_INT>=29 && !getSystemService(RoleManager.class).isRoleHeld(RoleManager.ROLE_CALL_SCREENING)?View.VISIBLE:View.GONE);
    }
}

abstract class PhonePage extends Activity {
    LinearLayout body;
    void page(){
        // Dialed and incoming numbers should not appear in screenshots or task previews.
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        ScrollView scroll=new ScrollView(this);
        body=new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        int p=(int)(getResources().getDisplayMetrics().density*22);
        body.setPadding(p,p*2,p,p*2);
        scroll.addView(body);
        // On Android 15+ the target SDK draws edge to edge. Keep controls inside
        // the safe area without changing legacy decor fitting or body spacing.
        if(Build.VERSION.SDK_INT>=35) {
            scroll.setOnApplyWindowInsetsListener((v,insets)->{
                android.graphics.Insets safe=insets.getInsets(WindowInsets.Type.systemBars()
                    |WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());
                v.setPadding(safe.left,safe.top,safe.right,safe.bottom);
                return insets;
            });
        }
        setContentView(scroll);
    }
    TextView label(String value,int size){
        TextView t=new TextView(this);
        t.setText(value);t.setTextSize(size);t.setTextColor(value.startsWith("Caution")?0xffa13318:0xff103d35);
        t.setPadding(0,18,0,22);body.addView(t);return t;
    }
    Button button(String value,Runnable task){
        Button b=new Button(this);
        b.setText(value);b.setAllCaps(false);b.setTextColor(0xffffffff);
        b.setBackgroundTintList(android.content.res.ColorStateList.valueOf(value.equals("End call")||value.equals("Decline")?0xffa13318:0xff105849));
        b.setOnClickListener(v->task.run());body.addView(b);return b;
    }
}
