package com.rpideas.secretmessage.wifitest

/**
 * Peer/session-bound adapter for attachment control inside the verified chat.
 * The owner may open it only after the native verified MLS OPEN event and must close it on every
 * session end. It transfers no files on its own, never stores media, and never exposes peer data.
 */
internal class VerifiedAttachmentChannel private constructor(private val sendBound: (Handle, String) -> Boolean) {
    /** Simple transport for tests; production must use [withBoundSend] with atomic session checks. */
    constructor(sendMls: (String) -> Boolean) : this({ _, wire -> sendMls(wire) })

    data class Handle(val generation: Long, val peerId: String, val peerKey: String)
    interface Listener {
        fun onFrame(handle: Handle, frame: AttachmentSignalCodec.Frame)
        fun onClosed(handle: Handle)
    }
    private var generation = 0L
    private var current: Handle? = null
    private var listener: Listener? = null
    private var remoteResume = false
    private var remoteManual = false

    @Synchronized fun openVerified(peerPin: String): Handle? {
        if (current != null || generation == Long.MAX_VALUE) return null
        val fields = peerPin.split(' ')
        if (fields.size != 2 || !fields[0].matches(Regex("[0-9a-f]{16}")) ||
            !fields[1].matches(Regex("[0-9a-f]{64}"))) return null
        return Handle(++generation, fields[0], fields[1]).also { current = it }
    }
    @Synchronized fun handle(): Handle? = current
    /**
     * Advertise only when the caller has installed durable receive, publication and pre-receipt
     * commit. It must be sent inside the currently verified MLS session; this method does not
     * infer readiness. Older peers ignore the unknown message. Not called by production yet.
     */
    fun announceResume(handle: Handle): Boolean = sendWire(handle, RESUME_CAPABILITY)

    /** Recognition is bound to the exact verified session, never a remembered device alone. */
    fun announceManual(handle: Handle): Boolean = sendWire(handle, MANUAL_CAPABILITY)
    @Synchronized fun receiveCapability(handle: Handle?, wire: String): Boolean {
        if (wire != RESUME_CAPABILITY && wire != MANUAL_CAPABILITY) return false
        if (handle != null && handle == current) {
            if (wire == RESUME_CAPABILITY) remoteResume = true else remoteManual = true
        }
        return true // recognized control data must never be displayed as chat
    }
    @Synchronized fun peerSupportsResume(handle: Handle): Boolean = handle == current && remoteResume
    @Synchronized fun peerSupportsManual(handle: Handle): Boolean = handle == current && remoteManual

    @Synchronized fun attach(handle: Handle, receiver: Listener): Boolean {
        if (handle != current || listener != null) return false
        listener = receiver
        return true
    }
    @Synchronized fun detach(handle: Handle, receiver: Listener) {
        if (handle == current && listener === receiver) listener = null
    }
    fun send(handle: Handle, frame: AttachmentSignalCodec.Frame): Boolean {
        val encoded = runCatching { AttachmentSignalCodec.encode(frame) }.getOrNull() ?: return false
        return sendWire(handle, encoded)
    }
    private fun sendWire(handle: Handle, encoded: String): Boolean {
        if (synchronized(this) { handle != current }) return false
        // Never call the transport while holding the channel monitor: session teardown takes its
        // own lock before closing this channel. The production callback rechecks the exact handle
        // under that session lock, atomically with the native send.
        return runCatching { sendBound(handle, encoded) }.getOrDefault(false)
    }
    /** Returns true for recognized frames, even if detached: never show transfer data as chat. */
    fun receive(encoded: String): Boolean {
        val frame = AttachmentSignalCodec.decode(encoded) ?: return false
        val target = synchronized(this) {
            val h = current ?: return true
            val l = listener ?: return true
            h to l
        }
        // A close may race dispatch; the receiver must compare this handle to its active session.
        runCatching { target.second.onFrame(target.first, frame) }
        return true
    }
    fun close() {
        val target = synchronized(this) {
            val h = current ?: return
            val l = listener
            current = null; listener = null; remoteResume = false; remoteManual = false
            h to l
        }
        runCatching { target.second?.onClosed(target.first) }
    }
    companion object {
        /** Callback must atomically verify this handle and send against session replacement. */
        fun withBoundSend(send: (Handle, String) -> Boolean) = VerifiedAttachmentChannel(send)

        // Format 1, kind 9, version 1, durable checkpoint resume and receipt support.
        private val MANUAL_CAPABILITY: String = java.util.Base64.getEncoder().encodeToString(byteArrayOf(1, 9, 1, 2))
        private val RESUME_CAPABILITY: String = java.util.Base64.getEncoder().encodeToString(byteArrayOf(1, 9, 1, 1))
    }
}
