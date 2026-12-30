#!/usr/bin/env sh
set -eu
cd "$(dirname "$0")/.."
build="$(mktemp -d)"
trap 'rm -rf "$build"' EXIT HUP INT TERM
javac --release 17 -d "$build" app/src/main/java/org/saath/app/PcmResampler.java \
    app/src/main/java/org/saath/app/ClipCoverage.java tools/tests/PcmResamplerTest.java
java -cp "$build" org.saath.app.PcmResamplerTest
