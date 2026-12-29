package com.universalrp.speechengine

import android.content.ComponentCallbacks2
import android.content.Intent
import android.content.pm.PackageManager
import android.media.*
import android.os.*
import com.k2fsa.sherpa.onnx.*
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import kotlin.math.abs

/** One foreground keyboard binding owns one recording. No audio crosses processes. */
class InlineService : android.app.Service() {
    // The IME unbinds after every phrase. Keep only model weights across bindings;
    // the serialized worker owns all native access including expiry and release.
    private companion object {
        val worker = Executors.newSingleThreadScheduledExecutor()
        // Serializes live partial snapshots; the final decode runs on the same serialized
        // worker below. The recognizer itself lives in the shared RecognizerCache.
        val partialWorker = Executors.newSingleThreadExecutor { r -> Thread(r, "RpSpeechPartial") }
    }
    @Volatile private var session=0
    @Volatile private var stop=false
    @Volatile private var latestSnapshot: FloatArray? = null
    private val endpoint=Messenger(object:Handler(Looper.getMainLooper()) {
        override fun handleMessage(msg:Message) {
            val keyboard="com.universalrp.tamilkeyboard.experimental"
            if(packageManager.getPackagesForUid(msg.sendingUid)?.contains(keyboard)!=true ||
                packageManager.checkSignatures(packageName,keyboard)!=PackageManager.SIGNATURE_MATCH) return
            when(msg.what) {
                1 -> start(msg.replyTo ?: return,if(msg.arg1==1) "ta" else "en")
                2 -> stop=true
                3 -> session++
            }
        }
    })
    override fun onBind(intent:Intent)=endpoint.binder
    override fun onUnbind(intent:Intent):Boolean { session++;return false }
    override fun onDestroy(){session++;super.onDestroy()}

    override fun onTrimMemory(level:Int) {
        super.onTrimMemory(level)
        // Only genuine memory pressure unloads the model; minor trim signals keep it warm.
        if(level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) {
            worker.execute { RecognizerCache.release() }
        }
    }

    // Live partial snapshots and the final decode share the one cached engine.
    private fun decodeWithEngine(lang:String, audio:FloatArray): String =
        RecognizerCache.decode(applicationContext.assets, lang, audio).text

    private fun start(client:Messenger,lang:String) {
        val id=++session
        stop=false
        worker.execute {
            fun send(code:Int,text:String){
                if(id!=session)return
                val m=Message.obtain(null,code)
                m.data=Bundle().apply {putString("text",text)}
                try {client.send(m)} catch(_:RemoteException){stop=true}
            }
            // Code 4 with partial=true: words decoded from the audio recorded so far.
            // Older keyboards show these as the status line instead of composing text.
            fun sendPartial(text:String){
                if(id!=session)return
                val m=Message.obtain(null,4)
                m.data=Bundle().apply {putString("text",text);putBoolean("partial",true)}
                try {client.send(m)} catch(_:RemoteException){stop=true}
            }
            try {
                if(id!=session)return@execute
                if(checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED){
                    send(6,"Allow microphone in RP Speech Recognition Engine settings");return@execute
                }
                val settings=getSharedPreferences("MainActivity",MODE_PRIVATE)
                var lastPartial=""
                latestSnapshot=null
                // Live words, still fully offline: roughly once a second the audio captured
                // so far is decoded on partialWorker and sent as a partial (code 4). The
                // recording loop itself never blocks on decoding; superseded snapshots are
                // skipped, and the final decode below runs on the same serialized worker.
                val audio=captureClip(settings.getBoolean("silence",true), { session == id }, { stop },
                    snapshotGate=SnapshotGate(16000,16000),
                    onSnapshot={ snap ->
                        latestSnapshot=snap
                        partialWorker.execute {
                            if(session != id || latestSnapshot !== snap) return@execute
                            try {
                                val text=decodeWithEngine(lang,snap).trim()
                                if(session == id && text.isNotEmpty() && !Review.suspicious(text) && text != lastPartial){
                                    lastPartial=text
                                    sendPartial(text)
                                }
                            } catch(_:Exception){ RecognizerCache.release() }
                        }
                    })
                if(id!=session)return@execute
                if(audio.size<8000 || audio.none {abs(it)>0.002f}){send(6,"No speech detected");return@execute}
                send(4,"Transcribing…")
                if(id!=session)return@execute
                val raw=partialWorker.submit(Callable<String> { decodeWithEngine(lang,audio) }).get().trim()
                if(raw.isBlank() || Review.suspicious(raw)){send(6,"Please try again");return@execute}
                val prefs=getSharedPreferences("MainActivity",MODE_PRIVATE)
                // Taught corrections (same "corrections" store as the Teach tab) apply before
                // Latin formatting, so keyboard dictation learns the same fixes.
                val personal=getSharedPreferences("corrections",MODE_PRIVATE).all
                    .filterValues { it is String }.mapValues { it.value as String }
                val taught=Review.suggest(raw,personal)
                val words=if(lang=="ta" && prefs.getBoolean("latin",false)) MixedText.format(taught) else taught
                send(5,if(lang=="ta" && prefs.getBoolean("period",true) && words.last() !in ".!?…") "$words." else words)
            } catch(_:CallInterrupted){
                send(6,"Call detected • recording discarded")
            } catch(_:Exception){RecognizerCache.release();send(6,"Voice typing unavailable. Check microphone access.")}
        }
    }
}
