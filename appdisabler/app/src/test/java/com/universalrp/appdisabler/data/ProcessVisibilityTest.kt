package com.universalrp.appdisabler.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProcessVisibilityTest {
    @Test fun exactAndPrivateColonProcessesBelongToThePackage() {
        val packageName = "com.example.app"
        assertTrue(packageHasVisibleProcess(packageName, setOf(packageName)))
        assertTrue(packageHasVisibleProcess(packageName, setOf("com.example.app:remote")))
        assertTrue(packageHasVisibleProcess(packageName, setOf("other.pkg", "com.example.app:worker")))
    }

    @Test fun similarlyPrefixedPackageNamesDoNotMatch() {
        assertFalse(packageHasVisibleProcess("com.example.app", setOf("com.example.application")))
        assertFalse(packageHasVisibleProcess("com.example.app", setOf("com.example.app2:remote")))
    }

    @Test fun absentOrUnknownSnapshotsAreNotReportedAsRunning() {
        assertFalse(packageHasVisibleProcess("com.example.app", emptySet()))
        assertFalse(packageHasVisibleProcess("com.example.app", null))
        assertFalse(packageHasVisibleProcess("", setOf("com.example.app")))
    }
}
