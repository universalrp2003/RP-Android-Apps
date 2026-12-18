package com.universalrp.cleansweep.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.universalrp.cleansweep.data.*
import com.universalrp.cleansweep.voice.*
import kotlinx.coroutines.*

@Composable internal fun BriefingWindow(){
    val c=LocalContext.current
    val p=Briefings.prefs(c)
    var open by remember {mutableStateOf(false)}
    val ta=Lang.isTamil
    val title=tr("Morning & evening briefings")
    OutlinedButton({open=true}){Text(title)}
    if(!open)return
    Dialog({open=false},properties=DialogProperties(usePlatformDefaultWidth=false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.safeDrawingPadding().imePadding().padding(16.dp)) {
                Row {Text(title,Modifier.weight(1f),style=MaterialTheme.typography.titleLarge);TextButton({open=false}){Text(tr("Close"))}}
                Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(10.dp)) {
                    var name by remember {mutableStateOf(p.getString("name","").orEmpty())}
                    var hour by remember {mutableIntStateOf(p.getInt("hour",20))}
                    var revision by remember {mutableIntStateOf(0)}
                    var tomorrow by remember {mutableStateOf("")}
                    var timing by remember {mutableStateOf("")}
                    var night by remember {mutableStateOf("")}
                    val newsTa=NewsPreferences.tamil(c)
                    val lang=if(newsTa)AppLang.TA else AppLang.EN
                    val scope=rememberCoroutineScope()
                    LaunchedEffect(revision,name,newsTa){
                        tomorrow="";night="";delay(240)
                        val pair=withContext(Dispatchers.IO){
                            val place=TamilDayPreamble.placeFor(c)
                            val date=place.localDateOf(System.currentTimeMillis()).plusDays(1)
                            val target=TamilDayPreamble.firstNewsAt(place,date)
                            val profile=NewsVoiceRotation.selected(Announcer.prefs(c),Announcer.voiceGenderMode(c))
                            val line=Briefings.morning(c,newsTa,Briefings.calendar(c,date,newsTa),true)
                            "$date • ${TamilDayPreamble.spokenClock(place,target,ta)} • ${profile.id}" to line
                        }
                        timing=pair.first;tomorrow=pair.second
                    }
                    Text(tr("First news after sunrise"),style=MaterialTheme.typography.titleMedium)
                    Text(tr("Enable automatic news for the morning programme. Safety warnings remain independent."))
                    OutlinedTextField(name,{name=it.take(40);p.edit().putString("name",name).apply()},singleLine=true,label={Text(tr("Greeting name • optional"))})
                    val switches=listOf("greeting" to tr("Morning greeting"),"calendar" to tr("Calendar, moon phase and sun times"),"weather" to tr("Temperature and rain outlook"),"battery" to tr("Battery and charging"),"morningUsage" to tr("Morning usage in MB"),"evening" to tr("Automatic evening summary"),"nightUsage" to tr("Wi-Fi and mobile usage in MB"),"nightBattery" to tr("Battery and sampled drops"),"nightWeather" to tr("Tomorrow’s rain outlook"),"nightSun" to tr("Tomorrow’s sunrise"),"nightWarnings" to tr("Active weather warnings"))
                    switches.forEach { (key,label)->
                        if(key=="evening"){
                            HorizontalDivider()
                            Text(tr("Tomorrow’s preview"),style=MaterialTheme.typography.titleMedium)
                            Text(timing);Text(tomorrow)
                            Text(tr("Earliest target and expected voice only. Preview speaks as tomorrow; live battery, alerts and headlines are not predicted."))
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
                        Row {Text(label,Modifier.weight(1f));Switch(checked,{
                            checked=it;p.edit().putBoolean(key,it).apply();revision++
                            if(key=="evening" && it)com.universalrp.cleansweep.work.HealthWatchWorker.schedule(c)
                        })}
                    }
                    TextButton({runCatching{c.startActivity(android.content.Intent(android.provider.Settings.ACTION_USAGE_ACCESS_SETTINGS))}}){Text(tr("Open Usage Access"))}
                    TextButton({scope.launch {night=withContext(Dispatchers.IO){Briefings.evening(c,ta)}}}){Text(tr("Check evening summary now"))}
                    if(night.isNotEmpty()){
                        Text(night)
                        TextButton({Announcer.speakNow(c,night,if(ta)AppLang.TA else AppLang.EN)}){Text(tr("Play preview"))}
                    }
                }
            }
        }
    }
}
