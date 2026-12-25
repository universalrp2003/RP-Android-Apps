package com.universalrp.speechengine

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
        // Serializes every recognizer decode (live partials and the final decode) so the
        // shared engine is never used concurrently; partials are best-effort snapshots.
        val partialWorker = Executors.newSingleThreadExecutor { r -> Thread(r, "RpSpeechPartial") }
        val engineLock = Any()
        var engine: OfflineRecognizer? = null
        var language: String? = null
        var expiry: java.util.concurrent.ScheduledFuture<*>? = null

        fun releaseModel() {
            synchronized(engineLock) {
                expiry?.cancel(false)
                expiry = null
                engine?.release()
                engine = null
                language = null
            }
        }

        fun scheduleExpiry() {
            expiry?.cancel(false)
            expiry = worker.schedule({ releaseModel() }, 120, java.util.concurrent.TimeUnit.SECONDS)
        }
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
        worker.execute { releaseModel() }
    }

    // Caller must hold engineLock. Loads (or reloads) the offline model for lang.
    private fun ensureEngineLocked(lang:String) {
        val size=if(lang=="ta") "indic" else "tiny"
        if(engine == null || language != lang) {
            releaseModel()
            val model=if(size=="indic") OfflineModelConfig(
                nemo=OfflineNemoEncDecCtcModelConfig(model="indic/indicconformer-ta-int8-matmul.onnx"),
                tokens="indic/indicconformer-ta-tokens.txt",numThreads=3
            ) else OfflineModelConfig(whisper=OfflineWhisperModelConfig(
                encoder="whisper/$size-encoder.int8.onnx",decoder="whisper/$size-decoder.int8.onnx",language=lang),
                tokens="whisper/$size-tokens.txt",modelType="whisper",numThreads=3)
            engine=OfflineRecognizer(applicationContext.assets,OfflineRecognizerConfig(modelConfig=model))
            language = lang
        }
    }

    // Serialized on engineLock: live partial snapshots and the final decode share one engine.
    private fun decodeWithEngine(lang:String, audio:FloatArray): String {
        synchronized(engineLock) {
            ensureEngineLocked(lang)
            val recognizer=checkNotNull(engine)
            val stream=recognizer.createStream()
            try {
                stream.acceptWaveform(audio,16000)
                recognizer.decode(stream)
                val text=recognizer.getResult(stream).text.trim()
                scheduleExpiry()
                return text
            } finally { stream.release() }
        }
    }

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
                            } catch(_:Exception){ releaseModel() }
                        }
                    })
                if(id!=session)return@execute
                if(audio.size<8000 || audio.none {abs(it)>0.002f}){send(6,"No speech detected");return@execute}
                send(4,"Transcribing…")
                if(id!=session)return@execute
                val raw=partialWorker.submit(Callable<String> { decodeWithEngine(lang,audio) }).get().trim()
                if(raw.isBlank() || Review.suspicious(raw)){send(6,"Please try again");return@execute}
                val prefs=getSharedPreferences("MainActivity",MODE_PRIVATE)
                val words=if(lang=="ta" && prefs.getBoolean("latin",false)) MixedText.format(raw) else raw
                send(5,if(lang=="ta" && prefs.getBoolean("period",true) && words.last() !in ".!?…") "$words." else words)
            } catch(_:CallInterrupted){
                send(6,"Call detected • recording discarded")
            } catch(_:Exception){releaseModel();send(6,"Voice typing unavailable. Check microphone access.")}
        }
    }
}
