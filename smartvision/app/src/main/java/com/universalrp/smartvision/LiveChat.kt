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

@Composable internal fun LiveChat(ctx:MainActivity,ta:Boolean,detect:suspend (Bitmap)->List<OverlayView.Obj>,capture:()->Bitmap?,
    speak:(String,Boolean)->Unit,speaking:()->Boolean,stop:()->Unit,active:(Boolean)->Unit,busy:(Boolean)->Unit){
    fun tr(en:String,tm:String)=if(ta)tm else en
    var running by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }
    var heard by remember { mutableStateOf("") }
    var answer by remember { mutableStateOf("") }
    var thinking by remember { mutableStateOf(false) }
    var paused by remember{mutableStateOf(false)}
    var turn by remember{mutableStateOf(0)}
    var previous by remember{mutableStateOf("")}
    var before by remember{mutableStateOf<Map<String,Int>?>(null)}
    var metric by remember{mutableStateOf("")}
    var wake by remember{mutableStateOf(false)}
    var signature by remember{mutableStateOf("")}
    fun end(){
        previous="";before=null;signature="";paused=false;metric=""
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
    if(!running)TextButton({wake=!wake}){Text(tr("Require ‘Vision’ before questions","முதலில் ‘கண்’ சொல்லவும்")+if(wake)" ✓" else " ○")}
    else androidx.compose.foundation.layout.Row{
        TextButton({paused=!paused;stop();if(thinking)AskEngine.stop();turn++}){Text(if(paused)tr("Resume","தொடர்") else tr("Mute","இடைநிறுத்து"))}
        TextButton({paused=false;stop();if(thinking)AskEngine.stop();turn++}){Text(tr("Interrupt","குறுக்கிடு"))}
    }
    if(metric.isNotEmpty())Text(metric)
    Text(status)
    if(heard.isNotEmpty())Text("› $heard")
    if(answer.isNotEmpty())Text(answer)
    LaunchedEffect(ta){if(running)end()}
    LaunchedEffect(running,turn,paused){
        if(!running)return@LaunchedEffect
        if(paused){status=tr("Microphone paused","மைக் நிறுத்தப்பட்டது");return@LaunchedEffect}
        var silent=0
        try{
            while(running && isActive){
                delay(400)
                if(!ctx.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)){end();break}
                status=tr("Listening…","கேட்கிறேன்…")
                var start=0L
                val q=heardOnce(transcribe(ctx,ta){start=android.os.SystemClock.elapsedRealtime();status=tr("Recognising…","புரிந்துகொள்கிறேன்…")}).trim().trimEnd('.','?','!')
                ensureActive()
                val cmd=q.lowercase()
                if(cmd in listOf("stop","end chat","நிறுத்து","போதும்")){end();break}
                if(cmd in listOf("wait","pause","நில்")){paused=true;break}
                if(!visualQuestion(cmd) || (wake && !cmd.startsWith("vision") && !cmd.startsWith("கண்"))){
                    if(++silent>=4){end();break}
                    status=tr("Waiting for a camera question","கேள்விக்காக காத்திருக்கிறேன்");delay(450);continue
                }
                val asr=android.os.SystemClock.elapsedRealtime()-start
                silent=0;heard=q;answer="";metric="";busy(true)
                status=tr("Looking…","பார்க்கிறேன்…")
                val first=capture()?:break
                delay(190)
                val second=capture()?:break
                val stable=difference(fingerprint(first),fingerprint(second))<2.4
                val image=if(stable && edgeScore(first)>edgeScore(second))first else second
                val fp=fingerprint(image)
                val same=difference(signature,fp)<2.5
                val tip=guidance(image,ta,stable,false)
                var source="Local"
                fun has(vararg words:String)=words.any{it in cmd}
                val reply=when{
                    has("repeat","say again","மீண்டும்")->previous.ifBlank{tr("No previous answer","முந்தைய பதில் இல்லை")}
                    tip.isNotBlank()->tip
                    has("color","colour","நிறம்","வண்ண")->tr("Centre: ","நடுவில்: ")+colour(sample(image,.5f,.5f),ta)
                    has("read","வாசி","படி")-> {
                        source="OCR"
                        val page=withContext(Dispatchers.Default){recognize(ctx,deskew(image),if(ta)"tam" else "eng",if(has("receipt","ரசீது"))6 else 3)}
                        if(page.automatic)page.text.take(260) else tr("Please use Reader for a clearer scan.","தெளிவாகப் படிக்க உரை வாசிப்பைப் பயன்படுத்தவும்.")
                    }
                    else->{
                        val labels=sceneLabels(detect(image))
                        val prior=before
                        before=labels;signature=fp
                        val fallback=narrate(labels,ta)
                        source="Fast Vision"
                        val info=android.app.ActivityManager.MemoryInfo()
                        ctx.getSystemService(android.app.ActivityManager::class.java).getMemoryInfo(info)
                        val hot=android.os.Build.VERSION.SDK_INT>=29 && ctx.getSystemService(android.os.PowerManager::class.java).currentThermalStatus>=2
                        val low=ctx.getSystemService(android.os.BatteryManager::class.java).getIntProperty(android.os.BatteryManager.BATTERY_PROPERTY_CAPACITY) in 1..15
                        when{
                            has("changed","different","மாற்ற","மாறி")->when{
                                prior==null->tr("First view. Ask again after a change.","இது முதல் காட்சி. மாற்றத்திற்குப் பிறகு மீண்டும் கேளுங்கள்.")
                                labels.keys==prior.keys->tr("No clear change in detected objects.","பொருட்களில் தெளிவான மாற்றம் தெரியவில்லை.")
                                else->listOf(labels.keys-prior.keys,prior.keys-labels.keys).mapIndexedNotNull{i,keys->
                                    val nouns=keys.mapNotNull{localized(it,ta)}.take(3).joinToString()
                                    if(nouns.isBlank())null else (if(i==0)tr("New detections: ","புதிதாகத் தெரிவது: ") else tr("No longer detected: ","இப்போது தெரியாதவை: "))+nouns
                                }.joinToString(". ").ifBlank{fallback}
                            }
                            has("அடுப்பு","stove","cooktop") && labels.keys.none{it.contains("stove")||it.contains("cooktop")}->tr("I can't locate the stove confidently.","அடுப்பு எங்கே என்று உறுதியாகத் தெரியவில்லை.")
                            has("quick look","என்ன தெரிகிறது") || ("television" in labels && has("what is that","what is this","இது என்ன"))->fallback
                            hot||low||info.lowMemory||info.availMem<1200000000L||!packReady(ctx)->{source="Fast Vision • "+if(!packReady(ctx))"model missing" else "device limits";fallback}
                            else->{
                                source="SmolVLM";thinking=true
                                val question=if(ta)when{
                                    has("இவை","என்னென்ன")->"Name the visible objects."
                                    has("இடது")->"What is on the left?"
                                    has("வலது")->"What is on the right?"
                                    else->"Name the main object with a short noun phrase."
                                }else cmd.removePrefix("vision")
                                val prompt=livePrompt(question,if(same)previous else "")
                                val raw=try{withContext(Dispatchers.Default){cleanAnswer(AskEngine.ask(ctx,image,prompt,1).substringAfter('\n'))}}
                                catch(e:CancellationException){throw e}catch(_:Exception){""}finally{thinking=false}
                                val noun=canonical(raw.lowercase().trimEnd('.').removePrefix("the ").removePrefix("a ").removePrefix("an "))
                                when{
                                    raw.isBlank()||noun.contains("don't know")||noun.contains("not sure")-> {source="SmolVLM → Fast Vision";fallback}
                                    !ta->raw
                                    localized(noun,true)!=null->tr("", "${localized(noun,true)} போல் தெரிகிறது.")
                                    else->{source="Fast Vision • தமிழ்";fallback}
                                }
                            }
                        }
                    }
                }
                ensureActive();busy(false)
                metric="$source • ASR $asr ms • ${android.os.SystemClock.elapsedRealtime()-start} ms"
                answer=reply;previous=reply;status=tr("Speaking…","பேசுகிறேன்…")
                speak(reply,reply.any{it.code in 0xb80..0xbff});delay(550)
                while(speaking())delay(120)
            }
            if(running && !paused)end()
        }catch(e:CancellationException){throw e}catch(_:Exception){end();status=tr("Check microphone and model packs","மைக் மற்றும் மாதிரிகளைச் சரிபார்க்கவும்")}
        finally{busy(false)}
    }
}
