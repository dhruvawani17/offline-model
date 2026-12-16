#!/bin/bash
set -eu
source tools/test-env.sh
javac -cp "$CP" -d .local-build/test "$D"/*.java research/org/saath/detector/*.java tests/*.java
java -ea -cp "$CP" org.saath.detector.SignalsTest "$ASSETS" .local-build/ml/eval-{hi,hi-en,mr,gu,bn,ta,te,kn,ml,auto,all-auto,mixed,mixed-auto,fresh,fresh-auto,codec,pack-codec}.tsv
