package com.universalrp.pulseeq.audio

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

class EqSettingsCodecTest {
    @Test fun encodingIsIndependentOfTheDeviceLocale() {
        val previous = Locale.getDefault()
        try {
            Locale.setDefault(Locale.GERMANY)

            val encoded = EqSettingsCodec.encodeGains(listOf(1.25f, -2.5f))

            assertEquals("1.25,-2.50", encoded)
            assertEquals(
                listOf(1.25f, -2.5f) + List(Bands.COUNT - 2) { 0f },
                EqSettingsCodec.decodeGains(encoded),
            )
        } finally {
            Locale.setDefault(previous)
        }
    }

    @Test fun malformedOrNonFiniteEntriesKeepTheirBandPositions() {
        val decoded = EqSettingsCodec.decodeGains("3.5,invalid,-20,NaN,Infinity,7")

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
            EqSettingsCodec.encodeGains(listOf(40f, -40f, Float.NaN, Float.POSITIVE_INFINITY)),
        )
    }

    @Test fun bandGainAlwaysRemainsFiniteAndWithinDspBounds() {
        assertEquals(0f, EqSettingsCodec.sanitizeGain(Float.NaN), 0f)
        assertEquals(0f, EqSettingsCodec.sanitizeGain(Float.NEGATIVE_INFINITY), 0f)
        assertEquals(Bands.MIN_DB, EqSettingsCodec.sanitizeGain(-100f), 0f)
        assertEquals(Bands.MAX_DB, EqSettingsCodec.sanitizeGain(100f), 0f)
        assertEquals(4.5f, EqSettingsCodec.sanitizeGain(4.5f), 0f)
    }

    @Test fun preampAlwaysRemainsFiniteAndWithinDspBounds() {
        assertEquals(0f, EqSettingsCodec.sanitizePreamp(Float.NaN), 0f)
        assertEquals(0f, EqSettingsCodec.sanitizePreamp(Float.NEGATIVE_INFINITY), 0f)
        assertEquals(-24f, EqSettingsCodec.sanitizePreamp(-100f), 0f)
        assertEquals(12f, EqSettingsCodec.sanitizePreamp(100f), 0f)
        assertEquals(4.5f, EqSettingsCodec.sanitizePreamp(4.5f), 0f)
    }

    @Test fun ledBrightnessAlwaysRemainsFiniteAndWithinUiBounds() {
        assertEquals(1f, EqSettingsCodec.sanitizeLedBrightness(Float.NaN), 0f)
        assertEquals(1f, EqSettingsCodec.sanitizeLedBrightness(Float.POSITIVE_INFINITY), 0f)
        assertEquals(0.35f, EqSettingsCodec.sanitizeLedBrightness(0f), 0f)
        assertEquals(1f, EqSettingsCodec.sanitizeLedBrightness(2f), 0f)
        assertEquals(0.6f, EqSettingsCodec.sanitizeLedBrightness(0.6f), 0f)
    }
}
