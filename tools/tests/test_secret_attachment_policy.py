"""Attachment frames must use the verified chat, never relay metadata or ordinary messages."""
from pathlib import Path
import unittest

ROOT = Path(__file__).resolve().parents[2]
JAVA = ROOT / 'secretmessage/wifi-test/app/src/main/java/com/rpideas/secretmessage/wifitest'


class AttachmentPolicyTest(unittest.TestCase):
    def test_verified_channel_open_close_and_routing(self):
        source = (JAVA / 'LanChatSession.kt').read_text()
        self.assertIn('val attachmentSignals = VerifiedAttachmentChannel', source)
        self.assertIn('status.value != MlsSessionStatus.CONNECTED_MLS_VERIFIED', source)
        self.assertIn('attachmentSignals.openVerified(verifiedPeer)', source)
        self.assertGreaterEqual(source.count('attachmentSignals.close()'), 3)
        self.assertIn('attachmentSignals.receive(text)', source)
        self.assertIn('NativeBridge.nativeChatSend(encoded)', source)
        self.assertLess(source.index('attachmentSignals.receive(text)'), source.index('val payload = PayloadCodec.decode(text)'))

    def test_no_file_content_logging_in_transport(self):
        for name in ('AttachmentSignalCodec.kt', 'AttachmentOutbound.kt', 'AttachmentInbound.kt',
                     'AttachmentReceiveGuard.kt', 'VerifiedAttachmentChannel.kt'):
            content = (JAVA / name).read_text()
            self.assertNotIn('android.util.Log', content)
            self.assertNotIn('println(', content)


if __name__ == '__main__':
    unittest.main()
