"""Minimal UI/service smoke on an emulator. Not a listening or safety test."""
import glob, subprocess, time, xml.etree.ElementTree as ET

def adb(*args):
    return subprocess.check_output(['adb', *args], text=True, stderr=subprocess.STDOUT)
def screen():
    output = adb('shell', 'uiautomator', 'dump', '/sdcard/ui.xml')
    if 'dumped to' not in output: raise RuntimeError('uiautomator: ' + output.strip())
    return ET.fromstring(adb('exec-out', 'cat', '/sdcard/ui.xml'))
def wait_text(label, seconds=45):
    until = time.monotonic() + seconds
    root = ET.Element('empty')
    last_error = None
    while time.monotonic() < until:
        try:
            root = screen()
        except (subprocess.CalledProcessError, ET.ParseError, RuntimeError) as error:
            last_error = error
            time.sleep(1)
            continue
        for node in root.iter('node'):
            if label.casefold() in node.attrib.get('text', '').casefold():
                return node
        time.sleep(1)
    raise AssertionError('Missing UI text: ' + label + '; observed: ' + repr([n.attrib.get('text') for n in root.iter('node') if n.attrib.get('text')]) + '; dump error: ' + repr(last_error))
def tap(node):
    import re
    x1,y1,x2,y2 = map(int,re.findall(r'\d+',node.attrib['bounds']))
    adb('shell','input','tap',str((x1+x2)//2),str((y1+y2)//2))

apks = glob.glob('noisemasker/app/build/outputs/apk/debug/*.apk')
assert len(apks) == 1, apks
apk = apks[0]
package = 'com.universalrp.noisemasker.experimental'
adb('install','-r',apk)
if int(adb('shell', 'getprop', 'ro.build.version.sdk').strip()) >= 33:
    adb('shell','pm','grant',package,'android.permission.POST_NOTIFICATIONS')
adb('shell','pm','grant',package,'android.permission.RECORD_AUDIO')
adb('shell','am','start','-n',package+'/com.universalrp.noisemasker.MainActivity')
tap(wait_text('Start sound'))
wait_text('Stop sound')
service = adb('shell', 'dumpsys', 'activity', 'services', package)
assert 'MaskService' in service, service
adb('shell', 'input', 'keyevent', 'KEYCODE_SLEEP')
time.sleep(2)
service = adb('shell', 'dumpsys', 'activity', 'services', package)
assert 'MaskService' in service, 'service disappeared with screen off'
adb('shell', 'input', 'keyevent', 'KEYCODE_WAKEUP')
adb('shell', 'wm', 'dismiss-keyguard')
wait_text('Stop sound')
tap(wait_text('Stop sound'))
wait_text('Start sound')
# The emulator's virtual microphone may be silent or unavailable. Exercise the
# explicitly started scan and its nonplaying completion/error path, not SPL.
tap(wait_text('Scan room'))
time.sleep(7)
root = screen()
texts = ' '.join(n.attrib.get('text', '') for n in root.iter('node'))
assert any(x in texts for x in ['No clear input', 'Scan stopped', 'Strongest bin']), texts
if 'Scan stopped' not in texts:
    assert '400–600 Hz digital level' in texts, texts
assert not any('Stop sound' in n.attrib.get('text', '') for n in root.iter('node')), texts
# The tone button may sit below the scan on smaller emulator screens.
adb('shell', 'input', 'swipe', '400', '850', '400', '300', '400')
tap(wait_text('Controlled test tone'))
wait_text('Play test tone')
tap(wait_text('Play test tone'))
# Emulator may not expose a built-in speaker; either an active session or a
# clean output-unavailable result is acceptable. No acoustic claim is made.
time.sleep(2)
root = screen()
texts = ' '.join(n.attrib.get('text', '') for n in root.iter('node'))
assert any(x.casefold() in texts.casefold() for x in ['Stop test tone', 'speaker unavailable', 'output unavailable', 'route not confirmed', 'Audio is busy', 'Test tone finished']), texts
adb('shell', 'input', 'keyevent', 'KEYCODE_BACK')
adb('shell', 'input', 'swipe', '400', '850', '400', '300', '400')
tap(wait_text('Experimental 500 Hz cancellation'))
# Explicit start with granted microphone permission; emulator may have no
# usable microphone or speaker, so an orderly error is also acceptable.
tap(wait_text('Start experiment'))
time.sleep(2)
root = screen()
texts = ' '.join(n.attrib.get('text', '') for n in root.iter('node'))
assert any(x.casefold() in texts.casefold() for x in ['Stop experiment', 'Stopped:', 'No clear steady', 'Inconclusive:', 'Finished.', 'Audio is busy']), texts
adb('shell', 'input', 'keyevent', 'KEYCODE_BACK')
adb('shell', 'input', 'swipe', '400', '300', '400', '850', '400')
wait_text('Start sound')
print('PASS: playback, scan, tone, experiment UI and exit; no acoustic or physical route verification')
