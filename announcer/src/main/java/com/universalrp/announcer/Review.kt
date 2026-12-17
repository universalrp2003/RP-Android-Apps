package com.universalrp.announcer

import android.content.Context
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONArray
import org.json.JSONObject

// Only completed automatic utterances, never the notification extras.
object Review {
    val revision=MutableStateFlow(0)
    fun store(c:Context)=c.getSharedPreferences("spoken",Context.MODE_PRIVATE)
    @Synchronized fun rows(c:Context):List<JSONObject>{
        val data=JSONArray(store(c).getString("items","[]"))
        val days=listOf(0,1,7,30).getOrElse(c.prefs.getInt("expiry",0)){0}
        val rows=List(data.length()){data.getJSONObject(it)}.filter{days==0 || System.currentTimeMillis()-it.optLong("time")<days*86400000L}
        if(rows.size<data.length())write(c,rows)
        return rows
    }
    @Synchronized fun write(c:Context,items:List<JSONObject>){
        store(c).edit().putString("items",JSONArray(items.take(c.prefs.getInt("limit",30))).toString()).apply()
        revision.value++
    }
    @Synchronized fun complete(c:Context,row:JSONObject){
        if(c.prefs.getBoolean("review",false) && row.getLong("epoch")==store(c).getLong("epoch",0))write(c,listOf(row)+rows(c))
    }
    @Synchronized fun mark(c:Context,id:String,value:String){
        val items=rows(c)
        items.find{it.getString("id")==id}?.put("feedback",value)
        write(c,items)
    }
    @Synchronized fun clear(c:Context){
        store(c).edit().putLong("epoch",store(c).getLong("epoch",0)+1).apply()
        write(c,emptyList())
    }
}
class Completion(val context:Context,val finish:(String,String)->Unit):UtteranceProgressListener(){
    private val pending=java.util.concurrent.ConcurrentHashMap<String,JSONObject>()
    fun register(id:String,app:String,text:String,ta:Boolean){
        if(app.isEmpty() || !context.prefs.getBoolean("review",false) || pending.size>=50)return
        pending[id]=JSONObject().put("id",id).put("app",app).put("text",text).put("ta",ta)
            .put("time",System.currentTimeMillis()).put("epoch",Review.store(context).getLong("epoch",0))
    }
    fun clear()=pending.clear()
    override fun onStart(id:String){state.value="Speaking"}
    override fun onStop(id:String,interrupted:Boolean){finish(id,"Stopped");pending.remove(id)}
    override fun onError(id:String){finish(id,"Speech failed");pending.remove(id)}
    override fun onDone(id:String){finish(id,"Completed");pending.remove(id)?.let{Review.complete(context,it)}}
}

class AnnounceTile:android.service.quicksettings.TileService(){
    override fun onStartListening(){
        qsTile?.apply{
            state=if(prefs.getBoolean("on",false))android.service.quicksettings.Tile.STATE_ACTIVE else android.service.quicksettings.Tile.STATE_INACTIVE
            updateTile()
        }
    }
    override fun onClick(){
        if(isLocked)return
        prefs.edit().putBoolean("on",!prefs.getBoolean("on",false)).apply()
        onStartListening()
    }
}
