package com.universalrp.smartvision

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.lifecycle.*
import kotlinx.coroutines.*

internal fun livePrompt(question:String,last:String):String {
    val q=question.filter{it.code in 32..126 && it!='<' && it!='>'}.take(140)
    val context=if(Regex("\\b(it|that|those|they|its)\\b",RegexOption.IGNORE_CASE).containsMatchIn(q))
        "Previous guess: ${last.filter{it.isLetterOrDigit() || it==' '}.take(70)}. " else ""
    return context+q+" Answer briefly from this image only."
}

@Composable internal fun LiveChat(ctx:MainActivity,ta:Boolean,summary:String,capture:()->Bitmap?,
    speak:(String,Boolean)->Unit,speaking:()->Boolean,stop:()->Unit,active:(Boolean)->Unit,busy:(Boolean)->Unit){
    fun tr(en:String,tm:String)=if(ta)tm else en
    var running by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }
    var heard by remember { mutableStateOf("") }
    var answer by remember { mutableStateOf("") }
    var thinking by remember { mutableStateOf(false) }
    val fast by rememberUpdatedState(summary)
    fun end(){
        running=false;active(false);busy(false);stop()
        if(thinking)AskEngine.stop()
        heard="";answer="";status=""
    }
    DisposableEffect(Unit){
        val observer=LifecycleEventObserver{_,event->if(event==Lifecycle.Event.ON_PAUSE && running)end()}
        ctx.lifecycle.addObserver(observer)
        onDispose{ctx.lifecycle.removeObserver(observer);if(running)end()}
    }
    val permission=rememberLauncherForActivityResult(RequestPermission()){ok->
        if(ok && ctx.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)){
            stop();active(true);running=true
        }else status=tr("Check microphone permission","மைக் அனுமதியைச் சரிபார்க்கவும்")
    }
    if(!running){
        Button({if(ctx.whisper().exists())permission.launch(android.Manifest.permission.RECORD_AUDIO)
            else status=tr("Install Whisper in Downloads first","முதலில் Whisper பதிவிறக்கவும்")}){
            Text(tr("Start Live Talk • offline mic","நேரலையில் பேசு • மைக்"))}
    }else Button({end()}){Text(tr("End conversation","உரையாடலை முடி"))}
    Text(status)
    if(heard.isNotEmpty())Text("› $heard")
    if(answer.isNotEmpty())Text(answer)
    LaunchedEffect(running,ta){
        if(!running)return@LaunchedEffect
        try{
            var silent=0
            while(running && isActive){
                delay(350)
                if(!ctx.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)){end();break}
                status=tr("Listening…","கேட்கிறேன்…")
                val q=heardOnce(transcribe(ctx,ta){status=tr("Recognising…","புரிந்துகொள்கிறேன்…")}).trim().trimEnd('.','?','!')
                ensureActive();if(!running)break
                if(q.isBlank()){if(++silent>=4)end();continue}
                silent=0;heard=q
                val cmd=q.lowercase()
                if(cmd in listOf("stop","end chat","நிறுத்து","போதும்")){end();break}
                val image=capture()?:continue
                val fallback=fast.ifBlank{tr("Please point again","மீண்டும் காட்டுங்கள்")}
                val info=android.app.ActivityManager.MemoryInfo()
                ctx.getSystemService(android.app.ActivityManager::class.java).getMemoryInfo(info)
                val hot=android.os.Build.VERSION.SDK_INT>=29 && ctx.getSystemService(android.os.PowerManager::class.java).currentThermalStatus>=2
                val low=ctx.getSystemService(android.os.BatteryManager::class.java).getIntProperty(android.os.BatteryManager.BATTERY_PROPERTY_CAPACITY) in 1..15
                val reply=when{
                    cmd in listOf("repeat","say again","மீண்டும்") -> answer.ifBlank{fallback}
                    listOf("color","colour","நிறம்","வண்ணம்").any{it in cmd}->tr("Centre: ","நடுவில்: ")+colour(sample(image,.5f,.5f),ta)
                    cmd in listOf("quick look","என்ன தெரிகிறது") -> fallback
                    hot||low||info.lowMemory||info.availMem<1200000000L||!packReady(ctx)->fallback
                    else->{
                        status=tr("Looking…","பார்க்கிறேன்…");busy(true);thinking=true
                        val prompt=livePrompt(if(q.any{it.code in 0xb80..0xbff})"Describe the central object" else q,answer)
                        try{withContext(Dispatchers.Default){cleanAnswer(AskEngine.ask(ctx,image,prompt,0).substringAfter('\n'))}.ifBlank{fallback}}
                        catch(e:CancellationException){throw e}catch(_:Exception){fallback}
                        finally{thinking=false;busy(false)}
                    }
                }
                ensureActive();if(!running)break
                answer=reply;status=tr("Speaking…","பேசுகிறேன்…")
                speak(reply,reply.any{it.code in 0xb80..0xbff});delay(550)
                while(speaking())delay(120)
            }
        }catch(e:CancellationException){throw e}catch(_:Exception){end();status="Check microphone and voice packs"}
    }
}
