package com.universalrp.announcer

import android.content.*
import android.media.*
import android.os.*
import kotlinx.coroutines.flow.MutableStateFlow

val diagnostics=MutableStateFlow(emptyList<String>())
fun Context.report(pkg:String,reason:String){
    state.value=reason
    if(!prefs.getBoolean("diagnostics",false))return
    val label=if(pkg==TAPO)"Tapo" else prefs.getString("label:$pkg",pkg)
    val time=java.time.LocalTime.now().format(java.time.format.DateTimeFormatter.ofPattern("h:mm:ss a",java.util.Locale.US))
    diagnostics.value=(listOf("$time • $label • $reason")+diagnostics.value).take(50)
}
fun Context.profile(pkg:String):Int {
    val global=prefs.getInt("profile",if(prefs.getBoolean("offOnly",true))0 else 1)
    return prefs.getInt("profile:$pkg",-1).takeIf{it in 0..4}?:global
}
fun Context.matchesProfile(pkg:String):Boolean {
    val profile=profile(pkg)
    val devices=if(profile in 2..3)getSystemService(AudioManager::class.java).getDevices(AudioManager.GET_DEVICES_OUTPUTS).map{it.type} else emptyList()
    return profileAllows(profile,getSystemService(PowerManager::class.java).isInteractive,
        devices.any{it==AudioDeviceInfo.TYPE_WIRED_HEADSET || it==AudioDeviceInfo.TYPE_WIRED_HEADPHONES || it==AudioDeviceInfo.TYPE_USB_HEADSET},
        devices.any{it==AudioDeviceInfo.TYPE_BLUETOOTH_A2DP || (Build.VERSION.SDK_INT>=31 && it==AudioDeviceInfo.TYPE_BLE_HEADSET)})
}
internal data class Job(val pkg:String,val priority:Int,val created:Long=SystemClock.elapsedRealtime(),val play:()->String)
internal class Delivery(val ctx:Context,val stop:()->Unit){
    private val queue=mutableListOf<Job>()
    private var active:Job?=null
    private val handler=Handler(Looper.getMainLooper())
    private val timeout=Runnable{interrupt("Speech timeout")}
    fun interrupt(reason:String){
        val job=active?:return
        active=null;handler.removeCallbacks(timeout);stop();ctx.report(job.pkg,reason);pump()
    }
    fun clear(){queue.clear();active=null;handler.removeCallbacks(timeout)}
    fun unplug(){active?.let{if(ctx.prefs.getBoolean("privateRoute",false)||!ctx.matchesProfile(it.pkg))interrupt("Audio disconnected")}}
    fun add(job:Job){
        queue.add(job);queue.sortByDescending{it.priority}
        if(queue.size>20)ctx.report(queue.removeAt(queue.lastIndex).pkg,"Queue full")
        if(job.priority==3 && (active?.priority?:3)<3)interrupt("Interrupted by urgent alert") else pump()
    }
    fun finished(result:String){
        val job=active?:return
        if(result=="Completed") {
            val stats=ctx.getSharedPreferences("daily",0)
            val day=java.time.LocalDate.now().toString()
            val count=if(stats.getString("day",null)==day)stats.getInt("total",0) else 0
            stats.edit().putString("day",day).putInt("total",count+1).apply()
            ctx.refreshMonitor()
        }
        handler.removeCallbacks(timeout);active=null;ctx.report(job.pkg,result);pump()
    }
    private fun pump(){
        while(active==null && queue.isNotEmpty()){
            val job=queue.removeAt(0)
            if(SystemClock.elapsedRealtime()-job.created>60000){ctx.report(job.pkg,"Expired");continue}
            active=job
            val result=job.play()
            if(result=="Queued for speech"){handler.postDelayed(timeout,300000);return}
            active=null;ctx.report(job.pkg,result)
        }
    }
}

internal val speechAudio=AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
internal fun AudioManager.privateRoute():Boolean {
    if(Build.VERSION.SDK_INT<33){
        // Android 12 and below cannot query routes per audio attributes: fall back to
        // connected wired/USB/Bluetooth output devices so the headset switch never
        // silently blocks all speech.
        val headsetTypes=mutableSetOf(AudioDeviceInfo.TYPE_WIRED_HEADSET,AudioDeviceInfo.TYPE_WIRED_HEADPHONES,AudioDeviceInfo.TYPE_USB_HEADSET,AudioDeviceInfo.TYPE_BLUETOOTH_A2DP)
        if(Build.VERSION.SDK_INT>=31)headsetTypes+=AudioDeviceInfo.TYPE_BLE_HEADSET
        return runCatching{getDevices(AudioManager.GET_DEVICES_OUTPUTS).any{it.type in headsetTypes}}.getOrDefault(false)
    }
    return runCatching {
        val routes=getAudioDevicesForAttributes(speechAudio)
        routes.isNotEmpty() && routes.all{it.type in setOf(AudioDeviceInfo.TYPE_WIRED_HEADSET,AudioDeviceInfo.TYPE_WIRED_HEADPHONES,AudioDeviceInfo.TYPE_USB_HEADSET,AudioDeviceInfo.TYPE_BLE_HEADSET,AudioDeviceInfo.TYPE_BLUETOOTH_A2DP)}
    }.getOrDefault(false)
}
