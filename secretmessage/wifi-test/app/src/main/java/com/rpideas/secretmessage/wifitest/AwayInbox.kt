package com.rpideas.secretmessage.wifitest

import android.os.SystemClock
import com.rpideas.secretmessage.preview.model.DecryptedChatPayload
import com.rpideas.secretmessage.preview.chat.MessageLifetime
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.CopyOnWriteArrayList

/**
 * What arrives while the chat screen is **not** open.
 *
 * The owner's complaint was that a chat has to be open to receive anything. Before this, an
 * incoming message only reached the UI through the open chat's listener; if the person had left the
 * chat, the payload was counted and dropped. Now a message or a voice note that arrives while the
 * chat is closed is held here in memory so the person can be told about it and can open the chat
 * from a notification. The separate conversation listener may also save the message encrypted.
 *
 * Each in-memory reminder expires at the sender's selected lifetime, not an older fixed
 * five-minute timer. An uncommitted reminder never purges the sender's still-queued copy.
 * The encrypted conversation is the durable source of truth, not this in-memory inbox.
 *
 * Nothing here holds a message's text for display in a notification; the notification says only that
 * something arrived and from which saved label. The words are shown in the chat, not on the lock
 * screen.
 */
internal object AwayInbox {
    /** Never hold more than this; a flood must not grow memory without a bound. */
    const val MAX_ENTRIES = 50

    data class Entry(
        val id: String,
        val fromDeviceId: String,
        val fromPeerPin: String,
        val fromLabel: String?,
        val voice: Boolean,
        val picture: Boolean,
        val receivedAtElapsed: Long,
        /** The exact payload, so opening the chat can replay it through the normal path. */
        val payload: DecryptedChatPayload.ChatMessagePayload,
    ) {
        /** True only after the conversation listener confirms a durable commit. */
        @Volatile var persisted: Boolean = false
            internal set
        private val lifetimeMillis: Long = (if (payload.lifetimeSeconds > 0L)
            MessageLifetime.clampLifetime(payload.lifetimeSeconds) else MessageLifetime.DEFAULT_LIFETIME_SECONDS) * 1_000L
        fun expiresAtElapsed(): Long = if (receivedAtElapsed > Long.MAX_VALUE - lifetimeMillis) Long.MAX_VALUE
            else receivedAtElapsed + lifetimeMillis
        fun remainingMillis(nowElapsed: Long): Long = (expiresAtElapsed() - nowElapsed).coerceAtLeast(0L)
        fun expired(nowElapsed: Long): Boolean = nowElapsed >= expiresAtElapsed()
    }

    private val mutable = MutableStateFlow<List<Entry>>(emptyList())
    val entries: StateFlow<List<Entry>> = mutable.asStateFlow()

    /** Called for each item that expires, so the sender's copy can be purged. */
    private val expiryListeners = CopyOnWriteArrayList<(String) -> Unit>()

    @Volatile
    var droppedForLimit = 0
        private set

    fun onExpired(listener: (String) -> Unit) {
        expiryListeners.add(listener)
    }

    /** Stage a verified arrival; return null only for an invalid peer pin. */
    @Synchronized
    fun add(payload: DecryptedChatPayload.ChatMessagePayload, fromPeerPin: String, fromLabel: String?,
            nowElapsed: Long = SystemClock.elapsedRealtime()): Entry? {
        // A voice note arrives as an attachment, never as chat text, so a chat payload is only
        // ever text or a drawing. Voice notes have their own path ([ArrivedAttachment]).
        val fields = fromPeerPin.split(' ')
        if (fields.size != 2 || !fields[0].matches(Regex("[0-9a-f]{16}")) ||
            !fields[1].matches(Regex("[0-9a-f]{64}"))) return null
        // Retransmission cannot extend the original unread deadline or replace pending content.
        mutable.value.firstOrNull { it.id == payload.messageId && it.fromPeerPin == fromPeerPin }?.let { return it }
        val picture = payload.content.fullPictureStrokes.isNotEmpty()
        val entry = Entry(payload.messageId, fields[0], fromPeerPin, fromLabel, false, picture, nowElapsed, payload)
        val current = mutable.value.filterNot { it.id == entry.id && it.fromPeerPin == entry.fromPeerPin }
        val bounded = if (current.size >= MAX_ENTRIES) {
            droppedForLimit += 1
            current.drop(1)
        } else current
        mutable.value = bounded + entry
        return entry
    }

    /** Remove expired reminders; the sweeper decides whether a safe purge can be attempted. */
    @Synchronized
    fun sweep(nowElapsed: Long = SystemClock.elapsedRealtime()): List<Entry> {
        val all = mutable.value
        if (all.isEmpty()) return emptyList()
        val (alive, expired) = all.partition { !it.expired(nowElapsed) }
        if (expired.isEmpty()) return emptyList()
        mutable.value = alive
        for (entry in expired) for (listener in expiryListeners) runCatching { listener(entry.id) }
        return expired
    }

    /** Snapshot only live items for the exact key; a snapshot does not consume them. */
    fun pendingForPeer(peerPin: String, nowElapsed: Long = SystemClock.elapsedRealtime()): List<Entry> = synchronized(this) {
        mutable.value.filter { it.fromPeerPin == peerPin && !it.expired(nowElapsed) }
    }

    /** A delayed save must not mark a newer same-ID reminder as persisted. */
    fun markPersisted(entry: Entry): Boolean = synchronized(this) {
        if (mutable.value.none { it === entry }) false else { entry.persisted = true; true }
    }

    /** Acknowledge only this exact snapshot, not a newer same-ID arrival that replaced it. */
    fun acknowledge(entry: Entry): Boolean = synchronized(this) {
        val index = mutable.value.indexOfFirst { it === entry }
        if (index < 0) false else {
            mutable.value = mutable.value.toMutableList().apply { removeAt(index) }
            true
        }
    }

    fun clear() = synchronized(this) { mutable.value = emptyList() }

    fun count(): Int = mutable.value.size

    /**
     * The notification line. Deliberately says how many and for how long, never the words, and says
     * plainly that they will disappear — an expiring message that looks permanent is the worse bug.
     */
    fun notificationText(count: Int, remainingMillis: Long, discreet: Boolean, from: String?): String {
        if (count <= 0) return ""
        val seconds = (remainingMillis.coerceAtLeast(0L) + 999L) / 1_000L
        val clock = when {
            seconds >= 86_400L -> tr("{0} days {1} hours", seconds / 86_400L, (seconds % 86_400L) / 3_600L)
            seconds >= 3_600L -> tr("{0} hours {1} minutes", seconds / 3_600L, (seconds % 3_600L) / 60L)
            else -> IncomingCallSurface.mmss(remainingMillis)
        }
        return when {
            discreet -> tr("{0} new message(s). Opens for {1} more.", count, clock)
            count == 1 && from != null -> tr("1 new message from {0}. Opens for {1} more.", from, clock)
            count == 1 -> tr("1 new message. Opens for {0} more.", clock)
            else -> tr("{0} new messages. Opens for {1} more.", count, clock)
        }
    }
}
