package com.rpideas.secretmessage.wifitest

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test


/**
 * Freeze, Start on restart, and the liveness watchdog — the three rules the owner asked for.
 *
 * These are the parts that must never drift, because each one decides whether a person's message
 * lives or dies. Every case below is written from the owner's own words.
 */
class AppSwitchesTest {
    @Test
    fun freezeStopsSendingCallingAndRecording() {
        // "if user turn on freeze it must turn off all function".
        listOf(
            AppSwitches.Action.SEND_MESSAGE,
            AppSwitches.Action.RING,
            AppSwitches.Action.START_CHAT,
            AppSwitches.Action.ANSWER_CHAT,
            AppSwitches.Action.RECORD_VOICE,
            AppSwitches.Action.START_CALL,
            AppSwitches.Action.ANSWER_CALL,
            AppSwitches.Action.RECEIVE_ALERT,
            AppSwitches.Action.RECEIVE_CALL_ALERT,
        ).forEach { action ->
            assertTrue(AppSwitches.blocked(true, action))
        }
    }

    @Test
    fun freezeNeverTrapsAPersonInsideTheApp() {
        // Ending a chat or turning freeze off must always work, or "dead" becomes "stuck".
        listOf(AppSwitches.Action.END_CHAT, AppSwitches.Action.TURN_FREEZE_OFF, AppSwitches.Action.OPEN_CHAT)
            .forEach { action ->
                assertFalse(AppSwitches.blocked(true, action))
            }
    }

    @Test
    fun nothingIsBlockedWhenFreezeIsOff() {
        AppSwitches.Action.entries.forEach { action ->
            assertFalse(AppSwitches.blocked(false, action))
        }
    }

    @Test
    fun theRestartSwitchIsOnlyAvailableWithFreezeOff() {
        // "if freeze turned off than enable the stop on restart application button".
        assertFalse(AppSwitches.stopOnRestartAvailable(frozen = true))
        assertTrue(AppSwitches.stopOnRestartAvailable(frozen = false))
    }

    @Test
    fun restartNeverUndoesFreeze() {
        // A frozen app that brought itself back would break the one promise freeze makes.
        assertFalse(RestartPolicy.shouldRelaunch(frozen = true, enabled = true, chatOpen = true))
        assertFalse(RestartPolicy.shouldResumeAfterBoot(frozen = true, enabled = true))
        // And the switch being off means exactly that.
        assertFalse(RestartPolicy.shouldRelaunch(frozen = false, enabled = false, chatOpen = true))
        assertFalse(RestartPolicy.shouldResumeAfterBoot(frozen = false, enabled = false))
    }

    @Test
    fun restartBringsBackAnOpenChatWhenAsked() {
        assertTrue(RestartPolicy.shouldRelaunch(frozen = false, enabled = true, chatOpen = true))
        assertTrue(RestartPolicy.shouldResumeAfterBoot(frozen = false, enabled = true))
        // No chat to come back to: nothing to relaunch.
        assertFalse(RestartPolicy.shouldRelaunch(frozen = false, enabled = true, chatOpen = false))
    }

    @Test
    fun aShortAbsenceIsNotEnoughToEndAChat() {
        val decision = PeerLivenessPolicy.update(
            silentSince = 0L, signal = PeerLivenessPolicy.Signal.GONE, answeredRecently = false,
            enabled = true, busy = false, now = PeerLivenessPolicy.SILENT_LIMIT_MS - 1,
        )
        assertFalse(decision.end)
        assertNotNull(decision.silentSince)
    }

    @Test
    fun threeMinutesOfConfirmedAbsenceEndsTheChat() {
        val decision = PeerLivenessPolicy.update(
            silentSince = 1_000L, signal = PeerLivenessPolicy.Signal.GONE, answeredRecently = false,
            enabled = true, busy = false, now = 1_000L + PeerLivenessPolicy.SILENT_LIMIT_MS,
        )
        assertTrue(decision.end)
    }

    @Test
    fun silenceAloneNeverEndsAChat() {
        // The rule that matters most: a quiet chat is a quiet chat, not a dead one.
        val nothingKnown = PeerLivenessPolicy.update(
            silentSince = 0L, signal = PeerLivenessPolicy.Signal.UNKNOWN, answeredRecently = false,
            enabled = true, busy = false, now = 100 * PeerLivenessPolicy.SILENT_LIMIT_MS,
        )
        assertFalse(nothingKnown.end)
        assertNull("a doubt must also clear the clock", nothingKnown.silentSince)
    }

    @Test
    fun anySignOfLifeResetsTheClock() {
        val alive = PeerLivenessPolicy.update(
            silentSince = 0L, signal = PeerLivenessPolicy.Signal.ALIVE, answeredRecently = false,
            enabled = true, busy = false, now = 10 * PeerLivenessPolicy.SILENT_LIMIT_MS,
        )
        assertFalse(alive.end)
        assertNull(alive.silentSince)

        val spoke = PeerLivenessPolicy.update(
            silentSince = 0L, signal = PeerLivenessPolicy.Signal.GONE, answeredRecently = true,
            enabled = true, busy = false, now = 10 * PeerLivenessPolicy.SILENT_LIMIT_MS,
        )
        assertFalse(spoke.end)
        assertNull(spoke.silentSince)
    }

    @Test
    fun aCallOrTransferCountsAsProofOfLife() {
        val decision = PeerLivenessPolicy.update(
            silentSince = 0L, signal = PeerLivenessPolicy.Signal.GONE, answeredRecently = false,
            enabled = true, busy = true, now = 10 * PeerLivenessPolicy.SILENT_LIMIT_MS,
        )
        assertFalse(decision.end)
    }

    @Test
    fun nothingEndsWhenTheSwitchIsOff() {
        // The default: a chat stays open as long as the person wants it to.
        val decision = PeerLivenessPolicy.update(
            silentSince = 0L, signal = PeerLivenessPolicy.Signal.GONE, answeredRecently = false,
            enabled = false, busy = false, now = 100 * PeerLivenessPolicy.SILENT_LIMIT_MS,
        )
        assertFalse(decision.end)
        assertNull(decision.silentSince)
    }

    @Test
    fun recentActivityOutlivesOnePresencePoll() {
        // A phone that just sent a message must not be judged gone before the next poll answers.
        assertTrue(PeerLivenessPolicy.ACTIVITY_GRACE_MILLIS > 45_000L)
    }

    @Test
    fun theLivenessLimitIsFarLongerThanOnePresencePoll() {
        // The presence poll is 45 s; the limit must be several polls, not one.
        assertEquals(180_000L, PeerLivenessPolicy.SILENT_LIMIT_MS)
        assertTrue(PeerLivenessPolicy.SILENT_LIMIT_MS >= 4 * 45_000L)
    }
}
