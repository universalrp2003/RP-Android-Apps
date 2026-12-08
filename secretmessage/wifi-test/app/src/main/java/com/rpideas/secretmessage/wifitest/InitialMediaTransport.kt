package com.rpideas.secretmessage.wifitest

/**
 * A brief DISCONNECTED can recover without ending an otherwise valid call, both during setup and
 * after capture has started. Each uninterrupted disconnection gets one bounded grace period;
 * duplicate callbacks never extend it. FAILED and CLOSED remain terminal.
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
    private var terminal: State? = null

    fun changed(state: State): Action {
        terminal?.let { return Action.Stop(it) }
        // Duplicate observer notifications must not extend an existing deadline.
        if (state == State.DISCONNECTED && waiting != null) return Action.None
        generation++
        waiting = null
        if (state == State.FAILED || state == State.CLOSED) terminal = state
        return when (state) {
            State.CONNECTED -> Action.Connected
            State.DISCONNECTED -> {
                waiting = generation
                Action.Wait(generation)
            }
            State.FAILED -> Action.Stop(state)
            State.CLOSED -> Action.Stop(state)
            State.NEW -> Action.None
            State.CONNECTING -> Action.None
        }
    }

    /** Only the most recent uninterrupted disconnection may expire. */
    fun expired(token: Long): Boolean {
        if (waiting != token) return false
        waiting = null
        return true
    }

    companion object { const val GRACE_MS = 8_000L }
}
