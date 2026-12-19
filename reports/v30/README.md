# Saath · 19 December 2026 evaluation

## Frozen negative controls

No genuine call label or clone label is assigned to these excerpts. Test locally with the unchanged Hindi Lite system debug APK SHA-256 `d243a73e1b56e469b99f2514e39a7c873219ac838d7338b83eafdf56f0703293`. The test package stages only public controls when explicitly requested. Do not package private calls.

| Attribution | Scope | Transformation |
|---|---|---|
| Google [FLEURS](https://huggingface.co/datasets/google/fleurs), revision `70bb2e84b976b7e960aa89f1c648e09c59f894dd`, [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/) | Hindi dev set, read speech, 24 distinct prompt IDs | First eight seconds, mono 16 kHz signed PCM16 |
| dianavdavidson [MUCS-Hinglish](https://huggingface.co/datasets/dianavdavidson/MUCS-Hinglish), revision `3c66ee127a7b0e0a746d4df1002858567135edc1`, [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/) | Test shard 0, lectures, 24 clips from four speaker IDs, 15–85% English words in the source segment | Same conversion |

[Selector](../../ml/controls30.py) excludes earlier PCM identifiers plus the FLEURS prompts used for prior voice fit and validation. Selection SHA-256 `9ababe86bff9d8b4a042d9390ae443ca8d12c52f8edc0573356eeda850a8deac`. This is clip-level novelty relative to known Saath experiments. Speaker overlap and upstream model exposure remain possible. After the first run, treat these files as regression controls.

## Reproduce

Use the cached licensed sources and local assets in [the Android instructions](../../aosp/README.md). Use an isolated emulator with the frozen APK installed. Run from the workspace root.

```sh
.local-build/venv/bin/python ml/controls30.py
./gradlew --offline -PsaathSystem=true -Pincremental=true -PliteHindi=true -Pcontrols30=true :app:assembleDebugAndroidTest
adb install -r -t app/build/system/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell am instrument -w -e controls30 true org.saath.app.system.test/org.saath.app.SystemTest
```

The [test runner](../../app/src/androidTest/java/org/saath/app/SystemTest.java) runs unpaced. Each clip requires 32 speech blocks, two acoustic frame checks and one complete window. Count strong warnings and the separate voice diagnostic at margin ≥3. Unscorable clips must be reported. Wall time covers model loading or reuse, processing and drain. No annotated risky cue is present, so these timings cannot measure warning latency.

## Other sources reviewed and excluded

| Source | Reason to exclude from this run |
|---|---|
| [SquadStack](https://huggingface.co/datasets/Squadstack/conversational-streaming-asr-benchmark/blob/main/README.md) | Access reviewed individually, license specific to ASR evaluation. No independently verified fraud labels. |
| [Vartalaap](https://huggingface.co/datasets/kapturecx/Vartalaap) | Includes consented cloned timbres in synthetic conversations. Gated, noncommercial research only. Obtain appropriate product evaluation rights separately. |
| [MHTVDD](https://huggingface.co/datasets/JayrajLakkad/MHTVDD) | CC BY 4.0 card requires access agreement and contact sharing. No agreement submitted. Check Hindi voice-generation methods and source rights before use. |
| [IndicSynth](https://huggingface.co/datasets/vdivyasharma/IndicSynth) and [MAVOS-DD](https://huggingface.co/datasets/unibuc-cs/MAVOS-DD/blob/main/README.md) | Noncommercial restrictions. No broader permission obtained. |
| [IndiF](https://github.com/nitinc24009/IndiF) and [ICFD-31k](https://github.com/SPELLAILab/ICFD-31k) | TTS audio and generated transcripts cannot establish genuine-call accuracy. |
| [HumynLabs](https://huggingface.co/datasets/HumynLabs/e-commerce-customersupport-hinglish-audio) | Speakers read the same customer-service prompt. No spontaneous phone calls. |

No participant contact data or recordings were submitted externally. Public license review does not establish every privacy, publicity or commercial right.
