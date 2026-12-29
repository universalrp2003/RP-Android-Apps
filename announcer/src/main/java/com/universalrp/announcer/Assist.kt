package com.universalrp.announcer

import android.content.Context
import android.os.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.MutableStateFlow

val scenes=listOf("Normal","Home","Driving","Office","Sleeping","Headphones","Silent")
val tamilScenes=listOf("வழக்கம்","வீடு","பயணம்","அலுவலகம்","தூக்கம்","ஹெட்போன்","அமைதி")
fun Context.isCamera(pkg:String) = pkg==TAPO || prefs.getBoolean("cameraOnly:$pkg",false)
/** Stored scene indexes must never escape the list bounds, whatever older versions wrote. */
internal fun clampSceneIndex(scene:Int)=scene.coerceIn(0,scenes.lastIndex)
fun Context.sceneOK(pkg:String):Boolean {
    val scene=clampSceneIndex(prefs.getInt("scene",0))
    if(scene==0)return true
    return sceneAllows(scene,prefs.getBoolean("scene$scene:$pkg",false),isCamera(pkg),
        prefs.getInt("priority:$pkg",if(pkg==TAPO)2 else 1),prefs.getBoolean("family:$pkg",false),
        scene==5 && getSystemService(android.media.AudioManager::class.java).privateRoute())
}
@Composable fun Scenes(ta:Boolean,pkg:String="") {
    val ctx=LocalContext.current
    val names=if(ta)tamilScenes else scenes
    var scene by remember { mutableIntStateOf(clampSceneIndex(ctx.prefs.getInt("scene",0))) }
    DisposableEffect(ctx) {
        val change=android.content.SharedPreferences.OnSharedPreferenceChangeListener { p,k -> if(k=="scene") scene=clampSceneIndex(p.getInt(k,0)) }
        ctx.prefs.registerOnSharedPreferenceChangeListener(change)
        onDispose {ctx.prefs.unregisterOnSharedPreferenceChangeListener(change)}
    }
    Text(if(pkg.isEmpty()) (if(ta) "சுயவிவரம்" else "Active profile") else if(ta) "இந்தச் செயலியைச் சேர்க்க" else "Include app in profiles")
    Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
        names.forEachIndexed { i,name ->
            val key="scene$i:$pkg"
            var included by remember(key) { mutableStateOf(ctx.prefs.getBoolean(key,false)) }
            if(pkg.isEmpty() || i in 1..4) FilterChip(if(pkg.isEmpty()) scene==i else included, {
                if(pkg.isEmpty()) ctx.prefs.edit().putInt("scene",i).apply()
                else {included=!included;ctx.prefs.edit().putBoolean(key,included).apply()}
            },{Text(name)})
        }
    }
    if(pkg.isEmpty()) Text((if(ta) listOf("வழக்கமான விதிகள்","குடும்ப விதியுள்ள செயலிகள், கேமராக்கள் மற்றும் தேர்ந்தவை","உயர் முன்னுரிமை மற்றும் தேர்ந்தவை","அவசரம் மற்றும் தேர்ந்தவை","தேர்ந்த கேமராக்கள் மட்டும்","ஹெட்செட் வழி தேவை (Android 13+ சரியான வழி; பழைய Android இணைந்த சாதனங்களைச் சரிபார்க்கும்)","தானியங்கி வாசிப்பு இல்லை") else listOf("Usual rules","Family-enabled apps, cameras and selected apps","High priority and selected apps","Urgent priority and selected apps","Selected cameras only","Headset route required (Android 13+ exact route; older Android checks connected devices)","No automatic speech"))[scene])
}

// Only a visible, explicitly armed screen may receive one sample. Never persist the sample.
object Learn {
    private val handler=Handler(Looper.getMainLooper())
    var target=""; private set
    val sample=MutableStateFlow<Pair<String,String>?>(null)
    val status=MutableStateFlow("")
    fun clear(){handler.removeCallbacksAndMessages(null);target="";sample.value=null;status.value=""}
    fun arm(pkg:String){
        clear(); target=pkg;status.value="Waiting • 60 s / காத்திருக்கிறது"
        handler.postDelayed({clear();status.value="Expired / நேரம் முடிந்தது"},60000)
    }
    fun capture(title:String,body:String){
        target=""
        if(!safeField(title)||!safeField(body)||sensitive.containsMatchIn("$title $body")){
            status.value="Private or unsupported sample / பொருந்தாத அறிவிப்பு";return
        }
        sample.value=title to body
        status.value="Check before saving / சரிபார்க்கவும்"
    }
}
@Composable fun LearnPanel(pkg:String,ta:Boolean,save:(String)->Boolean,preview:(String)->Unit){
    fun tr(en:String,tm:String)=if(ta)tm else en
    val sample by Learn.sample.collectAsState()
    val status by Learn.status.collectAsState()
    DisposableEffect(pkg){ onDispose { Learn.clear() } }
    Text(tr("Keep this page open. Next alert from this app only, held in memory up to 60 seconds. Confirm the camera title before saving.","பக்கத்தைத் திறந்து வைக்கவும். அடுத்த அறிவிப்பு மட்டும் 60 வினாடிகள் வரை நினைவில் இருக்கும். பெயரைச் சரிபார்த்து சேமிக்கவும்."))
    Button({Learn.arm(pkg)}){Text(tr("Learn next notification","அடுத்த அறிவிப்பைக் கற்றுக்கொள்"))}
    if(status.isNotEmpty()){
        Text(status);TextButton({Learn.clear()}){Text(tr("Discard","நீக்கு"))}
    }
    sample?.let { (title,body) -> key(title,body) {
        val kind=signal(body)
        var phrase by remember { mutableStateOf(kind?.let { "$title. ${if(ta)it.ta else it.en}" }.orEmpty()) }
        var category by remember { mutableStateOf(kind!=null) }
        Text("$title\n$body")
        if(kind!=null) FilterChip(category,{category=!category},{Text(tr("Match similar wording","ஒத்த சொற்களும்")+" • @${kind.name}")})
        OutlinedTextField(phrase,{phrase=it.take(160)},singleLine=true,label={Text(tr("Spoken phrase","வாசகம்"))})
        TextButton({preview(phrase)},enabled=safeField(phrase)){Text(tr("Preview","சோதனை"))}
        Button({ val event=if(category && kind!=null) "@${kind.name}" else body
            if(save("$title | $event | ${phrase.trim()}")) Learn.clear() else Learn.status.value="Rules full / இடமில்லை"
        },enabled=safeField(phrase)){Text(tr("Save rule • title and event","விதியைச் சேமி"))}
    } }
}
