#!/bin/bash
set -euo pipefail
source tools/test-env.sh
work="$PWD/.local-build/ml/v26"
mkdir -p "$work/java"
javac -cp "$CP" -d "$work/java" "$D"/*.java tests/Profile26.java
java -ea -cp "$work/java:$CP" -Djava.library.path="$PWD/.local-build/tools/lib" org.saath.detector.Profile26 > "$work/partial.tsv"
test "$(wc -l < "$work/partial.tsv")" -eq 60
mv "$work/partial.tsv" "$work/timings.tsv"
