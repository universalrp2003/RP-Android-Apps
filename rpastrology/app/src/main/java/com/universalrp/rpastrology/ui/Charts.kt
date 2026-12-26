package com.universalrp.rpastrology.ui

import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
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

/** Fixed South Indian rasi grid: signs in cell order (row-major, centre empty). */
private val SOUTH_INDIAN_CELLS: List<Int?> = listOf(
    11, 0, 1, 2,
    10, null, null, 3,
    9, null, null, 4,
    8, 7, 6, 5
)

@Composable
fun SouthIndianChart(result: ChartResult, tamil: Boolean, modifier: Modifier = Modifier) {
    val ascSign = com.universalrp.rpastrology.kp.Nakshatra.signIndexOf(result.ascendantSidereal)
    val bySign = result.planets.groupBy { it.signIndex }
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
    val planetFont = if (maxInSign >= 3) 9.sp else 10.sp
    val planetLine = if (maxInSign >= 3) 11.sp else 13.sp

    Column(modifier.fillMaxWidth()) {
        for (row in 0 until 4) {
            Row(Modifier.fillMaxWidth()) {
                for (col in 0 until 4) {
                    val sign = SOUTH_INDIAN_CELLS[row * 4 + col]
                    if (sign == null) {
                        Box(
                            Modifier
                                .weight(1f)
                                .aspectRatio(cellAspect)
                                .border(0.5.dp, lineColor)
                        )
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
                        bySign[sign].orEmpty().forEach { p ->
                            Text(
                                text = "${p.graha.short(tamil)} ${AstroMath.formatShortInSign(p.siderealLon)}" +
                                    if (p.retrograde) " (R)" else "",
                                fontSize = planetFont,
                                lineHeight = planetLine,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * KP bhava wheel: zodiac ring with the 12 Placidus cusps drawn at their
 * true longitudes, planets placed by longitude. The lagna (1st cusp)
 * starts at the left and longitudes/houses increase clockwise, matching
 * the I..XII cusp table below the chart.
 */
@Composable
fun KpBhavaWheel(result: ChartResult, tamil: Boolean, modifier: Modifier = Modifier) {
    val primary = MaterialTheme.colorScheme.primary
    val onSurface = MaterialTheme.colorScheme.onSurface
    val outline = MaterialTheme.colorScheme.outline
    val variant = MaterialTheme.colorScheme.onSurfaceVariant

    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(340.dp)) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val outer = min(size.width, size.height) / 2f - 8f
            val signRing = outer * 0.80f
            val planetRing = outer * 0.56f
            val inner = outer * 0.30f

            // Lagna at the left (9 o'clock); longitudes increase clockwise.
            val ascLon = result.ascendantSidereal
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
                    (onSurface.red * 255).toInt(), (onSurface.green * 255).toInt(), (onSurface.blue * 255).toInt()
                )
                textSize = outer * 0.09f
                textAlign = Paint.Align.CENTER
                isAntiAlias = true
                isFakeBoldText = true
            }
            // Stagger labels radially so close planets (e.g. Sun/Mercury a
            // few degrees apart) stay readable; cusp lines keep the true
            // longitudes, only the text moves.
            val sorted = result.planets.sortedBy { it.siderealLon }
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
                val ringOffset = when (tiers[idx] % 3) { 1 -> outer * 0.11f; 2 -> outer * 0.22f; else -> 0f }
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
