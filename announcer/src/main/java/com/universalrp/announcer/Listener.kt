package com.universalrp.announcer

import android.app.Notification
import android.content.Context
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
class Speaker(private val ctx:Context){
    private var ready=false
    private val tts=TextToSpeech(ctx){ready=it==TextToSpeech.SUCCESS}
    private val completion=Completion(ctx.applicationContext)
    init{tts.setOnUtteranceProgressListener(completion)}
    fun say(slot:Int,event:Event,automatic:Boolean=false):String {
        val p=ctx.prefs
        val ta=p.getBoolean("speech",true)
        val name=p.getString("alias$slot","").orEmpty().ifBlank{p.getString("name$slot","").orEmpty()}
        val msg=p.getString("custom$slot$event$ta","").orEmpty().ifBlank{if(ta)event.ta else event.en}
        return speak("$name. $msg",ta,if(automatic)TAPO else "")
    }
    fun speak(text:String,ta:Boolean,app:String=""):String {
        if(!ready)return "TTS starting • retry"
        val manager=ctx.getSystemService(AudioManager::class.java)
        if(manager.mode!=AudioManager.MODE_NORMAL)return "Audio busy"
        val p=ctx.prefs
        val language=if(ta)"ta" else "en"
        if(tts.setLanguage(if(ta)Locale.forLanguageTag("ta-IN") else Locale.US)<0)return "Language unavailable"
        val voice=tts.voices?.firstOrNull{it.locale.language==language && !it.isNetworkConnectionRequired && it==tts.voice}
            ?:tts.voices?.firstOrNull{it.locale.language==language && !it.isNetworkConnectionRequired}
            ?:return "Install an offline $language voice"
        if(tts.setVoice(voice)<0)return "Voice unavailable"
        val params=Bundle().apply{putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME,p.getFloat("volume",1f))}
        val id=java.util.UUID.randomUUID().toString()
        completion.register(id,app,text,ta)
        if(tts.speak(text,TextToSpeech.QUEUE_ADD,params,id)==TextToSpeech.SUCCESS)return "Queued for speech"
        completion.onError(id);return "TTS error"
    }
    fun stop(){completion.clear();tts.stop()}
    fun close(){stop();tts.shutdown()}
}
class Listener:NotificationListenerService(){
    private var voice:Speaker?=null
    private val recent=mutableMapOf<String,Pair<Int,Long>>()
    private var gate=Gate()
    private val photos=mutableMapOf<String,Runnable>()
    private val handler=Handler(Looper.getMainLooper())
    private val pending=mutableMapOf<Int,Runnable>()
    private val changes=android.content.SharedPreferences.OnSharedPreferenceChangeListener{_,_->reset()}
    private fun reset(){handler.removeCallbacksAndMessages(null);pending.clear();photos.clear();gate=Gate();voice?.stop()}
    override fun onListenerConnected(){connected.value=true;state.value="Connected";voice?.close();voice=Speaker(this);prefs.registerOnSharedPreferenceChangeListener(changes)}
    override fun onListenerDisconnected(){closeListener();state.value="Disconnected • reopen to retry"
        runCatching{NotificationListenerService.requestRebind(android.content.ComponentName(this,Listener::class.java))}}
    private fun closeListener(){connected.value=false;prefs.unregisterOnSharedPreferenceChangeListener(changes);reset();voice?.close();voice=null}
    override fun onDestroy(){closeListener();super.onDestroy()}
    private fun interactive()=getSystemService(PowerManager::class.java).isInteractive
    private fun effective(pkg:String)=screenMode(prefs.getInt("mode:$pkg",0),interactive(),
        getSystemService(android.app.KeyguardManager::class.java).isDeviceLocked,
        prefs.getBoolean("offOnly",true),prefs.getBoolean("normalOff:$pkg",false),prefs.getBoolean("locked:$pkg",false))
    private fun enabled():Boolean {
        if(prefs.getBoolean("offOnly",true) && interactive()){state.value="Skipped • screen on";return false}
        val hour=java.time.LocalTime.now().hour
        return prefs.getBoolean("on",false) && System.currentTimeMillis()>=prefs.getLong("mute",0) && !(prefs.getBoolean("night",false) && quiet(hour,prefs.getInt("start",22),prefs.getInt("end",6)))
    }
    override fun onNotificationPosted(sbn:StatusBarNotification){
        val pkg=sbn.packageName
        if(!prefs.getBoolean("allow:$pkg",false) || !enabled() || System.currentTimeMillis()-sbn.postTime>60000)return
        val n=sbn.notification
        if(n.flags and Notification.FLAG_GROUP_SUMMARY!=0)return
        if(getSystemService(android.app.NotificationManager::class.java).currentInterruptionFilter!=android.app.NotificationManager.INTERRUPTION_FILTER_ALL)return
        if(pkg!=TAPO){
            if(n.flags and Notification.FLAG_ONGOING_EVENT!=0)return
            val mode=effective(pkg)?:run{state.value="Skipped • screen or lock settings";return}
            val title=n.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
            val body=(n.extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?:n.extras.getCharSequence(Notification.EXTRA_TEXT))?.toString().orEmpty()
            val app=prefs.getString("label:$pkg",pkg)?:pkg
            val style=runCatching{androidx.core.app.NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(n)}.getOrNull()
            if(android.os.Build.VERSION.SDK_INT>=28 && style?.isGroupConversation==true && prefs.getBoolean("groups:$pkg",false))return
            val last=style?.messages?.lastOrNull()
            val source=last?.text?.toString()?:body
            val whatsapp=pkg=="com.whatsapp" || pkg=="com.whatsapp.w4b"
            if(whatsapp && (sendingStatus(title) || ((title.isBlank() || title==app) && sendingStatus(source)))){
                state.value="Skipped • outgoing transfer";return
            }
            val ta=prefs.getBoolean("speech",true)
            val aliases=prefs.getString("names:$pkg","").orEmpty()
            val sender=replacement(aliases,title,true)?:if(title.equals(prefs.getString("sender:$pkg",""),true))prefs.getString("alias:$pkg","").orEmpty().ifBlank{title} else title
            val content=if(mode==2 || mode==4)smartMedia(source,ta)?:source else source
            val taught=replacement(prefs.getString("rules:$pkg","").orEmpty(),"$title $source")
            val msg=if(mode==0 || sensitive.containsMatchIn("$title $source"))app else if(mode>=2 && taught!=null)taught else announcement(app,sender,content,mode,prefs.getString("word:$pkg","").orEmpty(),prefs.getString("phrase:$pkg","").orEmpty())
            val now=SystemClock.elapsedRealtime()
            val hash=31*msg.hashCode()+(last?.timestamp?.hashCode()?:0)
            if(recent[pkg]?.let{it.first==hash && now-it.second<15000}==true){state.value="Duplicate skipped";return}
            fun deliver(){
                state.value=voice?.speak(msg.take(3900),ta,pkg)?:"Disconnected"
                if(state.value=="Queued for speech")recent[pkg]=hash to SystemClock.elapsedRealtime()
            }
            if(whatsapp && mode>=2 && photoUpdate(source)){
                val key=sbn.key+":"+title.hashCode()
                photos.remove(key)?.let{handler.removeCallbacks(it)}
                val task=Runnable{
                    photos.remove(key)
                    if(enabled() && effective(pkg)==mode &&
                        getSystemService(android.app.NotificationManager::class.java).currentInterruptionFilter==android.app.NotificationManager.INTERRUPTION_FILTER_ALL)deliver()
                }
                photos[key]=task
                handler.postDelayed(task,2200)
            }else deliver()
            return
        }
        val fields=listOf(Notification.EXTRA_TITLE,Notification.EXTRA_TEXT,Notification.EXTRA_BIG_TEXT,Notification.EXTRA_SUB_TEXT).mapNotNull{n.extras.getCharSequence(it)?.take(500)?.toString()}
        val event=classify(sbn.packageName,fields)?:run{state.value="Tapo • unrecognised event";return}
        val slot=matchCamera(List(prefs.getInt("count",3)){prefs.getString("name$it","").orEmpty()},fields)?:run{found.value=discovered(fields).orEmpty();state.value="${event.en} • check camera name";return}
        if(!prefs.getBoolean("enabled$slot",true)||!prefs.getBoolean("$slot$event",event==Event.PERSON))return
        if(event==Event.PERSON)pending.remove(slot)?.let{handler.removeCallbacks(it)}
        val announce=Runnable{
            if(enabled() && gate.allow(slot,event,SystemClock.elapsedRealtime(),prefs.getInt("delay$slot",30)))state.value=voice?.say(slot,event,true)?:"Disconnected"
        }
        if(event==Event.LINE){
            if(slot !in pending){pending[slot]=Runnable{pending.remove(slot);announce.run()};handler.postDelayed(pending.getValue(slot),2500)}
        }else announce.run()
    }
}

class UpdateReceiver:android.content.BroadcastReceiver(){
    override fun onReceive(context:Context,intent:android.content.Intent){
        if(intent.action!=android.content.Intent.ACTION_MY_PACKAGE_REPLACED)return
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
