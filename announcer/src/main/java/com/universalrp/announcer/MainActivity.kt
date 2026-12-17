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
            Text("RP Smart Announcer • 0.1")
            Row{TextButton({ta=!ta;prefs.edit().putBoolean("ta",ta).apply()}){Text(tr("தமிழ்","English"))};Text(if(online)"● Tapo listener connected" else "○ Listener disconnected",Modifier.padding(10.dp))}
            Text(tr("Android grants access to all notifications. Only Tapo event text is processed; other apps are ignored. No raw messages saved. Your Android TTS engine receives only the names and phrases you set. Test with RP Voice Engine. Not a replacement for Tapo alerts.","Android அனைத்து அறிவிப்புகளுக்கும் அணுகல் வழங்கும். Tapo நிகழ்வுகள் மட்டும் பயன்படுத்தப்படும். செய்திகள் சேமிக்கப்படாது. நீங்கள் அமைத்த பெயரும் வாக்கியமும் மட்டும் Android குரல் இயந்திரத்துக்கு அனுப்பப்படும். Tapo அறிவிப்புகளைத் தொடர்ந்து பயன்படுத்தவும்."))
            OutlinedButton({runCatching{startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))}.onFailure{state.value="Open Notification access in Settings"}}){Text(tr("Notification access","அறிவிப்பு அணுகல்"))}
            toggle("on",tr("Speak Tapo events","Tapo நிகழ்வுகளை வாசி"))
            toggle("night",tr("Quiet hours • 10 pm – 6 am","அமைதி • இரவு 10 – காலை 6"))
            Row{Button({speaker.stop();mute=if(mute>System.currentTimeMillis())0L else System.currentTimeMillis()+900000;prefs.edit().putLong("mute",mute).apply()}){Text(if(mute>System.currentTimeMillis())tr("Resume","தொடர்") else tr("Mute 15 min","15 நிமிடம் நிறுத்து"))};TextButton({speaker.stop();prefs.edit().putLong("stop",System.nanoTime()).apply()}){Text(tr("Stop","நிறுத்து"))}}
            Text("${tr("Volume","ஒலி")} • ${(vol*100).toInt()}%")
            Slider(vol,{vol=it;prefs.edit().putFloat("volume",it).apply()})
            Text(status,color=MaterialTheme.colorScheme.primary)
            TabRow(slot){repeat(3){i->Tab(slot==i,{slot=i},text={Text(tr("Camera","கேமரா")+" ${i+1}")})}}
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
                    if(edit)input("custom$slot$e$ta",tr("English phrase","தமிழ் வாக்கியம்"))
                }}}
            }
            Text("Rameshprathap R – RP Ideas")
        }}
    }
}
