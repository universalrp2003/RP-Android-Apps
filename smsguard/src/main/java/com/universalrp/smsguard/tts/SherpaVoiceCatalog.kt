package com.universalrp.smsguard.tts

/**
 * Curated Tamil + English downloadable offline voices for SMS Guard.
 *
 * Sources are official sherpa-onnx GitHub release assets (Piper/Kokoro packages) and
 * the Apache-2.0 Tamil Valluvar Piper voice (HuggingFace). Model licenses vary; the
 * license label is shown to the user before download.
 */
object SherpaVoiceCatalog {

    private const val TTS_MODELS_BASE =
        "https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models"
    private const val HF_TAMIL_VOICES_BASE =
        "https://huggingface.co/Jeyaram-K/piper-tamil-voices/resolve/main"

    val voices: List<SherpaVoicePack> = listOf(
        SherpaVoicePack(
            id = "ta_in_valluvar_medium",
            language = VoiceLanguage.TAMIL,
            titleEn = "Tamil - Valluvar (Medium)",
            titleTa = "தமிழ் - வள்ளுவர் (நடுத்தரம்)",
            descriptionEn = "Natural Tamil male voice for SMS reading. Good offline Tamil option.",
            descriptionTa = "SMS வாசிப்புக்கான இயல்பான தமிழ் ஆண் குரல். நல்ல ஆஃப்லைன் தமிழ் தேர்வு.",
            genderLabelEn = "Male",
            genderLabelTa = "ஆண்",
            qualityLabel = "Medium",
            approxSizeMb = 74,
            licenseLabel = "Apache-2.0",
            licenseNote = "Model: Jeyaram-K/piper-tamil-voices (Apache-2.0). May struggle with heavy Tamil/English mixing.",
            modelType = SherpaModelType.VITS_PIPER,
            downloads = listOf(
                VoiceDownloadFile(
                    url = "$HF_TAMIL_VOICES_BASE/ta_IN-ValluvaNeural-medium/ta_IN-ValluvaNeural-medium.onnx?download=true",
                    fileName = "ta_IN-ValluvaNeural-medium.onnx",
                ),
                VoiceDownloadFile(
                    url = "$HF_TAMIL_VOICES_BASE/ta_IN-ValluvaNeural-medium/ta_IN-ValluvaNeural-medium.onnx.json?download=true",
                    fileName = "ta_IN-ValluvaNeural-medium.onnx.json",
                ),
                // Shared espeak-ng-data from the official sherpa-onnx release (GitHub).
                VoiceDownloadFile(
                    url = "$TTS_MODELS_BASE/espeak-ng-data.tar.bz2",
                    fileName = "espeak-ng-data.tar.bz2",
                    extractTarBz2 = true,
                ),
            ),
            modelPath = "ta_IN-ValluvaNeural-medium.onnx",
            tokensPath = "tokens.txt",
            dataDirPath = "espeak-ng-data",
            configJsonPath = "ta_IN-ValluvaNeural-medium.onnx.json",
            recommended = true,
        ),
        SherpaVoicePack(
            id = "ta_in_hemalatha_medium",
            language = VoiceLanguage.TAMIL,
            titleEn = "Tamil - HemaLatha (Medium)",
            titleTa = "தமிழ் - ஹேமலதா (நடுத்தரம்)",
            descriptionEn = "Natural Tamil female voice for SMS reading.",
            descriptionTa = "SMS வாசிப்புக்கான இயல்பான தமிழ் பெண் குரல்.",
            genderLabelEn = "Female",
            genderLabelTa = "பெண்",
            qualityLabel = "Medium",
            approxSizeMb = 64,
            licenseLabel = "Apache-2.0",
            licenseNote = "Model: Jeyaram-K/piper-tamil-voices (Apache-2.0). May struggle with heavy Tamil/English mixing.",
            modelType = SherpaModelType.VITS_PIPER,
            downloads = listOf(
                VoiceDownloadFile(
                    url = "$HF_TAMIL_VOICES_BASE/ta_IN-HemaLatha-medium/ta_IN-HemaLatha-medium.onnx?download=true",
                    fileName = "ta_IN-HemaLatha-medium.onnx",
                ),
                VoiceDownloadFile(
                    url = "$HF_TAMIL_VOICES_BASE/ta_IN-HemaLatha-medium/ta_IN-HemaLatha-medium.onnx.json?download=true",
                    fileName = "ta_IN-HemaLatha-medium.onnx.json",
                ),
                VoiceDownloadFile(
                    url = "$TTS_MODELS_BASE/espeak-ng-data.tar.bz2",
                    fileName = "espeak-ng-data.tar.bz2",
                    extractTarBz2 = true,
                ),
            ),
            modelPath = "ta_IN-HemaLatha-medium.onnx",
            tokensPath = "tokens.txt",
            dataDirPath = "espeak-ng-data",
            configJsonPath = "ta_IN-HemaLatha-medium.onnx.json",
        ),
        SherpaVoicePack(
            id = "en_us_amy_low",
            language = VoiceLanguage.ENGLISH,
            titleEn = "English (US) - Amy (Low)",
            titleTa = "ஆங்கிலம் (US) - Amy (குறைந்த அளவு)",
            descriptionEn = "Small and fast US English female voice. Good for low-end phones.",
            descriptionTa = "சிறிய, வேகமான US ஆங்கில பெண் குரல். குறைந்த ரேம் போன்களுக்கு நல்லது.",
            genderLabelEn = "Female",
            genderLabelTa = "பெண்",
            qualityLabel = "Low / Fast",
            approxSizeMb = 25,
            licenseLabel = "Piper voice license",
            licenseNote = "Piper voice from rhasspy/piper-voices; verify voice license before commercial redistribution.",
            modelType = SherpaModelType.VITS_PIPER,
            downloads = listOf(
                VoiceDownloadFile(
                    url = "$TTS_MODELS_BASE/vits-piper-en_US-amy-low.tar.bz2",
                    fileName = "vits-piper-en_US-amy-low.tar.bz2",
                    extractTarBz2 = true,
                ),
            ),
            modelPath = "vits-piper-en_US-amy-low/en_US-amy-low.onnx",
            tokensPath = "vits-piper-en_US-amy-low/tokens.txt",
            dataDirPath = "vits-piper-en_US-amy-low/espeak-ng-data",
        ),
        SherpaVoicePack(
            id = "en_us_lessac_medium",
            language = VoiceLanguage.ENGLISH,
            titleEn = "English (US) - Lessac (Medium)",
            titleTa = "ஆங்கிலம் (US) - Lessac (நடுத்தரம்)",
            descriptionEn = "Clear US English female voice. Recommended English default.",
            descriptionTa = "தெளிவான US ஆங்கில பெண் குரல். பரிந்துரைக்கப்படும் ஆங்கில இயல்புநிலை.",
            genderLabelEn = "Female",
            genderLabelTa = "பெண்",
            qualityLabel = "Medium",
            approxSizeMb = 61,
            licenseLabel = "Piper voice license",
            licenseNote = "Piper voice from rhasspy/piper-voices; verify voice license before commercial redistribution.",
            modelType = SherpaModelType.VITS_PIPER,
            downloads = listOf(
                VoiceDownloadFile(
                    url = "$TTS_MODELS_BASE/vits-piper-en_US-lessac-medium.tar.bz2",
                    fileName = "vits-piper-en_US-lessac-medium.tar.bz2",
                    extractTarBz2 = true,
                ),
            ),
            modelPath = "vits-piper-en_US-lessac-medium/en_US-lessac-medium.onnx",
            tokensPath = "vits-piper-en_US-lessac-medium/tokens.txt",
            dataDirPath = "vits-piper-en_US-lessac-medium/espeak-ng-data",
            recommended = true,
        ),
        SherpaVoicePack(
            id = "en_us_ryan_medium",
            language = VoiceLanguage.ENGLISH,
            titleEn = "English (US) - Ryan (Medium)",
            titleTa = "ஆங்கிலம் (US) - Ryan (நடுத்தரம்)",
            descriptionEn = "US English male voice. Good medium-size male option.",
            descriptionTa = "US ஆங்கில ஆண் குரல். நடுத்தர அளவு ஆண் தேர்வு.",
            genderLabelEn = "Male",
            genderLabelTa = "ஆண்",
            qualityLabel = "Medium",
            approxSizeMb = 61,
            licenseLabel = "Piper voice license",
            licenseNote = "Piper voice from rhasspy/piper-voices; verify voice license before commercial redistribution.",
            modelType = SherpaModelType.VITS_PIPER,
            downloads = listOf(
                VoiceDownloadFile(
                    url = "$TTS_MODELS_BASE/vits-piper-en_US-ryan-medium.tar.bz2",
                    fileName = "vits-piper-en_US-ryan-medium.tar.bz2",
                    extractTarBz2 = true,
                ),
            ),
            modelPath = "vits-piper-en_US-ryan-medium/en_US-ryan-medium.onnx",
            tokensPath = "vits-piper-en_US-ryan-medium/tokens.txt",
            dataDirPath = "vits-piper-en_US-ryan-medium/espeak-ng-data",
        ),
        SherpaVoicePack(
            id = "en_us_libritts_r_medium",
            language = VoiceLanguage.ENGLISH,
            titleEn = "English (US) - LibriTTS-R (Medium)",
            titleTa = "ஆங்கிலம் (US) - LibriTTS-R (நடுத்தரம்)",
            descriptionEn = "Multi-speaker US English voice (many speakers). Advanced option.",
            descriptionTa = "பல பேச்சாளர்கள் கொண்ட US ஆங்கில குரல். மேம்பட்ட தேர்வு.",
            genderLabelEn = "Many voices",
            genderLabelTa = "பல குரல்கள்",
            qualityLabel = "Medium / Multi-speaker",
            approxSizeMb = 75,
            licenseLabel = "Dataset CC-BY 4.0 (check model terms)",
            licenseNote = "LibriTTS-R dataset is CC-BY 4.0. Verify the packaged model's redistribution terms before shipping.",
            modelType = SherpaModelType.VITS_PIPER,
            downloads = listOf(
                VoiceDownloadFile(
                    url = "$TTS_MODELS_BASE/vits-piper-en_US-libritts_r-medium.tar.bz2",
                    fileName = "vits-piper-en_US-libritts_r-medium.tar.bz2",
                    extractTarBz2 = true,
                ),
            ),
            modelPath = "vits-piper-en_US-libritts_r-medium/en_US-libritts_r-medium.onnx",
            tokensPath = "vits-piper-en_US-libritts_r-medium/tokens.txt",
            dataDirPath = "vits-piper-en_US-libritts_r-medium/espeak-ng-data",
        ),
        SherpaVoicePack(
            id = "en_kokoro_int8_v0_19",
            language = VoiceLanguage.ENGLISH,
            titleEn = "English - Kokoro INT8",
            titleTa = "ஆங்கிலம் - Kokoro INT8",
            descriptionEn = "Higher-quality English voice (heavier). Best quality option, needs a stronger phone.",
            descriptionTa = "உயர்தர ஆங்கில குரல் (அதிக அளவு). சிறந்த தரம், நல்ல போன் தேவை.",
            genderLabelEn = "Multi-voice",
            genderLabelTa = "பல குரல்கள்",
            qualityLabel = "High (INT8)",
            approxSizeMb = 90,
            licenseLabel = "Apache-2.0",
            licenseNote = "Kokoro model license is Apache-2.0 (see model card). Larger and slower than Piper.",
            modelType = SherpaModelType.KOKORO,
            downloads = listOf(
                VoiceDownloadFile(
                    url = "$TTS_MODELS_BASE/kokoro-int8-en-v0_19.tar.bz2",
                    fileName = "kokoro-int8-en-v0_19.tar.bz2",
                    extractTarBz2 = true,
                ),
            ),
            modelPath = "kokoro-int8-en-v0_19/model.int8.onnx",
            tokensPath = "kokoro-int8-en-v0_19/tokens.txt",
            dataDirPath = "kokoro-int8-en-v0_19/espeak-ng-data",
            voicesPath = "kokoro-int8-en-v0_19/voices.bin",
            speakerId = 0,
            kokoroLang = "en-us",
        ),
    )

    fun byId(id: String): SherpaVoicePack? = voices.firstOrNull { it.id == id }

    fun forLanguage(language: VoiceLanguage): List<SherpaVoicePack> =
        voices.filter { it.language == language }
}
