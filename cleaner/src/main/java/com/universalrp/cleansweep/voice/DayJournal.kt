package com.universalrp.cleansweep.voice

import android.content.Context
import org.json.JSONObject
import java.io.File
import java.util.concurrent.Executors
import kotlinx.coroutines.flow.MutableStateFlow

/** One line per playback transition, never an audio recording or a prepared-only script. */
internal object DayJournal {
    private const val DAY = 86_400_000L
    private var lastPrune=0L
    private val writer = Executors.newSingleThreadExecutor()
    val revision = MutableStateFlow(0L)
    private fun prefs(c:Context) = c.getSharedPreferences("voice_journal",0)
    fun enabled(c:Context) = prefs(c).getBoolean("enabled",false)
    private fun file(c:Context) = File(c.noBackupFilesDir,"voice-day.jsonl")
    @Synchronized fun configure(c:Context,on:Boolean) {
        prefs(c).edit().putBoolean("enabled",on).apply()
        if(!on) clear(c)
    }
    @Synchronized fun clear(c:Context) {
        writer.execute { file(c).delete(); revision.value++ }
    }
    fun days(c:Context)=prefs(c).getInt("days",1).coerceIn(1,7)
    fun retain(c:Context,n:Int){
        require(n in listOf(1,3,7))
        prefs(c).edit().putInt("days",n).apply()
        writer.execute { read(c);revision.value++ }
    }
    data class Row(val id:String,val time:Long,val kind:String,val text:String,val status:String,
        val original:String,val voice:String,val preparation:Long,val duration:Long,val mark:String="")
    fun rate(c:Context,id:String,mark:String)=append(c,id,"",mark,"rating")
    fun skipped(c:Context,kind:String,reason:String){
        if(enabled(c)) append(c,java.util.UUID.randomUUID().toString(),kind,reason,"skipped")
    }
    @Synchronized fun append(c:Context,id:String,kind:String,text:String,status:String,
        original:String="",voice:String="",preparation:Long=-1,duration:Long=-1) {
        if(!enabled(c)) return
        val now=System.currentTimeMillis()
        writer.execute {
            runCatching {
                val f=file(c)
                synchronized(this) {
                    if(!enabled(c))return@synchronized
                    val line=JSONObject().put("time",now).put("id",id).put("kind",kind).put("text",text).put("status",status)
                    if(status=="started")line.put("original",original).put("voice",voice).put("prep",preparation)
                    if(duration>=0)line.put("duration",duration)
                    f.appendText("$line\n")
                    if(now-lastPrune !in 0..3_600_000L){read(c);lastPrune=now}
                }
                revision.value++
            }
        }
    }
    @Synchronized fun read(c:Context):List<Row> {
        val f=file(c)
        if(!enabled(c)||!f.exists())return emptyList()
        val now=System.currentTimeMillis()
        val cutoff=now-DAY*days(c)
        val rows=linkedMapOf<String,Row>()
        val keep=mutableListOf<String>()
        var prune=false
        f.forEachLine { line ->
            val item=runCatching { JSONObject(line) }.getOrNull()
            if(item!=null && item.optLong("time") in cutoff..now) {
                val id=item.optString("id")
                val status=item.optString("status")
                if(status=="started" || status=="skipped" || id in rows) {
                    keep.add(line)
                    val previous=rows[id]
                    rows[id]=when {
                        previous==null -> Row(id,item.optLong("time"),item.optString("kind"),item.optString("text"),status,
                            item.optString("original"),item.optString("voice"),item.optLong("prep",-1),-1)
                        status=="rating" -> previous.copy(mark=item.optString("text"))
                        else -> previous.copy(status=status,duration=item.optLong("duration",-1))
                    }
                } else prune=true
            } else prune=true
        }
        if(prune)f.writeText(keep.joinToString("") { "$it\n" })
        return rows.values.toList().asReversed()
    }
}
