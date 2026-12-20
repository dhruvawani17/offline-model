#!/usr/bin/env bash
set -eu
cd "$(dirname "$0")/.."
build="$(mktemp -d)"
trap 'rm -rf "$build"' EXIT HUP INT TERM
javac --release 17 -encoding UTF-8 -d "$build" \
    tests/java8/org/saath/detector/Detector.java tests/java8/org/saath/detector/IntentModel.java \
    detector/src/main/java/org/saath/detector/{Pressure,Lexicon,Verdict,CallVerdictLog}.java \
    tools/tests/VerdictContractTest.java
java -ea -cp "$build" org.saath.detector.VerdictContractTest
