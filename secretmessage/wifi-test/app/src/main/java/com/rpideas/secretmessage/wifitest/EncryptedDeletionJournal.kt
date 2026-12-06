package com.rpideas.secretmessage.wifitest

import android.content.Context
import com.rpideas.secretmessage.preview.chat.DeletionJournalStore
import com.rpideas.secretmessage.preview.chat.DeletionJournalLoadResult
import com.rpideas.secretmessage.preview.chat.PendingDeletion
import com.rpideas.secretmessage.preview.store.DeletionJournalCodec

/**
 * The pending-deletion queue, encrypted on disk.
 *
 * This is what makes an offline delete work: the person deletes, the message goes from their phone
 * immediately, and the intent to delete it on the other phone is written here. When the two phones
 * next connect — in the chat, or through the background service when the other phone comes back —
 * the queue is sent and only cleared once the other phone confirms.
 *
 * It is encrypted for the same reason as conversations. A tombstone carries a contact's device ID
 * and message IDs; that is not the message text, but it is still a record of who this phone talks
 * to and when something was removed, and there is no reason to leave that readable.
 */
internal class EncryptedDeletionJournal(context: Context) : DeletionJournalStore {
    private val store = EncryptedMessageStore(context)

    override fun load(): List<PendingDeletion> =
        (loadResult() as? DeletionJournalLoadResult.Loaded)?.entries.orEmpty()

    override fun loadResult(): DeletionJournalLoadResult = try {
        if (!store.deletionsExist()) DeletionJournalLoadResult.Missing
        else store.readDeletions()?.let { DeletionJournalCodec.decode(it) }
            ?.let { DeletionJournalLoadResult.Loaded(it) } ?: DeletionJournalLoadResult.Unreadable
    } catch (_: Exception) { DeletionJournalLoadResult.Unreadable }

    override fun save(entries: List<PendingDeletion>): Boolean {
        if (entries.isEmpty()) {
            // An empty queue is written as an empty record rather than deleted, so a failed write
            // here cannot be mistaken for "nothing was ever queued".
            return store.writeDeletions(DeletionJournalCodec.encode(emptyList()))
        }
        return store.writeDeletions(DeletionJournalCodec.encode(entries))
    }

    override fun nowWallClockMillis(): Long = System.currentTimeMillis()
}
