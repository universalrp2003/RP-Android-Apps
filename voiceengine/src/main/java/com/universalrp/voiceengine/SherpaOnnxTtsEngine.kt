package com.universalrp.voiceengine

import android.content.Context
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsKokoroModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsVitsModelConfig
import java.io.File

/**
 * Small wrapper around sherpa-onnx OfflineTts for one installed voice pack.
 *
 * Not thread-safe for concurrent synthesis; callers should serialize (SmsVoiceAnnouncer does).
 */
class SherpaOnnxTtsEngine(
    private val pack: SherpaVoicePack,
    private val modelFile: File,
    private val tokensFile: File,
    private val dataDir: File,
    private val voicesFile: File?,
) {
    private val tts: OfflineTts
    init {
        val modelCfg = when (pack.modelType) {
            SherpaModelType.VITS_PIPER -> OfflineTtsModelConfig(
                vits = OfflineTtsVitsModelConfig(
                    model = modelFile.absolutePath,
                    lexicon = "",
                    tokens = tokensFile.absolutePath,
                    dataDir = dataDir.absolutePath,
                ),
                numThreads = 2,
                debug = false,
                provider = "cpu",
            )

            SherpaModelType.KOKORO -> OfflineTtsModelConfig(
                kokoro = OfflineTtsKokoroModelConfig(
                    model = modelFile.absolutePath,
                    voices = voicesFile?.absolutePath ?: "",
                    tokens = tokensFile.absolutePath,
                    dataDir = dataDir.absolutePath,
                    lexicon = "",
                    lang = pack.kokoroLang,
                ),
                numThreads = 4,
                debug = false,
                provider = "cpu",
            )
        }

        val config = OfflineTtsConfig(
            model = modelCfg,
            ruleFsts = "",
            ruleFars = "",
            maxNumSentences = 2,
        )
        tts = OfflineTts(config = config)
    }

    fun sampleRate(): Int = tts.sampleRate()
    fun render(text:String,speed:Float,speaker:Int) = tts.generate(text=text,sid=speaker,speed=speed).samples
    fun release(){
        runCatching { tts.release() }
    }

    companion object {
        fun create(context: Context, pack: SherpaVoicePack): SherpaOnnxTtsEngine {
            val appCtx = context.applicationContext
            // Repair older/broken installs (missing tokens.txt or missing sherpa-onnx ONNX metadata).
            SherpaVoiceManager.ensureReady(appCtx, pack)
            val model = SherpaVoiceManager.resolveModelFile(appCtx, pack)
                ?: throw IllegalStateException("Model file missing for ${pack.titleEn}")
            val tokens = SherpaVoiceManager.resolveTokensFile(appCtx, pack)
                ?: throw IllegalStateException("tokens.txt missing for ${pack.titleEn}")
            val dataDir = SherpaVoiceManager.resolveDataDir(appCtx, pack)
                ?: throw IllegalStateException("espeak-ng-data missing for ${pack.titleEn}")
            val voices = if (pack.modelType == SherpaModelType.KOKORO) {
                SherpaVoiceManager.resolveVoicesFile(appCtx, pack)
                    ?: throw IllegalStateException("voices.bin missing for ${pack.titleEn}")
            } else null
            return SherpaOnnxTtsEngine(pack, model, tokens, dataDir, voices)
        }
    }
}
