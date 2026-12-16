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


/** Fit mode pages with one finger. A pinch or a pan never turns the page on release. */
@Composable
fun ViewerBitmap(bitmap: Bitmap, label: String, tag: String, zoom: Float, setZoom: (Float) -> Unit, doubleZoom: Float, dismiss: () -> Unit, toggle: () -> Unit) {
    var pan by remember(label) { mutableStateOf(Offset.Zero) }
    val close by rememberUpdatedState(dismiss)
    val tap by rememberUpdatedState(toggle)
    val scale by rememberUpdatedState(zoom)
    val change by rememberUpdatedState(setZoom)
    fun bound(offset: Offset, z: Float, width: Float, height: Float): Offset {
        val fit = minOf(width / bitmap.width, height / bitmap.height)
        val dx = ((bitmap.width * fit * z - width) / 2f).coerceAtLeast(0f)
        val dy = ((bitmap.height * fit * z - height) / 2f).coerceAtLeast(0f)
        return Offset(offset.x.coerceIn(-dx, dx), offset.y.coerceIn(-dy, dy))
    }
    LaunchedEffect(zoom) { if (zoom == 1f) pan = Offset.Zero }
    Box(Modifier.fillMaxSize().clipToBounds().pointerInput(label) {
        detectTapGestures(onTap = { tap() }, onDoubleTap = { pan = Offset.Zero; change(if (scale > 1f) 1f else doubleZoom) })
    }.pointerInput(label) {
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
                if (paging && !finger.pressed && distance.y > 90.dp.toPx() && distance.y > kotlin.math.abs(distance.x)*1.6f && !finger.isConsumed) close()
                if (!paging && (event.changes.size > 1 || distance.getDistance() > viewConfiguration.touchSlop)) {
                    event.changes.forEach { it.consume() }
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
