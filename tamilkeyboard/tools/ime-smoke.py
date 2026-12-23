#!/usr/bin/env python3
"""Run the actual IME interaction test on an Android emulator."""
import glob
import re
import subprocess
import sys


def run(*args):
    return subprocess.run(args, text=True, stdout=subprocess.PIPE, stderr=subprocess.STDOUT, check=True).stdout


# Exact @Test counts for the instrumentation classes checked below, kept in
# step by tools/tests/test_keyboard_ime_smoke.py. JUnit prints 'OK (N tests)'
# only when every test passed; pinning the count also catches a class quietly
# shrinking. KeyboardLegacyVisualTest has 2 tests: waiting for a one-test OK
# line made every green --legacy run fail at the last step (23 December 2026).
EXPECTED_TESTS = {
    'SetupOnboardingTest': 1,
    'KeyboardAboutEntryTest': 1,
    'KeyboardLandscapeTest': 1,
    'KeyboardToolsTest': 1,
    'KeyboardInteractionTest': 1,
    'KeyboardLegacyVisualTest': 2,
    'KeyboardHoldAndSuggestionTest': 1,
    'SetupLayoutTest': 1,
}


def diagnostic_tail():
    """Best-effort device state for a failed check; never mask the failure.

    Separates the three ways an editor test can fail before its first
    assertion: the wrong IME is current (enable/set failed silently — adb
    shell ime exits 0 either way), our IME crashed on bind (logcat), or our
    IME is current but its window is not shown (mInputShown).
    """
    parts = []
    commands = (
        ('settings', 'get', 'secure', 'default_input_method'),
        ('ime', 'list', '-s'),
        ('dumpsys', 'input_method'),
        ('logcat', '-d', '-s', 'AndroidRuntime:E'),
        ('uiautomator', 'dump', '/sdcard/window_dump.xml'),
        ('cat', '/sdcard/window_dump.xml'),
    )
    for command in commands:
        try:
            out = run('adb', 'shell', *command)
            if command[0] == 'dumpsys':
                out = '\n'.join(line for line in out.splitlines()
                                if 'mCurMethodId' in line or 'mInputShown' in line
                                or 'mShowRequested' in line) or out[:1500]
            if command[0] == 'cat':
                # Ground truth at failure time: is our IME window in the tree,
                # and is the expected control in it? (mInputShown above is
                # sampled after teardown and can lie.)
                snippets = []
                for marker in ('Keyboard settings', 'Switch keyboard', 'Switch Tamil and English'):
                    i = out.find(marker)
                    if i >= 0:
                        snippets.append(out[max(0, i - 160):i + 160])
                out = '\n---\n'.join(snippets) or '(no IME markers in hierarchy)'
        except Exception as exc:  # diagnostics only; the check failure stands
            out = f'<unavailable: {exc}>'
        parts.append(' '.join(command) + ':\n' + out[-1500:])
    return '\n' + '\n'.join(parts)


def require_ok(result, expected, label):
    match = re.search(r'OK \((\d+) tests?\)', result)
    if match is None or int(match.group(1)) != expected:
        # Diagnostics first: the ::error line is truncated at a few KB, and
        # the device state is the part the raw instrumentation output lacks.
        raise RuntimeError(f'{label} failed:' + diagnostic_tail() + '\n' + result)


try:
    apk, = glob.glob('tamilkeyboard/app/build/outputs/apk/' + ('release' if '--release' in sys.argv else 'debug') + '/*.apk')
    test_apk, = glob.glob('tamilkeyboard/app/build/outputs/apk/androidTest/debug/*.apk')
    if '--release' in sys.argv:
        # Real signed public 1.0 -> candidate in-place upgrade, synthetic settings only.
        run('adb', 'install', '-r', '/tmp/Tamilan-Keyboard-v1.0.apk')
        run('adb', 'install', '-r', test_apk)
        target = 'com.universalrp.tamilkeyboard.experimental.test/androidx.test.runner.AndroidJUnitRunner'
        def upgrade_test(method):
            result = run('adb', 'shell', 'am', 'instrument', '-w', '-r', '-e', 'class',
                         'com.universalrp.tamilkeyboard.KeyboardUpgradeTest#' + method, target)
            print(result)
            require_ok(result, 1, 'Signed upgrade ' + method)
        upgrade_test('preparePublic10Settings')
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
        require_ok(result, EXPECTED_TESTS['SetupOnboardingTest'], 'Disabled-keyboard onboarding')
    run('adb', 'shell', 'ime', 'enable', ime)
    run('adb', 'shell', 'ime', 'set', ime)
    run('adb', 'shell', 'settings', 'put', 'secure', 'show_ime_with_hard_keyboard', '1')
    if '--legacy' not in sys.argv:
        for extra in ('SetupOnboardingTest', 'KeyboardAboutEntryTest', 'KeyboardLandscapeTest', 'KeyboardToolsTest'):
            result = run('adb', 'shell', 'am', 'instrument', '-w', '-r', '-e', 'class',
                         'com.universalrp.tamilkeyboard.' + extra,
                         'com.universalrp.tamilkeyboard.experimental.test/androidx.test.runner.AndroidJUnitRunner')
            print(result)
            require_ok(result, EXPECTED_TESTS[extra], extra)
    test_class = 'com.universalrp.tamilkeyboard.KeyboardLegacyVisualTest' if '--legacy' in sys.argv else 'com.universalrp.tamilkeyboard.KeyboardInteractionTest'
    result = run('adb', 'shell', 'am', 'instrument', '-w', '-r', '-e', 'class', test_class, 'com.universalrp.tamilkeyboard.experimental.test/androidx.test.runner.AndroidJUnitRunner')
    print(result)
    expected = EXPECTED_TESTS[test_class.rsplit('.', 1)[-1]]
    ok = re.search(r'OK \((\d+) tests?\)', result)
    if ok is None or int(ok.group(1)) != expected:
        crash = run('adb', 'logcat', '-d', '-s', 'AndroidRuntime:E')
        activity = run('adb', 'shell', 'dumpsys', 'activity', 'activities')
        lines = '\n'.join(line for line in activity.splitlines() if 'ResumedActivity' in line or 'topResumedActivity' in line)
        raise RuntimeError(result + '\nRuntime errors:\n' + crash[-5000:] + '\n' + lines + diagnostic_tail())
    if '--legacy' not in sys.argv:
        # Run the hold/suggestion test last among editor tests: it switches input
        # types and dismisses the IME, so it must not seed a following editor test.
        result = run('adb', 'shell', 'am', 'instrument', '-w', '-r', '-e', 'class',
                     'com.universalrp.tamilkeyboard.KeyboardHoldAndSuggestionTest',
                     'com.universalrp.tamilkeyboard.experimental.test/androidx.test.runner.AndroidJUnitRunner')
        print(result)
        require_ok(result, EXPECTED_TESTS['KeyboardHoldAndSuggestionTest'], 'KeyboardHoldAndSuggestionTest')
    if '--legacy' not in sys.argv:
        # Exercise the settings viewport with the large system font that exposed
        # edge-to-edge clipping on the owner's phone; always restore the emulator.
        try:
            run('adb', 'shell', 'settings', 'put', 'system', 'font_scale', '2.0')
            result = run('adb', 'shell', 'am', 'instrument', '-w', '-r', '-e', 'class',
                         'com.universalrp.tamilkeyboard.SetupLayoutTest',
                         'com.universalrp.tamilkeyboard.experimental.test/androidx.test.runner.AndroidJUnitRunner')
            print(result)
            require_ok(result, EXPECTED_TESTS['SetupLayoutTest'], 'Large-font setup layout')
        finally:
            run('adb', 'shell', 'settings', 'put', 'system', 'font_scale', '1.0')
except Exception as exc:
    detail = str(exc).replace('%', '%25').replace('\r', '%0D').replace('\n', '%0A')
    print('::error title=Keyboard emulator smoke::' + detail, flush=True)
    sys.exit(1)
