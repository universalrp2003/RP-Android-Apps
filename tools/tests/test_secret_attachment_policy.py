"""Attachment frames must use the verified chat, never relay metadata or ordinary messages."""
from pathlib import Path
import unittest
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[2]
JAVA = ROOT / 'secretmessage/wifi-test/app/src/main/java/com/rpideas/secretmessage/wifitest'


class AttachmentPolicyTest(unittest.TestCase):
    def test_verified_channel_open_close_and_routing(self):
        source = (JAVA / 'LanChatSession.kt').read_text()
        self.assertIn('val attachmentSignals = VerifiedAttachmentChannel', source)
        self.assertIn('status.value != MlsSessionStatus.CONNECTED_MLS_VERIFIED', source)
        self.assertIn('attachmentSignals.openVerified(verifiedPeer)', source)
        self.assertIn('attachmentSignals.close()', source)
        self.assertGreaterEqual(source.count('closeAttachments()'), 4)
        self.assertIn('AttachmentUiController(app, attachmentSignals, handle, enabled = { features.choices.value.files &&', source)
        self.assertIn('VerifiedAttachmentChannel.withBoundSend(::sendAttachmentBound)', source)
        self.assertIn('attachmentSignals.handle() != handle', source)
        self.assertIn('AppSwitches.Action.SEND_MESSAGE', source)
        self.assertIn('attachmentSignals.receive(text)', source)
        self.assertIn('NativeBridge.nativeChatSend(encoded)', source)
        self.assertLess(source.index('attachmentSignals.receive(text)'), source.index('val payload = PayloadCodec.decode(text)'))

    def test_picker_is_user_driven_and_bound_to_original_session(self):
        activity = (JAVA / 'WifiTestActivity.kt').read_text()
        panel = (JAVA / 'AttachmentPanel.kt').read_text()
        controller = (JAVA / 'AttachmentUiController.kt').read_text()
        self.assertIn('ActivityResultContracts.OpenDocument()', activity)
        self.assertIn('ActivityResultContracts.CreateDocument(', activity)
        self.assertGreaterEqual(activity.count('session.attachments.value === owner'), 2)
        self.assertIn('controller.accept()', panel)
        self.assertIn('controller.decline()', panel)
        self.assertIn('owner.save(uri)', activity)
        self.assertIn('uri.scheme != "content"', controller)
        self.assertIn('storage.prepare(', controller)
        self.assertIn('storage.incoming()', controller)
        self.assertNotIn('startActivity(', controller)

    def test_download_export_is_after_consent_and_verified_completion(self):
        panel = (JAVA / 'AttachmentPanel.kt').read_text()
        worker = (JAVA / 'AttachmentTransferWorker.kt').read_text()
        controller = (JAVA / 'AttachmentUiController.kt').read_text()
        downloads = (JAVA / 'AttachmentDownloads.kt').read_text()
        manifest = ET.parse(ROOT / 'secretmessage/wifi-test/app/src/main/AndroidManifest.xml').getroot()
        android = '{http://schemas.android.com/apk/res/android}'
        permissions = [p for p in manifest.findall('uses-permission') if p.get(android+'name') == 'android.permission.WRITE_EXTERNAL_STORAGE']
        self.assertEqual(len(permissions), 1)
        self.assertEqual(permissions[0].get(android+'maxSdkVersion'), '28')
        legacy_read = [p for p in manifest.findall('uses-permission') if p.get(android+'name') == 'android.permission.READ_EXTERNAL_STORAGE']
        self.assertEqual(len(legacy_read), 1)
        self.assertEqual(legacy_read[0].get(android+'maxSdkVersion'), '28')
        # 1.1.0 accepts a transfer automatically while the transfers switch is on (owner request:
        # no per-message permission). The guarantee that must survive that change is unchanged:
        # receiving does NOT write outside the app. Only an explicit Save exports, and it says so.
        self.assertIn('storagePermission.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)', panel)
        self.assertIn('Files stay inside', panel)
        self.assertIn('Saving creates a copy outside this app', panel)
        self.assertIn('onSave(name)', panel)
        # A declined or switched-off transfer must still be able to say no without a rescue path
        # that re-accepts silently.
        self.assertIn('controller.decline()', panel)
        self.assertIn('engine.state.phase == AttachmentTransferEngine.Phase.COMPLETE', worker)
        # 1.2.0 (owner choice): nothing is written to Downloads automatically any more. A completed
        # receive is kept in the encrypted store, and the only way a file becomes readable by other
        # apps is an explicit Save. This is a stricter promise than 1.1.0's, not a looser one.
        self.assertNotIn('lastDownload = saveDownload(app, file, snapshot.name)', controller)
        self.assertIn('private fun keepEncryptedCopy()', controller)
        self.assertIn('fun save(uri: Uri): Boolean', controller)
        self.assertIn('MediaStore.Downloads.IS_PENDING, 1', downloads)
        self.assertIn('MediaStore.Downloads.IS_PENDING, 0', downloads)
        self.assertIn('OsConstants.O_EXCL', downloads)
        self.assertIn('OsConstants.O_NOFOLLOW', downloads)
        self.assertNotIn('startActivity(', downloads)

    def test_no_file_content_logging_in_transport(self):
        for name in ('AttachmentSignalCodec.kt', 'AttachmentOutbound.kt', 'AttachmentInbound.kt',
                     'AttachmentReceiveGuard.kt', 'VerifiedAttachmentChannel.kt'):
            content = (JAVA / name).read_text()
            self.assertNotIn('android.util.Log', content)
            self.assertNotIn('println(', content)


if __name__ == '__main__':
    unittest.main()
