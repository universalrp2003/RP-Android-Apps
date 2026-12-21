package com.universalrp.tvguard

import android.content.Intent
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.printToString
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.pressKey
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.universalrp.tvguard.diagnostics.ShizukuDiagnosticsPreferences
import com.universalrp.tvguard.launcher.TvAppCatalog
import com.universalrp.tvguard.settings.TvFeature
import com.universalrp.tvguard.settings.TvFeaturePreferences
import com.universalrp.tvguard.settings.TvFeatureSettings
import com.universalrp.tvguard.ui.MainActivity
import com.universalrp.tvguard.web.LocalWebTransferServer
import java.net.Socket
import java.net.URLEncoder
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Run on a disposable TV emulator. The test APK includes a launchable fixture.
 * The explicit Home intent exercises delivery to the launcher; it does not prove
 * that any OEM will route the physical Home key or assistant keys to this app.
 * Optional feature selections are temporarily reset and restored; favorites and
 * hidden apps are untouched.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class TvRemoteFocusTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private var previousSettings: TvFeatureSettings? = null

    @Before
    fun useLightweightSettings() {
        val preferences = TvFeaturePreferences(compose.activity)
        previousSettings = preferences.load()
        preferences.save(TvFeatureSettings())
        compose.activityRule.scenario.recreate()
        awaitHomeStart()
    }

    @After
    fun restoreSettings() {
        LocalWebTransferServer.stop()
        previousSettings?.let { TvFeaturePreferences(compose.activity).save(it) }
    }

    /**
     * Startup waits for the first grid tile. When that never happens the bare assertion is a
     * 30 s Compose timeout with no explanation, so dump what the app actually rendered: every
     * test tag in the tree, which tag holds focus, and what the package manager reported as
     * launchable. That distinguishes "no launchable app on this emulator" from "focus landed
     * somewhere else" instead of guessing.
     */
    private fun awaitHomeStart() {
        try {
            awaitFocus("home-first-app")
            // A tile only has a click/focus action when it is focusable. Removing the tile's
            // clickable modifier broke reachability without breaking compilation, so assert it.
            compose.onNodeWithTag("home-first-app").assert(SemanticsMatcher.keyIsDefined(SemanticsActions.OnClick))
        } catch (timeout: Throwable) {
            val activity = compose.activity
            val visible = compose.onAllNodes(hasTestTag("home-first-app")).fetchSemanticsNodes().size
            val tree: String = try {
                compose.onRoot().printToString()
            } catch (dumpFailure: Throwable) {
                "tree dump failed: " + dumpFailure
            }
            fun query(category: String) = runCatching {
                activity.packageManager.queryIntentActivities(
                    Intent(Intent.ACTION_MAIN).addCategory(category), 0
                ).map { it.activityInfo.packageName }.distinct()
            }.getOrElse { listOf("threw: " + it) }
            val catalog = runCatching {
                TvAppCatalog.loadApps(activity).map { it.packageName }
            }.getOrElse { listOf("threw: " + it) }
            throw AssertionError(
                "home-first-app never gained focus." +
                    " self=" + activity.packageName +
                    " taggedNodes=" + visible +
                    " tree=" + tree +
                    " leanback=" + query(Intent.CATEGORY_LEANBACK_LAUNCHER) +
                    " launcher=" + query(Intent.CATEGORY_LAUNCHER) +
                    " catalog=" + catalog +
                    " cause=" + timeout.message
            )
        }
    }

    /**
     * Scrolls a lazy Expert row into view.
     *
     * The list is lazy, so an off-screen row is not in the semantics tree at all: waiting for it
     * to "exist" first can never succeed. Scroll first and only then wait for it to be composed.
     * performScrollToNode can still run before the list has been rebuilt after the master switch
     * turns Expert on, in which case it scrolls through the header items only, so scroll twice.
     */
    private fun scrollExpertTo(tag: String) {
        compose.onNodeWithTag("expert-list").performScrollToNode(hasTestTag(tag))
        compose.onNodeWithTag("expert-list").performScrollToNode(hasTestTag(tag))
        compose.waitUntil(timeoutMillis = 10_000) {
            compose.onAllNodes(hasTestTag(tag)).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun awaitFocus(tag: String) {
        compose.waitUntil(timeoutMillis = 30_000) {
            compose.onAllNodes(hasTestTag(tag) and isFocused()).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun press(tag: String, key: Key, next: String) {
        compose.onNodeWithTag(tag).assertIsFocused().performKeyInput { pressKey(key) }
        awaitFocus(next)
    }

    private fun toggleFocused(tag: String) {
        compose.onNodeWithTag(tag).assertIsFocused().performKeyInput { pressKey(Key.DirectionCenter) }
    }

    private fun openExpert() {
        // The home grid has no Tools tile any more, so the tab bar is the way in. Click the
        // tab rather than assuming how many D-pad steps it is from the grid.
        awaitFocus("home-first-app")
        compose.onNodeWithTag("tab-tools").performClick()
        compose.onNodeWithTag("tools-expert").performClick()
        awaitFocus("expert-back")
        press("expert-back", Key.DirectionDown, "expert-master")
    }

    private fun enableFeature(feature: TvFeature) {
        openExpert()
        compose.onNodeWithTag("expert-master").assertIsOff()
        toggleFocused("expert-master")
        compose.onNodeWithTag("expert-master").assertIsOn()
        val featureTag = "feature-${feature.key}"
        scrollExpertTo(featureTag)
        compose.onNodeWithTag(featureTag).assertIsOff().performClick().assertIsOn()
        compose.onNodeWithTag("expert-back").performClick()
    }

    private fun awaitHub(running: Boolean) {
        compose.waitUntil(timeoutMillis = 10_000) { LocalWebTransferServer.isRunning == running }
    }

    /** One request to the hub, as a browser would send it. Controls are POST; [origin] is the page that asks. */
    private fun hubResponse(path: String, method: String = "POST", origin: String? = null): String =
        Socket("127.0.0.1", LocalWebTransferServer.activePort).use { socket ->
            socket.soTimeout = 10_000
            val request = "$method $path HTTP/1.1\r\nHost: localhost\r\n" +
                (if (origin != null) "Origin: $origin\r\n" else "") +
                (if (method == "POST") "Content-Length: 0\r\n" else "") +
                "Connection: close\r\n\r\n"
            socket.getOutputStream().write(request.toByteArray())
            socket.getOutputStream().flush()
            socket.getInputStream().bufferedReader(Charsets.ISO_8859_1).readText()
        }

    private fun hubStatus(path: String, method: String = "POST", origin: String? = null): String =
        hubResponse(path, method, origin).substringBefore("\r\n")

    /**
     * The switches exercised by the contiguous D-pad walk.
     *
     * This list is deliberately explicit rather than `TvFeature.entries`: the Expert screen
     * is a LazyColumn, and a switch added at the end is not composed until it is scrolled to,
     * so including it in a pure D-pad walk would ask focus to move to a node that does not
     * exist yet. Newly added switches get their own scrolled test instead, below.
     */
    private val DpadTraversalFeatures = listOf(
        // Same order as the switches on screen: the header switch first, then the pill.
        TvFeature.STATUS_BAR,
        TvFeature.STATUS_OVERLAY,
        TvFeature.SCREENSHOT,
        TvFeature.FILE_HUB,
        TvFeature.WEB_REMOTE,
    )

    @Test
    fun optionalPageButtonsScrollAndRememberChoice() {
        val prefs = compose.activity.getSharedPreferences("tvguard_accessibility", android.content.Context.MODE_PRIVATE)
        val before = prefs.getBoolean("page_buttons", false)
        try {
            openExpert()
            toggleFocused("expert-master")
            compose.onNodeWithTag("page-buttons-switch").assertIsOff().performClick().assertIsOn()
            val list = compose.onNodeWithTag("expert-list")
            val start = list.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].value()
            compose.onNodeWithTag("page-down").performClick()
            compose.waitUntil(timeoutMillis = 10_000) {
                list.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].value() > start
            }
            compose.onNodeWithTag("page-up").performClick()
            compose.waitUntil(timeoutMillis = 10_000) {
                list.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].value() <= start
            }
            org.junit.Assert.assertTrue(prefs.getBoolean("page_buttons", false))
            compose.onNodeWithTag("page-buttons-switch").performClick().assertIsOff()
        } finally {
            prefs.edit().putBoolean("page_buttons", before).commit()
        }
    }

    /**
     * The last rows in the Expert list are reachable, scrollable and off by default. The five
     * per-reading switches were removed, so this checks the pill switch and one feature switch.
     */
    @Test
    fun appendedExpertSwitchesAreReachableScrolledAndOffByDefault() {
        openExpert()
        toggleFocused("expert-master")
        compose.onNodeWithTag("expert-master").assertIsOn()

        for (feature in listOf(TvFeature.STATUS_OVERLAY, TvFeature.RUNNING_APPS)) {
            val tag = "feature-${feature.key}"
            scrollExpertTo(tag)
            compose.onNodeWithTag(tag).assertIsOff().performClick().assertIsOn()
        }

        // A per-reading switch must no longer exist: the pill covers every reading.
        compose.onNodeWithTag("expert-list").performScrollToNode(hasTestTag("expert-master"))
        for (gone in listOf("feature-cpu_pill", "feature-temp_pill", "feature_voice", "feature_ai")) {
            compose.onNodeWithTag(gone).assertDoesNotExist()
        }

        // Turning Expert off pauses everything; the saved choices come back when it is on again.
        scrollExpertTo("expert-master")
        toggleFocused("expert-master")
        compose.onNodeWithTag("expert-master").assertIsOff()
        toggleFocused("expert-master")
        compose.onNodeWithTag("expert-master").assertIsOn()
        for (feature in listOf(TvFeature.STATUS_OVERLAY, TvFeature.RUNNING_APPS)) {
            scrollExpertTo("feature-${feature.key}")
            compose.onNodeWithTag("feature-${feature.key}").assertIsOn()
        }
    }

    /** Opens the tile options the way the remote does now: the Menu key on the focused tile. */
    private fun openTileOptions() {
        compose.activityRule.scenario.onActivity { activity ->
            val down = android.view.KeyEvent(
                android.view.KeyEvent.ACTION_DOWN, android.view.KeyEvent.KEYCODE_MENU
            )
            val up = android.view.KeyEvent(
                android.view.KeyEvent.ACTION_UP, android.view.KeyEvent.KEYCODE_MENU
            )
            activity.dispatchKeyEvent(down)
            activity.dispatchKeyEvent(up)
        }
        compose.waitForIdle()
        // Inside the dialog the first option must be focused; use the app's own D-pad helpers
        // so the assertion matches how a remote actually drives this screen.
        awaitFocus("option-0")
    }

    private fun sendLauncherHomeIntent() {
        val activity = compose.activity
        val originalIntent = Intent(activity.intent)
        val previous = activity.homeRequestId
        try {
            compose.runOnUiThread {
                activity.startActivity(Intent(activity, MainActivity::class.java).apply {
                    action = Intent.ACTION_MAIN
                    addCategory(Intent.CATEGORY_HOME)
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                })
            }
            compose.waitUntil(timeoutMillis = 10_000) { activity.homeRequestId != previous }
            awaitFocus("home-first-app")
        } finally {
            // ActivityScenario matches lifecycle events against the launch intent. The
            // real onNewIntent correctly calls setIntent(homeIntent), so put back the
            // test's launch intent after observing the Home effect; otherwise scenario
            // teardown ignores DESTROYED and reports a false lifecycle timeout.
            compose.runOnUiThread { activity.setIntent(originalIntent) }
        }
    }

    @Test
    fun appOptionsDirectionsStayInDialogAndHomeResetsEvenWhileAlreadyHome() {
        repeat(2) {
            // Long press on OK was removed at the user's request: the Menu key opens the
            // options now, and the D-pad inside the dialog is checked the same way as before.
            awaitFocus("home-first-app")
            openTileOptions()
            awaitFocus("option-0")
            press("option-0", Key.DirectionDown, "option-1")
            press("option-1", Key.DirectionRight, "option-2")
            press("option-2", Key.DirectionLeft, "option-1")
            press("option-1", Key.DirectionUp, "option-0")
            press("option-0", Key.DirectionUp, "option-close")
            press("option-close", Key.DirectionDown, "option-0")
            sendLauncherHomeIntent()
            compose.onNodeWithTag("option-0").assertDoesNotExist()
            compose.onNodeWithTag("home-first-app").assertIsFocused()
        }
    }

    @Test
    fun expertSwitchesNavigateWithDpadAndRevokeAndRestoreHub() {
        awaitHub(false)
        compose.onNodeWithTag("tab-share").assertDoesNotExist()
        openExpert()
        compose.onNodeWithTag("expert-master").assertIsOff()
        press("expert-master", Key.DirectionDown, "expert-master")
        toggleFocused("expert-master")
        compose.onNodeWithTag("expert-master").assertIsOn()

        var current = "expert-master"
        // D-pad traversal covers the switches that are composed together on a 1080p TV.
        for (feature in DpadTraversalFeatures) {
            val tag = "feature-${feature.key}"
            press(current, Key.DirectionDown, tag)
            compose.onNodeWithTag(tag).assertIsOff()
            when (feature) {
                TvFeature.FILE_HUB -> {
                    toggleFocused(tag)
                    compose.onNodeWithTag(tag).assertIsOn()
                    awaitHub(true)
                    assertEquals("HTTP/1.1 403 Forbidden", hubStatus("/api/key?code=0"))
                    // File sharing alone gives no control of the TV: no power, pointer or app list.
                    assertEquals("HTTP/1.1 403 Forbidden", hubStatus("/api/power?action=off"))
                    assertEquals("HTTP/1.1 403 Forbidden", hubStatus("/api/pointer?dx=1&dy=1"))
                    assertEquals("HTTP/1.1 403 Forbidden", hubStatus("/api/icon?pkg=${compose.activity.packageName}", "GET"))
                    val page = hubResponse("/", "GET")
                    assertEquals("HTTP/1.1 200 OK", page.substringBefore("\r\n"))
                    assertFalse(page.contains("id=\"remoteCard\""))
                }
                TvFeature.WEB_REMOTE -> {
                    toggleFocused(tag)
                    compose.onNodeWithTag(tag).assertIsOn()
                    assertEquals("HTTP/1.1 400 Bad Request", hubStatus("/api/key?code=0"))
                    assertEquals("HTTP/1.1 403 Forbidden", hubStatus("/api/screenshot"))
                    assertEquals("HTTP/1.1 403 Forbidden", hubStatus("/api/boost"))
                    val untrusted = URLEncoder.encode("invalid.package\",\"injected\":true,\"tail\":\"", "UTF-8")
                    val response = hubResponse("/api/launch?app=$untrusted")
                    assertEquals("HTTP/1.1 200 OK", response.substringBefore("\r\n"))
                    val body = JSONObject(response.substringAfter("\r\n\r\n"))
                    assertFalse(body.getBoolean("success"))
                    assertFalse(body.has("injected"))
                    assertFalse(body.has("app"))

                    // The remote page lists the apps of the TV it is served from: exactly what
                    // this TV's own launcher list holds, each with an icon the hub serves.
                    val installed = TvAppCatalog.loadApps(compose.activity).map { it.packageName }
                    assertFalse("the emulator has no launchable app to list", installed.isEmpty())
                    val page = hubResponse("/", "GET")
                    assertEquals("HTTP/1.1 200 OK", page.substringBefore("\r\n"))
                    assertEquals(true, page.contains("id=\"remoteCard\""))
                    val listed = Regex("class=\"rc-app\" data-app=\"([^\"]+)\"").findAll(page).map { it.groupValues[1] }.toList()
                    assertEquals(listOf("settings") + installed, listed)
                    val icon = hubResponse("/api/icon?pkg=" + URLEncoder.encode(installed.first(), "UTF-8"), "GET")
                    assertEquals("HTTP/1.1 200 OK", icon.substringBefore("\r\n"))
                    assertEquals(true, icon.contains("Content-Type: image/png"))
                    assertEquals(true, icon.substringAfter("\r\n\r\n").startsWith("\u0089PNG"))
                    assertEquals("HTTP/1.1 404 Not Found", hubStatus("/api/icon?pkg=not.installed.here", "GET"))
                    // The touch pad, the power buttons and the script that drives them are on the page.
                    for (part in listOf("id=\"touchPad\"", "data-power=\"restart\"", "data-power=\"off\"", "/api/pointer?", "/api/power?action=")) {
                        assertEquals(part, true, page.contains(part))
                    }

                    // Opening an address or following a link never presses a key or switches the TV off.
                    assertEquals("HTTP/1.1 405 Method Not Allowed", hubStatus("/api/key?code=23", "GET"))
                    assertEquals("HTTP/1.1 405 Method Not Allowed", hubStatus("/api/power?action=off", "GET"))
                    assertEquals("HTTP/1.1 405 Method Not Allowed", hubStatus("/delete?file=nothing.txt", "GET"))
                    // Neither does a page from another site.
                    assertEquals("HTTP/1.1 403 Forbidden", hubStatus("/api/key?code=23", origin = "http://example.com"))
                    assertEquals("HTTP/1.1 403 Forbidden", hubStatus("/api/power?action=off", origin = "http://example.com"))
                    // Power accepts two words only. Neither is sent here: it would restart the emulator.
                    assertEquals("HTTP/1.1 400 Bad Request", hubStatus("/api/power?action=bootloader"))
                    // Text the TV cannot type is refused with a reason instead of being half typed.
                    val tamil = JSONObject(hubResponse("/api/text?text=" + URLEncoder.encode("தமிழ்", "UTF-8")).substringAfter("\r\n\r\n"))
                    assertFalse(tamil.getBoolean("success"))
                    assertEquals("ascii", tamil.getString("error"))
                    // The pointer answers: it moves, or it says the TV has not allowed drawing over apps.
                    val pointer = hubResponse("/api/pointer?dx=4&dy=4")
                    assertEquals("HTTP/1.1 200 OK", pointer.substringBefore("\r\n"))
                    val moved = JSONObject(pointer.substringAfter("\r\n\r\n"))
                    assertEquals(true, moved.getBoolean("success") || moved.getString("error") == "overlay")
                }
                else -> Unit
            }
            current = tag
        }
        // No extra press here: the forward walk already stands on the last traversed row, and
        // the row below it is a real target (the appended switches), so pressing Down again
        // could not leave focus on that same row.
        for (feature in DpadTraversalFeatures.dropLast(1).asReversed()) {
            val tag = "feature-${feature.key}"
            press(current, Key.DirectionUp, tag)
            current = tag
        }
        press(current, Key.DirectionUp, "expert-master")
        toggleFocused("expert-master")
        compose.onNodeWithTag("expert-master").assertIsOff()
        compose.onNodeWithTag("feature-file_hub").assertDoesNotExist()
        compose.onNodeWithTag("tab-share").assertDoesNotExist()
        awaitHub(false)

        // The master preserves choices. Re-enabling it starts the selected hub again.
        toggleFocused("expert-master")
        compose.onNodeWithTag("expert-master").assertIsOn()
        awaitHub(true)
        current = "expert-master"
        // Walk the drawn order, not the enum order: the two differ now that the header switch
        // sits above the pill, and following the enum walked focus onto rows that were not
        // where the D-pad was pointing. Stop one row short, because the next press moves onto
        // the last row explicitly.
        for (feature in DpadTraversalFeatures.dropLast(1)) {
            val tag = "feature-${feature.key}"
            press(current, Key.DirectionDown, tag)
            current = tag
        }
        compose.onNodeWithTag("feature-file_hub").assertIsOn()
        press(current, Key.DirectionDown, "feature-web_remote")
        compose.onNodeWithTag("feature-web_remote").assertIsOn()
        press("feature-web_remote", Key.DirectionUp, "feature-file_hub")
        toggleFocused("feature-file_hub")
        compose.onNodeWithTag("feature-file_hub").assertIsOff()
        awaitHub(false)
        press("feature-file_hub", Key.DirectionDown, "feature-web_remote")
        compose.onNodeWithTag("feature-web_remote").assertIsOn() // saved, but parent is off
    }

    @Test
    fun downFromDebloaterHeaderEntersItsControlsAndHomeReturnsToFirstApp() {
        // The old in-app debloater is replaced by a separately installed application.
        enableFeature(TvFeature.DEBLOATER)
        compose.onNodeWithTag("tools-debloat").performClick()
        compose.onNodeWithTag("disabler-missing").assertExists()
        compose.onNodeWithTag("disabler-cancel").performClick()
        sendLauncherHomeIntent()
    }

    @Test
    fun securityAuditOpensFromToolsAndDpadReachesActions() {
        enableFeature(TvFeature.SECURITY_AUDIT)
        compose.onNodeWithTag("tools-security").performClick()
        awaitFocus("security-back")
        press("security-back", Key.DirectionDown, "security-summary")
        press("security-summary", Key.DirectionDown, "security-shield")
        compose.onNodeWithTag("security-shield").assertIsOff()
        compose.waitUntil(timeoutMillis = 30_000) {
            compose.onAllNodes(hasTestTag("security-finding-adb")).fetchSemanticsNodes().isNotEmpty()
        }
        press("security-shield", Key.DirectionDown, "security-finding-adb")
        press("security-finding-adb", Key.DirectionDown, "security-action-adb")
        press("security-action-adb", Key.DirectionDown, "security-finding-unknown_sources")

        // The HOME finding is the last lazy row; it only exists once scrolled into view.
        compose.onNodeWithTag("security-list").performScrollToNode(hasTestTag("security-finding-home"))
        compose.waitUntil(timeoutMillis = 10_000) {
            compose.onAllNodes(hasTestTag("security-finding-home")).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("security-finding-home").assertExists()
        compose.onNodeWithTag("security-action-home").assertExists()
        // The last link is the end of the D-pad chain: Down there stays put. (The links are not
        // pressed here; each opens a system screen outside this app.)
        compose.onNodeWithTag("security-list").performScrollToNode(hasTestTag("security-action-home"))
        compose.onNodeWithTag("security-action-home").performSemanticsAction(SemanticsActions.RequestFocus)
        compose.onNodeWithTag("security-action-home").performKeyInput { pressKey(Key.DirectionDown) }
        compose.onNodeWithTag("security-action-home").assertIsFocused()

        // The shield is opt-in and off; OK turns it on, OK again turns it back off.
        compose.onNodeWithTag("security-list").performScrollToNode(hasTestTag("security-shield"))
        compose.onNodeWithTag("security-shield").performClick().assertIsOn()
        compose.onNodeWithTag("security-shield").performClick().assertIsOff()
        sendLauncherHomeIntent()
        compose.onNodeWithTag("security-back").assertDoesNotExist()
        compose.onNodeWithTag("home-first-app").assertIsFocused()
    }

    /**
     * "Where to find total usage?" - the first test build showed the totals as one small grey
     * line that the owner could not find on the TV. They are now a card in Tools, present while
     * the status pill is on, and its screen is walked with the remote: the back button, today's
     * total, this month's total to its right, and the explanation below them.
     */
    @Test
    fun dataUsageOpensFromToolsAndDpadReachesBothTotals() {
        awaitFocus("home-first-app")
        compose.onNodeWithTag("tab-tools").performClick()
        // The pill is off in lightweight mode, and so is the card: nothing is being counted.
        compose.onNodeWithTag("tools-shizuku").assertExists()
        compose.onNodeWithTag("tools-data-usage").assertDoesNotExist()
        sendLauncherHomeIntent()

        enableFeature(TvFeature.STATUS_OVERLAY)
        compose.waitUntil(timeoutMillis = 10_000) {
            compose.onAllNodes(hasTestTag("tools-data-usage")).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("tools-data-usage").assert(SemanticsMatcher.keyIsDefined(SemanticsActions.OnClick))
        compose.onNodeWithTag("tools-data-usage").performClick()
        awaitFocus("data-usage-back")
        press("data-usage-back", Key.DirectionDown, "data-usage-today")
        press("data-usage-today", Key.DirectionRight, "data-usage-month")
        press("data-usage-month", Key.DirectionLeft, "data-usage-today")
        press("data-usage-today", Key.DirectionDown, "data-usage-note")
        // The explanation is the end of the screen: Down stays put, Up goes back to the totals.
        press("data-usage-note", Key.DirectionDown, "data-usage-note")
        press("data-usage-note", Key.DirectionUp, "data-usage-today")
        press("data-usage-today", Key.DirectionUp, "data-usage-back")
        sendLauncherHomeIntent()
        compose.onNodeWithTag("data-usage-back").assertDoesNotExist()
        compose.onNodeWithTag("home-first-app").assertIsFocused()
    }

    @Test
    fun homeControlsOfferBluetoothAndSafePowerConfirmation() {
        awaitFocus("home-first-app")
        compose.onNodeWithTag("home-bt-refresh").assertExists()
        compose.onNodeWithTag("home-bt-scan").assertExists()
        compose.onNodeWithTag("home-recents").performClick()
        compose.onNodeWithTag("recent-close").assertExists().performClick()
        compose.onNodeWithTag("home-restart").performClick()
        compose.onNodeWithTag("home-power-cancel").assertExists().performClick()
        compose.onNodeWithTag("home-power-off").performClick()
        compose.onNodeWithTag("home-power-cancel").assertExists().performClick()
        compose.onNodeWithTag("tab-tools").performClick()
        compose.onNodeWithTag("tools-apks").performClick()
        awaitFocus("apk-back")
        compose.onNodeWithTag("apk-back").performClick()
        // No Bluetooth scan, shell, restart, shutdown or pairing is invoked by this test.
    }

    @Test
    fun networkAndAboutHeadersLeadIntoTheirOwnContent() {
        enableFeature(TvFeature.NETWORK_TOOLS)
        compose.onNodeWithTag("tools-network").performClick()
        awaitFocus("network-back")
        press("network-back", Key.DirectionDown, "network-retest")
        press("network-retest", Key.DirectionDown, "network-info-0")
        for (index in 0 until 7) press("network-info-$index", Key.DirectionDown, "network-info-${index + 1}")
        press("network-info-7", Key.DirectionDown, "network-info-7")
        sendLauncherHomeIntent()

        compose.onNodeWithTag("tab-tools").performClick()
        compose.onNodeWithTag("tools-about").performClick()
        awaitFocus("about-back")
        press("about-back", Key.DirectionDown, "about-website")
        press("about-website", Key.DirectionUp, "about-back")
        sendLauncherHomeIntent()
    }

    @Test
    fun shizukuDiagnosticsSwitchWorksWithoutServiceUsingRemote() {
        val prefs = ShizukuDiagnosticsPreferences(compose.activity)
        val wasEnabled = prefs.enabled
        val wasPillVisible = prefs.overlayProcesses
        try {
            prefs.enabled = false
            prefs.overlayProcesses = true
            compose.onNodeWithTag("tab-tools").performClick()
            compose.onNodeWithTag("tools-shizuku").performClick()
            awaitFocus("shizuku-back")
            press("shizuku-back", Key.DirectionDown, "shizuku-toggle")
            toggleFocused("shizuku-toggle")
            compose.waitUntil(timeoutMillis = 5_000) { prefs.enabled }
            toggleFocused("shizuku-toggle")
            compose.waitUntil(timeoutMillis = 5_000) { !prefs.enabled }
            compose.onNodeWithTag("shizuku-pill-toggle").performClick()
            compose.waitUntil(timeoutMillis = 5_000) { !prefs.overlayProcesses }
            compose.onNodeWithTag("shizuku-pill-toggle").performClick()
            compose.waitUntil(timeoutMillis = 5_000) { prefs.overlayProcesses }
            compose.onNodeWithTag("shizuku-back").performClick()
            compose.waitUntil(timeoutMillis = 5_000) {
                compose.onAllNodes(hasTestTag("tools-shizuku")).fetchSemanticsNodes().isNotEmpty()
            }
        } finally { prefs.enabled = wasEnabled; prefs.overlayProcesses = wasPillVisible }
    }
}
