package com.universalrp.cleansweep.voice

import android.content.Context
import android.media.AudioManager
import android.os.PowerManager
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.universalrp.cleansweep.data.BalancedNewsPolicy
import com.universalrp.cleansweep.data.AppLang
import com.universalrp.cleansweep.data.Lang
import com.universalrp.cleansweep.data.NewsHeadline
import com.universalrp.cleansweep.data.NewsPolicy
import com.universalrp.cleansweep.data.NewsSpeechSanitizer
import com.universalrp.cleansweep.data.TamilInfoStripRepo
import com.universalrp.cleansweep.data.TamilDayPreamble
import com.universalrp.cleansweep.data.WeatherAlertStore
import com.universalrp.updates.CallGuard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.ZoneId
import java.util.concurrent.TimeUnit

/**
 * Smart non-irritating News Headlines Voice Announcer (`Live Guard v2.64`):
 *
 *  - Controlled explicitly by user switch (`OFF / ON`) + selectable interval (`30m / 1h / 2h / 3h`, default `2h`).
 *  - Automatic background announcements fire ONLY when ALL 6 safety conditions hold:
 *      1. Master Voice ON + News Voice ON
 *      2. Outside Night Quiet Window (`10 PM – 6 AM`) AND outside user's Quiet Hours
 *      3. Phone Screen is **OFF** (`!PowerManager.isInteractive`) — never disturbs active phone use!
 *      4. Not in a phone/VoIP call (`!CallGuard.inCall`)
 *      5. No music / video / media playing (`!AudioManager.isMusicActive`)
 *      6. Selected period elapsed AND at least 1 clean unannounced headline published today!
 *  - Never repeats an already-announced headline on the same local day.
 *  - Also supports instant manual **"Read Today's News"** + **"Stop"** from Home / Headlines dialog!
 */
object NewsHeadlinesVoiceWatcher {

    private val checkpointScope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + Dispatchers.IO)
    private val manualReads = java.util.concurrent.atomic.AtomicInteger(0)
    /** Wall-clock seam: production reads the real clock; tests pin a fixed instant
     *  so scheduling assertions do not depend on the hour the suite runs at. */
    @Volatile
    internal var clockMs: () -> Long = System::currentTimeMillis
    internal suspend fun <T> withManualRead(block: suspend () -> T): T {
        manualReads.incrementAndGet()
        return try { block() } finally { manualReads.decrementAndGet() }
    }

    private const val PREFS = "cleansweep_news_voice"
    private const val KEY_INTERVAL_MIN = "news_voice_interval_minutes"
    private const val KEY_V265_DEFAULT_3H_APPLIED = "news_voice_v265_default_3h_on"
    private const val KEY_LAST_AUDIBLE_MS = "news_voice_last_audible_ms"
    private const val KEY_LAST_AUTO_SPOKEN_MS = "news_voice_last_auto_ms"
    private const val KEY_SPOKEN_DAY_TA = "news_spoken_day_ta"
    private const val KEY_SPOKEN_KEYS_TA = "news_spoken_keys_ta"
    private const val KEY_SPOKEN_DAY_EN = "news_spoken_day_en"
    private const val KEY_SPOKEN_KEYS_EN = "news_spoken_keys_en"
    private const val UNIQUE_WORK = "liveguard_news_voice_periodic"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /**
     * Enables the news announcer once for the screenshot-matching first-run default. A saved
     * interval always wins, so an update never overwrites a user's 30m/1h/2h/3h choice.
     */
    fun ensureDefaultOnTwoHours(context: Context) {
        val app = context.applicationContext
        val p = prefs(app)
        if (!p.getBoolean(KEY_V265_DEFAULT_3H_APPLIED, false)) {
            val savedInterval = p.getInt(
                KEY_INTERVAL_MIN,
                NewsSpeechSanitizer.DEFAULT_INTERVAL_MINUTES,
            )
            p.edit()
                .putBoolean(KEY_V265_DEFAULT_3H_APPLIED, true)
                .putInt(KEY_INTERVAL_MIN, NewsSpeechSanitizer.normalizeIntervalMinutes(savedInterval))
                .apply()
            Announcer.setAllows(app, Announcer.Event.NEWS_HEADLINES, true)
        }
        runCatching { syncSchedule(app) }
    }

    fun isEnabled(context: Context): Boolean =
        Announcer.allows(context, Announcer.Event.NEWS_HEADLINES)

    fun setEnabled(context: Context, enabled: Boolean) {
        Announcer.setAllows(context, Announcer.Event.NEWS_HEADLINES, enabled)
        syncSchedule(context)
    }

    fun intervalMinutes(context: Context): Int =
        NewsSpeechSanitizer.normalizeIntervalMinutes(
            prefs(context).getInt(KEY_INTERVAL_MIN, NewsSpeechSanitizer.DEFAULT_INTERVAL_MINUTES),
        )

    fun setIntervalMinutes(context: Context, minutes: Int) {
        val norm = NewsSpeechSanitizer.normalizeIntervalMinutes(minutes)
        prefs(context).edit().putInt(KEY_INTERVAL_MIN, norm).apply()
        syncSchedule(context, intervalChanged = true)
    }

    fun lastSuccessful(context: Context): Long = prefs(context).getLong(KEY_LAST_AUTO_SPOKEN_MS, 0L)

    fun dueAt(context: Context, now: Long = clockMs()): Long =
        NewsTimingPolicy.dueAt(activityAnchor(context, now), intervalMinutes(context), now)

    internal fun lastAudible(context: Context): Long = prefs(context).getLong(KEY_LAST_AUDIBLE_MS, 0L)

    internal fun activityAnchor(context: Context, now: Long = clockMs()): Long =
        NewsTimingPolicy.activityAnchor(lastSuccessful(context), prefs(context).getLong(KEY_LAST_AUDIBLE_MS, 0L), now)

    /** Actual audio activity, NOT success or headline consumption. Durable across process death. */
    internal fun recordAudibleActivity(context: Context, nowMs: Long = clockMs()) {
        // Announcer's onStarted callback runs on main. Never commit or wait for the
        // story-history monitor there. A late start checkpoint must not roll time back.
        if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) {
            checkpointScope.launch { persistAudibleActivity(context.applicationContext, nowMs) }
        } else persistAudibleActivity(context, nowMs)
    }

    @Synchronized
    private fun persistAudibleActivity(context: Context, nowMs: Long) {
        val p = prefs(context)
        p.edit().putLong(KEY_LAST_AUDIBLE_MS, maxOf(p.getLong(KEY_LAST_AUDIBLE_MS, 0L), nowMs)).commit()
        NewsAutoSchedule.playbackProgress(context)
    }

    fun syncSchedule(context: Context, intervalChanged: Boolean = false) {
        val app = context.applicationContext
        val wm = WorkManager.getInstance(app)
        NewsAutoSchedule.sync(app, intervalChanged)
        if (!isEnabled(app) || !Announcer.enabled(app)) {
            wm.cancelUniqueWork(UNIQUE_WORK)
            return
        }
        // Recovery only. The selected interval is enforced by the completed-playback deadline.
        val req = PeriodicWorkRequestBuilder<NewsHeadlinesVoiceWorker>(15, TimeUnit.MINUTES).build()
        wm.enqueueUniquePeriodicWork(UNIQUE_WORK, ExistingPeriodicWorkPolicy.UPDATE, req)
    }

    private fun dayScope(nowMs: Long, zone: ZoneId): String =
        zone.id + "|" + Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate()

    // Read-only snapshot: UI status must never wait behind a durable story-history commit.
    fun announcedKeysToday(context: Context, tamil: Boolean, nowMs: Long = clockMs()): Set<String> {
        val p = prefs(context)
        val dayKey = if (tamil) KEY_SPOKEN_DAY_TA else KEY_SPOKEN_DAY_EN
        val setKey = if (tamil) KEY_SPOKEN_KEYS_TA else KEY_SPOKEN_KEYS_EN
        val scope = dayScope(nowMs, ZoneId.systemDefault())
        if (p.getString(dayKey, null) != scope) return emptySet()
        return p.getStringSet(setKey, emptySet()).orEmpty().toSet()
    }

    // Old deduplication keys cannot be converted reliably into a story count. Keep them
    // intact and count newly completed stories separately from the update onward.
    internal fun completedStoriesToday(context: Context, tamil: Boolean, nowMs: Long = clockMs()): Int {
        val p = prefs(context)
        val suffix = if (tamil) "ta" else "en"
        if (p.getString("news_story_count_day_$suffix", null) != dayScope(nowMs, ZoneId.systemDefault())) return 0
        return p.getStringSet("news_story_count_keys_$suffix", emptySet()).orEmpty().size
    }

    @Synchronized
    internal fun markHeadlinesAnnounced(context: Context, headlines: List<NewsHeadline>, tamil: Boolean, nowMs: Long = clockMs(), completeBulletin: Boolean = true) {
        if (headlines.isEmpty()) return
        val p = prefs(context)
        val dayKey = if (tamil) KEY_SPOKEN_DAY_TA else KEY_SPOKEN_DAY_EN
        val setKey = if (tamil) KEY_SPOKEN_KEYS_TA else KEY_SPOKEN_KEYS_EN
        val scope = dayScope(nowMs, ZoneId.systemDefault())
        val existing = announcedKeysToday(context, tamil, nowMs)
        val suffix = if (tamil) "ta" else "en"
        val countDayKey = "news_story_count_day_$suffix"
        val countKeysKey = "news_story_count_keys_$suffix"
        val countKeys = if (p.getString(countDayKey, null) == scope)
            p.getStringSet(countKeysKey, emptySet()).orEmpty().toMutableSet() else mutableSetOf()
        val seen = existing.toMutableSet()
        headlines.forEach { item ->
            val keys = listOf(item.key, NewsPolicy.titleKey(item.title)).filter { it.isNotBlank() }
            if (keys.isNotEmpty() && keys.none { it in seen }) countKeys.add(keys.first())
            seen.addAll(keys)
        }
        val updated = (existing.toList() + headlines.flatMap { listOf(it.key, NewsPolicy.titleKey(it.title)) })
            .filter { it.isNotBlank() }
            .distinct()
            .takeLast(1024)
            .toSet()
        val history = (recentEvents(context, nowMs) + headlines.filter { it.key !in existing }.flatMap { item -> listOf(item.title to nowMs) + if (item.spokenText.isNotBlank()) listOf(item.spokenText to nowMs) else emptyList() }).takeLast(240)
        val encoded = JSONArray().apply {
            history.forEach { (title, time) -> put(JSONObject().put("title", title).put("time", time)) }
        }.toString()
        val rotation = p.getInt(KEY_ROTATION, 0)
        val editor = p.edit()
            .putString(KEY_RECENT_EVENTS, encoded)
            .putString(dayKey, scope)
            .putStringSet(setKey, updated)
            .putString(countDayKey, scope)
            .putStringSet(countKeysKey, countKeys)
        if (completeBulletin) editor
            .putInt(KEY_ROTATION, if (rotation == Int.MAX_VALUE) 0 else rotation + 1)
            .putLong(KEY_LAST_AUTO_SPOKEN_MS, nowMs)
        editor.commit()
        NewsAutoSchedule.playbackProgress(context)

    }

    private const val KEY_RECENT_EVENTS = "news_recent_events_v1"
    private const val KEY_ROTATION = "news_successful_bulletins_v1"
    private const val HISTORY_MS = 7 * 24 * 60 * 60_000L

    private fun recentEvents(context: Context, nowMs: Long): List<Pair<String, Long>> = runCatching {
        val rows = JSONArray(prefs(context).getString(KEY_RECENT_EVENTS, "[]"))
        (0 until minOf(rows.length(), 240)).mapNotNull { index ->
            val row = rows.optJSONObject(index) ?: return@mapNotNull null
            val time = row.optLong("time")
            val title = row.optString("title")
            if (title.isNotBlank() && time <= nowMs && nowMs - time < HISTORY_MS) title to time else null
        }
    }.getOrDefault(emptyList())

    private suspend fun prepareBalancedBatch(context: Context, items: List<NewsHeadline>, tamil: Boolean): List<NewsHeadline> {
        val now = System.currentTimeMillis()
        val prepared = NewsBulletinPipeline.prepare(context, items, tamil,
            announcedKeysToday(context, tamil, now), recentEvents(context, now).map { it.first }, prefs(context).getInt(KEY_ROTATION, 0))
        val readyAt = System.currentTimeMillis()
        return prepared.filter { NewsPolicy.isToday(it.publishedAtMs, readyAt, ZoneId.systemDefault()) }
    }

    fun automaticBlockReason(context: Context, checkMedia: Boolean = true): String? {
        val app = context.applicationContext
        if (!Announcer.enabled(app) || !isEnabled(app)) return "disabled"
        if (CallGuard.inCall(app)) return "call"
        if (manualReads.get() > 0) return "manual_busy"
        if (app.getSystemService(PowerManager::class.java)?.isInteractive == true) return "screen_on"
        if (checkMedia && app.getSystemService(AudioManager::class.java)?.isMusicActive == true) return "media"
        val localHour = Instant.ofEpochMilli(clockMs()).atZone(ZoneId.systemDefault()).hour
        if (NewsSpeechSanitizer.isNightNewsQuietHour(localHour) || Announcer.inQuietHours(app) || Announcer.inSilentPlace(app)) return "quiet"
        return null
    }

    /**
     * Automatic background entry point (called both on periodic WorkManager tick and 15s after Screen OFF).
     */
    suspend fun maybeAutoAnnounceInBackground(context: Context): Boolean {
        val app = context.applicationContext
        fun blocked(reason: String): Boolean { if (reason!="interval") DayJournal.skipped(app,"NEWS_HEADLINES",reason); NewsAutoSchedule.result(app, reason); return false }
        val now = clockMs()
        val place = TamilDayPreamble.placeFor(app)
        if (now < TamilDayPreamble.firstNewsAt(place, place.localDateOf(now))) return blocked("sunrise")
        automaticBlockReason(app)?.let { return blocked(it) }
        if (dueAt(app, now) > now) return blocked("interval")
        if (!com.universalrp.voice.SharedNeuralVoiceEngine.hasInternet(app)) return blocked("offline")
        NewsAutoSchedule.result(app, "fetching")

        val lang = if(com.universalrp.cleansweep.data.NewsPreferences.tamil(app)) AppLang.TA else AppLang.EN
        val tamil = com.universalrp.cleansweep.data.NewsPreferences.tamil(app)
        val snapshot = TamilInfoStripRepo.getItemsForLanguage(app, forceRefresh = false, tamil = tamil)
        automaticBlockReason(app)?.let { return blocked(it) }
        if (snapshot.items.isEmpty() && snapshot.outcome == TamilInfoStripRepo.Outcome.FEEDS_UNAVAILABLE) return blocked("feeds_unavailable")
        if (snapshot.items.isEmpty() && snapshot.outcome == TamilInfoStripRepo.Outcome.OFFLINE) return blocked("offline")
        NewsAutoSchedule.result(app, "selecting")

        val freshBatch = prepareBalancedBatch(app, snapshot.items, tamil)
        if (freshBatch.isEmpty()) return blocked("no_new_items")
        automaticBlockReason(app)?.let { return blocked(it) }

        val newsScript = NewsSpeechSanitizer.buildBulletinSpeech(freshBatch, tamil = tamil)
        val script = prependWeatherSafetyLead(app, newsScript, tamil)
        if (script.isBlank()) return blocked("no_new_items")
        NewsAutoSchedule.result(app, "preparing")

        val spoken = playBatch(app, freshBatch, lang)
        NewsAutoSchedule.result(app, if (spoken) "completed" else
            if (activityAnchor(app) >= now) "partial" else "retry")
        return spoken
    }

    /**
     * Manual user-requested news bulletin readout ("Read Today's News" button).
     *
     * Returns the number of headlines actually spoken, `0` when no clean headline from today
     * is available, and `-1` when headlines exist but the HD voice could not finish the read.
     * A failed/interrupted read retains only fully completed story checkpoints. Unfinished
     * stories remain eligible; preparation alone never consumes any news.
     */
    suspend fun readTodaysHeadlinesManually(context: Context): Int = withContext(Dispatchers.IO) {
        withManualRead { readManual(context) }
    }

    private suspend fun readManual(context: Context): Int {
        val app = context.applicationContext
        val lang = if(com.universalrp.cleansweep.data.NewsPreferences.tamil(app)) AppLang.TA else AppLang.EN
        val tamil = com.universalrp.cleansweep.data.NewsPreferences.tamil(app)
        val snapshot = TamilInfoStripRepo.getItemsForLanguage(app, forceRefresh = true, tamil = tamil)
        val batch = prepareBalancedBatch(app, snapshot.items, tamil)
        // A repeated manual tap is not permission to replay already-read or recycled stories.
        if (batch.isEmpty()) return 0
        val newsScript = NewsSpeechSanitizer.buildBulletinSpeech(batch, tamil = tamil)
        val script = prependWeatherSafetyLead(app, newsScript, tamil)
        if (script.isBlank()) return 0
        val spoken = playBatch(app, batch, lang, manual = true)
        if (!spoken) return -1
        return batch.size
    }

    private suspend fun playBatch(app: Context, batch: List<NewsHeadline>, lang: AppLang, manual: Boolean = false): Boolean = withContext(Dispatchers.IO) {
        val fingerprint=com.universalrp.cleansweep.data.NewsPreferences.fingerprint(app)
        if(batch.any {it.preferenceFingerprint.isNotEmpty() && it.preferenceFingerprint!=fingerprint}) return@withContext false
        val tamil = lang == AppLang.TA
        val (lead, preambleDate) = bulletinLeadAndDayPreamble(app, tamil)
        if (batch.isEmpty()) return@withContext false
        val updates = com.universalrp.cleansweep.data.NewsDisasterUpdates
        val draft = updates.prepare(app)?.let { updates.reserve(app, it.events, it.origin, System.currentTimeMillis(), it.fingerprint) }
        var completed = false
        try {
            val plan = NewsPlaybackPlan.build(batch, tamil, lead) +
                draft?.text(tamil)?.let { text -> NewsSpeechSanitizer.splitForHd(NewsSpeechSanitizer.forSpeech(text)).map { NewsPlaybackPlan.Part(it) } }.orEmpty()
            if (plan.isEmpty()) return@withContext false
            val spoken = Announcer.speakNewsBulletinAndWait(
                context = app, text = plan.joinToString(" ") { it.text }, language = lang, manual = manual,
                newsParts = plan.map { it.text },
                originals = plan.map { it.original },
                preferenceFingerprint = fingerprint,
                stillRelevant = draft?.let { { updates.relevant(app, it) } },
                onStarted = { recordAudibleActivity(app) },
                onPartCompleted = { part ->
                    val now = System.currentTimeMillis()
                    recordAudibleActivity(app, now)
                    plan.getOrNull(part)?.completedHeadline?.let { index ->
                        val item = batch[index]
                        if (NewsPolicy.isToday(item.publishedAtMs, now, ZoneId.systemDefault()))
                            markHeadlinesAnnounced(app, listOf(item), tamil, now, completeBulletin = false)
                    }
                },
            )
            completed = spoken
            if (spoken) markHeadlinesAnnounced(app, batch, tamil)
            // Same success condition as headline consumption: the day's calendar line is spent only once
            // it has actually been heard, so a cancelled or failed read leaves it pending for the next
            // bulletin instead of silently losing today's date.
            if (spoken) preambleDate?.let { TamilDayPreamble.markOpened(app, it) }
            spoken
        } finally {
            if (draft != null) updates.finish(app, draft, completed)
        }
    }

    /**
     * Folds an active Very Heavy Rain / Cyclone warning for the user's location into the FRONT of the
     * news bulletin (bilingual), so the spoken announcement leads with life-safety info. Returns the
     * original [newsScript] unchanged when no severe weather is active or there is nothing to read.
     *
     * Side-effect free on purpose: two callers use this only to decide whether a bulletin would be
     * blank, and those calls must not consume anything the speaking path still needs.
     */
    private fun prependWeatherSafetyLead(context: Context, newsScript: String, tamil: Boolean): String {
        val lead = runCatching { WeatherAlertStore.readSafetyLeadSpeech(context) }.getOrNull() ?: return newsScript
        val leadText = (if (tamil) lead.second else lead.first).trim()
        if (leadText.isBlank()) return newsScript
        return (leadText + " " + newsScript).trim()
    }

    /**
     * What goes in front of the day's headlines in the audio that actually plays: the life-safety lead
     * first, then the Tamil calendar line, then the headlines.
     *
     * The calendar line is spoken on the FIRST bulletin of the calendar day only (the owner asked for it
     * "every day at first news announcement time", not before every read). This only *peeks* it and hands
     * the date back; `playBatch` commits it after the audio completes. The two callers that merely test
     * for blankness keep using the side-effect-free helper above, otherwise the day's single line would
     * be spent on a check that never says anything out loud.
     */
    private fun bulletinLeadAndDayPreamble(context: Context, tamil: Boolean): Pair<String, java.time.LocalDate?> {
        // The Tamil day, not the civil date, and nothing at all before sunrise. The owner asked for the
        // straightforward version on 10 December 2026: "dont announce date and other details if news
        // announced before sunrise, just announce date etc details after sunrise news announcement so all
        // will be accurate". So a pre-dawn bulletin reads the headlines only, the day's line is not spent,
        // and the first bulletin after sunrise carries the date, paksha and the sunrise/sunset times.
        val nowMs = System.currentTimeMillis()
        val today = runCatching { TamilDayPreamble.tamilDayFor(context, nowMs) }.getOrNull()
        val preamble = today?.let {
            runCatching { TamilDayPreamble.pendingOpeningNow(context, nowMs, tamil) }.getOrNull()
        }
        val dayText = preamble?.let {
            (if (tamil) TamilDayPreamble.forTamilSpeech(TamilDayPreamble.placeFor(context), requireNotNull(today), it.second) else it.first).trim()
        }.orEmpty()
        val lead = runCatching { WeatherAlertStore.readSafetyLeadSpeech(context) }.getOrNull()
        val leadText = lead?.let { (if (tamil) it.second else it.first).trim() }.orEmpty()
        // The date is handed back only when its line is in the text, so the caller can spend it on
        // success and leave tomorrow's first bulletin untouched if this one never got spoken.
        val opening = if (dayText.isBlank()) "" else Briefings.morning(context, tamil, dayText)
        return listOf(leadText, opening).filter { it.isNotBlank() }.joinToString(" ").trim() to
            today.takeIf { dayText.isNotBlank() }
    }
}

class NewsHeadlinesVoiceWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val ctx = applicationContext
        Lang.set(Lang.languageIn(ctx))
        return try {
            NewsAutoSchedule.requestDueCheck(ctx)
            Result.success()
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            Result.retry()
        }
    }
}
