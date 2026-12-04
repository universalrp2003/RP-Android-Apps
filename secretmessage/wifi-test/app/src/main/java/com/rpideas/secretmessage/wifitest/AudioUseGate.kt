package com.rpideas.secretmessage.wifitest

/** Separate owners receive separate leases, so a late cleanup cannot release another user's audio. */
internal class AudioUseGate {
    private var owner: Lease? = null
    fun newLease(): Lease = Lease()
    inner class Lease : VoiceCallCoordinator.AudioReservation {
        override fun acquire(): Boolean = synchronized(this@AudioUseGate) {
            if (owner == null || owner === this) { owner = this; true } else false
        }
        override fun held(): Boolean = synchronized(this@AudioUseGate) { owner === this }
        override fun release() = synchronized(this@AudioUseGate) { if (owner === this) owner = null }
    }
}
