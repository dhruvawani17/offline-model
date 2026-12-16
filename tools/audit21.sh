#!/bin/bash
set -eu
source tools/test-env.sh
mkdir -p .local-build/test
javac -cp "$CP" -d .local-build/test "$D"/*.java tests/Audit21.java
java -ea -cp "$CP" org.saath.detector.Audit21 "$ASSETS" .local-build/ml/v21/audit_input.tsv >.local-build/ml/v21/java.tsv
