package com.universalrp.voiceengine

/**
 * Curated Tamil + English downloadable offline voices for RP Voice Engine.
 *
 * Sources are official sherpa-onnx GitHub release assets (Piper packages) and
 * the Apache-2.0 Tamil Valluvar Piper voice (HuggingFace). Model licenses vary; the
 * license label is shown to the user before download.
 */
object SherpaVoiceCatalog {

    private const val TTS_MODELS_BASE =
        "https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models"

    // Verified in Actions run 48937562285. Keep the previous local Valluvar file names
    // so upgrades still find installed files; upstream spells the name ValluvarNeural.
    private const val TAMIL_BASE =
        "https://huggingface.co/Jeyaram-K/piper-tamil-voices/resolve/693e350f3d9de5ef4053a37629cf32a35cbaca37"

    private fun researchPiper(
        id: String, language: VoiceLanguage, titleEn: String, titleTa: String,
        genderEn: String, genderTa: String, repo: String, revision: String, stem: String,
        modelBytes: Long, modelHash: String, configBytes: Long, configHash: String,
        license: String, note: String, locale: String,
    ): SherpaVoicePack {
        val base = "https://huggingface.co/$repo/resolve/$revision/$stem.onnx"
        return SherpaVoicePack(
            id = id, language = language, localeTag = locale,
            titleEn = titleEn, titleTa = titleTa,
            descriptionEn = "Optional offline voice. Download once, then select and preview.",
            descriptionTa = "இணையமின்றி பயன்படுத்தக்கூடிய விருப்பக் குரல். பதிவிறக்கிய பின் தேர்ந்தெடுத்துச் சோதிக்கவும்.",
            genderLabelEn = genderEn, genderLabelTa = genderTa,
            qualityLabel = "Medium", approxSizeMb = 73,
            licenseLabel = license, licenseNote = note,
            downloads = listOf(
                VerifiedVoiceFile(url = base, fileName = "$stem.onnx", sha256 = modelHash, bytes = modelBytes),
                VerifiedVoiceFile(url = "$base.json", fileName = "$stem.onnx.json", sha256 = configHash, bytes = configBytes),
                VerifiedVoiceFile(url = "$TTS_MODELS_BASE/espeak-ng-data.zip", fileName = "espeak-ng-data.zip",
                    sha256 = "bc4525eafe31b4e3f5e43aea495f3169e97dd2544f1bbfe95514ce8a61baee39", bytes = 9037020L),
            ),
            modelPath = "$stem.onnx", tokensPath = "tokens.txt", dataDirPath = "espeak-ng-data",
            configJsonPath = "$stem.onnx.json",
        )
    }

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
            downloads = listOf(
                VerifiedVoiceFile(
                    url = "$TAMIL_BASE/ta_IN-ValluvarNeural-medium/ta_IN-ValluvarNeural-medium.onnx?download=true",
                    fileName = "ta_IN-ValluvaNeural-medium.onnx",
                    sha256 = "42b910a553962c11c78c994adb649c9e74c2f9b286a859706eb161b1645100c4",
                    bytes = 63511038L,
                ),
                VerifiedVoiceFile(
                    url = "$TAMIL_BASE/ta_IN-ValluvarNeural-medium/ta_IN-ValluvarNeural-medium.onnx.json?download=true",
                    fileName = "ta_IN-ValluvaNeural-medium.onnx.json",
                    sha256 = "f7f997cc5d76751fc22ef676884e3f3c088112792e1c20c02ab55dc02077c30b",
                    bytes = 7091L,
                ),
                // Shared espeak-ng-data from the official sherpa-onnx release (GitHub).
                VerifiedVoiceFile(
                    url = "$TTS_MODELS_BASE/espeak-ng-data.zip",
                    fileName = "espeak-ng-data.zip",
                    sha256 = "bc4525eafe31b4e3f5e43aea495f3169e97dd2544f1bbfe95514ce8a61baee39",
                    bytes = 9037020L,
                ),
            ),
            modelPath = "ta_IN-ValluvaNeural-medium.onnx",
            tokensPath = "tokens.txt",
            dataDirPath = "espeak-ng-data",
            configJsonPath = "ta_IN-ValluvaNeural-medium.onnx.json",
            recommended = true,
        ),
        researchPiper(
            id = "ta_in_rasa_female", language = VoiceLanguage.TAMIL,
            titleEn = "Tamil - Rasa Female", titleTa = "தமிழ் - ரஸா பெண் குரல்",
            genderEn = "Female", genderTa = "பெண்", repo = "tinisoft/piper-ta_IN-rasa_female-medium",
            revision = "89e15edafc8b31e66ddf25f2adbe3bd3f20a9496", stem = "ta_IN-rasa_female-medium",
            modelBytes = 63511037L, modelHash = "1befd7c4034429cecf3143d5eab4810b29833420aedb951bef4092779d074d59",
            configBytes = 7091L, configHash = "e49a5f947bfe64bc232d9f900a163b3b771b812780fd8efe0d411a3d8f4b4ee2",
            license = "CC BY 4.0", note = "Rasa female model by tinisoft, trained on AI4Bharat Rasa (CC BY 4.0); credit the authors and dataset. https://huggingface.co/tinisoft/piper-ta_IN-rasa_female-medium",
            locale = "ta-IN",
        ),
        researchPiper(
            id = "ta_in_rasa_male", language = VoiceLanguage.TAMIL,
            titleEn = "Tamil - Rasa Male", titleTa = "தமிழ் - ரஸா ஆண் குரல்",
            genderEn = "Male", genderTa = "ஆண்", repo = "tinisoft/piper-ta_IN-rasa_male-medium",
            revision = "0b041f8e882b1e6f41f427169be25bcb0e94f352", stem = "ta_IN-rasa_male-medium",
            modelBytes = 63511037L, modelHash = "0df057808d684ce59e3fd1cb02d6bfd5ef860d14a9e3c515c65ca5c61062ce39",
            configBytes = 7089L, configHash = "b4e9c2b637d80f4a6de1be6ffd6c7ae1bc97a1420698e2bf9df7fedc352488d1",
            license = "CC BY 4.0", note = "Rasa male model by tinisoft, trained on AI4Bharat Rasa (CC BY 4.0); credit the authors and dataset. https://huggingface.co/tinisoft/piper-ta_IN-rasa_male-medium",
            locale = "ta-IN",
        ),
        researchPiper(
            id = "en_in_spicor_research", language = VoiceLanguage.ENGLISH,
            titleEn = "Indian English - SPICOR (research)", titleTa = "இந்திய ஆங்கிலம் - SPICOR (சோதனை)",
            genderEn = "Female", genderTa = "பெண்", repo = "navgurukul-ai-labs/text-to-speech-en-IN-piper",
            revision = "a4ff93ef95684b5dafc3800b99fb78a6b4c30235", stem = "en_IN-dataset=spicor-english-base=ljspeech-epochs=1089",
            modelBytes = 63516050L, modelHash = "e19debae94b70ecc9d22603820373c4dc9bfceb4de8675e1138d2072fca11494",
            configBytes = 4858L, configHash = "108c16883ad72e74f8c1894dd75b045fc955d4c3b338e4a501737cf6c85ce99e",
            license = "AGPL-3.0 • research only", note = "NavGurukul lists AGPL-3.0; the underlying SPICOR dataset and base-model redistribution terms remain unverified. Research candidate only; do not publish this pack without review. https://huggingface.co/navgurukul-ai-labs/text-to-speech-en-IN-piper",
            locale = "en-IN",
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
            downloads = listOf(
                VerifiedVoiceFile(
                    url = "$TTS_MODELS_BASE/vits-piper-en_US-amy-low.tar.bz2",
                    fileName = "vits-piper-en_US-amy-low.tar.bz2",
                    sha256 = "c70f5284a09a7fd4ed203b39b2ff51cac1432b422b852eb647b481dade3cf639",
                    bytes = 67095344L,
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
            downloads = listOf(
                VerifiedVoiceFile(
                    url = "$TTS_MODELS_BASE/vits-piper-en_US-lessac-medium.tar.bz2",
                    fileName = "vits-piper-en_US-lessac-medium.tar.bz2",
                    sha256 = "9e3febfacf0abf4270172d2958bcec246032b7e88efc2720840cc80c93de334e",
                    bytes = 67230653L,
                ),
            ),
            modelPath = "vits-piper-en_US-lessac-medium/en_US-lessac-medium.onnx",
            tokensPath = "vits-piper-en_US-lessac-medium/tokens.txt",
            dataDirPath = "vits-piper-en_US-lessac-medium/espeak-ng-data",
            recommended = true,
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
            downloads = listOf(
                VerifiedVoiceFile(
                    url = "$TTS_MODELS_BASE/vits-piper-en_US-libritts_r-medium.tar.bz2",
                    fileName = "vits-piper-en_US-libritts_r-medium.tar.bz2",
                    sha256 = "10dc268f3e371696d721486123e2705a9fc1faa113491979fde4d88dba1f1b1c",
                    bytes = 82038311L,
                ),
            ),
            modelPath = "vits-piper-en_US-libritts_r-medium/en_US-libritts_r-medium.onnx",
            tokensPath = "vits-piper-en_US-libritts_r-medium/tokens.txt",
            dataDirPath = "vits-piper-en_US-libritts_r-medium/espeak-ng-data",
        ),
    )

    fun byId(id: String): SherpaVoicePack? = voices.firstOrNull { it.id == id }

    fun forLanguage(language: VoiceLanguage): List<SherpaVoicePack> =
        voices.filter { it.language == language }
}
