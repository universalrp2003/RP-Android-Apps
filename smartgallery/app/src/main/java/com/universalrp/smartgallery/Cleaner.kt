package com.universalrp.smartgallery

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.security.MessageDigest

private fun ContentResolver.hash(shot: Shot): List<Byte> {
    val digest = MessageDigest.getInstance("SHA-256")
    checkNotNull(openInputStream(shot.uri)).use { input ->
        val buffer = ByteArray(65536)
        while (true) {
            val n = input.read(buffer)
            if (n < 0) break
            digest.update(buffer, 0, n)
        }
    }
    return digest.digest().toList()
}

internal fun fingerprint(image: Bitmap): Pair<Long, Double> {
    fun gray(x: Int, y: Int): Int {
        val rgb = image.getPixel(x * image.width / 64, y * image.height / 64)
        return ((rgb shr 16 and 255) * 3 + (rgb shr 8 and 255) * 6 + (rgb and 255)) / 10
    }
    var edges = 0L
    for (y in 0..7) for (x in 0..7) {
        edges = edges shl 1
        if (gray(x * 7, y * 8) > gray(x * 7 + 7, y * 8)) edges++
    }
    var detail = 0.0
    for (y in 1..62) for (x in 1..62) {
        val v = 4 * gray(x,y) - gray(x-1,y) - gray(x+1,y) - gray(x,y-1) - gray(x,y+1)
        detail += v * v
    }
    return edges to detail / (62 * 62)
}

private fun ContentResolver.sample(s: Shot): Pair<Long, Double> {
    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true; inSampleSize = 1 }
    openInputStream(s.uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
    opts.inJustDecodeBounds = false
    while (maxOf(opts.outWidth, opts.outHeight) / opts.inSampleSize.coerceAtLeast(1) > 256) {
        opts.inSampleSize = opts.inSampleSize.coerceAtLeast(1) * 2
    }
    val bitmap = checkNotNull(openInputStream(s.uri)?.use { BitmapFactory.decodeStream(it, null, opts) })
    return try { fingerprint(bitmap) } finally { bitmap.recycle() }
}

internal suspend fun ContentResolver.scan(shots: List<Shot>, category: Int): List<Shot> {
    val result = mutableListOf<Shot>()
    if (category == 6) {
        for (batch in shots.groupBy { it.bytes }.values.filter { it.size > 1 }) {
            val sets = mutableMapOf<List<Byte>, MutableList<Shot>>()
            for (s in batch) {
                currentCoroutineContext().ensureActive()
                val key = runCatching { hash(s) }.getOrNull() ?: continue
                sets.getOrPut(key) { mutableListOf() }.add(s)
            }
            sets.values.filter { it.size > 1 }.forEach { result.addAll(recommend(it)) }
        }
    } else {
        val clusters = mutableMapOf<Long, MutableList<Shot>>()
        for (s in shots) {
            currentCoroutineContext().ensureActive()
            if (s.video) continue
            val (bits, detail) = runCatching { sample(s) }.getOrNull() ?: continue
            if (category == 8) {
                if (detail < 90) result.add(s)
            } else {
                val key = clusters.keys.firstOrNull { java.lang.Long.bitCount(it xor bits) <= 4 } ?: bits
                clusters.getOrPut(key) { mutableListOf() }.add(s)
            }
        }
        clusters.values.filter { it.size > 1 }.forEach { result.addAll(recommend(it)) }
    }
    return result
}

private fun ContentResolver.recommend(group: List<Shot>): List<Shot> {
    val ordered = group.sortedWith(compareByDescending<Shot> { it.pixels }.thenByDescending { it.bytes }.thenByDescending { it.modified })
    val best = ordered.takeWhile { it.pixels == ordered.first().pixels }.maxBy { shot ->
        if (shot.video) 0.0 else runCatching { sample(shot).second }.getOrDefault(0.0)
    }
    return listOf(best.copy(keep=true)) + ordered.filterNot { it == best }
}
