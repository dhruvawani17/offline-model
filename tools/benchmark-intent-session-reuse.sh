#!/usr/bin/env bash
# Host-only check of repeated model init, not an Android device timing or lifecycle test.
set -euo pipefail
cd "$(dirname "${BASH_SOURCE[0]}")/.."
sdk=${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}
android_jar="${sdk%/}/platforms/android-35/android.jar"
if [[ -z "$sdk" || ! -r "$android_jar" ]]; then
    printf '%s\n' 'Set ANDROID_HOME to an SDK with platform android-35 installed.' >&2
    exit 1
fi
java=${JAVA_HOME:+$JAVA_HOME/bin/}java
javac=${JAVA_HOME:+$JAVA_HOME/bin/}javac
python3 tools/fetch.py --host-text-tests
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
cp="$PWD/.local-build/ort.jar:$android_jar"
sources=()
for name in Lexicon Pressure LocalSignals HostChecks CharacterModel IntentModel; do
    sources+=("detector/src/main/java/org/saath/detector/$name.java")
done
"$javac" --release 17 -encoding UTF-8 -cp "$cp" -d "$work" \
    "${sources[@]}" tests/IntentSessionReuseBenchmark.java
"$java" -Xms256m -Xmx256m -cp "$work:$cp" org.saath.detector.IntentSessionReuseBenchmark \
    "$PWD/detector/src/main/assets" ml/host-tests.tsv
