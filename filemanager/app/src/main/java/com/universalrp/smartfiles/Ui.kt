package com.universalrp.smartfiles

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.universalrp.smartfiles.core.Category
import com.universalrp.smartfiles.core.Fault
import com.universalrp.smartfiles.core.Item
import com.universalrp.smartfiles.core.JobKind
import com.universalrp.smartfiles.core.Names
import com.universalrp.updates.AppLanguage
import com.universalrp.updates.AppLanguageState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.withContext
import java.io.File
import java.text.DateFormat
import java.util.Date

/** Tamil first; English when the person chose it. Reading the language here redraws the text when it changes. */
fun tr(ta: String, en: String): String = if (AppLanguageState.current == AppLanguage.TAMIL) ta else en

val isTamil: Boolean get() = AppLanguageState.current == AppLanguage.TAMIL

/** How the line at the bottom of the screen speaks: a plain word, "done", or "this did not work". */
enum class Tone { INFO, DONE, FAILED }

sealed class Screen {
    object Home : Screen()
    object Vault : Screen()
    class Analysis(val root: File, val mode: AnalysisMode = AnalysisMode.LARGEST) : Screen()
    object Browse : Screen()
    /** One kind of file from the whole phone; null shows the recently changed files. */
    class Kind(val category: Category?) : Screen()
    object Search : Screen()
    object Bin : Screen()
    object Tasks : Screen()
    object Wifi : Screen()
    class Archive(val file: File) : Screen()
    /** The built-in picture viewer, audio player, video player, and text viewer and editor. */
    class Picture(val file: File) : Screen()
    class Sound(val file: File) : Screen()
    class Video(val file: File) : Screen()
    class Document(val file: File) : Screen()
    class Words(val file: File) : Screen()
    object Settings : Screen()
    object About : Screen()
    object Guide : Screen()
}

class Tab(start: String) {
    var path by mutableStateOf(start)
    /** Folders this tab came through, for the Back key. */
    val back = ArrayList<String>()
    val positions = HashMap<String, Pair<Int, Int>>()

    fun go(to: String) {
        if (to == path) return
        back.add(path)
        if (back.size > 100) back.removeAt(0)
        path = to
    }
}

class Clip(val refs: List<String>, val move: Boolean)

/** What the screens share. One per app process, so turning the phone does not lose it. */
class AppState {
    val tabs = mutableStateListOf<Tab>()
    var tab by mutableIntStateOf(0)
    val stack = mutableStateListOf<Screen>(Screen.Home)
    val selected = mutableStateMapOf<String, Item>()
    var shortcutApk by mutableStateOf<File?>(null)
    var clip by mutableStateOf<Clip?>(null)
    /** Changes whenever a task moves on, so progress is drawn again. */
    var tick by mutableIntStateOf(0)
    /** Changes whenever files may have changed, so lists are read again. */
    var generation by mutableIntStateOf(0)
    var resumes by mutableIntStateOf(0)
    var showHidden by mutableStateOf(false)
    var sortKey by mutableStateOf(SortKey.NAME)
    var sortDescending by mutableStateOf(false)
    private val messageText = mutableStateOf<String?>(null)
    /** The line at the bottom of the screen. Set this way it is a plain word; [done] and [failed] give it their colour. */
    var message: String?
        get() = messageText.value
        set(value) { tone = Tone.INFO; messageText.value = value }
    var tone by mutableStateOf(Tone.INFO)
        private set
    /** The row that was ticked last. It is kept in view when the actions take the lower part of the screen. */
    var lastTicked by mutableStateOf<String?>(null)
    /** Where the video that was open last had come to, so that turning the phone goes on from there. */
    var videoPlace: Pair<String, Int>? = null
    var access by mutableStateOf(false)
    var theme by mutableStateOf(ThemeChoice.DAY_NIGHT)
    /** True from seven in the evening to six in the morning; the activity keeps it up to date. */
    var night by mutableStateOf(false)
    /** True when the phone itself is set to dark. */
    var phoneDark by mutableStateOf(false)
    /** True when this app answers "open a document" for other apps on this device (see Picker.kt). */
    var picker by mutableStateOf(false)
    /** False while the app is not on the screen; the audio player pauses then. */
    var shown by mutableStateOf(true)
    /** Where the home page is scrolled to. Kept here, so coming back from a folder shows the same place. */
    // Keep row heights stable while the home screen refreshes after Back.
    var lastTotals: Map<Category, Media.Total>? = null
    var lastBinSize = -1L
    var homeScroll by mutableStateOf(ScrollState(0))
    /** Where each list that is not a folder (one kind of file, the recent files) is scrolled to. */
    val listPlaces = HashMap<String, Pair<Int, Int>>()
    /** What was opened last from each list, so that a TV remote's cursor goes back to it. */
    val lastOpened = HashMap<String, String>()
    /** What is typed into the search field; it is still there when a found file has been looked at. */
    var searchQuery by mutableStateOf("")

    /** Whether the screens are drawn dark right now. */
    val dark: Boolean
        get() = when (theme) {
            ThemeChoice.DAY_NIGHT -> night
            ThemeChoice.PHONE -> phoneDark
            ThemeChoice.LIGHT -> false
            ThemeChoice.DARK -> true
        }

    val screen: Screen get() = stack.last()
    val current: Tab? get() = tabs.getOrNull(tab)

    fun load(store: Store) {
        showHidden = store.showHidden
        sortKey = store.sortKey
        sortDescending = store.sortDescending
        theme = store.theme
    }

    fun push(screen: Screen) {
        selected.clear()
        stack.add(screen)
    }

    fun pop() {
        selected.clear()
        if (stack.size > 1) stack.removeAt(stack.size - 1)
    }

    fun home() {
        shortcutApk = null
        selected.clear()
        while (stack.size > 1) stack.removeAt(stack.size - 1)
    }

    /** A new search starts with an empty field. */
    fun openSearch() {
        searchQuery = ""
        push(Screen.Search)
    }

    /** Shows a folder from another screen: the open tab starts afresh there, or a new tab is made. */
    fun openFolder(path: String, newTab: Boolean = false) {
        selected.clear()
        val now = current
        if (now == null || newTab) {
            if (tabs.size >= 8) tabs.removeAt(0)
            tabs.add(Tab(path))
            tab = tabs.size - 1
        } else {
            now.back.clear()
            now.path = path
        }
        while (stack.size > 1 && stack.last() !is Screen.Browse) stack.removeAt(stack.size - 1)
        if (stack.last() !is Screen.Browse) stack.add(Screen.Browse)
    }

    fun toggle(item: Item) {
        if (selected.containsKey(item.ref)) {
            selected.remove(item.ref)
            if (lastTicked == item.ref) lastTicked = null
        } else {
            selected[item.ref] = item
            lastTicked = item.ref
        }
    }

    /** Says that an action has been carried out (owner's request, 15 December 2026: every action answers). */
    fun done(text: String) {
        message = text
        tone = Tone.DONE
    }

    fun failed(text: String) {
        message = text
        tone = Tone.FAILED
    }

}

val ui = AppState()

// By day: a plain white page with strong colours. At night: a neutral dark page with the same
// colours made lighter, so they stay easy to tell apart.
private val Light = lightColorScheme(
    primary = Color(0xFF00796B), onPrimary = Color.White, primaryContainer = Color(0xFFB2F1E8), onPrimaryContainer = Color(0xFF00201C),
    secondary = Color(0xFF00695C), onSecondary = Color.White, secondaryContainer = Color(0xFFE0F5F1), onSecondaryContainer = Color(0xFF06201C),
    tertiary = Color(0xFF1565C0), onTertiary = Color.White,
    background = Color.White, onBackground = Color(0xFF10191C), surface = Color.White, onSurface = Color(0xFF10191C),
    surfaceVariant = Color(0xFFEEF3F6), onSurfaceVariant = Color(0xFF47575D), outline = Color(0xFF82939A), outlineVariant = Color(0xFFD5DEE2),
    surfaceTint = Color(0xFF00796B), inverseSurface = Color(0xFF263238), inverseOnSurface = Color.White,
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFF8FAFB), surfaceContainer = Color(0xFFF3F6F8),
    surfaceContainerHigh = Color(0xFFEDF1F3), surfaceContainerHighest = Color(0xFFE5EAED),
    error = Color(0xFFC62828), onError = Color.White,
)
private val Dark = darkColorScheme(
    primary = Color(0xFF4FD8C4), onPrimary = Color(0xFF003730), primaryContainer = Color(0xFF00504A), onPrimaryContainer = Color(0xFFB2F1E8),
    secondary = Color(0xFF9FD8CE), onSecondary = Color(0xFF00382F), secondaryContainer = Color(0xFF1F4A44), onSecondaryContainer = Color(0xFFD3F0EA),
    tertiary = Color(0xFF90CAF9), onTertiary = Color(0xFF00315C),
    background = Color(0xFF0E1113), onBackground = Color(0xFFE8EDEF), surface = Color(0xFF0E1113), onSurface = Color(0xFFE8EDEF),
    surfaceVariant = Color(0xFF1F262A), onSurfaceVariant = Color(0xFFB5C2C7), outline = Color(0xFF809096), outlineVariant = Color(0xFF39444A),
    surfaceTint = Color(0xFF4FD8C4), inverseSurface = Color(0xFFE8EDEF), inverseOnSurface = Color(0xFF10191C),
    surfaceContainerLowest = Color(0xFF090B0C), surfaceContainerLow = Color(0xFF14181B), surfaceContainer = Color(0xFF191E21),
    surfaceContainerHigh = Color(0xFF22282C), surfaceContainerHighest = Color(0xFF2C3338),
    error = Color(0xFFFF8A80), onError = Color(0xFF5F0A0A),
)

@Composable
fun SmartTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (ui.dark) Dark else Light, content = content)
}

fun copyText(context: Context, text: String) {
    val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    manager.setPrimaryClip(ClipData.newPlainText("Smart File Manager", text))
}

fun dateText(time: Long): String =
    if (time <= 0) "" else DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(time))

fun categoryName(category: Category?): String = when (category) {
    Category.IMAGE -> tr("படங்கள்", "Images")
    Category.VIDEO -> tr("வீடியோக்கள்", "Videos")
    Category.AUDIO -> tr("ஒலிக் கோப்புகள்", "Audio")
    Category.DOCUMENT -> tr("ஆவணங்கள்", "Documents")
    Category.ARCHIVE -> tr("சுருக்கக் கோப்புகள்", "Archives")
    Category.APK -> tr("செயலிக் கோப்புகள் (APK)", "App files (APK)")
    Category.OTHER -> tr("மற்றவை", "Other")
    null -> tr("சமீபத்தியவை", "Recent")
}

fun categoryIcon(category: Category): Int = when (category) {
    Category.IMAGE -> R.drawable.ic_image
    Category.VIDEO -> R.drawable.ic_video
    Category.AUDIO -> R.drawable.ic_audio
    Category.DOCUMENT -> R.drawable.ic_document
    Category.ARCHIVE -> R.drawable.ic_archive
    Category.APK -> R.drawable.ic_apk
    Category.OTHER -> R.drawable.ic_file
}

/** The strong colour of a kind of file: the round badges on the home screen use it with a white picture. */
fun badgeColor(category: Category): Color = when (category) {
    Category.IMAGE -> Color(0xFF8E24AA)
    Category.VIDEO -> Color(0xFFE53935)
    Category.AUDIO -> Color(0xFF00897B)
    Category.DOCUMENT -> Color(0xFF1E66D0)
    Category.ARCHIVE -> Color(0xFFEF6C00)
    Category.APK -> Color(0xFF558B2F)
    Category.OTHER -> Color(0xFF546E7A)
}

/** The colour of a file's picture in a list: strong on white, lighter on the dark page. */
fun categoryColor(category: Category): Color = if (!ui.dark) badgeColor(category) else when (category) {
    Category.IMAGE -> Color(0xFFCE93D8)
    Category.VIDEO -> Color(0xFFEF9A9A)
    Category.AUDIO -> Color(0xFF80CBC4)
    Category.DOCUMENT -> Color(0xFF90CAF9)
    Category.ARCHIVE -> Color(0xFFFFB74D)
    Category.APK -> Color(0xFFAED581)
    Category.OTHER -> Color(0xFFB0BEC5)
}

val FolderColor = Color(0xFFF6A609)

fun faultText(fault: Fault): String = when (fault) {
    Fault.NOT_FOUND -> tr("கிடைக்கவில்லை", "Not found")
    Fault.INTO_ITSELF -> tr("ஒரு கோப்புறையை அதற்குள்ளேயே வைக்க முடியாது", "A folder cannot be put inside itself")
    Fault.CANNOT_READ -> tr("படிக்க முடியவில்லை", "Could not be read")
    Fault.CANNOT_WRITE -> tr("எழுத முடியவில்லை", "Could not be written")
    Fault.CANNOT_DELETE -> tr("நீக்க முடியவில்லை", "Could not be deleted")
    Fault.NO_SPACE -> tr("போதிய இடம் இல்லை", "Not enough free space")
    Fault.NAME_INVALID -> tr("இந்தப் பெயரைப் பயன்படுத்த முடியாது", "This name cannot be used")
    Fault.INCOMPLETE -> tr("முழுமையாக நகலாகவில்லை", "Was not copied completely")
    Fault.ENCRYPTED -> tr("கடவுச்சொல்லால் பூட்டப்பட்டது", "Locked with a password")
    Fault.WRONG_PASSWORD -> tr("தவறான கடவுச்சொல்", "Wrong password")
    Fault.DAMAGED -> tr("கோப்பு சேதமடைந்துள்ளது", "The file is damaged")
    Fault.UNSUPPORTED -> tr("இந்த வகை ஆதரிக்கப்படவில்லை", "This kind is not supported")
    Fault.UNSAFE_PATH -> tr("பாதுகாப்பற்ற பாதை; தவிர்க்கப்பட்டது", "Unsafe path; left out")
    Fault.NO_BIN -> tr("இங்கே மறுசுழற்சித் தொட்டி இல்லை", "No recycle bin here")
    Fault.OTHER -> tr("பிழை", "Error")
}

/** The storage a path lies on, and its name for people. */
fun volumeOf(path: String): Volume? =
    Hub.volumes.filter { path == it.root.path || path.startsWith(it.root.path + "/") }.maxByOrNull { it.root.path.length }

fun volumeName(volume: Volume): String =
    if (volume.primary) tr("உள் சேமிப்பு", "Internal storage") else volume.description

/** The colour of "done" in the line at the bottom; white letters on it are easy to read by day and by night. */
val DoneGreen = Color(0xFF1B7F3B)
val OnDoneGreen = Color.White

/** The name a folder goes by on the screen: "Internal storage" for the top of the phone's storage, else its own name. */
fun folderTitle(path: String): String {
    val volume = volumeOf(path)
    return if (volume != null && volume.root.path == path) volumeName(volume) else File(path).name.ifEmpty { "/" }
}

private fun counted(count: Int): String = if (count == 1) tr("1 உருப்படி", "1 item") else tr("$count உருப்படிகள்", "$count items")

/**
 * What is said when a task has ended well. [made] is the name of the one new thing the task made
 * (the folder of an extracted archive, a new archive), [into] the name of the folder a copy went to.
 */
fun doneText(kind: JobKind, count: Int, skipped: Int, made: String?, into: String?): String {
    val text = when (kind) {
        JobKind.COPY -> if (into.isNullOrEmpty()) tr("நகலெடுக்கப்பட்டது: ${counted(count)}", "Copied ${counted(count)}")
            else tr("நகலெடுக்கப்பட்டது: ${counted(count)} → $into", "Copied ${counted(count)} to \"$into\"")
        JobKind.MOVE -> if (into.isNullOrEmpty()) tr("நகர்த்தப்பட்டது: ${counted(count)}", "Moved ${counted(count)}")
            else tr("நகர்த்தப்பட்டது: ${counted(count)} → $into", "Moved ${counted(count)} to \"$into\"")
        JobKind.DELETE -> tr("நிரந்தரமாக நீக்கப்பட்டது: ${counted(count)}", "Deleted for ever: ${counted(count)}")
        JobKind.TRASH -> tr("மறுசுழற்சித் தொட்டிக்கு நகர்த்தப்பட்டது: ${counted(count)}", "Moved to the recycle bin: ${counted(count)}")
        JobKind.RESTORE -> tr("மீட்டெடுக்கப்பட்டது: ${counted(count)}", "Restored: ${counted(count)}")
        JobKind.EMPTY_BIN -> tr("தொட்டியிலிருந்து நீக்கப்பட்டது: ${counted(count)}", "Removed from the recycle bin: ${counted(count)}")
        JobKind.EXTRACT -> if (made.isNullOrEmpty()) tr("பிரித்தெடுக்கப்பட்டது", "Extracted")
            else tr("பிரித்தெடுக்கப்பட்டது. புதிய கோப்புறை: $made", "Extracted into the new folder \"$made\"")
        JobKind.COMPRESS -> if (made.isNullOrEmpty()) tr("சுருக்கப்பட்டது", "Compressed")
            else tr("சுருக்கப்பட்டது. புதிய கோப்பு: $made", "Compressed into the new file \"$made\"")
    }
    return if (skipped > 0) text + tr(" ($skipped தவிர்க்கப்பட்டன)", " ($skipped skipped)") else text
}

/**
 * The row that was ticked last stays where it can be seen (owner's request, 15 December 2026).
 * The actions take the lower part of the screen when something is ticked, and the list gets
 * shorter by that much; a row near the bottom would then lie out of view, and nobody could
 * see what is about to be deleted or moved. The list is moved only when its height changes or
 * another row is ticked: a finger that scrolls away afterwards is left alone.
 */
@Composable
fun KeepTickedInView(state: LazyListState, list: List<Item>) {
    val ref = ui.lastTicked
    val nothing = ui.selected.isEmpty()
    LaunchedEffect(nothing) { if (nothing) ui.lastTicked = null }
    LaunchedEffect(state, list, ref) {
        if (ref == null) return@LaunchedEffect
        val index = list.indexOfFirst { it.ref == ref }
        if (index < 0) return@LaunchedEffect
        snapshotFlow { state.layoutInfo.viewportEndOffset }.collectLatest { end ->
            if (!ui.selected.containsKey(ref)) return@collectLatest
            val info = state.layoutInfo
            val row = info.visibleItemsInfo.firstOrNull { it.index == index }
            when {
                // Wholly below the shorter list: brought to about the middle of it.
                row == null -> state.animateScrollToItem(index, -((end - info.viewportStartOffset) / 2).coerceAtLeast(0))
                row.offset + row.size > end -> state.animateScrollBy((row.offset + row.size - end).toFloat())
                row.offset < info.viewportStartOffset -> state.animateScrollBy((row.offset - info.viewportStartOffset).toFloat())
            }
        }
    }
}

@Composable
fun Bar(title: String, onBack: (() -> Unit)?, actions: @Composable RowScope.() -> Unit = {}) {
    Surface(color = MaterialTheme.colorScheme.surface, shadowElevation = 2.dp) {
        Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            if (onBack != null) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("back")) {
                    Icon(painterResource(R.drawable.ic_back), contentDescription = tr("பின்செல்", "Back"))
                }
            } else {
                Spacer(Modifier.width(12.dp))
            }
            Text(title, style = if (isTamil) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f).padding(horizontal = 4.dp))
            actions()
        }
    }
}

/**
 * For a TV remote or a keyboard: when a list is shown again, the cursor goes back to what was
 * opened from it last, instead of starting at the top. It happens once for each return. A finger
 * has no cursor, and there this changes nothing.
 */
fun Modifier.returnFocus(place: String, key: String): Modifier = composed {
    val wanted = remember(place, key) { ui.lastOpened[place] == key }
    val requester = remember { FocusRequester() }
    if (wanted) LaunchedEffect(requester) {
        // The row may not be laid out in the very first moment; then it is tried again shortly after.
        for (attempt in 0 until 5) {
            try {
                requester.requestFocus()
                break
            } catch (e: IllegalStateException) {
                delay(60)
            }
        }
        if (ui.lastOpened[place] == key) ui.lastOpened.remove(place)
    }
    if (wanted) Modifier.focusRequester(requester) else Modifier
}

@Composable
fun BarIcon(icon: Int, label: String, tag: String, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.testTag(tag)) { Icon(painterResource(icon), contentDescription = label) }
}

@Composable
fun Pill(text: String, selected: Boolean, tag: String = "", onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Text(
        text, maxLines = 1,
        color = if (selected) colors.onPrimary else colors.onSurface,
        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
        style = MaterialTheme.typography.labelLarge,
        modifier = Modifier.padding(end = 8.dp, top = 4.dp, bottom = 4.dp).clip(RoundedCornerShape(50))
            .background(if (selected) colors.primary else Color.Transparent)
            .border(1.dp, if (selected) colors.primary else colors.outline, RoundedCornerShape(50))
            .clickable(onClick = onClick).testTag(tag).padding(horizontal = 14.dp, vertical = 9.dp),
    )
}

/** A white picture on a round patch of strong colour. */
@Composable
fun Badge(icon: Int, color: Color, size: Dp = 52.dp) {
    Box(Modifier.size(size).clip(CircleShape).background(color), contentAlignment = Alignment.Center) {
        Icon(painterResource(icon), contentDescription = null, tint = Color.White, modifier = Modifier.size(size * 0.5f))
    }
}

/** Puts its children side by side and starts a new line when the row is full, so nothing has to be slid into view. */
@Composable
fun Wrap(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Layout(content = content, modifier = modifier) { measurables, constraints ->
        val placeables = measurables.map { it.measure(constraints.copy(minWidth = 0, minHeight = 0)) }
        val widest = constraints.maxWidth
        val xs = IntArray(placeables.size)
        val ys = IntArray(placeables.size)
        var x = 0
        var y = 0
        var line = 0
        var used = 0
        placeables.forEachIndexed { index, placeable ->
            if (x > 0 && x + placeable.width > widest) {
                x = 0
                y += line
                line = 0
            }
            xs[index] = x
            ys[index] = y
            x += placeable.width
            if (x > used) used = x
            if (placeable.height > line) line = placeable.height
        }
        val width = (if (constraints.hasBoundedWidth) widest else used).coerceAtLeast(constraints.minWidth)
        val height = (y + line).coerceIn(constraints.minHeight, constraints.maxHeight)
        layout(width, height) {
            placeables.forEachIndexed { index, placeable -> placeable.placeRelative(xs[index], ys[index]) }
        }
    }
}

@Composable
fun FileIcon(item: Item) {
    val category = if (item.isDir) Category.OTHER else Names.category(item.name)
    val context = androidx.compose.ui.platform.LocalContext.current
    val extension = Names.extension(item.name)
    val preview = !item.isDir && category in setOf(Category.APK, Category.AUDIO, Category.VIDEO, Category.IMAGE)
    val bitmap = androidx.compose.runtime.key(item.ref, item.modified) {
        produceState<Bitmap?>(if (preview) Thumbs.cached(item.ref, item.modified) else null) {
            if (preview && value == null) value = withContext(Dispatchers.IO) { Thumbs.artwork(context, item) }
        }
    }
    Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) {
        val shown = bitmap.value
        if (shown != null) {
            Image(shown.asImageBitmap(), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(44.dp).clip(RoundedCornerShape(8.dp)))
        } else if (item.isDir) {
            Icon(painterResource(R.drawable.ic_folder), contentDescription = null, tint = FolderColor, modifier = Modifier.size(36.dp))
        } else if (extension.isNotBlank() && category in setOf(Category.DOCUMENT, Category.ARCHIVE, Category.OTHER)) {
            val color = when (extension) {
                "pdf" -> Color(0xFFC62828)
                "xls", "xlsx", "csv", "ods" -> Color(0xFF177245)
                "ppt", "pptx", "odp" -> Color(0xFFC44419)
                else -> badgeColor(category)
            }
            Box(Modifier.size(38.dp).background(color, RoundedCornerShape(7.dp)), contentAlignment = Alignment.Center) {
                Text(extension.take(4).uppercase(), color = Color.White, style = MaterialTheme.typography.labelSmall, maxLines = 1)
            }
        } else {
            Icon(painterResource(categoryIcon(category)), contentDescription = null, tint = categoryColor(category), modifier = Modifier.size(30.dp))
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FileRow(
    item: Item, subtitle: String, selected: Boolean, selecting: Boolean, onClick: () -> Unit, onLong: () -> Unit,
    /** The list this row stands in, when the cursor should come back to the row that was opened. */
    place: String? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        Modifier.fillMaxWidth()
            .background(if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
            .then(if (place != null) Modifier.returnFocus(place, item.ref) else Modifier)
            .combinedClickable(onClick = {
                if (place != null && !selecting) ui.lastOpened[place] = item.ref
                onClick()
            }, onLongClick = onLong)
            .testTag("row:" + item.name)
            .heightIn(min = 60.dp).padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FileIcon(item)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            // One line, shortened in the middle: the start of a long name and its ending (.zip, .pdf) both stay readable.
            Text(item.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
            if (subtitle.isNotEmpty()) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (selecting) Checkbox(checked = selected, onCheckedChange = { onClick() }) else trailing?.invoke()
    }
}

fun itemSubtitle(item: Item, withFolder: Boolean = false): String {
    val parts = ArrayList<String>()
    if (!item.isDir) parts.add(Names.size(item.size))
    if (item.modified > 0) parts.add(dateText(item.modified))
    if (withFolder) File(item.ref).parent?.let { parent ->
        val volume = volumeOf(parent)
        parts.add(if (volume == null) parent else volumeName(volume) + parent.removePrefix(volume.root.path))
    }
    return parts.joinToString(" · ")
}
