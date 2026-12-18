package com.universalrp.cleansweep.voice

import org.junit.Assert.*
import org.junit.Test

class BriefingsTest {
    @Test fun missingUsageIsNotZero() {
        assertNull(Briefings.mb(null))
        assertNull(Briefings.mb(-1L))
        assertEquals("0.00",Briefings.mb(0L))
    }
    @Test fun decimalMegabytesStayInMegabytes() {
        assertEquals("<0.01",Briefings.mb(1L))
        assertEquals("1.25",Briefings.mb(1_250_000L))
        assertEquals("6150.00",Briefings.mb(6_150_000_000L))
    }
}
