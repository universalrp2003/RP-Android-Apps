package com.rpideas.secretmessage.wifitest

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.rpideas.secretmessage.preview.BuildConfig
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import org.json.JSONArray

/**
 * Phone to Phone checking for its own newer release, and saying so once.
 *
 * The owner asked for this directly: *"Also need self update check and need to notify update
 * available notification"*. Before it, the only way to learn about a new build was to visit the
 * website or the Store and look — so a phone could sit on an old version indefinitely.
 *
 * Rules this follows, because a wrong update is worse than no update:
 *  - It reads the **public release list** and compares version numbers. It never trusts a URL from
 *    the response: the download link is built from this app's own tag prefix, and the person is
 *    sent to the release page to read the notes and the SHA-256.
 *  - It **never downloads or installs** anything. Android's own installer stays the only thing that
 *    installs an APK, and the person stays the only one who decides.
 *  - It runs at most once a day, in the background, and it is skipped entirely when Freeze is on —
 *    a frozen app sends nothing, including this.
 *  - It notifies at most once per version: an update the person has already seen is not announced
 *    again every day, because a notification that repeats stops being information.
 */
internal object SelfUpdate {

    /** The public releases this app comes from. */
    private const val REPO = "https://api.github.com/repos/universalrp2003/RP-Android-Apps/releases"
    private const val TAG_PREFIX = "phone-to-phone-v"

    /** Only the first page is read: this app's releases are the newest ones by a wide margin. */
    private const val PAGE_SIZE = 30

    /** The announcement channel. Silent: an update is news, not an interruption. */
    private const val CHANNEL = "chat_updates_v1"
    private const val NOTIFICATION_ID = 2911

    private const val PREFS = "self-update"
    private const val KEY_LAST_CHECK = "last-check"
    private const val KEY_ANNOUNCED = "announced-version"

    /** Once a day is plenty for an app that is updated when the owner ships something. */
    private const val CHECK_INTERVAL_MS = 24L * 60 * 60 * 1000

    /** The version this build is; null when the package manager cannot say. */
    private fun installedVersion(context: Context): String? = runCatching {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName
    }.getOrNull()

    /**
     * Check for a newer release, in the background, at most once a day.
     *
     * Called when the app comes to the foreground. Every failure is silent by design: a phone with
     * no network, a GitHub outage or a rate limit is not something the person needs to be told about
     * by the chat app, and a failed check must never look like "you are up to date".
     */
    fun checkInBackground(context: Context) {
        val app = context.applicationContext
        if (BuildConfig.APP_BRAND != "Phone to Phone" || AppSwitches.frozen(app)) return
        if (ContextCompat.checkSelfPermission(app, Manifest.permission.INTERNET) != PackageManager.PERMISSION_GRANTED) return
        val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        if (now - prefs.getLong(KEY_LAST_CHECK, 0L) < CHECK_INTERVAL_MS) return
        // Recorded before the request, so a screen that resumes repeatedly cannot start a loop.
        prefs.edit().putLong(KEY_LAST_CHECK, now).apply()
        thread(name = "phonetophone-self-update", isDaemon = true) {
            val latest = runCatching { latestRelease() }.getOrNull() ?: return@thread
            val installed = installedVersion(app) ?: return@thread
            if (!isNewer(installed, latest.version)) return@thread
            if (prefs.getString(KEY_ANNOUNCED, null) == latest.version) return@thread
            if (AppSwitches.frozen(app)) return@thread
            // A denied permission, disabled channel or notification error must not mark this
            // version as seen. The next eligible foreground check may try again.
            if (announce(app, latest)) prefs.edit().putString(KEY_ANNOUNCED, latest.version).apply()
        }
    }

    /** A public release: the version, and the page that carries its notes and SHA-256. */
    data class Release(val version: String, val page: String)

    /**
     * The newest published Phone to Phone release, or null when there is none to read.
     *
     * Drafts and pre-releases are ignored: a version somebody is still building is not an update.
     * The asset name is checked too, so a tag with no APK cannot become the "latest" answer.
     */
    internal fun latestRelease(): Release? {
        val connection = URL("$REPO?per_page=$PAGE_SIZE").openConnection() as HttpURLConnection
        connection.connectTimeout = 15_000
        connection.readTimeout = 15_000
        connection.instanceFollowRedirects = false
        connection.setRequestProperty("Accept", "application/vnd.github+json")
        val releases = try {
            if (connection.responseCode != 200) return null
            JSONArray(connection.inputStream.use { it.readBytes().toString(Charsets.UTF_8) })
        } finally {
            connection.disconnect()
        }
        var best: Release? = null
        for (index in 0 until releases.length()) {
            val release = releases.getJSONObject(index)
            if (release.optBoolean("draft") || release.optBoolean("prerelease")) continue
            val tag = release.optString("tag_name")
            if (!tag.startsWith(TAG_PREFIX)) continue
            val version = tag.removePrefix(TAG_PREFIX)
            if (!VERSION.matches(version)) continue
            val assets = release.optJSONArray("assets") ?: continue
            val hasApk = (0 until assets.length()).any {
                assets.getJSONObject(it).optString("name") == "Phone-to-Phone-v$version.apk"
            }
            if (!hasApk) continue
            if (best == null || compare(version, best.version) > 0) {
                best = Release(version, "https://github.com/universalrp2003/RP-Android-Apps/releases/tag/$tag")
            }
        }
        return best
    }

    private val VERSION = Regex("[0-9]+(?:\\.[0-9]+){1,3}")

    /** True when [candidate] is a later version than [installed]. Anything unreadable is "no". */
    internal fun isNewer(installed: String, candidate: String): Boolean {
        if (!VERSION.matches(installed) || !VERSION.matches(candidate)) return false
        return compare(candidate, installed) > 0
    }

    private fun compare(a: String, b: String): Int {
        val left = a.split('.').map { it.toLongOrNull() ?: 0L }
        val right = b.split('.').map { it.toLongOrNull() ?: 0L }
        for (index in 0 until maxOf(left.size, right.size)) {
            val result = left.getOrElse(index) { 0L }.compareTo(right.getOrElse(index) { 0L })
            if (result != 0) return result
        }
        return 0
    }

    /**
     * One silent notification: the version, and a tap that opens the release page.
     *
     * The tap opens the page in the browser rather than starting a download. That is deliberate:
     * the person reads what changed and the checksum first, and Android's installer stays the only
     * thing that installs anything.
     */
    private fun announce(context: Context, release: Release): Boolean {
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED) return false
        val manager = context.getSystemService(NotificationManager::class.java) ?: return false
        if (!manager.areNotificationsEnabled()) return false
        val channel = NotificationChannel(
            CHANNEL,
            "App updates · செயலி புதுப்பிப்பு",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            setSound(null, null)
            enableVibration(false)
            description = "A newer Phone to Phone is published. Tap to read what changed."
        }
        manager.createNotificationChannel(channel)
        if (manager.getNotificationChannel(CHANNEL).importance == NotificationManager.IMPORTANCE_NONE) return false
        val open = PendingIntent.getActivity(
            context,
            0,
            Intent(Intent.ACTION_VIEW, Uri.parse(release.page)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val tamil = Tr.tamil
        return runCatching { manager.notify(
            NOTIFICATION_ID,
            NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(android.R.drawable.stat_sys_download_done)
                .setContentTitle(if (tamil) "Phone to Phone ${release.version} வெளியிடப்பட்டது"
                    else "Phone to Phone ${release.version} is published")
                .setContentText(if (tamil) "தட்டி என்ன மாறியது, SHA-256 பார்க்கவும்"
                    else "Tap to read what changed and check the SHA-256")
                .setContentIntent(open)
                .setAutoCancel(true)
                .setOnlyAlertOnce(true)
                .setSilent(true)
                .build(),
        ); true }.getOrDefault(false)
    }
}
