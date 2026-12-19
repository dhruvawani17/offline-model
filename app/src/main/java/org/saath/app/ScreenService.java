package org.saath.app;

import android.content.Context;
import android.telecom.*;
import android.telephony.PhoneNumberUtils;

public final class ScreenService extends CallScreeningService {
    static String number(Call.Details d) {
        return d.getHandlePresentation()==TelecomManager.PRESENTATION_ALLOWED && d.getHandle()!=null
            ? d.getHandle().getSchemeSpecificPart() : "";
    }

    static String key(String raw) {
        String n=PhoneNumberUtils.normalizeNumber(raw);
        return n.matches("\\+91[6-9][0-9]{9}") ? n.substring(3) : n;
    }

    static String check(Context context, Call.Details d) {
        String n=key(number(d));
        if(n.isEmpty()) return "Caller ID unavailable";
        if(context.getSharedPreferences("flags",0).getBoolean(n,false)) return "Caution · You flagged this number";
        if(android.os.Build.VERSION.SDK_INT>=30 &&
                d.getCallerNumberVerificationStatus()==Connection.VERIFICATION_STATUS_FAILED)
            return "Caution · Carrier verification failed";
        return "No local match · Identity unknown";
    }

    @Override public void onScreenCall(Call.Details d) {
        if(android.os.Build.VERSION.SDK_INT>=29 && d.getCallDirection()==Call.Details.DIRECTION_OUTGOING) return;
        CallResponse.Builder response=new CallResponse.Builder();
        try {
            // Recheck in the in-call UI too, including calls exempt from pre-screening.
            String n=key(number(d));
            if(android.os.Build.VERSION.SDK_INT>=29 && !n.isEmpty()
                    && getSharedPreferences("settings",0).getBoolean("quiet",false)
                    && getSharedPreferences("flags",0).getBoolean(n,false))
                response.setSilenceCall(true);
        } finally { respondToCall(d,response.build()); }
    }
}
