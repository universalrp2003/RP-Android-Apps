package com.universalrp.smartgallery

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke as Border
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import kotlin.math.abs

@Composable internal fun CropFrame(modifier: Modifier, spec: Adjust, update: (Adjust) -> Unit) {
    val current by rememberUpdatedState(spec)
    Canvas(modifier.testTag("cropFrame").pointerInput(Unit) {
        var frame = current
        var horizontal = 0
        var vertical = 0
        fun edge(p: Float, range: ClosedFloatingPointRange<Float>, extent: Int): Int {
            val low = abs(p - range.start * extent)
            val high = abs(p - range.endInclusive * extent)
            return if (minOf(low, high) > 23.dp.toPx()) 0 else if (low < high) -1 else 1
        }
        fun adjust(range: ClosedFloatingPointRange<Float>, delta: Float, handle: Int): ClosedFloatingPointRange<Float> {
            val a = range.start; val b = range.endInclusive
            return when (handle) {
                -1 -> a.plus(delta).coerceIn(0f, (b - .05f).coerceAtLeast(0f))..b
                1 -> a..b.plus(delta).coerceIn((a + .05f).coerceAtMost(1f), 1f)
                else -> if (horizontal != 0 || vertical != 0) range else {
                    val d = delta.coerceIn(-a, 1f - b)
                    (a + d)..(b + d)
                }
            }
        }
        detectDragGestures(onDragStart = { p ->
            frame = current
            horizontal = edge(p.x, current.cropX, size.width)
            vertical = edge(p.y, current.cropY, size.height)
        }) { change, drag ->
            change.consume()
            frame = frame.copy(cropX = adjust(frame.cropX, drag.x / size.width, horizontal),
                cropY = adjust(frame.cropY, drag.y / size.height, vertical))
            update(frame)
        }
    }) {
        val x = spec.cropX; val y = spec.cropY
        val l = x.start * size.width; val r = x.endInclusive * size.width
        val t = y.start * size.height; val b = y.endInclusive * size.height
        val shade = Color.Black.copy(.6f)
        drawRect(shade, Offset.Zero, Size(size.width, t))
        drawRect(shade, Offset(0f,b), Size(size.width,size.height-b))
        drawRect(shade, Offset(0f,t), Size(l,b-t))
        drawRect(shade, Offset(r,t), Size(size.width-r,b-t))
        drawRect(Color.White, Offset(l,t), Size(r-l,b-t), style = Border(1.dp.toPx()))
        for (i in 1..2) {
            val dx = l + (r-l)*i/3; val dy = t + (b-t)*i/3
            drawLine(Color.White.copy(.5f),Offset(dx,t),Offset(dx,b))
            drawLine(Color.White.copy(.5f),Offset(l,dy),Offset(r,dy))
        }
        for (cx in listOf(l,r)) for (cy in listOf(t,b)) drawCircle(Color.White,5.dp.toPx(),Offset(cx,cy))
    }
}
