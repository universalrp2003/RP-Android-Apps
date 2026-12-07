"""Source-bound guardrails; emulator and physical-device tests remain necessary."""
import pathlib
import unittest

ROOT = pathlib.Path(__file__).resolve().parents[2]
WIFI = ROOT / 'secretmessage/wifi-test/app/src/main/java/com/rpideas/secretmessage/wifitest'

class PhoneNetworkAndAttachmentChatTest(unittest.TestCase):
    def test_handover_invalidates_only_verified_current_session_without_restarting_media(self):
        session = (WIFI / 'LanChatSession.kt').read_text()
        restart = session.split('private fun networkChanged()', 1)[1].split('fun startInternetHost()', 1)[0]
        for guard in ('sessionGeneration != generation', '!running.get()', 'stopRequested',
                      'CONNECTED_MLS_VERIFIED', 'contacts.find(device) == null',
                      'AppSwitches.Action.START_CHAT'):
            self.assertIn(guard, restart)
        for action in ('awayPeer = device', 'connectionWanted = true', 'voiceSignals.close()',
                       'videoSignals.close()', 'closeAttachments()', 'NativeBridge.nativeChatEnd()'):
            self.assertIn(action, restart)
        self.assertNotIn('VideoMediaPeer.start', restart)
        self.assertNotIn('VoiceMediaPeer.start', restart)
        self.assertNotIn('running.set(false)', restart)

    def test_delivered_copy_is_recorded_not_deleted_and_displayed_in_chat(self):
        worker = (WIFI / 'AttachmentTransferWorker.kt').read_text()
        self.assertIn('queueStore?.markDelivered(peerPin, state.transferId)', worker)
        outbox = (WIFI / 'EncryptedAttachmentOutbox.kt').read_text()
        self.assertIn('writeRecord(output, id, "delivered", 0, plain)', outbox)
        self.assertIn('fun sweepSent(at: Long)', outbox)
        app = (WIFI / 'WifiTestApp.kt').read_text()
        self.assertIn('AttachmentChatItems(session, session.attachmentMailbox, attachmentPin, item.key)', app)
        self.assertIn('inlineItems = inlineAttachments', app)
        controller = (WIFI / 'AttachmentUiController.kt').read_text()
        self.assertIn('autoAcceptDurable = true', controller)
