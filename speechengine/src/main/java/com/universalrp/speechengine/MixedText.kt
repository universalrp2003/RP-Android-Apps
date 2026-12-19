package com.universalrp.speechengine

/** Conservative display formatting, not a substitute for acoustic code-switch recognition. */
internal object MixedText {
    private val words = mapOf(
        "வாட்ஸ்அப்" to "WhatsApp", "வாட்ஸப்" to "WhatsApp", "வாட்ஸாப்ப்" to "WhatsApp",
        "வாட்சப்" to "WhatsApp", "வாட்ஸ்ஆப்" to "WhatsApp", "மெசேஜ்" to "message",
        "மெஸேஜ்" to "message", "ஈவினிங்" to "evening", "மார்னிங்" to "morning",
        "ஆபீஸ்" to "office", "ஆஃபீஸ்" to "office", "ஆபிஸ்" to "office",
        "மீட்டிங்" to "meeting", "ஈமெயில்" to "email", "போன்" to "phone",
        "வீடியோ" to "video", "யூடியூப்" to "YouTube", "கூகுள்" to "Google",
        "லேப்டாப்" to "laptop", "ஆன்லைன்" to "online", "டவுன்லோட்" to "download"
    )
    private val suffixes = listOf("லிருந்து", "லேயே", "ல", "க்கு", "களில்", "இல்")
    private val tamil = Regex("[஀-௿]+")
    fun format(text:String) = tamil.replace(text) { match ->
        val token = match.value
        words[token] ?: suffixes.firstNotNullOfOrNull { suffix ->
            if (token.endsWith(suffix)) words[token.removeSuffix(suffix)]?.plus(suffix) else null
        } ?: token
    }
}
