package com.universalrp.smartvision

import android.content.Context
import android.widget.Toast
import com.universalrp.smartvision.tts.*
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.runBlocking

internal class Speech(private val context:Context) {
    private val queue=Executors.newSingleThreadExecutor()
    private val ticket=AtomicInteger()
    @Volatile var busy=false
    private var current=""
    @Volatile private var engine:SherpaOnnxTtsEngine?=null
    fun stop(){ ticket.incrementAndGet();engine?.stop();busy=false }
    fun close(){ stop();queue.execute{engine?.release()};queue.shutdown() }
    fun speak(id:String,text:String,rate:Float){
        stop();val token=ticket.get();busy=true
        queue.execute {
            try {
                if(token!=ticket.get()) return@execute
                val pack=requireNotNull(SherpaVoiceCatalog.byId(id))
                if(!SherpaVoiceManager.isInstalled(context,id)) {
                    android.os.Handler(context.mainLooper).post { Toast.makeText(context,"Preparing offline voice…",Toast.LENGTH_SHORT).show() }
                    runBlocking { SherpaVoiceManager.install(context,id).getOrThrow() }
                }
                if(current!=id || engine==null){engine?.release();engine=null;engine=SherpaOnnxTtsEngine.create(context,pack);current=id}
                for(part in text.chunked(220)) {
                    if(token!=ticket.get()) break
                    if(part.isNotBlank()) check(engine!!.speak(part,rate,1f,isCancelled={token!=ticket.get()}))
                }
            }catch(_:Exception){ android.os.Handler(context.mainLooper).post { Toast.makeText(context,"Voice unavailable. Select Android voice or check storage.",Toast.LENGTH_LONG).show() } }
            finally{if(token==ticket.get()) busy=false}
        }
    }
}
