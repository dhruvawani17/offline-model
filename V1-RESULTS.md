# Evaluation • 16 December 2026

**Experimental. No production accuracy claim.** The Android app and AAR compiled. The detector itself ran on an Apple silicon Mac using the same Java sources, ONNX files and sherpa-onnx version with native Mac runtimes. No phone or emulator was available for device testing. The Android mic, media decoder, UI, power use, native asset loading and live call path remain unverified on Android.

## Speech and request detection

There were 21 synthetic clips in 14 spoken languages, with one main hospital payment script translated across languages, two other suspicious requests and five benign controls. All clips used installed computer voices. They are development examples, not an independent test set. The rules were revised using these cases. The exact prompts are in [tools/test-clips.sh](tools/test-clips.sh).

| Inputs | Final request result | Observations |
|---|---|---|
| English, Hindi, Spanish, French, Italian, Japanese, Portuguese and Mandarin hospital demands | 8 warnings | Some translations changed the amount, relationship or wording. |
| Arabic, Bengali, German, Kannada, Tamil and Telugu hospital demands | 6 inconclusive | Missed requests. Kannada was identified as Sinhala. Some translations repeated or invented words. |
| English police impersonation | 1 warning | The demand and attempt to keep the recipient on the line were detected. |
| Hindi bank OTP request | 1 inconclusive | The translation dropped the OTP reference. |
| Five routine or safety messages in English, Hindi, German and Spanish | 5 inconclusive | No warning after correcting English negation. An earlier version falsely flagged an English bank advisory and a Spanish message saying no payment was required. |

Overall, 9 of 16 suspicious clips triggered a warning. Seven misses count as failures even though the app gave no assurance of safety. Five benign examples received no warning. Language identification, correct transcription, translation quality and scam detection are different tasks. One successful sample cannot establish support for a language. No Marathi or code-switched speech was tested. All speech examples were synthetic, so these counts do not measure human scam detection in the field.

## Acoustic experiment

Twenty of the 21 synthetic clips were long enough for the acoustic model. All 20 exceeded the provisional logit margin threshold. One short clip was skipped. The sound of synthetic speech was detected even when its content was harmless. Two public English [speech recognition samples](https://huggingface.co/csukuangfj/sherpa-onnx-whisper-base/tree/bb53ee204431c90d314c1cc08d28d23e5b7927cc/test_wavs) had margins of −0.795 and −0.140. These are ordinary speech checks, not a vetted anti-spoofing corpus.

After 8 kHz G.711 μ-law conversion and resampling to 16 kHz, the first reference changed to +0.725. This exposed a false alarm at the original zero cutoff. The app now withholds a synthetic indication below +3. This heuristic was chosen after looking at the examples. No independent cutoff calibration, human error rate or accuracy on modern voice clones has been established. The German demand also changed from inconclusive to a warning after compression despite significant mistranslation.

The [AASIST model card](https://huggingface.co/SpeechAntiSpoofingBenchmarks/AASIST) reports 43.01% equal error rate on InTheWild for its own evaluation pipeline. Its published result is not a test of this implementation. Keep this signal experimental.

## Engineering checks

- All 33 text regression cases passed. The test harness also checked silence, invalid PCM, oversized input, session closure, flushing, call isolation and an eight-second stream delivered in 20 ms packets.
- The Android package passed signature verification and 16 KB zip alignment. The merged manifest requests only RECORD_AUDIO. There is no INTERNET permission. The package includes all three ONNX files, the vocabulary and ARM64 native libraries.
- The test APK is about 190 MiB. The model files alone total about 154 MiB. Neither the original size goal nor the 150 ms latency target has been achieved. The host took roughly 0.5–1.5 seconds per short synthetic clip excluding model loading. These are Mac measurements. The SDK waits for an eight-second window before its first normal result.
- The missing next benchmark is a separately collected, speaker-disjoint and generator-disjoint multilingual corpus with benign urgent requests, actual human voices, genuine code switching and different codecs. Report misses, false alerts, abstentions and time to warning by language. Measure the phone's memory, heat and battery before any safety pilot.
