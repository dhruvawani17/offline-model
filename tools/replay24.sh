#!/bin/bash
set -euo pipefail
source tools/test-env.sh
ml="$PWD/.local-build/ml"
work="$ml/v24"
mkdir -p "$work/java"
javac -cp "$CP" -d "$work/java" "$D"/*.java tests/Audit22.java
for variant in v21/assets v24/model; do
    java -ea -cp "$work/java:$CP" org.saath.detector.Audit22 "$ml/$variant" "$work/replay.tsv" > "$work/${variant%/*}.tsv"
done
