package com.universalrp.smartfiles

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.universalrp.smartfiles.core.Category
import com.universalrp.smartfiles.core.Item
import com.universalrp.smartfiles.core.Job
import com.universalrp.smartfiles.core.JobState
import com.universalrp.smartfiles.core.Names
import com.universalrp.smartfiles.core.Search
import com.universalrp.smartfiles.core.Trash
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.io.File

/** A list of files from anywhere on the phone, with the same ticking and actions as a folder. */
@Composable
private fun FoundList(list: List<Item>, modifier: Modifier, place: String, onApk: (File) -> Unit) {
    val context = LocalContext.current
    // The list comes back where it was left, after a file was looked at or another screen was opened.
    val state = remember(place) {
        val saved = ui.listPlaces[place]
        LazyListState(saved?.first ?: 0, saved?.second ?: 0)
    }
    DisposableEffect(place) {
        onDispose { ui.listPlaces[place] = state.firstVisibleItemIndex to state.firstVisibleItemScrollOffset }
    }
    KeepTickedInView(state, list)
    LazyColumn(modifier.testTag("fileList"), state = state) {
        items(list, key = { it.ref }) { item ->
            val selecting = ui.selected.isNotEmpty()
            FileRow(
                item, itemSubtitle(item, withFolder = true),
                selected = ui.selected.containsKey(item.ref), selecting = selecting,
                onClick = {
                    when {
                        selecting -> ui.toggle(item)
                        item.isDir -> ui.openFolder(item.ref)
                        else -> openItem(context, item, onApk)
                    }
                },
                onLong = { ui.toggle(item) },
                place = place,
            )
        }
    }
}

@Composable
private fun SelectionBack() {
    BackHandler { if (ui.selected.isNotEmpty()) ui.selected.clear() else ui.pop() }
}

@Composable
fun KindScreen(category: Category?) {
    val context = LocalContext.current
    var list by remember(category) { mutableStateOf<List<Item>?>(null) }
    var apk by remember { mutableStateOf<File?>(null) }
    LaunchedEffect(category, ui.generation, ui.showHidden) {
        val hidden = ui.showHidden
        list = withContext(Dispatchers.IO) {
            if (category == null) Media.recent(context, hidden) else Media.files(context, category, hidden)
        }
    }
    SelectionBack()
    Column(Modifier.fillMaxSize()) {
        Bar(categoryName(category), onBack = { if (ui.selected.isNotEmpty()) ui.selected.clear() else ui.pop() })
        val shown = list
        when {
            shown == null -> Text(tr("படிக்கிறது…", "Reading…"), modifier = Modifier.weight(1f).padding(24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            shown.isEmpty() -> Text(
                tr("இங்கே எதுவும் இல்லை. புதிய கோப்புகள் ஆண்ட்ராய்டின் பட்டியலில் சேர சிறிது நேரம் ஆகலாம்.", "Nothing here. New files can take a moment to reach Android's index."),
                modifier = Modifier.weight(1f).padding(24.dp).testTag("emptyKind"), color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            else -> FoundList(shown, Modifier.weight(1f), "kind:" + (category?.name ?: "recent")) { apk = it }
        }
        if (ui.selected.isNotEmpty()) SelectionBar(folder = null)
    }
    apk?.let { file -> ApkDialog(file) { apk = null } }
}

@Composable
fun SearchScreen() {
    val here = ui.current?.path?.takeIf { File(it).isDirectory }
    // Kept in the app's state: after a found file was looked at, the search is still there.
    val query = ui.searchQuery
    var everywhere by remember { mutableStateOf(here == null) }
    var results by remember { mutableStateOf(listOf<Item>()) }
    var searching by remember { mutableStateOf(false) }
    var cut by remember { mutableStateOf(false) }
    var apk by remember { mutableStateOf<File?>(null) }
    LaunchedEffect(query, everywhere, ui.generation, ui.showHidden) {
        val text = query.trim()
        results = emptyList()
        cut = false
        if (text.isEmpty()) {
            searching = false
            return@LaunchedEffect
        }
        delay(350)
        searching = true
        val hidden = ui.showHidden
        val roots = if (everywhere || here == null) Hub.volumes.map { it.root.path } else listOf(here)
        val complete = withContext(Dispatchers.IO) {
            val scope = this
            val found = ArrayList<Item>()
            var shownAt = 0L
            var whole = true
            for (root in roots) {
                if (!scope.isActive || found.size >= Search.LIMIT) break
                val finished = Search.run(Hub.local, root, text, hidden, { !scope.isActive }) { item ->
                    found.add(item)
                    val now = System.currentTimeMillis()
                    if (now - shownAt > 300) {
                        shownAt = now
                        results = found.toList()
                    }
                }
                if (!finished) whole = false
            }
            if (scope.isActive) results = found.take(Search.LIMIT)
            whole
        }
        cut = !complete
        searching = false
    }
    SelectionBack()
    Column(Modifier.fillMaxSize()) {
        Bar(tr("தேடு", "Search"), onBack = { if (ui.selected.isNotEmpty()) ui.selected.clear() else ui.pop() })
        OutlinedTextField(
            value = query, onValueChange = { ui.searchQuery = it }, singleLine = true,
            label = { Text(tr("கோப்பு அல்லது கோப்புறையின் பெயர்", "Name of a file or folder")) },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp).testTag("searchField"),
        )
        Row(Modifier.padding(horizontal = 12.dp)) {
            if (here != null) Pill(tr("இந்தக் கோப்புறையில்", "In this folder"), !everywhere, "scopeHere") { everywhere = false }
            Pill(tr("முழு போனிலும்", "On the whole phone"), everywhere, "scopeAll") { everywhere = true }
        }
        Text(
            when {
                query.isBlank() -> tr("சொற்களை எந்த வரிசையிலும் எழுதலாம். * மற்றும் ? பயன்படுத்தலாம்: *.pdf", "Words can be in any order. * and ? work too: *.pdf")
                searching -> tr("தேடுகிறது… ${results.size} கிடைத்தது", "Searching… ${results.size} found")
                cut -> tr("முதல் ${Search.LIMIT} முடிவுகள் மட்டும் காட்டப்படுகின்றன", "Only the first ${Search.LIMIT} results are shown")
                results.isEmpty() -> tr("எதுவும் கிடைக்கவில்லை", "Nothing found")
                else -> tr("${results.size} கிடைத்தது", "${results.size} found")
            },
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp).testTag("searchStatus"),
        )
        FoundList(results, Modifier.weight(1f), "search") { apk = it }
        if (ui.selected.isNotEmpty()) SelectionBar(folder = null)
    }
    apk?.let { file -> ApkDialog(file) { apk = null } }
}

@Composable
fun BinScreen() {
    var entries by remember { mutableStateOf<List<Trash.Entry>?>(null) }
    var picked by remember { mutableStateOf(setOf<String>()) }
    var confirm by remember { mutableStateOf<List<Trash.Entry>?>(null) }
    val days = Hub.store.binDays
    LaunchedEffect(ui.generation) {
        entries = withContext(Dispatchers.IO) { try { Hub.trash.list().sortedByDescending { it.deletedAt } } catch (e: Exception) { emptyList() } }
        picked = emptySet()
    }
    BackHandler { if (picked.isNotEmpty()) picked = emptySet() else ui.pop() }
    val list = entries
    Column(Modifier.fillMaxSize()) {
        Bar(tr("மறுசுழற்சித் தொட்டி", "Recycle bin"), onBack = { if (picked.isNotEmpty()) picked = emptySet() else ui.pop() }) {
            if (!list.isNullOrEmpty()) TextButton(onClick = { confirm = list }, modifier = Modifier.testTag("emptyBin")) { Text(tr("காலி செய்", "Empty"), color = MaterialTheme.colorScheme.error) }
        }
        // How long things are kept is chosen in Settings; here one line says it and leads there.
        Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (days > 0) tr("நீக்கியவை $days நாள் இங்கே இருக்கும்.", "Deleted items stay here for $days days.")
                else tr("நீங்கள் காலி செய்யும் வரை நீக்கியவை இங்கே இருக்கும்.", "Deleted items stay here until you empty the bin."),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f).testTag("binKeeps"),
            )
            TextButton(onClick = { ui.push(Screen.Settings) }, modifier = Modifier.testTag("binSettings")) { Text(tr("மாற்று", "Change")) }
        }
        HorizontalDivider()
        when {
            list == null -> Text(tr("படிக்கிறது…", "Reading…"), modifier = Modifier.weight(1f).padding(24.dp))
            list.isEmpty() -> Text(tr("தொட்டி காலியாக உள்ளது", "The bin is empty"), modifier = Modifier.weight(1f).padding(24.dp).testTag("binEmpty"), color = MaterialTheme.colorScheme.onSurfaceVariant)
            else -> LazyColumn(Modifier.weight(1f).testTag("binList")) {
                items(list, key = { it.bin.path + "/" + it.id }) { entry ->
                    val key = entry.bin.path + "/" + entry.id
                    val on = key in picked
                    val left = if (days > 0) (days - (System.currentTimeMillis() - entry.deletedAt) / 86_400_000L).coerceAtLeast(0L) else -1L
                    val item = Item(entry.payload.path, entry.name, entry.isDir, entry.size, entry.deletedAt)
                    FileRow(
                        item,
                        Names.size(entry.size) + " · " + (File(entry.originalPath).parent ?: "") + (if (left >= 0) " · " + tr("$left நாளில் நீங்கும்", "goes in $left days") else ""),
                        selected = on, selecting = picked.isNotEmpty(),
                        onClick = { picked = if (on) picked - key else picked + key },
                        onLong = { picked = if (on) picked - key else picked + key },
                    ) {
                        // One tap for one item; tapping the row itself ticks it, for several at once.
                        IconButton(onClick = { Hub.restore(listOf(entry)) }, modifier = Modifier.testTag("restore:" + entry.name)) {
                            Icon(painterResource(R.drawable.ic_restore), contentDescription = tr("மீட்டெடு", "Restore"), tint = MaterialTheme.colorScheme.primary)
                        }
                        IconButton(onClick = { confirm = listOf(entry) }, modifier = Modifier.testTag("forget:" + entry.name)) {
                            Icon(painterResource(R.drawable.ic_delete), contentDescription = tr("நிரந்தரமாக நீக்கு", "Delete for good"), tint = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }
        if (picked.isNotEmpty() && list != null) {
            val chosen = list.filter { (it.bin.path + "/" + it.id) in picked }
            Surface(color = MaterialTheme.colorScheme.secondaryContainer, modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.padding(horizontal = 12.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { Hub.restore(chosen); picked = emptySet() }, modifier = Modifier.testTag("binRestore")) { Text(tr("மீட்டெடு (${chosen.size})", "Restore (${chosen.size})")) }
                    OutlinedButton(onClick = { confirm = chosen }, modifier = Modifier.testTag("binDelete")) { Text(tr("நிரந்தரமாக நீக்கு", "Delete for good"), color = MaterialTheme.colorScheme.error) }
                }
            }
        }
    }
    confirm?.let { doomed ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text(if (doomed.size == 1) tr("\"${doomed[0].name}\" நிரந்தரமாக நீக்கவா?", "Delete \"${doomed[0].name}\" for good?") else tr("${doomed.size} உருப்படிகளை நிரந்தரமாக நீக்கவா?", "Delete ${doomed.size} items for good?")) },
            text = { Text(tr("இதைத் திரும்பப் பெற முடியாது. விடுபடும் இடம்: ", "This cannot be undone. Room set free: ") + Names.size(doomed.sumOf { it.size })) },
            confirmButton = { TextButton(onClick = { Hub.emptyBin(doomed); confirm = null; picked = emptySet() }, modifier = Modifier.testTag("binDeleteOk")) { Text(tr("நீக்கு", "Delete"), color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text(tr("ரத்து", "Cancel")) } },
        )
    }
}

private fun duration(seconds: Long): String = when {
    seconds < 0 -> ""
    seconds < 60 -> tr("$seconds வினாடி", "$seconds s")
    seconds < 3600 -> tr("${seconds / 60} நிமிடம்", "${seconds / 60} min")
    else -> tr("${seconds / 3600} மணி ${(seconds % 3600) / 60} நிமிடம்", "${seconds / 3600} h ${(seconds % 3600) / 60} min")
}

private fun stateText(job: Job): String = when (job.state) {
    JobState.WAITING -> tr("வரிசையில் காத்திருக்கிறது", "Waiting its turn")
    JobState.RUNNING -> tr("நடக்கிறது", "Running")
    JobState.PAUSED -> tr("இடைநிறுத்தப்பட்டது", "Paused")
    JobState.ASKING -> tr("உங்கள் பதிலுக்காகக் காத்திருக்கிறது", "Waiting for your answer")
    JobState.DONE -> if (job.problemCount > 0) tr("முடிந்தது, ${job.problemCount} சிக்கல்களுடன்", "Finished with ${job.problemCount} problems") else tr("முடிந்தது", "Finished")
    JobState.FAILED -> tr("தோல்வி", "Failed")
    JobState.CANCELLED -> tr("நிறுத்தப்பட்டது", "Stopped")
}

@Composable
fun TasksScreen() {
    BackToPrevious()
    ui.tick
    val jobs = Hub.engine.jobs.toList().asReversed()
    Column(Modifier.fillMaxSize()) {
        Bar(tr("பணிகள்", "Tasks"), onBack = { ui.pop() }) {
            if (jobs.any { it.finished }) TextButton(onClick = { Hub.engine.clearFinished(); ui.tick++ }, modifier = Modifier.testTag("clearTasks")) { Text(tr("முடிந்தவற்றை அகற்று", "Clear finished")) }
        }
        if (jobs.isEmpty()) {
            Text(tr("இப்போது எந்தப் பணியும் இல்லை. நகலெடுத்தல், நகர்த்தல், நீக்கல், சுருக்குதல் ஆகியவை இங்கே தெரியும்.", "No tasks now. Copying, moving, deleting and archive work show up here."),
                modifier = Modifier.padding(24.dp).testTag("noTasks"), color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else LazyColumn(Modifier.weight(1f).testTag("taskList"), contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(jobs, key = { it.id }) { job -> TaskCard(job) }
        }
    }
}

@Composable
private fun TaskCard(job: Job) {
    ui.tick
    Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth().testTag("task:" + job.id)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(JobService.kindName(job.kind) + ": " + job.title + (if (job.itemCount > 1) " (+${job.itemCount - 1})" else ""), fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(stateText(job), color = if (job.state == JobState.FAILED || job.problemCount > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.testTag("taskState:" + job.id))
            if (!job.finished) {
                LinearProgressIndicator(progress = { jobPercent(job) }, modifier = Modifier.fillMaxWidth())
                val parts = ArrayList<String>()
                if (job.totalBytes > 0) parts.add(Names.size(job.doneBytes) + " / " + Names.size(job.totalBytes))
                if (job.totalFiles > 0) parts.add(tr("${job.doneFiles} / ${job.totalFiles} கோப்புகள்", "${job.doneFiles} / ${job.totalFiles} files"))
                if (job.speed > 0) parts.add(Names.size(job.speed) + "/s")
                val left = duration(job.secondsLeft)
                if (left.isNotEmpty()) parts.add(tr("மீதம் $left", "$left left"))
                if (parts.isNotEmpty()) Text(parts.joinToString(" · "), style = MaterialTheme.typography.bodySmall)
                if (job.currentName.isNotEmpty()) Text(job.currentName, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (job.state == JobState.PAUSED) TextButton(onClick = { job.resume() }, modifier = Modifier.testTag("taskResume")) { Text(tr("தொடர்", "Resume")) }
                    else if (job.state == JobState.RUNNING) TextButton(onClick = { job.pause() }, modifier = Modifier.testTag("taskPause")) { Text(tr("இடைநிறுத்து", "Pause")) }
                    TextButton(onClick = { job.cancel() }, modifier = Modifier.testTag("taskCancel")) { Text(tr("நிறுத்து", "Stop"), color = MaterialTheme.colorScheme.error) }
                }
            } else {
                val summary = ArrayList<String>()
                if (job.doneFiles > 0) summary.add(tr("${job.doneFiles} கோப்புகள்", "${job.doneFiles} files"))
                if (job.doneBytes > 0) summary.add(Names.size(job.doneBytes))
                if (job.skipped > 0) summary.add(tr("${job.skipped} தவிர்க்கப்பட்டது", "${job.skipped} skipped"))
                if (job.finishedAt > job.startedAt && job.startedAt > 0) summary.add(duration((job.finishedAt - job.startedAt) / 1000))
                if (summary.isNotEmpty()) Text(summary.joinToString(" · "), style = MaterialTheme.typography.bodySmall)
                job.failure?.let { Text(faultText(it.fault) + ": " + it.name + (if (it.detail.isNotEmpty()) " (" + it.detail + ")" else ""), color = MaterialTheme.colorScheme.error) }
                for (problem in job.problems.take(5)) Text("• " + problem.name + ": " + faultText(problem.fault), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                if (job.problemCount > 5) Text(tr("… மேலும் ${job.problemCount - 5}", "… and ${job.problemCount - 5} more"), style = MaterialTheme.typography.bodySmall)
                if (job.state == JobState.CANCELLED) Text(tr("ஏற்கனவே முடிந்த கோப்புகள் அப்படியே இருக்கும்; பாதியில் நின்ற கோப்பு அகற்றப்பட்டது.", "Files that were already finished stay; the one that was half done was removed."), style = MaterialTheme.typography.bodySmall)
                val place = job.result?.let { File(it) }?.let { if (it.isDirectory) it.path else it.parent } ?: job.destination
                if (place != null && File(place).isDirectory) TextButton(onClick = { ui.openFolder(place) }, modifier = Modifier.testTag("taskOpen")) { Text(tr("கோப்புறையைத் திற", "Open the folder")) }
            }
        }
    }
}

@Composable
fun SettingRow(title: String, detail: String, checked: Boolean, tag: String, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onChange(!checked) }.testTag(tag).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title)
            if (detail.isNotEmpty()) Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(8.dp))
        Checkbox(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
fun Gap(height: Int = 12) {
    Spacer(Modifier.height(height.dp))
}

@Composable
fun Note(text: String, tag: String = "") {
    Box(Modifier.fillMaxWidth().testTag(tag)) {
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
