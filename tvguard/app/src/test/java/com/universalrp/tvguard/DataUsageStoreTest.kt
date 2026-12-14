package com.universalrp.tvguard

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.universalrp.tvguard.network.DataBytes
import com.universalrp.tvguard.network.DataUsageState
import com.universalrp.tvguard.network.DataUsageStore
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** "Save today and this month": the totals must come back exactly after the app is closed. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class DataUsageStoreTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Test
    fun nothingSavedYetIsAnEmptyStart() {
        assertEquals(DataUsageState(), DataUsageStore(context).load())
    }

    @Test
    fun theTotalsAndTheLastReadingComeBackExactly() {
        val state = DataUsageState(
            dayKey = "2026-12-13",
            monthKey = "2026-12",
            today = DataBytes(500_000_000L, 345_000_000L),
            // Larger than an Int can hold: a month of streaming is tens of gigabytes.
            month = DataBytes(87_654_321_098L, 4_321_098_765L),
            counter = DataBytes(123_456_789_012L, 9_876_543_210L),
            counterAtMs = 1_797_186_599_000L,
            counterElapsedMs = 86_400_000L,
            bootCount = 41,
        )
        DataUsageStore(context).save(state, now = true)
        assertEquals(state, DataUsageStore(context).load())

        // A later, queued save replaces it.
        val later = state.copy(today = DataBytes(501_000_000L, 345_500_000L))
        DataUsageStore(context).save(later)
        assertEquals(later, DataUsageStore(context).load())
    }

    @Test
    fun aTVWithoutAStartCountOrAReadingSavesThatFactToo() {
        val store = DataUsageStore(context)
        store.save(DataUsageState(counter = DataBytes(5L, 6L), bootCount = 3), now = true)
        val cleared = DataUsageState(dayKey = "2026-12-14", monthKey = "2026-12")
        store.save(cleared, now = true)
        // "No reading" and "no start count" must not come back as zeros, or the next reading
        // would be compared with a counter of 0 and count everything since power-on.
        assertEquals(cleared, store.load())
    }
}
