package com.universalrp.cleansweep.work

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import com.universalrp.cleansweep.data.RainChartPolicy
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Notification chart is generated locally from the same validated samples. */
internal object RainChartImage {
    private fun clock(ms: Long) = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault())
        .format(DateTimeFormatter.ofPattern("h:mm a"))
    fun render(chart: RainChartPolicy.Chart, place: String, checkedAtMs: Long, tamil: Boolean): Bitmap {
        val bitmap=Bitmap.createBitmap(900,450,Bitmap.Config.ARGB_8888)
        val canvas=Canvas(bitmap); canvas.drawColor(Color.rgb(248,250,252))
        val paint=Paint(Paint.ANTI_ALIAS_FLAG).apply { color=Color.rgb(26,36,52); textSize=32f; isFakeBoldText=true }
        val title = place.take(36) + if (tamil) " · மழை முன்னறிவிப்பு" else " · rain forecast"
        canvas.drawText(title, 35f, 43f, paint)
        val peak=chart.points.maxByOrNull { it.rate }!!
        paint.isFakeBoldText=false; paint.textSize=25f
        canvas.drawText((if (tamil) "அதிகபட்ச மாதிரி " else "Peak sample ") + String.format(Locale.US,"%.1f mm/h",peak.rate) + " · " + clock(peak.atMs), 35f, 82f, paint)
        val left=60f; val right=865f; val top=120f; val bottom=320f
        paint.color=Color.LTGRAY; paint.strokeWidth=2f
        canvas.drawLine(left,top,right,top,paint); canvas.drawLine(left,bottom,right,bottom,paint)
        val max=RainChartPolicy.axisMax(chart)
        paint.color=Color.rgb(55,65,81); paint.textSize=19f
        canvas.drawText(String.format(Locale.US,"%.1f",max), 5f, top+7f, paint); canvas.drawText("0", 30f, bottom+5f, paint)
        listOf(RainChartPolicy.LIGHT_MAX, RainChartPolicy.MODERATE_MAX).filter { it < max }.forEach { boundary ->
            val y=bottom-(RainChartPolicy.heightFraction(boundary, max)*(bottom-top)).toFloat()
            paint.color=Color.LTGRAY; canvas.drawLine(left,y,right,y,paint)
        }
        val duration=(chart.endMs-chart.startMs).coerceAtLeast(1L).toDouble()
        paint.color=Color.rgb(25,110,200); paint.strokeWidth=3f
        chart.points.forEach { point ->
            val x=left+(((point.atMs-chart.startMs)/duration).coerceIn(0.0,1.0)*(right-left)).toFloat()
            val y=bottom-(RainChartPolicy.heightFraction(point.rate, max)*(bottom-top)).toFloat()
            if (point.rate>0) canvas.drawLine(x,bottom,x,y,paint) else canvas.drawCircle(x,bottom,3f,paint)
        }
        paint.color=Color.rgb(55,65,81); paint.textSize=23f
        canvas.drawText(clock(chart.startMs),left,350f,paint)
        val end=clock(chart.endMs); canvas.drawText(end,right-paint.measureText(end),350f,paint)
        paint.textSize=21f
        val footer = if (RainChartPolicy.clipped(peak.rate, max)) {
            if (tamil) "பட்டிகள் 10 mm/h வரை · இடைவெளிகள் தெரியாது" else "Bars capped at 10 mm/h · gaps unknown"
        } else if (tamil) "குறைவு <2.5 · நடுத்தரம் <7.5 · அதிகம் ≥7.5 mm/h" else "Light <2.5 · Medium <7.5 · Heavy ≥7.5 mm/h · gaps unknown"
        canvas.drawText(footer, 35f,390f,paint)
        canvas.drawText((if (tamil) "சரிபார்த்தது " else "Checked ") + clock(checkedAtMs) + " · Tomorrow.io",35f,425f,paint)
        return bitmap
    }
}
