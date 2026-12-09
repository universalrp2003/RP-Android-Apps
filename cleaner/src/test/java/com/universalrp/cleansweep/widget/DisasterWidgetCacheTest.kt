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
    @Test fun expiresAndRejectsFuture() { DisasterWidgetCache.save(c,listOf(event()),origin,now);assertNull(DisasterWidgetCache.text(c,false,now+25*3_600_000));assertNull(DisasterWidgetCache.text(c,false,now-60_000)) }
    @Test fun homeMoveOrMasterOffHidesDetails() { DisasterWidgetCache.save(c,listOf(event()),origin,now);NewsDisasterUpdates.setEnabled(c,false);assertNull(DisasterWidgetCache.text(c,false,now));NewsDisasterUpdates.setEnabled(c,true);WeatherAlertStore.savePlace(c,home.copy(latitude=20.0));assertNull(DisasterWidgetCache.text(c,false,now)) }
    @Test fun distantGpsAndUnpositionedCycloneNotShown() { DisasterWidgetCache.save(c,listOf(event()),origin.copy(lat=30.0),now);assertNull(DisasterWidgetCache.text(c,false,now));DisasterWidgetCache.save(c,listOf(event().copy(positionAt=null)),origin,now);assertNull(DisasterWidgetCache.text(c,false,now)) }
    @Test fun boundedCorruptionFailsClosed() { DisasterWidgetCache.save(c,listOf(event()),origin,now);c.getSharedPreferences(DisasterWidgetCache.PREFS,0).edit().putString("rows","bad").commit();assertNull(DisasterWidgetCache.text(c,false,now)) }
    @Test fun cacheDoesNotConsumeSpokenOrNotificationLedgers() { val before=c.getSharedPreferences(NewsDisasterUpdates.PREFS,0).all.toMap();DisasterWidgetCache.save(c,listOf(event("FL")),origin,now);assertEquals(before,c.getSharedPreferences(NewsDisasterUpdates.PREFS,0).all);assertFalse(c.getSharedPreferences(com.universalrp.cleansweep.notify.DisasterUpdateNotifier.PREFS,0).contains("delivered")) }
    @Test fun uncheckedHasVisibleReason() { assertTrue(DisasterWidgetCache.display(c,false,now).contains("not checked")) }
    // December 2026: the owner removed the all-clear wording from every surface. What must still be
    // true is the behaviour that sentence was attached to - an empty check is never rendered as a bare
    // silence or as "nothing found so you are fine"; it has to name the check that came back empty.
    @Test fun emptyCheckStillExplainsItselfWithoutTheAllClearPhrase() {
        DisasterWidgetCache.save(c,emptyList(),origin,now)
        val d = DisasterWidgetCache.display(c,false,now)
        assertTrue("an empty check must still say what it was", d.contains("No matching GDACS reports in this check"))
        assertFalse(d.contains("all-clear"))
        val ta = DisasterWidgetCache.display(c,true,now)
        assertTrue(ta.contains("GDACS")); assertFalse(ta.contains("ஆபத்தில்லை என்பதல்ல"))
    }
    @Test fun failedCheckNotEmptySuccess() { DisasterWidgetCache.failed(c);assertTrue(DisasterWidgetCache.display(c,false,now).contains("unavailable")) }
    @Test fun partialCheckNotEmptySuccess() { DisasterWidgetCache.save(c,emptyList(),origin,now,complete=false);assertTrue(DisasterWidgetCache.display(c,false,now).contains("Some reports unavailable")) }
    @Test fun staleStatusRequestsRefresh() { DisasterWidgetCache.save(c,emptyList(),origin,now);assertTrue(DisasterWidgetCache.display(c,false,now+3_600_001).contains("need refresh")) }
    @Test fun manualViewDoesNotEnableNewsOrConsumeReadCounts() { NewsDisasterUpdates.setEnabled(c,false);val before=c.getSharedPreferences(NewsDisasterUpdates.PREFS,0).all.toMap();DisasterWidgetCache.save(c,listOf(event()),origin,now,manual=true);assertNotNull(DisasterWidgetCache.text(c,false,now));assertEquals(before,c.getSharedPreferences(NewsDisasterUpdates.PREFS,0).all);assertFalse(NewsDisasterUpdates.enabled(c)) }
    @Test fun manualViewStillRejectsChangedHome() { DisasterWidgetCache.save(c,listOf(event()),origin,now,manual=true);WeatherAlertStore.savePlace(c,home.copy(latitude=20.0));assertNull(DisasterWidgetCache.text(c,false,now));assertTrue(DisasterWidgetCache.display(c,false,now).contains("not checked")) }
    @Test fun failedRefreshQualifiesCachedReport() { DisasterWidgetCache.save(c,listOf(event()),origin,now);DisasterWidgetCache.failed(c);assertTrue(DisasterWidgetCache.display(c,false,now).contains("cached report"));assertTrue(DisasterWidgetCache.display(c,true,now).contains("சேமித்த அறிக்கை")) }
}
