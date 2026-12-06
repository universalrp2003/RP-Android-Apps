package com.rpideas.secretmessage.wifitest

import com.rpideas.secretmessage.preview.model.DecryptedChatPayload
import com.rpideas.secretmessage.preview.model.InlineSegment
import com.rpideas.secretmessage.preview.model.MessageContent
import org.junit.After
import org.junit.Assert.*
import org.junit.Test

class AwayInboxPeerTest {
    private val alice = "0123456789abcdef " + "a".repeat(64)
    private val changedAlice = "0123456789abcdef " + "c".repeat(64)
    private val bob = "fedcba9876543210 " + "b".repeat(64)
    private fun message(id: String) = DecryptedChatPayload.ChatMessagePayload(
        id, 60, MessageContent(inlineSegments = listOf(InlineSegment.EnglishText("hello"))), 60L,
    )

    @After fun clear() = AwayInbox.clear()

    @Test fun snapshotDoesNotConsumeAndAckRemovesOnlyTheExactLiveEntry() {
        AwayInbox.clear()
        AwayInbox.add(message("same"), alice, null, 0)
        AwayInbox.add(message("same"), bob, null, 0)
        AwayInbox.add(message("expired"), alice, null, 0)
        val live = checkNotNull(AwayInbox.add(message("live"), alice, null, 60_000))
        assertEquals(listOf(live), AwayInbox.pendingForPeer(alice, 60_001))
        assertEquals(4, AwayInbox.count()) // even an attempted delivery did not consume it
        assertTrue(AwayInbox.acknowledge(live))
        assertFalse(AwayInbox.acknowledge(live))
        assertEquals(listOf(alice, bob, alice), AwayInbox.entries.value.map { it.fromPeerPin })
        assertEquals(3, AwayInbox.sweep(60_001).size)
    }

    @Test fun ackCannotConsumeAnotherPeersMessageWithTheSameId() {
        AwayInbox.clear()
        val first = checkNotNull(AwayInbox.add(message("same"), alice, null, 100))
        AwayInbox.add(message("same"), bob, null, 100)
        assertTrue(AwayInbox.acknowledge(first))
        assertEquals(listOf(bob), AwayInbox.entries.value.map { it.fromPeerPin })
    }

    @Test fun changedSigningKeyCannotReplayOrReplaceTheOldKeyInbox() {
        AwayInbox.clear()
        AwayInbox.add(message("same"), alice, null, 100)
        val changed = checkNotNull(AwayInbox.add(message("same"), changedAlice, null, 100))
        assertEquals(listOf(changed), AwayInbox.pendingForPeer(changedAlice, 101))
        assertTrue(AwayInbox.acknowledge(changed))
        assertEquals(listOf(alice), AwayInbox.entries.value.map { it.fromPeerPin })
        assertNull(AwayInbox.add(message("bad"), "0123456789abcdef invalid", null, 100))
    }

    @Test fun chosenLifetimeNotTheObsoleteFiveMinuteTimer() {
        AwayInbox.clear()
        val oneWeek = message("week").copy(lifetimeSeconds = 604_800L)
        val entry = checkNotNull(AwayInbox.add(oneWeek, alice, null, 100))
        assertEquals(604_800_100L, entry.expiresAtElapsed())
        assertFalse(entry.expired(300_100))
        assertTrue(AwayInbox.sweep(300_100).isEmpty())
        assertEquals(listOf(entry), AwayInbox.sweep(604_800_100L))
        assertFalse(entry.persisted) // an unsaved expiry must not delete the sender's queue
    }

    @Test fun onlyTheActualSavedEntryCanBeMarkedPersisted() {
        AwayInbox.clear()
        val first = checkNotNull(AwayInbox.add(message("same"), alice, null, 100))
        assertTrue(AwayInbox.markPersisted(first))
        assertTrue(first.persisted)
        AwayInbox.clear()
        val replacement = checkNotNull(AwayInbox.add(message("same"), alice, null, 200))
        assertFalse(AwayInbox.markPersisted(first))
        assertFalse(replacement.persisted)
    }

    @Test fun retryDoesNotResetExpiryOrLetOldCallbackRemoveNewArrival() {
        AwayInbox.clear()
        val first = checkNotNull(AwayInbox.add(message("same"), alice, null, 100))
        assertSame(first, AwayInbox.add(message("same"), alice, null, 200))
        assertEquals(100L, first.receivedAtElapsed)
        AwayInbox.clear()
        val replacement = checkNotNull(AwayInbox.add(message("same"), alice, null, 200))
        assertFalse(AwayInbox.acknowledge(first))
        assertEquals(listOf(replacement), AwayInbox.pendingForPeer(alice, 201))
    }
}
