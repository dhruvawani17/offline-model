# Training and evaluation

## Data and method

The Mac fetches pinned public inputs once. No user calls, app history, contacts, accounts, location or cloud inference were used. Training used Python 3.12 on CPU. Dependencies and pinned source revisions are in requirements.txt and sources.py. Large files are checked against the revision metadata. Test-only measurements below are independent of the Android app's network permissions.

| Input | Use |
|---|---|
| [MuRIL](https://huggingface.co/google/muril-base-cased) | Frozen multilingual teacher features, Apache 2.0 |
| [ysangam](https://huggingface.co/datasets/ysangam/Indian_Cyber_Scam_PhoneCall_Hinglish_Dataset) | Hinglish scam and benign text, Apache 2.0, defensive use. The 10,000 raw records reduce to 743 distinct texts and 82 after boilerplate cleanup. No proof of genuine calls. |
| [carnageiron](https://huggingface.co/datasets/carnageiron/scam-ham-india) | Small filtered set of benign English notices, Apache 2.0. Spam was excluded since it can include advertising. |
| phrases.tsv | Original parallel phrases and controlled code switches. Risk labels reflect requests for secrets or device access and pressured payment scenarios. |
| [Google FLEURS](https://huggingface.co/datasets/google/fleurs) | CC BY 4.0 human read speech. Twelve development split clips per language, 5–12 s, distinct prompt IDs per language, hash-selected. |
| [MUCS Hinglish](https://huggingface.co/datasets/dianavdavidson/MUCS-Hinglish) | CC BY 4.0 human lecture excerpts, English word ratio 15–85%, 5–12 s, first test shard. First 12 hash-ordered clips were used for development. Next 12 were evaluated. |
| [Offline speech exports](https://huggingface.co/parismitaglobalsolutions/indicconformer-sherpa-onnx) | AI4Bharat IndicConformer CTC and Oriserve Swift from Parismita Global Solutions. Repacked with a signed manifest. The unused ai.onnx.ml import is omitted when present for runtime compatibility. |

The speech samples were decoded locally to mono 16 kHz. No recordings or reference transcripts are redistributed. [CC BY 4.0 terms](https://creativecommons.org/licenses/by/4.0/). License metadata and attributions do not establish consent, exclusivity or clearance for other uses.

Preparation hashes aligned combinations, groups their language variants and unions exact normalized overlaps. Public examples are grouped by normalized suffix or prefix. Nominal train, validation and test proportions are 70%, 15% and 15%. No exact text or group crosses splits. Components, subjects and near-duplicates can recur. Splits are neither speaker-independent nor campaign-independent. The limited public sample is a particularly weak point.

The teacher is a residual bottleneck trained on pooled representations of frozen MuRIL, with intent and cue heads. The student has four layers, four attention heads, width 80, word plus Unicode character trigram embeddings and 40-token overlapping windows. It learns from hard labels and soft teacher outputs. Tactic labels are available for composed data only. Payment, credentials, urgency, isolation, emergency, authority and remote access are multi-label cues. Individual cue accuracy has not been validated. The ONNX export dynamically quantizes eligible linear and embedding weights. Some operations remain floating point.

Validation selects the checkpoint and temperature. A high threshold was selected for raw score precision and false alarms on validation only. The final rules can downgrade, elevate or abstain. High model warnings require familiar text, a risk object, a nearby request word and an action cue. A separate rules layer may also warn. The score is not an empirical probability of fraud. `challenge.tsv` and the first 12 mixed TTS clips were used for policy development. Fresh spoken prompts used the same synthetic voice. No data here enables a real-call accuracy claim.

## Reproduce on Apple silicon

Run from the project root after the Android build. The unsigned source models and public dataset downloads require several GB. Use a private working copy. Training replaces the local student assets and reports. Changing the signing key requires rebuilding the APK and every pack.

```sh
python3.12 -m venv .local-build/venv
source .local-build/venv/bin/activate
python -m pip install -r ml/requirements.txt
python ml/sources.py teacher calls sms audio fleurs asr
python ml/prepare.py
python ml/teacher.py
python ml/student.py
python ml/audio.py
python ml/packs.py
python ml/test_inputs.py
bash tools/test-clips.sh
bash tools/mixed-clips.sh
bash tools/fresh-clips.sh
bash tools/codec.sh
bash tools/test-mac.sh
bash tools/baseline.sh
bash tools/eval.sh text hi mr bn ta te gu kn ml hi-en auto codec mixed mixed-auto fresh fresh-auto all-auto
bash tools/pack-codec.sh
bash tools/messages.sh
bash tools/replay.sh
python ml/report.py
```

The training code uses MPS if available. Exact floating point scores and timings can vary by host. Set the same CPU backend for comparisons. Speech fixtures require ffmpeg, OpenSSL, the named built-in Apple voices and a Mac that permits local speech synthesis. The test utilities write generated or public transcripts under .local-build. Never use them for private recordings. The archived V1 Java detector is compiled separately. The final policy is replayed on cached recognition outputs. Run `tools/package.py` after rebuilding so package weights match evaluation.

The local P-256 private key is excluded from the source and outputs. A fresh checkout with only the public key can use existing signed packs. To provision a separate test identity, move packs.der aside in a separate checkout before first running packs.py, keep its new private key secure and rebuild. No automatic silent key replacement occurs.

## Field audit

For an authorized, independently labelled evaluation only, `bash tools/audit.sh /path/to/reviewed-set hi-en` uses the named signed pack. Use `auto` for automatic mode. Prepare audit.tsv without a header. Each line has four tab-separated fields, an independent 32-character lowercase hexadecimal group ID, language code, binary scam label (1 scam, 0 legitimate), and an opaque filename ending in .pcm. Each excerpt is a single 2–24 second mono signed PCM16 little-endian file at 16 kHz. Keep the set outside source control. Never use names, numbers or account IDs as identifiers.

The tool refuses duplicate groups and identical audio, and returns only counts per language, target and level. It cannot verify rights, label quality, speaker, fraud outcome, attribution or campaign independence. Reviewers must establish these separately. Use a preregistered sampling rule and one independent excerpt per call. Keep related speakers, campaigns, families, scripts, forwarded audio and channels together and outside training. Separate real calls from acted, synthesized or modified speech. Include benign banks, genuine emergencies and security advice as difficult controls. Tally insufficient evidence as missed detections on positive calls. Do not interpret clip results as whole-call protection. Assess time to first alert and dropped windows separately in the actual host.

## Local weights

The optional training archive is built when the development checkpoints exist. It contains adapter.pt with the trained residual adapter and normalization statistics, student.pt with the selected student weights, the float and INT8 ONNX exports, vocabulary, training scripts and aggregate reports. It omits the base teacher, signing keys, per-example targets, downloaded datasets and audio. Restore the pinned teacher separately for training. Use the source repository for the host and Android test tools.
