package com.universalrp.smartfiles.core

/** The words another person gets when the address of the Wi-Fi transfer is sent to them. */
object WifiInvite {
    /** The page of the official website that goes on to the phone: `site/wifi.html`. */
    const val PAGE = "wifi.html"

    private val plain = Regex("""http://(\d{1,3})\.(\d{1,3})\.(\d{1,3})\.(\d{1,3}):(\d{4,5})""")

    /**
     * A link that a message app shows as one link. Of the phone's own address WhatsApp made a
     * link of the four numbers only, without the port after them, so a press opened nothing
     * (owner's phone, 15 December 2026). An https address with a name is linked whole. The page behind it
     * reads the part after `#` inside the browser and goes on to the phone; that part is never
     * sent to the website.
     *
     * Null when [url] is not an address the page accepts: a home network (10.x, 172.16 to
     * 172.31, 192.168.x) and a port from 1024 up. The same rule stands in `site/wifi.html`.
     */
    fun link(site: String, url: String): String? {
        val parts = plain.matchEntire(url.trim())?.groupValues?.drop(1) ?: return null
        val n = parts.map { it.toIntOrNull() ?: return null }
        if (n.indices.any { n[it].toString() != parts[it] }) return null
        if (n.take(4).any { it > 255 } || n[4] !in 1024..65535) return null
        val home = n[0] == 10 || (n[0] == 172 && n[1] in 16..31) || (n[0] == 192 && n[1] == 168)
        if (!home) return null
        return site.trimEnd('/') + "/" + PAGE + "#" + n.joinToString("-")
    }

    /**
     * The link stands alone on the first line. The plain address follows for a device without
     * internet, where the website's page cannot load. With [code] null the code is left out,
     * and whoever gets the message has to ask for it.
     */
    fun text(site: String, url: String, code: String?, tamil: Boolean): String {
        val address = url.trim()
        val link = link(site, address)
        val lines = ArrayList<String>()
        lines.add(link ?: address)
        lines.add(
            if (tamil) "ஸ்மார்ட் கோப்பு மேலாளர், வைஃபை பரிமாற்றம். அதே வைஃபையில் உள்ள கருவியில் மேலே உள்ள இணைப்பை அழுத்தவும்; போனின் பக்கம் உலாவியில் திறக்கும்."
            else "Smart File Manager, Wi-Fi transfer. Press the link above on a device that is on the same Wi-Fi; the phone's page opens in the browser.",
        )
        val digits = code?.filter { it.isDigit() }.orEmpty()
        lines.add(
            if (digits.isNotEmpty()) (if (tamil) "குறியீடு: " else "Code: ") + digits.chunked(3).joinToString(" ")
            else if (tamil) "அது ஆறு இலக்கக் குறியீட்டைக் கேட்கும்; அதை என்னிடம் கேளுங்கள்."
            else "It asks for a six-digit code; ask me for it.",
        )
        if (link != null) lines.add(
            (if (tamil) "இணைப்பு திறக்காவிட்டால், உலாவியில் இதை எழுதவும்: " else "If the link does not open, type this into the browser: ") + address,
        )
        return lines.joinToString("\n")
    }
}
