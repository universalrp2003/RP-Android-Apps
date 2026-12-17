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
val connected=MutableStateFlow(false)
class Speaker(private val ctx:Context){
    private var ready=false
    private val tts=TextToSpeech(ctx){ready=it==TextToSpeech.SUCCESS}
    fun say(slot:Int,event:Event):String {
        if(!ready)return "TTS starting • retry"
        val manager=ctx.getSystemService(AudioManager::class.java)
        if(manager.mode!=AudioManager.MODE_NORMAL)return "Audio busy"
        val p=ctx.prefs
        val ta=p.getBoolean("ta",true)
        val language=if(ta)"ta" else "en"
        if(tts.setLanguage(if(ta)Locale.forLanguageTag("ta-IN") else Locale.US)<0)return "Language unavailable"
        val voice=tts.voices?.firstOrNull{it.locale.language==language && !it.isNetworkConnectionRequired && it==tts.voice}
            ?:tts.voices?.firstOrNull{it.locale.language==language && !it.isNetworkConnectionRequired}
            ?:return "Install an offline $language voice"
        if(tts.setVoice(voice)<0)return "Voice unavailable"
        val name=p.getString("alias$slot","").orEmpty().ifBlank{p.getString("name$slot","").orEmpty()}
        val msg=p.getString("custom$slot$event$ta","").orEmpty().ifBlank{if(ta)event.ta else event.en}
        val params=Bundle().apply{putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME,p.getFloat("volume",1f))}
        return if(tts.speak("$name. $msg",TextToSpeech.QUEUE_ADD,params,"$slot$event")==TextToSpeech.SUCCESS)"Queued • ${slot+1} • ${event.en}" else "TTS error"
    }
    fun stop(){tts.stop()}
    fun close(){stop();tts.shutdown()}
}
class Listener:NotificationListenerService(){
    private var voice:Speaker?=null
    private val gate=Gate()
    private val handler=Handler(Looper.getMainLooper())
    private val pending=mutableMapOf<Int,Runnable>()
    private val changes=android.content.SharedPreferences.OnSharedPreferenceChangeListener{_,_->reset()}
    private fun reset(){handler.removeCallbacksAndMessages(null);pending.clear();voice?.stop()}
    override fun onListenerConnected(){connected.value=true;voice?.close();voice=Speaker(this);prefs.registerOnSharedPreferenceChangeListener(changes)}
    override fun onListenerDisconnected(){closeListener()}
    private fun closeListener(){connected.value=false;prefs.unregisterOnSharedPreferenceChangeListener(changes);reset();voice?.close();voice=null}
    override fun onDestroy(){closeListener();super.onDestroy()}
    private fun enabled():Boolean {
        val hour=java.time.LocalTime.now().hour
        return prefs.getBoolean("on",false) && System.currentTimeMillis()>=prefs.getLong("mute",0) && !(prefs.getBoolean("night",false) && (hour>=22||hour<6))
    }
    override fun onNotificationPosted(sbn:StatusBarNotification){
        if(sbn.packageName!=TAPO || !enabled() || System.currentTimeMillis()-sbn.postTime>60000)return
        val n=sbn.notification
        if(n.flags and Notification.FLAG_GROUP_SUMMARY!=0)return
        val fields=listOf(Notification.EXTRA_TITLE,Notification.EXTRA_TEXT,Notification.EXTRA_BIG_TEXT,Notification.EXTRA_SUB_TEXT).mapNotNull{n.extras.getCharSequence(it)?.take(500)?.toString()}
        val event=classify(sbn.packageName,fields)?:run{state.value="Tapo • unrecognised event";return}
        val slot=matchCamera(List(3){prefs.getString("name$it","").orEmpty()},fields)?:run{state.value="${event.en} • check camera name";return}
        if(!prefs.getBoolean("enabled$slot",true)||!prefs.getBoolean("$slot$event",event==Event.PERSON))return
        if(event==Event.PERSON)pending.remove(slot)?.let{handler.removeCallbacks(it)}
        val announce=Runnable{
            if(enabled() && gate.allow(slot,event,SystemClock.elapsedRealtime(),prefs.getInt("delay$slot",30)))state.value=voice?.say(slot,event)?:"Disconnected"
        }
        if(event==Event.LINE){
            if(slot !in pending){pending[slot]=Runnable{pending.remove(slot);announce.run()};handler.postDelayed(pending.getValue(slot),2500)}
        }else announce.run()
    }
}
