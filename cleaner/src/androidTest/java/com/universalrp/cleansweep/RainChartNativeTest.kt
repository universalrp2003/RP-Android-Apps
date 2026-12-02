package com.universalrp.cleansweep

import android.content.Intent
import android.graphics.Color
import android.os.SystemClock
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.universalrp.cleansweep.data.RainChartPolicy
import com.universalrp.cleansweep.ui.RainForecastChart
import com.universalrp.cleansweep.ui.TomOrrowShortcut
import com.universalrp.cleansweep.work.RainChartImage
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** Synthetic local UI/image only; never contacts a provider or sends a message. */
@RunWith(AndroidJUnit4::class)
class RainChartNativeTest : ExactCandidateNativeTest() {
    @Test fun realChartAndShortcutRenderAndNotificationImageContainsSignal() {
        val i=InstrumentationRegistry.getInstrumentation()
        val now=System.currentTimeMillis()
        val chart=RainChartPolicy.Chart(now,now+120*60_000L,listOf(
            RainChartPolicy.Point(now+20*60_000L,0.0),RainChartPolicy.Point(now+60*60_000L,8.9)))
        val image=RainChartImage.render(chart,"Synthetic Town",now,false)
        assertEquals(900,image.width); assertEquals(450,image.height)
        assertTrue((110..320).any { y ->
            val pixel=image.getPixel(462,y)
            Color.blue(pixel)>150 && Color.red(pixel)<80
        })
        image.recycle()
        val a=i.startActivitySync(Intent(i.targetContext, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as MainActivity
        try {
            i.runOnMainSync { a.setContent { MaterialTheme { Column { RainForecastChart(chart); TomOrrowShortcut() } } } }
            SystemClock.sleep(1000); i.waitForIdleSync()
            fun contains(n: android.view.accessibility.AccessibilityNodeInfo?, text:String):Boolean {
                if(n==null) return false
                if((n.text?.toString()?.contains(text)==true) || (n.contentDescription?.toString()?.contains(text)==true)) return true
                return (0 until n.childCount).any { contains(n.getChild(it),text) }
            }
            val nodes = mutableListOf<String>()
            fun collect(n: android.view.accessibility.AccessibilityNodeInfo?) {
                if (n == null) return
                nodes.add("text=" + n.text + " description=" + n.contentDescription)
                for (j in 0 until n.childCount) collect(n.getChild(j))
            }
            var peak = false; var shortcut = false
            for (attempt in 0 until 30) {
                val root = i.uiAutomation.rootInActiveWindow
                nodes.clear(); collect(root)
                peak = contains(root, "8.9 mm/h")
                shortcut = contains(root, "Tom Orrow")
                if (peak && shortcut) break
                SystemClock.sleep(500)
            }
            assertTrue("Peak is displayed; nodes=" + nodes.joinToString(" | ").take(4000), peak)
            assertTrue("External service shortcut is displayed; nodes=" + nodes.joinToString(" | ").take(4000), shortcut)
        } finally { i.runOnMainSync { a.finish() } }
    }
}
