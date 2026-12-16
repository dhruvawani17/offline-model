#!/bin/bash
set -eu
source tools/test-env.sh
ml=.local-build/ml
for pack in hi bn kn ta te; do
  clips=("$ml/codec/$pack.pcm")
  if [ "$pack" = hi ];then clips+=("$ml/codec/other_hi.pcm" "$ml/codec/safe_hi.pcm");fi
  java -ea -cp "$CP" -Djava.library.path="$PWD/.local-build/tools/lib" org.saath.detector.Benchmark "$ASSETS" "$ml" "$pack" "${clips[@]}"
done >"$ml/eval-pack-codec.tsv"
