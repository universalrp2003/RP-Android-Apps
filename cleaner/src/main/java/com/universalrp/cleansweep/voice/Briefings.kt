package com.universalrp.cleansweep.voice

import android.content.Context
import com.universalrp.cleansweep.data.*
import java.time.LocalDate
import java.time.LocalTime
import java.util.Locale

internal object Briefings {
    fun prefs(c:Context)=c.getSharedPreferences("daily_programme",0)
    /**
     * Which briefing sections the owner left on.
     *
     * v3.23 review: an owner who switched briefings on expects a briefing, so only two things are still
     * opt-in — the automatic evening summary, which starts speaking unprompted every evening from then
     * on, and the morning usage line, which reports on the owner's own phone. The headline read inside
     * the evening summary now defaults ON: those are stories the owner already asked to have read, the
     * read still cannot leave 22:00-06:00 IST, and the earphones/Bluetooth guard still applies. An
     * update must not start saying something new underneath the owner — that rule is held by the quiet
     * hours and the headphones gate here, rather than by shipping the section silent.
     */
    fun on(c:Context,key:String)=prefs(c).getBoolean(key,key !in setOf("evening","morningUsage"))

    /**
     * v3.23 — the owner's earliest morning hour for the first news/briefing of the day.
     * `0` is "After sunrise", which is the default and the previous behaviour exactly; 7, 8 or 9 mean
     * "not before that clock hour" on top of sunrise, never instead of it.
     */
    fun morningEarliestHour(c:Context):Int = prefs(c).getInt("morningHour", 0).takeIf { it in 0..23 } ?: 0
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

    /**
     * The rain/temperature line.
     *
     * [prefixAsToday] v3.23: the Morning preview reads *tomorrow's* timeline (that is the point of the
     * preview) while its calendar line is spoken as today, and the audio said "இன்று … நாளை …" in the
     * same breath. With this flag the word follows the calendar instead of the timeline, so a preview
     * is internally consistent. Live morning weather keeps the plain today/tomorrow behaviour.
     *
     * Silence v3.23: with no cached rain timeline there is no outlook to report, and the previous line
     * ("மழை முன்னறிவிப்பு கிடைக்கவில்லை.") was speech about this app's cache state — the owner hears
     * that as news. An empty string means the caller adds nothing at all.
     */
    /**
     * The weather sentence, decided from already-gathered facts. Pure, so the v3.23 fixes — silence
     * instead of "rain outlook unavailable", and the preview's consistent "today" — are testable
     * without a Context or a weather cache.
     */
    fun forecastLine(ta: Boolean, tomorrow: Boolean, prefixAsToday: Boolean = false,
                     hasTimeline: Boolean, rainPossible: Boolean, temperatureC: Double?): String {
        if (!hasTimeline) return "" // no cached outlook for that day: nothing to say
        val prefix = if (tomorrow && !prefixAsToday) (if (ta) "நாளை" else "Tomorrow") else (if (ta) "இன்று" else "Today")
        val rain = if (rainPossible) (if (ta) "மழை வாய்ப்பு உள்ளது." else "rain possible in the available forecast.")
            else (if (ta) "கிடைத்த நேரக் கணிப்பில் மழை இல்லை." else "no rain in the available forecast hours.")
        val temp = temperatureC?.takeIf { !tomorrow && it.isFinite() }
            ?.let { if (ta) "வெப்பநிலை ${it.toInt()} டிகிரி. " else "Temperature ${it.toInt()} degrees Celsius. " }.orEmpty()
        // Day first, then the rain outlook, then the temperature: "இன்று, மழை வாய்ப்பு உள்ளது.
        // வெப்பநிலை 31 டிகிரி." A bulletin that opened with a bare number sounded like a read-out
        // of a sensor rather than a sentence about the day ahead.
        return ("$prefix, $rain $temp").trimEnd()
    }

    fun forecast(c:Context,ta:Boolean,tomorrow:Boolean,prefixAsToday:Boolean=false):String {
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
        return forecastLine(ta = ta, tomorrow = tomorrow, prefixAsToday = prefixAsToday,
            hasTimeline = points.isNotEmpty(), rainPossible = points.any { it.precipMmPerHour > 0 },
            temperatureC = snapshot?.temperatureC)
    }
    fun calendar(c:Context,date:LocalDate,ta:Boolean):String {
        val place=TamilDayPreamble.placeFor(c)
        val line=TamilDayPreamble.speak(place,date,ta)
        return if(ta)TamilDayPreamble.forTamilSpeech(place,date,line.second) else line.first
    }

    /** [priceSpeech] comes from [DailyPricesRepo] so the caller decides when a change is claimed. */
    fun morning(c:Context,ta:Boolean,calendar:String,preview:Boolean=false,priceSpeech:String=""):String = buildList<String> {
        if(on(c,"greeting")) {
            val name=prefs(c).getString("name","").orEmpty().trim()
            add((if(ta)"காலை வணக்கம்" else "Good morning")+" $name".trimEnd()+".")
        }
        if(on(c,"calendar"))add(calendar)
        // The preview reads tomorrow's timeline but must speak it as today, alongside today's calendar.
        if(on(c,"weather"))add(forecast(c,ta,preview,prefixAsToday = preview))
        // v3.23 review: no battery line in the morning briefing. The charge announcer already says the
        // battery every time it moves, so this was the one sentence in the briefing that repeated
        // something the owner can read on the lock screen. The evening summary keeps its battery and
        // sampled-drop lines — those are the figures nobody can look up at nine at night.
        if(!preview && on(c,"morningUsage"))add(usage(c,ta))
        // v3.23 — fuel and market changes join the morning briefing when they cross the thresholds.
        if(!preview && priceSpeech.isNotBlank())add(priceSpeech)
    }.filter{it.isNotBlank()}.joinToString(" ")

    /**
     * Today's morning briefing as it would read right now, for the "Play today's morning briefing now"
     * control. Usage is live (unlike tomorrow's preview, which must not predict it). There is no
     * battery line here any more, so the preview and the live briefing finally say the same things.
     */
    /**
     * v3.23 — the name to show for the voice a briefing will use.
     *
     * The briefing line used to print a raw profile id (`online_male_3`), which reads like a bug and
     * means nothing to anyone. The curated title is the same text the voice screen lists; an emoji
     * prefix is dropped for [speech] because a spoken "person, dark skin tone, man" is not a name.
     * A profile this build does not know falls back to a plain label, never to an id.
     */
    fun voiceLabel(profile: com.universalrp.voice.CuratedNeuralVoiceProfile?, tamil: Boolean, speech: Boolean = false): String {
        val raw = (if (tamil) profile?.titleTa else profile?.titleEn)?.trim().orEmpty()
        val title = if (speech) raw.replace(Regex("[^\\p{L}\\p{N}·/&()\\x20-\\x7E\\u0B80-\\u0BFF]+"), " ").trim() else raw
        return title.ifBlank { if (tamil) "தேர்ந்த HD குரல்" else "Selected HD voice" }
    }

    /**
     * v3.23 — why the evening summary must wait, or null when it may speak.
     *
     * Extracted so the media rule is testable without an AudioManager: something is playing (`media`)
     * is a different answer from the owner's quiet hours, and only the first one is a phone that is
     * busy rather than a phone that should be silent.
     */
    fun eveningGate(enabled: Boolean, masterVoice: Boolean, dailyAllows: Boolean, dueHour: Boolean,
                    saidToday: Boolean, quietHours: Boolean, silentPlace: Boolean, inCall: Boolean,
                    musicActive: Boolean): String? = when {
        !enabled -> "off"
        saidToday -> "said"
        !dueHour -> "hour"
        !masterVoice || !dailyAllows -> "disabled"
        quietHours -> "quiet"
        silentPlace -> "silent_place"
        inCall -> "call"
        // Never talk over the owner's music or video. The next hourly attempt within the window still
        // says the summary; a briefing is not life-safety, so nothing is lost by waiting.
        musicActive -> "media"
        else -> null
    }

    fun morningNow(c:Context,ta:Boolean,priceSpeech:String=""):String =
        morning(c,ta,calendar(c,runCatching{TamilDayPreamble.tamilDayFor(c,System.currentTimeMillis())}.getOrNull()?:LocalDate.now(),ta),false,priceSpeech)

    /**
     * Speaks today's morning briefing on request. The price line is claimed only once the announcer
     * accepted the request, so a blocked or failed play leaves tomorrow's briefing able to say it.
     */
    suspend fun playMorningNow(c:Context,ta:Boolean):Boolean {
        val (speech, items) = runCatching { DailyPricesRepo.briefingSpeech(c, ta, morning = true, claim = false) }
            .getOrDefault("" to emptyList())
        val text = morningNow(c, ta, speech)
        if (text.isBlank()) return false
        val started = Announcer.speakNow(c, text, if (ta) com.universalrp.cleansweep.data.AppLang.TA else com.universalrp.cleansweep.data.AppLang.EN)
        if (started && items.isNotEmpty()) runCatching { DailyPricesRepo.markAnnounced(c, items) }
        return started
    }

    /** The evening summary as it would read right now, without consuming anything. */
    suspend fun eveningNow(c:Context,ta:Boolean):String {
        val headlines = if (on(c,"nightHeadlines")) runCatching { NewsHeadlinesVoiceWatcher.topUnreadForEvening(c, ta) }.getOrDefault(emptyList()) else emptyList()
        val speech = runCatching { DailyPricesRepo.briefingSpeech(c, ta, morning = false).first }.getOrDefault("")
        return evening(c, ta, headlines, speech)
    }

    /**
     * v3.23 — the evening summary.
     *
     * [headlines] are today's top unread stories, included only when the owner switched
     * "Include top 3 unread headlines in evening summary" on (default off, because a summary that
     * talks about news nobody asked to hear is how announcement fatigue starts).
     * [priceSpeech] is the bullion line for changes that crossed the threshold today.
     */
    fun evening(c:Context,ta:Boolean,headlines:List<NewsHeadline> = emptyList(),priceSpeech:String=""):String=buildList<String>{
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
        if(priceSpeech.isNotBlank())add(priceSpeech)
        if(on(c,"nightHeadlines")) headlines.take(3).forEach { item ->
            val spoken = NewsSpeechSanitizer.forSpeech(item.spokenText.ifBlank { NewsSpeechSanitizer.cleanHeadline(item.title, item.source) })
            if (spoken.isNotBlank()) add(if (ta) "$spoken." else "$spoken.")
        }
    }.filter{it.isNotBlank()}.joinToString(" ")

    /**
     * The hourly evening attempt.
     *
     * v3.23 media guard: an active music/video playback is deferred instead of cut into. A briefing is
     * never life-safety, and the next hourly check within the window still says it. `isMusicActive`
     * covers the app's own announcer too, so two briefings can never overlap either.
     */
    suspend fun maybeEvening(c:Context){
        if(!on(c,"evening"))return
        val p=prefs(c);val today=LocalDate.now().toString()
        fun due()=on(c,"evening") && today==LocalDate.now().toString() && LocalTime.now().hour>=p.getInt("hour",20) && p.getString("said",null)!=today
        val musicActive = runCatching { c.getSystemService(android.media.AudioManager::class.java)?.isMusicActive == true }.getOrDefault(false)
        val blocked = eveningGate(
            enabled = on(c, "evening"), masterVoice = Announcer.enabled(c),
            dailyAllows = Announcer.allows(c, Announcer.Event.DAILY), dueHour = due(),
            saidToday = p.getString("said", null) == today,
            quietHours = Announcer.inQuietHours(c), silentPlace = Announcer.inSilentPlace(c),
            inCall = com.universalrp.updates.CallGuard.inCall(c), musicActive = musicActive,
        )
        if (blocked != null) return
        // The evening summary follows the NEWS language (which may differ from the app language),
        // exactly like the morning briefing and the news voice: v3.23 alignment fix.
        val tamil = NewsPreferences.tamil(c)
        val (priceTa, priceItemsTa) = DailyPricesRepo.briefingSpeech(c, true, morning = false)
        val (priceEn, _) = DailyPricesRepo.briefingSpeech(c, false, morning = false)
        val headlines = if (on(c, "nightHeadlines")) runCatching { NewsHeadlinesVoiceWatcher.topUnreadForEvening(c, tamil) }.getOrDefault(emptyList()) else emptyList()
        val en=evening(c,false,headlines,priceEn);val ta=evening(c,true,headlines,priceTa)
        if (en.isBlank() && ta.isBlank()) return
        val said = Announcer.speakAndWait(c,en,ta,Announcer.Event.DAILY,requestKey="night:$today",stillRelevant={due()},onStarted={p.edit().putString("said",today).apply()})
        if (said) {
            if (priceItemsTa.isNotEmpty()) DailyPricesRepo.markAnnounced(c, priceItemsTa)
            if (headlines.isNotEmpty()) runCatching { NewsHeadlinesVoiceWatcher.consumeEveningHeadlines(c, headlines, tamil) }
        }
    }
}
