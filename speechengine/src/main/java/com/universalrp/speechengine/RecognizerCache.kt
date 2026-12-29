package com.universalrp.speechengine

import android.content.res.AssetManager
import android.os.SystemClock
import com.k2fsa.sherpa.onnx.*
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit

internal class DecodedText(val text: String, val lang: String, val loadMs: Long, val decodeMs: Long)

/**
 * The one process-wide recognizer cache, shared by MainActivity and InlineService so the
 * process never holds two loaded ONNX models in RAM at once. Every decode is serialized
 * on [lock]; the model is released after 120 idle seconds or explicitly via [release].
 */
internal object RecognizerCache {
    private val lock = Any()
    private val scheduler = Executors.newSingleThreadScheduledExecutor()
    private var engine: OfflineRecognizer? = null
    private var language: String? = null
    private var expiry: ScheduledFuture<*>? = null

    fun release() {
        synchronized(lock) {
            expiry?.cancel(false)
            expiry = null
            engine?.release()
            engine = null
            language = null
        }
    }

    // Caller must hold lock. Loads (or reloads) the offline model for lang; returns load time.
    private fun ensureLocked(assets: AssetManager, lang: String): Long {
        if (engine != null && language == lang) return 0
        val started = SystemClock.elapsedRealtime()
        expiry?.cancel(false)
        expiry = null
        engine?.release()
        engine = null
        language = null
        val size = if (lang == "ta") "indic" else "tiny"
        val model = if (size == "indic") OfflineModelConfig(
            nemo = OfflineNemoEncDecCtcModelConfig(model = "indic/indicconformer-ta-int8-matmul.onnx"),
            tokens = "indic/indicconformer-ta-tokens.txt", numThreads = 3
        ) else OfflineModelConfig(whisper = OfflineWhisperModelConfig(
            encoder = "whisper/$size-encoder.int8.onnx", decoder = "whisper/$size-decoder.int8.onnx", language = lang),
            tokens = "whisper/$size-tokens.txt", modelType = "whisper", numThreads = 3)
        engine = OfflineRecognizer(assets, OfflineRecognizerConfig(modelConfig = model))
        language = lang
        return SystemClock.elapsedRealtime() - started
    }

    fun decode(assets: AssetManager, lang: String, audio: FloatArray,
               configure: (OfflineStream) -> Unit = {}): DecodedText {
        synchronized(lock) {
            val loadMs = ensureLocked(assets, lang)
            val recognizer = checkNotNull(engine)
            val stream = recognizer.createStream()
            val started = SystemClock.elapsedRealtime()
            try {
                configure(stream)
                stream.acceptWaveform(audio, 16000)
                recognizer.decode(stream)
                val result = recognizer.getResult(stream)
                expiry?.cancel(false)
                expiry = scheduler.schedule({ release() }, 120, TimeUnit.SECONDS)
                return DecodedText(result.text.trim(), result.lang, loadMs,
                    SystemClock.elapsedRealtime() - started)
            } finally {
                stream.release()
            }
        }
    }
}
