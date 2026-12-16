"""Stage pinned Apache-2.0 Tesseract language resources; never check models into git."""
import subprocess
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

for code, digest in [('eng','c9bddf2e2f0a214ac7918f3f4a3caf45e09ce8674fe26662ae7787ac8927f7bb'),
                     ('tam','291a52aaaecebbb0a84b81889711996282b84bc4b79df6102610ab11dd11e53b')]:
    extract('@tesseract.js-data/' + code,'1.0.0',digest,[f'4.0.0_best_int/{code}.traineddata.gz'])
def fetch(url, dest):
    subprocess.run(['curl','-fsSL','--retry','2','--proto','=https','--proto-redir','=https',url,'-o',str(dest)],check=True)
    pins={'objects.tflite':'2e04c53bfeac0ac2a30c057c7e2a777594ce39baaac35a92f74fb1e8c4fc4e0b', 'tiny.tar.bz2':'c46116994e539aa165266d96b325252728429c12535eb9d8b6a2b10f129e66b1'}
    if hashlib.sha256(dest.read_bytes()).hexdigest()!=pins[dest.name]: raise ValueError(dest.name)
fetch('https://storage.googleapis.com/download.tensorflow.org/models/tflite/task_library/object_detection/android/lite-model_efficientdet_lite0_detection_metadata_1.tflite',root.parent/'objects.tflite')

model=root.parent/'embedding.tflite'
subprocess.run(['curl','-fsSL','--retry','2','https://storage.googleapis.com/mediapipe-models/image_embedder/mobilenet_v3_small/float32/1/mobilenet_v3_small.tflite','-o',str(model)],check=True)
if hashlib.sha256(model.read_bytes()).hexdigest()!='bbbb4c51a55a53905af1daec995ca1aae355046f8839bb8c9f5ce9271394bc40': raise ValueError(model)
with (root.parent/'checksums.txt').open('w') as out:
    for f in sorted(root.parent.rglob('*')):
        if f.is_file() and f.name!='checksums.txt':
            print(hashlib.sha256(f.read_bytes()).hexdigest(),f.relative_to(root.parent),file=out)
