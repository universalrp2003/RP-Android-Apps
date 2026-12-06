package com.universalrp.dailycollection

import org.junit.Assert.*
import org.junit.Test

class OurApplicationsTest {
    @Test fun nameOnlyDirectoryIncludesAllSeventeenApps() {
        assertEquals(18, OurApplications.names.size)
        assertEquals(18, OurApplications.names.distinct().size)
        assertTrue(OurApplications.names.contains("Tamilan Store"))
        assertTrue(OurApplications.names.contains("Daily Collection (தின வசூல்)"))
        assertFalse(OurApplications.names.any { it.contains("https:") })
    }
}
