#!/usr/bin/env python3
"""Check exactly the intended gallery assets in the candidate APK, not just source files."""
import hashlib
import json
from pathlib import Path
import sys
import zipfile

apk = Path(sys.argv[1])
root = Path('tamilanstore/src/main/assets/screenshots')
source = json.loads((root / 'index.json').read_text())
expected = {
    "speechengine": [f"speechengine-{i:02}.jpg" for i in range(1,5)],
    "voiceengine": [f"voiceengine-{i:02}.jpg" for i in range(1,6)],
    "announcer": [f"announcer-{i:02}.jpg" for i in range(1,9)],
    "smartgallery": [f"smartgallery-{i:02}.jpg" for i in range(1,14)],
    'tamilkeyboard': ['tamilkeyboard-owner-1.0-tamil.png', 'tamilkeyboard-owner-1.0-english.png', 'tamilkeyboard-owner-1.0-emoji.png', 'tamilkeyboard-owner-1.0-calculator.png', 'tamilkeyboard-owner-1.0-settings.png', 'tamilkeyboard-owner-1.0-landscape.png'],
    'tvguard': ['tvguard-1.5-5.png', 'tvguard-1.5-1.png', 'tvguard-1.5-9.png'],
    'weeklymoney': ['weeklymoney-owner-home.jpg', 'weeklymoney-owner-new-loan.jpg', 'weeklymoney-owner-settings.jpg'],
}
with zipfile.ZipFile(apk) as z:
    index = json.loads(z.read('assets/screenshots/index.json'))
    for app, names in expected.items():
        assert source[app] == index[app] == names, app
        for name in names:
            data = z.read('assets/screenshots/' + name)
            assert len(data) > 1000 and hashlib.sha256(data).digest() == hashlib.sha256((root / name).read_bytes()).digest(), name
    weekly = {Path(n).name for n in z.namelist() if n.startswith('assets/screenshots/weeklymoney')}
    assert weekly == set(expected['weeklymoney']), weekly
    assert not any('whatsapp' in n.lower() for n in z.namelist())
print('APK gallery assets verified; Weekly Money whitelist only; sha256=' + hashlib.sha256(apk.read_bytes()).hexdigest())
