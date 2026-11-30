#!/usr/bin/env python3
"""Test the exact signed 1.5 candidate on a disposable GitHub Actions emulator."""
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
        raise RuntimeError('Instrumentation failed: ' + test)


assert os.environ.get('GITHUB_ACTIONS') == 'true'
assert run('adb', 'shell', 'getprop', 'ro.kernel.qemu').strip() == '1'
pkg = 'com.universalrp.tamilkeyboard.experimental'
old = Path('/tmp/Tamilan-Keyboard-v1.4.apk')
new = Path(os.environ['RUNNER_TEMP']) / 'keyboard-candidate/Tamilan-Keyboard-v1.5.apk'
test, = Path('tamilkeyboard/app/build/outputs/apk/androidTest/debug').glob('*.apk')
assert hashlib.sha256(old.read_bytes()).hexdigest() == '33cea40ce3c7dd312839c8c7641699981669c523c3ba99ae9ec69f21e7990ac3'
new_hash = hashlib.sha256(new.read_bytes()).hexdigest()
run('adb', 'install', str(old))
run('adb', 'install', '-r', str(test))
instrument('KeyboardUpgrade15Test#prepare14Settings')
uid_before = run('adb', 'shell', 'cmd', 'package', 'list', 'packages', '-U', pkg)
uid = re.search(r'uid:(\d+)', uid_before)
assert uid, uid_before
run('adb', 'install', '-r', str(new))
assert re.search(r'uid:' + uid.group(1) + r'\b', run('adb', 'shell', 'cmd', 'package', 'list', 'packages', '-U', pkg))
instrument('KeyboardUpgrade15Test#verify15Settings')
ime = pkg + '/com.universalrp.tamilkeyboard.KeyboardService'
run('adb', 'shell', 'ime', 'enable', ime)
run('adb', 'shell', 'ime', 'set', ime)
assert run('adb', 'shell', 'settings', 'get', 'secure', 'default_input_method').strip() == ime
run('adb', 'shell', 'settings', 'put', 'secure', 'show_ime_with_hard_keyboard', '1')
time.sleep(2)
instrument('KeyboardTouchAreaTest')
instrument('KeyboardWordSpaceTest')
if '--modern' in sys.argv:
    instrument('KeyboardLandscapeTest')
    run('python3', 'tamilkeyboard/tools/bottom-spacing-smoke.py', '--modes')
else:
    instrument('KeyboardBottomSpacingTest')
paths = run('adb', 'shell', 'pm', 'path', pkg).splitlines()
assert len(paths) == 1 and paths[0].startswith('package:')
installed_hash = run('adb', 'shell', 'sha256sum', paths[0][len('package:'):]).split()[0]
assert installed_hash == new_hash == hashlib.sha256(new.read_bytes()).hexdigest()
print('Signed 1.4 upgrade, IME checks and installed candidate hash passed:', new_hash)
