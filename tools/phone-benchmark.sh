#!/bin/bash
# Run from the project root with one authorized Android test device over USB.
set -euo pipefail

usage() {
    echo "Usage: bash tools/phone-benchmark.sh [auto|hi|hi-en|mr|ta|te|kn|ml|bn|gu] [20-1000] [local 16 kHz mono f32le PCM fixture] [paced seconds: 8-1800]" >&2
    exit 2
}

(( $# <= 4 )) || usage
pack=${1:-auto}
loops=${2:-30}
case "$pack" in auto|hi|hi-en|mr|ta|te|kn|ml|bn|gu) ;; *) usage;; esac
[[ $loops =~ ^[1-9][0-9]{0,3}$ ]] && (( loops >= 20 && loops <= 1000 )) || usage

stream=${4:-}
if (( $# == 4 )); then
    [[ $stream =~ ^[1-9][0-9]{0,3}$ ]] && (( stream >= 8 && stream <= 1800 )) || usage
fi

sample=$pack
if [[ $pack == auto ]]; then sample=en; fi
fixture=${3:-.local-build/speech/$sample.pcm}
if [[ ! -f $fixture || ! -s $fixture ]]; then
    printf 'No %s benchmark fixture at %s. Supply a generated or consented local PCM file.\n' "$pack" "$fixture" >&2
    exit 2
fi
adb get-state
airplane=$(adb shell settings get global airplane_mode_on)
wifi=$(adb shell settings get global wifi_on)
if [[ ${airplane//$'\r'/} != 1 || ${wifi//$'\r'/} != 0 ]]; then
    echo "Enable airplane mode and turn Wi-Fi off on the test phone, then retry over USB." >&2
    exit 2
fi
adb install -r out/saath-test-arm64.apk
adb install -r -t out/saath-benchmark.apk
adb shell am force-stop org.saath.app

# Resource scoped to the instrumentation runner, not language packs or app settings.
cleanup() {
    local status=$?
    if ! adb shell -T run-as org.saath.app rm -f files/benchmark.pcm; then
        echo "Could not remove the benchmark PCM from the test phone." >&2
        if (( status == 0 )); then status=1; fi
    fi
    exit "$status"
}
trap cleanup EXIT

# Pad the first eight seconds to exactly eight seconds without looping.
ffmpeg -loglevel error -f f32le -ar 16000 -ac 1 -i "$fixture" -af apad -t 8 -ar 16000 -f s16le - |
    adb shell -T run-as org.saath.app sh -c "'mkdir -p files && cat > files/benchmark.pcm'"

args=(-e pack "$pack" -e loops "$loops")
required="INSTRUMENTATION_RESULT: windows=$loops"
if [[ -n $stream ]]; then
    args+=(-e stream_seconds "$stream")
    required="INSTRUMENTATION_RESULT: stream_frames=$((stream*50))"
fi
result=$(adb shell am instrument -w "${args[@]}" org.saath.app.test/org.saath.app.OfflineBenchmark)
result=${result//$'\r'/}
printf '%s\n' "$result"
# Instrumentation failure can leave adb's process exit status at zero.
if ! grep -qxF 'INSTRUMENTATION_CODE: -1' <<<"$result" ||
   ! grep -qxF "$required" <<<"$result" ||
   { [[ -n $stream ]] && ! grep -qxF "INSTRUMENTATION_RESULT: stream_seconds=$stream" <<<"$result"; } ||
   grep -Eq '^INSTRUMENTATION_(FAILED|ABORTED):|^INSTRUMENTATION_RESULT: error_type=' <<<"$result"; then
    echo "Offline benchmark returned a failure or incomplete metrics." >&2
    exit 1
fi
