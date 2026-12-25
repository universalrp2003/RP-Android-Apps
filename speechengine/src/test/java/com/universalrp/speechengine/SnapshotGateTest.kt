package com.universalrp.speechengine

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SnapshotGateTest {
    @Test fun waitsForFirstSecondThenSpacesSnapshotsOneSecondApart() {
        val gate = SnapshotGate(16000, 16000)
        assertFalse(gate.due(8000))
        assertFalse(gate.due(15999))
        assertTrue(gate.due(16000))
        assertFalse(gate.due(24000))
        assertFalse(gate.due(31999))
        assertTrue(gate.due(32000))
        assertTrue(gate.due(48000))
    }

    @Test fun firstSnapshotCanBeLaterThanTheGate() {
        val gate = SnapshotGate(16000, 16000)
        assertTrue(gate.due(20000))
        assertFalse(gate.due(21000))
        assertTrue(gate.due(36000))
    }
}
