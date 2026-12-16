"""Stage pinned Apache-2.0 Tesseract browser resources; never check models into git."""
import hashlib, io, pathlib, tarfile, urllib.request, sys
root = pathlib.Path(sys.argv[1]) / 'ocr'
root.mkdir(parents=True, exist_ok=True)

def extract(name, version, digest, paths):
    leaf = name.split('/')[-1]
    data = urllib.request.urlopen(f'https://registry.npmjs.org/{name}/-/{leaf}-{version}.tgz', timeout=90).read()
    if hashlib.sha256(data).hexdigest() != digest:
        raise ValueError(name)
    with tarfile.open(fileobj=io.BytesIO(data)) as archive:
        for path in paths:
            target = path.split('/')[-1]
            if target.endswith(".gz"):
                target += ".bin"
            if 'LICENSE' in target:
                target = leaf + '-' + target
            (root / target).write_bytes(archive.extractfile('package/' + path).read())

extract('tesseract.js','5.1.1','0d08b3722256aacfc652d03b68183a9ed3c997b54778842e7db73ff08a6ae81a',
        ['dist/tesseract.min.js','dist/worker.min.js','LICENSE.md','dist/tesseract.min.js.LICENSE.txt','dist/worker.min.js.LICENSE.txt'])
extract('tesseract.js-core','5.1.1','8c1c83c01ecbfcaeb62a5a2d1023ea98162cad082aa47b9c2c39c129847dba8a',
        ['tesseract-core-lstm.wasm.js','LICENSE'])
for code, digest in [('eng','c9bddf2e2f0a214ac7918f3f4a3caf45e09ce8674fe26662ae7787ac8927f7bb'),
                     ('tam','291a52aaaecebbb0a84b81889711996282b84bc4b79df6102610ab11dd11e53b')]:
    extract('@tesseract.js-data/' + code,'1.0.0',digest,[f'4.0.0_best_int/{code}.traineddata.gz'])
