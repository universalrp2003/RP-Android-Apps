package com.universalrp.cleansweep.widget

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import com.universalrp.cleansweep.data.RainChartPolicy
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Small bounded bitmap: individual samples, with a scale and phone-local time axes. */
internal object RainWidgetImage {
    fun time(ms: Long): String = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault())
        .format(DateTimeFormatter.ofPattern("h:mm a"))
    fun datedTime(ms: Long): String = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault())
        .format(DateTimeFormatter.ofPattern("d MMM h:mm a"))
    fun render(chart: RainChartPolicy.Chart, compact: Boolean = false): Bitmap {
        val image = Bitmap.createBitmap(600, if (compact) 120 else 180, Bitmap.Config.ARGB_8888)
        val c = Canvas(image); c.drawColor(Color.rgb(15, 23, 42))
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = if (compact) 26f else 21f; color = Color.LTGRAY }
        val left=62f; val right=590f; val top=if (compact) 8f else 12f; val bottom=if (compact) 90f else 142f
        val scale=maxOf(1.0, chart.points.maxOf { it.rate })
        c.drawText(String.format(Locale.US,"%.1f",scale), 0f, top+15f,p)
        c.drawText("0",35f,bottom,p)
        p.strokeWidth=1f; c.drawLine(left,top,right,top,p); c.drawLine(left,bottom,right,bottom,p)
        p.color=Color.rgb(56,189,248); p.strokeWidth=3f
        val duration=(chart.endMs-chart.startMs).coerceAtLeast(1L).toDouble()
        chart.points.forEach { point ->
            val x=left+(((point.atMs-chart.startMs)/duration).coerceIn(0.0,1.0)*(right-left)).toFloat()
            val y=bottom-((point.rate/scale).coerceIn(0.0,1.0)*(bottom-top)).toFloat()
            if (point.rate > 0) c.drawLine(x,bottom,x,y,p) else c.drawCircle(x,bottom,3f,p)
        }
        p.color=Color.LTGRAY; p.textSize=if (compact) 25f else 20f
        val timeY=if (compact) 117f else 170f
        c.drawText(time(chart.startMs),left,timeY,p)
        val end=time(chart.endMs); c.drawText(end,right-p.measureText(end),timeY,p)
        return image
    }
}
