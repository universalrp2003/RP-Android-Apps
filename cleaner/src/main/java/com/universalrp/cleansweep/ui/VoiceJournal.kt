package com.universalrp.cleansweep.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.universalrp.cleansweep.data.*
import com.universalrp.cleansweep.voice.DayJournal
import kotlinx.coroutines.*
import java.time.*

@Composable internal fun VoiceJournal() {
    val ctx=LocalContext.current.applicationContext
    val ta=Lang.isTamil
    val title=tr("Announcement history • 24 hours")
    var open by remember { mutableStateOf(false) }
    OutlinedButton({open=true}) { Text(title) }
    if(!open)return
    Dialog({open=false},properties=DialogProperties(usePlatformDefaultWidth=false)) {
        var enabled by remember {mutableStateOf(DayJournal.enabled(ctx))}
        val revision by DayJournal.revision.collectAsState()
        var query by remember {mutableStateOf("")}
        var rows by remember {mutableStateOf(emptyList<DayJournal.Row>())}
        var preview by remember {mutableStateOf("")}
        LaunchedEffect(revision,enabled,ta) {
            while(true){
                rows=withContext(Dispatchers.IO){runCatching{DayJournal.read(ctx)}.getOrDefault(emptyList())}
                preview=withContext(Dispatchers.Default){
                    val place=TamilDayPreamble.placeFor(ctx)
                    val date=place.localDateOf(System.currentTimeMillis())
                    val line=TamilDayPreamble.speak(place,date,ta)
                    "$date • "+(if(WeatherAlertStore.savedPlace(ctx)==null) tr("Chennai fallback") else tr("Saved weather location"))+"\n"+(if(ta)line.second else line.first)
                }
                delay(60000)
            }
        }
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.safeDrawingPadding().imePadding().padding(16.dp)) {
                Row { Text(title,Modifier.weight(1f));TextButton({open=false}){Text(tr("Close"))} }
                OutlinedTextField(query,{query=it},Modifier.fillMaxWidth(),singleLine=true,label={Text(tr("Search speech or event"))})
                LazyColumn(verticalArrangement=Arrangement.spacedBy(12.dp)) {
                    item {
                        Text(tr("Calendar preview • not playback"),style=MaterialTheme.typography.titleMedium)
                        Text(preview)
                        Text(tr("Automatic news waits for sunrise and quiet hours to end."))
                    }
                    item {
                        Text(tr("Save Live Guard speech text on this phone, including private alerts and answers. No audio. Old entries removed on use. Turning off erases the log."))
                        Row {
                            Switch(enabled,{ enabled=it;DayJournal.configure(ctx,it);if(!it)rows=emptyList() })
                            TextButton({DayJournal.clear(ctx);rows=emptyList()}){Text(tr("Clear all"))}
                        }
                        if(rows.isEmpty())Text(tr("No playback logged yet"))
                    }
                    items(rows.filter{ it.text.contains(query,true)||it.kind.contains(query,true) }) { row ->
                        val time=Instant.ofEpochMilli(row.time).atZone(ZoneId.systemDefault()).format(java.time.format.DateTimeFormatter.ofPattern("dd MMM h:mm:ss a"))
                        val status=when(row.status){"done"->tr("Completed");"stopped"->tr("Interrupted");else->tr("Started • completion unknown")}
                        Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(12.dp)) {
                            Text("$time • $status",style=MaterialTheme.typography.labelLarge)
                            Text(row.kind,style=MaterialTheme.typography.labelSmall)
                            SelectionContainer {Text(row.text)}
                        } }
                    }
                }
            }
        }
    }
}
