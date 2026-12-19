# Saath Talk test checklist

Saath Talk is a separate foreground LAN calling app. Its socket permission is for calls between participating Talk phones; the separate standard Saath APK must still pass its no-Internet permission check. These checks do not establish cellular call access, real-scam accuracy, voice authenticity, or a production privacy guarantee.

## Build and automated evidence

With the normal Android build dependencies cached, run `./gradlew --offline :talk:assembleDebug :talk:assembleDebugAndroidTest :talk:lintDebug`. The APK is `talk/build/outputs/apk/debug/talk-debug.apk`. Inspect what is actually installed:

```sh
"$ANDROID_HOME/cmdline-tools/latest/bin/apkanalyzer" manifest print \
  talk/build/outputs/apk/debug/talk-debug.apk | python3 tools/check_talk_manifest.py
```

This checks the requested permissions, one external launcher and the declared backup and cleartext flags. It does not observe any runtime network traffic or prove audio was erased. The existing [LinkTest instructions](README.md#regression) require the generated English PCM fixture. A successful instrumentation APK build alone does not imply its fixture was present or the test ran. The loopback result covers generated input and local detector plumbing, not actual microphone, speaker, UI on two phones, or call accuracy.

## Physical two-phone checks

Use dedicated, consented phones on isolated private Wi-Fi, with no Internet uplink for one run. Test two current ARM64 phones first. Repeat with a low-memory Android 8/9 phone, including one genuinely 32-bit ARM device. Test both caller and receiver roles on each older phone. Log only model, Android API, app build, role, expected/observed behavior and metrics. Do not log local addresses, confirmation codes, audio, or transcripts.

| Check | Expected result |
|---|---|
| Large font, narrow screen and TalkBack | Setup instructions, connection status, warning text and End call are reachable by scrolling and focus. State is understandable without color. |
| Microphone denied, then granted on test phone | Denial does not start a call or mark the mic active. The app offers a clear recovery path when permission is available. |
| Connect while one person delays consent, then cancel | Each person can cancel. The UI does not claim media or analysis is active before both agree. No test simulates unauthorized access. |
| Connected call with synthetic or consented test speech, both directions | Both parties hear expected speech; local scan status appears on the receiving phone. Record no-speech and unavailable states separately from a non-warning decision. |
| End from either phone, switch apps, screen lock or Wi-Fi interruption | The call closes or reports the interruption and does not silently keep the mic active. A new session starts cleanly. |
| Reconnect several times, test earpiece/speaker/approved headset | No stale warnings or stuck controls. Mark a routing option unsupported if it is not implemented. Do not infer physical route from a UI selection alone. |

Never use a real payment, private callback, live scam call, emergency call, or unconsented conversation for this checklist.

## What to measure

- Log call setup and first-check times separately. Timestamp warning latency from the first independently marked cue to the visible warning; include late and missing warnings in timed recall. Repeat with reversed device roles and record all no-warning outcomes.
- Measure cold and warm starts, sampled process PSS, thermal status, dropped/unchecked audio and p50/p95 across a 30-minute scripted foreground run. Use a matched baseline and validated power setup before claiming a battery advantage; avoid treating USB-charging battery readings as energy.
- Keep private LAN calls, replay, generated loopback and OEM-authorized cellular trials in separate reports. Mark each row **pass**, **fail** or **not run**; don't count on-disk APK checks as a physical result.
