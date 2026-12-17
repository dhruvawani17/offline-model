#!/bin/bash
set -euo pipefail
source tools/test-env.sh
ml="$PWD/.local-build/ml"
work="$ml/v25"
mkdir -p "$work/java"
javac -cp "$CP" -d "$work/java" "$D"/*.java tests/Audit22.java
java -ea -cp "$work/java:$CP" org.saath.detector.Audit22 "$work/model" "$ml/v24/replay.tsv" > "$work/regression.tsv"
