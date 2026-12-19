#!/usr/bin/env bash
# Compile and exercise the shipped text detector independently of the speech runtime.
set -euo pipefail
cd "$(dirname "${BASH_SOURCE[0]}")/.."

sdk=${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}
android_jar="${sdk%/}/platforms/android-35/android.jar"
if [[ -z "$sdk" || ! -r "$android_jar" ]]; then
    printf '%s\n' 'Set ANDROID_HOME to an SDK with platform android-35 installed.' >&2
    exit 1
fi
if [[ -n "${JAVA_HOME:-}" ]]; then
    java="$JAVA_HOME/bin/java"
    javac="$JAVA_HOME/bin/javac"
else
    java=java
    javac=javac
fi
if ! command -v "$javac" >/dev/null || ! command -v "$java" >/dev/null; then
    printf '%s\n' 'JDK 17 or newer is required (java and javac).' >&2
    exit 1
fi
assets="$PWD/detector/src/main/assets"
if [[ ! -s "$assets/intent.onnx" || ! -s "$assets/intent.tsv" ]]; then
    printf '%s\n' 'The shipped detector model and vocabulary must be checked out.' >&2
    exit 1
fi

python3 tools/fetch.py --host-text-tests
classes=$(mktemp -d)
trap 'rm -rf "$classes"' EXIT
cp="$PWD/.local-build/ort.jar:$android_jar"
sources=()
for name in Lexicon Pressure LocalSignals HostChecks CharacterModel IntentModel ConversationState; do
    sources+=("detector/src/main/java/org/saath/detector/$name.java")
done
"$javac" --release 17 -encoding UTF-8 -cp "$cp" -d "$classes" "${sources[@]}" \
    tests/TextEngineTest.java tests/SignalsTest.java tests/TrigramParity.java
"$java" -ea -cp "$classes:$cp" org.saath.detector.TextEngineTest "$assets"
"$java" -ea -cp "$classes:$cp" org.saath.detector.SignalsTest "$assets"

"$java" -ea -cp "$classes:$cp" org.saath.detector.TrigramParity "$assets"
