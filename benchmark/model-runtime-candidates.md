# Model runtime candidate decisions

Baseline revision `be0b168c28a1716ebdff9496ad0532d2bfd187d6`. These are separate experiments, not stackable percentage savings. No weights, thresholds, ASR windows, or shipping thread settings changed.

| Candidate | Controlled evidence | Decision |
|---|---|---|
| Text model: one ONNX intra-op thread instead of two | Linux JDK 17 / ONNX Runtime 1.22; exact outputs on 134 fixtures across four JVMs. On the timed workload, mean process CPU per inspection was about 49% lower for short text and 52% lower for repeated text. Longer-input p95 was mixed. | First candidate to test on ARM32 and ARM64 Android. Do not infer battery or field gains. |
| Text model: two threads, idle worker spinning off | Separate Linux ABBA run; 54 exact outputs. CPU was about 21% lower for short and 33% lower for overlapping text, while saturated p95 rose about 8% and 13%. In a separate short-input experiment with a 15-ms gap, process CPU per call plus wait fell from 23.29 ms to 5.67 ms. | Second handset contender for paced idle-heavy workloads. Compare with the one-thread setting, not as a combined gain. |
| Automatic speech: one Sherpa thread instead of three | Same shipped Whisper assets and actual `Detector` in four separate Linux JVMs, four generated 8-second English clips, 12 timed clips per process. Transcripts, result levels and risk digests matched. The initial one-thread median was 839–888 ms vs 624–697 ms with three threads. A separate full script run reproduced the policy results and measured 834–868 ms vs 609–619 ms. Across both runs, process CPU per clip was 897–938 ms vs 1,697–1,955 ms. | Keep three in the standard speech route: lower CPU did not offset slower wall time for timely warnings. This is not Android or Hinglish evidence. |
| Experimental bounded conversation state | Archived synthetic Stage 28 rescore matched the committed report: 31/31 vs 28/31 strong catches, gains in one scripted group, and 17/31 benign alerts in the experiment. Shorter Stage 26 coverage also lost six high warnings in its early-window replay. | Remains experimental. Do not change warning thresholds, shorten the default window, or market either result as improved field accuracy. |

ONNX's [threading guide](https://onnxruntime.ai/docs/performance/tune-performance/threading.html) describes the latency/CPU trade-off from spinning; it does not predict results for Saath.

## Reproduce the candidate tests

Use Linux x86-64, JDK 17, Android SDK 35, and the committed model/vocabulary. Host affinity was CPUs 4–5 for the text-thread comparison, CPUs 7–8 for the separate no-spin experiment, and CPUs 0–3 for the speech comparison. Use available physical cores on your host and record them, rather than assuming those CPU IDs exist.

```bash
baseline=detector/src/main/java/org/saath/detector/IntentModel.java
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
sed 's/opts.setIntraOpNumThreads(2);/opts.setIntraOpNumThreads(1);/' "$baseline" > "$work/IntentModel.java"
bash tools/benchmark-intent-host.sh "$baseline" "$work/IntentModel.java"

sed 's/opts.setIntraOpNumThreads(2);/opts.setIntraOpNumThreads(2);opts.addConfigEntry("session.intra_op.allow_spinning","0");/' \
    "$baseline" > "$work/IntentModel.java"
bash tools/benchmark-intent-host.sh "$baseline" "$work/IntentModel.java"

# Requires ffmpeg with libflite; builds and reads generated English fixtures only.
bash tools/benchmark-asr-threads-host.sh 1
```

The text reproducer provides the standard saturated workloads (the separate 15-ms-gap exploratory result above is not part of that command). Neither tool emits transcripts. Process CPU includes JVM/native-worker work and is not energy. The speech harness fails on output digest differences and keeps all generated files temporary.

## Promotion gate

1. Measure the candidates against their shipping baseline with the [paced workload](../ANDROID-QA.md) on representative Android phones. Compare queue, dropped windows, cold and steady-state time, sampled memory, and power on a validated setup. Include both short and long requests and finish with adequate device evidence.
2. To claim stronger scam detection, freeze a genuinely fresh, consented, independently reviewed set first. Prioritize Hindi/Hinglish and report gold transcript and matched-ASR results separately. Keep late and missed alerts, false interruptions, and abstentions in the denominators. Do not tune on the evaluation set.
3. Scaled-up recall or Google claims require [matched real-device comparative evidence](../BENCHMARK.md), not host timing or archive rescores. Zero verified genuine scam and legitimate calls were added here.
