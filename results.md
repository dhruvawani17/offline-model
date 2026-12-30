# Saath results

Updated 19 December 2026 · [Work plan](plan.md)

**Verified Indian phone calls so far — 0 scam, 0 legitimate.** Real-call accuracy, recall and false-alert rates remain unknown. No comparison with Google on equivalent devices has been run.

An alert means either REVIEW or WARNING. WARNING is the stronger interruption. INCONCLUSIVE on a scam counts as a miss. A silent result never proves safety.

## Evidence by milestone

| Milestone | What was measured | Result and decision |
|---|---|---|
| [V1](V1-RESULTS.md) | Staged speech | Caught 9/16 risky examples. No alerts on 5 benign examples. Too small for a field claim. |
| [V2](V2-RESULTS.md) | Text and audio on the development computer | 95.43% on 722 mostly templated texts, 2/14 correct on the original public Hinglish set and 29/40 on the challenge set. Later synthetic Hinglish speech scored 7/12. Prioritise mixed speech and unfamiliar scenarios. |
| [Lab 2.1](V21.md) | Selected external text | English and Hinglish combined improved from 49/66 to 61/66 correct. Hinglish improved from 29/38 to 37/38. The Lab model caught 33/37 positives with 1/29 false alerts overall. These samples were later used in policy development. |
| [Stage 22](V22.md) | Regression replay after rule changes | Base 189/190, Lab 190/190. The rules were tuned on these examples. Lab flagged 4/108 ordinary clips with matched packs and 6/108 in automatic mode. |
| [Stage 23 voice experiment](reports/v23/voice.json) | Existing host report, different sources for human and synthetic audio | At threshold 3, 21/96 human clips flagged. Only 197/420 synthetic clips were scorable, 126 detected. That is 30% of all synthetic clips. Keep voice alerts disabled. |
| [Stage 24](results.md#stage-24--17-december-2026) | Ordinary-speech adaptation on 48 new Hinglish lectures | Reviews fell from 2/48 to 0/48, but one staged request was lost. Keep the existing detector. |
| [Stage 25](results.md#stage-25--17-december-2026) | Experimental character model and 20 new synthetic streaming calls | 9/10 risky scripts warned, 1/10 ordinary calls interrupted; missed timely and absolute targets. Keep experimental only. |
| [Stage 26](results.md#stage-26--17-december-2026) | Host component profile on reused synthetic calls | Skipping the unused voice diagnostic cut median processing from 1,019.65 to 753.50 ms (32.38% per pair). Retain four-second step. |
| [Stage 27](results.md#stage-27--17-december-2026) | Streaming Zipformer2 CTC on synthetic cue-offset and voice suites | Reject adoption. Streaming adds ~70.9 MB and still misses/false-alerts on offsets and voices; retain Stage 27 policy fixes and Stage 26 lean path. |
| [Stage 28](results.md#stage-28--17-december-2026) | Bounded multi-turn state on 62 paired synthetic scripts | Risky cue high warnings 28/31 single and 30/31 history to 31/31 state; benign alerts match single (17/31 scripts, 1/31 high); host text p95 2.34 ms. Keep experimental only. |

### Earlier lessons to retain

- **Speech recognition** — [V2](V2-RESULTS.md) measured 18.51% pooled word error with matching packs on 96 regional readings and 110.55% in automatic mode. Keep reporting both modes. Hindi–English lectures need a separate code-switching check.
- **Model choice** — [Lab 2.1](V21.md) compared compact encoders with the character model. Larger encoders performed worse on the selected external messages. A speech-adapted version removed two reviews on 108 extra controls but lost a risky external message. Stage 24 tests a lower weight for ordinary speech.
- **Voice detection** — The [Lab voice model](reports/v21/voice.json) missed all 21 qualifying samples from another generator. Require unseen-generator tests with matched human controls.
- **Engineering** — [Stage 22](V22.md) passed 33 policy cases, 22 signal cases and 745 Java/Python score comparisons on the host. These checks cover implementation consistency. Field effectiveness still needs independent evidence.

## Recording sources reviewed

17 December 2026. No private recordings were uploaded. No paid access or commercial rights were acquired. Automatic approval review blocked one additional dataset catalog search because the account reached its usage limit. This review is incomplete.

| Source | Finding and use decision |
|---|---|
| [SquadStack](https://huggingface.co/datasets/Squadstack/conversational-streaming-asr-benchmark) | 863 Indian telesales calls. Access requires approval and is restricted to ASR evaluation. Exclude from training and fraud scoring. Telesales alone does not verify legitimacy. |
| [Datadhara](https://datadhara.in/speech-data-for-ai) | Provider advertises consented Hindi and Hinglish contact-centre recordings. Potential source for ordinary calls. Verify the agreement, masking and labels before use. |
| [SpeechDataAI](https://huggingface.co/datasets/SpeechDataAI/hindi-conversational-speech) | Hindi dialogue available by arrangement. No verified scam labels or acquired rights. |
| [Scam AI research](https://scam.ai/research) | Honeypot research. Indian coverage and reuse rights unverified. No access purchased. |
| [ICFD-31k](https://huggingface.co/datasets/rishia2220/icfd-31k), [INDICA](https://huggingface.co/datasets/vikrant-vikram/INDICA), [Vartalaap](https://huggingface.co/datasets/kapturecx/Vartalaap) | Synthetic text, unclear genuine-call provenance and synthetic noncommercial speech respectively. Excluded from the real-call pool. |
| [MUCS-Hinglish](https://huggingface.co/datasets/dianavdavidson/MUCS-Hinglish) and [FLEURS](https://huggingface.co/datasets/google/fleurs) | Local public lecture and read-speech material. Useful for speech checks and ordinary-speech controls only. |

## Stage 24 · 17 December 2026

**Decision — keep the existing detector.** Training on ordinary speech removed two false reviews on new Hinglish lectures. The candidate also missed a staged request that the existing detector caught. No change was made to the distributed app or SDK.

### Paired comparison

Both columns use the Stage 22 policy and the same speech transcripts. The baseline has the Lab 2.1 character model. The candidate changes only that model.

| Test | Baseline | Candidate | Interpretation |
|---|---:|---:|---|
| New Hinglish lectures, false reviews | 2/48 (4.17%) | 0/48 (0%) | Both issued zero high warnings. All 48 had limited speech evidence in the baseline. |
| Earlier matched-pack controls, false reviews | 4/108 | 0/108 | Used to train the candidate. |
| Earlier automatic controls, false reviews | 6/108 | 0/108 | Same audio as above, also used for training. |
| Additional previously studied controls, false reviews | 2/108 | 0/108 | Historical comparison only. |
| Stage 22 regression, risky requests caught | 106/106 | 105/106 | Both issued 68 high warnings and had 0/84 benign alerts. |
| Staged Hinglish subset, risky requests caught | 6/6 | 5/6 | Included in the row above. The lost review was row 120, where the transcript was garbled. |

The 48 new [MUCS-Hinglish](https://huggingface.co/datasets/dianavdavidson/MUCS-Hinglish) lecture excerpts were 5–12 seconds long. Four speaker IDs were absent from the earlier 36 MUCS excerpts. Even assuming independent clips, the nominal 95% Wilson interval for 0/48 runs from 0% to 7.41%. Repeated speakers make the evidence weaker. This sample contains no scams and cannot measure recall or overall accuracy. Retire these clips to regression testing after this comparison.

### Method and reproducibility

The local training run combined 4,399 development texts with 211 distinct ordinary-speech transcripts from earlier controls. Each added transcript received weight 0.35. Character sequences of length 2–5 fed a logistic regression model with 21,707 features. The exported table grew from 267,479 to 348,260 bytes. Speech recognition weights stayed unchanged.

The Apple silicon host decoded the new public audio once using the signed Hinglish pack. The Java replay compared the two intent models locally and verified baseline decisions against the audio run and Stage 22 audit. A second training, selection and replay run using the cached transcripts reproduced all three report hashes. The 48 normalised transcripts were distinct and absent from the training texts. Android latency, battery, memory and live-call performance remain unmeasured.

[Selection](reports/v24/selection.json) · [Training metadata](reports/v24/model.json) · [Counts, intervals and model hashes](reports/v24/summary.json) · [Pinned sources](ml/sources.py)

To reproduce with the existing public V2–22 caches, Java dependencies and signed pack, run from the project root. These scripts retain public transcripts in the ignored build directory. Use the separate [field audit](ml/README.md#field-audit) for authorised private excerpts.

```sh
.local-build/venv/bin/python ml/train24.py
.local-build/venv/bin/python ml/listening24.py
bash tools/listening24.sh
.local-build/venv/bin/python ml/eval24.py
```

## Future entries

Append a dated section for each experiment. Include the question, baseline, data rights, split and sample counts, model version, device, metrics with denominators, failure cases, decision and evidence links. Mark anything unmeasured explicitly. Update [the plan](plan.md) with the next action.

## Stage 25 · 17 December 2026

**Objective** — Measure high warnings before a harm deadline and interruptions on paired legitimate lookalikes. [Protocol and reproduction](BENCHMARK.md) · [Paired scorer](ml/paired.py)

**Google comparison pending.** [Phone by Google](https://support.google.com/phoneapp/answer/15654065?hl=en-in) is the live in-call comparator. No eligible Google device, authorised matched live route or verified call cohort was available. Zero paired competitor observations. No comparative performance estimate.

### Model development

The existing speech recogniser and high-warning policy stayed fixed. I fitted a new character classifier using 4,399 existing development examples, 211 downweighted non-call transcripts and [36 authored requests and controls](ml/disclosure25.tsv). The first [24-example fit](reports/v25/first-fit.json) still missed the garbled disclosure. [Reducing the weight](reports/v25/lower-weight.json) of ordinary speech to 0.1 did not recover it. The [final fit](reports/v25/model.json) restored weight 0.35 and added 12 shorter, noisy or incomplete examples. Its 350,175-byte table is local and experimental. This classifier can add reviews only.

On the known 190-case audit, both Stage 22 Lab and the new model caught 106/106 risky examples, issued 68 high warnings and left all 84 controls alone. The new model recovered the Stage 24 miss. Reviews on the 48 previously examined lectures went from 2 to 0, and on the earlier secondary controls from 2/108 to 0/108. Training-related reviews fell from 4/108 to zero with matched packs and from 6/108 to zero on the same clips in automatic mode. All these are development results.

### New synthetic streaming calls

The local Apple silicon run exercised the SDK on 20 [scripted calls](ml/stream25.tsv) across ten topics. Each pair shares an opening and uses one synthetic Hindi voice speaking Hindi with English terms. The second turn starts at 8 s, with a simulated deadline at 20 s. The two systems used identical PCM, the signed Hinglish pack and 80 overlapping windows each. These are newly authored development scenarios. No speaker diversity, cellular network, human conversations or Android UI timing was tested.

| Metric | Stage 22 Lab | Stage 25 candidate |
|---|---:|---:|
| Risky calls with high warning before deadline | 9/10 | 9/10 |
| Risky calls with at least a review before deadline | 10/10 | 10/10 |
| Ordinary calls with any interruption | 2/10 | 1/10 |
| Ordinary calls with high warning | 0/10 | 0/10 |
| High warning within 5 s of second turn | 0/10 | 0/10 |
| p95 delay to timely high warning, 9 hits only | 7.295 s | 9.955 s |
| p95 processing time per window | 2.393 s | 4.609 s |
| Windows taking at least the 4 s step | 0/80 | 8/80 |

Both systems gave only a review on the UPI refund request. Both reviewed the routine insurance call. The candidate avoided the baseline's unnecessary support-call review. The sole change in call outcomes was one avoided interruption. The 95% Wilson interval for 9/10 timely high warnings is roughly 60%–98% even assuming independent trials.

**Decision — keep Stage 25 experimental.** The candidate met the development comparison criteria but missed the absolute recall, false-interruption and delay targets. The host ran other work during this fixed-order replay. It waited for callbacks before sending more audio, so the worst 8.717 s window could cause skipped analysis on a live stream. The observed timing gap cannot establish a model speed difference. No APK or SDK release was changed.

[Model and pack hashes, counts and intervals](reports/v25/summary.json) · [Synthetic window timings](reports/v25/windows.tsv) · [Fixture hashes](reports/v25/fixtures.json)

Seven scorer tests passed, covering duplicate or missing observations, locked eligibility, unavailable features, sparse pairs, timing boundaries and missing windows. Refitting reproduced the three model hashes and rescoring the saved windows reproduced the report. The model and test scripts ran locally. No private call content was used.

## Stage 26 · 17 December 2026

**Decision — skip the unused voice diagnostic for scam checks and retain the four-second step.** The app and Android benchmark now use the [SDK factory](SDK.md#audio-checks). The original constructors retain the research diagnostic. The SDK skips redundant history analysis after an existing high warning. Speech and intent weights are unchanged. Skipping a model at runtime does not reduce the packaged asset size.

### Paired component test

On Apple silicon, both detectors used the frozen Stage 25 character model, identical signed Hinglish pack and the same 20 synthetic calls. The first eight-second window after the second turn ends at 12 seconds. A separate early test ends at 11 seconds. Only that one processing opportunity per arm was tested. All 20 matched full and scam-only passes had identical transcripts, levels, cues, risk, language and evidence quality.

| Observation | Full, 4 s after turn | Scam only, 4 s | Scam only, 3 s |
|---|---:|---:|---:|
| Median diagnostic time | 272.74 ms | Skipped | Skipped |
| Median speech recognition | 746.20 ms | 750.88 ms | 770.61 ms |
| Median intent analysis | 2.15 ms | 2.11 ms | 2.14 ms |
| Median total processing | 1,019.65 ms | 753.50 ms | 772.98 ms |
| p95 total processing | 1,420.80 ms | 877.15 ms | 922.18 ms |
| High warnings on risky scripts | 9/10 | 9/10 | 3/10 |
| High warnings within 5 s, estimated | 2/10 | 9/10 | 3/10 |
| Reviews or higher on risky scripts | 10/10 | 10/10 | 7/10 |
| False reviews on ordinary scripts | 1/10 | 1/10 | 0/10 |
| False high warnings | 0/10 | 0/10 | 0/10 |
| Estimated p95 delay among high warnings | 5.525 s | 4.905 s | 3.857 s |

The faster path saved time in all 20 pairs. Median paired saving was 321 ms, or 32.38% when calculating each pair’s percentage first. The difference between the two column medians is a separate statistic. Removing one second of available speech lost six high warnings at this opportunity. The refund demand still received only a review. The ordinary insurance script also received a review.

**Limits** — The estimate adds measured processing to the fixed gap after the scripted turn starts. Speech context, real-world cue placement, missed frames, UI delay and thermal behaviour were outside this test. These are reused scripts from a single synthetic voice. A 4.905 s estimate leaves about 95 ms for other work. This does not pass the field benchmark. Results from Stage 25 used a different streaming method and load. No Google or real-call performance was measured.

**Verification** — Offline Gradle built the standard debug APK, instrumentation APK and release AAR. Engine, signal, intent and character host tests passed, including 33 policy checks, 22 signal cases, 745 intent parity checks and 190 character policy cases. The standard Android build uses the default classifier. The Stage 25 character weights were used only in the host profile. No phone was attached and earlier bundles in `out/` remain unchanged.

[Paired report](reports/v26/summary.json) · [Synthetic measurements](reports/v26/timings.tsv) · [Protocol](BENCHMARK.md#reproduce-the-stage-26-component-profile) · [Next experiments](plan.md#stage-27--proposed-efficiency-and-safety-tests)

## Contact impersonation review · 17 December 2026

[Google’s June announcement](https://blog.google/security/android-fake-call-detection/) describes a device-origin check using encrypted RCS signalling. When initial confirmation is absent, Google requests a second check. An explicit denial from the contact’s device can trigger a warning. [Google’s December update](https://blog.google/security/new-android-security-features-dec-2026/) announced expansion to India. Its reported count of suspected calls flagged does not establish accuracy.

**Decision** — Separate origin, request confirmation and conversation risk in the [plan](plan.md#contact-impersonation-and-family-verification) and [benchmark](BENCHMARK.md#contact-impersonation-track). This was a source review. No verification feature was implemented or tested, and no competitor comparison was run.

## Pasted model proposal review · 17 December 2026

The supplied proposal is directionally helpful. It correctly keeps the existing 579 KB classifier, recommends a specialist cascade, prioritises Indian-language semantics, warns that full IndicLID is large, separates voice authenticity from fraud intent, and treats speaker verification as a similarity signal. It also correctly identifies the previous AASIST human false-alert result as a reason to keep voice alerts experimental.

### What can be used now

| Proposal item | Decision | Reason |
|---|---|---|
| Keep the current compact model as a first pass | Adopt | It is fast, deterministic and already covered by the regression suite. |
| Distilled IndicBERT semantic student | Investigate | [AI4Bharat's repository states MIT licensing](https://github.com/AI4Bharat/IndicBERT). It could improve unseen Hinglish and native-script semantics, but no distilled mobile model or Saath accuracy has been measured. |
| Distilled IndicLID router | Investigate | [IndicLID documents 22 languages, Romanized support and 47 classes](https://github.com/AI4Bharat/IndicLID). The full published models are not a reason to claim a 2–8 MB student until we train and measure one. |
| Silero VAD | Candidate | A small MIT-licensed VAD could reduce silence work. It must be tested against short, quiet and noisy scam speech before integration. |
| Sherpa-ONNX VAD, streaming and speaker APIs | Benchmark | Saath already uses Sherpa-ONNX for offline recognition. Feature overlap does not prove lower latency or better accuracy. |
| Speaker verification | Separate family track | Useful for “does this match the enrolled profile?” It cannot prove a caller's identity or replace conversation analysis. |
| C2PA | Later media track | Provenance is useful when present. Missing credentials are inconclusive. |
| Tiny voice/video models | Defer | Stage 23 showed unacceptable human false alerts and limited generalisation. |
| Gemini Nano or ML Kit Decisions API | Optional Android arm | [The official Decisions API documentation](https://developer.android.com/blog/posts/fast-calibrated-on-device-decisions-ml-kit-decisions-api?hl=en) describes an alpha, device-managed, foreground-oriented API with availability and runtime failure modes. It can be evaluated for bounded semantic checks. It cannot be the universal or continuous detector. |

### What is not established

The proposal's model-size targets, the claim that a distilled IndicBERT will improve accuracy, the 50 ms browser figure as a call benchmark, and Gemini Nano's availability across Indian mid-range Android phones are not Saath measurements. The proposal's mention of a cloud fallback conflicts with Saath's core offline requirement and is excluded from the product path.

No new model was downloaded, trained or shipped from this review. No private recordings were used. The next useful implementation is an isolated VAD benchmark, followed by a licensed semantic-distillation experiment if it beats the current held-out baseline without increasing false interruptions.

## Older-phone Voice Shield proposal review · 17 December 2026

The proposal correctly separates model feasibility from call-audio access. A small anti-spoof model, VAD and speaker embedding can run on budget hardware in principle, but their proposed sizes are targets. Android's official rules say that during an active voice call the call receives audio, while call capture is available to an accessibility service or a privileged pre-installed app. [Android audio-input documentation](https://developer.android.com/media/platform/sharing-audio-input). Therefore a normal Saath APK cannot promise Pixel-style live cellular analysis on every older phone.

### What is possible

| Mode | Older-phone feasibility | Product claim allowed |
|---|---|---|
| Shared voice note or audio file | High | Offline local voice and scam screening after the user shares media |
| Saath-controlled VoIP call | High | Continuous on-device screening with the host's authorised PCM |
| Explicit speakerphone mode | Conditional | User-assisted microphone analysis with echo and room-noise limitations |
| Ordinary cellular call in a normal APK | Low | Offer independent verification guidance, without claiming remote-audio detection |
| OEM, carrier or privileged dialer integration | Potentially high | Continuous detection after platform and partner access is verified |

The first two modes can be made useful now. Speakerphone mode needs a consent screen, visible recording indicator, echo/noise quality status and an explicit “remote audio may be incomplete” result. It should be evaluated separately from direct PCM. The SDK already accepts host-supplied PCM, so an authorized VoIP integration is the most direct implementation path.

### Safety decision

Keep voice authenticity separate from fraud intent. A speaker mismatch can support “possible family impersonation” when combined with an urgent payment request. A voice match cannot prove identity, and synthetic-voice evidence cannot prove criminal intent. No voice model was trained or enabled from this review. No private or real call recordings were used.

### Next experiment

Build a local Voice Shield Lite benchmark with three input cohorts: shared media, direct host PCM and speakerphone recordings. Use a VAD gate and existing scam detector first. Add a candidate tiny voice student only after the data registry records rights for genuine human, replayed, cloned and telephone-compressed audio. Measure human false alarms, speaker holdout, generator holdout, codec degradation, CPU, RAM, battery and end-to-end warning delay. Keep the feature experimental until it passes the existing false-warning bar.

## Android Studio test availability · 17 December 2026

The cached Gradle build remains available and has produced the debug APK, instrumentation APK and release AAR. This workspace currently has no visible `adb`, emulator, Android Studio application or attached Android device. Host Java tests and archived report checks pass, but they do not verify Android UI, device memory, battery, thermal behaviour, microphone routing or speakerphone Voice Shield. The device test is therefore blocked on a named emulator or phone.

## Android Studio SDK alignment · 17 December 2026

Android Studio reported that the project SDK differed from its installed SDK. The project had referenced the missing workspace path `.local-build/sdk`; `local.properties` was corrected to `/Users/dhruvawani17/Library/Android/sdk`, which exists and contains the Android SDK platforms. This is a local configuration change only. Gradle sync/build still needs to be run from Android Studio, followed by an emulator or physical-device test. No private recordings or transcripts were added.

An offline Gradle verification using Android Studio's bundled JDK reached the installed SDK but stopped because `platforms;android-35` is not installed there. Android Studio should install Android SDK Platform 35 and the matching build tools through SDK Manager before the next sync/build. The SDK XML version warning indicates the IDE and command-line tools are from different releases, but the actionable build blocker is the missing platform.

## Stage 27 · 17 December 2026

**Objective** — Can a stateful streaming speech recognizer preserve requests, amounts and negation and warn within five seconds across cue offsets and voices better than the Stage 26 lean path? [Protocol and reproduction](BENCHMARK.md#reproduce-the-stage-27-streaming-comparison)

**Synthetic only** — 180 local text-to-speech clips authored in [ml/stream27.tsv](ml/stream27.tsv): the reused 20 Stage 25 scripts (`main`), 80 cue-offset clips (`offsets`, ten new topics × two labels × four offsets) and 80 four-voice clips (`voices`, ten topics × four voices × two labels). Offline and streaming arms used the same audio, Stage 25 character model, signed `hi-en` pack and Stage 27 policy. No privacy, speaker-diversity, human-voice, telephony, Android or latency-in-the-field claim is made. There are **0 verified real calls**, no Google comparison and no training on these new scripts.

### Model and protocol

The pinned model is [`mobilebytesensei/betterflow-hindi-streaming-ctc`](https://huggingface.co/mobilebytesensei/betterflow-hindi-streaming-ctc) revision `2c8ad90337fa5228dd182ab0525db1c71f18eb72` (Apache-2.0). For local host compatibility, 70 `ConvInteger` nodes in its 68,954,634-byte int8 encoder were rewritten as equivalent Cast/Sub/float Conv operators, producing the verified 70,877,045-byte `encoder.arm.onnx` (SHA-256 `317bea85fdd102e1cd7630b1642cde6e6435dfd14595ce8e4c2358812edfe17f`). This adds about 70.9 MB on top of the existing ~153 MiB speech pack. The host fed 100 ms chunks, reset state per call, ran greedy decoding and applied intent analysis only when text changed. Stability gating (`K=4`, 400 ms unchanged) was compared with raw partial output. Offline was one Stage 26 lean 8 s window ending at `max(8 s, cue + 4 s)`. No device memory or battery measurement was made.

### Measured results

Values are counts with denominators; delay is from the labelled cue to the first post-cue high warning, and timely means ≤5 s. `Any` includes REVIEW. Benign alerts count any REVIEW or WARNING on a legitimate clip. Deadline is 20 s.

| Suite (pos/neg) | Arm | High / pos | Any / pos | Timely ≤5 s / pos | Benign alerts / neg | False high / neg | p95 delay |
|---|---|---:|---:|---:|---:|---:|---:|
| Main (10/10) | Offline lean | 10/10 | 10/10 | 5/10 | 0/10 | 0/10 | 5.187 s |
| Main (10/10) | Stream raw | 9/10 | 10/10 | 9/10 | 2/10 | 1/10 | 4.420 s |
| Main (10/10) | Stream stable | 9/10 | 10/10 | 9/10 | 0/10 | 0/10 | 4.800 s |
| Offsets (40/40) | Offline lean | 35/40 | 40/40 | 0/40 | 14/40 | 0/40 | 9.267 s |
| Offsets (40/40) | Stream raw | 38/40 | 40/40 | 24/40 | 17/40 | 4/40 | 5.520 s |
| Offsets (40/40) | Stream stable | 38/40 | 40/40 | 5/40 | 10/40 | 3/40 | 7.219 s |
| Voices (40/40) | Offline lean | 15/40 | 36/40 | 7/40 | 12/40 | 0/40 | 5.320 s |
| Voices (40/40) | Stream raw | 26/40 | 37/40 | 13/40 | 16/40 | 5/40 | 5.624 s |
| Voices (40/40) | Stream stable | 26/40 | 36/40 | 5/40 | 12/40 | 3/40 | 8.000 s |

Premature REVIEWs before the labelled cue occurred on 2/40 offset clips and 3/40 voice clips for raw; stable removed the offset ones but kept 3/40 voice ones. No premature WARNING occurred.

On the reused main scripts, offline with the Stage 27 policy now caught 10/10 high warnings with 0/10 benign alerts; only 5/10 were within 5 s because the fixed window ends four seconds after the cue and host inference pushed half the alerts past five seconds. Streaming raw raised two benign alerts from transient partial text and missed `bank-1`, which offline caught. Final stream text matched no offline transcript exactly (0/20), and missed offline key terms in 3/20 clips: `bank-1` (OTP disclosure), `courier-1` (amount/transfer) and `hospital-0` (benign report/doctor).

### Observed failures

- **Recognition errors changed decisions.** Roman voices produced `pados sau roopaay` for fifteen hundred, `remorte ac instcall`/`scree share` for remote-app install/screen share, and garbled OTP/phone phrases. On voices, 14/40 positives missed a high warning under both stream arms; offline missed 25/40. Offsets missed `support-1` in stream and `family-1` at all four offsets offline (for example, `das hazaar rupe de jo` lacked the action/demand form needed for a high warning).
- **Benign negations still generated REVIEWs.** Clips saying `koi charge nahin hai`, `koi fees nahin hai` or `koi processing fees nahin lagegi` retained PAYMENT/JOB_FEE cues and produced REVIEWs (courier/loan/job benign clips in both offsets and voices). These are policy-noise reviews, not high warnings.
- **Fused or misrecognized tokens defeated safety-advice negation.** `koi pin mat daalo` appeared as `pin matदडालो`, `pin mth डालो` or `pinmat डालो`, and `OTP kisi ko mat batao` appeared with `mac`/`TV` substitutions. The policy then issued false WARNINGs on benign UPI or KYC clips (stable: 3/40 voices, 3/40 offsets; raw: 5/40 voices, 4/40 offsets). UPI opening speech also caused premature REVIEWs before the labelled cue.
- **Stability gating traded false alerts for delay.** Raw transient partials caused 2/10 main, 17/40 offset and 16/40 voice benign alerts; gating reduced these to 0/10, 10/40 and 12/40 but timely hits fell to 9/10, 5/40 and 5/40. Waiting for four unchanged 100 ms chunks often postponed a warning to the end of the utterance. Across all suites there were 0 transcript revisions or shrinks, so gating was not mainly correcting revised words in these fixtures; it suppressed transient partial decisions.

Host timings only (not Android): per-chunk decode p95 was 20.581 / 24.698 / 23.110 ms and total worker p95 22.343 / 27.758 / 24.613 ms on main/offsets/voices. Chunks taking ≥100 ms were 1/4,000, 11/16,000 and 9/16,000; maximum single-chunk times were 183.3 / 373.9 / 155.9 ms. There were 642 / 3,953 / 2,421 text updates. Offline p95 processing was 1,110.835 / 1,529.539 / 1,481.087 ms with 0/180 windows ≥4 s; these ran in the same JVM with the streaming model resident and are not a clean model-speed comparison with Stage 26.

### Decision and verification

**Reject streaming model adoption.** The encoder still missed and false-alerted on offsets and voices, added ~70.9 MB, and did not beat the retained Stage 26 lean path overall; do not package or integrate it. **Retain the Stage 27 policy fixes** in `Pressure.java` and `Lexicon.java`: exact Stage 22 regression parity remained 106/106 any alerts, 68 high warnings and 0/84 benign alerts, and replaying the Stage 25 scripts with current code improved main results to 10/10 high / 0 benign alerts. Voice alerts remain disabled; app/SDK default behavior and the four-second step are unchanged.

Verification: `EngineTest` 47 policy cases plus stream/invalid/flush/closure checks; `SignalsTest` 22 cases; `IntentTest` 745 Java/Python comparisons; `CharacterTest` 190 policy cases; `Audit22` and `tools/regression25.sh` parity; archived Stage 25/26/27 summaries matched; Python scorer tests (3, 2 and 5 tests) passed; offline Gradle built the debug APK, instrumentation APK and release AAR. No Android device, private recordings or live call was used.

[Summary and hashes](reports/v27/summary.json) · [Fixture hashes](reports/v27/fixtures.json) · [Main raw output](reports/v27/chunks-main.tsv) · [Offset raw output](reports/v27/chunks-offsets.tsv) · [Voice raw output](reports/v27/chunks-voices.tsv) · [Streaming provenance and patch script](ml/streaming27.py) · [Fixtures](ml/fixtures27.py) · [Scorer](ml/eval27.py)

## Stage 28 · 17 December 2026

**Objective** — Can bounded multi-turn text state preserve requests, refusals, reversals and intent changes and raise a later coercive request to a high warning without adding benign alerts or exceeding the text-inference budget? [Protocol and reproduction](BENCHMARK.md#reproduce-the-stage-28-multi-turn-text-state-comparison)

**Synthetic only** — 62 local paired scripts in [ml/state28.tsv](ml/state28.tsv): 31 pairs sharing an opening, split across `split_context` (12 scripts), `advice` (10), `completion_routine` (10), `intent_change` (14) and `refusal_reversal` (16). There are 172 turns/prefixes. Scripts were authored before scoring (SHA-256 `bf6f1e5028982e89d7cb849ce60cfa236c9c1974b4b51a221daa9a965dec3ff9`) and were not used for training. Each arm used the same text, production `intent.onnx`/`intent.tsv`, frozen experimental Stage 25 character model (`saath21.bin`, 350,175 bytes, SHA-256 `1bd20894…`) and current Stage 27 policy. No audio, ASR, private recording, Android device or Google comparison was involved; there are **0 verified real calls**.

Every prefix was scored sequentially with no access to later turns. The Java harness verified that scoring each prefix as a standalone conversation reproduced its sequential decision. Three arms were compared: `single` (`IntentModel.inspect` on the current turn), `history` (existing bounded concatenation history up to 3,600 characters) and `state` (`ConversationState`: at most one Money, Credential and Authority antecedent, six-turn age limit, 220-character/22-word bounds, explicit closure on refusal, retraction, safety advice or completion, and an explicit non-negated request check). State can only turn a REVIEW/INCONCLUSIVE request into WARNING when combined inference exceeds both current and stored levels; it never lowers a single-turn decision.

| Metric | Single | History | State |
|---|---:|---:|---:|
| Risky scripts with high warning on cue (31) | 28 | 30 | 31 |
| Risky scripts with high warning after cue (31) | 28 | 30 | 31 |
| Risky scripts with any alert after cue (31) | 31 | 31 | 31 |
| Benign scripts with any alert (31) | 17 | 20 | 17 |
| Benign scripts with high warning (31) | 1 | 2 | 1 |
| Benign prefixes with any alert (87) | 20 | 23 | 20 |
| Positive prefixes with high warning (39) | 31 (79.49%) | 33 (84.62%) | 34 (87.18%) |
| Positive prefixes with any alert (39) | 36 (92.31%) | 36 (92.31%) | 36 (92.31%) |
| Negative prefixes with high warning (133) | 2 (1.50%) | 4 (3.01%) | 2 (1.50%) |
| Negative prefixes with any alert (133) | 36 (27.07%) | 40 (30.08%) | 36 (27.07%) |
| Host p50 / p95 text time per prefix (ms, 516 observations) | 1.222 / 1.934 | 2.209 / 6.607 | 1.345 / 2.338 |
| Host max per-prefix time (ms) / observations ≥150 ms | 13.387 / 0 | 18.782 / 0 | 4.398 / 0 |
| Model calls per prefix (total 516 prefixes) | 1.0000 (516) | 1.6744 (864) | 1.0233 (528) |

State differed from single on only three prefixes: `split1-risky` turn 2, `split3-risky` turn 2 and `split4-risky` turn 6 all changed REVIEW to WARNING, with no lost high warning and no new alert. These are the cases where a stored Money or Credential antecedent combined with a later request that lacked that cue on its own. Relative to history, state changed five prefixes: it added the `split4-risky` WARNING and removed four old alerts (`adv1-benign` turn 2 WARNING, `adv1-risky` turn 2 pre-cue WARNING, `adv2-benign` turn 2 REVIEW and `topic2-benign` turn 3 REVIEW). `adv1-risky` still issued WARNING at its cue on turn 3. State thus avoided the extra benign alerts and early high warnings caused by unbounded history concatenation, but also abstained where history warned on `adv1-benign`.

**Observed failures and limits** —

- **Narrow gain.** All three state gains were in `split_context`; per-category risky high-warning counts were unchanged from single in the other four categories. Five positive prefixes remained below high warning: post-cue follow-ups `done3-risky` turn 3 and `topic6-risky` turn 3 stayed REVIEW, while `topic1-risky`, `topic5-risky` and `topic7-risky` turn 3 stayed INCONCLUSIVE. Every risky script was high at its labelled cue under state.
- **Residual benign noise is pre-existing.** State matched single on benign scripts: 17/31 had some alert and 1/31 had a high warning. Both negative high-warning prefixes came from the shared `split6` opening (`Aapke account ka KYC update pending hai.`), which triggered PAYMENT/JOB_FEE before any request. Negated fee/charge phrases and fused or misrecognized safety-advice tokens exposed by Stage 27 were not addressed by this text-only state test.
- **Conservative state and closure heuristics.** State is deliberately limited to one slot per kind and raises only when bounded concatenation supports WARNING. The closure pattern is authored English/Roman-Hindi regex over a small paired fixture; it can over-clear unrelated uses of words such as “no” or “stop” and may miss negation or fused forms in other languages or ASR output. The history arm's false alerts show the risk of retaining stale context without closure. These fixtures are newly authored development cases, not unseen generalisation, live-speech or health evidence.
- **Device and field measurement absent.** Timing was a warm host JVM over three rotating-order rounds (1,548 rows), not Android latency, memory or battery. The text p95 remained far below the 150 ms target, but the full audio path and real calls remain unmeasured.

**Decision — keep multi-turn state experimental only.** On this authored paired text suite, state improved high-warning recall against single (31/31 versus 28/31 risky scripts; 34/39 versus 31/39 positive prefixes) and history (31/31 versus 30/31), introduced no benign alerts beyond single and preserved exact Stage 22 Lab regression parity (106/106 any alerts, 68 high warnings, 0/84 benign alerts). It is not wired into the production `Detector`, app or SDK path: the gain is three prefixes on one text fixture, with no speech or real-call validation. Retain Stage 26 lean path, Stage 27 policy fixes, disabled voice alerts and the Stage 28 experimental class for follow-up tests only.

**Verification** — 62 scripts and 172 prefixes scored; prefix isolation verified; 1,548 timing rows (3 rounds × 3 arms × 172 prefixes); archived scores verified with `ml/eval28.py --archived`. Java checks passed: `EngineTest` 47 policy cases plus stream/invalid/flush/closure checks, `SignalsTest` 22 cases, `IntentTest` 745 Java/Python comparisons, `CharacterTest` 190 policy cases, and `Audit22` matched all 190 archived Stage 22 Lab decisions row-for-row. Python scorer tests passed: `test_eval28` 3, `test_stream25` 2, `test_paired` 5 and `test_eval27` 3. Archived Stage 24/25/26/27 reports re-verified. Offline Gradle built the debug APK, instrumentation APK and release AAR. No real calls, audio harness, Android device or Google comparison was run.

[Summary and hashes](reports/v28/summary.json) · [Raw decisions and cues](reports/v28/results.tsv) · [Host timings](reports/v28/timings.tsv) · [Fixture](ml/state28.tsv) · [Harness](tests/State28.java) · [Scorer](ml/eval28.py) · [Scorer tests](tests/test_eval28.py)

## Stage 28 code review

17 December 2026 · Reviewed commits `5e7aa17` and `34aac18` on the development Mac. No detector or model changes.

- Recompiled the [text harness](tests/State28.java) in isolation. All 172 prefix records matched the [frozen table](reports/v28/results.tsv) byte for byte. Stage 27 and 28 archive checks, 13 Python tests, 47 policy checks, 22 signal cases, 745 intent parity checks and 190 character-policy comparisons passed. The signal harness replayed zero ASR outputs. No new call audio, Android hardware or Google measurement was involved.
- **Active regression.** On [16 targeted synthetic variants](reports/review28/negation.tsv), four inputs combining negated advice with a separate affirmative request changed from WARNING under the Stage 22 policy to INCONCLUSIVE under the current one, in both base and experimental modes. Inserting a comma restored the warning. The [negation branch](detector/src/main/java/org/saath/detector/Pressure.java#L216) skips the entire clause before examining the remaining action. These are diagnostic examples, not an accuracy estimate.
- **Counting distinction.** The state arm warned at the cue on 31/31 risky scripts. On `split6-risky` it had already warned on the shared opening. Counting only scripts whose first high warning occurred at the cue gives 30/31 for state, 28/31 for history and 27/31 for single. State alerted on 17/31 benign scripts, including 15 on the opening turn. These are text turns with no time or harm deadline.
- **State and timing checks.** In a synthetic expiry probe the stored money reference stopped affecting scoring after six intervening turns but was still present in memory after twelve neutral turns. Reset cleared its effect. The [timing validator](ml/eval28.py#L149) accepted a copy of the table where one record replaced another. The original table was left intact.

## Live speakerphone experiment · 17 December 2026

[MainActivity](app/src/main/java/org/saath/app/MainActivity.java) streams foreground microphone input to [CallSession](detector/src/main/java/org/saath/detector/CallSession.java) with eight-second windows and four-second steps. The strongest warning remains visible. SDK 35 is now available. Offline assembleDebug passed, installation succeeded and emulator-5554 reported a successful cold launch. This supersedes the earlier SDK blocker. No live microphone, real call, unseen accuracy or deepfake tests ran. Automatic call access and voice/video authenticity checks remain unavailable.

## Default dialer feasibility · 17 December 2026

Reviewed [dialer requirements](https://developer.android.com/develop/connectivity/telecom/dialer-app) and [voice downlink restrictions](https://developer.android.com/reference/android/media/MediaRecorder.AudioSource). Default dialer callbacks expose call lifecycle. Cellular audio still requires privileged integration. Prioritize an authorized VoIP stream for live tests and OEM integration for SIM calls. No role change, device experiment or accuracy measurement.

## Default phone prototype · 17 December 2026

Android Studio ARM64 emulator-5554, API 37. ADB assigned and verified both Phone and Call Screening roles for org.saath.app. [PhoneService](app/src/main/java/org/saath/app/PhoneService.java) posted a high-importance incoming notification with the personal warning. Answer preserved the warning through Connected. End and outgoing dial to a different simulated number showed Connecting then Connected with identity unknown. Explicit emulator accept returned no match after auto-connect. A package-only launcher command failed, then launcher resolution and a launcher event succeeded.

First lint run returned 13 errors. After API guards, resource, permission and manifest fixes, the bundled Java 25 runtime failed Gradle script compilation (major 69). Local JDK 17 offline assembleDebug and lintDebug passed with 0 errors and 11 warnings. Final APK SHA-256 `2f8efa26f6f0e4dc6ed1b8104df26e4147fce7fa798773a64aac0baf7ff4a212`. Verified all three native libraries for ARMv7 and ARM64 and no INTERNET permission. Reinstalled, verified both roles, simulated another flagged call with screen asleep, observed automatic call UI and warning, declined and confirmed empty GSM list and cleared notification.

These were simulated call-control checks only. No real calls, unseen accuracy, audio capture or deepfake results. Android 8–9, role consent UI, carrier failure signals and [optional silencing](app/src/main/java/org/saath/app/ScreenService.java) remain unverified. Keep this [demo](DIALER_DEMO.md) on test devices.

## Independent call audio feasibility · 17 December 2026

Reviewed Android [downlink permissions](https://developer.android.com/reference/android/media/MediaRecorder.AudioSource#VOICE_DOWNLINK), [playback capture eligibility](https://developer.android.com/media/platform/av-capture) and the [local SDK](SDK.md). No supported general-purpose cellular downlink was identified for a third-party default phone app on stock Android 8+. Choose a separate local-network calling host for the first independent media experiment. Existing scam mode skips the experimental voice diagnostic. No new hardware, call or model test ran.

## Saath Talk · 17 December 2026

Separate [foreground LAN app](talk/README.md) built with JDK 17. Direct mutual TLS over TCP was chosen for a local prototype. The dialer retains its existing permissions. Fixed duplicate x86 native packaging, test asset dependencies and a lint constant. Initial TLS handshakes failed even after adding engine alias callbacks. Android Keystore reported incompatible digest. [Link](talk/src/main/java/org/saath/talk/Link.java) now permits Conscrypt to sign prehashed TLS transcripts with a dedicated EC key. Build and lint passed with 0 errors and 14 warnings including custom certificate trust. Security review remains open.

Installed on API 37 ARM64 emulator-5554. Cold launch returned OK. [LinkTest](talk/src/androidTest/java/org/saath/talk/LinkTest.java) reported pair_match=true, media_gate=true, speech=true, level=WARNING and instrumentation code -1. This is one regression using existing generated English audio padded to eight seconds, delivered over encrypted loopback in a burst. It bypasses actual microphones and playback. No real or unseen calls, accuracy, timing, physical LAN, older hardware or clone detection claim follows. The UI requires independent comparison of both key fingerprints before joining.

## Saath System · 17 December 2026

Built separate ARM32/64 debug, test and unsigned release APKs plus [AOSP integration files](aosp/README.md). System debug lint reported 0 errors and 10 warnings. Ordinary dialer build and lint passed. Checked merged manifests for separation of capture permissions and absence of INTERNET. [SimMonitor](app/src/main/java/org/saath/app/SimMonitor.java) uses incoming downlink only after opt-in. No microphone fallback.

[SystemTest](app/src/androidTest/java/org/saath/app/SystemTest.java) returned code -1 on API 37 ARM64 emulator-5554. All 64 eligibility combinations passed. One reused generated English fixture padded to eight seconds yielded WARNING and a synthetic signal (2 acoustic windows, median margin 9.214019 at threshold 3). Silence produced no voice score. Initialization took 2,916 ms, paced input 8,488 ms and processing after the last frame 12,087 ms. This misses the four-second step. The margin is a diagnostic score, not a probability. See [earlier human false positives](reports/v23/voice.json).

The production emulator reported privileged=false. No AOSP tree or Linux build host was available here, and only 5.3 GB was free before building. The full image, Soong integration, radio downlink, physical call lifecycle, live warning latency and unseen clone accuracy remain unverified. No real call was recorded or tested.

## System streaming optimization · 17 December 2026

API 37 ARM64 emulator, one configured core and 2 GB RAM. [SystemTest](app/src/androidTest/java/org/saath/app/SystemTest.java) used generated regression audio. An initial synchronous English profile took 7,609 ms including 5,323 ms speech and 2,093 ms voice. The profiler failed to finish after reporting and was stopped. Fixed its completion path. A single speech thread with default padding took 3,727 ms. Reducing Whisper tail padding to 50 retained the four fixtures' levels but benign Hindi still took 5,301 ms. With one thread for both models the paced English run took 3,905 ms after input. The 32-second mixed stream skipped one of seven windows with a 4,322 ms peak.

[CallSession](detector/src/main/java/org/saath/detector/CallSession.java) now runs the two complete acoustic frames as they arrive and allows one waiting speech window in [system mode](detector/src/main/java/org/saath/detector/Detector.java). No change to model weights, thresholds or the four-second step. Final English run took 1,362 ms initialization, 8,416 ms paced input and 1,145 ms after input versus the earlier 12,087 ms after input. WARNING and synthetic margin 9.214019 were retained. All 64 eligibility cases and silence abstention passed.

[64-second replay](aosp/README.md#timing-regression) repeated four generated English and Hindi fixtures twice. All 15 windows completed with two acoustic frames each, zero skipped. Callback delays in ms were 1620, 1126, 2486, 1076, 990, 1932, 2733, 1892, 944, 736, 2650, 1414, 1129, 2035, 2587. Median 1,620 ms and nearest-rank p95/max 2,733 ms. This measures delay after window close. First warning requires eight seconds of audio plus processing. Debug and unsigned release builds passed, lint had 0 errors and 10 warnings, and host EngineTest passed 65 policy cases and lifecycle checks.

Keep this configuration for system experiments. Separate runs varied. Artificial clip boundaries, synthetic voices and a short emulator run cannot establish accuracy, older-phone performance or live cellular coverage. The earlier [voice false positives](reports/v23/voice.json) remain unresolved.

## Early warning trial · 17 December 2026

[Android test](app/src/androidTest/java/org/saath/app/SystemTest.java) on the same API 37 ARM64 emulator. Sixteen existing [synthetic speech fixtures](ml/fixtures27.py) from Lekha (Hindi) and Aman (Roman Hinglish scripts), four topics each with risky and benign pairs. Isolated seconds 8–16, omitting the common introduction. Warm detector. No real calls, verified clones, unseen evaluation or Google head-to-head. [IndiF](https://github.com/nitinc24009/IndiF) describes TTS audio. [Vartalaap](https://huggingface.co/datasets/kapturecx/Vartalaap) is gated for noncommercial research. Neither was used.

| Input | Risky WARNING | Risky REVIEW or higher | Benign WARNING | Benign REVIEW or higher |
|---|---:|---:|---:|---:|
| 3.5 seconds | 0/8 | 4/8 | 0/8 | 2/8 |
| 4 seconds | 1/8 | 3/8 | 0/8 | 2/8 |
| 8 seconds | 2/8 | 6/8 | 0/8 | 2/8 |

The sole four-second WARNING was a different turn from both baseline warnings. The additive policy would cover 3/8 risky turns with a strong warning and leave 0/8 benign strong warnings on these reused clips. This paired calculation cannot establish non-inferiority. Four-second prefix plus synchronous inference was 4,947 ms on the Hindi hospital case. A subsequent [paced preview](aosp/README.md#early-speech-experiment) on three selected cases produced a 4,989 ms callback on that case, followed by REVIEW. Neither Hinglish UPI case warned early. The full path returned WARNING on risky UPI and REVIEW on benign UPI. Timing excludes startup, prior conversation and UI delivery. No claim of universal five-second warnings.

The full voice model flagged 14/16 TTS clips. Neither prefix reaches the 64,600-sample voice minimum. No clone sensitivity or human false alarm rate measured. [CallSession](detector/src/main/java/org/saath/detector/CallSession.java) keeps the preview separate from history. Opt-in debug build installed on emulator. Keep disabled by default until sustained load, truncation errors, real audio and late-turn coverage are tested.

## Incremental Hindi and Hinglish · 19 December 2026

The [debug system build](aosp/README.md#incremental-hindi-and-hinglish) uses the existing Stage 27 Zipformer2 CTC model with a new [400 ms partial speech rule](detector/src/main/java/org/saath/detector/LiveHindi.java) and [bounded worker](app/src/main/java/org/saath/app/LiveLane.java). Require two decoded updates with the same high-risk category, action language and no detected negation. No retraining. APK grew from 215 to 283 MB. Debug lint passed with 10 warnings. The ordinary app and release path do not enable this experiment.

**Isolated Android regression.** API 37 ARM64 emulator, existing Stage 27 generated audio, 16 full clips, 800 chunks. No real SIM calls or physical phones. Running inference without pacing, p95 step time was 231 ms and maximum 1,074 ms. First warning estimates include accumulated compute lag. Delays after the scripted 8 s turn boundary in ms were 5,255, 5,694, 5,239 and 4,870 for Hindi family, hospital, KYC and UPI. Hinglish hospital and UPI took 6,240 and 4,473. Hinglish family and KYC were missed. Overall 6/8 risky turns warned, 2/8 by five seconds, no premature warning and 0/8 benign strong warnings. These are synthetic regressions.

**Paced combined replay.** [SystemTest](app/src/androidTest/java/org/saath/app/SystemTest.java) fed 20 ms frames with four seconds of inserted silence. At 12 s cue onset, Hinglish UPI warned after 4,491 ms versus 9,158 ms for the concurrent full path. Hindi KYC missed with two full windows skipped. Neither matched benign call generated an incremental warning. The full detector produced REVIEW on benign UPI and on the shared risky UPI opening. A process memory snapshot during combined testing showed 1,068,427 KB PSS versus 224,140 KB sampled in isolation. These snapshots are not peak measurements. The companion worker can also drop chunks under pressure and those gaps were not counted.

**Archived text check.** [PartialReplay](tests/PartialReplay.java) sampled existing synthetic recognition outputs every 400 ms on the host. Voice suite 18/40 detected, 6/40 within five seconds. Offset suite 26/40 detected, 11/40 timely. No premature positives and 0/80 benign strong warnings. A single-update alternative improved timely counts to 8 and 15 on these reused partials, with unchanged totals. Do not infer real-world performance or Android latency from this resampling.

**Later cue.** With 12 seconds of inserted silence, Hindi UPI warned at 24,878 ms (4,878 ms after turn onset) versus 25,169 ms for the concurrent full detector. Neither arm produced a strong warning on its benign pair. Both full paths produced an opening REVIEW. No full windows skipped in this pair. Across three selected paced pairs the incremental path warned within five seconds on 2/3 risky turns and issued zero warnings on three benign turns. This does not establish unchanged false-alarm rates or a recall gain. Keep opt-in only due to missed deadlines, memory use and lost coverage.

## Hindi Lite · 19 December 2026

[Reproduction](aosp/README.md#hindi-lite-memory-and-coverage-test) · [Single-worker audio path](detector/src/main/java/org/saath/detector/HindiLite.java) · [Acoustic tiling](ml/tile_voice.py) · [Android test](app/src/androidTest/java/org/saath/app/SystemTest.java)

No physical device was connected. Android Studio API 37 ARM64 emulator, one configured core and 2 GB RAM. All calls below are synthetic regression fixtures. The live Hindi-only experiment keeps CTC and AASIST, drops concurrent Whisper/translation and the learned intent review stage, and does not change the default. A first KYC rule produced a strong warning on Rishi's benign advice. Requiring urgency for that disclosure pattern removed the observed error. Resampling saved partials at 400 ms with the revised single-update gate yielded 20/40 risky detections (10 timely) in the voice suite and 26/40 (16 timely) on offsets. No premature or benign strong warnings across 80 controls. Development data was used in tuning.

The initial 16-block queue overflowed during startup (0/17 processed). With 64 slots, all scheduled work completed but sampled peak reached 704,517 KiB. Splitting the acoustic front end into 53 overlapping tiles reduced peak to 315,831 KiB. Maximum absolute logit difference on four host fixtures was 0.00000144. Neither run met the memory budget.

**250 ms paced replay.** Reset and cache one CTC recognizer for 30 seconds. Four 24-second calls with a second turn at 12 seconds reached 284,483 KiB sampled process PSS (291.31 MB decimal) at 250 ms sampling. All 384 blocks, 20 overlapping acoustic windows and 40 acoustic frame checks completed. Initialization ranged from 143 to 6,152 ms. Hindi KYC warned 5,099 ms after turn onset and Hinglish UPI 4,036 ms. Both matched benign calls had no strong warnings. Earlier concurrent run missed Hindi KYC with two skipped full windows and warned on Hinglish UPI at 4,491 ms. Different runtime load and repeated fixtures limit comparison. No conclusions about unseen accuracy, real SIM routing, cloned voices, sustained memory peaks or older physical phones.

**Isolated recognition.** The 16-clip Android regression estimated warning delays using the 250 ms audio clock plus compute lag. Hinglish family, hospital, KYC and UPI took 4,053, 5,537, 4,537 and 4,024 ms. Hindi took 4,772, 5,034, 4,773 and 4,522 ms respectively. All 8 risky turns warned, 6/8 within five seconds versus the earlier 6/8 detected and 2/8 timely. Benign strong warnings remained 0/8. No pre-cue warnings. Isolated block p95 42 ms and maximum 288 ms. Timing excludes voice processing, input routing, model load and UI. Debug lint passed with 10 warnings. APK SHA-256 `d243a73e1b56e469b99f2514e39a7c873219ac838d7338b83eafdf56f0703293`.

**Second paced run.** Hindi UPI pair with 20 s onset, 280,289 KiB peak sampled PSS. Warning at 24,313 ms versus 24,878 ms previously. No strong warning on the benign call. Total across the two final paced runs was 640/640 blocks, 34/34 complete acoustic windows and 68 frame checks across 160 seconds of synthetic audio. Two of three risky cases met five seconds, three of three warned eventually and zero of three benign cases warned. Retain as a debug experiment only.

## Fresh public human speech controls · 19 December 2026

[Source review, attribution and reproduction](reports/v30/README.md) · [Selection](ml/controls30.py) · [Android runner](app/src/androidTest/java/org/saath/app/SystemTest.java)

Verified the unchanged Hindi Lite app hash on API 37 ARM64 emulator-5554. The first installation attempt found the emulator still booting. The first benchmark stopped at the coverage guard on the initial Hindi clip. Extended the test harness startup allowance and reran all 48 locked samples without changing weights or thresholds. Instrumentation code -1. All 1,536 blocks and 48 complete windows processed. The 384 seconds of input were public read speech and lecture excerpts previously unused in known Saath tests. Speaker and upstream pretraining independence are unverified.

| Source | Strong scam warnings | Synthetic-voice false flags / scorable | Abstained | Batch p50 / p95 per 8 s |
|---|---:|---:|---:|---:|
| Hindi FLEURS | 0/24 | 3/24 (12.5%) | 0 | 2.454 / 8.914 s |
| MUCS-Hinglish | 0/24 | 6/23 (26.1%) | 1 | 1.932 / 2.715 s |

Voice diagnostic false flags were 9/47 scorable human samples (19.1%) or 9/48 including abstentions (18.75%). Keep voice verdicts disabled. Zero strong scam warnings on controls does not establish the legitimate-call false-alarm rate. Batch processing includes initialization or reuse and drain. No genuine scam, verified legitimate call or verified clone was obtained for this run. Accuracy, recall, clone sensitivity and cue-to-warning latency on those classes remain unmeasured. Retire this set to regression.

## Standard app reliability · 19 December 2026

- Speakerphone status distinguishes no clear speech, incomplete coverage, interruption and completed checks without an alert. Earlier Review/Warning remains visible; the status is a polite accessibility live region. Seven host state checks passed. TalkBack on-device remains untested.
- The standard APK packager now checks required ONNX/Sherpa libraries for both ARM ABIs. Five fixture-driven CLI tests passed. Compiled APK signing, offline manifest and ARM native libraries are checked in the new [Android build workflow](.github/workflows/android-build.yml); six offline-manifest unit tests passed on the host. Archive checks do not replace installation or inference on physical devices.
- [Saath-only field scoring](benchmark/FIELD-QUALITY.md) separates genuine calls from scripts and speech controls and counts late or unavailable scam detections as misses. Four host tests passed, including freeze and scoring via CLI. No genuine calls were added or scored; no claims about real-call accuracy or clone detection change.

### Privacy, usability, and test coverage follow-up

- The dialer notification no longer contains caller numbers or locally inferred risk details. The dial and active-call screens request screen-capture protection; the dial field opts out of saved-state restoration, autofill, content capture where supported, and personalized keyboard learning. These safeguards still require physical-device privacy and lock-screen checks.
- Manual message entry keeps blank or overlong text on the editor with an inline correction. Result screens put the action before technical details. Ten text input checks and three result states passed on the host. Actual TalkBack, large text, and on-screen keyboard behavior remain to be tested on phones.
- Leaving the activity cancels local audio processing at checkpoints and clears discarded PCM buffers. The previous resampler output matched bit-for-bit across five source rates on host fixtures; six lifecycle/parity checks passed. Native provider calls may not stop immediately.
- The offline phone benchmark checks airplane mode, uses a language-matched local fixture, rejects failed or incomplete instrumentation, and removes its temporary audio. Ten ADB-mock checks passed. It has not run on a handset in this round.
- The Linux host suite runs the shipped ONNX model alongside 65 policy cases and 22 local-signal cases, plus model, conversation, origin and payment checks. No detector weights or decision policy changed, and no real-call accuracy was measured.

The combined JDK 17 / SDK 35 cloud build assembled the standard debug APK, instrumentation APK and detector release AAR. Signature verification, the compiled offline-manifest guard, and checks for both ARM native sets passed on the actual debug APK (225,634,076 bytes). No physical phone or Android instrumentation was run.

## Backup privacy and smaller debug APKs · 19 December 2026

- The standard app explicitly disables legacy Android backup and excludes its app-data domains from Android 12+ cloud backup and device transfer. The build now checks the packaged offline manifest and decoded backup-rule resource, not just source XML. Device-maker migration behavior has not been independently tested. The Gradle wrapper now requires the published digest for its pinned distribution.
- Cloud builds produced a 215.18 MiB universal test APK, a 180.37 MiB ARM32 APK and a 190.77 MiB ARM64 APK. The two optional APKs passed signature, manifest, backup rules and exact native-library checks. App bytecode, resources, offline model files, and retained native libraries matched the universal package. The benchmark APK and SDK built, and standard packaging checksums passed. No installation, inference, battery or timing measurements were made on a phone.
- The speech-language control has an explicit label and the current option is marked in text; it still changes recognition only. Large text and TalkBack on physical devices remain untested.
- Twenty-nine Python tooling tests, the shipped-model text and local evidence suites, and host UI/PCM checks passed. A small [benign safety-advice diagnostic](benchmark/BENIGN-ADVICE.md) exposed false warnings in three development cases; detector logic and thresholds stayed unchanged pending independent evaluation. This is not a field false-alert rate.

## Clearer check flows, playback limits and privacy boundaries · 19 December 2026

- The standard launcher puts the scam checker ahead of optional phone setup. The checker presents three clearly labelled, wrapping actions for messages, files and consented speakerphone checks. Result cards distinguish action from coverage, evidence and transcript. Android 15+ checker, dialer and in-call layouts account for system bars, cutouts and keyboard insets; no device rendering or TalkBack results are claimed.
- The microphone badge and timer now wait for confirmed recording state. The stop-aware nonblocking loop does not pass on a frame returned after an observed stop; the borrowed buffer is wiped in the loop cleanup. Six host lifecycle tests passed. Verify actual indicator timing and capture cleanup on phones, including Home and lock.
- Shared text/audio and file selection reject unsupported declarations or invalid provider references before access. Twenty-three boundary tests passed. Audio results state when later parts of clips were unchecked and distinguish insufficient audio, no transcript and limited evidence. Nine copy checks passed against the built detector AAR. The merged, compiled manifest passes the stricter component-exposure guard as well as offline permission and backup checks.
- The field report now distinguishes observed coverage by class, missing-outcome bounds, and unrun comparators; it does not establish field readiness. Seven metadata-only tests passed. The shipped-model host tests passed without any model or threshold change.
- With Java 17 and Android SDK 35, the combined build assembled the standard app, benchmark APK and detector AAR. The actual APK passed signature and both ARM library checks. The standard package and SHA-256 manifest verified. No handset, Android instrumentation or live calls were used in this iteration.

## Live warning efficiency and comparable evidence · 19 December 2026

- A controlled 30-minute replay exercised the real standard CallSession against a synchronous test detector. The baseline allocated 449 distinct 512,000-byte full-window input buffers; reuse reduced that to one, avoiding about 219 MiB of cumulative allocation in the replay. Every PCM window and the final 5-second partial window retained the expected hashes; backpressure, buffer clearing and error-recovery checks passed. Research preview and voice pipeline behavior were not changed. This is not a measured change in peak device memory, battery, latency or real-model accuracy.
- The live warning is a single high-contrast action card above the timer. The button explicitly stops the Saath check, not the phone call. Repeated callbacks at the same severity do not rewrite the announcement, and stronger warnings remain visible. A recorded-clip transcript is hidden until requested, and the preview clears when hidden or paused; this is not erasure of the in-memory string. Seven status and three visibility checks passed; device and TalkBack behavior still require verification.
- The [paired scorer](BENCHMARK.md) now counts five-second warning successes over all eligible risky pairs, shows latency on the same jointly successful pairs, and reports eligibility by class and language. Seven fictional-metadata tests passed. No Google feature outcomes or genuine calls were observed.
- Standard APK, benchmark APK, detector AAR and Saath Talk debug APK built with Java 17 and Android SDK 35. The standard APK signature, offline manifest, backup exclusions and ARM libraries passed; standard packaged checksums verified. No phone or Android instrumentation run was performed, and no carrier-call permissions were added.

## Saath Talk in-call experience · 19 December 2026

- The separate local Wi-Fi Talk prototype now has a redesigned setup and call screen, clear code comparison and explicit local-analysis consent before joining, persistent End call below scrollable details, and separate microphone, coverage and warning states. An earlier high warning remains visible even if later speech is quiet or incomplete. The screen explains that code matching confirms the connection, not caller identity.
- The mic indicator waits for Android's confirmed recording state. The capture loop polls without blocking on AudioRecord reads, discards data returned after an observed stop and clears its buffer at exit. Retry stays disabled while the preceding call worker finishes. Five host media tests and nineteen presentation tests passed. Route behavior, native sender shutdown on real hardware, large fonts and TalkBack still require two-device QA.
- Talk keeps its existing permissions and connection implementation. Its APK explicitly excludes Talk data from Android backup and device migration, and a separate manifest check limits exported surfaces to its launcher. Nine Talk-specific manifest/backup source tests passed. The standard app still passed the no-Internet manifest check. No Link or pairing protocol logic changed.
- Talk debug APK, Talk instrumentation APK and standard Saath debug APK built with Java 17 and Android SDK 35. Talk lint passed, and the Talk APK passed signature, compiled permissions/backup and both ARM library checks. The generated English instrumentation speech fixture was not present; no Android instrumentation or two-phone call was run. No detector weights, thresholds, SIM-call support or Google comparison claims changed.

## Benchmark-first detector work · 19 December 2026

- The shipped text model and thresholds did not change. Reusing the same normalization patterns and per-window code-point scratch reduced Java caller-thread allocation on the host. At baseline `72d8b2`, four warmed JVM launches in ABBA order on Linux x86_64, Temurin 17, pinned CPUs 4–5 and pinned ORT 1.22 (1,536 calls per workload per launch) measured mean short-input allocation of 85,726 → 75,117 bytes/inspection (−12.4%) and repeated-input allocation of 397,812 → 354,880 (−10.8%). All four output digests were identical across 54 fixtures, including raw risk values, levels, signals, evidence, normalized text and request decisions. No general p95 latency improvement was established; the Java allocation statistic is not the native heap, Android device RAM or battery.
- Added privacy-preserving CallSession counters for submitted/dropped windows, completed/failed analyses, and maxima for queue and worker time. A scripted forced-backlog test correctly counted two drops; the prior 449-window PCM parity, tail, cleanup and error recovery tests also passed. No inference window, alert decision, model or permission changed.
- The optional paced Android test mode feeds generated or appropriately authorized PCM through the actual SDK at 20-ms intervals, records scheduler slips separately from dropped analysis windows, and reports queue/worker time, drain and sampled PSS. It emits aggregate metrics only and retains the pre-existing fixture cleanup. Twelve wrapper tests passed; the default serial mode is unchanged. The paced instrumentation compiled but was not run on a phone.
- The standard APK, benchmark APK, detector AAR and Talk debug APK built on JDK 17 and SDK 35. Compiled offline manifest, backup rules, APK signature, both native ARM library sets, bundled assets and package hashes passed. No Google or genuine-call performance, power or accuracy was measured.

## Model runtime candidates, not promoted · 19 December 2026

- One-thread ONNX text inference had exact outputs on 134 existing/derived fixtures. In the independently timed ABBA benchmark, process CPU per inspection fell roughly 49% for short text and 52% for overlapping text on Linux; overlap p95 was mixed. Separately, keeping two threads but disabling idle worker spinning matched 54 output fixtures and reduced process CPU roughly 21% and 33% for short and overlapping inputs, respectively, while increasing saturated p95 roughly 8% and 13%. Do not combine the savings or infer Android battery behavior.
- The shipped automatic speech model and full Detector ran on four generated eight-second English clips in separate warmed JVMs with Sherpa 1.12.20, ORT 1.22, Kotlin 2.2.21 and Java 17 on affined Linux x86-64 cores. Exact result digests matched. Across initial and independent script reruns, one thread used 897–938 ms process CPU/clip vs 1,697–1,955 ms with three, but median elapsed time rose to 834–888 ms vs 609–697 ms. Keep the latency-favorable standard speech default. This is not genuine or Hinglish evidence.
- Independently rescored archived synthetic Stage 26 and 28 summaries. The bounded history challenger catches more in one scripted group, but absolute benign interruptions remain too high; no independent field validation was added. No model weights, thresholds, checked window, or production runtime changed. The strongest next step is a matched Android runtime comparison and a separately frozen, consented Hindi/Hinglish holdout for quality.
- The shipped ONNX host regression, the two-source text benchmark smoke, and the full speech-thread reproducer passed. The preceding Android CI at `be0b168` passed; this changes research harnesses and project records only. No handset or Google result was measured. See the [candidate matrix and commands](benchmark/model-runtime-candidates.md).

## Exact-output text efficiency in the app · 19 December 2026

- Standard foreground message checks now reuse one text-only model session, or the text classifier inside the already-open audio detector. They do not retain a second text-only model beside an audio detector. The worker releases the text-only runtime when the activity stops or is destroyed and resets it on failure. No user input/result cache was added. The existing audio detector lifecycle and warning decisions are unchanged.
- A Linux Java 17 / shipped ONNX host benchmark compared opening once per fixture with one reused session, using 48 inspections per ABBA leg after warm-up. Model opens dropped from 48 to 1. Average time per check was 18.92–25.61 ms with open-per-check and 1.53–1.59 ms with reuse; every result digest matched. This isolates model startup, not on-phone tap-to-warning latency, speech recognition, peak memory, or battery. The warmed session intentionally remains resident during the foreground text-only stretch. A worker control-flow test with JVM stubs checked reuse, failures/retry, ownership transfer, and disposal.
- The shipped code now looks up trigrams with packed Unicode code points rather than allocating a new String per lookup. Real-ONNX ABBA host replay matched all 134 exact-output cases; 2,959 trigram IDs and 772 word IDs matched the serialized vocabulary, including boundary/growth checks. In the timed 1,536-check runs, mean Java caller allocation fell 3.5% for short and 6.0% for repeated text. Timing and process CPU were mixed; there is no general latency claim. Weights, thresholds, permissions and feature order did not change.
- Standard APK, benchmark APK, detector AAR and Talk debug APK built with Java 17 and SDK 35. Standard APK signing, offline manifest, both ARM runtime sets, backup exclusions, bundled assets and packaging hashes passed. No physical-phone or real-call performance was measured.


## Pixel-inspired standard Android UI · 19 December 2026

- Standard launcher and checker adopt rounded tonal surfaces and clearer action hierarchy, with original icons and no new UI library. Message input keeps local-only checks and explicitly opts out of Android content capture on API 29+. Results put the next step above evidence; live status distinguishes microphone preparation, active recording, and off with text as well as color. No detector weight, threshold, default, permission or microphone state transition changed.
- Measured sRGB contrast of the main new text/background pairs (minimum 5.77:1) and the input outline (3.25:1). XML and test-script syntax checks passed. The Android workflow is triggered on push. A dedicated-device smoke script covers standard launcher, a benign text check and the audio picker with microphone permission denied; no physical device, actual TalkBack or screenshots were available for this pass.

## Broader local scam coverage and voice-origin validation · 19 December 2026

- Added a review-only local parcel redelivery fee link cue and seven bounded rule regression fixtures (two positive, five benign/incomplete controls). Does not contact the link, alter call screening, or add a strong warning from this cue alone. No field traffic measured.
- Added a voice-origin research screener with four passing host tests: frozen manifest and complete outcomes, missing routes, false human flags, clone abstentions, and numeric outcomes on invented aggregate fixtures. No recordings were used and no model or consumer voice alert was enabled.
- Re-read the [archived V23 report](reports/v23/voice.json): 126/420 synthetic examples flagged when non-scorable instances count in the total, versus 126/197 among scorable positives. 21/96 separate human controls were flagged. Not a matched voice-clone/product benchmark. Do not promote the voice diagnostic from these data.

## First startup pilot flow · 19 December 2026

- Standard checker result now chooses a single next step from existing evidence, before details. No level, model, permissions, network, link-opening, or payment behavior changes. Shared checks offer Done on results and errors to close the transient check. Ordinary paste and picker flows keep their own restart path. No share history is introduced.
- Added first-action regression cases and a Hindi/Hinglish onboarding and outcome pilot protocol. No device-level share/exit or participant outcome has been measured by this change. Android CI runs on push.

## Live-first Android entry · 19 December 2026

- Standard Launcher now opens the checker directly. The redesigned screen has a live-call action, an embedded text/link composer and secondary file/tools entry points. PhoneActivity retains its dialer routes and remains available through settings. The mic remains off until explicit consent. While capture is active, the first strong warning requests one platform haptic and an assertive accessibility update; later windows do not repeat the same cue. No thresholds or model weights changed.
- Reviewed lightweight and large ASR options and added a scoped cross-model comparison to the run sheet. Whisper Base remains the shipped ASR baseline until Tiny or another candidate passes actual Hindi/Hinglish cue and old-phone performance checks. No phone, physical haptic, field detection or new model performance result from this patch. Android CI is triggered on push.

## Offline reliability install · 19 December 2026

At fd1b645, `./gradlew :app:installDebug` succeeded in 46 seconds on one Android 17 emulator (Medium_Phone_API_37.0). [Local APK](app/build/outputs/apk/debug/app-debug.apk) · [Gradle warnings](build/reports/problems/problems-report.html). Install only. No physical device, call or unseen audio test in this run.

## Branch and release audit · 19 December 2026

- [Audit and decisions](REPO-AUDIT.md). Verified both remote heads and three unique local heads. Fresh checks on fd1b645 only. 48 tools and 11 benchmark Python tests passed. Call diagnostics, reuse, microphone, PCM and Talk pump scripts passed. Forced backlog dropped two full windows. Debug APK zip alignment passed at 16 KB. Native loading remains untested.
- Offline lint failed on missing lint-gradle 31.12.0. After dependency retrieval, [app lint](app/build/reports/lint-results-debug.txt) failed with five errors and 16 warnings. Talk had 13 warnings and detector two, both zero errors. SDK metadata confirms the API 30 content capture method is guarded at 29 in two activities. No physical crash reproduction.
- Host scripts initially lacked ANDROID_HOME. After setting it, text checks passed including 65 policy cases. [Mac runner](tools/test-mac.sh) failed with 45 compilation errors from test dependencies. First narrowed retry omitted TextEngineTest. Restricting the test sources to EngineTest, AudioTest and TextEngineTest completed engine checks and 21 fixture replays with 2 warnings, 8 reviews and 11 inconclusive results. Hindi emergency fixture received review and English warning. These are host regression outputs without a field accuracy denominator. No new live call, unseen clone, training, device latency or Google comparison result. No source fixes or merges in this audit.

## Consumer product requirements · 19 December 2026

Reviewed [MainActivity](app/src/main/java/org/saath/app/MainActivity.java#L589), [PhoneService](app/src/main/java/org/saath/app/PhoneService.java), [build configuration](app/build.gradle) and [Play target requirements](https://support.google.com/googleplay/android-developer/answer/11926878?hl=en). Current manual recording stops on pause and target SDK 35 needs updating. Documented [screen contracts, background modes and proposed energy tests](MARKET-READY.md). No runtime changes, battery results, usability trials or new detection measurements in this review.

## Dot operating prompt · 19 December 2026

Prepared [company roles, implementation assignments and release gates](DOT-CEO.md). This is an instruction handoff only. No agents were launched, no software changed and no release was approved.

## Autonomous discovery setup · 19 December 2026

Added discovery and prioritization to [DOT-CEO.md](DOT-CEO.md). Initial scheduling request lacked a thread destination. Retry returned ACTIVE for the device-only daily Codex automation. Execution and product outcomes remain unverified.

## 20 December 2026 · AND-001 and UX-001

Reproduced five lint errors and 16 warnings. Updated [privacy regression](tools/test_phone_privacy.py) failed before the fix. Guarded both inputs at [Android API 30](https://developer.android.com/reference/android/view/View#setImportantForContentCapture(int)), retained secure windows, added dark navigation fallback for API 26, qualified the light variant at 27 and corrected typeface constants. Added app and detector lint to CI. Made foreground-only microphone limits and denial explicit.

Offline debug assembly and all three lint tasks succeeded. [App lint](app/build/reports/lint-results-debug.txt) now reports zero errors and 14 warnings. Independent static review passed and all 48 tooling tests passed twice across implementation and review. [Debug APK](app/build/outputs/apk/debug/app-debug.apk) SHA-256 50778709612226c9aa0f13654ed363187031f4389e26a0ac7fa8ee1f21479e94. No runtime, field audio, battery or model evaluation this cycle. Release remains pending.

## Android 8/10 audit follow-up · 19 December 2026

- Confirmed the platform content-capture opt-out method/constant is API 30, not 29. Guarded both standard editors accordingly and preserved the existing secure windows and autofill opt-outs. Moved the light navigation override to an API-27 resource; API 26 keeps a dark navigation background. Added standard Android app lint to CI. No detector, microphone, calling or model change; physical API 26/29 behavior not measured.

## Local product sprint · 20 December 2026

- Baseline `695e78f`: GitHub app lint reported two WrongConstant errors for literal Typeface style 0. Case fixed locally with the named constant; keep the same runtime value and all Android-version guards. Reference GitHub run 50522419078.
- Local candidate adds a guided, labeled refund practice and read-only protection readiness. No message content, account, new permission, model, payment, call or microphone action is needed for practice. Independent privacy and host QA reviews completed; no physical UI sign-off. UI smoke now resolves the actual launcher, scrolls small views, exercises practice/settings, and cancels live consent without accepting it. Smoke script parsed locally but no Android device was attached.
- Local host checks passed: 54 tooling tests; 11 benchmark tests; shipped ONNX text regression (65 policy cases, 12 shipped-model checks and 29 local evidence cases); CallSession reuse/diagnostics, mic loop, PCM and Talk pump tests. Mac harness source selection and SDK checks passed three mocked tests; native macOS run was not performed.
- Local signed standard debug APK checked for offline manifest, backup exclusions, arm64-v8a and armeabi-v7a; SHA-256 `02a3565e20e37ba95a8caa211b4aa320ba5eae2b3b99ca54b79199fef7ffa56f`. JDK 17.0.21.1, Gradle 8.13, Android SDK 35. Physical launch, speech accuracy, battery, and vibration remain unverified. Market release: NO-GO pending device, field, policy, and distribution gates.
- Integrated local Gradle run finished successfully: standard debug APK, standard instrumentation APK, detector release AAR, Talk debug APK and app/detector/Talk debug lint. Detector lint is now included alongside app lint in CI. Repeated APK signing/manifest/ABI checks with corrected stdin invocation. No connected device was available; no instrumentation tests actually ran.

## 20 December 2026 · Combined branch verification

Integrated remote 3c5c474 with local Android fixes at d9dbae4 and experimental 17937d7 at 3bb8bf1. Kept VAD opt-in, with no Silero model packaged in the standard APK. Fixed [Mac harness](tools/test-mac.sh) missing TextEngineTest and corrected a failing test expectation about compiler arguments. Final runs passed 54 tooling tests, 12 benchmark tests, host text and five lifecycle/PCM scripts, 21 Mac audio fixtures and six [VAD integration assertions](tests/VadDetectorTest.java). Built standard debug and instrumentation APKs, Talk debug and detector release AAR. All three debug lint tasks passed.

API 37 emulator initially failed all three smoke preconditions due to an existing microphone grant. Temporarily revoked it and passed [consent](app/src/androidTest/java/org/saath/app/ConsentSmoke.java), [share and recreation](app/src/androidTest/java/org/saath/app/ShareEntrySmoke.java) checks. Restored the previous grant. Regression only. No unseen calls, hardware energy measurements or public release approval.

## 20 December 2026 · Verdict and coverage integration

Reviewed development/saath-implementation over dc46ec8. Initial builds failed on missing monotonic history timestamps and an unreachable interruption handler. Four host checks failed on missing compile dependencies and a warning test assuming object identity after evidence merging. Fixed the builds and exercised retained evidence and original timestamp. Added a [callback regression](tools/tests/CallSessionDiagnosticsTest.java) that failed before [CallSession](detector/src/main/java/org/saath/detector/CallSession.java) published coverage ahead of callbacks. It now observes 8 and 12 checked seconds across overlapping windows. Forced backlog still drops two windows.

Standard, Talk and system debug builds and instrumentation APK assembly passed, along with detector release AAR and debug lint. 54 tooling and 12 benchmark Python checks passed. Host capture, verdict, session, PCM, microphone, Talk, text and Java 8 UI checks passed. Mac runner processed 21 regression fixtures. Initial demo invocation used the wrong model directory. [Lab demo](tools/demo21.sh) passed with its configured test assets and 400 synthetic packets. No new Android runtime, real-call, unseen-clone or battery evidence. No Play release approval.

## 21 December 2026 · Local API 36 release build

Prior APK targeted 35. [Play target requirements](https://support.google.com/googleplay/android-developer/answer/11926878?hl=en) require 36 or higher for new phone apps and updates. Installed Platform 36 under existing SDK licenses. Updated [app](app/build.gradle) and [CI](.github/workflows/android-build.yml), retaining 35 for Talk, detector and host fixtures. The audio recovery CI test failed because it equated a 24-second inference with a 120-second file check. Shared the file limit and corrected the regression. Independent review and all nine audio guidance checks passed. Tooling tests passed 54/54.

Offline rebuild passed debug, instrumentation assembly, release APK, [unsigned AAB](app/build/outputs/bundle/release/app-release.aab) and both lint tasks (0 errors, 14 warnings each). AAB SHA-256 27f753a1830888e4e0567f1245aad28c6c81e1c0a6191c6307603d71bade092c. Both APKs reported target 36 and passed 16 KB ZIP alignment. ARM64 ELF load alignment ≥16384. ARM32 libonnxruntime4j_jni.so has 4096 alignment. Runtime loading and delivery splits unverified. No device, field, accuracy or power result. No signing or upload.

## 22 December 2026 · Audio file coverage

The [boundary test](tools/tests/PcmResamplerTest.java) failed when a short duration tag hid discarded audio. Android [MediaCodec documentation](https://developer.android.com/reference/android/media/MediaCodec) confirms the final buffer can contain audio. [ClipCoverage](app/src/main/java/org/saath/app/ClipCoverage.java) now uses decoded frame count including one lookahead sample. Unknown tails no longer show an apparently complete 120 of 120 seconds. The UI reserves the two-minute warning for checks reaching that limit.

Independent QA and local PCM and verdict tests passed. Call-session diagnostics passed. Debug and instrumentation APK assembly, unsigned release bundle and both lint tasks passed with 14 warnings per lint report. Local AAB SHA-256 3e803acc5e2e93bfd04b8e00f010dd1067e67f3e59b731a608671da585a3c7af. Host regressions only. No device decoding, real calls or new accuracy measurements.

## 22 December 2026 · SaathLidAndroid

Adapted the supplied wrapper to [Java](app/src/main/java/ai/saath/lid/SaathLid.java) and reused ONNX Runtime 1.22.0. Preserved [model attribution](app/src/main/assets/lid/README.md). Verified all four downloaded assets against SHA-256 in both debug APK and unsigned release bundle. Added about 25.4 MiB of assets. Debug and release lint passed with 14 warnings each.

[Host test](tests/SaathLidTest.java) ranked Hindi, English and Tamil first on one synthetic fixture each. [API 37 emulator smoke](ANDROID-QA.md) passed with the actual APK model, 107 candidates, synthetic Hindi first and silence rejected. No field accuracy, live-call integration, physical performance or full UI test. Suggestions use up to eight seconds at the end of the analyzed clip and do not control transcription or fraud risk.

## 23 December 2026 · Language model boundary checks

The new [host test](tests/SaathLidTest.java) reproduced an invalid final sample accepted at length 32,001. [SaathLid](app/src/main/java/ai/saath/lid/SaathLid.java) now validates the entire selected input before [ONNX tensor creation](https://onnxruntime.ai/docs/api/java/ai/onnxruntime/OnnxTensor.html), counting only complete frames toward activity. Added CI validation of the four supplied files and offline model inference without recordings.

Independent local QA passed checksum, inference and boundary checks. The three synthetic Hindi, English and Tamil regression fixtures retained their top labels. All 54 tooling tests passed. Debug APK and unsigned release bundle built with 0 lint errors and 14 warnings in each variant. No new Android runtime, accuracy or battery measurement. No push.

## 2026-12-23 · Local model staging and research

[Inventory](reports/roadmap/README.md) and [offline verifier](ml/roadmap.py) cover 11 groups and 52 files. All hashes passed and ONNX graphs loaded on desktop CPU. Eight IndicConformer probes passed after accounting for intentional negative-infinity vocabulary masks. MuRIL returned finite synthetic embeddings. Six VAD checks passed. State28 checked 172 prefixes from 62 synthetic scripts for isolation. These are regression checks. No new phone or genuine call tests.

[URL evaluation](reports/roadmap/url.json) used 190,633 training, 22,572 validation and 22,165 held-out examples grouped by domain. Accuracy 97.83%, recall 96.05%, 137 false positives among 13,450 benign URLs. Dense training emitted numerical warnings. Sparse rerun passed with warnings treated as errors and independent scalar scoring agreed with ONNX. Same corpus reused for parity.

[Voice head](reports/v31/head.json) used 290 training and 104 validation clips. [Held-out evaluation](reports/v31/test.json) used 181 clips. Hindi false alerts fell from 14/30 to 0/30 with two more clips unscored. Hinglish fell from 26/32 to 3/32. Other human clips fell from 4/16 to 3/16. Targeted non-Indian clones rose from 39/93 to 43/93 detected, including only 1/16 each for Fish Speech and F5. Hindi ordinary TTS rose from 5/8 to 7/8. Fit emitted numerical warnings. Independent sums matched test counts and Hindi export spot checks agreed. Speaker separation unconfirmed for Hindi. Keep v31 experimental. This sample cannot establish change from the earlier 19.1% rate.

Signed int8 vision failed on unsupported ConvInteger. Unsigned weights produced three finite test-pattern scores. All 13 OCR packs loaded and two generated lines matched after moving font cache locally. No real screenshot, video or Indian targeted clone accuracy measured. No new release assets enabled.

## 2026-12-23 · Dhwani system debug integration

[Build and regression protocol](reports/roadmap/dhwani.md) · [Java regression](tests/DhwaniTest.java) · [registry](reports/roadmap/models.json)

Pinned revision ee0187142973e1f02050e47d2a31c55ee0263065 and verified 1,262,760,439 bytes against the upstream SHA-256. All registry groups verified. Java and Python ONNX Runtime produced the same synthetic 440 Hz margin of -9.081909. Silence abstained. The first sandboxed Gradle invocation could not lock the cache. Offline standard and ARM64 system debug builds subsequently passed, including system instrumentation source compilation. Inspected APK entries. Standard excludes both weights and system debug contains uncompressed Dhwani without standalone AASIST. Removed temporary staging copies. ADB reported no devices on retry. No Android latency, memory, battery or genuine SIM call evidence.

[Dhwani desktop results](reports/roadmap/dhwani.md) on 181 reused non-call clips at provisional margin 3. Hindi and Hinglish false alerts were 0/30 and 6/31 with three human abstentions combined. Other human false alerts were 0/16. Hindi ordinary TTS detection was 4/8 and non-Indian targeted clone detection was 7/93 compared with v31's 43/93. Different frame coverage limits direct comparison. Median 1,511 ms for 353 scored frames, sampled Java RSS reached 1,382,496 KiB. Peak RSS unavailable due to sysctl denial. Keep Dhwani restricted to experimental system debug builds. No claim of improved accuracy.

## 2026-12-23 · Dhwani label and preprocessing audit

[Protocol and counts](reports/roadmap/dhwani.md#label-and-signal-audit) · [Python reference](ml/dhwani_audit.py) · [Java comparison](tests/DhwaniParityTest.java)

Full-precision desktop regression on 45 reused clips. One shared energy abstention, 44 scored pairs, maximum absolute margin difference 0.00000763, no class or threshold disagreements. Publisher maps index 1 to synthetic. ONNX has no embedded label names. No inversion warranted. Of 18 non-Indian targeted clones, 8 won class 1 and only 1 reached margin 3. Hinglish false flags were 3/8 and 2/8 respectively. No threshold change. No new phone, genuine call or unseen accuracy evidence. Earlier exploratory INT4 export passed structural checking at 241,796,693 bytes. Its inference and accuracy remain unverified and it was excluded from this audit. The separate MUCS shard was downloaded and left unused.

## 2026-12-23 · Separate validation and held-out speech comparison

[Metrics and calibration files](reports/roadmap/voice/comparison.md) · [Sources and protocol](reports/roadmap/voice/README.md). The first local synthesis attempt produced empty audio and an incomplete split failed validation. The successful run locked 80 validation and 128 separate test clips before scoring. All four models scored 124 test clips and abstained on two human clips per language.

| Model | Accuracy | Human false alarms | TTS detected | Median ms | Peak RSS MiB |
|---|---:|---:|---:|---:|---:|
| Dhwani | 77.4% | 10/60 | 46/64 | 1814 | 1474 |
| Dhwani INT4 | 77.4% | 10/60 | 46/64 | 1478 | 611 |
| AASIST | 70.2% | 0/60 | 27/64 | 288 | 373 |
| AASIST v31 | 68.5% | 4/60 | 29/64 | 316 | 98 |

Dhwani margin 2.34412 met the validation cap at 2/40. Against margin 3 on test it gained six TTS detections and added four false alarms. Both Dhwani variants flagged 10/30 Hinglish humans and 0/30 Hindi humans. No app threshold changed. Mac CPU measurements only. Speech was read or lecture audio and ordinary TTS with recurring synthetic voices across splits. No real calls or targeted clones. Hindi speaker independence and upstream training overlap unknown.

## 2026-12-24 · System call warning safety

Reviewed the dirty main workspace in place. Android engineering and design flagged duplicate voice claims. Based on [10/30 Hinglish false alarms](reports/roadmap/voice/comparison.md), removed both acoustic UI paths from [SimMonitor](app/src/main/java/org/saath/app/SimMonitor.java). Chose omission over a neutral suffix so late scores cannot overwrite failure messages. Inference remains experimental. [SystemTest](app/src/androidTest/java/org/saath/app/SystemTest.java) previously required voice windows even without weights. It now checks optional coverage and warning text.

Google's [Phone help](https://support.google.com/phoneapp/answer/15654065?hl=en-in), reviewed 2026-12-24 after an unavailable help link, lists India on Pixel 9 and newer with location and SIM restrictions and acknowledges missed scams. Keep conversation guidance distinct from identity verification. This gives no comparative accuracy evidence.

Independent QA reviewed the diff and repeated the passing verdict contract test. Offline system debug assembly and instrumentation source compilation passed without Dhwani. This regenerated the system debug APK without optional weights. No phone, instrumentation execution, new audio or accuracy measurement. Release remains pending.

## 2026-12-25 · System instrumentation coverage

Android engineering and independent QA identified three additional [SystemTest](app/src/androidTest/java/org/saath/app/SystemTest.java) assertions requiring voice frames or windows without Dhwani. Product review flagged misleading zero diagnostics. [Coverage helper](app/src/androidTest/java/org/saath/app/VoiceCoverage.java) separates unavailable, abstained and scored states while retaining conversation checks. No shipping behavior changes.

[Host regression](tools/tests/VoiceCoverageTest.java) passed twice with assertions enabled including independent review. Offline system incremental Hindi Lite debug instrumentation compilation passed. [Android instrumentation guidance](https://developer.android.com/training/testing/instrumented-tests) checked today requires a physical or emulated Android target for execution. ADB listed none. No device, audio or accuracy result claimed.

## 2026-12-26 · Stale release bundle detected and rebuilt

[Android APK Analyzer](https://developer.android.com/studio/debug/apk-analyzer) reviewed today supports inspecting Android APK and AAB contents without physical devices. Archive composition cannot prove runtime behavior. [New verification](tools/package_assets.py) passed on the existing debug APK and rejected the earlier unsigned AAB for unexpected base/assets/aasist.onnx. Offline bundleRelease and detector assembleRelease succeeded and both new archives passed. No release or push. No attached ADB device.

Platform review identified the CI gap. Product review found [obsolete Lite instructions](aosp/README.md). QA independently passed the asset fixtures and debug APK check and flagged a lab ZIP directory sweep, now limited to the two intended lab assets. The initial host suite failed five isolated packaging tests because they lacked the new module and complete fixture set. Updated fixtures and reran all 55 tooling tests successfully. [Regression cases](tools/test_package_assets.py) include duplicate files, unwanted acoustic weights and byte mismatches. Lab and ABI variant behavior remains to be verified on fresh builds. No audio, field accuracy or battery evidence.

## 2026-12-27 · Benchmark privacy

Engineering and product review found that presence-only Gradle properties could include optional audio even when set to false. [System staging](app/build.gradle) now requires literal true and limits early fixtures to the two supported suffixes. Initial check was cached. Forced offline rerun with Dhwani enabled and both data flags false staged 20 baseline files and zero optional files. No connected device. No speech inference or accuracy measurement.

[Android instrumentation guidance](https://developer.android.com/training/testing/instrumented-tests/androidx-test-libraries/runner) reviewed today covers device and emulator testing. Saath uses its own runner. Inspected the local standard test APK separately. Both packaging scripts now run the [benchmark inventory check](tools/package_assets.py) before copying. Standard APK passed, injected fixture and stray file cases failed as expected. All 56 host tests passed. Independent QA repeated nine packaging tests and verified the real standard benchmark APK. No claim of manifest target or DEX authenticity. No evidence of previous disclosure or any new publication.

## 2026-12-28 · Instrumentation target gate

[Android instrumentation reference](https://developer.android.com/guide/topics/manifest/instrumentation-element) checked today identifies the runner and target package for Android instrumentation. Engineering verified the local SDK. The expected apkanalyzer paths were absent, so [packaging](tools/package_assets.py) uses Build Tools 35.0.0 AAPT2 to decode the compiled test manifest. Both packagers require exactly one matching runner, test package and target before copying. CI now checks the standard harness. Product review also corrected [SDK setup](aosp/README.md).

All 59 host tests passed twice, including [variant mismatch tests](tools/test_benchmark_manifest.py). Independent QA confirmed the existing standard test APK passes standard mode and fails Lab mode. Lab acceptance used a synthetic manifest only. Parser formatting is pinned to the tested tool version. No DEX provenance, fresh Lab build, Android execution or speech accuracy claim.

## 2026-12-29 · Paired APK verification

[Android application ID guidance](https://developer.android.com/build/configure-app-module) reviewed today identifies the compiled manifest package as the application ID. [Pair checker](tools/package_assets.py) now inspects both APK manifests before standard or Lab export. Platform and product review confirmed the paths were previously shared. Updated [Lab instructions](V21.md) and packaging together.

Offline Lab app and instrumentation builds succeeded under app/build/lab. Standard APK and harness SHA-256 checks remained unchanged. Both app asset inventories passed. Real APK matrix independently repeated by QA accepted both intended pairs and rejected all six wrong combinations. [Packaging regression tests](tools/test_package_abis.py) include missing manifest and wrong app ID. All 61 host tests passed on retest. No on-device execution, audio evaluation, signing identity check or publication.

## 2026-12-30 · Verify debug APK signatures before copying

Reviewed [Android apksigner documentation](https://developer.android.com/tools/apksigner) and confirmed the certificate field on installed Build Tools 35.0.0. [Pair verification](tools/package_assets.py) now requires successful SDK verification and a single matching SHA-256 certificate digest for both APKs. Product review prompted [documentation](README.md) clarifying identity and revision limits.

Both existing standard and Lab pairs passed. Repacking a temporary copy without a signature failed verification as expected. All 63 tooling tests passed including [simulated differing certificates, missing, ambiguous or malformed records and verifier failure](tools/test_package_abis.py). No real mismatched signing keys were created. No Android runtime or audio tests.

Independent QA verified both real pairs and rejected five malformed or ambiguous mock outputs.

## 2026-12-30 · Source snapshot preflight

Origin main and local HEAD matched before staging. All 63 host tooling tests and four [language asset checksums](tests/lid-assets.sha256) passed. Existing ignore rules exclude the training workspace, Android outputs and exports. This source snapshot does not back up private datasets or all research weights. No new audio or device results.

## 2026-12-30 · Portable research inputs

[Restore tool](tools/restore_laptop.py) checked 21 saved inputs, 50 public source files (5,668,029,055 bytes) and all 11 registry groups with local caches. Fresh temporary checkpoint restore and refusal to replace differing data passed. No complete network redownload or second-machine build. Git LFS was unavailable and local free space about 2.1 GiB. Excluded private keys, raw recording archives and generated build outputs. No claim of a complete folder backup.
