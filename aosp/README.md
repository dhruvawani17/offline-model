# Saath System · device lab

The system package is `org.saath.app.system`. This directory is a product integration for a separately provisioned AOSP tree. It contains no bootloader, radio firmware, device tree or flashable image. Use a dedicated, supported ARM development phone with working cellular service and a matching vendor audio implementation.

## Reproduce the application build

Use JDK 17, Android SDK platforms 35 and 36, and Build Tools 35.0.0. The Android test APK uses the existing generated English float PCM fixture in `.local-build/speech/en.pcm`. The system release excludes that fixture.

```sh
./gradlew --offline -PsaathSystem=true :app:assembleRelease :app:assembleDebug :app:assembleDebugAndroidTest :app:lintDebug
adb install -r app/build/system/outputs/apk/debug/app-debug.apk
adb install -r -t app/build/system/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell am instrument -w org.saath.app.system.test/org.saath.app.SystemTest
```

Use a stock emulator for that regression. Installing the debug APK cannot grant call capture. The instrumentation test bypasses the radio and supplies paced generated PCM to the real models.

### Timing regression

#### Hindi Lite memory and coverage test

Use JDK 17, the Stage 27 assets described below and an isolated ARM device. The lite option applies to system debug only. It selects one Hindi/Hinglish CTC recognizer. The default below excludes acoustic weights. For a separate ARM64 diagnostic run, prepare [Dhwani](../reports/roadmap/dhwani.md) and add `-Pdhwani=true` to the Gradle command. The full Whisper transcription, translation, learned intent classifier and REVIEW path are absent during lite calls. File checks are unchanged. Do not deploy this build as the multilingual default.

```sh
./gradlew --offline -PsaathSystem=true -Pincremental=true -PliteHindi=true :app:assembleDebug :app:assembleDebugAndroidTest :app:lintDebug
adb install -r app/build/system/outputs/apk/debug/app-debug.apk
adb install -r -t app/build/system/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell am instrument -w -e lite Lekha-kyc-1,Aman-upi-1,Lekha-kyc-0,Aman-upi-0 org.saath.app.system.test/org.saath.app.SystemTest
adb shell am instrument -w -e lite Lekha-upi-0,Lekha-upi-1 -e delay 12 org.saath.app.system.test/org.saath.app.SystemTest
adb shell am instrument -w -e live true org.saath.app.system.test/org.saath.app.SystemTest
```

Check voice_model_installed before interpreting acoustic metrics. The lite test includes worker startup and replays 20 ms packets. Each 250 ms block runs on one worker. Calls starting within 30 seconds reuse reset recognizer weights. For each file, subtract cue from first to get callback delay. A -1 indicates a miss on a risky clip or no interruption on a benign one. A -2 indicates failure. Compare processed blocks with offered blocks, two acoustic frames per complete eight-second window with Dhwani (zero without it) and one window every four seconds after the first. Check elapsed against clip length including delay. Process PSS is sampled every 250 ms from instrumentation and can miss brief peaks. Use 292,968 KiB as a conservative 300 MB decimal limit. Repeat after a cold process start, under memory pressure and over a long call. The live command isolates recognition and omits the acoustic model.

#### Incremental Hindi and Hinglish

Use a system **debug** build with `-PsaathSystem=true -Pincremental=true` and leave earlyTest off. This requires the pinned Stage 27 [model preparation](../ml/streaming27.py) and [synthetic fixtures](../ml/fixtures27.py). The streaming ASR model is Apache-2.0 [betterflow](https://huggingface.co/mobilebytesensei/betterflow-hindi-streaming-ctc), adapted as described in the packaged live/provenance.json. Keep the research build internal. Reinstall both APKs after changing flags.

```sh
adb shell am instrument -w -e live true org.saath.app.system.test/org.saath.app.SystemTest
adb shell am instrument -w -e paced Lekha-hospital-1,Aman-upi-0 -e delay 4 org.saath.app.system.test/org.saath.app.SystemTest
```

The first command runs the incremental recognizer alone as fast as possible. Each file gets a fresh stream. Times are estimates in ms from the start, charging 400 ms per chunk plus accumulated compute lag. Subtract 8,000 ms for the second turn. An earlier warning is premature. The second command replays 20 ms packets in real time with the ordinary path active too. Delay inserts seconds of silence before the second turn. Times include scheduling but exclude initial full detector load. A -1 means no early warning and -2 signals a lane failure. These fixtures are generated regression material, unsuitable for estimating field accuracy.

#### Early speech experiment

For the opt-in first-window experiment only, add `-PearlyTest=true` alongside `-PsaathSystem=true` when building both debug APKs. Reinstall both. Run `adb shell am instrument -w -e preview true org.saath.app.system.test/org.saath.app.SystemTest` for three selected paced regressions. An early time of -1 means no early warning. The preview is disabled by default. It checks the first four seconds once, emits only WARNING and leaves the full check scheduled. It does not restart at later turns. The test begins with the second turn already isolated and models loaded.

The test APK also accepts `-e early 3500` or `-e early 4000`. The build uses 16 existing synthetic Stage 27 files under `.local-build/ml/v27/suites/voices/pcm`. Regenerate them with [fixtures27.py](../ml/fixtures27.py) if needed. Run each prefix separately.

```sh
adb shell am instrument -w -e early 3500 org.saath.app.system.test/org.saath.app.SystemTest
adb shell am instrument -w -e early 4000 org.saath.app.system.test/org.saath.app.SystemTest
```

The test skips the shared eight-second introduction in each fixture. It scores the initial prefix of the second turn and separately scores that full eight-second turn with the same loaded models. Estimated delay equals prefix duration plus synchronous computation. It excludes model startup, audio routing and UI delivery. Only WARNING qualifies for the five-second deadline. Check REVIEW on both risky and benign samples separately. The voice model needs 64,600 genuine input samples at 16 kHz, so both short previews are speech-only. Voice signal in the printed pair comes from the full turn.

#### Sustained stream

Run these separately on an idle test device after installing the system debug and test APKs. The stream uses four generated clips padded or truncated to eight seconds each, repeated twice. No audio or transcript is printed.

```sh
adb shell am instrument -w -e stream en,hi,safe_english,safe_hi,en,hi,safe_english,safe_hi org.saath.app.system.test/org.saath.app.SystemTest
adb shell am instrument -w -e padding 50 -e threads 1 org.saath.app.system.test/org.saath.app.SystemTest
```

Require 15 completed windows, no skips and p95 callback delay under 4,000 ms after window close. The first result also requires model initialization and eight seconds of input. The second command profiles synchronous components without the streaming overlap. Its total includes any translation pass, which the first speech timing excludes. Compare classification and acoustic coverage separately. Transitions between different clips are artificial and unsuitable for evaluating accuracy.

## Integrate on Linux

1. Start with a working AOSP product for the lab phone. In a new directory `vendor/saath` within that tree, place Android.bp, saath.mk, privapp-permissions-saath.xml and a copy of `app/build/system/outputs/apk/release/app-release-unsigned.apk` named `SaathSystem.apk`.
2. Add `$(call inherit-product, vendor/saath/saath.mk)` to the lab product makefile. Use the product's normal lunch target and build with `m`. The app and permission XML must both land on system. Use isolated lab signing keys. Never distribute an image signed with public test keys.
3. Verify the installed package is under /system/priv-app, the matching XML under /system/etc/permissions, and CAPTURE_AUDIO_OUTPUT is granted in `adb shell dumpsys package org.saath.app.system`. Use the target's supported provisioning procedure. Keep the stock emergency dialer installed.
4. Choose Saath System as Phone, allow call notifications, enable automatic SIM analysis and grant runtime permissions. Obtain both participants' consent before testing. No audio or transcript should be written to disk. Check the system privacy indicator and the in-call text.
5. Call from an ordinary SIM phone with no Saath installation. Test with the local party silent and remote speech first, then remote silence and local speech. Confirm remote-only capture, no false coverage on blocked audio, and stop on hold, disconnect, a second call or opt-out. Repeat with handset, wired and Bluetooth routes. A permission grant alone cannot establish audio routing.

Record only aggregate timings, skipped windows, device/OS, memory and power metrics. Treat voice results as research diagnostics. Require independent human and cloned-speaker controls under matched carrier codecs before any public claim.

### Local-only test audio

System instrumentation APKs embed audio fixtures. Keep them local. Only explicitly passing `-Pcontrols30=true` includes the optional human controls. The mixed voice regression set needs both `-Pdhwani=true` and `-Pvoice31Test=true`. Omit these flags for ordinary work. False values exclude the respective sets. Even without these options, the system test APK contains baseline audio. Never substitute it for a standard or lab test APK.
