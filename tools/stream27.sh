#!/bin/bash
set -euo pipefail
source tools/test-env.sh
work="$PWD/.local-build/ml/v27"
mkdir -p "$work/java" "$work/runs"
javac -cp "$CP" -d "$work/java" "$D"/*.java tests/Stream27.java

model="$PWD/.local-build/ml/streaming/hi-hinglish"
pack="$PWD/out/packs/hi-en.saath"
v25="$PWD/.local-build/ml/v25"
for file in "$model/encoder.arm.onnx" "$model/tokens.txt" "$pack" \
            "$work/suites/offsets/manifest.tsv" "$work/suites/voices/manifest.tsv"; do
  test -f "$file" || { echo "Missing $file; run setup steps first" >&2; exit 1; }
done

run() {
  local suite="$1"
  shift
  local out="$work/runs/$suite"
  rm -rf "$out"
  mkdir -p "$out"
  java -ea -cp "$work/java:$CP" -Djava.library.path="$PWD/.local-build/tools/lib" \
    org.saath.detector.Stream27 "$v25" "$model" "$pack" "$out" 100 "$@" \
    > "$out/stdout.log" 2> "$out/stderr.log"
  local chunks offline
  chunks=$(wc -l < "$out/chunks.tsv" | tr -d ' ')
  offline=$(wc -l < "$out/offline.tsv" | tr -d ' ')
  case "$suite" in
    main) test "$chunks" -eq 4000 && test "$offline" -eq 20 ;;
    offsets|voices) test "$chunks" -eq 16000 && test "$offline" -eq 80 ;;
    *) echo "Unknown suite $suite" >&2; exit 1 ;;
  esac
  echo "$suite: $chunks chunk rows, $offline offline rows"
}

run main
run offsets "$work/suites/offsets/pcm" "$work/suites/offsets/manifest.tsv"
run voices "$work/suites/voices/pcm" "$work/suites/voices/manifest.tsv"
