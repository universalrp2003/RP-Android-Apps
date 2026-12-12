package com.universalrp.smsguard.tts

import org.json.JSONObject

/** Trust the publisher's HTTPS metadata on first install, never a digest from the download CDN. */
internal class TamilVoiceSnapshot(metadata: JSONObject, requested: String) {
    val revision = metadata.getString("sha")
    private val files = metadata.getJSONArray("siblings")

    init {
        require(revision.matches(commit) && (requested == "main" || requested == revision))
    }

    fun resolve(name: String): VerifiedVoiceFile {
        val names = listOf(name, name.replace("ValluvaNeural", "Valluvar"))
            .flatMap { if (it.endsWith(".onnx")) listOf(it, "$it.onnx") else listOf(it) }
        for (candidate in names.distinct()) {
            val folder = candidate.substringBefore(".onnx")
            for (index in 0 until files.length()) {
                val file = files.getJSONObject(index)
                val path = file.getString("rfilename")
                if (!path.equals("$folder/$candidate", true) && !path.equals(candidate, true)) continue
                val lfs = file.optJSONObject("lfs")
                val hash = if (lfs != null) lfs.getString("sha256") else {
                    require(name.endsWith(".onnx.json")) { "Missing model SHA-256" }
                    file.getString("blobId")
                }
                return VerifiedVoiceFile(name, "$BASE/resolve/$revision/$path?download=true", file.getLong("size"), hash)
            }
        }
        error("No verified metadata for $name")
    }

    companion object {
        private const val BASE = "https://huggingface.co/Jeyaram-K/piper-tamil-voices"
        private val commit = Regex("[0-9a-f]{40}")
        fun metadataUrl(revision: String): String {
            require(revision == "main" || revision.matches(commit))
            return "https://huggingface.co/api/models/Jeyaram-K/piper-tamil-voices/revision/$revision?blobs=true"
        }
    }
}
