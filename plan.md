# Saath work plan

Updated 17 December 2026 · [Measured results](results.md) · [Pilot protocol](PILOT.md) · [SDK](SDK.md)

**Next decision** — Stage 28 kept bounded multi-turn text state experimental: on 31 paired synthetic scripts it raised risky cue high warnings from 28/31 (single) and 30/31 (history) to 31/31 without adding benign alerts versus single, while changing only three prefixes and adding 1.0233 model calls per prefix (host text p95 2.34 ms). The next local test is residual benign fee/charge negation and fused or misrecognized safety-advice failures before repeating on unseen phrasings and ASR transcripts. [Stage 27](results.md#stage-27--17-december-2026) rejected streaming ASR adoption (~70.9 MB added, still missed/false-alerted on offsets and voices). The Stage 26 lean path, four-second step, disabled voice alerts and Stage 27 policy fixes remain. [Comparison with Google](BENCHMARK.md) remains unmeasured.

## What the Singapore project changes

[DeepMind and GovTech](https://deepmind.google/blog/on-device-ai-scam-detection-mddi/) fine-tuned a small Gemma model on local scam conversations and described a consent-based rollout. [GovTech’s AntiScam Pango beta](https://www.tech.gov.sg/media/govtech-launches-antiscam-pango-beta-to-help-users-spot-suspicious-scam-messages-/) focuses on messaging. For Saath, use local language, institutions and changes of intent over multiple turns as the training unit. Keep [Google’s Pixel call detector](https://blog.google/security/new-ai-powered-scam-detection-features/) as the live-call comparator.

- **Build paired Indian conversations.** Match a benign and risky continuation to the same opening. Prioritise UPI collect requests, refunds, KYC, digital arrest, parcel fraud, emergency transfers, job deposits and investment pitches. Include normal bank advisories, legitimate family urgency and completed payments. Use reviewers fluent in the relevant dialect. Keep related pairs together in one split.
- **Train on transitions.** Mark the first coercive request and the time at which money or credentials would be exposed. Score every prefix without access to future speech. Include innocuous openings and turns that reverse an earlier instruction. Preserve natural Hinglish, Roman Hindi and ASR errors. Hold out campaigns, speakers and later dates.
- **Test added model complexity against the current detector.** Compare single-turn predictions, the existing bounded history and a compact model of recent requests, refusals and intent changes. Try an offline teacher for ambiguous training examples only if licensed data and hardware permit. Deploy a larger model only if its measured improvement justifies latency, memory and battery costs. Do not upload conversations.
- **Roll out in stages.** Start with consented offline clips, then authorised live host audio, then the family pilot. Show a short reason for a warning and an independent verification action. Record aggregate errors by tactic and language. Keep private audio and transcripts out of feedback and analytics.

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
