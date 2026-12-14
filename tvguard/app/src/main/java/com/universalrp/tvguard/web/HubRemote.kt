package com.universalrp.tvguard.web

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** One app the remote page lists and may open: read from this TV, never a fixed list. */
internal data class HubApp(val packageName: String, val name: String)

/**
 * The rules of the browser remote that need no Android to decide, so a unit test can hold them:
 * which requests are accepted, the exact shell command each one becomes, where the pointer may go,
 * and the page text built from the apps installed on this TV.
 */
internal object HubRemote {
    /** The one entry in the app list that is not an installed app: Android's own settings. */
    const val SETTINGS_ID = "settings"
    const val SETTINGS_COMMAND = "am start -a android.settings.SETTINGS -f 0x10000000"
    const val MAX_TEXT = 500

    /** Requests that change something on the TV. A link, an image tag or a prefetch must not trigger them. */
    val POST_ONLY = setOf(
        "/api/key", "/api/text", "/api/launch", "/api/power", "/api/pointer",
        "/api/install", "/api/screenshot", "/api/boost", "/delete", "/upload"
    )

    data class Point(val x: Int, val y: Int)

    /** Android key codes; anything else is not a key and never reaches a shell. */
    fun validKeyCode(code: Int): Boolean = code in 1..320

    fun keyCommand(code: Int, longPress: Boolean): String? = when {
        !validKeyCode(code) -> null
        longPress -> "input keyevent --longpress $code"
        else -> "input keyevent $code"
    }

    /**
     * Android's `input text` types printable ASCII only. Other letters (Tamil, for one) are dropped
     * or stop the command on many TVs, so they are refused with a reason instead of half typed.
     */
    fun typeable(text: String): Boolean =
        text.isNotEmpty() && text.length <= MAX_TEXT && text.all { it in ' '..'~' }

    /** `input text` reads `%s` as a space; a real space would end the argument. */
    fun textArgument(text: String): String = text.replace(" ", "%s")

    /** The pointer stays on the screen, and one request cannot throw it further than one screen. */
    fun movePointer(current: Point, dx: Int, dy: Int, width: Int, height: Int): Point = Point(
        (current.x + dx.coerceIn(-width, width)).coerceIn(0, max(0, width - 1)),
        (current.y + dy.coerceIn(-height, height)).coerceIn(0, max(0, height - 1))
    )

    fun tapCommand(at: Point): String = "input tap ${at.x} ${at.y}"

    /** A swipe that does not move is how `input` holds a finger down. */
    fun holdCommand(at: Point): String = "input swipe ${at.x} ${at.y} ${at.x} ${at.y} 700"

    /**
     * Drags the screen content by [amount] pixels under the pointer (positive: downwards). The drag
     * is limited to under half a screen and shifted so both of its ends are on the screen.
     */
    fun scrollCommand(at: Point, amount: Int, height: Int): String? {
        val reach = (height * 0.45).toInt()
        val travel = amount.coerceIn(-reach, reach)
        if (abs(travel) < 8) return null
        val start = at.y.coerceIn(max(0, -travel), min(height - 1, height - 1 - travel))
        return "input swipe ${at.x} $start ${at.x} ${start + travel} 220"
    }

    /** `svc power` asks Android for an orderly shutdown; plain `reboot` is the fallback. */
    fun powerCommand(action: String): String? = when (action) {
        "restart" -> "svc power reboot || reboot"
        "off" -> "svc power shutdown || reboot -p"
        else -> null
    }

    private val COMPONENT = Regex("[A-Za-z0-9._]+/[A-Za-z0-9._$]+")

    /** Opens one activity through a privileged shell, for when Android stops a background app from doing it. */
    fun startCommand(component: String, leanback: Boolean): String? {
        if (!COMPONENT.matches(component)) return null
        val category = if (leanback) "LEANBACK_LAUNCHER" else "LAUNCHER"
        return "am start -a android.intent.action.MAIN -c android.intent.category.$category " +
            "-n ${shellQuote(component)} -f 0x10200000"
    }

    /**
     * From Android 10 an app that is not on screen may open another app only if it holds
     * "Display over other apps". Android drops the attempt silently, so it is decided here first
     * rather than reported to the browser as done.
     */
    fun canStartActivities(sdk: Int, inFront: Boolean, overlayAllowed: Boolean): Boolean =
        sdk < 29 || inFront || overlayAllowed

    /**
     * A page from another site, open in the browser of someone on the same Wi-Fi, could otherwise
     * post to this TV's address. Browsers name the sending page in Origin; a request typed by hand
     * or sent by a script on a computer has none and is let through.
     */
    fun sameOrigin(headers: Map<String, String>): Boolean {
        val site = headers["sec-fetch-site"]?.lowercase()
        if (site != null && site != "same-origin" && site != "none") return false
        val origin = headers["origin"] ?: return true
        val host = headers["host"] ?: return false
        return origin.equals("http://$host", ignoreCase = true)
    }

    /** The reply never repeats what the browser sent: the reason is one of a few fixed words. */
    fun reply(success: Boolean, error: String? = null): String =
        if (success || error == null) "{\"success\":$success}"
        else "{\"success\":false,\"error\":\"${error.filter { it.isLetterOrDigit() || it == '-' }}\"}"

    fun appsHtml(apps: List<HubApp>): String = buildString {
        append("<button type=\"button\" class=\"rc-app\" data-app=\"").append(SETTINGS_ID)
        append("\" data-name=\"TV Settings\"><span class=\"rc-app-emoji\">⚙️</span><span>TV Settings</span></button>")
        for (app in apps) {
            val name = htmlEscape(app.name.ifBlank { app.packageName })
            append("<button type=\"button\" class=\"rc-app\" data-app=\"").append(htmlEscape(app.packageName))
            append("\" data-name=\"").append(name).append("\" title=\"").append(name).append("\">")
            append("<img src=\"/api/icon?pkg=").append(hubUrlComponent(app.packageName))
            append("\" alt=\"\" loading=\"lazy\" width=\"44\" height=\"44\">")
            append("<span>").append(name).append("</span></button>")
        }
    }

    /** Fills the page template with this TV's name and this TV's apps. */
    fun cardHtml(template: String, tv: String, apps: List<HubApp>): String =
        if (!template.contains("<!--APPS-->")) {
            "<div class=\"card\"><h3>🎮 TV Remote</h3><p>The remote page is missing from this build.</p></div>"
        } else {
            template.replace("<!--APPS-->", appsHtml(apps)).replace("<!--TV-->", htmlEscape(tv))
        }
}
