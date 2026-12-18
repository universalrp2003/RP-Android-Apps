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
    fun t(en:String,tm:String)=if(ta)tm else en
    val title=t("Announcement history • 24 hours","வாசிப்பு வரலாறு • 24 மணி நேரம்")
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
                    "$date • "+(if(WeatherAlertStore.savedPlace(ctx)==null) t("Chennai fallback","சென்னை இயல்புநிலை") else t("Saved weather location","சேமித்த வானிலை இடம்"))+"\n"+(if(ta)line.second else line.first)
                }
                delay(60000)
            }
        }
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.safeDrawingPadding().imePadding().padding(16.dp)) {
                Row { Text(title,Modifier.weight(1f));TextButton({open=false}){Text(t("Close","மூடு"))} }
                OutlinedTextField(query,{query=it},Modifier.fillMaxWidth(),singleLine=true,label={Text(t("Search speech or event","உரை அல்லது நிகழ்வைத் தேடு"))})
                LazyColumn(verticalArrangement=Arrangement.spacedBy(12.dp)) {
                    item {
                        Text(t("Calendar preview • not playback","நாட்காட்டி முன்னோட்டம் • வாசிப்புப் பதிவு அல்ல"),style=MaterialTheme.typography.titleMedium)
                        Text(preview)
                        Text(t("Automatic news waits for sunrise and quiet hours to end.","சூரிய உதயம் மற்றும் அமைதி நேர முடிவுக்குப் பிறகே தானியங்கி செய்திகள்."))
                    }
                    item {
                        Text(t("Save Live Guard speech text on this phone, including private alerts and answers. No audio. Old entries removed on use. Turning off erases the log.","தனிப்பட்ட அறிவிப்புகள், பதில்கள் உட்பட வாசித்த உரை மட்டும் இக்கைபேசியில் சேமிக்கப்படும். ஒலிப்பதிவு இல்லை. பயன்படுத்தும்போது பழையவை நீங்கும். அணைத்தால் பதிவு அழியும்."))
                        Row {
                            Switch(enabled,{ enabled=it;DayJournal.configure(ctx,it);if(!it)rows=emptyList() })
                            TextButton({DayJournal.clear(ctx);rows=emptyList()}){Text(t("Clear all","அனைத்தையும் அழி"))}
                        }
                        if(rows.isEmpty())Text(t("No playback logged yet","இன்னும் பதிவுகள் இல்லை"))
                    }
                    items(rows.filter{ it.text.contains(query,true)||it.kind.contains(query,true) }) { row ->
                        val time=Instant.ofEpochMilli(row.time).atZone(ZoneId.systemDefault()).format(java.time.format.DateTimeFormatter.ofPattern("dd MMM h:mm:ss a"))
                        val status=when(row.status){"done"->t("Completed","முடிந்தது");"stopped"->t("Interrupted","தடைப்பட்டது");else->t("Started • completion unknown","தொடங்கியது • முடிவு தெரியவில்லை")}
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
