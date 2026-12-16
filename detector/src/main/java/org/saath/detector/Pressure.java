package org.saath.detector;

import java.text.Normalizer;
import java.util.*;
import java.util.regex.Pattern;

/** Inspect short spans of English speech translations or supplied text. No probability claims. */
public final class Pressure {
    private Pressure() {}
    public enum Level { INCONCLUSIVE, REVIEW, WARNING }
    public enum Cue { PAYMENT, CREDENTIALS, URGENCY, ISOLATION, EMERGENCY, AUTHORITY, REMOTE_ACCESS, NEW_NUMBER, LINK, JOB_FEE, MOVE_CHAT, COLLECT_REQUEST, INSTALL_APP, LANGUAGE_PATTERN }
    public static final class Finding {
        public final Level level;
        public final Set<Cue> cues;
        Finding(Level l, EnumSet<Cue> evidence) {
            level = l;
            cues = Collections.unmodifiableSet(evidence);
        }
    }
    private static Pattern terms(String alternatives) {
        return Pattern.compile("(?<![\\p{L}\\p{M}\\p{N}])(?:" + alternatives
            + ")(?![\\p{L}\\p{M}\\p{N}])");
    }
    private static final Pattern MONEY = terms("money|cash|payment|funds|rs|inr|dollars?|rupees?|euros?|pounds?|yen|yuan|reais|pesos?|dirhams?|riyals?|taka|ringgit|won|baht|rubles?|account|upi|gift cards?|bitcoin|crypto|fee|deposit|paisa|paise|rupay[e]?|पैसे|पैसा|रुपये|रुपए|रकम|रक्कम|धन");
    private static final Pattern AMOUNT = Pattern.compile("[₹$€£¥₩₽₱৳]\\s*\\p{N}|\\p{N}[\\p{N},.]*\\s*(?:k\\b|rupees?|dollars?|euros?|thousand|lakh)");
    private static final Pattern ACTION = terms("send|transfer|wire|deposit|pay|give|remit|bhejo|bhej|bharo|karo|करो|करें|भेजो|भेजिए|भेजें|पाठव|पाठवा|भरा|द्या|दो");
    private static final Pattern PLAIN_PAY = terms("pay|transfer the funds|wire me|send me [0-9]+|transfer [0-9]+");
    private static final Pattern URGENT = terms("now|right away|urgent(?:ly)?|immediate(?:ly)?|within \\d+ minutes?|as soon as possible|at once|hurry|quickly|abhi|turant|jaldi|अभी|तुरंत|जल्दी|आत्ता|तात्काळ|लगेच");
    private static final Pattern ISOLATE = terms("do not (?:tell|call|hang up|disconnect|share this with)|don t (?:tell|call|hang up|disconnect)|tell (?:nobody|no one)|stay on (?:the )?(?:line|call)|keep (?:this|it) (?:a )?secret|kisi ko (?:mat|nahi) (?:batana|batao)|किसी को मत बताना|कुणालाही सांगू नका|कोणाला सांगू नको");
    private static final Pattern CRISIS = terms("hospital|accident|kidnapped|arrest(?:ed)?|jail|emergency|surgery|detained|critical condition|injured|ambulance|अस्पताल|अपघात|रुग्णालयात|गिरफ्तार|हादसा|अटक");
    private static final Pattern AUTHORITY = terms("police|officer|court|customs|cbi|rbi|government|crime branch|bank manager|पुलिस|पोलीस|अधिकारी");
    private static final Pattern CODE = terms("otp|o t p|one time (?:password|code|passcode)|verification code|security code|pin|cvv|password|ओटीपी|पिन");
    private static final Pattern DISCLOSE = terms("tell|read|give|share|send|repeat|forward|confirm|batao|बताओ|बताएं|सांगा|द्या|भेजो|पाठवा");
    private static final Pattern CONTROL = terms("share (?:your |the )?screen|turn on screen sharing|install (?:anydesk|teamviewer|this app)|enable remote access|स्क्रीन शेयर करो|स्क्रीन शेअर करा");
    private static final Pattern NEW = terms("new (?:phone |mobile )?number|lost my phone|नया नंबर|नवीन नंबर");
    private static final Pattern NEGATED = terms(
        "(?:(?:do not|don t|never|should not|won t|will never|must not|no need to) "
        + "(?:(?:have|need) to |ask (?:you|anyone) to |ever )?(?:send|pay|wire|transfer|give|reveal|share|read|tell (?:anyone )?your|install|provide|forward|disclose))"
        + "|(?:no|without) (?:fee|payment) required");
    private static final Pattern ADVICE = terms("को मत भेजो|मत भेजो|शेयर न करें|मत बताओ|पाठवू नका|सांगू नका");
    private static final Pattern SPLIT = Pattern.compile("[.!?।\\n]+|\\b(?:but|instead|however)\\b");
    private static final Pattern CLEAN = Pattern.compile("[^\\p{L}\\p{M}\\p{N}₹$€£¥₩₽₱৳]+");
    private static boolean has(Pattern p, String s) { return p.matcher(s).find(); }

    public static Finding inspect(String raw) {
        if (raw == null || raw.length() > 8192) throw new IllegalArgumentException("Use at most 8192 characters.");
        String text = Normalizer.normalize(raw, Normalizer.Form.NFKC).toLowerCase(Locale.ROOT)
            .replaceAll("\\p{Cf}", "").replaceAll("(?<=\\p{N}),(?=\\p{N})", "");
        // Never combine cues across unrelated long stretches or separate conversations.
        Finding best = new Finding(Level.INCONCLUSIVE, EnumSet.noneOf(Cue.class));
        String previous = "";
        for (String clause : SPLIT.split(text)) {
            String s = CLEAN.matcher(clause).replaceAll(" ").trim();
            if (s.isEmpty()) continue;
            // Keep separate affirmative demands in the same sentence.
            if (has(NEGATED,s)) {
                s = NEGATED.matcher(s).replaceAll(" ");
                if (!has(ACTION,s) && !has(DISCLOSE,s) && !has(CONTROL,s)) {
                    previous = "";
                    continue;
                }
            }
            if (has(ADVICE,s) && !has(ISOLATE,s)) { previous = ""; continue; }
            String span = previous + " " + s;
            for (int start=0; start<span.length(); start+=200) {
                Finding result = evaluate(span.substring(start, Math.min(start+400,span.length())));
                if (result.level.compareTo(best.level)>0 || (result.level == best.level &&
                        result.cues.size()>best.cues.size())) best = result;
                if (start+400>=span.length()) break;
            }
            previous = s.substring(Math.max(0,s.length()-180));
        }
        return best;
    }
    private static Finding evaluate(String s) {
        EnumSet<Cue> c = EnumSet.noneOf(Cue.class);
        boolean amount = has(AMOUNT,s);
        boolean money = has(MONEY,s) || amount;
        boolean demand = (money && has(ACTION,s)) || has(PLAIN_PAY,s);
        boolean urgency = has(URGENT,s), secrecy = has(ISOLATE,s);
        boolean emergency = has(CRISIS,s), authority = has(AUTHORITY,s);
        boolean credential = has(CODE,s) && has(DISCLOSE,s);
        boolean control = has(CONTROL,s), newNumber = has(NEW,s);
        if (money || demand) c.add(Cue.PAYMENT);
        if (urgency) c.add(Cue.URGENCY);
        if (secrecy) c.add(Cue.ISOLATION);
        if (emergency) c.add(Cue.EMERGENCY);
        if (authority) c.add(Cue.AUTHORITY);
        if (credential) c.add(Cue.CREDENTIALS);
        if (control) c.add(Cue.REMOTE_ACCESS);
        if (newNumber) c.add(Cue.NEW_NUMBER);
        boolean warn = (amount && urgency && emergency) || credential || (control && (authority || urgency || money || secrecy))
            || (demand && (secrecy || authority || emergency || newNumber || urgency))
            || (money && secrecy && (urgency || emergency || authority))
            || (authority && secrecy && emergency);
        boolean review = demand || control || (money && (secrecy || emergency || authority || urgency))
            || (secrecy && (emergency || authority));
        return new Finding(warn ? Level.WARNING : review ? Level.REVIEW : Level.INCONCLUSIVE,c);
    }
}
