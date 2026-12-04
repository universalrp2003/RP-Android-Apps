package com.rpideas.secretmessage.wifitest

/**
 * Call-control adapter for one already verified MLS chat. No audio, networking, storage or logging.
 * The surrounding chat owns verification, native transport and serializing session transitions.
 * Handles handed to callers include a generation: a new chat, even with the same peer, is distinct.
 */
internal class VerifiedVoiceChannel(private val sendMls: (String) -> Boolean) {
    data class Handle(val generation: Long, val peerId: String, val peerKey: String)
    interface Listener {
        fun onSignal(handle: Handle, signal: VoiceSignalCodec.Signal)
        fun onClosed(handle: Handle)
    }
    private var generation = 0L
    private var current: Handle? = null
    private var listener: Listener? = null

    /** Caller must invoke ONLY after the MLS native OPEN event establishes peer verification. */
    @Synchronized fun openVerified(peerPin: String): Handle? {
        if (current != null) return null // close first, never silently replace a live peer
        val fields = peerPin.split(' ')
        if (fields.size != 2 || !fields[0].matches(Regex("[0-9a-f]{16}")) ||
            !fields[1].matches(Regex("[0-9a-f]{64}")) || generation == Long.MAX_VALUE) return null
        return Handle(++generation, fields[0], fields[1]).also { current = it }
    }
    @Synchronized fun handle(): Handle? = current
    @Synchronized fun attach(handle: Handle, receiver: Listener): Boolean {
        if (current != handle || listener != null) return false
        listener = receiver
        return true
    }
    /** Detach only the exact listener; an old screen cannot detach a replacement. */
    @Synchronized fun detach(handle: Handle, receiver: Listener) {
        if (current == handle && listener === receiver) listener = null
    }
    @Synchronized fun send(handle: Handle, signal: VoiceSignalCodec.Signal): Boolean {
        if (current != handle) return false
        val encoded = runCatching { VoiceSignalCodec.encode(signal) }.getOrNull() ?: return false
        return runCatching { sendMls(encoded) }.getOrDefault(false)
    }
    /** true only for recognized voice controls; they never enter the ordinary chat UI. */
    fun receive(encoded: String): Boolean {
        val signal = VoiceSignalCodec.decode(encoded) ?: return false
        val target = synchronized(this) {
            val h = current ?: return true
            val l = listener ?: return true
            h to l
        }
        // The owner MUST compare the handle to the currently active chat at dispatch time:
        // close() may race this callback. Controllers must discard stale handles before acting.
        runCatching { target.second.onSignal(target.first, signal) }
        return true
    }
    fun close() {
        val target = synchronized(this) {
            val h = current ?: return
            val l = listener
            current = null; listener = null
            h to l
        }
        runCatching { target.second?.onClosed(target.first) }
    }
}
