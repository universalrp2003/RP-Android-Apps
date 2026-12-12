#!/usr/bin/env python3
"""Exercise the exact Store 0.26 candidate over public 0.25 on a disposable CI emulator."""
import hashlib
import zipfile
import importlib.util
import json
import os
from pathlib import Path
import subprocess
import sys
import traceback
import time

spec = importlib.util.spec_from_file_location('store_smoke', Path(__file__).with_name('signed-upgrade-019-smoke.py'))
h = importlib.util.module_from_spec(spec)
spec.loader.exec_module(h)

PKG = 'com.universalrp.tamilanstore'
OLD_SHA = '79f5536f2404b11f8a6fe2a52234d0303a262d36dad7f4028a8adac8fa278e10'
out = Path('store-026-upgrade-results')
out.mkdir(exist_ok=True)


def main():
    assert os.environ.get('CI') == 'true' and os.environ.get('GITHUB_ACTIONS') == 'true'
    assert h.adb('get-serialno').strip().startswith('emulator-')
    assert h.adb('shell', 'getprop', 'ro.kernel.qemu').strip() == '1'
    assert len(sys.argv) == 3
    candidate, previous = map(Path, sys.argv[1:])
    with zipfile.ZipFile(candidate) as archive:
        bundled = json.loads(archive.read('assets/catalog.json'))
    assert bundled == json.loads(Path('tamilanstore/src/main/assets/catalog.json').read_text())
    daily = next(app for app in bundled['apps'] if app['id'] == 'dailycollection')
    receipt = json.loads(Path('docs/daily-collection-1.0-publication-receipt.json').read_text())
    assert daily['packageName'] == 'com.universalrp.dailycollection.preview.notebook'
    assert (daily['url'], daily['size'], daily['sha256']) == (receipt['url'], receipt['bytes'], receipt['apk_sha256'])
    assert hashlib.sha256(previous.read_bytes()).hexdigest() == OLD_SHA
    before_digest = hashlib.sha256(candidate.read_bytes()).hexdigest()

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
    assert (old['name'], old['code']) == ('0.25', 27)
    marker = f'/data/user/0/{PKG}/files/synthetic-upgrade-marker'
    h.adb('shell', f'mkdir -p /data/user/0/{PKG}/files; printf synthetic-ci-only > {marker}')
    marker_hash = h.adb('shell', 'sha256sum', marker).split()[0]
    h.adb('shell', 'am', 'force-stop', PKG)
    h.adb('install', '-r', str(candidate))
    new = h.package_state()
    assert (new['name'], new['code']) == ('0.26', 28)
    assert new['uid'] == old['uid']
    assert h.adb('shell', 'sha256sum', marker).split()[0] == marker_hash
    assert h.prefs().get('tamil') == 'false' and h.prefs().get('store_motion_v1') == 'false'
    h.launch()
    h.wait_text('Tamilan')
    h.wait_text('Enable scrolling text')
    # The old eight-swipe probe could skip a card or stop before the end of the
    # longer catalog. Inspect overlapping viewports, including the final one.
    missing = {'Phone to Phone', 'Daily Collection'}
    for _ in range(32):
        text, nodes = h.ui()
        if h.dismiss_launcher_anr(nodes):
            continue
        for node in nodes:
            label = node.get('text')
            if node.get('package') == PKG and label in missing:
                (out / (label.lower().replace(' ', '-') + '-listed.xml')).write_text(text)
                missing.remove(label)
        if not missing:
            break
        h.adb('shell', 'input', 'swipe', '540', '1450', '540', '640', '750')
        time.sleep(0.6)
    assert not missing, f'Missing native catalog entries: {sorted(missing)}'
    assert hashlib.sha256(candidate.read_bytes()).hexdigest() == before_digest
    result = dict(from_version='0.25', to_version='0.26', version_code=28,
                  package=PKG, same_uid=True, private_file_preserved=True,
                  language_preserved=True, motion_preference_preserved=True,
                  phone_to_phone_listed=True, daily_collection_listed=True, physical_phone_tested=False,
                  play_protect_tested=False, apk_sha256=before_digest)
    (out / 'result.json').write_text(json.dumps(result, indent=2) + '\n')
    print('::notice title=Store0.26 candidate upgrade::' + json.dumps(result))


if __name__ == '__main__':
    try:
        main()
    except Exception:
        detail = traceback.format_exc()
        (out / 'failure.txt').write_text(detail)
        print('::error title=Store exact upgrade failure::' + detail[-4500:].replace('%', '%25').replace('\r', '%0D').replace('\n', '%0A'), flush=True)
        # The runner is a throwaway emulator. Keep bounded device-only evidence with the
        # candidate so an intermittent UI/ADB failure can be diagnosed without rerunning blind.
        for name, command in (
            ('logcat.txt', ['logcat', '-d', '-t', '4000']),
            ('packages.txt', ['shell', 'dumpsys', 'package', PKG]),
            ('screen.xml', ['shell', 'uiautomator', 'dump', '/sdcard/store-026-failure.xml']),
        ):
            try:
                evidence = h.adb(*command, timeout=30)
                if name == 'screen.xml':
                    evidence = h.adb('shell', 'cat', '/sdcard/store-026-failure.xml', timeout=15)
                (out / name).write_text(evidence[-500000:])
            except Exception as evidence_error:
                (out / (name + '.unavailable.txt')).write_text(str(evidence_error)[-1000:])
        try:
            (out / 'screen.png').write_bytes(subprocess.check_output(
                ['adb', 'exec-out', 'screencap', '-p'], timeout=30))
        except Exception as evidence_error:
            (out / 'screen.png.unavailable.txt').write_text(str(evidence_error)[-1000:])
        raise
