"""Source guardrails for the candidate home layout; not a visual or device test."""
from pathlib import Path
import unittest

ROOT = Path(__file__).resolve().parents[2]
K = ROOT / 'secretmessage/wifi-test/app/src/main/java/com/rpideas/secretmessage/wifitest'

class HomeNavigation(unittest.TestCase):
    def test_phone_list_and_invitation_page_use_real_actions(self):
        home = (K / 'MessengerHome.kt').read_text()
        connect = (K / 'ConnectScreen.kt').read_text()
        activity = (K / 'WifiTestActivity.kt').read_text()
        for text in ('onInvitation', 'onOpenSettings', 'contact.deviceId', 'actions.callContact',
                     'Doorbell.Presence.UNKNOWN', 'Online status unavailable', 'tr("Chats")', 'tr("Calls")'):
            self.assertIn(text, home)
        self.assertIn('onVoiceContact(contact.deviceId)', home)
        self.assertIn('the other phone must answer both requests', home)
        self.assertIn('readOnly = true', connect)
        self.assertIn('actions.joinInvite(invite)', connect)
        self.assertIn('override fun joinInvite(invite: String) { join(invite) }', activity)
        self.assertNotIn('Intent.ACTION_VIEW', home)

    def test_in_chat_call_control_uses_lifecycle_safe_owner(self):
        root = (K / 'WifiTestApp.kt').read_text()
        voice = (K / 'VoiceCallPanel.kt').read_text()
        self.assertIn('VoiceCallPanel(session, autoStart = autoStart', root)
        self.assertIn('pendingVoice?.permits(peer', root)
        self.assertIn('session.voiceSignals.handle()?.peerId == peer', root)
        self.assertIn('Lifecycle.Event.ON_PAUSE) pendingVoice = null', root)
        self.assertIn('onAutoStartConsumed()', voice)
        self.assertIn('request(Request.START)', voice)
        self.assertIn('attachments?.let { AttachmentPanel(', root)
        self.assertIn('ChatFeatureControls(', root)
        self.assertIn('VoiceHandshake.Phase.RINGING_IN) showCall = true', voice)
        self.assertIn('Lifecycle.Event.ON_STOP -> stop()', voice)
        self.assertIn('VoiceCallBackgroundService.request', voice)
        self.assertIn('it.setResumed(false); it.setVisible(false)', voice)

if __name__ == '__main__': unittest.main()
