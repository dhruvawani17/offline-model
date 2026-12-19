# Sustained efficiency run sheet

Copy this blank sheet into the private study folder. Use it with the [paired outcome protocol](../BENCHMARK.md), not instead of it. Use fictional or consented inputs and approved call paths only.

1. **Freeze before running:** commit/build and APK/model digests; phone model/API/ABI and initial battery/temperature; workload ID and duration; call route, audio level and screen state; test order and repeat count; warm/cold criteria; inclusion and abort rules. Write down the minimum energy improvement worth claiming and the paired uncertainty method before looking at results.
2. **Run three conditions:** idle/no call, identical call with the feature off, identical call with it on. Use a paced 30-minute workload and alternate on/off order across repeats. Reset to the declared starting conditions. Use the same handset for each within-product feature-on/off pair, a stable network path, and a validated battery-side power measurement or comparable device energy counter. Record instrument and uncertainty. A USB charging current or battery percentage alone is not a comparable energy measurement.
3. **Keep the record below** without phone numbers, audio or transcripts. Use “unmeasured” if the meter or platform cannot provide comparable data. Log interrupted runs and startup failures, not just successes.

| Pair | Product + route + build | Order, start temp and battery | Idle J / min | Off J / min | On J / min | Added J / min (on − off) | Sampled peak PSS / thermal | Lost windows / failures |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| | | | | | | | | |

Report each paired energy increment, repeat count, and prespecified uncertainty. State any hardware or route difference beside the result; a Saath Talk LAN run and a Google cellular run do not isolate detector efficiency. Report visible warning timing and miss-inclusive five-second recall via the paired scorer, not this energy sheet. No external accuracy, speed or battery claim without equivalent runs and aligned evidence.

## Reproduce the engineering checks

For the text microbenchmark, save a baseline source file from the frozen revision and compare against the current checkout using the same model/vocabulary and JDK 17/Android SDK 35:

```sh
git show 72d8b2cd9a08eda601de94cee857da9947b8730e:detector/src/main/java/org/saath/detector/IntentModel.java > /tmp/IntentModel.java
bash tools/benchmark-intent-host.sh /tmp/IntentModel.java
```

The runner rotates baseline/candidate order across separate warmed JVMs and rejects output-digest differences. Its allocation statistic covers Java objects allocated by the calling thread, not the ONNX native heap. Fixture replays and microbenchmark timing do not replace physical-device evidence. Use the [paced device run](../ANDROID-QA.md) to observe source pacing separately from inference backpressure before measuring visible alert timing in full calls.

For the foreground text-session change, run `bash tools/benchmark-intent-session-reuse.sh` on Linux with Java 17 and Android SDK 35. It compares opening/closing the shipped ONNX session for each fixture with opening one session for the same requests, alternating in ABBA order. It does not exercise Android Activity events. For the production feature-packing change, use the baseline-vs-candidate text harness above with the frozen `51d39bb7a7f5d8db948e35c1d089e50b6a749632` source as the baseline.
