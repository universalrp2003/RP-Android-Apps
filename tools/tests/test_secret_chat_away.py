from pathlib import Path
import unittest

ROOT = Path(__file__).resolve().parents[2]
JAVA = ROOT / 'secretmessage/wifi-test/app/src/main/java/com/rpideas/secretmessage/wifitest'

class ChatAwayGuardrails(unittest.TestCase):
    def test_away_uses_application_session_and_rechecks_alarm(self):
        session = (JAVA / 'LanChatSession.kt').read_text()
        alarm = (JAVA / 'ChatAwayAlarm.kt').read_text()
        activity = (JAVA / 'WifiTestActivity.kt').read_text()
        ui = (JAVA / 'WifiTestApp.kt').read_text()
        manifest = (JAVA.parents[4] / 'AndroidManifest.xml').read_text()
        self.assertIn('session.setAppVisible(false)', activity)
        self.assertIn('session.setChatVisible(visible)', ui)
        self.assertIn('VoiceCallHolders.hasOngoingCall(this)', session)
        self.assertIn('AttachmentTransferEngine.Phase.SENDING', session)
        self.assertIn('WifiChat.existing()?.checkChatAway', alarm)
        self.assertIn('android:name="com.rpideas.secretmessage.wifitest.ChatAwayReceiver"', manifest)
        receiver = manifest.split('android:name="com.rpideas.secretmessage.wifitest.ChatAwayReceiver"', 1)[1].split('/>', 1)[0]
        self.assertIn('android:exported="false"', receiver)

    def test_open_chat_ring_requires_explicit_replacement(self):
        rings = (JAVA / 'Rings.kt').read_text()
        session = (JAVA / 'LanChatSession.kt').read_text()
        activity = (JAVA / 'WifiTestActivity.kt').read_text()
        dialog = (JAVA / 'ConnectScreen.kt').read_text()
        self.assertIn('is ConnectionState.Connected -> Decision.SHOW_WHILE_CONNECTED', rings)
        self.assertIn('queuedAnswer = ring', session)
        self.assertIn('End chat and answer', dialog)
        self.assertIn('Rings.pending.value?.let { it.id == id && !it.expired() } == true) return', activity)
