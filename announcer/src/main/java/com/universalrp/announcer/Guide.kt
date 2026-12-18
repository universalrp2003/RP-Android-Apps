package com.universalrp.announcer

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

@Composable
fun GuideButton(tamil: Boolean, chapter: Int = 0, setup:Boolean=false) {
    var open by remember { mutableStateOf(false) }
    val assets = LocalContext.current.assets
    val label = if(setup) (if(tamil) "அமைப்பு வழிகாட்டி" else "Setup guide") else if (tamil) "பயனர் வழிகாட்டி" else "User guide"
    TextButton({ open = true }) { Text(if (chapter == 0) label else "? $label · $chapter") }
    if (!open) return
    Dialog({ open = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        var ta by remember { mutableStateOf(tamil) }
        var section by remember { mutableIntStateOf(chapter) }
        var query by remember { mutableStateOf("") }
        val rows = remember { assets.open("guide/manual.tsv").bufferedReader().useLines { lines ->
            lines.map { it.split('\t') }.toList()
        } }
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.safeDrawingPadding().imePadding().padding(16.dp)) {
                Row {
                    TextButton({ open = false }) { Text(if (ta) "மூடு" else "Close") }
                    TextButton({ ta = !ta }) { Text(if (ta) "English" else "தமிழ்") }
                    TextButton({ section = 0; query = "" }) { Text(if (ta) "பட்டியல்" else "Contents") }
                }
                OutlinedTextField(query, { query = it; section = 0 }, Modifier.fillMaxWidth(),
                    singleLine = true, label = { Text(if (ta) "அனைத்திலும் தேடு" else "Search all chapters") })
                val matches = rows.filter { row ->
                    when {
                        query.isNotBlank() -> row.any { it.contains(query.trim(), true) }
                        section == 0 -> row[3].isEmpty()
                        else -> row[0] == section.toString()
                    }
                }
                if (matches.isEmpty()) Text(if (ta) "முடிவுகள் இல்லை" else "No matches")
                key(section, query) {
                    LazyColumn(state = rememberLazyListState(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(matches) { row ->
                            val heading = row[if (ta) 2 else 1]
                            val number = row[0].toInt()
                            if (section == 0) {
                                TextButton({ section = number; query = "" }) { Text("$number · $heading") }
                            } else Text(heading, style = MaterialTheme.typography.titleMedium)
                            if (row[3].isNotEmpty()) Text(row[if (ta) 4 else 3].replace("\\n", "\n"))
                            else if (section != 0 && number in listOf(2,3,5,6,7,8,9,10)) {
                                val image = remember(number) { assets.open("guide/$number.jpg").use { BitmapFactory.decodeStream(it) }.asImageBitmap() }
                                Text(if (ta) "முந்தைய பதிப்பு" else "Earlier interface")
                                Image(image, heading, Modifier.fillMaxWidth().height(340.dp))
                            }
                            HorizontalDivider()
                        }
                    }
                }
            }
        }
    }
}
