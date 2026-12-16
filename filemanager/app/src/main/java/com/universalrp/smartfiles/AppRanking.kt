package com.universalrp.smartfiles

import android.app.AppOpsManager
import android.app.usage.StorageStatsManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Process
import android.os.storage.StorageManager
import android.provider.Settings
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import com.universalrp.smartfiles.core.Names
import kotlinx.coroutines.*
import java.io.File

private class AppSpace(val id: String, val name: String, val icon: android.graphics.Bitmap, val bytes: Long)

@Suppress("DEPRECATION")
internal fun usageAllowed(context: Context): Boolean =
    context.getSystemService(AppOpsManager::class.java)?.checkOpNoThrow(
        AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName) == AppOpsManager.MODE_ALLOWED

private suspend fun largestApps(context: Context, details: Boolean): List<AppSpace> {
    val pm = context.packageManager
    val manager = context.getSystemService(StorageStatsManager::class.java)
    val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    val candidates = pm.queryIntentActivities(intent, 0).map { it.activityInfo.applicationInfo }.distinctBy { it.packageName }
    val sizes = candidates.mapNotNull { app ->
        currentCoroutineContext().ensureActive()
        val bytes = if (details && manager != null) {
            try {
                val stats = manager.queryStatsForPackage(app.storageUuid ?: StorageManager.UUID_DEFAULT,
                    app.packageName, Process.myUserHandle())
                stats.appBytes + stats.dataBytes // dataBytes already includes the cache.
            } catch (_: Exception) { return@mapNotNull null }
        } else {
            File(app.sourceDir).length() + app.splitSourceDirs.orEmpty().sumOf { File(it).length() }
        }
        app to bytes
    }
    return sizes.sortedByDescending { it.second }.take(10).mapNotNull { (app, bytes) ->
        try { AppSpace(app.packageName, app.loadLabel(pm).toString(), app.loadIcon(pm).toBitmap(96, 96), bytes) }
        catch (_: Exception) { null }
    }
}

@Composable
fun AppRanking() {
    val context = LocalContext.current
    val details = remember(ui.resumes) { usageAllowed(context) }
    fun settings(intent: Intent) {
        if (runCatching { context.startActivity(intent) }.isFailure) ui.failed(tr("அமைப்புகள் கிடைக்கவில்லை", "Settings unavailable"))
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
        if (!details) {
            Text(tr("செயலிகளின் APK அளவு மட்டும். தரவு, தற்காலிக சேமிப்பையும் சேர்க்க பயன்பாட்டு அணுகலை அனுமதிக்கவும்.",
                "Launcher apps by APK size only. Allow Usage Access to include data and cache."))
            TextButton({ settings(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }) { Text(tr("பயன்பாட்டு அணுகல்", "Usage Access")) }
        } else Text(tr("செயலிகள், தரவு, தற்காலிக சேமிப்பு உட்பட", "Launcher apps including data and cache"))
        key(details, ui.resumes) {
            val apps by produceState<List<AppSpace>?>(null) {
                value = withContext(Dispatchers.IO) { largestApps(context, details) }
            }
            val rows = apps
            if (rows == null) LinearProgressIndicator()
            else if (rows.isEmpty()) Text(tr("அளவு கிடைக்கவில்லை", "App sizes unavailable"))
            else LazyColumn {
                itemsIndexed(rows, key = { _, app -> app.id }) { index, app ->
                    Row(Modifier.fillMaxWidth().clickable {
                        settings(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${app.id}")))
                    }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("${index + 1}.", Modifier.width(32.dp))
                        Image(app.icon.asImageBitmap(), null, Modifier.size(40.dp))
                        Text(app.name, Modifier.weight(1f).padding(horizontal = 10.dp))
                        Text(Names.size(app.bytes))
                    }
                }
            }
        }
    }
}
