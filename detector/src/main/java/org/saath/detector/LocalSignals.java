package org.saath.detector;

import java.net.*;
import java.util.*;
import java.util.regex.*;
import static org.saath.detector.Pressure.*;

/** Local cues only. Never fetch, expand or log a URL. No network or reputation lookup. */
public final class LocalSignals {
    private LocalSignals(){}
    private static final Pattern LINK=Pattern.compile("(?i)(?:https?://|www\\.|upi://pay\\?)[^\\s<>]+"
            + "|(?<![\\w@/.-])(?:[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?\\.)+(?:in|com|net|org|info|xyz|top|online|site|app|link|ly|me|cc|io|co|invalid|example)(?:/[^\\s<>]*)?(?![\\w-])");
    private static Pattern words(String s){
        return Pattern.compile("(?<![\\p{L}\\p{M}\\p{N}])(?:"+s+")(?![\\p{L}\\p{M}\\p{N}])");
    }
    private static final Pattern JOB=words("job|hiring|recruitment|work from home|part time|task job|salary|naukri|नौकरी|नोकरी|চাকরি|வேலை|ఉద్యోగం|નોકરી|ಕೆಲಸ|ജോലി");
    private static final Pattern FEE=words("(?:registration|refundable|joining|processing|training|activation|security|advance|upfront) (?:fee|fees|deposit|charge)|पंजीकरण शुल्क|रजिस्ट्रेशन फीस|नोंदणी शुल्क|जॉइनिंग फी");
    private static final Pattern PARCEL=words("parcel|package|shipment|courier");
    private static final Pattern REDELIVERY=words("redelivery|reschedule (?:your |the )?delivery|delivery (?:failed|attempt failed)");
    private static final Pattern DELIVERY_FEE=words("(?:redelivery|delivery|reschedule) (?:fee|fees|charge|charges)");
    private static final Pattern MOVE=words("(?:contact|message|join|move|switch|chat|connect)(?: us| me| the group)?(?: on| to| via)? (?:telegram|whatsapp)|(?:telegram|whatsapp) (?:pe|par|वर|पर) (?:aao|आओ|या|message|join)");
    private static final Pattern SUPPORT=words("bank|customer care|customer support|technical support|helpline|kyc|refund|security team|support agent|बैंक|बँक|केवाईसी|रिफंड");
    private static final Pattern INSTALL=words("install|download|sideload|इंस्टॉल|डाउनलोड");
    private static final Pattern DEVICE=words("apk|app|anydesk|teamviewer|remote access|screen sharing|ऐप|अ‍ॅप");
    private static final Pattern SENSITIVE=words("verify|login|log in|password|pin|otp|update|kyc|unlock|verify now|पासवर्ड|ओटीपी|पिन");
    private static final Pattern PAY=words("pay|transfer|deposit now|send money|bhar do|bharo|जमा करें|भरो|भरा|पैसे भेजो");
    private static final Pattern RECEIVE=words("receive (?:money|a refund|payment|your refund)|get (?:a refund|cashback|your refund)|refund lene|पैसे पाने|पैसे मिळवण्यासाठी");
    // Match this specific refund/collect pairing without widening the general payment rules.
    private static final Pattern UPI_REFUND_COLLECT=words(
            "(?i:to[ \\t]+receive[ \\t]+(?:a|your)[ \\t]+upi[ \\t]+refund"
            +"(?:[ \\t]*,[ \\t]*|[ \\t]+)approve[ \\t]+(?:this|the)[ \\t]+collect[ \\t]+request)");
    private static final Pattern APPROVE=words("enter (?:your )?(?:upi )?pin|approve (?:the )?(?:collect|payment|request)|scan (?:the )?qr|pin daalo|पिन डालें|पिन टाका");
    private static final Pattern NEG=words("do not|don t|never|shouldn t|no (?:joining |registration )?fee|mat karo|mat karna|मत करो|न करें|करू नका|(?:koi )?(?:(?:joining|registration|processing|advance) )?(?:fee|fees|charge) (?:nahi|nahin|nhi)(?: hai| lagegi)?");
    private static boolean hit(Pattern pattern,String s){return pattern.matcher(s).find();}
    public static Finding inspect(String raw){
        if(raw==null || raw.length()>8192)throw new IllegalArgumentException("Input too long");
        Finding best=new Finding(Level.INCONCLUSIVE,EnumSet.noneOf(Cue.class));
        // Bound the association of a URL and its context. Do not join different conversations.
        for(int start=0;start<raw.length();start+=360){
            int end=Math.min(start+600,raw.length());
            Finding f=span(raw.substring(start,end));
            if(f.level.ordinal()>best.level.ordinal() || (f.level==best.level && f.cues.size()>best.cues.size()))best=f;
            if(end==raw.length())break;
        }
        return best;
    }
    private static Finding span(String raw){
        String s=IntentModel.normalize(raw);
        EnumSet<Cue> cues=EnumSet.noneOf(Cue.class);
        boolean link=false,odd=false,apk=false,collect=false;
        Matcher m=LINK.matcher(raw);
        while(m.find()){
            String value=m.group().toLowerCase(Locale.ROOT);
            if(value.startsWith("upi:")){collect=true;continue;}
            link=true;
            try {
                URI u=new URI(value.startsWith("www.")?"https://"+value:value);
                String h=u.getHost();
                odd|=u.getRawUserInfo()!=null || h==null || h.contains("xn--") ||
                        h.matches("[0-9.]+") || h.startsWith("[") ||
                        h.matches("(?:www[.])?(?:bit[.]ly|t[.]co|tinyurl[.]com|is[.]gd)");
                apk|=u.getPath()!=null && u.getPath().endsWith(".apk");
            }catch(URISyntaxException invalid){odd=true;}
        }
        if(hit(NEG,s))return new Finding(Level.INCONCLUSIVE,cues);
        boolean warn=false;
        boolean support=hit(SUPPORT,s),job=hit(JOB,s),sensitive=hit(SENSITIVE,s);
        if(link && (odd || apk || (support && sensitive))){
            cues.add(Cue.LINK);
            warn=odd && support && sensitive;
        }
        if(link && hit(PARCEL,s) && hit(REDELIVERY,s) && hit(DELIVERY_FEE,s))
            cues.add(Cue.LINK);
        if(job && hit(FEE,s)){
            cues.add(Cue.JOB_FEE);
            warn|=hit(PAY,s);
        }
        if(hit(MOVE,s) && (job || support || hit(FEE,s)))cues.add(Cue.MOVE_CHAT);
        if((hit(INSTALL,s) && hit(DEVICE,s) && (support || job || link)) || apk){
            cues.add(Cue.INSTALL_APP);
            warn|=support && (apk || hit(INSTALL,s));
        }
        if((hit(RECEIVE,s) && (collect || hit(APPROVE,s))) || hit(UPI_REFUND_COLLECT,raw)){
            cues.add(Cue.COLLECT_REQUEST);warn=true;
        }
        return new Finding(warn?Level.WARNING:cues.isEmpty()?Level.INCONCLUSIVE:Level.REVIEW,cues);
    }
}
