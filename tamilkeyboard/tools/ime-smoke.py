#!/usr/bin/env python3
"""Run the actual IME interaction test on an Android emulator."""
import glob
import subprocess
import sys


def run(*args):
    return subprocess.run(args, text=True, stdout=subprocess.PIPE, stderr=subprocess.STDOUT, check=True).stdout


try:
    apk, = glob.glob('tamilkeyboard/app/build/outputs/apk/' + ('release' if '--release' in sys.argv else 'debug') + '/*.apk')
    test_apk, = glob.glob('tamilkeyboard/app/build/outputs/apk/androidTest/debug/*.apk')
    run('adb', 'install', '-r', apk)
    run('adb', 'install', '-r', test_apk)
    ime = 'com.universalrp.tamilkeyboard.experimental/com.universalrp.tamilkeyboard.KeyboardService'
    run('adb', 'shell', 'ime', 'enable', ime)
    run('adb', 'shell', 'ime', 'set', ime)
    run('adb', 'shell', 'settings', 'put', 'secure', 'show_ime_with_hard_keyboard', '1')
    test_class = 'com.universalrp.tamilkeyboard.KeyboardLegacyVisualTest' if '--legacy' in sys.argv else 'com.universalrp.tamilkeyboard.KeyboardInteractionTest'
    result = run('adb', 'shell', 'am', 'instrument', '-w', '-r', '-e', 'class', test_class, 'com.universalrp.tamilkeyboard.experimental.test/androidx.test.runner.AndroidJUnitRunner')
    print(result)
    if 'OK (1 test)' not in result:
        crash = run('adb', 'logcat', '-d', '-s', 'AndroidRuntime:E')
        activity = run('adb', 'shell', 'dumpsys', 'activity', 'activities')
        lines = '\n'.join(line for line in activity.splitlines() if 'ResumedActivity' in line or 'topResumedActivity' in line)
        raise RuntimeError(result + '\nRuntime errors:\n' + crash[-5000:] + '\n' + lines)
except Exception as exc:
    detail = str(exc).replace('%', '%25').replace('\r', '%0D').replace('\n', '%0A')
    print('::error title=Keyboard emulator smoke::' + detail, flush=True)
    sys.exit(1)
