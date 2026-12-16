# Saath • A family safety pilot for Mumbai

**Working name, 15 December 2026.** This is a product proposal and a local practice exercise. No Android service, fraud detection model, bank integration or real emergency service is connected. Open [practice.html](practice.html) in a current browser and let two adults play both sides. All names and scenarios are fictional.

## The problem to own

A parent hears “Your daughter is in hospital. Pay now.” The parent has two jobs that can feel incompatible. Get help fast if the story is true. Keep money away from a stranger if it isn't. **Separate getting help from sending money.** The parent can act on a possible emergency immediately without accepting the caller's payment instructions. This works even if the caller is human and the voice is genuine.

Start with adult children living away from home and their parents. The person setting up the app may be tech-savvy. The person who has to find it under pressure is the design customer. Test a simple promise in their preferred language.

> Someone says your family needs money? End the call. Check with your family. Get help without paying the caller.

The hardest assumption is that someone under pressure will remember and open an app. Test that before building a classifier. The benchmark to beat is a free pinned contact, a backup number and a rehearsed callback plan. If those work equally well, distribute the drill and explore placing the intervention in a partner's payment flow.

## What the first minute should look like

1. **Before trouble.** Set up together. Each adult chooses a language and confirms a known callback number in person. Save a backup person independently. Practise once. Offer a large home-screen shortcut. The callback plan works even when the relative hasn't installed anything.
2. **During pressure.** Show “End the call and stop screen sharing. Don't pay or share a PIN or OTP.” Offer the saved number immediately. Never source it from the incoming call, a chat link or a new number provided by the caller. Immediate danger in India goes straight to **112**. Never wait for a reply to seek emergency help.
3. **Check the specific claim.** For example, “Someone asked Mum for money saying you're in hospital. Did you make this request?” Use a short category like hospital, police or new number. No amount, account, address, recording or pasted conversation needed. The other person can deny asking, ask for a callback, request help or decline to respond. No “approve payment” button.
4. **Interpret the result narrowly.** Display what the linked phone said about this request. Even a genuine reply does not authenticate the original caller, prove physical safety or establish who owns the payment account. If a hospital is involved, independently obtain the switchboard number from an official source. Do not use a number or QR supplied by the caller.
5. **If money moved.** Immediately call the bank using its official channel and report financial fraud to **1930**. Complete the report at **cybercrime.gov.in**. Preserve the transaction reference, time, messages and relevant screenshots privately. Do not promise a refund. Keep this path available without registration or payment.

See the [Indian emergency service](https://www.mha.gov.in/emergency-response-support-system-erss), [I4C reporting portal](https://mrm-ncrp.mha.gov.in/restoration/), [NCERT response guidance](https://ciet.ncert.gov.in/storage/app/public/files/17/Workshop_and_training_files/scse/day4_presentation.pdf#page=34), [I4C digital arrest advisory](https://cybercrime.gov.in/Webform/theme/resources/advisories/ADVISORYTAU-ADV-003DigitalArrest06.03.2025.pdf) and [FTC family emergency advice](https://consumer.ftc.gov/consumer-alerts/2023/03/scammers-use-ai-enhance-family-emergency-schemes).

| What went wrong | What the user sees or can do |
|---|---|
| No internet or notifications disabled | “Can't reach this phone.” Show known numbers now. Use a voice call if service exists or ask someone nearby for help. Never claim delivery without evidence. |
| No answer, expired request, invalid reply | “Still unconfirmed.” Call the backup contact. Silence means neither fraud nor danger. No green tick on timeout. |
| Genuine emergency or a request for help | Let the user contact emergency services at once. Independently contact the person or institution. Never send money to the original caller on this basis. |
| Relative's phone stolen, changed, shared or compromised | Treat the channel as uncertain. Use a second independent person. Revoke and pair again in person. Never silently transfer trust via phone number or account recovery. |
| Pressure from a family member | Both sides opt in. No family administrator, tracking, last-seen status or proof-of-reading. Allow local blocking, quiet exit and request limits. Explain that a sender may infer loss of contact. |
| There's no trusted relative available | Keep the standalone callback plan, emergency help, reporting and institution-verification guidance. Do not require three installs. |

## Market and technical decisions

| Existing capability or constraint | Implication for a small team |
|---|---|
| [Google](https://blog.google/intl/en-in/company-news/protecting-vulnerable-audiences-is-at-the-heart-of-ai-safety-efforts/) describes on-device Pixel scam warnings and a financial-app pilot in India. [Truecaller](https://support.truecaller.com/support/solutions/articles/81000419396-faq-family-protection) describes live family alerts and remote call termination. | Competing on broad caller identification or control alone is expensive. Prioritise a response people can practise across calls, messages and voice notes. |
| [FamVerify](https://www.famverify.co.uk/) advertises fresh signed replies. [Signet](https://f-droid.org/packages/dev.digitalgrease.signet/) offers rotating phrases. | The cryptography alone is no moat. Measure unassisted success in Hindi, Marathi, English and mixed-language households on inexpensive phones. Product listings establish feature overlap, not comparative effectiveness. |
| [Android audio rules](https://developer.android.com/media/platform/sharing-audio-input) limit voice-call capture. [CallScreeningService](https://developer.android.com/reference/android/telecom/CallScreeningService) receives call details for screening. | Don't promise the far end of arbitrary cellular or WhatsApp calls. Explore an OEM, carrier or owned calling experience later. No speakerphone, recording or Accessibility workaround. |
| [Android apps can hide overlays](https://developer.android.com/security/fraud-prevention/activities). [Google has piloted partner warnings](https://blog.google/security/android-expands-pilot-in-call-scam-protection-financial-apps/). | Offer a voluntary pause only. Never imply another app has been blocked. A real transaction hold needs the payment provider. [RBI's trusted-person draft](https://rbi.org.in/scripts/Bs_viewcontent.aspx?Id=5221) is worth tracking as a proposal, not a deployed entitlement or integration. |
| [Play restricts SMS access](https://support.google.com/googleplay/android-developer/answer/10208820). [FCM does not supply built-in E2EE](https://firebase.google.com/docs/cloud-messaging/encryption). | Skip automatic SMS. Keep manual callbacks. Distinguish offline guidance from networked verification. Explain the metadata cost of a relay before pairing. |

## Build order for one student

**Weeks 1–2 — Test behaviour.** Use the practice page with five consenting adult pairs. Ask the parent to find help unprompted from their own home screen after teaching the drill once. Read scripts aloud in the language they actually speak. Have local speakers review translations and screen-reader pronunciation. Test large type, weak eyesight, limited literacy, a shared phone and no data. Do not use surprise scares, clone anyone's voice or ask for real transactions. Revise until the two paths for “no answer” and “real emergency” are obvious.

**Weeks 3–4 — Android utility.** Kotlin and Jetpack Compose, localized string resources, one home-screen shortcut and a local callback card. Start with manual entry of two known numbers, no whole-address-book permission. Open the dialler for user confirmation in the real app. Verify on physical phones, including large font, TalkBack and restrictive battery settings. Keep the drill and reporting instructions offline. Skip accounts, ad SDKs, microphone, location, SMS, Accessibility and banking access.

**Weeks 5–8 — Two-device prototype with test identities.** Have a security engineer review the design and libraries before a live family deployment. Keep a local-only mode for households that want zero relay traffic.

- Pair in person with a one-time QR exchange and compare a short confirmation on both screens. Bind each local name and independently checked callback number to a specific public key. No shared family master secret. No accepting remote invitations during a crisis.
- Use [Android Keystore](https://developer.android.com/privacy-and-security/keystore) signing keys with per-reply system authentication where supported. Never collect biometrics. A device credential can be shared. Treat it as permission to use a device key. If unavailable, keep callback access and do not silently reduce assurance.
- Use a maintained, reviewed end-to-end encrypted messaging implementation. Authenticate both directions. Bind the version, both device identities, fresh random request ID, claim category, expiry and exact reply to the exchange using an unambiguous encoding. Reject unknown, revoked, late, duplicate, mismatched and replayed responses. Remember consumed requests across restarts. Do not design a new cipher or ship the browser demo as a protocol.
- Send only an opaque wake-up identifier over push. Retrieve encrypted envelopes via an authenticated relay with short expiry and deletion after pickup. Avoid content in logs, backups, analytics, crash reports and lock-screen previews. Minimize and document routing IDs, IP exposure, timing and retention. Never claim zero metadata. Do not upload raw calls, messages, contacts, GPS, voiceprints or biometric templates.
- Separate “sent”, “delivered” and “answered” internally. Show only what is known. Retry safely. Expire stale requests even after reconnect. Test delayed push, phone reboot, incorrect clocks, lost keys, denial of notifications, unsolicited prompts and consent withdrawal. Suspend linked replies after key change until independently re-paired.
- Before collecting live personal data, review applicable Indian privacy obligations with counsel, publish a clear deletion procedure and conduct independent security and misuse reviews. Start with adults only.

**Weeks 9–12 — Compare outcomes.** Run the [pilot](PILOT.md) with 25–50 households after correcting early hazards. Treat dates as planning estimates. If two-device security work is incomplete, use clearly labelled drills with fictional identities, never a live protection claim.

## Where AI earns its place

Start with a research track for a message or voice note the user explicitly shares. Test sharing on the source apps and phones first. Use a local rule baseline for urgency, secrecy, authority, requests for money and demands to keep a call open. Compare a compact multilingual classifier on the same held-out cases. For audio, evaluate an independent synthetic-speech classifier. A human scam can sound entirely natural. A synthetic voice can be legitimate. Neither outcome should suppress the family check.

[Interspeech research on Indic languages](https://www.isca-archive.org/interspeech_2025/chandra25b_interspeech.html) reports generalization problems on unseen languages. Use licensed or consented material, disjoint speakers, scripts and generators across splits, and held-out codecs, re-recordings, noise and code-switching. Start with adult actors and fictional cases. No automatic harvesting from family interactions. Delete working input after local processing. Keep consent for research separate.

- Score precision, recall, missed scams, false warnings per 100 legitimate samples and abstention by language and phone. Test difficult legitimate cases too. At an illustrative 1% scam rate, 90% recall and 5% false-positive rate produce about 9 correct alerts and 50 false ones per 1,000 items. Accuracy alone is misleading.
- Measure p95 warm inference separately from cold start, decoding, input duration and time to visible advice. Treat <20 MB for model weights, <300 MB peak app PSS and <150 ms per defined inference window as targets only. Record model input length, phone, chipset and OS. Measure thermal slowdown and battery against an idle baseline. Airplane mode tests local functions only.
- Show specific reasons and a next step, or “Couldn't assess this clip.” Never say “safe”, never use voice matching as authorization. Defer video pulse signals, lip sync, voiceprints and continuous monitoring until they improve outcomes beyond the simpler flow.

## Distribution and business tests

Start in two Mumbai housing societies and a college parent network. Offer a five-minute family drill in English, Hindi and Marathi. Ask the parent to teach the backup contact. Count people who actually complete setup and return for a drill, not invitations. The “3–5 invites” assumption needs evidence.

Keep the core check, fallback and fraud response free. Test whether a bank, credit society or employer will sponsor family onboarding. Bring an anonymized drill comparison and ask a bank fraud team for a sandbox study of an optional “Check with family” action before a risky transfer. The provider owns transaction controls. Share no family graph or private content. Measure legitimate payment disruption as well as avoided simulated loss. No claim of prevented rupees from drills.

The most credible advantage would be reproducible evidence of safer decisions, accessible local-language design and distribution partnerships. If families don't remember the app, put the intervention closer to the decision through a partner rather than adding more detection features.
