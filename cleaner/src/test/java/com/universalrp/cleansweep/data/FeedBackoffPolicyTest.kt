package com.universalrp.cleansweep.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** v3.23 — the six-hour per-feed pause that stops dead sources being asked every cycle. */
class FeedBackoffPolicyTest {
    private val hour = 60L * 60L * 1000L
    private val now = 1_700_000_000_000L

    @Test fun fourOhThreeAndFourOhFourPauseImmediately() {
        assertTrue(FeedBackoffPolicy.coolsDownImmediately(403))
        assertTrue(FeedBackoffPolicy.coolsDownImmediately(404))
        assertTrue(FeedBackoffPolicy.coolsDownImmediately(500))
        assertTrue(FeedBackoffPolicy.coolsDownImmediately(503))
    }

    @Test fun aServerErrorRangeIsCoveredButClientNoiseIsNot() {
        assertFalse(FeedBackoffPolicy.coolsDownImmediately(400))
        assertFalse(FeedBackoffPolicy.coolsDownImmediately(401))
        assertFalse(FeedBackoffPolicy.coolsDownImmediately(429))
        assertFalse(FeedBackoffPolicy.coolsDownImmediately(200))
        assertFalse(FeedBackoffPolicy.coolsDownImmediately(FeedBackoffPolicy.HTTP_STATUS_UNKNOWN))
    }

    @Test fun aDeadFeedRestsForExactlySixHours() {
        val state = FeedBackoffPolicy.afterFailure(FeedBackoffPolicy.State(), 404, now)
        assertEquals(now + 6 * hour, state.cooldownUntilMs)
        assertTrue(state.coolingDown(now + 1))
        assertTrue(state.coolingDown(now + 6 * hour - 1))
        assertFalse("the pause must end, not last forever", state.coolingDown(now + 6 * hour))
    }

    @Test fun twoOrdinaryFailuresAreEnoughButOneIsNot() {
        val first = FeedBackoffPolicy.afterFailure(FeedBackoffPolicy.State(), FeedBackoffPolicy.HTTP_STATUS_UNKNOWN, now)
        assertFalse("one timeout must not rest a feed", first.coolingDown(now))
        assertEquals(1, first.failures)
        val second = FeedBackoffPolicy.afterFailure(first, FeedBackoffPolicy.HTTP_STATUS_UNKNOWN, now)
        assertTrue(second.coolingDown(now))
    }

    @Test fun aSuccessClearsBothTheCounterAndThePause() {
        val cooling = FeedBackoffPolicy.afterFailure(FeedBackoffPolicy.State(), 500, now)
        val healed = FeedBackoffPolicy.afterSuccess(cooling)
        assertEquals(FeedBackoffPolicy.State(), healed)
        assertFalse(healed.coolingDown(now))
    }

    @Test fun aFeedThatRecoversIsNotHeldBackAfterExpiry() {
        val cooling = FeedBackoffPolicy.afterFailure(FeedBackoffPolicy.State(), 403, now)
        assertFalse(cooling.coolingDown(now + 7 * hour))
        // A failure after the pause ended starts a fresh pause, not a doubled one.
        val again = FeedBackoffPolicy.afterFailure(cooling, 403, now + 7 * hour)
        assertEquals(now + 13 * hour, again.cooldownUntilMs)
    }

    @Test fun selectionSkipsCoolingFeedsAndKeepsTheRest() {
        val feeds = listOf("a", "b", "c")
        val states = mapOf("b" to FeedBackoffPolicy.State(cooldownUntilMs = now + hour))
        assertEquals(listOf("a", "c"), FeedBackoffPolicy.select(feeds, states, now))
    }

    @Test fun everythingCoolingNeverMeansEverythingSilent() {
        val feeds = listOf("a", "b")
        val states = mapOf("a" to FeedBackoffPolicy.State(cooldownUntilMs = now + hour),
            "b" to FeedBackoffPolicy.State(cooldownUntilMs = now + hour))
        // A total cooldown is far more likely to be our own network than two publishers failing at the
        // same moment, so the pool is asked again instead of the bulletin going empty.
        assertEquals(feeds, FeedBackoffPolicy.select(feeds, states, now))
    }

    @Test fun theRecordSurvivesAndRefusesGarbage() {
        val state = FeedBackoffPolicy.State(failures = 1, cooldownUntilMs = now + hour)
        assertEquals(state, FeedBackoffPolicy.decode(FeedBackoffPolicy.encode(state)))
        assertEquals(FeedBackoffPolicy.State(), FeedBackoffPolicy.decode(null))
        assertEquals(FeedBackoffPolicy.State(), FeedBackoffPolicy.decode(""))
        assertEquals(FeedBackoffPolicy.State(), FeedBackoffPolicy.decode("nonsense"))
        assertEquals(FeedBackoffPolicy.State(), FeedBackoffPolicy.decode("2|notanumber"))
        assertEquals(FeedBackoffPolicy.State(), FeedBackoffPolicy.decode("-1|-1"))
    }

    @Test fun theCooldownLengthIsTheSixHoursTheOwnerAskedFor() {
        assertEquals(6 * hour, FeedBackoffPolicy.COOLDOWN_MS)
        assertEquals(2, FeedBackoffPolicy.CONSECUTIVE_FAILURE_LIMIT)
    }
}
