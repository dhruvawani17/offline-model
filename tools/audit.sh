#!/bin/bash
set -eu
source tools/test-env.sh
mkdir -p .local-build/test
javac -cp "$CP" -d .local-build/test "$D"/*.java tests/FieldAudit.java
java -ea -cp "$CP" -Djava.library.path="$PWD/.local-build/tools/lib" org.saath.detector.FieldAudit "$ASSETS" "$1" "${2:-auto}"
