package com.universalrp.cleansweep.widget

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import com.universalrp.cleansweep.data.RainChartPolicy
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Small bounded bitmap: individual samples, with a scale and phone-local time axes. */
internal object RainWidgetImage {
    fun time(ms: Long): String = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault())
        .format(DateTimeFormatter.ofPattern("h:mm a"))
    fun datedTime(ms: Long): String = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault())
        .format(DateTimeFormatter.ofPattern("d MMM h:mm a"))
    fun render(chart: RainChartPolicy.Chart, compact: Boolean = false, tamil: Boolean = false): Bitmap {
        val image = Bitmap.createBitmap(600, if (compact) 120 else 180, Bitmap.Config.ARGB_8888)
        val c = Canvas(image); c.drawColor(Color.rgb(15, 23, 42))
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = if (compact) 26f else 21f; color = Color.LTGRAY }
        val left=92f; val right=590f; val top=if (compact) 8f else 12f; val bottom=if (compact) 90f else 142f
        val height = bottom - top
        p.textSize=if (compact) 17f else 19f
        val axis = RainChartPolicy.axisMax(chart)
        fun y(rate: Double) = bottom - (RainChartPolicy.heightFraction(rate, axis) * height).toFloat()
        listOf(Triple(if (tamil) "அதி" else "Heavy", 8.75, 7.5),
            Triple(if (tamil) "நடு" else "Med", 5.0, 2.5),
            Triple(if (tamil) "குறை" else "Light", 1.25, 0.0)).filter { it.third < axis }.forEach { (text, position, boundary) ->
            // The band's mid-line label only exists if that height is inside the scaled axis; drawing
            // "Heavy" above the frame on a 0.5 mm/h zoom would label empty space with a false category.
            if (position <= axis) { p.color=Color.LTGRAY; c.drawText(text, 1f, y(position)+6f,p) }
            p.color=Color.rgb(90,100,115); p.strokeWidth=1f; c.drawLine(left,y(boundary),right,y(boundary),p)
        }
        p.color=Color.LTGRAY; c.drawLine(left,top,right,top,p)
        // The axis top is printed because it is now chosen per window: without it, a zoomed light-rain
        // plot and a shrunken heavy-rain plot would be indistinguishable on a home screen.
        p.textSize=if (compact) 16f else 18f
        c.drawText(RainChartPolicy.axisLabel(axis) + " mm/h", 1f, top + 14f, p)
        p.textSize=if (compact) 17f else 19f
        p.color=Color.rgb(56,189,248); p.strokeWidth=3f
        val duration=(chart.endMs-chart.startMs).coerceAtLeast(1L).toDouble()
        chart.points.forEach { point ->
            val x=left+(((point.atMs-chart.startMs)/duration).coerceIn(0.0,1.0)*(right-left)).toFloat()
            val y=bottom-(RainChartPolicy.heightFraction(point.rate, axis)*(bottom-top)).toFloat()
            if (point.rate > 0) c.drawLine(x,bottom,x,y,p) else c.drawCircle(x,bottom,3f,p)
        }
        p.color=Color.LTGRAY; p.textSize=if (compact) 25f else 20f
        val timeY=if (compact) 117f else 170f
        c.drawText(time(chart.startMs),left,timeY,p)
        val end=time(chart.endMs); c.drawText(end,right-p.measureText(end),timeY,p)
        return image
    }
}
