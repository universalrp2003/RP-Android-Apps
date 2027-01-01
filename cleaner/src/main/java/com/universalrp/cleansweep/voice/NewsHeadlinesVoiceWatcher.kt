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
    // v3.23 — today's already-read batch, kept so "Replay today's read news" has something to replay.
    private const val KEY_READ_DAY_TA = "news_read_day_ta"
    private const val KEY_READ_ITEMS_TA = "news_read_items_ta"
    private const val KEY_READ_DAY_EN = "news_read_day_en"
    private const val KEY_READ_ITEMS_EN = "news_read_items_en"
    // v3.23 — opt-in (default OFF): automatic bulletins only when earphones/Bluetooth are connected.
    private const val KEY_HEADPHONES_ONLY = "news_voice_headphones_only"
    private const val MAX_READ_BATCH = 24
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

    /**
     * v3.23 — "Auto-news only on earphones / Bluetooth", default OFF.
     *
     * When ON, an automatic bulletin waits for a wired, USB or Bluetooth audio output instead of
     * coming out of the speaker where other people hear it. A manual tap is always allowed: the
     * owner asked for the news, so the guard exists for unrequested playback only.
     */
    fun headphonesOnly(context: Context): Boolean =
        prefs(context).getBoolean(KEY_HEADPHONES_ONLY, false)

    fun setHeadphonesOnly(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_HEADPHONES_ONLY, enabled).apply()
        syncSchedule(context)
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

    // --------------------------------------------------------------------------- read batch

    /**
     * v3.23 — remembers the stories today's bulletins actually read, per language.
     *
     * A manual "Read today's news" that finds nothing new used to answer with a count of zero and
     * nothing else, even though the same stories were read an hour ago. Storing the exact batch makes
     * "Replay today's read news" possible. Only the headline fields the bulletin needs are kept —
     * title, summary, category, source and link — never anything the user typed or listened to.
     */
    @Synchronized
    internal fun recordReadBatch(context: Context, headlines: List<NewsHeadline>, tamil: Boolean, nowMs: Long = clockMs()) {
        if (headlines.isEmpty()) return
        val p = prefs(context)
        val dayKey = if (tamil) KEY_READ_DAY_TA else KEY_READ_DAY_EN
        val itemsKey = if (tamil) KEY_READ_ITEMS_TA else KEY_READ_ITEMS_EN
        val scope = dayScope(nowMs, ZoneId.systemDefault())
        val stored = if (p.getString(dayKey, null) == scope) decodeReadBatch(p.getString(itemsKey, null)) else emptyList()
        val merged = (stored + headlines).distinctBy { it.key }.takeLast(MAX_READ_BATCH)
        p.edit().putString(dayKey, scope).putString(itemsKey, encodeReadBatch(merged)).commit()
    }

    /** Stories already read today, oldest first. Empty after midnight or when nothing finished. */
    @Synchronized
    fun readBatchToday(context: Context, tamil: Boolean, nowMs: Long = clockMs()): List<NewsHeadline> {
        val p = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val dayKey = if (tamil) KEY_READ_DAY_TA else KEY_READ_DAY_EN
        val itemsKey = if (tamil) KEY_READ_ITEMS_TA else KEY_READ_ITEMS_EN
        if (p.getString(dayKey, null) != dayScope(nowMs, ZoneId.systemDefault())) return emptyList()
        return decodeReadBatch(p.getString(itemsKey, null))
    }

    fun canReplayToday(context: Context, tamil: Boolean = com.universalrp.cleansweep.data.NewsPreferences.tamil(context),
                       nowMs: Long = clockMs()): Boolean = readBatchToday(context, tamil, nowMs).isNotEmpty()

    private fun encodeReadBatch(items: List<NewsHeadline>): String = JSONArray().apply {
        items.forEach { item -> put(JSONObject().put("cat", item.category).put("title", item.title)
            .put("src", item.source).put("published", item.publishedAtMs).put("link", item.link)
            .put("description", item.description).put("spoken", item.spokenText).put("translated", item.translated)) }
    }.toString()

    private fun decodeReadBatch(raw: String?): List<NewsHeadline> = runCatching {
        val array = JSONArray(raw ?: "[]")
        (0 until minOf(array.length(), MAX_READ_BATCH)).mapNotNull { index ->
            val item = array.optJSONObject(index) ?: return@mapNotNull null
            val title = item.optString("title")
            val time = item.optLong("published", 0L)
            if (title.isBlank() || time <= 0L) null else NewsHeadline(
                category = item.optString("cat"), title = title, source = item.optString("src"),
                publishedAtMs = time, link = item.optString("link"), description = item.optString("description"),
                spokenText = item.optString("spoken"), translated = item.optBoolean("translated"),
            )
        }
    }.getOrDefault(emptyList())

    /**
     * v3.23 — replays the stories that were read earlier today, ignoring the "already announced"
     * filter (that is the whole point). Returns the number of stories queued, `0` when nothing was
     * read today, and `-1` when the HD voice could not finish the read.
     */
    suspend fun replayTodayHeadlines(context: Context): Int = withContext(Dispatchers.IO) {
        withManualRead { replayManual(context) }
    }

    private suspend fun replayManual(context: Context): Int {
        val app = context.applicationContext
        val tamil = com.universalrp.cleansweep.data.NewsPreferences.tamil(app)
        val lang = if (tamil) AppLang.TA else AppLang.EN
        val batch = readBatchToday(app, tamil)
        if (batch.isEmpty()) return 0
        val script = NewsSpeechSanitizer.buildBulletinSpeech(batch, tamil = tamil)
        if (script.isBlank()) return 0
        return if (playBatch(app, batch, lang, manual = true, replay = true)) batch.size else -1
    }

    /**
     * v3.23 — "Skip next" for the compact playback controls. Jumps the running bulletin to the first
     * clip of the following story; when the current story is the last one, the read stops instead.
     */
    fun skipNextStory(): Boolean {
        val target = NewsPlaybackProgress.nextStoryClip()
        if (target < 0) { Announcer.stop(); return false }
        NewsPlaybackProgress.jumpedTo(target)
        Announcer.skipNewsForwardTo(target)
        return true
    }

    fun isReadingNow(): Boolean = NewsPlaybackProgress.state.value.reading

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

    /**
     * v3.23 — the evening summary's optional "top 3 unread headlines". Reads today's already-fetched
     * pool (no forced refresh: the summary is not a reason to spend data on new sockets) and runs the
     * same balanced selection the spoken bulletin uses, so an evening headline is a story this app
     * would have been willing to read at all.
     */
    suspend fun topUnreadForEvening(context: Context, tamil: Boolean, limit: Int = 3): List<NewsHeadline> = withContext(Dispatchers.IO) {
        val app = context.applicationContext
        val snapshot = TamilInfoStripRepo.getItemsForLanguage(app, forceRefresh = false, tamil = tamil)
        prepareBalancedBatch(app, snapshot.items, tamil).take(limit)
    }

    /**
     * Records the stories the evening summary actually spoke. They were heard, so the next bulletin
     * must not read them again — and they belong in today's replayable batch.
     */
    fun consumeEveningHeadlines(context: Context, headlines: List<NewsHeadline>, tamil: Boolean) {
        if (headlines.isEmpty()) return
        markHeadlinesAnnounced(context, headlines, tamil, clockMs(), completeBulletin = false)
        recordReadBatch(context, headlines, tamil)
    }

    private suspend fun prepareBalancedBatch(context: Context, items: List<NewsHeadline>, tamil: Boolean): List<NewsHeadline> {
        val now = System.currentTimeMillis()
        val prepared = NewsBulletinPipeline.prepare(context, items, tamil,
            announcedKeysToday(context, tamil, now), recentEvents(context, now).map { it.first }, prefs(context).getInt(KEY_ROTATION, 0))
        val readyAt = System.currentTimeMillis()
        return prepared.filter { NewsPolicy.isToday(it.publishedAtMs, readyAt, ZoneId.systemDefault()) }
    }

    /**
     * v3.23 — the earphones/Bluetooth rule on its own, so it is testable without an AudioManager:
     * a guarded automatic bulletin waits unless a personal audio output is connected. A manual read
     * never calls this, which is what keeps "tap and it reads" true.
     */
    fun headphonesGuard(headphonesOnly: Boolean, headphonesConnected: Boolean): String? =
        if (headphonesOnly && !headphonesConnected) "headphones" else null

    fun automaticBlockReason(context: Context, checkMedia: Boolean = true): String? {
        val app = context.applicationContext
        if (!Announcer.enabled(app) || !isEnabled(app)) return "disabled"
        if (CallGuard.inCall(app)) return "call"
        if (manualReads.get() > 0) return "manual_busy"
        if (app.getSystemService(PowerManager::class.java)?.isInteractive == true) return "screen_on"
        if (checkMedia && app.getSystemService(AudioManager::class.java)?.isMusicActive == true) return "media"
        // v3.23 — the earphones/Bluetooth guard. Checked after "media" so a call or music still
        // reports the reason the owner can act on first.
        headphonesGuard(headphonesOnly(app), com.universalrp.cleansweep.data.AudioOutputPolicy.headphonesConnected(app))?.let { return it }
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
        // v3.23 — the earliest-hour chips apply to the automatic read as well, not only to the schedule.
        if (now < TamilDayPreamble.firstNewsAt(place, place.localDateOf(now), Briefings.morningEarliestHour(app))) return blocked("sunrise")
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
        // The card offers "Replay today's read news" as its own action when nothing new is left.
        if (batch.isEmpty()) return 0 // the UI offers "Replay today's read news" via canReplayToday()
        val newsScript = NewsSpeechSanitizer.buildBulletinSpeech(batch, tamil = tamil)
        val script = prependWeatherSafetyLead(app, newsScript, tamil)
        if (script.isBlank()) return 0
        val spoken = playBatch(app, batch, lang, manual = true)
        if (!spoken) return -1
        return batch.size
    }

    /** [replay] = true reads today's already-read batch again: no day preamble, no new disaster reservation. */
    private suspend fun playBatch(app: Context, batch: List<NewsHeadline>, lang: AppLang, manual: Boolean = false,
                                  replay: Boolean = false): Boolean = withContext(Dispatchers.IO) {
        val fingerprint=com.universalrp.cleansweep.data.NewsPreferences.fingerprint(app)
        if(batch.any {it.preferenceFingerprint.isNotEmpty() && it.preferenceFingerprint!=fingerprint}) return@withContext false
        val tamil = lang == AppLang.TA
        // A replay is headlines only. The day's calendar line was spent on the read that first spoke
        // it, and re-reserving a disaster draft here would consume an alert the user did not ask for.
        val leadInfo = if (replay) BulletinLead("", null, emptyList()) else bulletinLeadAndDayPreamble(app, tamil)
        val lead = leadInfo.text
        val preambleDate = leadInfo.day
        if (batch.isEmpty()) return@withContext false
        val updates = com.universalrp.cleansweep.data.NewsDisasterUpdates
        val draft = if (replay) null else updates.prepare(app)?.let { updates.reserve(app, it.events, it.origin, System.currentTimeMillis(), it.fingerprint) }
        var completed = false
        try {
            val plan = NewsPlaybackPlan.build(batch, tamil, lead) +
                draft?.text(tamil)?.let { text -> NewsSpeechSanitizer.splitForHd(NewsSpeechSanitizer.forSpeech(text)).map { NewsPlaybackPlan.Part(it) } }.orEmpty()
            if (plan.isEmpty()) return@withContext false
            // v3.23 - the News card's Stop / Skip next / Open article controls follow this session state.
            NewsPlaybackProgress.start(plan, batch, manual)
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
                    NewsPlaybackProgress.clipCompleted(part)
                    plan.getOrNull(part)?.completedHeadline?.let { index ->
                        val item = batch[index]
                        if (NewsPolicy.isToday(item.publishedAtMs, now, ZoneId.systemDefault())) {
                            markHeadlinesAnnounced(app, listOf(item), tamil, now, completeBulletin = false)
                            // Remembered story by story, so an interrupted read can still be replayed.
                            recordReadBatch(app, listOf(item), tamil, now)
                        }
                    }
                },
            )
            completed = spoken
            if (spoken) markHeadlinesAnnounced(app, batch, tamil)
            // Same success condition as headline consumption: the day's calendar line is spent only once
            // it has actually been heard, so a cancelled or failed read leaves it pending for the next
            // bulletin instead of silently losing today's date.
            if (spoken) preambleDate?.let { TamilDayPreamble.markOpened(app, it) }
            if (spoken) recordReadBatch(app, batch, tamil)
            // Claimed only now: a read that never completed must leave the price change pending.
            if (spoken && leadInfo.priceItems.isNotEmpty()) runCatching {
                com.universalrp.cleansweep.data.DailyPricesRepo.markAnnounced(app, leadInfo.priceItems)
            }
            spoken
        } finally {
            NewsPlaybackProgress.finish()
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
    /**
     * What to say before today's headlines, plus what that text consumed: the day's calendar line and
     * any price changes that were folded in.
     */
    internal data class BulletinLead(val text: String, val day: java.time.LocalDate?, val priceItems: List<com.universalrp.cleansweep.data.DailyPricesPolicy.Item>)

    private fun bulletinLeadAndDayPreamble(context: Context, tamil: Boolean): BulletinLead {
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
        // v3.23 — a significant fuel or market change is part of the morning briefing. It is read even
        // when the day's calendar line was already spent, because the price is what the owner wants to
        // hear; the dedupe record keeps it to once a day per published number.
        val (priceText, priceItems) = runCatching {
            com.universalrp.cleansweep.data.DailyPricesRepo.briefingSpeech(context, tamil, morning = true)
        }.getOrDefault("" to emptyList())
        return BulletinLead(listOf(leadText, opening, priceText).filter { it.isNotBlank() }.joinToString(" ").trim(),
            today.takeIf { dayText.isNotBlank() }, priceItems)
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
