#!/bin/bash
# Run with a single, authorized ARM64 test device in airplane mode.
set -euo pipefail
pack=${1:-auto}
loops=${2:-30}
case "$pack" in auto|hi|hi-en|mr|ta|te|kn|ml|bn|gu) ;; *) exit 2;; esac
case "$loops" in *[!0-9]*|'') exit 2;; esac
adb get-state
adb install -r out/v21/saath-lab-arm64.apk
adb install -r -t out/v21/saath-lab-benchmark.apk
adb shell am force-stop org.saath.app.lab
# Use generated test speech only. Pad to exactly eight seconds without looping.
ffmpeg -loglevel error -f f32le -ar 16000 -ac 1 -i .local-build/speech/en.pcm -af apad -t 8 -ar 16000 -f s16le - |
    adb shell -T run-as org.saath.app.lab sh -c "'mkdir -p files && cat > files/benchmark.pcm'"
adb shell am instrument -w -e pack "$pack" -e loops "$loops" org.saath.app.lab.test/org.saath.app.OfflineBenchmark
