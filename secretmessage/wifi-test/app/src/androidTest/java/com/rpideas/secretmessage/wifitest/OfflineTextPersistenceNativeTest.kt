package com.rpideas.secretmessage.wifitest

import android.app.Application
import androidx.lifecycle.viewModelScope
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.rpideas.secretmessage.preview.chat.ChatViewModel
import com.rpideas.secretmessage.preview.chat.ConversationLoadResult
import com.rpideas.secretmessage.preview.chat.ConversationStore
import com.rpideas.secretmessage.preview.model.DecryptedChatPayload
import com.rpideas.secretmessage.preview.model.InlineSegment
import com.rpideas.secretmessage.preview.model.MessageContent
import com.rpideas.secretmessage.preview.store.ConversationCodec
import com.rpideas.secretmessage.preview.store.MessageStoreFormat
import com.rpideas.secretmessage.preview.transport.MlsSessionStatus
import com.rpideas.secretmessage.preview.transport.SecretMessageMlsTransport
import java.io.File
import java.util.UUID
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
        var saved = emptyList<ConversationCodec.StoredMessage>()
        override fun keyFor(deviceId: String) = deviceId
        override fun load(key: String): List<ConversationCodec.StoredMessage>? = null
        override fun loadResult(key: String): ConversationLoadResult =
            if (unreadable) ConversationLoadResult.Unreadable else ConversationLoadResult.Missing
        override fun save(key: String, messages: List<ConversationCodec.StoredMessage>): Boolean {
            if (failWrites) return false
            saved = messages.toList()
            return true
        }
        override fun deleteConversation(key: String) = true
        override fun isExpired(stored: ConversationCodec.StoredMessage) = false
        override fun nowWallClockMillis() = 1_000_000L
    }

    private class Transport(private val store: Store) : SecretMessageMlsTransport {
        override val sessionStatus = MutableStateFlow(MlsSessionStatus.DISCONNECTED)
        override val statusDescription = MutableStateFlow("")
        lateinit var listener: (String, DecryptedChatPayload) -> Unit
        val sent = mutableListOf<DecryptedChatPayload>()
        var receiptHadSavedMessage = false
        override suspend fun sendMlsApplicationMessage(payload: DecryptedChatPayload): Boolean {
            throw AssertionError("Saved conversation must use peer-bound transport")
        }
        override suspend fun sendMlsApplicationMessageToPeer(payload: DecryptedChatPayload, deviceId: String): Boolean {
            assertEquals("peer", deviceId)
            if (payload is DecryptedChatPayload.DeliveryAck) receiptHadSavedMessage = store.saved.any { it.message.id == payload.messageId }
            sent.add(payload)
            return true
        }
        override fun setIncomingPayloadListener(listener: (String, DecryptedChatPayload) -> Unit) { this.listener = listener }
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
                transport.listener("peer", incoming)
            }
            instrumentation.waitForIdleSync()
            instrumentation.runOnMainSync {
                assertTrue(checkNotNull(view).messages.value.isEmpty())
                assertTrue(transport.sent.isEmpty())
                store.failWrites = false
                transport.listener("peer", incoming)
            }
            instrumentation.waitForIdleSync()
            instrumentation.runOnMainSync {
                assertEquals(1, checkNotNull(view).messages.value.size)
                assertEquals(listOf(DecryptedChatPayload.DeliveryAck("m-1")), transport.sent)
                assertTrue(transport.receiptHadSavedMessage)
                transport.listener("peer", incoming)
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
                current.openConversation("peer")
                current.typeText("keep this draft")
                assertFalse(current.sendComposedMessage())
                assertFalse(current.composer.value.isEmpty())
                transport.listener("peer", incoming)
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
                transport.listener("peer", incoming)
            }
            instrumentation.waitForIdleSync()
            instrumentation.runOnMainSync {
                assertEquals(1, checkNotNull(view).messages.value.size)
                transport.sent.clear()
                store.failWrites = true
                transport.listener("peer", deletion)
            }
            instrumentation.waitForIdleSync()
            instrumentation.runOnMainSync {
                assertEquals(1, checkNotNull(view).messages.value.size)
                assertTrue(transport.sent.isEmpty())
                store.failWrites = false
                checkNotNull(view).attachmentEraser = { false }
                transport.listener("peer", deletion)
            }
            instrumentation.waitForIdleSync()
            instrumentation.runOnMainSync {
                assertTrue(checkNotNull(view).messages.value.isEmpty())
                assertTrue(transport.sent.isEmpty())
                checkNotNull(view).attachmentEraser = { true }
                transport.listener("peer", deletion)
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
        var view: ChatViewModel? = null
        try {
            instrumentation.runOnMainSync {
                val current = ChatViewModel(app, transport)
                view = current; current.conversationStore = store; current.peerLookup = { it }
                current.setChatSoundEnabled(false); current.openConversation("peer")
                transport.listener("peer", incoming)
            }
            instrumentation.waitForIdleSync()
            instrumentation.runOnMainSync {
                transport.sent.clear(); store.failWrites = true
                assertFalse(checkNotNull(view).deleteMessage("m-1"))
                assertEquals(1, checkNotNull(view).messages.value.size)
                assertEquals(1, store.saved.size)
                assertTrue(transport.sent.isEmpty())
            }
        } finally { instrumentation.runOnMainSync { view?.viewModelScope?.cancel() } }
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
