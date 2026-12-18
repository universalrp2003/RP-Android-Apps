package com.universalrp.cleansweep.voice

import android.content.Context
import org.json.JSONObject
import java.io.File
import java.util.concurrent.Executors
import kotlinx.coroutines.flow.MutableStateFlow

/** One line per playback transition, never an audio recording or a prepared-only script. */
internal object DayJournal {
    private const val DAY = 86_400_000L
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
    data class Row(val time:Long,val kind:String,val text:String,val status:String)
    @Synchronized fun append(c:Context,id:String,kind:String,text:String,status:String) {
        if(!enabled(c)) return
        val now=System.currentTimeMillis()
        writer.execute {
            runCatching {
                val f=file(c)
                synchronized(this) {
                    if(!enabled(c))return@synchronized
                    val line=JSONObject().put("time",now).put("id",id).put("kind",kind).put("text",text).put("status",status)
                    f.appendText("$line\n")
                    if(status=="started") read(c)
                }
                revision.value++
            }
        }
    }
    @Synchronized fun read(c:Context):List<Row> {
        val f=file(c)
        if(!enabled(c)||!f.exists())return emptyList()
        val now=System.currentTimeMillis()
        val rows=linkedMapOf<String,Row>()
        val keep=mutableListOf<String>()
        var prune=false
        f.forEachLine { line ->
            val item=runCatching { JSONObject(line) }.getOrNull()
            if(item!=null && item.optLong("time") in (now-DAY)..now) {
                val id=item.optString("id")
                if(item.optString("status")=="started" || id in rows) {
                    keep.add(line)
                    rows[id]=Row(item.optLong("time"),item.optString("kind"),item.optString("text"),item.optString("status"))
                } else prune=true
            } else prune=true
        }
        if(prune)f.writeText(keep.joinToString("") { "$it\n" })
        return rows.values.toList().asReversed()
    }
}
