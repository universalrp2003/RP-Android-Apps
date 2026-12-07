package com.rpideas.secretmessage.wifitest

import android.app.Application
import android.content.Context
import android.content.ContextWrapper
import androidx.lifecycle.viewModelScope
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.rpideas.secretmessage.preview.chat.ChatViewModel
import com.rpideas.secretmessage.preview.chat.ConversationLoadResult
import com.rpideas.secretmessage.preview.chat.ConversationStore
import com.rpideas.secretmessage.preview.chat.DeletionJournalStore
import com.rpideas.secretmessage.preview.chat.DeletionJournalLoadResult
import com.rpideas.secretmessage.preview.chat.PendingDeletion
import com.rpideas.secretmessage.preview.model.DecryptedChatPayload
import com.rpideas.secretmessage.preview.model.InlineSegment
import com.rpideas.secretmessage.preview.model.MessageContent
import com.rpideas.secretmessage.preview.store.ConversationCodec
import com.rpideas.secretmessage.preview.store.MessageStoreFormat
import com.rpideas.secretmessage.preview.transport.MlsSessionStatus
import com.rpideas.secretmessage.preview.transport.SecretMessageMlsTransport
import java.io.File
import java.util.UUID
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** Android integration for the actual ViewModel; no network or physical second phone. */
@RunWith(AndroidJUnit4::class)
class OfflineTextPersistenceNativeTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val app get() = instrumentation.targetContext.applicationContext as Application
    private val text = MessageContent(inlineSegments = listOf(InlineSegment.EnglishText("hello")))
    private val incoming = DecryptedChatPayload.ChatMessagePayload("m-1", 86400, text, 86400L)

    private class Store : ConversationStore {
        var failWrites = false
        var unreadable = false
        var returnSaved = false
        var saved = emptyList<ConversationCodec.StoredMessage>()
        override fun keyFor(deviceId: String) = deviceId
        override fun load(key: String): List<ConversationCodec.StoredMessage>? = null
        override fun loadResult(key: String): ConversationLoadResult =
            if (unreadable) ConversationLoadResult.Unreadable
            else if (returnSaved) ConversationLoadResult.Loaded(saved) else ConversationLoadResult.Missing
        override fun save(key: String, messages: List<ConversationCodec.StoredMessage>): Boolean {
            if (failWrites) return false
            saved = messages.toList()
            return true
        }
        override fun deleteConversation(key: String) = true
        override fun isExpired(stored: ConversationCodec.StoredMessage) = false
        override fun nowWallClockMillis() = 1_000_000L
    }

    private class Journal : DeletionJournalStore {
        var unreadable = false
        var failWrites = false
        var failOnSave = -1
        var saveCalls = 0
        var entries = emptyList<PendingDeletion>()
        override fun load(): List<PendingDeletion> = entries
        override fun loadResult(): DeletionJournalLoadResult =
            if (unreadable) DeletionJournalLoadResult.Unreadable else DeletionJournalLoadResult.Loaded(entries)
        override fun save(entries: List<PendingDeletion>): Boolean {
            saveCalls++
            if (failWrites || saveCalls == failOnSave) return false
            this.entries = entries.toList()
            return true
        }
        override fun nowWallClockMillis() = 1_000_000L
    }

    private class Transport(private val store: Store) : SecretMessageMlsTransport {
        override val sessionStatus = MutableStateFlow(MlsSessionStatus.DISCONNECTED)
        override val statusDescription = MutableStateFlow("")
        lateinit var listener: (String, DecryptedChatPayload) -> Unit
        lateinit var replayListener: (String, DecryptedChatPayload.ChatMessagePayload, Long, (Boolean) -> Unit) -> Unit
        val sent = mutableListOf<DecryptedChatPayload>()
        var receiptHadSavedMessage = false
        var deletionHadSavedRemoval = false
        var textGate: CompletableDeferred<Unit>? = null
        var textStarted = 0
        var currentPeerPin = "peer key"
        override suspend fun sendMlsApplicationMessage(payload: DecryptedChatPayload): Boolean {
            throw AssertionError("Saved conversation must use peer-bound transport")
        }
        override suspend fun sendMlsApplicationMessageToPeer(payload: DecryptedChatPayload, deviceId: String): Boolean {
            assertEquals("peer", deviceId)
            if (payload is DecryptedChatPayload.ChatMessagePayload) {
                textStarted++
                textGate?.await()
            }
            if (payload is DecryptedChatPayload.DeliveryAck) receiptHadSavedMessage = store.saved.any { it.message.id == payload.messageId }
            if (payload is DecryptedChatPayload.DeleteEverywhere && !payload.confirmed)
                deletionHadSavedRemoval = store.saved.none { it.message.id == payload.messageId }
            sent.add(payload)
            return true
        }
        override suspend fun sendMlsApplicationMessageToPinnedPeer(payload: DecryptedChatPayload, peerPin: String): Boolean =
            if (peerPin == currentPeerPin) sendMlsApplicationMessageToPeer(payload, peerPin.substringBefore(' ')) else false
        override fun isCurrentPeer(peerPin: String) = peerPin == currentPeerPin
        override fun setIncomingPayloadListener(listener: (String, DecryptedChatPayload) -> Unit) { this.listener = listener }
        override fun setIncomingReplayListener(listener: (String, DecryptedChatPayload.ChatMessagePayload, Long, (Boolean) -> Unit) -> Unit) { this.replayListener = listener }
        override fun closeSession() = Unit
    }

    @Test fun incomingFromAnotherPeerCannotChangeTheOpenConversation() {
        val store = Store()
        val transport = Transport(store)
        var view: ChatViewModel? = null
        try {
            instrumentation.runOnMainSync {
                val current = ChatViewModel(app, transport)
                view = current
                current.conversationStore = store
                current.peerLookup = { it }
                current.setChatSoundEnabled(false)
                current.openConversation("peer")
                transport.listener("other-peer", incoming)
            }
            instrumentation.waitForIdleSync()
            instrumentation.runOnMainSync {
                assertTrue(checkNotNull(view).messages.value.isEmpty())
                assertTrue(store.saved.isEmpty())
                assertTrue(transport.sent.isEmpty())
            }
        } finally {
            instrumentation.runOnMainSync { view?.viewModelScope?.cancel() }
        }
    }

    @Test fun incomingFromAnOldKeyCannotChangeTheCurrentConversation() {
        val store = Store()
        val transport = Transport(store)
        var view: ChatViewModel? = null
        try {
            instrumentation.runOnMainSync {
                val current = ChatViewModel(app, transport)
                view = current; current.conversationStore = store; current.peerLookup = { it }
                current.setChatSoundEnabled(false); current.openConversation("peer")
                transport.currentPeerPin = "peer new-key"
                transport.listener("peer old-key", incoming)
            }
            instrumentation.waitForIdleSync()
            instrumentation.runOnMainSync {
                assertTrue(checkNotNull(view).messages.value.isEmpty())
                assertTrue(store.saved.isEmpty())
                assertTrue(transport.sent.isEmpty())
            }
        } finally { instrumentation.runOnMainSync { view?.viewModelScope?.cancel() } }
    }

    @Test fun failedSaveWithholdsReceiptAndRetryOnlyAcknowledgesAfterSaving() {
        val store = Store().apply { failWrites = true }
        val transport = Transport(store)
        var view: ChatViewModel? = null
        try {
            instrumentation.runOnMainSync {
                val current = ChatViewModel(app, transport)
                view = current
                current.conversationStore = store
                current.peerLookup = { it }
                current.setChatSoundEnabled(false)
                current.openConversation("peer")
                transport.listener("peer key", incoming)
            }
            instrumentation.waitForIdleSync()
            instrumentation.runOnMainSync {
                assertTrue(checkNotNull(view).messages.value.isEmpty())
                assertTrue(transport.sent.isEmpty())
                store.failWrites = false
                transport.listener("peer key", incoming)
            }
            instrumentation.waitForIdleSync()
            instrumentation.runOnMainSync {
                assertEquals(1, checkNotNull(view).messages.value.size)
                assertEquals(listOf(DecryptedChatPayload.DeliveryAck("m-1")), transport.sent)
                assertTrue(transport.receiptHadSavedMessage)
                transport.listener("peer key", incoming)
            }
            instrumentation.waitForIdleSync()
            instrumentation.runOnMainSync {
                assertEquals(1, checkNotNull(view).messages.value.size)
                assertEquals(2, transport.sent.size)
                assertTrue(transport.receiptHadSavedMessage)
            }
        } finally {
            instrumentation.runOnMainSync { view?.viewModelScope?.cancel() }
        }
    }

    @Test fun replayIsOnlyAcknowledgedAfterSavingAndNeverForExpiredOrChangedPeer() {
        val store = Store().apply { failWrites = true }
        val transport = Transport(store)
        var view: ChatViewModel? = null
        val results = mutableListOf<Boolean>()
        try {
            instrumentation.runOnMainSync {
                val current = ChatViewModel(app, transport)
                view = current; current.conversationStore = store; current.peerLookup = { it }
                current.setChatSoundEnabled(false); current.openConversation("peer")
                val deadline = android.os.SystemClock.elapsedRealtime() + 60_000
                transport.replayListener("peer key", incoming, deadline) { results.add(it) }
            }
            instrumentation.waitForIdleSync()
            instrumentation.runOnMainSync {
                assertEquals(listOf(false), results)
                assertTrue(store.saved.isEmpty()); assertTrue(transport.sent.isEmpty())
                store.failWrites = false
                transport.replayListener("peer key", incoming, 0L) { results.add(it) }
                transport.currentPeerPin = "peer other-key"
                transport.replayListener("peer key", incoming, android.os.SystemClock.elapsedRealtime() + 60_000) { results.add(it) }
            }
            instrumentation.waitForIdleSync()
            instrumentation.runOnMainSync {
                assertEquals(listOf(false, false, false), results)
                assertTrue(store.saved.isEmpty()); assertTrue(transport.sent.isEmpty())
                transport.currentPeerPin = "peer key"
                transport.replayListener("peer key", incoming, android.os.SystemClock.elapsedRealtime() + 60_000) { results.add(it) }
            }
            instrumentation.waitForIdleSync()
            instrumentation.runOnMainSync {
                assertEquals(listOf(false, false, false, true), results)
                assertEquals("m-1", store.saved.single().message.id)
                assertTrue(transport.receiptHadSavedMessage)
                val conflict = incoming.copy(content = MessageContent(inlineSegments = listOf(InlineSegment.EnglishText("different"))))
                transport.replayListener("peer key", conflict, android.os.SystemClock.elapsedRealtime() + 60_000) { results.add(it) }
            }
            instrumentation.waitForIdleSync()
            instrumentation.runOnMainSync {
                assertEquals(listOf(false, false, false, true, false), results)
                assertEquals(text, store.saved.single().message.content)
            }
        } finally { instrumentation.runOnMainSync { view?.viewModelScope?.cancel() } }
    }

    @Test fun unreadSavedMessageSurvivesPrematurePeerExpiryAndReopen() {
        val store = Store()
        val transport = Transport(store)
        var view: ChatViewModel? = null
        val result = mutableListOf<Boolean>()
        try {
            instrumentation.runOnMainSync {
                val current = ChatViewModel(app, transport)
                view = current; current.conversationStore = store; current.peerLookup = { it }
                current.setChatSoundEnabled(false); current.openConversation("peer")
                // The chat is not visible: replay persists before acknowledging.
                transport.replayListener("peer key", incoming, android.os.SystemClock.elapsedRealtime() + 86_400_000L) { result.add(it) }
            }
            instrumentation.waitForIdleSync()
            instrumentation.runOnMainSync {
                assertEquals(listOf(true), result)
                assertTrue(transport.receiptHadSavedMessage)
                transport.listener("peer key", DecryptedChatPayload.PurgeNowSync("m-1"))
            }
            instrumentation.waitForIdleSync()
            instrumentation.runOnMainSync {
                assertEquals("m-1", checkNotNull(view).messages.value.single().id)
                assertEquals("m-1", store.saved.single().message.id)
                store.returnSaved = true
                checkNotNull(view).openConversation("peer")
                assertEquals("m-1", checkNotNull(view).messages.value.single().id)
            }
        } finally { instrumentation.runOnMainSync { view?.viewModelScope?.cancel() } }
    }

    @Test fun unreadableHistoryCannotBeOverwrittenOrAcknowledged() {
        val store = Store().apply { unreadable = true }
        val transport = Transport(store)
        var view: ChatViewModel? = null
        try {
            instrumentation.runOnMainSync {
                val current = ChatViewModel(app, transport)
                view = current
                current.conversationStore = store
                current.peerLookup = { it }
                current.peerPinLookup = { "$it key" }
                current.openConversation("peer")
                current.typeText("keep this draft")
                assertFalse(current.sendComposedMessage())
                assertFalse(current.composer.value.isEmpty())
                transport.listener("peer key", incoming)
            }
            instrumentation.waitForIdleSync()
            instrumentation.runOnMainSync {
                assertTrue(store.saved.isEmpty())
                assertTrue(transport.sent.isEmpty())
                assertTrue(checkNotNull(view).messages.value.isEmpty())
                assertNotNull(checkNotNull(view).removalNotice.value)
            }
        } finally {
            instrumentation.runOnMainSync { view?.viewModelScope?.cancel() }
        }
    }

    @Test fun remoteDeletionWaitsForSavedRemovalAndAssetErasure() {
        val store = Store()
        val transport = Transport(store)
        var view: ChatViewModel? = null
        val deletion = DecryptedChatPayload.DeleteEverywhere("m-1", listOf("asset1"))
        try {
            instrumentation.runOnMainSync {
                val current = ChatViewModel(app, transport)
                view = current; current.conversationStore = store; current.peerLookup = { it }
                current.setChatSoundEnabled(false); current.openConversation("peer")
                transport.listener("peer key", incoming)
            }
            instrumentation.waitForIdleSync()
            instrumentation.runOnMainSync {
                assertEquals(1, checkNotNull(view).messages.value.size)
                transport.sent.clear()
                store.failWrites = true
                transport.listener("peer key", deletion)
            }
            instrumentation.waitForIdleSync()
            instrumentation.runOnMainSync {
                assertEquals(1, checkNotNull(view).messages.value.size)
                assertTrue(transport.sent.isEmpty())
                store.failWrites = false
                checkNotNull(view).attachmentEraser = { false }
                transport.listener("peer key", deletion)
            }
            instrumentation.waitForIdleSync()
            instrumentation.runOnMainSync {
                assertTrue(checkNotNull(view).messages.value.isEmpty())
                assertEquals("🗑 removed by them", checkNotNull(view).removalNotice.value)
                assertTrue(transport.sent.isEmpty())
                checkNotNull(view).attachmentEraser = { true }
                transport.listener("peer key", deletion)
            }
            instrumentation.waitForIdleSync()
            instrumentation.runOnMainSync {
                assertEquals(listOf(DecryptedChatPayload.DeleteEverywhere("m-1", emptyList(), true)), transport.sent)
            }
        } finally { instrumentation.runOnMainSync { view?.viewModelScope?.cancel() } }
    }

    @Test fun failedLocalDeleteLeavesTheMessageSavedAndVisible() {
        val store = Store()
        val transport = Transport(store)
        val journal = Journal()
        var view: ChatViewModel? = null
        try {
            instrumentation.runOnMainSync {
                val current = ChatViewModel(app, transport)
                view = current; current.conversationStore = store; current.peerLookup = { it }; current.peerPinLookup = { "$it key" }; current.deletionJournal = journal
                current.setChatSoundEnabled(false); current.openConversation("peer")
                transport.listener("peer key", incoming)
            }
            instrumentation.waitForIdleSync()
            instrumentation.runOnMainSync {
                transport.sent.clear(); store.failWrites = true
                assertFalse(checkNotNull(view).deleteMessage("m-1"))
                assertEquals(1, checkNotNull(view).messages.value.size)
                assertEquals(1, store.saved.size)
                assertTrue(journal.entries.isEmpty())
                assertTrue(transport.sent.isEmpty())
            }
        } finally { instrumentation.runOnMainSync { view?.viewModelScope?.cancel() } }
    }

    @Test fun failedJournalWriteDoesNotRemoveOrSendTheMessage() {
        val store = Store()
        val transport = Transport(store)
        val journal = Journal()
        var view: ChatViewModel? = null
        try {
            instrumentation.runOnMainSync {
                val current = ChatViewModel(app, transport)
                view = current; current.conversationStore = store; current.peerLookup = { it }
                current.peerPinLookup = { "$it key" }; current.deletionJournal = journal; current.setChatSoundEnabled(false); current.openConversation("peer")
                transport.listener("peer key", incoming)
            }
            instrumentation.waitForIdleSync()
            instrumentation.runOnMainSync {
                transport.sent.clear(); journal.failWrites = true
                assertFalse(checkNotNull(view).deleteMessage("m-1"))
                assertEquals(1, checkNotNull(view).messages.value.size)
                assertEquals(1, store.saved.size)
                assertTrue(journal.entries.isEmpty())
                assertTrue(transport.sent.isEmpty())
            }
        } finally { instrumentation.runOnMainSync { view?.viewModelScope?.cancel() } }
    }

    @Test fun failedRollbackKeepsIntentAndBlocksSendingUntilLocalRecovery() {
        val store = Store()
        val transport = Transport(store)
        val journal = Journal().apply { failOnSave = 2 }
        var view: ChatViewModel? = null
        try {
            instrumentation.runOnMainSync {
                val current = ChatViewModel(app, transport)
                view = current; current.conversationStore = store; current.peerLookup = { it }
                current.peerPinLookup = { "$it key" }; current.deletionJournal = journal; current.setChatSoundEnabled(false); current.openConversation("peer")
                transport.listener("peer key", incoming)
            }
            instrumentation.waitForIdleSync()
            instrumentation.runOnMainSync {
                transport.sent.clear(); store.failWrites = true
                val current = checkNotNull(view)
                assertFalse(current.deleteMessage("m-1"))
                assertEquals(1, journal.entries.size)
                assertEquals(1, store.saved.size)
                assertTrue(current.removalNotice.value.orEmpty().contains("storage recovery"))
                current.syncPendingDeletions()
                assertTrue(transport.sent.isEmpty())
                store.failWrites = false; store.returnSaved = true
                current.openConversation("peer")
            }
            instrumentation.waitForIdleSync()
            instrumentation.runOnMainSync {
                assertTrue(store.saved.isEmpty())
                assertTrue(transport.deletionHadSavedRemoval)
                assertTrue(transport.sent.any { it is DecryptedChatPayload.DeleteEverywhere })
            }
        } finally { instrumentation.runOnMainSync { view?.viewModelScope?.cancel() } }
    }

    @Test fun writeAheadDeletionIsLoadedAfterInjectionAndRecoveredBeforeSending() {
        val store = Store()
        val transport = Transport(store)
        val journal = Journal()
        var first: ChatViewModel? = null
        var reopened: ChatViewModel? = null
        try {
            instrumentation.runOnMainSync {
                first = ChatViewModel(app, transport).also { current ->
                    current.conversationStore = store; current.peerLookup = { it }
                    current.setChatSoundEnabled(false); current.openConversation("peer")
                }
                transport.listener("peer key", incoming)
            }
            instrumentation.waitForIdleSync()
            instrumentation.runOnMainSync {
                assertEquals(1, store.saved.size)
                first?.viewModelScope?.cancel()
                store.returnSaved = true
                journal.entries = listOf(PendingDeletion("peer", "m-1", emptyList(), 1_000_000L, peerPin = "peer key"))
                transport.sent.clear()
                val current = ChatViewModel(app, transport)
                reopened = current; current.conversationStore = store; current.peerLookup = { it }
                current.peerPinLookup = { "$it key" }; current.deletionJournal = journal
                assertEquals(1, current.pendingDeletions.value.size)
                current.setChatSoundEnabled(false); current.openConversation("peer")
            }
            instrumentation.waitForIdleSync()
            instrumentation.runOnMainSync {
                assertTrue(checkNotNull(reopened).messages.value.isEmpty())
                assertTrue(store.saved.isEmpty())
                assertTrue(transport.sent.any { it is DecryptedChatPayload.DeleteEverywhere && !it.confirmed })
                assertTrue(transport.deletionHadSavedRemoval)
                transport.sent.clear()
                transport.listener("peer key", incoming) // a late retry cannot resurrect the deletion
            }
            instrumentation.waitForIdleSync()
            instrumentation.runOnMainSync {
                assertTrue(checkNotNull(reopened).messages.value.isEmpty())
                assertTrue(transport.sent.none { it is DecryptedChatPayload.DeliveryAck })
            }
        } finally { instrumentation.runOnMainSync { first?.viewModelScope?.cancel(); reopened?.viewModelScope?.cancel() } }
    }

    @Test fun failedRecoveryWithholdsRemoteDeletionUntilStorageWorks() {
        val store = Store()
        val transport = Transport(store)
        val journal = Journal()
        var first: ChatViewModel? = null
        var reopened: ChatViewModel? = null
        try {
            instrumentation.runOnMainSync {
                first = ChatViewModel(app, transport).also { current ->
                    current.conversationStore = store; current.peerLookup = { it }
                    current.setChatSoundEnabled(false); current.openConversation("peer")
                }
                transport.listener("peer key", incoming)
            }
            instrumentation.waitForIdleSync()
            instrumentation.runOnMainSync {
                first?.viewModelScope?.cancel()
                store.returnSaved = true; store.failWrites = true
                journal.entries = listOf(PendingDeletion("peer", "m-1", emptyList(), 1_000_000L, peerPin = "peer key"))
                transport.sent.clear()
                val current = ChatViewModel(app, transport)
                reopened = current; current.conversationStore = store; current.peerLookup = { it }
                current.peerPinLookup = { "$it key" }; current.deletionJournal = journal; current.openConversation("peer"); current.syncPendingDeletions()
                assertEquals(1, store.saved.size)
                assertTrue(transport.sent.isEmpty())
                store.failWrites = false
                current.openConversation("peer")
            }
            instrumentation.waitForIdleSync()
            instrumentation.runOnMainSync {
                assertTrue(store.saved.isEmpty())
                assertTrue(transport.deletionHadSavedRemoval)
                assertTrue(transport.sent.any { it is DecryptedChatPayload.DeleteEverywhere })
            }
        } finally { instrumentation.runOnMainSync { first?.viewModelScope?.cancel(); reopened?.viewModelScope?.cancel() } }
    }

    @Test fun unreadableJournalDoesNotOverwriteHistoryOrRetryDeletion() {
        val store = Store()
        val transport = Transport(store)
        val journal = Journal().apply { unreadable = true }
        var view: ChatViewModel? = null
        try {
            instrumentation.runOnMainSync {
                val current = ChatViewModel(app, transport)
                view = current; current.conversationStore = store; current.peerLookup = { it }
                current.peerPinLookup = { "$it key" }; current.deletionJournal = journal; current.openConversation("peer")
                transport.listener("peer key", incoming); current.syncPendingDeletions()
            }
            instrumentation.waitForIdleSync()
            instrumentation.runOnMainSync {
                assertTrue(store.saved.isEmpty())
                assertTrue(transport.sent.isEmpty())
                assertNotNull(checkNotNull(view).removalNotice.value)
            }
        } finally { instrumentation.runOnMainSync { view?.viewModelScope?.cancel() } }
    }

    @Test fun deletingQueuedMessageStillRecordsIntentInCaseAcknowledgementWasLost() {
        val store = Store()
        val transport = Transport(store)
        val journal = Journal()
        var view: ChatViewModel? = null
        try {
            instrumentation.runOnMainSync {
                val current = ChatViewModel(app, transport)
                view = current; current.conversationStore = store; current.peerLookup = { it }
                current.peerPinLookup = { "$it key" }; current.deletionJournal = journal; current.setChatSoundEnabled(false); current.openConversation("peer")
                current.typeText("queued")
                assertTrue(current.sendComposedMessage())
                val id = current.messages.value.single().id
                assertTrue(current.deleteMessage(id))
                assertEquals(id, journal.entries.single().messageId)
                assertTrue(current.removalNotice.value.orEmpty().contains("waiting for the other phone"))
            }
            instrumentation.waitForIdleSync()
            instrumentation.runOnMainSync {
                assertTrue(checkNotNull(view).messages.value.isEmpty())
                assertTrue(transport.sent.any { it is DecryptedChatPayload.DeleteEverywhere })
            }
        } finally { instrumentation.runOnMainSync { view?.viewModelScope?.cancel() } }
    }

    @Test fun changedSigningKeyCannotReceiveOrConfirmSavedDeletion() {
        val store = Store()
        val transport = Transport(store).apply { currentPeerPin = "peer new-key" }
        val journal = Journal().apply {
            entries = listOf(PendingDeletion("peer", "m-1", emptyList(), 1_000_000L, peerPin = "peer old-key"))
        }
        var view: ChatViewModel? = null
        try {
            instrumentation.runOnMainSync {
                val current = ChatViewModel(app, transport)
                view = current; current.conversationStore = store; current.peerLookup = { it }
                current.peerPinLookup = { "$it new-key" }; current.deletionJournal = journal
                current.setChatSoundEnabled(false); current.openConversation("peer"); current.syncPendingDeletions()
                transport.listener("peer new-key", DecryptedChatPayload.DeleteEverywhere("m-1", emptyList(), true))
            }
            instrumentation.waitForIdleSync()
            instrumentation.runOnMainSync {
                assertTrue(transport.sent.filterIsInstance<DecryptedChatPayload.DeleteEverywhere>().isEmpty())
                assertEquals("peer old-key", journal.entries.single().peerPin)
                transport.currentPeerPin = "peer old-key"
                checkNotNull(view).syncPendingDeletions()
            }
            instrumentation.waitForIdleSync()
            instrumentation.runOnMainSync {
                assertTrue(transport.sent.any { it is DecryptedChatPayload.DeleteEverywhere && !it.confirmed })
                transport.listener("peer old-key", DecryptedChatPayload.DeleteEverywhere("m-1", emptyList(), true))
            }
            instrumentation.waitForIdleSync()
            instrumentation.runOnMainSync { assertTrue(journal.entries.isEmpty()) }
        } finally { instrumentation.runOnMainSync { view?.viewModelScope?.cancel() } }
    }

    @Test fun queuedTextRemainsBoundToOriginalSigningKeyAcrossRestart() {
        val store = Store()
        val transport = Transport(store).apply { currentPeerPin = "peer old-key" }
        var view: ChatViewModel? = null
        var id = ""
        try {
            instrumentation.runOnMainSync {
                val current = ChatViewModel(app, transport)
                view = current; current.conversationStore = store; current.peerLookup = { it }
                current.peerPinLookup = { "$it old-key" }; current.setChatSoundEnabled(false)
                current.openConversation("peer"); current.typeText("private")
                assertTrue(current.sendComposedMessage())
                id = current.messages.value.single().id
                assertEquals("peer old-key", store.saved.single().message.peerPin)
                transport.sent.clear()
                store.returnSaved = true; current.openConversation("peer")
                transport.currentPeerPin = "peer new-key"
                current.peerPinLookup = { "$it new-key" }
                current.flushQueuedForPeer("peer")
                transport.listener("peer new-key", DecryptedChatPayload.DeliveryAck(id))
            }
            instrumentation.waitForIdleSync()
            instrumentation.runOnMainSync {
                assertTrue(transport.sent.isEmpty())
                assertEquals(com.rpideas.secretmessage.preview.model.MessageDeliveryState.QUEUED_FOR_PEER,
                    checkNotNull(view).messages.value.single().deliveryState)
                transport.currentPeerPin = "peer old-key"
                checkNotNull(view).flushQueuedForPeer("peer")
            }
            instrumentation.waitForIdleSync()
            instrumentation.runOnMainSync {
                assertEquals(id, transport.sent.filterIsInstance<DecryptedChatPayload.ChatMessagePayload>().single().messageId)
                transport.listener("peer old-key", DecryptedChatPayload.DeliveryAck(id))
            }
            instrumentation.waitForIdleSync()
            instrumentation.runOnMainSync {
                assertEquals(com.rpideas.secretmessage.preview.model.MessageDeliveryState.DELIVERED_WAITING_VIEW,
                    checkNotNull(view).messages.value.single().deliveryState)
            }
        } finally { instrumentation.runOnMainSync { view?.viewModelScope?.cancel() } }
    }

    @Test fun deletingOldKeyTextNeverBindsItToTheReplacementKey() {
        val store = Store()
        val transport = Transport(store).apply { currentPeerPin = "peer old-key" }
        val journal = Journal()
        var view: ChatViewModel? = null
        var id = ""
        try {
            instrumentation.runOnMainSync {
                val current = ChatViewModel(app, transport)
                view = current; current.conversationStore = store; current.peerLookup = { it }
                current.peerPinLookup = { "$it old-key" }; current.deletionJournal = journal
                current.setChatSoundEnabled(false); current.openConversation("peer")
                current.typeText("private"); assertTrue(current.sendComposedMessage())
                id = current.messages.value.single().id; transport.sent.clear()
                transport.currentPeerPin = "peer new-key"; current.peerPinLookup = { "$it new-key" }
                assertTrue(current.deleteMessage(id))
            }
            instrumentation.waitForIdleSync()
            instrumentation.runOnMainSync {
                assertEquals("peer old-key", journal.entries.single().peerPin)
                assertTrue(transport.sent.filterIsInstance<DecryptedChatPayload.DeleteEverywhere>().isEmpty())
                transport.listener("peer new-key", DecryptedChatPayload.DeleteEverywhere(id, emptyList(), true))
            }
            instrumentation.waitForIdleSync()
            instrumentation.runOnMainSync { assertEquals("peer old-key", journal.entries.single().peerPin) }
        } finally { instrumentation.runOnMainSync { view?.viewModelScope?.cancel() } }
    }

    @Test fun legacyUnpinnedQueueDoesNotBlockNewTextOrGuessDeletionIdentity() {
        val old = com.rpideas.secretmessage.preview.model.EphemeralMessage(
            "legacy", true, text, 60, com.rpideas.secretmessage.preview.model.MessageDeliveryState.QUEUED_FOR_PEER, null,
        )
        val store = Store().apply {
            returnSaved = true; saved = listOf(ConversationCodec.StoredMessage(old, 1_000_000, 60, 60))
        }
        val transport = Transport(store)
        val journal = Journal()
        var view: ChatViewModel? = null
        try {
            instrumentation.runOnMainSync {
                val current = ChatViewModel(app, transport)
                view = current; current.conversationStore = store; current.peerLookup = { it }
                current.peerPinLookup = { "$it key" }; current.deletionJournal = journal
                current.setChatSoundEnabled(false); current.openConversation("peer")
                current.typeText("new"); assertTrue(current.sendComposedMessage())
                transport.sent.clear(); current.flushQueuedForPeer("peer")
            }
            instrumentation.waitForIdleSync()
            instrumentation.runOnMainSync {
                assertEquals(1, transport.sent.filterIsInstance<DecryptedChatPayload.ChatMessagePayload>().size)
                assertNotEquals("legacy", transport.sent.filterIsInstance<DecryptedChatPayload.ChatMessagePayload>().single().messageId)
                transport.sent.clear(); assertTrue(checkNotNull(view).deleteMessage("legacy"))
            }
            instrumentation.waitForIdleSync()
            instrumentation.runOnMainSync {
                assertNull(journal.entries.single().peerPin)
                assertTrue(transport.sent.filterIsInstance<DecryptedChatPayload.DeleteEverywhere>().isEmpty())
                assertTrue(checkNotNull(view).removalNotice.value.orEmpty().contains("cannot be synced safely"))
                transport.listener("peer key", DecryptedChatPayload.DeleteEverywhere("legacy", emptyList(), true))
            }
            instrumentation.waitForIdleSync()
            instrumentation.runOnMainSync { assertEquals(1, journal.entries.size) }
        } finally { instrumentation.runOnMainSync { view?.viewModelScope?.cancel() } }
    }

    @Test fun deletionCannotOvertakeAnInFlightMessageOrBeFollowedByADeletedQueuedMessage() {
        val store = Store()
        val transport = Transport(store)
        val journal = Journal()
        val gate = CompletableDeferred<Unit>()
        transport.textGate = gate
        var firstId = ""
        var secondId = ""
        var view: ChatViewModel? = null
        try {
            instrumentation.runOnMainSync {
                val current = ChatViewModel(app, transport)
                view = current; current.conversationStore = store; current.peerLookup = { it }
                current.peerPinLookup = { "$it key" }; current.deletionJournal = journal; current.setChatSoundEnabled(false); current.openConversation("peer")
                current.typeText("first"); assertTrue(current.sendComposedMessage())
                firstId = current.messages.value.single().id
                assertEquals(1, transport.textStarted)
                current.typeText("second"); assertTrue(current.sendComposedMessage())
                secondId = current.messages.value.last().id
                assertTrue(current.deleteMessage(firstId))
                assertTrue(current.deleteMessage(secondId))
                assertTrue(transport.sent.isEmpty())
                gate.complete(Unit)
            }
            instrumentation.waitForIdleSync()
            instrumentation.runOnMainSync {
                val messages = transport.sent.filterIsInstance<DecryptedChatPayload.ChatMessagePayload>()
                assertEquals(listOf(firstId), messages.map { it.messageId })
                val deletions = transport.sent.filterIsInstance<DecryptedChatPayload.DeleteEverywhere>()
                assertEquals(setOf(firstId, secondId), deletions.map { it.messageId }.toSet())
                assertTrue(transport.sent.indexOf(messages.single()) < transport.sent.indexOfFirst {
                    it is DecryptedChatPayload.DeleteEverywhere && it.messageId == firstId
                })
                assertTrue(checkNotNull(view).messages.value.isEmpty())
            }
        } finally { gate.complete(Unit); instrumentation.runOnMainSync { view?.viewModelScope?.cancel() } }
    }

    @Test fun clearAllJournalsEveryTextBeforeRemovingTheEncryptedConversation() {
        val store = Store(); val transport = Transport(store); val journal = Journal()
        var view: ChatViewModel? = null
        try {
            instrumentation.runOnMainSync {
                val current = ChatViewModel(app, transport)
                view = current; current.conversationStore = store; current.peerLookup = { it }
                current.peerPinLookup = { "$it key" }; current.deletionJournal = journal
                current.setChatSoundEnabled(false); current.openConversation("peer")
                current.typeText("first"); assertTrue(current.sendComposedMessage())
                current.typeText("second"); assertTrue(current.sendComposedMessage())
                val ids = current.messages.value.map { it.id }.toSet()
                assertFalse(current.deleteAllMessages("another-peer"))
                assertEquals(ids, current.messages.value.map { it.id }.toSet())
                assertTrue(current.deleteAllMessages("peer"))
                assertTrue(current.messages.value.isEmpty()); assertTrue(store.saved.isEmpty())
                assertEquals(ids, journal.entries.map { it.messageId }.toSet())
            }
            instrumentation.waitForIdleSync()
            instrumentation.runOnMainSync {
                assertTrue(transport.deletionHadSavedRemoval)
                assertEquals(2, transport.sent.filterIsInstance<DecryptedChatPayload.DeleteEverywhere>().size)
            }
        } finally { instrumentation.runOnMainSync { view?.viewModelScope?.cancel() } }
    }

    @Test fun clearAllRollsBackWhenConversationStorageFails() {
        val store = Store(); val transport = Transport(store); val journal = Journal()
        var view: ChatViewModel? = null
        try {
            instrumentation.runOnMainSync {
                val current = ChatViewModel(app, transport)
                view = current; current.conversationStore = store; current.peerLookup = { it }
                current.peerPinLookup = { "$it key" }; current.deletionJournal = journal
                current.setChatSoundEnabled(false); current.openConversation("peer")
                current.typeText("kept"); assertTrue(current.sendComposedMessage())
                store.failWrites = true
                assertFalse(current.deleteAllMessages("peer"))
                assertEquals(1, current.messages.value.size)
                assertEquals(1, store.saved.size)
                assertTrue(journal.entries.isEmpty())
            }
        } finally { instrumentation.runOnMainSync { view?.viewModelScope?.cancel() } }
    }

    @Test fun corruptDeletionJournalIsNotTreatedAsAnEmptyJournal() {
        val folder = File(app.cacheDir, "journal-test-" + UUID.randomUUID())
        val isolated = object : ContextWrapper(app) {
            override fun getApplicationContext(): Context = this
            override fun getFilesDir(): File = folder
        }
        try {
            val journal = EncryptedDeletionJournal(isolated)
            assertEquals(DeletionJournalLoadResult.Missing, journal.loadResult())
            val file = File(folder, "secret-store/conversations/deletions.bin")
            check(file.parentFile?.isDirectory == true || file.parentFile?.mkdirs() == true)
            file.writeBytes(byteArrayOf(1, 2, 3))
            assertEquals(DeletionJournalLoadResult.Unreadable, journal.loadResult())
            assertTrue(file.exists())
        } finally { folder.deleteRecursively() }
    }

    @Test fun deletionErasesAllAtomicRecoverySidecars() {
        val folder = File(app.cacheDir, "erase-test-" + UUID.randomUUID())
        val isolated = object : ContextWrapper(app) {
            override fun getApplicationContext(): Context = this
            override fun getFilesDir(): File = folder
        }
        try {
            val store = EncryptedMessageStore(isolated)
            val key = "a".repeat(32)
            val conversation = File(folder, "secret-store/conversations/" + MessageStoreFormat.conversationFileName(key))
            val asset = File(folder, "secret-store/assets/asset1")
            val files = listOf(conversation, asset).flatMap { base ->
                listOf(base, File(base.path + ".bak"), File(base.path + ".new"))
            }
            files.forEach { it.writeBytes(byteArrayOf(1)) }
            assertTrue(store.deleteConversation(key))
            assertTrue(store.deleteAsset("asset1"))
            assertTrue(files.none { it.exists() })
        } finally { folder.deleteRecursively() }
    }

    @Test fun corruptEncryptedRecordIsUnreadableRatherThanMissing() {
        val store = EncryptedConversationStore(app)
        val key = store.keyFor(UUID.randomUUID().toString())
        val file = File(app.filesDir, "secret-store/conversations/" + MessageStoreFormat.conversationFileName(key))
        try {
            assertEquals(ConversationLoadResult.Missing, store.loadResult(key))
            check(file.parentFile?.isDirectory == true || file.parentFile?.mkdirs() == true)
            file.writeBytes(byteArrayOf(1, 2, 3))
            assertEquals(ConversationLoadResult.Unreadable, store.loadResult(key))
            assertTrue(file.exists())
        } finally { file.delete() }
    }
}
