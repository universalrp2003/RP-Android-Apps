package com.rpideas.secretmessage.preview.store

/**
 * The on-disk shape of a saved conversation, and the rules that keep it honest.
 *
 * Version 1.1.0 never wrote a message down. This is the deliberate reversal the owner asked for:
 * messages and received files are kept, encrypted, so a conversation survives closing the app and
 * a voice note can be played tomorrow. What has *not* changed is the boundary — the ciphertext and
 * the keys never leave the app's private directory, and the only way anything becomes readable to
 * another application is a deliberate Save into Downloads.
 *
 * The rules encoded here are the ones worth testing without Android:
 *  - one version marker, so an older build deletes rather than guesses;
 *  - a hard size cap, so a corrupted or hostile record cannot fill the phone;
 *  - a filename that cannot escape its directory;
 *  - an expiry check that is given the clock rather than reading one, so it is testable and cannot
 *    disagree with the chat's own timer.
 */
object MessageStoreFormat {
    /** Bumped when the plaintext layout changes. An unknown version is deleted, never parsed. */
    const val VERSION = 1

    /** One conversation file per saved phone, named by a hash of its device ID. */
    const val FILE_PREFIX = "chat-"
    const val FILE_SUFFIX = ".bin"

    /** A single record is capped at 1 MiB; a voice note is referenced by name, not inlined. */
    const val MAX_RECORD_BYTES = 1L * 1024 * 1024

    /** Total on-disk budget for all conversations plus stored files. */
    const val MAX_STORE_BYTES = 512L * 1024 * 1024

    /** At most this many conversations are kept; the least recently used is dropped first. */
    const val MAX_CONVERSATIONS = 50

    /**
     * The file name for a conversation. [deviceIdHash] must already be a hex digest: taking a raw
     * device ID would let a crafted value contain a path separator.
     */
    fun conversationFileName(deviceIdHash: String): String {
        require(deviceIdHash.isNotEmpty() && deviceIdHash.all { it.isLetterOrDigit() }) {
            "conversation key must be alphanumeric"
        }
        return FILE_PREFIX + deviceIdHash + FILE_SUFFIX
    }

    /** True when [name] is a conversation file this format owns, so cleanup cannot delete others. */
    fun isConversationFile(name: String): Boolean =
        name.startsWith(FILE_PREFIX) && name.endsWith(FILE_SUFFIX) &&
            name.removePrefix(FILE_PREFIX).removeSuffix(FILE_SUFFIX).all { it.isLetterOrDigit() }

    /** How long a stored item lives, given the setting and when it was stored. */
    fun expiresAt(storedAtMillis: Long, lifetimeSeconds: Long): Long =
        storedAtMillis + lifetimeSeconds * 1_000L

    fun isExpired(nowMillis: Long, storedAtMillis: Long, lifetimeSeconds: Long): Boolean =
        nowMillis >= expiresAt(storedAtMillis, lifetimeSeconds)

    /**
     * A deliberately blunt quota check. Called before writing, so a store that is already full
     * fails a write instead of filling the phone and taking the rest of the app down with it.
     */
    fun withinQuota(currentBytes: Long, addedBytes: Long): Boolean =
        addedBytes in 0..MAX_RECORD_BYTES && currentBytes + addedBytes <= MAX_STORE_BYTES
}
