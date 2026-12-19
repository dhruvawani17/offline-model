# Saath Talk · controlled local demo

Install the **talk** debug APK on two Android 8+ ARM phones connected to the same trusted private Wi-Fi network. Use a network without client isolation. No public IP, DNS, discovery service or port forwarding is needed. The separate Saath phone app is unchanged.

1. Open Talk on both phones and grant microphone access. Keep both screens open.
2. On one phone tap **Receive**. On the other, enter the receiver's displayed IPv4 address and tap **Call this address**.
3. Compare **all six groups** on both screens in person, or through an already trusted independent channel. End on mismatch. Only confirm when both participants consent to automatic local speech analysis. The code authenticates this pair of keys. It cannot establish who is speaking.
4. Tap **Codes match · Join and allow checks** on both phones. Use earphones or separate rooms to avoid echo. The first analysis needs eight seconds of remote audio plus inference time. Later windows advance by four seconds. Leave the screen or tap **End call** to disconnect.

The in-call screen separates the connection, microphone and speech-check states. A warning stays visible through later quiet or incomplete audio; no alert does not mean safe. Scam analysis runs on your own phone, while call audio is carried to the other participant over local Wi-Fi.

This is foreground-only, uses TCP port 45861 and sends uncompressed 16 kHz mono PCM over mutual TLS. It requires about 256 kb/s per direction before overhead. Network stalls may delay speech and warnings. Only the LAN call host needs socket access. There is no cellular interception, recording feature, voice clone verdict or cloud inference.

## Regression

Use the [two-device Talk QA checklist](QA.md) for behavior and accessibility. Compilation and host checks are not a substitute for physical calls.

Build with JDK 17 and Android SDK 35. The instrumentation fixture is the workspace's generated English float PCM at `.local-build/speech/en.pcm`. It is included only in the test APK. Run on an isolated test emulator.

```sh
./gradlew --offline :talk:assembleDebug :talk:assembleDebugAndroidTest :talk:lintDebug
adb install -r talk/build/outputs/apk/debug/talk-debug.apk
adb install -r -t talk/build/outputs/apk/androidTest/debug/talk-debug-androidTest.apk
adb shell am instrument -w org.saath.talk.test/org.saath.talk.LinkTest
```

Check for instrumentation code -1 and speech=true. The test transfers generated samples over loopback without microphone or speaker hardware. It exercises the remote stream and real detector but does not measure field accuracy, end-to-end latency or two-device reliability.
