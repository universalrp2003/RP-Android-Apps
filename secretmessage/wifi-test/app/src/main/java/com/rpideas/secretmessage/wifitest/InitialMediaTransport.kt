package com.rpideas.secretmessage.wifitest

/**
 * A brief initial DISCONNECTED can recover without creating a second call. This policy is only
 * for setup: after a connection has enabled capture, DISCONNECTED ends the call immediately.
 * The owner serializes all calls on its media worker; tokens invalidate stale delayed callbacks.
 * No addresses, SDP, native error strings, audio or video are retained.
 */
internal class InitialMediaTransport {
    enum class State { NEW, CONNECTING, CONNECTED, DISCONNECTED, FAILED, CLOSED }
    sealed class Action {
        data object None : Action()
        data object Connected : Action()
        data class Wait(val token: Long) : Action()
        data class Stop(val state: State) : Action()
    }

    private var generation = 0L
    private var waiting: Long? = null
    private var hasConnected = false

    fun changed(state: State): Action {
        // Duplicate observer notifications must not extend an existing deadline.
        if (state == State.DISCONNECTED && waiting != null) return Action.None
        generation++
        waiting = null
        return when (state) {
            State.CONNECTED -> { hasConnected = true; Action.Connected }
            State.DISCONNECTED -> if (hasConnected) Action.Stop(state) else {
                waiting = generation
                Action.Wait(generation)
            }
            State.FAILED -> Action.Stop(state)
            State.CLOSED -> Action.Stop(state)
            State.NEW -> Action.None
            State.CONNECTING -> Action.None
        }
    }

    /** Only the most recent uninterrupted initial disconnection may expire. */
    fun expired(token: Long): Boolean {
        if (waiting != token || hasConnected) return false
        waiting = null
        return true
    }

    companion object { const val GRACE_MS = 8_000L }
}
