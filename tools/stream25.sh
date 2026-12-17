#!/bin/bash
set -euo pipefail
source tools/test-env.sh
work="$PWD/.local-build/ml/v25"
mkdir -p "$work/java"
javac -cp "$CP" -d "$work/java" "$D"/*.java tests/Stream25.java
java -ea -cp "$work/java:$CP" -Djava.library.path="$PWD/.local-build/tools/lib" org.saath.detector.Stream25 > "$work/windows.tsv"
test "$(wc -l < "$work/windows.tsv")" -eq 160
