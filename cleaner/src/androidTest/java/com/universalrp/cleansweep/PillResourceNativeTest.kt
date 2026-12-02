package com.universalrp.cleansweep

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.universalrp.cleansweep.data.LiveNetworkQuality
import com.universalrp.cleansweep.notify.NetworkLedMeterView
import com.universalrp.cleansweep.notify.PillResourceReader
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PillResourceNativeTest : ExactCandidateNativeTest() {
    @Test fun resourcesAndNetworkRenderInCompactView() {
        val i = InstrumentationRegistry.getInstrumentation(); val c = i.targetContext
        val actual = PillResourceReader.read(c)
        assertTrue(actual.ram == null || actual.ram in 0..100)
        assertTrue(actual.cpu == null || actual.cpu in 0..100)
        i.runOnMainSync {
            val d = c.resources.displayMetrics.density
            val w = (34*d).toInt(); val h = (14*d).toInt()
            val view = NetworkLedMeterView(c).apply {
                cpuPercent=50; ramPercent=75; networkAvailable=true
                qualityGrade=LiveNetworkQuality.QualityGrade.TOP_QUALITY
                layout(0,0,w,h)
            }
            val bitmap=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888)
            fun draw() { bitmap.eraseColor(Color.BLACK); view.draw(Canvas(bitmap)) }
            fun checkRow(row: Int, expected: Int) {
                val start=10.2f*d; val gap=1.2f*d; val segment=(w-start-3*gap)/4
                for (n in 0..3) {
                    val color=bitmap.getPixel((start+n*(segment+gap)+segment/2).toInt(),(h*(row+.5f)/2).toInt())
                    if (n < expected) when (n) {
                        0 -> assertTrue("first LED dark green",Color.green(color) in 100..180 && Color.red(color)<60)
                        1 -> assertTrue("second LED green",Color.green(color)>200 && Color.red(color)<60)
                        2 -> assertTrue("third LED amber",Color.red(color)>200 && Color.green(color)>100 && Color.blue(color)<80)
                        3 -> assertTrue("fourth LED red",Color.red(color)>200 && Color.green(color)<100)
                    } else assertTrue("unlit row $row segment $n",Color.red(color)<100 && Color.green(color)<100 && Color.blue(color)<100)
                }
            }
            fun findColor(color: Int): Boolean {
                for (y in 0 until h) for (x in 0 until (9*d).toInt()) {
                    if (bitmap.getPixel(x,y) == color) return true
                }
                return false
            }
            draw();checkRow(0,2);checkRow(1,3);assertTrue(findColor(Color.parseColor("#00E676")))
            view.cpuPercent=100;view.ramPercent=100;draw();checkRow(0,4);checkRow(1,4)
            // At higher rendering scale the third band is partially filled, not a fake whole LED.
            val wide = NetworkLedMeterView(c).apply {
                scaleFactor=2f;cpuPercent=62;ramPercent=62;networkAvailable=true
                layout(0,0,w*2,h*2)
            }
            val large=Bitmap.createBitmap(w*2,h*2,Bitmap.Config.ARGB_8888)
            large.eraseColor(Color.BLACK);wide.draw(Canvas(large))
            val start=10.2f*d*2; val gap=1.2f*d*2; val segment=(w*2-start-3*gap)/4
            val y=(h*2*.25f).toInt()
            val left=large.getPixel((start+2*(segment+gap)+segment*.25f).toInt(),y)
            val right=large.getPixel((start+2*(segment+gap)+segment*.8f).toInt(),y)
            assertTrue("62% partly fills amber",Color.red(left)>200 && Color.green(left)>100)
            assertTrue("rest of 3rd LED is unlit",Color.red(right)<100 && Color.green(right)<100)
            large.recycle()
            view.qualityGrade=LiveNetworkQuality.QualityGrade.MEDIUM_QUALITY;draw();assertTrue(findColor(Color.parseColor("#FFD600")))
            view.qualityGrade=LiveNetworkQuality.QualityGrade.BAD_QUALITY;draw();assertTrue(findColor(Color.parseColor("#FF3B30")))
            view.networkAvailable=false
            listOf("#00E676", "#FFD600", "#FF3B30").forEachIndexed { step, color ->
                view.animStep=step;draw();assertTrue("N cycles $color",findColor(Color.parseColor(color)))
            }
            view.networkAvailable=true;view.qualityGrade=LiveNetworkQuality.QualityGrade.UNKNOWN
            view.cpuPercent=null;view.ramPercent=0;draw();checkRow(1,0)
            val topY=(h*0.25f).toInt()
            for (x in (11*d).toInt() until w) assertEquals("Missing CPU row is hidden", Color.BLACK, bitmap.getPixel(x,topY))
            assertTrue("Unknown internet is neutral",findColor(Color.LTGRAY))
            bitmap.recycle()
        }
    }
}
