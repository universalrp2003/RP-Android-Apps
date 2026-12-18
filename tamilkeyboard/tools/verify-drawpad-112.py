#!/usr/bin/env python3
"""Verify the exact signed 1.13 candidate on a disposable GitHub Actions emulator.

The published 1.11 APK is the upgrade baseline. Along with the existing typing and drawing
regressions, this checks the owner's 8 December 2026 request: the open draw-pad panel occupies
75% of the screen in portrait and landscape, with every action still inside the visible panel.
"""
import hashlib
import os
from pathlib import Path
import re
import subprocess
import sys
import time


def run(*args):
    result = subprocess.run(args, text=True, stdout=subprocess.PIPE, stderr=subprocess.STDOUT, check=False)
    print('$', ' '.join(args), '\n', result.stdout, flush=True)
    if result.returncode:
        raise RuntimeError(f'Command failed ({result.returncode}): {args[0]}')
    return result.stdout


def instrument(test):
    result = run('adb', 'shell', 'am', 'instrument', '-w', '-r', '-e', 'class',
                 'com.universalrp.tamilkeyboard.' + test,
                 'com.universalrp.tamilkeyboard.experimental.test/androidx.test.runner.AndroidJUnitRunner')
    if 'OK (1 test)' not in result or 'FAILURES!!!' in result or 'INSTRUMENTATION_FAILED' in result:
        print('::error title=Keyboard test ' + test + '::instrumentation did not pass', flush=True)
        for line in result.splitlines()[-40:]:
            print('::error title=Keyboard test ' + test + '::'
                  + line.replace('%', '%25').replace('\r', '%0D')[-900:], flush=True)
        raise RuntimeError('Instrumentation failed: ' + test)


assert os.environ.get('GITHUB_ACTIONS') == 'true'
assert run('adb', 'shell', 'getprop', 'ro.kernel.qemu').strip() == '1'
pkg = 'com.universalrp.tamilkeyboard.experimental'
old = Path('/tmp/Tamilan-Keyboard-v1.11.apk')
new = Path(os.environ['RUNNER_TEMP']) / 'keyboard-candidate/Tamilan-Keyboard-v1.13.apk'
test, = Path('tamilkeyboard/app/build/outputs/apk/androidTest/debug').glob('*.apk')
assert old.is_file(), 'the published 1.11 baseline was not downloaded'
assert hashlib.sha256(old.read_bytes()).hexdigest() == 'eda826c15f9730e16abfdd4a64e74fae9ff515bf545df9567a0972a07f8a8b58'
new_hash = hashlib.sha256(new.read_bytes()).hexdigest()
run('adb', 'install', str(old))
run('adb', 'install', '-r', str(test))
instrument('KeyboardUpgrade112Test#prepare111Settings')
uid_before = run('adb', 'shell', 'cmd', 'package', 'list', 'packages', '-U', pkg)
uid = re.search(r'uid:(\d+)', uid_before)
assert uid, uid_before
run('adb', 'install', '-r', str(new))
assert re.search(r'uid:' + uid.group(1) + r'\b', run('adb', 'shell', 'cmd', 'package', 'list', 'packages', '-U', pkg))
instrument('KeyboardUpgrade112Test#verify112Settings')
ime = pkg + '/com.universalrp.tamilkeyboard.KeyboardService'
run('adb', 'shell', 'ime', 'enable', ime)
run('adb', 'shell', 'ime', 'set', ime)
assert run('adb', 'shell', 'settings', 'get', 'secure', 'default_input_method').strip() == ime
run('adb', 'shell', 'settings', 'put', 'secure', 'show_ime_with_hard_keyboard', '1')
time.sleep(2)

instrument('KeyboardDrawPadTest#drawPadPanelUsesThreeQuartersOfScreenInBothOrientations')
instrument('KeyboardDrawPadTest#languageLeadsTheRowAndSendHandsTheDrawingOver')
instrument('KeyboardDrawPadTest#sendNeverFallsBackToTheLetterKeysEmptyHanded')
instrument('KeyboardDrawPadTest#strokesUndoAndExportAsAReadablePicture')
instrument('KeyboardTouchAreaTest')
instrument('KeyboardWordSpaceTest')
sdk = int(run('adb', 'shell', 'getprop', 'ro.build.version.sdk').strip())
if sdk >= 30:
    instrument('KeyboardLandscapeTest')
    run('python3', 'tamilkeyboard/tools/bottom-spacing-smoke.py', '--modes')
else:
    instrument('KeyboardBottomSpacingTest')

paths = run('adb', 'shell', 'pm', 'path', pkg).splitlines()
assert len(paths) == 1 and paths[0].startswith('package:')
installed_hash = run('adb', 'shell', 'sha256sum', paths[0][len('package:'):]).split()[0]
assert installed_hash == new_hash == hashlib.sha256(new.read_bytes()).hexdigest()
print('Signed 1.11 -> 1.13 upgrade, 75% draw pad, hand-off and installed candidate hash passed:', new_hash)
