# On-device voice-origin release screen

This tool evaluates a **frozen independent study**, not a detector, and does not support a claim that every clone is detectable. Voice origin, scam intent, and caller ID are separate. A human voice can be used in a scam, and benign synthesized speech is common. Do not turn this diagnostic into a consumer warning based on aggregate synthetic test scores.

## Freeze the study first

- Start with Hindi and Hinglish, on routes that actually work: locally selected/shared audio and, as a separate study, consented foreground speakerphone capture. Treat each materially different codec/device combination as a separate route, including older ARM devices. No ordinary Android caller-screening app gets automatic remote SIM call audio.
- Use only consented or licensed existing recordings. Hold out speakers, original sources and clone generator families from development. Match human, human playback, non-clone synthetic speech and confirmed clones by channel, language and recording conditions. Do not use a corpus of unrelated clean humans as the only negative control. Declare all required language/route cells before inference and record who established the labels independently.
- Use one trial per independent group for the primary analysis. Put repeat speakers, original recordings and related variants in the same group before selecting one. Run repeats in secondary studies, not mixed with the primary counts. The program can reject duplicate aliases, not prove independence or that a generator is new to the model.
- Keep all audio, scores, transcripts, names and phone numbers local and out of the repository. CSV identifiers are unrelated 32-digit lowercase hex aliases for the clip and group; use coarse fixed tags for language, route and generator family, never device serials or filenames.

`manifest.csv` has header `case,group,language,route,origin,family`. Origins are `human`, `human-replay`, `synthetic` and `clone`. Use `none` for human family tags; use a fixed study tag for each generator family otherwise. Save the output manifest digest **and the required cells** in the preregistration record before running the candidate:

```sh
python3 benchmark/voice_origin_gate.py /private/manifest.csv \
  --require hi:shared --require hi-en:shared
```

Run only the frozen threshold, model and preprocessing on each authorized Android route. Record each enrolled case in `observations.csv` (header `case,outcome`): `flag`, `no-flag`, `abstained`, `unsupported`, `error`, or `not-run`. An inconclusive or unsupported clone is not detected. Then:

```sh
python3 benchmark/voice_origin_gate.py /private/manifest.csv /private/observations.csv \
  --sha256 <pre-recorded-digest> --require hi:shared --require hi-en:shared
```

## Read the output correctly

The report includes coverage, abstentions and all-enrolled flag rates separately by origin and generator family. As a provisional research screen, every required or enrolled cell must have observations for all four origins, no unavailable observations and at most 5% abstentions per origin. Each human and human-replay group must have a Wilson 95% upper false-warning bound at most 1%. Each cell needs at least three clone generator families, each with a Wilson 95% lower recall bound at least 80%. These are proposed acceptance targets, not measured performance or pooled population bounds. Non-clone synthetic results are reported separately, not counted as caught impersonation. For example, 0 false warnings out of 400 independent human clips has an upper bound near 0.95%; 0 out of 20 does not clear 1%.

A numeric pass is **not** a release approval. Independently review the underlying study freeze, assigned origin, rights, performance by family, phone memory/CPU/battery and delay from usable speech, and any signal-specific UI. Keep consumer alerts off until reviewed. The [ASVspoof 5 evaluation](https://arxiv.org/abs/2601.03944) provides external context on generalization, not a substitute for an Indian-language device study.
