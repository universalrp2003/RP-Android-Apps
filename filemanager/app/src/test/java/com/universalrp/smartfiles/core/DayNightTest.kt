package com.universalrp.smartfiles.core

import org.junit.Assert.assertEquals
import org.junit.Test

class DayNightTest {
    @Test fun darkFromSevenInTheEveningToSixInTheMorning() {
        val night = (0..23).filter { DayNight.isNight(it) }
        assertEquals(listOf(0, 1, 2, 3, 4, 5, 19, 20, 21, 22, 23), night)
    }
}
