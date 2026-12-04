package com.rpideas.secretmessage.wifitest

/**
 * Per-verified-chat video signaling boundary. This adapter is deliberately not wired into chat or
 * camera UI yet. The caller must open it only after verified MLS OPEN and close it on session end.
 * It never transports frames/audio and does not itself authorize capture.
 */
internal class VerifiedVideoChannel(private val sendMls: (String) -> Boolean) {
    data class Handle(val generation: Long, val peerId: String, val peerKey: String)
    interface Listener {
        fun onSignal(handle: Handle, signal: VideoInvitationCodec.Signal)
        fun onClosed(handle: Handle)
    }
    private var generation = 0L
    private var current: Handle? = null
    private var listener: Listener? = null

    @Synchronized fun openVerified(peerPin: String): Handle? {
        if (current != null || generation == Long.MAX_VALUE) return null
        val fields = peerPin.split(' ')
        if (fields.size != 2 || !fields[0].matches(Regex("[0-9a-f]{16}")) ||
            !fields[1].matches(Regex("[0-9a-f]{64}"))) return null
        return Handle(++generation, fields[0], fields[1]).also { current = it }
    }
    @Synchronized fun handle(): Handle? = current
    @Synchronized fun attach(handle: Handle, receiver: Listener): Boolean {
        if (handle != current || listener != null) return false
        listener = receiver
        return true
    }
    @Synchronized fun detach(handle: Handle, receiver: Listener) {
        if (handle == current && listener === receiver) listener = null
    }
    @Synchronized fun send(handle: Handle, signal: VideoInvitationCodec.Signal): Boolean {
        if (handle != current) return false
        val encoded = runCatching { VideoInvitationCodec.encode(signal) }.getOrNull() ?: return false
        return runCatching { sendMls(encoded) }.getOrDefault(false)
    }
    /** Recognized frames are never exposed as ordinary chat, even with no listener attached. */
    fun receive(encoded: String): Boolean {
        val signal = VideoInvitationCodec.decode(encoded) ?: return false
        val target = synchronized(this) {
            val h = current ?: return true
            val receiver = listener ?: return true
            h to receiver
        }
        // close() can race dispatch: listeners must recheck the current handle before acting.
        runCatching { target.second.onSignal(target.first, signal) }
        return true
    }
    fun close() {
        val target = synchronized(this) {
            val h = current ?: return
            val receiver = listener
            current = null; listener = null
            h to receiver
        }
        runCatching { target.second?.onClosed(target.first) }
    }
}
