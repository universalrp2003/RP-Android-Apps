#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")"
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
url=https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/sherpa-onnx-whisper-tiny.tar.bz2
curl -fsSL --retry 3 "$url" -o "$work/model"
test "$(stat -c %s "$work/model")" = 116204861
sha256sum "$work/model" | awk '{print "::notice::Whisper archive " $1}'
mkdir -p src/main/assets/whisper
for file in tiny-encoder.int8.onnx tiny-decoder.int8.onnx tiny-tokens.txt; do
  tar -xOf "$work/model" "sherpa-onnx-whisper-tiny/$file" > "src/main/assets/whisper/$file"
  test -s "src/main/assets/whisper/$file"
done
