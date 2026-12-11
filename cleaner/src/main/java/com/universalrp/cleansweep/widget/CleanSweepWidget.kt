package com.universalrp.cleansweep.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
import com.universalrp.cleansweep.MainActivity
import com.universalrp.cleansweep.R
import com.universalrp.cleansweep.data.*
import com.universalrp.cleansweep.work.WeatherWatchWorker
import kotlinx.coroutines.*

/** Launcher widget only; the separate floating status pill retains its existing watts-only charging mode. */
open class CleanSweepWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) { refresh(context) }
    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) { refresh(context) }
    override fun onDeleted(context: Context, ids: IntArray) {
        val edit = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
        ids.forEach { edit.remove("mode_$it"); edit.remove("profile_$it"); edit.remove("rain_range_$it") }; edit.apply()
        RainWidgetForecastWorker.sync(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action in setOf(ACTION_REFRESH_WIDGET, ACTION_MODE, ACTION_RAIN_1H, ACTION_RAIN_3H, ACTION_RAIN_6H, AppWidgetManager.ACTION_APPWIDGET_UPDATE, AppWidgetManager.ACTION_APPWIDGET_OPTIONS_CHANGED)) {
            val manualWeatherRefresh = intent.action == ACTION_REFRESH_WIDGET
            if (intent.action == ACTION_MODE) {
                val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, -1)
                if (id !in ownedIds(context).toSet()) return
                val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                val profile = profile(context, id).next()
                prefs.edit().putString("profile_$id", profile.name).apply()
            }
            val selectedHours = when (intent.action) { ACTION_RAIN_1H -> 1; ACTION_RAIN_3H -> 3; ACTION_RAIN_6H -> 6; else -> null }
            if (selectedHours != null) {
                val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, -1)
                if (id !in ownedIds(context).toSet() || profile(context, id) != CompactWidgetPolicy.Profile.WEATHER) return
                context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putInt("rain_range_$id", selectedHours).apply()
            }
            val pending = goAsync()
            val finished = java.util.concurrent.atomic.AtomicBoolean(false)
            fun finish() { if (finished.compareAndSet(false, true)) runCatching { pending.finish() } }
            android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ finish() }, 8_000)
            if (manualWeatherRefresh) {
                val app = context.applicationContext
                scope.launch {
                    try {
                        val anyWeatherVisible = ownedIds(app).any { profile(app, it) == CompactWidgetPolicy.Profile.WEATHER }
                        if (anyWeatherVisible) {
                            runCatching { WeatherWatchWorker.runWidgetCheck(app) }.onFailure { DisasterWidgetCache.failed(app) }
                        }
                        refresh(app).join()
                    } finally {
                        finish()
                    }
                }
            } else {
                refresh(context).invokeOnCompletion { finish() }
            }
            return
        }
        super.onReceive(context, intent)
    }

    companion object {
        const val ACTION_CLEAN = "com.universalrp.cleansweep.WIDGET_CLEAN"
        const val ACTION_SPEAK = "com.universalrp.cleansweep.WIDGET_SPEAK" // Retain legacy constant; no unsolicited widget speech.
        const val ACTION_DETAILS = "com.universalrp.cleansweep.WIDGET_DETAILS"
        const val ACTION_REFRESH_WIDGET = "com.universalrp.cleansweep.WIDGET_REFRESH"
        const val ACTION_MODE = "com.universalrp.cleansweep.WIDGET_MODE"
        const val ACTION_RAIN_1H = "com.universalrp.cleansweep.WIDGET_RAIN_1H"
        const val ACTION_RAIN_3H = "com.universalrp.cleansweep.WIDGET_RAIN_3H"
        const val ACTION_RAIN_6H = "com.universalrp.cleansweep.WIDGET_RAIN_6H"
        const val EXTRA_TARGET_SCREEN = "widget_target_screen"
        private const val PREFS = "cleansweep_widget_views"
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        private var refreshJob: Job? = null
        @Volatile private var anotherFrame = false

        private fun ownedIds(context: Context): IntArray {
            val manager = AppWidgetManager.getInstance(context)
            return listOf(
                CleanSweepWidget::class.java,
                CleanSweepDataWidget::class.java,
                CleanSweepPhoneWidget::class.java,
                CleanSweepWeatherWidget::class.java,
            ).flatMap { manager.getAppWidgetIds(ComponentName(context, it)).toList() }.toIntArray()
        }

        private fun profile(context: Context, id: Int): CompactWidgetPolicy.Profile {
            val component = AppWidgetManager.getInstance(context).getAppWidgetInfo(id)?.provider?.className.orEmpty()
            return CompactWidgetPolicy.parse(
                context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("profile_$id", null),
                CompactWidgetPolicy.defaultFor(component),
            )
        }

        internal fun hasWeatherWidget(context: Context): Boolean = ownedIds(context).any { profile(context, it) == CompactWidgetPolicy.Profile.WEATHER }

        /** Coalesced IO snapshots; never do battery/stats/storage work on Compose or receiver's main thread. */
        @Synchronized fun refresh(context: Context): Job {
            if (refreshJob?.isActive == true) { anotherFrame = true; return refreshJob!! }
            val app = context.applicationContext
            val job = scope.launch(start = CoroutineStart.LAZY) {
                try {
                    for (frame in 0..1) {
                        synchronized(CleanSweepWidget.Companion) { anotherFrame = false }
                        refreshNow(app)
                        if (!synchronized(CleanSweepWidget.Companion) { anotherFrame }) break
                    }
                } catch (e: CancellationException) { throw e } catch (_: Exception) { /* An unavailable launcher/widget must not break monitoring. */ } finally {
                    val running = currentCoroutineContext()[Job]
                    val followUp = synchronized(CleanSweepWidget.Companion) {
                        if (refreshJob == running) {
                            refreshJob = null; anotherFrame
                        } else false
                    }
                    if (followUp) scope.launch { delay(100); refresh(app) }
                }
            }
            refreshJob = job; job.start()
            return job
        }

        private fun refreshNow(context: Context) {
            val ids = ownedIds(context)
            RainWidgetForecastWorker.sync(context)
            if (ids.isEmpty()) return
            val manager = AppWidgetManager.getInstance(context)
            val battery = runCatching { BatteryReader.read(context) }.getOrNull()
            val checked = System.currentTimeMillis()
            val storage = runCatching { StorageInfoProvider.read() }.getOrNull()
            val data = runCatching { DataUsageTracker.getUsageInfo(context) }.getOrNull()
            val weather = runCatching { WeatherAlertStore.readCachedForWidget(context) }.getOrNull()
            ids.forEach { id ->
                manager.updateAppWidget(id, build(context, id, manager.getAppWidgetOptions(id), battery, storage, data, weather, checked))
            }
        }

        private fun build(
            context: Context,
            id: Int,
            options: Bundle,
            battery: BatteryReading?,
            storage: StorageInfo?,
            data: DataUsageTracker.UsageInfo?,
            weather: WeatherAlertStore.CachedWidgetWeather?,
            checked: Long,
        ): RemoteViews {
            val tamil = Lang.languageIn(context) == AppLang.TA
            fun label(en: String, ta: String) = if (tamil) ta else en
            val profile = profile(context, id)
            val height = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 165)
            val width = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 156)
            val compactGraph = profile == CompactWidgetPolicy.Profile.WEATHER && height in 165..349 && width >= 240
            val views = RemoteViews(context.packageName, if (compactGraph) R.layout.widget_cleansweep_weather_graph else R.layout.widget_cleansweep_compact)
            views.setViewVisibility(R.id.widget_disaster, View.GONE)
            views.setViewVisibility(R.id.widget_rain_summary, View.GONE)
            views.setViewVisibility(R.id.widget_rain_chart, View.GONE)
            views.setViewVisibility(R.id.widget_rain_ranges, View.GONE)
            val percent = WidgetReadingPolicy.percent(battery?.percent, battery?.reportedLevel, battery?.reportedScale)
            val plan = runCatching { PlanStore.load(context) }.getOrNull()
            val planSet = plan != null && (plan.mode == PlanDataMode.TOTAL || plan.mode == PlanDataMode.DAILY) && plan.startDay != null
            // The plan is described the way "My plan" describes it: an amount and its reset rule.
            // This used to print "3 days left" from the old date fields, so the widget could
            // contradict the screen the owner had just simplified.
            val planLine = when {
                !planSet -> label("Set your plan in the app", "ஆப்பில் திட்டத்தை அமைக்கவும்")
                else -> PlanReadingPolicy.line(
                    plan!!,
                    PlanReadingPolicy.reading(plan, todayUsedMb = 0.0, packUsedMb = 0.0, measured = false),
                    tamil,
                )
            }
            val leftLine = when {
                data == null -> label("Data reading unavailable", "தரவு வாசிப்பு இல்லை")
                !data.readingAvailable -> label("Set Usage access for data counts", "தரவு எண்ணிக்கைக்கு பயன்பாட்டு அணுகலை அமைக்கவும்")
                !DataUsageTracker.hasConfiguredPlan(context) -> label("Set the plan limit", "திட்ட வரம்பை அமைக்கவும்")
                else -> data.formattedRemaining
            }

            val weatherClock = weather?.lastCheckedAtMs?.takeIf { it > 0L }?.let { DisplayTime.clock(it) }.orEmpty()
            val urgentWeatherBrief = weather?.let {
                CompactWidgetPolicy.urgentBriefOverride(
                    tamil = tamil,
                    enabled = it.enabled,
                    placeName = it.placeName,
                    severityName = it.severityName,
                    minutesUntilRain = it.minutesUntilRain,
                    lastCheckedAtMs = it.lastCheckedAtMs,
                    nowMs = checked,
                    clockLabel = weatherClock,
                )
            }

            when (profile) {
                CompactWidgetPolicy.Profile.BATTERY -> {
                    views.setTextViewText(R.id.widget_title, label("Battery & plan", "பேட்டரி & திட்டம்"))
                    views.setTextViewText(R.id.widget_battery, percent)
                    val unplug = LastUnplugRepo.load(context)
                    val stateLine = when {
                        battery == null -> label("Not reported", "தகவல் இல்லை")
                        battery.powerConnected && battery.charging -> label("Charging", "சார்ஜ் ஆகிறது")
                        battery.powerConnected -> label("Connected", "இணைந்துள்ளது")
                        unplug != null && LastUnplugPolicy.usable(unplug, checked) ->
                            label("Unplugged at ", "சார்ஜர் நீக்கியது ") + CompactWidgetPolicy.wholePercent(unplug.percent)
                        else -> label("On battery", "பேட்டரியில் இயங்குகிறது")
                    }
                    views.setTextViewText(R.id.widget_state, "$stateLine · ${DisplayTime.clock(checked)}")
                    views.setTextViewText(R.id.widget_data,
                        (if (leftLine.isNotBlank()) (label("Left ", "மீதி ") + leftLine) else leftLine) + " · " + planLine)
                    views.setTextViewText(R.id.widget_brief, urgentWeatherBrief ?: (
                        label("Storage free ", "காலி சேமிப்பு ") + (storage?.free?.formatBytes() ?: "—") + " · " + WidgetReadingPolicy.temperature(battery?.temperatureC)))
                }

                CompactWidgetPolicy.Profile.DATA -> {
                    views.setTextViewText(R.id.widget_title, label("Plan & days", "திட்டம் & நாட்கள்"))
                    views.setTextViewText(R.id.widget_battery, if (leftLine.isNotBlank()) leftLine else "—")
                    views.setTextViewText(R.id.widget_state, planLine)
                    val pack = plan?.let {
                        if (it.mode == PlanDataMode.DAILY) PlanPolicy.formatMb(it.dailyMb) + label(" / day", " / நாள்")
                        else if (it.totalUnlimited) label("Unlimited total", "மொத்தம் வரம்பற்றது")
                        else PlanPolicy.formatMb(PlanPolicy.effectiveTotalMb(it)) + label(" pack", " பேக்")
                    } ?: ""
                    val total = data?.let { label("Today ", "இன்று ") + it.formattedToday } ?: label("Today —", "இன்று —")
                    views.setTextViewText(R.id.widget_data, listOf(pack, total).filter { it.isNotBlank() }.joinToString(" · "))
                    views.setTextViewText(R.id.widget_brief, urgentWeatherBrief ?: label("Open the app to see the full split", "முழு விவரத்திற்கு ஆப்பைத் திறக்கவும்"))
                }

                CompactWidgetPolicy.Profile.PHONE -> {
                    val review = PermissionReviewStore.load(context)?.takeIf { it.valid() && !it.isFuture(checked) }
                    val high = review?.high ?: 0
                    views.setTextViewText(R.id.widget_title, label("Security", "பாதுகாப்பு"))
                    views.setTextViewText(R.id.widget_battery,
                        if (review != null) high.toString() + label(" high", " அதிக") else "—")
                    views.setTextViewText(R.id.widget_state, when {
                        review == null -> label("No saved review", "சேமித்த விவரம் இல்லை")
                        review.incomplete -> label("Review was incomplete", "விவரம் முழுமையில்லை")
                        high > 0 -> label("Fix these first", "இவற்றை முதலில் சரிசெய்யவும்")
                        review.medium > 0 -> label("Medium risks only", "நடுத்தர ஆபத்துகள் மட்டும்")
                        else -> label("Nothing standing out", "குறிப்பிடத்தகுந்தது இல்லை")
                    })
                    views.setTextViewText(R.id.widget_data, if (review != null)
                        label("Medium ", "நடுத்தர ") + review.medium + label(" · apps ", " · ஆப்கள் ") + review.appsChecked + " · " + DisplayTime.dated(review.atMs, tamil)
                    else label("Tap Open to run the permission review", "வேண்டுமென்றால் திற-ஐத் தட்டி சரிபார்க்கவும்"))
                    views.setTextViewText(R.id.widget_brief, urgentWeatherBrief ?: (
                        label("Storage free ", "காலி சேமிப்பு ") + (storage?.free?.formatBytes() ?: "—") + " · " + percent))
                }

                CompactWidgetPolicy.Profile.WEATHER -> {
                    val card = CompactWidgetPolicy.formatWeatherCard(
                        tamil = tamil,
                        enabled = weather?.enabled == true,
                        placeName = weather?.placeName.orEmpty(),
                        severityName = weather?.severityName.orEmpty(),
                        minutesUntilRain = weather?.minutesUntilRain,
                        temperatureC = weather?.temperatureC,
                        windGustKmh = weather?.windGustKmh ?: 0.0,
                        sourceName = weather?.sourceName.orEmpty(),
                        lastCheckedAtMs = weather?.lastCheckedAtMs ?: 0L,
                        clockLabel = weatherClock,
                        peakPrecipMmPerHour = weather?.peakPrecipMmPerHour ?: 0.0,
                        currentPrecipMmPerHour = weather?.currentPrecipMmPerHour ?: 0.0,
                    )
                    val highLow = CompactWidgetPolicy.highLowLabel(
                        tamil, weather?.dailyHighC, weather?.dailyLowC, weather?.dailyHighGustKmh, weather?.dailyLowGustKmh)
                    views.setTextViewText(R.id.widget_title, listOf(card.title, highLow).filterNotNull().joinToString(" · "))
                    views.setTextViewText(R.id.widget_battery, card.hero)
                    views.setTextViewText(R.id.widget_state, card.state)
                    views.setTextViewText(R.id.widget_data, card.details)
                    views.setTextViewText(R.id.widget_brief, card.brief)
                    if ((compactGraph || (height >= 350 && width >= 250)) && weather?.enabled == true) {
                        val hours = RainChartPolicy.range(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt("rain_range_$id", 6))
                        views.setViewVisibility(R.id.widget_rain_ranges, View.VISIBLE)
                        listOf(Triple(R.id.widget_rain_1h, 1, ACTION_RAIN_1H), Triple(R.id.widget_rain_3h, 3, ACTION_RAIN_3H), Triple(R.id.widget_rain_6h, 6, ACTION_RAIN_6H)).forEach { (viewId, value, actionName) ->
                            views.setTextViewText(viewId, if (value == hours) "• ${value}h" else "${value}h")
                            views.setContentDescription(viewId, label("$value hour forecast", "$value மணி நேர முன்னறிவிப்பு") + if (value == hours) label(", selected", ", தேர்ந்தது") else "")
                            views.setOnClickPendingIntent(viewId, action(context, id, actionName, false, null))
                        }
                        val home = WeatherAlertStore.savedPlace(context)?.takeIf { NamedWeatherPlace.usable(it) }
                        val idForResult = if (home != null) SimpleWeatherStore.HOME else SimpleWeatherStore.GPS
                        val result = SimpleWeatherStore.read(context, idForResult)
                        val auto = SimpleWeatherStore.read(context, if (home != null) RainWidgetForecastWorker.WIDGET_HOME else RainWidgetForecastWorker.WIDGET_GPS)
                        val selected = home ?: sequenceOf(auto?.place, result?.place).filterNotNull().firstOrNull { SimpleWeatherStore.gpsStillAt(context, it) }
                        val chosen = RainWidgetPolicy.bestChart(result, auto, selected, weather.placeName, weather.lastCheckedAtMs, checked, hours)
                        val chart = chosen?.chart
                        if (chart != null) {
                            val peak = chart.points.maxByOrNull { it.rate }!!
                            val chartCheckedAt = requireNotNull(chosen).checkedAt
                            val expires = chartCheckedAt + SimpleWeatherPolicy.FRESH_MS
                            val peakText = String.format(java.util.Locale.US, "%.1f mm/h", peak.rate) + " · " + RainWidgetImage.time(peak.atMs)
                            val summary = label("Peak sample ", "அதிகபட்ச மாதிரி ") + peakText + "\n" +
                                label("Checked ", "சரிபார்த்தது ") + RainWidgetImage.datedTime(chartCheckedAt) +
                                label(" · 10 min window", " · 10 நிமிட வரம்பு") + "\n" +
                                label("Samples only; gaps unknown", "மாதிரிகள் மட்டும்; இடைவெளி தெரியாது") +
                                if (RainChartPolicy.clipped(peak.rate, RainChartPolicy.axisMax(chart))) label(" · bars capped at 10 mm/h", " · பட்டி 10 mm/h வரை") else ""
                            // Owner, December 2026: when every sample is 0.0 mm/h the plot was a framed
                            // empty box, which reads as a broken widget rather than as a quiet sky. No
                            // graph is drawn at all then — and a gap or a missing reading never counts
                            // as dry, because RainChartPolicy.allDry only answers true for real zeroes.
                            val dry = RainChartPolicy.allDry(chart)
                            val dryLine = label("No rain in these samples · ", "இந்த மாதிரிகளில் மழை இல்லை · ")
                            runCatching {
                                if (compactGraph) {
                                    views.setTextViewText(R.id.widget_data, label("Checked ", "சரிபார்த்தது ") + RainWidgetImage.datedTime(chartCheckedAt) + label(" · 10 min", " · 10 நிமி"))
                                    views.setTextViewText(R.id.widget_chart_note, when {
                                        dry -> label("no rain in samples", "மாதிரிகளில் மழை இல்லை")
                                        RainChartPolicy.clipped(peak.rate, RainChartPolicy.axisMax(chart)) -> label("mm/h · >10 capped · peak ", "mm/h · >10 வரம்பு · அதிகபட்சம் ") + String.format(java.util.Locale.US, "%.1f", peak.rate)
                                        else -> label("mm/h · samples · gaps unknown", "mm/h · மாதிரிகள் · இடைவெளி தெரியாது")
                                    })
                                    views.setViewVisibility(R.id.widget_chart_note, View.VISIBLE)
                                }
                                if (dry) {
                                    views.setTextViewText(R.id.widget_rain_summary, dryLine + label("Checked ", "சரிபார்த்தது ") + RainWidgetImage.datedTime(chartCheckedAt))
                                    views.setContentDescription(R.id.widget_rain_chart, dryLine.toString())
                                    views.setViewVisibility(R.id.widget_rain_chart, View.GONE)
                                } else {
                                    views.setImageViewBitmap(R.id.widget_rain_chart, RainWidgetImage.render(chart, compactGraph, tamil))
                                    views.setContentDescription(R.id.widget_rain_chart, summary)
                                    views.setTextViewText(R.id.widget_rain_summary, summary)
                                    views.setViewVisibility(R.id.widget_rain_chart, View.VISIBLE)
                                }
                                views.setViewVisibility(R.id.widget_rain_summary, if (compactGraph) View.GONE else View.VISIBLE)
                                RainWidgetExpiryWorker.schedule(context, expires, checked)
                            }
                        } else {
                            RainWidgetForecastWorker.request(context)
                            views.setTextViewText(R.id.widget_rain_summary, label("Chart unavailable · automatic update pending", "வரைபடம் இல்லை · தானியங்கு புதுப்பிப்பு நிலுவை"))
                            views.setViewVisibility(R.id.widget_rain_summary, View.VISIBLE)
                        }
                    }
                    val disaster = if (weather?.enabled == true) DisasterWidgetCache.display(context, tamil, checked) else null
                    if (!disaster.isNullOrBlank()) {
                        // A blank display() means "nothing threatens the saved place", and RemoteViews
                        // would still reserve a row for an empty TextView, so the section stays hidden.
                        views.setTextViewText(R.id.widget_disaster, disaster)
                        views.setInt(R.id.widget_disaster, "setMaxLines", if (compactGraph) 1 else if (height >= 230) 5 else 3)
                        views.setViewVisibility(R.id.widget_disaster, View.VISIBLE)
                    }
                }
            }
            views.setViewVisibility(R.id.widget_brief, if (compactGraph || height < 145) View.GONE else View.VISIBLE)
            views.setTextViewText(R.id.widget_mode, label("View", "காட்சி"))
            views.setTextViewText(R.id.widget_details, label("Open", "திற"))
            views.setTextViewText(R.id.widget_refresh, label("Refresh", "புதுப்பி"))
            views.setContentDescription(R.id.widget_mode, label("Switch battery, plan, security or weather view", "பேட்டரி, திட்டம், பாதுகாப்பு அல்லது வானிலைக் காட்சியை மாற்று"))
            views.setContentDescription(R.id.widget_battery, label("Main reading ", "முதன்மை அளவு "))
            val targetScreen = CompactWidgetPolicy.targetScreenName(profile)
            views.setOnClickPendingIntent(R.id.widget_mode, action(context, id, ACTION_MODE, false, null))
            views.setOnClickPendingIntent(R.id.widget_refresh, action(context, id, ACTION_REFRESH_WIDGET, false, null))
            views.setOnClickPendingIntent(R.id.widget_details, action(context, id, ACTION_DETAILS, true, targetScreen))
            views.setOnClickPendingIntent(R.id.widget_root, action(context, id, ACTION_DETAILS, true, targetScreen))
            return views
        }

        private fun action(context: Context, id: Int, action: String, activity: Boolean, targetScreen: String?): PendingIntent {
            val intent = if (activity) Intent(context, MainActivity::class.java) else Intent().setComponent(
                AppWidgetManager.getInstance(context).getAppWidgetInfo(id)?.provider ?: ComponentName(context, CleanSweepWidget::class.java))
            val uriSuffix = targetScreen?.let { "/$it" }.orEmpty()
            intent.setAction(action).setData(Uri.parse("liveguard-widget://view/$id/${action.substringAfterLast('.')}$uriSuffix"))
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
            if (targetScreen != null) intent.putExtra(EXTRA_TARGET_SCREEN, targetScreen)
            if (activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            return if (activity) PendingIntent.getActivity(context, id, intent, flags) else PendingIntent.getBroadcast(context, id, intent, flags)
        }
    }
}

/**
 * Separate launcher entries. Same class of card, four jobs (2.61):
 *  - [CleanSweepWidget]        battery details, with the pack's remaining data and days beside them
 *  - [CleanSweepDataWidget]    plan details: data left, days left, today's usage
 *  - [CleanSweepPhoneWidget]   security: the last saved permission review
 *  - [CleanSweepWeatherWidget] weather: 1-min rain head-start, temperature, wind and 24×7 storm alerts
 */
class CleanSweepDataWidget : CleanSweepWidget()
class CleanSweepPhoneWidget : CleanSweepWidget()
class CleanSweepWeatherWidget : CleanSweepWidget()
