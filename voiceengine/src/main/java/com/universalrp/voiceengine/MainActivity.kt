package com.universalrp.voiceengine

import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.*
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
    private var themeChoice by mutableIntStateOf(0)
    private var ticket=0
    private var started=0L
    private var latency by mutableLongStateOf(0L)
    private var next:(()->Unit)?=null
    private fun halt(){ticket++;next=null;tts?.stop();message=""}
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
            override fun onStart(id:String){runOnUiThread{if(id!=ticket.toString())return@runOnUiThread;latency=android.os.SystemClock.elapsedRealtime()-started;message="Speaking • பேசுகிறது"}}
            override fun onDone(id:String){runOnUiThread{if(id==ticket.toString()){message="";val f=next;next=null;f?.invoke()}}}
            override fun onError(id:String){runOnUiThread{message="Speech failed • Check voice files"}}
        })
        themeChoice=settings.getInt("themeChoice",0)
        setContent{MaterialTheme(colorScheme=if(themeChoice==1 || (themeChoice==0 && !isSystemInDarkTheme()))lightColorScheme(primary=Color(0xFF765000)) else darkColorScheme(primary=Color(0xFFFFC65C),background=if(themeChoice==3)Color.Black else Color(0xFF111317),surface=Color(0xFF191D24))){Screen()}}
    }
    @Composable private fun About(tamil:Boolean){
        fun text(en:String,ta:String)=if(tamil)ta else en
        Text("RP Voice Engine • 0.9 (test)",style=MaterialTheme.typography.titleLarge)
        Text(text("Created by","உருவாக்கியவர்")+" • Rameshprathap R – RP Ideas")
        Text(text("Download a Tamil or English voice from the Voices tab. SPICOR is a research-only candidate pending license review. Select this engine in Android text-to-speech settings. Read shared text or TXT files offline. Adjust speed, pitch and pronunciation. Voice packs have separate licences; see Settings.","குரல்கள் பகுதியில் தமிழ் அல்லது ஆங்கிலக் குரலைப் பதிவிறக்கவும். SPICOR சோதனைக்காக மட்டும்; உரிம நிபந்தனைகள் ஆய்வில் உள்ளன. Android குரல் அமைப்பில் இந்த இயந்திரத்தைத் தேர்ந்தெடுக்கவும். பகிர்ந்த உரை மற்றும் TXT கோப்புகளை இணையமின்றி வாசிக்கலாம்."))
        Text("GPL-3.0 • Android 8+ • ARM64")
        val repo="https://github.com/universalrp2003/RP-Android-Apps"
        listOf(text("Our applications","எங்கள் செயலிகள்") to "https://universalrp2003.github.io/RP-Android-Apps/",
            text("Setup guide","அமைப்பு வழிகாட்டி") to "$repo/blob/main/docs/apps-about.md",
            text("Source code","மூல நிரல்") to "$repo/tree/main/voiceengine",
            text("Report an issue","பிழையைத் தெரிவிக்க") to "$repo/issues").forEach{ (title,url)->
            OutlinedButton({runCatching{startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW,android.net.Uri.parse(url)))}.onFailure{android.widget.Toast.makeText(this@MainActivity,url,android.widget.Toast.LENGTH_LONG).show()}}){Text(title)}
        }
    }
    override fun onDestroy(){tts?.stop();tts?.shutdown();super.onDestroy()}
    private fun play(pack:SherpaVoicePack,text:String,done:(()->Unit)?=null){
        halt();next=done;started=android.os.SystemClock.elapsedRealtime()
        val client=tts?:return
        val v=client.voices?.find{it.name==pack.id}
        if(!ready||v==null||client.setVoice(v)!=TextToSpeech.SUCCESS){message="Voice unavailable • Reopen after installing";return}
        message="Preparing • தயாராகிறது"
        if(client.speak(text,TextToSpeech.QUEUE_FLUSH,null,ticket.toString())==TextToSpeech.ERROR)message="Unable to play"
    }
    @Composable private fun Screen(){
        val states by SherpaVoiceManager.statuses.collectAsState()
        val active by SherpaVoiceManager.activeDownloadId.collectAsState()
        val shared=remember{if(intent.action==Intent.ACTION_SEND)intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()?.take(4000) else null}
        var screen by remember{mutableStateOf(if(shared==null)0 else 1)}
        var tamil by remember{mutableStateOf(settings.getBoolean("ui",false))}
        fun label(en:String,ta:String)=if(tamil)ta else en
        var text by remember{mutableStateOf(shared?:demo(tamil))}
        val scope=rememberCoroutineScope()
        val open=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->if(uri!=null)scope.launch{
            val loaded=withContext(Dispatchers.IO){runCatching{contentResolver.openInputStream(uri)?.bufferedReader()?.use{reader->buildString{while(length<4000){val c=reader.read();if(c<0)break;append(c.toChar())}}}}.getOrNull()}
            if(loaded!=null){halt();text=loaded}else message="Cannot open text"
        }}
        var index by remember(text){mutableIntStateOf(0)}
        val lines=remember(text){text.split(Regex("(?<=[.!?])\\s+|\\n+")).filter{it.isNotBlank()}}
        var clock by remember{mutableIntStateOf(settings.getInt("clock",if(settings.getBoolean("casual",false))1 else 0))}
        fun preview(raw:String):String{
            if(clock==2 && available().any{!it.ta} && englishClock(raw)!=raw)return englishClock(raw)
            return if(preferred(true)!=null && useTamilNumbers(raw,false,settings.getBoolean("auto",true),settings.getBoolean("numbers",true)))spokenTamil(raw,clock==1) else raw
        }
        fun read(i:Int){
            if(i !in lines.indices)return
            index=i
            val raw=lines[i]
            val expanded=preview(raw)
            val line=if(expanded.length<4000)expanded else raw
            val pack=preferred(line.any{it.code in 0xb80..0xbff}|| (tamil && line.none{it in 'a'..'z'||it in 'A'..'Z'}))?:available().firstOrNull()
            if(pack==null)message="Install a voice first" else play(pack,line){read(i+1)}
        }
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
                Text("RP Voice Engine  •  0.9 (test)")
                TabRow(selectedTabIndex=screen){listOf(label("Voices","குரல்கள்"),label("Reader","வாசிப்பு"),label("Settings","அமைப்பு"),label("About","பற்றி")).forEachIndexed{i,title->Tab(screen==i,{screen=i},text={Text(title)})}}
                Row{TextButton({halt()}){Text(label("Stop","நிறுத்து"))};Text(message,Modifier.padding(10.dp))}
                key(screen){Column(Modifier.weight(1f).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(14.dp)){
                    when(screen){
                        3->About(tamil)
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
                            OutlinedTextField(text,{halt();text=it.take(4000)},Modifier.fillMaxWidth(),minLines=5,label={Text(label("Type or paste","உரையை உள்ளிடவும்"))})
                            Row(Modifier.horizontalScroll(rememberScrollState())){
                                Button({read(index)},enabled=lines.isNotEmpty()){Text(label("Read / resume","வாசி"))}
                                TextButton({halt()}){Text(label("Pause","இடைநிறுத்து"))}
                                TextButton({read(index-1)},enabled=index>0){Text("◀")}
                                TextButton({read(index+1)},enabled=index<lines.lastIndex){Text("▶")}
                            }
                            Row{
                                TextButton({open.launch(arrayOf("text/plain"))}){Text("TXT")}
                            }
                            var size by remember{mutableFloatStateOf(22f)}
                            Slider(size,{size=it},valueRange=16f..38f)
                            lines.getOrNull(index)?.let{Text("${index+1}/${lines.size} • $it",fontSize=size.sp,lineHeight=(size+9).sp,color=MaterialTheme.colorScheme.primary)}
                            lines.getOrNull(index)?.let{Text(preview(it))}
                            TextButton({halt();text="17/12/2026\n06:30\n17:45\n21:05";index=0},enabled=text.isBlank()){Text("Load examples (empty reader)")}

                        }
                        else->{
                            Button({runCatching{startActivity(Intent("com.android.settings.TTS_SETTINGS"))}.onFailure{message="Search Android settings for Text-to-speech"}}){Text(label("Android TTS settings","Android குரல் அமைப்பு"))}
                            Text(label("Automatic Tamil / English switching","தமிழ் / ஆங்கிலம் தானியங்கி மாற்றம்"));Switch(auto,{auto=it;settings.edit().putBoolean("auto",it).apply()})
                            Text("${if(ready) "● Ready" else "Connecting"} • ${if(tts?.defaultEngine==packageName) "Android default" else "Not default"} • $latency ms")
                            Text("${states.values.sumOf{it.installedBytes}/1000000} MB • "+label("Installed voices","நிறுவிய குரல்கள்"))
                            Row(Modifier.horizontalScroll(rememberScrollState())){listOf("System","Light","Dark","AMOLED").forEachIndexed{i,title->TextButton({themeChoice=i;settings.edit().putInt("themeChoice",i).apply()},enabled=i!=themeChoice){Text(title)}}}
                            var numbers by remember{mutableStateOf(settings.getBoolean("numbers",true))}
                            Text(label("Speak numbers in Tamil","எண்களைத் தமிழில் வாசி"));Switch(numbers,{numbers=it;settings.edit().putBoolean("numbers",it).apply()})
                            Text(label("Time pronunciation","நேர உச்சரிப்பு"))
                            listOf("Standard Tamil","பேச்சுத் தமிழ்","English AM / PM").forEachIndexed{i,t->
                                TextButton({clock=i;settings.edit().putInt("clock",i).putBoolean("casual",i==1).apply()},enabled=clock!=i){Text(if(clock==i)"✓ $t" else t)}
                            }
                            Text("06:30 → ${preview("06:30")}")
                            for(ta in listOf(true,false)){
                                var rate by remember{mutableFloatStateOf(settings.getFloat("rate$ta",1f))}
                                Text((if(ta)"தமிழ்" else "English")+" • ${ (rate*100).toInt() }%")
                                Slider(rate,{rate=it;settings.edit().putFloat("rate$ta",rate).apply()},valueRange=.6f..1.6f,steps=19)
                                var pitch by remember{mutableFloatStateOf(settings.getFloat("pitch$ta",1f))}
                                Text(label("Pitch","சுருதி")+" ${(pitch*100).toInt()}%")
                                Slider(pitch,{pitch=it;settings.edit().putFloat("pitch$ta",it).apply()},valueRange=.7f..1.4f,steps=13)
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
