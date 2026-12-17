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
    external fun run(path:String,question:String,rgb:ByteArray,w:Int,h:Int,mode:Int):ByteArray?
    external fun stop()
    fun ask(ctx:Context,b:Bitmap,q:String,mode:Int):String{
        val k= minOf(1f,(256f+128f*mode)/maxOf(b.width,b.height));val w=maxOf(1,(b.width*k).toInt());val h=maxOf(1,(b.height*k).toInt())
        val pixels=IntArray(w*h);Bitmap.createScaledBitmap(b,w,h,true).getPixels(pixels,0,w,0,0,w,h)
        val rgb=ByteArray(w*h*3){(pixels[it/3] ushr (16-8*(it%3))).toByte()}
        return requireNotNull(run(ctx.askDir().absolutePath,q,rgb,w,h,mode)).decodeToString().substringBefore("<end_of_utterance>")
    }
}

internal fun packReady(ctx:Context)=askFiles.all{File(ctx.askDir(),it.fileName).length()==it.bytes}
@Composable internal fun AskPanel(frame:Bitmap?,still:Bitmap?,freeze:(Bitmap)->Unit,fast:String,speak:(String,Boolean)->Unit,ta:Boolean,onBusy:(Boolean)->Unit){
    val ctx=LocalContext.current
    var packs by remember{mutableStateOf(false)}
    var busy by remember{mutableStateOf(false)}
    var mode by remember{mutableStateOf(1)}
    var elapsed by remember{mutableStateOf(0)}
    LaunchedEffect(busy){elapsed=0;while(busy){delay(1000);elapsed++}}
    var answer by remember(still){mutableStateOf("")}
    var timing by remember(still){mutableStateOf("")}
    var question by remember{mutableStateOf("")}
    var request by remember{mutableStateOf<Pair<Bitmap,String>?>(null)}
    val failure=tr("No answer. Try Fast Vision.","பதில் இல்லை. வேகக் காட்சியைப் பயன்படுத்தவும்.")
    val blocked=tr("Low memory, hot device or low battery. Try later.","நினைவகம், வெப்பம் அல்லது மின்கல அளவைச் சரிபார்க்கவும்.")
    if(packs)Downloads{packs=false}
    LaunchedEffect(request,still){
        val task=request?:return@LaunchedEffect
        if(task.first!==still)return@LaunchedEffect
        busy=true;onBusy(true);answer="";timing=""
        try{
            val info=android.app.ActivityManager.MemoryInfo();ctx.getSystemService(android.app.ActivityManager::class.java).getMemoryInfo(info)
            val hot=android.os.Build.VERSION.SDK_INT>=29 && ctx.getSystemService(android.os.PowerManager::class.java).currentThermalStatus>=android.os.PowerManager.THERMAL_STATUS_MODERATE
            val charge=ctx.getSystemService(android.os.BatteryManager::class.java).getIntProperty(android.os.BatteryManager.BATTERY_PROPERTY_CAPACITY)
            if(info.lowMemory||info.availMem<1200000000L||hot||charge in 1..15){answer=blocked;return@LaunchedEffect}
            val raw=withContext(Dispatchers.Default){AskEngine.ask(ctx,task.first,task.second,mode)}
            timing=raw.substringBefore('\n');recordTime(ctx,timing.substringBefore("|"));timing=timing.replace("|"," • encode/decode ")+" • ${mode+2} threads • ${info.availMem/1048576} MB free • $charge%";answer=cleanAnswer(raw.substringAfter('\n')).ifEmpty{failure}
        }catch(e:CancellationException){throw e}catch(_:Exception){answer=failure}catch(_:LinkageError){answer=failure}
        finally{onBusy(false);busy=false;request=null}
    }
    fun ask(q:String){
        if(!packReady(ctx)){packs=true;return}
        val b=still?:frame?:return
        freeze(b);request=b to q
    }
    Row(Modifier.horizontalScroll(rememberScrollState())){listOf(tr("Fast","வேகம்"),tr("Balanced","சமநிலை"),tr("Detailed","விரிவு")).forEachIndexed{i,label->TextButton({mode=i},enabled=!busy){Text((if(i==mode)"✓ " else "")+label+" ${15 shl i}s")}}}
    if(busy)TextButton({AskEngine.stop()}){Text("${elapsed}s • "+tr("Stop","நிறுத்து"))}
    if(!busy && answer==failure)Text("Fast Vision • $fast")
    if(busy){LinearProgressIndicator();Text(tr("Analysing locally…","சாதனத்தில் ஆய்வு…"))}
    if(answer.isNotEmpty()){
        Text(answer,style=MaterialTheme.typography.titleMedium)
        if(timing.isNotEmpty())Text(tr("Load / answer (ms): ","ஏற்றம் / பதில் (ms): ")+timing)
        TextButton({speak(answer,answer.any{it.code in 0xb80..0xbff})}){Text(tr("Speak answer","பதில் சொல்"))}
    }
    Row(Modifier.horizontalScroll(rememberScrollState())){
        Button({ask("Describe the scene in one short sentence. Do not guess hidden contents.")},enabled=!busy && frame!=null){Text(tr("Describe","விவரி"))}
        TextButton({ask("What is the object at the centre of the image?")},enabled=!busy && frame!=null){Text(tr("What is this?","இது என்ன?"))}
        TextButton({packs=true},enabled=!busy){Text(tr("Downloads ↓","பதிவிறக்கம் ↓"))}
    }
    Text(tr("Experimental English answers • verify before relying on them.","சோதனை ஆங்கிலப் பதில்கள் • சரிபார்க்கவும்."))
    OutlinedTextField(question,{question=it.filter{c->c.code in 32..126&&c!='<'&&c!='>'}.take(140)},label={Text(tr("Question in English","ஆங்கிலத்தில் கேள்வி"))})
    Button({ask(question.trim())},enabled=!busy&&frame!=null&&question.isNotBlank()){Text(tr("Ask","கேள்"))}
    if(frame!=null && !busy && answer.isBlank()){Text("Fast Vision • $fast");TextButton({speak(fast,ta)}){Text(tr("Speak fast result","விரைவு பதில்"))}}
}
internal fun cleanAnswer(raw:String):String {
    val seen=mutableSetOf<String>()
    return raw.split(',').map{it.trim()}.filter{it.isNotBlank() && seen.add(it.lowercase().trimEnd('.'))}.joinToString(", ").trimEnd(',')
}

private fun recordTime(ctx:Context,time:String){
    val prefs=ctx.getSharedPreferences("vision",0)
    val recent=prefs.getString("bench","").orEmpty().lines().filter{it.isNotBlank()}.takeLast(9)
    val sample="$time/${android.os.Debug.getPss()/1024}"
    prefs.edit().putString("bench",(recent+sample).joinToString("\n")).apply()
}
@Composable internal fun Performance(){
    val ctx=LocalContext.current
    val prefs=ctx.getSharedPreferences("vision",0)
    var history by remember{mutableStateOf(prefs.getString("bench","").orEmpty())}
    val samples=history.lines().map{line->line.split('/').mapNotNull{it.toLongOrNull()}}.filter{it.size==3}
    Text(tr("Ask Camera • last 10 runs","கேமரா • கடைசி 10 சோதனைகள்"),style=MaterialTheme.typography.titleMedium)
    Text(tr("Only timing and memory are stored on this phone. No images or questions.","நேரமும் நினைவக அளவும் மட்டும் சேமிக்கப்படும்."))
    if(samples.isNotEmpty()){
        Text(tr("Mean answer time","சராசரி பதில் நேரம்")+" • ${samples.map{it[1]}.average().toLong()} ms")
        Text(tr("Load / answer / app memory","ஏற்றம் / பதில் / நினைவகம்"))
        for(row in samples.asReversed())Text("${row[0]} ms / ${row[1]} ms / ${row[2]} MiB")
        TextButton({history="";prefs.edit().remove("bench").apply()}){Text(tr("Clear measurements","அளவுகளை அழி"))}
    }
}
