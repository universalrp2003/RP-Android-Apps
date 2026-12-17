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
    fun rows(c:Context):List<JSONObject>{
        val data=JSONArray(store(c).getString("items","[]"))
        return List(data.length()){data.getJSONObject(it)}
    }
    @Synchronized fun write(c:Context,items:List<JSONObject>){
        store(c).edit().putString("items",JSONArray(items.take(30)).toString()).apply()
        revision.value++
    }
    @Synchronized fun complete(c:Context,row:JSONObject){
        if(c.prefs.getBoolean("review",false) && row.getLong("epoch")==store(c).getLong("epoch",0))write(c,listOf(row)+rows(c))
    }
    @Synchronized fun clear(c:Context){
        store(c).edit().putLong("epoch",store(c).getLong("epoch",0)+1).apply()
        write(c,emptyList())
    }
}
class Completion(val context:Context):UtteranceProgressListener(){
    private val pending=java.util.concurrent.ConcurrentHashMap<String,JSONObject>()
    fun register(id:String,app:String,text:String,ta:Boolean){
        if(app.isEmpty() || !context.prefs.getBoolean("review",false) || pending.size>=50)return
        pending[id]=JSONObject().put("id",id).put("app",app).put("text",text).put("ta",ta)
            .put("time",System.currentTimeMillis()).put("epoch",Review.store(context).getLong("epoch",0))
    }
    fun clear()=pending.clear()
    override fun onStart(id:String){}
    override fun onStop(id:String,interrupted:Boolean){pending.remove(id)}
    override fun onError(id:String){pending.remove(id)}
    override fun onDone(id:String){pending.remove(id)?.let{Review.complete(context,it)}}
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
