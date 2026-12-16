#!/bin/bash
set -euo pipefail
source tools/test-env.sh
v=.local-build/ml/v21
mkdir -p "$v/assets" .local-build/test
for f in "$ASSETS"/* "$PWD"/research/assets/*;do
    if [ ! -f "$v/assets/$(basename "$f")" ];then ln -s "$f" "$v/assets/";fi
done
javac -cp "$CP" -d .local-build/test "$D"/*.java research/org/saath/detector/*.java tests/*.java
java -ea -cp "$CP" org.saath.detector.CharacterTest "$v/assets" "$v" |tee reports/v21/java-checks.txt
java -ea -cp "$CP" -Dsaath.trial=true -Djava.library.path="$PWD/.local-build/tools/lib" org.saath.detector.Benchmark "$v/assets" .local-build/ml hi-en .local-build/ml/{fresh,mixed}/*.pcm >"$v/lab-speech.tsv"
cut -f2,3,5,7 "$v/lab-speech.tsv" >reports/v21/speech.tsv
