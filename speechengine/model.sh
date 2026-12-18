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
# AI4Bharat Tamil CTC, Transly int8 conversion. No model downloads at runtime.
for item in int8-matmul.onnx tokens.txt; do
    file=indicconformer-ta-$item
    curl -fsSL --retry 3 "https://github.com/saeedtechshop/transly-speech-packs/releases/download/indic-v1/$file" -o "$work/$file"
done
(cd "$work" && sha256sum -c <<'SUM'
4cc19473ccb7a23b53f65ba3dad9f3c4e53194551f695d080d10c9e39f13ef94  indicconformer-ta-int8-matmul.onnx
f5a7955261f7eb7156521eecaf17a89521a507d2b740a3a60a2e6f6fb9b3ad36  indicconformer-ta-tokens.txt
SUM
)
mkdir -p src/main/assets/indic
cp "$work"/indicconformer-ta-* src/main/assets/indic/
