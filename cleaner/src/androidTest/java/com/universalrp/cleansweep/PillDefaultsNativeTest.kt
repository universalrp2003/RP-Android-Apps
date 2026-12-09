package com.universalrp.cleansweep

import android.content.Context
import android.graphics.Color
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.widget.LinearLayout
import android.widget.TextView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.universalrp.cleansweep.data.NewsPreferences
import com.universalrp.cleansweep.data.WifiLink
import com.universalrp.cleansweep.notify.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** Disposable emulator synthetic values only; no real dual-SIM/OEM reception claim. */
@RunWith(AndroidJUnit4::class)
class PillDefaultsNativeTest : ExactCandidateNativeTest() {
    private val i get() = InstrumentationRegistry.getInstrumentation()
    private val c: Context get() = i.targetContext
    @Test fun missingNewsChoiceDefaultsToTranslationWithoutResettingExplicitChoices() {
        val prefs=c.getSharedPreferences("news_topics_283",0)
        val saved=prefs.getString("language",null)
        try {
            prefs.edit().remove("language").commit()
            assertEquals(NewsPreferences.Language.TAMIL_TRANSLATED,NewsPreferences.language(c))
            assertTrue(NewsPreferences.tamil(c));assertTrue(NewsPreferences.translate(c))
            NewsPreferences.Language.values().forEach {
                prefs.edit().putString("language",it.name).commit()
                assertEquals(it,NewsPreferences.language(c))
            }
        } finally { prefs.edit().putString("language",saved).commit() }
    }
    @Test fun firstSimIsDefaultAndSavedBothOrOffRemainSelected() {
        val prefs=c.getSharedPreferences(StatusPill.PREFS,0)
        val saved=prefs.getString(StatusPill.KEY_SIGNAL_MODE,null)
        try {
            prefs.edit().remove(StatusPill.KEY_SIGNAL_MODE).commit()
            assertEquals(PillSignalPolicy.Mode.FIRST,StatusPill.signalMode(c))
            listOf(PillSignalPolicy.Mode.BOTH,PillSignalPolicy.Mode.OFF).forEach {
                StatusPill.setSignalMode(c,it);assertEquals(it,StatusPill.signalMode(c))
            }
        } finally { prefs.edit().putString(StatusPill.KEY_SIGNAL_MODE,saved).commit() }
    }
    @Test fun actualOverlayRendersIndependentColouredSimValuesAndRetainsDataAndMeter() {
        assertTrue("CI must grant existing overlay permission",StatusPill.canDraw(c))
        val prefs=c.getSharedPreferences(StatusPill.PREFS,0)
        val saved=prefs.getString(StatusPill.KEY_SIGNAL_MODE,null)
        try {
            StatusPill.setSignalMode(c,PillSignalPolicy.Mode.BOTH)
            StatusPill.update(c,"12 MB",simSignals=listOf(
                PillSignalPolicy.Sample(1,-95,"LTE_RSRP"),PillSignalPolicy.Sample(2,-70,"LTE_RSRP")))
            i.waitForIdleSync()
            i.runOnMainSync {
                val field=StatusPill::class.java.getDeclaredField("rootContainer").apply { isAccessible=true }
                val root=field.get(StatusPill) as LinearLayout
                val text=(root.getChildAt(0) as TextView).text as Spanned
                assertTrue(text.toString().contains("12 MB"))
                // 2.95: compact pill — coloured percentages only, no slot labels and no ≈.
                assertTrue(text.toString().contains("47%"))
                assertTrue(text.toString().contains("73%"))
                assertFalse(text.toString().contains("≈"))
                assertFalse(text.toString().contains("S1"))
                assertFalse(text.toString().contains("S2"))
                // SIM colours now follow dBm-derived percentage; data remains neutral.
                fun colorAt(value: String): Int {
                    val pos = text.toString().indexOf(value)
                    return text.getSpans(pos,pos+value.length,ForegroundColorSpan::class.java)
                        .single { text.getSpanStart(it) <= pos && text.getSpanEnd(it) >= pos+value.length }.foregroundColor
                }
                assertEquals(Color.parseColor("#E8FBFF"),colorAt("12 MB"))
                assertEquals(Color.parseColor("#FFD600"),colorAt("47%"))
                assertEquals(Color.parseColor("#00E676"),colorAt("73%"))
                assertEquals(android.view.View.VISIBLE,root.getChildAt(1).visibility)
            }
            StatusPill.update(c,"12 MB",simSignals=listOf(PillSignalPolicy.Sample(1,-130,"LTE_RSRP")))
            i.waitForIdleSync()
            i.runOnMainSync {
                val field=StatusPill::class.java.getDeclaredField("dataTextView").apply { isAccessible=true }
                val text=(field.get(StatusPill) as TextView).text as Spanned
                assertTrue("Weak measured SIM signal is red",text.getSpans(0,text.length,ForegroundColorSpan::class.java)
                    .any { it.foregroundColor==Color.parseColor("#FF5252") })
            }
            StatusPill.setSignalMode(c,PillSignalPolicy.Mode.OFF)
            i.waitForIdleSync()
            i.runOnMainSync {
                val field=StatusPill::class.java.getDeclaredField("dataTextView").apply { isAccessible=true }
                assertEquals("12 MB",(field.get(StatusPill) as TextView).text.toString())
            }
        } finally {
            prefs.edit().putString(StatusPill.KEY_SIGNAL_MODE,saved).commit()
            StatusPill.remove()
            i.waitForIdleSync()
        }
    }
    @Test fun actualOverlayOmitsUnavailableSignalsWithoutLosingDataOrMeter() {
        assertTrue(StatusPill.canDraw(c))
        val prefs=c.getSharedPreferences(StatusPill.PREFS,0)
        val saved=prefs.getString(StatusPill.KEY_SIGNAL_MODE,null)
        try {
            StatusPill.setSignalMode(c,PillSignalPolicy.Mode.BOTH)
            listOf(listOf(PillSignalPolicy.Sample(1,null,null),PillSignalPolicy.Sample(2,-95,"LTE_RSRP")),
                emptyList()).forEach { samples ->
                StatusPill.update(c,"12 MB",simSignals=samples)
                i.waitForIdleSync()
                i.runOnMainSync {
                    val field=StatusPill::class.java.getDeclaredField("rootContainer").apply { isAccessible=true }
                    val root=field.get(StatusPill) as LinearLayout
                    val text=(root.getChildAt(0) as TextView).text.toString()
                    assertTrue(text.contains("12 MB"))
                    assertFalse(text.contains("S1"));assertFalse(text.contains("—"))
                    if (samples.isEmpty()) assertEquals("12 MB",text) else {
                        assertTrue(text.contains("47%"));assertFalse(text.contains("≈"));assertFalse(text.contains("S2"))
                    }
                    assertEquals(android.view.View.VISIBLE,root.getChildAt(1).visibility)
                }
            }
        } finally {
            prefs.edit().putString(StatusPill.KEY_SIGNAL_MODE,saved).commit()
            StatusPill.remove();i.waitForIdleSync()
        }
    }

    /**
     * 3.14: the Wi-Fi reading is measured from dBm like the SIM one, but it is drawn with its own
     * "W", only while Wi-Fi is connected, and it disappears with the rest of the signal labels
     * when the owner chooses Off. Synthetic dBm values only — this proves the drawing, not a
     * real router.
     */
    @Test fun actualOverlayDrawsTheWifiReadingOnlyWhileWifiIsConnected() {
        assertTrue("CI must grant existing overlay permission", StatusPill.canDraw(c))
        val prefs = c.getSharedPreferences(StatusPill.PREFS, 0)
        val saved = prefs.getString(StatusPill.KEY_SIGNAL_MODE, null)
        try {
            StatusPill.setSignalMode(c, PillSignalPolicy.Mode.FIRST)
            StatusPill.update(c, "12 MB",
                simSignals = listOf(PillSignalPolicy.Sample(1, -95, "LTE_RSRP")),
                wifi = WifiLink(connected = true, dbm = -70))
            i.waitForIdleSync()
            i.runOnMainSync {
                val field = StatusPill::class.java.getDeclaredField("dataTextView").apply { isAccessible = true }
                val text = (field.get(StatusPill) as TextView).text as Spanned
                // -70 dBm is 60 on the shared scale; -95 dBm is 47. Since December 2026 the Wi-Fi
                // reading carries no "W" letter, so the two are told apart by order alone: Wi-Fi is
                // drawn first. That ordering is what this asserts, not the text.
                assertTrue(text.toString(), text.toString().contains("60%"))
                assertTrue(text.toString(), text.toString().contains("47%"))
                assertTrue("Wi-Fi must precede the SIM: " + text,
                    text.toString().indexOf("60%") < text.toString().indexOf("47%"))
                val pos = text.toString().indexOf("60%")
                val span = text.getSpans(pos, pos + 3, ForegroundColorSpan::class.java)
                    .single { text.getSpanStart(it) <= pos && text.getSpanEnd(it) >= pos + 3 }
                assertEquals(Color.parseColor("#00E676"), span.foregroundColor)
            }
            StatusPill.update(c, "12 MB",
                simSignals = listOf(PillSignalPolicy.Sample(1, -95, "LTE_RSRP")),
                wifi = WifiLink(connected = false, dbm = -70))
            i.waitForIdleSync()
            i.runOnMainSync {
                val field = StatusPill::class.java.getDeclaredField("dataTextView").apply { isAccessible = true }
                val text = (field.get(StatusPill) as TextView).text.toString()
                // 60% was the Wi-Fi reading (-70 dBm) and 47% the SIM (-95 dBm), so a leftover
                // "60%" can only mean a stale Wi-Fi value on a mobile-data connection.
                assertFalse("Mobile data must not keep a Wi-Fi reading: " + text, text.contains("60%"))
                assertTrue(text, text.contains("47%"))
            }
        } finally {
            prefs.edit().putString(StatusPill.KEY_SIGNAL_MODE, saved).commit()
            StatusPill.remove()
            i.waitForIdleSync()
        }
    }

}
