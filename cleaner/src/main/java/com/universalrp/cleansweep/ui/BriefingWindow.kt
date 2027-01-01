package com.universalrp.cleansweep.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.universalrp.cleansweep.data.*
import com.universalrp.cleansweep.ui.theme.TextSecondary
import com.universalrp.cleansweep.voice.*
import kotlinx.coroutines.*

/**
 * The morning & evening briefing sheet.
 *
 * v3.23 fixes on this screen, all of them about the same thing — a briefing must say what it means in
 * the language and voice the owner actually chose:
 *  - the evening preview and its playback use the NEWS language, not the app UI language;
 *  - the voice line prints a human voice name, never a raw profile id like `online_male_3`;
 *  - the morning preview says "இன்று"/"Today" in both its calendar and its weather line;
 *  - the morning earliest-hour chips (After sunrise / 7 AM / 8 AM / 9 AM) exist next to the evening ones;
 *  - "Play today's morning briefing now" makes today's briefing audible without waiting for tomorrow's preview.
 */
@Composable internal fun BriefingWindow(){
    val c=LocalContext.current
    val p=Briefings.prefs(c)
    var open by remember {mutableStateOf(false)}
    var pricesOpen by remember {mutableStateOf(false)}
    val title=tr("Morning & evening briefings")
    OutlinedButton({open=true}){Text(title)}
    if(!open)return
    Dialog({open=false},properties=DialogProperties(usePlatformDefaultWidth=false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.safeDrawingPadding().imePadding().padding(16.dp)) {
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Text(title,Modifier.weight(1f),style=MaterialTheme.typography.titleLarge)
                    // v3.23 review: one tap, not "open the dialog, scroll to the bottom, open the
                    // prices". Today's numbers are the reason most owners open this screen at all.
                    TextButton({pricesOpen=true}){Text(tr("Daily price alerts"))}
                    TextButton({open=false}){Text(tr("Close"))}
                }
                Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(10.dp)) {
                    var name by remember {mutableStateOf(p.getString("name","").orEmpty())}
                    var hour by remember {mutableIntStateOf(p.getInt("hour",20))}
                    var morningHour by remember {mutableIntStateOf(p.getInt("morningHour",0))}
                    var revision by remember {mutableIntStateOf(0)}
                    var tomorrow by remember {mutableStateOf("")}
                    var timing by remember {mutableStateOf("")}
                    var night by remember {mutableStateOf("")}
                    var todayBriefing by remember {mutableStateOf("")}
                    // v3.23 — every spoken preview follows the NEWS language. The UI can be English
                    // while the news voice is Tamil; a preview that then spoke English told the owner
                    // the wrong story about what the phone will actually say.
                    val newsTa=NewsPreferences.tamil(c)
                    val lang=if(newsTa)AppLang.TA else AppLang.EN
                    val scope=rememberCoroutineScope()
                    LaunchedEffect(revision,name,newsTa,morningHour){
                        tomorrow="";night="";delay(240)
                        val pair=withContext(Dispatchers.IO){
                            val place=TamilDayPreamble.placeFor(c)
                            val date=place.localDateOf(System.currentTimeMillis()).plusDays(1)
                            val target=TamilDayPreamble.firstNewsAt(place,date,Briefings.morningEarliestHour(c))
                            val profile=NewsVoiceRotation.selected(Announcer.prefs(c),Announcer.voiceGenderMode(c))
                            val line=Briefings.morning(c,newsTa,Briefings.calendar(c,date,newsTa),true)
                            // v3.23 — the human-readable voice title, never a raw profile id.
                            val voiceName = Briefings.voiceLabel(profile, newsTa)
                            "$date • ${TamilDayPreamble.spokenClock(place,target,Lang.isTamil)} • $voiceName" to line
                        }
                        timing=pair.first;tomorrow=pair.second
                    }
                    Text(tr("First news after sunrise"),style=MaterialTheme.typography.titleMedium)
                    Text(tr("Enable automatic news for the morning programme. Safety warnings remain independent."))
                    OutlinedTextField(name,{name=it.take(40);p.edit().putString("name",name).apply()},singleLine=true,label={Text(tr("Greeting name • optional"))})
                    // v3.23 — the earliest morning hour, matching the evening chips below. The chosen
                    // hour is a floor alongside sunrise, never a replacement for it.
                    Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)){
                        listOf(0 to tr("After sunrise"),7 to tr("7 AM"),8 to tr("8 AM"),9 to tr("9 AM")).forEach { (value,label) ->
                            FilterChip(morningHour==value,{
                                morningHour=value;p.edit().putInt("morningHour",value).apply()
                                scope.launch { withContext(Dispatchers.IO) { runCatching { NewsAutoSchedule.sync(c) } } }
                                revision++
                            },{Text(label)})
                        }
                    }
                    Text(tr("News and the morning briefing wait for this hour as well as sunrise."),style=MaterialTheme.typography.labelSmall,color=TextSecondary)
                    val switches=listOf("greeting" to tr("Morning greeting"),"calendar" to tr("Calendar, moon phase and sun times"),"weather" to tr("Temperature and rain outlook"),"morningUsage" to tr("Morning usage in MB"),"evening" to tr("Automatic evening summary"),"nightUsage" to tr("Wi-Fi and mobile usage in MB"),"nightBattery" to tr("Battery and sampled drops"),"nightWeather" to tr("Tomorrow’s rain outlook"),"nightSun" to tr("Tomorrow’s sunrise"),"nightWarnings" to tr("Active weather warnings"))
                    switches.forEach { (key,label)->
                        if(key=="evening"){
                            HorizontalDivider()
                            Text(tr("Morning • today"),style=MaterialTheme.typography.titleMedium)
                            LaunchedEffect(revision,newsTa){ todayBriefing=withContext(Dispatchers.IO){ Briefings.morningNow(c,newsTa) } }
                            Text(todayBriefing)
                            Row {
                                TextButton({ scope.launch { withContext(Dispatchers.IO) { runCatching { Briefings.playMorningNow(c,newsTa) } } } },enabled=todayBriefing.isNotBlank()){Text(tr("Play today's morning briefing now"))}
                            }
                            HorizontalDivider()
                            Text(tr("Tomorrow’s preview"),style=MaterialTheme.typography.titleMedium)
                            Text(timing);Text(tomorrow)
                            Text(tr("Earliest target and expected voice only. Preview speaks as tomorrow; live alerts and headlines are not predicted."))
                            Row {
                                TextButton({Announcer.speakNow(c,tomorrow,lang)},enabled=tomorrow.isNotBlank()){Text(tr("Play preview"))}
                                TextButton({Announcer.stop()}){Text(tr("Stop reading"))}
                            }
                            HorizontalDivider()
                            Text(tr("Evening • first hourly check after"),style=MaterialTheme.typography.titleMedium)
                            Row(Modifier.horizontalScroll(rememberScrollState())){for(h in 17..21)FilterChip(hour==h,{hour=h;p.edit().putInt("hour",h).apply()},{Text("${h-12} PM")})}
                            Text(tr("Requires voice and Daily alerts. Quiet hours apply. Usage is from local midnight, not a carrier bill."))
                        }
                        var checked by remember(key){mutableStateOf(Briefings.on(c,key))}
                        Row(verticalAlignment=Alignment.CenterVertically) {Text(label,Modifier.weight(1f));Switch(checked,{
                            checked=it;p.edit().putBoolean(key,it).apply();revision++
                            if(key=="evening" && it)com.universalrp.cleansweep.work.HealthWatchWorker.schedule(c)
                        })}
                    }
                    HorizontalDivider()
                    Text(tr("Evening summary extras"),style=MaterialTheme.typography.titleMedium)
                    var headlines by remember {mutableStateOf(Briefings.on(c,"nightHeadlines"))}
                    Row(verticalAlignment=Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(tr("Include top 3 unread headlines in evening summary"))
                            Text(tr("Spoken stories are then marked as read, so the news announcer will not repeat them."),style=MaterialTheme.typography.labelSmall,color=TextSecondary)
                        }
                        Switch(headlines,{
                            headlines=it;p.edit().putBoolean("nightHeadlines",it).apply();revision++
                        })
                    }
                    var alerts by remember {mutableStateOf(DailyPricesRepo.alertsEnabled(c))}
                    Row(verticalAlignment=Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(tr("Daily Price Alerts"))
                            Text(tr("Fuel, gold and silver, rice and vegetables — only when the change is big enough to matter. Nothing is said on a quiet day."),style=MaterialTheme.typography.labelSmall,color=TextSecondary)
                        }
                        Switch(alerts,{
                            alerts=it;DailyPricesRepo.setAlertsEnabled(c,it);revision++
                        })
                    }
                    TextButton({pricesOpen=true}){Text(tr("Open daily prices"))}
                    if(pricesOpen) DailyPricesSheet({pricesOpen=false})
                    TextButton({scope.launch {night=withContext(Dispatchers.IO){Briefings.eveningNow(c,newsTa)}}}){Text(tr("Check evening summary now"))}
                    if(night.isNotEmpty()){
                        Text(night)
                        TextButton({Announcer.speakNow(c,night,lang)}){Text(tr("Play preview"))}
                    }
                }
            }
        }
    }
}
