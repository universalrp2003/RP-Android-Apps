package com.universalrp.smartfiles

import android.content.ClipData
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.universalrp.smartfiles.core.Category
import com.universalrp.smartfiles.core.DayNight
import com.universalrp.smartfiles.core.Kinds
import com.universalrp.smartfiles.core.Names
import com.universalrp.updates.AppLanguageState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Calendar

/**
 * Lets another app ask the person for files: a music player that says "add songs", a messenger
 * that says "attach a file". On a television there is often no other app that answers this.
 *
 * What the other app gets: read access to exactly the files the person ticks here, and to
 * nothing else. It gets no access to a folder, and it cannot write. The access can be kept by
 * that app, so a playlist still opens after the device was switched off and on.
 */
class PickActivity : ComponentActivity() {
    companion object {
        /** More files than this in one answer would not fit into what Android passes between apps. */
        const val MOST = 500

        /** The kinds of file the asking app wants, as it named them. */
        fun wanted(intent: Intent?): List<String> {
            val several = try { intent?.getStringArrayExtra(Intent.EXTRA_MIME_TYPES) } catch (e: RuntimeException) { null }
            val list = several?.filter { it.isNotBlank() }?.takeIf { it.isNotEmpty() } ?: listOfNotNull(intent?.type?.takeIf { it.isNotBlank() })
            return list.ifEmpty { listOf("*/*") }
        }

        /** True when a file of this name is of one of the wanted kinds. */
        fun accepts(name: String, kinds: List<String>): Boolean = Kinds.accepts(name, Opening.mime(name), kinds)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        Hub.init(this)
        ui.load(Hub.store)
        ui.night = DayNight.isNight(Calendar.getInstance().get(Calendar.HOUR_OF_DAY))
        ui.phoneDark = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        val dark = ui.dark
        val style = if (dark) SystemBarStyle.dark(Color.TRANSPARENT) else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
        window.setBackgroundDrawable(ColorDrawable(if (dark) 0xFF0E1113.toInt() else Color.WHITE))
        super.onCreate(savedInstanceState)
        AppLanguageState.initialize(this)
        val asked = intent
        val many = try { asked?.getBooleanExtra(Intent.EXTRA_ALLOW_MULTIPLE, false) == true } catch (e: RuntimeException) { false }
        val kinds = wanted(asked)
        setContent {
            SmartTheme {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    Box(Modifier.fillMaxSize().systemBarsPadding()) {
                        PickScreen(many, kinds, onDone = { answer(it) }, onCancel = { setResult(RESULT_CANCELED); finish() })
                    }
                }
            }
        }
    }

    private fun answer(files: List<File>) {
        val addresses = files.take(MOST).filter { it.isFile }.mapNotNull { Opening.address(this, it) }
        if (addresses.isEmpty()) {
            setResult(RESULT_CANCELED)
            finish()
            return
        }
        // Reading only, for these files only. "Persistable" lets the asking app keep the access
        // after a restart; without it a saved playlist would be empty the next day.
        val result = Intent().addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
        result.data = addresses[0]
        val clip = ClipData.newRawUri(null, addresses[0])
        for (i in 1 until addresses.size) clip.addItem(ClipData.Item(addresses[i]))
        result.clipData = clip
        setResult(RESULT_OK, result)
        finish()
    }
}

@Composable
private fun PickScreen(many: Boolean, kinds: List<String>, onDone: (List<File>) -> Unit, onCancel: () -> Unit) {
    val context = LocalContext.current
    var access by remember { mutableStateOf(Device.hasAccess(context)) }
    if (!access) {
        Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(tr("ஸ்மார்ட் கோப்பு மேலாளர்", "Smart File Manager"), style = MaterialTheme.typography.headlineSmall)
            Text(tr(
                "கோப்புகளைக் காட்ட, இந்தச் செயலிக்கு இன்னும் அனுமதி இல்லை. ஸ்மார்ட் கோப்பு மேலாளரை ஒரு முறை திறந்து அனுமதி கொடுத்து, பிறகு இங்கே திரும்பி வரவும்.",
                "This app has not yet been allowed to show files. Open Smart File Manager once, give the permission there, and then come back here.",
            ), modifier = Modifier.testTag("pickNoAccess"))
            Button(onClick = { try { context.startActivity(Intent(context, MainActivity::class.java)) } catch (e: Exception) { } }) { Text(tr("ஸ்மார்ட் கோப்பு மேலாளரைத் திற", "Open Smart File Manager")) }
            TextButton(onClick = { access = Device.hasAccess(context) }) { Text(tr("மீண்டும் முயற்சி செய்", "Try again")) }
            TextButton(onClick = onCancel) { Text(tr("ரத்து", "Cancel")) }
        }
        return
    }
    val volumes = remember { Hub.volumes }
    var path by remember {
        mutableStateOf(Media.downloads().takeIf { it.isDirectory }?.path ?: volumes.firstOrNull()?.root?.path ?: "/storage")
    }
    val picked = remember { mutableStateMapOf<String, File>() }
    var list by remember { mutableStateOf<List<File>?>(null) }
    LaunchedEffect(path) {
        list = null
        list = withContext(Dispatchers.IO) {
            val all = try { File(path).listFiles() } catch (e: SecurityException) { null } ?: emptyArray()
            all.filter { visibleInList(it.name, false) && (it.isDirectory || PickActivity.accepts(it.name, kinds)) }
                .sortedWith { a, b -> if (a.isDirectory != b.isDirectory) (if (a.isDirectory) -1 else 1) else Names.natural(a.name, b.name) }
        }
    }
    val top = volumes.any { it.root.path == path }
    val up: () -> Unit = {
        val parent = File(path).parent
        if (top || parent == null) onCancel() else path = parent
    }
    BackHandler { up() }
    Column(Modifier.fillMaxSize()) {
        Bar(if (many) tr("கோப்புகளைத் தேர்ந்தெடு", "Choose files") else tr("ஒரு கோப்பைத் தேர்ந்தெடு", "Choose a file"), onBack = up)
        Text(
            tr("நீங்கள் இங்கே தேர்ந்தெடுக்கும் கோப்புகளை மட்டும், கேட்ட செயலி படிக்க முடியும்.", "The app that asked can read only the files you choose here."),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp),
        )
        if (volumes.size > 1) Row(Modifier.padding(horizontal = 12.dp)) {
            for (volume in volumes) Pill(volumeName(volume), path == volume.root.path || path.startsWith(volume.root.path + "/"), "pickVolume") { path = volume.root.path }
        }
        Text(path, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.StartEllipsis, modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp).testTag("pickPath"))
        HorizontalDivider()
        val shown = list
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                shown == null -> Text(tr("படிக்கிறது…", "Reading…"), modifier = Modifier.padding(24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                shown.isEmpty() -> Text(
                    tr("இங்கே தேர்ந்தெடுக்கக்கூடிய கோப்பு எதுவும் இல்லை.", "There is no file here that can be chosen."),
                    modifier = Modifier.padding(24.dp).testTag("pickEmpty"), color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                else -> LazyColumn(Modifier.fillMaxSize().testTag("pickList")) {
                    items(shown, key = { it.path }) { file ->
                        val folder = file.isDirectory
                        val ticked = picked.containsKey(file.path)
                        Row(
                            Modifier.fillMaxWidth().clickable {
                                if (folder) {
                                    path = file.path
                                } else if (!many) {
                                    onDone(listOf(file))
                                } else if (ticked) {
                                    picked.remove(file.path)
                                } else if (picked.size < PickActivity.MOST) {
                                    picked[file.path] = file
                                }
                            }.testTag("pickRow:" + file.name).heightIn(min = 56.dp).padding(horizontal = 14.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            val category = Names.category(file.name)
                            if (folder) Icon(painterResource(R.drawable.ic_folder), contentDescription = null, tint = FolderColor, modifier = Modifier.size(32.dp))
                            else Icon(painterResource(categoryIcon(category)), contentDescription = null, tint = categoryColor(category), modifier = Modifier.size(28.dp))
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(file.name, maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
                                if (!folder) Text(Names.size(file.length()), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (many && !folder) Checkbox(checked = ticked, onCheckedChange = null)
                        }
                    }
                }
            }
        }
        Surface(color = MaterialTheme.colorScheme.secondaryContainer, modifier = Modifier.fillMaxWidth()) {
            Row(Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onCancel, modifier = Modifier.testTag("pickCancel")) { Text(tr("ரத்து", "Cancel")) }
                Spacer(Modifier.weight(1f))
                if (many) {
                    TextButton(onClick = {
                        shown?.filter { it.isFile }?.forEach { if (picked.size < PickActivity.MOST) picked[it.path] = it }
                    }, enabled = shown?.any { it.isFile } == true, modifier = Modifier.testTag("pickAll")) { Text(tr("இங்குள்ள அனைத்தும்", "All here")) }
                    Spacer(Modifier.width(6.dp))
                    Button(onClick = { onDone(picked.values.sortedWith { a, b -> Names.natural(a.path, b.path) }) }, enabled = picked.isNotEmpty(), modifier = Modifier.testTag("pickDone")) {
                        Text(tr("சேர் (${picked.size})", "Add (${picked.size})"))
                    }
                }
            }
        }
    }
}
