package com.rpideas.secretmessage.wifitest

import org.junit.Assert.*
import org.junit.Test
import java.util.Base64

class VoiceSignalCodecTest {
    private val id = "0123456789abcdef0123456789abcdef"
    @Test fun everyControlAndTransportMessageRoundTrips() {
        VoiceSignalCodec.Kind.entries.forEach { kind ->
            val signal = when (kind) {
                VoiceSignalCodec.Kind.OFFER, VoiceSignalCodec.Kind.ANSWER -> VoiceSignalCodec.Signal(kind, id, "v=0\r\na=fingerprint:sha-256 11:22\r\n")
                VoiceSignalCodec.Kind.ICE -> VoiceSignalCodec.Signal(kind, id, "candidate:1 1 udp 123 192.0.2.1 9000 typ host", "audio", 1)
                else -> VoiceSignalCodec.Signal(kind, id)
            }
            assertEquals(signal, VoiceSignalCodec.decode(VoiceSignalCodec.encode(signal)))
        }
    }
    @Test fun invalidAndOversizedAreNeverDecoded() {
        assertNull(VoiceSignalCodec.decode("%")); assertNull(VoiceSignalCodec.decode("A".repeat(100_000)))
        val encoded = VoiceSignalCodec.encode(VoiceSignalCodec.Signal(VoiceSignalCodec.Kind.INVITE, id))
        val bytes = Base64.getDecoder().decode(encoded)
        for (cut in 0 until bytes.size) assertNull(VoiceSignalCodec.decode(Base64.getEncoder().encodeToString(bytes.copyOf(cut))))
        assertNull(VoiceSignalCodec.decode(Base64.getEncoder().encodeToString(bytes + 0)))
        val version = bytes.clone(); version[2] = 2
        assertNull(VoiceSignalCodec.decode(Base64.getEncoder().encodeToString(version)))
        val kind = bytes.clone(); kind[3] = 127
        assertNull(VoiceSignalCodec.decode(Base64.getEncoder().encodeToString(kind)))
        val badId = bytes.clone(); badId[4] = 'z'.code.toByte()
        assertNull(VoiceSignalCodec.decode(Base64.getEncoder().encodeToString(badId)))
    }
    @Test fun dataOutsideTheExpectedKindAndUnsafeCandidateAreRejected() {
        for (signal in listOf(
            VoiceSignalCodec.Signal(VoiceSignalCodec.Kind.INVITE, id, text="oops"),
            VoiceSignalCodec.Signal(VoiceSignalCodec.Kind.ICE, id, text="bad\r\nextra", mid="audio"),
            VoiceSignalCodec.Signal(VoiceSignalCodec.Kind.OFFER, id, text="x".repeat(24*1024+1)),
            VoiceSignalCodec.Signal(VoiceSignalCodec.Kind.ICE, id, text="candidate", mid="audio", line=256),
            VoiceSignalCodec.Signal(VoiceSignalCodec.Kind.END, "0123"))) {
            assertThrows(IllegalArgumentException::class.java) { VoiceSignalCodec.encode(signal) }
        }
    }
    @Test fun malformedUtf8AndTruncationAreRejected() {
        val signal = VoiceSignalCodec.Signal(VoiceSignalCodec.Kind.ICE,id,"candidate","audio",0)
        val bytes = Base64.getDecoder().decode(VoiceSignalCodec.encode(signal))
        // Header (4), ID (32), text length (2), then text.
        bytes[38] = 0xC0.toByte()
        assertNull(VoiceSignalCodec.decode(Base64.getEncoder().encodeToString(bytes)))
    }
}
