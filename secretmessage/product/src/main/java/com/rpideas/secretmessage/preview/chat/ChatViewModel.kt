package com.rpideas.secretmessage.preview.chat

import android.app.Application
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.rpideas.secretmessage.preview.audio.BuiltInNotificationSound
import com.rpideas.secretmessage.preview.audio.TonePlayer
import com.rpideas.secretmessage.preview.model.DecryptedChatPayload
import com.rpideas.secretmessage.preview.model.EphemeralMessage
import com.rpideas.secretmessage.preview.model.InlineSegment
import com.rpideas.secretmessage.preview.model.MessageContent
import com.rpideas.secretmessage.preview.model.MessageDeliveryState
import com.rpideas.secretmessage.preview.model.VectorStroke
import com.rpideas.secretmessage.preview.settings.PreviewSettings
import com.rpideas.secretmessage.preview.settings.PreviewSettingsStore
import com.rpideas.secretmessage.preview.store.ConversationCodec
import com.rpideas.secretmessage.preview.transport.MlsSessionStatus
import com.rpideas.secretmessage.preview.transport.SecretMessageMlsTransport
import com.rpideas.secretmessage.preview.transport.UnavailableMlsTransport
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * How an expiry reaches the sender when this phone is the receiver.
 *
 * It lives in this module because the app depends on it, not the reverse; the app connects its
 * transport here when a session comes up. With nothing connected, an expired item is removed from
 * this phone only — failing to purge is better than crashing the sweep.
 */
object OutboundPurge {
    @Volatile private var send: (suspend (String, DecryptedChatPayload) -> Boolean)? = null

    fun connect(dispatch: suspend (String, DecryptedChatPayload) -> Boolean) {
        send = dispatch
    }

    suspend fun dispatch(peer: String, payload: DecryptedChatPayload): Boolean = send?.invoke(peer, payload) ?: false

    /** Tests only: forget the connected transport. */
    fun reset() {
        send = null
    }
}

/**
 * RAM-only chat state for the preview, adapted from the WhisperPad ChatViewModel. Messages and the
 * composer draft live only in memory and timers use elapsed realtime. The preview creates it with
 * [UnavailableMlsTransport], so every message stays undelivered and is removed after 30 seconds. A
 * separate test build may pass the transport that connects it to another phone; when that session
 * ends, every message is removed from memory.
 */
class ChatViewModel @JvmOverloads constructor(
    application: Application,
    private val transport: SecretMessageMlsTransport = UnavailableMlsTransport(),
) : AndroidViewModel(application) {
    private val settingsStore = PreviewSettingsStore(application)

    /**
     * Where a conversation is saved between runs. Null in builds that must not write anything
     * (the preview module and the JVM tests), so the "nothing is stored" behaviour is still
     * available and still the default for anyone who does not install this hook.
     */
    var conversationStore: ConversationStore? = null

    /**
     * Where deletions that could not be delivered are kept, so they survive a restart and reach the
     * other phone whenever it next comes back. Null in builds that keep nothing, like the store.
     */
    private var deletionJournalHealthy = false
    var deletionJournal: DeletionJournalStore? = null
        set(value) {
            field = value
            // The Activity installs this after ViewModel construction. Loading in init races that
            // installation and silently loses the queue after process restart.
            val loaded = if (value == null) null else reloadJournal()
            deletionJournalHealthy = loaded != null
            mutablePendingDeletions.value = loaded.orEmpty()
        }

    /** Deletions waiting to reach a specific phone. Exposed so the chat can say so honestly. */
    private val mutablePendingDeletions = MutableStateFlow<List<PendingDeletion>>(emptyList())
    val pendingDeletions: StateFlow<List<PendingDeletion>> = mutablePendingDeletions.asStateFlow()

    /** Which saved conversation the chat is showing, or null when there is no one to save it for. */
    private val mutableConversationKey = MutableStateFlow<String?>(null)
    val conversationKey: StateFlow<String?> = mutableConversationKey.asStateFlow()

    /**
     * When each message was first saved. This must be remembered across saves: if every save set
     * the timestamp to "now", a message would restart its lifetime every time anything changed and
     * would never expire at all — the exact failure the whole lifetime feature exists to prevent.
     */
    private val firstStoredAt = mutableMapOf<String, Long>()

    /**
     * True while a conversation is closed but still saved, so the screen is empty on purpose and
     * the background expiry loop must not write that emptiness over the history.
     */
    private var persistSuspended = false

    private val mutableSettings = MutableStateFlow(settingsStore.load())
    val settings: StateFlow<PreviewSettings> = mutableSettings.asStateFlow()

    private val mutableMessages = MutableStateFlow<List<EphemeralMessage>>(emptyList())
    val messages: StateFlow<List<EphemeralMessage>> = mutableMessages.asStateFlow()

    /**
     * The most recent removal line ("Your unread message was removed after 5 minutes"), cleared
     * after a few seconds so it does not become permanent clutter. This is what stops a vanished
     * message from looking like a bug.
     */
    private val mutableNotice = MutableStateFlow<String?>(null)
    val removalNotice: StateFlow<String?> = mutableNotice.asStateFlow()

    private val mutableComposer = MutableStateFlow<List<InlineSegment>>(emptyList())
    val composer: StateFlow<List<InlineSegment>> = mutableComposer.asStateFlow()

    private val mutableNow = MutableStateFlow(SystemClock.elapsedRealtime())
    val nowElapsedMillis: StateFlow<Long> = mutableNow.asStateFlow()

    val sessionStatus: StateFlow<MlsSessionStatus> = transport.sessionStatus
    val statusDescription: StateFlow<String> = transport.statusDescription

    // Sends of queued text and its deletions must be ordered: a delayed text must never follow
    // its delete merely because the two background coroutines reached the native socket in reverse.
    private val textSendMutex = Mutex()
    private val flushingQueue = AtomicBoolean(false)
    private val flushingDeletions = AtomicBoolean(false)
    private var foreground = false
    private var chatOnScreen = false

    init {
        transport.setIncomingPayloadListener { peerPin, payload ->
            viewModelScope.launch {
                // The callback may have waited on the UI queue while a session or key changed.
                // The authenticated signing key as well as the device must still match.
                val peer = peerPin.substringBefore(' ')
                if (!transport.isCurrentPeer(peerPin) || (conversationStore != null &&
                    (persistSuspended || mutableConversationKey.value?.let { peerDeviceIdFor(it) } != peer))) return@launch
                handleIncoming(payload, peer, peerPin)
            }
        }
        transport.setIncomingReplayListener { peerPin, payload, expiresAtElapsed, complete ->
            // Completion is reported once even if this ViewModel is cancelled before dispatch.
            val answered = AtomicBoolean(false)
            fun answer(saved: Boolean) { if (answered.compareAndSet(false, true)) complete(saved) }
            val job = viewModelScope.launch {
                val peer = peerPin.substringBefore(' ')
                if (conversationStore == null || now() >= expiresAtElapsed || !transport.isCurrentPeer(peerPin) ||
                    persistSuspended || mutableConversationKey.value?.let { peerDeviceIdFor(it) } != peer) {
                    answer(false)
                } else answer(handleIncoming(payload, peer, peerPin))
            }
            job.invokeOnCompletion { answer(false) }
        }
        // An away-inbox expiry attempts a purge only to the matching verified sender. If the
        // sender is not connected, this best-effort dispatch cannot promise remote deletion.
        //
        // The hook is owned here rather than in the app, because this module must not depend on the
        // app; the app connects its socket to it at start-up.
        OutboundPurge.connect { peerPin, payload -> transport.sendMlsApplicationMessageToPinnedPeer(payload, peerPin) }
        viewModelScope.launch {
            while (isActive) {
                commit(ChatStateMachine.expire(mutableMessages.value, now()))
                delay(TICK_MILLIS)
            }
        }
        viewModelScope.launch {
            // A locally queued transport frame is not a receipt. Retry while the same verified
            // peer remains connected, including when a receipt was lost without a reconnect.
            while (isActive) {
                delay(QUEUED_RETRY_MILLIS)
                if (transport.sessionStatus.value == MlsSessionStatus.CONNECTED_MLS_VERIFIED && !persistSuspended) {
                    mutableConversationKey.value?.let { peerDeviceIdFor(it) }?.let { flushQueuedForPeer(it) }
                    retryPendingDeletions()
                }
            }
        }
        viewModelScope.launch {
            // Nothing from an authenticated session may stay on screen after that session ends.
            var wasConnected = false
            transport.sessionStatus.collect { status ->
                val connected = status == MlsSessionStatus.CONNECTED_MLS_VERIFIED
                // Closing the session clears the screen, not the history. The saved conversation
                // stays on disk until its lifetime runs out or somebody deletes it.
                if (wasConnected && !connected) clearConversation(forgetSaved = false)
                wasConnected = connected
            }
        }
        viewModelScope.launch {
            // Installation loads the journal; every verified connection retries its saved intents.
            transport.sessionStatus.collect { status ->
                if (status == MlsSessionStatus.CONNECTED_MLS_VERIFIED) retryPendingDeletions()
            }
        }
    }

    /**
     * Removes every message from the screen. With [forgetSaved] this also erases the saved copy,
     * which is what "delete" means; without it the conversation is only closed, and reopening it
     * from the contact list brings it back.
     *
     * The session-ended path calls this with `forgetSaved = false`. It used to erase, and that was
     * the owner's bug: "after end chat, come back, all messages gone — I think it's still using 300
     * seconds but I clicked 7 days." Ending a call or a chat erased the entire saved conversation,
     * so the lifetime setting never got the chance to matter. Ending a session closes the window;
     * it does not shred the history. Only an explicit delete does that.
     */
    fun clearConversation(forgetSaved: Boolean = true) {
        mutableMessages.value = emptyList()
        mutableNow.value = now()
        if (forgetSaved) {
            val key = mutableConversationKey.value
            if (key != null) conversationStore?.deleteConversation(key)
            mutableConversationKey.value = null
            firstStoredAt.clear()
            persistSuspended = false
        } else if (mutableConversationKey.value != null) {
            // Nothing on screen, but the saved conversation stays on disk for the next visit.
            persistSuspended = true
        }
    }

    /**
     * Delete one message on both phones.
     *
     * This is the owner's rule: whoever deletes, both sides lose it. It is deliberately not a
     * "delete for me" — a copy left on the other phone after this person removed it would be a
     * worse surprise than the deletion itself, and the message said so in the UI.
     *
     * Persist the retry intent before local removal, then attempt delivery. After a crash the
     * intent is applied locally before it can be retried to the peer.
     */
    fun deleteMessage(messageId: String): Boolean {
        val message = mutableMessages.value.firstOrNull { it.id == messageId } ?: return false
        val peer = mutableConversationKey.value?.let { peerDeviceIdFor(it) }
        // Even a queued message may already have reached the peer if its acknowledgement was lost.
        val needsJournal = conversationStore != null
        val previousPending = mutablePendingDeletions.value
        // Write-ahead intent: a crash must never leave a locally removed delivered message without
        // a durable retry record. Recovery on open completes the local removal before retrying it.
        if (needsJournal && (peer == null || !queueDeletion(peer, messageId, emptyList(), message.peerPin))) {
            mutableNotice.value = "Could not save or send the message. Check storage and message size."
            return false
        }
        val previousMessages = mutableMessages.value
        val previousTimestamps = firstStoredAt.toMap()
        mutableMessages.value = mutableMessages.value.filterNot { it.id == messageId }
        mutableNow.value = now()
        if (!persist()) {
            mutableMessages.value = previousMessages
            firstStoredAt.clear(); firstStoredAt.putAll(previousTimestamps)
            if (needsJournal) {
                val rolledBack = deletionJournal?.let { runCatching { it.save(previousPending) }.getOrDefault(false) } == true
                if (rolledBack) mutablePendingDeletions.value = previousPending
                else {
                    // The intent may survive: block sends until reopening can finish the local
                    // deletion. Do not pretend rollback succeeded or overwrite the tombstone.
                    persistSuspended = true
                    mutableNotice.value = "Deletion is waiting for storage recovery. Reopen this chat to retry."
                    return false
                }
            }
            mutableNotice.value = "Could not save or send the message. Check storage and message size."
            return false
        }
        notifyRemoval(if (needsJournal && message.peerPin == null) legacyDeletionText()
            else if (needsJournal) pendingDeletionText() else RemovedNotice.text(RemovedNotice.Reason.REMOVED_BY_OTHER, false))
        if (needsJournal && peer != null) {
            viewModelScope.launch {
                if (!deliverDeletion(peer, messageId, emptyList()) && mutablePendingDeletions.value.any {
                        it.peerDeviceId == peer && it.messageId == messageId
                    }) notifyRemoval(if (message.peerPin == null) legacyDeletionText() else pendingDeletionText())
            }
        }
        return true
    }

    /** Journal every text deletion before replacing the encrypted conversation. Partial or failed
     * writes are reported; an old message without a peer key remains a local-only deletion. */
    fun deleteAllMessages(expectedConversationKey: String): Boolean {
        if (persistSuspended || mutableConversationKey.value != expectedConversationKey) return false
        val peer = peerDeviceIdFor(expectedConversationKey) ?: return false
        val store = deletionJournal ?: return false
        if (!deletionJournalHealthy) return false
        val wall = runCatching { store.nowWallClockMillis() }.getOrNull() ?: return false
        val previous = mutablePendingDeletions.value
        val previousMessages = mutableMessages.value
        var next = previous
        for (message in previousMessages) {
            val pin = message.peerPin
            if (pin != null && (pin.toByteArray(Charsets.UTF_8).size > 128 || pin.substringBefore(' ') != peer ||
                    pin.count { it == ' ' } != 1 || pin.substringAfter(' ').isEmpty())) return false
            val existing = next.firstOrNull { it.peerDeviceId == peer && it.messageId == message.id }
            if ((existing != null && existing.peerPin != pin) ||
                (existing == null && next.size >= DeletionJournal.MAX_ENTRIES)) return false
            next = DeletionJournal.add(next, peer, message.id, emptyList(), wall, pin)
        }
        if (!runCatching { store.save(next) }.getOrDefault(false)) return false
        mutablePendingDeletions.value = next
        val previousTimes = firstStoredAt.toMap()
        mutableMessages.value = emptyList()
        mutableNow.value = now()
        if (!persist()) {
            mutableMessages.value = previousMessages
            firstStoredAt.clear(); firstStoredAt.putAll(previousTimes)
            if (runCatching { store.save(previous) }.getOrDefault(false)) mutablePendingDeletions.value = previous
            else {
                persistSuspended = true
                mutableNotice.value = "Deletion is waiting for storage recovery. Reopen this chat to retry."
            }
            return false
        }
        mutableComposer.value = emptyList()
        if (previousMessages.isNotEmpty()) {
            notifyRemoval(if (previousMessages.any { it.peerPin == null }) legacyDeletionText() else pendingDeletionText())
            retryPendingDeletions()
        }
        return true
    }

    /**
     * The other phone asked for a message to be deleted. Erase it here, erase its stored
     * attachments, and confirm — but only after both are actually gone, so a confirmation cannot
     * outrun the deletion it claims.
     */
    private suspend fun applyRemoteDeletion(payload: DecryptedChatPayload.DeleteEverywhere, peerPin: String) {
        // This work may be scheduled after the receive callback; recheck the exact verified key.
        val peer = peerPin.substringBefore(' ')
        if (!transport.isCurrentPeer(peerPin) || (conversationStore != null && (persistSuspended ||
                mutableConversationKey.value?.let { peerDeviceIdFor(it) } != peer))) return
        if (payload.confirmed) {
            // A confirmation is not another deletion request. Do not remove unrelated local data.
            val next = DeletionSync.afterConfirmed(mutablePendingDeletions.value, peer, payload.messageId, peerPin)
            val store = deletionJournal
            if (store == null || runCatching { store.save(next) }.getOrDefault(false)) {
                mutablePendingDeletions.value = next
                if (next.none { it.peerDeviceId == peer } && mutableNotice.value == pendingDeletionText())
                    mutableNotice.value = null
            }
            return
        }
        // An unreadable or closed conversation must not produce a false deletion confirmation.
        if (persistSuspended) return
        val existing = mutableMessages.value.firstOrNull { it.id == payload.messageId }
        if (existing != null && conversationStore != null && existing.peerPin != peerPin) return
        if (existing != null) {
            val previousMessages = mutableMessages.value
            val previousTimestamps = firstStoredAt.toMap()
            mutableMessages.value = mutableMessages.value.filterNot { it.id == payload.messageId }
            mutableNow.value = now()
            if (!persist()) {
                mutableMessages.value = previousMessages
                firstStoredAt.clear(); firstStoredAt.putAll(previousTimestamps)
                mutableNotice.value = "Could not save or send the message. Check storage and message size."
                return
            }
            notifyRemoval(RemovedNotice.text(RemovedNotice.Reason.REMOVED_BY_OTHER, true))
        }
        // Only confirm if every requested asset was actually erased. On failure the remote phone
        // retains its journal and can retry; successful deletes are idempotent.
        var assetsErased = true
        payload.assetKeys.forEach { key ->
            if (!runCatching { attachmentEraser?.invoke(key) == true }.getOrDefault(false)) assetsErased = false
        }
        if (!assetsErased) return
        runCatching {
            transport.sendMlsApplicationMessageToPinnedPeer(
                DecryptedChatPayload.DeleteEverywhere(payload.messageId, emptyList(), confirmed = true), peerPin,
            )
        }
    }

    /** Erases a stored voice note or file. Installed by the app, which owns the encrypted store. */
    var attachmentEraser: ((String) -> Boolean)? = null

    /**
     * The peer for a conversation key, so a journal entry knows which phone it is for. Installed by
     * the app, which is the layer that knows about device IDs and content hashes.
     */
    var peerLookup: ((String) -> String?)? = null

    /** The saved signing-key pin, used to bind a durable deletion to the intended identity. */
    var peerPinLookup: ((String) -> String?)? = null

    private fun peerDeviceIdFor(key: String): String? = peerLookup?.invoke(key)

    /**
     * What the person is told when a deletion is queued. It says "waiting", because saying "deleted"
     * when the other phone still has it would make the next message from them a nasty surprise.
     */
    private fun pendingDeletionText(): String = "🗑 deleted here · waiting for the other phone"
    private fun legacyDeletionText(): String = "Some older deletions cannot be synced safely because their peer key was not saved."

    /** Show a one-line notice, replacing any previous one. */
    private fun notifyRemoval(text: String) {
        mutableNotice.value = text
        viewModelScope.launch {
            delay(NOTICE_VISIBLE_MILLIS)
            if (mutableNotice.value == text) mutableNotice.value = null
        }
    }

    private fun queueDeletion(peer: String, messageId: String, assetKeys: List<String>, pin: String?): Boolean {
        val store = deletionJournal ?: return false
        if (!deletionJournalHealthy || peer.isEmpty() || messageId.isEmpty()) return false
        // Legacy history has no trustworthy key. Keep a local-only intent rather than guessing.
        if (pin != null && (pin.toByteArray(Charsets.UTF_8).size > 128 || pin.substringBefore(' ') != peer ||
            pin.count { it == ' ' } != 1 || pin.substringAfter(' ').isEmpty())) return false
        val now = runCatching { store.nowWallClockMillis() }.getOrNull() ?: return false
        val previous = mutablePendingDeletions.value
        val existing = previous.firstOrNull { it.peerDeviceId == peer && it.messageId == messageId }
        if (existing != null && existing.peerPin != pin) return false
        if (existing == null && previous.size >= DeletionJournal.MAX_ENTRIES) return false
        val next = DeletionJournal.add(previous, peer, messageId, assetKeys, now, pin)
        if (!runCatching { store.save(next) }.getOrDefault(false)) return false
        mutablePendingDeletions.value = next
        return true
    }

    /**
     * Try to deliver one deletion. Returns true only when the transport accepted it — which is not
     * the same as the other phone having deleted it, so the entry is cleared by confirmation, not
     * by this return value.
     */
    private suspend fun deliverDeletion(peer: String, messageId: String, assetKeys: List<String>): Boolean =
        textSendMutex.withLock {
            if (persistSuspended || mutableConversationKey.value?.let { peerDeviceIdFor(it) } != peer) return@withLock false
            // Old journals did not record a key. Keep them pending rather than guessing a binding.
            val pin = mutablePendingDeletions.value.firstOrNull {
                it.peerDeviceId == peer && it.messageId == messageId
            }?.peerPin ?: return@withLock false
            runCatching {
                transport.sendMlsApplicationMessageToPinnedPeer(
                    DecryptedChatPayload.DeleteEverywhere(messageId, assetKeys, confirmed = false), pin,
                )
            }.getOrDefault(false)
        }

    /**
     * Deliver anything still queued. Safe to call at any time; it does nothing unless there is a
     * peer, a connection and something waiting.
     *
     * The app calls this when it comes back to the foreground as well as on every connection,
     * because that is the moment a deletion chosen while the other phone was off can finally be
     * handed over.
     */
    fun syncPendingDeletions() = retryPendingDeletions()

    /** Called on every connection: everything still queued for the peer that is on the line. */
    private fun retryPendingDeletions() {
        val peer = mutableConversationKey.value?.let { peerDeviceIdFor(it) } ?: return
        val store = deletionJournal ?: return
        if (!deletionJournalHealthy || persistSuspended) return
        val now = runCatching { store.nowWallClockMillis() }.getOrNull() ?: return
        val outbound = DeletionSync.toSend(mutablePendingDeletions.value, peer, now)
        if (outbound.isEmpty() || !flushingDeletions.compareAndSet(false, true)) return
        viewModelScope.launch {
            try {
                for (entry in outbound) {
                    if (persistSuspended || mutableConversationKey.value?.let { peerDeviceIdFor(it) } != peer) break
                    // A queued frame is not confirmation. Retry after a lost reply too.
                    deliverDeletion(peer, entry.messageId, entry.assetKeys)
                    mutablePendingDeletions.value = DeletionSync.afterFailedAttempt(
                        mutablePendingDeletions.value, peer, entry.messageId,
                    )
                }
                deletionJournal?.let { runCatching { it.save(mutablePendingDeletions.value) } }
            } finally { flushingDeletions.set(false) }
        }
    }

    private fun reloadJournal(): List<PendingDeletion>? {
        val store = deletionJournal ?: return null
        return runCatching {
            val entries = when (val result = store.loadResult()) {
                DeletionJournalLoadResult.Missing -> emptyList()
                DeletionJournalLoadResult.Unreadable -> return null
                is DeletionJournalLoadResult.Loaded -> result.entries
            }
            DeletionJournal.prune(entries, store.nowWallClockMillis())
        }.getOrNull()
    }

    /**
     * Open a saved conversation for [deviceId]. Its messages are loaded from the encrypted store
     * and any that have outlived their lifetime are dropped instead of being shown.
     */
    fun openConversation(deviceId: String) {
        val store = conversationStore ?: return
        // Opening is the opposite of closing: saving is live again from here on.
        persistSuspended = false
        val key = store.keyFor(deviceId)
        mutableConversationKey.value = key
        firstStoredAt.clear()
        if (deletionJournal != null && !deletionJournalHealthy) {
            mutableMessages.value = emptyList()
            persistSuspended = true
            mutableNotice.value = "Could not save or send the message. Check storage and message size."
            return
        }
        val saved = when (val result = runCatching { store.loadResult(key) }.getOrDefault(ConversationLoadResult.Unreadable)) {
            ConversationLoadResult.Missing -> {
                mutableMessages.value = emptyList()
                mutableNow.value = now()
                retryPendingDeletions()
                return
            }
            ConversationLoadResult.Unreadable -> {
                // An unreadable record may hold queued messages. Do not overwrite it with an empty
                // chat, or send receipts that claim a new message was saved over it.
                mutableMessages.value = emptyList()
                mutableNow.value = now()
                persistSuspended = true
                mutableNotice.value = "Could not save or send the message. Check storage and message size."
                return
            }
            is ConversationLoadResult.Loaded -> result.messages
        }
        val pendingIds = mutablePendingDeletions.value.filter { it.peerDeviceId == deviceId }.map { it.messageId }.toSet()
        val alive = ChatStateMachine.boundRestored(saved
            // A write-ahead intent can outlive a crash before the conversation was rewritten.
            .filterNot { it.message.id in pendingIds }
            // A queued message has no clock, so reopening the chat must not sweep it away: it is
            // still waiting for a phone that has not come back yet.
            .filterNot { !ChatTimerPolicy.isQueued(it.message.isFromLocalUser, it.message.deliveryState) && it.remainingSecondsAtSave <= 0L }
            .filterNot { !ChatTimerPolicy.isQueued(it.message.isFromLocalUser, it.message.deliveryState) && store.isExpired(it) }
            .map { stored -> stored.restoredDeadline(now()).let { message ->
                if (message.timelineMillis == null) message.copy(timelineMillis = stored.storedAtMillis.coerceAtLeast(0L)) else message
            } })
        mutableMessages.value = alive
        mutableNow.value = now()
        // Keep each message's original save time, so reopening a conversation does not grant it a
        // fresh lifetime.
        firstStoredAt.clear()
        saved.filter { stored -> alive.any { it.id == stored.message.id } }
            .forEach { firstStoredAt[it.message.id] = it.storedAtMillis }
        // Expiry and write-ahead deletion recovery must be saved before any retry is sent.
        if (alive.size != saved.size && !persist()) {
            persistSuspended = true
            mutableNotice.value = "Could not save or send the message. Check storage and message size."
            return
        }
        retryPendingDeletions()
    }

    /** Write the current conversation; false means a configured store could not save it. */
    private fun persist(): Boolean {
        // While the conversation is closed, the empty screen must not be saved over the history
        // that is waiting to be reopened. The expiry loop keeps committing after the session ends.
        if (persistSuspended) return false
        val store = conversationStore ?: return true
        val key = mutableConversationKey.value ?: return false
        val wallNow = runCatching { store.nowWallClockMillis() }.getOrNull() ?: return false
        val stored = mutableMessages.value.map { message ->
            val lifetime = message.configuredViewSeconds.toLong()
            // First sighting wins. A message keeps the moment it was stored until it is deleted.
            val storedAt = firstStoredAt.getOrPut(message.id) { wallNow }
            ConversationCodec.StoredMessage(
                message = message,
                storedAtMillis = storedAt,
                lifetimeSeconds = lifetime,
                remainingSecondsAtSave = remainingSecondsFor(message, lifetime),
            )
        }
        // Forget timestamps for messages that are gone, so the map does not grow forever.
        val live = mutableMessages.value.map { it.id }.toSet()
        firstStoredAt.keys.retainAll(live)
        return runCatching { store.save(key, stored) }.getOrDefault(false)
    }

    /**
     * How long this message still has. A message that is counting down keeps its own deadline; one
     * waiting to be opened gets the full lifetime from now, because its clock has not started.
     */
    private fun remainingSecondsFor(message: EphemeralMessage, lifetimeSeconds: Long): Long {
        // Queued: nothing has started, so the whole lifetime is still ahead of it. Saving it with
        // the full lifetime is what lets it survive a restart instead of being swept on reopen.
        if (ChatTimerPolicy.isQueued(message.isFromLocalUser, message.deliveryState)) return lifetimeSeconds
        val deadline = message.deadlineElapsedMillis ?: return lifetimeSeconds
        val remaining = (deadline - now()) / 1_000L
        return remaining.coerceIn(0L, lifetimeSeconds)
    }

    fun typeText(text: String) {
        mutableComposer.value = ComposerPolicy.type(mutableComposer.value, text)
    }

    fun backspace() {
        mutableComposer.value = ComposerPolicy.backspace(mutableComposer.value)
    }

    fun replaceTrailingText(text: String): Boolean {
        val next = ComposerPolicy.replaceTrailingText(mutableComposer.value, text) ?: return false
        mutableComposer.value = next
        return true
    }

    fun insertGlyph(strokes: List<VectorStroke>, displayHeightDp: Float) {
        mutableComposer.value = ComposerPolicy.insertGlyph(
            mutableComposer.value,
            InlineSegment.DrawnGlyph(strokes, displayHeightDp),
        )
    }

    /** Returns false when the draft is empty or exceeds the payload limits. */
    fun sendComposedMessage(): Boolean {
        val segments = ComposerPolicy.prepareForSend(mutableComposer.value)
        if (!ComposerPolicy.isSendable(segments)) return false
        val sent = dispatchSend(MessageContent(inlineSegments = segments))
        if (sent) mutableComposer.value = emptyList()
        return sent
    }

    fun sendPicture(strokes: List<VectorStroke>): Boolean =
        dispatchSend(MessageContent(fullPictureStrokes = strokes))

    /** The long lifetime both phones share. Clamped, never "off". */
    fun setLifetimeSeconds(seconds: Long) {
        updateSettings(mutableSettings.value.copy(lifetimeSeconds = seconds))
    }

    fun setKeepFiles(keep: Boolean) {
        updateSettings(mutableSettings.value.copy(keepFiles = keep))
    }

    fun setFileLifetimeSeconds(seconds: Long) {
        updateSettings(mutableSettings.value.copy(fileLifetimeSeconds = seconds))
    }

    fun selectTone(sound: BuiltInNotificationSound) {
        updateSettings(mutableSettings.value.copy(toneId = sound.id))
    }

    fun setChatSoundEnabled(enabled: Boolean) {
        updateSettings(mutableSettings.value.copy(chatSoundEnabled = enabled))
    }

    fun previewTone(sound: BuiltInNotificationSound) {
        TonePlayer.play(sound, getApplication())
    }

    fun setAppLockEnabled(enabled: Boolean) {
        updateSettings(mutableSettings.value.copy(appLockEnabled = enabled))
    }

    fun setForeground(isForeground: Boolean) {
        foreground = isForeground
        updateViewing()
    }

    fun setChatOnScreen(onScreen: Boolean) {
        chatOnScreen = onScreen
        updateViewing()
    }

    /** Ordering is local observation time, not a claim about the peer clock or expiry. */
    private fun timelineNow(): Long = (runCatching { conversationStore?.nowWallClockMillis() }.getOrNull()
        ?: now()).coerceAtLeast(0L)

    private fun recipientIsViewing(): Boolean = foreground && chatOnScreen

    private fun updateViewing() {
        if (recipientIsViewing()) commit(ChatStateMachine.recipientViewing(mutableMessages.value, now()))
    }

    private fun dispatchSend(content: MessageContent): Boolean {
        // Do not evict an older queued message to make room for a new one.
        if (mutableMessages.value.size >= MAX_MESSAGES_IN_MEMORY) return false
        val savedConversation = conversationStore != null && mutableConversationKey.value != null
        val device = mutableConversationKey.value?.let { peerDeviceIdFor(it) }
        val pin = if (savedConversation && device != null) runCatching { peerPinLookup?.invoke(device) }.getOrNull() else null
        if (savedConversation && (pin == null || pin.substringBefore(' ') != device || pin.count { it == ' ' } != 1 ||
                pin.substringAfter(' ').isEmpty() || pin.toByteArray(Charsets.UTF_8).size > 128)) {
            mutableNotice.value = "Cannot send safely because this phone's saved key is missing."
            return false
        }
        val transition = ChatStateMachine.send(
            messages = mutableMessages.value,
            messageId = UUID.randomUUID().toString(),
            content = content,
            nowElapsedMillis = now(),
            lifetimeSeconds = mutableSettings.value.lifetimeSeconds,
            // A chat with a saved conversation can keep a message for a peer that is away. The
            // preview, which stores nothing, keeps the old "removed in 30 seconds" behaviour.
            queueWhenUndelivered = conversationStore != null && mutableConversationKey.value != null,
        )
        if (transition.outbound.isEmpty()) return false
        val previousMessages = mutableMessages.value
        val previousTimestamps = firstStoredAt.toMap()
        mutableMessages.value = transition.messages.map { message ->
            if (message.id == transition.outbound.first().messageId) message.copy(peerPin = pin, timelineMillis = timelineNow()) else message
        }
        mutableNow.value = now()
        // A local queue is only a promise if its encrypted write succeeded. Do not clear the
        // composer or attempt transmission when storage is full, broken, or unavailable.
        if (!persist()) {
            mutableMessages.value = previousMessages
            firstStoredAt.clear()
            firstStoredAt.putAll(previousTimestamps)
            return false
        }
        sendOnce(transition.outbound, mutableMessages.value, device, savedConversation)
        return true
    }

    /** Retry saved messages only in the currently open conversation. Delivery requires an ack. */
    fun flushQueuedForPeer(deviceId: String) {
        if (!flushingQueue.compareAndSet(false, true)) return
        viewModelScope.launch {
            try {
                val key = mutableConversationKey.value ?: return@launch
                if (peerDeviceIdFor(key) != deviceId || persistSuspended) return@launch
                val queued = mutableMessages.value.filter { ChatTimerPolicy.isQueued(it.isFromLocalUser, it.deliveryState) }
                for (message in queued) {
                    if (mutableConversationKey.value != key || persistSuspended) break
                    // A legacy item or one addressed to an older key must not block later items
                    // for the currently verified peer, and must never be sent to that new key.
                    if (message.peerPin == null || !transport.isCurrentPeer(message.peerPin)) continue
                    if (mutableMessages.value.none { it.id == message.id && ChatTimerPolicy.isQueued(it.isFromLocalUser, it.deliveryState) }) continue
                    val lifetime = message.configuredViewSeconds.toLong()
                    val payload = DecryptedChatPayload.ChatMessagePayload(
                        message.id, message.configuredViewSeconds, message.content, lifetime,
                    )
                    // Transport success only means the frame was queued locally, not that the peer
                    // received it. Keep it until an authenticated DeliveryAck arrives.
                    if (!sendQueuedMessage(payload, deviceId)) break
                }
            } finally { flushingQueue.set(false) }
        }
    }

    private suspend fun sendQueuedMessage(payload: DecryptedChatPayload.ChatMessagePayload, deviceId: String): Boolean =
        textSendMutex.withLock {
            // Check again after waiting for the send lock, not only when the job was scheduled.
            if (persistSuspended || mutableConversationKey.value?.let { peerDeviceIdFor(it) } != deviceId) return@withLock false
            val message = mutableMessages.value.firstOrNull {
                it.id == payload.messageId && ChatTimerPolicy.isQueued(it.isFromLocalUser, it.deliveryState)
            } ?: return@withLock false
            val pin = message.peerPin ?: return@withLock false
            transport.sendMlsApplicationMessageToPinnedPeer(payload, pin)
        }

    private fun handleIncoming(payload: DecryptedChatPayload, peer: String, peerPin: String): Boolean {
        // A retry must not resurrect a message whose local deletion is awaiting confirmation.
        if (payload is DecryptedChatPayload.ChatMessagePayload && mutablePendingDeletions.value.any {
                it.peerDeviceId == peer && it.messageId == payload.messageId
            }) {
            retryPendingDeletions()
            return true // already durably suppressed by a deletion intent
        }
        // A remote deletion needs to erase attachments and confirm, so it has its own path.
        if (payload is DecryptedChatPayload.DeleteEverywhere) {
            viewModelScope.launch { applyRemoteDeletion(payload, peerPin) }
            return true
        }
        val existing = mutableMessages.value.firstOrNull { it.id == payload.messageId }
        // Control frames and duplicate messages must belong to the identity recorded with the
        // original message. Legacy history has no key and cannot be safely matched to a new one.
        if (conversationStore != null && existing != null && existing.peerPin != peerPin) return false
        val isNewMessage = payload is DecryptedChatPayload.ChatMessagePayload && existing == null
        val transition = ChatStateMachine.receive(mutableMessages.value, payload, now(), recipientIsViewing()).let { next ->
            if (isNewMessage) next.copy(messages = next.messages.map {
                if (it.id == payload.messageId) it.copy(peerPin = peerPin, timelineMillis = timelineNow()) else it
            }) else next
        }
        val committed = commit(transition)
        if (committed && isNewMessage && transition.outbound.isNotEmpty() && mutableSettings.value.chatSoundEnabled) TonePlayer.play(mutableSettings.value.tone, getApplication())
        // A no-op transition can mean an ID conflict or a full conversation. A successful save
        // of that unchanged state does not mean the replayed message was retained.
        return committed && (payload !is DecryptedChatPayload.ChatMessagePayload || mutableMessages.value.any {
            !it.isFromLocalUser && it.id == payload.messageId && it.content == payload.content
        })
    }

    private fun commit(transition: ChatTransition): Boolean {
        val previousMessages = mutableMessages.value
        val previousTimestamps = firstStoredAt.toMap()
        // A queued message's lifetime starts on acknowledgement, not when it first entered the
        // outbox. Otherwise reopening a long-waiting message could immediately expire it.
        val queuedIds = mutableMessages.value.filter {
            ChatTimerPolicy.isQueued(it.isFromLocalUser, it.deliveryState)
        }.map { it.id }.toSet()
        val delivered = transition.messages.filter {
            it.id in queuedIds && it.isFromLocalUser && it.deliveryState == MessageDeliveryState.DELIVERED_WAITING_VIEW
        }
        if (delivered.isNotEmpty()) {
            val wallNow = runCatching { conversationStore?.nowWallClockMillis() }.getOrNull()
            if (wallNow != null) delivered.forEach { firstStoredAt[it.id] = wallNow }
        }
        mutableMessages.value = transition.messages
        mutableNow.value = now()
        // A receipt may let the other phone release its queued copy. If saving fails, roll back
        // the in-memory transition too: a retry must not be acknowledged merely because it remains
        // in RAM. The preview without a store still retains its original in-memory behavior.
        if (!persist()) {
            mutableMessages.value = previousMessages
            firstStoredAt.clear()
            firstStoredAt.putAll(previousTimestamps)
            if (transition.messages != previousMessages || transition.outbound.isNotEmpty()) {
                mutableNotice.value = "Could not save or send the message. Check storage and message size."
            }
            return false
        }
        val target = mutableConversationKey.value?.let { peerDeviceIdFor(it) }
        sendOnce(transition.outbound, previousMessages + mutableMessages.value, target,
            requireQueuedMessagePeer = mutableConversationKey.value != null)
        transition.notices.lastOrNull()?.let { notice ->
            mutableNotice.value = notice.text
            // One line, shown briefly; the chat is not a log of what used to be there.
            viewModelScope.launch {
                delay(NOTICE_VISIBLE_MILLIS)
                if (mutableNotice.value == notice.text) mutableNotice.value = null
            }
        }
        return true
    }

    private fun sendOnce(
        payloads: List<DecryptedChatPayload>,
        messageSnapshot: List<EphemeralMessage>,
        queuedMessagePeer: String? = null,
        requireQueuedMessagePeer: Boolean = false,
    ) {
        if (payloads.isEmpty()) return
        viewModelScope.launch {
            payloads.forEach { payload ->
                if (requireQueuedMessagePeer) {
                    if (queuedMessagePeer != null) {
                        if (payload is DecryptedChatPayload.ChatMessagePayload) sendQueuedMessage(payload, queuedMessagePeer)
                        else {
                            // For an expiry the message is already removed; use its captured pin,
                            // never the current identity for a device whose key may have changed.
                            val pin = messageSnapshot.firstOrNull { it.id == payload.messageId }?.peerPin
                            if (pin != null && mutableConversationKey.value?.let { peerDeviceIdFor(it) } == queuedMessagePeer)
                                transport.sendMlsApplicationMessageToPinnedPeer(payload, pin)
                        }
                    }
                } else transport.sendMlsApplicationMessage(payload)
            }
        }
    }

    private fun updateSettings(next: PreviewSettings) {
        val clean = next.sanitized()
        mutableSettings.value = clean
        settingsStore.save(clean)
    }

    private fun now(): Long = SystemClock.elapsedRealtime()

    private companion object {
        const val NOTICE_VISIBLE_MILLIS = 6_000L
        const val TICK_MILLIS = 250L
        const val QUEUED_RETRY_MILLIS = 15_000L
    }

    /**
     * The ViewModel leaving scope is a UI event, not a decision to hang up.
     *
     * This used to call `transport.closeSession()`, which ends the relay session on a Connected
     * state. Any screen that replaced the chat — the connection check, the guide, settings — removed
     * the chat composable, cleared this ViewModel, and silently hung up on the other phone; a file
     * transfer in flight died with it. The owner found that by tapping the connection-check icon
     * during a 14 MB transfer.
     *
     * Ending a chat is now only ever an explicit act: the inactivity policy in the session, the
     * transport owner, or process death. [clearConversation] still runs whenever the session itself
     * reports that it is no longer connected, so nothing is left on screen after a real hang-up.
     * Nothing is cleared here either: if the ViewModel is recreated, the saved conversation is still
     * on disk to reopen.
     */
    override fun onCleared() {
        mutableComposer.value = emptyList()
        super.onCleared()
    }
}
