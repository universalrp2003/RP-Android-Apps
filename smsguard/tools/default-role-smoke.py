#!/usr/bin/env python3
"""Exact signed APK, Android35 emulator, synthetic messages only. NOT Play Protect/phone/MMS proof."""
import hashlib
import json
from pathlib import Path
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET
from role_smoke_ui import known_update_later

PKG = 'com.universalrp.smsguard'
OUT = Path('smsguard-role-results'); OUT.mkdir(exist_ok=True)
update_notices_deferred = 0

def adb(*args):
    return subprocess.check_output(['adb', *args], timeout=60).decode(errors='replace')

def launch():
    adb('shell', 'input', 'keyevent', 'KEYCODE_WAKEUP')
    adb('shell', 'wm', 'dismiss-keyguard')
    out = adb('shell', 'am', 'start', '-W', '-n', PKG + '/.MainActivity')
    # am exits 0 even when the start is rejected; the text is the evidence
    # (AGP 9.1 candidate runs timed out on the post-update wait with only
    # the launcher on screen - runs 51131977629/51138723448).
    print('am start:', ' | '.join(out.split())[:300], flush=True)
    # Startup-death evidence while logcat is fresh: by wait() timeout the
    # crash lines have rotated out of the buffer (run 51152978925 showed
    # pid=none with zero captured crash lines). Print only on death/crash.
    time.sleep(2)
    try:
        pid = adb('shell', 'pidof ' + PKG + ' || echo none').strip()
        lines = adb('shell', 'logcat', '-d', '-t', '1200').splitlines()
        fatal = [i for i, l in enumerate(lines) if 'FATAL EXCEPTION' in l]
        unable = [l.split(': ', 1)[-1][:200] for l in lines if 'Unable to start activity' in l]
        if pid == 'none' or fatal or unable:
            print('evidence: startup pid=' + pid, flush=True)
            # FATAL header, Process line and the exception line name the
            # failure (AGP 9.1 run 51155160160 attempt 2 captured only the
            # header; the stack head carries the missing class).
            for i in (fatal[:1] or []):
                for l in lines[i:i+3]:
                    print('evidence: startup ' + l.split(': ', 1)[-1][:220], flush=True)
            for l in unable[-1:]:
                print('evidence: startup ' + l, flush=True)
    except Exception:
        pass

def raw_nodes():
    adb('shell', 'uiautomator', 'dump', '/sdcard/smsguard-role.xml')
    xml = adb('shell', 'cat', '/sdcard/smsguard-role.xml')
    (OUT / 'last-ui.xml').write_text(xml)
    ns = list(ET.fromstring(xml).iter('node'))
    labels = [n.get('text', '') for n in ns]
    if any(("isn't responding" in t or 'keeps stopping' in t) and 'SMS Guard' in t for t in labels):
        raise AssertionError('App crashed/ANR: ' + repr(labels))
    return ns

def nodes():
    global update_notices_deferred
    ns = raw_nodes()
    later = known_update_later(ns)
    if later is not None:
        # The old public baseline may asynchronously advertise a verified newer version.
        # Defer only that exact app-owned notice, never security/role dialogs.
        update_notices_deferred += 1
        (OUT / f'update-notice-{update_notices_deferred}.xml').write_text((OUT/'last-ui.xml').read_text())
        x1,y1,x2,y2 = map(int, re.findall(r'\d+', later.get('bounds', '')))
        adb('shell', 'input', 'tap', str((x1+x2)//2), str((y1+y2)//2))
        print('Deferred ordinary website update notice using Later; role/consent assertions remain required', flush=True)
        time.sleep(1)
        ns = raw_nodes()
    return ns

def wait(predicate, label, timeout=40):
    end = time.monotonic() + timeout
    while time.monotonic() < end:
        ns = nodes()
        if predicate(ns): return ns
        time.sleep(1)
    # Bounded evidence lines for the run page: the workflow surface step
    # emits 'evidence:' lines first (GitHub caps ~10 annotations per
    # step, which crowded out diagnostics on AGP 9.1 runs
    # 51141707351/51146846445/51149919695). Never mask the real assertion.
    try:
        pid = adb('shell', 'pidof ' + PKG + ' || echo none').strip()
        print('evidence: pid=' + pid, flush=True)
    except Exception:
        pass
    try:
        top = [l.strip()[:160] for l in adb('shell', 'dumpsys', 'activity', 'activities').splitlines() if 'topResumedActivity' in l]
        for l in top[:1]:
            print('evidence: activity ' + l, flush=True)
    except Exception:
        pass
    raise AssertionError('Timed out: ' + label + '; visible labels=' + repr([n.get('text', '') for n in ns]))

def has(ns, text):
    return any(text in n.get('text', '') for n in ns)

def click(text):
    ns = wait(lambda ns: any(n.get('text') == text for n in ns), text)
    n = next(n for n in ns if n.get('text') == text)
    x1,y1,x2,y2 = map(int,re.findall(r'\d+', n.get('bounds', '')))
    adb('shell', 'input', 'tap', str((x1+x2)//2), str((y1+y2)//2))

def holder():
    return adb('shell', 'cmd', 'role', 'get-role-holders', '--user', '0', 'android.app.role.SMS').strip()

def chooser(ns):
    return any('permissioncontroller' in n.get('package','') for n in ns)

def snapshot(label):
    ns = nodes()
    (OUT / (label+'.xml')).write_text(ET.tostring(ET.fromstring((OUT/'last-ui.xml').read_text()), encoding='unicode'))
    (OUT / (label+'.png')).write_bytes(subprocess.check_output(['adb','exec-out','screencap','-p'], timeout=30))
    return ns

apk = sys.argv[1]
baseline = sys.argv[2] if len(sys.argv) > 2 else apk

def installed_hash():
    remote = adb('shell', 'pm', 'path', PKG).strip().splitlines()[0].removeprefix('package:')
    return adb('shell', 'sha256sum', remote).split()[0]

def uid():
    listing = adb('shell', 'pm', 'list', 'packages', '-U', PKG)
    match = re.search(r'^package:' + re.escape(PKG) + r'\s+uid:(\d+)\s*$', listing, re.M)
    assert match, 'Missing exact package UID in: ' + listing
    return match.group(1)

adb('install', '-r', baseline)
assert installed_hash() == hashlib.sha256(Path(baseline).read_bytes()).hexdigest()
old_uid = uid()
initial = holder()
assert initial != PKG, 'Fresh emulator unexpectedly already defaults to this app'
launch()
click('வேண்டாம் — உள்ளூர் குரல் மட்டும்')
ns = wait(lambda ns: has(ns, 'இயல்புநிலை SMS ஆக அமை'), 'setup button')
assert not has(ns, 'Play Protect நிலை: தீர்க்கப்படவில்லை')
click('இயல்புநிலை SMS ஆக அமை')
wait(lambda ns: has(ns, 'இயல்புநிலை SMS — MMS வரம்பு'), 'MMS disclosure')
snapshot('01-disclosure')
click('ரத்து')
assert holder() == initial, 'Declining changed default app'
click('இயல்புநிலை SMS ஆக அமை')
click('SMS மட்டும் ஏற்கிறேன் — தொடர்க')
wait(chooser, 'real Android role chooser')
snapshot('02-android-chooser')
adb('shell', 'input', 'keyevent', '4')
wait(lambda ns: has(ns, 'இயல்புநிலை SMS ஆக அமை') and not chooser(ns), 'cancel returns to app')
assert holder() == initial, 'Cancelling Android chooser changed role'
# Acknowledgment survives restart; cancellation must not force-open system Settings.
adb('shell', 'am', 'force-stop', PKG)
launch()
click('இயல்புநிலை SMS ஆக அமை')
wait(chooser, 'chooser without repeated disclosure after restart')
click('SMS Guard')
ns = nodes()
confirm = next((n.get('text') for n in ns if n.get('text','').casefold() in ('set as default','set default','set as default app')), None)
if confirm:
    click(confirm)
else:
    # Android permission controller may use a resource-ID action with a different label.
    ns = nodes()
    action = next((n for n in ns if n.get('resource-id','').endswith('/button1') and n.get('enabled')=='true'), None)
    if action:
        x1,y1,x2,y2=map(int,re.findall(r'\d+',action['bounds']))
        adb('shell','input','tap',str((x1+x2)//2),str((y1+y2)//2))
end=time.monotonic()+25
while holder()!=PKG and time.monotonic()<end: time.sleep(1)
assert holder()==PKG, 'System did not grant ROLE_SMS via UI'
launch()
snapshot('03-default-granted')
adb('emu', 'sms', 'send', '+15551234567', 'ARENA_SMS_DEFAULT_116')
wait(lambda ns: has(ns, 'ARENA_SMS_DEFAULT_116'), 'incoming SMS persisted and visible', timeout=45)
snapshot('04-incoming-synthetic-sms')
# Normal same-key update, not uninstall/clear: role, acknowledgment and SMS must survive.
adb('install', '-r', apk)
expected_hash = hashlib.sha256(Path(apk).read_bytes()).hexdigest()
assert installed_hash() == expected_hash, 'Installed APK differs from selected candidate'
assert uid() == old_uid, 'Update changed UID'
launch()
wait(lambda ns: has(ns, 'ARENA_SMS_DEFAULT_116'), 'SMS survives normal update')
assert holder()==PKG
assert not has(nodes(), 'Play Protect நிலை: தீர்க்கப்படவில்லை')

# 1.1.26 voice path. Owner report, 13 December 2026: a bank SMS sat on the lock screen and was
# never read aloud. Two causes were found in the code: the announcement was not kept running once
# the SMS broadcast returned, and the lock screen lighting up for the notification cancelled it.
# Emulator, synthetic message, no audio device: this proves the path on a real Android 15, NOT
# that a phone speaker produced sound.
def voice_lines():
    return [l for l in adb('logcat', '-d', '-s', 'SmsGuardVoice:I').splitlines() if 'SmsGuardVoice' in l]

adb('shell', 'input', 'keyevent', 'KEYCODE_HOME')
time.sleep(2)
adb('shell', 'input', 'keyevent', 'KEYCODE_SLEEP')
time.sleep(4)
power = adb('shell', 'dumpsys', 'power')
assert 'mWakefulness=Asleep' in power or 'mWakefulness=Dozing' in power, 'Screen did not turn off'
adb('logcat', '-c')
adb('emu', 'sms', 'send', '+15551234567', 'Hello this is the lock screen voice check')
end = time.monotonic() + 45
while not any('announcement requested' in l for l in voice_lines()):
    assert time.monotonic() < end, 'Incoming SMS never reached the voice announcer while the screen was off'
    time.sleep(0.3)
# What MIUI does by itself for every notification: light the lock screen up.
adb('shell', 'input', 'keyevent', 'KEYCODE_WAKEUP')
end = time.monotonic() + 150
outcome_line = None
while outcome_line is None:
    outcome_line = next((l for l in voice_lines() if 'announcement outcome=' in l), None)
    if outcome_line is None:
        assert time.monotonic() < end, 'Announcement never finished: ' + repr(voice_lines())
        time.sleep(1)
fields = dict(re.findall(r'(\w+)=(\S+)', outcome_line.split('announcement ', 1)[1]))
foreground = [l.rsplit('foreground=', 1)[1].strip() for l in voice_lines() if 'keepalive foreground=' in l]
voice = {'outcome': fields['outcome'], 'engine': fields['engine'], 'wait_ms': int(fields['waitMs']),
         'run_ms': int(fields['runMs']), 'kept_awake': fields['keptAwake'] == 'true',
         'foreground_service_starts': foreground, 'screen_was_off': True,
         'lock_screen_woken_after_request': True, 'audible_sound_tested': False}
print('Voice announcement evidence: ' + json.dumps(voice), flush=True)
assert voice['outcome'] != 'stopped_screen', 'The notification screen wake cancelled the announcement: ' + outcome_line
assert voice['wait_ms'] < 5000, 'Voice worker did not start promptly with the screen off: ' + outcome_line
assert adb('shell', 'pidof', PKG).strip(), 'App process died during the announcement'
crashes = adb('logcat', '-d', '-s', 'AndroidRuntime:E')
assert PKG not in crashes, 'App crashed during the announcement: ' + crashes[-600:]
assert 'false' not in foreground, 'Android refused the reading-aloud foreground service: ' + repr(foreground)
launch()
wait(lambda ns: has(ns, 'ARENA_SMS_DEFAULT_116') or has(ns, 'lock screen voice check'), 'app still opens after the announcement')

result={'apk':Path(apk).name,'api':adb('shell','getprop','ro.build.version.sdk').strip(),
        'voice_announcement':voice,
        'disclosure_decline_preserves_default':True,'real_role_dialog':True,
        'chooser_cancel_preserves_default':True,'acknowledgment_survives_restart':True,
        'role_granted_through_system_ui':True,'synthetic_sms_received':True,
        'same_key_update_preserves_role_and_sms':True,
        'baseline_apk':Path(baseline).name,'installed_apk_sha256':expected_hash,
        'same_uid_preserved':True,'exact_installed_bytes_verified':True,
        'ordinary_update_notices_deferred':update_notices_deferred,
        'play_protect_tested':False,'carrier_mms_tested':False,'physical_phone_tested':False}
(OUT/'result.json').write_text(json.dumps(result,indent=2)+'\n')
print('::notice title=SMS default-role emulator result::'+json.dumps(result),flush=True)
