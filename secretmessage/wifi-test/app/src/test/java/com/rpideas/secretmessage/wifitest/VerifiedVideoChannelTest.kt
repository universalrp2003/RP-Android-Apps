package com.rpideas.secretmessage.wifitest

import org.junit.Assert.*
import org.junit.Test

class VerifiedVideoChannelTest {
    private val pin = "0123456789abcdef " + "ab".repeat(32)
    private val signal = VideoInvitationCodec.Signal(VideoInvitationCodec.Kind.PROBE, "0123456789abcdef0123456789abcdef")

    @Test fun controlsAreBoundToCurrentVerifiedSessionAndNeverDeliveredAfterClose() {
        val sent = mutableListOf<String>(); val received = mutableListOf<VideoInvitationCodec.Signal>(); var closed = 0
        val channel = VerifiedVideoChannel { sent.add(it); true }
        assertNull(channel.openVerified("")); assertNull(channel.openVerified("0123456789abcdef ab"))
        val handle = channel.openVerified(pin)!!
        val listener = object : VerifiedVideoChannel.Listener {
            override fun onSignal(handle: VerifiedVideoChannel.Handle, signal: VideoInvitationCodec.Signal) { received.add(signal) }
            override fun onClosed(handle: VerifiedVideoChannel.Handle) { closed++ }
        }
        assertTrue(channel.attach(handle, listener)); assertFalse(channel.attach(handle, listener))
        assertTrue(channel.send(handle, signal)); assertTrue(channel.receive(sent.single())); assertEquals(listOf(signal), received)
        assertFalse(channel.receive("not a video message"))
        channel.close(); assertEquals(1, closed); assertFalse(channel.send(handle, signal))
        assertTrue(channel.receive(sent.single())); assertEquals(1, received.size)
        val next = channel.openVerified(pin)!!
        assertNotEquals(handle, next); assertFalse(channel.attach(handle, listener)); assertFalse(channel.send(handle, signal))
        assertTrue(channel.send(next, signal)); channel.close()
    }

    @Test fun staleDetachDoesNotRemoveReplacementAndInvalidOrFailedSendsAreRejected() {
        val channel = VerifiedVideoChannel { false }
        val handle = channel.openVerified(pin)!!
        var deliveries = 0
        val first = object : VerifiedVideoChannel.Listener {
            override fun onSignal(handle: VerifiedVideoChannel.Handle, signal: VideoInvitationCodec.Signal) = Unit
            override fun onClosed(handle: VerifiedVideoChannel.Handle) = Unit
        }
        val second = object : VerifiedVideoChannel.Listener {
            override fun onSignal(handle: VerifiedVideoChannel.Handle, signal: VideoInvitationCodec.Signal) { deliveries++ }
            override fun onClosed(handle: VerifiedVideoChannel.Handle) = Unit
        }
        assertTrue(channel.attach(handle, first)); channel.detach(handle, first); assertTrue(channel.attach(handle, second))
        channel.detach(handle, first)
        assertTrue(channel.receive(VideoInvitationCodec.encode(signal))); assertEquals(1, deliveries)
        assertFalse(channel.send(handle, signal)); assertFalse(channel.send(handle, signal.copy(callId = "invalid")))
        channel.close()
    }
    @Test fun queuedCallbacksStayBoundToTheOriginalHandleAndDoNotBlockClose() {
        val jobs = java.util.ArrayDeque<() -> Unit>()
        val sent = mutableListOf<VerifiedVideoChannel.Handle>()
        val channel = VerifiedVideoChannel.withBoundSend({ handle, _ -> sent.add(handle); true }, { jobs.add(it) })
        val old = channel.openVerified(pin)!!
        var oldFrames = 0; var oldCloses = 0; var newFrames = 0
        val first = object : VerifiedVideoChannel.Listener {
            override fun onSignal(handle: VerifiedVideoChannel.Handle, signal: VideoInvitationCodec.Signal) { oldFrames++ }
            override fun onClosed(handle: VerifiedVideoChannel.Handle) { oldCloses++ }
        }
        val second = object : VerifiedVideoChannel.Listener {
            override fun onSignal(handle: VerifiedVideoChannel.Handle, signal: VideoInvitationCodec.Signal) { newFrames++ }
            override fun onClosed(handle: VerifiedVideoChannel.Handle) = Unit
        }
        assertTrue(channel.attach(old, first))
        assertTrue(channel.receive(VideoInvitationCodec.encode(signal)))
        channel.close()
        val next = channel.openVerified(pin)!!
        assertTrue(channel.attach(next, second))
        assertFalse(channel.send(old, signal)); assertTrue(channel.send(next, signal))
        while (jobs.isNotEmpty()) jobs.removeFirst().invoke()
        assertEquals(0, oldFrames); assertEquals(0, newFrames); assertEquals(1, oldCloses)
        assertEquals(listOf(next), sent)
        assertTrue(channel.receive(VideoInvitationCodec.encode(signal)))
        while (jobs.isNotEmpty()) jobs.removeFirst().invoke()
        assertEquals(1, newFrames)
        channel.close()
    }

}
