#!/usr/bin/env python3
"""Test the exact signed 1.10 candidate on a disposable GitHub Actions emulator.

Covers what the owner asked for on 6 December 2026 after using v1.6 on the phone: the language
switch on the left edge, ?123 in its old place, no bottom-row pencil, and a Send that does not
quietly fall back to the letter keys. It also repeats the signed upgrade and key-touch checks the
earlier candidates used, so a layout change cannot quietly break typing on an older Android.
"""
import hashlib
import os
import re
import subprocess
import sys
import time
from pathlib import Path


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
        # Print the stack here: the emulator runner's own summary does not carry it, and a bare
        # "Instrumentation failed" line names no cause.
        print('::error title=Keyboard test ' + test + '::instrumentation did not pass', flush=True)
        for line in result.splitlines()[-40:]:
            print('::error title=Keyboard test ' + test + '::'
                  + line.replace('%', '%25').replace('\r', '%0D')[-900:], flush=True)
        raise RuntimeError('Instrumentation failed: ' + test)


assert os.environ.get('GITHUB_ACTIONS') == 'true'
assert run('adb', 'shell', 'getprop', 'ro.kernel.qemu').strip() == '1'
pkg = 'com.universalrp.tamilkeyboard.experimental'
old = Path('/tmp/Tamilan-Keyboard-v1.5.apk')
new = Path(os.environ['RUNNER_TEMP']) / 'keyboard-candidate/Tamilan-Keyboard-v1.10.apk'
test, = Path('tamilkeyboard/app/build/outputs/apk/androidTest/debug').glob('*.apk')
assert old.is_file(), 'the published 1.5 baseline was not downloaded'
new_hash = hashlib.sha256(new.read_bytes()).hexdigest()
run('adb', 'install', str(old))
run('adb', 'install', '-r', str(test))
instrument('KeyboardUpgrade110Test#prepare15Settings')
uid_before = run('adb', 'shell', 'cmd', 'package', 'list', 'packages', '-U', pkg)
uid = re.search(r'uid:(\d+)', uid_before)
assert uid, uid_before
run('adb', 'install', '-r', str(new))
assert re.search(r'uid:' + uid.group(1) + r'\b', run('adb', 'shell', 'cmd', 'package', 'list', 'packages', '-U', pkg))
instrument('KeyboardUpgrade110Test#verify110Settings')
ime = pkg + '/com.universalrp.tamilkeyboard.KeyboardService'
run('adb', 'shell', 'ime', 'enable', ime)
run('adb', 'shell', 'ime', 'set', ime)
assert run('adb', 'shell', 'settings', 'get', 'secure', 'default_input_method').strip() == ime
run('adb', 'shell', 'settings', 'put', 'secure', 'show_ime_with_hard_keyboard', '1')
time.sleep(2)
# The corrected layout (தமிழ் on the left edge, ?123 in its old place, no bottom-row pencil, globe
# first on the toolbar), the pad's own drawing/export behaviour, and the one-button Send flow that
# never drops back to the letter keys without the picture having gone somewhere.
instrument('KeyboardDrawPadTest#languageLeadsTheRowAndSendHandsTheDrawingOver')
instrument('KeyboardDrawPadTest#sendNeverFallsBackToTheLetterKeysEmptyHanded')
instrument('KeyboardDrawPadTest#strokesUndoAndExportAsAReadablePicture')
# Regression: the keys that did not move must still work, including the edge-touch areas.
instrument('KeyboardTouchAreaTest')
instrument('KeyboardWordSpaceTest')
instrument('KeyboardInteractionTest')
if '--modern' in sys.argv:
    instrument('KeyboardLandscapeTest')
    run('python3', 'tamilkeyboard/tools/bottom-spacing-smoke.py', '--modes')
else:
    instrument('KeyboardBottomSpacingTest')
paths = run('adb', 'shell', 'pm', 'path', pkg).splitlines()
assert len(paths) == 1 and paths[0].startswith('package:')
installed_hash = run('adb', 'shell', 'sha256sum', paths[0][len('package:'):]).split()[0]
assert installed_hash == new_hash == hashlib.sha256(new.read_bytes()).hexdigest()
print('Signed 1.5 -> 1.10 upgrade, corrected bottom row, pad hand-off and installed candidate hash passed:', new_hash)
