package com.universalrp.tvguard.ui

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.os.Process
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.universalrp.tvguard.R
import com.universalrp.tvguard.launcher.LaunchableApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible

@Suppress("DEPRECATION")
private fun hasUsageAccess(context: Context): Boolean = try {
    val ops = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
    ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName) == AppOpsManager.MODE_ALLOWED
} catch (_: Exception) { false }

/** Activity history only; never presented as live tasks or processes. */
internal fun recentApps(context: Context, apps: List<LaunchableApp>): Pair<List<LaunchableApp>, Boolean> {
    val now = System.currentTimeMillis()
    val cutoff = now - 7L * 24 * 60 * 60 * 1000
    val known = apps.associateBy { it.packageName }
    val last = mutableMapOf<String, Long>()
    // Local records cover only successful launches initiated by TV Guard.
    context.getSharedPreferences("launcher_recent_history", Context.MODE_PRIVATE).all.forEach { (pkg, value) ->
        if (pkg in known && value is Long && value in cutoff..now) last[pkg] = value
    }
    var partial = false
    if (hasUsageAccess(context)) {
        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
        if (usm != null) {
            // Some TV firmware reports aggregate usage but no activity events.
            try {
                usm.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, cutoff, now)?.forEach { stat ->
                    if (stat.packageName in known && stat.lastTimeUsed in cutoff..now)
                        last[stat.packageName] = maxOf(last[stat.packageName] ?: 0L, stat.lastTimeUsed)
                }
                // Query newest day first: a full event buffer must not hide recent activity.
                var dayEnd = now
                var count = 0
                while (dayEnd > cutoff && count < 50_000) {
                    val dayStart = maxOf(cutoff, dayEnd - 24L * 60 * 60 * 1000)
                    val events = usm.queryEvents(dayStart, dayEnd)
                    val event = UsageEvents.Event()
                    while (events != null && count < 50_000 && events.hasNextEvent()) {
                        if (Thread.currentThread().isInterrupted) throw InterruptedException()
                        events.getNextEvent(event); count++
                        val pkg = event.packageName
                        if (event.eventType == UsageEvents.Event.ACTIVITY_RESUMED && pkg in known)
                            last[pkg] = maxOf(last[pkg] ?: 0L, event.timeStamp)
                    }
                    if (events != null && events.hasNextEvent()) partial = true
                    dayEnd = dayStart
                }
                if (dayEnd > cutoff) partial = true
            } catch (interrupted: InterruptedException) { throw interrupted }
            catch (_: Exception) { partial = true }
        } else partial = true
    }
    return last.entries.sortedByDescending { it.value }.take(30).mapNotNull { known[it.key] } to partial
}

@Composable
internal fun TvRecentApps(context: Context, apps: List<LaunchableApp>, onOpen: (String) -> Unit, onDismiss: () -> Unit) {
    val close = remember { FocusRequester() }
    var hasAccess by remember { mutableStateOf(false) }
    var partial by remember { mutableStateOf(false) }
    var results by remember { mutableStateOf<List<LaunchableApp>>(emptyList()) }
    var refresh by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { focusWhenReady(close) }
    LaunchedEffect(refresh, apps) {
        hasAccess = hasUsageAccess(context)
        results = emptyList(); partial = false
        try {
            val result = runInterruptible(Dispatchers.IO) { recentApps(context, apps) }
            results = result.first; partial = result.second
        } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
        catch (_: Exception) { results = emptyList() }
    }
    Dialog(onDismissRequest = onDismiss) {
        LazyColumn(Modifier.fillMaxWidth().height(480.dp).background(Color(0xFF111827), RoundedCornerShape(14.dp)).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item { TvFocusButton(stringResource(R.string.care_cancel), onDismiss, modifier = Modifier.focusRequester(close).testTag("recent-close")) }
            item { Text(stringResource(R.string.recent_title), color = Color.White, fontSize = 22.sp) }
            item { Text(stringResource(R.string.recent_explain), color = Color.LightGray, fontSize = 14.sp) }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TvFocusButton(stringResource(R.string.care_refresh), { refresh++ })
                    if (!hasAccess) TvFocusButton(stringResource(R.string.recent_usage_settings), {
                        try { context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) } catch (_: Exception) { }
                    })
                }
            }
            if (!hasAccess) item { Text(stringResource(R.string.recent_permission), color = Color.Yellow) }
            if (results.isEmpty()) item { Text(stringResource(R.string.recent_empty), color = Color.LightGray) }
            if (partial) item { Text(stringResource(R.string.recent_partial), color = Color.Yellow) }
            items(results, key = { it.packageName }) { app ->
                TvFocusButton(app.appName, { onDismiss(); onOpen(app.packageName) }, modifier = Modifier.fillMaxWidth())
            }
        }
    }
}
