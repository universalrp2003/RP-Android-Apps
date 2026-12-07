package com.rpideas.secretmessage.wifitest

import org.junit.Assert.*
import org.junit.Test

class VideoAudioDiagnosticsTest {
    @Test fun onlyAudioCountersAndValidMicrophoneLevelsAreUsed() {
        val stats = VideoAudioDiagnostics.from(listOf(
            "outbound-rtp" to mapOf("kind" to "video", "packetsSent" to 999),
            "outbound-rtp" to mapOf("kind" to "audio", "packetsSent" to 8L),
            "inbound-rtp" to mapOf("mediaType" to "audio", "packetsReceived" to 5),
            "media-source" to mapOf("kind" to "audio", "audioLevel" to 0.42),
        ))
        assertEquals(8L, stats.sent)
        assertEquals(5L, stats.received)
        assertEquals(42, stats.microphonePercent)
        assertEquals(VideoAudioDiagnostics(null, null, null), VideoAudioDiagnostics.from(listOf(
            "media-source" to mapOf("kind" to "audio", "audioLevel" to Double.NaN),
            "inbound-rtp" to mapOf("kind" to "audio", "packetsReceived" to -1),
        )))
    }
}
