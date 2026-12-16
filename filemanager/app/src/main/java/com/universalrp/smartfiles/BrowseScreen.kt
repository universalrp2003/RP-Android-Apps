package com.universalrp.smartfiles

import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import com.universalrp.smartfiles.core.ArchiveType
import com.universalrp.smartfiles.core.Archives
import com.universalrp.smartfiles.core.Category
import com.universalrp.smartfiles.core.Hashing
import com.universalrp.smartfiles.core.Item
import com.universalrp.smartfiles.core.Names
import com.universalrp.smartfiles.core.TextFiles
import com.universalrp.smartfiles.core.Trash
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean

fun sortItems(items: List<Item>, key: SortKey, descending: Boolean): List<Item> {
    val byName = Comparator<Item> { a, b -> Names.natural(a.name, b.name) }
    val order: Comparator<Item> = when (key) {
        SortKey.NAME -> byName
        SortKey.DATE -> compareBy<Item> { it.modified }.then(byName)
        SortKey.SIZE -> compareBy<Item> { it.size }.then(byName)
        SortKey.TYPE -> compareBy<Item> { Names.extension(it.name) }.then(byName)
    }
    val chosen = if (descending) order.reversed() else order
    return items.sortedWith(compareByDescending<Item> { it.isDir }.then(chosen))
}

fun visibleInList(name: String, showHidden: Boolean): Boolean =
    name != Trash.BIN_NAME && !(name.startsWith(".sfm-") && name.endsWith(".part")) && (showHidden || !name.startsWith("."))

/** The audio kinds the phone's own decoder plays; the others go to another app. */
private val playable = setOf("mp3", "m4a", "aac", "flac", "wav", "ogg", "opus", "amr", "mid", "midi")
/** The video files Android's own decoders play on nearly every device; the others go to another app. */
private val watchable = setOf("mp4", "m4v", "3gp", "webm", "mkv", "mov")

fun openOutside(context: android.content.Context, file: File, choose: Boolean = false) {
    if (!Opening.open(context, file, choose)) ui.message = tr("இந்தக் கோப்பைத் திறக்கும் செயலி போனில் இல்லை", "No app on the phone can open this file")
}

/**
 * What a tap on a file does: text, pictures, audio and video open inside the app, an archive is
 * looked into, an app file asks first, and the rest goes to another app.
 */
fun openItem(context: android.content.Context, item: Item, onApk: (File) -> Unit) {
    val file = File(item.ref)
    val kind = Names.category(item.name)
    val ending = Names.extension(item.name)
    when {
        kind == Category.APK -> onApk(file)
        Archives.typeOf(item.name) != null -> ui.push(Screen.Archive(file))
        !Hub.store.builtInViewers -> openOutside(context, file)
        ending in documentFormats -> ui.push(Screen.Document(file))
        TextFiles.isText(item.name) -> ui.push(Screen.Words(file))
        kind == Category.IMAGE && Thumbs.supports(ending) -> ui.push(Screen.Picture(file))
        kind == Category.AUDIO && ending in playable -> ui.push(Screen.Sound(file))
        kind == Category.VIDEO && ending in watchable -> ui.push(Screen.Video(file))
        else -> openOutside(context, file)
    }
}

fun isPlayable(name: String): Boolean = Names.extension(name) in playable
fun isWatchable(name: String): Boolean = Names.extension(name) in watchable

/**
 * An app file was tapped. This app installs nothing and cannot start Android's installer: it
 * does not hold the permission for that (Play Protect blocked version 0.4, which held it).
 * The file can be handed to another app that takes app files, and it can be looked into.
 */
@Composable
fun ApkDialog(file: File, onClose: () -> Unit) {
    val context = LocalContext.current
    val about by produceState<Opening.ApkInfo?>(null, file) { value = withContext(Dispatchers.IO) { Opening.apkInfo(context, file) } }
    var none by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Row(verticalAlignment = Alignment.CenterVertically) { FileIcon(Item(file.path, file.name, false, file.length(), file.lastModified())); Text(file.name, maxLines = 2, overflow = TextOverflow.Ellipsis) } },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                about?.let { Text(it.label + "\n" + tr("பதிப்பு ", "Version ") + it.version + "\n" + it.packageName +
                    (it.installed?.let { version -> "\n" + tr("நிறுவிய பதிப்பு: ", "Installed: ") + version } ?: "") +
                    (if (it.newer) tr(" • புதிய பதிப்பு", " • Newer APK") else ""), fontWeight = FontWeight.SemiBold, modifier = Modifier.testTag("apkAbout")) }
                Text(tr(
                    "இந்தச் செயலி, செயலிகளை நிறுவாது; ஆண்ட்ராய்டின் நிறுவியையும் இதனால் திறக்க முடியாது. \"வேறு செயலியில் திற\" என்பது, செயலிக் கோப்புகளை ஏற்கும் வேறொரு செயலியிடம் இந்தக் கோப்பைக் கொடுக்கும். அந்தச் செயலி அதை நிறுவ முன்வரலாம், அல்லது உள்ளே இருப்பதை மட்டும் காட்டலாம்; அது அந்தச் செயலியைப் பொறுத்தது. நிறுவ, போனின் சொந்தக் கோப்புச் செயலியில் இந்தக் கோப்பைத் திறக்கவும். நீங்கள் நம்பும் கோப்புகளை மட்டும் நிறுவவும்: தெரியாத இடத்திலிருந்து வந்த செயலிக் கோப்பு போனுக்குத் தீங்கு செய்யலாம்.",
                    "This app does not install apps and cannot open Android's installer. \"Open with another app\" hands this file to another app that takes app files. That app may offer to install it or may only show what is inside; that depends on the app. To install, open this file in the phone's own file app. Install only files you trust: an app file from an unknown place can harm the phone.",
                ), modifier = Modifier.testTag("apkNote"))
                if (none) Text(tr(
                    "செயலிக் கோப்புகளை ஏற்கும் வேறு செயலி இந்தச் சாதனத்தில் இல்லை. சாதனத்தின் சொந்தக் கோப்புச் செயலியிலிருந்து இந்தக் கோப்பைத் திறக்கவும்.",
                    "No other app on this device takes app files. Open this file from the device's own file app.",
                ), color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag("apkNone"))
            }
        },
        confirmButton = {
            Column(Modifier.fillMaxWidth()) {
                TextButton(onClick = {
                    if (Opening.handOver(context, file)) onClose() else none = true
                }, modifier = Modifier.testTag("apkOpenWith")) { Text(tr("வேறு செயலியில் திற", "Open with another app"), fontWeight = FontWeight.Bold) }
                TextButton(onClick = { onClose(); ui.push(Screen.Archive(file)) }, modifier = Modifier.testTag("apkInside")) { Text(tr("உள்ளே பார்", "Look inside")) }
                TextButton(onClick = onClose, modifier = Modifier.testTag("apkClose")) { Text(tr("மூடு", "Close")) }
            }
        },
    )
}

@OptIn(ExperimentalFoundationApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun BrowseScreen() {
    val tab = ui.current
    if (tab == null) {
        LaunchedEffect(Unit) { ui.home() }
        return
    }
    val context = LocalContext.current
    val path = tab.path
    var items by remember(tab, path) { mutableStateOf<List<Item>?>(null) }
    var failed by remember(tab, path) { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var newFolder by remember { mutableStateOf(false) }
    var sorting by remember { mutableStateOf(false) }
    var apk by remember { mutableStateOf<File?>(null) }

    var refreshing by remember(path) { mutableStateOf(false) }
    androidx.compose.runtime.DisposableEffect(path, ui.resumes) {
        val main = android.os.Handler(android.os.Looper.getMainLooper())
        val reload = Runnable { ui.generation++ }
        val watcher = object : android.os.FileObserver(path, android.os.FileObserver.CREATE or android.os.FileObserver.DELETE or android.os.FileObserver.MOVED_TO or android.os.FileObserver.MOVED_FROM or android.os.FileObserver.CLOSE_WRITE) {
            override fun onEvent(event: Int, name: String?) {
                main.removeCallbacks(reload)
                main.postDelayed(reload, 250)
            }
        }
        watcher.startWatching()
        onDispose { watcher.stopWatching(); main.removeCallbacks(reload) }
    }
    LaunchedEffect(path, ui.resumes, ui.generation, ui.showHidden, ui.sortKey, ui.sortDescending) {
        val hidden = ui.showHidden
        val key = ui.sortKey
        val descending = ui.sortDescending
        val result = withContext(Dispatchers.IO) {
            try { sortItems(Hub.local.list(path).filter { visibleInList(it.name, hidden) }, key, descending) } catch (e: IOException) { null }
        }
        refreshing = false
        failed = result == null
        items = result ?: emptyList()
    }

    BackHandler {
        when {
            ui.selected.isNotEmpty() -> ui.selected.clear()
            tab.back.isNotEmpty() -> tab.path = tab.back.removeAt(tab.back.size - 1)
            else -> ui.pop()
        }
    }

    val volume = volumeOf(path)
    val title = if (volume != null && volume.root.path == path) volumeName(volume) else File(path).name.ifEmpty { "/" }
    val listState = remember(tab, path) {
        val saved = tab.positions[path]
        LazyListState(saved?.first ?: 0, saved?.second ?: 0)
    }
    DisposableEffect(tab, path) {
        onDispose { tab.positions[path] = listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset }
    }

    Column(Modifier.fillMaxSize()) {
        Bar(title, onBack = {
            when {
                ui.selected.isNotEmpty() -> ui.selected.clear()
                tab.back.isNotEmpty() -> tab.path = tab.back.removeAt(tab.back.size - 1)
                else -> ui.pop()
            }
        }) {
            BarIcon(R.drawable.ic_home, tr("முகப்பு", "Home"), "home") { ui.home() }
            BarIcon(R.drawable.ic_search, tr("தேடு", "Search"), "search") { ui.openSearch() }
            BarIcon(R.drawable.ic_add, tr("புதிய கோப்புறை", "New folder"), "newFolder") { newFolder = true }
            Box {
                BarIcon(R.drawable.ic_more, tr("மேலும்", "More"), "menu") { menu = true }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text(tr("வரிசைப்படுத்து", "Sort")) }, onClick = { menu = false; sorting = true }, modifier = Modifier.testTag("menuSort"))
                    DropdownMenuItem(
                        text = { Text(if (ui.showHidden) tr("மறைந்த கோப்புகளை மறை", "Hide hidden files") else tr("மறைந்த கோப்புகளைக் காட்டு", "Show hidden files")) },
                        onClick = { menu = false; ui.showHidden = !ui.showHidden; Hub.store.showHidden = ui.showHidden }, modifier = Modifier.testTag("menuHidden"),
                    )
                    DropdownMenuItem(text = { Text(tr("அனைத்தையும் தேர்ந்தெடு", "Select all")) }, onClick = {
                        menu = false
                        items?.forEach { ui.selected[it.ref] = it }
                    }, modifier = Modifier.testTag("menuSelectAll"))
                    DropdownMenuItem(modifier = Modifier.testTag("menuPin"), text = { Text(shortcutLabel()) }, onClick = {
                        menu = false
                        pinFile(context, File(path))
                    })
                    DropdownMenuItem(text = { Text(tr("புதிய தாவல்", "New tab")) }, onClick = { menu = false; ui.openFolder(path, newTab = true) }, modifier = Modifier.testTag("menuNewTab"))
                    DropdownMenuItem(text = { Text(tr("பணிகள்", "Tasks")) }, onClick = { menu = false; ui.push(Screen.Tasks) }, modifier = Modifier.testTag("menuTasks"))
                }
            }
        }
        if (ui.tabs.size > 1) TabStrip()
        PathBar(path) { tab.go(it); ui.selected.clear() }
        HorizontalDivider()
        val list = items
        androidx.compose.material3.pulltorefresh.PullToRefreshBox(
            isRefreshing = refreshing, onRefresh = { refreshing = true; ui.generation++ },
            modifier = Modifier.weight(1f).fillMaxWidth()
        ) {
            when {
                list == null -> Text(tr("படிக்கிறது…", "Reading…"), modifier = Modifier.padding(24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                failed -> Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(tr("இந்தக் கோப்புறையைத் திறக்க முடியவில்லை. அது நீக்கப்பட்டிருக்கலாம், அட்டை அகற்றப்பட்டிருக்கலாம், அல்லது ஆண்ட்ராய்டு இதைச் செயலிகளுக்கு மறைத்திருக்கலாம்.",
                        "This folder cannot be opened. It may have been deleted, the card may have been taken out, or Android hides it from apps."), modifier = Modifier.testTag("cannotOpen"))
                    File(path).parent?.let { parent -> Button(onClick = { tab.go(parent) }) { Text(tr("மேல் கோப்புறைக்குச் செல்", "Go to the folder above")) } }
                }
                list.isEmpty() -> Text(tr("இந்தக் கோப்புறை காலியாக உள்ளது", "This folder is empty"), modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp).testTag("emptyFolder"), color = MaterialTheme.colorScheme.onSurfaceVariant)
                else -> {
                  KeepTickedInView(listState, list)
                  LazyColumn(state = listState, modifier = Modifier.fillMaxSize().testTag("fileList")
                      .pointerInput(list) {
                          // Start sideways so ordinary vertical scrolling remains unchanged.
                          var previous = -1
                          var add = true
                          fun paint(y: Float) {
                              val index = listState.layoutInfo.visibleItemsInfo.firstOrNull {
                                  y >= it.offset && y < it.offset + it.size
                              }?.index ?: return
                              if (index !in list.indices) return
                              if (previous < 0) {
                                  previous = index
                                  add = list[index].ref !in ui.selected
                              }
                              for (i in minOf(previous, index)..maxOf(previous, index)) {
                                  if ((list[i].ref in ui.selected) != add) ui.toggle(list[i])
                              }
                              previous = index
                          }
                          detectHorizontalDragGestures(onDragStart = { previous = -1; paint(it.y) }) { change, _ ->
                              paint(change.position.y)
                          }
                      }) {
                    items(list, key = { it.ref }) { item ->
                        val selecting = ui.selected.isNotEmpty()
                        FileRow(
                            item, if (item.isDir) folderSummary(item) else itemSubtitle(item),
                            selected = ui.selected.containsKey(item.ref), selecting = selecting,
                            onClick = {
                                when {
                                    selecting -> ui.toggle(item)
                                    item.isDir -> tab.go(item.ref)
                                    else -> openItem(context, item) { apk = it }
                                }
                            },
                            onLong = { ui.toggle(item) },
                            place = "folder:$path",
                        )
                    }
                  }
                }
            }
        }
        val clip = ui.clip
        if (ui.selected.isNotEmpty()) {
            SelectionBar(folder = path)
        } else if (clip != null) {
            Surface(color = MaterialTheme.colorScheme.secondaryContainer, modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (clip.move) tr("${clip.refs.size} உருப்படிகளை நகர்த்த", "Move ${clip.refs.size} items") else tr("${clip.refs.size} உருப்படிகளை நகலெடுக்க", "Copy ${clip.refs.size} items"),
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { ui.clip = null }, modifier = Modifier.testTag("pasteCancel")) { Text(tr("ரத்து", "Cancel")) }
                    Button(onClick = {
                        Hub.transfer(clip.refs, path, clip.move)
                        ui.clip = null
                    }, enabled = !failed, modifier = Modifier.testTag("paste")) { Text(tr("இங்கே ஒட்டு", "Paste here")) }
                }
            }
        }
    }

    if (newFolder) NameDialog(tr("புதிய கோப்புறை", "New folder"), "", { newFolder = false }) { name ->
        try {
            Hub.local.createDir(path, name)
            Hub.filesChanged()
            ui.done(tr("புதிய கோப்புறை உருவாக்கப்பட்டது: $name", "New folder made: \"$name\""))
            null
        } catch (e: IOException) { tr("இந்தப் பெயர் ஏற்கனவே உள்ளது, அல்லது இங்கே எழுத முடியாது", "This name is taken, or nothing can be written here") }
    }
    if (sorting) SortDialog { sorting = false }
    apk?.let { file -> ApkDialog(file) { apk = null } }
}

@Composable
private fun TabStrip() {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        ui.tabs.forEachIndexed { index, tab ->
            val active = index == ui.tab
            val volume = volumeOf(tab.path)
            val name = if (volume != null && volume.root.path == tab.path) volumeName(volume) else File(tab.path).name
            Row(
                Modifier.padding(end = 6.dp).clip(RoundedCornerShape(10.dp))
                    .background(if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant)
                    .clickable { ui.selected.clear(); ui.tab = index }.testTag("tab:$index").padding(start = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(name, maxLines = 1, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal, modifier = Modifier.padding(vertical = 8.dp))
                Icon(
                    painterResource(R.drawable.ic_close), contentDescription = tr("தாவலை மூடு", "Close tab"),
                    modifier = Modifier.clickable {
                        ui.selected.clear()
                        ui.tabs.removeAt(index)
                        if (ui.tab >= ui.tabs.size) ui.tab = ui.tabs.size - 1 else if (index < ui.tab) ui.tab--
                    }.testTag("closeTab:$index").padding(8.dp).size(18.dp),
                )
            }
        }
    }
}

/** The way to this folder, one button per step. A tap jumps there; a long press copies the whole path. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PathBar(path: String, onJump: (String) -> Unit) {
    val context = LocalContext.current
    val volume = volumeOf(path)
    val steps = ArrayList<Pair<String, String>>()
    if (volume != null) {
        steps.add(volumeName(volume) to volume.root.path)
        var at = volume.root.path
        for (part in path.removePrefix(volume.root.path).split('/').filter { it.isNotEmpty() }) {
            at = "$at/$part"
            steps.add(part to at)
        }
    } else {
        var at = ""
        steps.add("/" to "/")
        for (part in path.split('/').filter { it.isNotEmpty() }) {
            at = "$at/$part"
            steps.add(part to at)
        }
    }
    val scroll = rememberScrollState()
    LaunchedEffect(path) { scroll.scrollTo(Int.MAX_VALUE) }
    Row(Modifier.fillMaxWidth().horizontalScroll(scroll).padding(horizontal = 8.dp).testTag("pathBar"), verticalAlignment = Alignment.CenterVertically) {
        steps.forEachIndexed { index, (name, target) ->
            if (index > 0) Text("›", color = MaterialTheme.colorScheme.onSurfaceVariant)
            val last = index == steps.size - 1
            Text(
                name, maxLines = 1,
                fontWeight = if (last) FontWeight.SemiBold else FontWeight.Normal,
                color = if (last) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.primary,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).combinedClickable(
                    onClick = { if (!last) onJump(target) },
                    onLongClick = {
                        copyText(context, path)
                        ui.message = tr("பாதை நகலெடுக்கப்பட்டது", "Path copied")
                    },
                ).testTag("step:$name").heightIn(min = 44.dp).padding(horizontal = 8.dp, vertical = 11.dp),
            )
        }
    }
}

@Composable
private fun SortDialog(onClose: () -> Unit) {
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(tr("வரிசைப்படுத்து", "Sort")) },
        text = {
            Column {
                val names = listOf(SortKey.NAME to tr("பெயர்", "Name"), SortKey.DATE to tr("மாற்றிய நாள்", "Date changed"), SortKey.SIZE to tr("அளவு", "Size"), SortKey.TYPE to tr("வகை", "Type"))
                for ((key, name) in names) {
                    Row(Modifier.fillMaxWidth().clickable { ui.sortKey = key; Hub.store.sortKey = key }.testTag("sort:" + key.name), verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = ui.sortKey == key, onClick = { ui.sortKey = key; Hub.store.sortKey = key })
                        Text(name)
                    }
                }
                Row(Modifier.fillMaxWidth().clickable { ui.sortDescending = !ui.sortDescending; Hub.store.sortDescending = ui.sortDescending }.testTag("sortDescending"), verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = ui.sortDescending, onCheckedChange = { ui.sortDescending = it; Hub.store.sortDescending = it })
                    Text(tr("தலைகீழ் வரிசை", "Reverse order"))
                }
                Text(tr("கோப்புறைகள் எப்போதும் முதலில்.", "Folders always come first."), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = { TextButton(onClick = onClose, modifier = Modifier.testTag("sortClose")) { Text(tr("மூடு", "Close")) } },
    )
}

/** Asks for a name. [apply] does the work away from the screen and returns an error text, or null when it went well. */
@Composable
fun NameDialog(title: String, initial: String, onClose: () -> Unit, done: () -> Unit = {}, apply: (String) -> String?) {
    var text by remember { mutableStateOf(initial) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val name = text.trim()
    AlertDialog(
        onDismissRequest = { if (!busy) onClose() },
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState())) {
                OutlinedTextField(value = text, onValueChange = { text = it; error = null }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("nameField"))
                val shown = error ?: if (name.isNotEmpty() && !Names.isValid(name)) tr("இந்தப் பெயரைப் பயன்படுத்த முடியாது ( / \\ : * ? \" < > | கூடாது)", "This name cannot be used (no / \\ : * ? \" < > |)") else null
                if (shown != null) Text(shown, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 6.dp).testTag("nameError"))
            }
        },
        confirmButton = {
            TextButton(enabled = !busy && Names.isValid(name), onClick = {
                busy = true
                scope.launch {
                    val problem = withContext(Dispatchers.IO) { apply(name) }
                    busy = false
                    if (problem == null) { done(); onClose() } else error = problem
                }
            }, modifier = Modifier.testTag("nameOk")) { Text(tr("சரி", "OK")) }
        },
        dismissButton = { TextButton(onClick = { if (!busy) onClose() }) { Text(tr("ரத்து", "Cancel")) } },
    )
}

private enum class Ask { DELETE, RENAME, DETAILS, COMPRESS, VAULT }

private class Act(val tag: String, val icon: Int, val label: String, val danger: Boolean = false, val strong: Boolean = false, val onClick: () -> Unit)

@Composable
private fun ActCell(modifier: Modifier, act: Act) {
    val colors = MaterialTheme.colorScheme
    val tint = when {
        act.danger -> colors.error
        act.strong -> colors.primary
        else -> colors.onSecondaryContainer
    }
    Column(
        modifier.clip(RoundedCornerShape(10.dp)).clickable(onClick = act.onClick).testTag(act.tag).heightIn(min = 56.dp).padding(horizontal = 2.dp, vertical = 7.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(painterResource(act.icon), contentDescription = null, tint = tint, modifier = Modifier.size(24.dp))
        Text(act.label, style = MaterialTheme.typography.labelMedium, color = tint, fontWeight = if (act.strong) FontWeight.Bold else FontWeight.Medium, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/** The actions for what is ticked. [folder] is where a new archive is put; null puts it beside the first item. */
@Composable
fun SelectionBar(folder: String?) {
    val context = LocalContext.current
    var ask by remember { mutableStateOf<Ask?>(null) }
    val chosen = ui.selected.values.toList()
    val refs = chosen.map { it.ref }
    val single = chosen.singleOrNull()
    val paste = tr("சேர வேண்டிய கோப்புறையைத் திறந்து \"இங்கே ஒட்டு\" அழுத்தவும்", "Open the folder it should go to and press \"Paste here\"")
    val acts = ArrayList<Act>()
    if (single != null && !single.isDir && Archives.typeOf(single.name) != null) {
        // First in the row, and one tap does the whole work: the contents go into a new folder beside the archive.
        acts.add(Act("actExtract", R.drawable.ic_extract, tr("பிரித்தெடு", "Extract"), strong = true) {
            val file = File(single.ref)
            val parent = file.parentFile
            ui.selected.clear()
            if (parent == null) ui.push(Screen.Archive(file)) else {
                Hub.extract(file, parent, null, null)
                ui.message = tr("இதே இடத்தில் ஒரு புதிய கோப்புறையில் பிரித்தெடுக்கிறது…", "Extracting into a new folder in this place…")
            }
        })
    }
    acts.add(Act("actCopy", R.drawable.ic_copy, tr("நகலெடு", "Copy")) { ui.clip = Clip(refs, false); ui.selected.clear(); ui.message = paste })
    acts.add(Act("actMove", R.drawable.ic_move, tr("நகர்த்து", "Move")) { ui.clip = Clip(refs, true); ui.selected.clear(); ui.message = paste })
    acts.add(Act("actDelete", R.drawable.ic_delete, tr("நீக்கு", "Delete"), danger = true) { ask = Ask.DELETE })
    if (single != null) acts.add(Act("actRename", R.drawable.ic_edit, tr("பெயர் மாற்று", "Rename")) { ask = Ask.RENAME })
    if (chosen.any { !it.isDir }) acts.add(Act("actShare", R.drawable.ic_share, tr("பகிர்", "Share")) {
        if (!Opening.share(context, chosen.filter { !it.isDir }.map { File(it.ref) })) ui.message = tr("பகிர முடியவில்லை", "Could not share")
    })
    if (single != null && !single.isDir) {
        // A tap opens text, pictures and audio inside the app; this is the way to another app.
        acts.add(Act("actOpenWith", R.drawable.ic_open_with, tr("வேறு செயலியில் திற", "Open with")) {
            ui.selected.clear(); openOutside(context, File(single.ref), choose = true)
        })
        if (!TextFiles.isText(single.name)) acts.add(Act("actAsText", R.drawable.ic_document, tr("உரையாகத் திற", "Open as text")) {
            ui.push(Screen.Words(File(single.ref)))
        })
    }
    acts.add(Act("actCompress", R.drawable.ic_archive, tr("சுருக்கு", "Compress")) { ask = Ask.COMPRESS })
    if (single != null) acts.add(Act("actPin", R.drawable.ic_home, shortcutLabel()) {
        pinFile(context, File(single.ref))
        ui.selected.clear()
    })
    acts.add(Act("actVault", R.drawable.ic_archive, tr("பெட்டகம்", "Vault")) { ask = Ask.VAULT })
    acts.add(Act("actDetails", R.drawable.ic_info, tr("விவரங்கள்", "Details")) { ask = Ask.DETAILS })
    Surface(color = MaterialTheme.colorScheme.secondaryContainer, modifier = Modifier.fillMaxWidth().testTag("selectionBar")) {
        Column(Modifier.padding(bottom = 4.dp)) {
            Row(Modifier.padding(start = 14.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(tr("${chosen.size} தேர்ந்தெடுக்கப்பட்டது · ${Names.size(chosen.sumOf { it.size })}", "${chosen.size} selected · ${Names.size(chosen.sumOf { it.size })}"), modifier = Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                BarIcon(R.drawable.ic_close, tr("தேர்வை நீக்கு", "Clear the selection"), "clearSelection") { ui.selected.clear() }
            }
            // The names of what is ticked, so that it is clear what an action will work on even when the row is scrolled away.
            Text(
                chosen.take(3).joinToString(", ") { it.name } + if (chosen.size > 3) " …" else "",
                style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.MiddleEllipsis,
                modifier = Modifier.padding(start = 14.dp, end = 14.dp, bottom = 2.dp).testTag("selectionNames"),
            )
            // Every action is in view at once, four to a line; nothing has to be slid sideways.
            for (line in acts.chunked(4)) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
                    for (act in line) ActCell(Modifier.weight(1f), act)
                    repeat(4 - line.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
    when (ask) {
        Ask.DELETE -> DeleteDialog(chosen) { ask = null }
        Ask.RENAME -> if (single != null) NameDialog(tr("பெயர் மாற்று", "Rename"), single.name, { ask = null }, done = { ui.selected.clear() }) { name ->
            if (name == single.name) null else try {
                val renamed = Hub.local.rename(single.ref, name)
                Hub.rescan(listOf(single.ref, renamed))
                Hub.filesChanged()
                ui.done(tr("பெயர் மாற்றப்பட்டது: $name", "Renamed to \"$name\""))
                null
            } catch (e: IOException) { tr("இந்தப் பெயர் ஏற்கனவே உள்ளது, அல்லது இங்கே எழுத முடியாது", "This name is taken, or nothing can be written here") }
        }
        Ask.VAULT -> VaultCopy(chosen) { ask = null }
        Ask.DETAILS -> DetailsDialog(chosen) { ask = null }
        Ask.COMPRESS -> CompressDialog(chosen, folder ?: File(chosen.first().ref).parent ?: "/") { ask = null }
        null -> {}
    }
}

@Composable
private fun DeleteDialog(items: List<Item>, onClose: () -> Unit) {
    val canBin = remember(items) { items.all { Hub.trash.canBin(File(it.ref)) } }
    var forever by remember { mutableStateOf(!canBin) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(if (items.size == 1) tr("நீக்கவா?", "Delete?") else tr("${items.size} உருப்படிகளை நீக்கவா?", "Delete ${items.size} items?")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(items.take(3).joinToString("\n") { it.name } + if (items.size > 3) "\n…" else "", maxLines = 5, overflow = TextOverflow.Ellipsis)
                if (canBin) {
                    Text(if (forever) tr("நிரந்தரமாக நீக்கப்படும். இதைத் திரும்பப் பெற முடியாது.", if (items.size == 1) "It will be deleted for good. This cannot be undone." else "They will be deleted for good. This cannot be undone.")
                    else tr("மறுசுழற்சித் தொட்டிக்குச் செல்லும்; அங்கிருந்து மீட்கலாம்.", if (items.size == 1) "It goes to the recycle bin and can be restored from there." else "They go to the recycle bin and can be restored from there."))
                    Row(Modifier.clickable { forever = !forever }.testTag("foreverRow"), verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = forever, onCheckedChange = { forever = it })
                        Text(tr("நிரந்தரமாக நீக்கு", "Delete for good"))
                    }
                } else {
                    Text(tr("இந்த இடத்தில் மறுசுழற்சித் தொட்டி இல்லை. நிரந்தரமாக நீக்கப்படும்; திரும்பப் பெற முடியாது.", if (items.size == 1) "There is no recycle bin in this place. It will be deleted for good; this cannot be undone." else "There is no recycle bin in this place. They will be deleted for good; this cannot be undone."), color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val refs = items.map { it.ref }
                if (forever) Hub.deleteForever(refs) else Hub.toBin(refs)
                ui.selected.clear()
                onClose()
            }, modifier = Modifier.testTag("deleteOk")) { Text(tr("நீக்கு", "Delete"), color = MaterialTheme.colorScheme.error) }
        },
        dismissButton = { TextButton(onClick = onClose) { Text(tr("ரத்து", "Cancel")) } },
    )
}

@Composable
private fun DetailsDialog(items: List<Item>, onClose: () -> Unit) {
    val context = LocalContext.current
    val single = items.singleOrNull()
    var measured by remember { mutableStateOf<Pair<Int, Long>?>(null) }
    var sums by remember { mutableStateOf<Map<String, String>?>(null) }
    var summing by remember { mutableStateOf(false) }
    val stop = remember { AtomicBoolean(false) }
    val scope = rememberCoroutineScope()
    DisposableEffect(Unit) { onDispose { stop.set(true) } }
    LaunchedEffect(items) {
        measured = withContext(Dispatchers.IO) { Hub.ops.measure(items.map { it.ref }) { stop.get() } }
    }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(tr("விவரங்கள்", "Details")) },
        text = {
            Column(Modifier.horizontalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (single != null) {
                    Detail(tr("பெயர்", "Name"), single.name)
                    Detail(tr("இடம்", "Place"), File(single.ref).parent ?: "/")
                    Detail(tr("வகை", "Kind"), if (single.isDir) tr("கோப்புறை", "Folder") else Opening.mime(single.name))
                    Detail(tr("மாற்றியது", "Changed"), dateText(single.modified))
                } else {
                    Detail(tr("உருப்படிகள்", "Items"), items.size.toString())
                }
                val m = measured
                Detail(tr("அளவு", "Size"), if (m == null) tr("கணக்கிடுகிறது…", "Counting…") else Names.size(m.second) + " (" + m.second + " B)")
                if (m != null && (single == null || single.isDir)) Detail(tr("கோப்புகள்", "Files"), m.first.toString())
                if (single != null && !single.isDir) {
                    val done = sums
                    when {
                        done != null -> for (name in Hashing.ALGORITHMS) {
                            val value = done[name]
                            if (value != null) Column(Modifier.clickable { copyText(context, value); ui.message = tr("$name நகலெடுக்கப்பட்டது", "$name copied") }.testTag("sum:$name")) {
                                Text(name, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(value, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        summing -> Text(tr("சரிபார்ப்புத் தொகைகளைக் கணக்கிடுகிறது…", "Working out the checksums…"))
                        else -> TextButton(onClick = {
                            summing = true
                            scope.launch {
                                sums = withContext(Dispatchers.IO) {
                                    try { FileInputStream(single.ref).use { Hashing.all(it, { stop.get() }) { } } } catch (e: IOException) { null }
                                }
                                summing = false
                            }
                        }, modifier = Modifier.testTag("checksums")) { Text(tr("சரிபார்ப்புத் தொகைகள் (MD5, SHA)", "Checksums (MD5, SHA)")) }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose, modifier = Modifier.testTag("detailsClose")) { Text(tr("மூடு", "Close")) } },
    )
}

@Composable
private fun Detail(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, modifier = Modifier.testTag("detail:$label"))
    }
}

@Composable
private fun CompressDialog(items: List<Item>, folder: String, onClose: () -> Unit) {
    val kinds = listOf(ArchiveType.ZIP to "ZIP (.zip)", ArchiveType.SEVEN_Z to "7z (.7z)", ArchiveType.TAR_GZ to "TAR + GZIP (.tar.gz)", ArchiveType.TAR to "TAR (.tar)")
    var password by remember { mutableStateOf("") }
    var confirmation by remember { mutableStateOf("") }
    var type by remember { mutableStateOf(ArchiveType.ZIP) }
    val first = items.first()
    var text by remember { mutableStateOf(if (items.size == 1) (if (first.isDir) first.name else Names.split(first.name).first) else File(folder).name.ifEmpty { "Archive" }) }
    var error by remember { mutableStateOf<String?>(null) }
    val name = text.trim()
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(tr("சுருக்கக் கோப்பு உருவாக்கு", "Make an archive")) },
        text = {
            Column(Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState())) {
                OutlinedTextField(value = text, onValueChange = { text = it; error = null }, singleLine = true, label = { Text(tr("பெயர்", "Name")) }, modifier = Modifier.fillMaxWidth().testTag("archiveName"))
                for ((kind, label) in kinds) {
                    Row(Modifier.fillMaxWidth().clickable { type = kind }.testTag("archiveType:" + kind.name), verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = type == kind, onClick = { type = kind })
                        Text(label)
                    }
                }
                if (type == ArchiveType.ZIP) {
                    PasswordField(password, tr("கடவுச்சொல் (விருப்பம்)", "Password (optional)")) { password = it }
                    if (password.isNotEmpty()) {
                        PasswordField(confirmation, tr("மீண்டும் உள்ளிடவும்", "Confirm password")) { confirmation = it }
                        Text(tr("AES-256 ஆதரவு தேவை. பெயர்கள் தெரியும்.", "AES-256 ZIP • Requires an AES-compatible extractor. Names remain visible."))
                    }
                } else if (password.isNotEmpty()) {
                    Text(tr("கடவுச்சொல்லுக்கு ZIP தேர்ந்தெடுக்கவும்", "Choose ZIP for password protection"))
                }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag("archiveError")) }
            }
        },
        confirmButton = {
            TextButton(enabled = Names.isValid(name) && (password.isEmpty() || (type == ArchiveType.ZIP && password == confirmation)), onClick = {
                val dest = File(folder, name + type.suffixes.first())
                if (dest.exists()) {
                    error = tr("இந்தப் பெயரில் ஏற்கனவே ஒரு கோப்பு உள்ளது", "A file with this name is already there")
                } else {
                    Hub.compress(type, items.map { File(it.ref) }, dest, password.takeIf { it.isNotEmpty() }?.toCharArray())
                    ui.selected.clear()
                    onClose()
                }
            }, modifier = Modifier.testTag("archiveOk")) { Text(tr("உருவாக்கு", "Make")) }
        },
        dismissButton = { TextButton(onClick = onClose) { Text(tr("ரத்து", "Cancel")) } },
    )
}

@Composable
internal fun PasswordField(value: String, label: String, modifier: Modifier = Modifier, change: (String) -> Unit) {
    var visible by remember { mutableStateOf(false) }
    OutlinedTextField(value, change, modifier = modifier, singleLine = true, label = { Text(label) },
        trailingIcon = {
            TextButton({ visible = !visible }) {
                Text(if (visible) tr("மறை", "Hide") else tr("காட்டு", "Show"))
            }
        },
        visualTransformation = if (visible) androidx.compose.ui.text.input.VisualTransformation.None else androidx.compose.ui.text.input.PasswordVisualTransformation(),
        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Password))
}

@Composable
private fun folderSummary(item: Item): String {
    val hidden = ui.showHidden
    val count by produceState<Int?>(null, item.ref, hidden, ui.generation) {
        value = withContext(Dispatchers.IO) {
            File(item.ref).list()?.count { visibleInList(it, hidden) }
        }
    }
    return (count?.let { tr("$it உருப்படிகள்", "$it items") + " · " } ?: "") + dateText(item.modified)
}
