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
    @Test fun cpuUsesCounterDeltaAndDoesNotDoubleCountGuest() {
        val before = PillResourcePolicy.parseCpu("cpu 100 10 20 700 10 0 0 0 80 10")!!
        val after = PillResourcePolicy.parseCpu("cpu 150 10 40 730 10 0 0 0 90 10")!!
        assertEquals(840L, before.total)
        assertEquals(70, PillResourcePolicy.cpuPercent(before,after))
        assertNull(PillResourcePolicy.cpuPercent(null,after))
        assertNull(PillResourcePolicy.cpuPercent(after,before))
        assertNull(PillResourcePolicy.parseCpu("cpu nope"))
    }
}
