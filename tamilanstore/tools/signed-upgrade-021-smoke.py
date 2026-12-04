#!/usr/bin/env python3
"""Exercise the exact Store 0.21 candidate over public 0.20 on a disposable CI emulator."""
import hashlib
import importlib.util
import json
import os
from pathlib import Path
import sys

spec = importlib.util.spec_from_file_location('store_smoke', Path(__file__).with_name('signed-upgrade-019-smoke.py'))
h = importlib.util.module_from_spec(spec)
spec.loader.exec_module(h)

PKG = 'com.universalrp.tamilanstore'
OLD_SHA = '78785e881b62eedc4be20a6c48200d892840a301e8e247815914c8a95373f0e0'

assert os.environ.get('CI') == 'true' and os.environ.get('GITHUB_ACTIONS') == 'true'
assert h.adb('get-serialno').strip().startswith('emulator-')
assert h.adb('shell', 'getprop', 'ro.kernel.qemu').strip() == '1'
assert len(sys.argv) == 3
candidate, previous = map(Path, sys.argv[1:])
assert hashlib.sha256(previous.read_bytes()).hexdigest() == OLD_SHA
before_digest = hashlib.sha256(candidate.read_bytes()).hexdigest()
out = Path('store-021-upgrade-results')
out.mkdir(exist_ok=True)

h.enable_ci_root()
h.adb('install', str(previous))
h.launch()
h.dismiss_system_dialogs()
h.click_if_present('English')
h.click_if_present('Pause scrolling text')
h.wait_text('Enable scrolling text')
for _ in range(20):
    if h.prefs().get('tamil') == 'false' and h.prefs().get('store_motion_v1') == 'false':
        break
    h.time.sleep(0.2)
assert h.prefs().get('tamil') == 'false' and h.prefs().get('store_motion_v1') == 'false'
old = h.package_state()
assert (old['name'], old['code']) == ('0.20', 22)
marker = f'/data/user/0/{PKG}/files/synthetic-upgrade-marker'
h.adb('shell', f'mkdir -p /data/user/0/{PKG}/files; printf synthetic-ci-only > {marker}')
marker_hash = h.adb('shell', 'sha256sum', marker).split()[0]
h.adb('shell', 'am', 'force-stop', PKG)
h.adb('install', '-r', str(candidate))
new = h.package_state()
assert (new['name'], new['code']) == ('0.21', 23)
assert new['uid'] == old['uid']
assert h.adb('shell', 'sha256sum', marker).split()[0] == marker_hash
assert h.prefs().get('tamil') == 'false' and h.prefs().get('store_motion_v1') == 'false'
h.launch()
h.wait_text('Tamilan')
h.wait_text('Enable scrolling text')
# The candidate's bundled snapshot includes the separate app identity; live v6 fallback must
# preserve that entry while Store0.21 waits for the v7 website deployment.
h.scroll_until_text('Phone to Phone')
text, _ = h.ui()
(out / 'phone-to-phone-listed.xml').write_text(text)
assert hashlib.sha256(candidate.read_bytes()).hexdigest() == before_digest
result = dict(from_version='0.20', to_version='0.21', version_code=23,
              package=PKG, same_uid=True, private_file_preserved=True,
              language_preserved=True, motion_preference_preserved=True,
              phone_to_phone_listed=True, physical_phone_tested=False,
              play_protect_tested=False, apk_sha256=before_digest)
(out / 'result.json').write_text(json.dumps(result, indent=2) + '\n')
print('::notice title=Store0.21 candidate upgrade::' + json.dumps(result))
