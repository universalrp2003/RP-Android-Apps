package com.rpideas.secretmessage.wifitest

import org.junit.Assert.*
import org.junit.Test

class InitialMediaTransportTest {
    private val policy = InitialMediaTransport()
    private val disconnected = InitialMediaTransport.State.DISCONNECTED

    @Test fun initialDisconnectionCanExpireOnlyOnce() {
        val wait = policy.changed(disconnected) as InitialMediaTransport.Action.Wait
        assertEquals(InitialMediaTransport.Action.None, policy.changed(disconnected))
        assertTrue(policy.expired(wait.token))
        assertFalse(policy.expired(wait.token))
        assertEquals(8_000L, InitialMediaTransport.GRACE_MS)
    }

    @Test fun initialDisconnectionCanRecoverAndOldTimerCannotStopCall() {
        val wait = policy.changed(disconnected) as InitialMediaTransport.Action.Wait
        assertEquals(InitialMediaTransport.Action.Connected, policy.changed(InitialMediaTransport.State.CONNECTED))
        assertFalse(policy.expired(wait.token))
        assertEquals(InitialMediaTransport.Action.Stop(disconnected), policy.changed(disconnected))
    }

    @Test fun aNewConnectionAttemptInvalidatesThePreviousTimer() {
        val first = policy.changed(disconnected) as InitialMediaTransport.Action.Wait
        assertEquals(InitialMediaTransport.Action.None, policy.changed(InitialMediaTransport.State.CONNECTING))
        val second = policy.changed(disconnected) as InitialMediaTransport.Action.Wait
        assertFalse(policy.expired(first.token))
        assertTrue(policy.expired(second.token))
    }

    @Test fun hardFailureAndCloseNeverWaitOrAllowOldTimers() {
        for (terminal in listOf(InitialMediaTransport.State.FAILED, InitialMediaTransport.State.CLOSED)) {
            val p = InitialMediaTransport()
            val wait = p.changed(disconnected) as InitialMediaTransport.Action.Wait
            assertEquals(InitialMediaTransport.Action.Stop(terminal), p.changed(terminal))
            assertFalse(p.expired(wait.token))
        }
    }
}
