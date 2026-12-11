package com.universalrp.smsguard.tts

/**
 * The TTS engine the user selected. [SYSTEM] is the existing Android TextToSpeech path
 * (default, zero download). [SHERPA_ONNX] uses an on-device sherpa-onnx model that the user
 * downloaded explicitly.
 */
enum class TtsEngineMode(val id: Int) {
    SYSTEM(0),
    SHERPA_ONNX(1);

    companion object {
        fun fromId(id: Int): TtsEngineMode = entries.firstOrNull { it.id == id } ?: SYSTEM
    }
}

enum class SherpaModelType {
    /** Piper / VITS voice: model .onnx + tokens.txt + espeak-ng-data. */
    VITS_PIPER,
    /** Kokoro: model .onnx/.int8.onnx + voices.bin + tokens.txt + espeak-ng-data. */
    KOKORO,
}

enum class VoiceLanguage(val tag: String) {
    TAMIL("ta"),
    ENGLISH("en"),
}

enum class DownloadState {
    NOT_INSTALLED,
    DOWNLOADING,
    INSTALLED,
    FAILED,
}

/** A single file to fetch as part of a voice install. */
data class VoiceDownloadFile(
    val url: String,
    /** Relative path inside the voice directory where this file/archive is stored. */
    val fileName: String,
    /** When true the file is a .tar.bz2 archive that must be extracted into the voice dir. */
    val extractTarBz2: Boolean = false,
    /** Optional SHA-256 hex for integrity verification (null = skip hash check). */
    val sha256: String? = null,
)

data class SherpaVoicePack(
    val id: String,
    val language: VoiceLanguage,
    val titleEn: String,
    val titleTa: String,
    val descriptionEn: String,
    val descriptionTa: String,
    val genderLabelEn: String,
    val genderLabelTa: String,
    val qualityLabel: String,
    val approxSizeMb: Int,
    val licenseLabel: String,
    val licenseNote: String,
    val modelType: SherpaModelType,
    /** Files to download. */
    val downloads: List<VoiceDownloadFile>,
    /**
     * Relative path (inside the installed voice dir) to the ONNX model file.
     * For Piper this is usually "<dir>/<name>.onnx".
     */
    val modelPath: String,
    /** Relative path to tokens.txt. */
    val tokensPath: String,
    /** Relative path to espeak-ng-data directory (Piper/Kokoro). */
    val dataDirPath: String,
    /** Relative path to voices.bin (Kokoro only). */
    val voicesPath: String = "",
    /** Relative path to a Piper config json used to generate tokens.txt when needed. */
    val configJsonPath: String = "",
    /** Kokoro speaker id. */
    val speakerId: Int = 0,
    /** Kokoro lexicon language code (e.g. "en-us"). */
    val kokoroLang: String = "en-us",
    /** Recommended default. */
    val recommended: Boolean = false,
) {
    val displayTitle: String get() = titleEn
}

data class VoicePackStatus(
    val pack: SherpaVoicePack,
    val state: DownloadState = DownloadState.NOT_INSTALLED,
    val bytesDownloaded: Long = 0L,
    val totalBytes: Long = -1L,
    val errorMessage: String? = null,
    val installedBytes: Long = 0L,
)
