#!/bin/bash
set -euo pipefail
source tools/test-env.sh
v=.local-build/ml/v21
javac -cp "$CP" -d .local-build/test "$D"/*.java research/org/saath/detector/*.java tests/*.java
for l in hi hi-en mr bn ta te gu kn ml; do
 java -ea -cp "$CP" -Djava.library.path="$PWD/.local-build/tools/lib" org.saath.detector.Benchmark "$ASSETS" .local-build/ml "$l" "$v"/control/"$l"/*.pcm
done >"$v/control.tsv"
java -ea -cp "$CP" org.saath.detector.Controls21 > reports/v21/controls.csv
