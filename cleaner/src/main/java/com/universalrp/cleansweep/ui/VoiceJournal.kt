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
import com.universalrp.cleansweep.voice.Announcer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import java.time.*

@Composable internal fun VoiceJournal() {
    val ctx=LocalContext.current.applicationContext
    val ta=Lang.isTamil
    val title=tr("Announcement history")
    var open by remember { mutableStateOf(false) }
    OutlinedButton({open=true}) { Text(title) }
    if(!open)return
    Dialog({open=false},properties=DialogProperties(usePlatformDefaultWidth=false)) {
        var enabled by remember {mutableStateOf(DayJournal.enabled(ctx))}
        val revision by DayJournal.revision.collectAsState()
        var query by remember {mutableStateOf("")}
        var rows by remember {mutableStateOf(emptyList<DayJournal.Row>())}
        var days by remember { mutableIntStateOf(DayJournal.days(ctx)) }
        var selected by remember {mutableStateOf(setOf<String>())}
        val scope=rememberCoroutineScope()
        var feedback by remember {mutableStateOf("")}
        val success=tr("Export complete")
        val failure=tr("Export failed")
        val export=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")){uri->
            if(uri!=null && enabled)scope.launch {
                val chosen=rows.filter{it.id in selected}
                val ok=withContext(Dispatchers.IO){runCatching{
                    require(chosen.isNotEmpty() && DayJournal.enabled(ctx))
                    requireNotNull(ctx.contentResolver.openOutputStream(uri,"wt")).bufferedWriter().use{out->
                        chosen.forEach {r->out.appendLine("${Instant.ofEpochMilli(r.time)} ${r.kind} ${r.status} ${r.mark} ${r.voice} prep=${r.preparation}ms playback=${r.duration}ms\nSource: ${r.original}\nText: ${r.text}\n")}
                    }
                }.isSuccess}
                feedback=if(ok)success else failure
            }
        }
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
                            Switch(enabled,{ enabled=it;DayJournal.configure(ctx,it);if(!it){rows=emptyList();selected=emptySet()} })
                            TextButton({DayJournal.clear(ctx);rows=emptyList();selected=emptySet()}){Text(tr("Clear all"))}
                        }
                        Text(tr("Keep for days"))
                        Row { listOf(1,3,7).forEach { n -> FilterChip(days==n,{days=n;DayJournal.retain(ctx,n)},{Text("$n")}) } }
                        if(selected.isNotEmpty()){
                            Text(tr("Exported text may contain private information. Choose a private folder."))
                            TextButton({export.launch("LiveGuard-history.txt")}){Text(tr("Export selected")+" (${rows.count{it.id in selected}})")}
                        }
                        Text(feedback)
                        if(rows.isEmpty())Text(tr("No playback logged yet"))
                    }
                    items(rows.filter{ it.text.contains(query,true)||it.kind.contains(query,true) }) { row ->
                        val time=Instant.ofEpochMilli(row.time).atZone(ZoneId.systemDefault()).format(java.time.format.DateTimeFormatter.ofPattern("dd MMM h:mm:ss a"))
                        val status=when(row.status){"skipped"->tr("Skipped • reason");"done"->tr("Completed");"stopped"->tr("Interrupted");else->tr("Started • completion unknown")}
                        Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(12.dp)) {
                            Text("$time • $status",style=MaterialTheme.typography.labelLarge)
                            Text(row.kind,style=MaterialTheme.typography.labelSmall)
                            if(row.original.isNotBlank()){
                                Text(tr("Original input"),style=MaterialTheme.typography.labelMedium)
                                SelectionContainer {Text(row.original)}
                                Text(tr("Speech text"),style=MaterialTheme.typography.labelMedium)
                            }
                            SelectionContainer {Text(row.text)}
                            if(row.voice.isNotBlank())Text(row.voice+" • "+tr("Preparation")+" ${row.preparation} ms • "+tr("Playback")+" "+if(row.duration>=0)"${row.duration} ms" else "—")
                            if(row.status!="skipped"){
                                Row {
                                    TextButton({Announcer.speakNow(ctx,row.text,if(row.kind.endsWith("TA"))AppLang.TA else AppLang.EN)}){Text(tr("Replay"))}
                                    TextButton({Announcer.stop()}){Text(tr("Stop reading"))}
                                }
                                Row {
                                    FilterChip(row.mark=="correct",{DayJournal.rate(ctx,row.id,"correct")},{Text(tr("Correct"))})
                                    FilterChip(row.mark=="incorrect",{DayJournal.rate(ctx,row.id,"incorrect")},{Text(tr("Incorrect"))})
                                }
                            }
                            FilterChip(row.id in selected,{selected=if(row.id in selected)selected-row.id else selected+row.id},{Text(tr("Select for export"))})
                        } }
                    }
                }
            }
        }
    }
}
