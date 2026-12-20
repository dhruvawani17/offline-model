#!/usr/bin/env bash
set -eu
cd "$(dirname "$0")/.."
build="$(mktemp -d)"
trap 'rm -rf "$build"' EXIT HUP INT TERM
source="${1:-detector/src/main/java/org/saath/detector/CallSession.java}"
javac --release 17 -d "$build" tests/java8/org/saath/detector/IntentModel.java detector/src/main/java/org/saath/detector/{Pressure,Lexicon,Verdict,TranscriptDedup}.java "$source" tools/tests/CallSessionReuseTest.java
if [ "$#" -gt 1 ]; then shift; else set --; fi
java -cp "$build" org.saath.detector.CallSessionReuseTest "$@"
