#!/usr/bin/env python3
"""Exercise the actual IME and editor on an Android emulator; no real user data."""
import glob
import re
import subprocess
import sys
import time
import traceback
import xml.etree.ElementTree as ET


def report_failure(kind, value, tb):
    detail = ''.join(traceback.format_exception(kind, value, tb))
    try:
        ime_state = subprocess.check_output(['adb', 'shell', 'dumpsys', 'input_method'], text=True)
        detail += '\nIME state: ' + '\n'.join(line for line in ime_state.splitlines() if any(s in line for s in ['mCurMethodId', 'mInputShown', 'mShowRequested', 'mServedView', 'mCurFocusedWindow']))
        errors = subprocess.check_output(['adb', 'logcat', '-d', '-s', 'AndroidRuntime:E'], text=True)
        detail += '\nAndroid runtime: ' + errors[-3500:]
    except Exception as diagnostic_error:
        detail += '\nDiagnostic failed: ' + str(diagnostic_error)
    escaped = detail.replace('%', '%25').replace('\r', '%0D').replace('\n', '%0A')
    print('::error title=Keyboard emulator smoke::' + escaped, flush=True)
    sys.__excepthook__(kind, value, tb)


sys.excepthook = report_failure


def adb(*args):
    return subprocess.run(['adb', *args], check=True, text=True, stdout=subprocess.PIPE).stdout


def hierarchy():
    adb('shell', 'uiautomator', 'dump', '/sdcard/keyboard-ui.xml')
    return ET.fromstring(adb('exec-out', 'cat', '/sdcard/keyboard-ui.xml'))


def find(text):
    root = hierarchy()
    nodes = [n for n in root.iter('node') if n.get('text') == text and n.get('clickable') == 'true']
    if len(nodes) != 1:
        raise AssertionError(f'Expected one clickable {text!r}, found {len(nodes)}; visible: ' + ', '.join(n.get('text','') for n in root.iter('node') if n.get('text')))
    return nodes[0]


def tap(text):
    node = find(text)
    x1, y1, x2, y2 = map(int, re.findall(r'\d+', node.get('bounds')))
    adb('shell', 'input', 'tap', str((x1+x2)//2), str((y1+y2)//2))
    time.sleep(.4)


def typed(expected):
    nodes = [n for n in hierarchy().iter('node') if n.get('class') == 'android.widget.EditText']
    if not nodes or nodes[0].get('text') != expected:
        raise AssertionError(f'Expected editor {expected!r}, got {[n.get("text") for n in nodes]}')


apk, = glob.glob('tamilkeyboard/app/build/outputs/apk/debug/*.apk')
adb('install', '-r', apk)
ime = 'com.universalrp.tamilkeyboard.experimental/com.universalrp.tamilkeyboard.KeyboardService'
adb('shell', 'ime', 'enable', ime)
adb('shell', 'ime', 'set', ime)
adb('shell', 'settings', 'put', 'secure', 'show_ime_with_hard_keyboard', '1')
adb('shell', 'am', 'start', '-n', 'com.universalrp.tamilkeyboard.experimental/com.universalrp.tamilkeyboard.SetupActivity')
time.sleep(3)
tap('Try typing here · இங்கே தட்டச்சு செய்க')
tap('EN')
find('அ'); find('ஔ')
tap('க')
for label in ['க்', 'கா', 'கி', 'கூ', 'கௌ']: find(label)
typed('க')
tap('கா'); typed('கா')
tap('கி'); typed('கி')  # switching the current vowel replaces, not appends
tap('ச'); typed('கிச')
for label in ['ச்', 'சா', 'சி', 'சௌ']: find(label)
tap('சி'); typed('கிசி')
tap('வ'); typed('கிசிவ')
for label in ['வ்', 'வா', 'வி', 'வௌ']: find(label)
tap('வு'); typed('கிசிவு')
tap('⌫'); typed('கிசி')  # delete only the active syllable
find('அ')
tap('க'); tap('space'); typed('கிசிக '); find('அ')
tap('EN'); tap('h'); typed('கிசிக h')
print('PASS: independent vowels, க/ச/வ forms, composing replacement, delete, space and English switch')
