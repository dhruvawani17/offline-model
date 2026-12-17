# Saath results

Updated 17 December 2026 · [Work plan](plan.md)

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
