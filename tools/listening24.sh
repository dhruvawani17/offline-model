#!/bin/bash
set -euo pipefail
source tools/test-env.sh
ml=.local-build/ml
mkdir -p "$ml/v24/java"
javac -cp "$CP" -d "$ml/v24/java" "$D"/*.java tests/{Benchmark,Baseline}.java
java -ea -cp "$ml/v24/java:$CP" -Dsaath.trial=true -Djava.library.path="$PWD/.local-build/tools/lib" org.saath.detector.Benchmark "$ml/v21/assets" "$ml" hi-en "$ml"/v24/unseen/*.pcm >"$ml/v24/unseen.tsv"
test "$(wc -l < "$ml/v24/unseen.tsv")" -eq 48
