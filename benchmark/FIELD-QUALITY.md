# Saath-only field-quality scoring

This is a local scoring tool, not a collection tool, a claim of field accuracy, or a replacement for the [paired call benchmark](../BENCHMARK.md). It needs no Google-capable device, account, network, Android emulator, model weights, or external Python packages. It does not run the detector itself. No genuine-call results are included.

## Freeze the study before running the detector

- Use only recordings or call observations you are allowed to use for this study, with appropriate consent and review. Have fluent reviewers independently adjudicate the fraud label and timing, and resolve disagreements before scoring. Do not infer fraud from voice origin. Keep recordings and transcripts entirely outside this ledger and repository.
- Choose one independent trial per group. Before assigning opaque aliases, group related recordings by shared speaker, original source, and campaign or scenario family. If two trials share any of those, keep them in the same group. Use only one per group in the primary ledger; compare repeated measurements in separately labeled sensitivity studies. Keep the frozen trial groups disjoint from training and development groups. The program checks alias reuse, not whether the underlying groups are truly independent.
- Include ordinary financial and support conversations as negative controls. Freeze coverage across Hindi, Hinglish, and device/audio routes; use distinct private manifests for materially different test versions. Separate `field-call` (independently adjudicated genuine calls), `scripted-call` (consented staged or scripted tests), and `speech-control` (negative speech excerpts with no risky cue, not legitimate-call evidence). Never extrapolate one cohort's score into another.
- Use time relative to trial start. For risky trials, mark the first independently adjudicated actionable cue and freeze the harm deadline. For a new five-second recall study, record the adjudicated harm deadline itself, not the earlier of that deadline and cue + 5,000 ms. Freeze the observation end for both classes. Record the APK hash, model/pack versions, device/OS, audio route, and annotation rule in separate study notes without transcripts or identifiers.

Create a private ASCII `manifest.csv` using this header (comma separated):

```csv
case,group,cohort,language,device,route,label,cue_ms,deadline_ms,end_ms
```

Use unrelated random 32-character lowercase hex aliases for `case` and `group`. Use fixed, non-identifying tags for `language`, `device`, and `route` (examples: `hi-en`, `android8-arm32`, `authorized-host`). Never use serial numbers, filenames, caller identifiers, or original provider IDs. Labels are `benign` or `risky`. Keep cue and deadline empty for benign trials. All times are nonnegative integer milliseconds, and end must be positive. Post-cue warnings at or after the deadline are late; pre-cue warnings are premature.

Run this from repository root and record the result before collecting outputs:

```sh
python3 benchmark/field_quality.py /private/study/manifest.csv
```

## Record outcomes without transcripts

Create a private ASCII `observations.csv`:

```csv
case,asr_state,asr_review_ms,asr_warning_ms,gold_state,gold_review_ms,gold_warning_ms
```

Include exactly one row per frozen case, even if it failed. `asr` uses the regular timed Saath path. The optional `gold` arm uses timed, human-verified transcript prefixes with the same decision policy and boundaries. Never give this arm future words or assign synthetic timestamps to a whole-clip result; use `not-run` if causal replay is unavailable. Elapsed warning times must be on the same trial clock, and are end-to-end only for genuinely paced runs.

For each arm:

- `scored`: completed with adequate evidence. Enter the first observed REVIEW and WARNING independently, if each occurred. Leave a missing alert blank.
- `abstained`: completed, but only inconclusive evidence and no alerts.
- `unsupported`: the route/feature could not run. `error`: execution or observation failed. `not-run`: no attempt. Leave both alert times blank for these states and for abstentions.

Pass the pre-recorded hash, not a hash regenerated after observing outputs:

```sh
python3 benchmark/field_quality.py /private/study/manifest.csv /private/study/observations.csv --sha256 <frozen-hash>
python3 benchmark/test_field_quality.py
```

For new manifests with independently frozen, **uncapped** harm deadlines only, append `--harm-deadlines` to the scoring command. This adds five-second warning and any-alert recall: an alert must be on or after the cue, at most 5,000 ms after it, and strictly before harm. Existing timely fields keep using the recorded deadline as before. Legacy capped manifests cannot recover the original harm deadline from that cap; score them without this flag. The caller must verify deadline provenance; the program cannot infer it from timestamps.

## Interpret the report

- All enrolled risky cases count in timely-warning recall; failed, unsupported, abstained, premature, late and absent observations never earn a timely warning. REVIEW and WARNING are reported separately as any alert versus strong warnings. This uses the first timestamp of each severity only, not every repeat interruption.
- The benign false-alert denominator is measured trials (scored or abstained), not unsupported/error/not-run cases. Report it alongside `coverage` and `abstention`. An all-abstain result is not evidence that calls are safe.
- `coverage_by_label` shows measurement coverage and scored coverage separately for risky and benign trials. Pooled coverage can hide failures concentrated in one class. `field_observation_screen` uses only the ASR field-call strata: no genuine calls is reported separately; missing labels, missing observations or no scored evidence for a label make a stratum incomplete. Even without those gaps, the report requires study review. The screen does not verify the corpus, independence, device representation, sample adequacy, or release readiness.
- The `benign_*_missing_outcome_bounds` show the range across **all enrolled** benign trials if none versus all missing outcomes would have produced the alert. For example, 0 warnings on 2 measured trials with 1 unobserved trial gives 0/2 observed and a 0%–33% missing-outcome range across all 3. This range is not sampling uncertainty or an estimate of warnings on an unsupported route. Read it beside, not in place of, the measured rate's Wilson interval.
- `interrupted_benign_trials_per_measured_hour` counts affected trials once over measured benign duration. It is not the frequency of alert events or a measure of exposure on routes with failed capture. Median/p95 latency uses timely strong warnings only; report `timely_warning_latency_samples` alongside missed-call counts and coverage. A small-sample p95 is descriptive, not a supported population percentile.
- The ASR-versus-gold counts describe discordance on matched measured risky trials, not how many errors ASR caused. They exclude unavailable arms. They do not make the gold arm an independent ground-truth label. When every optional gold observation is `not-run`, the gold recall fields are null, not 0%.
- Wilson intervals are descriptive per rate for independent trials. Small strata or residual within-group similarity weaken them; do not claim joint confidence across many strata. The report keeps evidence cohorts separate and also shows language/device/route strata. Review sample counts before any release decision.
- The JSON contains aggregate metrics, supplied stratum tags, and a freeze digest, not case/group aliases or text. Keep results private unless permission and a small-cell re-identification review allow release. Voice-authenticity gating and calibration use separate, matched voice-origin tests; this tool does not measure clone detection or justify enabling voice alerts.
