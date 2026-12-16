package com.universalrp.smartfiles

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.universalrp.smartfiles.core.ArchiveType
import com.universalrp.smartfiles.core.Item
import com.universalrp.smartfiles.core.Names
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.security.MessageDigest
import kotlinx.coroutines.*

private suspend fun analyse(root: File, hidden: Boolean, duplicates: Boolean): List<Item> {
    val files = ArrayList<Item>()
    val folders = ArrayList<Item>()
    val context = currentCoroutineContext()
    fun visit(file: File, depth: Int): Long {
        context.ensureActive()
        if (depth > 100 || Files.isSymbolicLink(file.toPath())) return 0L
        val dir = file.isDirectory
        val bytes = if (dir) file.listFiles().orEmpty().sumOf {
            if (visibleInList(it.name, hidden)) visit(it, depth + 1) else 0L
        } else if (file.isFile) file.length() else 0L
        if (depth > 0 && bytes > 0 && (!dir || depth == 1)) {
            (if (dir) folders else files).add(Item(file.path, file.name, dir, bytes, file.lastModified()))
        }
        return bytes
    }
    visit(root, 0)
    if (!duplicates) return folders.sortedByDescending { it.size } + files.sortedByDescending { it.size }.take(100)
    // Hash only non-empty files with another candidate of the same size. Never delete automatically.
    val buffer = ByteArray(128 * 1024)
    val matches = ArrayList<Item>()
    for (group in files.groupBy { it.size }.values.sortedByDescending { it.first().size }) {
        if (group.size < 2) continue
        val hashes = mutableMapOf<String, MutableList<Item>>()
        for (item in group) {
            val digest = MessageDigest.getInstance("SHA-256")
            try {
                File(item.ref).inputStream().use { input ->
                    while (true) {
                        context.ensureActive()
                        val n = input.read(buffer)
                        if (n < 0) break
                        digest.update(buffer, 0, n)
                    }
                }
            } catch (_: IOException) { continue }
            hashes.getOrPut(android.util.Base64.encodeToString(digest.digest(), android.util.Base64.NO_WRAP)) { mutableListOf() }.add(item)
        }
        hashes.values.filter { it.size > 1 }.forEach { matches.addAll(it) }
    }
    return matches
}

enum class AnalysisMode { LARGEST, DUPLICATES, TOP }
private enum class Ranking { FILES, FOLDERS, APPS }

@Composable
fun AnalysisScreen(start: File, mode: AnalysisMode) {
    BackToPrevious()
    var root by remember(start) { mutableStateOf(start) }
    var ranking by remember { mutableStateOf(Ranking.FILES) }
    val hidden = ui.showHidden
    val top = mode == AnalysisMode.TOP
    val title = when (mode) {
        AnalysisMode.TOP -> tr("முதல் 10", "Top 10")
        AnalysisMode.DUPLICATES -> tr("நகல்கள்", "Duplicate finder")
        AnalysisMode.LARGEST -> tr("சேமிப்பக ஆய்வு", "Storage analyser")
    }
    Column(Modifier.fillMaxSize()) {
        Bar(title, { ui.pop() })
        if (top) Wrap {
            Pill(tr("கோப்புகள்", "Files"), ranking == Ranking.FILES) { ranking = Ranking.FILES }
            Pill(tr("கோப்புறைகள்", "Folders"), ranking == Ranking.FOLDERS) { ranking = Ranking.FOLDERS }
            Pill(tr("செயலிகள்", "Apps"), ranking == Ranking.APPS) { ranking = Ranking.APPS }
        }
        if (ranking == Ranking.APPS) {
            AppRanking()
            return@Column
        }
        if (Hub.volumes.size > 1) Wrap {
            for (volume in Hub.volumes) Pill(volumeName(volume), root == volume.root) { root = volume.root }
        }
        if (ranking == Ranking.FOLDERS) Text(tr("முதன்மைக் கோப்புறைகள்", "Top-level folders, including their contents"), Modifier.padding(12.dp))
        key(root, hidden, ui.generation) {
            val selected = root
            val rows by produceState<List<Item>?>(null) {
                value = withContext(Dispatchers.IO) { analyse(selected, hidden, mode == AnalysisMode.DUPLICATES) }
            }
            val result = rows?.let { all ->
                if (top) all.asSequence().filter { it.isDir == (ranking == Ranking.FOLDERS) }.take(10).toList() else all
            }
            if (result == null) LinearProgressIndicator(Modifier.fillMaxWidth())
            else if (result.isEmpty()) Text(tr("எதுவும் இல்லை", "No matches"), Modifier.padding(16.dp))
            else LazyColumn(Modifier.weight(1f)) {
                items(result, key = { it.ref }) { item ->
                    FileRow(item, Names.size(item.size) + " · " + File(item.ref).relativeTo(root).path,
                        false, false, onClick = {
                            ui.openFolder(if (item.isDir) item.ref else File(item.ref).parent ?: root.path)
                        }, onLong = { ui.openFolder(File(item.ref).parent ?: root.path) })
                }
            }
        }
    }
}

private fun vault(context: android.content.Context) = File(context.noBackupFilesDir, "vault").apply { mkdirs() }

@Composable
fun VaultCopy(items: List<Item>, close: () -> Unit) {
    val context = LocalContext.current
    var label by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var repeat by remember { mutableStateOf("") }
    val destination = File(vault(context), label.trim() + ".zip")
    AlertDialog(onDismissRequest = close, title = { Text(tr("பெட்டகத்தில் நகலெடு", "Copy to private vault")) }, text = {
        Column {
            Text(tr("அசல் கோப்புகள் நீக்கப்படாது. கடவுச்சொல்லை மறந்தால் மீட்க முடியாது.", "Originals remain where they are. Use a unique label and at least 12 characters for the password. No password recovery."))
            OutlinedTextField(label, { label = it }, singleLine = true, label = { Text(tr("பெயர்", "Label")) })
            PasswordField(password, tr("கடவுச்சொல்", "Password")) { password = it }
            PasswordField(repeat, tr("மீண்டும்", "Confirm")) { repeat = it }
        }
    }, confirmButton = {
        TextButton(enabled = Names.isValid(label.trim()) && !destination.exists() && password.length >= 12 && password == repeat,
            onClick = {
                Hub.compress(ArchiveType.ZIP, items.map { File(it.ref) }, destination, password.toCharArray())
                ui.selected.clear()
                close()
            }) { Text(tr("நகலெடு", "Copy")) }
    }, dismissButton = { TextButton(close) { Text(tr("ரத்து", "Cancel")) } })
}

@Composable
fun VaultScreen() {
    BackToPrevious()
    val context = LocalContext.current
    var chosen by remember { mutableStateOf<File?>(null) }
    var remove by remember { mutableStateOf(false) }
    val entries = remember(ui.generation) { vault(context).listFiles().orEmpty().filter { it.extension == "zip" } }
    Column(Modifier.fillMaxSize()) {
        Bar(tr("தனிப் பெட்டகம்", "Private vault"), { ui.pop() })
        Text(tr("கோப்பைத் தேர்ந்து பெட்டகத்தில் நகலெடுக்கவும். செயலியை நீக்கினால் நகல்கள் அழியும். மீட்பு: பதிவிறக்கங்கள்.",
            "Select files and choose Vault to make an encrypted copy. Uninstalling deletes these copies. Restore writes an unencrypted copy to Downloads."), Modifier.padding(16.dp))
        LazyColumn {
            items(entries) { file ->
                Text(file.nameWithoutExtension + " · " + Names.size(file.length()), Modifier.padding(horizontal = 16.dp))
                Row {
                    TextButton({ chosen = file; remove = false }) { Text(tr("மீட்டெடு", "Restore")) }
                    TextButton({ chosen = file; remove = true }) { Text(tr("நீக்கு", "Delete")) }
                }
            }
        }
    }
    chosen?.let { file ->
        var password by remember(file) { mutableStateOf("") }
        AlertDialog(onDismissRequest = { chosen = null }, title = { Text(file.nameWithoutExtension) }, text = {
            if (remove) Text(tr("நிரந்தரமாக நீக்கவா?", "Permanently delete this encrypted copy?"))
            else PasswordField(password, tr("கடவுச்சொல்", "Password")) { password = it }
        }, confirmButton = {
            TextButton(enabled = remove || password.isNotEmpty(), onClick = {
                if (remove) {
                    if (file.delete()) Hub.filesChanged() else ui.failed(tr("நீக்க முடியவில்லை", "Delete failed"))
                } else {
                    val downloads = Media.downloads().apply { mkdirs() }
                    Hub.extract(file, downloads, null, password.toCharArray())
                }
                chosen = null
            }) { Text(if (remove) tr("நீக்கு", "Delete") else tr("மீட்டெடு", "Restore")) }
        }, dismissButton = { TextButton({ chosen = null }) { Text(tr("ரத்து", "Cancel")) } })
    }
}
