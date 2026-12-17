package com.universalrp.smartvision

import android.content.Context
import android.media.*
import com.k2fsa.sherpa.onnx.*
import kotlinx.coroutines.*

/** Push-to-talk, no OS recognition service or audio files. */
@android.annotation.SuppressLint("MissingPermission")
internal suspend fun transcribe(ctx:Context,ta:Boolean,recorded:()->Unit):String {
    val pcm=withContext(Dispatchers.IO){
        val mic=AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION,16000,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT, maxOf(32000,AudioRecord.getMinBufferSize(16000,16,2)))
        val effects=listOfNotNull(runCatching{android.media.audiofx.NoiseSuppressor.create(mic.audioSessionId)}.getOrNull(),runCatching{android.media.audiofx.AcousticEchoCanceler.create(mic.audioSessionId)}.getOrNull())
        effects.forEach{runCatching{it.enabled=true}}
        try {
            val data=ShortArray(64000);mic.startRecording();var offset=0
            var voiced=0;var quiet=0
            while(offset<data.size){
                ensureActive();val n=mic.read(data,offset,minOf(1600,data.size-offset));check(n>0)
                var energy=0L
                for(i in offset until offset+n)energy+=kotlin.math.abs(data[i].toInt())
                if(energy/n>260){voiced+=n;quiet=0}else quiet+=n
                offset+=n
                if(voiced>=3200 && quiet>=9600)break
            }
            if(voiced<3200)return@withContext FloatArray(0)
            FloatArray(offset){data[it]/32768f}
        } finally {effects.forEach{runCatching{it.release()}};mic.release()}
    }
    if(pcm.isEmpty())return ""
    recorded()
    return withContext(Dispatchers.Default){
        fun model(name:String)=java.io.File(ctx.whisper(),name).absolutePath
        val config=OfflineModelConfig(whisper=OfflineWhisperModelConfig(encoder=model("tiny-encoder.int8.onnx"),decoder=model("tiny-decoder.int8.onnx"),language=if(ta) "ta" else "en"),tokens=model("tiny-tokens.txt"),modelType="whisper",numThreads=2)
        val engine=OfflineRecognizer(null,OfflineRecognizerConfig(modelConfig=config))
        try {val stream=engine.createStream();try{stream.acceptWaveform(pcm,16000);engine.decode(stream);engine.getResult(stream).text.trim()}finally{stream.release()}}finally{engine.release()}
    }
}
