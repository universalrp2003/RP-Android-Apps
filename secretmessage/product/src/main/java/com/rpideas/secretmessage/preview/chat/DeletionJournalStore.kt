package com.rpideas.secretmessage.preview.chat

/**
 * Where pending deletions live between runs.
 *
 * Same shape and same reasoning as [ConversationStore]: the chat module does not know about
 * Android, and a build with no implementation keeps nothing. The Phone to Phone app backs this with
 * the same encrypted store, because a tombstone names a message and a contact — even without the
 * message text, that is not something to leave in the clear.
 *
 * Every method is best-effort. A broken journal must not stop a chat working; it only means a
 * deletion might have to be made again.
 */
interface DeletionJournalStore {
    /** The saved queue, already pruned of entries too old to be worth sending. */
    fun load(): List<PendingDeletion>

    /** Replace the queue. False means the write did not happen. */
    fun save(entries: List<PendingDeletion>): Boolean

    /** The wall clock, supplied here so the chat module never reads one itself. */
    fun nowWallClockMillis(): Long
}
