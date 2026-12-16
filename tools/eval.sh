#!/bin/bash
set -eu
source tools/test-env.sh
mkdir -p .local-build/test
javac -cp "$CP" -d .local-build/test "$D"/*.java research/org/saath/detector/*.java tests/*.java
ml=.local-build/ml
run() {
    name="$1"
    shift
    java -ea -cp "$CP" -Djava.library.path="$PWD/.local-build/tools/lib" "org.saath.detector.$name" "$ASSETS" "$ml" "$@"
}
for lang in "$@"; do
  case "$lang" in
    hi) run Benchmark hi "$ml"/bench/hi/*.pcm .local-build/speech/{hi,other_hi,safe_hi}.pcm ;;
    ta|te|kn|bn) run Benchmark "$lang" "$ml"/bench/"$lang"/*.pcm ".local-build/speech/$lang.pcm" ;;
    fresh) run Benchmark hi-en "$ml"/fresh/*.pcm ;;
    fresh-auto) run Benchmark auto "$ml"/fresh/*.pcm ;;
    mixed) run Benchmark hi-en "$ml"/mixed/*.pcm ;;
    mixed-auto) run Benchmark auto "$ml"/mixed/*.pcm ;;
    all-auto) run Benchmark auto "$ml"/bench/*/*.pcm ;;
    codec) run Benchmark auto "$ml"/codec/*.pcm ;;
    auto) run Benchmark auto .local-build/speech/*.pcm ;;
    text) run IntentTest ;;
    *) run Benchmark "$lang" "$ml"/bench/"$lang"/*.pcm ;;
  esac > "$ml/eval-$lang.tsv"
  wc -l "$ml/eval-$lang.tsv"
done
