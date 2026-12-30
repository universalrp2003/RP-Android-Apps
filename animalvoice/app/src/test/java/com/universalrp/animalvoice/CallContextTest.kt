package com.universalrp.animalvoice

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

class CallContextTest {
    private fun sine(freqHz: Double, seconds: Double, rate: Int = 16000, amplitude: Int = 12000): ShortArray {
        val n = (seconds * rate).toInt()
        return ShortArray(n) { i -> (sin(2.0 * PI * freqHz * i / rate) * amplitude).toInt().toShort() }
    }

    private fun noiseBursts(rate: Int = 16000): ShortArray {
        val random = Random(42)
        val out = mutableListOf<Short>()
        repeat(5) {
            repeat((0.12 * rate).toInt()) { out.add((random.nextInt(-10000, 10001)).toShort()) }
            repeat((0.28 * rate).toInt()) { out.add(0) }
        }
        return out.toShortArray()
    }

    @Test fun sustainedSineIsTonalMidPitch() {
        val result = CallContext.analyze(sine(1500.0, 1.0), 16000)
        assertNotNull(result)
        assertEquals(CallContext.Band.MID, result!!.band)
        assertEquals(CallContext.Texture.TONAL, result.texture)
        assertEquals(CallContext.Rhythm.SUSTAINED, result.rhythm)
        assertTrue("dominant ${result.dominantHz}", kotlin.math.abs(result.dominantHz - 1500.0) < 250.0)
    }

    @Test fun pitchBandsFollowDominantFrequency() {
        assertEquals(CallContext.Band.LOW, CallContext.analyze(sine(300.0, 1.0), 16000)?.band)
        assertEquals(CallContext.Band.HIGH, CallContext.analyze(sine(4500.0, 1.0), 16000)?.band)
    }

    @Test fun noiseBurstsAreHarshAndRepeated() {
        val result = CallContext.analyze(noiseBursts(), 16000)
        assertNotNull(result)
        assertEquals(CallContext.Texture.HARSH, result!!.texture)
        assertEquals(CallContext.Rhythm.REPEATED, result.rhythm)
        assertTrue("bursts ${result.bursts}", result.bursts >= 3)
    }

    @Test fun silenceAndEmptyInputGiveNoHint() {
        assertNull(CallContext.analyze(ShortArray(16000), 16000))
        assertNull(CallContext.analyze(ShortArray(0), 16000))
        assertNull(CallContext.analyze(sine(1000.0, 0.5, amplitude = 40), 16000))
    }

    @Test fun hintFramesAcousticsHonestlyInBothLanguages() {
        val result = CallContext.analyze(noiseBursts(), 16000)!!
        val english = CallContext.hint(result, listOf("Bark"), tamil = false)
        assertTrue(english, english.contains("acoustic clue only"))
        assertTrue(english, english.contains("not meaning"))
        assertTrue(english, english.contains("bark-like"))
        assertTrue(english, english.contains("harsh"))
        val tamil = CallContext.hint(result, listOf("Bark"), tamil = true)
        assertTrue(tamil, tamil.contains("ஒலிக் குறிப்பு"))
        assertTrue(tamil, tamil.contains("குரைப்பு"))
    }

    @Test fun tonalHintUsesYamnetContextWithoutClaimingMeaning() {
        val result = CallContext.analyze(sine(4500.0, 1.0), 16000)!!
        val english = CallContext.hint(result, listOf("Chirp, tweet"), tamil = false)
        assertTrue(english, english.contains("high-pitched"))
        assertTrue(english, english.contains("chirp-like"))
        assertFalse(english.contains("means"))
        assertFalse(english.contains("wants"))
        assertFalse(english.contains("happy"))
    }
}
