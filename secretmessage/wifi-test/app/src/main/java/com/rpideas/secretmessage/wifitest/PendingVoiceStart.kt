package com.rpideas.secretmessage.wifitest

/** A single recent tap on Calls, valid only for the same verified foreground peer. */
internal data class PendingVoiceStart(val deviceId: String, val startedAt: Long) {
    fun permits(peerDevice: String, now: Long, verified: Boolean, foreground: Boolean): Boolean =
        deviceId.isNotEmpty() && deviceId == peerDevice && verified && foreground &&
            now >= startedAt && now - startedAt < MAX_WAIT_MS

    fun expired(now: Long) = now < startedAt || now - startedAt >= MAX_WAIT_MS

    companion object { const val MAX_WAIT_MS = 120_000L }
}
