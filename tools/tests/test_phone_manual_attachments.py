"""Source guardrails for the manual attachment protocol; not a substitute for device tests."""
import pathlib
import unittest

WIFI = pathlib.Path(__file__).resolve().parents[2] / 'secretmessage/wifi-test/app/src/main/java/com/rpideas/secretmessage/wifitest'

class PhoneManualAttachmentTest(unittest.TestCase):
    def test_opt_in_and_peer_capability_prevent_automatic_downgrade(self):
        settings = (WIFI / 'ChatFeatureSettings.kt').read_text()
        self.assertIn('prefs.getBoolean("auto_download", false)', settings)
        worker = (WIFI / 'AttachmentTransferWorker.kt').read_text()
        self.assertIn('!channel.peerSupportsManual(handle)', worker)
        self.assertIn('!entry.requested && !automaticDownload()', worker)
        self.assertIn('ControlKind.BUSY', worker)
        self.assertIn('fun wakeManual()', worker)
        codec = (WIFI / 'AttachmentSignalCodec.kt').read_text()
        self.assertIn('frame.manifest', codec)
        self.assertIn('REQUEST(14), WITHDRAW(15)', codec)

    def test_ui_exposes_request_and_safe_waiting_cancellation(self):
        panel = (WIFI / 'AttachmentMailboxPanel.kt').read_text()
        self.assertIn('mailbox.requestDownload(peerPin, entry.offer.id)', panel)
        self.assertIn('session.cancelSavedFile(peerPin, item.id)', panel)
        self.assertIn('cannot be recalled', panel)
        mailbox = (WIFI / 'AttachmentMailbox.kt').read_text()
        self.assertIn('storageFactory().offers().request(peerPin, id)', mailbox)
        outbox = (WIFI / 'EncryptedAttachmentOutbox.kt').read_text()
        self.assertIn('fun deletePending(peer: String, id: String)', outbox)
        self.assertIn('if (deliveryTime(item) != null) return@synchronized false', outbox)

if __name__ == '__main__':
    unittest.main()
