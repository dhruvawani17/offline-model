#!/bin/bash
set -eu
source tools/test-env.sh
mkdir -p .local-build/test .local-build/ml/v22
INPUT="${1:-$PWD/.local-build/ml/v21/audit_input.tsv}"
javac -cp "$CP" -d .local-build/test "$D"/*.java tests/Audit22.java
java -ea -cp "$CP" org.saath.detector.Audit22 "$PWD/.local-build/ml/v21/assets" "$INPUT" > .local-build/ml/v22/java22.tsv
