# Dhwani voice diagnostic · 2026-12-23

[ayush2635, Dhwani](https://huggingface.co/ayush2635/Dhwani-Multilingual-Deepfake-Audio-Detection-Model/tree/ee0187142973e1f02050e47d2a31c55ee0263065) combines XLS-R 300M and an AASIST back end. The publisher lists English, Hindi, Tamil, Telugu and Malayalam. Hinglish and telephone performance remain unverified. The model card lists MIT. Check underlying encoder and data rights before redistribution.

## Local setup

Run from the project root after installing normal build prerequisites. Only the first step needs network access when inputs are missing.

```sh
python3 tools/fetch.py --dhwani
./gradlew --offline -PsaathSystem=true -Pdhwani=true :app:assembleDebug
```

The Android asset is uncompressed and memory mapped in the ARM64 system debug variant. ONNX Runtime still allocates native memory. The standard APK and release builds omit voice weights. The system prototype needs its existing privileged audio path. No network calls or new recording permissions were added. The old standalone model is available for historical experiments via `--legacy-aasist` only.

## Desktop regression

```sh
source tools/test-env.sh
javac -cp "$CP" -d .local-build/test "$D"/*.java tests/DhwaniTest.java
java -cp "$CP" -Dsaath.dhwani="$PWD/.local-build/ml/dhwani/best_model.onnx" org.saath.detector.DhwaniTest .local-build/ml/v31/test
```

Omit the final directory for a synthetic smoke test. The complete regression uses the existing 181 clips, two 3 s windows starting at 0 and 1.5 s per clip and the existing energy gate. Silence and incomplete audio receive no score. Normalize each 16 kHz mono frame using population variance plus 1e-5. Subtract real logit 0 from synthetic logit 1. Average available margins and count a flag at 3 or above, a provisional research threshold inherited from the old diagnostic. The system's full-window path takes the median of all audible overlapping frames. These checks do not measure live warning delay. Different frame lengths change coverage relative to v31.

## Desktop results · 23 December 2026

| Source | Clips | Scored | Flagged |
|---|---:|---:|---:|
| Hindi human | 32 | 30 | 0 |
| Hinglish human | 32 | 31 | 6 |
| Other human | 16 | 16 | 0 |
| Hindi Maya TTS | 8 | 8 | 4 |
| ElevenLabs | 14 | 14 | 0 |
| F5 | 16 | 16 | 0 |
| Fish Speech | 16 | 16 | 0 |
| XTTS v1 | 16 | 16 | 4 |
| XTTS v2 | 15 | 15 | 3 |
| YourTTS | 16 | 16 | 0 |

353 scored windows, median 1,511 ms per 3 s window on a two-thread desktop CPU session. The batch took 708.81 s with some concurrent build activity. Observed Java RSS reached 1,382,496 KiB during sampling. Peak unavailable because the timing utility could not read the kernel clock rate. The active voice path is research-only. The broad false negative rate and high Hinglish false alarm rate block promotion. Do not infer class reversal from weak performance or select a threshold from this regression set.

## Label and signal audit

[Publisher reference](https://huggingface.co/ayush2635/Dhwani-Multilingual-Deepfake-Audio-Detection-Model/blob/ee0187142973e1f02050e47d2a31c55ee0263065/README.md) assigns output 1 to fake. There is no embedded class map in the ONNX metadata. The final operation is a two-output Gemm, so apply softmax once. Its second component equals sigmoid(logit 1 minus logit 0). A margin of 3 corresponds to a softmax score of 0.952574, with no guarantee of calibration. Saath applies this rule to the aggregate margin.

SimMonitor requests mono PCM16 at 16 kHz. Both consumers scale by 32768. Detector centers each 48,000-sample window and divides by the square root of population variance plus 0.00001. The upstream example pads short files and takes only the first window. Saath instead waits for complete frames, skips low-energy and constant audio and uses overlapping windows. HindiLite averages up to two finite margins per 8 s buffer. The full detector uses the median. These are Saath policies.

Run after the host setup above using the existing v31 regression clips. The reference TSV stays local.

```sh
.local-build/venv/bin/python ml/dhwani_audit.py
javac -cp "$CP" -d .local-build/test "$D"/*.java tests/DhwaniParityTest.java
java -cp "$CP" -Dsaath.dhwani="$PWD/.local-build/ml/dhwani/best_model.onnx" org.saath.detector.DhwaniParityTest
```

First eight sorted Hindi, Hinglish and Maya clips each, first three per remaining group. One frame per clip, alternating 0 and 1.5 s offsets within group. This deliberately small regression checks implementation, not generalization.

| Group | Scored / selected | Class 1 wins | Margin ≥ 3 |
|---|---:|---:|---:|
| Hindi human | 7/8 | 0 | 0 |
| Hinglish human | 8/8 | 3 | 2 |
| Other human | 3/3 | 0 | 0 |
| Maya Hindi TTS | 8/8 | 8 | 7 |
| Other-language targeted clones | 18/18 | 8 | 1 |
