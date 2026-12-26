package com.universalrp.rpastrology.ui

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.universalrp.rpastrology.engine.AstroMath
import com.universalrp.rpastrology.engine.ChartResult
import com.universalrp.rpastrology.kp.Names
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

private val ROMAN = listOf("I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X", "XI", "XII")

private val SIGN_SHORT_EN = listOf(
    "Ari", "Tau", "Gem", "Can", "Leo", "Vir", "Lib", "Sco", "Sag", "Cap", "Aqu", "Pis"
)
private val SIGN_SHORT_TA = listOf(
    "மேஷ", "ரிஷ", "மிது", "கடக", "சிம்", "கன்", "துலா", "விரு", "தனு", "மக", "கும்", "மீன"
)

/** Pinch-zoom / pan state for a chart (two fingers; double-tap resets). */
private class ZoomPanState {
    var scale by mutableFloatStateOf(1f)
    var tx by mutableFloatStateOf(0f)
    var ty by mutableFloatStateOf(0f)
    fun reset() { scale = 1f; tx = 0f; ty = 0f }
}

/**
 * Two-finger pinch zoom + pan. One-finger drags are NOT consumed, so the
 * page still scrolls normally when the gesture starts on a chart.
 * Double-tap resets to 100%.
 */
private fun Modifier.pinchZoomPan(state: ZoomPanState): Modifier =
    this
        .pointerInput(state) {
            awaitPointerEventScope {
                val pointers = mutableMapOf<Long, Offset>()
                var active = false
                var initCentroid = Offset.Zero
                var initDist = 1f
                var initScale = 1f
                var initTx = 0f
                var initTy = 0f
                while (true) {
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val event = awaitPointerEvent()
                    event.changes.forEach { ch ->
                        if (ch.pressed) pointers[ch.id.value] = ch.position else pointers.remove(ch.id.value)
                    }
                    if (pointers.size >= 2) {
                        val pts = pointers.values.toList()
                        val centroid = Offset((pts[0].x + pts[1].x) / 2f, (pts[0].y + pts[1].y) / 2f)
                        val dist = (pts[0] - pts[1]).getDistance()
                        if (!active) {
                            active = true
                            initCentroid = centroid
                            initDist = dist.coerceAtLeast(1f)
                            initScale = state.scale
                            initTx = state.tx
                            initTy = state.ty
                        }
                        val newScale = (initScale * dist / initDist).coerceIn(1f, 5f)
                        if (newScale <= 1.001f) {
                            state.scale = 1f; state.tx = 0f; state.ty = 0f
                        } else {
                            val mappedOldX = center.x + (initCentroid.x - center.x) * initScale + initTx
                            val mappedOldY = center.y + (initCentroid.y - center.y) * initScale + initTy
                            val maxShiftX = (newScale - 1f) * size.width / 2f + 24f
                            val maxShiftY = (newScale - 1f) * size.height / 2f + 24f
                            state.scale = newScale
                            state.tx = (centroid.x + (mappedOldX - initCentroid.x) - center.x -
                                (initCentroid.x - center.x) * newScale).coerceIn(-maxShiftX, maxShiftX)
                            state.ty = (centroid.y + (mappedOldY - initCentroid.y) - center.y -
                                (initCentroid.y - center.y) * newScale).coerceIn(-maxShiftY, maxShiftY)
                        }
                        event.changes.forEach { it.consume() }
                    } else {
                        active = false
                    }
                }
            }
        }
        .pointerInput(state) {
            detectTapGestures(onDoubleTap = { state.reset() })
        }

/** Fixed South Indian rasi grid: signs in cell order (row-major, centre empty). */
private val SOUTH_INDIAN_CELLS: List<Int?> = listOf(
    11, 0, 1, 2,
    10, null, null, 3,
    9, null, null, 4,
    8, 7, 6, 5
)

@Composable
fun SouthIndianChart(
    result: ChartResult,
    tamil: Boolean,
    centerTitle: String = "",
    modifier: Modifier = Modifier
) {
    val ascSign = com.universalrp.rpastrology.kp.Nakshatra.signIndexOf(result.ascendantSidereal)
    // Degrees travelled within the sign (owner request): planets inside a
    // cell are listed in ascending degree order, and a visible gap marks
    // a larger degree distance between neighbours.
    fun degInSign(lon: Double): Double = ((lon % 30.0) + 30.0) % 30.0
    val bySign = result.planets.filter { it.graha in Names.GRAHAS_9 }
        .groupBy { it.signIndex }
        .mapValues { (_, ps) -> ps.sortedBy { degInSign(it.siderealLon) } }
    val lineColor = MaterialTheme.colorScheme.outline
    // Taller cells when a sign holds many planets, so the last planet
    // line is never clipped by the cell border (owner screenshot 2026-12-26).
    val maxInSign = bySign.values.maxOfOrNull { it.size } ?: 0
    val cellAspect = when {
        maxInSign >= 5 -> 0.60f
        maxInSign == 4 -> 0.70f
        maxInSign == 3 -> 0.80f
        else -> 1f
    }
    val planetFont = if (maxInSign >= 3) 11.sp else 12.sp
    val planetLine = if (maxInSign >= 3) 14.sp else 16.sp
    val planetColor = MaterialTheme.colorScheme.tertiary
    val centreColor = MaterialTheme.colorScheme.primary
    val centrePaint = remember(centerTitle, centreColor) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
            color = centreColor.toArgb()
        }
    }
    val zoom = remember(result) { ZoomPanState() }

    // Fixed-size CLIPPED viewport: pinch zoom/pan happens inside this
    // box, so the zoomed chart never paints over neighbouring text
    // (owner screenshot 2026-12-26). Height = width / cellAspect is the
    // natural height of the 4-row grid at full width.
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val chartWidth = maxWidth
        val chartHeight = chartWidth / cellAspect
        Box(
            Modifier
                .size(chartWidth, chartHeight)
                .clipToBounds()
                .pinchZoomPan(zoom)
        ) {
            Column(
                Modifier
                    .width(chartWidth)
                    .graphicsLayer {
                        scaleX = zoom.scale; scaleY = zoom.scale
                        translationX = zoom.tx; translationY = zoom.ty
                    }
            ) {
        for (row in 0 until 4) {
            Row(Modifier.fillMaxWidth()) {
                for (col in 0 until 4) {
                    val sign = SOUTH_INDIAN_CELLS[row * 4 + col]
                    if (sign == null) {
                        // Centre 2x2 is ONE blank area: stroke only its outer
                        // edges, never the internal cross (owner markup).
                        val strokeW = 1.5f
                        Box(
                            Modifier
                                .weight(1f)
                                .aspectRatio(cellAspect)
                                .drawBehind {
                                    if (row == 1) drawLine(lineColor, Offset(0f, 0f), Offset(size.width, 0f), strokeW)
                                    if (row == 2) drawLine(lineColor, Offset(0f, size.height), Offset(size.width, size.height), strokeW)
                                    if (col == 1) drawLine(lineColor, Offset(0f, 0f), Offset(0f, size.height), strokeW)
                                    if (col == 2) drawLine(lineColor, Offset(size.width, 0f), Offset(size.width, size.height), strokeW)
                                    if (row == 1 && col == 1 && centerTitle.isNotBlank()) {
                                        centrePaint.textSize = 15.sp.toPx()
                                        val lineH = 19.sp.toPx()
                                        val lines = centerTitle.split("\n")
                                        var ty = size.height -
                                            (lines.size - 1) * lineH / 2f + lineH * 0.35f
                                        lines.forEach { line ->
                                            drawContext.canvas.nativeCanvas.drawText(
                                                line, size.width, ty, centrePaint
                                            )
                                            ty += lineH
                                        }
                                    }
                                }
                        ) {
                        }
                        continue
                    }
                    val isAsc = sign == ascSign
                    Column(
                        Modifier
                            .weight(1f)
                            .aspectRatio(cellAspect)
                            .border(if (isAsc) 1.5.dp else 0.5.dp, if (isAsc) MaterialTheme.colorScheme.primary else lineColor)
                            .padding(2.dp)
                    ) {
                        Text(
                            text = Names.sign(sign, tamil) + if (isAsc) " ★" else "",
                            fontSize = 9.sp,
                            lineHeight = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                        val occupants = bySign[sign].orEmpty()
                        occupants.forEachIndexed { idx, p ->
                            if (idx > 0) {
                                val gapDeg = degInSign(p.siderealLon) -
                                    degInSign(occupants[idx - 1].siderealLon)
                                val gapDp = when {
                                    gapDeg > 8.0 -> 6.dp
                                    gapDeg > 4.0 -> 4.dp
                                    gapDeg > 2.0 -> 2.dp
                                    else -> 0.dp
                                }
                                if (gapDp > 0.dp) Spacer(Modifier.height(gapDp))
                            }
                            Text(
                                text = "${p.graha.short(tamil)} ${AstroMath.formatShortInSign(p.siderealLon)}" +
                                    if (p.retrograde) " (R)" else "",
                                fontSize = planetFont,
                                lineHeight = planetLine,
                                fontWeight = FontWeight.Bold,
                                color = planetColor,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
            }
        }
    }
}

/**
 * KP bhava wheel: zodiac ring with the 12 Placidus cusps drawn at their
 * true longitudes, planets placed by longitude. The zodiac keeps the
 * FIXED orientation of the South Indian rasi chart (Pisces top-left,
 * Libra bottom-right-of-centre, longitudes increase clockwise); the
 * ascendant is marked with the tick dot instead of rotating the wheel,
 * so every sign sits at the same compass point as in the rasi grid.
 * Two-finger pinch zooms/pans; double-tap resets.
 */
@Composable
fun KpBhavaWheel(result: ChartResult, tamil: Boolean, modifier: Modifier = Modifier) {
    val primary = MaterialTheme.colorScheme.primary
    val onSurface = MaterialTheme.colorScheme.onSurface
    val outline = MaterialTheme.colorScheme.outline
    val variant = MaterialTheme.colorScheme.onSurfaceVariant
    val tertiary = MaterialTheme.colorScheme.tertiary

    val zoom = remember(result) { ZoomPanState() }
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Canvas(
            Modifier
                .size(340.dp)
                .clipToBounds()
                .graphicsLayer {
                    scaleX = zoom.scale; scaleY = zoom.scale
                    translationX = zoom.tx; translationY = zoom.ty
                }
                .pinchZoomPan(zoom)
        ) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val outer = min(size.width, size.height) / 2f - 14f
            val signRing = outer * 0.80f
            val planetRing = outer * 0.54f
            val inner = outer * 0.30f

            // Fixed orientation (owner request): a = 120 - lon, so Aries
            // mid sits top-second, Pisces top-left, Libra bottom-right.
            val ascLon = 300.0
            fun pt(lon: Double, r: Float): Offset {
                val a = Math.toRadians(180.0 - (lon - ascLon))
                return Offset((cx + r * cos(a)).toFloat(), (cy - r * sin(a)).toFloat())
            }

            // Rings
            drawCircle(outline, outer, center = Offset(cx, cy), style = androidx.compose.ui.graphics.drawscope.Stroke(1.5f))
            drawCircle(outline, signRing, center = Offset(cx, cy), style = androidx.compose.ui.graphics.drawscope.Stroke(1f))
            drawCircle(outline, inner, center = Offset(cx, cy), style = androidx.compose.ui.graphics.drawscope.Stroke(1f))

            // Sign boundaries + labels
            val signPaint = Paint().apply {
                color = android.graphics.Color.rgb(
                    (variant.red * 255).toInt(), (variant.green * 255).toInt(), (variant.blue * 255).toInt()
                )
                textSize = outer * 0.085f
                textAlign = Paint.Align.CENTER
                isAntiAlias = true
            }
            for (s in 0 until 12) {
                val lon = s * 30.0
                drawLine(
                    outline,
                    pt(lon, signRing),
                    pt(lon, outer),
                    strokeWidth = 1f
                )
                val mid = pt(lon + 15.0, (signRing + outer) / 2f)
                drawContext.canvas.nativeCanvas.drawText(
                    if (tamil) SIGN_SHORT_TA[s] else SIGN_SHORT_EN[s],
                    mid.x, mid.y + signPaint.textSize / 3f, signPaint
                )
            }

            // Cusp lines + roman numerals
            val cuspPaint = Paint().apply {
                color = android.graphics.Color.rgb(
                    (primary.red * 255).toInt(), (primary.green * 255).toInt(), (primary.blue * 255).toInt()
                )
                textSize = outer * 0.095f
                textAlign = Paint.Align.CENTER
                isAntiAlias = true
                isFakeBoldText = true
            }
            result.cuspsSidereal.forEachIndexed { i, cuspLon ->
                drawLine(primary, pt(cuspLon, inner), pt(cuspLon, signRing), strokeWidth = 3f)
                val p = pt(cuspLon, planetRing - outer * 0.13f)
                drawContext.canvas.nativeCanvas.drawText(ROMAN[i], p.x, p.y + cuspPaint.textSize / 3f, cuspPaint)
            }

            // Planets at their longitudes
            val planetPaint = Paint().apply {
                color = android.graphics.Color.rgb(
                    (tertiary.red * 255).toInt(), (tertiary.green * 255).toInt(), (tertiary.blue * 255).toInt()
                )
                textSize = outer * 0.10f
                textAlign = Paint.Align.CENTER
                isAntiAlias = true
                isFakeBoldText = true
            }
            // Stagger labels radially so close planets (e.g. Sun/Mercury a
            // few degrees apart) stay readable; cusp lines keep the true
            // longitudes, only the text moves.
            val sorted = result.planets.filter { it.graha in Names.GRAHAS_9 }.sortedBy { it.siderealLon }
            val tierLon = HashMap<Int, Double>()
            val tiers = IntArray(sorted.size)
            sorted.forEachIndexed { idx, p ->
                var tier = 0
                while (tierLon[tier]?.let { last ->
                    val gap = if (p.siderealLon >= last) p.siderealLon - last else p.siderealLon + 360.0 - last
                    gap < 15.0
                } == true) tier++
                tiers[idx] = tier
                tierLon[tier] = p.siderealLon
            }
            sorted.forEachIndexed { idx, p ->
                val ringOffset = when (tiers[idx] % 3) { 1 -> outer * 0.12f; 2 -> outer * 0.24f; else -> 0f }
                val ptc = pt(p.siderealLon, planetRing + ringOffset)
                val label = p.graha.short(tamil) + if (p.retrograde) "®" else ""
                drawContext.canvas.nativeCanvas.drawText(label, ptc.x, ptc.y + planetPaint.textSize / 3f, planetPaint)
            }

            // Ascendant tick
            val ascPt = pt(result.ascendantSidereal, outer + 2f)
            drawCircle(primary, outer * 0.035f, center = ascPt)
        }
    }
}

@Composable
fun CuspGrid(result: ChartResult, tamil: Boolean, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth()) {
        for (row in 0 until 3) {
            Row(Modifier.fillMaxWidth()) {
                for (col in 0 until 4) {
                    val i = row * 4 + col
                    val cusp = result.cuspsSidereal[i]
                    val signIdx = (cusp / 30.0).toInt().coerceIn(0, 11)
                    Column(
                        Modifier
                            .weight(1f)
                            .padding(4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            ROMAN[i],
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            AstroMath.formatInSign(cusp),
                            fontSize = 11.sp,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            Names.sign(signIdx, tamil),
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
