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
        # Chat opens a chat; the phone icon places a call. Tapping the row used to call, which made
        # the other phone ring for a text conversation.
        for text in ('onInvitation', 'onOpenSettings', 'contact.deviceId', 'actions.requestChat',
                     'Doorbell.Presence.UNKNOWN', 'Online status unavailable', 'tr("Chats")', 'tr("Calls")'):
            self.assertIn(text, home)
        self.assertNotIn('actions.callContact', home,
                         "the home list must not place a call when the person asked for a chat")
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
        self.assertIn('attachments?.let', root)
        # Status panel takes no choose callback any more; the file picker is started from the "+".
        self.assertIn('AttachmentPanel(session, it, onSaveAttachment,', root)
        self.assertIn('ComposerPlus(session, attachments, attachmentPin, onChooseAttachment)', root)
        self.assertIn('ChatFeatureControls(', root)
        self.assertIn('VoiceHandshake.Phase.RINGING_IN) showCall = true', voice)
        self.assertIn('Lifecycle.Event.ON_STOP -> stop()', voice)
        self.assertIn('VoiceCallBackgroundService.request', voice)
        self.assertIn('it.setResumed(false); it.setVisible(false)', voice)

if __name__ == '__main__': unittest.main()
