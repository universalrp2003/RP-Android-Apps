package com.universalrp.smartgallery

import android.Manifest.permission.*
import android.content.Intent
import android.content.pm.PackageManager
import android.os.*
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.compose.*
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import coil.ImageLoader
import coil.compose.AsyncImage
import coil.decode.VideoFrameDecoder
import coil.request.ImageRequest
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.*

class MainActivity : ProtectedActivity() {
    var pip by mutableStateOf(false)
    override fun onPictureInPictureModeChanged(value: Boolean, config: android.content.res.Configuration) {
        super.onPictureInPictureModeChanged(value,config); pip = value
    }
    internal val loader by lazy {
        ImageLoader.Builder(this).components { add(VideoFrameDecoder.Factory()) }.build()
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { Guard { Gallery() } }
    }
    override fun onDestroy() {
        loader.shutdown()
        super.onDestroy()
    }
}

internal val Tamil = compositionLocalOf { false }
@Composable internal fun tr(en: String, ta: String) = if (Tamil.current) ta else en

@Composable internal fun Cover(shot: Shot, modifier: Modifier) {
    val host = androidx.activity.compose.LocalActivity.current as MainActivity
    val request = remember(shot) {
        ImageRequest.Builder(host).data(shot.uri).memoryCacheKey("${shot.id}:${shot.modified}").build()
    }
    Box(modifier.background(MaterialTheme.colorScheme.surfaceVariant)) {
        AsyncImage(request, shot.name, host.loader, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        if (shot.keep) Text(tr("★ Keep?","★ வைக்கவா?"), Modifier.background(Color.Black.copy(.75f)).padding(4.dp),color=Color.White)
        if (shot.video) Text("▶ %d:%02d".format(shot.seconds / 60, shot.seconds % 60),
            Modifier.align(Alignment.BottomEnd).padding(4.dp).background(Color.Black.copy(.7f), RoundedCornerShape(6.dp)).padding(3.dp),
            color = Color.White, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable private fun MainActivity.Gallery() {
    val prefs = remember { getSharedPreferences("gallery", 0) }
    var tamil by remember { mutableStateOf(prefs.getBoolean("ta", Locale.getDefault().language == "ta")) }
    var black by remember { mutableStateOf(prefs.getBoolean("black", true)) }
    var cols by remember { mutableIntStateOf(prefs.getInt("columns", 3)) }
    var mode by remember { mutableIntStateOf(prefs.getInt("mode", 3)) }
    var day by remember { mutableIntStateOf(prefs.getInt("dayColor",0)) }
    var night by remember { mutableIntStateOf(prefs.getInt("nightColor",0)) }
    val dark = scheduledDark(mode)
    SideEffect { androidx.core.view.WindowCompat.getInsetsController(window, window.decorView).apply { isAppearanceLightStatusBars = !dark; isAppearanceLightNavigationBars = !dark } }
    val colors = if (!dark) lightColorScheme(primary = lightAccents[day], background = Color.White) else darkColorScheme(primary = darkAccents[night], secondaryContainer = Color(0xff38395f),
        onSecondaryContainer = Color(0xffe3e3ff), surfaceContainer = Color(0xff17171f),
        background = if (black) Color.Black else Color(0xff14141b))
    CompositionLocalProvider(Tamil provides tamil) {
        MaterialTheme(colorScheme = colors) {
            Browser({ isNight, color ->
                if(isNight) night=color else day=color
                prefs.edit().putInt(if(isNight) "nightColor" else "dayColor",color).apply()
            }, mode, { mode = it; prefs.edit().putInt("mode", it).apply() }, cols, black, { cols = it; prefs.edit().putInt("columns", it).apply() },
                { black = !black; prefs.edit().putBoolean("black", black).apply() },
                { tamil = !tamil; prefs.edit().putBoolean("ta", tamil).apply() })
        }
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable private fun MainActivity.Browser(colors:(Boolean,Int)->Unit, mode: Int, choose: (Int) -> Unit, columns: Int, black: Boolean, changeColumns: (Int) -> Unit,
    changeBlack: () -> Unit, language: () -> Unit) {
    val prefs = remember { getSharedPreferences("gallery", 0) }
    var favourites by remember { mutableStateOf(prefs.getStringSet("stars", emptySet()).orEmpty().toSet()) }
    val albumShortcut = remember { intent.getStringExtra("album") }
    var tab by rememberSaveable { mutableIntStateOf(if(albumShortcut==null) 0 else 1) }
    var folder by rememberSaveable { mutableStateOf(albumShortcut) }
    var category by rememberSaveable { mutableIntStateOf(-1) }
    var settings by rememberSaveable { mutableStateOf(false) }
    var search by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var opened by rememberSaveable { mutableStateOf<String?>(null) }
    var revision by remember { mutableIntStateOf(0) }
    val scanMode = if (category in 6..9) category else -1
    var shots by remember(scanMode) { mutableStateOf<List<Shot>?>(null) }
    var failed by remember { mutableStateOf(false) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { revision++ }
    var refreshing by remember { mutableStateOf(false) }
    DisposableEffect(scanMode, opened) {
        val main = android.os.Handler(android.os.Looper.getMainLooper())
        val reload = Runnable { revision++ }
        val observer = object : android.database.ContentObserver(main) {
            override fun onChange(selfChange: Boolean) {
                main.removeCallbacks(reload)
                main.postDelayed(reload, 350)
            }
        }
        if (opened == null && scanMode !in 6..8) {
            contentResolver.registerContentObserver(android.net.Uri.parse("content://media"), true, observer)
        }
        onDispose { contentResolver.unregisterContentObserver(observer); main.removeCallbacks(reload) }
    }
    LaunchedEffect(revision, scanMode) {
        failed = false
        shots = try { withContext(Dispatchers.IO) { val all = contentResolver.library(scanMode == 9)
            if (scanMode in 6..8) contentResolver.scan(all, scanMode) else all } }
        catch (e: CancellationException) { throw e }
        catch (_: Exception) { failed = true; emptyList() }
        refreshing = false
    }
    val permissions = when {
        Build.VERSION.SDK_INT >= 34 -> arrayOf(READ_MEDIA_IMAGES, READ_MEDIA_VIDEO, READ_MEDIA_VISUAL_USER_SELECTED)
        Build.VERSION.SDK_INT >= 33 -> arrayOf(READ_MEDIA_IMAGES, READ_MEDIA_VIDEO)
        else -> arrayOf(READ_EXTERNAL_STORAGE)
    }
    val restricted = permissions.take(2).any { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
    Onboarding(permissions, restricted) { revision++ }
    val access = rememberLauncherForActivityResult(RequestMultiplePermissions()) { revision++ }
    var undoId by rememberSaveable { mutableStateOf<String?>(null) }
    val snack = remember { SnackbarHostState() }
    val undo = rememberLauncherForActivityResult(StartIntentSenderForResult()) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            undoId?.let { rememberBinEvent(listOf(it), true); opened = it }; revision++
        }
        undoId = null
    }
    var notice by remember { mutableStateOf<String?>(null) }
    val moved = tr("Moved to bin", "குப்பைக்கு நகர்த்தப்பட்டது")
    val undoLabel = tr("Undo", "மீட்டெடு")
    LaunchedEffect(notice) {
        val id = notice ?: return@LaunchedEffect
        if (Build.VERSION.SDK_INT >= 30 && snack.showSnackbar(moved, undoLabel, duration = SnackbarDuration.Short) == SnackbarResult.ActionPerformed) {
            undoId = id
            runCatching { undo.launch(IntentSenderRequest.Builder(MediaStore.createTrashRequest(contentResolver, listOf(android.net.Uri.parse(id)), false)).build()) }
        }
        notice = null
    }
    var afterTrash by rememberSaveable { mutableStateOf<String?>(null) }
    val trash = rememberLauncherForActivityResult(StartIntentSenderForResult()) {
        if (it.resultCode == android.app.Activity.RESULT_OK) {
            val removed = opened
            if (removed != null) { rememberBinEvent(listOf(removed), category == 9); if (category != 9) notice = removed }
            opened = afterTrash
            shots = shots?.filterNot { item -> item.id == removed }
            revision++
        }
        afterTrash = null
    }
    val names = listOf(tr("Media", "ஊடகம்"), tr("Albums", "ஆல்பம்"), tr("Favourites", "விருப்பம்"), tr("Library", "தொகுப்பு"))
    val icons = listOf(Icons.Default.Home, Icons.Default.List, Icons.Default.Favorite, Icons.Default.Star)
    val groups = listOf(tr("Videos", "காணொளிகள்"), tr("On this day", "இதே நாளில்"), tr("Screenshots", "திரைப்பிடிப்புகள்"),
        tr("Large files · 10 MB+", "பெரிய கோப்புகள் · 10 MB+"), tr("GIFs", "GIF படங்கள்"), tr("Edited copies", "திருத்திய நகல்கள்"),
        tr("Exact duplicates", "ஒரே கோப்புகள்"), tr("Similar photos", "ஒத்த படங்கள்"), tr("Possibly blurry", "மங்கலான படங்கள்"),
        tr("Recycle bin", "குப்பைத் தொட்டி"), tr("Private vault", "தனிப்பட்ட பெட்டகம்"),
        tr("Storage analyser", "சேமிப்பு விவரம்"), "WhatsApp · " + tr("Received images", "பெற்ற படங்கள்"),
        "WhatsApp · " + tr("Sent images", "அனுப்பிய படங்கள்"), "WhatsApp · " + tr("Videos", "காணொளிகள்"), tr("Tagged media", "குறிச்சொற்கள்"),
        tr("Camera","கேமரா"),tr("Downloads","பதிவிறக்கங்கள்"),"Bluetooth",tr("Messaging apps","செய்தி செயலிகள்"),tr("Folders","கோப்புறைகள்"))
    val today = LocalDate.now()
    var hidden by remember { mutableStateOf(prefs.getStringSet("hidden", emptySet()).orEmpty().toSet()) }
    var calendar by remember { mutableStateOf(false) }
    var selected by remember(tab, category, folder, query) { mutableStateOf(emptySet<String>()) }
    var pins by remember { mutableStateOf(prefs.getStringSet("pins",emptySet()).orEmpty().toSet()) }
    val tags = remember(revision) { getSharedPreferences("tags",0).all }
    var sort by remember { mutableIntStateOf(prefs.getInt("sort",0)) }
    val covers = remember(revision) { getSharedPreferences("covers",0).all }
    val items = remember(sort,tags,pins,shots, tab, category, folder, query, favourites, today, hidden) {
        shots.orEmpty().filter { s ->
            (category == 9 || s.folder !in hidden) && (tab != 2 || s.id in favourites) && (folder == null || s.folder == folder) &&
                (query.isBlank() || listOf(s.name, s.album, s.type, s.date.toString(), tags[s.id] as? String ?: "").any { it.contains(query.trim(), true) }) &&
                when (category) {
                    0 -> s.video
                    1 -> s.date.year < today.year && s.date.month == today.month && s.date.dayOfMonth == today.dayOfMonth
                    2 -> s.album.contains("screenshot", true) || s.name.contains("screenshot", true)
                    3 -> s.bytes >= 10_000_000
                    4 -> s.type == "image/gif"
                    5 -> s.name.startsWith("SmartGallery_")
                    12,13,14 -> {
                        val path = s.path ?: s.album
                        path.contains("WhatsApp",true) && if (category == 14) s.video else !s.video && (path.contains("/Sent/",true) == (category == 13))
                    }
                    15 -> tags.containsKey(s.id)
                    16 -> s.album.equals("camera",true)
                    17 -> s.album.startsWith("Download",true) || s.path?.startsWith("Download/",true)==true
                    18 -> (s.path ?: s.album).contains("bluetooth",true)
                    19 -> listOf("WhatsApp","Telegram","Messenger","Signal","Messages","Viber").any { (s.path ?: s.album).contains(it,true) }
                    else -> true
                }
        }.let { if (category == 3) it.sortedByDescending(Shot::bytes) else if(category in 6..8) it else when(sort) {
            1 -> it.sortedByDescending(Shot::modified)
            2 -> it.sortedBy { s -> s.name.lowercase() }
            3 -> it.sortedByDescending(Shot::bytes)
            4 -> it.sortedByDescending(Shot::pixels)
            else -> it.sortedByDescending(Shot::taken)
        } }.let { if (tab==1 && folder==null) it.sortedByDescending { s->s.folder in pins } else it }
    }
    val albums = tab == 1 && folder == null
    val library = tab == 3 && category < 0
    val title = when {
        settings -> tr("Settings", "அமைப்புகள்")
        category >= 0 -> groups[category]
        folder != null -> shots?.find { it.folder == folder }?.album ?: names[1]
        else -> names[tab]
    }
    val current = items.indexOfFirst { it.id == opened }
    fun close() {
        when {
            settings -> settings = false
            search -> { query = ""; search = false }
            folder != null || category >= 0 -> { folder = null; category = -1 }
            else -> tab = 0
        }
    }
    val nested = settings || folder != null || category >= 0 || search
    BackHandler(nested || tab != 0 || current >= 0) { if (current >= 0) opened = null else close() }
    BackHandler(selected.isNotEmpty()) { selected = emptySet() }
    if (calendar) CalendarPicker(shots.orEmpty().filter { it.folder !in hidden }.map { it.date }) { date ->
        calendar = false
        if (date != null) { query = date.toString(); search = true }
    }
    val home = tab == 0 && query.isEmpty()
    val holder = rememberSaveableStateHolder()
    Scaffold(snackbarHost = { SnackbarHost(snack, Modifier.padding(bottom = if (current >= 0) 80.dp else 0.dp)) }, bottomBar = {
        if (!settings && current < 0) NavigationBar {
            // Keep the grid origin and viewport stable for the entire long-press gesture.
            if (selected.isNotEmpty()) {
                SelectionBar(items.filter { it.id in selected }, shots.orEmpty(), category == 9,
                    selectAll = { selected = items.map { it.id }.toSet() },
                    invert = { selected = items.map { it.id }.toSet() - selected },
                    clear = { selected = emptySet() }
                ) { selected = emptySet(); revision++ }
            } else names.forEachIndexed { i, label -> NavigationBarItem(tab == i, {
                tab = i; folder = null; category = -1; query = ""; search = false
            }, { Icon(icons[i], null) }, label = { Text(label, maxLines = 1) }) }
        }
    }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 10.dp)) {
            if (current >= 0) {
                val shot = items[current]
                Viewer(items, current, category == 9, shot.id in favourites, { opened = it }, {
                    favourites = if (shot.id in favourites) favourites - shot.id else favourites + shot.id
                    prefs.edit().putStringSet("stars", favourites).apply()
                    if (tab == 2) opened = null
                }, {
                    if (Build.VERSION.SDK_INT >= 30) try {
                        val request = MediaStore.createTrashRequest(contentResolver, listOf(shot.uri), category != 9)
                        afterTrash = items.neighbourAfterRemoval(current)?.id
                        trash.launch(IntentSenderRequest.Builder(request).build())
                    } catch (_: Exception) { Toast.makeText(this@Browser, "Trash unavailable", Toast.LENGTH_SHORT).show() }
                }, { revision++ })
                return@Column
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (nested) IconButton(::close) { Icon(Icons.Default.ArrowBack, tr("Back", "பின்செல்")) }
                Text(title, Modifier.weight(1f).padding(start = 6.dp), style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (!settings) {
                    if (!library && category !in 6..11 && category != 20 && category != 3) SortMenu(sort) { sort=it; prefs.edit().putInt("sort",it).apply() }
                    if (tab == 0) IconButton({ calendar = true }) { Icon(Icons.Default.DateRange, tr("Calendar", "நாட்காட்டி")) }
                    if (folder != null) TextButton({
                        hidden = hidden + checkNotNull(folder)
                        prefs.edit().putStringSet("hidden", hidden).apply(); folder = null
                    }) { Text(tr("Hide album", "மறை")) }
                    if (!library && category != 10) IconButton({ search = !search; query = "" }) { Icon(Icons.Default.Search, tr("Search", "தேடு")) }
                    IconButton({ settings = true }) { Icon(Icons.Default.Settings, tr("Settings", "அமைப்புகள்")) }
                }
            }
            if (settings) {
                holder.SaveableStateProvider("settings") {
                Column(Modifier.verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text("Smart Gallery   /   ${derivedVersionName()}", color = MaterialTheme.colorScheme.primary)
                    OutlinedButton(language) { Text(tr("தமிழ்", "English")) }
                    GuideLinks()
                    Preferences(mode, choose)
                    GridPreferences(prefs)
                    MoreSettings(colors)
                    if (hidden.isNotEmpty()) {
                        Text(tr("Hidden albums · tap to show", "மறைத்த ஆல்பங்கள் · மீட்க தொடவும்"))
                        hidden.forEach { id -> TextButton({ hidden = hidden - id; prefs.edit().putStringSet("hidden", hidden).apply() }) {
                            Text(shots?.find { it.folder == id }?.album ?: id)
                        } }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(tr("AMOLED black", "AMOLED கருப்பு"), Modifier.weight(1f))
                        Switch(black, { changeBlack() })
                    }
                    Text(tr("Grid columns", "பட வரிசை") + "   $columns")
                    Slider(columns.toFloat(), { changeColumns(it.toInt()) }, valueRange = 2f..6f, steps = 3)
                    Text(tr("Offline only. Favourites are kept on this device.", "இணையம் தேவையில்லை. விருப்பங்கள் இந்தச் சாதனத்தில் மட்டுமே."))
                    TextButton({ startActivity(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        android.net.Uri.parse("package:$packageName"))) }) { Text(tr("App permissions", "அனுமதிகள்")) }
                }
                }
                return@Column
            }
            if (folder != null) {
                val id = checkNotNull(folder)
                Row(Modifier.horizontalScroll(rememberScrollState())) {
                items.firstOrNull()?.let { s -> TextButton({ shortcut(s) }) { Text(tr("Home shortcut","முகப்பில் சேர்")) } }
                TextButton({ pins = if (id in pins) pins - id else pins + id; prefs.edit().putStringSet("pins",pins).apply() }) {
                    Text(if (id in pins) tr("Unpin album", "நீக்கு") else tr("Pin album", "முன்னிலை"))
                }
            }
            }
            if (category == 9) holder.SaveableStateProvider("bin") { BinPanel(shots.orEmpty()) { revision++ } }
            if (search) OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), singleLine = true,
                placeholder = { Text(tr("Name, album, format or YYYY-MM", "பெயர், ஆல்பம், வகை அல்லது YYYY-MM")) })
            if (restricted) TextButton({ access.launch(permissions) }) {
                Text(tr("Allow all photos and videos", "படங்கள் மற்றும் காணொளிகளைத் தேர்ந்தெடு"))
            }
            androidx.compose.material3.pulltorefresh.PullToRefreshBox(
                isRefreshing = refreshing, onRefresh = { refreshing = true; revision++ },
                modifier = Modifier.fillMaxSize()
            ) {
            when {
                category == 20 -> holder.SaveableStateProvider("foldertree") { FolderTree(items) { tab=1; category=-1; folder=it; search=false; query="" } }
                category == 11 -> holder.SaveableStateProvider("storage") { StorageReport(items) }
                category == 10 -> holder.SaveableStateProvider("vault") { Vault { revision++ } }
                shots == null -> Column { CircularProgressIndicator(); if (scanMode in 6..8) Text(tr("Scanning on device…", "தேடுகிறது…")) }
                failed -> Button({ revision++ }) { Text(tr("Couldn’t load · Retry", "மீண்டும் முயலவும்")) }
                library -> holder.SaveableStateProvider("library") { Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(tr("Organise and rediscover", "ஒழுங்குபடுத்து, மீண்டும் காண்"), Modifier.padding(8.dp), color = MaterialTheme.colorScheme.primary)
                    groups.forEachIndexed { i, label ->
                        if (i != 9 || Build.VERSION.SDK_INT >= 30) FilledTonalButton({ category = i }, Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp)) {
                            Icon(listOf(Icons.Default.PlayArrow, Icons.Default.DateRange, Icons.Default.Phone,
                                Icons.Default.Info, Icons.Default.Refresh, Icons.Default.Edit, Icons.Default.List, Icons.Default.Search, Icons.Default.Star, Icons.Default.Delete, Icons.Default.Lock).getOrElse(i) { Icons.Default.Star }, null)
                            Text(label, Modifier.weight(1f).padding(14.dp), style = MaterialTheme.typography.titleMedium)
                            Icon(Icons.Default.KeyboardArrowRight, null)
                        }
                    }
                    TextButton({ revision++ }) { Text(tr("Refresh library", "புதுப்பி")) }
                }
                }
                items.isEmpty() -> Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), Alignment.Center) {
                    Text(if (tab == 2 && !search) tr("Tap the heart on a photo to save it here.", "விருப்பப் படத்தில் இதயத்தைத் தொடவும்.")
                        else tr("No matching media", "ஊடகம் இல்லை"))
                }
                else -> holder.SaveableStateProvider("$tab|$category|$folder|$query") {
                    val state = rememberLazyGridState(if (home && prefs.getBoolean("resume",true)) prefs.getInt("scroll",0) else 0)
                    DisposableEffect(state,home) {
                        onDispose { if (home && prefs.getBoolean("resume",true) && state.layoutInfo.totalItemsCount > 0) prefs.edit().putInt("scroll",state.firstVisibleItemIndex).apply() }
                    }
                    Box(Modifier.fillMaxSize().then(if (!albums) Modifier.pinchColumns(columns, changeColumns) else Modifier)) {
                    Timeline(items, covers, sort, albums, category, columns, state, today, selected, {
                        if (selected.size < 2000) selected = selected + it
                    }, {
                        folder = it; search = false; query = ""
                    }, { id ->
                        when {
                            selected.isEmpty() -> opened = id
                            id in selected -> selected = selected - id
                            selected.size < 2000 -> selected = selected + id
                        }
                    })
                    if (sort == 0 && !albums && items.size > 40 && category !in 3..8) DateRail(items, state)
                    }
                }
                }
            }
        }
    }
}

@Composable private fun Timeline(items: List<Shot>, covers: Map<String,*>, sort:Int, albums: Boolean, category: Int, columns: Int,
    state: LazyGridState, today: LocalDate, selected: Set<String>, select: (String) -> Unit, enter: (String) -> Unit, view: (String) -> Unit) {
    val sections = remember(items, albums, category, sort) { items.groupBy {
        if (albums) it.folder else if (category in 6..8) "scan" else if (category == 3 || sort!=0) "size" else it.date.toString()
    } }
    val format = DateTimeFormatter.ofPattern("EEE, d MMM yyyy", Locale.forLanguageTag(tr("en", "ta")))
    val selectMedia by rememberUpdatedState(select)
    val drag = if (albums) Modifier else Modifier.pointerInput(state) {
        fun hit(p: androidx.compose.ui.geometry.Offset) {
            val key = state.layoutInfo.visibleItemsInfo.firstOrNull {
                p.x >= it.offset.x && p.x < it.offset.x + it.size.width && p.y >= it.offset.y && p.y < it.offset.y + it.size.height
            }?.key as? String
            if (key != null && key.startsWith("content://")) selectMedia(key)
        }
        detectDragGesturesAfterLongPress(onDragStart = { hit(it) }) { change, _ -> change.consume(); hit(change.position) }
    }
    LazyVerticalGrid(GridCells.Fixed(if (albums) 2 else columns), modifier = drag, state = state,
        horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        sections.forEach { (key, batch) ->
            val first = if(albums) batch.firstOrNull { it.id == covers[key] } ?: batch.first() else batch.first()
            if (albums) item(key) {
                Column(Modifier.padding(4.dp).clickable { enter(first.folder) }) {
                    Cover(first, Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(18.dp)))
                    Text("${first.album}  ·  ${batch.size}", Modifier.padding(8.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            } else {
                item(key, span = { GridItemSpan(maxLineSpan) }) {
                    val label = when {
                        category in 6..8 -> tr("Review before deleting", "நீக்குவதற்கு முன் சரிபார்க்கவும்")
                        category == 3 -> tr("Largest first", "பெரியது முதலில்")
                        sort != 0 -> tr("Sorted media","வரிசை")
                        first.date == today -> tr("Today", "இன்று")
                        first.date == today.minusDays(1) -> tr("Yesterday", "நேற்று")
                        else -> format.format(first.date)
                    }
                    Text("$label  ·  ${batch.size}", Modifier.padding(10.dp), fontWeight = FontWeight.Medium)
                }
                items(batch, key = { it.id }) { s ->
                    Cover(s, Modifier.aspectRatio(1f).then(if (s.id in selected) Modifier.border(5.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(9.dp)) else Modifier).clip(RoundedCornerShape(9.dp)).clickable { view(s.id) })
                }
            }
        }
    }
}

// Use the active album/search order, not the unfiltered MediaStore index.
internal fun <T> List<T>.neighbourAfterRemoval(index: Int): T? =
    getOrNull(index + 1) ?: getOrNull(index - 1)
