package org.saath.detector;

import java.util.*;
import java.util.regex.Pattern;

/**
 * Experimental bounded multi-turn state. Tracks at most one money, credential
 * and authority antecedent for a short window, and closes them on explicit
 * refusals, retractions, safety advice or completed payments. Neutral benign
 * statements do not erase the antecedent. Single-turn scoring is never
 * weakened; a stored antecedent can only turn a REVIEW/INCONCLUSIVE request
 * into WARNING when both the current turn and the antecedent were below
 * WARNING and the bounded concatenation supports WARNING.
 * No audio, identifiers or network access. Not enabled on the production path.
 */
final class ConversationState {
    private static final int MAX_AGE=6, MAX_SLOT_CHARS=220, MAX_CONTEXT_WORDS=22;
    private enum Kind { MONEY, CREDENTIAL, AUTHORITY }
    private static final class Slot {
        final String text;
        final int turn;
        final Pressure.Level level;
        Slot(String t,int n,Pressure.Level l){text=t;turn=n;level=l;}
    }
    private static final class Context {
        final String text;
        final Pressure.Level level;
        Context(String t,Pressure.Level l){text=t;level=l;}
    }
    // Explicit refusal, retraction, safety advice or completion closes the
    // antecedent. Neutral statements without those markers do not.
    private static final Pattern CLOSURE=Pattern.compile(
        "(?i)(?:\\b(?:cancel(?:led|ed)?|stop|never mind|forget it|wrong number|not interested|"
        + "don'?t send|do not send|don'?t need|do not need|no need to (?:send|pay|share|tell)|"
        + "galti se (?:bol|keh)|ruko|ruk jao|rehne do|chhod do|bhool jao|ignore karo)\\b"
        + "|^\\s*(?:nahi|nahin|nhi|no|never)\\b(?!\\s+(?:to|toh)\\b)"
        + "|(?:\\bnahi|\\bnahin|\\bnhi|\\bmat)\\s+(?:chahiye|chaiye|hai|hain|hoon|lagegi|lagega|"
        + "hoga|hogi|bataunga|batayenge|bharunga|bhejunga|bhejenge|karta|karti|karte|bhejne|"
        + "karne|dena|dene|bhejo|bhejna|batao|batana|daalo|daalna|karo|karna|lagta|lagti)"
        + "|(?:bhej diya|bhar diya|kar diya|de diya|receipt mil gaya|receipt bhej diya)"
        + "|(?:payment|paid|receipt|refund|fees|bill|upi|successful).{0,24}"
        + "(?:ho gaya|ho gayi|ho gaya hai|successful|mil gaya|mil gayi|bhej diya|bhej diya hai|"
        + "received|completed|done|aa gaya|credited|paid))");
    private final IntentModel model;
    private final EnumMap<Kind,Slot> slots=new EnumMap<>(Kind.class);
    private int turn;
    private long modelCalls;
    ConversationState(IntentModel model){this.model=Objects.requireNonNull(model);}
    private static boolean closesContext(String text) {
        return CLOSURE.matcher(text).find();
    }
    private Context contextFor(IntentModel.Score single,String text) {
        // Only a concrete request can use an antecedent.
        if(!IntentModel.hasRequest(text))return null;
        EnumSet<Pressure.Cue> cues=EnumSet.noneOf(Pressure.Cue.class);
        cues.addAll(single.finding.cues);
        List<Slot> chosen=new ArrayList<>();
        Slot authority=slot(Kind.AUTHORITY);
        Slot money=slot(Kind.MONEY);
        Slot credential=slot(Kind.CREDENTIAL);
        // Add only antecedent kinds not already carried by the current turn.
        if(authority!=null && !cues.contains(Pressure.Cue.AUTHORITY))chosen.add(authority);
        if(money!=null && !cues.contains(Pressure.Cue.PAYMENT))chosen.add(money);
        if(credential!=null && !cues.contains(Pressure.Cue.CREDENTIALS)
                && !cues.contains(Pressure.Cue.REMOTE_ACCESS))chosen.add(credential);
        if(chosen.isEmpty())return null;
        Pressure.Level base=Pressure.Level.INCONCLUSIVE;
        StringBuilder builder=new StringBuilder();
        for(Slot s:chosen){
            if(builder.length()>0)builder.append(' ');
            builder.append(s.text);
            if(s.level.compareTo(base)>0)base=s.level;
        }
        String bounded=lastWords(builder.toString(),MAX_CONTEXT_WORDS);
        if(bounded.isEmpty())return null;
        return new Context(bounded,base);
    }
    private static String lastWords(String text,int max) {
        String trimmed=text.trim();
        if(trimmed.length()>MAX_SLOT_CHARS)trimmed=trimmed.substring(trimmed.length()-MAX_SLOT_CHARS).trim();
        String[] words=trimmed.split("\\s+");
        if(words.length<=max)return trimmed;
        StringBuilder out=new StringBuilder();
        for(int i=words.length-max;i<words.length;i++){
            if(out.length()>0)out.append(' ');
            out.append(words[i]);
        }
        return out.toString();
    }
    private void evictExpired() {
        slots.values().removeIf(s -> turn - s.turn > MAX_AGE);
    }
    private Slot slot(Kind kind) {
        Slot s=slots.get(kind);
        if(s==null || turn-s.turn>MAX_AGE){slots.remove(kind);return null;}
        return s;
    }
    private void put(Kind kind,String text,Pressure.Level level) {
        String bounded=text.trim();
        if(bounded.length()>MAX_SLOT_CHARS)bounded=bounded.substring(0,MAX_SLOT_CHARS).trim();
        if(!bounded.isEmpty())slots.put(kind,new Slot(bounded,turn,level));
    }
    synchronized IntentModel.Score analyze(String raw) throws Exception {
        turn++;
        evictExpired();
        String text=raw==null?"":raw.trim();
        IntentModel.Score single=model.inspect(text);
        modelCalls++;
        if(text.isEmpty())return single;
        if(closesContext(text)){
            slots.clear();
            return single;
        }
        IntentModel.Score result=single;
        if(single.finding.level!=Pressure.Level.WARNING){
            Context context=contextFor(single,text);
            if(context!=null && text.length()+context.text.length()+1<=8192){
                IntentModel.Score combined=model.inspect(context.text+" "+text);
                modelCalls++;
                Pressure.Level base=context.level.compareTo(single.finding.level)>0
                    ? context.level : single.finding.level;
                if(combined.finding.level==Pressure.Level.WARNING
                        && combined.finding.level.compareTo(base)>0){
                    result=combined;
                }
            }
        }
        EnumSet<Pressure.Cue> cues=EnumSet.noneOf(Pressure.Cue.class);
        cues.addAll(single.finding.cues);
        Pressure.Level stored=result.finding.level;
        if(cues.contains(Pressure.Cue.AUTHORITY))
            put(Kind.AUTHORITY,text,stored);
        if(cues.contains(Pressure.Cue.PAYMENT))
            put(Kind.MONEY,text,stored);
        if(cues.contains(Pressure.Cue.CREDENTIALS)||cues.contains(Pressure.Cue.REMOTE_ACCESS)
                ||Pressure.mentionsCredential(text))
            put(Kind.CREDENTIAL,text,stored);
        return result;
    }
    synchronized void reset() {
        turn=0;slots.clear();
    }
    synchronized long modelCalls(){return modelCalls;}
}
