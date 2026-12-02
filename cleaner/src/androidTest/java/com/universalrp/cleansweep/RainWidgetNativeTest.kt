package com.universalrp.cleansweep

import android.appwidget.AppWidgetManager
import android.content.Context
import android.os.Bundle
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.RemoteViews
import android.widget.TextView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.universalrp.cleansweep.data.*
import com.universalrp.cleansweep.widget.CleanSweepWidget
import com.universalrp.weather.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** Actual RemoteViews inflation with synthetic, locally stored forecast data. */
@RunWith(AndroidJUnit4::class)
class RainWidgetNativeTest : ExactCandidateNativeTest() {
    @Test fun resizedWeatherWidgetShowsOnlyFreshMatchingChartWithoutCoveringControls() {
        val i=InstrumentationRegistry.getInstrumentation(); val c=i.targetContext
        val weatherPrefs=c.getSharedPreferences(WeatherAlertStore.PREFS, Context.MODE_PRIVATE)
        val widgetPrefs=c.getSharedPreferences("cleansweep_widget_views", Context.MODE_PRIVATE)
        val resultPrefs=c.getSharedPreferences("simple_weather_283", Context.MODE_PRIVATE)
        val keys=listOf("saved_place_name","saved_place_details","saved_place_pin","saved_place_lat","saved_place_lon")
        val old=keys.associateWith { weatherPrefs.getString(it,null) }
        val oldResult=resultPrefs.getString("result_home",null); val oldMemory=resultPrefs.getString("memory_home",null)
        val oldProfile=widgetPrefs.getString("profile_987654",null)
        val hadRange=widgetPrefs.contains("rain_range_987654"); val oldRange=widgetPrefs.getInt("rain_range_987654",6)
        val at=System.currentTimeMillis()
        val place=WeatherPlaceCandidate("Synthetic Town","","",10.0,78.0)
        val snapshot=WeatherNowcastSnapshot(at,WeatherSourceKind.TOMORROW_FORECAST,28.0,null,0.0,0.0,0,
            listOf(MinuteRainSample(30,0.0),MinuteRainSample(90,8.9)))
        try {
            weatherPrefs.edit().putString("saved_place_name",place.name).putString("saved_place_details","")
                .putString("saved_place_pin","").putString("saved_place_lat","10.0").putString("saved_place_lon","78.0").commit()
            widgetPrefs.edit().putString("profile_987654","WEATHER").commit()
            SimpleWeatherStore.save(c,SimpleWeatherStore.HOME,place,snapshot,WeatherEpisodeMemory())
            val weather=WeatherAlertStore.CachedWidgetWeather(true,place.name,"CLEAR_OR_NORMAL",null,28.0,0.0,"TOMORROW_FORECAST",at)
            val method=CleanSweepWidget.Companion.javaClass.declaredMethods.single { it.name=="build" && it.parameterTypes.size==8 }.apply { isAccessible=true }
            fun inflate(height:Int, now:Long):View {
                val options=Bundle().apply { putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT,height); putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH,300) }
                val remote=method.invoke(CleanSweepWidget.Companion,c,987654,options,null,null,null,weather,now) as RemoteViews
                return remote.apply(c,FrameLayout(c)).also { view ->
                    val density=c.resources.displayMetrics.density
                    view.measure(View.MeasureSpec.makeMeasureSpec((300*density).toInt(),View.MeasureSpec.EXACTLY),
                        View.MeasureSpec.makeMeasureSpec((height*density).toInt(),View.MeasureSpec.EXACTLY))
                    view.layout(0,0,view.measuredWidth,view.measuredHeight)
                }
            }
            i.runOnMainSync {
                val tall=inflate(400,at)
                assertEquals(View.VISIBLE,tall.findViewById<ImageView>(R.id.widget_rain_chart).visibility)
                assertTrue(tall.findViewById<TextView>(R.id.widget_rain_summary).text.contains("8.9 mm/h"))
                assertTrue(tall.findViewById<TextView>(R.id.widget_rain_6h).text.contains("•"))
                widgetPrefs.edit().putInt("rain_range_987654",1).commit()
                val one=inflate(400,at)
                assertTrue(one.findViewById<TextView>(R.id.widget_rain_1h).text.contains("•"))
                assertFalse(one.findViewById<TextView>(R.id.widget_rain_summary).text.contains("8.9 mm/h"))
                widgetPrefs.edit().putInt("rain_range_987654",3).commit()
                val three=inflate(400,at)
                assertTrue(three.findViewById<TextView>(R.id.widget_rain_3h).text.contains("•"))
                assertTrue(three.findViewById<TextView>(R.id.widget_rain_summary).text.contains("8.9 mm/h"))
                val frame=tall.findViewById<View>(R.id.widget_disaster).parent.parent as View
                val controls=tall.findViewById<View>(R.id.widget_mode).parent as View
                assertTrue("Chart area must not overlap controls",frame.bottom<=controls.top)
                val small=inflate(165,at)
                val graph=small.findViewById<ImageView>(R.id.widget_rain_chart)
                assertEquals(View.VISIBLE,graph.visibility)
                assertEquals(View.VISIBLE,small.findViewById<View>(R.id.widget_rain_ranges).visibility)
                assertTrue("Graph has visible space", graph.height > 0)
                assertTrue(small.findViewById<TextView>(R.id.widget_data).text.contains("10"))
                val smallControls=small.findViewById<View>(R.id.widget_controls)
                val note=small.findViewById<View>(R.id.widget_chart_note)
                val frameSmall=small.findViewById<View>(R.id.widget_graph_frame)
                assertTrue("Graph and note must fit above controls",frameSmall.bottom <= note.top && note.bottom <= smallControls.top && smallControls.bottom <= small.height)
                val expiredSmall=inflate(165,at+SimpleWeatherPolicy.FRESH_MS+1)
                assertEquals(View.GONE,expiredSmall.findViewById<ImageView>(R.id.widget_rain_chart).visibility)
                assertEquals(View.VISIBLE,expiredSmall.findViewById<TextView>(R.id.widget_rain_summary).visibility)
                val stale=inflate(400,at+SimpleWeatherPolicy.FRESH_MS+1)
                assertEquals(View.GONE,stale.findViewById<ImageView>(R.id.widget_rain_chart).visibility)
            }
        } finally {
            weatherPrefs.edit().apply { old.forEach { (k,v) -> if(v==null) remove(k) else putString(k,v) } }.commit()
            resultPrefs.edit().apply { if(oldResult==null) remove("result_home") else putString("result_home",oldResult); if(oldMemory==null) remove("memory_home") else putString("memory_home",oldMemory) }.commit()
            widgetPrefs.edit().apply { if(oldProfile==null) remove("profile_987654") else putString("profile_987654",oldProfile); if(hadRange) putInt("rain_range_987654",oldRange) else remove("rain_range_987654") }.commit()
        }
    }
}
