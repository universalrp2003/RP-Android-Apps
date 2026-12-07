#!/usr/bin/env python3
"""Synthetic emulator upgrade/UI for the 3.14 Wi-Fi percentage. No real Wi-Fi or cellular radio."""
import hashlib
import re
import subprocess
from pathlib import Path

pkg = 'com.universalrp.cleansweep'
root = Path('/tmp/liveguard314')
candidate, test = root / 'candidate.apk', root / 'test.apk'
public = Path('/tmp/liveguard314-public.apk')


def sha(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


expected = (root / 'sha256.txt').read_text().strip()
assert re.fullmatch('[a-f0-9]{64}', expected) and sha(candidate) == expected
# The published 3.13 the owner is updating from, verified byte for byte.
assert sha(public) == '925d5ee1019d31249ff7be8bfd8043d5ee084e91b31809d4d84746151393cece'


def annotate(message):
    print('::error::' + message[-6000:].replace('%', '%25').replace('\r', '%0D').replace('\n', '%0A'),
          flush=True)


def adb(*args):
    try:
        return subprocess.check_output(['adb', *args], text=True, stderr=subprocess.STDOUT)
    except subprocess.CalledProcessError as error:
        annotate('adb failed: ' + ' '.join(args) + '\n' + (error.output or ''))
        raise


def instrument(cls, baseline, candidate_code):
    result = adb('shell', 'am', 'instrument', '-w', '-r',
                 '-e', 'expectedCandidateSha256', expected,
                 '-e', 'expectedBaselineCode', baseline,
                 '-e', 'expectedCandidateCode', candidate_code,
                 '-e', 'class', 'com.universalrp.cleansweep.' + cls,
                 pkg + '.test/androidx.test.runner.AndroidJUnitRunner')
    print(result, flush=True)
    if 'OK (1 test)' not in result or 'FAILURES!!!' in result:
        annotate('Instrumentation ' + cls + ':\n' + result)
        raise AssertionError(cls)


def uid():
    output = adb('shell', 'pm', 'list', 'packages', '-U', '--user', '0', pkg)
    matches = re.findall(r'^package:' + re.escape(pkg) + r'\s+uid:(\d+)\s*$', output, re.M)
    assert len(matches) == 1, output
    return matches[0]


# Public 3.13 on the phone, owner settings seeded, then the 3.14 candidate installed over it
# without uninstalling: the upgrade must keep the UID and the saved choices.
adb('install', '-r', str(public))
adb('install', '-r', str(test))
before = uid()
instrument('CandidateUpgradeSeedNativeTest', '118', '119')
adb('install', '-r', str(candidate))
assert uid() == before, 'the in-place update changed the app UID'
instrument('CandidateUpgradeVerifyNativeTest', '118', '119')

adb('shell', 'input', 'keyevent', 'KEYCODE_WAKEUP')
adb('shell', 'wm', 'dismiss-keyguard')
adb('shell', 'appops', 'set', pkg, 'SYSTEM_ALERT_WINDOW', 'allow')
# The real overlay, drawn from synthetic dBm values: the Wi-Fi reading appears with its own "W"
# and the same green/amber/red thresholds as the SIM reading, and it goes away on mobile data.
instrument('PillDefaultsNativeTest#actualOverlayDrawsTheWifiReadingOnlyWhileWifiIsConnected', '118', '119')
instrument('PillDefaultsNativeTest#actualOverlayRendersIndependentColouredSimValuesAndRetainsDataAndMeter', '118', '119')
instrument('PillDefaultsNativeTest#actualOverlayOmitsUnavailableSignalsWithoutLosingDataOrMeter', '118', '119')

installed = adb('shell', 'pm', 'path', pkg).strip().splitlines()
assert len(installed) == 1 and installed[0].startswith('package:'), installed
installed_hash = adb('shell', 'sha256sum', installed[0][len('package:'):]).split()[0]
assert installed_hash == expected, installed_hash
print('PASS: 3.13 (118) -> 3.14 (119) same-UID upgrade, saved choices, synthetic Wi-Fi/SIM pill '
      'rendering and installed candidate hash', expected)
