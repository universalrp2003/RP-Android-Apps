package com.rpideas.secretmessage.preview.store

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The rules the encrypted store relies on: names that stay inside it, and a real size cap. */
class MessageStoreFormatTest {
    @Test
    fun `a file name is built from a hash and stays in its directory`() {
        val name = MessageStoreFormat.conversationFileName("abc123")
        assertEquals("chat-abc123.bin", name)
        assertFalse(name.contains('/'))
        assertFalse(name.contains(".."))
    }

    @Test(expected = IllegalArgumentException::class)
    fun `a name with a path separator is refused`() {
        MessageStoreFormat.conversationFileName("../../etc/passwd")
    }

    @Test(expected = IllegalArgumentException::class)
    fun `an empty key is refused`() {
        MessageStoreFormat.conversationFileName("")
    }

    @Test
    fun `only its own files are recognised`() {
        assertTrue(MessageStoreFormat.isConversationFile("chat-abc123.bin"))
        assertFalse(MessageStoreFormat.isConversationFile("chat-abc123.txt"))
        assertFalse(MessageStoreFormat.isConversationFile("other.bin"))
        assertFalse(MessageStoreFormat.isConversationFile("chat-../x.bin"))
    }

    @Test
    fun `a message expires at its own lifetime, not a global one`() {
        val stored = 1_000L
        assertEquals(stored + 300_000L, MessageStoreFormat.expiresAt(stored, 300L))
        assertFalse(MessageStoreFormat.isExpired(stored + 299_999L, stored, 300L))
        assertTrue(MessageStoreFormat.isExpired(stored + 300_000L, stored, 300L))
        // A week-long message is still alive after a day.
        assertFalse(MessageStoreFormat.isExpired(stored + 86_400_000L, stored, 7 * 86_400L))
    }

    @Test
    fun `the quota refuses an oversized write rather than filling the phone`() {
        assertTrue(MessageStoreFormat.withinQuota(0, 1_024))
        assertFalse(MessageStoreFormat.withinQuota(0, MessageStoreFormat.MAX_STORE_BYTES + 1))
        assertFalse(MessageStoreFormat.withinQuota(0, MessageStoreFormat.MAX_RECORD_BYTES + 1))
        assertFalse(MessageStoreFormat.withinQuota(0, -1))
    }

    @Test
    fun `the quota accounts for what is already stored`() {
        val almostFull = MessageStoreFormat.MAX_STORE_BYTES - 10
        assertFalse(MessageStoreFormat.withinQuota(almostFull, 100))
        assertTrue(MessageStoreFormat.withinQuota(almostFull, 10))
    }
}
