#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")"
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
fetch() {
    local model=$1 size=$2 sha=$3
    local url="https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/sherpa-onnx-whisper-$model.tar.bz2"
    curl -fsSL --retry 3 "$url" -o "$work/model"
    test "$(stat -c %s "$work/model")" = "$size"
    echo "$sha  $work/model" | sha256sum -c -
    mkdir -p src/main/assets/whisper
    tar -xjf "$work/model" --strip-components=1 -C src/main/assets/whisper \
        "sherpa-onnx-whisper-$model/$model-encoder.int8.onnx" \
        "sherpa-onnx-whisper-$model/$model-decoder.int8.onnx" \
        "sherpa-onnx-whisper-$model/$model-tokens.txt"
}
fetch tiny 116204861 c46116994e539aa165266d96b325252728429c12535eb9d8b6a2b10f129e66b1
fetch base 207557382 911b2083efd7c0dca2ac3b358b75222660dc09fb716d64fbfc417ba6c99ff3de
