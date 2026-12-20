package com.universalrp.tvguard.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.universalrp.tvguard.R
import com.universalrp.tvguard.care.CareData
import com.universalrp.tvguard.care.CareSnapshot
import com.universalrp.tvguard.care.CleanupFile
import com.universalrp.tvguard.care.CleanupPreview
import com.universalrp.tvguard.overlay.OverlayAppearance
import com.universalrp.tvguard.overlay.StatusOverlayService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** No network upload or file scan runs until the user explicitly chooses it. */
@Composable
fun TvCareView(context: Context, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val back = remember { FocusRequester() }
    var refresh by remember { mutableIntStateOf(0) }
    val appearance = remember { OverlayAppearance(context) }
    var labels by remember { mutableStateOf(appearance.labels) }
    var overlaySize by remember { mutableIntStateOf(appearance.size) }
    var colour by remember { mutableIntStateOf(appearance.colour) }
    var snapshot by remember { mutableStateOf<CareSnapshot?>(null) }
    var reportVisible by remember { mutableStateOf(false) }
    var files by remember { mutableStateOf<List<CleanupFile>>(emptyList()) }
    var truncated by remember { mutableStateOf(false) }
    var pending by remember { mutableStateOf<CleanupFile?>(null) }
    var message by remember { mutableStateOf<Int?>(null) }
    val version = remember { try { context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty() } catch (_: Exception) { "Unknown" } }
    LaunchedEffect(Unit) { focusWhenReady(back) }
    LaunchedEffect(refresh) { snapshot = withContext(Dispatchers.IO) { CareData.snapshot(context) } }
    fun scan(uri: Uri) {
        scope.launch {
            try {
                val result = withContext(Dispatchers.IO) { CleanupPreview.list(context, uri) }
                files = result.files; truncated = result.truncated; message = null
            } catch (_: Exception) { files = emptyList(); truncated = false; message = R.string.care_scan_failed }
        }
    }
    val chooseFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) scan(uri)
    }
    val saveReport = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        val current = snapshot
        if (uri != null && current != null) scope.launch {
            val ok = withContext(Dispatchers.IO) {
                try { context.contentResolver.openOutputStream(uri)?.use { it.write(CareData.report(current, version).toByteArray(Charsets.UTF_8)) } != null }
                catch (_: Exception) { false }
            }
            message = if (ok) R.string.care_report_saved else R.string.care_report_failed
        }
    }
    fun openSettings(action: String) {
        try { context.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        catch (_: Exception) { message = R.string.care_settings_unavailable }
    }
    val chosen = pending
    if (chosen != null) {
        AlertDialog(
            onDismissRequest = { pending = null },
            title = { Text(stringResource(R.string.care_confirm_title)) },
            text = { Text(stringResource(R.string.care_confirm_text, chosen.name, CareData.size(chosen.bytes))) },
            confirmButton = { TvFocusButton(stringResource(R.string.care_delete), {
                pending = null
                scope.launch {
                    val ok = withContext(Dispatchers.IO) { try { CleanupPreview.delete(context, chosen) } catch (_: Exception) { false } }
                    message = if (ok) R.string.care_deleted else R.string.care_delete_failed
                    if (ok) files = files.filterNot { it.uri == chosen.uri }
                }
            }) },
            dismissButton = { TvFocusButton(stringResource(R.string.care_cancel), { pending = null }) }
        )
    }
    LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { TvFocusButton(stringResource(R.string.back_to_tools), onBack, modifier = Modifier.focusRequester(back)) }
        item { Text(stringResource(R.string.care_title), color = Color.White, fontSize = 24.sp) }
        item { Text(stringResource(R.string.care_summary), color = Color.LightGray, fontSize = 14.sp) }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TvFocusButton(stringResource(R.string.care_refresh), { refresh++ })
                TvFocusButton(stringResource(R.string.care_developer_settings), { openSettings(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS) })
                TvFocusButton(stringResource(R.string.care_storage_settings), { openSettings(Settings.ACTION_INTERNAL_STORAGE_SETTINGS) })
            }
        }
        val s = snapshot
        if (s != null) {
            item { Text(stringResource(R.string.care_ram, CareData.size(s.ramAvailable), CareData.size(s.ramTotal)), color = Color.White, fontSize = 16.sp) }
            item { Text(stringResource(R.string.care_data, CareData.size(s.dataAvailable), CareData.size(s.dataTotal)), color = Color.White, fontSize = 16.sp) }
            item { Text(stringResource(R.string.care_allocatable, CareData.size(s.allocatable)), color = Color.White, fontSize = 16.sp) }
            item { Text(stringResource(R.string.care_thermal_network, s.temperature ?: "—", s.network), color = Color.White, fontSize = 16.sp) }
            item { Text(stringResource(R.string.care_debug_values, CareData.flag(s.developer), CareData.flag(s.usb), CareData.flag(s.wireless), if (s.shizuku) "Ready" else "Not ready / unknown"), color = Color.White, fontSize = 16.sp) }
            item { Text(stringResource(R.string.care_debug_limit), color = Color.LightGray, fontSize = 14.sp) }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TvFocusButton(stringResource(R.string.care_preview_report), { reportVisible = !reportVisible })
                    if (reportVisible) TvFocusButton(stringResource(R.string.care_save_report), { saveReport.launch("tvguard-report.txt") })
                }
            }
            if (reportVisible) item { Text(CareData.report(s, version), color = Color.LightGray, fontSize = 14.sp) }
        } else item { Text(stringResource(R.string.care_loading), color = Color.LightGray) }
        item { Text(stringResource(R.string.care_overlay_title), color = Color.White, fontSize = 20.sp) }
        item { Text(stringResource(R.string.care_overlay_hint), color = Color.LightGray, fontSize = 14.sp) }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TvFocusButton(stringResource(if (labels) R.string.care_labels_on else R.string.care_labels_off), {
                    labels = !labels; appearance.labels = labels; StatusOverlayService.restart(context)
                })
                TvFocusButton(stringResource(R.string.care_size, stringResource(when (overlaySize) { 0 -> R.string.care_small; 2 -> R.string.care_large; else -> R.string.care_medium })), {
                    overlaySize = (overlaySize + 1) % 3; appearance.size = overlaySize; StatusOverlayService.restart(context)
                })
                TvFocusButton(stringResource(R.string.care_colour, stringResource(when (colour) { 1 -> R.string.care_white; 2 -> R.string.care_cyan; else -> R.string.care_status_colours })), {
                    colour = (colour + 1) % 3; appearance.colour = colour; StatusOverlayService.restart(context)
                })
            }
        }
        item { Text(stringResource(R.string.care_cleanup_title), color = Color.White, fontSize = 20.sp) }
        item { Text(stringResource(R.string.care_cleanup_explain), color = Color.LightGray, fontSize = 14.sp) }
        item { TvFocusButton(stringResource(R.string.care_choose_folder), { try { chooseFolder.launch(null) } catch (_: Exception) { message = R.string.care_settings_unavailable } }) }
        if (truncated) item { Text(stringResource(R.string.care_scan_truncated), color = Color.Yellow) }
        message?.let { id -> item { Text(stringResource(id), color = Color.Yellow) } }
        items(files, key = { it.uri.toString() }) { file ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("${file.name} · ${CareData.size(file.bytes)}", color = Color.White, fontSize = 15.sp, modifier = Modifier.weight(1f))
                if (file.canDelete) TvFocusButton(stringResource(R.string.care_delete), { pending = file })
                else Text(stringResource(R.string.care_delete_unavailable), color = Color.LightGray, fontSize = 13.sp)
            }
        }
    }
}
