# Saath handoff

For current work see [plan.md](plan.md) and [results.md](results.md).
Updated: 17 December 2026 — Stages 23–28 milestone.
Baseline before this work: commit `b1fe2a8` (Stage 22: Hinglish and multilingual
policy fixes with audit replay).

## Completed in this milestone

### Stage 23 — Voice deepfake check remains disabled

- Evaluated the existing host voice detector on pinned CC-BY-4.0
  `satwc-reddy/indian-language-deepfake-speech` revision `1fc81c0` with local
  FLEURS controls. The pinned manifest had no real label-0 WAVs, so real controls
  were cross-corpus, not matched utterances.
- At threshold 3: only 197/420 synthetic clips were scorable, 126 detected
  (30% of all synthetic clips); 21/96 human clips were flagged (FPR 21.88%),
  overall AUC 0.758 / EER 0.291. Keep voice alerts disabled.
- Evidence: [reports/v23/voice.json](reports/v23/voice.json),
  [reports/v23/voice-clips.tsv](reports/v23/voice-clips.tsv), `ml/voice23.py`.

### Stage 24 — Ordinary-speech adaptation for character model rejected

- Trained/fit candidate character model with downweighted ordinary-speech
  transcripts and 48 new MUCS-Hinglish lecture clips. Reviews fell 2/48 -> 0/48
  but one staged request was lost (106/106 -> 105/106 on known regression).
- Decision: keep existing Lab 2.1 character model; retire the 48 lecture clips to
  regression. Evidence: [reports/v24/summary.json](reports/v24/summary.json),
  [model.json](reports/v24/model.json), [selection.json](reports/v24/selection.json).
- Scripts: `ml/train24.py`, `ml/eval24.py`, `ml/listening24.py`,
  `tools/listening24.sh`, `tools/replay24.sh`.

### Stage 25 — Experimental character model + synthetic streaming calls

- Fitted an experimental local character model (`reports/v25/model.json`,
  SHA-256 `1bd20894...`, 350,175 bytes) using 211 downweighted non-call
  transcripts and 36 authored disclosure requests/controls. On known 190-case
  audit matched baseline 106/106 risky, 68 high, 0/84 benign; removed reviews on
  previously examined lectures/controls. Kept experimental only.
- Added 20 authored synthetic streaming calls (10 paired topics, one Hindi TTS
  voice, second turn at 8 s, deadline 20 s). Stage 22 Lab vs Stage 25 candidate:
  9/10 high warnings each, 2/10 vs 1/10 benign interruptions, 0/10 timely within
  5 s (p95 delay 7.295 s vs 9.955 s), worst window 8.717 s. Decision: keep
  experimental, missed absolute recall/false-interruption/timing targets.
- Added paired scorer `ml/paired.py` and tests; 0 Google observations available.
- Evidence: [reports/v25/summary.json](reports/v25/summary.json),
  [fixtures.json](reports/v25/fixtures.json), `ml/stream25.tsv`,
  `ml/fixtures25.py`, `tools/stream25.sh`, `ml/eval25.py`.

### Stage 26 — Skip unused voice diagnostic; retain 4 s step

- Added `Detector.forScamDetection(assets, pack, trial)` factory; app and
  Android benchmark use it. It skips loading/running the research acoustic model
  (diagnostic fields zero windows and NaN margin). Legacy constructors still run
  the diagnostic. `SDK.md` documents this.
- `Detector` skips redundant history analysis after an existing high warning.
- Paired host profile on same 20 scripts/model/pack: all 20 full vs scam-only
  outputs identical. Median total processing 1,019.646 ms -> 753.5 ms (median
  paired saving 321 ms, 32.38%); speech median 746.20 -> 750.88 ms; intent
  2.15 -> 2.11 ms; p95 total 1,420.80 -> 877.15 ms. Early 3 s test lost 6 high
  warnings (3/10 vs 9/10), so retain 4 s step.
- Evidence: [reports/v26/summary.json](reports/v26/summary.json),
  [timings.tsv](reports/v26/timings.tsv), `tests/Profile26.java`,
  `ml/profile26.py`, `tools/profile26.sh`.

### Stage 27 — Streaming ASR rejected; policy fixes retained

- Pinned `mobilebytesensei/betterflow-hindi-streaming-ctc` revision
  `2c8ad90337fa5228dd182ab0525db1c71f18eb72` (Apache-2.0), patched 70
  `ConvInteger` nodes to Cast/Sub/float Conv for local Arm host compatibility.
  Patched `encoder.arm.onnx` SHA-256 `317bea85...`, 70,877,045 bytes (~70.9 MB
  added to ~153 MiB pack). Source/provenance checked by `ml/streaming27.py`.
- Added 180 synthetic TTS clips: 20 reused Stage 25 scripts (`main`), 80
  cue-offset clips (`offsets`, ten new topics × 2 labels × 0/1/2/3 s), 80
  four-voice clips (`voices`, ten topics × 4 local TTS voices × 2 labels).
  No real calls; 0 verified calls; no Google comparison.
- Measured host-only (100 ms chunks, raw vs 400 ms stability gating, deadline
  20 s, timely 5 s; Stage 25 model, Stage 27 policy, signed `hi-en` pack):
  - Main offline 10/10 high, 5/10 timely, 0/10 benign alerts; stable stream
    9/10 high (missed `bank-1`), 9/10 timely, 0/10 benign alerts; raw 9/10 high,
    9/10 timely, 2/10 benign alerts, 1/10 false high.
  - Offsets offline 35/40 high, 0/40 timely, 14/40 benign alerts; stable 38/40
    high, 5/40 timely, 10/40 benign alerts, 3/40 false high; raw 38/40 high,
    24/40 timely, 17/40 benign alerts, 4/40 false high.
  - Voices offline 15/40 high, 7/40 timely, 12/40 benign alerts; stable 26/40
    high, 5/40 timely, 12/40 benign alerts, 3/40 false high; raw 26/40 high,
    13/40 timely, 16/40 benign alerts, 5/40 false high.
  - Key-term hits main: offline 20/20 vs stream final 17/20; exact normalized
    matches 0/20. Streaming decode p95 20.6–24.7 ms per chunk but 1/11/9 chunks
    (main/offsets/voices) reached >=100 ms; 0 transcript revisions or shrinks.
  - Failures: Roman/voice ASR garbled demands/amounts; benign `koi charge/fees
    nahi` stayed REVIEW; fused/misrecognized safety advice (`pin mat daalo` ->
    `pin matदडालो`, OTP variants) produced false WARNINGs; stability gating cut
    transients but delayed alerts to utterance end; UPI openings caused premature
    REVIEWs (0 premature WARNINGs).
- Decision: reject streaming model adoption; keep Stage 26 lean path, 4 s step,
  disabled voice alerts, and Stage 27 policy fixes in `Pressure.java` /
  `Lexicon.java`. Stage 22 regression parity exact (106/106 any, 68 high,
  0/84 benign); current-policy replay of Stage 25 main scripts improved to 10/10
  high and 0/10 benign alerts.
- Evidence: [reports/v27/summary.json](reports/v27/summary.json),
  [fixtures.json](reports/v27/fixtures.json), raw archived TSVs in
  `reports/v27/`, `ml/fixtures27.py`, `tools/stream27.sh`, `ml/eval27.py`,
  `tests/Stream27.java`, `tests/test_eval27.py`.

### Stage 28 — Bounded multi-turn state kept experimental

- Added `ConversationState.java` (package-private experimental host class),
  `IntentModel.hasRequest`, `Pressure.mentionsCredential`, 62 paired synthetic
  text scripts `ml/state28.tsv` (31 pairs, 172 prefixes; categories:
  split_context 12, advice 10, completion_routine 10, intent_change 14,
  refusal_reversal 16), harness `tests/State28.java` and scorer `ml/eval28.py`
  with `tests/test_eval28.py`.
- Fixtures authored before scoring (SHA-256 `bf6f1e50...`), never trained on.
  All arms used identical text, production `intent.onnx`/`intent.tsv`, frozen
  experimental Stage 25 character model (`saath21.bin`, 350,175 bytes) and
  Stage 27 policy. Prefix isolation verified; no audio/ASR/real calls/Android.
- Results (single / history / state): risky high warnings on cue 28 / 30 / 31 of
  31; risky high after cue 28 / 30 / 31; benign alert scripts 17 / 20 / 17 of
  31; benign high scripts 1 / 2 / 1; benign alert prefixes 20 / 23 / 20 of 87;
  positive-prefix high recall 31 / 33 / 34 of 39 (79.49 / 84.62 / 87.18%);
  negative-prefix high 2 / 4 / 2 of 133; negative-prefix any 36 / 40 / 36 of
  133. State differed from single on only 3 prefixes (all split_context risky
  REVIEW->WARNING: split1-risky t2, split3-risky t2, split4-risky t6); vs
  history it changed 5 prefixes (added split4-risky WARNING, removed 4 old
  alerts: adv1-benign t2 WARNING, adv1-risky t2 pre-cue WARNING, adv2-benign
  t2 REVIEW, topic2-benign t3 REVIEW; adv1-risky still warned at cue t3).
- Host JVM timings (3 rotating-order rounds, 1,548 rows): p95 text inference
  single 1.934 ms, history 6.607 ms, state 2.338 ms; state p50 1.345 ms, max
  4.398 ms, 0/516 prefixes >=150 ms; model calls/prefix single 1.0, history
  1.6744, state 1.0233. Not Android measurements.
- Residual failures: pre-cue benign/alerts unchanged vs single (17/31 scripts,
  20/87 prefixes, 1 high split6-benign shared KYC opening triggering
  PAYMENT/JOB_FEE); 5 positive post-cue follow-up prefixes remain below high;
  no gain in 4/5 categories; closure regex is authored English/Roman-Hindi and
  may over/under-clear other languages/ASR forms; Stage 27 fused/negated speech
  failures untouched. Decision: keep experimental only, do not wire into
  production Detector/app/SDK. Exact Stage 22 Lab audit parity preserved
  (106/106 any, 68 high, 0/84 benign).
- Verification: `tests/State28.java` prefix isolation, 172 result rows, 1,548
  timing rows; `ml/eval28.py --archived` passed; 3 `test_eval28.py` tests plus
  existing 10 Python scorer tests; EngineTest 47, SignalsTest 22, IntentTest
  745, CharacterTest 190, Audit22 matched all 190 archived Stage 22 Lab
  decisions; offline Gradle debug APK/instrumentation APK/release AAR built.
- Evidence: [reports/v28/summary.json](reports/v28/summary.json),
  [results.tsv](reports/v28/results.tsv), [timings.tsv](reports/v28/timings.tsv),
  [fixtures](ml/state28.tsv), `ml/eval28.py`, `tests/State28.java`,
  `tests/test_eval28.py`.

## Architectural decisions and guardrails

- Keep public `Pressure.inspect`, `Level`, `Cue`, `Detector` and `SDK` contracts
  compatible. Additive methods/fields only. App and SDK default conversation
  checks use `Detector.forScamDetection`; legacy constructors retain voice
  diagnostic for research.
- Offline inference and privacy remain unchanged; no private audio/transcripts
  in Git. Keep verified real-call count explicit at 0.
- Keep `reports/v21` and V2.1 evidence untouched. Do not run `tools/lab21.sh`
  (it overwrites tracked V2.1 reports). `.local-build` is ignored.
- Commercial-compatible sources only: IndicSynth CC BY-NC excluded; allowed
  Bolewara/Seerie/MUCS/FLEURS (CC BY 4.0), IndicConformer/Sherpa (Apache 2.0),
  ysangam/carnageiron (Apache 2.0), `satwc-reddy/indian-language-deepfake-speech`
  (CC BY 4.0), `KoreaPeter/ms-eff-gcvit-*` and `Sowaiba01/Deepfake` (MIT).
  Exclude uncertain-rights data from training/evaluation.
- Android builds: Gradle offline tasks `:detector:assembleRelease :app:assembleDebug
  :app:assembleDebugAndroidTest` require `source tools/test-env.sh`; no device
  attached, so no APK runtime/latency/memory/battery measurements.
- Policy tests now 47 cases (`EngineTest`), 22 signal cases, 745 intent parity
  comparisons; character policy check 190 cases. Python scorer tests in
  `tests/test_stream25.py`, `tests/test_paired.py`, `tests/test_eval27.py`,
  `tests/test_eval28.py`. Stage 28 state class is experimental and not wired
  into `Detector`/app/SDK.

## Known limitations / blockers

- **0 verified real Indian scam/legitimate calls**; no Google comparator
  observations or eligible device/route. Real-call acquisition is blocked on
  consent/rights; next sources require agreements and label review. MUCS test
  shard 0 has no unseen speakers remaining.
- No `adb`/physical Android device; no measured Android latency, memory, battery
  or batch/stream UI behavior. Disk around ~11 GiB free; Python venv has pyarrow,
  soundfile, scipy, sklearn, onnxruntime, torch, onnx but lacks pandas, librosa,
  Pillow, torchvision, cv2, imageio, av.
- Residual detector failures from Stage 27/28: benign negation/fee reviews
  and pre-cue keyword alerts (including Stage 28 split6 KYC opening), fused-token
  safety-advice false warnings on new topics/voices; ASR limitations on
  code-switched/TTS speech; Stage 27 streaming not adopted; Stage 28 state
  improved only 3 authored split_context prefixes and needs unseen/ASR tests.
- Existing 22-language/voice/video research prototypes remain limited/not
  started; KoreaPeter is restricted; voice alerts stay off.

## Next tasks

1. Stage 28 complete (experimental only): bounded multi-turn state evaluated on
   paired synthetic text scripts with regression/timing checks; see
   [plan.md](plan.md#stage-28--17-december-2026--complete--keep-experimental).
2. Fix residual benign fee/charge negation reviews and fused-token safety-advice
   false warnings without losing regression or main-script high warnings; test
   unseen phrasings and ASR transcripts before enabling Stage 28 state.
3. Acquire authorised real Indian calls and matched controls; verify rights,
   labels and consent before any training/evaluation. Obtain Android hardware
   for profiling and the pilot benchmark.
4. Continue multilingual/voice/video evaluation only with commercial-compatible
   rights and explicit limitations; do not enable voice alerts without measured
   human FPR ≤1%.

## Useful commands

```bash
source tools/test-env.sh
# Host regression + policy/unit checks (Stage 22–27):
javac -cp "$CP" -d .local-build/test "$D"/*.java tests/EngineTest.java \
  tests/SignalsTest.java tests/IntentTest.java tests/CharacterTest.java tests/Audit22.java
java -ea -cp ".local-build/test:$CP" -Djava.library.path="$PWD/.local-build/tools/lib" \
  org.saath.detector.EngineTest detector/src/main/assets .local-build/speech/en.pcm
java -ea -cp ".local-build/test:$CP" -Djava.library.path="$PWD/.local-build/tools/lib" \
  org.saath.detector.SignalsTest "$ASSETS"
java -ea -cp ".local-build/test:$CP" -Djava.library.path="$PWD/.local-build/tools/lib" \
  org.saath.detector.IntentTest "$ASSETS" "$PWD/.local-build/ml"
java -ea -cp ".local-build/test:$CP" -Djava.library.path="$PWD/.local-build/tools/lib" \
  org.saath.detector.CharacterTest "$PWD/.local-build/ml/v21/assets" "$PWD/.local-build/ml/v21"
bash tools/audit22.sh
bash tools/regression25.sh
bash tools/stream25.sh && .local-build/venv/bin/python ml/eval25.py
PYTHONPATH=ml .local-build/venv/bin/python tests/test_stream25.py
PYTHONPATH=ml .local-build/venv/bin/python tests/test_paired.py
# Stage 27 replay:
bash tools/stream27.sh && .local-build/venv/bin/python ml/eval27.py
.local-build/venv/bin/python ml/eval27.py --archived
PYTHONPATH=ml .local-build/venv/bin/python tests/test_eval27.py
# Stage 26 archived verification:
.local-build/venv/bin/python ml/profile26.py --archived
# Stage 28 text-only state replay and archived verification:
mkdir -p .local-build/ml/v28/java
javac -cp "$CP" -d .local-build/ml/v28/java "$D"/*.java tests/State28.java
java -ea -cp ".local-build/ml/v28/java:$CP" \
  -Djava.library.path="$PWD/.local-build/tools/lib" org.saath.detector.State28 \
  "$PWD/.local-build/ml/v25/model/" ml/state28.tsv \
  .local-build/ml/v28/results.tsv .local-build/ml/v28/timings.tsv
.local-build/venv/bin/python ml/eval28.py
.local-build/venv/bin/python ml/eval28.py --archived
PYTHONPATH=ml .local-build/venv/bin/python tests/test_eval28.py
# Offline Android build:
source tools/test-env.sh && ./gradlew --offline :detector:assembleRelease :app:assembleDebug :app:assembleDebugAndroidTest
```
