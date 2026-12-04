package com.rpideas.secretmessage.wifitest

/**
 * Pure, per-verified-chat video invitation state machine. This is protocol groundwork only: it
 * neither opens a camera nor establishes a media connection. The eventual controller must reject
 * unverified/stale peers, request Android camera/microphone permission, and stop capture on loss
 * of consent, lifecycle, permission, connection or session. A video invitation is never an audio
 * invitation; an old peer that does not answer the probe simply times out.
 */
internal object VideoInvitation {
    enum class Phase { IDLE, PROBING, AWAITING_INVITE, RINGING_OUT, RINGING_IN, ACCEPTED, ENDED }
    enum class Failure { TIMEOUT, DECLINED, CANCELLED, COLLISION }
    data class State(val phase: Phase = Phase.IDLE, val id: String? = null, val deadlineMs: Long = 0,
                     val failure: Failure? = null)
    data class Result(val state: State, val send: List<VideoInvitationCodec.Signal> = emptyList())
    private const val PROBE_MS = 15_000L
    private const val RING_MS = 45_000L

    fun start(state: State, id: String, now: Long): Result {
        if (state.phase != Phase.IDLE || !VideoInvitationCodec.validId(id) || now < 0) return Result(state)
        return Result(State(Phase.PROBING, id, deadline(now, PROBE_MS)), listOf(signal(VideoInvitationCodec.Kind.PROBE, id)))
    }

    fun receive(state: State, message: VideoInvitationCodec.Signal, now: Long): Result {
        if (now < 0 || !VideoInvitationCodec.validId(message.callId)) return Result(state)
        val expired = expire(state, now)
        if (expired.state != state) return expired
        if (message.kind == VideoInvitationCodec.Kind.PROBE) {
            if (state.phase == Phase.IDLE) return awaitInvite(message.callId, now)
            if (state.id == message.callId) return when (state.phase) {
                Phase.AWAITING_INVITE -> Result(state, listOf(signal(VideoInvitationCodec.Kind.READY, message.callId)))
                Phase.PROBING -> Result(State(Phase.ENDED, failure = Failure.COLLISION))
                else -> Result(state)
            }
            // Simultaneous callers deterministically choose the lower random call id.
            if (state.phase == Phase.PROBING && message.callId < state.id!!) return awaitInvite(message.callId, now)
            if (state.phase == Phase.PROBING) return Result(state)
            return Result(state, listOf(signal(VideoInvitationCodec.Kind.DECLINE, message.callId)))
        }
        if (state.id != message.callId) return Result(state)
        return when (message.kind) {
            VideoInvitationCodec.Kind.READY -> if (state.phase == Phase.PROBING)
                Result(State(Phase.RINGING_OUT, state.id, deadline(now, RING_MS)), listOf(signal(VideoInvitationCodec.Kind.INVITE, message.callId))) else Result(state)
            VideoInvitationCodec.Kind.INVITE -> if (state.phase == Phase.AWAITING_INVITE)
                Result(State(Phase.RINGING_IN, state.id, deadline(now, RING_MS))) else Result(state)
            VideoInvitationCodec.Kind.ACCEPT -> if (state.phase == Phase.RINGING_OUT)
                Result(State(Phase.ACCEPTED, state.id)) else Result(state)
            VideoInvitationCodec.Kind.DECLINE -> if (state.phase in setOf(Phase.PROBING, Phase.RINGING_OUT, Phase.AWAITING_INVITE))
                Result(State(Phase.ENDED, failure = Failure.DECLINED)) else Result(state)
            VideoInvitationCodec.Kind.END -> if (state.phase !in setOf(Phase.IDLE, Phase.ENDED))
                Result(State(Phase.ENDED, failure = Failure.CANCELLED)) else Result(state)
            else -> Result(state)
        }
    }

    /** Must only be invoked after the receiver deliberately accepts the VIDEO invitation. */
    fun accept(state: State, now: Long): Result {
        if (now < 0) return Result(state)
        val expired = expire(state, now)
        if (expired.state != state || state.phase != Phase.RINGING_IN) return expired
        val id = state.id ?: return Result(state)
        return Result(State(Phase.ACCEPTED, id), listOf(signal(VideoInvitationCodec.Kind.ACCEPT, id)))
    }

    fun decline(state: State): Result {
        if (state.phase != Phase.RINGING_IN || state.id == null) return Result(state)
        return Result(State(Phase.ENDED, failure = Failure.DECLINED), listOf(signal(VideoInvitationCodec.Kind.DECLINE, state.id)))
    }

    fun hangup(state: State): Result {
        if (state.phase in setOf(Phase.IDLE, Phase.ENDED) || state.id == null) return Result(state)
        return Result(State(Phase.ENDED, failure = Failure.CANCELLED), listOf(signal(VideoInvitationCodec.Kind.END, state.id)))
    }

    fun expire(state: State, now: Long): Result {
        if (now < 0 || state.deadlineMs == 0L || now < state.deadlineMs) return Result(state)
        val messages = state.id?.let { listOf(signal(VideoInvitationCodec.Kind.END, it)) } ?: emptyList()
        return Result(State(Phase.ENDED, failure = Failure.TIMEOUT), messages)
    }

    private fun awaitInvite(id: String, now: Long) = Result(State(Phase.AWAITING_INVITE, id, deadline(now, PROBE_MS)),
        listOf(signal(VideoInvitationCodec.Kind.READY, id)))
    private fun deadline(now: Long, duration: Long) = if (now > Long.MAX_VALUE - duration) Long.MAX_VALUE else now + duration
    private fun signal(kind: VideoInvitationCodec.Kind, id: String) = VideoInvitationCodec.Signal(kind, id)
}
