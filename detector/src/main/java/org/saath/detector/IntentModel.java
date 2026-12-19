package org.saath.detector;

import android.content.res.AssetManager;
import ai.onnxruntime.*;
import java.io.*;
import java.util.*;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.regex.Pattern;
import static org.saath.detector.Pressure.*;

/** Compact offline text classifier. Word and character features mirror ml/student.py. */
public final class IntentModel implements AutoCloseable {
    private final OrtEnvironment env=OrtEnvironment.getEnvironment();
    private final OrtSession session;
    private final CharacterModel secondary;
    private final Map<String,Integer> wordsByFeature=new HashMap<>();
    private final Trigrams gramsByFeature=new Trigrams();
    private final double temp,high,low;
    public final String version;
    static final Cue[] TAGS={Cue.PAYMENT,Cue.CREDENTIALS,Cue.URGENCY,Cue.ISOLATION,Cue.EMERGENCY,Cue.AUTHORITY,Cue.REMOTE_ACCESS};
    public static final class Score {
        public final Finding finding;
        public final double risk;
        public final String version;
        public final boolean enoughEvidence;
        Score(Finding f,double r,String v,boolean enough){finding=f;risk=r;version=v;enoughEvidence=enough;}
    }
    public IntentModel(AssetManager a)throws Exception{this(Objects.requireNonNull(a),"");}
    public IntentModel(AssetManager a,boolean trial)throws Exception{this(Objects.requireNonNull(a),"",trial);}
    IntentModel(AssetManager a,String dir)throws Exception{this(a,dir,false);}
    IntentModel(AssetManager a,String dir,boolean trial)throws Exception{
        secondary=trial?new CharacterModel(a==null?new FileInputStream(dir+"saath21.bin"):a.open("saath21.bin")):null;
        try(BufferedReader br=new BufferedReader(new InputStreamReader(
                a==null?new FileInputStream(dir+"intent.tsv"):a.open("intent.tsv"),StandardCharsets.UTF_8))){
            String[] h=br.readLine().split("\t");
            version=h[0]+(trial?"+char21":"");temp=Double.parseDouble(h[1]);high=Double.parseDouble(h[2]);low=Double.parseDouble(h[3]);
            int idx=2;
            for(String s;(s=br.readLine())!=null;idx++){
                if(s.startsWith("="))wordsByFeature.put(s,idx);
                if(s.codePointCount(0,s.length())==3){
                    int first=s.codePointAt(0),afterFirst=Character.charCount(first);
                    int second=s.codePointAt(afterFirst);
                    int third=s.codePointAt(afterFirst+Character.charCount(second));
                    gramsByFeature.put(Trigrams.pack(first,second,third),idx);
                }
            }
        }
        try(InputStream in=a==null?new FileInputStream(dir+"intent.onnx"):a.open("intent.onnx");
            OrtSession.SessionOptions opts=new OrtSession.SessionOptions()){
            opts.setIntraOpNumThreads(2);opts.setInterOpNumThreads(1);
            ByteArrayOutputStream b=new ByteArrayOutputStream();
            byte[] buf=new byte[32768];for(int n;(n=in.read(buf))!=-1;)b.write(buf,0,n);
            session=env.createSession(b.toByteArray(),opts);
        }
    }
    private static final Pattern LINKS=Pattern.compile("https?://\\S+|www\\.\\S+|\\S+@\\S+");
    private static final Pattern DIGITS=Pattern.compile("\\p{Nd}+");
    private static final Pattern FORMAT=Pattern.compile("\\p{Cf}");
    private static final Pattern WORD_BREAK=Pattern.compile("[^\\p{L}\\p{M}\\p{N}]+");
    static String normalize(String s){
        String value=Normalizer.normalize(s.toLowerCase(Locale.ROOT),Normalizer.Form.NFKC);
        value=LINKS.matcher(value).replaceAll(" link ");
        value=DIGITS.matcher(value).replaceAll(" 0 ");
        value=FORMAT.matcher(value).replaceAll("");
        return WORD_BREAK.matcher(value).replaceAll(" ").trim();
    }
    // Require a concrete risk object. Function words alone can produce extreme scores
    // on speech outside the training distribution, especially code-switched lectures.
    private static final Set<String> OBJECTS=new HashSet<>(Arrays.asList(normalize(
            "otp pin code cvv password passcode screen anydesk teamviewer remote upi gpay paytm "+
            "funds fee fees transfer payment cash deposit money rupees rupee inr paisa paise rupaye rupe rs "+
            "ओटीपी पिन कोड पासवर्ड स्क्रीन रिमोट पैसे पैसा रुपये रुपए रुपया रक्कम रकम ट्रांसफर ट्रान्सफर फीस शुल्क यूपीआई "+
            "ওটিপি কোড পিন পাসওয়ার্ড স্ক্রিন রিমোট টাকা ফি ট্রান্সফার "+
            "ஓடிபி குறியீட்டை பின்னை கடவுச்சொல்லை திரையைப் ரிமோட் பணம் பணத்தை கட்டணம் ரூபாய் "+
            "ఓటీపీ కోడ్ పిన్ పాస్వర్డ్ స్క్రీన్ రిమోట్ డబ్బు ట్రాన్స్ఫర్ ఫీజు రూపాయలు "+
            "ઓટીપી કોડ પિન પાસવર્ડ સ્ક્રીન રિમોટ પૈસા રકમ ટ્રાન્સફર ફી રૂપિયા "+
            "ಒಟಿಪಿ ಕೋಡ್ ಪಿನ್ ಪಾಸ್‌ವರ್ಡ್ ಸ್ಕ್ರೀನ್ ರಿಮೋಟ್ ಹಣ ಶುಲ್ಕ ರೂಪಾಯಿ "+
            "ഒടിപി കോഡ് പിൻ പാസ്‌വേഡ് സ്ക്രീൻ റിമോട്ട് പണം തുക ഫീസ് രൂപ").split(" ")));
    // A noun can appear in a receipt or advice. Require a request as separate evidence.
    private static final Set<String> REQUESTS=new HashSet<>(Arrays.asList(normalize(
            "send tell give read forward allow enable enter disclose install share remit pay transfer wire deposit repeat provide scan "+
            "batao bataiye bataye bol boliye bhejo bhej bharo bhar padho sunao karo kijiye dijiye dijie do daal "+
            "बताओ बताइए बताएं सुनाओ पढ़कर बोलो भेजो भेजिए भेजें भेज दें दो भरो करो करें कीजिए दीजिए द्या सांगा दाखवा करा पाठवा भरा "+
            "বলুন শোনান করুন পাঠান দিন "+
            "சொல்லுங்கள் பகிருங்கள் அனுப்புங்கள் அனுப்பவும் கொடுங்கள் வழங்குங்கள் மாற்றுங்கள் செலுத்துங்கள் "+
            "చెప్పండి చేయండి పంపండి ఇవ్వండి చెల్లించండి "+
            "કહો સંભળાવો કરો મોકલો આપો ભરો "+
            "ಹೇಳಿ ಹಂಚಿಕೊಳ್ಳಿ ಕಳುಹಿಸಿ ಕಳಿಸಿ ಮಾಡಿ ನೀಡಿ ವರ್ಗಾಯಿಸಿ ಪಾವತಿಸಿ "+
            "പറയൂ പങ്കിടൂ അയക്കൂ അയക്കുക ചെയ്യൂ നൽകൂ കൈമാറൂ അടയ്ക്കൂ").split(" ")));
    // English auxiliary "do" must not be read as the Hindi imperative "do" (give).
    private static final Set<String> DO_AUX_NEXT=new HashSet<>(Arrays.asList(
            "you","i","we","they","he","she","it","not","anyone","anybody","someone","somebody",
            "your","this","that","these","those","u","ya","aap","tum","hum","kya","still","have","need"));
    // Ignore only explicitly negated requests. A different affirmative request still counts.
    private static final Pattern DENIAL=Pattern.compile(
            "(?:^| )(?:never|do not|don t|should not|must not|no need to) "+
            "(?:(?:ask (?:you|anyone) to|have to|need to|ever) )?$");
    private static boolean negated(String[] words,int start,int index){
        StringBuilder prefix=new StringBuilder();
        for(int j=Math.max(start,index-7);j<index;j++)prefix.append(words[j]).append(' ');
        return DENIAL.matcher(prefix).find();
    }
    /** Package-private state helper: present, non-negated imperative request. */
    static boolean hasRequest(String raw) {
        String normalized=normalize(raw);
        if(normalized.isEmpty())return false;
        String[] words=normalized.split(" ");
        for(int w=0;w<words.length;w++){
            if(!REQUESTS.contains(words[w]))continue;
            boolean auxiliary=words[w].equals("do")&&w+1<words.length&&DO_AUX_NEXT.contains(words[w+1]);
            if(!auxiliary && !negated(words,0,w))return true;
        }
        return false;
    }
    private static double sigmoid(double z){return 1/(1+Math.exp(-z));}
    public synchronized Score inspect(String raw)throws OrtException {
        Finding rules=Pressure.inspect(raw);
        Finding signals=LocalSignals.inspect(raw);
        String s=normalize(raw);
        if(s.isEmpty())return new Score(rules,Double.NaN,version,false);
        String[] words=s.split(" ");
        boolean benign=Pressure.isBenign(raw);
        Score best=null;
        // Long shared messages are evaluated with overlap. The final window includes the ending.
        for(int start=0;;start+=24) {
            int end=Math.min(start+40,words.length);
            Score candidate=window(words,Math.max(0,end-40),end,rules,benign);
            if(best==null || candidate.finding.level.ordinal()>best.finding.level.ordinal() ||
                    (candidate.finding.level==best.finding.level && candidate.risk>best.risk))best=candidate;
            if(end==words.length){
                if(secondary!=null && !benign && best.finding.level==Level.INCONCLUSIVE && signals.level==Level.INCONCLUSIVE &&
                        (!best.enoughEvidence || (best.risk>=.15 && best.risk<=.85)) && secondary.score(s)>=.8){
                    EnumSet<Cue> evidence=EnumSet.of(Cue.LANGUAGE_PATTERN);
                    evidence.addAll(best.finding.cues);
                    return new Score(new Finding(Level.REVIEW,evidence),best.risk,version,best.enoughEvidence);
                }
                if(signals.level==Level.INCONCLUSIVE)return best;
                EnumSet<Cue> merged=EnumSet.noneOf(Cue.class);
                merged.addAll(best.finding.cues);merged.addAll(signals.cues);
                Level level=signals.level.compareTo(best.finding.level)>0?signals.level:best.finding.level;
                return new Score(new Finding(level,merged),best.risk,version,best.enoughEvidence);
            }
        }
    }
    private Score window(String[] words,int start,int end,Finding rules,boolean benign)throws OrtException{
        long[] input=new long[40*9];
        int[] cs=new int[10];
        cs[0]='^';
        int familiar=0;
        boolean relevant=false,request=false,denied=false;
        int lastObject=-100,lastVerb=-100;
        for(int w=start;w<end;w++){
            if(REQUESTS.contains(words[w])){
                boolean auxiliary=words[w].equals("do") && w+1<end && DO_AUX_NEXT.contains(words[w+1]);
                if(!auxiliary){
                    if(negated(words,start,w))denied=true;
                    else lastVerb=w;
                }
            }
            if(OBJECTS.contains(words[w]))lastObject=w;
            relevant|=lastObject>=0;
            // Distant verbs can refer to an unrelated object such as an emailed receipt.
            request|=lastObject>=0 && lastVerb>=0 && Math.abs(lastObject-lastVerb)<=4;
            int i=(w-start)*9,base=i;
            Integer word=wordsByFeature.get("="+words[w]);
            if(word!=null){input[i++]=word;familiar++;}
            // Prefix/suffix fit in the same 10-code-point limit as the trained features.
            String token=words[w];
            int count=1;
            for(int offset=0;count<cs.length && offset<token.length();){
                int cp=token.codePointAt(offset);
                cs[count++]=cp;
                offset+=Character.charCount(cp);
            }
            if(count<cs.length)cs[count++]='$';
            for(int j=0;j+2<count;j++){
                int gram=gramsByFeature.get(Trigrams.pack(cs[j],cs[j+1],cs[j+2]));
                if(gram!=0)input[i++]=gram;
            }
            if(i==base)input[i]=1;
        }
        float[] logits;
        try(OnnxTensor ids=OnnxTensor.createTensor(env,LongBuffer.wrap(input),new long[]{1,40,9});
            OrtSession.Result out=session.run(Collections.singletonMap("indices",ids))){
            logits=((float[][])out.get(0).getValue())[0];
        }
        double score=sigmoid(logits[0]/temp);
        boolean enough=relevant && familiar>=2 && familiar*5>=end-start;
        boolean advice=denied && lastVerb<0 && rules.level==Level.INCONCLUSIVE;
        EnumSet<Cue> cues=EnumSet.noneOf(Cue.class);
        cues.addAll(rules.cues);
        if(enough && request && score>=low)for(int j=0;j<TAGS.length;j++)
            if(sigmoid(logits[j+1])>=.72)cues.add(TAGS[j]);
        boolean action=cues.contains(Cue.CREDENTIALS)||cues.contains(Cue.REMOTE_ACCESS)||cues.contains(Cue.PAYMENT);
        boolean reviewSignal=lastVerb>=0||rules.cues.contains(Cue.URGENCY)||rules.cues.contains(Cue.EMERGENCY)
                ||rules.cues.contains(Cue.ISOLATION)||rules.cues.contains(Cue.AUTHORITY)
                ||rules.cues.contains(Cue.JOB_FEE)||rules.cues.contains(Cue.LINK);
        Level l=Level.INCONCLUSIVE;
        if(!benign){
            if(enough && request && score>=high && action)l=Level.WARNING;
            else if((enough && !advice && reviewSignal && score>=low) || rules.level!=Level.INCONCLUSIVE)l=Level.REVIEW;
        }
        if(rules.level.compareTo(l)>0)l=rules.level;
        return new Score(new Finding(l,cues),score,version,enough);
    }
    /** Model vocabulary only: does not retain tokens from inspected text. */
    private static final class Trigrams {
        private long[] keys=new long[16];
        private int[] ids=new int[16];
        private int size;
        // Three disjoint 21-bit fields cover every Unicode code point without collisions.
        static long pack(int a,int b,int c){return ((long)a<<42)|((long)b<<21)|c;}
        private int slot(long key){
            long mixed=key^(key>>>33);
            mixed*=0xff51afd7ed558ccdL;
            mixed^=mixed>>>33;
            int mask=ids.length-1;
            int i=(int)mixed&mask;
            while(ids[i]!=0 && keys[i]!=key)i=(i+1)&mask;
            return i;
        }
        int get(long key){return ids[slot(key)];}
        void put(long key,int id){
            int i=slot(key);
            if(ids[i]==0){
                if(size>=ids.length/2){
                    long[] oldKeys=keys;
                    int[] oldIds=ids;
                    keys=new long[oldIds.length*2];
                    ids=new int[keys.length];
                    for(int j=0;j<oldIds.length;j++)if(oldIds[j]!=0){
                        int to=slot(oldKeys[j]);
                        keys[to]=oldKeys[j];
                        ids[to]=oldIds[j];
                    }
                    i=slot(key);
                }
                size++;
                keys[i]=key;
            }
            ids[i]=id; // vocabulary duplicates, if any, keep the last line as before
        }
    }
    public synchronized void close()throws OrtException{session.close();}
}
