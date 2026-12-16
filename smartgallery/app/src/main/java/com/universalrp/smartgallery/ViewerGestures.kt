package com.universalrp.smartgallery

import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import android.graphics.Bitmap
import kotlin.math.abs

/** Fit mode pages with one finger. A pinch or a pan never turns the page on release. */
@Composable
fun ViewerBitmap(bitmap: Bitmap, label: String, tag: String, zoom: Float, setZoom: (Float) -> Unit,
                 vertical: Boolean, step: (Int) -> Unit) {
    var pan by remember(bitmap) { mutableStateOf(Offset.Zero) }
    val scale by rememberUpdatedState(zoom)
    val change by rememberUpdatedState(setZoom)
    val navigate by rememberUpdatedState(step)
    fun bound(offset: Offset, z: Float, width: Float, height: Float): Offset {
        val fit = minOf(width / bitmap.width, height / bitmap.height)
        val dx = ((bitmap.width * fit * z - width) / 2f).coerceAtLeast(0f)
        val dy = ((bitmap.height * fit * z - height) / 2f).coerceAtLeast(0f)
        return Offset(offset.x.coerceIn(-dx, dx), offset.y.coerceIn(-dy, dy))
    }
    LaunchedEffect(zoom) { if (zoom == 1f) pan = Offset.Zero }
    Box(Modifier.fillMaxSize().clipToBounds().pointerInput(bitmap) {
        detectTapGestures(onDoubleTap = { pan = Offset.Zero; change(if (scale > 1f) 1f else 2.5f) })
    }.pointerInput(bitmap) {
        val threshold = 48.dp.toPx()
        awaitEachGesture {
            val start = awaitFirstDown(requireUnconsumed = false).position
            var z = scale
            var paging = z == 1f
            do {
                val event = awaitPointerEvent()
                if (event.changes.size > 1) paging = false
                val finger = event.changes.first()
                val distance = finger.position - start
                if (!paging && event.changes.any { it.pressed && it.previousPressed }) {
                    val next = (z * event.calculateZoom()).coerceIn(1f, 8f)
                    val focus = event.calculateCentroid(useCurrent = false) - Offset(size.width / 2f, size.height / 2f)
                    val current = bound(pan, z, size.width.toFloat(), size.height.toFloat())
                    pan = bound(focus + (current - focus) * (next / z) + event.calculatePan(), next,
                        size.width.toFloat(), size.height.toFloat())
                    z = next
                    change(z)
                }
                if (event.changes.size > 1 || distance.getDistance() > viewConfiguration.touchSlop) {
                    event.changes.forEach { it.consume() }
                }
                if (paging && !finger.pressed) {
                    val delta = if (abs(distance.x) > abs(distance.y)) distance.x else if (vertical) distance.y else 0f
                    if (abs(delta) >= threshold) navigate(if (delta < 0f) 1 else -1)
                }
            } while (event.changes.any { it.pressed })
        }
    }) {
        Image(bitmap.asImageBitmap(), label, contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize().graphicsLayer {
                val offset = bound(pan, zoom, size.width, size.height)
                scaleX = zoom
                scaleY = zoom
                translationX = offset.x
                translationY = offset.y
            }.testTag(tag))
    }
}
