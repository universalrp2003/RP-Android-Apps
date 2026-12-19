package com.universalrp.speechengine

internal object Review {
    // Flag, never silently truncate: repetition can also be intentional speech.
    private val loop=Regex("""(\S{2,16})\1{4,}|(?:^|\s)(\S+(?:\s+\S+){0,3})(?:\s+\2){3,}(?=\s|$)""")
    fun suspicious(text:String)=loop.containsMatchIn(text)
    private val defaults=mapOf("வாடக்கம்" to "வணக்கம்", "மலை பெய்தது" to "மழை பெய்தது")
    fun suggest(text:String, personal:Map<String,String>):String {
        val rules=(defaults+personal).filterKeys { it.isNotBlank() }
        val alternatives=rules.keys.sortedByDescending { it.length }.joinToString("|"){Regex.escape(it)}
        val edge="[\\p{L}\\p{M}\\p{N}]"
        return Regex("(?<!$edge)($alternatives)(?!$edge)").replace(text){rules.getValue(it.value)}
    }
}
