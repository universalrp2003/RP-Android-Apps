package com.universalrp.speechengine

import android.content.Intent
import android.content.pm.PackageManager
import android.media.*
import android.os.*
import com.k2fsa.sherpa.onnx.*
import java.util.concurrent.Executors
import kotlin.math.abs

/** One foreground keyboard binding owns one recording. No audio crosses processes. */
class InlineService : android.app.Service() {
    // The IME unbinds after every phrase. Keep only model weights across bindings;
    // the serialized worker owns all native access including expiry and release.
    private companion object {
        val worker = Executors.newSingleThreadScheduledExecutor()
        var engine: OfflineRecognizer? = null
        var language: String? = null
        var expiry: java.util.concurrent.ScheduledFuture<*>? = null

        fun releaseModel() {
            expiry?.cancel(false)
            expiry = null
            engine?.release()
            engine = null
            language = null
        }

        fun scheduleExpiry() {
            expiry?.cancel(false)
            expiry = worker.schedule({ releaseModel() }, 120, java.util.concurrent.TimeUnit.SECONDS)
        }
    }
    @Volatile private var session=0
    @Volatile private var stop=false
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
            try {
                if(id!=session)return@execute
                if(checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED){
                    send(6,"Allow microphone in RP Speech Recognition Engine settings");return@execute
                }
                val audio=capture(id,true){_,_->}
                if(id!=session)return@execute
                if(audio.size<8000 || audio.none {abs(it)>0.002f}){send(6,"No speech detected");return@execute}
                send(4,"Transcribing…")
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
                scheduleExpiry()
                if(id!=session)return@execute
                val recognizer=checkNotNull(engine)
                val stream=recognizer.createStream()
                val raw=try {
                    stream.acceptWaveform(audio,16000)
                    recognizer.decode(stream)
                    recognizer.getResult(stream).text.trim()
                } finally {stream.release()}
                if(raw.isBlank() || Review.suspicious(raw)){send(6,"Please try again");return@execute}
                val prefs=getSharedPreferences("MainActivity",MODE_PRIVATE)
                val words=if(lang=="ta" && prefs.getBoolean("latin",false)) MixedText.format(raw) else raw
                send(5,if(lang=="ta" && prefs.getBoolean("period",true) && words.last() !in ".!?…") "$words." else words)
            } catch(_:Exception){releaseModel();send(6,"Voice typing unavailable. Check microphone access.")}
        }
    }
    @android.annotation.SuppressLint("MissingPermission")
    private fun capture(id:Int, autoStop:Boolean, update:(Int,Int)->Unit):FloatArray {
        val mono=AudioFormat.CHANNEL_IN_MONO
        val pcm=AudioFormat.ENCODING_PCM_16BIT
        val min=AudioRecord.getMinBufferSize(16000,mono,pcm)
        check(min>0){"16 kHz microphone unavailable"}
        val recorder=AudioRecord(MediaRecorder.AudioSource.MIC,16000,mono,pcm,maxOf(min,8192))
        try {
            check(recorder.state==AudioRecord.STATE_INITIALIZED){"Microphone not ready"}
            recorder.startRecording()
            check(recorder.recordingState==AudioRecord.RECORDSTATE_RECORDING){"Microphone busy"}
            val samples=FloatArray(20*16000);val buf=ShortArray(1600);var n=0
            var lastVoice=-1
            var end=samples.size
            while(id==session && n<end){
                // A manual stop retains up to 300 ms of final consonants. Cancel bypasses it.
                if(stop)end=minOf(end,n+4800)
                val count=recorder.read(buf,0,minOf(buf.size,samples.size-n))
                check(count>0){"Microphone interrupted"}
                var peak=0
                for(i in 0 until count){samples[n++]=buf[i]/32768f;peak=maxOf(peak,abs(buf[i].toInt()))}
                if(peak>600)lastVoice=n
                if(autoStop && lastVoice>=0 && n-lastVoice>=24000) break
                update(n/16000,(peak/100).coerceAtMost(100))
            }
            return samples.copyOf(n)
        } finally { recorder.release() }
    }
}
