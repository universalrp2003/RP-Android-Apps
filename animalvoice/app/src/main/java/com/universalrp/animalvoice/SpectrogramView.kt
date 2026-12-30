package com.universalrp.animalvoice

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import kotlin.math.pow

/**
 * Rolling sound picture built from the live microphone chunks in RAM (no disk writes).
 * Each column is [BINS] log-spaced frequency energies, lowest pitch first (drawn at the bottom).
 */
object Spectrogram {
    const val BINS = 48
    private const val FFT_SIZE = 1024
    private const val MIN_HZ = 80.0

    /** Normalised 0..1 energies for one chunk; an all-silent chunk gives all zeros. */
    fun binsFor(chunk: ShortArray, sampleRate: Int, bins: Int = BINS): List<Float> {
        if (chunk.isEmpty() || sampleRate <= 0) return List(bins) { 0f }
        val source = if (chunk.size > FFT_SIZE) chunk.copyOfRange(chunk.size - FFT_SIZE, chunk.size) else chunk
        val mags = Radix2Fft.magnitudes(source, 0, FFT_SIZE, sampleRate)
        val binHz = sampleRate.toDouble() / FFT_SIZE
        val maxHz = minOf(8000.0, sampleRate / 2.0)
        val out = FloatArray(bins)
        var peak = 0.0
        for (i in 0 until bins) {
            val lo = MIN_HZ * (maxHz / MIN_HZ).pow(i.toDouble() / bins)
            val hi = MIN_HZ * (maxHz / MIN_HZ).pow((i + 1).toDouble() / bins)
            val loBin = maxOf(1, (lo / binHz).toInt())
            val hiBin = minOf(mags.lastIndex, maxOf(loBin, (hi / binHz).toInt()))
            var m = 0.0
            for (b in loBin..hiBin) if (mags[b] > m) m = mags[b]
            out[i] = m.toFloat()
            if (m > peak) peak = m
        }
        if (peak <= 0.0) return List(bins) { 0f }
        val peakF = peak.toFloat()
        return out.map { (it / peakF).coerceIn(0f, 1f) }
    }

    /** Columns for a finished recording, oldest first; used if live chunks were unavailable. */
    fun columnsFor(samples: ShortArray, sampleRate: Int, hop: Int = 2048, maxColumns: Int = 140): List<List<Float>> {
        if (samples.isEmpty()) return emptyList()
        val cols = mutableListOf<List<Float>>()
        var pos = 0
        while (pos < samples.size) {
            val end = minOf(pos + FFT_SIZE, samples.size)
            cols.add(binsFor(samples.copyOfRange(pos, end), sampleRate))
            pos += hop
        }
        return cols.takeLast(maxColumns)
    }
}

private val SPECTROGRAM_BG = Color(0xFF0E2A20)
private val SPECTROGRAM_LOW = Color(0xFF0E5B43)
private val SPECTROGRAM_HIGH = Color(0xFFFFD54F)

/** Scrolling time (left→right) vs frequency (bottom→top) heat strip. Pure drawing, no state. */
@Composable
fun SpectrogramView(columns: List<List<Float>>, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        drawRect(SPECTROGRAM_BG)
        if (columns.isEmpty()) return@Canvas
        val cellW = size.width / columns.size
        val bins = columns.first().size.coerceAtLeast(1)
        val cellH = size.height / bins
        if (cellW <= 0f || cellH <= 0f) return@Canvas
        columns.forEachIndexed { x, col ->
            col.forEachIndexed { y, energy ->
                if (energy <= 0.02f) return@forEachIndexed
                val top = size.height - (y + 1) * cellH
                drawRect(
                    color = lerp(SPECTROGRAM_LOW, SPECTROGRAM_HIGH, energy.coerceIn(0f, 1f)),
                    topLeft = androidx.compose.ui.geometry.Offset(x * cellW, top),
                    size = androidx.compose.ui.geometry.Size(cellW + 0.5f, cellH + 0.5f),
                )
            }
        }
    }
}
