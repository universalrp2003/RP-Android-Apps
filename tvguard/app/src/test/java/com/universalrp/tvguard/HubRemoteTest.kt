package com.universalrp.tvguard

import com.universalrp.tvguard.web.HubApp
import com.universalrp.tvguard.web.HubRemote
import com.universalrp.tvguard.web.HubRemote.Point
import com.universalrp.tvguard.web.LocalWebTransferServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The browser remote. The page showed four fixed app buttons, the same on every TV; these checks
 * hold the replacement to its promises: the list comes from the TV, every command sent to a shell
 * is built here from numbers and fixed words, and nothing a browser sends is repeated back.
 */
class HubRemoteTest {
    private val assets = File("src/main/assets/hub")
    private val template = File(assets, "remote.html").readText()

    @Test
    fun theAppListIsWhateverThisTvHasAndNothingElse() {
        val first = HubRemote.cardHtml(template, "Living room", listOf(HubApp("com.example.one", "One")))
        val second = HubRemote.cardHtml(template, "Bedroom", listOf(HubApp("org.sample.two", "Two"), HubApp("org.sample.three", "Three")))
        assertTrue(first.contains("data-app=\"com.example.one\""))
        assertFalse(first.contains("org.sample.two"))
        assertTrue(second.contains("data-app=\"org.sample.two\"") && second.contains("data-app=\"org.sample.three\""))
        assertFalse(second.contains("com.example.one"))
        assertTrue(first.contains("Living room") && second.contains("Bedroom"))
        // No app of one particular TV is written into the page or the server any more.
        val sources = template + File(assets, "remote.js").readText() +
            File("src/main/java/com/universalrp/tvguard/web/LocalWebTransferServer.kt").readText()
        listOf("smarttube", "youtube", "duckduckgo", "firefox", "chrome").forEach {
            assertFalse(it, sources.lowercase().contains(it))
        }
        // A TV with no other app still gets a valid card with Android's settings in it.
        val empty = HubRemote.cardHtml(template, "TV", emptyList())
        assertTrue(empty.contains("data-app=\"settings\""))
        assertFalse(empty.contains("<!--"))
    }

    @Test
    fun appNamesCannotBreakOutOfThePage() {
        val hostile = HubApp("com.example.app", "\"><script>alert(1)</script><b title='")
        val html = HubRemote.appsHtml(listOf(hostile))
        assertFalse(html.contains("<script"))
        assertFalse(html.contains("<b "))
        assertTrue(html.contains("&lt;script&gt;"))
        assertTrue(html.contains("/api/icon?pkg=com.example.app"))
        // A package without a readable name is shown by its package name, not as an empty button.
        assertTrue(HubRemote.appsHtml(listOf(HubApp("com.example.blank", " "))).contains("<span>com.example.blank</span>"))
    }

    @Test
    fun aMissingPageIsReportedInsteadOfServedBroken() {
        val html = HubRemote.cardHtml("", "TV", listOf(HubApp("a.b", "A")))
        assertTrue(html.startsWith("<div class=\"card\">") && html.endsWith("</div>"))
        assertTrue(html.contains("missing"))
    }

    @Test
    fun thePageAndItsScriptAgreeOnWhatTheyAreCalled() {
        val script = File(assets, "remote.js").readText()
        Regex("getElementById\\('([A-Za-z]+)'\\)").findAll(script).map { it.groupValues[1] }.forEach { id ->
            assertTrue("remote.html has no id=\"$id\"", template.contains("id=\"$id\""))
        }
        listOf("/api/key?code=", "/api/text?text=", "/api/launch?app=", "/api/pointer?", "/api/power?action=").forEach {
            assertTrue(it, script.contains(it))
        }
        assertTrue(template.contains("data-power=\"restart\"") && template.contains("data-power=\"off\""))
        assertTrue(template.contains("<!--APPS-->") && template.contains("<!--TV-->"))
        // Both files are placed inside a tag of the page, so neither may close that tag.
        assertFalse(script.contains("</script", ignoreCase = true))
        assertFalse(File(assets, "remote.css").readText().contains("</style", ignoreCase = true))
    }

    @Test
    fun keysBecomeFixedCommandsAndOnlyRealKeyCodesAreAccepted() {
        assertEquals("input keyevent 23", HubRemote.keyCommand(23, longPress = false))
        assertEquals("input keyevent --longpress 23", HubRemote.keyCommand(23, longPress = true))
        listOf(0, -1, 321, Int.MAX_VALUE).forEach { assertNull(it.toString(), HubRemote.keyCommand(it, false)) }
        Regex("data-key=\"(\\d+)\"").findAll(template).map { it.groupValues[1].toInt() }.forEach {
            assertTrue(it.toString(), HubRemote.validKeyCode(it))
        }
    }

    @Test
    fun onlyTextTheTvCanTypeIsSent() {
        assertTrue(HubRemote.typeable("tamil songs 2026 & more?"))
        assertEquals("tamil%ssongs", HubRemote.textArgument("tamil songs"))
        assertFalse(HubRemote.typeable(""))
        assertFalse("Tamil letters are refused with a reason, not half typed", HubRemote.typeable("தமிழ்"))
        assertFalse(HubRemote.typeable("line\nbreak"))
        assertFalse(HubRemote.typeable("a".repeat(HubRemote.MAX_TEXT + 1)))
        assertTrue(HubRemote.typeable("a".repeat(HubRemote.MAX_TEXT)))
    }

    @Test
    fun thePointerStaysOnTheScreen() {
        val centre = Point(960, 540)
        assertEquals(Point(970, 520), HubRemote.movePointer(centre, 10, -20, 1920, 1080))
        assertEquals(Point(0, 0), HubRemote.movePointer(centre, -5000, -5000, 1920, 1080))
        assertEquals(Point(1919, 1079), HubRemote.movePointer(centre, Int.MAX_VALUE, Int.MAX_VALUE, 1920, 1080))
        assertEquals(Point(0, 0), HubRemote.movePointer(Point(0, 0), Int.MIN_VALUE, Int.MIN_VALUE, 1920, 1080))
        assertEquals("input tap 970 520", HubRemote.tapCommand(Point(970, 520)))
        assertEquals("input swipe 970 520 970 520 700", HubRemote.holdCommand(Point(970, 520)))
    }

    @Test
    fun aScrollIsAShortDragThatStartsAndEndsOnTheScreen() {
        assertEquals("input swipe 960 540 960 720 220", HubRemote.scrollCommand(Point(960, 540), 180, 1080))
        assertEquals("input swipe 960 540 960 360 220", HubRemote.scrollCommand(Point(960, 540), -180, 1080))
        // Near an edge the drag is shifted, not cut short or sent off the screen.
        assertEquals("input swipe 5 1079 5 899 220", HubRemote.scrollCommand(Point(5, 1079), -180, 1080))
        assertEquals("input swipe 5 899 5 1079 220", HubRemote.scrollCommand(Point(5, 1079), 180, 1080))
        assertEquals("input swipe 5 180 5 0 220", HubRemote.scrollCommand(Point(5, 0), -180, 1080))
        // A wild number is at most under half a screen; a tremble is nothing.
        assertEquals("input swipe 960 540 960 1026 220", HubRemote.scrollCommand(Point(960, 540), 999_999, 1080))
        assertNull(HubRemote.scrollCommand(Point(960, 540), 5, 1080))
    }

    @Test
    fun powerAcceptsTwoWordsAndNothingElse() {
        assertEquals("svc power reboot || reboot", HubRemote.powerCommand("restart"))
        assertEquals("svc power shutdown || reboot -p", HubRemote.powerCommand("off"))
        listOf("", "Restart", "off; rm -rf /", "reboot", "bootloader").forEach {
            assertNull(it, HubRemote.powerCommand(it))
        }
    }

    @Test
    fun openingAnAppThroughAShellNamesOneActivityOnly() {
        assertEquals(
            "am start -a android.intent.action.MAIN -c android.intent.category.LEANBACK_LAUNCHER -n 'com.example.tv/com.example.tv.Main\$Tv' -f 0x10200000",
            HubRemote.startCommand("com.example.tv/com.example.tv.Main\$Tv", leanback = true)
        )
        assertTrue(HubRemote.startCommand("a.b/.Main", leanback = false)!!.contains("category.LAUNCHER "))
        listOf("a.b", "a.b/c d", "a.b/c;reboot", "a.b/c'x", "\$(reboot)/x", "a.b/c\nd").forEach {
            assertNull(it, HubRemote.startCommand(it, leanback = false))
        }
    }

    @Test
    fun anAppThatAndroidWouldSilentlyNotOpenIsNotReportedAsOpened() {
        // Before Android 10 nothing stops it.
        assertTrue(HubRemote.canStartActivities(sdk = 28, inFront = false, overlayAllowed = false))
        // From Android 10: only while TV Guard is on screen, or with "Display over other apps".
        assertFalse(HubRemote.canStartActivities(sdk = 29, inFront = false, overlayAllowed = false))
        assertTrue(HubRemote.canStartActivities(sdk = 34, inFront = true, overlayAllowed = false))
        assertTrue(HubRemote.canStartActivities(sdk = 34, inFront = false, overlayAllowed = true))
    }

    @Test
    fun aPageFromAnotherSiteCannotPressButtons() {
        val host = "192.168.1.20:8080"
        assertTrue(HubRemote.sameOrigin(mapOf("host" to host, "origin" to "http://192.168.1.20:8080")))
        assertTrue("typed by hand or sent by a script: no Origin", HubRemote.sameOrigin(mapOf("host" to host)))
        assertFalse(HubRemote.sameOrigin(mapOf("host" to host, "origin" to "https://example.com")))
        assertFalse(HubRemote.sameOrigin(mapOf("host" to host, "origin" to "http://192.168.1.20:9090")))
        assertFalse(HubRemote.sameOrigin(mapOf("host" to host, "origin" to "null")))
        assertFalse(HubRemote.sameOrigin(mapOf("origin" to "http://192.168.1.20:8080")))
        assertFalse(HubRemote.sameOrigin(mapOf("host" to host, "sec-fetch-site" to "cross-site")))
        assertTrue(HubRemote.sameOrigin(mapOf("host" to host, "sec-fetch-site" to "same-origin", "origin" to "http://$host")))
    }

    @Test
    fun everythingThatChangesTheTvNeedsAPost() {
        listOf("/api/key", "/api/text", "/api/launch", "/api/power", "/api/pointer", "/api/install",
            "/api/screenshot", "/api/boost", "/delete", "/upload").forEach {
            assertTrue(it, it in HubRemote.POST_ONLY)
        }
        listOf("/", "/download", "/view", "/api/icon").forEach { assertFalse(it, it in HubRemote.POST_ONLY) }
        val form = LocalWebTransferServer.deleteFormHtml("My%20file.apk")
        assertTrue(form.contains("method=\"POST\"") && form.contains("action=\"/delete?file=My%20file.apk\""))
        assertTrue("deleting asks first", form.contains("confirm("))
        assertFalse(form.contains("<a "))
    }

    @Test
    fun repliesNeverRepeatWhatTheBrowserSent() {
        assertEquals("{\"success\":true}", HubRemote.reply(true))
        assertEquals("{\"success\":true}", HubRemote.reply(true, "input"))
        assertEquals("{\"success\":false}", HubRemote.reply(false))
        assertEquals("{\"success\":false,\"error\":\"not-found\"}", HubRemote.reply(false, "not-found"))
        assertEquals("{\"success\":false,\"error\":\"xinjectedtrue\"}", HubRemote.reply(false, "x\",\"injected\":true"))
    }
}
