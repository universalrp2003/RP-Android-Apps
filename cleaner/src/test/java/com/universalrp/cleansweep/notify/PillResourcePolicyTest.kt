package com.universalrp.cleansweep.notify

import org.junit.Assert.*
import org.junit.Test

class PillResourcePolicyTest {
    @Test fun segmentsAndUnavailable() {
        assertNull(PillResourcePolicy.segments(null))
        assertNull(PillResourcePolicy.segments(-1))
        assertEquals(listOf(0,1,1,2,2,3,3,4,4), listOf(0,1,25,26,50,51,75,76,100).map { PillResourcePolicy.segments(it) })
    }
    @Test fun fillTracksPositionWithinEachBand() {
        assertEquals(1f, PillResourcePolicy.segmentFill(62,0)!!, 0.001f)
        assertEquals(1f, PillResourcePolicy.segmentFill(62,1)!!, 0.001f)
        assertEquals(0.48f, PillResourcePolicy.segmentFill(62,2)!!, 0.001f)
        assertEquals(0.56f, PillResourcePolicy.segmentFill(64,2)!!, 0.001f)
        assertEquals(0f, PillResourcePolicy.segmentFill(62,3)!!, 0.001f)
        assertEquals(0f, PillResourcePolicy.segmentFill(0,0)!!, 0.001f)
        assertEquals(1f, PillResourcePolicy.segmentFill(100,3)!!, 0.001f)
        assertNull(PillResourcePolicy.segmentFill(null,0))
        assertNull(PillResourcePolicy.segmentFill(101,0))
        assertNull(PillResourcePolicy.segmentFill(50,4))
    }
    @Test fun ramIsSystemTotalLessAvailable() {
        assertEquals(75, PillResourcePolicy.ramPercent(1000,250))
        assertNull(PillResourcePolicy.ramPercent(0,0))
        assertNull(PillResourcePolicy.ramPercent(100,101))
    }
    @Test fun cpuClockRatioIsNotCpuWorkload() {
        assertEquals(92, PillResourcePolicy.cpuFrequencyPercent(2131,2304))
        assertEquals(58, PillResourcePolicy.cpuFrequencyPercent(1344,2304))
        assertNull(PillResourcePolicy.cpuFrequencyPercent(null,2304))
        assertNull(PillResourcePolicy.cpuFrequencyPercent(1000,null))
        assertNull(PillResourcePolicy.cpuFrequencyPercent(0,2304))
        assertNull(PillResourcePolicy.cpuFrequencyPercent(2500,2304))
        assertNull(PillResourcePolicy.cpuFrequencyPercent(1000,0))
    }
}
