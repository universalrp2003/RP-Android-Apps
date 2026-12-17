#!/usr/bin/env bash
# Run the same JNI entry point on a Linux CPU. No user photos or signing material.
set -euo pipefail
root=$PWD
work=$(mktemp -d)
cd "$work"
mkdir llama
curl -fsSL --retry 3 https://codeload.github.com/ggml-org/llama.cpp/tar.gz/a7a98e0fffed794396b3fbad4dcdbbc184963645 -o llama.tgz
echo '4d78e6aa4a9124b58dff994416525294fbab2990fe905a640d4cbd26bf563a31  llama.tgz' | sha256sum -c -
tar xzf llama.tgz --strip-components=1 -C llama
base=https://huggingface.co/ggml-org/SmolVLM-500M-Instruct-GGUF/resolve/72e986006ef53e37cdd3f6d4241c90b0f01df376
for prefix in '' mmproj-; do
  curl -fsSL --retry 3 "$base/${prefix}SmolVLM-500M-Instruct-Q8_0.gguf?download=true" -o "${prefix}model.gguf"
done
mv mmproj-model.gguf vision.gguf
sha256sum -c <<'HASH'
9d4612de6a42214499e301494a3ecc2be0abdd9de44e663bda63f1152fad1bf4 model.gguf
d1eb8b6b23979205fdf63703ed10f788131a3f812c7b1f72e0119d5d81295150 vision.gguf
HASH
cp "$root/smartvision/app/src/main/cpp/ask.cpp" .
sed -n '/^enable_language/,$p' "$root/smartvision/app/src/main/cpp/CMakeLists.txt" | sed 's|set(LL .*|set(LL ${CMAKE_CURRENT_SOURCE_DIR}/llama)|;s/ggml android log/ggml/' >bridge.cmake
cat >CMakeLists.txt <<'CMAKE'
cmake_minimum_required(VERSION 3.22)
project(smoke C CXX)
include(bridge.cmake)
target_include_directories(askvision PRIVATE $ENV{JAVA_HOME}/include $ENV{JAVA_HOME}/include/linux)
CMAKE
cmake -S . -B build -DCMAKE_BUILD_TYPE=Release
cmake --build build --target askvision -j 3
cat >AskEngine.java <<'JAVA'
package com.universalrp.smartvision;
class AskEngine {
    native byte[] run(String dir,String q,byte[] rgb,int w,int h,int mode);
    public static void main(String[] args){
        System.loadLibrary("askvision");
        byte[] rgb=new byte[224*224*3];
        for(int i=0;i<rgb.length;i+=3)rgb[i]=(byte)255;
        String answer=new String(new AskEngine().run(".","What color is the image?",rgb,224,224,1));
        System.out.println("::notice::CPU test: "+answer.replace('\n',' '));
        if(!answer.toLowerCase().contains("red"))throw new AssertionError();
    }
}
JAVA
javac -d . AskEngine.java
java -Djava.library.path="$(dirname "$(find build -name libaskvision.so -print -quit)")" com.universalrp.smartvision.AskEngine
