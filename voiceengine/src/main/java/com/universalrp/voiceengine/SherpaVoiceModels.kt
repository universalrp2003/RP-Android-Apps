package com.universalrp.voiceengine

/**
 * The TTS engine the user selected. [SYSTEM] is the existing Android TextToSpeech path
 * (default, zero download). [SHERPA_ONNX] uses an on-device sherpa-onnx model installed on the phone.
 */
enum class TtsEngineMode(val id: Int) {
    SYSTEM(0),
    SHERPA_ONNX(1);

    companion object {
        fun fromId(id: Int): TtsEngineMode = entries.firstOrNull { it.id == id } ?: SYSTEM
    }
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

data class SherpaVoicePack(
    val id: String,
    val language: VoiceLanguage,
    val localeTag: String = if (language == VoiceLanguage.TAMIL) "ta-IN" else "en-US",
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
    /** Files to download. */
    val downloads: List<VerifiedVoiceFile>,
    /**
     * Relative path (inside the installed voice dir) to the ONNX model file.
     * For Piper this is usually "<dir>/<name>.onnx".
     */
    val modelPath: String,
    /** Relative path to tokens.txt. */
    val tokensPath: String,
    /** Relative path to espeak-ng-data directory (Piper). */
    val dataDirPath: String,
    /** Relative path to a Piper config json used to generate tokens.txt when needed. */
    val configJsonPath: String = "",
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
