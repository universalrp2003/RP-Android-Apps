#!/usr/bin/env python3
"""Check the candidate APK carries the screenshot index only (Store 0.33+).

The WebP pictures themselves are hosted on the official website and fetched lazily; the APK must
ship just `assets/screenshots/index.json`, identical to the source index, with no image binaries
bundled. Every indexed name must exist under site/screenshots/.
"""
import json
from pathlib import Path
import sys
import zipfile

apk = Path(sys.argv[1])
root = Path('tamilanstore/src/main/assets/screenshots')
site_shots = Path('site/screenshots')
source = json.loads((root / 'index.json').read_text())
with zipfile.ZipFile(apk) as z:
    index = json.loads(z.read('assets/screenshots/index.json'))
    assert index == source, 'APK screenshot index differs from source index'
    bundled = sorted(n.removeprefix('assets/screenshots/') for n in z.namelist()
                     if n.startswith('assets/screenshots/'))
    assert bundled == ['index.json'], f'APK must ship only the screenshot index, found: {bundled}'
    assert not any('whatsapp' in n.lower() for n in z.namelist())
for app, names in index.items():
    for name in names:
        assert name.endswith('.webp'), (app, name)
        hosted = site_shots / name
        assert hosted.is_file() and hosted.stat().st_size > 1000, (app, name)
print('APK screenshot index verified (website-hosted WebP, nothing bundled); sha256='
      + __import__('hashlib').sha256(apk.read_bytes()).hexdigest())
