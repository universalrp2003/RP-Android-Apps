package com.universalrp.cleansweep.notify

import org.junit.Assert.*
import org.junit.Test

class PillResourcePolicyTest {
    @Test fun segmentsAndUnavailable() {
        assertNull(PillResourcePolicy.segments(null))
        assertNull(PillResourcePolicy.segments(-1))
        assertEquals(listOf(0,1,1,2,2,3,3,4,4), listOf(0,1,25,26,50,51,75,76,100).map { PillResourcePolicy.segments(it) })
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
