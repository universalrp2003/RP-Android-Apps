#!/usr/bin/env python3
"""Measure/tap the real IME bottom row on a disposable emulator, optionally in two nav modes."""
import re
import subprocess
import sys

def run(*args):
    return subprocess.check_output(args, stderr=subprocess.STDOUT, text=True)

assert run('adb', 'get-serialno').strip().startswith('emulator-')
assert run('adb', 'shell', 'getprop', 'ro.kernel.qemu').strip() == '1'
target = 'com.universalrp.tamilkeyboard.experimental.test/androidx.test.runner.AndroidJUnitRunner'
klass = 'com.universalrp.tamilkeyboard.KeyboardBottomSpacingTest'

def test():
    result = run('adb', 'shell', 'am', 'instrument', '-w', '-r', '-e', 'class', klass, target)
    print(result, flush=True)
    if 'OK (1 test)' not in result:
        raise RuntimeError('Bottom-row instrumentation failed: ' + result)

if '--modes' not in sys.argv:
    test()
else:
    overlays = ['com.android.internal.systemui.navbar.threebutton', 'com.android.internal.systemui.navbar.gestural']
    listing = run('adb', 'shell', 'cmd', 'overlay', 'list', '--user', '0')
    originals = re.findall(r'^\s*\[x\]\s+(com\.android\.internal\.systemui\.navbar\.\S+)', listing, re.MULTILINE)
    assert len(originals) == 1, 'Cannot safely restore original navigation mode: ' + repr(originals)
    try:
        for overlay in overlays:
            assert overlay in listing, 'Required navigation mode not available: ' + overlay
            run('adb', 'shell', 'cmd', 'overlay', 'enable-exclusive', '--category', '--user', '0', overlay)
            current = run('adb', 'shell', 'cmd', 'overlay', 'list', '--user', '0')
            assert re.search(r'^\s*\[x\]\s+' + re.escape(overlay) + r'\s*$', current, re.MULTILINE), current
            print('Testing navigation mode: ' + overlay, flush=True)
            test()
    finally:
        run('adb', 'shell', 'cmd', 'overlay', 'enable-exclusive', '--category', '--user', '0', originals[0])
