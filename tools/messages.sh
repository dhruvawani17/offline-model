#!/bin/bash
set -eu
source tools/test-env.sh
javac -cp "$CP" -d .local-build/test "$D"/*.java tests/MessageTest.java
java -ea -cp "$CP" org.saath.detector.MessageTest "$ASSETS" ml/host-tests.tsv >.local-build/ml/host.tsv
