# Saath · offline caller warnings

This Android partner demo shows a warning before a caller can ask for money. It uses a personal warning list and carrier verification failures where supplied. A number can be spoofed or reassigned. No match leaves identity unknown.

## Two-minute emulator demo

1. Use an isolated Android Studio ARM emulator. Install the debug APK and open Saath. Allow alerts, select Saath as Phone, then select Caller ID & screening where offered. The test emulator already has both roles.
2. Enter the fictional number `5550101`, select **Manage number warning** and flag it once. Leave silencing off. This fixture is already flagged on the test emulator.
3. Return home. In emulator Extended Controls, place a simulated incoming call from that number. Open the call notification while unlocked or start with the screen asleep. Show the warning, answer and end the call.
4. Repeat with `5550102`. Explain why an unmatched caller remains unverified. Use **Messages, links & audio** for separate checks.
5. To reset, remove the number warning and restore the previous Phone and caller ID defaults in Android settings.

## Partner request

Ask a phone manufacturer or VoIP provider for an authorized remote audio stream on test hardware. Compare warning timing, missed speech, false alarms and power use on consented calls. Cellular voice, cloned speech and video detection remain outside this demo. See [test evidence](results.md#default-phone-prototype--17-december-2026).
