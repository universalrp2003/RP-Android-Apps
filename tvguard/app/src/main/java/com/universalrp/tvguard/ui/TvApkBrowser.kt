package com.universalrp.tvguard.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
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
import com.universalrp.tvguard.R
import android.text.format.Formatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.file.Files
import java.nio.file.LinkOption
import java.util.ArrayDeque

internal data class ApkScanResult(val files: List<File>, val incomplete: Boolean)

/** Explicit bounded scan of primary shared storage, never follows links or opens APKs. */
internal object ApkScanner {
    fun scan(root: File): ApkScanResult {
        val base = root.canonicalFile
        require(base.isDirectory)
        val queue = ArrayDeque<Pair<File, Int>>()
        queue.add(base to 0)
        val found = mutableListOf<File>()
        var seen = 0
        var partial = false
        while (queue.isNotEmpty() && seen < 10_000 && found.size < 200) {
            if (Thread.currentThread().isInterrupted) throw InterruptedException()
            val (directory, depth) = queue.removeFirst()
            try {
                Files.newDirectoryStream(directory.toPath()).use { entries ->
                    for (path in entries) {
                        if (Thread.currentThread().isInterrupted) throw InterruptedException()
                        if (seen >= 10_000 || found.size >= 200) { partial = true; break }
                        seen++
                        if (Files.isSymbolicLink(path)) { partial = true; continue }
                        val file = path.toFile()
                        if (Files.isDirectory(path, LinkOption.NOFOLLOW_LINKS)) {
                            // Android restricts these app-private trees even with all-files access.
                            val rel = file.relativeTo(base).invariantSeparatorsPath
                            if (rel == "Android/data" || rel == "Android/obb") { partial = true; continue }
                            if (depth < 7) queue.add(file to depth + 1) else partial = true
                        } else if (file.name.endsWith(".apk", ignoreCase = true) && Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)) {
                            found.add(file)
                        }
                    }
                }
            } catch (cancelled: InterruptedException) { throw cancelled }
            catch (_: Exception) { partial = true }
        }
        if (queue.isNotEmpty()) partial = true
        return ApkScanResult(found.sortedBy { it.name.lowercase() }, partial)
    }
    fun validFile(root: File, file: File): Boolean = try {
        val base = root.canonicalFile.toPath()
        val path = file.canonicalFile.toPath()
        path.startsWith(base) && path != base && file.name.endsWith(".apk", ignoreCase = true) &&
            !Files.isSymbolicLink(file.toPath()) && Files.isRegularFile(file.toPath(), LinkOption.NOFOLLOW_LINKS)
    } catch (_: Exception) { false }
}

@Suppress("DEPRECATION")
@Composable
internal fun TvApkBrowser(context: Context, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val back = remember { FocusRequester() }
    val root = remember { Environment.getExternalStorageDirectory().canonicalFile }
    var rows by remember { mutableStateOf<List<File>>(emptyList()) }
    var incomplete by remember { mutableStateOf(false) }
    var status by remember { mutableIntStateOf(R.string.apk_scan_initial) }
    var chosen by remember { mutableStateOf<File?>(null) }
    var detail by remember { mutableStateOf("") }
    var scanJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    LaunchedEffect(Unit) { focusWhenReady(back) }
    fun refresh() {
        if (Build.VERSION.SDK_INT >= 30 && !Environment.isExternalStorageManager()) { status = R.string.apk_scan_permission; return }
        scanJob?.cancel()
        status = R.string.apk_scanning
        scanJob = scope.launch {
            try {
                val result = kotlinx.coroutines.runInterruptible(Dispatchers.IO) { ApkScanner.scan(root) }
                rows = result.files; incomplete = result.incomplete
                status = if (rows.isEmpty()) R.string.apk_scan_empty else R.string.apk_scan_done
            } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
            catch (_: Exception) { rows = emptyList(); incomplete = true; status = R.string.apk_scan_error }
        }
    }
    val selected = chosen
    if (selected != null) AlertDialog(
        onDismissRequest = { chosen = null },
        title = { Text(selected.name) },
        text = { Text(detail + "\n\n" + stringResource(R.string.apk_install_warning)) },
        confirmButton = { TvFocusButton(stringResource(R.string.apk_open_installer), {
            chosen = null
            if (ApkScanner.validFile(root, selected)) installLocalApk(context, selected)
            else android.widget.Toast.makeText(context, R.string.apk_scan_error, android.widget.Toast.LENGTH_LONG).show()
        }) },
        dismissButton = { TvFocusButton(stringResource(R.string.care_cancel), { chosen = null }) }
    )
    LazyColumn(Modifier.fillMaxSize().testTag("apk-list"), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { TvFocusButton(stringResource(R.string.back_to_tools), onBack, modifier = Modifier.focusRequester(back).testTag("apk-back")) }
        item { Text(stringResource(R.string.apk_title), color = Color.White, fontSize = 24.sp) }
        item { Text(stringResource(R.string.apk_explain), color = Color.LightGray, fontSize = 14.sp) }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TvFocusButton(stringResource(R.string.apk_refresh), { refresh() }, modifier = Modifier.testTag("apk-refresh"))
                if (Build.VERSION.SDK_INT >= 30) TvFocusButton(stringResource(R.string.care_download_access), {
                    try { context.startActivity(Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:${context.packageName}"))) }
                    catch (_: Exception) { status = R.string.care_settings_unavailable }
                })
            }
        }
        item { Text(stringResource(status), color = Color.LightGray, fontSize = 14.sp) }
        if (incomplete) item { Text(stringResource(R.string.apk_partial), color = Color.Yellow, fontSize = 14.sp) }
        items(rows, key = { it.path }) { file ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("${file.relativeTo(root).path} · ${Formatter.formatShortFileSize(context, file.length())}", color = Color.White, modifier = Modifier.weight(1f), fontSize = 14.sp)
                TvFocusButton(stringResource(R.string.apk_review), {
                    scope.launch {
                        val text = withContext(Dispatchers.IO) {
                            if (!ApkScanner.validFile(root, file)) null else try {
                                val info = context.packageManager.getPackageArchiveInfo(file.path, 0)
                                if (info == null) null else "${info.packageName}\n${info.versionName ?: "—"}"
                            } catch (_: Exception) { null }
                        }
                        detail = text ?: context.getString(R.string.apk_details_unknown)
                        chosen = file
                    }
                })
            }
        }
    }
}
