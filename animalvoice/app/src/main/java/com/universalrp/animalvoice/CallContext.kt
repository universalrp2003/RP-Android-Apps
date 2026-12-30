package com.universalrp.animalvoice

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.sin
import kotlin.math.sqrt

/** Iterative radix-2 FFT magnitudes for the first half of the spectrum. Pure Kotlin, no native code. */
object Radix2Fft {
    /** [size] must be a power of two; [samples] supplies up to [size] values from [offset], zero-padded beyond. */
    fun magnitudes(samples: ShortArray, offset: Int = 0, size: Int = 1024, sampleRate: Int = 16000): DoubleArray {
        require(size > 0 && (size and (size - 1)) == 0) { "FFT size must be a power of two" }
        val re = DoubleArray(size)
        val im = DoubleArray(size)
        for (i in 0 until size) {
            val idx = offset + i
            if (idx in samples.indices) {
                val window = 0.5 - 0.5 * cos(2.0 * PI * i / (size - 1))
                re[i] = samples[idx] / 32768.0 * window
            }
        }
        // Bit-reversal permutation.
        var j = 0
        for (i in 1 until size) {
            var bit = size shr 1
            while (j and bit != 0) { j = j xor bit; bit = bit shr 1 }
            j = j or bit
            if (i < j) {
                val tr = re[i]; re[i] = re[j]; re[j] = tr
                val ti = im[i]; im[i] = im[j]; im[j] = ti
            }
        }
        var len = 2
        while (len <= size) {
            val ang = -2.0 * PI / len
            val wr = cos(ang); val wi = sin(ang)
            for (i in 0 until size step len) {
                var cwr = 1.0; var cwi = 0.0
                for (k in 0 until len / 2) {
                    val ur = re[i + k]; val ui = im[i + k]
                    val vr = re[i + k + len / 2] * cwr - im[i + k + len / 2] * cwi
                    val vi = re[i + k + len / 2] * cwi + im[i + k + len / 2] * cwr
                    re[i + k] = ur + vr; im[i + k] = ui + vi
                    re[i + k + len / 2] = ur - vr; im[i + k + len / 2] = ui - vi
                    val nwr = cwr * wr - cwi * wi; cwi = cwr * wi + cwi * wr; cwr = nwr
                }
            }
            len = len shl 1
        }
        return DoubleArray(size / 2) { sqrt(re[it] * re[it] + im[it] * im[it]) }
    }
}

/**
 * Honest acoustic description of a recording: pitch band, rhythm and tonal-vs-harsh texture,
 * plus optional YAMNet-class context. It describes how the sound is shaped; it never claims
 * what the animal meant, wanted or felt. Silence returns null (no hint).
 */
object CallContext {
    enum class Band { LOW, MID, HIGH }
    enum class Rhythm { SUSTAINED, REPEATED, UNKNOWN }
    enum class Texture { TONAL, HARSH, UNKNOWN }

    data class Result(
        val band: Band,
        val rhythm: Rhythm,
        val texture: Texture,
        val dominantHz: Double,
        val flatness: Double,
        val bursts: Int,
    )

    private const val FRAME = 1024
    private const val HOP = 512
    private const val SILENCE_RMS = 0.003
    private const val TONAL_MAX = 0.12
    private const val HARSH_MIN = 0.30

    fun analyze(samples: ShortArray, sampleRate: Int): Result? {
        if (samples.isEmpty() || sampleRate <= 0) return null
        var energy = 0.0
        for (s in samples) { val a = s / 32768.0; energy += a * a }
        if (sqrt(energy / samples.size) < SILENCE_RMS) return null

        // Frame RMS envelope -> burst counting.
        val frameRms = mutableListOf<Double>()
        var pos = 0
        while (pos < samples.size) {
            val end = minOf(pos + FRAME, samples.size)
            var e = 0.0
            for (i in pos until end) { val a = samples[i] / 32768.0; e += a * a }
            frameRms.add(sqrt(e / (end - pos)))
            pos += HOP
        }
        val peak = frameRms.maxOrNull() ?: 0.0
        val activeThreshold = maxOf(0.008, peak * 0.18)
        var bursts = 0
        var active = 0
        var wasActive = false
        for (rms in frameRms) {
            val now = rms >= activeThreshold
            if (now) { active++; if (!wasActive) bursts++ }
            wasActive = now
        }
        val activeFraction = if (frameRms.isEmpty()) 0.0 else active.toDouble() / frameRms.size
        val rhythm = when {
            bursts >= 3 && activeFraction < 0.90 -> Rhythm.REPEATED
            bursts <= 1 && activeFraction >= 0.60 -> Rhythm.SUSTAINED
            else -> Rhythm.UNKNOWN
        }

        // Average spectrum over active frames (capped for speed on long recordings).
        val spectrum = DoubleArray(FRAME / 2)
        var averaged = 0
        var frameStart = 0
        var frameIndex = 0
        while (frameStart < samples.size && averaged < 160) {
            if ((frameRms.getOrNull(frameIndex) ?: 0.0) >= activeThreshold) {
                val mags = Radix2Fft.magnitudes(samples, frameStart, FRAME, sampleRate)
                for (i in spectrum.indices) spectrum[i] += mags[i]
                averaged++
            }
            frameStart += HOP; frameIndex++
        }
        if (averaged == 0) return null

        val binHz = sampleRate.toDouble() / FRAME
        val loBin = maxOf(1, (50.0 / binHz).toInt())
        val hiBin = minOf(spectrum.lastIndex, (minOf(8000.0, sampleRate / 2.0) / binHz).toInt())
        var peakBin = loBin; var peakVal = -1.0
        var logSum = 0.0; var arithSum = 0.0; var counted = 0
        for (b in loBin..hiBin) {
            val power = spectrum[b] * spectrum[b] + 1e-12
            logSum += ln(power); arithSum += power; counted++
            if (spectrum[b] > peakVal) { peakVal = spectrum[b]; peakBin = b }
        }
        val flatness = if (counted == 0 || arithSum <= 0.0) 1.0
            else kotlin.math.exp(logSum / counted) / (arithSum / counted)
        val dominantHz = peakBin * binHz
        val band = when {
            dominantHz < 800.0 -> Band.LOW
            dominantHz < 3000.0 -> Band.MID
            else -> Band.HIGH
        }
        val texture = when {
            flatness < TONAL_MAX -> Texture.TONAL
            flatness > HARSH_MIN -> Texture.HARSH
            else -> Texture.UNKNOWN
        }
        return Result(band, rhythm, texture, dominantHz, flatness, bursts)
    }

    /** YAMNet vocalization classes mapped to acoustic-shape phrases only — never to intent or emotion. */
    private val contextPhrases = mapOf(
        "Purr" to ("very low, rhythmic pulsing (purr-like)" to "மிகக் குறைந்த, தாளமுடைய துடிப்பு (பூனை முணுமுணுப்பு போன்ற)"),
        "Meow" to ("a drawn-out tonal mew (meow-like)" to "நீளமான ஒலித் தன்மையுள்ள குரல் (பூனைக் குரல் போன்ற)"),
        "Hiss" to ("a hissing broadband sound (hiss-like)" to "சீறும் பரந்த ஒலி (சீற்றம் போன்ற)"),
        "Growling" to ("low harsh rumbling (growl-like)" to "குறைந்த கரகரப்பான உறுமல் (உறுமல் போன்ற)"),
        "Bark" to ("short harsh bursts (bark-like)" to "குறுகிய கரகரப்பான வெடிப்புகள் (குரைப்பு போன்ற)"),
        "Whimper (dog)" to ("thin, weak repeated whines (whimper-like)" to "மெல்லிய, வலுவற்ற மீண்டும் மீண்டும் குரல்கள் (மெல்லிய நாய்க் குரல் போன்ற)"),
        "Howl" to ("a long sustained wail (howl-like)" to "நீண்ட தொடர்ந்த ஒலி (ஊளை போன்ற)"),
        "Chirp, tweet" to ("short high chirps (chirp-like)" to "குறுகிய உயர் சிறகொலிகள் (சிறு பறவைக் குரல் போன்ற)"),
        "Squawk" to ("loud harsh bursts (squawk-like)" to "உரத்த கரகரப்பான வெடிப்புகள் (உரத்த பறவைக் குரல் போன்ற)"),
        "Coo" to ("soft low cooing tones (coo-like)" to "மென்மையான குறைந்த குரல்கள் (புறாக் குரல் போன்ற)"),
        "Caw" to ("harsh repeated caws (caw-like)" to "கரகரப்பான மீண்டும் மீண்டும் கா கா (காகக் குரல் போன்ற)"),
    )

    fun hint(result: Result, yamnetLabels: List<String>, tamil: Boolean): String {
        val bandText = when (result.band) {
            Band.LOW -> if (tamil) "குறைந்த சுருதி" else "low-pitched"
            Band.MID -> if (tamil) "நடுத்தர சுருதி" else "mid-pitched"
            Band.HIGH -> if (tamil) "உயர் சுருதி" else "high-pitched"
        }
        val parts = mutableListOf(bandText)
        when (result.texture) {
            Texture.TONAL -> parts.add(if (tamil) "ஒலித் தன்மையுள்ள (குரல்/பாடல் போன்ற)" else "tonal (whistle/song-like)")
            Texture.HARSH -> parts.add(if (tamil) "கரகரப்பான (கடினமான, பரந்த)" else "harsh (rough, broadband)")
            Texture.UNKNOWN -> Unit
        }
        when (result.rhythm) {
            Rhythm.SUSTAINED -> parts.add(if (tamil) "ஒரு தொடர்ந்த ஒலி" else "one sustained sound")
            Rhythm.REPEATED -> parts.add(if (tamil) "மீண்டும் மீண்டும் வரும் குறுகிய ஒலிகள்" else "repeated short bursts")
            Rhythm.UNKNOWN -> Unit
        }
        val context = yamnetLabels.firstNotNullOfOrNull { contextPhrases[it] }
        if (context != null) parts.add(if (tamil) context.second else context.first)
        val body = parts.joinToString(", ")
        return if (tamil) "ஒலி அமைப்பு (ஒலிக் குறிப்பு மட்டும்; நோக்கமோ பொருளோ அல்ல): $body."
            else "Call pattern (acoustic clue only, not meaning or mood): $body."
    }
}
