package com.rpideas.secretmessage.wifitest

/** Local-only, coarse WebRTC counters. No audio, peer addresses or reports leave the device. */
internal data class VideoAudioDiagnostics(val sent: Long?, val received: Long?, val microphonePercent: Int?) {
    companion object {
        fun from(stats: Iterable<Pair<String, Map<String, Any>>>): VideoAudioDiagnostics {
            var sent: Long? = null
            var received: Long? = null
            var microphone: Int? = null
            for ((type, values) in stats) {
                if ((values["kind"] ?: values["mediaType"]) != "audio") continue
                fun count(name: String): Long? = (values[name] as? Number)?.toLong()?.takeIf { it >= 0 }
                when (type) {
                    "outbound-rtp" -> count("packetsSent")?.let { sent = (sent ?: 0L) + it }
                    "inbound-rtp" -> count("packetsReceived")?.let { received = (received ?: 0L) + it }
                    "media-source" -> (values["audioLevel"] as? Number)?.toDouble()?.takeIf { it.isFinite() && it in 0.0..1.0 }
                        ?.let { microphone = (it * 100).toInt() }
                }
            }
            return VideoAudioDiagnostics(sent, received, microphone)
        }
    }
}
