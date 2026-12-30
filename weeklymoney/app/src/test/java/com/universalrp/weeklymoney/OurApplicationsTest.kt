package com.universalrp.weeklymoney

import org.junit.Assert.*
import org.junit.Test

class OurApplicationsTest {
    @Test fun nameOnlyDirectoryIncludesAllFifteenApps() {
        assertEquals(15, OurApplications.names.size)
        assertEquals(15, OurApplications.names.distinct().size)
        assertFalse(OurApplications.names.contains("Expense Tracker"))
        assertFalse(OurApplications.names.contains("Tamil Podcast Player"))
        assertTrue(OurApplications.names.contains("Tamilan Store"))
        assertTrue(OurApplications.names.contains("Weekly Money (வார வசூல்)"))
        assertFalse(OurApplications.names.any { it.contains("https:") })
    }
}
