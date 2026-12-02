package com.rpideas.secretmessage.wifitest

import org.junit.Assert.*
import org.junit.Test

class VoiceSdpPolicyTest {
    private val hash = (1..32).joinToString(":") { "%02X".format(it) }
    private val sdp get() = "v=0\r\na=fingerprint:sha-256 $hash\r\na=setup:actpass\r\nm=audio 9 UDP/TLS/RTP/SAVPF 111\r\na=rtcp-mux\r\n"
    @Test fun acceptsOneAudioOnlyDtlsSha256Fingerprint() {
        assertEquals(hash, VoiceSdpPolicy.authenticatedFingerprint(sdp))
        assertEquals(hash, VoiceSdpPolicy.authenticatedFingerprint(sdp + "a=fingerprint:sha-256 $hash\r\n"))
    }
    @Test fun refusesDowngradeAmbiguityAndOtherMedia() {
        listOf(
            sdp.replace("UDP/TLS/RTP/SAVPF", "RTP/AVP"),
            sdp.replace("sha-256", "sha-1"),
            sdp.replace("a=rtcp-mux\r\n", ""),
            sdp.replace("a=setup:actpass\r\n", ""),
            sdp.replace("m=audio 9", "m=audio 0"),
            sdp + "m=video 9 UDP/TLS/RTP/SAVPF 111\r\n",
            sdp + "a=crypto:1 AES_CM_128_HMAC_SHA1_80 inline:unwanted\r\n",
            sdp + "a=fingerprint:sha-256 " + (1..32).joinToString(":") { "AA" } + "\r\n",
            sdp + "\u0000", sdp.replace("\r\n", "\r"), "v=0\n" + "x".repeat(25000)
        ).forEach { assertNull(VoiceSdpPolicy.authenticatedFingerprint(it)) }
    }
}
