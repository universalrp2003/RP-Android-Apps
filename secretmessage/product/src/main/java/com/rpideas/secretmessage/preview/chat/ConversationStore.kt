package com.rpideas.secretmessage.preview.chat

import com.rpideas.secretmessage.preview.store.ConversationCodec

/**
 * The seam between the chat and wherever a conversation is saved.
 *
 * The chat module deliberately does not know about Android files or Keystore, so the promise
 * "nothing is written down" remains the default: without an implementation installed, a
 * conversation exists only in memory and disappears when the app closes. The Phone to Phone app
 * installs an encrypted implementation; a build that must not persist simply does not.
 *
 * A store that fails must fail *visibly*: [save] returns false rather than throwing, and the chat
 * surfaces that as "this conversation could not be saved", because a silent failure would teach
 * someone to trust a history that is not there.
 */
sealed interface ConversationLoadResult {
    data object Missing : ConversationLoadResult
    data object Unreadable : ConversationLoadResult
    data class Loaded(val messages: List<ConversationCodec.StoredMessage>) : ConversationLoadResult
}

interface ConversationStore {
    /** A stable, non-reversible directory key for a device ID. Never the device ID itself. */
    fun keyFor(deviceId: String): String

    /** The saved conversation, or null when there is none or it cannot be authenticated. */
    fun load(key: String): List<ConversationCodec.StoredMessage>?

    /** Distinguish no history from damaged/unreadable history so it cannot be overwritten. */
    fun loadResult(key: String): ConversationLoadResult =
        load(key)?.let { ConversationLoadResult.Loaded(it) } ?: ConversationLoadResult.Missing

    /** Replace the saved conversation. False means the save did not happen. */
    fun save(key: String, messages: List<ConversationCodec.StoredMessage>): Boolean

    /** Erase the saved conversation. */
    fun deleteConversation(key: String): Boolean

    /** True when a stored message has outlived its lifetime now. The store owns the clock. */
    fun isExpired(stored: ConversationCodec.StoredMessage): Boolean

    /** The wall-clock time, supplied by the store so the chat module never reads a clock itself. */
    fun nowWallClockMillis(): Long
}
