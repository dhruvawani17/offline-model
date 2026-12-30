# Saath · Offline Android scam checks

**Project records** — [Work plan and priorities](plan.md) · [Results and decisions](results.md) · [In-call benchmark](BENCHMARK.md)

[Saath Lab 2.1 results and installation](V21.md) cover the separate second-stage experiment. The instructions below describe the original V2 build.

**Evaluation build.** This app can miss scams and interrupt ordinary conversations. Its ability to identify real scam calls is unmeasured. [V2 results and limitations](V2-RESULTS.md) include false alerts, missed requests, speech error rates and sample counts.

## Try it

1. Install [the debug APK](out/saath-test-arm64.apk) on an Android 8+ ARM test phone. The APK includes both 32-bit and 64-bit ARM libraries; see the [physical-device checklist](ANDROID-QA.md) for verification still required. Text and local-file checks need neither microphone access nor a phone-role change. The standard app has no internet permission. It declares microphone, call, notification and full-screen notification permissions for their respective optional flows.
2. For Indian speech, copy a matching file from [the signed pack directory](out/packs) onto the device. Under **Automatic · multilingual** choose **Import offline pack**. Import activates it. Change the selection for a different language. The app never fetches packs. Automatic mode uses bundled Whisper and performed substantially worse on Indian speech.
3. Choose local audio, share text or audio to Saath, or record a sample with consent. The app checks up to the first 120 seconds of an audio file in multiple windows. Type or paste up to 8,192 characters including links. No link is opened.
4. A high warning or a request for review is a reason to pause and verify independently. Inconclusive includes poor audio, missing evidence and unsupported phrasing. It never establishes that a person, link or payment is safe.

| Speech | Pack |
|---|---|
| Hindi and English mixed | [hi-en](out/packs/hi-en.saath) |
| Hindi | [hi](out/packs/hi.saath) |
| Marathi | [mr](out/packs/mr.saath) |
| Bengali | [bn](out/packs/bn.saath) |
| Gujarati | [gu](out/packs/gu.saath) |
| Tamil | [ta](out/packs/ta.saath) |
| Telugu | [te](out/packs/te.saath) |
| Kannada | [kn](out/packs/kn.saath) |
| Malayalam | [ml](out/packs/ml.saath) |
| English and experimental automatic mode | Included |

The interface is English. Native and English-mixed text was represented in training. Only Hinglish has a dedicated code-switching speech pack. Mixed-language speech for the other languages and Indian English across accents need separate testing. There is no validated language. Pack payloads are below 250 MB each. The trained detector itself is about 0.58 MB plus vocabulary. Speech models and the full APK are much larger.

## What runs locally

- The detector accepts speech, text, or a consented host PCM stream. It transcribes with Whisper Base, an IndicConformer pack or Hinglish Swift. On inconclusive automatic non-English speech it may run Whisper translation locally and use legacy rules for a review. That can add substantial latency.
- A trained compact transformer scores risky intent and seven tactics. Additional checks look for concrete requests, remote support, job fees, off-platform contact, risky links and deceptive collection requests. The policy uses language-specific words and cannot generalize to arbitrary speech. See [training details](ml/README.md).
- [Android SDK](out/saath-sdk.zip) and [integration instructions](SDK.md) cover host audio, text, first-party login domains, and payment prompts. The host must supply its own authorized data. Saath cannot read other apps' messages, intercept third-party calls, monitor Chrome, inspect bank accounts or block transactions. [Android audio capture rules](https://developer.android.com/media/platform/sharing-audio-input) apply.
- The standard app has no internet permission, account, analytics or saved conversation history. The optional phone interface keeps caller details in the app instead of its own call notifications. The standard app disables legacy backup and excludes its files and settings from Android 12+ cloud backup and device transfer. This is not evidence about a particular phone maker’s migration tool; do not use personal data in device-transfer tests. Android telecom, the keyboard and sharing apps retain their own access and privacy boundaries. The selected language and imported models persist. Temporary audio and transcripts occupy memory. Immediate erasure cannot be guaranteed. A keyboard, document provider, source app or SDK host has its own privacy boundary.
- No speaker authentication, verified family check, location tracking or video detection is present. An experimental acoustic diagnostic remains in the SDK for evaluation only. The unrelated HTML practice exercise and family drill are separate from this app.

## Build and verify

Use JDK 17, Android SDK Platform 36 for the app, Platform 35 for the detector, Talk and host tests, and Build Tools 35.0.0. Set ANDROID_HOME or configure local.properties. The initial build uses public dependencies. The shipped detector weights, vocabulary and pack verification key are in detector/src/main/assets.

```sh
python3 tools/fetch.py
./gradlew :app:assembleDebug :app:assembleDebugAndroidTest :detector:assembleRelease
python3 tools/package.py
(cd out && shasum -a 256 -c SHA256SUMS)
```

The default APK contains both ARM runtimes. For a smaller **debug** APK for a known device, first check the device's supported ABIs (for example with `adb shell getprop ro.product.cpu.abilist`). Then use one of these flags with the standard app:

```sh
./gradlew -PsaathAbi=armeabi-v7a :app:assembleDebug
./gradlew -PsaathAbi=arm64-v8a :app:assembleDebug
```

The output is `app/build/abi/<abi>/outputs/apk/debug/app-debug.apk`. The standard APK and SDK packaging command still uses the universal build. In the 19 December cloud build, universal was 215.18 MiB, ARM32 was 180.37 MiB, and ARM64 was 190.77 MiB. Use the universal APK if unsure; single-ABI builds keep the same models and need physical-device checks too.

After caching dependencies the Gradle build can run with `--offline`. Large binaries and development keys are excluded from Git. Gradle normally signs these debug builds with a development key. Before export, the standard and Lab packaging scripts use Build Tools 35.0.0 to verify both APK signatures and require the same single signing certificate. This cannot prove who owns that certificate or whether the APKs came from the same source revision. Local checksums detect subsequent changes. Keep debug builds out of production. Check third-party license terms before distribution. Model credits and license texts are bundled in the assets. See [test reproduction and the field audit](ml/README.md), [machine-readable results](reports/evaluation.json) and [the previous evaluation](V1-RESULTS.md).

## Host and device QA

- Run `bash tools/test-host-text.sh` with JDK 17 and Android SDK 35 to check the shipped text model and policy on the host, without running speech recognition.
- Follow the [Android QA checklist](ANDROID-QA.md) for privacy, TalkBack, offline behavior and physical ARM32/ARM64 checks. [Field-quality scoring](benchmark/FIELD-QUALITY.md) is separate from device QA. Neither a passing build nor a packaged ABI establishes real-call detection accuracy.
