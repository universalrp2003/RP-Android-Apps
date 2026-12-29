package com.universalrp.announcer

import android.app.Notification
import android.content.Context
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.*
import android.service.notification.*
import android.speech.tts.TextToSpeech
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow

val Context.prefs get()=getSharedPreferences("rules",Context.MODE_PRIVATE)
val state=MutableStateFlow("—")
val found=MutableStateFlow("")
val connected=MutableStateFlow(false)
class Speaker(private val ctx:Context,private val result:((String)->Unit)?=null){
    private var ready=false
    private val tts=TextToSpeech(ctx){ready=it==TextToSpeech.SUCCESS}
    private var current=""
    private val main=Handler(Looper.getMainLooper())
    private var focusRequest:AudioFocusRequest?=null
    private fun requestFocus(manager:AudioManager){
        if(Build.VERSION.SDK_INT>=26){
            abandonFocus(manager)
            val request=AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                .setAudioAttributes(speechAudio)
                .setOnAudioFocusChangeListener{ }
                .build()
            focusRequest=request
            manager.requestAudioFocus(request)
        }
    }
    private fun abandonFocus(manager:AudioManager?=null){
        val request=focusRequest?:return
        focusRequest=null
        if(Build.VERSION.SDK_INT>=26)runCatching{(manager?:ctx.getSystemService(AudioManager::class.java))?.abandonAudioFocusRequest(request)}
    }
    private val completion=Completion(ctx.applicationContext){id,status->main.post{
        if(current==id){current="";abandonFocus();result?.invoke(status)?:run{state.value=status}}
    }}
    init{tts.setOnUtteranceProgressListener(completion)}
    fun say(slot:Int,event:Event,automatic:Boolean=false):String {
        val p=ctx.prefs
        val ta=p.getBoolean("speech",true)
        val name=p.getString("alias$slot","").orEmpty().ifBlank{p.getString("name$slot","").orEmpty()}
        val msg=p.getString("custom$slot$event$ta","").orEmpty().ifBlank{if(ta)event.ta else event.en}
        val text=if(ta && event==Event.PERSON && msg==event.ta && name=="வீடு")"வீட்டில் ஒருவர் தென்படுகிறார்" else "$name. $msg"
        return speak(text,ta,if(automatic)TAPO else "")
    }
    fun speak(text:String,ta:Boolean,app:String=""):String {
        if(!ready)return "TTS starting • retry"
        val manager=ctx.getSystemService(AudioManager::class.java)
        if(manager.mode!=AudioManager.MODE_NORMAL)return "Audio busy"
        val p=ctx.prefs
        if(p.getBoolean("privateRoute",false) && (!manager.privateRoute() || tts.setAudioAttributes(speechAudio)<0))return "No confirmed headset route"
        val language=if(ta)"ta" else "en"
        if(tts.setLanguage(if(ta)Locale.forLanguageTag("ta-IN") else Locale.US)<0)return "Language unavailable"
        val voice=tts.voices?.firstOrNull{it.locale.language==language && !it.isNetworkConnectionRequired && it==tts.voice}
            ?:tts.voices?.firstOrNull{it.locale.language==language && !it.isNetworkConnectionRequired}
            ?:return "Install an offline $language voice"
        if(tts.setVoice(voice)<0)return "Voice unavailable"
        val params=Bundle().apply{putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME,p.getFloat("volume",1f))}
        val id=java.util.UUID.randomUUID().toString()
        current=id
        completion.register(id,app,text,ta)
        // Duck other audio (music/podcasts) transiently while speaking; released on completion/stop.
        requestFocus(manager)
        if(tts.speak(text,TextToSpeech.QUEUE_ADD,params,id)==TextToSpeech.SUCCESS)return "Queued for speech"
        completion.onError(id);return "TTS error"
    }
    fun voiceStatus():String {
        if (!ready) return "TTS not ready / தயாரில்லை"
        val languages = tts.voices.orEmpty().filterNot { it.isNetworkConnectionRequired }.map { it.locale.language }
        return listOf("ta", "en").joinToString(" • ") { "$it: " + if(it in languages) "✓" else "—" }
    }
    fun stop(){current="";completion.clear();abandonFocus();tts.stop()}
    fun close(){stop();tts.shutdown()}
}
class Listener:NotificationListenerService(){
    private var voice:Speaker?=null
    private val delivery=Delivery(this){voice?.stop()}
    private val screen=object:android.content.BroadcastReceiver(){
        override fun onReceive(context:Context,intent:android.content.Intent){
            val option=prefs.getInt("stopWhen",0)
            if((option==1 && intent.action==android.content.Intent.ACTION_SCREEN_ON) || (option==2 && intent.action==android.content.Intent.ACTION_USER_PRESENT))delivery.interrupt("Stopped by screen change")
        }
    }
    private val audio=object:android.media.AudioDeviceCallback(){
        override fun onAudioDevicesRemoved(removed:Array<out android.media.AudioDeviceInfo>){delivery.unplug()}
    }
    override fun onCreate(){
        super.onCreate()
        androidx.core.content.ContextCompat.registerReceiver(this,screen,android.content.IntentFilter(android.content.Intent.ACTION_SCREEN_ON).apply{addAction(android.content.Intent.ACTION_USER_PRESENT)},androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED)
        getSystemService(AudioManager::class.java).registerAudioDeviceCallback(audio,handler)
    }
    private val recent=mutableMapOf<String,Pair<Int,Long>>()
    private var gate=Gate()
    private val bursts=mutableMapOf<Pair<String,String>,Burst>()
    private val photos=mutableMapOf<String,Runnable>()
    private val handler=Handler(Looper.getMainLooper())
    private val pending=mutableMapOf<Int,Runnable>()
    private val changes=android.content.SharedPreferences.OnSharedPreferenceChangeListener{_,key->
        // UI/display-only toggles must not cut active speech or wipe camera cooldowns (gate/bursts).
        if(key?.substringBefore(":") !in setOf("ta","panel","diagnostics","review","expiry","limit"))reset()
    }
    private fun reset(){delivery.clear();if(!prefs.getBoolean("diagnostics",false))diagnostics.value=emptyList();handler.removeCallbacksAndMessages(null);pending.clear();photos.clear();bursts.clear();gate=Gate();voice?.stop()}
    override fun onListenerConnected(){connected.value=true;refreshMonitor();state.value="Connected";voice?.close();delivery.clear();voice=Speaker(this){delivery.finished(it)};prefs.registerOnSharedPreferenceChangeListener(changes)}
    override fun onListenerDisconnected(){closeListener();state.value="Disconnected • reopen to retry"
        runCatching{NotificationListenerService.requestRebind(android.content.ComponentName(this,Listener::class.java))}}
    private fun closeListener(){connected.value=false;refreshMonitor();prefs.unregisterOnSharedPreferenceChangeListener(changes);reset();voice?.close();voice=null}
    override fun onDestroy(){val lost=connected.value;unregisterReceiver(screen);getSystemService(AudioManager::class.java).unregisterAudioDeviceCallback(audio);closeListener();if(lost)runCatching{NotificationListenerService.requestRebind(android.content.ComponentName(this,Listener::class.java))};super.onDestroy()}
    private fun interactive()=getSystemService(PowerManager::class.java).isInteractive
    private fun effective(pkg:String)=screenMode(prefs.getInt("mode:$pkg",0),interactive(),
        getSystemService(android.app.KeyguardManager::class.java).isDeviceLocked,
        false,prefs.getBoolean("normalOff:$pkg",false),prefs.getBoolean("locked:$pkg",false))
    private fun enabled(pkg:String,nightPass:Boolean=false):Boolean {
        if(!prefs.getBoolean("on",false)||!prefs.getBoolean("allow:$pkg",false))return false
        val hour=java.time.LocalTime.now().hour
        val reason=when {
            !sceneOK(pkg)->"Profile"
            !matchesProfile(pkg)->"Screen or audio profile"
            System.currentTimeMillis()<prefs.getLong("mute",0)->"Muted"
            !nightPass && prefs.getBoolean("night",false) && quiet(hour,prefs.getInt("start",22),prefs.getInt("end",6))->"Quiet hours"
            getSystemService(android.app.NotificationManager::class.java).currentInterruptionFilter!=android.app.NotificationManager.INTERRUPTION_FILTER_ALL->"Do not disturb"
            else->return true
        }
        report(pkg,"Skipped • $reason");return false
    }
    override fun onNotificationPosted(sbn:StatusBarNotification){
        val pkg=sbn.packageName
        if(!prefs.getBoolean("allow:$pkg",false)||!prefs.getBoolean("on",false)||System.currentTimeMillis()-sbn.postTime>60000)return
        val n=sbn.notification
        if(n.flags and Notification.FLAG_GROUP_SUMMARY!=0)return
        if (pkg==Learn.target && isCamera(pkg) && pkg!=TAPO && n.flags and Notification.FLAG_ONGOING_EVENT==0) {
            Learn.capture(n.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty(),
                n.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty())
            return
        }
        if(!sceneOK(pkg))return
        if(getSystemService(android.app.NotificationManager::class.java).currentInterruptionFilter!=android.app.NotificationManager.INTERRUPTION_FILTER_ALL)return
        if(pkg!=TAPO && n.flags and Notification.FLAG_ONGOING_EVENT!=0)return
        if(pkg != TAPO && prefs.getBoolean("cameraOnly:$pkg", false)) {
            if (!enabled(pkg)) return
            val title = n.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
            val body = n.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
            val rules = prefs.getString("cameraRules:$pkg", "").orEmpty()
            val phrase = cameraPhrase(rules, title, body) ?: run {
                report(pkg, "No exact camera rule")
                return
            }
            fun safeToSpeak() = !getSystemService(android.app.KeyguardManager::class.java).isDeviceLocked ||
                (!interactive() && prefs.getBoolean("cameraLocked:$pkg", false))
            if (!safeToSpeak()) { report(pkg, "Skipped • camera locked"); return }
            val now = SystemClock.elapsedRealtime()
            val hash = phrase.hashCode()
            if (recent[pkg]?.let { it.first == hash && now - it.second < 15000 } == true) return
            recent[pkg] = hash to now
            delivery.add(Job(pkg, prefs.getInt("priority:$pkg", 1)) {
                if (!enabled(pkg) || !safeToSpeak() || !prefs.getBoolean("cameraOnly:$pkg", false) ||
                    rules != prefs.getString("cameraRules:$pkg", "")) "Skipped • settings changed"
                else voice?.speak(phrase, prefs.getBoolean("speech", true), pkg) ?: "Disconnected"
            })
            return
        }
        val counts=getSharedPreferences("nightCount",0)
        val night=prefs.getBoolean("night",false) && prefs.getBoolean("summary",false)
        if(night && pkg!=TAPO && quiet(java.time.LocalTime.now().hour,prefs.getInt("start",22),prefs.getInt("end",6))){
            val now=System.currentTimeMillis()
            val total=if(now-counts.getLong("last",0)<86400000L)counts.getInt("n",0) else 0
            counts.edit().putInt("n",total+1).putLong("last",now).apply();return
        }
        if(!enabled(pkg,pkg==TAPO))return
        if(pkg!=TAPO){
            if(n.flags and Notification.FLAG_ONGOING_EVENT!=0)return
            val base=effective(pkg)?:run{report(pkg,"Skipped • locked");return}
            val title=n.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
            val body=(n.extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?:n.extras.getCharSequence(Notification.EXTRA_TEXT))?.toString().orEmpty()
            val label=prefs.getString("label:$pkg",pkg)?:pkg
            val style=runCatching{androidx.core.app.NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(n)}.getOrNull()
            if(android.os.Build.VERSION.SDK_INT>=28 && style?.isGroupConversation==true && prefs.getBoolean("groups:$pkg",false))return
            val last=style?.messages?.lastOrNull()
            val source=last?.text?.toString()?:body
            val whatsapp=pkg=="com.whatsapp" || pkg=="com.whatsapp.w4b"
            if(whatsapp && (sendingStatus(title) || ((title.isBlank() || title==label) && sendingStatus(source)))){
                report(pkg,"Skipped • outgoing transfer");return
            }
            val ta=prefs.getBoolean("speech",true)
            val app=if(ta)prefs.getString("pronounce:$pkg","").orEmpty().ifBlank{label} else label
            val group=style?.isGroupConversation==true
            val identity=if(group)style?.conversationTitle?.toString().orEmpty().ifBlank{title} else title
            val family=prefs.getBoolean("family:$pkg",false)
            val policy=if(family)replacement(prefs.getString("people:$pkg","").orEmpty(),identity,true)?.lowercase() else null
            if(policy=="silent" || (family && group && policy==null))return
            val mode=when{
                !family || base==0->base
                policy=="full" || policy=="urgent"->base
                policy=="short"->minOf(base,2)
                policy=="title"->1
                else->0
            }
            val aliases=prefs.getString("names:$pkg","").orEmpty()
            val sender=if(family && group)last?.person?.name?.toString()?:title else replacement(aliases,title,true)?:if(title.equals(prefs.getString("sender:$pkg",""),true))prefs.getString("alias:$pkg","").orEmpty().ifBlank{title} else title
            val media=if(mode==2 || mode==4)smartMedia(source,ta) else null
            val content=media?:source
            val taught=replacement(prefs.getString("rules:$pkg","").orEmpty(),"$title $source")
            val heading=if(prefs.getBoolean("hide:$pkg",false) && sender.isNotBlank())"" else app
            val keyword=prefs.getString("word:$pkg","").orEmpty()
            val phrase=prefs.getString("phrase:$pkg","").orEmpty()
            val msg=when {
                mode==0 || sensitive.containsMatchIn("$title $source $sender")->app
                mode>=2 && taught!=null->taught
                mode>=2 && keyword.isNotBlank() && phrase.isNotBlank() && "$sender $content".contains(keyword,true)->phrase
                ta && media!=null->listOf(heading,naturalMedia(sender,media)).filter{it.isNotBlank()}.joinToString(". ")
                else->announcement(heading,sender,content,mode)
            }
            val now=SystemClock.elapsedRealtime()
            val hash=31*msg.hashCode()+(last?.timestamp?.hashCode()?:0)
            if(recent[pkg]?.let{it.first==hash && now-it.second<15000}==true){report(pkg,"Duplicate skipped");return}
            fun deliver(output:String=msg){
                recent[pkg]=hash to SystemClock.elapsedRealtime()
                val total=counts.getInt("n",0)
                val summary=if(night && total>0 && System.currentTimeMillis()-counts.getLong("last",0)<86400000L){
                    if(ta)"அமைதி நேரத்தில் $total அறிவிப்புகள். " else "$total quiet hours notifications. "
                }else ""
                val priority=if(policy=="urgent")3 else if(n.category=="missed_call")2 else prefs.getInt("priority:$pkg",1)
                delivery.add(Job(pkg,priority){
                    if(!enabled(pkg)||effective(pkg)!=base)"Skipped • settings changed" else voice?.speak((summary+output).take(3900),ta,pkg)?.also{if(it=="Queued for speech" && total>0)counts.edit().clear().apply()}?:"Disconnected"
                })
            }
            if(whatsapp && mode>=2 && prefs.getBoolean("bundle:$pkg",false) && policy!="urgent" &&
                taught==null && keyword.isBlank() && title.isNotBlank() && sender.isNotBlank() && msg!=app && !group){
                val key=pkg to title
                val existing=bursts[key]
                if(existing!=null){existing.add(last?.timestamp?:sbn.postTime,source);return}
                if(bursts.size>=24)return
                val burst=Burst()
                burst.add(last?.timestamp?:sbn.postTime,source)
                bursts[key]=burst
                handler.postDelayed({
                    bursts.remove(key)
                    if(enabled(pkg) && effective(pkg)==base) deliver(if(burst.count==1)msg else burst.summary(listOf(heading,sender).filter{it.isNotBlank()}.joinToString(". "),ta))
                },4000)
            }else if(whatsapp && mode>=2 && photoUpdate(source)){
                val key=sbn.key+":"+title.hashCode()
                photos.remove(key)?.let{handler.removeCallbacks(it)}
                val task=Runnable{
                    photos.remove(key)
                    if(enabled(pkg) && effective(pkg)==base &&
                        getSystemService(android.app.NotificationManager::class.java).currentInterruptionFilter==android.app.NotificationManager.INTERRUPTION_FILTER_ALL)deliver()
                }
                photos[key]=task
                handler.postDelayed(task,2200)
            }else deliver()
            return
        }
        val fields=listOf(Notification.EXTRA_TITLE,Notification.EXTRA_TEXT,Notification.EXTRA_BIG_TEXT,Notification.EXTRA_SUB_TEXT).mapNotNull{n.extras.getCharSequence(it)?.take(500)?.toString()}
        val event=classify(sbn.packageName,fields)
        if(event==null){
            if(prefs.getBoolean("tapoHealth",false) && enabled(pkg)){
                val kind=fields.mapNotNull {signal(it)}.distinct().singleOrNull()
                val index=matchCamera(List(prefs.getInt("count",3)){prefs.getString("name$it","").orEmpty()},fields)
                if(kind!=null && kind.ordinal>=Signal.OFFLINE.ordinal && index!=null && prefs.getBoolean("enabled$index",true)){
                    val ta=prefs.getBoolean("speech",true)
                    val name=prefs.getString("alias$index","").orEmpty().ifBlank{prefs.getString("name$index","").orEmpty()}
                    val line="$name. ${if(ta)kind.ta else kind.en}"
                    delivery.add(Job(pkg,prefs.getInt("priority:$pkg",2)){
                        if(enabled(pkg)) voice?.speak(line,ta,pkg)?:"Disconnected" else "Skipped"
                    });return
                }
            }
            state.value="Tapo • unrecognised event";return
        }
        val slot=matchCamera(List(prefs.getInt("count",3)){prefs.getString("name$it","").orEmpty()},fields)?:run{found.value=discovered(fields).orEmpty();state.value="${event.en} • check camera name";return}
        if(!prefs.getBoolean("enabled$slot",true)||!prefs.getBoolean("$slot$event",event==Event.PERSON))return
        val pass=prefs.getBoolean("nightPass$slot$event",false)
        if(!enabled(pkg,pass))return
        if(event==Event.PERSON)pending.remove(slot)?.let{handler.removeCallbacks(it)}
        val announce=Runnable{
            if(enabled(pkg,pass) && gate.allow(slot,event,SystemClock.elapsedRealtime(),prefs.getInt("delay$slot",30))){
                delivery.add(Job(pkg,prefs.getInt("priority:$pkg",2)){
                    if(!enabled(pkg,pass))"Skipped • settings changed" else voice?.say(slot,event,true)?:"Disconnected"
                })
            }else report(pkg,"Skipped • camera cooldown or settings")
        }
        if(event==Event.LINE){
            if(slot !in pending){pending[slot]=Runnable{pending.remove(slot);announce.run()};handler.postDelayed(pending.getValue(slot),2500)}
        }else announce.run()
    }
}

class UpdateReceiver:android.content.BroadcastReceiver(){
    override fun onReceive(context:Context,intent:android.content.Intent){
        if(intent.action!=android.content.Intent.ACTION_MY_PACKAGE_REPLACED)return
        context.ensureRecovery()
        val result=goAsync()
        val app=context.applicationContext
        val handler=Handler(Looper.getMainLooper())
        val component=android.content.ComponentName(app,Listener::class.java)
        fun retry(){
            if(connected.value)return
            runCatching{
                if(Build.VERSION.SDK_INT>=27 && !app.getSystemService(android.app.NotificationManager::class.java).isNotificationListenerAccessGranted(component))return
                NotificationListenerService.requestRebind(component)
            }
        }
        retry()
        handler.postDelayed({retry()},1800)
        handler.postDelayed({try{retry()}finally{result.finish()}},5200)
    }
}
