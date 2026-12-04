"""Source checks for Unicode upgrade safety; not a substitute for two-device tests."""
from pathlib import Path
import unittest

ROOT = Path(__file__).resolve().parents[2]
K = ROOT / 'secretmessage/wifi-test/app/src/main/java/com/rpideas/secretmessage/wifitest'
P = ROOT / 'secretmessage/product/src/main/java/com/rpideas/secretmessage/preview'

class UnicodeCompatibility(unittest.TestCase):
    def test_old_peers_are_never_sent_unicode_without_capability(self):
        session = (K / 'LanChatSession.kt').read_text()
        app = (K / 'WifiTestApp.kt').read_text()
        self.assertIn('TextCapability.requiresUnicode(payload.content)', session)
        self.assertIn('!mutableUnicodePeer.value) return false', session)
        self.assertIn('mutableUnicodePeer.value = false', session)
        self.assertIn('voiceSignals.handle() != null', session)
        self.assertIn('TextCapability.isAnnouncement(text)', session)
        self.assertIn('!unicodePeer && TextCapability.requiresUnicode', app)

    def test_controls_and_bad_utf8_are_not_displayed(self):
        policy = (P / 'model/PayloadLimits.kt').read_text()
        codec = (K / 'PayloadCodec.kt').read_text()
        self.assertIn('isAllowedText(segment.text)', policy)
        self.assertNotIn('Character.FORMAT.toInt(),', policy)
        self.assertIn('CodingErrorAction.REPORT', codec)

if __name__ == '__main__': unittest.main()
