package com.universalrp.tvguard

import com.universalrp.tvguard.network.DataBytes
import com.universalrp.tvguard.network.DataReading
import com.universalrp.tvguard.network.DataUsageFormat
import com.universalrp.tvguard.network.DataUsageRules
import com.universalrp.tvguard.network.DataUsageState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Today's and this month's data use: what is added, what is left out, and when each total
 * starts again. Every case is a situation a real TV produces - a new day, the 1st of the month,
 * a restart, a clock that has not been set yet, counters that jump backwards.
 */
class DataUsageRulesTest {

    private val india: ZoneId = ZoneId.of("Asia/Kolkata")

    /** Local time in India as epoch milliseconds. */
    private fun at(year: Int, month: Int, day: Int, hour: Int = 12, minute: Int = 0, second: Int = 0): Long =
        LocalDateTime.of(year, month, day, hour, minute, second).atZone(india).toInstant().toEpochMilli()

    private fun reading(down: Long, up: Long, nowMs: Long, elapsedMs: Long, boot: Int? = 7) =
        DataReading(DataBytes(down, up), nowMs, elapsedMs, boot)

    private fun mb(n: Long) = n * 1_000_000L

    /** A TV that has already been read once at noon on 13 December, one hour after it started. */
    private fun started(): DataUsageState = DataUsageRules.advance(
        DataUsageState(),
        reading(mb(1_000), mb(100), at(2026, 12, 13), 3_600_000L),
        india,
    )

    @Test
    fun theFirstReadingOnlyMarksTheStartingPoint() {
        // The TV had already used 1 GB before the feature was first switched on. That is not
        // today's use as far as anyone can tell, so nothing is claimed.
        val state = started()
        assertEquals(DataBytes.ZERO, state.today)
        assertEquals(DataBytes.ZERO, state.month)
        assertEquals("2026-12-13", state.dayKey)
        assertEquals("2026-12", state.monthKey)
        assertEquals(DataBytes(mb(1_000), mb(100)), state.counter)
    }

    @Test
    fun laterReadingsAddTheDifferenceToTodayAndToTheMonth() {
        var state = started()
        state = DataUsageRules.advance(state, reading(mb(1_500), mb(445), at(2026, 12, 13, 12, 0, 5), 3_605_000L), india)
        assertEquals(DataBytes(mb(500), mb(345)), state.today)
        assertEquals(DataBytes(mb(500), mb(345)), state.month)
        state = DataUsageRules.advance(state, reading(mb(1_520), mb(446), at(2026, 12, 13, 18), 25_200_000L), india)
        assertEquals(DataBytes(mb(520), mb(346)), state.today)
        assertEquals(DataBytes(mb(520), mb(346)), state.month)
        // The owner's example, exactly as the pill shows it.
        assertEquals("520 MB ↓ 346 MB ↑", DataUsageFormat.pair(state.today))
    }

    @Test
    fun aNewDayEmptiesTodayAndKeepsTheMonth() {
        var state = started()
        state = DataUsageRules.advance(state, reading(mb(3_000), mb(300), at(2026, 12, 13, 23, 59, 58), 46_798_000L), india)
        assertEquals(DataBytes(mb(2_000), mb(200)), state.today)
        // Four seconds later it is the 14th. Those seconds of traffic belong to the new day.
        state = DataUsageRules.advance(state, reading(mb(3_010), mb(301), at(2026, 12, 14, 0, 0, 2), 46_802_000L), india)
        assertEquals("2026-12-14", state.dayKey)
        assertEquals(DataBytes(mb(10), mb(1)), state.today)
        assertEquals(DataBytes(mb(2_010), mb(201)), state.month)
    }

    @Test
    fun theFirstOfTheMonthEmptiesBothTotals() {
        var state = DataUsageRules.advance(
            DataUsageState(), reading(mb(1_000), mb(100), at(2026, 12, 31, 20), 3_600_000L), india
        )
        state = DataUsageRules.advance(state, reading(mb(9_000), mb(900), at(2026, 12, 31, 23, 59, 59), 17_999_000L), india)
        assertEquals(DataBytes(mb(8_000), mb(800)), state.month)
        state = DataUsageRules.advance(state, reading(mb(9_004), mb(901), at(2027, 1, 1, 0, 0, 4), 18_004_000L), india)
        assertEquals("2027-01", state.monthKey)
        assertEquals("2027-01-01", state.dayKey)
        // December's 8 GB is gone; only what was used since midnight is shown.
        assertEquals(DataBytes(mb(4), mb(1)), state.month)
        assertEquals(DataBytes(mb(4), mb(1)), state.today)
    }

    @Test
    fun theDayChangesAtMidnightInTheTVsOwnTimeZone() {
        // 23:59:59 and 00:00:00 in India are 18:29:59 and 18:30:00 UTC: the same UTC day.
        assertEquals("2026-12-13", DataUsageRules.dayKey(1_797_186_599_000L, india))
        assertEquals("2026-12-14", DataUsageRules.dayKey(1_797_186_600_000L, india))
        assertEquals("2026-12-13", DataUsageRules.dayKey(1_797_186_600_000L, ZoneId.of("UTC")))
        assertEquals("2026-12", DataUsageRules.monthKey("2026-12-14"))
    }

    @Test
    fun aRestartCountsEverythingSinceTheTVCameBackOn() {
        var state = started()
        state = DataUsageRules.advance(state, reading(mb(1_500), mb(445), at(2026, 12, 13, 13), 7_200_000L), india)
        // Switched off at the wall and on again: the counters restart from zero, and Android's
        // start count goes from 7 to 8. Ten minutes later 80 MB have been used.
        state = DataUsageRules.advance(state, reading(mb(80), mb(6), at(2026, 12, 13, 15), 600_000L, boot = 8), india)
        assertEquals(DataBytes(mb(580), mb(351)), state.today)
        assertEquals(DataBytes(mb(580), mb(351)), state.month)
        assertEquals(8, state.bootCount)
    }

    @Test
    fun aRestartIsRecognisedByUptimeWhenTheTVHasNoStartCount() {
        var state = DataUsageRules.advance(
            DataUsageState(), reading(mb(1_000), mb(100), at(2026, 12, 13), 3_600_000L, boot = null), india
        )
        assertFalse(DataUsageRules.restarted(state, reading(mb(1_001), mb(100), at(2026, 12, 13, 12, 1), 3_660_000L, boot = null)))
        val afterRestart = reading(mb(5_000), mb(500), at(2026, 12, 13, 16), 1_800_000L, boot = null)
        // Uptime went from one hour back to thirty minutes: only a restart does that. Note the
        // counters are *larger* than before, so their size alone would not have shown it.
        assertTrue(DataUsageRules.restarted(state, afterRestart))
        state = DataUsageRules.advance(state, afterRestart, india)
        assertEquals(DataBytes(mb(5_000), mb(500)), state.today)
    }

    @Test
    fun aRestartThatBeganOnAnEarlierDayCountsForTheMonthOnly() {
        var state = started()
        // The TV restarted at 22:00 on the 13th and was next read at 09:00 on the 14th. What it
        // used overnight is this month's, but nobody can say how much of it was after midnight.
        state = DataUsageRules.advance(
            state, reading(mb(700), mb(70), at(2026, 12, 14, 9), 11L * 3_600_000L, boot = 8), india
        )
        assertEquals("2026-12-14", state.dayKey)
        assertEquals(DataBytes.ZERO, state.today)
        assertEquals(DataBytes(mb(700), mb(70)), state.month)
    }

    @Test
    fun aLongGapOverMidnightCountsForTheMonthOnly() {
        var state = started()
        // The pill was off from noon on the 13th until the evening of the 15th, without a restart.
        state = DataUsageRules.advance(state, reading(mb(21_000), mb(2_100), at(2026, 12, 15, 19), 200_000_000L), india)
        assertEquals(DataBytes.ZERO, state.today)
        assertEquals(DataBytes(mb(20_000), mb(2_000)), state.month)
    }

    @Test
    fun aGapThatBeganLastMonthIsNotCounted() {
        var state = DataUsageRules.advance(
            DataUsageState(), reading(mb(1_000), mb(100), at(2026, 12, 30), 3_600_000L), india
        )
        state = DataUsageRules.advance(state, reading(mb(41_000), mb(4_100), at(2027, 1, 3), 300_000_000L), india)
        // 40 GB were used somewhere between 30 December and 3 January. How much of it is
        // January's cannot be known, so January starts honestly at zero.
        assertEquals(DataBytes.ZERO, state.month)
        assertEquals(DataBytes.ZERO, state.today)
        // Counting continues normally from here.
        state = DataUsageRules.advance(state, reading(mb(41_250), mb(4_125), at(2027, 1, 3, 12, 0, 5), 300_005_000L), india)
        assertEquals(DataBytes(mb(250), mb(25)), state.month)
        assertEquals(DataBytes(mb(250), mb(25)), state.today)
    }

    @Test
    fun countersThatDropWithoutARestartAddNothing() {
        var state = started()
        state = DataUsageRules.advance(state, reading(mb(1_500), mb(445), at(2026, 12, 13, 13), 7_200_000L), india)
        // Wi-Fi reconnected and the TV dropped that interface's bytes from its total. The start
        // count is unchanged and uptime moved forward, so this is not a restart: adding the
        // 900 MB "since power-on" again would double-count most of the day.
        val dropped = reading(mb(900), mb(300), at(2026, 12, 13, 13, 0, 5), 7_205_000L)
        assertFalse(DataUsageRules.restarted(state, dropped))
        state = DataUsageRules.advance(state, dropped, india)
        assertEquals(DataBytes(mb(500), mb(345)), state.today)
        // The lower value becomes the new starting point.
        state = DataUsageRules.advance(state, reading(mb(950), mb(310), at(2026, 12, 13, 13, 0, 10), 7_210_000L), india)
        assertEquals(DataBytes(mb(550), mb(355)), state.today)
    }

    @Test
    fun aClockThatHasNotBeenSetYetChangesNothing() {
        var state = started()
        state = DataUsageRules.advance(state, reading(mb(1_500), mb(445), at(2026, 12, 13, 13), 7_200_000L), india)
        val before = state
        // After a power cut a TV box without a clock battery starts in 1970 or on its firmware's
        // build date. Believing that would look like a new month and wipe the totals.
        for (wrong in listOf(0L, at(2015, 1, 1), at(2024, 6, 1), DataUsageRules.EARLIEST_PLAUSIBLE_MS - 1L)) {
            assertFalse(DataUsageRules.clockIsSet(wrong))
            assertEquals(before, DataUsageRules.advance(state, reading(mb(20), mb(2), wrong, 40_000L, boot = 8), india))
        }
        // Once the network sets the clock, everything since the restart is counted in one go.
        state = DataUsageRules.advance(state, reading(mb(60), mb(5), at(2026, 12, 13, 14), 120_000L, boot = 8), india)
        assertEquals(DataBytes(mb(560), mb(350)), state.today)
        assertEquals(DataBytes(mb(560), mb(350)), state.month)
    }

    @Test
    fun aTVThatReportsNoCountersChangesNothing() {
        val state = started()
        assertEquals(state, DataUsageRules.advance(state, DataReading(null, at(2026, 12, 14), 90_000_000L, 7), india))
        assertEquals(state, DataUsageRules.advance(state, reading(-1L, -1L, at(2026, 12, 14), 90_000_000L), india))
        assertNull(DataUsageState().counter)
    }

    @Test
    fun aTotalNeverGoesDownDuringADay() {
        var state = started()
        var down = mb(1_000)
        var previous = 0L
        for (step in 1..200) {
            // Every third reading the counter jumps backwards, as on a TV that rearranges it.
            down = if (step % 3 == 0) down - mb(7) else down + mb(5)
            state = DataUsageRules.advance(
                state, reading(down, mb(100), at(2026, 12, 13, 12, 0, 0) + step * 5_000L, 3_600_000L + step * 5_000L), india
            )
            assertTrue("today fell from $previous to ${state.today.down}", state.today.down >= previous)
            previous = state.today.down
        }
        assertEquals(state.today, state.month)
    }

    @Test
    fun amountsUseTheUnitsAskedForAndAreNeverRoundedUp() {
        assertEquals("0 KB", DataUsageFormat.amount(0L))
        assertEquals("0 KB", DataUsageFormat.amount(999L))
        assertEquals("640 KB", DataUsageFormat.amount(640_999L))
        assertEquals("999 KB", DataUsageFormat.amount(999_999L))
        assertEquals("1 MB", DataUsageFormat.amount(1_000_000L))
        assertEquals("345 MB", DataUsageFormat.amount(345_678_901L))
        assertEquals("999 MB", DataUsageFormat.amount(999_999_999L))
        assertEquals("1.00 GB", DataUsageFormat.amount(1_000_000_000L))
        assertEquals("1.25 GB", DataUsageFormat.amount(1_259_999_999L))
        assertEquals("9.99 GB", DataUsageFormat.amount(9_999_999_999L))
        assertEquals("10.0 GB", DataUsageFormat.amount(10_000_000_000L))
        assertEquals("12.5 GB", DataUsageFormat.amount(12_599_999_999L))
        assertEquals("99.9 GB", DataUsageFormat.amount(99_999_999_999L))
        assertEquals("100 GB", DataUsageFormat.amount(100_000_000_000L))
        assertEquals("1250 GB", DataUsageFormat.amount(1_250_999_999_999L))
        assertEquals("--", DataUsageFormat.amount(-1L))
    }

    @Test
    fun thePillShowsDownloadThenUploadWithArrows() {
        assertEquals("500 MB ↓ 345 MB ↑", DataUsageFormat.pair(DataBytes(500_000_000L, 345_000_000L)))
        assertEquals("12.5 GB ↓ 1.25 GB ↑", DataUsageFormat.pair(DataBytes(12_500_000_000L, 1_250_000_000L)))
        assertEquals("0 KB ↓ 0 KB ↑", DataUsageFormat.pair(DataBytes.ZERO))
        // A TV without counters says so instead of showing a zero that looks measured.
        assertEquals("-- ↓ -- ↑", DataUsageFormat.pair(null))
    }

    @Test
    fun theTotalIsDownloadAndUploadTogether() {
        // The Data usage screen shows this as "Total": 500 MB down and 345 MB up is 845 MB.
        val used = DataBytes(mb(500), mb(345))
        assertEquals(mb(845), used.total)
        assertEquals("845 MB", DataUsageFormat.amount(used.total))
        assertEquals(0L, DataBytes.ZERO.total)
    }
}
