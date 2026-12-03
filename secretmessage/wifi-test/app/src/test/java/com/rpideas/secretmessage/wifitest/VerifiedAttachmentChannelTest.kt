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

    @Test fun invalidFramesNeverReachMlsAndFailureIsReported() {
        var calls = 0
        val channel = VerifiedAttachmentChannel { calls++; false }
        val handle = channel.openVerified(peer)!!
        val invalid = AttachmentSignalCodec.Frame.Control("bad", AttachmentSignalCodec.ControlKind.CANCEL)
        assertFalse(channel.send(handle, invalid)); assertEquals(0, calls)
        assertFalse(channel.send(handle, frame)); assertEquals(1, calls)
        channel.close()
    }
}
