#!/usr/bin/env python3
"""Synthetic emulator upgrade/UI: exact candidate bytes, no real weather calls."""
import hashlib, os, re, subprocess
from pathlib import Path

pkg = 'com.universalrp.cleansweep'
old = Path('/tmp/liveguard312-baseline.apk')
root = Path('/tmp/liveguard312')
candidate, test = root/'candidate.apk', root/'test.apk'
sha = lambda path: hashlib.sha256(path.read_bytes()).hexdigest()
assert sha(old) == (root/'baseline_sha256.txt').read_text().strip()
expected = (root/'sha256.txt').read_text().strip()
assert re.fullmatch('[a-f0-9]{64}', expected) and sha(candidate) == expected

def annotate(message):
    print('::error::' + message[-6000:].replace('%','%25').replace('\r','%0D').replace('\n','%0A'), flush=True)

def adb(*args):
    try:
        return subprocess.check_output(['adb', *args], text=True, stderr=subprocess.STDOUT)
    except subprocess.CalledProcessError as error:
        annotate('adb failed: ' + ' '.join(args) + '\n' + (error.output or ''))
        raise

def instrument(cls, baseline='116'):
    result = adb('shell','am','instrument','-w','-r','-e','expectedCandidateSha256', expected,
                 '-e','expectedBaselineCode',baseline,'-e','expectedCandidateCode','117',
                 '-e','class', 'com.universalrp.cleansweep.'+cls,
                 pkg+'.test/androidx.test.runner.AndroidJUnitRunner')
    print(result, flush=True)
    if 'OK (1 test)' not in result or 'FAILURES!!!' in result:
        annotate('Instrumentation ' + cls + ':\n' + result)
        raise AssertionError(cls)

def uid():
    output = adb('shell','pm','list','packages','-U','--user','0',pkg)
    matches = re.findall(r'^package:'+re.escape(pkg)+r'\s+uid:(\d+)\s*$', output, re.M)
    assert len(matches)==1, output
    return matches[0]

adb('install','-r',str(old))
adb('install','-r',str(test))
before = uid()
instrument('CandidateUpgradeSeedNativeTest')
adb('install','-r',str(candidate))
assert uid() == before
instrument('CandidateUpgradeVerifyNativeTest')
adb('shell','input','keyevent','KEYCODE_WAKEUP')
adb('shell','wm','dismiss-keyguard')
instrument('RainChartNativeTest')
instrument('RainWidgetNativeTest')
instrument('RainNotificationNativeTest')
instrument('PillResourceNativeTest')
adb('shell','appops','set',pkg,'SYSTEM_ALERT_WINDOW','allow')
instrument('PillDefaultsNativeTest#actualOverlayRendersIndependentColouredSimValuesAndRetainsDataAndMeter')
instrument('PillDefaultsNativeTest#actualOverlayOmitsUnavailableSignalsWithoutLosingDataOrMeter')
instrument('PillRefreshNativeTest')
# A separate clean installation of the public 3.05 baseline also verifies an in-place update.
adb('uninstall',pkg)
public = Path('/tmp/liveguard312-public.apk')
assert sha(public) == '304c31b778b4020b136dbb24ba2c96fb6f6172c921ba0da268a69585e4e2c42b'
adb('install','-r',str(public))
adb('install','-r',str(test))
before_public = uid()
instrument('CandidateUpgradeSeedNativeTest',baseline='110')
adb('install','-r',str(candidate))
assert uid() == before_public
instrument('CandidateUpgradeVerifyNativeTest',baseline='110')
print('PASS: 3.11 and public 3.05 same-UID upgrade, selected saved preferences, exact candidate hash and synthetic chart/shortcut UI.')
