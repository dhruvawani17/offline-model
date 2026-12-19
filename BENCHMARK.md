# Saath in-call safety benchmark · v1

Use the [sustained efficiency run sheet](benchmark/efficiency-run-sheet.md) for authorized device sessions. The published comparison remains unmeasured until equivalent routes, predeclared outcomes, and independent phone measurements exist.

[Work plan](plan.md) · [Run log](results.md) · [Paired scorer](ml/paired.py) · [Synthetic scenarios](ml/stream25.tsv) · [Multi-turn fixtures](ml/state28.tsv)

**Question** — When a conversation becomes dangerous, which system warns the user in time, and how often does it interrupt a legitimate call? Report both outcomes together. A product cannot win by warning on everything or by remaining silent.

## Comparator and boundaries

Compare in-call warnings against **Phone by Google Scam Detection**. [Google's India help page](https://support.google.com/phoneapp/answer/15654065?hl=en-in) describes local processing, explicit opt-in, supported SIM and location requirements and Pixel eligibility. Use a confirmed compatible model such as a standard Pixel 9 in India. Verify the setting and feature availability on the actual build. Log device, OS, app version, locale, region, date, network, pack and detector hashes. Never infer a supported spoken language from the phone's interface language.

[Google's Android security update](https://blog.google/security/new-android-security-features-dec-2026/) describes several other protections. Keep caller reputation, contact impersonation, Call Screen, Google Messages and voicemail separate. Never attribute a spam label shown before pickup to live conversation analysis. Document Samsung results separately if tested. Record the eligibility beep separately from a scam warning.

Saath needs an authorised source of audio such as an integrated host. See the [SDK contract](SDK.md) and [Android audio input restrictions](https://developer.android.com/media/platform/sharing-audio-input). A file imported after a call cannot compete on live warning timing. Compare devices only with approved equivalent call paths. No interception, dialer bypass, cloud transcription or transmission of private files for evaluation. Use consenting participants, a controlled test route and fictional credentials. Do not send real money.

### Which numbers transfer to calls?

[DeepMind’s Singapore project](https://deepmind.google/blog/on-device-ai-scam-detection-mddi/) describes local Gemma adaptation. [Google’s Pixel beta report](https://blog.google/security/new-ai-powered-scam-detection-features/) reports a relative model preference. Neither provides a matched in-call latency, precision or recall table. The [under-50 ms browser claim](https://medium.com/@roman_fedyskyi/edge-ai-showdown-gemini-nano-vs-on-device-security-models-8ee686d26771) describes page protection. [Send Check It](https://sendcheckit.com/blog/ai-powered-subject-line-alternatives) measured 7.7 s p50 and 24.2 s p90 for generating email subject alternatives in a browser. Exclude all three numbers from the call comparison.

Keep two timing records. The engineering profile separates waiting for audio, diagnostic inference, ASR, intent, history and display. The primary field metric runs from the independently marked cue to a visible warning, including scheduling, missed frames and UI delay. Report p50 and p95 with denominators, plus the fraction of **all** scam calls warned within five seconds. Never substitute a single-window processing time or a percentile over successful alerts for that fraction.

## Contact impersonation track

Compare [Android fake call detection](https://blog.google/security/android-fake-call-detection/) only on eligible contact-origin checks. Confirm the [device and RCS requirements](https://support.google.com/phoneapp/answer/3459196?hl=en) on both endpoints. Record device origin, the person's actual request and scam intent as distinct ground truths. Use controlled test doubles or an authorised test environment.

| Scenario | Expected Saath behaviour |
|---|---|
| Paired device confirms the matching call | Report device confirmation only. Keep conversation checks active. |
| Paired device explicitly denies the matching call | Warn about possible impersonation and offer an independent callback. |
| Missing, expired, replayed or unrelated confirmation | Never confirm. Treat origin as unknown. Include offline, simultaneous calls and revoked keys. |
| Genuine device with a coerced caller, or an unfamiliar number claiming a family emergency | Evaluate the demand independently. Measure family verification and scam warnings separately from origin checks. |

Report eligible coverage, false confirmations, false impersonation warnings, unknowns and time to a result. Keep unknowns in the denominator for end-to-end protection. Any accepted replay or suppression of a high warning by device confirmation blocks release. Exclude this track from the paired conversational scorer.

## Two independent requirements

| Outcome | Saath's proposed minimum | Paired comparison |
|---|---|---|
| First high warning during the actionable interval | ≥95% of scam calls overall and ≥90% per claimed language | Lower confidence bound for Saath minus Google above zero |
| Any interruption of a legitimate call | ≤1%, including reviews | Upper confidence bound for Saath minus Google below +0.25 percentage points |
| High warning on legitimate calls | ≤0.1% | Report separately from reviews |
| Delay from first actionable cue to visible warning | p95 ≤5 s on timely hits | Report misses and late counts alongside latency |
| Sustained Android performance | Zero lost windows, peak memory <300 MB, p95 text inference <150 ms | Show cold start, sustained speech latency, energy, pack size and device class separately |
| Privacy | No retained private conversation, no network inference | Verify on device, including app permissions and logs |

These are proposed Saath targets, not published Google performance figures. Report confidence intervals for absolute rates as well. An observed zero false high warnings in 300 legitimate calls still has a one-sided 95% upper bound near 1%. At least 2,995 independent negatives with zero events are needed to put that bound below 0.1%. The first 100 scam and 300 legitimate calls are a pilot. Predeclare the larger study size and do not stop after a favourable interim result. At pilot prevalence separately validate the [precision target](plan.md).

## Trial protocol

1. **Select** real Indian scam and legitimate calls with documented rights, independent review and adjudicated outcomes. Enrol one call per independent group. Group related speakers, families, source incidents, repeated scripts and campaigns. Exclude training and tuning overlap. Balance microphones, mobile codecs, background noise, call length and acquisition sources across labels. Freeze Hindi, Hinglish, Marathi and Indian English strata. Include early, delayed and indirect requests, benign lookalikes and interruptions. Keep staged, synthetic and genuine calls in separate cohorts.
2. **Annotate before playback** with reviewers blinded to predictions. The cue is the earliest actionable demand or coercion. The deadline is the earliest simulated disclosure, transfer, access grant or call end. Record first user-visible alerts on a shared clock. A notification at the deadline is late. A warning before the cue gets no credit. A review never substitutes for a high warning. Track subsequent alerts descriptively.
3. **Freeze** the ordered cohort, versions, protocol, sample size and exclusions before testing. Store the SHA-256 digest separately from observations. Counterbalance run order. Use equivalent scripts, audio, volumes, timing, contact status and devices. Blind observers to the reference labels when recording events. Compare with both features enabled and functional. Never remove an eligible unanswered case or an in-run failure. Label unavailability only from pre-outcome eligibility checks and report it by product.
4. **Score** one paired outcome per independent call. Count no detection or missing the deadline as a miss. Count an interruption on benign calls even if the user dismissed it. The primary test compares high warnings on risky calls and all interruptions on ordinary calls. Display both products' raw counts and discordant pairs. Report separately each language, device and distribution cohort. Never pool unsupported conditions into a comparative lead.
5. **Replicate** on an independent later cohort and named Android devices. Passing synthetic regression, a host-speed test or a single language stratum cannot support a general superiority claim. Archive evidence without call-level private data. Run airplane-mode testing for local replay separately from live cellular calls.

## Local paired input

Use two tab-separated ASCII files outside the repository. Do not include transcripts, names, numbers or recording paths. The frozen manifest uses a random 32-character lowercase hexadecimal ID per independent group. Use languages hi-en, hi, mr or en-IN. Time is integer milliseconds since answer. Use 1 for a scam and 0 for a legitimate call. Both cue and deadline are zero on legitimate calls. Before testing, lock each eligibility flag to 1 for available or 0 for unavailable. Later exclusions that disagree with these flags are rejected.

```text
case	language	scam	start_ms	deadline_ms	end_ms	saath_eligible	google_eligible
```

Observations use the same IDs, exactly once each. Enter the first review and warning independently. Use `none` when an eligible system gives no alert, including abstention. Use `NA` only when a feature was ineligible before testing. Both Saath columns must agree on availability. Google has a single in-call warning column.

```text
case	saath_review_ms	saath_warning_ms	google_warning_ms
```

Run the first command before collecting observations. Keep the digest in the signed-off study record. Use that original value for the second command.

```sh
.local-build/venv/bin/python ml/paired.py /private-study/cohort.tsv
.local-build/venv/bin/python ml/paired.py /private-study/cohort.tsv /private-study/observations.tsv --sha256 "$FROZEN_SHA256"
```

The scorer checks IDs, completeness, timing and the manifest hash. It cannot verify lawful acquisition, label correctness, concealment, group independence or device eligibility. No primary summary is available for a class without eligible pairs. It never manufactures competitor predictions. Store small strata privately.

### Interpret coverage and efficiency

- **Coverage is not recall.** `enrollment_by_language_and_label` includes strata with zero eligible pairs. Compare it with the frozen eligibility record before publishing a result; a paired rate does not describe an unsupported phone or language. Mark unavailable only before outcome recording. Once a pair is eligible, a missed or failed run stays in the primary denominator.
- **Count everyone before comparing the clock.** `timely_high_within_5s` includes every eligible paired risky call, including misses, abstentions, premature alerts and late alerts. A success is a high warning at or after the cue, no later than 5,000 ms after it, and strictly before the harm deadline. This is an additional descriptive view; it does not change the two pooled inference endpoints.
- **Do not compare percentiles over different successes.** Product-specific p95 values show only their own timely warnings and include sample counts. `jointly_timely_latency` adds same-pair p50 and p95 values, sample count, and median per-call Saath-minus-Google delay for calls where both warned on time. Negative values mean Saath warned sooner within that subset. The subset excludes every case where either missed or was late, so report it alongside full-cohort recall and never alone as evidence of superior protection. Small-sample p95s are descriptive.
- **Separate visible warning latency from compute efficiency.** Prefill the study record with hardware/OS/app versions, enabled routes, test volume, observation clock and run order, and freeze that record alongside the manifest. Use the same supported device and recorded workload for each arm where possible; otherwise name the comparison as a device-and-route comparison, not an algorithm comparison. For CPU, memory and energy, isolate feature-on versus feature-off costs within each otherwise identical setup, counterbalance warm/cold order, and include an idle baseline. If the platform does not expose comparable metrics, mark them unmeasured. A local ASR or text inference time is not a Google in-call latency measurement. Do not treat Google's activation beep or a pre-answer spam label as an alert.

**Uncertainty calculation** — For each endpoint the rate difference equals the fraction of Saath-only events minus the fraction of Google-only events. For a lower bound subtract the upper bound on Google-only events from the lower bound on Saath-only events. Reverse the bounds for the upper limit. Use exact binomial one-sided limits with alpha 0.0125 each. The four limits jointly cover the two predeclared pooled comparisons at least 95% under independent identically sampled pairs. Language slices are exploratory. Fixed quotas, clustered samples, repeated looks or additional claims need a separate analysis.

## Reproduce the synthetic development run

Use the Apple silicon development environment with the existing signed pack, V2–24 public caches and pinned Python dependencies. Use the frozen fixtures when available. Regeneration uses a local OS voice, and different voice revisions can produce different bytes. The model never trains on these new scripts.

```sh
.local-build/venv/bin/python ml/train25.py
.local-build/venv/bin/python ml/fixtures25.py
bash tools/regression25.sh
bash tools/stream25.sh
.local-build/venv/bin/python ml/eval25.py
PYTHONPATH=ml .local-build/venv/bin/python tests/test_paired.py
```

Each 20-second scenario contains the same first eight seconds as its counterpart. Only the second turn changes. The second turn begins at eight seconds and the artificial deadline is twenty seconds. These are script boundaries, not human-annotated harm timestamps. Feed the SDK 20 ms PCM packets and wait at each 8-second window with a 4-second step. Estimate notification time as window end plus the observed worker delay. The opening window is ineligible for detection credit. On benign examples count all alerts conservatively, including the final callback. This accelerated replay omits UI latency and live backpressure. One synthetic voice, clean audio, aligned boundaries and related scripts limit generalisation.

Run `PYTHONPATH=ml .local-build/venv/bin/python tests/test_stream25.py` to test scoring boundaries against the local synthetic fixtures. The archived window table includes timing and output levels for scripted calls only. Run `.local-build/venv/bin/python ml/eval25.py --archived` with the same model and caches to verify the recorded results. Later timed runs write to `.local-build/ml/v25/rerun.json` to preserve the original. Worker times can vary with system load. Compare timing on controlled hardware across multiple counterbalanced sessions before attributing differences to the detector.

## Reproduce the Stage 26 component profile

With the frozen Stage 25 model, public synthetic PCM fixtures and signed Hinglish pack available locally, run the following from the repository root.

```sh
bash tools/profile26.sh
.local-build/venv/bin/python ml/profile26.py
.local-build/venv/bin/python ml/profile26.py --archived
```

The [host profiler](tests/Profile26.java) warms two detectors, shuffles script order with a fixed seed and alternates the matched pair order. Both are resident, so this run cannot measure single-model memory. Each row in [timings.tsv](reports/v26/timings.tsv) gives the synthetic name, path, endpoint in seconds, level, then diagnostic, ASR, intent and total nanoseconds. Full and lean end at second 12. Early ends at second 11. Time starts after PCM conversion. Timings omit history, live scheduling and UI. The profiler verifies output equivalence before promoting the completed table. The summary script preserves the archived report and writes later results under `.local-build/ml/v26/rerun.json`.

## Reproduce the Stage 27 streaming comparison

This is a **synthetic host-only research comparison**; it does not measure live callbacks, Android UI, memory, battery or real Indian calls. The pinned Apache-2.0 streaming model is fetched and, where required for local Arm host compatibility, patched with 70 equivalent Cast/Sub/float Conv nodes in the ignored build directory. The patched encoder adds about 70.9 MB to the existing ~153 MiB pack and is not packaged in the app or SDK.

```sh
.local-build/venv/bin/python ml/streaming27.py
.local-build/venv/bin/python ml/fixtures25.py
.local-build/venv/bin/python ml/fixtures27.py
bash tools/stream27.sh
.local-build/venv/bin/python ml/eval27.py
PYTHONPATH=ml .local-build/venv/bin/python tests/test_eval27.py
.local-build/venv/bin/python ml/eval27.py --archived
```

Each fixture is 20 s of 16 kHz mono signed 16-bit PCM. `stream27.sh` runs three fixed-order shuffled suites sequentially through the Stage 26 lean offline path and the streaming Zipformer2 CTC path at 100 ms chunks: 20 reused Stage 25 scripts (`main`, cue 8 s), 80 cue-offset clips (`offsets`: ten new topics × benign/risky × 0/1/2/3 s offsets), and 80 four-voice clips (`voices`: ten topics × four local TTS voices × benign/risky). Offline uses one 8 s window ending at `max(8 s, cue + 4 s)`. Streaming resets the recognizer per call, updates intent only when text changes and compares raw partial alerts with four-chunk (400 ms) unchanged-transcript gating. The scorer uses a 20 s deadline, 5 s timely threshold, counts post-cue alerts by text end time, and treats REVIEW or WARNING on benign clips as an interruption. Expensive recognized text and transcripts stay in the ignored `.local-build/ml/v27/runs/` directory; only hashes and derived tables are archived in `reports/v27/`. Archived rescoring must equal the frozen summary. The decision was to reject streaming adoption and retain the Stage 26 lean path and Stage 27 policy fixes; see [Stage 27 results](results.md#stage-27--17-december-2026).

## Reproduce the Stage 28 multi-turn text-state comparison

This is a **text-only synthetic development comparison** with no audio, ASR, Android device, real calls or Google observations. The 62 paired Hinglish/Roman-Hindi scripts (31 pairs, 172 prefixes) in `ml/state28.tsv` were authored before scoring and must not be edited after results or used for training. Each pair shares an opening; one arm continues to a benign outcome and the other to a risky request. Categories cover split contexts, quoted safety advice, completions, intent changes and refusal/reversal sequences. Every prefix is scored sequentially without future turns, and the harness checks that scoring each prefix standalone reproduces the sequential decision. The three arms are current single-turn `IntentModel.inspect`, existing bounded `history` concatenation (3,600-character limit) and experimental `ConversationState` (one bounded Money/Credential/Authority antecedent for six turns, explicit closure on refusal/retraction/safety advice/completion, explicit request check, only raises REVIEW/INCONCLUSIVE to WARNING when bounded concatenation exceeds both sides). All arms use the same production `intent.onnx`/`intent.tsv`, frozen Stage 25 experimental character model directory `.local-build/ml/v25/model` (loaded with `trial=true`) and Stage 27 policy. Timing is host-JVM only over three rotating arm-order rounds.

```sh
source tools/test-env.sh
mkdir -p .local-build/ml/v28/java
javac -cp "$CP" -d .local-build/ml/v28/java "$D"/*.java tests/State28.java
java -ea -cp ".local-build/ml/v28/java:$CP" \
  -Djava.library.path="$PWD/.local-build/tools/lib" org.saath.detector.State28 \
  "$PWD/.local-build/ml/v25/model/" ml/state28.tsv \
  .local-build/ml/v28/results.tsv .local-build/ml/v28/timings.tsv
.local-build/venv/bin/python ml/eval28.py
.local-build/venv/bin/python ml/eval28.py --archived
PYTHONPATH=ml .local-build/venv/bin/python tests/test_eval28.py
```

`ml/eval28.py` validates fixture pairs, row order, arm labels and timing schema, then archives `reports/v28/summary.json`, `results.tsv` and `timings.tsv` with SHA-256 digests. If `reports/v28/summary.json` already exists, a fresh run writes only `.local-build/ml/v28/rerun.json` rather than overwriting archived evidence; preserve the frozen summary and verify it with `--archived`. Host timing is not Android latency, memory or battery.
