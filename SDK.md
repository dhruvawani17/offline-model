# Embedding the detector

The SDK consumes PCM already available to the host, such as a VoIP app's own decoded remote audio, with user consent. It never opens a microphone, reads call logs, or registers a phone service. Integration in a system dialer requires its vendor to supply an authorized audio stream. An ordinary app or call-screening role has no general access to both sides of a cellular call. See [Android audio input sharing](https://developer.android.com/media/platform/sharing-audio-input).

## Gradle integration

For the prebuilt evaluation bundle, copy detector-release.aar and sherpa.aar into the Android host's libs directory. Use compile SDK 35, min SDK 26 or newer, Java 17, Maven Central and the following Groovy configuration. The tested APK targets arm64-v8a. Exclude the upstream duplicate shared runtime for 32-bit x86.

```groovy
android {
    defaultConfig { ndk { abiFilters 'arm64-v8a' } }
    androidResources { noCompress += ['onnx'] }
    packaging { jniLibs { excludes += ['lib/x86/**'] } }
}
dependencies {
    implementation files('libs/detector-release.aar', 'libs/sherpa.aar')
    implementation 'org.jetbrains.kotlin:kotlin-stdlib:2.2.21'
    implementation 'com.microsoft.onnxruntime:onnxruntime-android:1.22.0'
}
```

For a source build, use the app module in the repository as the reference. Avoid asset name collisions and verify native library compatibility when integrating with a host already using an inference runtime. Verify licenses before distribution.

## Audio checks

For conversation-risk checks on the current source build use `Detector.forScamDetection(context.getAssets(), pack, false)`. Pass null for the automatic speech model. This skips loading and running the experimental acoustic model. The returned diagnostic fields are zero windows and a NaN margin. That indicates no voice assessment. Legacy constructors run the Dhwani diagnostic only when its optional asset is present. The standard APK omits voice weights. See [Dhwani build and checks](reports/roadmap/dhwani.md). The trial flag requires separate character-model assets. Earlier packaged SDKs do not expose the factory.

Initialize once on a worker. For a clip, call `engine.analyze(mono)` on that worker with normalized float samples at 16 kHz and no more than 24 seconds. Read `transcript`, `finding`, `quality` and `translationReview`. Automatic mode uses Whisper. A second local translation can suggest REVIEW when native processing is inconclusive. Explicit packs skip this pass. `language` for a pack is a selection, not an estimate. `languages` is a script heuristic and cannot identify the languages reliably. Never log, persist or forward private content. Avoid displaying the experimental acoustic margin or an identity claim. It triggered on 26 of 108 human recordings.

For text up to 8,192 characters, call `engine.analyzeText(text)` or create `new IntentModel(context.getAssets())` in a try-with-resources block on a worker. `Pressure.inspect` alone runs only the legacy policy. Trained scores cover the transcript, while the final decision includes rule evidence. `Score.risk` is an uncalibrated model output outside the training domain. Disregard it when `enoughEvidence` is false. A standalone signal may still prompt review. None of the levels should be used to approve a transaction.

For rolling checks, create a fresh session for each conversation. Host methods below represent the host's own warning UI. Callbacks run on the SDK worker. Post any UI work to the main thread. Present every host through the shared `Verdict` states and `Verdict.Copy`:

- `Input unavailable`, `Insufficient speech` and `Inconclusive` show no warning and no payment advice.
- `Assessed without indicators` shows no warning and never says the call is safe or verified.
- `Suspicious evidence` shows caution; `Strong fraud evidence` shows high risk and only the evidence codes that matched the finding.
- `Verdict.score` is nullable: null when analysis did not run. Never substitute zero.
- `CallVerdictLog` keeps earlier supported warnings with their first timestamp, shows the current state separately, and clears all references on `end()`.

```java
Detector engine = Detector.forScamDetection(context.getAssets(), null, false);
CallVerdictLog presentation = new CallVerdictLog();
CallSession session = new CallSession(engine, result -> {
    Verdict verdict = Verdict.fromResult(result, Verdict.SourceType.HOST_AUDIO,
        null, null, System.currentTimeMillis(), null, null, Verdict.Coverage.unknown());
    CallVerdictLog.Display display = presentation.present(verdict);
    showState(display.title(), display.detail());
}, () -> showUnavailable(Verdict.Copy.detail(
    Verdict.inputUnavailable(Verdict.SourceType.HOST_AUDIO, Verdict.REASON_ANALYSIS_UNAVAILABLE,
        System.currentTimeMillis(), Verdict.Coverage.unknown()))));

// For each decoded frame, 16 kHz mono signed PCM16. A 20 ms packet is 320 samples.
boolean accepted = session.offer(frame, frame.length);
if (!accepted) showCoverageGap(session.coverage(false));
```

Ending a call:

```java
try {
    session.finishInput();
    Verdict.Coverage coverage = session.coverage(false);
} finally {
    session.close();
    presentation.end();
}
```

One session collects eight seconds before the first inference and advances every four seconds. It takes packets up to four seconds. Inference is asynchronous. If the worker is occupied when the next window completes, that window is dropped and offer returns false. No growing queue or blocking inference on the audio thread. A bounded transcript history combines consecutive windows for up to 60 seconds of input and at most 3,600 preceding characters. Expiration is checked on submission. Closing clears the history. A paused session retains references until the next submission or close. Overlapping speech may repeat. The engine only uses a combined assessment when its level increases above both pieces. The host should deduplicate repeated alerts and end the session on hangup.

Use `flush()` once input ends to submit the remaining audio if at least two seconds are available. If busy, retry later from a worker. A successful flush indicates submission or an empty tail. Wait for the final callback if needed before closing. Use `session.close()` to discard the tail and stop processing. An active callback may finish. The host should discard late results using its call identity. Close the detector on a worker after its sessions end. Do not carry audio or results between calls. The SDK runs inside the host process, so its privacy also depends on the host's permissions and data practices.

## Speech packs

On a worker, use `LanguagePack.install(context, stream)` to verify the signature and model hashes and install a pack in internal no-backup storage. The installer closes the input. It refuses duplicate languages, oversized payloads, path changes and unknown signatures. Read `LanguagePack.installed(context)` and pass a selection via `new Detector(context.getAssets(), LanguagePack.open(context, "hi-en"))`. Use one detector at a time to bound memory. Close before switching. There is no runtime model download. The public signing key is part of the detector. Signed pack delivery is separate from APK signing. Installed files rely on Android private storage after installation.

## Host-owned pages and payments

A browser or fintech host can call these hooks inside its own UI. The SDK has no browser, SMS, call or payment privileges. For a flow that requires your own fixed login domains, configure the exact ASCII names in trusted application code. Supply the actual destination separately from visible text. Recheck on navigation and redirect. This example uses a reserved demonstration name.

```java
Pressure.Finding page = HostChecks.checkPage(
    destination, visibleExcerpt, java.util.Collections.singleton("bank.example"),
    asksForCredentialsOrPayment);
Pressure.Level prompt = HostChecks.paymentPrompt(
    currentSessionFinding, isNewRecipient, remoteControlActive);
```

The origin check requires HTTPS and standard port 443 with no user information. There is no implicit subdomain trust. Use only on first-party flows. A match says nothing about site content or compromise. The link inspector analyzes the literal input, cannot see redirects, and can miss shortened, obfuscated or bare domains. It does not access DNS or a reputation list. The host supplies any remote-control signal through its own authorized mechanisms. Associate a prompt with the current conversation only. The SDK cannot observe other apps, stop a transfer or authenticate account owners. These rules have unit tests, no field accuracy measurement.

## Device measurements

The separate instrumentation APK runs inside the test app. With an authorized ARM64 device, USB debugging, adb, ffmpeg and the repository's generated clip, run `bash tools/phone-benchmark.sh auto 30` in airplane mode. For an imported pack, substitute its code. The example uses the same English workload to compare inference cost, regardless of pack. Test with language-matched fixtures for deployment. It installs both debug APKs and places eight seconds of synthetic PCM in private test app storage. No private call is required. It emits initialization time, first inference, warm text and audio p95, count exceeding four seconds, sampled PSS, thermal status when available and charge counter before and after. Unavailable charge readings and short trials cannot measure battery drain. Repeat with a matched idle control and an unplugged sustained workload. Sampled PSS can miss peaks. Power and thermals are whole-device signals. No Android hardware result is available yet.

### Measuring the live analysis worker

For an authorized test session, call `session.diagnostics()` after `finishInput()` to inspect full/tail window submissions, backpressure drops, completed and failed analyses, and maximum queue and worker time in nanoseconds. A declined `flush()` is retryable and is not counted as a drop. A window discarded on close need not be completed or failed. Queue timing starts after the PCM copy and worker timing excludes the result callback and UI. These aggregate counters contain no audio, transcripts, identifiers or warning conclusions. Use a separate paced device run for memory, energy and cue-to-visible warning measurements; do not treat queue or worker maxima as end-to-end warning latency.
