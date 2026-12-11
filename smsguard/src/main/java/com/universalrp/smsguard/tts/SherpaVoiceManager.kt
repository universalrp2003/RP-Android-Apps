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
import java.security.MessageDigest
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
        .followSslRedirects(true)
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
        if (_activeDownloadId.value != null) {
            return@withContext Result.failure(IllegalStateException("Another voice download is already in progress"))
        }
        _activeDownloadId.value = packId
        updateStatus(packId) { it.copy(state = DownloadState.DOWNLOADING, bytesDownloaded = 0L, totalBytes = -1L, errorMessage = null) }
        val dir = voiceDir(appCtx, packId)
        val tmpDir = File(voiceRoot(appCtx), ".tmp-$packId-${System.currentTimeMillis()}")
        try {
            tmpDir.mkdirs()
            var downloaded = 0L
            for (file in pack.downloads) {
                downloaded = downloadFile(appCtx, pack, file, tmpDir, downloaded)
            }
            // Post-processing: generate tokens.txt for raw Piper model if needed.
            ensureTokensFile(pack, tmpDir)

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
        context: Context,
        pack: SherpaVoicePack,
        spec: VoiceDownloadFile,
        targetDir: File,
        alreadyDownloaded: Long,
    ): Long {
        val outFile = File(targetDir, spec.fileName)
        outFile.parentFile?.mkdirs()
        val urls = buildUrlCandidates(pack, spec).toMutableList()
        var lastError: Exception? = null
        val attempted = urls.distinct().toMutableList()
        val hfExtra = if (spec.url.contains("huggingface.co")) discoverHuggingFaceUrls(spec) else emptyList()
        for (extra in hfExtra) {
            if (extra !in attempted) attempted.add(extra)
        }
        for (url in attempted) {
            try {
                val req = Request.Builder().url(url).get().build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        throw IllegalStateException("HTTP ${resp.code} for ${spec.fileName}")
                    }
                    val body = resp.body ?: throw IllegalStateException("Empty response for ${spec.fileName}")
                    val total = body.contentLength()
                    var read = alreadyDownloaded
                    body.byteStream().use { input ->
                        FileOutputStream(outFile).use { output ->
                            val buf = ByteArray(64 * 1024)
                            while (true) {
                                val n = input.read(buf)
                                if (n < 0) break
                                output.write(buf, 0, n)
                                read += n
                                updateStatus(pack.id) {
                                    it.copy(
                                        state = DownloadState.DOWNLOADING,
                                        bytesDownloaded = read,
                                        totalBytes = if (total > 0) alreadyDownloaded + total else -1L,
                                    )
                                }
                            }
                            output.fd.sync()
                        }
                    }
                }
                if (spec.sha256 != null) {
                    val actual = sha256Hex(outFile)
                    if (!actual.equals(spec.sha256, ignoreCase = true)) {
                        outFile.delete()
                        throw IllegalStateException("Checksum mismatch for ${spec.fileName}")
                    }
                }
                if (spec.extractTarBz2) {
                    extractTarBz2(outFile, targetDir)
                    outFile.delete() // remove archive after extraction
                }
                return _statuses.value[pack.id]?.bytesDownloaded ?: alreadyDownloaded
            } catch (e: Exception) {
                lastError = e
                outFile.delete()
            }
        }
        throw lastError ?: IllegalStateException("Download failed for ${spec.fileName}")
    }

    /**
     * Best-effort: query the HuggingFace tree API to find the actual .onnx/.json file.
     * This makes downloads resilient when a repo's file naming differs from the README.
     */
    private fun discoverHuggingFaceUrls(spec: VoiceDownloadFile): List<String> {
        return try {
            // spec.url looks like:
            // https://huggingface.co/<owner>/<repo>/resolve/main/<folder>/<file>?download=true
            val marker = "/resolve/main/"
            val idx = spec.url.indexOf(marker)
            if (idx < 0) return emptyList()
            val repoBase = spec.url.substring(0, idx) // https://huggingface.co/<owner>/<repo>
            val after = spec.url.substring(idx + marker.length).substringBefore("?")
            val folder = after.substringBeforeLast('/', "")
            if (folder.isBlank()) return emptyList()
            val repoPath = repoBase.removePrefix("https://huggingface.co/")
            val listUrl = "https://huggingface.co/api/models/$repoPath/tree/main/$folder"
            val req = Request.Builder().url(listUrl).get().build()
            val body = client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return emptyList()
                resp.body?.string().orEmpty()
            }
            // Find matching file by extension
            val wantJson = spec.fileName.endsWith(".onnx.json")
            val wantOnnx = spec.fileName.endsWith(".onnx") && !wantJson
            val regex = """"path"\s*:\s*"([^"]+)"""".toRegex()
            val paths = regex.findAll(body).map { it.groupValues[1] }.toList()
            val match = when {
                wantJson -> paths.firstOrNull { it.endsWith(".onnx.json") && !it.endsWith(".ckpt") }
                wantOnnx -> paths.firstOrNull { it.endsWith(".onnx") && !it.endsWith(".onnx.json") }
                else -> null
            } ?: return emptyList()
            listOf("https://huggingface.co/$repoPath/resolve/main/$match?download=true")
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun buildUrlCandidates(pack: SherpaVoicePack, spec: VoiceDownloadFile): List<String> {
        if (pack.id == "ta_in_valluvar_medium" && spec.fileName.endsWith(".onnx")) {
            val base = "https://huggingface.co/Jeyaram-K/piper-tamil-voices/resolve/main"
            return listOf(
                spec.url,
                "$base/ta_IN-ValluvaNeural-medium/ta_IN-ValluvaNeural-medium.onnx?download=true",
                "$base/ta_IN-ValluvaNeural-medium/ta_IN-ValluvaNeural-medium.onnx.onnx?download=true",
                "$base/ta_IN-ValluvaNeural-medium.onnx?download=true",
                "$base/ta_IN-Valluvar-medium/ta_IN-Valluvar-medium.onnx?download=true",
                "$base/ta_IN-Valluvar-medium/ta_IN-Valluvar-medium.onnx.onnx?download=true",
            ).distinct()
        }
        if (pack.id == "ta_in_valluvar_medium" && spec.fileName.endsWith(".onnx.json")) {
            val base = "https://huggingface.co/Jeyaram-K/piper-tamil-voices/resolve/main"
            return listOf(
                spec.url,
                "$base/ta_IN-ValluvaNeural-medium/ta_IN-ValluvaNeural-medium.onnx.json?download=true",
                "$base/ta_IN-Valluvar-medium/ta_IN-Valluvar-medium.onnx.json?download=true",
            ).distinct()
        }
        // Generic fallback for other HF-hosted Tamil piper models: try double-onnx variant.
        if (spec.url.contains("huggingface.co") && spec.fileName.endsWith(".onnx") && !spec.url.contains(".onnx.onnx")) {
            return listOf(spec.url, spec.url.replace(".onnx?download=true", ".onnx.onnx?download=true")).distinct()
        }
        return listOf(spec.url)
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

    private fun sha256Hex(file: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { input ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                md.update(buf, 0, n)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }
}
