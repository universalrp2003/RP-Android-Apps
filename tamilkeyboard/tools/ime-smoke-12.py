#!/usr/bin/env python3
"""Run the actual IME interaction test on an Android emulator."""
import glob
import re
import subprocess
import sys


def run(*args):
    return subprocess.run(args, text=True, stdout=subprocess.PIPE, stderr=subprocess.STDOUT, check=True).stdout


try:
    apk, = glob.glob('tamilkeyboard/app/build/outputs/apk/' + ('release' if '--release' in sys.argv else 'debug') + '/*.apk')
    test_apk, = glob.glob('tamilkeyboard/app/build/outputs/apk/androidTest/debug/*.apk')
    if '--release' in sys.argv:
        # Real signed 1.1 -> 1.2 in-place upgrade, using synthetic settings only.
        run('adb', 'install', '-r', '/tmp/Tamilan-Keyboard-v1.1.apk')
        run('adb', 'install', '-r', test_apk)
        target = 'com.universalrp.tamilkeyboard.experimental.test/androidx.test.runner.AndroidJUnitRunner'
        def upgrade_test(method):
            result = run('adb', 'shell', 'am', 'instrument', '-w', '-r', '-e', 'class',
                         'com.universalrp.tamilkeyboard.KeyboardUpgrade12Test#' + method, target)
            print(result)
            if 'OK (1 test)' not in result: raise RuntimeError('Signed upgrade ' + method + ' failed: ' + result)
        upgrade_test('preparePublic11Settings')
        package = 'com.universalrp.tamilkeyboard.experimental'
        before = run('adb', 'shell', 'cmd', 'package', 'list', 'packages', '-U', package)
        uid = re.search(r'uid:(\d+)', before)
        if uid is None: raise RuntimeError('Could not read original keyboard UID: ' + before)
        run('adb', 'install', '-r', apk)
        after = run('adb', 'shell', 'cmd', 'package', 'list', 'packages', '-U', package)
        if not re.search(r'uid:' + uid.group(1) + r'\b', after): raise RuntimeError('Upgrade changed the app UID: ' + after)
        upgrade_test('verifyUpgradePreservesSettings')
    else:
        run('adb', 'install', '-r', apk)
        run('adb', 'install', '-r', test_apk)
    ime = 'com.universalrp.tamilkeyboard.experimental/com.universalrp.tamilkeyboard.KeyboardService'
    if '--legacy' not in sys.argv:
        # First launch before enabling: Android must offer the enable step.
        run('adb', 'shell', 'ime', 'disable', ime)
        result = run('adb', 'shell', 'am', 'instrument', '-w', '-r', '-e', 'class',
                     'com.universalrp.tamilkeyboard.SetupOnboardingTest',
                     'com.universalrp.tamilkeyboard.experimental.test/androidx.test.runner.AndroidJUnitRunner')
        print(result)
        if 'OK (1 test)' not in result:
            raise RuntimeError('Disabled-keyboard onboarding failed: ' + result)
    run('adb', 'shell', 'ime', 'enable', ime)
    run('adb', 'shell', 'ime', 'set', ime)
    run('adb', 'shell', 'settings', 'put', 'secure', 'show_ime_with_hard_keyboard', '1')
    if '--legacy' not in sys.argv:
        for extra in ('SetupOnboardingTest', 'KeyboardAboutEntryTest', 'KeyboardLandscapeTest', 'KeyboardToolsTest'):
            result = run('adb', 'shell', 'am', 'instrument', '-w', '-r', '-e', 'class',
                         'com.universalrp.tamilkeyboard.' + extra,
                         'com.universalrp.tamilkeyboard.experimental.test/androidx.test.runner.AndroidJUnitRunner')
            print(result)
            if 'OK (1 test)' not in result:
                crash = run('adb', 'logcat', '-d', '-s', 'AndroidRuntime:E')
                raise RuntimeError(extra + ' failed: ' + result + '\nAndroidRuntime:\n' + crash[-10000:])
    test_class = 'com.universalrp.tamilkeyboard.KeyboardLegacyVisualTest' if '--legacy' in sys.argv else 'com.universalrp.tamilkeyboard.KeyboardInteractionTest'
    result = run('adb', 'shell', 'am', 'instrument', '-w', '-r', '-e', 'class', test_class, 'com.universalrp.tamilkeyboard.experimental.test/androidx.test.runner.AndroidJUnitRunner')
    print(result)
    if 'OK (1 test)' not in result:
        crash = run('adb', 'logcat', '-d', '-s', 'AndroidRuntime:E')
        activity = run('adb', 'shell', 'dumpsys', 'activity', 'activities')
        lines = '\n'.join(line for line in activity.splitlines() if 'ResumedActivity' in line or 'topResumedActivity' in line)
        raise RuntimeError(result + '\nRuntime errors:\n' + crash[-5000:] + '\n' + lines)
    if '--legacy' not in sys.argv:
        # Run the hold/suggestion test last among editor tests: it switches input
        # types and dismisses the IME, so it must not seed a following editor test.
        result = run('adb', 'shell', 'am', 'instrument', '-w', '-r', '-e', 'class',
                     'com.universalrp.tamilkeyboard.KeyboardHoldAndSuggestionTest',
                     'com.universalrp.tamilkeyboard.experimental.test/androidx.test.runner.AndroidJUnitRunner')
        print(result)
        if 'OK (1 test)' not in result:
            raise RuntimeError('KeyboardHoldAndSuggestionTest failed: ' + result)
    if '--legacy' not in sys.argv:
        # Exercise the settings viewport with the large system font that exposed
        # edge-to-edge clipping on the owner's phone; always restore the emulator.
        try:
            run('adb', 'shell', 'settings', 'put', 'system', 'font_scale', '2.0')
            result = run('adb', 'shell', 'am', 'instrument', '-w', '-r', '-e', 'class',
                         'com.universalrp.tamilkeyboard.SetupLayoutTest',
                         'com.universalrp.tamilkeyboard.experimental.test/androidx.test.runner.AndroidJUnitRunner')
            print(result)
            if 'OK (1 test)' not in result:
                raise RuntimeError('Large-font setup layout failed: ' + result)
        finally:
            run('adb', 'shell', 'settings', 'put', 'system', 'font_scale', '1.0')
except Exception as exc:
    detail = str(exc).replace('%', '%25').replace('\r', '%0D').replace('\n', '%0A')
    print('::error title=Keyboard emulator smoke::' + detail, flush=True)
    sys.exit(1)
