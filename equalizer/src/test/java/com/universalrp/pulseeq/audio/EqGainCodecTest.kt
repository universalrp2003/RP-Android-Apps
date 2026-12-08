package com.universalrp.pulseeq.audio

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

class EqGainCodecTest {
    @Test fun encodingIsIndependentOfTheDeviceLocale() {
        val previous = Locale.getDefault()
        try {
            Locale.setDefault(Locale.GERMANY)

            val encoded = EqGainCodec.encode(listOf(1.25f, -2.5f))

            assertEquals("1.25,-2.50", encoded)
            assertEquals(listOf(1.25f, -2.5f) + List(Bands.COUNT - 2) { 0f }, EqGainCodec.decode(encoded))
        } finally {
            Locale.setDefault(previous)
        }
    }

    @Test fun malformedOrNonFiniteEntriesKeepTheirBandPositions() {
        val decoded = EqGainCodec.decode("3.5,invalid,-20,NaN,Infinity,7")

        assertEquals(Bands.COUNT, decoded.size)
        assertEquals(3.5f, decoded[0], 0f)
        assertEquals(0f, decoded[1], 0f)
        assertEquals(Bands.MIN_DB, decoded[2], 0f)
        assertEquals(0f, decoded[3], 0f)
        assertEquals(0f, decoded[4], 0f)
        assertEquals(7f, decoded[5], 0f)
    }

    @Test fun encodingClampsValuesAndReplacesNonFiniteInputs() {
        assertEquals(
            "12.00,-12.00,0.00,0.00",
            EqGainCodec.encode(listOf(40f, -40f, Float.NaN, Float.POSITIVE_INFINITY)),
        )
    }
}
