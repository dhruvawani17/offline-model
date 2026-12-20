#!/usr/bin/env bash
set -eu
cd "$(dirname "$0")/.."
build="$(mktemp -d)"
trap 'rm -rf "$build"' EXIT HUP INT TERM
javac --release 17 -d "$build" tests/java8/org/saath/detector/IntentModel.java detector/src/main/java/org/saath/detector/{Pressure,Lexicon,Verdict,TranscriptDedup}.java tests/java8/org/saath/detector/Detector.java app/src/main/java/org/saath/app/CaptureMonitor.java app/src/main/java/org/saath/app/MicrophoneLoop.java tools/tests/MicrophoneLoopTest.java
java -cp "$build" org.saath.app.MicrophoneLoopTest
