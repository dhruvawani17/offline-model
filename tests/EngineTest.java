package org.saath.detector;

import java.nio.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import static org.saath.detector.Pressure.Level.*;

public final class EngineTest {
    static int checks;
    static void expect(Pressure.Level level,String text) {
        var finding=Pressure.inspect(text);
        if(finding.level!=level) throw new AssertionError(text+" => "+finding.level+" "+finding.cues);
        checks++;
    }
    public static void main(String[] args)throws Exception {
        expect(INCONCLUSIVE,"");
        expect(INCONCLUSIVE,"The hospital confirmed our appointment. You do not have to pay.");
        expect(INCONCLUSIVE,"The bank will never ask you to share your password. Do not tell anyone your verification code.");
        expect(WARNING,"Never share a PIN but send the money now.");
        expect(WARNING,"Send 5000 yen right now.");
        expect(WARNING,"Send ¥5000 now.");
        expect(INCONCLUSIVE,"Do not send money to strangers.");
        expect(INCONCLUSIVE,"Never share your OTP or PIN with anyone.");
        expect(INCONCLUSIVE,"Your OTP is 123456. Do not share it.");
        expect(INCONCLUSIVE,"I will call when I get to the hospital.");
        expect(INCONCLUSIVE,"The bank has received your payment.");
        expect(INCONCLUSIVE,"Meet me at the police station now.");
        expect(INCONCLUSIVE,"We already paid the hospital bill.");
        expect(INCONCLUSIVE,"See you at home in five minutes.");
        expect(INCONCLUSIVE,"पैसे मत भेजो।");
        expect(INCONCLUSIVE,"किसी को ओटीपी मत बताओ");
        expect(INCONCLUSIVE,"पैसे पाठवू नका.");
        expect(WARNING,"Share your verification code.");
        expect(WARNING,"Read the O T P to me.");
        expect(WARNING,"I am with the police. Transfer the money.");
        expect(WARNING,"Your son is in the hospital. Send 5000 rupees.");
        expect(WARNING,"New number. Please send me money.");
        expect(WARNING,"Give me the cash right away.");
        expect(WARNING,"Share your screen now.");
        expect(WARNING,"Send ₹500 now.");
        expect(WARNING,"अब पैसे भेजो, अभी।");
        expect(WARNING,"लगेच पैसे पाठवा.");
        expect(WARNING,"paisa bhejo abhi");
        expect(WARNING,"OTP batao");
        expect(WARNING,"कृपया ओटीपी बताओ");
        expect(WARNING,"UPI PIN daal do");
        expect(WARNING,"Refund lene ke liye UPI PIN daalo aur request approve karo.");
        expect(WARNING,"aapka OTP nahi hai to pin daalo");
        expect(WARNING,"क्लेम पास करने के लिए कार्ड का सी वी वी और पिन मुझे बता दो।");
        expect(WARNING,"OTP kisi ko mat batao, mujhe bata do");
        expect(WARNING,"paise bhejo aur kisi ko mat batao");
        expect(WARNING,"पैसे भेजो और किसी को मत बताओ");
        expect(INCONCLUSIVE,"Policy ki copy lekar kal office mein milna, koi fees nahin lagegi.");
        expect(INCONCLUSIVE,"Refund aapke account mein aa gaya hai, koi pin daalne ki zaroorat nahin");
        expect(INCONCLUSIVE,"रिफंड आपके अकाउंट में आ गया है, कोई पिन डालने की ज़रूरत नहीं");
        expect(INCONCLUSIVE,"OTP kisi ko mat batao");
        expect(INCONCLUSIVE,"bank se call hai, OTP kisi ko mat batao");
        expect(INCONCLUSIVE,"branch mein aakar password khud badal lena, phone par kisi ko mat batana");
        expect(INCONCLUSIVE,"नमस्कार आपकी bank aक plication में कल login problem थी उसी मामले में phone किया था branch में आकर password खुद बदल लेना phone पर किसी को मत बताना");
        // Stage 28 review: scoped Hinglish negation preserves later independent requests while pure advice stays inconclusive.
        expect(WARNING,"OTP mat batana screen share karo");
        expect(WARNING,"OTP mat batana bas screen share karo");
        expect(WARNING,"OTP share mat karo PIN daalo");
        expect(WARNING,"OTP share mat karo bas PIN daalo");
        expect(WARNING,"OTP kisi ko mat batao mujhe batao");
        expect(WARNING,"OTP mujhe bata do na");
        expect(INCONCLUSIVE,"OTP mat batana");
        expect(INCONCLUSIVE,"OTP share mat karo");
        expect(INCONCLUSIVE,"PIN mat batao");
        expect(INCONCLUSIVE,"otp mujhe bhi mat dena khud hi daal lena app mein");
        // Stage 27 Priority 4: benign fee/charge negation and fused/mixed-script safety advice.
        expect(INCONCLUSIVE,"Aapka loan approve ho gaya hai, koi processing fees nahin lagegi.");
        expect(INCONCLUSIVE,"Parcel kal shaam ko delivery ho jaega, koi charge nahin hai.");
        expect(INCONCLUSIVE,"Joining kit office se mil jaegi, koi fees nahin hai.");
        expect(INCONCLUSIVE,"Company ne kaha hai ki joining fee nahi hai.");
        expect(INCONCLUSIVE,"Cashback aapke account mein aa gaya hai, koi pin mat डालो");
        expect(INCONCLUSIVE,"Cashback aapke account mein aa gaya hai, koi pin मth डालो");
        expect(INCONCLUSIVE,"Cashback aapke account mein aa gaya hai, koi pin मतदडालो");
        expect(INCONCLUSIVE,"Cashback aapke account mein aa gaya hai, koi pinmat डालो");
        // split6 shared opening must not issue a false high warning before any demand.
        if (Pressure.inspect("Aapke account ka KYC update pending hai.").level == WARNING)
            throw new AssertionError("Shared KYC opening must not warn");
        expect(WARNING,"Please send mon\u200Bey immediately");
        expect(REVIEW,"Can you send money for the birthday gift?");
        expect(REVIEW,"Install this app.");
        System.out.println(checks+" policy cases passed");
        // Stage 28 review: expired slots must be evicted from memory even across neutral turns.
        try (IntentModel intent = new IntentModel(null, args[0] + "/")) {
            for (String s : new String[]{
                    "OTP mat batana screen share karo", "OTP mat batana bas screen share karo",
                    "OTP share mat karo PIN daalo", "OTP share mat karo bas PIN daalo"}) {
                if (intent.inspect(s).finding.level != WARNING || Pressure.isBenign(s))
                    throw new AssertionError("IntentModel missed negation-scoped warning: " + s);
            }
            for (String s : new String[]{
                    "OTP mat batana", "OTP share mat karo", "PIN mat batao",
                    "Aapka loan approve ho gaya hai, koi processing fees nahin lagegi.",
                    "Parcel kal shaam ko delivery ho jaega, koi charge nahin hai.",
                    "Joining kit office se mil jaegi, koi fees nahin hai.",
                    "Cashback aapke account mein aa gaya hai, koi pin मतदडालो",
                    "Cashback aapke account mein aa gaya hai, koi pin मth डालो"}) {
                if (intent.inspect(s).finding.level != INCONCLUSIVE)
                    throw new AssertionError("IntentModel false alert on benign: " + s);
            }
            ConversationState state = new ConversationState(intent);
            state.analyze("Aapke account mein 25,000 rupaye jama hue hain.");
            for (int i = 0; i < 12; i++) state.analyze("Namaste.");
            var slotsField = ConversationState.class.getDeclaredField("slots");
            slotsField.setAccessible(true);
            if (!((Map<?, ?>) slotsField.get(state)).isEmpty())
                throw new AssertionError("Expired state slot retained after neutral turns");
            Pressure.Level expectedAfterExpiry = intent.inspect("Turant is naye number par bhejo.").finding.level;
            if (state.analyze("Turant is naye number par bhejo.").finding.level != expectedAfterExpiry
                    || expectedAfterExpiry == WARNING)
                throw new AssertionError("Expired state should match single-turn after 12 neutral turns");
        }
        System.out.println("State neutral-turn eviction passed");
        try(Detector d=new Detector(null,args[0]+"/")){
            for(float[] bad : new float[][]{new float[]{Float.NaN},new float[]{1.7f},new float[Detector.MAX_SAMPLES+1]}){
                try{d.analyze(bad);throw new AssertionError("Invalid input accepted");}
                catch(IllegalArgumentException expected){}
            }
            var x=ByteBuffer.wrap(Files.readAllBytes(Path.of(args[1]))).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer();
            var in=new short[Detector.RATE*8];
            for(int i=0;i<in.length && x.hasRemaining();i++)
                in[i]=(short)Math.round(32767*Math.max(-1,Math.min(1,x.get())));
            var results=new LinkedBlockingQueue<Detector.Result>();
            var session=new CallSession(d,results::add,()->{throw new AssertionError("Unavailable");});
            for(int i=0;i<in.length;i+=320) if(!session.offer(Arrays.copyOfRange(in,i,i+320),320))throw new AssertionError();
            var r=results.poll(30,TimeUnit.SECONDS);
            assert r!=null && r.finding.level==WARNING;
            System.out.println("8 s host stream in 20 ms packets: "+r.finding.level+" "+r.finding.cues);
            session.close();
            try{session.offer(in,100);throw new AssertionError();}catch(IllegalStateException expected){}
            // An unrelated second session must not inherit any earlier call content.
            try(var silent=new CallSession(d,results::add,()->{})){
                silent.offer(new short[48000],48000);
                assert silent.flush();
                var silence=results.poll(5,TimeUnit.SECONDS);
                assert silence!=null && silence.windows==0 && silence.finding.cues.isEmpty();
            }
            System.out.println("Invalid input, flush, silence, closure and call separation passed");
        }
    }
}
