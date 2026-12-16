#!/bin/bash
set -euo pipefail
source tools/test-env.sh
mkdir -p .local-build/test
javac -cp "$CP" -d .local-build/test "$D"/*.java research/org/saath/detector/*.java tests/CapacityTest.java
echo 'model,examples,maximum_score_delta,p95_ms,secondary_runs,extra_reviews' > reports/v21/host.csv
for name in lite core pro;do
   path=.local-build/ml/v21/$name
   temp=$(python3 -c 'import sys,json; print(json.load(open(sys.argv[1]))["temperature"])' "$path/model.json")
   java -ea -cp "$CP" org.saath.detector.CapacityTest "$ASSETS" "$path" "$temp" |tee -a reports/v21/host.csv
done
