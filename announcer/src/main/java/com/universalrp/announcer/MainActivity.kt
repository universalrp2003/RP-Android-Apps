package com.universalrp.announcer

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

class MainActivity:ComponentActivity(){
    private var granted by mutableStateOf(false)
    private val listenerComponent get()=android.content.ComponentName(this,Listener::class.java)
    private fun reconnect(){
        granted=if(android.os.Build.VERSION.SDK_INT>=27)
            getSystemService(android.app.NotificationManager::class.java).isNotificationListenerAccessGranted(listenerComponent)
        else Settings.Secure.getString(contentResolver,"enabled_notification_listeners").orEmpty().split(':').contains(listenerComponent.flattenToString())
        if(!granted || connected.value)return
        runCatching{android.service.notification.NotificationListenerService.requestRebind(listenerComponent)}
            .onSuccess{state.value="Reconnect requested • Android controls connection"}
            .onFailure{state.value="Check notification access in Settings"}
    }
    override fun onResume(){super.onResume();reconnect()}
    private lateinit var speaker:Speaker
    override fun onCreate(savedInstanceState:Bundle?){
        super.onCreate(savedInstanceState);enableEdgeToEdge();speaker=Speaker(this)
        setContent{MaterialTheme(colorScheme=darkColorScheme(primary=Color(0xff74efcc),background=Color(0xff0c171a))){Dashboard()}}
    }
    override fun onDestroy(){speaker.close();super.onDestroy()}
    @Composable private fun toggle(key:String,title:String,initial:Boolean=false){
        var checked by remember(key){mutableStateOf(prefs.getBoolean(key,initial))}
        Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically){
            Text(title,Modifier.weight(1f));Switch(checked,{checked=it;prefs.edit().putBoolean(key,it).apply()})
        }
    }
    @Composable private fun input(key:String,title:String){
        var value by remember(key){mutableStateOf(prefs.getString(key,"").orEmpty())}
        OutlinedTextField(value,{value=it.take(120);prefs.edit().putString(key,value.trim()).apply()},Modifier.fillMaxWidth(),label={Text(title)},singleLine=true)
    }
    @Composable private fun Dashboard(){
        var ta by remember{mutableStateOf(prefs.getBoolean("ta",true))}
        fun tr(en:String,tm:String)=if(ta)tm else en
        val online by connected.collectAsState()
        val status by state.collectAsState()
        var slot by remember{mutableIntStateOf(0)}
        var mute by remember{mutableLongStateOf(prefs.getLong("mute",0))}
        var vol by remember{mutableFloatStateOf(prefs.getFloat("volume",1f))}
        Surface(Modifier.fillMaxSize(),color=MaterialTheme.colorScheme.background){Column(Modifier.safeDrawingPadding().imePadding().verticalScroll(rememberScrollState()).padding(18.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
            Text("அறிவிப்பான்",style=MaterialTheme.typography.headlineMedium,color=MaterialTheme.colorScheme.primary)
            Text("RP Smart Announcer • 0.3")
            Row{TextButton({ta=!ta;prefs.edit().putBoolean("ta",ta).apply()}){Text(tr("தமிழ்","English"))};Text(if(online)"● Listener connected" else "○ Listener disconnected",Modifier.padding(10.dp))}
            if(!online){
                if(granted)OutlinedButton({reconnect()}){Text(tr("Access granted • Retry connection","அணுகல் உள்ளது • மீண்டும் இணை"))}
                else Text(tr("Access not granted • see Home → Notification access","அணுகல் இல்லை • முகப்பு → அறிவிப்பு அணுகல்"))
            }
            var page by remember{mutableIntStateOf(0)}
            TabRow(page){listOf(tr("Home","முகப்பு"),tr("Apps","செயலிகள்"),"Tapo").forEachIndexed{i,t->Tab(page==i,{page=i},text={Text(t)})}}
            Text(status,color=MaterialTheme.colorScheme.primary)
            if(page==0){
            Text(tr("Android grants broad notification access. Only enabled apps are processed. Speech goes to Android TTS and can be overheard. Sensitive filters are imperfect. Keep private apps off. No message history. Keep Tapo alerts enabled.","Android அனைத்து அறிவிப்புகளுக்கும் அணுகல் தரும். தேர்ந்தெடுத்த செயலிகள் மட்டும் Android குரல் மூலம் வாசிக்கப்படும். தனிப்பட்ட தகவல்களை மற்றவர்கள் கேட்கலாம். ரகசிய செயலிகளைத் தேர்ந்தெடுக்க வேண்டாம். செய்திகள் சேமிக்கப்படாது."))
            OutlinedButton({runCatching{startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))}.onFailure{state.value="Open Notification access in Settings"}}){Text(tr("Notification access","அறிவிப்பு அணுகல்"))}
            toggle("on",tr("Speak selected apps","தேர்ந்தெடுத்த அறிவிப்புகளை வாசி"))
            toggle("speech",tr("Tamil voice (off: English)","தமிழ் குரல் (இல்லையெனில் ஆங்கிலம்)"),true)
            toggle("night",tr("Quiet hours • 10 pm – 6 am","அமைதி • இரவு 10 – காலை 6"))
            Row{Button({speaker.stop();mute=if(mute>System.currentTimeMillis())0L else System.currentTimeMillis()+900000;prefs.edit().putLong("mute",mute).apply()}){Text(if(mute>System.currentTimeMillis())tr("Resume","தொடர்") else tr("Mute 15 min","15 நிமிடம் நிறுத்து"))};TextButton({speaker.stop();prefs.edit().putLong("stop",System.nanoTime()).apply()}){Text(tr("Stop","நிறுத்து"))}}
            Text("${tr("Volume","ஒலி")} • ${(vol*100).toInt()}%")
            Slider(vol,{vol=it;prefs.edit().putFloat("volume",it).apply()})
            }else if(page==1){
                var query by remember{mutableStateOf("")}
                var revision by remember{mutableIntStateOf(0)}
                val apps by produceState(initialValue=emptyList<Pair<String,String>>()){
                    value=kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO){
                        val intent=Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                        packageManager.queryIntentActivities(intent,0).map{it.activityInfo.packageName to it.loadLabel(packageManager).toString()}
                            .filter{it.first!=packageName && it.first!=TAPO}.distinctBy{it.first}.sortedBy{it.second.lowercase()}
                    }
                }
                Text("Tapo → camera tab • Smart reads a short excerpt, not a translation. Content modes skip locked notifications. Full reads title and available body, subject to filters and length limits.")
                OutlinedTextField(query,{query=it},label={Text(tr("Search apps","தேடு"))})
                TextButton({val edit=prefs.edit();prefs.all.keys.filter{it.startsWith("allow:")}.forEach{edit.remove(it)};edit.apply();revision++}){Text("Disable all including Tapo")}
                apps.filter{it.second.contains(query,true)||it.first.contains(query,true)}.forEach{(pkg,label)->key(pkg,revision){
                    var allowed by remember{mutableStateOf(prefs.getBoolean("allow:$pkg",false))}
                    Row{Column(Modifier.weight(1f)){Text(label);Text(pkg,style=MaterialTheme.typography.bodySmall)};Switch(allowed,{allowed=it;prefs.edit().putString("label:$pkg",label).putBoolean("allow:$pkg",it).apply()})}
                    if(allowed){
                        var mode by remember{mutableIntStateOf(prefs.getInt("mode:$pkg",0))}
                        Row(Modifier.horizontalScroll(rememberScrollState())){listOf("App","Title","Smart","Full").forEachIndexed{i,title->FilterChip(mode==i,{mode=i;prefs.edit().putInt("mode:$pkg",i).apply()},{Text(title)})}}
                        if(mode>0){input("word:$pkg","Optional keyword");input("phrase:$pkg","Speak instead when matched")}
                    }
                    HorizontalDivider()
                }}
            }else{
            toggle("allow:$TAPO",tr("Enable Tapo","Tapo அறிவிப்புகள்"))
            var count by remember{mutableIntStateOf(prefs.getInt("count",3))}
            val candidate by found.collectAsState()
            TextButton({slot=count;count++;prefs.edit().putInt("count",count).putString("name$slot",candidate).apply();found.value=""}){Text("+ Camera $candidate")}
            ScrollableTabRow(slot){repeat(count){i->Tab(slot==i,{slot=i},text={Text(tr("Camera","கேமரா")+" ${i+1}")})}}
            key(slot){
                input("name$slot",tr("Exact Tapo camera name","Tapo கேமரா பெயர்"))
                input("alias$slot",tr("Spoken name (optional)","வாசிக்கும் பெயர் (விருப்பம்)"))
                toggle("enabled$slot",tr("Monitor this camera","இந்த கேமரா அறிவிப்புகள்"),true)
                var delay by remember{mutableIntStateOf(prefs.getInt("delay$slot",30))}
                Text(tr("Repeat delay","இடைவெளி")+" • $delay s")
                Slider(delay.toFloat(),{delay=it.toInt();prefs.edit().putInt("delay$slot",delay).apply()},valueRange=5f..180f,steps=34)
                Event.entries.forEach{e->Card(Modifier.fillMaxWidth()){Column(Modifier.padding(12.dp)){
                    toggle("$slot$e",tr(e.en,e.ta),e==Event.PERSON)
                    var edit by remember{mutableStateOf(false)}
                    Row{TextButton({state.value=speaker.say(slot,e)}){Text(tr("Test","சோதனை"))};TextButton({edit=!edit}){Text(tr("Custom phrase","மாற்று வாக்கியம்"))}}
                    if(edit){input("custom$slot${e}true","தமிழ் வாக்கியம்");input("custom$slot${e}false","English phrase")}
                }}}
            }
            }
            Text("Rameshprathap R – RP Ideas")
        }}
    }
}
