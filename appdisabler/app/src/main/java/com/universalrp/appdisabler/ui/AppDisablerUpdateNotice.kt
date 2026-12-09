package com.universalrp.appdisabler.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.universalrp.appdisabler.data.isNewerUpdateVersion
import com.universalrp.updates.SisterApps
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** Read-only daily check for the official catalog; it never downloads or installs an APK. */
@Composable
internal fun AppDisablerUpdateNotice(tamilFirst: Boolean) {
    val context = LocalContext.current
    val app = remember(context.packageName) {
        SisterApps.byId("appdisabler")?.takeIf { it.packageName == context.packageName }
    } ?: return
    if (context.checkSelfPermission(android.Manifest.permission.INTERNET) != android.content.pm.PackageManager.PERMISSION_GRANTED) return

    val prefs = remember(context) {
        context.getSharedPreferences("website-update-appdisabler", Context.MODE_PRIVATE)
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    var resumeToken by remember { mutableIntStateOf(0) }
    var checking by remember { mutableStateOf(false) }
    var updateVersion by remember { mutableStateOf<String?>(null) }
    var openError by remember { mutableStateOf(false) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) resumeToken++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(lifecycleOwner) {
        snapshotFlow { resumeToken }.collect { token ->
            if (token == 0) return@collect
            val now = System.currentTimeMillis()
            val lastAttempt = prefs.getLong("last_attempt", 0L)
            if (checking || now < lastAttempt || now - lastAttempt < CHECK_INTERVAL_MS) return@collect

            // Persist before the network call so resume events cannot create a request loop.
            prefs.edit().putLong("last_attempt", now).apply()
            checking = true
            try {
                val latest = withContext(Dispatchers.IO) { catalogReleaseVersion(app.id, app.packageName, app.tagPrefix) }
                @Suppress("DEPRECATION")
                val installed = context.packageManager.getPackageInfo(context.packageName, 0).versionName
                    ?: return@collect
                if (isNewerUpdateVersion(latest, installed)) updateVersion = latest
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // Network/catalog errors are silent. Never report "up to date" on failed validation.
            } finally {
                checking = false
            }
        }
    }

    updateVersion?.let { version ->
        AlertDialog(
            onDismissRequest = { updateVersion = null; openError = false },
            title = { Text(if (tamilFirst) "புதுப்பிப்பு உள்ளது" else "Update available") },
            text = {
                Column {
                    Text(
                        if (tamilFirst) "புதிய பதிப்பு $version அதிகாரப்பூர்வ இணையதளத்தில் உள்ளது. உலாவியில் திறக்கலாம்; இந்தச் செயலி APK-ஐப் பதிவிறக்கவோ நிறுவவோ செய்யாது."
                        else "Version $version is listed in the official catalog. You can open the website in your browser; this app does not download or install APKs."
                    )
                    if (openError) Text(if (tamilFirst) "உலாவியைத் திறக்க முடியவில்லை." else "Could not open the browser.")
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (openOfficialWebsite(context)) {
                        updateVersion = null
                        openError = false
                    } else {
                        openError = true
                    }
                }) { Text(if (tamilFirst) "அதிகாரப்பூர்வ இணையதளத்தைத் திற" else "Open official website") }
            },
            dismissButton = {
                TextButton(onClick = { updateVersion = null; openError = false }) {
                    Text(if (tamilFirst) "பிறகு" else "Later")
                }
            },
        )
    }
}

private fun catalogReleaseVersion(appId: String, packageName: String, tagPrefix: String): String {
    val url = URL(SisterApps.OFFICIAL_WEBSITE_URL + "catalog-v2.json")
    val connection = url.openConnection() as HttpURLConnection
    connection.instanceFollowRedirects = false
    connection.requestMethod = "GET"
    connection.doOutput = false
    connection.connectTimeout = 12_000
    connection.readTimeout = 12_000
    connection.setRequestProperty("Accept", "application/json")
    connection.setRequestProperty("User-Agent", "RP-Android-Apps-read-only-update-check")
    try {
        check(connection.responseCode == HttpURLConnection.HTTP_OK) { "Official catalog unavailable" }
        val text = connection.inputStream.use { input ->
            val output = java.io.ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                check(output.size() + count <= MAX_CATALOG_BYTES) { "Catalog too large" }
                output.write(buffer, 0, count)
            }
            output.toString(Charsets.UTF_8.name())
        }
        val root = JSONObject(text)
        check(root.getInt("schema") == 1)
        val apps = root.getJSONArray("apps")
        val matches = (0 until apps.length()).map { apps.getJSONObject(it) }.filter { it.optString("id") == appId }
        check(matches.size == 1) { "App missing or duplicated in official catalog" }
        val entry = matches.single()
        check(entry.getString("packageName") == packageName)
        val version = entry.getString("version")
        check(isValidVersion(version))
        val tag = "$tagPrefix-v$version"
        val repo = SisterApps.GITHUB_REPO_URL
        check(entry.getString("releaseUrl") == "$repo/releases/tag/$tag")
        check(entry.getString("url") == "$repo/releases/download/$tag/System-App-Disabler-v$version.apk")
        check(entry.getLong("size") in 1..200_000_000L)
        check(entry.getString("sha256").matches(Regex("[a-f0-9]{64}")))
        return version
    } finally {
        connection.disconnect()
    }
}

private fun openOfficialWebsite(context: Context): Boolean = runCatching {
    context.startActivity(
        Intent(Intent.ACTION_VIEW, Uri.parse(SisterApps.OFFICIAL_WEBSITE_URL + "#st-appdisabler"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
    )
}.isSuccess

private fun isValidVersion(value: String): Boolean =
    value.length <= 64 && value.matches(Regex("[0-9]+(?:\\.[0-9]+){1,3}"))

private const val CHECK_INTERVAL_MS = 24L * 60 * 60 * 1000
private const val MAX_CATALOG_BYTES = 256 * 1024
