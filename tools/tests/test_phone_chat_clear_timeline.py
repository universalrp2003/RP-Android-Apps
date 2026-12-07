"""Surface-level guards for the explicit, peer-scoped clear and mixed timeline."""
from pathlib import Path
import unittest

ROOT = Path(__file__).resolve().parents[2]
WIFI = ROOT / 'secretmessage/wifi-test/app/src/main/java/com/rpideas/secretmessage/wifitest'
PRODUCT = ROOT / 'secretmessage/product/src/main/java/com/rpideas/secretmessage/preview'


class PhoneChatClearTimelineTest(unittest.TestCase):
    def test_mixed_timeline_uses_individual_lazy_rows_and_scrolls_on_new_keys(self):
        timeline = (PRODUCT / 'ui/ChatTimeline.kt').read_text()
        screen = (PRODUCT / 'ui/ChatScreen.kt').read_text()
        app = (WIFI / 'WifiTestApp.kt').read_text()
        self.assertIn('.sortedBy { it.time }', timeline)
        self.assertIn('items(timeline, key = { it.key })', screen)
        self.assertIn('LaunchedEffect(timeline.map { it.key }', screen)
        self.assertIn('AttachmentChatItems(session, session.attachmentMailbox, attachmentPin, item.key)', app)
        self.assertNotIn('inlineItemVisible = voiceBubble.visible || inlineAttachments', app)

    def test_clear_requires_confirmation_and_does_not_promise_remote_file_deletion(self):
        app = (WIFI / 'WifiTestApp.kt').read_text()
        self.assertIn('Clear this chat?', app)
        self.assertIn('session.isSelectedAttachmentPin(pin)', app)
        self.assertIn('viewModel.deleteAllMessages(key)', app)
        self.assertIn('session.clearAttachmentsForPeer(pin)', app)
        self.assertIn('in-flight items can still arrive', app)
        self.assertIn('exported copies are not deleted', app)
        self.assertIn('some files could not be cleared', app)
        self.assertIn('Delete this file here?', (WIFI / 'AttachmentMailboxPanel.kt').read_text())

    def test_clear_fences_capture_and_transfer_before_peer_scoped_storage(self):
        session = (WIFI / 'LanChatSession.kt').read_text().split('fun clearAttachmentsForPeer', 1)[1].split('fun attachmentPinFor', 1)[0]
        self.assertLess(session.index('setFilesEnabled(false)'), session.index('pauseCaptures(peerPin)'))
        self.assertLess(session.index('pauseCaptures(peerPin)'), session.index('clearPeer(peerPin'))
        self.assertIn('controller.quiesceForClear', session)
        self.assertIn('offlineVoiceDrafts.forPeer(peerPin).cancel()', session)
        store = (WIFI / 'EncryptedAttachmentCheckpoint.kt').read_text().split('fun deletePeer(', 1)[1].split('fun openCompleted(', 1)[0]
        self.assertIn('readMetadata(folder, key, folder.name)', store)
        self.assertIn('OPEN_APPENDERS', store)
        view = (PRODUCT / 'chat/ChatViewModel.kt').read_text().split('fun deleteAllMessages(', 1)[1].split('private suspend fun applyRemoteDeletion', 1)[0]
        self.assertLess(view.index('store.save(next)'), view.index('mutableMessages.value = emptyList()'))
        self.assertIn('store.save(previous)', view)


if __name__ == '__main__':
    unittest.main()
