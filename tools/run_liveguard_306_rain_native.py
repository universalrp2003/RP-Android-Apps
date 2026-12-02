#!/usr/bin/env python3
"""Synthetic emulator upgrade/UI: exact candidate bytes, no real weather calls."""
import hashlib, os, re, subprocess
from pathlib import Path

pkg = 'com.universalrp.cleansweep'
old = Path('/tmp/liveguard306-baseline.apk')
root = Path('/tmp/liveguard306')
candidate, test = root/'candidate.apk', root/'test.apk'
sha = lambda path: hashlib.sha256(path.read_bytes()).hexdigest()
assert sha(old) == '304c31b778b4020b136dbb24ba2c96fb6f6172c921ba0da268a69585e4e2c42b'
expected = (root/'sha256.txt').read_text().strip()
assert re.fullmatch('[a-f0-9]{64}', expected) and sha(candidate) == expected

def adb(*args):
    return subprocess.check_output(['adb', *args], text=True, stderr=subprocess.STDOUT)

def instrument(cls):
    result = adb('shell','am','instrument','-w','-r','-e','expectedCandidateSha256', expected,
                 '-e','expectedBaselineCode','110','-e','expectedCandidateCode','111',
                 '-e','class', 'com.universalrp.cleansweep.'+cls,
                 pkg+'.test/androidx.test.runner.AndroidJUnitRunner')
    print(result, flush=True)
    assert 'OK (1 test)' in result and 'FAILURES!!!' not in result, cls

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
instrument('RainChartNativeTest')
instrument('RainWidgetNativeTest')
print('PASS: same UID, selected saved preferences, exact candidate hash and synthetic chart/shortcut UI.')
