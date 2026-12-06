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

class DeletionJournalPinCodecTest {
    @Test fun pinsSurviveRoundTripAndConfirmationsCannotCrossKeys() {
        val pin = "peer " + "a".repeat(64)
        val pending = PendingDeletion("peer", "message", listOf("asset"), 1000, peerPin = pin)
        val bytes = com.rpideas.secretmessage.preview.store.DeletionJournalCodec.encode(listOf(pending))
        assertEquals(listOf(pending), com.rpideas.secretmessage.preview.store.DeletionJournalCodec.decode(bytes))
        assertEquals(listOf(pending), DeletionSync.afterConfirmed(listOf(pending), "peer", "message", "peer " + "b".repeat(64)))
        assertEquals(emptyList<PendingDeletion>(), DeletionSync.afterConfirmed(listOf(pending), "peer", "message", pin))
    }

    @Test fun legacyJournalLoadsWithoutInventingAKey() {
        val bytes = java.io.ByteArrayOutputStream()
        java.io.DataOutputStream(bytes).use { out ->
            out.writeByte(1); out.writeInt(1)
            for (value in listOf("peer", "message")) {
                val encoded = value.toByteArray(Charsets.UTF_8)
                out.writeInt(encoded.size); out.write(encoded)
            }
            out.writeInt(0); out.writeLong(1000); out.writeInt(0)
        }
        val loaded = checkNotNull(com.rpideas.secretmessage.preview.store.DeletionJournalCodec.decode(bytes.toByteArray()))
        assertEquals(listOf(PendingDeletion("peer", "message", emptyList(), 1000)), loaded)
        assertEquals(loaded, DeletionSync.afterConfirmed(loaded, "peer", "message", "peer key"))
    }

    @Test fun encodingRefusesTruncatedPins() {
        val entry = PendingDeletion("peer", "message", emptyList(), 1000, peerPin = "peer " + "a".repeat(130))
        org.junit.Assert.assertTrue(runCatching {
            com.rpideas.secretmessage.preview.store.DeletionJournalCodec.encode(listOf(entry))
        }.isFailure)
    }
}
