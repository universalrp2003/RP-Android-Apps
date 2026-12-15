package com.universalrp.smartfiles

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.universalrp.smartfiles.core.Category
import com.universalrp.smartfiles.core.Names
import com.universalrp.updates.AppLanguageState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun Section(title: String) {
    Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 18.dp, bottom = 8.dp))
}

@Composable
fun Tile(modifier: Modifier, tag: String, onClick: () -> Unit, content: @Composable () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(14.dp),
        modifier = modifier.clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick).testTag(tag),
    ) { Box(Modifier.padding(14.dp)) { content() } }
}

@Composable
fun HomeScreen() {
    val context = LocalContext.current
    var menu by remember { mutableStateOf(false) }
    val volumes = remember(ui.resumes, ui.generation) { Hub.volumes }
    val totals by produceState<Map<Category, Media.Total>?>(null, ui.generation, ui.resumes, ui.showHidden) {
        value = withContext(Dispatchers.IO) { Media.totals(context, ui.showHidden) }
    }
    val binSize by produceState(-1L, ui.generation, ui.resumes) {
        value = withContext(Dispatchers.IO) { try { Hub.trash.totalSize() } catch (e: Exception) { -1L } }
    }
    Column(Modifier.fillMaxSize()) {
        Bar(tr("ஸ்மார்ட் கோப்பு மேலாளர்", "Smart File Manager"), onBack = null) {
            BarIcon(R.drawable.ic_search, tr("தேடு", "Search"), "search") { ui.push(Screen.Search) }
            TextButton(onClick = { AppLanguageState.toggle(context) }, modifier = Modifier.testTag("language")) { Text(tr("English", "தமிழ்")) }
            Box {
                BarIcon(R.drawable.ic_more, tr("மேலும்", "More"), "menu") { menu = true }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text(tr("அமைப்புகள்", "Settings")) }, onClick = { menu = false; ui.push(Screen.Settings) }, modifier = Modifier.testTag("openSettings"))
                    DropdownMenuItem(text = { Text(tr("பயன்பாட்டு வழிகாட்டி", "How to use")) }, onClick = { menu = false; ui.push(Screen.Guide) }, modifier = Modifier.testTag("openGuide"))
                    DropdownMenuItem(text = { Text(tr("இந்தச் செயலி பற்றி", "About")) }, onClick = { menu = false; ui.push(Screen.About) }, modifier = Modifier.testTag("openAbout"))
                }
            }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            Section(tr("சேமிப்பகம்", "Storage"))
            for (volume in volumes) {
                val total = volume.total
                val free = volume.free
                val used = (total - free).coerceAtLeast(0)
                Tile(Modifier.fillMaxWidth().padding(bottom = 10.dp), "volume:" + (if (volume.primary) "primary" else volume.root.name), { ui.openFolder(volume.root.path) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(painterResource(if (volume.primary) R.drawable.ic_phone else R.drawable.ic_sd), contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(32.dp))
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(volumeName(volume), style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(6.dp))
                            LinearProgressIndicator(
                                progress = { if (total > 0) used.toFloat() / total else 0f },
                                color = if (total > 0 && free < total / 10) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.fillMaxWidth().height(8.dp),
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                tr("${Names.size(total)} இல் ${Names.size(free)} காலி", "${Names.size(free)} free of ${Names.size(total)}"),
                                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            Section(tr("வகைகள்", "Categories"))
            val kinds = listOf(Category.IMAGE, Category.VIDEO, Category.AUDIO, Category.DOCUMENT, Category.ARCHIVE, Category.APK)
            for (pair in kinds.chunked(2)) {
                Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    for (kind in pair) {
                        val total = totals?.get(kind)
                        KindTile(Modifier.weight(1f), "kind:" + kind.name, categoryIcon(kind), categoryColor(kind), categoryName(kind),
                            if (total == null) "…" else tr("${total.count} கோப்புகள் · ${Names.size(total.bytes)}", "${total.count} files · ${Names.size(total.bytes)}")) { ui.push(Screen.Kind(kind)) }
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                KindTile(Modifier.weight(1f), "downloads", R.drawable.ic_download, MaterialTheme.colorScheme.primary, tr("பதிவிறக்கங்கள்", "Downloads"), tr("கோப்புறை", "Folder")) {
                    ui.openFolder(Media.downloads().path)
                }
                KindTile(Modifier.weight(1f), "recent", R.drawable.ic_recent, MaterialTheme.colorScheme.primary, categoryName(null), tr("கடைசியாக மாறியவை", "Last changed")) {
                    ui.push(Screen.Kind(null))
                }
            }

            if (ui.bookmarks.isNotEmpty()) {
                Section(tr("புக்மார்க்குகள்", "Bookmarks"))
                for (path in ui.bookmarks) {
                    Row(
                        Modifier.fillMaxWidth().clickable {
                            if (File(path).isDirectory) ui.openFolder(path) else ui.message = tr("இந்தக் கோப்புறை இப்போது இல்லை", "This folder is not there now")
                        }.testTag("bookmark:" + File(path).name).heightIn(min = 52.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(painterResource(R.drawable.ic_star), contentDescription = null, tint = Color(0xFFE0A100), modifier = Modifier.size(26.dp))
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(File(path).name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(path, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        BarIcon(R.drawable.ic_close, tr("புக்மார்க்கை நீக்கு", "Remove bookmark"), "unbookmark") { ui.setBookmark(path, false) }
                    }
                }
            }

            Section(tr("கருவிகள்", "Tools"))
            ToolRow(R.drawable.ic_delete, tr("மறுசுழற்சித் தொட்டி", "Recycle bin"), if (binSize > 0) Names.size(binSize) else if (binSize == 0L) tr("காலி", "Empty") else "", "openBin") { ui.push(Screen.Bin) }
            ui.tick
            ToolRow(R.drawable.ic_wifi, tr("வைஃபை பரிமாற்றம் (கணினிக்கு)", "Wi-Fi transfer (to a computer)"), if (Hub.wifi != null) tr("இயக்கத்தில்", "On") else tr("அணைக்கப்பட்டுள்ளது", "Off"), "openWifi") { ui.push(Screen.Wifi) }
            val active = Hub.engine.jobs.count { !it.finished }
            ToolRow(R.drawable.ic_tasks, tr("பணிகள்", "Tasks"), if (active > 0) tr("$active நடக்கிறது", "$active running") else "", "openTasks") { ui.push(Screen.Tasks) }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun KindTile(modifier: Modifier, tag: String, icon: Int, tint: Color, title: String, detail: String, onClick: () -> Unit) {
    Tile(modifier, tag, onClick) {
        Column {
            Icon(painterResource(icon), contentDescription = null, tint = tint, modifier = Modifier.size(28.dp))
            Spacer(Modifier.height(8.dp))
            Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun ToolRow(icon: Int, title: String, detail: String, tag: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).testTag(tag).heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(painterResource(icon), contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(26.dp))
        Spacer(Modifier.width(14.dp))
        Text(title, modifier = Modifier.weight(1f))
        Text(detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
