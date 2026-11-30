"""Minimal UI/service smoke on an emulator. Not a listening or safety test."""
import glob, subprocess, time, xml.etree.ElementTree as ET

def adb(*args):
    return subprocess.check_output(['adb', *args], text=True, stderr=subprocess.STDOUT)
def screen():
    adb('shell', 'uiautomator', 'dump', '/sdcard/ui.xml')
    return ET.fromstring(adb('shell', 'cat', '/sdcard/ui.xml'))
def wait_text(label, seconds=20):
    until = time.monotonic() + seconds
    while time.monotonic() < until:
        root = screen()
        for node in root.iter('node'):
            if label.casefold() in node.attrib.get('text', '').casefold():
                return node
        time.sleep(1)
    raise AssertionError('Missing UI text: ' + label + '; observed: ' + repr([n.attrib.get('text') for n in root.iter('node') if n.attrib.get('text')]))
def tap(node):
    import re
    x1,y1,x2,y2 = map(int,re.findall(r'\d+',node.attrib['bounds']))
    adb('shell','input','tap',str((x1+x2)//2),str((y1+y2)//2))

apks = glob.glob('noisemasker/app/build/outputs/apk/debug/*.apk')
assert len(apks) == 1, apks
apk = apks[0]
package = 'com.universalrp.noisemasker.experimental'
adb('install','-r',apk)
adb('shell','pm','grant',package,'android.permission.POST_NOTIFICATIONS')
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
print('PASS: start, screen-off service, stop; no audio or physical route verification')
