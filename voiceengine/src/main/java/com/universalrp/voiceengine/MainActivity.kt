package com.universalrp.voiceengine

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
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
import androidx.work.*

class Install(context:Context,params:WorkerParameters):CoroutineWorker(context,params){
    override suspend fun doWork():Result {
        val id=inputData.getString("id")?:return Result.failure()
        if(SherpaVoiceManager.isInstalled(applicationContext,id))return Result.success()
        if(SherpaVoiceManager.statuses.value.isEmpty())SherpaVoiceManager.refresh(applicationContext)
        return if(SherpaVoiceManager.install(applicationContext,id).isSuccess)Result.success() else Result.failure()
    }
}

class MainActivity:ComponentActivity(){
    private var tts:TextToSpeech?=null
    private var message by mutableStateOf("")
    private var ready by mutableStateOf(false)
    override fun onCreate(state:Bundle?){
        super.onCreate(state);enableEdgeToEdge()
        val retired = "en_kokoro_int8_v0_19"
        settings.edit().apply {
            remove(retired)
            if (settings.getString("voicefalse", null) == retired) remove("voicefalse")
        }.apply()
        kotlin.concurrent.thread(name = "retired-pack-cleanup") {
            SherpaVoiceManager.voiceRoot(applicationContext).listFiles()?.filter {
                it.name == retired || it.name.startsWith(".tmp-$retired-")
            }?.forEach { it.deleteRecursively() }
        }
        if(SherpaVoiceManager.activeDownloadId.value==null)SherpaVoiceManager.refresh(this)
        tts=TextToSpeech(this,{result->ready=result==TextToSpeech.SUCCESS},packageName)
        tts?.setOnUtteranceProgressListener(object:UtteranceProgressListener(){
            override fun onStart(id:String){runOnUiThread{message="Speaking • பேசுகிறது"}}
            override fun onDone(id:String){runOnUiThread{message=""}}
            override fun onError(id:String){runOnUiThread{message="Speech failed • Check voice files"}}
        })
        setContent{MaterialTheme(colorScheme=darkColorScheme(primary=Color(0xFFFFC65C),background=Color(0xFF111317),surface=Color(0xFF191D24))){Screen()}}
    }
    override fun onDestroy(){tts?.stop();tts?.shutdown();super.onDestroy()}
    private fun play(pack:SherpaVoicePack,text:String){
        val client=tts?:return
        val v=client.voices?.find{it.name==pack.id}
        if(!ready||v==null||client.setVoice(v)!=TextToSpeech.SUCCESS){message="Voice unavailable • Reopen after installing";return}
        message="Preparing • தயாராகிறது"
        if(client.speak(text,TextToSpeech.QUEUE_FLUSH,null,pack.id)==TextToSpeech.ERROR)message="Unable to play"
    }
    @Composable private fun Screen(){
        val states by SherpaVoiceManager.statuses.collectAsState()
        val active by SherpaVoiceManager.activeDownloadId.collectAsState()
        var screen by remember{mutableStateOf(0)}
        var tamil by remember{mutableStateOf(settings.getBoolean("ui",false))}
        fun label(en:String,ta:String)=if(tamil)ta else en
        var text by remember{mutableStateOf(demo(tamil))}
        var auto by remember{mutableStateOf(settings.getBoolean("auto",true))}
        var dict by remember{mutableStateOf(settings.getString("dictionary","").orEmpty())}
        var pending by remember{mutableStateOf<SherpaVoicePack?>(null)}
        var revision by remember{mutableStateOf(0)}
        pending?.let{p->AlertDialog(onDismissRequest={pending=null},title={Text(p.titleEn)},text={Text(label("Remove this voice from Android TTS?","இந்தக் குரலை நீக்கவா?"))},confirmButton={TextButton({tts?.stop();SherpaVoiceManager.delete(this,p.id);pending=null;revision++}){Text(label("Remove","நீக்கு"))}},dismissButton={TextButton({pending=null}){Text(label("Cancel","ரத்து"))}})}
        Surface(Modifier.fillMaxSize(),color=MaterialTheme.colorScheme.background){
            Column(Modifier.safeDrawingPadding().imePadding().padding(horizontal=16.dp)){
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
                    Text("குரல்",style=MaterialTheme.typography.headlineLarge,color=MaterialTheme.colorScheme.primary)
                    TextButton({tamil=!tamil;settings.edit().putBoolean("ui",tamil).apply()}){Text(if(tamil)"English" else "தமிழ்")}
                }
                Text("RP Voice Engine  •  0.2")
                TabRow(selectedTabIndex=screen){listOf(label("Voices","குரல்கள்"),label("Reader","வாசிப்பு"),label("Settings","அமைப்பு")).forEachIndexed{i,title->Tab(screen==i,{screen=i},text={Text(title)})}}
                Row{TextButton({tts?.stop();message=""}){Text(label("Stop","நிறுத்து"))};Text(message,Modifier.padding(10.dp))}
                key(screen){Column(Modifier.weight(1f).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(14.dp)){
                    when(screen){
                        0->{
                            Text(label("Download once, speak offline. Only selected packs use the internet. Install one per language, then select RP Voice Engine in Android settings.","தேவையான குரலை ஒருமுறை பதிவிறக்கவும். பிறகு இணையமின்றிப் பயன்படுத்தலாம். Android அமைப்பில் RP Voice Engine ஐத் தேர்ந்தெடுக்கவும்."))
                            packs.sortedByDescending{it.recommended}.forEach{p->key(p.id){
                                val status=states[p.id]
                                val size=p.downloads.sumOf{it.bytes}
                                val installed=status?.state==DownloadState.INSTALLED
                                val selected=remember(states,revision){preferred(p.ta)?.id==p.id}
                                Card(Modifier.fillMaxWidth()) {Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
                                    Text(if(tamil)p.titleTa else p.titleEn,style=MaterialTheme.typography.titleMedium)
                                    Text("${size/100000/10.0} MB • ${p.qualityLabel}"+if(p.recommended)" ★" else "")
                                    Text(if(tamil)p.descriptionTa else p.descriptionEn)
                                    Text(p.licenseLabel,style=MaterialTheme.typography.bodySmall)
                                    if(installed){
                                        if(p.id.contains("libritts")){
                                            var sid by remember{mutableIntStateOf(settings.getInt(p.id,0))}
                                            Text(label("Speaker","பேச்சாளர்")+" ${sid+1}")
                                            Slider(sid.toFloat(),{sid=it.toInt();settings.edit().putInt(p.id,sid).apply()},valueRange=0f..9f,steps=8)
                                        }
                                        Row(Modifier.horizontalScroll(rememberScrollState())){
                                            Button({play(p,demo(p.ta))}){Text(label("Preview","கேளுங்கள்"))}
                                            TextButton({settings.edit().putString("voice${p.ta}",p.id).apply();revision++},enabled=!selected){Text(if(selected)"✓ "+label("Default","முதன்மை") else label("Select","தேர்வு"))}
                                            TextButton({pending=p}){Text(label("Remove","நீக்கு"))}
                                        }
                                    }else if(active==p.id){
                                        val percent=((status?.bytesDownloaded?:0)*100/size).coerceIn(0,100)
                                        LinearProgressIndicator(progress={percent/100f},modifier=Modifier.fillMaxWidth());Text("$percent%")
                                    }else{
                                        status?.errorMessage?.let{Text(it,color=MaterialTheme.colorScheme.error)}
                                        Button({
                                            if(filesDir.usableSpace<size*5)message=label("Free more space","சேமிப்பிடம் போதவில்லை") else {
                                                val job=OneTimeWorkRequestBuilder<Install>().setInputData(workDataOf("id" to p.id)).setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).build()
                                                WorkManager.getInstance(this@MainActivity).enqueueUniqueWork("voices",ExistingWorkPolicy.APPEND_OR_REPLACE,job)
                                                message=label("Queued • needs internet","இணைய இணைப்புக்காகக் காத்திருக்கிறது")
                                            }
                                        },enabled=active==null){Text(label("Download","பதிவிறக்கு"))}
                                    }
                                }}
                            }}
                        }
                        1->{
                            OutlinedTextField(text,{text=it.take(4000)},Modifier.fillMaxWidth(),minLines=5,label={Text(label("Type or paste","உரையை உள்ளிடவும்"))})
                            Button({val p=preferred(text.any{it.code in 0xb80..0xbff})?:available().firstOrNull();if(p==null)message="Install a voice first" else play(p,text)},enabled=text.isNotBlank()){Text(label("Read aloud","வாசி"))}
                        }
                        else->{
                            Button({runCatching{startActivity(Intent("com.android.settings.TTS_SETTINGS"))}.onFailure{message="Search Android settings for Text-to-speech"}}){Text(label("Android TTS settings","Android குரல் அமைப்பு"))}
                            Text(label("Automatic Tamil / English switching","தமிழ் / ஆங்கிலம் தானியங்கி மாற்றம்"));Switch(auto,{auto=it;settings.edit().putBoolean("auto",it).apply()})
                            for(ta in listOf(true,false)){
                                var rate by remember{mutableFloatStateOf(settings.getFloat("rate$ta",1f))}
                                Text((if(ta)"தமிழ்" else "English")+" • ${ (rate*100).toInt() }%")
                                Slider(rate,{rate=it;settings.edit().putFloat("rate$ta",rate).apply()},valueRange=.6f..1.6f,steps=19)
                            }
                            Text(label("Pronunciation • one word per line, e.g. Tapo=டாப்போ","உச்சரிப்பு • வரிக்கு ஒரு சொல், உதாரணம் Tapo=டாப்போ"))
                            OutlinedTextField(dict,{dict=it.take(2000);settings.edit().putString("dictionary",dict).apply()},minLines=3)
                            Text("Rameshprathap R – RP Ideas\nSherpa-ONNX • Piper")
                            packs.forEach{Text(it.titleEn+"\n"+it.licenseNote,style=MaterialTheme.typography.bodySmall)}
                        }
                    }
                    Spacer(Modifier.height(24.dp))
                }}
            }
        }
    }
}
