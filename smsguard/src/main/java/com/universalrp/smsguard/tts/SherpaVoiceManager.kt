package com.universalrp.smsguard.tts

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.zip.ZipInputStream
import java.util.concurrent.TimeUnit

/**
 * Downloads, installs, verifies and deletes optional sherpa-onnx voice packs.
 *
 * Voice packs are stored under: context.filesDir/tts_voices/<packId>/
 * A pack is considered installed when its model + tokens + data dir exist.
 */
object SherpaVoiceManager {

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(false)
        .build()

    private val _statuses = MutableStateFlow<Map<String, VoicePackStatus>>(emptyMap())
    val statuses: StateFlow<Map<String, VoicePackStatus>> = _statuses.asStateFlow()

    private val _activeDownloadId = MutableStateFlow<String?>(null)
    val activeDownloadId: StateFlow<String?> = _activeDownloadId.asStateFlow()

    fun voiceRoot(context: Context): File =
        File(context.applicationContext.filesDir, "tts_voices")

    fun voiceDir(context: Context, packId: String): File =
        File(voiceRoot(context), packId)

    fun isInstalled(context: Context, packId: String): Boolean {
        val pack = SherpaVoiceCatalog.byId(packId) ?: return false
        return resolveModelFile(context, pack) != null &&
            resolveTokensFile(context, pack) != null &&
            resolveDataDir(context, pack) != null &&
            (pack.modelType != SherpaModelType.KOKORO || resolveVoicesFile(context, pack) != null)
    }

    fun installedBytes(context: Context, packId: String): Long {
        val dir = voiceDir(context, packId)
        if (!dir.exists()) return 0L
        return dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }

    fun refresh(context: Context) {
        val appCtx = context.applicationContext
        val map = SherpaVoiceCatalog.voices.associate { pack ->
            val installed = isInstalled(appCtx, pack.id)
            pack.id to VoicePackStatus(
                pack = pack,
                state = if (installed) DownloadState.INSTALLED else DownloadState.NOT_INSTALLED,
                installedBytes = if (installed) installedBytes(appCtx, pack.id) else 0L,
            )
        }
        _statuses.value = map
    }

    fun statusOf(packId: String): VoicePackStatus? = _statuses.value[packId]

    suspend fun install(context: Context, packId: String): Result<Unit> = withContext(Dispatchers.IO) {
        val appCtx = context.applicationContext
        val pack = SherpaVoiceCatalog.byId(packId)
            ?: return@withContext Result.failure(IllegalArgumentException("Unknown voice: $packId"))
        if (!_activeDownloadId.compareAndSet(null, packId)) {
            return@withContext Result.failure(IllegalStateException("Another voice download is already in progress"))
        }
        updateStatus(packId) { it.copy(state = DownloadState.DOWNLOADING, bytesDownloaded = 0L, totalBytes = -1L, errorMessage = null) }
        val dir = voiceDir(appCtx, packId)
        val tmpDir = File(voiceRoot(appCtx), ".tmp-$packId-${System.currentTimeMillis()}")
        try {
            tmpDir.mkdirs()
            var downloaded = 0L
            // Reinstalls on this device use the same publisher revision, even after deleting a pack.
            val pins = appCtx.getSharedPreferences("voice_revisions", Context.MODE_PRIVATE)
            val snapshot = if (pack.language == VoiceLanguage.TAMIL) {
                val revision = pins.getString(pack.id, null) ?: "main"
                val request = Request.Builder().url(TamilVoiceSnapshot.metadataUrl(revision)).build()
                client.newCall(request).execute().use { response ->
                    check(response.isSuccessful) { "Cannot verify voice metadata: HTTP ${response.code}" }
                    TamilVoiceSnapshot(JSONObject(requireNotNull(response.body).string()), revision)
                }
            } else null
            val files = pack.downloads.map { spec ->
                if (spec.url == null) requireNotNull(snapshot).resolve(spec.fileName)
                else VerifiedVoiceFile(spec.fileName, spec.url, requireNotNull(spec.bytes), requireNotNull(spec.sha256))
            }
            for (file in files) {
                downloaded = downloadFile(pack, file, tmpDir, downloaded)
            }
            // Post-processing: generate tokens.txt for raw Piper model if needed.
            ensureTokensFile(pack, tmpDir)
            // Patch sherpa-onnx metadata into raw Piper ONNX models (prevents native exit/crash).
            ensureOnnxMetadata(pack, tmpDir)

            // Move into place atomically-ish.
            if (dir.exists()) dir.deleteRecursively()
            if (!tmpDir.renameTo(dir)) {
                // Fallback copy (cross-device or other rename issue)
                tmpDir.copyRecursively(dir, overwrite = true)
                tmpDir.deleteRecursively()
            }

            // Final verification.
            val ok = isInstalled(appCtx, packId)
            if (!ok) {
                dir.deleteRecursively()
                throw IllegalStateException("Downloaded files are incomplete for ${pack.titleEn}")
            }
            if (snapshot != null) pins.edit().putString(pack.id, snapshot.revision).apply()
            val size = installedBytes(appCtx, packId)
            updateStatus(packId) {
                it.copy(state = DownloadState.INSTALLED, bytesDownloaded = size, totalBytes = size, errorMessage = null, installedBytes = size)
            }
            Result.success(Unit)
        } catch (e: Exception) {
            tmpDir.deleteRecursively()
            // Do not delete an existing good install on a failed update attempt.
            val installed = isInstalled(appCtx, packId)
            updateStatus(packId) {
                it.copy(
                    state = if (installed) DownloadState.INSTALLED else DownloadState.FAILED,
                    errorMessage = e.message ?: e.javaClass.simpleName,
                    installedBytes = if (installed) installedBytes(appCtx, packId) else 0L,
                )
            }
            Result.failure(e)
        } finally {
            _activeDownloadId.value = null
        }
    }

    private fun downloadFile(
        pack: SherpaVoicePack,
        spec: VerifiedVoiceFile,
        targetDir: File,
        alreadyDownloaded: Long,
    ): Long {
        val outFile = File(targetDir, spec.fileName)
        val request = Request.Builder().url(spec.url).build()
        client.newCall(request).execute().use { response ->
            check(response.isSuccessful) { "HTTP ${response.code} for ${spec.fileName}" }
            requireNotNull(response.body).byteStream().use { input ->
                FileOutputStream(outFile).use { output ->
                    spec.copyVerified(input, output) { read ->
                        updateStatus(pack.id) {
                            it.copy(state = DownloadState.DOWNLOADING, bytesDownloaded = alreadyDownloaded + read,
                                totalBytes = alreadyDownloaded + spec.bytes)
                        }
                    }
                    output.fd.sync()
                }
            }
        }
        // Only verified bytes can reach an archive reader or model post-processing.
        when {
            spec.fileName.endsWith(".tar.bz2") -> extractTarBz2(outFile, targetDir)
            spec.fileName.endsWith(".zip") -> extractZip(outFile, targetDir)
            else -> return alreadyDownloaded + spec.bytes
        }
        outFile.delete()
        return alreadyDownloaded + spec.bytes
    }

    private fun extractZip(archive: File, targetDir: File) {
        ZipInputStream(archive.inputStream().buffered()).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                val file = safeResolve(targetDir, entry.name)
                if (entry.isDirectory) file.mkdirs() else {
                    file.parentFile?.mkdirs()
                    file.outputStream().use { zip.copyTo(it) }
                }
            }
        }
    }

    private fun ensureTokensFile(pack: SherpaVoicePack, dir: File) {
        val tokens = File(dir, pack.tokensPath)
        if (tokens.exists() && tokens.length() > 0) return
        val configFile = if (pack.configJsonPath.isNotBlank()) File(dir, pack.configJsonPath) else null
        if (configFile != null && configFile.exists()) {
            val text = generateTokensText(configFile.readText())
            if (text.isNotBlank()) {
                tokens.parentFile?.mkdirs()
                tokens.writeText(text)
            }
        }
    }

    /**
     * Raw Piper ONNX models (e.g. from HuggingFace) do not include the sherpa-onnx
     * metadata that OfflineTtsVitsModel expects (comment="piper", n_speakers, sample_rate,
     * language, voice, has_espeak, ...). sherpa-onnx exits the process when required metadata
     * is missing, which looks like "app auto closed".
     *
     * We append the required metadata_props to the ONNX protobuf file (field 14, repeated
     * StringStringEntryProto). ONNX Runtime uses the last value for duplicate keys, so
     * appending is safe even if the model already has some metadata.
     */
    fun ensureOnnxMetadata(pack: SherpaVoicePack, dir: File) {
        if (pack.modelType != SherpaModelType.VITS_PIPER) return
        // Only patch raw Piper models that we downloaded as separate onnx+json (HF-style).
        // Pre-packaged sherpa-onnx tts-models archives already contain proper metadata.
        if (pack.configJsonPath.isBlank()) return
        val modelFile = File(dir, pack.modelPath)
        if (!modelFile.exists() || modelFile.length() < 16) return
        val marker = File(modelFile.parentFile, modelFile.name + ".sherpa_meta_v1")
        if (marker.exists()) return

        val configFile = File(dir, pack.configJsonPath)
        val configJson = if (configFile.exists()) {
            runCatching { configFile.readText() }.getOrNull()
        } else null

        val meta = buildPiperMetadata(pack, configJson)
        if (meta.isEmpty()) return

        val patch = buildMetadataPropsBytes(meta)
        // Append to a temp copy then rename (atomic-ish, and avoids corrupting original on failure).
        val tmp = File(modelFile.parentFile, modelFile.name + ".meta_tmp")
        try {
            FileInputStream(modelFile).use { input ->
                FileOutputStream(tmp).use { output ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        output.write(buf, 0, n)
                    }
                    output.write(patch)
                    output.fd.sync()
                }
            }
            if (!tmp.renameTo(modelFile)) {
                // Fallback: overwrite in place
                FileInputStream(tmp).use { input ->
                    FileOutputStream(modelFile).use { output ->
                        val buf = ByteArray(64 * 1024)
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            output.write(buf, 0, n)
                        }
                        output.fd.sync()
                    }
                }
                tmp.delete()
            }
            runCatching { marker.writeText("ok") }
        } finally {
            if (tmp.exists()) runCatching { tmp.delete() }
        }
    }

    private fun buildPiperMetadata(pack: SherpaVoicePack, configJson: String?): LinkedHashMap<String, String> {
        val meta = linkedMapOf<String, String>()
        meta["model_type"] = "vits"
        meta["comment"] = "piper"
        meta["version"] = "1"
        meta["has_g2pw"] = "0"

        var sampleRate = 22050
        var numSpeakers = 1
        var langCode = when (pack.language) {
            VoiceLanguage.TAMIL -> "ta_IN"
            VoiceLanguage.ENGLISH -> "en_US"
        }
        var espeakVoice = when (pack.language) {
            VoiceLanguage.TAMIL -> "ta"
            VoiceLanguage.ENGLISH -> "en-us"
        }
        var phonemeType = "espeak"

        if (!configJson.isNullOrBlank()) {
            runCatching {
                val json = JSONObject(configJson)
                sampleRate = json.optJSONObject("audio")?.optInt("sample_rate", sampleRate) ?: sampleRate
                if (sampleRate == 22500) sampleRate = 22050
                numSpeakers = json.optInt("num_speakers", numSpeakers)
                phonemeType = json.optString("phoneme_type", phonemeType)
                val langObj = json.optJSONObject("language")
                val codeFromLang = langObj?.optString("code").orEmpty()
                if (codeFromLang.isNotBlank()) {
                    langCode = codeFromLang
                }
                val espeakObj = json.optJSONObject("espeak")
                val espeakVoiceFromConfig = espeakObj?.optString("voice").orEmpty()
                val langCodeField = json.optString("lang_code", "")
                espeakVoice = when {
                    langCodeField.isNotBlank() -> langCodeField
                    espeakVoiceFromConfig.isNotBlank() -> espeakVoiceFromConfig
                    else -> langCode
                }
            }
        }

        if (espeakVoice == "pt-PT") espeakVoice = "pt"

        val hasEspeak = !(phonemeType == "pinyin" && (espeakVoice == "zh" || langCode.startsWith("zh")))
        val hasG2pw = phonemeType == "pinyin" && (espeakVoice == "zh" || langCode.startsWith("zh"))

        meta["has_espeak"] = if (hasEspeak) "1" else "0"
        meta["has_g2pw"] = if (hasG2pw) "1" else "0"
        meta["n_speakers"] = numSpeakers.toString()
        meta["sample_rate"] = sampleRate.toString()
        meta["language"] = languageDisplayName(langCode)
        meta["voice"] = espeakVoice
        // add_blank is used by some models; Piper models default to 1 in practice.
        // Leave it out to let the model's own value stand if present; sherpa reads default 1.
        return meta
    }

    private fun languageDisplayName(code: String): String {
        val base = code.lowercase().substringBefore('_').substringBefore('-')
        return when (base) {
            "ta" -> "Tamil"
            "en" -> "English"
            "hi" -> "Hindi"
            "ml" -> "Malayalam"
            "te" -> "Telugu"
            "kn" -> "Kannada"
            "mr" -> "Marathi"
            "bn" -> "Bengali"
            "gu" -> "Gujarati"
            "pa" -> "Punjabi"
            "ur" -> "Urdu"
            "es" -> "Spanish"
            "fr" -> "French"
            "de" -> "German"
            "it" -> "Italian"
            "pt" -> "Portuguese"
            "ru" -> "Russian"
            "ja" -> "Japanese"
            "ko" -> "Korean"
            "zh" -> "Chinese"
            "ar" -> "Arabic"
            else -> base.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
        }
    }

    /**
     * Encode metadata_props (ONNX ModelProto field 14, repeated StringStringEntryProto)
     * as protobuf wire bytes. Each entry is:
     *   tag(14, wire2) + len(entry) + tag(1,wire2)+len(key)+key + tag(2,wire2)+len(value)+value
     */
    private fun buildMetadataPropsBytes(meta: Map<String, String>): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        for ((key, value) in meta) {
            val keyBytes = key.toByteArray(Charsets.UTF_8)
            val valueBytes = value.toByteArray(Charsets.UTF_8)
            val entry = java.io.ByteArrayOutputStream()
            // field 1 (key), wire type 2
            entry.write(0x0a)
            writeVarint(entry, keyBytes.size)
            entry.write(keyBytes)
            // field 2 (value), wire type 2
            entry.write(0x12)
            writeVarint(entry, valueBytes.size)
            entry.write(valueBytes)
            val entryBytes = entry.toByteArray()
            // field 14 (metadata_props), wire type 2 => tag = (14<<3)|2 = 114 = 0x72
            out.write(0x72)
            writeVarint(out, entryBytes.size)
            out.write(entryBytes)
        }
        return out.toByteArray()
    }

    private fun writeVarint(out: java.io.OutputStream, value: Int) {
        var v = value
        while (v and 0x7F.inv() != 0) {
            out.write((v and 0x7F) or 0x80)
            v = v ushr 7
        }
        out.write(v)
    }

    /**
     * Generate sherpa-onnx Piper tokens.txt content from a Piper .onnx.json config.
     * Mirrors the official sherpa-onnx scripts/piper/add_meta_data.py logic.
     */
    fun generateTokensText(configJson: String): String {
        val json = JSONObject(configJson)
        val idMap = json.optJSONObject("phoneme_id_map") ?: return ""
        val isLt = json.optJSONObject("language")?.optString("code") == "lt_LT"
        val lines = mutableListOf<String>()
        val keys = idMap.keys().asSequence().toList()
        for (k in keys) {
            if (k == "\n") continue
            if (k.length > 1) continue
            val raw = idMap.get(k)
            val id = when (raw) {
                is Int -> raw
                is Long -> raw.toInt()
                is org.json.JSONArray -> if (raw.length() > 0) raw.optInt(0) else continue
                is Number -> raw.toInt()
                else -> continue
            }
            val resolved = if (isLt && k == "ʂ") {
                idMap.optJSONArray("s")?.optInt(0) ?: id
            } else id
            lines.add("$k $resolved")
        }
        if (lines.isEmpty()) return ""
        return lines.joinToString("\n") + "\n"
    }

    fun delete(context: Context, packId: String) {
        val dir = voiceDir(context.applicationContext, packId)
        dir.deleteRecursively()
        updateStatus(packId) {
            it.copy(state = DownloadState.NOT_INSTALLED, bytesDownloaded = 0L, totalBytes = -1L, errorMessage = null, installedBytes = 0L)
        }
    }

    /**
     * Ensure an installed pack has tokens.txt and sherpa-onnx ONNX metadata.
     * Safe to call repeatedly (idempotent). Used to repair packs installed by older versions.
     */
    fun ensureReady(context: Context, pack: SherpaVoicePack) {
        val dir = voiceDir(context.applicationContext, pack.id)
        if (!dir.exists()) return
        runCatching { ensureTokensFile(pack, dir) }
        runCatching { ensureOnnxMetadata(pack, dir) }
    }

    fun resolveModelFile(context: Context, pack: SherpaVoicePack): File? =
        resolveFile(context, pack, pack.modelPath)

    fun resolveTokensFile(context: Context, pack: SherpaVoicePack): File? =
        resolveFile(context, pack, pack.tokensPath)

    fun resolveDataDir(context: Context, pack: SherpaVoicePack): File? =
        resolveDir(context, pack, pack.dataDirPath)

    fun resolveVoicesFile(context: Context, pack: SherpaVoicePack): File? =
        if (pack.voicesPath.isBlank()) null else resolveFile(context, pack, pack.voicesPath)

    private fun resolveFile(context: Context, pack: SherpaVoicePack, relative: String): File? {
        val dir = voiceDir(context, pack.id)
        val direct = File(dir, relative)
        if (direct.isFile) return direct
        // Fallback: search by base name inside the voice dir.
        val base = File(relative).name
        return dir.walkTopDown().firstOrNull { it.isFile && it.name == base }
    }

    private fun resolveDir(context: Context, pack: SherpaVoicePack, relative: String): File? {
        val dir = voiceDir(context, pack.id)
        val direct = File(dir, relative)
        if (direct.isDirectory) return direct
        val base = File(relative).name
        return dir.walkTopDown().firstOrNull { it.isDirectory && it.name == base }
    }

    private fun updateStatus(packId: String, transform: (VoicePackStatus) -> VoicePackStatus) {
        _statuses.update { current ->
            val existing = current[packId] ?: SherpaVoiceCatalog.byId(packId)?.let { VoicePackStatus(it) } ?: return@update current
            current + (packId to transform(existing))
        }
    }

    private fun extractTarBz2(archive: File, outputDir: File) {
        FileInputStream(archive).use { fis ->
            BufferedInputStream(fis).use { bis ->
                BZip2CompressorInputStream(bis).use { bzis ->
                    TarArchiveInputStream(bzis).use { tar ->
                        var entry = tar.nextEntry
                        while (entry != null) {
                            val outFile = safeResolve(outputDir, entry.name)
                            if (entry.isDirectory) {
                                outFile.mkdirs()
                            } else {
                                outFile.parentFile?.mkdirs()
                                FileOutputStream(outFile).use { out ->
                                    tar.copyTo(out)
                                }
                            }
                            entry = tar.nextEntry
                        }
                    }
                }
            }
        }
    }

    private fun safeResolve(root: File, entryName: String): File {
        val normalized = entryName.replace('\\', '/')
        val out = File(root, normalized).canonicalFile
        val rootCanon = root.canonicalFile
        if (!out.path.startsWith(rootCanon.path + File.separator) && out != rootCanon) {
            throw IllegalStateException("Blocked unsafe archive entry: $entryName")
        }
        return out
    }
}
