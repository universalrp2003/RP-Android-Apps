package com.universalrp.smartgallery

import android.graphics.*
import android.graphics.drawable.BitmapDrawable
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.size.Size
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import kotlin.math.sqrt

// Check the source dimensions before allocating full-size decode, transform and crop buffers.
internal suspend fun MainActivity.original(shot: Shot, fallback: Bitmap): Bitmap {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    contentResolver.openInputStream(shot.uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    val pixels = bounds.outWidth.toLong() * bounds.outHeight
    check(bounds.outWidth > 0 && bounds.outHeight > 0)
    if (pixels <= fallback.width.toLong() * fallback.height) return fallback
    val vm = Runtime.getRuntime()
    check(pixels <= (vm.maxMemory() - vm.totalMemory() + vm.freeMemory()) / 15)
    val request = ImageRequest.Builder(this).data(shot.uri).allowHardware(false).size(Size.ORIGINAL)
        .memoryCachePolicy(CachePolicy.DISABLED).build()
    val decoded = (loader.execute(request).drawable as BitmapDrawable).bitmap
    check(decoded.width.toLong() * decoded.height >= pixels)
    return decoded
}

internal fun Bitmap.jpeg(out: OutputStream, quality: Int, targetKB: Int) {
    if (targetKB == 0) {
        check(compress(Bitmap.CompressFormat.JPEG, quality, out))
        return
    }
    val limit = targetKB * 1024
    var current = this
    try {
        // Prefer dimensions over quality until the low-quality threshold, then scale down.
        repeat(8) {
            var length = 0
            for (q in (quality downTo 30 step 10)) {
                val buffer = ByteArrayOutputStream()
                check(current.compress(Bitmap.CompressFormat.JPEG, q, buffer))
                length = buffer.size()
                if (length <= limit) { buffer.writeTo(out); return }
            }
            val factor = .9 * sqrt(limit.toDouble() / length)
            val prev = current
            current = Bitmap.createScaledBitmap(current, (current.width * factor).toInt().coerceAtLeast(1),
                (current.height * factor).toInt().coerceAtLeast(1), true)
            if (prev !== current && prev !== this) prev.recycle()
        }
        error("Unable to meet JPEG budget")
    } finally {
        if (current !== this) current.recycle()
    }
}

internal fun Canvas.privacy(bitmap: Bitmap, stroke: Stroke, pen: Paint) {
    val block = (minOf(width, height) * stroke.strength).coerceAtLeast(2f)
    val sample = Bitmap.createScaledBitmap(bitmap, (width / block).toInt().coerceAtLeast(1),
        (height / block).toInt().coerceAtLeast(1), true)
    val shader = BitmapShader(sample, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
    shader.setLocalMatrix(Matrix().apply { setScale(width.toFloat()/sample.width, height.toFloat()/sample.height) })
    val paint = Paint(pen).apply { this.shader = shader; isFilterBitmap = stroke.tool == 7 }
    val path = Path()
    val first = stroke.points.first()
    path.moveTo(first.x * width, first.y * height)
    stroke.points.forEach { path.lineTo(it.x * width, it.y * height) }
    drawPath(path, paint)
}
