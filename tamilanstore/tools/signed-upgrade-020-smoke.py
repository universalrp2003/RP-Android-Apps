#!/usr/bin/env python3
"""Test the exact signed APK over public 0.19 on a disposable CI emulator only."""
import hashlib
import importlib.util
import json
import os
from pathlib import Path
import sys
import time

spec = importlib.util.spec_from_file_location('old_smoke', Path(__file__).with_name('signed-upgrade-019-smoke.py'))
h = importlib.util.module_from_spec(spec)
spec.loader.exec_module(h)

def gallery(app, title, expected_count):
    h.adb('shell', 'am', 'start', '-W', '-a', 'android.intent.action.VIEW', '-d',
          'tamilan://app/' + app, '-n', h.PKG + '/.MainActivity')
    h.wait_text(title)
    h.scroll_until_text('Screenshots')
    h.click('Screenshots')
    for _ in range(20):
        _, nodes = h.ui()
        first = next((n for n in nodes if 'Screenshot 1; enlarge' in n.get('content-desc', '')), None)
        if first:
            break
        time.sleep(1)
    assert first is not None, 'missing first thumbnail: ' + app
    import re
    x1, y1, x2, y2 = map(int, re.findall(r'\d+', first.get('bounds', '')))
    h.adb('shell', 'input', 'tap', str((x1+x2)//2), str((y1+y2)//2))
    h.wait_text('App screenshot')
    h.wait_text('Close')
    h.snap(out, app + '-enlarged')
    h.click('Close')
    return expected_count

assert os.environ.get('CI') == 'true' and os.environ.get('GITHUB_ACTIONS') == 'true'
assert h.adb('get-serialno').strip().startswith('emulator-')
assert h.adb('shell', 'getprop', 'ro.kernel.qemu').strip() == '1'
candidate, previous = map(Path, sys.argv[1:])
assert hashlib.sha256(previous.read_bytes()).hexdigest() == '90f6d1a914e5e8180da4f8b4aad93cc65d6db5d0b3ccd35d68cccca046336100'
digest = hashlib.sha256(candidate.read_bytes()).hexdigest()
out = Path('store-signed-upgrade-results'); out.mkdir(exist_ok=True)
h.enable_ci_root()
h.adb('install', str(previous)); h.launch(); h.dismiss_system_dialogs()
h.click_if_present('English'); h.click_if_present('Pause scrolling text'); h.wait_text('Enable scrolling text')
assert h.prefs().get('tamil') == 'false' and h.prefs().get('store_motion_v1') == 'false'
old = h.package_state(); assert (old['name'], old['code']) == ('0.19', 21)
marker = f'/data/user/0/{h.PKG}/files/synthetic-upgrade-marker'
h.adb('shell', f'mkdir -p /data/user/0/{h.PKG}/files; printf synthetic-ci-only > {marker}')
marker_hash = h.adb('shell', 'sha256sum', marker).split()[0]
h.adb('shell', 'am', 'force-stop', h.PKG); h.adb('install', '-r', str(candidate))
new = h.package_state(); assert (new['name'], new['code'], new['uid']) == ('0.20', 22, old['uid'])
assert h.adb('shell', 'sha256sum', marker).split()[0] == marker_hash
assert h.prefs().get('tamil') == 'false' and h.prefs().get('store_motion_v1') == 'false'
h.launch(); h.wait_text('Enable scrolling text')
for app, title, count in [('tamilkeyboard', 'Tamilan Keyboard', 6), ('tvguard', 'Android TV Guard', 3), ('weeklymoney', 'Weekly Money', 3)]:
    gallery(app, title, count)
assert hashlib.sha256(candidate.read_bytes()).hexdigest() == digest
(out / 'result.json').write_text(json.dumps(dict(from_version='0.19', to_version='0.20', same_uid=True, private_file_preserved=True, language_preserved=True, motion_preference_preserved=True, gallery_first_thumbnail_enlarged=['tamilkeyboard','tvguard','weeklymoney'], apk_sha256=digest, physical_phone_tested=False), indent=2)+'\n')
