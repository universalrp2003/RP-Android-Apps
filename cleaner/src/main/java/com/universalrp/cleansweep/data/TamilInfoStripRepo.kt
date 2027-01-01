package com.universalrp.cleansweep.data

import android.content.Context
import android.content.SharedPreferences
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.universalrp.cleansweep.BuildConfig
import com.universalrp.weather.WeatherPlaceCandidate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.ZoneId

/** Today's real dated headlines in Tamil OR English matching the user's selected app language; zero fake/static filler. */
object TamilInfoStripRepo {
    enum class Outcome { READY, NO_TODAY_NEWS, OFFLINE, FEEDS_UNAVAILABLE }
    data class Snapshot(val items: List<NewsHeadline>, val shown: Set<String>, val outcome: Outcome, val checkedAtMs: Long?)
    private const val PREFS = "cleansweep_info_strip"
    private const val ITEMS = "dated_headlines_v2"
    private const val LAST_ATTEMPT = "today_fetch_attempt"
    private const val FETCH_DAY = "today_fetch_day"
    private const val SHOWN = "today_shown_titles"
    private const val SHOWN_DAY = "shown_local_day"
    private const val LAST_OUTCOME = "today_outcome"

    /** v3.23: one compact `url -> "failures|cooldownUntilMs"` record for the whole source pool. */
    private const val BACKOFF = "feed_backoff_v1"

    /**
     * v3.23 — the nine URLs that live HTTP checks proved dead (404 or 403). Pinned by a regression
     * test so a copy/paste from an older list cannot silently bring one back.
     */
    internal val RETIRED_FEED_URLS = listOf(
        "https://www.dailythanthi.com/rss/tamilnadu",
        "https://www.dinamani.com/%E0%AE%A4%E0%AE%AE%E0%AE%BF%E0%AE%B4%E0%AF%8D%E0%AE%A8%E0%AE%BE%E0%AE%9F%E0%AF%81/rssxml",
        "https://www.dinamani.com/%E0%AE%87%E0%AE%A8%E0%AF%8D%E0%AE%A4%E0%AE%BF%E0%AE%AF%E0%AE%BE/rssxml",
        "https://www.puthiyathalaimurai.com/rss.xml",
        "https://tamil.oneindia.com/rss/feeds/tamil-international-fb.xml",
        "https://tamil.news18.com/commonfeeds/v1/tam/rss/tamil-nadu.xml",
        "https://tamil.news18.com/commonfeeds/v1/tam/rss/national.xml",
        "https://tamil.gizbot.com/rss/feeds/tamil-scitech-fb.xml",
        "https://www.newindianexpress.com/api/v1/collections/tamil-nadu.rss",
        "https://www.cisa.gov/cybersecurity-advisories/alerts.xml",
    )

    /** v3.23 — replacements added with the retired feeds removed, each live-checked 200 OK. */
    internal val NEW_VERIFIED_FEED_URLS = listOf(
        "https://www.vikatan.com/stories.rss",
        "https://news.google.com/rss/search?q=%E0%AE%A4%E0%AE%AE%E0%AE%BF%E0%AE%B4%E0%AF%8D%E0%AE%A8%E0%AE%BE%E0%AE%9F%E0%AF%81&hl=ta&gl=IN&ceid=IN:ta",
        "https://news.google.com/rss/topics/CAAqJggKIiBDQkFTRWdvSUwyMHZNRGx1YlY4U0FuUmhHZ0pKVGlnQVAB?hl=ta&gl=IN&ceid=IN:ta",
        "https://feeds.feedburner.com/TheHackersNews",
        "https://pib.gov.in/RssMain.aspx?ModId=6&Lang=1&Regid=3",
    )

    /** Static, non-generated feed URLs for both languages. Search feeds are built at runtime. */
    internal fun configuredFeedUrls(tamil: Boolean): List<String> =
        (if (tamil) TAMIL_RSS_FEEDS else ENGLISH_RSS_FEEDS).map { it.third } + specialistFeedsStatic(tamil).map { it.third }

    /** The specialist feeds whose URL is a constant (the Tamil ones are generated searches). */
    private fun specialistFeedsStatic(tamil: Boolean): List<Triple<String, String, String>> =
        if (tamil) listOf(TAMIL_TECHNOLOGY_FEED) else ENGLISH_SPECIALIST_FEEDS

    private const val ITEMS_EN = "dated_headlines_en_v1"
    private const val LAST_ATTEMPT_EN = "today_fetch_attempt_en"
    private const val FETCH_DAY_EN = "today_fetch_day_en"
    private const val SHOWN_EN = "today_shown_titles_en"
    private const val SHOWN_DAY_EN = "shown_local_day_en"
    private const val LAST_OUTCOME_EN = "today_outcome_en"

    private const val CACHE_MS = 15 * 60 * 1000L
    private const val RETRY_MS = 2 * 60 * 1000L

    private val TAMIL_RSS_FEEDS = listOf(
        // Tamil Nadu News.
        // v3.23: dailythanthi (404), dinamani TN + India (404), News18 Tamil Nadu + national (403)
        // and puthiyathalaimurai (404) are gone — live-checked dead paths. Vikatan and a Google News
        // Tamil Nadu search feed replace them, both verified 200 OK.
        Triple("தமிழ்நாடு", "விகடன்", "https://www.vikatan.com/stories.rss"),
        Triple("தமிழ்நாடு", "Google News தமிழ்நாடு",
            "https://news.google.com/rss/search?q=%E0%AE%A4%E0%AE%AE%E0%AE%BF%E0%AE%B4%E0%AF%8D%E0%AE%A8%E0%AE%BE%E0%AE%9F%E0%AF%81&hl=ta&gl=IN&ceid=IN:ta"),
        // International News. `tamil-international-fb.xml` answered 404; Google News' own Tamil
        // "world" topic feed (a stable topic id, not a search) covers it.
        Triple("சர்வதேசம்", "Google News உலகம்",
            "https://news.google.com/rss/topics/CAAqJggKIiBDQkFTRWdvSUwyMHZNRGx1YlY4U0FuUmhHZ0pKVGlnQVAB?hl=ta&gl=IN&ceid=IN:ta"),
        Triple("செய்திகள்", "BBC Tamil", "https://feeds.bbci.co.uk/tamil/rss.xml"),
        // General & Trending
        Triple("செய்திகள்", "Oneindia Tamil", "https://tamil.oneindia.com/rss/feeds/tamil-news-fb.xml"),
        Triple("செய்திகள்", "Google News Tamil", "https://news.google.com/rss?hl=ta&gl=IN&ceid=IN:ta"),
    )

    private val ENGLISH_RSS_FEEDS = listOf(
        // Tamil Nadu News (English). `newindianexpress.com/api/v1/collections/tamil-nadu.rss` was 403.
        Triple("Tamil Nadu", "The Hindu Tamil Nadu", "https://www.thehindu.com/news/national/tamil-nadu/feeder/default.rss"),
        // India News (English)
        Triple("India", "The Hindu India", "https://www.thehindu.com/news/national/feeder/default.rss"),
        Triple("Top News", "NDTV Top Stories", "https://feeds.feedburner.com/ndtvnews-top-stories"),
        Triple("India", "Indian Express India", "https://indianexpress.com/section/india/feed/"),
        // India / Government (Press Information Bureau). New in v3.23: an official first-hand source
        // for national announcements, verified 200 OK.
        Triple("India", "PIB India", "https://pib.gov.in/RssMain.aspx?ModId=6&Lang=1&Regid=3"),
        // World & Top Headlines (English)
        Triple("World", "BBC World News", "https://feeds.bbci.co.uk/news/world/rss.xml"),
        Triple("Top News", "Google News India", "https://news.google.com/rss?hl=en-IN&gl=IN&ceid=IN:en"),
    )

    /**
     * Latest cyber-fraud / online-scam headlines aimed at Indian & Tamil Nadu readers, so the
     * spoken news bulletin can warn how people are being cheated right now (UPI fraud, OTP scams,
     * fake job offers, digital-arrest calls, etc.). Uses Google News search RSS feeds; queries are
     * URL-encoded at runtime so non-ASCII Tamil works without hand-encoded literals.
     */
    private fun cyberFraudFeeds(tamil: Boolean): List<Triple<String, String, String>> = if (tamil) {
        listOf(
            Triple(
                "சைபர் மோசடி",
                "இணைய மோசடி செய்திகள்",
                "https://news.google.com/rss/search?q=" + android.net.Uri.encode("இணைய மோசடி") + "&hl=ta&gl=IN&ceid=IN:ta",
            ),
        )
    } else {
        listOf(
            Triple(
                "Cyber Fraud",
                "Cyber Fraud India",
                "https://news.google.com/rss/search?q=" + android.net.Uri.encode("cyber fraud India") + "&hl=en-IN&gl=IN&ceid=IN:en",
            ),
        )
    }

    private val TAMIL_TECHNOLOGY_FEED = Triple("Science", "Oneindia Tamil Technology",
        "https://tamil.oneindia.com/rss/feeds/tamil-technology-fb.xml")

    /**
     * v3.23 — English specialist feeds. Constants only, so the exact URL list is testable without
     * Android's `Uri.encode`; the Tamil equivalents are generated searches.
     */
    private val ENGLISH_SPECIALIST_FEEDS = listOf(
        Triple("Science", "NASA", "https://www.nasa.gov/news-release/feed/"),
        // v3.23: `cisa.gov/cybersecurity-advisories/alerts.xml` answers 403. The Hackers News
        // is a live-verified 200 OK security feed and carries the same kind of actionable
        // exploitation news the bulletin warns about.
        Triple("Cyber", "The Hackers News", "https://feeds.feedburner.com/TheHackersNews"),
        Triple("Environment", "Mongabay India", "https://india.mongabay.com/feed/"),
        Triple("Science", "The Hindu Science", "https://www.thehindu.com/sci-tech/science/feeder/default.rss"),
        Triple("Cyber", "BleepingComputer", "https://www.bleepingcomputer.com/feed/"),
        Triple("Environment", "BBC Science & Environment", "https://feeds.bbci.co.uk/news/science_and_environment/rss.xml"),
    )

    private fun specialistFeeds(tamil: Boolean): List<Triple<String, String, String>> {
        if (!tamil) return ENGLISH_SPECIALIST_FEEDS
        fun search(category: String, query: String) = Triple(category, "Google News Tamil",
            "https://news.google.com/rss/search?q=" + android.net.Uri.encode(query + " when:1d") + "&hl=ta&gl=IN&ceid=IN:ta")
        return listOf(
            search("Science", "அறிவியல் கண்டுபிடிப்பு OR விண்வெளி OR இஸ்ரோ"),
            search("Cyber", "இணைய மோசடி OR குறுஞ்செய்தி மோசடி OR ஆண்ட்ராய்டு பாதுகாப்பு"),
            search("Environment", "காலநிலை OR சுற்றுச்சூழல் OR பல்லுயிர் OR நீர்நிலை"),
            TAMIL_TECHNOLOGY_FEED,
            // v3.23: `tamil.gizbot.com/rss/feeds/tamil-scitech-fb.xml` answered 403 and is gone.
            // The Google News Tamil science search above already covers the category.
        )
    }

    private fun selectedTopicFeeds(context: Context, tamil: Boolean): List<Triple<String, String, String>> =
        NewsPreferences.categories(context).filter { it !in BalancedNewsPolicy.DEFAULT_CATEGORIES }.map { category ->
            val query = android.net.Uri.encode(NewsPreferences.query(category, tamil) + " when:1d")
            Triple(category.name, if (tamil) "Google News Tamil" else "Google News India",
                "https://news.google.com/rss/search?q=$query&hl=${if (tamil) "ta" else "en-IN"}&gl=IN&ceid=IN:${if (tamil) "ta" else "en"}")
        }

    suspend fun getEnglishSpecialistsForTranslation(context: Context): List<NewsHeadline> = withContext(Dispatchers.IO) {
        currentCoroutineContext().ensureActive()
        val feeds = specialistFeeds(false) + ENGLISH_RSS_FEEDS + selectedTopicFeeds(context, false)
        val fetched = fetchFeeds(feeds, context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE))
            .flatMap { it.items }
        NewsPolicy.todayForLanguage(fetched, System.currentTimeMillis(), ZoneId.systemDefault(), tamil = false)
    }

    /**
     * One extra feed for the owner's saved Home Place, ahead of every other source.
     *
     * v3.23 review: the saved place used only to reorder whatever the statewide feeds happened to
     * carry, so on a day when no publisher mentioned Tiruchirappalli the local bucket was filled by
     * some other district and the owner heard "local news" about a town 200 km away. This asks Google
     * News directly for the place and its district over the last two days.
     *
     * Nothing special happens around it on purpose: it is a normal entry in the same feed list, so it
     * inherits the six-hour backoff when it starts answering 403 or 5xx, the shared eighteen-second
     * deadline, the clean-headline filter, and the today-only date gate. With no saved place — or with
     * one this district table does not recognise, because a place outside Tamil Nadu has no business
     * being fetched as a Tamil Nadu source — it returns an empty list and the fetch looks exactly the
     * way it did before.
     */
    internal fun localPlaceFeeds(context: Context, tamil: Boolean): List<Triple<String, String, String>> =
        localPlaceFeeds(WeatherAlertStore.savedPlace(context), tamil)

    /** The same thing without a Context, so a test can hand it a saved place directly. */
    internal fun localPlaceFeeds(place: WeatherPlaceCandidate?, tamil: Boolean): List<Triple<String, String, String>> =
        if (place == null) emptyList()
        else NewsLocalPlace.feedsFor(place.name, place.details, place.latitude, place.longitude, tamil)

    private fun localScope(now: Long, zone: ZoneId) = zone.id + "|" + java.time.Instant.ofEpochMilli(now).atZone(zone).toLocalDate()

    @Synchronized fun shownToday(context: Context): Set<String> =
        shownTodayForLanguage(context, tamil = Lang.languageIn(context) == AppLang.TA)

    @Synchronized fun shownTodayForLanguage(context: Context, tamil: Boolean): Set<String> {
        val p = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val dayKey = if (tamil) SHOWN_DAY else SHOWN_DAY_EN
        val setKey = if (tamil) SHOWN else SHOWN_EN
        return shownFor(p, localScope(System.currentTimeMillis(), ZoneId.systemDefault()), dayKey, setKey)
    }

    @Synchronized private fun shownFor(p: SharedPreferences, scope: String, dayKey: String, setKey: String): Set<String> {
        if (p.getString(dayKey, null) != scope) { p.edit().putString(dayKey, scope).remove(setKey).apply(); return emptySet() }
        return p.getStringSet(setKey, emptySet()).orEmpty().toSet()
    }

    suspend fun getItems(context: Context, forceRefresh: Boolean = false): Snapshot =
        getItemsForLanguage(context, forceRefresh = forceRefresh, tamil = Lang.languageIn(context) == AppLang.TA)

    /**
     * [allowNetwork] = false is the 2.95 startup rule (see [NewsStartupPolicy]): show what is
     * already saved, never begin a feed fetch while the app is still opening, and never write a
     * fetch attempt/day marker — the later automatic pass must still be able to fetch normally.
     */
    suspend fun getItemsForLanguage(context: Context, forceRefresh: Boolean = false, tamil: Boolean,
                                    allowNetwork: Boolean = true): Snapshot = withContext(Dispatchers.IO) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val itemsKey = if (tamil) ITEMS else ITEMS_EN
        val attemptKey = if (tamil) LAST_ATTEMPT else LAST_ATTEMPT_EN
        val fetchDayKey = if (tamil) FETCH_DAY else FETCH_DAY_EN
        val shownDayKey = if (tamil) SHOWN_DAY else SHOWN_DAY_EN
        val shownSetKey = if (tamil) SHOWN else SHOWN_EN
        val outcomeKey = if (tamil) LAST_OUTCOME else LAST_OUTCOME_EN

        val now = System.currentTimeMillis(); val zone = ZoneId.systemDefault(); val day = localScope(now, zone)
        // Old caches had no machine-readable publication year/time and could contain static/fake headlines.
        prefs.edit().remove("cached_items").remove("shown_title_hashes").remove("last_fetch_ms").apply()
        val allCached = loadCache(prefs.getString(itemsKey, null))
        val cached = NewsPolicy.todayForLanguage(allCached, now, zone, tamil = tamil)
        val attempted = prefs.getLong(attemptKey, 0L)
        val lastOutcome = runCatching { Outcome.valueOf(prefs.getString(outcomeKey, "NO_TODAY_NEWS")!!) }.getOrDefault(Outcome.NO_TODAY_NEWS)
        val interval = if (lastOutcome in setOf(Outcome.OFFLINE, Outcome.FEEDS_UNAVAILABLE)) RETRY_MS else CACHE_MS
        if (!allowNetwork) {
            // 2.95: cache-only pass. No socket, no attempt marker, no feed work during startup.
            return@withContext Snapshot(
                cached,
                shownFor(prefs, day, shownDayKey, shownSetKey),
                if (cached.isNotEmpty()) Outcome.READY else lastOutcome,
                attempted.takeIf { it > 0 },
            )
        }
        if (!forceRefresh && prefs.getString(fetchDayKey, null) == day && now >= attempted && now - attempted < interval) {
            return@withContext Snapshot(cached, shownFor(prefs, day, shownDayKey, shownSetKey), if (cached.isNotEmpty()) Outcome.READY else lastOutcome, attempted.takeIf { it > 0 })
        }
        val connectivity = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val caps = runCatching { connectivity?.activeNetwork?.let { connectivity.getNetworkCapabilities(it) } }.getOrNull()
        val internet = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
        val general = if (tamil) TAMIL_RSS_FEEDS else ENGLISH_RSS_FEEDS
        // Interleave specialist and general sources so a slow first category cannot starve the others.
        val specialist = selectedTopicFeeds(context, tamil) + specialistFeeds(tamil)
        val feeds = localPlaceFeeds(context, tamil) + (0 until maxOf(general.size, specialist.size)).flatMap { index ->
            listOfNotNull(general.getOrNull(index), specialist.getOrNull(index))
        } + cyberFraudFeeds(tamil)
        val fetched = if (internet) fetchFeeds(feeds, prefs) else emptyList()
        currentCoroutineContext().ensureActive()
        // Re-evaluate date AND timezone after networking, including midnight/time-zone changes during a fetch.
        val finished = System.currentTimeMillis(); val finishedZone = ZoneId.systemDefault(); val finishedDay = localScope(finished, finishedZone)
        val items = NewsPolicy.todayForLanguage(fetched.flatMap { it.items } + allCached, finished, finishedZone, tamil = tamil)
        val outcome = when {
            items.isNotEmpty() -> Outcome.READY
            !internet -> Outcome.OFFLINE
            fetched.none { it.success } -> Outcome.FEEDS_UNAVAILABLE
            else -> Outcome.NO_TODAY_NEWS
        }
        prefs.edit().putString(itemsKey, encode(items)).putLong(attemptKey, finished).putString(fetchDayKey, finishedDay)
            .putString(outcomeKey, outcome.name).apply()
        // Do not overwrite headlines marked while the network refresh was in progress with a stale shown snapshot.
        Snapshot(items, shownFor(prefs, finishedDay, shownDayKey, shownSetKey), outcome, finished)
    }

    @Synchronized fun markShown(context: Context, key: String) {
        val tamil = Lang.languageIn(context) == AppLang.TA
        val shownDayKey = if (tamil) SHOWN_DAY else SHOWN_DAY_EN
        val shownSetKey = if (tamil) SHOWN else SHOWN_EN
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val day = localScope(System.currentTimeMillis(), ZoneId.systemDefault())
        val before = shownFor(prefs, day, shownDayKey, shownSetKey)
        val keys = (before.toList() + key.take(500)).distinct().takeLast(NewsPolicy.MAX_ITEMS * 2).toSet()
        prefs.edit().putString(shownDayKey, day).putStringSet(shownSetKey, keys).apply()
    }

    private data class FeedResult(val success: Boolean, val items: List<NewsHeadline>, val code: Int = FeedBackoffPolicy.HTTP_STATUS_UNKNOWN)

    /**
     * Fetches the source pool with a per-feed six-hour pause for sources that are proven dead.
     *
     * v3.23: a 403/404/5xx answer, or two consecutive failures of any kind, records a cooldown and
     * the feed is not asked again until it expires. That keeps a dead publisher from eating part of
     * the shared 18-second budget on every single cycle. The state lives in one compact
     * SharedPreferences record so it survives process death — background bulletins often start a
     * fresh process, and a cooldown that resets every time would be useless.
     */
    @Synchronized private fun loadBackoff(prefs: SharedPreferences?): Map<String, FeedBackoffPolicy.State> {
        if (prefs == null) return emptyMap()
        return runCatching {
            val raw = prefs.getString(BACKOFF, null) ?: return emptyMap()
            val json = JSONObject(raw)
            json.keys().asSequence().associateWith { FeedBackoffPolicy.decode(json.optString(it).takeIf { value -> value.isNotBlank() }) }
        }.getOrDefault(emptyMap())
    }

    @Synchronized private fun saveBackoff(prefs: SharedPreferences?, states: Map<String, FeedBackoffPolicy.State>) {
        if (prefs == null) return
        val json = JSONObject()
        states.forEach { (url, state) -> json.put(url, FeedBackoffPolicy.encode(state)) }
        prefs.edit().putString(BACKOFF, json.toString()).apply()
    }

    private suspend fun fetchFeeds(feeds: List<Triple<String, String, String>>, prefs: SharedPreferences? = null): List<FeedResult> = coroutineScope {
        val limit = Semaphore(4)
        val deadline = System.nanoTime() + 18_000_000_000L // one bounded budget for the expanded, interleaved source pool.
        val startedAt = System.currentTimeMillis()
        val states = HashMap(loadBackoff(prefs))
        val lock = Any()
        val readyUrls = FeedBackoffPolicy.select(feeds.map { it.third }, states, startedAt).toSet()
        val pool = feeds.filter { it.third in readyUrls }
        val results = pool.map { (category, publisher, url) -> async(Dispatchers.IO) {
            limit.withPermit {
                currentCoroutineContext().ensureActive()
                fun remainingMs() = ((deadline - System.nanoTime()) / 1_000_000).coerceAtMost(3_000).toInt()
                fun settle(code: Int, items: List<NewsHeadline>): FeedResult {
                    if (prefs != null) synchronized(lock) {
                        val previous = states[url] ?: FeedBackoffPolicy.State()
                        states[url] = if (code in 200..299) FeedBackoffPolicy.afterSuccess(previous)
                            else FeedBackoffPolicy.afterFailure(previous, code, System.currentTimeMillis())
                    }
                    return FeedResult(code in 200..299, items, code)
                }
                if (remainingMs() <= 0) return@withPermit settle(FeedBackoffPolicy.HTTP_STATUS_UNKNOWN, emptyList())
                var connection: HttpURLConnection? = null
                try {
                    val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                        connectTimeout = remainingMs().coerceAtLeast(1); readTimeout = remainingMs().coerceAtLeast(1)
                        setRequestProperty("User-Agent", "LiveGuard/${BuildConfig.VERSION_NAME} Headlines")
                        setRequestProperty("Accept", "application/rss+xml, application/atom+xml, application/xml, text/xml")
                    }
                    connection = conn
                    val status = conn.responseCode
                    if (status != 200 || remainingMs() <= 0) return@withPermit settle(status, emptyList())
                    val raw = conn.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
                        val chars = CharArray(NewsPolicy.MAX_FEED_CHARS + 1); var count = 0
                        while (count < chars.size) {
                            currentCoroutineContext().ensureActive()
                            if (remainingMs() <= 0) return@withPermit settle(FeedBackoffPolicy.HTTP_STATUS_UNKNOWN, emptyList())
                            conn.readTimeout = remainingMs().coerceAtLeast(1)
                            val n = reader.read(chars, count, chars.size - count)
                            if (n < 0) break
                            count += n
                        }
                        String(chars, 0, count)
                    }
                    currentCoroutineContext().ensureActive()
                    settle(200, NewsPolicy.parseFeed(raw, category, publisher))
                } catch (e: CancellationException) { throw e }
                catch (e: Exception) { settle(FeedBackoffPolicy.HTTP_STATUS_UNKNOWN, emptyList()) }
                finally { connection?.disconnect() }
            }
        } }.awaitAll()
        if (prefs != null) saveBackoff(prefs, states)
        results
    }

    private fun loadCache(raw: String?): List<NewsHeadline> = runCatching {
        val array = JSONArray(raw ?: "[]")
        (0 until minOf(array.length(), NewsPolicy.MAX_ITEMS)).mapNotNull { index ->
            val item = array.optJSONObject(index) ?: return@mapNotNull null
            val time = item.optLong("published", 0L)
            if (time <= 0) null else NewsHeadline(item.optString("cat"), item.optString("title"), item.optString("src"), time, item.optString("link"), item.optString("description"))
        }
    }.getOrDefault(emptyList())

    private fun encode(items: List<NewsHeadline>): String = JSONArray().apply {
        items.take(NewsPolicy.MAX_ITEMS).forEach { item -> put(JSONObject().apply {
            put("cat", item.category); put("title", item.title); put("src", item.source)
            put("published", item.publishedAtMs); put("link", item.link); put("description", item.description)
        }) }
    }.toString()
}
