package com.universalrp.cleansweep.voice

import android.content.Context
import com.universalrp.cleansweep.data.*
import java.time.LocalDate
import java.time.LocalTime
import java.util.Locale

internal object Briefings {
    fun prefs(c:Context)=c.getSharedPreferences("daily_programme",0)
    fun on(c:Context,key:String)=prefs(c).getBoolean(key,key !in setOf("evening","morningUsage"))
    fun mb(bytes:Long?):String? = bytes?.takeIf { it>=0 }?.let {
        if(it in 1..9999) "<0.01" else String.format(Locale.US,"%.2f",it/1_000_000.0)
    }
    private fun usage(c:Context,ta:Boolean):String {
        val (wifi,mobile)=UsageStats.briefTotals(c)
        fun amount(value:Long?)=mb(value)?.let { if(ta) it.replace("<","குறைவாக ")+" மெகாபைட்" else it.replace("<","less than ")+" MB" } ?: if(ta) "கிடைக்கவில்லை" else "unavailable"
        return if(ta) "இன்று வைஃபை ${amount(wifi)}. மொபைல் டேட்டா ${amount(mobile)}." else "Today, Wi-Fi ${amount(wifi)}. Mobile data ${amount(mobile)}."
    }
    private fun battery(c:Context,ta:Boolean):String {
        val b=runCatching { BatteryReader.read(c) }.getOrNull() ?: return ""
        if(b.percent !in 0..100)return ""
        return if(ta) "பேட்டரி ${b.percent} சதவீதம். "+if(b.charging)"சார்ஜ் ஆகிறது." else "சார்ஜ் ஆகவில்லை."
            else "Battery ${b.percent} percent. "+if(b.charging)"Charging." else "Not charging."
    }
    // Sampled drops exclude observed recharge gains; not a hardware energy measurement.
    fun sample(c:Context){
        if(!on(c,"evening") || !on(c,"nightBattery"))return
        val current=runCatching {BatteryReader.read(c).percent}.getOrNull()?.takeIf {it in 0..100}?:return
        val today=LocalDate.now().toString();val p=prefs(c)
        val same=p.getString("sampleDay",null)==today
        val drop=if(same)p.getInt("drop",0)+(p.getInt("previous",current)-current).coerceAtLeast(0) else 0
        p.edit().putInt("drop",drop).putInt("previous",current).putString("sampleDay",today).putBoolean("hasSamples",same).apply()
    }
    private fun forecast(c:Context,ta:Boolean,tomorrow:Boolean):String {
        val now=System.currentTimeMillis()
        val place=TamilDayPreamble.placeFor(c)
        val day=place.localDateOf(now).plusDays(if(tomorrow)1L else 0L)
        val result=SimpleWeatherStore.read(c,SimpleWeatherStore.HOME)
        val snapshot=result?.snapshot?.takeIf { now-it.fetchedAtMs in 0..SimpleWeatherPolicy.FRESH_MS &&
            kotlin.math.abs(result.place.latitude-place.latitudeDeg)<0.01 && kotlin.math.abs(result.place.longitude-place.longitudeDeg)<0.01 }
        val points=if(snapshot==null) emptyList() else (snapshot.timeline+snapshot.outlookTimeline).filter {
            val time=snapshot.fetchedAtMs+it.minutesAhead*60000L
            time>=now && place.localDateOf(time)==day && it.precipMmPerHour.isFinite() && it.precipMmPerHour>=0
        }
        val prefix=if(tomorrow) (if(ta)"நாளை" else "Tomorrow") else if(ta)"இன்று" else "Today"
        val rain=when {
            points.isEmpty()->if(ta)"மழை முன்னறிவிப்பு கிடைக்கவில்லை." else "rain outlook unavailable."
            points.any{it.precipMmPerHour>0}->if(ta)"மழை வாய்ப்பு உள்ளது." else "rain possible in the available forecast."
            else->if(ta)"கிடைத்த நேரக் கணிப்பில் மழை இல்லை." else "no rain in the available forecast hours."
        }
        val temp=snapshot?.temperatureC?.takeIf{!tomorrow && it.isFinite()}?.let{if(ta)"வெப்பநிலை ${it.toInt()} டிகிரி. " else "Temperature ${it.toInt()} degrees Celsius. "}.orEmpty()
        return "$temp$prefix, $rain"
    }
    fun calendar(c:Context,date:LocalDate,ta:Boolean):String {
        val place=TamilDayPreamble.placeFor(c)
        val line=TamilDayPreamble.speak(place,date,ta)
        return if(ta)TamilDayPreamble.forTamilSpeech(place,date,line.second) else line.first
    }
    fun morning(c:Context,ta:Boolean,calendar:String,preview:Boolean=false):String = buildList<String> {
        if(on(c,"greeting")) {
            val name=prefs(c).getString("name","").orEmpty().trim()
            add((if(ta)"காலை வணக்கம்" else "Good morning")+" $name".trimEnd()+".")
        }
        if(on(c,"calendar"))add(calendar)
        if(on(c,"weather"))add(forecast(c,ta,preview))
        if(!preview && on(c,"battery"))add(battery(c,ta))
        if(!preview && on(c,"morningUsage"))add(usage(c,ta))
    }.filter{it.isNotBlank()}.joinToString(" ")
    fun evening(c:Context,ta:Boolean):String=buildList<String>{
        val p=prefs(c)
        add(if(ta)"இனிய இரவு வணக்கம்." else "Good evening.")
        if(on(c,"nightUsage"))add(usage(c,ta))
        if(on(c,"nightBattery")) {
            add(battery(c,ta))
            if(p.getString("sampleDay",null)==LocalDate.now().toString() && p.getBoolean("hasSamples",false)){
                val n=p.getInt("drop",0)
                add(if(ta)"பதிவான பேட்டரி குறைவு $n சதவீதப் புள்ளிகள்." else "Observed battery drops today: $n percentage points.")
            }
        }
        if(on(c,"nightWeather"))add(forecast(c,ta,true))
        if(on(c,"nightSun")) {
            val place=TamilDayPreamble.placeFor(c)
            Panchangam.sunriseUtcMillis(place,place.localDateOf(System.currentTimeMillis()).plusDays(1))?.let {
                add((if(ta)"நாளை சூரிய உதயம் " else "Tomorrow sunrise ")+TamilDayPreamble.spokenClock(place,it,ta)+".")
            }
        }
        if(on(c,"nightWarnings"))WeatherAlertStore.readSafetyLeadSpeech(c)?.let { add(if(ta)it.second else it.first) }
    }.joinToString(" ")
    suspend fun maybeEvening(c:Context){
        if(!on(c,"evening"))return
        val p=prefs(c);val today=LocalDate.now().toString()
        fun due()=on(c,"evening") && today==LocalDate.now().toString() && LocalTime.now().hour>=p.getInt("hour",20) && p.getString("said",null)!=today
        if(!due() || !Announcer.enabled(c) || !Announcer.allows(c,Announcer.Event.DAILY) || Announcer.inQuietHours(c) || Announcer.inSilentPlace(c))return
        val en=evening(c,false);val ta=evening(c,true)
        Announcer.speakAndWait(c,en,ta,Announcer.Event.DAILY,requestKey="night:$today",stillRelevant={due()},onStarted={p.edit().putString("said",today).apply()})
    }
}
