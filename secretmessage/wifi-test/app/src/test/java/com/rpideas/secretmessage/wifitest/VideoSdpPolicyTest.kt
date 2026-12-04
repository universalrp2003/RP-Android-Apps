package com.rpideas.secretmessage.wifitest

import org.junit.Assert.*
import org.junit.Test

class VideoSdpPolicyTest {
    private val hash = (1..32).joinToString(":") { "%02X".format(it) }
    private val session get() = "v=0\r\na=fingerprint:sha-256 $hash\r\na=setup:actpass\r\n"
    private val audio = "m=audio 9 UDP/TLS/RTP/SAVPF 111\r\na=rtcp-mux\r\n"
    private val video = "m=video 9 UDP/TLS/RTP/SAVPF 96\r\na=rtcp-mux\r\n"

    @Test fun acceptsOnlyAuthenticatedAudioAndVideoWithoutChangingVoicePolicy() {
        val sdp = session + audio + video
        assertEquals(hash, VideoSdpPolicy.authenticatedFingerprint(sdp))
        assertNull(VoiceSdpPolicy.authenticatedFingerprint(sdp))
        assertNull(VideoSdpPolicy.authenticatedFingerprint(session + audio))
        assertNotNull(VoiceSdpPolicy.authenticatedFingerprint(session + audio))
    }

    @Test fun fingerprintsMayBePerMediaOrSessionButMustAllMatch() {
        val per = "v=0\r\n" + audio + "a=fingerprint:sha-256 $hash\r\na=setup:actpass\r\n" +
            video + "a=fingerprint:sha-256 $hash\r\na=setup:actpass\r\n"
        assertEquals(hash, VideoSdpPolicy.authenticatedFingerprint(per))
        assertNull(VideoSdpPolicy.authenticatedFingerprint(per.replaceFirst(hash, "AA:".repeat(31) + "AA")))
        assertNull(VideoSdpPolicy.authenticatedFingerprint(per.replaceFirst("a=fingerprint:sha-256 $hash\r\n", "")))
    }

    @Test fun rejectsDisabledAmbiguousAndInsecureMedia() {
        val sdp = session + audio + video
        listOf(
            sdp + "m=application 9 UDP/DTLS/SCTP webrtc-datachannel\r\n",
            sdp + video,
            sdp.replace("m=video 9", "m=video 0"),
            sdp.replace("m=video 9 UDP/TLS/RTP/SAVPF", "m=video 9 RTP/AVP"),
            sdp.replaceFirst("a=rtcp-mux\r\n", ""),
            sdp.replace("sha-256", "sha-1"),
            sdp.replace("a=setup:actpass\r\n", ""),
            sdp + "a=crypto:1 example\r\n", sdp + "\u0000", sdp.replace("\r\n", "\r"),
            "v=0\n" + "x".repeat(25000),
        ).forEach { assertNull(VideoSdpPolicy.authenticatedFingerprint(it)) }
    }
}
