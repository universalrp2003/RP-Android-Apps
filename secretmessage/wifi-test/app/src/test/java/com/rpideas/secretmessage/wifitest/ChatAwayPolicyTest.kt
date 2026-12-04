package com.rpideas.secretmessage.wifitest

import org.junit.Assert.*
import org.junit.Test

class ChatAwayPolicyTest {
    private fun check(since: Long?, now: Long, connected: Boolean = true, visible: Boolean = false, busy: Boolean = false) =
        ChatAwayPolicy.update(since, connected, visible, busy, now)

    @Test fun awayEndsAtThreeMinutesAndNotBefore() {
        val start = check(null, 100).since
        assertEquals(100L, start)
        assertFalse(check(start, 180_099).end)
        assertTrue(check(start, 180_100).end)
    }
    @Test fun returnAndSessionChangeClearTheDeadline() {
        assertNull(check(100, 20_000, visible = true).since)
        assertNull(check(100, 20_000, connected = false).since)
        assertFalse(check(null, 200_000).end)
    }
    @Test fun callAndTransferSuspendAndRearmFromTheirEnd() {
        assertNull(check(100, 180_100, busy = true).since)
        val restarted = check(null, 200_000).since
        assertEquals(200_000L, restarted)
        assertFalse(check(restarted, 379_999).end)
        assertTrue(check(restarted, 380_000).end)
    }
    @Test fun clockResetNeverExpiresNewSession() {
        assertEquals(50L, check(100, 50).since)
        assertFalse(check(100, 50).end)
    }
}
