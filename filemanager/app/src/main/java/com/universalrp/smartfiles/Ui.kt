package com.universalrp.smartfiles

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.universalrp.smartfiles.core.Category
import com.universalrp.smartfiles.core.Fault
import com.universalrp.smartfiles.core.Item
import com.universalrp.smartfiles.core.Names
import com.universalrp.updates.AppLanguage
import com.universalrp.updates.AppLanguageState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.DateFormat
import java.util.Date

/** Tamil first; English when the person chose it. Reading the language here redraws the text when it changes. */
fun tr(ta: String, en: String): String = if (AppLanguageState.current == AppLanguage.TAMIL) ta else en

val isTamil: Boolean get() = AppLanguageState.current == AppLanguage.TAMIL

sealed class Screen {
    object Home : Screen()
    object Browse : Screen()
    /** One kind of file from the whole phone; null shows the recently changed files. */
    class Kind(val category: Category?) : Screen()
    object Search : Screen()
    object Bin : Screen()
    object Tasks : Screen()
    object Wifi : Screen()
    class Archive(val file: File) : Screen()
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
    var clip by mutableStateOf<Clip?>(null)
    /** Changes whenever a task moves on, so progress is drawn again. */
    var tick by mutableIntStateOf(0)
    /** Changes whenever files may have changed, so lists are read again. */
    var generation by mutableIntStateOf(0)
    var resumes by mutableIntStateOf(0)
    var showHidden by mutableStateOf(false)
    var sortKey by mutableStateOf(SortKey.NAME)
    var sortDescending by mutableStateOf(false)
    var bookmarks by mutableStateOf(listOf<String>())
    var message by mutableStateOf<String?>(null)
    var access by mutableStateOf(false)

    val screen: Screen get() = stack.last()
    val current: Tab? get() = tabs.getOrNull(tab)

    fun load(store: Store) {
        showHidden = store.showHidden
        sortKey = store.sortKey
        sortDescending = store.sortDescending
        bookmarks = store.bookmarks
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
        selected.clear()
        while (stack.size > 1) stack.removeAt(stack.size - 1)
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
        if (selected.containsKey(item.ref)) selected.remove(item.ref) else selected[item.ref] = item
    }

    fun setBookmark(path: String, on: Boolean) {
        bookmarks = if (on) (bookmarks - path) + path else bookmarks - path
        Hub.store.bookmarks = bookmarks
    }
}

val ui = AppState()

private val Teal = Color(0xFF0B6B62)
private val Light = lightColorScheme(
    primary = Teal, onPrimary = Color.White, primaryContainer = Color(0xFFBFE9E3), onPrimaryContainer = Color(0xFF00201C),
    secondary = Color(0xFF3F6560), secondaryContainer = Color(0xFFD3ECE7), onSecondaryContainer = Color(0xFF0A1F1C),
    background = Color(0xFFF4F8F8), surface = Color(0xFFF4F8F8), surfaceVariant = Color(0xFFE1EAE9), onSurfaceVariant = Color(0xFF445856),
    error = Color(0xFFA3261B),
)
private val Dark = darkColorScheme(
    primary = Color(0xFF58C9BB), onPrimary = Color(0xFF00372F), primaryContainer = Color(0xFF005046), onPrimaryContainer = Color(0xFFBFE9E3),
    secondary = Color(0xFFA9CCC6), secondaryContainer = Color(0xFF274B46), onSecondaryContainer = Color(0xFFD3ECE7),
    background = Color(0xFF0F1A1C), surface = Color(0xFF0F1A1C), surfaceVariant = Color(0xFF233235), onSurfaceVariant = Color(0xFFA9BDBB),
    error = Color(0xFFFF9A8F),
)

@Composable
fun SmartTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Dark else Light, content = content)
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

fun categoryColor(category: Category): Color = when (category) {
    Category.IMAGE -> Color(0xFF2E7D32)
    Category.VIDEO -> Color(0xFFC62828)
    Category.AUDIO -> Color(0xFF6A1B9A)
    Category.DOCUMENT -> Color(0xFF1565C0)
    Category.ARCHIVE -> Color(0xFF8D6E00)
    Category.APK -> Color(0xFF00796B)
    Category.OTHER -> Color(0xFF607D8B)
}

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
            Text(title, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(horizontal = 4.dp))
            actions()
        }
    }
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

@Composable
fun FileIcon(item: Item) {
    val category = if (item.isDir) Category.OTHER else Names.category(item.name)
    val picture = !item.isDir && category == Category.IMAGE && Thumbs.supports(Names.extension(item.name))
    val bitmap by produceState<Bitmap?>(if (picture) Thumbs.cached(item.ref, item.modified) else null, item.ref, item.modified) {
        if (picture && value == null) value = withContext(Dispatchers.IO) { Thumbs.load(item.ref, item.modified, 160) }
    }
    Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) {
        val shown = bitmap
        if (shown != null) {
            Image(shown.asImageBitmap(), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(44.dp).clip(RoundedCornerShape(8.dp)))
        } else if (item.isDir) {
            Icon(painterResource(R.drawable.ic_folder), contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(34.dp))
        } else {
            Icon(painterResource(categoryIcon(category)), contentDescription = null, tint = categoryColor(category), modifier = Modifier.size(30.dp))
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FileRow(item: Item, subtitle: String, selected: Boolean, selecting: Boolean, onClick: () -> Unit, onLong: () -> Unit) {
    Row(
        Modifier.fillMaxWidth()
            .background(if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
            .combinedClickable(onClick = onClick, onLongClick = onLong)
            .testTag("row:" + item.name)
            .heightIn(min = 60.dp).padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FileIcon(item)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(item.name, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (subtitle.isNotEmpty()) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (selecting) Checkbox(checked = selected, onCheckedChange = { onClick() })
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
