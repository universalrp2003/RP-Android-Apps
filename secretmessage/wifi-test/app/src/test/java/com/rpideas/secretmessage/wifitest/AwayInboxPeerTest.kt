package com.rpideas.secretmessage.wifitest

import com.rpideas.secretmessage.preview.model.DecryptedChatPayload
import com.rpideas.secretmessage.preview.model.InlineSegment
import com.rpideas.secretmessage.preview.model.MessageContent
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AwayInboxPeerTest {
    private val alice = "0123456789abcdef " + "a".repeat(64)
    private val changedAlice = "0123456789abcdef " + "c".repeat(64)
    private val bob = "fedcba9876543210 " + "b".repeat(64)
    private fun message(id: String) = DecryptedChatPayload.ChatMessagePayload(
        id, 60, MessageContent(inlineSegments = listOf(InlineSegment.EnglishText("hello"))), 60L,
    )

    @After fun clear() = AwayInbox.clear()

    @Test fun replayRemovesOnlyLiveEntriesFromTheSelectedPeer() {
        AwayInbox.clear()
        AwayInbox.add(message("same"), alice, null, 0)
        AwayInbox.add(message("same"), bob, null, 0)
        AwayInbox.add(message("expired"), alice, null, 0)
        AwayInbox.add(message("live"), alice, null, 300_000)
        assertEquals(listOf("live"), AwayInbox.takeForPeer(alice, 300_001).map { it.id })
        assertEquals(listOf(alice, bob, alice), AwayInbox.entries.value.map { it.fromPeerPin })
        assertEquals(3, AwayInbox.sweep(300_001).size)
    }

    @Test fun replayDoesNotConsumeAnotherPeersMessageWithTheSameId() {
        AwayInbox.clear()
        AwayInbox.add(message("same"), alice, null, 100)
        AwayInbox.add(message("same"), bob, null, 100)
        assertEquals(listOf(alice), AwayInbox.takeForPeer(alice, 101).map { it.fromPeerPin })
        assertEquals(listOf(bob), AwayInbox.entries.value.map { it.fromPeerPin })
    }

    @Test fun changedSigningKeyCannotReplayOrReplaceTheOldKeyInbox() {
        AwayInbox.clear()
        AwayInbox.add(message("same"), alice, null, 100)
        AwayInbox.add(message("same"), changedAlice, null, 100)
        assertEquals(listOf(changedAlice), AwayInbox.takeForPeer(changedAlice, 101).map { it.fromPeerPin })
        assertEquals(listOf(alice), AwayInbox.entries.value.map { it.fromPeerPin })
        assertNull(AwayInbox.add(message("bad"), "0123456789abcdef invalid", null, 100))
    }
}
