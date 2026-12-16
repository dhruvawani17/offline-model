#!/bin/bash
set -euo pipefail
mkdir -p .local-build/ml/codec
for clip in .local-build/speech/*.pcm; do
  ffmpeg -loglevel error -f f32le -ar 16000 -ac 1 -i "$clip" -ar 8000 -f mulaw - |     ffmpeg -loglevel error -y -f mulaw -ar 8000 -ac 1 -i - -ar 16000 -f f32le ".local-build/ml/codec/$(basename "$clip")"
done
