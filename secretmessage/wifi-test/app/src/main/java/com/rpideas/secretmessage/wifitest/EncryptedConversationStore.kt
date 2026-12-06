package com.rpideas.secretmessage.wifitest

import android.content.Context
import com.rpideas.secretmessage.preview.chat.ConversationLoadResult
import com.rpideas.secretmessage.preview.chat.ConversationStore
import com.rpideas.secretmessage.preview.store.ConversationCodec
import com.rpideas.secretmessage.preview.store.MessageStoreFormat

/**
 * [ConversationStore] backed by the encrypted local store.
 *
 * One encrypted file per saved phone, so opening a conversation reads only that conversation and a
 * corrupt file costs one history rather than all of them. The directory key is a truncated SHA-256
 * of the device ID, so the file names on disk do not list who this phone talks to.
 *
 * Every failure is returned, never thrown: an unwritable store must degrade to "this chat is not
 * saved" and let the person keep talking, not take the chat down.
 */
internal class EncryptedConversationStore(context: Context) : ConversationStore {
    private val store = EncryptedMessageStore(context)

    /**
     * Hash to device ID, remembered only while this process lives.
     *
     * A conversation key is a one-way hash, which is the right choice for the file name on disk —
     * but sending a deletion needs the device ID the relay knows. This map exists so the reverse
     * lookup never has to be stored: after a restart the journal still holds the device IDs it was
     * written with, so nothing is lost by the map being empty.
     */
    private val knownDevices = java.util.concurrent.ConcurrentHashMap<String, String>()

    override fun keyFor(deviceId: String): String {
        val key = store.conversationKey(deviceId)
        knownDevices[key] = deviceId
        return key
    }

    /** The device ID behind a conversation key seen in this process, or null. */
    fun deviceFor(key: String): String? = knownDevices[key]

    override fun load(key: String): List<ConversationCodec.StoredMessage>? {
        val bytes = store.readConversation(key) ?: return null
        return ConversationCodec.decode(bytes)
    }

    override fun loadResult(key: String): ConversationLoadResult = try {
        if (!store.conversationExists(key)) ConversationLoadResult.Missing
        else load(key)?.let { ConversationLoadResult.Loaded(it) } ?: ConversationLoadResult.Unreadable
    } catch (_: Exception) { ConversationLoadResult.Unreadable }

    override fun save(key: String, messages: List<ConversationCodec.StoredMessage>): Boolean {
        if (messages.isEmpty()) return deleteConversation(key)
        return store.writeConversation(key, ConversationCodec.encode(messages))
    }

    override fun deleteConversation(key: String): Boolean = store.deleteConversation(key)

    override fun isExpired(stored: ConversationCodec.StoredMessage): Boolean =
        MessageStoreFormat.isExpired(nowWallClockMillis(), stored.storedAtMillis, stored.lifetimeSeconds)

    override fun nowWallClockMillis(): Long = System.currentTimeMillis()
}
