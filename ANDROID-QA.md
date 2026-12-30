# Standard Android app release checks

## Offline language ID

Use only the synthetic Hindi float32 fixture produced by `tools/test-clips.sh`. On a dedicated debug emulator with both APKs installed, run from the project root. Require `lid_smoke=passed` and instrumentation code -1. The test exercises the actual APK asset mapping, ranking and silence handling.

```sh
adb -e shell run-as org.saath.app mkdir -p cache
adb -e shell -T 'run-as org.saath.app sh -c "cat > cache/lid-test.f32"' < .local-build/speech/hi.pcm
adb -e shell am instrument -w -e lid_smoke true org.saath.app.test/org.saath.app.OfflineBenchmark
```

On a physical phone, check an imported synthetic voice note offline. The safety result should appear independently of the language hint. Confirm no automatic language-pack change, no hint for text checks and no new permission prompts. Record peak memory with ASR, latency, long silence and code-switching separately. A correct suggestion on one fixture does not establish language accuracy.

These are device checks, not field accuracy tests. Use the **standard debug APK** only. No uploaded recordings, SIM interception, account access or simulated losses that involve real payments or emergency calls. Record each result as **pass**, **fail** or **not run** with commit, APK digest, phone model, Android API, reported ABI and test date. A host test, emulated result or APK ABI check does not cover a physical handset.

## Minimum physical-device matrix

| Device | Why to run it |
| --- | --- |
| A 32-bit ARM Android 8 or 9 phone (API 26–28; target 2–3 GB RAM) | Verifies the actual oldest-device native load, not just the presence of an archive entry. |
| A 64-bit ARM Android 8 or 9 phone (API 26–28) | Tests older OS behavior independently of native ABI. |
| A current 64-bit ARM phone (API 33+) | Tests the newer permission and notification paths. |

Use an authorized test device with no private call history. Select it via USB with `adb -s SERIAL` or `ANDROID_SERIAL`; do not put the serial in reports. Confirm device API and reported ABI via `adb shell getprop ro.build.version.sdk` and `adb shell getprop ro.product.cpu.abilist`. A 64-bit phone that also lists `armeabi-v7a` does not count as the 32-bit run.

## Smoke sequence

1. Build and package the baseline as described in [README.md](README.md). Verify `out/SHA256SUMS`. The legacy file `out/saath-test-arm64.apk` is checked for both ARM ABIs during packaging. Unpack nothing on the phone. On a dedicated handset, install normally and launch from the home screen without granting microphone access or changing its default phone role.
2. Turn on airplane mode, turn Wi-Fi off, and disconnect any other data connection. From the launcher go to the scam checker. Paste a benign text and a fictional explicit potentially risky request, then repeat by sharing plain text from another app. Never open any included address. Verify scanner input and results appear without a network prompt or a crash; a lack of warnings must not say a message is safe. Record outcomes, not private message contents.
3. Play or import a short generated, licensed, or consented test clip from local storage. Verify a cancelled file selection leaves the UI usable. Use a valid matching pack and verify malformed pack import fails without replacing the previously selected working pack. Restart and test the selected pack offline again. Do not use cloud-backed files when testing offline document access.
4. Deny the sample-recording microphone prompt and verify text and local audio remain usable. Grant it only on the test device and verify start/stop; ensure a silent session says no clear speech was checked, not that the call was safe. Background and reopen the permission-granted screen, then revoke the microphone permission and confirm it does not keep recording. No telecom role change is required for these checks.
5. Force-stop, re-open, and rerun text and local audio. Exercise rotation/backgrounding during import and one active check; log broken or stale results. Run the benchmark below on each device, then repeat after restarting the app and after prolonged testing. Record app-level crash/ANR, sampled PSS, thermal state on supported APIs and any missed setup. Report emulator results separately.

## Offline benchmark

With APKs in `out/` and a USB-connected test device in airplane mode with Wi-Fi off, run from the project root:

```sh
bash tools/phone-benchmark.sh auto 30
bash tools/phone-benchmark.sh hi-en 30 /path/to/local-hinglish.pcm
```

Fixtures are local 16 kHz mono raw float32 little-endian PCM. The runner takes the first eight seconds, pads shorter inputs and temporarily stores the input inside the debug app. Use synthetic, appropriately licensed or consented audio only. Defaults are `.local-build/speech/en.pcm` for automatic mode and `.local-build/speech/<pack>.pcm` for a selected pack. Import that pack in the app before benchmarking it. The script does not change device network settings and removes only its own audio fixture when it finishes. If the device disconnects and cleanup fails, reconnect over USB and use `adb shell -T run-as org.saath.app rm -f files/benchmark.pcm`.

Read `init_ms`, `first_8s_ms`, `audio_p95_ms`, `max_sampled_pss_kib`, `max_thermal_status` and `over_4s`. Instrumentation success means it decoded its test fixture and returned the requested count, not that every round met its latency target or that the app correctly detects real scams. Report the oldest device separately. Test role grants, real ringing, dual SIM, Bluetooth, call waiting, emergency handoff and any system-build behavior in an authorized telecom test environment; do not infer coverage from this offline matrix.

### Paced local load (optional)

Supply a fourth argument to loop one **generated** eight-second fixture into the real SDK at 20 ms per frame, on the same airplane-mode test phone. The third argument may be empty to use the pack's default fixture. The loop count is used only in serial mode; use its default of 30 for this command.

```sh
bash tools/phone-benchmark.sh auto 30 '' 60
bash tools/phone-benchmark.sh hi-en 30 /path/to/generated-hinglish.pcm 1800
```

Run for 8–1,800 seconds. Compare `source_elapsed_ms` with the requested duration, and report full-slot lateness (`source_hitches_ge_20ms`, `source_max_lateness_ms`) separately from `dropped_full_windows`. Late input shifts the schedule rather than rushing queued frames; a heavily stretched run understates real-time load. The SDK counts submitted full and tail windows, completions and failures separately, then reports queue/analysis maxima. The first SDK callback is **not** cue-to-visible-warning latency. PSS is sampled every five seconds, thermal status when supported, and no energy metric is produced. The script cleans the same temporary fixture on exit.

This repeats a single fixture through the detector. It does not test a microphone, network, actual call, UI rendering, field accuracy, or Google. Report provisional device results and any pacing disturbances rather than drawing field or battery conclusions.

## Privacy and accessibility checks

- On a dedicated test phone and using invented text and test numbers, open the message editor, results and both phone screens. Check that screen capture and Recents previews do not reveal their contents. Leave and return, rotate the screen, then restart the process; check that draft dial digits and analysis results do not reappear unexpectedly. Source apps, enabled keyboards and Android telecom surfaces have their own privacy settings.
- Enable TalkBack and the largest supported text size. Verify focus reaches the label, input, inline error and retry button in order. Paste blank and overlong text, correct it in place, then submit a valid sample. Read the result heading and protective action before opening technical details. Confirm text remains legible without relying on red or gold.
- On an authorized device with the phone role enabled, use a synthetic/test call. Check the locked screen and notification shade show generic incoming/active messages without caller numbers or risk details; tapping the notification should open the right call screen and preserve the expected controls. Do not use real emergency services for testing.
- Record results in a local checklist without captured screens, caller identifiers, audio or message contents. Report any failures separately by OS, device and accessibility configuration.

## Backup and device-transfer privacy

On Android 12 or newer, use a dedicated source/target pair and a fresh test profile. Set a non-default speech preference and flag a fictional test number so there is harmless state to look for. Exercise the supported cloud restore and device-to-device migration paths separately, including a vendor transfer tool if that phone has one. Saath should open with no restored flagged number, private cache or imported language pack. Never use a real number, recording, account history or production phone for this check. Record the OS, vendor and transfer path; APK rule verification is not a substitute for testing actual migration behavior.

## Interrupted and incomplete checks

- In the speakerphone test, tap Cancel during model preparation. The badge and timer must not show active capture. Start again and compare the active badge to Android’s microphone indicator where available. Tap Stop immediately and again after several seconds in a separate run. Verify the mic indicator stops, any completed warning remains visible, and the app does not start another recording on return.
- Repeat by pressing Home, locking the phone, and switching apps mid-check. Saath must not resume capture automatically upon reopening. On a device that restricts microphone access, verify blocked or interrupted capture does not display an active badge or a safe verdict.
- Use invented local text, a supported consented/synthetic voice note, a silent clip, and a 30-second clip with speech after second 24, and a clip longer than the 120-second file limit. Check valid shares, cancel and failed file-picking flows, and plain text/audio from the device's built-in share sheet. The result should distinguish unrecognized speech from a meaningful check and explain that audio after the limit was not checked. Do not retain or share sensitive recordings in reports.

## Visual and insets check

On compact phones in portrait and landscape, start from the actual launcher icon. The standard launcher should offer the scam checker before optional dialer setup. Open each home-card action, cancel the speakerphone consent dialog, and test a few short message/audio results. At 200% font size and with TalkBack, check that buttons wrap, result section headings are navigable, and both platform navigation modes leave controls reachable. On Android 15 or later, open the keyboard and verify that the editor and dialer can scroll above it. Preserve normal ACTION_DIAL and in-call controls in an authorized test setup. Never disable capture protection merely to obtain screenshots.

## Live warning and transcript privacy

On a dedicated device, use only a fictional and consented speakerphone test. When a warning appears, check that the suggested action is visible above the timer, that repeating the same severity does not produce repeated TalkBack announcements, and that a stronger warning replaces a review without later downgrading it. Stop Saath and verify that only the checker stops, not the phone call. For a recorded clip, check the transcript starts hidden, appears only after Show transcript, clears from the visible page on Hide transcript or Home, and stays hidden on return until requested again. Keep screenshots and transcripts out of test evidence; record pass/fail and device details only.

## Repeated text checks

Use a generated or public test message, not a private message. On a cold run, open the standard app and check text. In the same foreground session, clear and repeat, then check another message. Confirm decisions remain stable for the same input. Background the app and return to repeat a check, then try an audio check followed by another text check. Record tap-to-result time and sampled memory separately for each phase on both old and current phones. The foreground reuse path should open one text runtime per active text-only stretch, release it on stop or before audio starts, and use the loaded audio detector's text runtime when available. Do not infer device latency or peak memory from the Linux host reuse benchmark.


## Launcher and checker UI smoke

On a dedicated, unlocked test phone with English system UI, install the standard debug APK and deny Saath microphone permission. Run `python3 tools/saath-ui-smoke.py --serial SERIAL`. If the phone's document picker does not say Recent, set `--audio-page` to its visible root label. The script opens the standard launcher (`MainActivity`) directly, force-stops only Saath between tests and submits fixed harmless text; it never opens a recording, places a call, or grants permission. It does not cover the actual live warning, layout, font scaling or accessibility announcements. Check manually at 200% font size, with TalkBack on, and on small-screen and gesture-navigation devices: open the checker, verify each action can be focused and tapped, review the result and safety guidance, then open and cancel (do not accept) the speakerphone consent dialog. Verify that the system shows no microphone in use and that long action labels wrap without clipping.

### Foreground speakerphone warning

On a dedicated test device, start with the app in the foreground and microphone permission denied. The launcher should show **Check while you talk** without opening the keyboard or phone setup. Verify that tapping the live check shows consent before requesting microphone access; cancel once and confirm the mic stays off. Then, with permission and a consented staged audio fixture, check that preparation and active capture are distinct, a strong warning is persistent and produces at most one haptic cue while capture is active (honouring Android haptic preferences), and stopping leaves the cellular/VoIP app's call untouched. Verify leaving Saath stops microphone capture. Record unavailable routes and avoid claiming direct SIM downlink coverage; compile checks do not test the microphone or haptics.
