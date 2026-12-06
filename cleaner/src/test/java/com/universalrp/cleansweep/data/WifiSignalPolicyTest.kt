package com.universalrp.cleansweep.data

import org.junit.Assert.*
import org.junit.Test

/**
 * 3.14: the Wi-Fi percentage the owner asked for — "wifi signal % like same as mobile signal %
 * calculations from dbm". These are pure-JVM checks; they do not read a radio or prove a phone.
 */
class WifiSignalPolicyTest {
    @Test fun mirrorsTheSimCurveExactly() {
        // -91 dBm is 18 points above the -100 dBm floor, two points per dBm.
        assertEquals(18, WifiSignalPolicy.percent(-91))
        assertEquals(2 * (-91 + 100), WifiSignalPolicy.percent(-91))
    }

    @Test fun endpointsAndClamping() {
        assertEquals(0, WifiSignalPolicy.percent(-100))
        assertEquals(100, WifiSignalPolicy.percent(-50))
        assertEquals(0, WifiSignalPolicy.percent(-110))
        assertEquals(100, WifiSignalPolicy.percent(-30))
    }

    @Test fun unknownIsNeverZero() {
        assertNull(WifiSignalPolicy.percent(null))
        // Several OEMs report these when the radio has no reading at all.
        assertNull(WifiSignalPolicy.percent(0))
        assertNull(WifiSignalPolicy.percent(63))
        assertNull(WifiSignalPolicy.percent(-127))
    }

    @Test fun everyDbmStepMovesTheNumber() {
        val numbers = (-100..-50).map { WifiSignalPolicy.percent(it)!! }
        // 51 readings, two points per dBm, so every one of them is a different number and only the
        // two exact range ends sit on a clamp.
        assertEquals(numbers.size, numbers.distinct().size)
        assertEquals(1, numbers.count { it == 0 })
        assertEquals(1, numbers.count { it == 100 })
        assertEquals((-98..-52).map { 2 * (it + 100) }.toSet(),
            (-98..-52).map { WifiSignalPolicy.percent(it) }.toSet())
    }

    @Test fun tonesMatchTheSimThresholds() {
        assertEquals(0, WifiSignalPolicy.tone(0))
        assertEquals(0, WifiSignalPolicy.tone(24))
        assertEquals(1, WifiSignalPolicy.tone(25))
        assertEquals(1, WifiSignalPolicy.tone(59))
        assertEquals(2, WifiSignalPolicy.tone(60))
        assertEquals(2, WifiSignalPolicy.tone(100))
        assertEquals(-1, WifiSignalPolicy.tone(null))
    }

    @Test fun disconnectedLinkHasNoPercentage() {
        assertNull(WifiLink(connected = false, dbm = -60).percent)
        assertEquals(80, WifiLink(connected = true, dbm = -60).percent)
        assertNull(WifiLink(connected = true, dbm = null).percent)
    }

    @Test fun theWifiCurveIsTheSimFamilyOnItsOwnRange() {
        // Same shape as the SIM reading (two points per dBm, clamped ends) but Wi-Fi uses the
        // -100…-50 window, so an equally strong Wi-Fi link and LTE cell do not share a number.
        assertEquals(50, WifiSignalPolicy.percent(-75))
        assertEquals(SimSignalPolicy.tone(WifiSignalPolicy.percent(-75)), SimSignalPolicy.tone(50))
        assertNotEquals(SimSignalPolicy.percent(-75, "LTE_RSRP"), WifiSignalPolicy.percent(-75))
    }
}
