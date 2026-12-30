# Saath Android product specification

19 December 2026 · Proposed scope and acceptance criteria. See [audit](REPO-AUDIT.md) for current defects and [benchmark](BENCHMARK.md) for the study design.

## Product promise

Help someone under pressure pause before sending money, sharing credentials or granting remote access. Each warning should answer three questions within a glance. What happened? What should I do? What did Saath actually check?

Ship the offline checker independently. Offer caller ID as an optional role. Keep the full phone replacement in a separate pilot until it passes telephony QA. Make automatic conversation checking the partner product. Offer the same detector SDK for a consenting VoIP host's decoded remote audio. Never use one product's demo to advertise another product's coverage.

## P0 · Design the first minute

1. Let people choose English or Hindi, try a fictional example and skip setup. Support mixed Hindi-English input independently of UI language. No account, OTP, forced phone role, contact upload or microphone prompt on launch.
2. Explain local analysis and possible misses in two sentences. Show the capabilities actually available on this phone. Ask for each role or permission from its feature, with a clear refusal path and a direct repair link after permanent denial.
3. Present a guided practice warning with no live call or real payment involved. Let the user find the correct next action without coaching. Provide a repeatable demo in Help.
4. Keep three destinations in the consumer app. Home shows status and fast actions, Check handles input and results, and Settings controls privacy and access. A phone-role build adds Recents, Contacts and Keypad where supported. Never bury outgoing calls under protection setup.

### Screen contracts

| Surface | Required behavior and copy |
|---|---|
| Home | Show individual rows for Caller ID, Call speech, Messages and Audio files. Example values include “On for eligible calls”, “Unavailable on this phone” and “Check when shared”. Primary button “Check a message or link”. Secondary “Check a voice note”. Offer setup only when it changes coverage. No universal green shield or fabricated threats counter. |
| Readiness | Show active role, available models, last local self-test, supported languages, restrictions and a single relevant fix. Recheck on return from settings. Distinguish unsupported hardware from missing permission. |
| Incoming | Caller, number, SIM and one reason such as “You flagged this number”. Unknown by default. Keep answer and decline in stable positions. Never delay ringing for a model. Silence previously flagged numbers only by opt-in, with undo. |
| Active call | Keep name, timer, audio route, mic mute, keypad, hold, swap and End call in stable positions. Separate mic mute from analysis pause. Show “Checking speech”, “Number only”, “Speech unclear”, “Paused” or “Check interrupted”. Change status when the actual audio path changes. |
| Warning | One in-place card above controls, one short haptic and one accessible announcement. Example “Someone asked for your bank OTP. Don’t share it. Hang up and call the bank yourself.” Main action “End call” only when Saath can control that call. Secondary “Dismiss”. Allow a new alert if risk materially escalates. No auto hang-up, overlays or simulated banking controls. |
| Lock screen | Generic private text such as “Saath detected a risky request”. Hide names, transcripts, bank details and phone numbers by default. Keep normal call controls reachable. Test DND, notification denial and unlocked transitions. |
| After call | Show the highest concern and one next step. If analysis stopped, say how much was missed when measurable. Never mark a caller safe. Provide “I shared details or paid”, “False alarm” and “Flag number” separately. Do not store a transcript. |
| Message/link | Accept Android Share and explicit Paste. Keep one editable field and a clear button. Explain shortened links, deceptive domains, QR payment demands and requests for remote access. Do not visit links, fetch previews, monitor the clipboard or treat a sender name as authentication. Warn about truncated input. |
| Audio | Use the system picker or Share. Show local progress, Cancel, duration checked, noisy/unsupported audio and retry. Hide transcripts by default and conceal on backgrounding. Keep voice origin separate from scam intent. |
| Help after harm | Provide locally stored, reviewed guidance for money sent, credentials disclosed or remote access granted. Offer independently verified reporting and bank contact routes, with review date and region. Never call back a suspicious number automatically. Require confirmation before leaving the app. |
| Settings | Language, text size, simple mode, haptics, notification privacy, supported features, pause/resume, flagged-number list with removal, clear local data, model version, licenses, offline help and a plain-language data inventory. No sensitive history by default. |

### Visual system and accessibility

- Reuse one status component across Home, call UI, notification and result views. Neutral slate for unknown, teal for active checks, amber for caution, red for urgent action. Pair every color with words and a distinct icon. Reserve filled red buttons for ending calls. Never shift a button as a warning arrives.
- Use system light/dark themes, 16 sp body or larger, 20–24 sp warning headings, 48 dp minimum touch targets and generous spacing around destructive actions. Target 4.5:1 text contrast. Test narrow screens, landscape, 200% font scale, high contrast and Devanagari line wrapping.
- Use short localized sentences with human review. Example “बैंक का OTP किसी को न बताएं। कॉल काटें और बैंक से खुद संपर्क करें।” Provide TalkBack reading order, meaningful button names, quiet mode, optional haptics and reduced motion. Avoid automatic spoken warnings that nearby people can hear.
- Before pilot expansion test with older users and mixed-literacy groups in each language. Proposed gate ≥90% can identify the risk and correct next action within five seconds, and ≥90% can tell whether call speech is being checked. Record confusion and accidental taps separately.

## P0 · Background operation and battery

| Mode | Wake trigger | Processing and shutdown |
|---|---|---|
| Idle, reboot or app removed from recents | No periodic wakeup | No listener loop, model inference, heartbeat, boot microphone, permanent service or battery exemption. Re-evaluate capability on the next legitimate event. Never resurrect a stopped session. |
| Caller ID | Android binds the eligible screening service | Local number and carrier checks only. Proposed p95 under 250 ms. Always respond within Android’s five-second limit, allow on failure and leave the critical path immediately. Test cold process, restricted battery and role removal. |
| Standard text or file | User shares, pastes or selects | Check on demand. Cancel or suspend explicitly on interruption. Release model memory when finished or under pressure. No directory watcher or inbox sweep. |
| Optional continued mic session | User starts from visible UI after consent | Only on a supported route. Use a microphone foreground service with correct declarations, runtime permission, ongoing status and Stop. Provide Pause and a bounded session timeout. Stop on revoked access, user stop, route loss or session end. Never silently restart. A foreground service cannot grant cellular downlink access. Keep experimental until proven useful. |
| Partner SIM or VoIP | Authorized host supplies an active, consented remote stream | Start on active media, suspend on hold, reset on call change, handle screen-off and route changes, discard buffers on termination. Keep teardown independent of the Activity. Resume only after valid media returns. No incoming audio means no speech coverage. |

Current manual recording ends in [MainActivity.onPause](app/src/main/java/org/saath/app/MainActivity.java#L589). A supported continued session would need a single service owner for capture, buffer and detector, with the UI observing session state by ID. Prevent double starts on rotation, reject stale callbacks, and test process death. If notifications or persistent Stop controls cannot be presented, keep the session foreground-only as a product safety choice.

### Low-power pipeline

1. Keep number screening independent of neural models. Load only the required language/model on a real trigger. Separate cold-start time from repeat inference.
2. Profile a cheap speech gate against Silero. Preserve short speech, quiet callers and leading syllables with a bounded in-memory pre-roll. Keep the model off during sustained silence where safe. Measure gate misses and energy cost.
3. Use rolling ASR state and partials every 250–500 ms while speaking. Rescore changes rather than the entire conversation. Preserve negation, context and a short evidence history. Verify that partial corrections do not create repeated warnings.
4. Reuse buffers and model sessions within a call, cap workers and avoid per-frame allocations. Benchmark CPU and available accelerators per device. Prefer the lowest measured energy at equal coverage. Release native sessions promptly after use.
5. Under thermal or memory pressure drop optional diagnostics and animations first. Report degraded coverage if the core worker falls behind. Never silently lower safety thresholds. Do not run an unvalidated clone classifier continuously.

### Proposed power acceptance tests

| Scenario | Initial engineering target |
|---|---|
| Eight hours locked and idle | Zero Saath periodic wakeups and zero mic/inference time. Incremental drain ≤0.5 percentage points over matched baseline. |
| Thirty minutes of supported call analysis | Incremental drain ≤1 percentage point over the same call without analysis. No sustained thermal throttling, dropped windows or missed shutdown. |
| Call ends or user taps Stop | Stop reading and release the source within 1 second. No further inference or app-held wake lock after drain. Check again after 60 seconds. |
| Older phone under load | Peak total app PSS <300 MB. Visible warning p95 ≤5 seconds from actionable evidence on timely hits. Report every miss and late result. |

These budgets are provisional. Measure paired randomized runs, at least five pairs per device and condition, with matched signal, temperature, screen state, battery health, audio route and replay. Compare the same app with analysis off and on. Include silence, constant speech, switching apps, Bluetooth, power saver, Doze and screen-off. Use charge counters or a power monitor where possible, plus Perfetto, batterystats, PSS and thermal logs. Report incremental mWh/min, capacity-normalized drain, variability and coverage together. If measurement uncertainty exceeds the budget, report inconclusive. A rounded battery percentage or emulator run cannot prove a pass.

## P0 · Distribution, quality and privacy

- Upgrade compile and target SDK from 35 to at least 36 for the phone app. Recheck Play rules at submission. Retain API 26 only after testing. Resolve the five app lint errors, add all modules to CI and run signed release builds, native 16 KB load checks, upgrades, rollback, offline first launch, low storage and model integrity tests.
- Separate checker permissions from phone-role permissions. Strip unavailable components and unused models from consumer artifacts. Verify merged manifests, no network inference and no network permission in the standard checker. Keep LAN Talk separate. Audit dependencies, SDK data handling and model licenses.
- Require a privacy notice, Play Data safety review, permission justification, deletion controls, content rating, accessible screenshots, support route and reviewed store copy matching each build. No ad trackers. Keep flagged numbers app-private and removable. Diagnostics should be manually previewed and exported with no personal content.
- Test API 26, 27, 29, 30, 33, 34, 35, 36 and current devices. Include physical 2–4 GB phones across vendors. Exercise permission denial, force-stop, restart, dual SIM, noisy calls, incoming second call, hold, conference, wired and Bluetooth routes, missed calls and emergency-dialer handoff in a controlled lab. Never test against live emergency services.
- Run the [field protocol](BENCHMARK.md) before accuracy claims. Keep authentic calls separate from synthetic fixtures. Freeze thresholds before independent testing. Track timely scam recall ≥95% overall and ≥90% per language, legitimate interruptions ≤1% and high false warnings ≤0.1%. Measure by language, device and route. Keep voice verdicts disabled until the [voice gate](benchmark/voice_origin_gate.py) passes on appropriate data.
- Stage internal, closed and limited public releases separately. Predefine rollback for calling failures, privacy exposure, battery regressions, inaccessible warnings or rising false alarms. Keep an offline recovery build. Require reproducible model and app versions and a named support owner. Collect pilot metrics only with opt-in and aggregate locally.

## P1 and later

| Priority | Feature | Entry condition |
|---|---|---|
| P1 | Share-sheet shortcuts, optional Quick Settings tile, local screenshot OCR and QR decoding | Explicit user action, on-device parsing, no auto-opening destinations. |
| P1 | Marathi and additional Indian language packs | Native-speaker review and independent per-language benchmarks. Distinguish UI translation from detection support. |
| P1 | Trusted callback shortcut and optional minimal history | User-selected contacts, explicit retention, independent known number and deletion controls. A callback alone cannot certify identity. |
| Partner | Default phone replacement and automatic live speech | Full dialer QA and a separately proven authorized stream. Supply SDK sample, performance scorecard and integration contract. |
| Research | Targeted clone detection, family confirmations, video analysis and payment pauses | Separate evidence, consent, access, energy and privacy reviews. Family messages require a transport. Keep location off by default. Payment controls require a cooperating payment app. |

## Official implementation references

[Android screening deadline](https://developer.android.com/reference/android/telecom/CallScreeningService) · [Audio sharing](https://developer.android.com/media/platform/sharing-audio-input) · [Foreground service types](https://developer.android.com/develop/background-work/services/fgs/service-types) · [Google Play target API requirements](https://support.google.com/googleplay/android-developer/answer/11926878?hl=en)
