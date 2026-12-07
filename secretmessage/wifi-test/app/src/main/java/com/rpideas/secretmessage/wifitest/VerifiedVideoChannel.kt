package com.rpideas.secretmessage.wifitest

/**
 * Per-verified-chat video signaling boundary. The caller must open it only after verified MLS OPEN
 * and close it on session end.
 * It never transports frames/audio and does not itself authorize capture.
 */
internal class VerifiedVideoChannel private constructor(
    private val sendBound: (Handle, String) -> Boolean,
    private val dispatch: (() -> Unit) -> Unit,
) {
    /** Synchronous adapter for isolated tests. Production uses an ordered async dispatcher. */
    constructor(sendMls: (String) -> Boolean) : this({ _, wire -> sendMls(wire) }, { it() })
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
    fun send(handle: Handle, signal: VideoInvitationCodec.Signal): Boolean {
        val encoded = runCatching { VideoInvitationCodec.encode(signal) }.getOrNull() ?: return false
        if (synchronized(this) { handle != current }) return false
        // Never hold this monitor across transport: the production callback atomically rechecks
        // session, peer and switches under the session lock before sending.
        return runCatching { sendBound(handle, encoded) }.getOrDefault(false)
    }
    /** Recognized frames are never exposed as chat; queued dispatch remains bound to its handle. */
    fun receive(encoded: String): Boolean {
        val signal = VideoInvitationCodec.decode(encoded) ?: return false
        val handle = synchronized(this) { current } ?: return true
        runCatching { dispatch {
            val target = synchronized(this) { if (handle == current) listener else null }
            runCatching { target?.onSignal(handle, signal) }
        } }
        return true
    }

    fun close() {
        val target = synchronized(this) {
            val h = current ?: return
            val receiver = listener
            current = null; listener = null
            h to receiver
        }
        // Teardown may hold the session lock; never synchronously enter a coordinator that may
        // itself be waiting for that lock to send. The handle was invalidated above.
        runCatching { dispatch { runCatching { target.second?.onClosed(target.first) } } }
    }
    companion object {
        fun withBoundSend(send: (Handle, String) -> Boolean, dispatch: (() -> Unit) -> Unit) =
            VerifiedVideoChannel(send, dispatch)
    }
}
