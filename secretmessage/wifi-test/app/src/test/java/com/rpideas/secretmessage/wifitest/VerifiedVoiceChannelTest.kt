package com.rpideas.secretmessage.wifitest

import org.junit.Assert.*
import org.junit.Test

class VerifiedVoiceChannelTest {
    private val pin = "0123456789abcdef " + "ab".repeat(32)
    private val signal = VoiceSignalCodec.Signal(VoiceSignalCodec.Kind.PROBE, "0123456789abcdef0123456789abcdef")
    @Test fun onlyVerifiedCurrentSessionCanSendOrReceiveControl() {
        val sent = mutableListOf<String>(); val received = mutableListOf<VoiceSignalCodec.Signal>(); var closed = 0
        val channel = VerifiedVoiceChannel { sent.add(it); true }
        assertNull(channel.openVerified("")); assertNull(channel.openVerified("0123456789abcdef ab"))
        val handle = channel.openVerified(pin)!!
        val listener = object : VerifiedVoiceChannel.Listener {
            override fun onSignal(handle: VerifiedVoiceChannel.Handle, signal: VoiceSignalCodec.Signal) { received.add(signal) }
            override fun onClosed(handle: VerifiedVoiceChannel.Handle) { closed++ }
        }
        assertTrue(channel.attach(handle, listener)); assertFalse(channel.attach(handle, listener))
        assertTrue(channel.send(handle, signal)); assertEquals(signal, VoiceSignalCodec.decode(sent.single()))
        assertTrue(channel.receive(sent.single())); assertEquals(listOf(signal), received)
        assertFalse(channel.receive("not a voice message"))
        channel.close(); assertEquals(1, closed); assertFalse(channel.send(handle, signal))
        assertTrue(channel.receive(sent.single())); assertEquals(1, received.size)
        val next = channel.openVerified(pin)!!
        assertNotEquals(handle, next); assertFalse(channel.attach(handle, listener)); assertFalse(channel.send(handle, signal))
        assertTrue(channel.send(next, signal)); channel.close()
    }
    @Test fun detachedListenerCanBeReplacedWithoutAStaleDetachRemovingIt() {
        val channel = VerifiedVoiceChannel { true }
        val handle = channel.openVerified(pin)!!
        var deliveries = 0
        val first = object : VerifiedVoiceChannel.Listener {
            override fun onSignal(handle: VerifiedVoiceChannel.Handle, signal: VoiceSignalCodec.Signal) = Unit
            override fun onClosed(handle: VerifiedVoiceChannel.Handle) = Unit
        }
        val second = object : VerifiedVoiceChannel.Listener {
            override fun onSignal(handle: VerifiedVoiceChannel.Handle, signal: VoiceSignalCodec.Signal) { deliveries++ }
            override fun onClosed(handle: VerifiedVoiceChannel.Handle) = Unit
        }
        assertTrue(channel.attach(handle, first))
        channel.detach(handle, first)
        assertTrue(channel.attach(handle, second))
        channel.detach(handle, first)
        assertTrue(channel.receive(VoiceSignalCodec.encode(signal)))
        assertEquals(1, deliveries)
    }
    @Test fun refuseFailedEncodingAndNativeTransportFailure() {
        val channel = VerifiedVoiceChannel { false }
        val handle = channel.openVerified(pin)!!
        assertFalse(channel.send(handle, signal))
        assertFalse(channel.send(handle, signal.copy(callId = "invalid")))
    }
}
