# Saath handoff

Updated: Stage 22 (post-policy milestone). Baseline before this work: commit `efa1429`
(`Baseline: Saath 2.1 lab state before stage 22 development`).

## Completed

### Stage 22 — Hinglish and multilingual policy fixes (committed with this milestone)

- Added `detector/src/main/java/org/saath/detector/Lexicon.java` with native-script
  stems for 8 scheduled languages and shared risk categories.
- Reworked `Pressure.java` risk combinations, negation/completion/benign gating,
  link and account-threat detection, while preserving `Pressure.inspect(String)` API
  and `Level`/`Cue` enum compatibility.
- Patched `IntentModel.java` for English auxiliary `do`, rule `WARNING` preservation
  and safe benign gating; patched `LocalSignals.java` for bare domains.
- Added Stage 22 audit harness: `tests/Audit22.java`, `tools/audit22.sh`,
  `ml/eval22.py`, outputs in `reports/v22/`. `reports/v21/` untouched.
- Updated `tests/CharacterTest.java` to validate a Stage 22 policy snapshot
  (`reports/v22/policy.tsv`) while preserving V2.1 character-score parity.

### Stage 22 measured results

- `python ml/eval22.py` on 190 frozen audit rows (106 pos, 84 neg):
  - V2 stack accuracy `0.6316 -> 0.9947` (tp/fp `56/20 -> 105/0`, 1 FN).
  - Lab stack accuracy `0.7895 -> 1.0000` (tp/fp `86/20 -> 106/0`).
  - Residual V2 FN: `fresh` row 120 (garbled Hinglish), rescued by Lab to REVIEW.
  - Caveat: these audit rows were examined during policy development; treat as
    regression measurement, not held-out generalisation.
- Tests measured passing:
  - `EngineTest`: 33 policy cases + 8 s stream + invalid/flush/silence/closure checks.
  - `SignalsTest`: 22 local evidence unit cases + origin/payment handoff checks.
  - `IntentTest`: 745 items Java/Python max delta `0.00000009`, p95 1.386 ms.
  - `CharacterTest`: 190-row text parity max diff `0.000000495`; policy snapshot
    and speech replay alert counts checked (all-auto 6/108 REVIEWs, 0 WARNINGs).

### Earlier baseline (V2.1, preserved)

- V2.1 evidence in `reports/v21/`, docs `V21.md`, `RESULTS.md`; tools `tools/lab21.sh`
  would overwrite tracked V2.1 reports, so do not run it directly.

## Architectural decisions

- Keep `Pressure.inspect(String)`, `Level` (`INCONCLUSIVE`, `REVIEW`, `WARNING`) and
  `Cue` enums stable for SDK/Android compatibility; add cues only additively.
- Do not let advice/negation/completed/routine clauses clear risk when independent
  strong cues coexist (urgency, emergency, secrecy, threat, links, credentials).
- Preserve deterministic `WARNING` decisions from rules in `IntentModel`.
- New stage evidence goes in new paths (`reports/v22/...`, `ml/eval22.py`,
  `tools/audit22.sh`) rather than overwriting V2.1 artifacts.
- Commercial-compatibility exclusions remain in force: IndicSynth CC BY-NC excluded.
  Allowed: Bolewara/Seerie/MUCS/FLEURS (CC BY 4.0), IndicConformer/Sherpa (Apache 2.0),
  ysangam/carnageiron (Apache 2.0), `satwc-reddy/indian-language-deepfake-speech`
  (CC BY 4.0), `KoreaPeter/ms-eff-gcvit-*` and `Sowaiba01/Deepfake` (MIT).

## Modified files (Stage 22)

- `detector/src/main/java/org/saath/detector/Lexicon.java` (new)
- `detector/src/main/java/org/saath/detector/Pressure.java`
- `detector/src/main/java/org/saath/detector/IntentModel.java`
- `detector/src/main/java/org/saath/detector/LocalSignals.java`
- `tests/CharacterTest.java`
- `tests/Audit22.java`, `tools/audit22.sh`, `ml/eval22.py` (new)
- `reports/v22/{summary.json,decisions.csv,changes.tsv,policy.tsv}` (new generated)
- `V22.md`, `HANDOFF.md` (docs)

## Known failures / limitations

- V2 (non-Lab) misses `fresh` row 120; Lab rescues to REVIEW. V2.1/V2 stack alone is
  not clean on garbled Hinglish.
- Native-script speech replay has character-cascade REVIEW alerts on ordinary sentences
  (all-auto 6/108) — no WARNING interruption, but noisy.
- Policy rules were fitted to the 190-row audit; no independent held-out scam set yet.
- Disk: ~14 GiB free (verify before large model downloads); `.local-build` ~12G with
  duplicated ASR/ready/packs copies that can be pruned if needed.
- No `adb`; no device APK install testing in this environment.

## Remaining tasks / recommended next steps

1. Voice deepfake evaluation on `satwc-reddy/indian-language-deepfake-speech`
   (CC BY 4.0, metadata pinned at `.local-build/ml/indian-language-deepfake-speech.json`)
   with real measured EER/AUC/false-positive rate and calibration; compare existing
   voice detector.
2. Image and video deepfake prototype evaluation with MIT-licensed candidates
   (`KoreaPeter/ms-eff-gcvit-*`, `Sowaiba01/Deepfake`), held-out metrics, honest
   limitations, offline Android size/latency feasibility.
3. Calibrated multimodal risk fusion (text/voice/image/video) with abstention and
   unit tests measuring reliability/accuracy on held-out data.
4. Expand to all 22 scheduled Indian languages + English: `ml/sources.py`,
   `ml/packs.py`, `LanguagePack.SUPPORTED`, `FieldAudit`, `Pressure` lexicon coverage,
   IndicConformer 22-language ASR cache, manage disk carefully, commit per milestone.
5. Add more independent held-out Hinglish/native-script scam data to validate policy
   generalisation and fix character-cascade review noise.

## Useful commands

```bash
source tools/test-env.sh
javac -cp "$CP" -d .local-build/test "$D"/*.java tests/*.java
java -ea -cp "$CP" -Djava.library.path="$PWD/.local-build/tools/lib" org.saath.detector.EngineTest detector/src/main/assets .local-build/speech/en.pcm
java -ea -cp "$CP" -Djava.library.path="$PWD/.local-build/tools/lib" org.saath.detector.SignalsTest "$ASSETS"
java -ea -cp "$CP" -Djava.library.path="$PWD/.local-build/tools/lib" org.saath.detector.IntentTest "$ASSETS" "$PWD/.local-build/ml"
java -ea -cp "$CP" -Djava.library.path="$PWD/.local-build/tools/lib" org.saath.detector.CharacterTest "$PWD/.local-build/ml/v21/assets" "$PWD/.local-build/ml/v21"
source .local-build/venv/bin/activate && python ml/eval22.py
```
