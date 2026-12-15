package com.universalrp.smartfiles.core

/** The words another person gets when the address of the Wi-Fi transfer is sent to them. */
object WifiInvite {
    /**
     * The address stands alone on the first line, so that a message app turns it into a link
     * that can be pressed. With [code] null the code is left out, and whoever gets the message
     * has to ask for it.
     */
    fun text(url: String, code: String?, tamil: Boolean): String {
        val lines = ArrayList<String>()
        lines.add(url.trim())
        lines.add(
            if (tamil) "ஸ்மார்ட் கோப்பு மேலாளர், வைஃபை பரிமாற்றம். அதே வைஃபையில் உள்ள கருவியில் இந்த முகவரியை அழுத்தவும்; அது உலாவியில் திறக்கும்."
            else "Smart File Manager, Wi-Fi transfer. Press the address on a device that is on the same Wi-Fi; it opens in the browser.",
        )
        val digits = code?.filter { it.isDigit() }.orEmpty()
        lines.add(
            if (digits.isNotEmpty()) (if (tamil) "குறியீடு: " else "Code: ") + digits.chunked(3).joinToString(" ")
            else if (tamil) "அது ஆறு இலக்கக் குறியீட்டைக் கேட்கும்; அதை என்னிடம் கேளுங்கள்."
            else "It asks for a six-digit code; ask me for it.",
        )
        return lines.joinToString("\n")
    }
}
