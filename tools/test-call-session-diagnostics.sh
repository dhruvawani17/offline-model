#!/usr/bin/env sh
set -eu
cd "$(dirname "$0")/.."
build="$(mktemp -d)"
trap 'rm -rf "$build"' EXIT HUP INT TERM
javac --release 17 -d "$build" detector/src/main/java/org/saath/detector/CallSession.java \
    tools/tests/CallSessionReuseTest.java tools/tests/CallSessionDiagnosticsTest.java
java -cp "$build" org.saath.detector.CallSessionDiagnosticsTest
