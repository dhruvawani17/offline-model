#!/usr/bin/env bash
# Compare one IntentModel change against a baseline on the SAME checked-out assets,
# fixtures, and dependent source. Host timing != Android or whole-call latency.
set -euo pipefail
if [[ $# -lt 1 || $# -gt 2 || ! -r "$1" || ( $# -eq 2 && ! -r "$2" ) ]]; then
    echo "Usage: $0 /path/to/baseline/IntentModel.java [/path/to/candidate/IntentModel.java]" >&2
    exit 2
fi
baseline=$(realpath "$1")
if [[ $# -eq 2 ]]; then candidate=$(realpath "$2"); fi
cd "$(dirname "${BASH_SOURCE[0]}")/.."
sdk=${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}
android_jar="${sdk%/}/platforms/android-35/android.jar"
if [[ -z "$sdk" || ! -r "$android_jar" ]]; then
    echo 'Set ANDROID_HOME to an SDK with platform android-35 installed.' >&2
    exit 1
fi
java=${JAVA_HOME:+$JAVA_HOME/bin/}java
javac=${JAVA_HOME:+$JAVA_HOME/bin/}javac
assets="$PWD/detector/src/main/assets"
if [[ ! -s "$assets/intent.onnx" || ! -s "$assets/intent.tsv" ]]; then
    echo 'The shipped detector model and vocabulary must be checked out.' >&2
    exit 1
fi
python3 tools/fetch.py --host-text-tests
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
cp="$PWD/.local-build/ort.jar:$android_jar"
sources=()
for name in Lexicon Pressure LocalSignals HostChecks CharacterModel; do
    sources+=("detector/src/main/java/org/saath/detector/$name.java")
done
candidate=${candidate:-detector/src/main/java/org/saath/detector/IntentModel.java}
mkdir -p "$work/baseline" "$work/candidate"
for variant in baseline candidate; do
    "$javac" --release 17 -encoding UTF-8 -cp "$cp" -d "$work/$variant" \
        "${sources[@]}" "${!variant}" tests/IntentHostBenchmark.java
done
"$java" -version
# Separate JVM launches in ABBA order reduce order bias. Use an idle, fixed host.
reference=
for variant in baseline candidate candidate baseline; do
    echo "$variant"
    "$java" -Xms256m -Xmx256m -cp "$work/$variant:$cp" org.saath.detector.IntentHostBenchmark \
        "$assets" ml/host-tests.tsv "${SAATH_BENCH_WARM_ROUNDS:-48}" "${SAATH_BENCH_ROUNDS:-64}" \
        | tee "$work/output"
    parity=$(head -n 1 "$work/output")
    if [[ -z "$reference" ]]; then
        reference=$parity
    elif [[ "$reference" != "$parity" ]]; then
        echo 'Exact output parity failed; do not compare the timings.' >&2
        exit 1
    fi
done
echo 'Exact output parity passed across all runs. Java allocation covers only the calling thread; process CPU includes native workers and JVM overhead.'
