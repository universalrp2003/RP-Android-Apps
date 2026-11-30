#!/usr/bin/env python3
"""Focused exact-signed in-place upgrade and geometry on disposable emulators."""
import hashlib
import os
from pathlib import Path
import re
import subprocess
import sys
import time


def run(*args):
    try:
        return subprocess.check_output(args, text=True, stderr=subprocess.STDOUT)
    except subprocess.CalledProcessError as e:
        print('::error title=Keyboard focused test::' + e.output[-6000:].replace('%', '%25').replace('\r', '%0D').replace('\n', '%0A'), flush=True)
        raise

assert os.environ.get('CI') == 'true' and os.environ.get('GITHUB_ACTIONS') == 'true'
assert run('adb', 'get-serialno').strip().startswith('emulator-')
assert run('adb', 'shell', 'getprop', 'ro.kernel.qemu').strip() == '1'
old = Path('/tmp/Tamilan-Keyboard-v1.1.apk')
new = Path(os.environ['RUNNER_TEMP']) / 'keyboard-candidate/Tamilan-Keyboard-v1.4.apk'
test, = Path('tamilkeyboard/app/build/outputs/apk/androidTest/debug').glob('*.apk')
assert hashlib.sha256(old.read_bytes()).hexdigest() == '264e1f8b5d513066609dc467d0bd35950aac137300be5ef9ebec8fc71c396c5a'
sha = hashlib.sha256(new.read_bytes()).hexdigest()
pkg = 'com.universalrp.tamilkeyboard.experimental'
target = pkg + '.test/androidx.test.runner.AndroidJUnitRunner'

def instrument(name):
    result = run('adb', 'shell', 'am', 'instrument', '-w', '-r', '-e', 'class',
                 'com.universalrp.tamilkeyboard.' + name, target)
    print(result, flush=True)
    if 'OK (1 test)' not in result:
        raise RuntimeError(name + ' failed: ' + result)

run('adb', 'install', str(old)); run('adb', 'install', '-r', str(test))
instrument('KeyboardUpgrade12Test#preparePublic11Settings')
before = run('adb', 'shell', 'cmd', 'package', 'list', 'packages', '-U', pkg)
uid = re.search(r'uid:(\d+)', before); assert uid, before
run('adb', 'install', '-r', str(new))
after = run('adb', 'shell', 'cmd', 'package', 'list', 'packages', '-U', pkg)
assert re.search(r'uid:' + uid.group(1) + r'\b', after), after
instrument('KeyboardUpgrade12Test#verifyUpgradePreservesSettings')
# Separately verify upgrade from the exact previously offered 1.2 artifact.
run('adb', 'uninstall', pkg)
prior = Path(os.environ['RUNNER_TEMP']) / 'keyboard-12-baseline/Tamilan-Keyboard-v1.2.apk'
assert hashlib.sha256(prior.read_bytes()).hexdigest() == '97069983a70a837e42d74b3949c9776684cba67e661b824b09e8b2db7b098bd5'
run('adb', 'install', str(prior)); run('adb', 'install', '-r', str(test))
instrument('KeyboardUpgrade12Test#prepareCandidate12Settings')
before = run('adb', 'shell', 'cmd', 'package', 'list', 'packages', '-U', pkg)
uid = re.search(r'uid:(\d+)', before); assert uid, before
run('adb', 'install', '-r', str(new))
after = run('adb', 'shell', 'cmd', 'package', 'list', 'packages', '-U', pkg)
assert re.search(r'uid:' + uid.group(1) + r'\b', after), after
instrument('KeyboardUpgrade12Test#verifyUpgradePreservesSettings')
# Verify an in-place upgrade from the exact 1.3 candidate offered to the owner.
run('adb', 'uninstall', pkg)
prior13 = Path(os.environ['RUNNER_TEMP']) / 'keyboard-13-baseline/Tamilan-Keyboard-v1.3.apk'
assert hashlib.sha256(prior13.read_bytes()).hexdigest() == '50b62f0d0870e5a7c1236c69363c6d651867adfad79e8962b40d051db215bc23'
run('adb', 'install', str(prior13)); run('adb', 'install', '-r', str(test))
instrument('KeyboardUpgrade12Test#prepareCandidate13Settings')
before = run('adb', 'shell', 'cmd', 'package', 'list', 'packages', '-U', pkg)
uid = re.search(r'uid:(\d+)', before); assert uid, before
run('adb', 'install', '-r', str(new))
after = run('adb', 'shell', 'cmd', 'package', 'list', 'packages', '-U', pkg)
assert re.search(r'uid:' + uid.group(1) + r'\b', after), after
instrument('KeyboardUpgrade12Test#verifyUpgradeFrom13')
ime = pkg + '/com.universalrp.tamilkeyboard.KeyboardService'
run('adb', 'shell', 'ime', 'enable', ime); run('adb', 'shell', 'ime', 'set', ime)
assert run('adb', 'shell', 'settings', 'get', 'secure', 'default_input_method').strip() == ime
time.sleep(2)
run('adb', 'shell', 'settings', 'put', 'secure', 'show_ime_with_hard_keyboard', '1')
if '--modes' in sys.argv:
    instrument('KeyboardLandscapeTest')
    run('python3', 'tamilkeyboard/tools/bottom-spacing-smoke.py', '--modes')
else:
    instrument('KeyboardBottomSpacingTest')
instrument('KeyboardWordSpaceTest')
paths = run('adb', 'shell', 'pm', 'path', pkg).splitlines()
assert len(paths) == 1 and paths[0].startswith('package:')
installed = run('adb', 'shell', 'sha256sum', paths[0][len('package:'):]).split()[0]
assert installed == sha == hashlib.sha256(new.read_bytes()).hexdigest()
print('Focused signed upgrade and installed APK hash passed: ' + sha, flush=True)
