package com.universalrp.smartgallery

import android.app.job.*
import android.content.*
import androidx.lifecycle.lifecycleScope
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*

private const val JOB = 408
private const val DAY = 86400000L
private val Context.bin get() = getSharedPreferences("bin", Context.MODE_PRIVATE)
internal fun due(start: Long, days: Int, now: Long) = days in 1..30 && start > 0 && now - start >= days * DAY

// Bind retention to one particular trash event. Never infer its age from a photo's EXIF date.
internal fun Context.rememberBinEvent(ids: List<String>, restored: Boolean) {
    val now = System.currentTimeMillis()
    val edit = bin.edit()
    ids.forEach { if (restored) edit.remove(it) else edit.putLong(it, now) }
    edit.apply()
}

private fun Context.schedule(days: Int): Boolean {
    val jobs = getSystemService(JobScheduler::class.java) ?: return false
    if (days == 0) jobs.cancel(JOB) else {
        val job = JobInfo.Builder(JOB, ComponentName(this, BinJob::class.java))
            .setPersisted(true).setPeriodic(6*3600000L).build()
        if (jobs.schedule(job) != JobScheduler.RESULT_SUCCESS) return false
    }
    bin.edit().putInt("days", days).apply()
    return true
}

class BinJob : JobService() {
    private var task: Job? = null
    override fun onStartJob(params: JobParameters): Boolean {
        if (Build.VERSION.SDK_INT < 30) return false
        task = CoroutineScope(Dispatchers.IO).launch {
            try {
                val days = bin.getInt("days", 0)
                if (days > 0) for (s in contentResolver.library(true)) {
                    ensureActive()
                    purgeIfDue(s, days, System.currentTimeMillis())
                }
            } catch (_: Exception) { /* Leave media untouched on unavailable storage. */ }
            if (isActive) jobFinished(params, false)
        }
        return true
    }
    override fun onStopJob(params: JobParameters): Boolean { task?.cancel(); return true }
}

@androidx.annotation.RequiresApi(30)
internal fun Context.purgeIfDue(s: Shot, days: Int, now: Long): Boolean {
    val at = bin.getLong(s.id, 0)
    if (!due(at, days, now) || !s.sameEvent(at) || bin.getInt("days", 0) != days) return false
    // Enforce state at write time. Restored items must not be removed even after a stale query.
    val deleted = runCatching {
        contentResolver.delete(s.uri, Bundle().apply {
            putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, MediaStore.MATCH_ONLY)
            putString(ContentResolver.QUERY_ARG_SQL_SELECTION, "is_trashed=1 AND date_expires=?")
            putStringArray(ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, arrayOf(s.expires.toString()))
        })
    }.getOrDefault(0)
    if (deleted == 1) bin.edit().remove(s.id).apply()
    return deleted == 1
}

// Standard MediaStore trash expires after 30 days. Nonstandard providers are left to Android.
private fun Shot.sameEvent(at: Long) = kotlin.math.abs(expires * 1000L - 30 * DAY - at) < 60000L

@Composable internal fun MainActivity.BinPanel(all: List<Shot>, refresh: () -> Unit) {
    if (Build.VERSION.SDK_INT < 30) return
    var days by remember { mutableIntStateOf(bin.getInt("days", 0)) }
    var options by remember { mutableStateOf(false) }
    var proposed by remember { mutableIntStateOf(days) }
    var pending by remember { mutableStateOf<List<Shot>>(emptyList()) }
    val expired = remember(all, days) { all.filter {
        val at = bin.getLong(it.id, 0)
        due(at, days, System.currentTimeMillis()) && it.sameEvent(at)
    } }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { refresh() }
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button({ pending = all.take(2000) }, enabled = all.isNotEmpty(), colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)) {
            Text(tr("Empty bin", "முழுவதும் நீக்கு") + " (${all.size})")
        }
        OutlinedButton({ proposed = days; options = true }) {
            Text(tr("Auto-delete", "தானாக நீக்கு") + " · " + if (days == 0) tr("System", "சாதனம்") else "$days d")
        }
    }
    if (expired.isNotEmpty()) TextButton({ pending = expired.take(2000) }) {
        Text(tr("Review due items", "காலாவதி பட்டியல்") + " (${expired.size})")
    }
    if (options) AlertDialog({ options = false }, title = { Text(tr("Auto-delete", "தானாக நீக்கு")) }, text = {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            Text(if (proposed == 0) tr("Android default only", "சாதன அமைப்பு") else "$proposed " + tr("days after moving to bin", "நாட்கள் கழித்து"))
            Slider(proposed.toFloat(), { proposed = it.toInt() }, valueRange = 0f..30f, steps = 29)
            Text(tr("0 = Android only. A shorter period permanently deletes eligible items binned through this app, including older tracked items. Checked periodically. Android may require approval for other apps’ files. Its own expiry still applies.",
                "0 = சாதனம் மட்டும். இச்செயலியில் குப்பைக்கு அனுப்பிய கோப்புகள் தேர்ந்த நாட்களுக்குப் பிறகு நிரந்தரமாக நீக்கப்படும். பிற கோப்புகளுக்கு அனுமதி தேவைப்படலாம். சாதனத்தின் காலக்கெடு தொடரும்."))
        }
    }, confirmButton = { TextButton({
        if (runCatching { schedule(proposed) }.getOrDefault(false)) days = proposed
        else Toast.makeText(this@BinPanel, "Scheduling unavailable", Toast.LENGTH_LONG).show()
        options = false
    }) { Text(tr("Save", "சேமி")) } }, dismissButton = { TextButton({ options = false }) { Text(tr("Cancel", "ரத்து")) } })
    if (pending.isNotEmpty()) AlertDialog({ pending = emptyList() }, title = { Text(tr("Delete permanently?", "நிரந்தரமாக நீக்கவா?")) },
        text = { Column(Modifier.heightIn(max = 280.dp).verticalScroll(rememberScrollState())) {
            Text("${pending.size} " + tr("items from the bin, including items outside this search. Cannot be undone.", "கோப்புகள். தேடலுக்கு வெளியேயும் நீக்கப்படும். மீட்டெடுக்க முடியாது."))
            pending.take(20).forEach { Text(it.name) }
        } }, confirmButton = { TextButton({
            val targets = pending
            pending = emptyList()
            val requested = targets.associate { it.id to it.expires }
            requestPurge(requested) { launcher.launch(it) }
        }) { Text(tr("Delete permanently", "நிரந்தரமாக நீக்கு")) } }, dismissButton = { TextButton({ pending = emptyList() }) { Text(tr("Cancel", "ரத்து")) } })
}

@androidx.annotation.RequiresApi(30)
private fun MainActivity.requestPurge(targets: Map<String,Long>, launch: (IntentSenderRequest) -> Unit) {
    lifecycleScope.launch {
        runCatching {
            val uris = withContext(Dispatchers.IO) { contentResolver.library(true).filter { targets[it.id] == it.expires }.map { it.uri } }
            check(uris.isNotEmpty())
            launch(IntentSenderRequest.Builder(MediaStore.createDeleteRequest(contentResolver, uris)).build())
        }.onFailure { Toast.makeText(this@requestPurge, "Bin changed or deletion unavailable", Toast.LENGTH_LONG).show() }
    }
}
