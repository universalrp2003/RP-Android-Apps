package com.universalrp.rpastrology

import com.universalrp.rpastrology.kp.BtrEngine
import com.universalrp.rpastrology.kp.FiveLevels
import com.universalrp.rpastrology.kp.Graha
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

/**
 * Birth-time rectification ranking (owner 0.8.16).
 *
 * The ranked event-candidate list must be ordered by how many entered life
 * events a birth time actually satisfies — never by the raw score sum. A
 * 5/6 window always outranks a 3/6 window even when the 3/6 window's numeric
 * sum is higher, and only ties fall through to score and closeness.
 */
class BtrRankingTest {

    private val recorded: Instant = Instant.parse("2026-12-30T12:00:00Z")

    private val levels = FiveLevels(
        signLord = Graha.SUN,
        starLord = Graha.MOON,
        subLord = Graha.MARS,
        subSubLord = Graha.MERCURY,
        subSubSubLord = Graha.JUPITER
    )

    private fun event(kind: String, negative: Boolean = false) = BtrEngine.LifeEvent(
        kindKey = kind,
        date = LocalDate.of(2020, 6, 1),
        titleEn = kind,
        titleTa = kind,
        houses = setOf(2, 7, 11),
        negative = negative
    )

    private fun match(
        lifeEvent: BtrEngine.LifeEvent,
        passed: Boolean,
        score: Double
    ) = BtrEngine.EventMatch(
        event = lifeEvent,
        matches = passed,
        dbasLords = listOf(Graha.SUN, Graha.MOON, Graha.MARS),
        cslSignifies = setOf(2, 7),
        score = score,
        noteEn = "",
        noteTa = ""
    )

    /**
     * Candidate passing [passes] of [total] events, where passed events carry
     * [passScore] and failed events keep [failScore] (the strict scorer still
     * awards partial points to a failed event, which is exactly why the raw
     * sum cannot be the primary key).
     */
    private fun candidate(
        secondsFromRecorded: Long,
        passes: Int,
        total: Int,
        passScore: Double = 6.5,
        failScore: Double = 0.0,
        negativeIndices: Set<Int> = emptySet()
    ): BtrEngine.EventCandidate {
        val events = (1..total).map { idx ->
            event("event$idx", negative = idx in negativeIndices)
        }
        val perEvent = events.mapIndexed { idx, lifeEvent ->
            match(lifeEvent, idx < passes, if (idx < passes) passScore else failScore)
        }
        val mid = recorded.plusSeconds(secondsFromRecorded)
        return BtrEngine.EventCandidate(
            birthInstant = mid,
            lagnaLevels = levels,
            matches = perEvent.count { it.matches },
            perEvent = perEvent,
            totalScore = perEvent.sumOf { it.score },
            windowStart = mid,
            windowEnd = mid,
            midpoint = mid
        )
    }

    @Test
    fun passedCountIsTheNumberOfSatisfiedEvents() {
        // The failed event keeps 0 here, so the raw sum is exactly the five
        // passing events at the strict 6.5 pass mark. (A failed event can
        // carry partial points — that is the other test's point.)
        val fiveOfSix = candidate(0, passes = 5, total = 6, failScore = 0.0)
        assertEquals(5, fiveOfSix.passedCount)
        assertEquals(6, fiveOfSix.eventCount)
        assertEquals(5.0 / 6.0, fiveOfSix.passRatio, 1e-12)
        assertEquals(5 * 6.5, fiveOfSix.totalScore, 1e-9)
        // Same passes, but a partially-scored failure: the raw sum moves
        // while passedCount does not — which is exactly why it is the key.
        val partiallyScored = candidate(0, passes = 5, total = 6, failScore = 9.0)
        assertEquals(5, partiallyScored.passedCount)
        assertEquals(5 * 6.5 + 9.0, partiallyScored.totalScore, 1e-9)
    }

    @Test
    fun fiveOfSixOutranksThreeOfSixWithHigherRawSum() {
        // 5 x 6.5 = 32.5 raw score.
        val fiveOfSix = candidate(120, passes = 5, total = 6, passScore = 6.5, failScore = 0.0)
        // 3 x 9.9 + 3 x 1.0 = 32.7 raw score: higher sum, fewer events.
        val threeOfSix = candidate(-120, passes = 3, total = 6, passScore = 9.9, failScore = 1.0)
        assertTrue("the 3/6 raw sum must be higher", threeOfSix.totalScore > fiveOfSix.totalScore)
        assertTrue("5/6 must outrank 3/6", fiveOfSix.outranks(threeOfSix, recorded))
        assertFalse(threeOfSix.outranks(fiveOfSix, recorded))
    }

    @Test
    fun rankingComparatorPutsPassedEventsFirst() {
        val threeOfSix = candidate(30, passes = 3, total = 6, passScore = 10.0, failScore = 2.0)
        val fiveOfSix = candidate(240, passes = 5, total = 6, passScore = 5.0, failScore = 0.5)
        val fourOfSix = candidate(-240, passes = 4, total = 6, passScore = 8.0, failScore = 1.5)
        val ranked = listOf(threeOfSix, fiveOfSix, fourOfSix)
            .sortedWith(BtrEngine.candidateRanking(recorded))
        assertEquals(
            listOf(5, 4, 3),
            ranked.map { it.passedCount }
        )
        assertEquals(fiveOfSix, ranked.first())
    }

    @Test
    fun negativeAnchorThatHoldsCountsAsPassedEvents() {
        // 4 positives + the negative anchor correctly absent = 5 passes,
        // still ahead of a 4-pass window with a bigger raw sum.
        val withHeldAnchor = candidate(
            60, passes = 5, total = 6, passScore = 4.0, failScore = 0.0,
            negativeIndices = setOf(6)
        )
        val fourPasses = candidate(
            -60, passes = 4, total = 6, passScore = 9.5, failScore = 1.2
        )
        assertEquals(5, withHeldAnchor.passedCount)
        assertTrue(withHeldAnchor.outranks(fourPasses, recorded))
        assertTrue(withHeldAnchor.totalScore < fourPasses.totalScore)
    }

    @Test
    fun tiesFallThroughToScoreThenCloseness() {
        val nearLowerScore = candidate(60, passes = 4, total = 5, passScore = 6.0)
        val nearHigherScore = candidate(60, passes = 4, total = 5, passScore = 7.0)
        val fartherHighScore = candidate(600, passes = 4, total = 5, passScore = 7.0)

        assertTrue(nearHigherScore.outranks(nearLowerScore, recorded))
        // Same pass count and same score: the window closer to the entered
        // birth time wins.
        assertTrue(nearHigherScore.outranks(fartherHighScore, recorded))
        assertFalse(fartherHighScore.outranks(nearHigherScore, recorded))
        val ranked = listOf(fartherHighScore, nearLowerScore, nearHigherScore)
            .sortedWith(BtrEngine.candidateRanking(recorded))
        assertEquals(nearHigherScore, ranked.first())
        assertEquals(fartherHighScore, ranked[1])
        assertEquals(nearLowerScore, ranked[2])
    }

    @Test
    fun candidatesWithoutAnyPassedEventNeverOutrankAPassingWindow() {
        val none = candidate(0, passes = 0, total = 4, passScore = 6.5, failScore = 2.4)
        val one = candidate(300, passes = 1, total = 4, passScore = 6.5, failScore = 0.0)
        assertEquals(0, none.passedCount)
        assertTrue(none.totalScore > 0.0)
        assertTrue(one.outranks(none, recorded))
        assertFalse(none.outranks(one, recorded))
    }
}
