package com.universalrp.tvguard.memory

import org.junit.Assert.assertEquals
import org.junit.Test

class MemoryChangeTest {
    @Test fun reportsIncreaseDecreaseAndNoChangeWithoutInventingFreedMemory() {
        assertEquals(80L, availableMemoryChangeMb(1000, 1080))
        assertEquals(-80L, availableMemoryChangeMb(1000, 920))
        assertEquals(0L, availableMemoryChangeMb(1000, 1000))
    }
}
