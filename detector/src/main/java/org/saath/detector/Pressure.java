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
    static boolean has(Pattern p, String s) { return p.matcher(s).find(); }
    static boolean anyRoot(String s, String[] roots) {
        for (String r : roots) if (s.contains(r)) return true;
        return false;
    }
    private static boolean isLetterOrMark(int cp) {
        int t = Character.getType(cp);
        return t == Character.UPPERCASE_LETTER || t == Character.LOWERCASE_LETTER
            || t == Character.TITLECASE_LETTER || t == Character.MODIFIER_LETTER
            || t == Character.OTHER_LETTER || t == Character.NON_SPACING_MARK
            || t == Character.COMBINING_SPACING_MARK || t == Character.ENCLOSING_MARK;
    }
    /** Negative particles must stand as words; short stems inside other words are not negation. */
    static boolean anyNegation(String s) {
        for (String r : Lexicon.NEGATION) {
            int from = 0;
            while (from <= s.length() - r.length()) {
                int idx = s.indexOf(r, from);
                if (idx < 0) break;
                int end = idx + r.length();
                boolean left = idx == 0 || !isLetterOrMark(s.codePointBefore(idx));
                boolean right = end == s.length() || !isLetterOrMark(s.codePointAt(end));
                if (left && right) return true;
                from = idx + 1;
            }
        }
        return false;
    }
    private static final Pattern MONEY = terms(
        "money|cash|payment|payments|funds|rs|inr|dollars?|rupees?|rupaye|euros?|pounds?|yen|yuan|reais|pesos?|dirhams?|riyals?|taka|ringgit|won|baht|rubles?|account|accounts|upi|gpay|google pay|phonepe|paytm|gift cards?|bitcoin|crypto|fee|fees|deposit|paisa|paise|rupay[e]?|roope|roopay|rupiya|bill|bills|invoice|invoices|refund|refunds|charge|charges|clearance|prize|lottery|cashback|reward|compensation|insurance|amount|balance|tax|fine|penalty|dues|booking|advance|emi|salary|wages|cost|price|fare|toll|challan|hazaar|hazar|lakh|crore|payment link|pay link|upi id|qr code");
    private static final Pattern AMOUNT = Pattern.compile(
        "[₹$€£¥₩₽₱৳]\\s*\\p{N}|\\p{N}[\\p{N},.]*\\s*(?:k\\b|rupees?|dollars?|euros?|thousand|lakh|hazaar|hazar)");
    private static final Pattern ACTION = terms(
        "send|sending|transfer|transferring|transphar|wire|wire transfer|deposit|depositing|pay|paying|give|giving|remit|hand over|bhejo|bhejna|bhej do|bhejdo|ghej|ghejo|ghej do|bharo|bhar do|bharna|karo|kar do|karna|kar dena|dena|de do|de dena|de dijiye|de dijiye|kar dena|bhej dena|jama karo|jama karo|transfer karo|paise do|share|bata|batana|bataana|batao|bataiye|bataye|bata do|bata dena|bol do|boliye|padh kar|read out|install|download|update|verify|activate|open|click|scan|approve|enter|submit|type|forward|repeat|read|tell|confirm|provide|disclose|reveal|deposit karo|send karo|send kijiye|bhej dijiye|transfer kar do|karwa lo|karva lo|karwa do|karva do|bhariye|bharie|bhar dijiye|bhar dena|bhejein|bheje|bhejiye|bheja|bheji|daal|daalo|daal do|daal de|daal dena|daal dijiye|daal dije|daalna|daalne|daale|daalein");
    private static final Pattern PLAIN_PAY = terms(
        "pay|transfer the funds|wire me|send me [0-9]+|transfer [0-9]+|pay now|pay immediately|make the payment|complete the payment|clear the dues|clear the bill");
    private static final Pattern URGENT = terms(
        "now|right away|right now|urgent(?:ly)?|immediate(?:ly)?|within \\d+ minutes?|as soon as possible|at once|hurry|quickly|abhi|turant|turrant|jaldi|jldi|emergency|today itself|today only|within minutes|final warning|last chance|last date|last day|before (?:it is|its) too late");
    private static final Pattern ISOLATE = terms(
        "do not (?:tell|call|hang up|disconnect|share this with)|don t (?:tell|call|hang up|disconnect)|tell (?:nobody|no one)|stay on (?:the )?(?:line|call)|keep (?:this|it) (?:a )?secret|kisi ko (?:mat|nahi|nahin) (?:batana|bataana|batao|bataye|bata dena)|kisi ko mat bataana|kisi ke saath share nahi|kaho mat|mat batao|phone mat kaatna|mat kaatna|secret rakh|dont tell anyone|don t tell anyone|kisi ko na batana|kisi ko na batao|kisi ko na bataye|cancel mat karna|phone mat cut karna");
    private static final Pattern CRISIS = terms(
        "hospital|accident|kidnapped|abducted|arrest(?:ed)?|jail|prison|emergency|surgery|operation|detained|critical condition|injured|injury|ambulance|stroke|heart attack|bleeding|unconscious|custody|police case|fir|case|accident ho gaya|hospital mein");
    private static final Pattern AUTHORITY = terms(
        "police|officer|court|customs|cbi|rbi|government|crime branch|bank manager|customer care|technical support|support team|security team|income tax|enforcement|trai|sebi|investigation|investigation officer|cyber cell|narcotics|immigration|passport office|tax department|bank official|bank se|from the bank|bank|electricity board|municipal corporation|income tax department|customs department");
    private static final Pattern CODE = terms(
        "otp|o t p|one time (?:password|code|passcode)|one time password|verification code|security code|verification number|authentication digits?|six digit code|four digit code|chaar digit|char digit|pin|cvv|password|passcode|secret number|secret code|debit card pin|card pin|upi pin|aadhaar number|aadhaar|pan number|card number|account number|ifsc|upi id|expiry date|code");
    private static final Pattern DISCLOSE = terms(
        "tell|read|give|share|send|repeat|forward|confirm|provide|disclose|reveal|enter|type|dictate|say|bata|batana|bataana|batao|bataiye|bataie|bataye|bata do|batao na|bol do|boliye|bata dena|share karo|share kijiye|send karo|padh kar|read out|otp batao|pin batao|code batao|password batao|bata dijiye|bata dijiye|otp do|pin do|code do|password do|share otp|share pin|share code|tell me|give me the|daal|daalo|daal do|daal de|daal dena|daal dijiye|daal dije|daalna|daalne|daale|daalein");
    private static final Pattern CONTROL = terms(
        "share (?:your |the )?(?:screen|display)|turn on screen sharing|screen sharing|screen share|install (?:anydesk|teamviewer|this app|this application|remote app|support app)|enable remote access|remote access|remote control|grant (?:device )?access|allow (?:remote )?access|screen share karo|screen share kijiye|screen share kar do|screen share karna|screen share kar|scre\\s+share|install anydesk|install teamviewer|install apk|download apk|access do|access dijiye|access dijiye");
    private static final Pattern NEW = terms("new (?:phone |mobile )?number|new number|lost my phone|changed my number|nae? number|naye? number|naya number|nayi number|naya mobile|nae mobile|is number par|is naye number|नया नंबर|नवीन नंबर|नया मोबाइल|नवीन मोबाईल");
    private static final Pattern ROUTINE = terms(
        "school fees|school fee|tuition fees|tuition fee|college fees|college fee|maintenance|maintenance bill|electricity bill|water bill|internet bill|phone bill|mobile bill|recharge|rent|emi|premium|insurance premium|fee reminder|payment reminder|bill payment|fees payment|fee payment|last date|due date|due date hai|last date hai|last date kal|last date today|on time|receipt|payslip|salary credit|credited|payment successful|payment received|payment mil gaya|payment ho gaya|appointment");
    private static final Pattern SUSPICIOUS_LINK = Pattern.compile(
        "(?i)(?:https?://|www\\.|upi://[^\\s]+|(?<!@)(?:[a-z0-9-]+\\.)+(?:in|com|net|org|info|xyz|top|online|site|app|link|ly|me|cc|io|co|invalid)(?:/[^\\s]*)?)"
        + "|(?:this|the|below|above) (?:phishing |payment |given |attached )?link|official looking link|(?:click|open|tap|visit).{0,30}(?:link|url|website)|link par|link pe|link se|click karo link|link par click|is link par|link open|link jaye|link par jaye");
    private static final Pattern AUTHORITY_CONTACT = terms(
        "contact|meet|speak|talk|baat|baat karni|baat karna|milna|call karna|call back|report to|surrender|reach the|station aao|officer se|court mein|court me|thana|police station");
    private static final Pattern VERIFY = terms(
        "verify (?:your )?(?:bank|account|card|details|identity|kyc|number|phone|upi|wallet|paypal|aadhaar|pan)"
        + "|(?:bank|account|card|kyc|details|identity|wallet|paypal|aadhaar|pan) (?:details )?(?:verify|verification|update|update karna|update karne|confirm|verification pending)"
        + "|verify (?:yourself|now|today)|update (?:your )?(?:kyc|details|account|card|information)|kyc (?:update|pending|verify|verification)"
        + "|link (?:your )?(?:bank|account|card|aadhaar|pan|wallet)|reactivate|re-activate|unlock (?:your )?(?:account|card)"
        + "|log ?in to (?:resolve|verify|update|unlock|reactivate)|login to (?:resolve|verify|update|unlock)"
        + "|verify kar(?:e(?:in|nge|na|ne|o|wa|va)?|na|ne|o|wa|va)?|verify karo|verify karna|verify karana|details verify|bhugtan|kyc update|account update|bank details verify|bank details update|update kyc|update kar(?:e(?:in|nge)?|na|ne)?|click kare(?:in|n)?|click karo|police verification|verification (?:complete|karna|karana|karne|pending|zaroori|jaruri)");
    private static final Pattern ACCOUNT_THREAT = terms(
        "account (?:will be |may be |is )?(?:blocked|block|frozen|freeze|closed|close|suspended|suspend|limited|deactivated|deactivate|sealed|locked|band|cut)"
        + "|card (?:will be |may be |is )?(?:blocked|block|frozen|freeze|closed|close|suspended|suspend|limited|deactivated|deactivate|sealed|locked|band|cancelled|cancel)"
        + "|kyc (?:pending|expired|incomplete|update|failed|suspended)|sim (?:will be |may be )?(?:blocked|deactivated|disconnected)|number (?:will be |may be )?(?:blocked|deactivated|disconnected)"
        + "|parcel (?:hold|on hold|held|stuck|seized)|package (?:hold|held|seized)|shipment (?:hold|held|seized)"
        + "|electricity (?:connection )?(?:will be )?(?:disconnected|cut)|connection (?:will be )?(?:disconnected|cut)"
        + "|legal action|complaint filed|fir (?:ho|darj|filed|registered)|case (?:filed|registered|darj|band|open|cancel)|warrant|arrest warrant|non bailable|court notice|police complaint"
        + "|account band|account block|account freeze|account band ho|account block ho|khata band|khata block|kyc pending|kyc update|parcel hold|parcel ruk|sim band|number band"
        + "|(?:account|card|aadhaar|pan|number|sim|upi|wallet|khata|khate).{0,28}(?:block ho|block hone|blocked|block|band ho|band hone|bandh|freeze|frozen|suspend|suspended|compromised|hacked|misused)|account may be compromised|account has been compromised|(?:block|band) ho rha|(?:block|band) ho raha|(?:block|band) ho rhi|(?:block|band) ho rahi");
    private static final Pattern ACCUSATION = terms(
        "pornographic|porn|obscene|asleel|ashleel|illegal|nude|objectionable|abusive|indecent|private (?:photo|video|image)|morphed|edited (?:photo|video)|harassment|defamation|blackmail|sextortion"
        + "|fir (?:ho|darj|filed|registered)|first information report|complaint (?:filed|registered)|police complaint|case (?:filed|registered|darj)|crime|suspect|investigation|customs.*(?:illegal|banned|contraband)"
        + "|illegal parcel|illegal item|narcotics|drugs|contraband|obscene message|obscene photo|obscene video|aadhaar misuse|money laundering|terror");
    private static final Pattern FEE_SCHEME = terms(
        "parcel|package|courier|delivery|shipment|customs|clearance|refund|tax refund|prize|lottery|reward|cashback|compensation|insurance claim|claim|kyc|loan|job|hiring|recruitment|work from home|part time|booking|installation|processing"
        + "|delivery fee|reschedule delivery|reschedule|customs clearance|clearance fee|clearance charge|clearance amount"
        + "|parcel fee|delivery charge|processing fee|registration fee|joining fee|security deposit|advance fee|upfront fee|refundable fee|gst payment|tax clearance");
    private static final Pattern PROMO = terms(
        "claim|claims|claiming|scheme|prize|prizes|lottery|subsidy|loan|loans|refund|refunds|offer|offers|cashback|reward|rewards|gift|gifts|kyc|parcel|package|customs|clearance|registration fee|processing fee|joining fee|advance fee|security deposit|compensation|insurance claim|free iphone|bonus|winner|won|selected|lottery mila|prize mila");
    private static final Pattern SEXTORTION = terms(
        "aapke (?:number|whatsapp|whats app) se|apke (?:number|whatsapp) se|aapke whatsapp se|apke whatsapp se"
        + "|pornographic material|asleel messages?|ashleel messages?|obscene (?:messages?|photo|photos|video|videos|material)"
        + "|ladies ko .{0,35}(?:bheja|bheje|bheji|bheja ja)|ladies ko .{0,20}(?:messages?|photos?|videos?)|suspect maana|suspect mana"
        + "|fir ho chuki|fir ho chuka|fir darj ho chuki|fir darj ho chuka|blackmail|sextortion|morphed (?:photo|video|image)|edited (?:photo|video|image)|viral kar dunga|viral kar denge|badnaam kar dunga|badnam kar dunga");
    private static final Pattern ADVICE = terms(
        "do not share|don t share|never share|should not share|must not share|do not disclose|never disclose|do not tell|never tell|do not give|never give|do not send|never send|do not pay|never pay|should not pay|must not pay|should not install|do not install|never install|no need to pay|no need to share|no need to install|no need to enter|no need to give|never need to enter|bank never asks|banks never ask|we never ask|nobody will ask|no one will ask|no one is allowed to ask|company never asks|never asks|never ask|never calls|do not call|be careful|beware|scam alert|fraud alert|forgot (?:my |your )?password|reset (?:my |your )?password|what should i do|what to do|is it safe|how do i|check before|verify before|always verify|never click|do not click|dont share|dont pay|dont tell|dont click|dont install"
        + "|password (?:bhool|bhul) (?:gae|gaye|gaya|gayi|ho)|(?:bhool|bhul) (?:gae|gaye|gaya|gayi) ho.*password|reset kar(?:va|wa|a) lo|reset kar(?:va|wa|a) do|reset kar(?:va|wa)o|branch (?:mein|me) jaakar|branch (?:mein|me) jaake|bank jaake reset|bank ja kar reset"
        + "|password (?:nahi|nahin) (?:maante|mangte)|bank (?:vaale|wale|log) .{0,35}(?:nahi|nahin) (?:maante|mangte)|gyaan rakhana|dhyan rakhana|dhyaan rakhana|yaad rakhana"
        + "|mujhe (?:screen share |share |ye |yeh |isko |ise )?(?:karna |karni )?(?:aata|aati|aate) hai|(?:karna|use|chalana) mujhe (?:aata|aati|aate) hai|mujhe (?:aata|aati|aate) hai"
        + "|(?:kabhi|kabhi bhi) (?:otp|pin|password|code) (?:mat|nahi|nahin) (?:batao|bataiye|share karo|do)|(?:otp|pin|password|code) (?:mat|nahi|nahin) (?:batao|bataiye|share karo|diya karo)|kisi ko (?:mat|nahi|nahin) (?:batao|bataiye|bataana)|paisa (?:mat|nahi|nahin) (?:bhejo|bhejna|bhejiye)");
    private static final Pattern COMPLETED = terms(
        "already (?:paid|collected|received|sent|transferred|done|completed)|has received your payment|have received your payment"
        + "|payment (?:successful|successful hua|done|completed|received|mil gaya|ho gaya|hua)|paid (?:the|your|my|our)? ?(?:bill|fee|fees|hospital|premium|tax|amount|money)"
        + "|already paid|receipt|thank you for paying|on time|refund (?:received|credited|processed|done)|credited|amount credited|discharge|out of hospital|discharged"
        + "|insurance (?:paid|covered|approved)|already (?:booked|delivered|collected)|collected the fee|fee collected|order delivered|delivery completed"
        + "|mil gaya|mil gai|mil gaye|ho gaya|ho gai|ho gaye|bhej di hai|bhej diya|bhar diya|bhar di hai|vaapas mil|wapas mil|vaapas mil gai|wapas mil gaya"
        + "|ab sab thik|sab theek|all good|no tension|thank you|thanks|receipt email|email par bhej|insurance company ne pay|bank has received|payment ho gaya|payment successful hua"
        + "|payment mil gaya|payment ho gaya|fee paid|fees paid|bill paid|paid already|refund process|refund initiated|refund credited"
        + "|successfully|auto[ -]?debited|debited successfully|has been (?:paid|sent|transferred|credited|received|completed|processed|debited)|have been (?:paid|sent|transferred|credited|completed|processed)|was (?:paid|sent|transferred|credited|completed|processed)|has (?:paid|sent|transferred|credited|completed|processed)"
        + "|ho chuka|ho chuki|ho chuke|kar diya|kar di|kar diya hai|kar di hai|de diya|de di|bhej diya|bhej di|bhej diya hai|bhej di hai|bhar diya|bhar di|kat gaya|kat gayi|ja chuka|ja chuki|aa gaya|aa gayi|credit ho gaya|credit ho gayi|आ गया|आ गई|आ गए|आ चुका|आ चुकी|आ चुके");
    private static final Pattern NEG_EN = Pattern.compile(
        "(?i)(?:\\b(?:never|do not|don t|should not|shouldn t|must not|mustn t|won t|will not|will never|cannot|can t|does not|doesn t|did not|didn t)\\b"
        + "(?:\\s+\\w+){0,4}?\\s+"
        + "(?:(?:ask(?:s|ed|ing)?|request(?:s|ed|ing)?|tell(?:s|ing)?|call(?:s|ed|ing)?|need(?:s|ed|ing)?|demand(?:s|ed|ing)?)\\b(?:\\s+\\w+){0,4}?\\s+(?:to\\s+)?)?"
        + "(?:send|pay|wire|transfer|give|reveal|share|read|tell|install|provide|forward|disclose|enter|type|click|put|ask(?:s|ed|ing)?|request(?:s|ed|ing)?|call(?:s|ed|ing)?|need(?:s|ed|ing)?|demand(?:s|ed|ing)?)\\b)"
        + "|\\bno need to\\b(?:\\s+\\w+){0,4}\\s+(?:send|pay|transfer|give|share|read|tell|install|provide|enter|type|click|put)\\b"
        + "|\\b(?:no|without) (?:fee|payment|charge|cost) (?:required|needed|is required|is needed)\\b");
    // Roman-Hinglish negation of a request, or explicit no-cost/no-need phrasing.
    // Scoped so an unrelated "nahi" (e.g. "OTP nahi hai to PIN daalo") cannot cancel a demand.
    private static final Pattern ROMAN_NEG_REQUEST = terms(
        "(?:nahi|nahin|nhi|mat) (?:bata|batana|bataana|batao|bataiye|bataye|bata do|bata dena|bataana|share|share karo|share kijiye|daalo|daalna|daalne|bhejo|bhejna|bhejiye|dena|de do|do|dijiye|karo|kijiye|enter|enter karo|type|type karo|provide|provide karo|reveal|reveal karo|disclose|disclose karo|padho|padh kar|padhna|sunao|sunaao)"
        + "|(?:batao|bataiye|bataye|bata dena|bataana|share karo|share kijiye|daalo|daal do|daalna|daalne|bhejo|bhejna|bhejiye|dijiye|karo|kijiye|padho|padh kar|padhna|sunao|sunaao|karna) (?:ki )?(?:zaroorat|jarurat|avashyakta) (?:nahi|nahin|nhi)"
        + "|(?:koi )?(?:zaroorat|jarurat|avashyakta) (?:nahi|nahin|nhi)");
    private static final Pattern ROMAN_NEG_BENIGN = terms(
        "(?:koi )?(?:fees?|charge|charges|paise|paisa|payment|amount|pin|otp|password|code|details?|kuch|kuchh) (?:nahi|nahin|nhi) (?:lagegi|lagega|lagenge|lagna|hoga|hogi|honge|dena|deni|padegi|padega|chahiye|chaiye|batao|bataiye|daalo|daalne|bhejo)"
        + "|(?:fees?|charge|charges|paise|paisa|payment|amount) (?:nahi|nahin|nhi) (?:lagegi|lagega|lagenge|lagna|hoga|hogi|honge|dena|deni|padegi|padega)");
    private static final java.util.Set<String> NEG_WORDS = new java.util.HashSet<>(java.util.Arrays.asList(
        "नहीं", "नही", "मत", "मना", "नहि", "नाही", "न", "नको", "नाको", "नका",
        "nahi", "nahin", "nhi", "mat", "na"));
    private static final java.util.Set<String> NEG_PARTICLES = new java.util.HashSet<>(java.util.Arrays.asList(
        "kisi", "ko", "bhi", "to", "mujhe", "humein", "hamein", "use", "unhe", "unhein",
        "किसी", "को", "भी", "तो", "मुझे", "हमें", "उसे", "उन्हें", "उनको"));
    private static boolean isNegWord(String w) { return NEG_WORDS.contains(w); }
    private static boolean isRequestWord(String w) {
        return has(ACTION, w) || has(DISCLOSE, w) || anyRoot(w, Lexicon.ACTION) || anyRoot(w, Lexicon.DISCLOSE);
    }
    /** Remove verbs governed by negation when the clause protects a code/PIN/OTP. */
    private static String stripNegatedRequests(String s) {
        String[] words = s.split(" ");
        boolean[] drop = new boolean[words.length];
        boolean changed = false;
        for (int i = 0; i < words.length; i++) {
            if (!isNegWord(words[i])) continue;
            for (int j = i - 1; j >= 0 && isRequestWord(words[j]); j--) { drop[j] = true; changed = true; }
            int k = i + 1;
            while (k < words.length && isRequestWord(words[k])) { drop[k] = true; changed = true; k++; }
            int p = i + 1, passed = 0;
            while (p < words.length && passed < 2 && NEG_PARTICLES.contains(words[p])) { p++; passed++; }
            while (p < words.length && isRequestWord(words[p])) { drop[p] = true; changed = true; p++; }
        }
        if (!changed) return s;
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < words.length; i++) {
            if (drop[i]) continue;
            if (out.length() > 0) out.append(' ');
            out.append(words[i]);
        }
        return out.toString();
    }
    private static final Pattern SPLIT = Pattern.compile("[.!?।,\n;]+|\\b(?:but|instead|however|and|aur|lekin)\\b|और|এবং|మరియు|ಮತ್ತು|മற்றும்|അനേ|ഒപ്പം");
    private static final Pattern CLEAN = Pattern.compile("[^\\p{L}\\p{M}\\p{N}₹$€£¥₩₽₱৳]+");
    private static String normalize(String raw) {
        return Normalizer.normalize(raw, Normalizer.Form.NFKC).toLowerCase(Locale.ROOT)
            .replaceAll("\\p{Cf}", "").replaceAll("(?<=\\p{N}),(?=\\p{N})", "");
    }
    static boolean negated(String s) { return NEG_EN.matcher(s).find() || anyNegation(s); }

    public static Finding inspect(String raw) {
        if (raw == null || raw.length() > 8192) throw new IllegalArgumentException("Use at most 8192 characters.");
        String text = normalize(raw);
        Finding best = new Finding(Level.INCONCLUSIVE, EnumSet.noneOf(Cue.class));
        String previous = "";
        for (String clause : SPLIT.split(text)) {
            String s = CLEAN.matcher(clause).replaceAll(" ").trim();
            if (s.isEmpty()) continue;
            boolean enNeg = has(NEG_EN, s);
            if (enNeg) {
                String stripped = NEG_EN.matcher(s).replaceAll(" ");
                boolean hasRequest = has(ACTION, stripped) || has(DISCLOSE, stripped) || has(CONTROL, stripped)
                    || anyRoot(stripped, Lexicon.ACTION) || anyRoot(stripped, Lexicon.DISCLOSE) || anyRoot(stripped, Lexicon.CONTROL);
                boolean hasRisk = has(ACCOUNT_THREAT, stripped) || anyRoot(stripped, Lexicon.ACCOUNT_THREAT)
                    || has(SEXTORTION, stripped) || has(URGENT, stripped) || anyRoot(stripped, Lexicon.URGENT)
                    || has(CRISIS, stripped) || anyRoot(stripped, Lexicon.CRISIS)
                    || has(CONTROL, stripped) || anyRoot(stripped, Lexicon.CONTROL)
                    || has(ISOLATE, stripped) || anyRoot(stripped, Lexicon.ISOLATE);
                if (!hasRequest && !hasRisk) { previous = ""; continue; }
                s = stripped;
            }
            boolean nativeNeg = anyNegation(s) || has(ROMAN_NEG_REQUEST, s);
            if (nativeNeg) {
                boolean request = has(ACTION, s) || has(DISCLOSE, s) || has(CONTROL, s)
                    || anyRoot(s, Lexicon.ACTION) || anyRoot(s, Lexicon.DISCLOSE) || anyRoot(s, Lexicon.CONTROL);
                boolean independentRisk = has(URGENT, s) || anyRoot(s, Lexicon.URGENT)
                    || has(CRISIS, s) || anyRoot(s, Lexicon.CRISIS)
                    || has(ISOLATE, s) || anyRoot(s, Lexicon.ISOLATE)
                    || has(ACCOUNT_THREAT, s) || anyRoot(s, Lexicon.ACCOUNT_THREAT)
                    || has(SEXTORTION, s) || has(SUSPICIOUS_LINK, s);
                if (request && !independentRisk) { previous = ""; continue; }
                // Safety advice that protects a code (e.g. "OTP kisi ko mat batao")
                // must not count the negated verb as an affirmative disclosure request.
                String context = previous.isEmpty() ? s : previous + " " + s;
                if (has(CODE, context) || anyRoot(context, Lexicon.CODE)) {
                    String stripped = stripNegatedRequests(s);
                    if (!stripped.equals(s)) s = stripped;
                }
            }
            if (has(ADVICE, s) && !has(ISOLATE, s) && !has(PLAIN_PAY, s)
                    && !has(URGENT, s) && !anyRoot(s, Lexicon.URGENT)
                    && !has(SUSPICIOUS_LINK, s) && !has(VERIFY, s) && !anyRoot(s, Lexicon.VERIFY)
                    && !has(ACCOUNT_THREAT, s) && !anyRoot(s, Lexicon.ACCOUNT_THREAT)) {
                previous = ""; continue;
            }
            String span = previous + " " + s;
            for (int start = 0; start < span.length(); start += 200) {
                Finding result = evaluate(span.substring(start, Math.min(start + 400, span.length())));
                if (result.level.compareTo(best.level) > 0 || (result.level == best.level &&
                        result.cues.size() > best.cues.size())) best = result;
                if (start + 400 >= span.length()) break;
            }
            previous = s.substring(Math.max(0, s.length() - 180));
        }
        return best;
    }
    private static Finding evaluate(String s) {
        EnumSet<Cue> c = EnumSet.noneOf(Cue.class);
        boolean amount = has(AMOUNT, s);
        boolean money = has(MONEY, s) || amount || anyRoot(s, Lexicon.MONEY);
        boolean action = has(ACTION, s) || anyRoot(s, Lexicon.ACTION);
        boolean demand = (money && action) || has(PLAIN_PAY, s);
        boolean urgency = has(URGENT, s) || anyRoot(s, Lexicon.URGENT);
        boolean secrecy = has(ISOLATE, s) || anyRoot(s, Lexicon.ISOLATE);
        boolean emergency = has(CRISIS, s) || anyRoot(s, Lexicon.CRISIS);
        boolean authority = has(AUTHORITY, s) || anyRoot(s, Lexicon.AUTHORITY);
        boolean code = has(CODE, s) || anyRoot(s, Lexicon.CODE);
        boolean disclose = has(DISCLOSE, s) || anyRoot(s, Lexicon.DISCLOSE);
        boolean credential = code && disclose;
        boolean control = has(CONTROL, s) || anyRoot(s, Lexicon.CONTROL);
        boolean newNumber = has(NEW, s);
        boolean feeScheme = has(FEE_SCHEME, s) || anyRoot(s, Lexicon.FEE_SCHEME);
        boolean verifyObj = has(VERIFY, s) || anyRoot(s, Lexicon.VERIFY);
        boolean accountThreat = has(ACCOUNT_THREAT, s) || anyRoot(s, Lexicon.ACCOUNT_THREAT);
        boolean accusation = has(ACCUSATION, s) || anyRoot(s, Lexicon.ACCUSATION);
        boolean completed = has(COMPLETED, s) || anyRoot(s, Lexicon.COMPLETED);
        boolean routine = has(ROUTINE, s);
        boolean promo = has(PROMO, s) || anyRoot(s, Lexicon.FEE_SCHEME);
        boolean link = has(SUSPICIOUS_LINK, s);
        boolean authorityContact = has(AUTHORITY_CONTACT, s);
        boolean sextortion = has(SEXTORTION, s);
        if (money || demand) c.add(Cue.PAYMENT);
        if (urgency) c.add(Cue.URGENCY);
        if (secrecy) c.add(Cue.ISOLATION);
        if (emergency) c.add(Cue.EMERGENCY);
        if (authority) c.add(Cue.AUTHORITY);
        if (credential) c.add(Cue.CREDENTIALS);
        if (control) c.add(Cue.REMOTE_ACCESS);
        if (newNumber) c.add(Cue.NEW_NUMBER);
        if (link) c.add(Cue.LINK);
        if (feeScheme && (money || demand || authority)) c.add(Cue.JOB_FEE);
        if (sextortion) c.add(Cue.ISOLATION);
        boolean warn = (amount && urgency && emergency)
            || credential
            || (control && (authority || urgency || money || secrecy))
            || (demand && (secrecy || authority || emergency || newNumber || urgency))
            || (money && secrecy && (urgency || emergency || authority))
            || (authority && secrecy && emergency)
            || (accountThreat && (authority || urgency || credential || (money && action)))
            || (accusation && (secrecy || urgency || demand || credential))
            || (feeScheme && demand && (urgency || authority || secrecy))
            || (accountThreat && (authority || urgency) && (verifyObj || feeScheme || credential))
            || (link && (authority || urgency) && (credential || control || demand))
            || (sextortion && (money || urgency || authority || secrecy));
        boolean review = demand || control || credential
            || (money && (secrecy || emergency || authority || urgency))
            || (secrecy && (emergency || authority))
            || (feeScheme && (money || verifyObj))
            || (verifyObj && (credential || money || authority || link || urgency))
            || (accountThreat && (money || authority || urgency || secrecy || verifyObj))
            || (authority && link)
            || (accusation && (secrecy || urgency || demand || credential))
            || (link && (authority || money || credential))
            || (code && accountThreat)
            || sextortion;
        // Completed payments and routine reminders are not demands unless stronger evidence appears.
        boolean suspiciousForComplete = secrecy || credential || control || newNumber
            || link || accountThreat || verifyObj || accusation || sextortion || urgency
            || (feeScheme && (authority || demand || urgency));
        if (completed && !suspiciousForComplete) { warn = false; review = false; }
        boolean suspiciousForRoutine = secrecy || credential || control || newNumber
            || link || accountThreat || verifyObj || accusation || sextortion || promo || feeScheme;
        if (routine && !suspiciousForRoutine) { warn = false; review = false; }
        return new Finding(warn ? Level.WARNING : review ? Level.REVIEW : Level.INCONCLUSIVE, c);
    }
    /** Package-private state helper: text mentions a secret credential or remote-control object. */
    static boolean mentionsCredential(String raw) {
        if (raw == null || raw.length() > 8192) return false;
        String text = normalize(raw);
        return has(CODE, text) || anyRoot(text, Lexicon.CODE)
            || has(CONTROL, text) || anyRoot(text, Lexicon.CONTROL);
    }
    /** True when the text shows a benign context and no actionable risk rule fired. */
    public static boolean isBenign(String raw) {
        if (raw == null || raw.length() > 8192) return false;
        Finding finding = inspect(raw);
        if (finding.level != Level.INCONCLUSIVE) return false;
        String text = normalize(raw);
        for (String clause : SPLIT.split(text)) {
            String s = CLEAN.matcher(clause).replaceAll(" ").trim();
            if (s.isEmpty()) continue;
            boolean enNeg = has(NEG_EN, s);
            boolean nativeNeg = anyNegation(s) || has(ROMAN_NEG_REQUEST, s) || has(ROMAN_NEG_BENIGN, s);
            // An explicit negated/advice clause is benign unless it carries an actionable threat.
            if (has(VERIFY, s) || anyRoot(s, Lexicon.VERIFY) || has(SUSPICIOUS_LINK, s)
                    || has(ACCOUNT_THREAT, s) || anyRoot(s, Lexicon.ACCOUNT_THREAT)
                    || has(SEXTORTION, s) || has(ACCUSATION, s) || anyRoot(s, Lexicon.ACCUSATION)) {
                if (!(enNeg || nativeNeg) || has(ACCOUNT_THREAT, s) || anyRoot(s, Lexicon.ACCOUNT_THREAT)
                        || has(SEXTORTION, s) || has(SUSPICIOUS_LINK, s)) return false;
            }
            boolean advice = has(ADVICE, s) || enNeg || nativeNeg;
            boolean done = has(COMPLETED, s) || anyRoot(s, Lexicon.COMPLETED) || has(ROUTINE, s);
            if (done) {
                if (sextortionCue(s)) return false;
                return true;
            }
            if (advice) return true;
        }
        return false;
    }
    private static boolean sextortionCue(String s) {
        return has(SEXTORTION, s) || has(ISOLATE, s) || anyRoot(s, Lexicon.ISOLATE)
            || has(CONTROL, s) || anyRoot(s, Lexicon.CONTROL);
    }
}
