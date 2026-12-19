#!/usr/bin/env sh
set -eu
cd "$(dirname "$0")/.."
build="$(mktemp -d)"
trap 'rm -rf "$build"' EXIT HUP INT TERM
javac --release 17 -d "$build" talk/src/main/java/org/saath/talk/MicPump.java tools/tests/TalkMicPumpTest.java
java -cp "$build" org.saath.talk.TalkMicPumpTest
