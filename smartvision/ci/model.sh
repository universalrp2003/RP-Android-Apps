set -eu
mkdir -p "$1/engine" "$1/visionAssets"
cd "$1"
git init -q upstream
git -C upstream fetch -q --depth 1 https://github.com/nuaimat/cactus-mirage-android.git ff0eb5b274baa1c3035b2e95617b79484f1f4fd4
git -C upstream show FETCH_HEAD:deps/mirage.cact >visionAssets/mirage.cact
git -C upstream show FETCH_HEAD:deps/libcactus_android_arm64.a >engine/libcactus.a
sha256sum -c <<'HASH'
4249a0f7515272ff76b9414bec17d7e7daf84b15b66c7fb4f17fce1e66f9f237  visionAssets/mirage.cact
c46f6455475f7af2c03490ad4f2723f5fe928c90096e1b23aaec4b00493b59ea  engine/libcactus.a
HASH
curl -fsSL --retry 3 https://codeload.github.com/ggml-org/llama.cpp/tar.gz/a7a98e0fffed794396b3fbad4dcdbbc184963645 -o llama.tgz
echo '4d78e6aa4a9124b58dff994416525294fbab2990fe905a640d4cbd26bf563a31  llama.tgz' | sha256sum -c -
mkdir -p engine/llama
tar xzf llama.tgz --strip-components=1 -C engine/llama
cp engine/llama/LICENSE visionAssets/llama-LICENSE.txt
