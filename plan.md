# Saath work plan

## 23 December 2026 · LID input validation

Host validation and asset integrity checks passed. Next verify on physical ARM hardware with ASR loaded and mixed speech. Include the untracked language assets, loader, test and checksum manifest together in the next authorized commit. Defer automatic switching until independent calibration.

## 22 December 2026 · Offline spoken language suggestions

Next verify the file and share UI on physical ARM phones, including manual language selection, a quiet tail, mixed Hindi-English and an unavailable model. Measure load time, p95 over 100 windows and peak memory alongside ASR. Keep language suggestions separate from automatic routing until calibrated on independent speakers and languages.

## 22 December 2026 · Audio file coverage

Host checks now cover the two-minute boundary. Next verify real Android decoding and visible results using synthetic 30, 120 and 121 second files, including missing and short duration tags. Require an explicit partial result for every discarded tail and no false cutoff on complete files. Keep release signing and physical-device qualification pending.

## 21 December 2026 · PLATFORM-002

App API 36 migration built locally. Next test the release splits and native loading on a 16 KB ARM64 device, verify API 26/29/30 compatibility and API 36 insets, navigation, permissions and call controls. Review ARM32 library alignment separately. Keep signing and distribution pending. Test file coverage at 30 and 121 seconds and check End call visibility on compact screens at large font.

## 20 December 2026 · Verdict and coverage integration

Next verify interrupted microphone input, route changes, permission loss and partial file coverage on Android devices. Require accurate coverage and visible retained warnings without carrying history to the next call. Complete target SDK migration and release artifact testing. Keep real-call accuracy and power claims pending independent field and physical-device measurements.

## 20 December 2026 · Local branch integration

BUILD-001 passed the real Mac regression run after adding the missing TextEngineTest dependency. API 37 consent and share smoke checks passed. Next verify API 26/29/30, migrate target SDK and benchmark the optional speech gate against baseline on physical phones before enabling it. Require equal or better warning coverage, no increase in benign interruptions and measured energy benefit.

## 20 December 2026 · Android compatibility

AND-001 passed build, lint and independent static review. UX-001 consent and denial feedback implemented. Next test launcher and dialer on API 26/29/30, plus lock, app switch and denied microphone without silent restart. Only API 37 system images installed here. Prioritize BUILD-001 Mac regression runner next while older device checks are pending, then PLATFORM-002 SDK migration. Hold release pending runtime evidence.

## Autonomous discovery

Daily at 09:00 local time, follow [the discovery cycle](DOT-CEO.md) in the scheduled Codex thread. Check active work before editing. Rank evidence-backed opportunities, implement the highest-value feasible improvement, test it and record any remaining blockers. Start with open release blockers.

## Dot implementation handoff · 19 December 2026

Use [DOT-CEO.md](DOT-CEO.md) for ownership and review. Start with AND-001, UX-001 and QA-001. Require evidence from a separate reviewer for independent acceptance. Record unavailable staffing, devices and datasets as pending. No release authorization is implied.

## Consumer launch and background reliability · 19 December 2026

Use the [product specification](MARKET-READY.md) for release scope. First fix API compatibility, target API 36 or higher and separate checker and phone permissions. Then validate localized coverage states, interruption handling and event-driven screening. Qualify partner audio separately. Measure idle and call energy against matched controls on physical older phones before advertising battery performance. Require the specified safety, accessibility and rollback gates before rollout.

## All-branch release review · 19 December 2026

Follow the [prioritized audit](REPO-AUDIT.md). Hold the reliability merge for zero app lint errors, API 26/29 launch checks and a reproducible Mac test runner. Investigate the Hindi emergency fixture against English without tuning on the holdout. Require a verified partner audio route and sustained physical-phone evidence before claiming automatic SIM support. Keep VAD experimental and voice verdicts disabled pending independent validation against the linked gates.

## Offline reliability build · 19 December 2026

Debug install passed on API 37. Next verify offline launch and microphone consent on an older physical phone. Installation alone cannot establish detection quality.

## Model candidate decision · 19 December 2026

Use the [model runtime candidate matrix](benchmark/model-runtime-candidates.md). Test one-thread text inference first on Android, then compare no-spin with two threads; do not combine host percentages. Keep the latency-favorable speech default and existing warning gates until handset evidence supports a different configuration. Keep the synthetic conversation-state challenger out of production until it improves timely recall on fresh, consented Hindi/Hinglish audio without adding unacceptable benign interruptions.

## Benchmark-first release priority · 19 December 2026

Do not add unrelated features. Prioritize visible warnings within five seconds of an independent cue and before the harm deadline; keep all misses in the denominator and track interruptions on benign calls. Diagnose dropped analysis windows and worker delay before changing the model or adding earlier alerts. Performance-only patches must keep detection outputs equivalent on controlled fixtures. The standard call worker still waits for its first eight seconds of audio; a faster text stage cannot close that coverage gap. Assess a shorter first decision window only as a separate experiment with independent benign and risky examples and comparable cue-to-warning timing before changing defaults.

Use the [paired protocol](BENCHMARK.md) and [efficiency run sheet](benchmark/efficiency-run-sheet.md). First confirm the native comparator and authorized equivalent audio route, then run a consented, independent Hindi/Hinglish pilot on hardware. Publish a Google comparison only after appropriately powered holdout results agree on timely recall and false interruptions. Treat faster host code, smaller files, successful builds, and lower allocations as engineering evidence only, not a device-level or comparative claim.

## Saath Talk in-call pilot · 19 December 2026

- Make local Wi-Fi calling the first built-in-style experience: a legible call header, clear connection confirmation and consent, separately reported microphone and protection state, one persistent warning, and an always reachable End call. Report no alert only for speech actually checked; do not show caller as verified or safe.
- Verify [Talk device QA](talk/QA.md) on two consented Android phones first. Exercise start, refuse, mismatch, Wi-Fi loss, microphone permission loss, audio routes, rapid hang-up/redial, backgrounding, lock, TalkBack and large font, then sustained latency, coverage and energy. This is a separate prototype from the standard scanner and never receives a third-party SIM call.
- The [paired study](BENCHMARK.md) remains the release evidence gate for comparing Google. Do not substitute a successful Talk build, host state test, or local-LAN call for matched carrier-route evidence.

## In-call protection and efficiency · 19 December 2026

1. **Standard Android:** Improve the consented foreground speakerphone experience and keep text and audio-file checks available without permissions unrelated to the chosen action. Treat silent or unavailable audio as incomplete, not safe. No standard install analyzes third-party cellular-call speech.
2. **Built-in feel on an authorized audio path:** Validate Saath Talk or a partner VoIP SDK with its own remote PCM, a persistent listening indicator, one actionable warning, a fast local stop and ordinary in-call controls. Verify both directions on two phones, including hold, route changes and disconnect. Do not advertise carrier-call speech coverage.
3. **Native carrier-call pilot:** Pursue only an authorized OEM/system integration and equivalent supported test routes. Android's [audio-sharing documentation](https://developer.android.com/media/platform/sharing-audio-input#voice-call) distinguishes privileged access from ordinary apps; the dialer or screening role alone does not give remote speech. Compare against [Google Phone Scam Detection](https://support.google.com/phoneapp/answer/15654065?hl=en-IN) on an eligible Pixel/SIM with the feature enabled. Confirm eligibility on the device rather than assuming a model name or locale is enough.
4. **Prove improvement on equal inputs:** Freeze the [paired protocol](BENCHMARK.md). Report visible warning time from the independently marked cue, timely recall including misses, false interruptions, capture loss and queue delays, cold/warm startup, memory and energy under the same authorized route and conditions. Report exact allocation savings separately. Do not infer lower device memory, battery, latency or higher recall from host buffer counts alone.

## Interface, honest coverage and interruption handling · 19 December 2026

- Run the [visual and insets check](ANDROID-QA.md#visual-and-insets-check) from the actual launcher. Test compact portrait and landscape, enlarged type, keyboard, TalkBack and Android 15 gesture/three-button layouts.
- Use the [device QA checklist](ANDROID-QA.md#interrupted-and-incomplete-checks) to check the speakerphone badge against actual mic start, cancel during warm-up, Home/lock behavior, and no automatic restart. Host tests exercise the polling loop but do not establish device behavior.
- Verify plain-text, voice-note and file-provider flows on an Android 8–9 phone and a current device. Confirm long, silent and low-evidence recordings never give an all-clear or claim unexamined audio was checked.
- Use the [field-quality report](benchmark/FIELD-QUALITY.md) to surface observations missing by case class and device/language/route before drawing conclusions. Keep false-alert uncertainty and unmatched or unrun comparators explicit. No detector tuning until independently reviewed observations are available.

## Privacy-first ongoing work · 19 December 2026

- Before claims about a phone maker’s privacy behavior or old-phone support, run the [device QA matrix](ANDROID-QA.md), including real Android 8–9 hardware and dedicated Android 12+ backup/migration tests with fictional data. Verify large-font and TalkBack speech-language selection.
- Optional ARM32 and ARM64 APKs save native-runtime space only; the universal build remains the default and the model payloads do not change. Profile device memory and thermal behavior separately before claiming performance gains.
- Investigate the [benign safety-advice false-warning finding](benchmark/BENIGN-ADVICE.md) on a frozen, independent Hindi/Hinglish/English sample before changing policy. Preserve risky-case recall and warning timing; keep voice-clone verdicts off by default.

## Privacy and usability verification · 19 December 2026

- Use the [physical-device checklist](ANDROID-QA.md) to check TalkBack, large text, backgrounding, rotation and the locked-screen notification path. Prioritize a real ARM32 Android 8–9 phone before an older-device support claim.
- Use [the Linux text regression](README.md#host-and-device-qa) after detector edits. Keep detector policy changes and field-performance claims separate from the 19 December UX and privacy work. Do not enable voice authenticity warnings without independent matched evaluation.

## Standard app reliability and field validation · 19 December 2026

- Install the standard APK on physical Android 8–9 ARM32 and ARM64 phones, in airplane mode. Exercise paste/share, signed-pack import, local audio and speakerphone listening; confirm startup, time to first decision, zero network permission, memory under sustained use and behavior when the microphone stops.
- With TalkBack enabled, verify the speakerphone announces a new warning, keeps that warning after a coverage gap, and distinguishes interrupted, incomplete and no-clear-speech checks from a completed check with no alert. No alert proves neither safety nor full coverage.
- Run the [Saath-only field protocol](benchmark/FIELD-QUALITY.md) on consented, independently adjudicated Hindi and Hinglish calls. Freeze cohorts, speakers, campaigns and timing before scoring. Audit unavailable and late outcomes, false interruptions and subgroup coverage before changing warning thresholds. Keep voice-clone verdicts disabled.

## First priority · protection during incoming calls

### Genuine-call evaluation · 19 December 2026

**Voice release blocker.** Hindi Lite flagged 9/47 scorable public human excerpts and abstained on one. Keep clone verdicts disabled. Investigate channel effects on separate development data, then freeze the threshold before a new paired evaluation. Do not tune on the 48 scored controls. Also profile Hindi cold-start outliers separately from throughput.

Keep the Hindi Lite APK frozen for field evaluation. Acquire written rights covering local fraud and voice-authenticity evaluation for product development before importing any private calls. No accounts, data agreements or commercial licenses were obtained in this review. Seek independently adjudicated scam and legitimate SIM calls in Hindi and Hinglish and consented human/clone pairs with matched channel conditions. Record language, call-level fraud label, voice origin, generator family and first actionable cue independently. A genuine human may run a scam, and a synthetic voice may be benign.

Split by speaker, campaign, source and generator before inference. Keep unseen recordings outside the repository and test APK. Measure per-call confusion matrices, false interruptions per legitimate hour, clone detection and abstentions, plus median and p95 cue-to-warning delay. Count misses in five-second recall. Report language and device strata separately. Require no new benign warnings versus a paired baseline and establish uncertainty before making field claims. Retire [the 48 public speech controls](ml/controls30.py) to regression after first scoring. They cannot substitute for either call class.

### First warning within five seconds

**Hindi Lite · 19 December 2026.** Keep the [single-recognizer experiment](aosp/README.md#hindi-lite-memory-and-coverage-test) opt-in. Require every cold and warm run below 300 MB sampled PSS on actual 32-bit and 64-bit Android 8–9 phones. No physical phone was attached. Repeat with a 30-minute workload, measure per-block backlog, first warning from the cue, 60-second recognition resets and terminal partial blocks. Confirm no loss across hold, disconnect and model expiry. Include synthetic negatives with delayed negation, consented unseen conversations and matched voice clones. Compare both REVIEW and WARNING against the full path. Lite omits translation and REVIEW, so fewer prompts alone cannot show higher accuracy. Retain full multilingual defaults pending these checks.

**19 December 2026 decision.** Keep [400 ms Hindi/Hinglish streaming](aosp/README.md#incremental-hindi-and-hinglish) in the debug system build only. Concurrent recognition exceeded the memory target and skipped full windows. Next compare a smaller shared encoder with the current dual-model setup on identical paired calls. Require zero capture gaps, p95 processing below 400 ms per chunk, PSS below 300 MB, and measure cue-to-warning recall including misses at five seconds. Test 60-second stream resets, cross-boundary requests, overlapping speech, negation and stale context. Explicitly count dropped incremental chunks and missed full windows separately. Preserve the existing default until paired, unseen Hindi/Hinglish tests support better recall without more benign interruptions.

Keep the four-second preview behind the system research flag. Measure time from answer, start of the risky turn and first actionable cue separately. The next candidate must handle late turns and negation without delaying the regular stream. Require paired, speaker-disjoint tests on consented genuine Hindi and Hinglish scam and legitimate calls, matched real and cloned voices, cold starts and older phones. Report misses in the deadline denominator, any alerts and strong warnings separately, and confidence intervals for paired changes in recall and false alarms. Reject a speed gain that costs accuracy or adds false alerts. Keep scam timing independent of voice authenticity.

### Saath System · next hardware milestone

The [64-second emulator regression](results.md#system-streaming-optimization--17-december-2026) met the four-second processing budget. Keep the single-thread pipelined configuration experimental. Repeat on physical Android 8–9 ARM32 and ARM64 phones for 30 minutes with zero skips and p95 below four seconds. Measure cold start, first warning relative to the first harmful cue, queue delay, thermal throttling, battery and peak memory. Compare shortened Whisper padding against defaults on unseen Hinglish, Hindi, English and other Indian languages before wider adoption. Test shorter first windows separately for missed context.

Build the [system integration](aosp/README.md) on a 64-bit Linux AOSP workstation with a supported ARM phone target and vendor radio/audio files. This Mac lacks the required build environment and disk space. Confirm the privileged grant, remote-only SIM audio, stop behavior and unavailable states on physical hardware. Start with consented scripted calls, then separate unseen human and cloned speakers across Indian languages, carriers and codecs. Measure false warnings per benign hour and first alert relative to the harmful request. Keep public voice alerts off.

### Without manufacturer access

**17 December 2026 progress.** [Saath Talk](talk/README.md) now passes the single-emulator encrypted speech regression. Next require two physical phones on isolated Wi-Fi, including API 26–28 and 32-bit ARM. Test both directions, refused confirmation, mismatched codes, Wi-Fi loss, microphone revocation, audio focus, disconnect and repeated calls. Verify network destinations independently, audit the custom TLS trust manager and measure end-to-end latency, memory and battery under sustained use before a partner pilot.

Prototype a consented Saath-to-Saath call over a local network with direct encrypted media. Feed decoded remote samples to [CallSession](SDK.md) automatically after answer. Keep the offline dialer free of network permissions by separating transport into a test host. Verify no audio persistence, no off-network traffic, buffer cleanup at hang-up and warning timing on Android 8/9 hardware. Measure skipped windows and p95 processing against the four-second step. Separately compare genuine and cloned speakers after telephony compression on held-out speakers and generators. Keep authenticity warnings disabled pending validation. This experiment covers calls made through the host only.

The [default phone prototype](DIALER_DEMO.md) now checks incoming caller metadata automatically. Keep the demo on test devices. Before a pilot, verify fresh setup and role removal on API 26/28 and 29+, 32-bit ARM and low-memory phones. Require reliable ringing and answer/decline with screen locked, notifications restricted, dual SIM, Bluetooth, call waiting and process death. Verify emergency handoff in a controlled telecom test environment. Test optional silencing independently and measure false matches, including country codes and withheld numbers. Add accessible contacts, recent calls and missed-call handling before daily use. Require verified remote audio on handset and Bluetooth before claiming speech coverage. Keep clone detection gated on independent validation.

Start on answer and end on disconnect in an authorized calling app. Feed remote audio and video frames to separate local scam, cloned speech and manipulated video checks. Pursue OEM integration for cellular calls. Show unavailable channels explicitly. Keep messages and shared files secondary.

Before enabling alerts, verify capture and cleanup across speaker, handset and Bluetooth routes. Measure first warning before harmful requests, missed windows, false alarms per benign hour and time to alert on consented unseen real calls. Evaluate voice and video separately against genuine and manipulated media on older hardware. Manual foreground listening is an interim experiment.

Updated 19 December 2026 · [Measured results](results.md) · [Pilot protocol](PILOT.md) · [SDK](SDK.md)

**Next decision** — Stage 28 kept bounded multi-turn text state experimental: on 31 paired synthetic scripts it raised risky cue high warnings from 28/31 (single) and 30/31 (history) to 31/31 without adding benign alerts versus single, while changing only three prefixes and adding 1.0233 model calls per prefix (host text p95 2.34 ms). The next local test is residual benign fee/charge negation and fused or misrecognized safety-advice failures before repeating on unseen phrasings and ASR transcripts. [Stage 27](results.md#stage-27--17-december-2026) rejected streaming ASR adoption (~70.9 MB added, still missed/false-alerted on offsets and voices). The Stage 26 lean path, four-second step, disabled voice alerts and Stage 27 policy fixes remain. [Comparison with Google](BENCHMARK.md) remains unmeasured.

## What the Singapore project changes

[DeepMind and GovTech](https://deepmind.google/blog/on-device-ai-scam-detection-mddi/) fine-tuned a small Gemma model on local scam conversations and described a consent-based rollout. [GovTech’s AntiScam Pango beta](https://www.tech.gov.sg/media/govtech-launches-antiscam-pango-beta-to-help-users-spot-suspicious-scam-messages-/) focuses on messaging. For Saath, use local language, institutions and changes of intent over multiple turns as the training unit. Keep [Google’s Pixel call detector](https://blog.google/security/new-ai-powered-scam-detection-features/) as the live-call comparator.

- **Build paired Indian conversations.** Match a benign and risky continuation to the same opening. Prioritise UPI collect requests, refunds, KYC, digital arrest, parcel fraud, emergency transfers, job deposits and investment pitches. Include normal bank advisories, legitimate family urgency and completed payments. Use reviewers fluent in the relevant dialect. Keep related pairs together in one split.
- **Train on transitions.** Mark the first coercive request and the time at which money or credentials would be exposed. Score every prefix without access to future speech. Include innocuous openings and turns that reverse an earlier instruction. Preserve natural Hinglish, Roman Hindi and ASR errors. Hold out campaigns, speakers and later dates.
- **Test added model complexity against the current detector.** Compare single-turn predictions, the existing bounded history and a compact model of recent requests, refusals and intent changes. Try an offline teacher for ambiguous training examples only if licensed data and hardware permit. Deploy a larger model only if its measured improvement justifies latency, memory and battery costs. Do not upload conversations.
- **Roll out in stages.** Start with consented offline clips, then authorised live host audio, then the family pilot. Show a short reason for a warning and an independent verification action. Record aggregate errors by tactic and language. Keep private audio and transcripts out of feedback and analytics.

## Review of the pasted model proposal · 17 December 2026

The proposal is useful as a candidate inventory. It does not establish the stated model sizes, Android latency or field accuracy. Keep the current compact classifier and ASR packs as the universal path. Test additions one at a time behind capability checks.

- **High priority experiment** — add a small streaming VAD in a separate branch. Measure speech recall, missed short utterances, ASR CPU, battery and end-to-end warnings. A VAD may reduce silence work, but it cannot be allowed to discard quiet speech or the first fraud cue. Silero VAD's upstream model and licence must be pinned before inclusion.
- **High priority research** — use AI4Bharat IndicBERT as a teacher candidate for a distilled semantic classifier. The upstream repository states MIT licensing for its models and code. Train only on cleared data, export an Android-compatible model, and compare against the current character model on campaign-, speaker- and time-held-out Hinglish and native-script data. The 5–15 MB size in the proposal is a target, not a measured result.
- **Useful but small** — use IndicLID resources to build a compact language and script router for native and Romanized text. Its published system supports 22 Indian languages and 47 classes, while the full model is too large for the universal path. Do not insert language ID before ASR until routing errors are measured.
- **Reuse before migrating** — Sherpa-ONNX already powers the repository's ASR path. Benchmark its VAD, streaming ASR and speaker APIs against the current integration. A wholesale runtime migration is not justified by feature overlap alone.
- **Separate safety track** — speaker verification can support an opt-in family check. It is evidence about similarity to an enrolled device profile, never proof that a caller is genuine. Keep it out of the core warning score until spoof, replay, consent, revocation and cross-device tests pass.
- **Do later** — C2PA is useful for supplied images or videos when a valid manifest exists. Missing credentials are unknown, not evidence of manipulation. Video and voice deepfake models remain disabled until independent telephone-noise tests improve on the Stage 23 human false-alert results.
- **Optional Android enhancement** — Gemini Nano through ML Kit Decisions or Prompt APIs may provide bounded semantic checks on supported foreground devices. The Decisions API is an alpha and has availability, size, busy and quota failure modes. It is not suitable as the always-on detector or as the only offline path. It must be an optional comparison arm with a deterministic fallback, additional terms review and device capability logs. Do not add a cloud fallback to core scam detection.

The proposed architecture therefore becomes a measured cascade. VAD and the existing Nano classifier run first, cleared local ASR supplies text, rules and bounded conversation state produce the safety decision, and an optional semantic model or Gemini Nano is evaluated only for uncertain cases. Do not load every specialist model into memory simultaneously.

## Older-phone Voice Shield

The proposal is feasible as a capability tier. It cannot make a normal Play Store app capture both sides of a cellular call. Android gives the active call the audio and reserves call capture for an accessibility service or privileged pre-installed app. [Android's audio-input rules](https://developer.android.com/media/platform/sharing-audio-input) confirm that limitation. The model can run on an older phone, while the audio source remains the gating dependency.

- **Universal mode** — Run the compact scam model, rules, local ASR pack and a small VAD on Android 8+ devices that meet the measured CPU and memory floor. Use it for imported voice notes, shared media and host-supplied VoIP audio.
- **Speakerphone mode** — With a clear user action and microphone consent, analyze the loudspeaker through the phone microphone. Train and test a separate acoustic condition with echo, room noise and telephone codec artifacts. State that the other side may be incomplete. Do not claim cellular-call equivalence.
- **Integrated-call mode** — Offer the SDK to an authorized VoIP host, OEM or privileged dialer. The host supplies the remote PCM stream. This is the path for continuous old-phone call protection.
- **Voice-note mode** — Make Share to Saath a first-class flow for WhatsApp, Telegram and recorded media. Scan locally without special call privileges.
- **Family voice profile** — Later, enroll a consented profile locally and compare similarity as one signal. Report mismatch or unavailable evidence. Never report that a voice is genuine, and never let a match suppress a fraud warning.

Do not ship the existing AASIST detector as an AI-cloned-voice verdict. Stage 23 showed human false alerts and cross-generator failures. Train a small Indian telephone-condition voice student only after acquiring matched human, replay, cloned and codec data with rights. Keep the output as uncertain synthetic-voice evidence and fuse it with the conversation risk.

LiteRT is a candidate runtime for a future custom model because Android documents CPU and GPU execution and Play-services delivery. [LiteRT documentation](https://developer.android.com/ai/custom) does not prove that a proposed 2–8 MB Voice Mini exists. Benchmark ONNX Runtime and LiteRT on the same model before changing the current runtime.

## Contact impersonation and family verification

[Android fake call detection](https://blog.google/security/android-fake-call-detection/) checks whether a familiar number matches an outgoing call on the contact’s device. Give Saath three separate questions. Did a paired device initiate this call? Did the relative independently confirm this particular request? Does the conversation contain coercion or a dangerous demand? A positive answer to the first question must never suppress a scam warning.

- **Standalone app first.** Prototype a user-initiated family check for calls from a new number or an alleged hospital, police officer or relative. Offer a callback through an independently saved contact. Show “Could not verify” when a check is unavailable. Keep local detection running without connectivity.
- **Optional paired devices.** Design an Android and iOS compatible confirmation flow with explicit enrolment, fresh signed challenges, expiry, replay protection and revocation. Ask whether the relative made the request. Keep raw audio, transcripts, location and financial details local. Remote confirmation requires connectivity. A response is never permission to pay.
- **Integrated hosts only.** Evaluate automatic call-origin checks when an authorised dialer or VoIP partner can bind both ends to the same call. Do not infer origin from an active phone call alone or assume access to Google’s RCS signals. A missing signal is inconclusive. Test [contact impersonation separately](BENCHMARK.md#contact-impersonation-track).

## Work in order

| Priority | Status | Work | Evidence needed to move on |
|---|---|---|---|
| 1 | Blocked on rights | Obtain real Indian scam and legitimate recordings. Start with Hinglish, Hindi, Marathi and Indian English. | Training and evaluation rights recorded separately, verified labels and isolated holdout. See the [source review](results.md#recording-sources-reviewed). |
| 2 | Complete — rejected | Evaluate incremental ASR against the Stage 26 lean path across cue offsets and independent voices. | Rejected adoption: added ~70.9 MB; stable streaming still had 10/40 benign reviews on offsets, 12/40 on voices, 3/40 false highs on voices and 5/40 timely recall on both suites. See [Stage 27](results.md#stage-27--17-december-2026). |
| 3 | Complete — experimental only | Evaluate bounded structured multi-turn state for requests, refusals, reversals and intent changes against current single-window/Context behavior. | On 31 paired synthetic scripts, risky cue high warnings rose 28/31 single / 30/31 history to 31/31, benign alerts matched single (17/31 scripts, 1/31 high), and host text p95 was 2.34 ms. Gain was three prefixes in one category; keep experimental. See [Stage 28](results.md#stage-28--17-december-2026). |
| 4 | Next detection test | Clear residual benign fee/charge negation reviews and fused-token safety-advice false warnings exposed by Stage 27 new topics. | Clear benign reviews without losing high warnings on regression and new-topic clips; repeat on unseen phrasings and voices. |
| 5 | Needs hardware | Verify the Android app and embeddable detector on 4–6 GB phones in airplane mode. | Reproducible latency, memory, battery and privacy checks on named devices. |
| 6 | After validation | Run an opt-in Mumbai pilot with 25–50 families. | Track setup, retention, safe verification, missed incidents and alert fatigue. Review failures before expansion. |

**Android Studio status** — `local.properties` now points to the installed Android Studio SDK at `/Users/dhruvawani17/Library/Android/sdk`; this keeps Gradle sync local and avoids the stale missing `.local-build/sdk` path. The repository builds its debug APK, instrumentation APK and release AAR with the cached Gradle wrapper. A connected `adb` device or emulator is still required to verify UI, Android runtime, memory, battery and speakerphone capture. The next device test should use a named Android 8+ phone or emulator, install the debug APK, run the instrumentation benchmark in airplane mode, and record model, API level, RAM, pack, latency, peak PSS, battery and thermal results. Speakerphone Voice Shield requires a real microphone and loudspeaker test on hardware.

## Real-call experiment

1. **Acquire** through a consenting community, bank or fraud-response partner and a legitimate support provider. Record the source, permitted purposes, consent or other documented authority, commercial rights, retention and deletion rules. Require separate permission for model distribution. Exclude uncertain recordings. Keep private evidence outside Git.
2. **Label** with two independent reviewers and adjudicate disagreements. Verify fraud outcomes separately from the speech. Keep ambiguous cases separate. Include legitimate OTP safety advice, courier codes, bank callbacks, hospital bills, family emergencies and completed transfers. Match acquisition channels, languages, noise and codecs across classes.
3. **Split before training** by call, speaker, household, campaign and near-duplicate script. Keep clips and codec variants together. Reserve a later collection or separate provider for a second test. Target at least 100 scam and 300 legitimate calls in the untouched first test. Expand thin language groups before claiming coverage.
4. **Improve Hinglish** using train-only errors in Roman Hindi, Devanagari and code switching. Compare reference transcripts with local ASR to isolate recognition errors. Test urgency plus demanded action, quoted advice, negation, and threats after benign openings. Tune review and warning thresholds only on validation data.
5. **Freeze and evaluate** the speech pack, policy, model hash and cutoffs. Compare on identical audio. Start with the [local field audit](ml/README.md) for excerpts. Extend the existing synthetic stream replay to consented full calls with realistic pacing and independently annotated deadlines. Count each call once. Track abstentions, late warnings, missed scams, false reviews and false warnings by language and source. Report uncertainty clustered by caller or campaign.
6. **Decide** using predeclared targets. Retire any test used to revise the detector into the regression suite. Never treat inconclusive as proof of safety. Never infer field precision from an artificially balanced test alone.

## Proposed release targets

- Aim for ≥95% timely high-warning recall overall, ≥90% recall per supported language, ≥98% high-warning precision at the pilot prevalence and ≤1% of legitimate calls alerted. Show counts and confidence intervals. A small pilot alone cannot establish these rates.
- Measure word error rate by language, targeting ≤12%, and separately score retention of amounts, negation, payment demands and Hindi–English switches. Report cold and warm runs.
- Target <150 ms p95 **text inference** and <300 MB peak memory on the test phone. Measure speech processing time, sustained real-time operation, battery drain and thermals separately. Track each model and pack against the original 20 MB goal.
- Keep audio, transcripts, family data and inference on device. Verify permissions, network isolation, no sensitive logs, consent, deletion, signed offline packs and rollback. Use permitted audio sources only. Document which features require dialer, bank or OEM integration.

## Later milestones

- **Language coverage** — Validate English, Hindi, Marathi, Bengali, Tamil, Gujarati, Telugu, Kannada, Malayalam and Hinglish. Add Urdu, Odia, Punjabi and Assamese, then cover the remaining scheduled languages. Track ASR, scam detection and field evidence separately for each.
- **Family verification** — Prototype opt-in paired devices, fresh signed challenges, biometric confirmation and revocation. Treat an unanswered check as unknown. Keep location optional and local. Document offline limitations before testing any encrypted transport.
- **Voice and video** — Collect matched human and synthetic speech, hold out speakers and generators, test telephony degradation and short clips. Require ≤1% human false alarms before enabling voice alerts. Evaluate consented voice matching, lip sync and video manipulation separately. Test combined scores against text alone and allow abstention.
- **Distribution** — Keep the app and SDK aligned. Evaluate bank-controlled transfer pauses, OEM call access and signed updates with partners. Compare with supported Google protections on identical consented tasks and report differences in coverage. Pursue wider deployment and funding using measured pilot outcomes.

## How to keep this current

Before each experiment, add its question, baseline, data split, success criteria and status here. After the run, append a dated entry to [results.md](results.md), link its evidence and update the next decision here. Keep rejected approaches and blockers visible. Record aggregate counts only for private data.

## Stage 25 · 17 December 2026 · Local run complete, head-to-head pending

**Benchmark question** — Can the detector warn before a harmful action on a mixed-language call while leaving a legitimate call with the same opening alone? Compare with the eligible Google Phone in-call feature. Keep message protection, number reputation, call screening and voice authenticity in separate tests.

- **Primary** — High warning after the first actionable cue and before a pre-labelled harm deadline. Compare paired differences in timely warnings on scams and any interruptions on legitimate calls. Report early alerts separately. Count missed deadlines and abstentions as failures. Reviews never count as high warnings.
- **Proposed bar** — At least 95% timely warnings overall, 90% per language, ≤1% legitimate calls interrupted including reviews, ≤0.1% false high warnings, p95 delay ≤5 seconds from cue and no dropped windows. Require a positive lower confidence bound on the paired warning advantage over Google and a false-interruption increase bounded above by 0.25 percentage points. Never count unavailable features as losses. These are aspirational Saath targets.
- **Development test** — Compare Stage 22 Lab to a character model trained with ordinary speech and additional disclosure requests. Require all 106 regression detections and 68 high warnings, fewer reviews on previous speech controls, and no lost timely warnings or extra benign alerts on a new synthetic suite. Freeze before scoring. Use the same local Hinglish pack and 8-second windows every 4 seconds. Keep experiments out of release builds.
- **Head-to-head** — Blocked pending an eligible device, authorised equivalent input and approved real calls. Record hardware, configuration, matched outcomes and exclusions before making a comparative claim.

## Stage 26 · 17 December 2026 · Host profile complete

**Question** — How much time goes to speech recognition, the optional synthetic-voice diagnostic and intent classification? Does reducing the audio wait help without losing warnings?

1. Use the same frozen Stage 25 model and signed Hinglish pack on the 20 retired scripts. Alternate the order of the original and scam-only paths per script, using the same 8 s samples ending 4 s after the second turn starts. Require identical transcript, level, cues, evidence and risk on every pair. Record p50, p95 and the paired difference. Keep the diagnostic available for research.
2. Compare a window ending after 3 s of the second turn with one after 4 s. Evaluate the first opportunity only. Keep the current schedule if a high warning is lost, a benign alert is added or processing exceeds the proposed step. Require p95 estimated cue-to-warning ≤5 s. Neither run is an unseen call test.
3. Confirm app and SDK compatibility, preserve local-only processing, and write observed failures and remaining work to [results.md](results.md).

## Stage 27 · 17 December 2026 · Complete — streaming rejected

**Question** — Can a stateful streaming encoder preserve requests, amounts and negation and warn within five seconds across cue offsets and voices better than the Stage 26 lean path? The pinned Apache-2.0 Zipformer2 CTC model was streamed in 100 ms chunks with greedy decoding, reset per call and raw/stable (`K=4`, 400 ms) scoring. Offline used one Stage 26 lean 8 s window. All 180 fixtures were local synthetic TTS scripts; no real calls, Android device or Google comparison was measured.

**Outcome** — Rejected adoption. On the 20 reused scripts, offline caught 10/10 high warnings with 0/10 benign alerts and 5/10 timely; stream stable caught 9/10 (missed `bank-1`) and 0/10 benign alerts with 9/10 timely. On 80 cue-offset clips, offline caught 35/40 vs stable 38/40, but stable timely recall was 5/40 with 10/40 benign reviews and 3/40 false highs. On 80 four-voice clips, offline caught 15/40 high vs stable 26/40, with 12/40 benign reviews and 3/40 false highs, and only 5/40 timely. Final stream transcripts matched 0/20 offline transcripts and missed key terms in 3/20. Fused/misrecognized safety advice (`pin mat daalo`, `OTP kisi ko mat batao`) and negated fee/charge phrases remained error sources; stability gating reduced transients but delayed warnings to utterance ends. The patched encoder adds ~70.9 MB. Keep the Stage 26 lean path, four-second step, disabled voice alerts and Stage 27 policy fixes; see [Stage 27 results](results.md#stage-27--17-december-2026).

**Remaining budgets from the proposal** — Speech recognition remains far above the 20 MB speech target. Android p95 speech/intent/UI tails, memory and battery are unmeasured; field trials remain blocked by device access and real Indian recordings.

## Stage 28 · 17 December 2026 · Complete — keep experimental

**Question** — Can explicit bounded state for the latest request, refusal, reversal and intent change reduce missed high warnings or benign alerts compared with existing single-transcript scoring and the current Context/history helper, without adding false high warnings or exceeding the text-inference budget?

**Setup** — [ml/state28.tsv](ml/state28.tsv) contains 31 paired synthetic text scripts (62 scripts, 172 prefixes across `split_context`, `advice`, `completion_routine`, `intent_change` and `refusal_reversal`), authored before scoring and never used for training. All arms used the same text, production `intent.onnx`/`intent.tsv`, frozen experimental Stage 25 character model and Stage 27 policy. The state arm tracks at most one Money/Credential/Authority antecedent for six turns, closes on explicit refusal, retraction, safety advice or completion, and raises a REVIEW/INCONCLUSIVE request to WARNING only when combined inference exceeds both current and stored levels. Prefix isolation was verified; no audio, ASR, real calls, Android or Google comparison was measured.

**Outcome** — State caught high warnings on 31/31 risky scripts at the cue (single 28/31; history 30/31) and 34/39 positive prefixes (single 31/39; history 33/39). Benign results matched single (17/31 scripts with any alert, 1/31 with high warning; 20/87 prefixes) and were quieter than history (20/31; 2/31 high; 23/87 prefixes). State differed from single on only three `split_context` prefixes (REVIEW→WARNING), with no lost high warning or new alert; it avoided four old history alerts, including a pre-cue high warning on `adv1-risky` that still warned at its cue. Host text p95 was 2.338 ms with 1.0233 model calls per prefix (max 4.398 ms, 0/516 >150 ms). Exact Stage 22 Lab regression parity held (106/106 any alerts, 68 high, 0/84 benign). Residual failures include pre-cue REVIEW noise on benign openings, one shared `split6` KYC opening producing WARNING before any request, and no effect on four of five categories. Full details and limitations are in [Stage 28 results](results.md#stage-28--17-december-2026).

**Decision** — Keep `ConversationState` experimental only; do not enable it in the production `Detector`, app or SDK path. Next test residual benign fee/charge negation and fused safety-advice failures on unseen phrasings and ASR transcripts, while preserving regression and timing budgets and keeping field/Android claims blocked.

## Stage 28 review · 17 December 2026 · Complete

Rebuild the experimental text harness in an isolated output directory and compare all 172 decisions with the committed table. Check archived reports and scorer tests. Audit first-warning timing, benign interruptions and context expiry against the written requirements. Record discrepancies separately from the frozen results. No new training, private calls or device measurements are involved.

**Next checks in priority order** — [Review evidence](results.md#stage-28-code-review) shows an active Hinglish regression. Scope negation to its own action and preserve later independent requests. Require all four missed variants to warn without flagging pure advice. Track first high warning separately from any high warning at the cue and reduce the 15 benign opening alerts. Reject duplicate or missing timing samples per arm and turn. Evict expired text even when turns are neutral. Keep the state experiment disabled until independently tested.


## Pixel-inspired standard Android UI · 19 December 2026

Make the native launcher, checker home, message entry, and result/live states visually consistent with [Material 3](https://m3.material.io/components/buttons/overview) while keeping Saath branding. Prioritize findable actions, glanceable risk and microphone state, touch targets of at least 48 dp, and high-contrast text. Preserve consent, detector behavior, and standard APK offline guarantees. Verification gates: Android build, open via launcher, submit a benign local fixture, open audio picker with microphone denied, and physically check large fonts, TalkBack and light system bars. No accuracy claim from a UI pass.

## Broader local scam coverage and voice-origin validation · 19 December 2026

Evaluate native voice authenticity on consented Hindi/Hinglish voice notes and speakerphone routes, separate from scam intent and caller reputation. Use the [frozen voice study protocol](benchmark/VOICE-ORIGIN.md) before collecting outcomes. Do not expose a consumer clone warning until independent false-alert, unseen-generator and Android device gates are met. Start broader local content coverage with a review-only combination for parcel redelivery fee links; verify against matched benign controls and unseen traffic before expanding.

## First startup pilot · 19 December 2026

Make the path from **Share → Saath** to the first safe action fast and clear. Reuse the existing offline checker and classify nothing new in the interface. Verify done/error exit and text and audio share routes on old/current Android. Use the [pilot plan](PILOT.md) to measure safer choices, time to advice, false alerts and abandonment before expanding scope.

## Live-first Android entry and model selection · 19 December 2026

Put the consented foreground speakerphone route on the actual launcher, alongside a direct paste composer and a separate optional settings screen. Preserve all explicit mic, share, and dialer paths. Test tactile strong-warning delivery and cancellation on hardware. Use the [Hindi/Hinglish model shortlist](benchmark/model-runtime-candidates.md#shortlist-for-hindi-and-hinglish-live-scam-checks) to compare verified text, Base and Tiny before changing the on-device defaults. Native SIM downlink requires authorized system integration and is not part of the standard APK promise.

## Compatibility release guard · 19 December 2026

Run standard app lint in the Android build workflow. Guard Android 11 content-capture APIs on Android 10 and keep a legible navigation fallback on Android 8. Device launch, text entry and dialer settings on distinct API 26/29 phones remain required; passing portable CI does not replace them.

## Local product sprint · 19 December 2026

- AND-001: preserve Android 8 navigation and Android 10 guard fixes; resolve standard app lint's remaining Typeface errors using the named normal style. Reviewer checks the same source snapshot.
- UX-001: add permission-free guided refund practice and explicit local coverage states; retain live-first launcher and no changes to microphone or dialer wiring. Acceptance: practice, back, and denial paths with role absent; no app launches, permissions, storage or detector work from practice. Verify layout on smaller physical phones before expansion.
- QA-001: record failures and exact tests, then verify integrated debug/SDK/Talk builds and app lint locally. Do not push. Emulator/device calls, TalkBack, API 26/29, VAD/energy and field validation stay open until measured.
- Next separate work: API 36 migration with 16 KB native compatibility, independent held-out field samples, and authorized live partner integration. Keep background capture and clone warnings disabled by default.

## 2026-12-23 · Model integration gates

Use the [inventory](reports/roadmap/README.md) to separate training assets from optional local inference packs. Before changing defaults, verify offline checksums, preprocessing and output parity on Android. Load one ASR pack at a time. Test an older physical phone for peak memory below 300 MB, skipped windows, battery drain and warning delay from actionable speech within 3–5 seconds. Compare against the same baseline on fresh speaker-separated Hindi and Hinglish calls and targeted clones. Require no loss in recall or increase in false alarms. Report abstentions separately.

Blockers include licensed representative call and clone samples, representative devices, commercial rights review and Android integration for OCR, URL and video. Validate recent Indian phishing links on independent domains, payment screenshots per script and authentic versus manipulated videos across compression levels before enabling warnings.

## 2026-12-23 · Dhwani replaces standalone AASIST

Use the [pinned Dhwani build](reports/roadmap/dhwani.md) for ARM64 system diagnostics. Keep the standard build free of acoustic weights. Require checksum verification, Java and Python agreement, silence abstention and APK inspection. No connected device for Android runtime checks. Before enabling wider use, test native memory, load time, dropped windows and battery alongside ASR on physical phones. The 1.26 GB graph needs a smaller validated derivative to target 300 MB. Validate label direction and calibrate a separate threshold on representative development calls before fresh Hindi and Hinglish human and targeted clone tests. Do not tune against the v31 regression set.

## 2026-12-23 · Dhwani label and preprocessing audit

Compare the pinned full-precision model card with the live capture format, normalized frames and both decision boundaries. Require identical gating, class votes and margin-3 decisions plus maximum absolute logit-margin difference below 0.01 on the desktop parity sample. Keep the compressed candidate separate. Independent confirmation of training labels requires publisher training code or a class map. Device parity and calibration remain separate gates.

## 2026-12-23 · Locked voice calibration experiment

Use [the frozen split generator](ml/dhwani_split.py) and [CPU comparison](ml/dhwani_compare.py). Before testing each model, choose its own decision threshold on 80 validation clips. Maximize balanced accuracy subject to pooled human false alarms ≤5%, breaking ties by lower false alarms then higher threshold. Preserve the prior margin-3 metrics. Test once on 128 disjoint clip prefixes. Include full Dhwani, its weight-only INT4 candidate, original AASIST and v31. Use identical common speech gating, native input lengths, CPU thread limits and separate processes. Report coverage, sensitivity, false alarms, accuracy, p50/p95 and process peak RSS.

For promotion, require fresh speaker- and generator-disjoint confirmation, genuine targeted clone and call coverage, no false-alarm regression by language, and device tests under the 300 MB memory budget. The public controls and local synthesized voices cannot meet those requirements alone.

2026-12-23 decision after [held-out comparison](reports/roadmap/voice/comparison.md) — keep all candidate thresholds experimental. Both Dhwani variants failed the Hinglish false-alarm target. Collect independent Hinglish speakers and additional TTS engines for development. Require ≤5% false alarms in each language on a new locked test set and measure older Android performance before deployment. Retire these 128 clips to regression use only.

## 2026-12-24 · System call warning safety

1. Implemented the small local change to hide unvalidated voice-origin alerts for callers. Success means both paths preserve scam warnings without synthetic accusations. Trade-off is less debug visibility. Diagnostics stay local. Roll back presentation only after validation.
2. Next QA ticket — run SystemTest with and without Dhwani on authorized ARM64 hardware, including silence after a warning. No private calls required. Hardware cost and missing runtime evidence defer sign-off.
3. Defer wider voice rollout until both languages meet false-alarm gates. Reducing inference overhead without losing research diagnostics needs device measurements.

## 2026-12-25 · Optional voice coverage

1. Fixed three remaining system benchmark assumptions to prevent false failures and misleading zero flags for QA. Small test-only change, no data collection. Consumers must check voice_state before counting flags. Revert only the test adapter if counters change.
2. Next run control, paced Lite and early warning fixtures on ARM64 with and without the model. Require full conversation coverage and correct acoustic state. No connected device today.
3. Defer model promotion and costly phone optimization until these measurements exist. Keep current UI suppression.

## 2026-12-26 · Distribution audit

1. Built a local and CI asset check for phone users and SDK integrators. Reject stale models, missing or duplicate assets and changed content before copying outputs. Explicit lists need maintenance for new intentional assets. Revert the packaging and workflow changes together if the archive layout changes.
2. Corrected the Hindi Lite setup so testers can distinguish speech-only from optional voice diagnostics. Next QA ticket remains a paired ARM64 replay after a device is available. No upload required.
3. Defer a model default change pending independent language and device results.

## 2026-12-27 · Benchmark privacy

1. Protect testers and speakers by excluding optional audio unless explicitly enabled and rejecting unexpected benchmark APK entries before export. Local-only verification adds minimal cost. A changed toolchain may require a reviewed entry list update. Keep packaging paused rather than bypassing failures.
2. Next verify the manifest instrumentation target for standard and lab outputs. Entry checks cannot establish identity. Test swapped harnesses before accepting distribution.
3. Paired device replay remains blocked by no attached Android device. Avoid distribution of system test fixtures.

## 2026-12-28 · Benchmark target verification

1. Implemented the standard and Lab test APK target gate. Testers avoid exporting the wrong runner. Local inspection adds an SDK dependency and no network access. If AAPT2 formatting changes, hold export until the parser is retested.
2. Next verify a fresh Lab harness against both modes in an isolated build directory. Keep the standard outputs intact. Verify the paired application ID separately.
3. Device replay remains pending. File inspection cannot establish runtime behavior.

## 2026-12-29 · Prevent cross-variant exports

1. Isolated Lab outputs and enforced matching application, test and target IDs. Testers retain the standard pair. Costs extra disk space and local AAPT2 inspection. If output paths change, update both Lab inputs together and rerun the eight pairings.
2. Next verify both APKs share a signer before export. Wrong signer should fail without copying files. No key access or uploads needed. Matching IDs do not establish a shared build revision.
3. Defer device replay until an authorized ARM64 target is available. Local storage is tight at about 2.2 GiB free. No cleanup performed.

## 2026-12-30 · Debug signer check

1. Added local pair verification before export so testers do not receive a mismatched harness. Two SDK checks add packaging time. If output format changes, hold export and update the parser against verified fixtures. No private key processing.
2. Next investigate interrupted audio checks on older phones. Audit failure messaging and test that a stopped capture cannot appear as a clean result. Prefer offline regression fixtures until device access is available.
3. Defer signing identity pinning until a distribution identity is chosen. The debug pair check does not confer release approval.

## 2026-12-30 · GitHub source snapshot

Publish the non-ignored project tree to main and verify the remote commit. Keep private inputs, development keys, local caches and generated packages out of Git. Full recovery of research data requires separate storage.

## 2026-12-30 · Second laptop

Transfer trained checkpoints in Git and restore pinned public assets by checksum. Verify a new laptop build separately. Full-folder replication remains pending a private storage destination with sufficient capacity and permission for restricted data.
