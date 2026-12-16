#!/bin/bash
set -eu
source tools/test-env.sh
mkdir -p .local-build/v1
javac -cp "$CP" -d .local-build/v1 "$D/Pressure.java" tests/v1/Detector.java tests/Baseline.java
ml=.local-build/ml
java -ea -cp ".local-build/v1:$CP" -Djava.library.path="$PWD/.local-build/tools/lib" org.saath.detector.Baseline "$ASSETS" "$ml"/bench/*/*.pcm .local-build/speech/*.pcm "$ml"/{mixed,codec,fresh}/*.pcm >"$ml/baseline.tsv"
