package com.rpideas.secretmessage.wifitest

import org.junit.Assert.*
import org.junit.Test

class VerifiedAttachmentChannelTest {
    private val peer = "0123456789abcdef " + "a".repeat(64)
    private val id = "0123456789abcdef0123456789abcdef"
    private val frame = AttachmentSignalCodec.Frame.Control(id, AttachmentSignalCodec.ControlKind.ACCEPT)
    private class Listener : VerifiedAttachmentChannel.Listener {
        var frames = 0; var closes = 0
        override fun onFrame(handle: VerifiedAttachmentChannel.Handle, frame: AttachmentSignalCodec.Frame) { frames++ }
        override fun onClosed(handle: VerifiedAttachmentChannel.Handle) { closes++ }
    }

    @Test fun sendsAndReceivesOnlyForCurrentVerifiedSession() {
        val sent = ArrayList<String>()
        val channel = VerifiedAttachmentChannel { sent.add(it); true }
        assertNull(channel.openVerified("not verified"))
        val first = channel.openVerified(peer)!!
        assertNull(channel.openVerified(peer))
        val listener = Listener()
        assertTrue(channel.attach(first, listener)); assertFalse(channel.attach(first, Listener()))
        assertTrue(channel.send(first, frame)); assertEquals(1, sent.size)
        assertTrue(channel.receive(sent.single())); assertEquals(1, listener.frames)
        assertFalse(channel.receive("invalid"))
        channel.close(); channel.close(); assertEquals(1, listener.closes)
        assertFalse(channel.send(first, frame)); assertTrue(channel.receive(sent.single()))
        assertEquals(1, listener.frames)
        val second = channel.openVerified(peer)!!
        assertNotEquals(first, second)
        assertFalse(channel.attach(first, listener)); assertFalse(channel.send(first, frame))
        assertTrue(channel.attach(second, listener))
        channel.detach(first, listener) // stale UI cannot detach the replacement
        assertTrue(channel.receive(sent.single())); assertEquals(2, listener.frames)
        channel.close(); assertEquals(2, listener.closes)
    }

    @Test fun oldSendBlockedAtSessionLockCannotEnterReplacementSession() {
        val sessionLock = Any()
        val entered = java.util.concurrent.CountDownLatch(1)
        val finished = java.util.concurrent.CountDownLatch(1)
        var sent = false
        var result = true
        lateinit var channel: VerifiedAttachmentChannel
        channel = VerifiedAttachmentChannel.withBoundSend { handle, _ ->
            entered.countDown()
            synchronized(sessionLock) {
                if (channel.handle() != handle) false else { sent = true; true }
            }
        }
        val first = channel.openVerified(peer)!!
        synchronized(sessionLock) {
            Thread { result = channel.send(first, frame); finished.countDown() }.start()
            assertTrue(entered.await(5, java.util.concurrent.TimeUnit.SECONDS))
            channel.close()
            assertNotEquals(first, channel.openVerified(peer))
        }
        assertTrue(finished.await(5, java.util.concurrent.TimeUnit.SECONDS))
        assertFalse(result); assertFalse(sent)
        channel.close()
    }

    @Test fun invalidFramesNeverReachMlsAndFailureIsReported() {
        var calls = 0
        val channel = VerifiedAttachmentChannel { calls++; false }
        val handle = channel.openVerified(peer)!!
        val invalid = AttachmentSignalCodec.Frame.Control("bad", AttachmentSignalCodec.ControlKind.CANCEL)
        assertFalse(channel.send(handle, invalid)); assertEquals(0, calls)
        assertFalse(channel.send(handle, frame)); assertEquals(1, calls)
        channel.close()
    }
    @Test fun resumeCapabilityIsBoundToOneVerifiedSessionAndNeverAssumed() {
        val sent = ArrayList<String>()
        val channel = VerifiedAttachmentChannel { sent.add(it); true }
        val first = channel.openVerified(peer)!!
        assertFalse(channel.peerSupportsResume(first))
        assertFalse(channel.receiveCapability(first, "invalid"))
        assertTrue(channel.announceResume(first))
        val announcement = sent.single()
        assertNull(PayloadCodec.decode(announcement)) // never a chat payload to old decoders
        assertNull(AttachmentSignalCodec.decode(announcement))
        assertTrue(channel.receiveCapability(null, announcement))
        assertFalse(channel.peerSupportsResume(first))
        assertTrue(channel.receiveCapability(first.copy(generation = 99), announcement))
        assertFalse(channel.peerSupportsResume(first))
        assertTrue(channel.receiveCapability(first, announcement))
        assertTrue(channel.peerSupportsResume(first))
        channel.close()
        assertFalse(channel.peerSupportsResume(first))
        assertFalse(channel.announceResume(first))
        val second = channel.openVerified(peer)!!
        assertFalse(channel.peerSupportsResume(second))
        assertTrue(channel.receiveCapability(first, announcement)) // stale dispatch cannot enable it
        assertFalse(channel.peerSupportsResume(second))
        assertTrue(channel.receiveCapability(second, announcement))
        assertTrue(channel.peerSupportsResume(second))
        channel.close()
        val changedKey = channel.openVerified("0123456789abcdef " + "b".repeat(64))!!
        assertFalse(channel.peerSupportsResume(changedKey))
        assertTrue(channel.receiveCapability(second, announcement))
        assertFalse(channel.peerSupportsResume(changedKey))
        channel.close()
    }

    @Test fun capabilitySendFailureDoesNotCreateRemoteSupport() {
        val channel = VerifiedAttachmentChannel { false }
        val handle = channel.openVerified(peer)!!
        assertFalse(channel.announceResume(handle))
        assertFalse(channel.peerSupportsResume(handle))
        channel.close()
    }
    @Test fun manualCapabilityIsSessionBoundAndNeverAssumed() {
        val sent = ArrayList<String>()
        val channel = VerifiedAttachmentChannel { sent.add(it); true }
        val first = channel.openVerified(peer)!!
        assertTrue(channel.announceManual(first))
        val wire = sent.single()
        assertNull(AttachmentSignalCodec.decode(wire)); assertNull(PayloadCodec.decode(wire))
        assertTrue(channel.receiveCapability(null, wire)); assertFalse(channel.peerSupportsManual(first))
        assertTrue(channel.receiveCapability(first, wire)); assertTrue(channel.peerSupportsManual(first))
        channel.close()
        val second = channel.openVerified(peer)!!
        assertTrue(channel.receiveCapability(first, wire)); assertFalse(channel.peerSupportsManual(second))
        channel.close()
    }
}
