#!/usr/bin/env sh
set -eu
cd "$(dirname "$0")/.."
build="$(mktemp -d)"
trap 'rm -rf "$build"' EXIT HUP INT TERM
javac --release 17 -d "$build" app/src/main/java/org/saath/app/MicrophoneLoop.java tools/tests/MicrophoneLoopTest.java
java -cp "$build" org.saath.app.MicrophoneLoopTest
