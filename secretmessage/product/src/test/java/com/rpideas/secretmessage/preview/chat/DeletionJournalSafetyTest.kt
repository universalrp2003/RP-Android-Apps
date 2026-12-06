package com.rpideas.secretmessage.preview.chat

import org.junit.Assert.assertEquals
import org.junit.Test

class DeletionJournalSafetyTest {
    @Test fun fullJournalNeverDiscardsAnUnconfirmedIntent() {
        val entries = (0 until DeletionJournal.MAX_ENTRIES).map {
            PendingDeletion("peer", "id-$it", emptyList(), 1_000L)
        }
        assertEquals(entries, DeletionJournal.add(entries, "peer", "new", emptyList(), 2_000L))
        val refreshed = DeletionJournal.add(entries, "peer", "id-0", listOf("asset"), 2_000L)
        assertEquals(entries.size, refreshed.size)
        assertEquals(listOf("asset"), refreshed.single { it.messageId == "id-0" }.assetKeys)
    }
}
