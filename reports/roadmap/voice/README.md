# Hindi and Hinglish operating-point comparison · 23 December 2026

This is decision-threshold calibration, not probability calibration. No weights were fitted on these clips. [Split generator](../../../ml/dhwani_split.py) · [Local mixed-language TTS](../../../ml/dhwani_prompts.py) · [Scoring and calibration](../../../ml/dhwani_compare.py) · [INT4 conversion](../../../ml/dhwani_compress.py).

## Data and limits

The split was locked before scoring. SHA-256 of the local manifest is `a5c41ca92ca2c2408b272d8a6e2a2b865c1fe787d1143cdbc2f22986ea15b56e`. Each of four groups contributed 20 validation clips and 32 test clips. Input prefixes were screened against earlier cached PCM and each other. Unseen means held out from this Saath calibration and earlier identified Saath voice clips. Upstream pretraining overlap is unknown.

- Hindi human speech comes from [Google FLEURS](https://huggingface.co/datasets/google/fleurs) read speech in the Hindi test archive. Hindi speaker independence could not be confirmed.
- Hinglish human speech comes from a [separate MUCS lecture shard](https://huggingface.co/datasets/dianavdavidson/MUCS-Hinglish/tree/3c66ee127a7b0e0a746d4df1002858567135edc1/data), SHA-256 `2dcb618f898fa009d2f48947059fd5ce416b99a81339a6c86f254cb3d54f513d`. Four speakers for validation and eight different speakers for testing, absent from the earlier mixed-language voice sample. Metadata filters the full source segment to 15–85% English. A particular short window may contain only one language.
- Hindi synthetic speech comes from [Hansda Maya2 Ishwari](https://huggingface.co/datasets/Hansda/hindi-maya2-ishwari-20h), separate source shards for validation and testing. Hinglish TTS was synthesized locally with Lekha from separate prompt sets. Both synthetic voices recur across splits. Maya also occurred in v31 development. Do not treat this as generalization to new generators.
- These are controlled speech excerpts and ordinary synthetic voices. No private recordings, real scam calls, phone codec trials or targeted impersonation samples are represented. Source and generator differences can inflate apparent accuracy.

## Decisions and performance

For each model, select the highest balanced accuracy with validation false-positive rate at most 5%. Prefer fewer false alarms then a higher threshold on ties. Save the threshold before running test inference. Each JSON pairs the locked threshold and the previous margin of 3 on identical audio. A threshold is a raw margin, not a calibrated probability. All headline percentages use scored clips only. Count abstentions separately.

Mac ARM64, ONNX Runtime CPU, two intra-op threads and one inter-op thread, basic optimization, memory arena and pattern disabled. Each fresh Python process warms up once. Measure per-clip preprocessing after PCM loading and gating plus synchronous inference. Report peak process RSS, including interpreter, runtime and model, using macOS getrusage. This is not Android PSS. One run per model, sequential, with no thermal or battery controls.

Use one window at the same clip start. Gate all models on 35 active 20 ms blocks within the first 3 seconds. Dhwani uses normalized 48,000 samples and fake minus real logits. AASIST uses 64,600 raw float samples and the opposite class order. Different native frame lengths mean different evidence durations. Inference times exclude waiting for audio. This differs from the previous two-window regression.
