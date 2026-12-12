package com.universalrp.cleansweep.widget
import android.content.Context
import com.universalrp.cleansweep.data.*
import com.universalrp.weather.WeatherPlaceCandidate
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
@RunWith(RobolectricTestRunner::class)
@Config(sdk=[34],manifest=Config.NONE)
class DisasterWidgetCacheTest {
    private val c:Context get()=RuntimeEnvironment.getApplication()
    private val now get()=System.currentTimeMillis()
    private val home=WeatherPlaceCandidate("Test home","","",10.0,78.0)
    private val origin get()=NewsDisasterPolicy.Origin(10.0,78.0,false,now)
    private fun event(type:String="TC")=NewsDisasterPolicy.Event(123,type,"TEST-26",now,50.0,if(type=="TC") now else null,100.0)
    @Before fun init() { listOf(DisasterWidgetCache.PREFS,WeatherAlertStore.PREFS,NewsDisasterUpdates.PREFS).forEach{c.getSharedPreferences(it,0).edit().clear().commit()};WeatherAlertStore.savePlace(c,home) }
    @Test fun emptyIsUnknownNotAllClear() { assertNull(DisasterWidgetCache.text(c,false,now)) }
    @Test fun verifiedSummaryHasSourceTimeAndNoQualifierTagline() { DisasterWidgetCache.save(c,listOf(event()),origin,now);val en=DisasterWidgetCache.text(c,false,now)!!;assertFalse(en.contains("not a local impact prediction"));assertFalse(en.contains("Regional report"));assertFalse(en.contains("local impact"));assertTrue(en.contains("TEST-26")&&en.contains("GDACS/JTWC")&&en.contains("storm wind 100 km/h")&&en.contains("Cyclone"));val ta=DisasterWidgetCache.text(c,true,now)!!;assertFalse(ta.contains("பிராந்திய அறிக்கை"));assertTrue(ta.contains("புயல்")&&ta.contains("புயல் காற்று 100 km/h")&&ta.contains("TEST-26")) }
    @Test fun onlyMatchedObservedMotionAndWindReachTheWidget() {
        val at = now
        val b = OfficialCycloneBulletin("IMD", "TEST", at, at, 10.5, 78.0, 70, 80, 90,
            12, "northwest", null, "")
        val report = event().copy(name = "TEST", positionAt = at, official = b)
        DisasterWidgetCache.save(c, listOf(report), origin, now)
        val en = DisasterWidgetCache.text(c, false, now)!!
        assertTrue(en.contains("storm wind 70–80 km/h") && en.contains("moving northwest"))
        assertTrue(DisasterWidgetCache.text(c, true, now)!!.contains("வடமேற்கு"))
        assertEquals("305 degrees", OfficialCyclonePolicy.directionLabel("305", false))
        assertNull(OfficialCyclonePolicy.directionLabel("361", true))
        assertNull(OfficialCyclonePolicy.directionLabel("unknown", false))
        DisasterWidgetCache.save(c, listOf(report.copy(official = b.copy(name = "OTHER"))), origin, now)
        assertNull(DisasterWidgetCache.text(c, false, now))
    }
    @Test fun missingMeasurementsAreNotInvented() {
        for (speed in listOf(null, 0.0, Double.NaN, Double.POSITIVE_INFINITY)) {
            DisasterWidgetCache.save(c, listOf(event().copy(windKmh = speed)), origin, now)
            val text = DisasterWidgetCache.text(c, false, now)!!
            assertTrue(text.contains("50 km"))
            assertFalse(text.contains("km/h") || text.contains("moving"))
        }
        DisasterWidgetCache.save(c, listOf(event().copy(distanceKm = Double.NaN)), origin, now)
        assertNull(DisasterWidgetCache.text(c, false, now))
        assertTrue(DisasterWidgetCache.display(c, false, now).contains("unavailable"))
    }
    @Test fun expiresAndRejectsFuture() { DisasterWidgetCache.save(c,listOf(event()),origin,now);assertNull(DisasterWidgetCache.text(c,false,now+25*3_600_000));assertNull(DisasterWidgetCache.text(c,false,now-60_000)) }
    @Test fun homeMoveOrMasterOffHidesDetails() { DisasterWidgetCache.save(c,listOf(event()),origin,now);NewsDisasterUpdates.setEnabled(c,false);assertNull(DisasterWidgetCache.text(c,false,now));NewsDisasterUpdates.setEnabled(c,true);WeatherAlertStore.savePlace(c,home.copy(latitude=20.0));assertNull(DisasterWidgetCache.text(c,false,now)) }
    @Test fun distantGpsAndUnpositionedCycloneNotShown() { DisasterWidgetCache.save(c,listOf(event()),origin.copy(lat=30.0),now);assertNull(DisasterWidgetCache.text(c,false,now));DisasterWidgetCache.save(c,listOf(event().copy(positionAt=null)),origin,now);assertNull(DisasterWidgetCache.text(c,false,now)) }
    @Test fun showsDistanceFromSavedHome() { DisasterWidgetCache.save(c,listOf(event()),origin,now);val en=DisasterWidgetCache.text(c,false,now)!!;assertTrue(en.contains("50 km"));assertTrue(en.contains("Cyclone TEST-26 · 50 km")) }
    @Test fun boundedCorruptionFailsClosed() { DisasterWidgetCache.save(c,listOf(event()),origin,now);c.getSharedPreferences(DisasterWidgetCache.PREFS,0).edit().putString("rows","bad").commit();assertNull(DisasterWidgetCache.text(c,false,now)) }
    @Test fun cacheDoesNotConsumeSpokenOrNotificationLedgers() { val before=c.getSharedPreferences(NewsDisasterUpdates.PREFS,0).all.toMap();DisasterWidgetCache.save(c,listOf(event("FL")),origin,now);assertEquals(before,c.getSharedPreferences(NewsDisasterUpdates.PREFS,0).all);assertFalse(c.getSharedPreferences(com.universalrp.cleansweep.notify.DisasterUpdateNotifier.PREFS,0).contains("delivered")) }
    @Test fun uncheckedHasVisibleReason() { assertTrue(DisasterWidgetCache.display(c,false,now).contains("not checked")) }
    // Owner, 10 December 2026: the widget's storm rows appear only when something threatens the saved
    // place; otherwise it stays rain-only. So a check that COMPLETED with nothing in range returns a blank
    // display, and CleanSweepWidget skips the section instead of printing a sentence about what was absent.
    @Test
    fun completedCheckWithNothingInRangeLeavesTheWidgetRainOnly() {
        DisasterWidgetCache.save(c, emptyList(), origin, now)
        assertTrue("nothing threatening must print no storm section at all",
            DisasterWidgetCache.display(c, false, now).isBlank())
        assertTrue(DisasterWidgetCache.display(c, true, now).isBlank())
    }

    // The other half of the December rule, now that the clean case is quiet: a check that could not be
    // made must never read as "all clear". Each broken state has to name itself.
    @Test
    fun brokenChecksStillNameThemselvesRatherThanGoingQuiet() {
        DisasterWidgetCache.save(c, emptyList(), origin, now, complete = false)
        assertTrue(DisasterWidgetCache.display(c, false, now).contains("Some reports unavailable"))
        DisasterWidgetCache.failed(c)
        assertTrue(DisasterWidgetCache.display(c, false, now).contains("unavailable"))
        assertTrue(DisasterWidgetCache.display(c, true, now).isNotEmpty())
    }
    @Test fun failedCheckNotEmptySuccess() { DisasterWidgetCache.failed(c);assertTrue(DisasterWidgetCache.display(c,false,now).contains("unavailable")) }
    @Test fun partialCheckNotEmptySuccess() { DisasterWidgetCache.save(c,emptyList(),origin,now,complete=false);assertTrue(DisasterWidgetCache.display(c,false,now).contains("Some reports unavailable")) }
    @Test fun staleStatusRequestsRefresh() { DisasterWidgetCache.save(c,emptyList(),origin,now);assertTrue(DisasterWidgetCache.display(c,false,now+3_600_001).contains("need refresh")) }
    @Test fun manualViewDoesNotEnableNewsOrConsumeReadCounts() { NewsDisasterUpdates.setEnabled(c,false);val before=c.getSharedPreferences(NewsDisasterUpdates.PREFS,0).all.toMap();DisasterWidgetCache.save(c,listOf(event()),origin,now,manual=true);assertNotNull(DisasterWidgetCache.text(c,false,now));assertEquals(before,c.getSharedPreferences(NewsDisasterUpdates.PREFS,0).all);assertFalse(NewsDisasterUpdates.enabled(c)) }
    @Test fun manualViewStillRejectsChangedHome() { DisasterWidgetCache.save(c,listOf(event()),origin,now,manual=true);WeatherAlertStore.savePlace(c,home.copy(latitude=20.0));assertNull(DisasterWidgetCache.text(c,false,now));assertTrue(DisasterWidgetCache.display(c,false,now).contains("not checked")) }
    @Test fun failedRefreshQualifiesCachedReport() { DisasterWidgetCache.save(c,listOf(event()),origin,now);DisasterWidgetCache.failed(c);assertTrue(DisasterWidgetCache.display(c,false,now).contains("cached report"));assertTrue(DisasterWidgetCache.display(c,true,now).contains("சேமித்த அறிக்கை")) }
}
