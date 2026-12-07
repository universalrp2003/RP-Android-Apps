package com.rpideas.secretmessage.preview.chat

/**
 * Where pending deletions live between runs.
 *
 * Same shape and same reasoning as [ConversationStore]: the chat module does not know about
 * Android, and a build with no implementation keeps nothing. The Phone to Phone app backs this with
 * the same encrypted store, because a tombstone names a message and a contact — even without the
 * message text, that is not something to leave in the clear.
 *
 * An unreadable existing journal is not an empty queue: overwriting it would lose pending deletions.
 */
sealed interface DeletionJournalLoadResult {
    data object Missing : DeletionJournalLoadResult
    data object Unreadable : DeletionJournalLoadResult
    data class Loaded(val entries: List<PendingDeletion>) : DeletionJournalLoadResult
}

interface DeletionJournalStore {
    /** The saved queue, already pruned of entries too old to be worth sending. */
    fun load(): List<PendingDeletion>

    /** Override where an existing damaged record can be distinguished from a missing record. */
    fun loadResult(): DeletionJournalLoadResult = DeletionJournalLoadResult.Loaded(load())

    /** Replace the queue. False means the write did not happen. */
    fun save(entries: List<PendingDeletion>): Boolean

    /** The wall clock, supplied here so the chat module never reads one itself. */
    fun nowWallClockMillis(): Long
}
