"""Share entry must be present in the separately branded APK and require user review."""
import unittest
import xml.etree.ElementTree as ET
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
SRC = ROOT / 'secretmessage/wifi-test/app/src/main/java/com/rpideas/secretmessage/wifitest'
A = '{http://schemas.android.com/apk/res/android}'

class PhoneShareTargetTest(unittest.TestCase):
    def test_branded_manifest_resolves_single_supported_content(self):
        root = ET.parse(ROOT / 'secretmessage/phone-to-phone/app/src/main/AndroidManifest.xml').getroot()
        activity = root.find("./application/activity[@" + A + "name='com.rpideas.secretmessage.wifitest.WifiTestActivity']")
        filters = [f for f in activity.findall('intent-filter') if any(x.get(A+'name') == 'android.intent.action.SEND' for x in f.findall('action'))]
        self.assertEqual(len(filters), 1)
        self.assertIn('android.intent.category.DEFAULT', [c.get(A+'name') for c in filters[0].findall('category')])
        self.assertEqual({d.get(A+'mimeType') for d in filters[0].findall('data')}, {'image/*','video/*','audio/*','application/*','text/plain'})
        self.assertFalse(any(x.get(A+'name') == 'android.intent.action.SEND_MULTIPLE' for f in activity.findall('intent-filter') for x in f.findall('action')))

    def test_incoming_share_does_not_send_automatically(self):
        host = (SRC / 'WifiTestActivity.kt').read_text()
        share = host.split('private fun handleShare(',1)[1].split('private fun confirmSharedFile(',1)[0]
        self.assertNotIn('.send(', share)
        self.assertIn('pendingShare = received', share)
        confirmation = host.split('private fun confirmSharedFile(',1)[1].split('private fun addSharedText(',1)[0]
        for required in ('appLock.locked', 'screenForeground', 'session.isSelectedAttachmentPin(pin)', 'session.attachmentPinFor(peer)', 'features.choices.value.files', 'checkUriPermission', 'provider?.applicationInfo?.uid == applicationInfo.uid', 'settings.value.lifetimeSeconds', 'mailbox.enqueueDocument(pin, uri, lifetime)'):
            self.assertIn(required, confirmation)
        screen = (SRC / 'WifiTestApp.kt').read_text()
        self.assertIn('Selected chat: {0}', screen)
        self.assertIn('onConfirmSharedFile(sharePeer', screen)

if __name__ == '__main__': unittest.main()
