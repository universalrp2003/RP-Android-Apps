package com.universalrp.smartvision

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.universalrp.smartvision.tts.VerifiedVoiceFile
import java.io.File
import kotlinx.coroutines.*

private const val base="https://huggingface.co/ggml-org/SmolVLM-500M-Instruct-GGUF/resolve/72e986006ef53e37cdd3f6d4241c90b0f01df376/"
internal val askFiles=listOf(
    VerifiedVoiceFile("model.gguf",base+"SmolVLM-500M-Instruct-Q8_0.gguf?download=true",436806912,"9d4612de6a42214499e301494a3ecc2be0abdd9de44e663bda63f1152fad1bf4"),
    VerifiedVoiceFile("vision.gguf",base+"mmproj-SmolVLM-500M-Instruct-Q8_0.gguf?download=true",108783360,"d1eb8b6b23979205fdf63703ed10f788131a3f812c7b1f72e0119d5d81295150")
)
internal fun Context.askDir()=File(filesDir,"smol-72e986")
internal object AskEngine {
    init {System.loadLibrary("askvision")}
    external fun run(path:String,question:String,rgb:ByteArray,w:Int,h:Int):ByteArray?
    fun ask(ctx:Context,b:Bitmap,q:String):String{
        val k= minOf(1f,512f/maxOf(b.width,b.height));val w=maxOf(1,(b.width*k).toInt());val h=maxOf(1,(b.height*k).toInt())
        val pixels=IntArray(w*h);Bitmap.createScaledBitmap(b,w,h,true).getPixels(pixels,0,w,0,0,w,h)
        val rgb=ByteArray(w*h*3){(pixels[it/3] ushr (16-8*(it%3))).toByte()}
        return requireNotNull(run(ctx.askDir().absolutePath,q,rgb,w,h)).decodeToString().substringBefore("<end_of_utterance>")
    }
}

internal fun packReady(ctx:Context)=askFiles.all{File(ctx.askDir(),it.fileName).length()==it.bytes}
@Composable internal fun VisionPack(close:()->Unit){
    val ctx=LocalContext.current;val scope=rememberCoroutineScope()
    var ready by remember{mutableStateOf(packReady(ctx))}
    var wifi by remember{mutableStateOf(true)}
    var job by remember{mutableStateOf<Job?>(null)}
    var status by remember{mutableStateOf("")}
    var confirm by remember{mutableStateOf(false)}
    val failed=tr("Check connection and storage. Retry to resume.","இணைப்பையும் இடத்தையும் சரிபார்த்து மீண்டும் முயலவும்.")
    AlertDialog(close,title={Text("SmolVLM 500M • Q8")},text={Column(Modifier.verticalScroll(rememberScrollState())){
        Text(tr("Experimental • 546 MB. Keep 2.2 GB free to install. Downloads two verified files from Hugging Face. The host sees your IP, not your images or questions. Keep this window open.","சோதனை • 546 MB. 2.2 GB காலி இடம் தேவை. Hugging Face தளத்தில் இருந்து இரண்டு கோப்புகள் பெறப்படும். படங்களும் கேள்விகளும் அனுப்பப்படாது. சாளரத்தை மூட வேண்டாம்."))
        Text(tr("English answers only. May be slow or inaccurate. Fast Vision works without it.","பதில் ஆங்கிலத்தில் மட்டும். தாமதம் அல்லது தவறு இருக்கலாம். வேகக் காட்சிக்கு இது தேவையில்லை."))
        if(!ready){
            Row{Checkbox(wifi,{wifi=it},enabled=job==null);Text("Wi-Fi only")}
            if(job==null)Button({job=scope.launch{
                try{status="0%";fetchPack(ctx,"ask",wifi){status=if(it==100)"SHA-256…" else "$it%"};ready=packReady(ctx);status="SHA-256 ✓"}
                catch(e:CancellationException){status="Paused";throw e}catch(_:Exception){status=failed}finally{job=null}
            }}){Text(tr("Download / resume","பதிவிறக்கு"))}
            else TextButton({job?.cancel()}){Text(tr("Pause","நிறுத்து"))}
        }else{
            Text("✓ SmolVLM 500M")
            TextButton({if(confirm){scope.launch{withContext(Dispatchers.IO){ctx.askDir().deleteRecursively()};ready=packReady(ctx);status=""}}else confirm=true}){Text(if(confirm)tr("Confirm removal","நீக்க உறுதி செய்") else tr("Remove pack","நீக்கு"))}
        }
        Text(status)
    }},confirmButton={TextButton(close){Text(tr("Close","மூடு"))}})
}

@Composable internal fun AskPanel(frame:Bitmap?,still:Bitmap?,freeze:(Bitmap)->Unit,fast:String,speak:(String,Boolean)->Unit,ta:Boolean){
    val ctx=LocalContext.current
    var packs by remember{mutableStateOf(false)}
    var busy by remember{mutableStateOf(false)}
    var answer by remember(still){mutableStateOf("")}
    var timing by remember(still){mutableStateOf("")}
    var question by remember{mutableStateOf("")}
    var request by remember{mutableStateOf<Pair<Bitmap,String>?>(null)}
    val failure=tr("No answer. Try Fast Vision.","பதில் இல்லை. வேகக் காட்சியைப் பயன்படுத்தவும்.")
    val blocked=tr("Low memory, hot device or low battery. Try later.","நினைவகம், வெப்பம் அல்லது மின்கல அளவைச் சரிபார்க்கவும்.")
    if(packs)VisionPack{packs=false}
    LaunchedEffect(request,still){
        val task=request?:return@LaunchedEffect
        if(task.first!==still)return@LaunchedEffect
        busy=true;answer="";timing=""
        try{
            val info=android.app.ActivityManager.MemoryInfo();ctx.getSystemService(android.app.ActivityManager::class.java).getMemoryInfo(info)
            val hot=android.os.Build.VERSION.SDK_INT>=29 && ctx.getSystemService(android.os.PowerManager::class.java).currentThermalStatus>=android.os.PowerManager.THERMAL_STATUS_MODERATE
            val charge=ctx.getSystemService(android.os.BatteryManager::class.java).getIntProperty(android.os.BatteryManager.BATTERY_PROPERTY_CAPACITY)
            if(info.lowMemory||info.availMem<1200000000L||hot||charge in 1..15){answer=blocked;return@LaunchedEffect}
            val raw=withContext(Dispatchers.Default){AskEngine.ask(ctx,task.first,task.second)}
            timing=raw.substringBefore('\n');answer=raw.substringAfter('\n').trim().ifEmpty{failure}
        }catch(e:CancellationException){throw e}catch(_:Exception){answer=failure}catch(_:LinkageError){answer=failure}
        finally{busy=false;request=null}
    }
    fun ask(q:String){
        if(!packReady(ctx)){packs=true;return}
        val b=still?:frame?:return
        freeze(b);request=b to q
    }
    if(busy){LinearProgressIndicator();Text(tr("Analysing locally…","சாதனத்தில் ஆய்வு…"))}
    if(answer.isNotEmpty()){
        Text(answer,style=MaterialTheme.typography.titleMedium)
        if(timing.isNotEmpty())Text(tr("Load / answer (ms): ","ஏற்றம் / பதில் (ms): ")+timing)
        TextButton({speak(answer,answer.any{it.code in 0xb80..0xbff})}){Text(tr("Speak answer","பதில் சொல்"))}
    }
    Row(Modifier.horizontalScroll(rememberScrollState())){
        Button({ask("Describe the main visible objects and their positions in one short sentence.")},enabled=!busy && frame!=null){Text(tr("Describe","விவரி"))}
        TextButton({ask("What is the object at the centre of the image?")},enabled=!busy && frame!=null){Text(tr("What is this?","இது என்ன?"))}
        TextButton({packs=true},enabled=!busy){Text("SmolVLM ↓")}
    }
    Text(tr("Experimental English answers • verify before relying on them.","சோதனை ஆங்கிலப் பதில்கள் • சரிபார்க்கவும்."))
    OutlinedTextField(question,{question=it.filter{c->c.code in 32..126&&c!='<'&&c!='>'}.take(140)},label={Text(tr("Question in English","ஆங்கிலத்தில் கேள்வி"))})
    Button({ask(question.trim())},enabled=!busy&&frame!=null&&question.isNotBlank()){Text(tr("Ask","கேள்"))}
    if(frame!=null){Text("Fast Vision • $fast");TextButton({speak(fast,ta)}){Text(tr("Speak fast result","விரைவு பதில்"))}}
}
