package com.universalrp.tvguard.overlay

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import android.provider.Settings
import android.util.TypedValue
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.view.Gravity
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.universalrp.tvguard.R
import com.universalrp.tvguard.diagnostics.ShizukuDiagnostics
import com.universalrp.tvguard.diagnostics.ShizukuDiagnosticsPreferences
import com.universalrp.tvguard.network.DataUsageFormat
import com.universalrp.tvguard.network.DataBytes
import com.universalrp.tvguard.network.DataUsageSnapshot
import com.universalrp.tvguard.network.DataUsageTracker
import com.universalrp.tvguard.security.SecurityAuditPreferences
import com.universalrp.tvguard.settings.TvFeature
import com.universalrp.tvguard.settings.TvFeaturePreferences
import com.universalrp.tvguard.ui.MainActivity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Draws the readings over other apps while the user has it switched on: processor load, free RAM,
 * free storage, temperature, internet quality and today's data use, plus the opt-in security
 * shield as one more cell when the user turned that on in the Security audit.
 *
 * Deliberate properties:
 *  - The window is NOT_FOCUSABLE, so remote keys never reach it. D-pad navigation in the
 *    app underneath is unaffected; nothing here can steal OK or Back.
 *  - It never takes touch focus and is not clickable.
 *  - It is about 50% opaque, per the request.
 *  - Work is bounded: sampling runs only while the service exists, and the service stops
 *    itself as soon as the feature is switched off or the permission is revoked.
 *
 * Android restrictions that are stated honestly in the UI rather than worked around:
 *  - Secure windows (DRM playback, some system dialogs, the lock screen) hide overlays.
 *  - There is no supported way to draw over those; an overlay cannot be guaranteed
 *    everywhere.
 */
class StatusOverlayService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var sampler: Job? = null
    private var windowManager: WindowManager? = null
    private var root: LinearLayout? = null

    /** Live layout params so a move takes effect without recreating the window. */
    private var position: WindowManager.LayoutParams? = null
    private val rows = linkedMapOf<String, TextView>()

    /**
     * Writes the data-use totals the moment the TV goes to standby or shuts down. People often
     * switch a TV off at the wall right after pressing the power button, and the regular save
     * could otherwise be up to half a minute behind.
     */
    private val sleepReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            DataUsageTracker.saveNow(context)
        }
    }
    private var sleepReceiverRegistered = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        startForeground(NOTIFICATION_ID, buildNotification())
        showOverlay()
        OverlaySampler.resetCpuBaseline()
        try {
            val filter = IntentFilter(Intent.ACTION_SCREEN_OFF).apply { addAction(Intent.ACTION_SHUTDOWN) }
            // Both are sent by Android itself; no other app may deliver them to this receiver.
            ContextCompat.registerReceiver(this, sleepReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
            sleepReceiverRegistered = true
        } catch (_: Exception) {
            // The totals are still saved on their regular schedule.
        }
        startSampling()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // If the feature was switched off while the service was being recreated, stop.
        if (!isStillWanted()) {
            stopSelf()
            return START_NOT_STICKY
        }
        // ACTION_MOVE carries a new saved position so the pill moves without a restart.
        if (intent?.action == ACTION_MOVE) applySavedPosition()
        return START_STICKY
    }

    /** Re-reads the saved placement and moves the existing window to it. */
    private fun applySavedPosition() {
        val wm = windowManager ?: return
        val view = root ?: return
        val params = position ?: return
        val saved = OverlayPosition.load(this)
        params.gravity = saved.gravity
        params.x = dp(saved.xDp)
        params.y = dp(saved.yDp)
        try {
            wm.updateViewLayout(view, params)
        } catch (_: Exception) {
            // Window already gone; the sampler loop will stop the service.
        }
    }

    /** The user's saved choice, the Expert master switch and the permission all still hold. */
    private fun isStillWanted(): Boolean {
        if (!Settings.canDrawOverlays(this)) return false
        val settings = TvFeaturePreferences(this).load()
        return settings.enabled(TvFeature.STATUS_OVERLAY)
    }

    private fun showOverlay() {
        val wm = getSystemService(Context.WINDOW_SERVICE) as? WindowManager ?: return
        windowManager = wm

        // One fixed-height row, one short cell per reading, no panel behind it. The builder is
        // shared with OverlayRenderTest, which draws these very views to a bitmap: 1.2 passed
        // every assertion while drawing five vertical columns, so the layout is now checked as
        // pixels rather than only as source.
        val (container, rowHeight) = buildPill(this)
        // Wire the update map from the cells the builder created, in reading order.
        rows.clear()
        for (i in 0 until container.childCount) {
            val cell = container.getChildAt(i)
            val key = cell.tag as? String ?: continue
            rows[key] = cell as TextView
        }
        root = container

        val saved = OverlayPosition.load(this)
        val params = WindowManager.LayoutParams(
            // Explicit pixel width so no cell can be squeezed to nothing.
            (resources.displayMetrics.widthPixels * 8 / 10).coerceAtMost(resources.displayMetrics.widthPixels),
            rowHeight,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            android.graphics.PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = saved.gravity
            x = dp(saved.xDp)
            y = dp(saved.yDp)
        }
        position = params
        try {
            wm.addView(container, params)
        } catch (_: Exception) {
            // Permission revoked between the check and the add: stop rather than spin.
            stopSelf()
        }
    }

    private fun startSampling() {
        sampler?.cancel()
        sampler = scope.launch {
            var lastStorage = 0L
            var lastRam = 0L
            var storageMetric: OverlayMetric? = null
            var ramMetric: OverlayMetric? = null
            var temperatureMetric: OverlayMetric? = null
            var lastTemp = 0L
            var lastUsage = 0L
            while (isActive) {
                if (!isStillWanted()) {
                    stopSelf()
                    break
                }
                val now = SystemClock.elapsedRealtime()
                val processPrefs = ShizukuDiagnosticsPreferences(this@StatusOverlayService)
                val wantProcessCell = processPrefs.enabled && processPrefs.overlayProcesses && ShizukuDiagnostics.ready()
                if (rows.containsKey(OVERLAY_PROCESSES) != wantProcessCell) {
                    lastProcesses = 0L
                    removeOverlay()
                    showOverlay()
                }
                // Data use is read first and on its own: it must not wait behind the network
                // probe, and a failed probe must not blank it.
                if (lastUsage == 0L || now - lastUsage >= USAGE_INTERVAL_MS) {
                    lastUsage = now
                    updateUsage(withContext(Dispatchers.IO) { DataUsageTracker.sample(this@StatusOverlayService) })
                }
                try {
                    update("cpu", OverlaySampler.cpu())
                    if (wantProcessCell && (lastProcesses == 0L || now - lastProcesses >= PROCESS_INTERVAL_MS)) {
                        lastProcesses = now
                        val count = withContext(Dispatchers.IO) { ShizukuDiagnostics.read(this@StatusOverlayService).matchedPackages }
                        val stillReady = processPrefs.enabled && processPrefs.overlayProcesses && ShizukuDiagnostics.ready()
                        update(OVERLAY_PROCESSES, if (count == null || !stillReady) OverlayMetric("Apps", "--", Band.UNAVAILABLE, false)
                            else OverlayMetric("Apps", getString(R.string.shizuku_pill_count, count), Band.GOOD, true))
                    }
                    if (ramMetric == null || now - lastRam >= RAM_INTERVAL_MS) {
                        ramMetric = OverlaySampler.ram(this@StatusOverlayService)
                        lastRam = now
                        update("ram", ramMetric)
                    }
                    if (storageMetric == null || now - lastStorage >= STORAGE_INTERVAL_MS) {
                        storageMetric = OverlaySampler.storage(this@StatusOverlayService)
                        lastStorage = now
                        update("storage", storageMetric)
                    }
                    if (temperatureMetric == null || now - lastTemp >= TEMP_INTERVAL_MS) {
                        temperatureMetric = OverlaySampler.temperature()
                        lastTemp = now
                        update("temp", temperatureMetric)
                    }
                    // The network probe is the expensive one; keep it to the same cadence as
                    // the in-app pill rather than every CPU tick.
                    if (networkDue()) update("net", OverlaySampler.network(this@StatusOverlayService))
                    // The shield cell exists only when opted in; its readings are package-manager
                    // queries, so they run on a slow cadence instead of every CPU tick.
                    if (shieldDue()) update(OVERLAY_SHIELD, OverlaySampler.shield(this@StatusOverlayService))
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    // Keep the overlay alive with an honest unavailable label.
                    update("net", OverlayMetric("Net", "--", Band.UNAVAILABLE, false))
                }
                delay(CPU_INTERVAL_MS)
            }
        }
    }

    private var lastProcesses = 0L
    private var lastShield = 0L
    private fun shieldDue(): Boolean {
        if (!rows.containsKey(OVERLAY_SHIELD)) return false
        val now = SystemClock.elapsedRealtime()
        if (lastShield == 0L || now - lastShield >= SHIELD_INTERVAL_MS) {
            lastShield = now
            return true
        }
        return false
    }

    private var lastNetwork = 0L
    private fun networkDue(): Boolean {
        val now = SystemClock.elapsedRealtime()
        if (lastNetwork == 0L) {
            lastNetwork = now
            return true
        }
        if (now - lastNetwork >= NETWORK_INTERVAL_MS) {
            lastNetwork = now
            return true
        }
        return false
    }

    private fun update(key: String, metric: OverlayMetric) {
        val view = rows[key] ?: return
        val appearance = OverlayAppearance(this)
        view.text = (if (appearance.labels) "${key.uppercase()} " else "") + metric.value
        view.setTextColor(
            when (appearance.colour) {
                1 -> Color.WHITE
                2 -> Color.CYAN
                else -> when (metric.band) {
                Band.GOOD -> Color.rgb(0, 230, 118)
                Band.WARN -> Color.rgb(255, 214, 0)
                Band.BAD -> Color.rgb(255, 82, 82)
                Band.UNAVAILABLE -> Color.rgb(148, 163, 184)
                }
            }
        )
    }

    /**
     * Today's download and upload. Green and orange distinguish directions, not health bands.
     * Explicit monochrome appearance choices still override these colours.
     */
    private fun updateUsage(snapshot: DataUsageSnapshot) {
        val view = rows[OVERLAY_USAGE] ?: return
        val appearance = OverlayAppearance(this)
        view.text = styledUsage(if (snapshot.available) snapshot.today else null, appearance.labels, appearance.colour)
        view.setTextColor(if (appearance.colour == 2) Color.CYAN else if (snapshot.available || appearance.colour == 1) Color.WHITE else Color.rgb(148, 163, 184))
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun buildNotification(): Notification {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && manager != null) {
            if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                manager.createNotificationChannel(
                    NotificationChannel(CHANNEL_ID, getString(R.string.overlay_notification_channel), NotificationManager.IMPORTANCE_LOW)
                )
            }
        }
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
            Notification.Builder(this, CHANNEL_ID) else @Suppress("DEPRECATION") Notification.Builder(this)
        return builder
            .setContentTitle(getString(R.string.overlay_notification_title))
            .setContentText(getString(R.string.overlay_notification_text))
            .setSmallIcon(R.drawable.ic_tvguard_launcher)
            .setContentIntent(open)
            .setOngoing(true)
            .build()
    }

    override fun onDestroy() {
        if (sleepReceiverRegistered) {
            try {
                unregisterReceiver(sleepReceiver)
            } catch (_: Exception) {
                // Already unregistered.
            }
            sleepReceiverRegistered = false
        }
        // The pill is closing: keep what was counted up to this moment.
        DataUsageTracker.saveNow(this)
        sampler?.cancel()
        sampler = null
        scope.coroutineContext[Job]?.cancel()
        removeOverlay()
        OverlaySampler.resetCpuBaseline()
        super.onDestroy()
    }

    private fun removeOverlay() {
        val view = root
        val wm = windowManager
        if (view != null && wm != null) {
            try {
                wm.removeView(view)
            } catch (_: Exception) {
                // Already detached.
            }
        }
        root = null
        rows.clear()
    }

    companion object {
        const val ACTION_MOVE = "com.universalrp.tvguard.overlay.MOVE"

        private const val CHANNEL_ID = "tvguard_overlay"
        private const val NOTIFICATION_ID = 4211
        private const val CPU_INTERVAL_MS = 2_500L
        private const val RAM_INTERVAL_MS = 10_000L
        private const val STORAGE_INTERVAL_MS = 30_000L
        // Temperature changes slowly; there is no value in reading it more often.
        private const val TEMP_INTERVAL_MS = 20_000L
        private const val NETWORK_INTERVAL_MS = 15_000L
        private const val SHIELD_INTERVAL_MS = 60_000L
        private const val PROCESS_INTERVAL_MS = 30_000L
        // Reading Android's byte counters is cheap; five seconds keeps the figure moving
        // during a download without redrawing the strip on every processor tick.
        private const val USAGE_INTERVAL_MS = 5_000L

        /** True only when the saved settings ask for the overlay; the caller checks permission. */
        fun wanted(context: Context): Boolean {
            val settings = TvFeaturePreferences(context).load()
            return settings.enabled(TvFeature.STATUS_OVERLAY)
        }

        fun start(context: Context) {
            if (!Settings.canDrawOverlays(context)) return
            val intent = Intent(context, StatusOverlayService::class.java)
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) context.startForegroundService(intent)
                else context.startService(intent)
            } catch (_: Exception) {
                // Background start restrictions: the user can open the app to retry.
            }
        }

        /** Moves a running overlay to the freshly saved placement; harmless when stopped. */
        fun move(context: Context) {
            if (!Settings.canDrawOverlays(context)) return
            try {
                context.startService(Intent(context, StatusOverlayService::class.java).setAction(ACTION_MOVE))
            } catch (_: Exception) {
                // Service is not running; the position is applied next time it starts.
            }
        }

        fun stop(context: Context) {
            try {
                context.stopService(Intent(context, StatusOverlayService::class.java))
            } catch (_: Exception) {
                // Nothing running.
            }
        }

        /**
         * Reconciles the running state with the saved settings after Expert changes or a
         * permission grant. Stops the service when it is no longer wanted.
         */
        fun sync(context: Context) {
            if (wanted(context) && Settings.canDrawOverlays(context)) start(context) else stop(context)
        }

        /**
         * Applies a change to the pill's shape (the shield cell switched on or off): the cells are
         * built once in onCreate, so the window is rebuilt. A no-op when the pill is off.
         */
        fun restart(context: Context) {
            if (!wanted(context) || !Settings.canDrawOverlays(context)) return
            stop(context)
            sync(context)
        }
    }
}

/** Colour the directions separately in status-colour mode, without changing the text or counts. */
internal fun styledUsage(bytes: DataBytes?, labels: Boolean, colour: Int): CharSequence {
    val prefix = if (labels) "DATA " else ""
    val text = prefix + DataUsageFormat.pair(bytes)
    if (bytes == null || colour != 0) return text
    val down = "${DataUsageFormat.amount(bytes.down)} ↓"
    val up = "${DataUsageFormat.amount(bytes.up)} ↑"
    return SpannableString(text).apply {
        setSpan(ForegroundColorSpan(Color.rgb(0, 230, 118)), prefix.length, prefix.length + down.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        val start = prefix.length + down.length + 1
        setSpan(ForegroundColorSpan(Color.rgb(255, 183, 77)), start, start + up.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    }
}

/** Today's download and upload, directly to the right of internet quality. */
internal const val OVERLAY_USAGE = "usage"

/** The readings asked for; Wi-Fi strength is deliberately absent. */
// Left to right, exactly the order the readings were asked for.
internal val OVERLAY_METRICS = listOf("cpu", "ram", "storage", "temp", "net", OVERLAY_USAGE)

/** The opt-in sixth cell, appended on the right only when the Security audit's shield switch is on. */
internal const val OVERLAY_SHIELD = "shield"
internal const val OVERLAY_PROCESSES = "processes"

/**
 * Each cell's share of the strip, in proportion to the longest text it has to hold at 15sp.
 *
 * The data-use cell is by far the longest ("12.5 GB ↓ 1.25 GB ↑"), the processor cell the
 * shortest ("100%"). Equal shares would cut the long cells short while leaving the short ones
 * half empty; OverlayRenderTest lays the real views out and fails if any text does not fit.
 */
internal fun cellWeight(key: String): Float = when (key) {
    "cpu" -> 1f
    "ram" -> 1.45f
    // Wider than its English text needs: Android writes the unit in the TV's language.
    "storage" -> 1.75f
    "temp" -> 1.35f
    "net" -> 1.35f
    OVERLAY_USAGE -> 3.1f
    OVERLAY_SHIELD -> 1.75f
    OVERLAY_PROCESSES -> 1.5f
    else -> 1f
}

/**
 * Builds the pill: one fixed-height row, one weight-shared single-line cell per reading.
 *
 * Kept out of the service so it can be rendered off-device. The failure this guards against
 * is real: with WRAP_CONTENT cells, one long reading squeezed the rest until Android wrapped
 * them one character per line, which is what appeared on the TV.
 */
internal fun buildPill(context: Context): Pair<LinearLayout, Int> {
    val density = context.resources.displayMetrics.density
    fun px(dp: Int) = (dp * density).toInt()
    val appearance = OverlayAppearance(context)
    val rowHeight = px(if (appearance.size == 2) 38 else 30)
    val container = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(px(10), px(2), px(10), px(2))
    }
    // The shield is opt-in and saved in the Security audit; by default the pill has six cells.
    val showShield = SecurityAuditPreferences(context).overlayShield &&
        TvFeaturePreferences(context).load().enabled(TvFeature.SECURITY_AUDIT)
    val keys = if (showShield) OVERLAY_METRICS + OVERLAY_SHIELD else OVERLAY_METRICS
    val processPrefs = ShizukuDiagnosticsPreferences(context)
    val visibleKeys = if (processPrefs.enabled && processPrefs.overlayProcesses && ShizukuDiagnostics.ready()) keys + OVERLAY_PROCESSES else keys
    visibleKeys.forEach { key ->
        val label = TextView(context).apply {
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, when (appearance.size) { 0 -> 12f; 2 -> 18f; else -> 15f })
            text = "…"
            maxLines = 1
            isSingleLine = true
            ellipsize = android.text.TextUtils.TruncateAt.END
            gravity = Gravity.CENTER
            setPadding(px(8), 0, px(8), 0)
            layoutParams = LinearLayout.LayoutParams(0, rowHeight, cellWeight(key))
            // A shadow keeps it readable over bright video without a background panel.
            setShadowLayer(6f, 0f, 1f, Color.argb(255, 0, 0, 0))
        }
        label.tag = key
        container.addView(label)
    }
    return container to rowHeight
}

