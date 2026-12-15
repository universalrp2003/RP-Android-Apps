package com.universalrp.smartfiles

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.universalrp.smartfiles.core.Category
import com.universalrp.smartfiles.core.Names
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

/** A bar that shows how much of something is used. */
@Composable
fun Meter(fraction: Float, color: Color, track: Color, modifier: Modifier = Modifier) {
    Box(modifier.height(8.dp).clip(RoundedCornerShape(50)).background(track)) {
        Box(Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).fillMaxHeight().background(color))
    }
}

private class HomeCell(val tag: String, val icon: Int, val color: Color, val title: String, val detail: String, val onClick: () -> Unit)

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
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxSize()) {
        Bar(tr("ஸ்மார்ட் கோப்பு மேலாளர்", "Smart File Manager"), onBack = null) {
            BarIcon(R.drawable.ic_search, tr("தேடு", "Search"), "search") { ui.openSearch() }
            BarIcon(R.drawable.ic_settings, tr("அமைப்புகள்", "Settings"), "settingsIcon") { ui.push(Screen.Settings) }
            Box {
                BarIcon(R.drawable.ic_more, tr("மேலும்", "More"), "menu") { menu = true }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text(tr("அமைப்புகள்", "Settings")) }, onClick = { menu = false; ui.push(Screen.Settings) }, modifier = Modifier.testTag("openSettings"))
                    DropdownMenuItem(text = { Text(tr("பயன்பாட்டு வழிகாட்டி", "How to use")) }, onClick = { menu = false; ui.push(Screen.Guide) }, modifier = Modifier.testTag("openGuide"))
                    DropdownMenuItem(text = { Text(tr("இந்தச் செயலி பற்றி", "About")) }, onClick = { menu = false; ui.push(Screen.About) }, modifier = Modifier.testTag("openAbout"))
                }
            }
        }
        // The scroll place lives in the app's state: after a folder or a tool, Back shows the home page where it was.
        Column(Modifier.weight(1f).verticalScroll(ui.homeScroll).padding(horizontal = 16.dp)) {
            Section(tr("சேமிப்பகம்", "Storage"))
            // A storage is a card in the app's own colour, so the first thing seen is how full the phone is.
            val card = if (ui.dark) colors.primaryContainer else colors.primary
            val onCard = if (ui.dark) colors.onPrimaryContainer else colors.onPrimary
            for (volume in volumes) {
                val total = volume.total
                val free = volume.free
                val used = (total - free).coerceAtLeast(0)
                val fraction = if (total > 0) used.toFloat() / total else 0f
                val nearlyFull = total > 0 && free < total / 10
                Surface(
                    color = card, shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp).clip(RoundedCornerShape(18.dp))
                        .returnFocus("home", "volume:" + volume.root.path)
                        .clickable { ui.lastOpened["home"] = "volume:" + volume.root.path; ui.openFolder(volume.root.path) }
                        .testTag("volume:" + (if (volume.primary) "primary" else volume.root.name)),
                ) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(48.dp).clip(CircleShape).background(onCard.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
                            Icon(painterResource(if (volume.primary) R.drawable.ic_phone else R.drawable.ic_sd), contentDescription = null, tint = onCard, modifier = Modifier.size(28.dp))
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(volumeName(volume), style = MaterialTheme.typography.titleMedium, color = onCard, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                if (total > 0) Text("${(fraction * 100).toInt()}%", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = onCard)
                            }
                            Spacer(Modifier.height(8.dp))
                            Meter(fraction, if (nearlyFull) Color(0xFFFFC107) else onCard, onCard.copy(alpha = 0.25f), Modifier.fillMaxWidth())
                            Spacer(Modifier.height(8.dp))
                            Text(
                                tr("${Names.size(total)} இல் ${Names.size(free)} காலி", "${Names.size(free)} free of ${Names.size(total)}"),
                                style = MaterialTheme.typography.bodyMedium, color = onCard,
                            )
                        }
                    }
                }
            }

            if (ui.bookmarks.isNotEmpty()) {
                Section(tr("புக்மார்க்குகள்", "Bookmarks"))
                for (path in ui.bookmarks) {
                    Row(
                        Modifier.fillMaxWidth().returnFocus("home", "bookmark:$path").clickable {
                            ui.lastOpened["home"] = "bookmark:$path"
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

            Section(tr("வகைகளும் கருவிகளும்", "Categories and tools"))
            val cells = ArrayList<HomeCell>()
            for (kind in listOf(Category.IMAGE, Category.VIDEO, Category.AUDIO, Category.DOCUMENT, Category.ARCHIVE, Category.APK)) {
                val total = totals?.get(kind)
                cells.add(HomeCell(
                    "kind:" + kind.name, categoryIcon(kind), badgeColor(kind), categoryName(kind),
                    if (total == null) "…" else tr("${total.count} கோப்புகள்", "${total.count} files") + "\n" + Names.size(total.bytes),
                ) { ui.push(Screen.Kind(kind)) })
            }
            cells.add(HomeCell("downloads", R.drawable.ic_download, Color(0xFF1E88E5), tr("பதிவிறக்கங்கள்", "Downloads"), tr("கோப்புறை", "Folder")) { ui.openFolder(Media.downloads().path) })
            cells.add(HomeCell("recent", R.drawable.ic_recent, Color(0xFF546E7A), categoryName(null), tr("கடைசியாக மாறியவை", "Last changed")) { ui.push(Screen.Kind(null)) })
            // The four tools stand in the same grid, right after "Recent": twelve cells, four full lines.
            ui.tick
            val active = Hub.engine.jobs.count { !it.finished }
            cells.add(HomeCell("openBin", R.drawable.ic_delete, Color(0xFF6D4C41), tr("மறுசுழற்சித் தொட்டி", "Recycle bin"),
                if (binSize > 0) Names.size(binSize) else if (binSize == 0L) tr("காலி", "Empty") else "…") { ui.push(Screen.Bin) })
            cells.add(HomeCell("openWifi", R.drawable.ic_wifi, Color(0xFF1E66D0), tr("வைஃபை பரிமாற்றம்", "Wi-Fi transfer"),
                if (Hub.wifi != null) tr("இயக்கத்தில்", "On") else tr("அணைக்கப்பட்டுள்ளது", "Off")) { ui.push(Screen.Wifi) })
            cells.add(HomeCell("openTasks", R.drawable.ic_tasks, Color(0xFFEF6C00), tr("பணிகள்", "Tasks"),
                if (active > 0) tr("$active நடக்கிறது", "$active running") else tr("எதுவும் இல்லை", "None running")) { ui.push(Screen.Tasks) })
            cells.add(HomeCell("homeSettings", R.drawable.ic_settings, Color(0xFF00796B), tr("அமைப்புகள்", "Settings"),
                tr("மொழி, நிறம்", "Language, colours")) { ui.push(Screen.Settings) })
            for (row in cells.chunked(3)) {
                Row(Modifier.fillMaxWidth()) {
                    for (cell in row) BadgeCell(Modifier.weight(1f), cell)
                    repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun BadgeCell(modifier: Modifier, cell: HomeCell) {
    Column(
        modifier.clip(RoundedCornerShape(14.dp)).returnFocus("home", cell.tag)
            .clickable { ui.lastOpened["home"] = cell.tag; cell.onClick() }.testTag(cell.tag).padding(horizontal = 4.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Badge(cell.icon, cell.color, 56.dp)
        Spacer(Modifier.height(8.dp))
        Text(cell.title, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(cell.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}
