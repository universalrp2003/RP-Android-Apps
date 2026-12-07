"""Source guards for the offline-chat wiring; device tests are still required."""
from pathlib import Path
import unittest

ROOT = Path(__file__).resolve().parents[2]
WIFI = ROOT / 'secretmessage/wifi-test/app/src/main/java/com/rpideas/secretmessage/wifitest'
PRODUCT = ROOT / 'secretmessage/product/src/main/java/com/rpideas/secretmessage/preview'

class OfflineChatSafety(unittest.TestCase):
    def test_chat_opens_before_any_network_request(self):
        activity = (WIFI / 'WifiTestActivity.kt').read_text()
        block = activity.split('override fun requestChat(deviceId: String)', 1)[1].split('override fun explainMissingDoorbell', 1)[0]
        self.assertIn('session.openAwayChat(contact)', block)
        self.assertNotIn('Doorbell.presence(', block)
        session = (WIFI / 'LanChatSession.kt').read_text()
        block = session.split('fun openAwayChat(contact: Contact)', 1)[1].split('fun connectAwayChat()', 1)[0]
        self.assertLess(block.index('ConnectionState.Connected('), block.index('Doorbell.presence(inbox)'))
        self.assertIn('scope.launch', block)
        self.assertNotIn('if (contact.card == null) return', block)

    def test_queue_requires_storage_and_bound_verified_peer(self):
        view = (PRODUCT / 'chat/ChatViewModel.kt').read_text()
        send = view.split('private fun dispatchSend(content: MessageContent)', 1)[1].split('fun flushQueuedForPeer', 1)[0]
        self.assertIn('if (!persist())', send)
        self.assertIn('mutableMessages.value = previousMessages', send)
        self.assertLess(send.index('if (!persist())'), send.index('sendOnce('))
        flush = view.split('fun flushQueuedForPeer(deviceId: String)', 1)[1].split('private fun handleIncoming', 1)[0]
        self.assertIn('peerDeviceIdFor(key) != deviceId', flush)
        self.assertIn('sendQueuedMessage(payload, deviceId)', flush)
        self.assertIn('textSendMutex.withLock', flush)
        self.assertIn('sendMlsApplicationMessageToPinnedPeer(payload, pin)', flush)
        self.assertIn('message.peerPin == null || !transport.isCurrentPeer(message.peerPin)', flush)
        session = (WIFI / 'LanChatSession.kt').read_text()
        self.assertIn('verifiedPeer.substringBefore(\' \') != expected', session)
        bound = session.split('override suspend fun sendMlsApplicationMessageToPeer', 1)[1].split('override fun setIncomingPayloadListener', 1)[0]
        self.assertIn('synchronized(lock)', bound)
        self.assertIn('voiceSignals.handle()?.peerId != deviceId', bound)
        self.assertIn('NativeBridge.nativeChatSend(text)', bound)

    def test_receipts_are_withheld_on_failed_save_and_unreadable_history_is_protected(self):
        view = (PRODUCT / 'chat/ChatViewModel.kt').read_text()
        commit = view.split('private fun commit(transition: ChatTransition)', 1)[1].split('private fun sendOnce(', 1)[0]
        self.assertLess(commit.index('if (!persist())'), commit.index('sendOnce('))
        failure = commit.split('if (!persist())', 1)[1].split('val target =', 1)[0]
        self.assertIn('mutableMessages.value = previousMessages', failure)
        self.assertIn('firstStoredAt.putAll(previousTimestamps)', failure)
        self.assertIn('return false', failure)
        sender = view.split('private fun sendOnce(', 1)[1].split('private fun updateSettings', 1)[0]
        self.assertIn('if (requireQueuedMessagePeer)', sender)
        self.assertIn('sendMlsApplicationMessageToPinnedPeer(payload, pin)', sender)
        opening = view.split('fun openConversation(deviceId: String)', 1)[1].split('private fun persist()', 1)[0]
        unreadable = opening.split('ConversationLoadResult.Unreadable ->', 1)[1].split('is ConversationLoadResult.Loaded', 1)[0]
        self.assertIn('persistSuspended = true', unreadable)
        self.assertIn('return', unreadable)
        store = (WIFI / 'EncryptedConversationStore.kt').read_text()
        self.assertIn('store.conversationExists(key)', store)
        self.assertIn('ConversationLoadResult.Unreadable', store)

    def test_disconnect_reconnect_waits_for_native_teardown_and_old_polls_are_guarded(self):
        session = (WIFI / 'LanChatSession.kt').read_text()
        event = session.split('            "ENDED" -> {', 1)[1].split('            else -> Unit', 1)[0]
        self.assertIn('SessionText.shouldReconnect(', event)
        self.assertIn('report.chatEnded(rest)', event)
        self.assertNotIn('finish(', event)
        worker = session.split('thread(name = "secretmessage-wifi-chat")', 1)[1].split('scope.launch', 1)[0]
        self.assertIn('finish(result)', worker)
        finish = session.split('private fun finish(result: String)', 1)[1].split('private fun shownResult', 1)[0]
        self.assertLess(finish.index('ChatConnectionService.stop(app)'), finish.index('running.set(false)'))
        self.assertGreater(finish.index('startAwayPolling(resumeWaiting)'), finish.index('running.set(false)'))
        self.assertIn('sessionGeneration != generation', session)
        self.assertIn('generation == awayPollGeneration', session)
        self.assertIn('awayPoll?.cancel(); awayPoll = null; awayPollGeneration++', session)

    def test_resume_capability_is_advertised_only_with_a_durable_inbox(self):
        session = (WIFI / 'LanChatSession.kt').read_text()
        channel = (WIFI / 'VerifiedAttachmentChannel.kt').read_text()
        self.assertIn('attachmentSignals.receiveCapability(attachmentSignals.handle(), text)', session)
        self.assertIn('attachmentSignals.announceResume(attachmentHandle)', session)
        opening = session.split('            "OPEN" -> {', 1)[1].split('            "RECEIVED" -> {', 1)[0]
        self.assertIn('if (durableController != null && attachmentHandle != null)', opening)
        self.assertIn('mutableAttachments.value !== durableController', opening)
        self.assertLess(opening.index('mutableAttachments.value = attachmentHandle?.let'), opening.index('attachmentSignals.announceResume(attachmentHandle)'))
        self.assertIn('handle != null && handle == current', channel)
        self.assertIn('current = null; listener = null; remoteResume = false', channel)
        controller = (WIFI / 'AttachmentUiController.kt').read_text()
        self.assertIn('queuedOutbox = { AndroidAttachmentQueueStorage.open(app).outbox() }', controller)
        self.assertIn('mutableAttachments.value?.worker?.wakeOutbox()', session)

    def test_picker_snapshots_to_the_pin_captured_before_launch(self):
        app = (WIFI / 'WifiTestApp.kt').read_text()
        activity = (WIFI / 'WifiTestActivity.kt').read_text()
        queue = (WIFI / 'OfflineAttachmentQueue.kt').read_text()
        self.assertIn('attachmentPeer?.let(session::attachmentPinFor)', app)
        self.assertIn('ComposerPlus(session, attachments, attachmentPin, onChooseAttachment)', app)
        self.assertIn('choosingPin = pin', activity)
        self.assertIn('outState.putString("attachment-picker-pin", choosingPin)', activity)
        self.assertIn("session.attachmentPinFor(pin.substringBefore(' ')) != pin", activity)
        self.assertIn('mailbox.enqueueDocument(pin, uri, lifetime)', activity)
        self.assertIn('is OfflineAttachmentQueue.Result.Failed -> result.reason', activity)
        self.assertIn('outbox.enqueue(peerPin, name, mime, false, source, lifetimeSeconds)', queue)

    def test_offline_voice_is_owned_by_pin_and_kept_until_snapshot_commit(self):
        plus = (WIFI / 'ComposerPlus.kt').read_text()
        panel = (WIFI / 'OfflineVoiceNotePanel.kt').read_text()
        owner = (WIFI / 'OfflineVoiceDraft.kt').read_text()
        drafts = (WIFI / 'OfflineVoiceDrafts.kt').read_text()
        self.assertIn('OfflineVoiceNotePanel(session, peerPin)', plus)
        self.assertIn('session.isSelectedAttachmentPin(peerPin)', panel)
        self.assertIn('Lifecycle.Event.ON_PAUSE) owner.interruptRecording()', panel)
        self.assertIn('if (inFlight != null) return false', owner)
        self.assertIn('if (saved && capture.discardReady(draft))', owner)
        self.assertIn('mailbox.enqueueVoice(pin, file, lifetime)', drafts)
        self.assertIn('if (result is OfflineAttachmentQueue.Result.Saved)', (WIFI / 'AttachmentMailbox.kt').read_text())

    def test_unicode_can_be_queued_before_capabilities_are_known(self):
        app = (WIFI / 'WifiTestApp.kt').read_text()
        self.assertIn('sessionStatus == MlsSessionStatus.CONNECTED_MLS_VERIFIED && !unicodePeer', app)
        session = (WIFI / 'LanChatSession.kt').read_text()
        announcement = session.split('if (TextCapability.isAnnouncement(text))', 1)[1].split('if (voiceSignals.receive(text)', 1)[0]
        self.assertIn('onVerified?.invoke(it)', announcement)

if __name__ == '__main__':
    unittest.main()

class DeletionPeerBindingTest(unittest.TestCase):
    def test_every_deletion_and_confirmation_uses_its_captured_peer(self):
        text = (PRODUCT / 'chat' / 'ChatViewModel.kt').read_text(encoding='utf-8')
        for method, end in [('private suspend fun applyRemoteDeletion', '/** Erases a stored voice'),
                            ('private suspend fun deliverDeletion', '/**\n     * Deliver anything')]:
            body = text.split(method, 1)[1].split(end, 1)[0]
            self.assertIn('transport.sendMlsApplicationMessageToPinnedPeer(', body)
            self.assertNotIn('transport.sendMlsApplicationMessage(', body)

    def test_deletion_retries_use_the_serialized_peer_bound_sender(self):
        text = (PRODUCT / 'chat' / 'ChatViewModel.kt').read_text(encoding='utf-8')
        retry = text.split('private fun retryPendingDeletions()', 1)[1].split('private fun reloadJournal()', 1)[0]
        self.assertIn('deliverDeletion(peer, entry.messageId, entry.assetKeys)', retry)
        self.assertIn('textSendMutex.withLock', text)

    def test_away_inbox_and_purge_require_the_complete_current_pin(self):
        session = (WIFI / 'LanChatSession.kt').read_text(encoding='utf-8')
        inbox = (WIFI / 'AwayInbox.kt').read_text(encoding='utf-8')
        sweep = (WIFI / 'AwayInboxSweeper.kt').read_text(encoding='utf-8')
        model = (PRODUCT / 'chat' / 'ChatViewModel.kt').read_text(encoding='utf-8')
        self.assertIn('peerPin != "${handle.peerId} ${handle.peerKey}"', session)
        self.assertIn('it.fromPeerPin == peerPin', inbox)
        self.assertIn('OutboundPurge.dispatch(entry.fromPeerPin', sweep)
        self.assertIn('!transport.isCurrentPeer(peerPin)', model)

class DurableReceiveReadinessTest(unittest.TestCase):
    def test_durable_receiver_requires_explicit_consent(self):
        session = (WIFI / 'LanChatSession.kt').read_text(encoding='utf-8')
        opening = session.split('mutableAttachments.value = attachmentHandle?.let', 1)[1].split('awayPeer = null', 1)[0]
        self.assertIn('durableReceiverFactory =', opening)
        self.assertIn('AndroidAttachmentQueueStorage.open(app).receiver(handle)', opening)
        worker = (WIFI / 'AttachmentTransferWorker.kt').read_text(encoding='utf-8')
        self.assertIn('frame.durable && autoDurableTarget == null && beforeReceipt == null', worker)
        self.assertIn('autoAcceptDurable = false', (WIFI / 'AttachmentUiController.kt').read_text(encoding='utf-8'))
        panel = (WIFI / 'AttachmentPanel.kt').read_text(encoding='utf-8')
        self.assertIn('controller.acceptDurable(snapshot.transferId)', panel)
