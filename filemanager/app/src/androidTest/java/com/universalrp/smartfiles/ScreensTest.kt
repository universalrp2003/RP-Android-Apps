package com.universalrp.smartfiles

import android.graphics.Bitmap
import androidx.compose.foundation.ScrollState
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.universalrp.updates.AppLanguage
import com.universalrp.updates.AppLanguageState
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.net.Socket
import java.net.URI
import java.security.KeyStore
import java.security.cert.CertificateFactory
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import javax.net.ssl.TrustManagerFactory

/** The screens, driven the way a person would: taps, long presses and typed names, on real files. */
@RunWith(AndroidJUnit4::class)
class ScreensTest {
    @get:Rule(order = 0) val prepared = Prepared()
    @get:Rule(order = 1) val rule = createAndroidComposeRule<MainActivity>()
    private lateinit var dir: File

    @Before fun start() {
        dir = Prepared.folder("ui")
        rule.runOnUiThread {
            val context = InstrumentationRegistry.getInstrumentation().targetContext
            AppLanguageState.set(context, AppLanguage.TAMIL)
            ui.access = Device.hasAccess(context)
            ui.home()
            ui.tabs.clear()
            ui.tab = 0
            ui.clip = null
            // A test may end with a row still ticked; the next one starts with nothing ticked.
            ui.selected.clear()
            ui.lastTicked = null
            ui.videoPlace = null
            ui.message = null
            ui.showHidden = false
            ui.sortKey = SortKey.NAME
            ui.sortDescending = false
            ui.theme = ThemeChoice.DAY_NIGHT
            Hub.store.theme = ThemeChoice.DAY_NIGHT
            // The app remembers where each page was; every test starts from the top.
            ui.homeScroll = ScrollState(0)
            ui.listPlaces.clear()
            ui.lastOpened.clear()
            ui.searchQuery = ""
            Hub.engine.clearFinished()
        }
    }

    @After fun finish() {
        Hub.stopWifi()
        Prepared.clean(dir)
    }

    // Every look at the screen uses the unmerged tree: its nodes are complete when they are fetched
    // on the main thread, so this test thread never works anything out while the screen is drawing.
    private fun node(tag: String) = rule.onNodeWithTag(tag, useUnmergedTree = true)
    private fun exists(tag: String) = rule.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
    private fun shows(text: String) = rule.onAllNodesWithText(text, substring = true, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
    private fun await(tag: String) = rule.waitUntil(20_000) { exists(tag) }
    private fun awaitThat(what: () -> Boolean) = rule.waitUntil(20_000) { what() }
    private fun tap(tag: String) { await(tag); node(tag).performClick() }
    /** For a button inside something that scrolls and may lie outside the visible part. */
    private fun tapScrolled(tag: String) { await(tag); node(tag).performScrollTo().performClick() }
    private fun hold(tag: String) { await(tag); node(tag).performTouchInput { longClick() } }
    private fun type(tag: String, text: String) { await(tag); node(tag).performTextReplacement(text) }

    /** Waits until no task is running and the screen has taken in what the task changed. */
    private fun settle() {
        awaitThat { Hub.engine.jobs.all { it.finished } }
        InstrumentationRegistry.getInstrumentation().waitForIdleSync()
        rule.waitForIdle()
    }
    private fun open(path: File) = rule.runOnUiThread { ui.openFolder(path.path) }
    /** The words of one piece of text on the screen; empty while it is not there. */
    private fun textOf(tag: String): String =
        rule.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().firstOrNull()
            ?.config?.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text } ?: ""

    @Test fun aFolderIsMadeRenamedBinnedAndRestored() {
        open(dir)
        await("emptyFolder")
        tap("newFolder")
        type("nameField", "படங்கள் 2026")
        tap("nameOk")
        await("row:படங்கள் 2026")
        assertTrue(File(dir, "படங்கள் 2026").isDirectory)

        hold("row:படங்கள் 2026")
        // The actions stand in a grid; none of them has to be slid into view.
        tap("actRename")
        type("nameField", "Renamed")
        tap("nameOk")
        await("row:Renamed")
        assertFalse(File(dir, "படங்கள் 2026").exists())
        File(dir, "Renamed/inside.txt").writeText("kept")

        hold("row:Renamed")
        tap("actDelete")
        tap("deleteOk")
        awaitThat { !File(dir, "Renamed").exists() }
        awaitThat { Hub.trash.list().any { it.originalPath == File(dir, "Renamed").path } }
        settle()
        await("emptyFolder")

        rule.runOnUiThread { ui.push(Screen.Bin) }
        await("binKeeps")
        assertFalse("how long the bin keeps things is chosen in Settings only", exists("binDays:30"))
        tap("row:Renamed")
        tap("binRestore")
        awaitThat { File(dir, "Renamed/inside.txt").isFile }
        settle()
        assertEquals("kept", File(dir, "Renamed/inside.txt").readText())
    }

    @Test fun oneItemIsRestoredFromTheBinWithOneTap() {
        File(dir, "note.txt").writeText("back again")
        open(dir)
        hold("row:note.txt")
        tap("actDelete")
        tap("deleteOk")
        awaitThat { !File(dir, "note.txt").exists() }
        settle()
        rule.runOnUiThread { ui.push(Screen.Bin) }
        tap("restore:note.txt")
        awaitThat { File(dir, "note.txt").isFile }
        settle()
        assertEquals("back again", File(dir, "note.txt").readText())
    }

    @Test fun aCopyIntoAFolderThatHasTheNameAsksAndKeepsBoth() {
        File(dir, "a.txt").writeText("new")
        File(dir, "b.txt").writeText("other")
        File(dir, "sub").mkdirs()
        File(dir, "sub/a.txt").writeText("old")
        open(dir)
        hold("row:a.txt")
        tap("row:b.txt")
        tap("actCopy")
        tap("row:sub")
        await("row:a.txt")
        tap("paste")
        // The task stops at the name that is already there and waits for the answer.
        awaitThat { Hub.engine.jobs.any { it.question != null } }
        InstrumentationRegistry.getInstrumentation().waitForIdleSync()
        tap("keepBoth")
        awaitThat { File(dir, "sub/a (1).txt").isFile && File(dir, "sub/b.txt").isFile }
        settle()
        assertEquals("old", File(dir, "sub/a.txt").readText())
        assertEquals("new", File(dir, "sub/a (1).txt").readText())
        assertEquals("other", File(dir, "sub/b.txt").readText())
        assertEquals("the originals stay after a copy", "new", File(dir, "a.txt").readText())
        await("row:a (1).txt")
        rule.runOnUiThread { ui.push(Screen.Tasks) }
        await("taskList")
        assertEquals(0, Hub.engine.jobs.sumOf { it.problemCount })
        assertEquals(0, File(dir, "sub").list()!!.count { it.endsWith(".part") })
    }

    @Test fun searchFindsByPatternAndThePathBarJumpsBack() {
        File(dir, "inner/deeper").mkdirs()
        File(dir, "inner/deeper/report-2026.pdf").writeText("pdf")
        File(dir, "inner/notes.txt").writeText("txt")
        open(dir)
        tap("row:inner")
        tap("row:deeper")
        await("row:report-2026.pdf")
        tapScrolled("step:" + dir.name)
        await("row:inner")
        assertEquals(dir.path, ui.current!!.path)

        tap("search")
        type("searchField", "*.pdf")
        await("row:report-2026.pdf")
        assertFalse(exists("row:notes.txt"))
    }

    @Test fun protectedPdfRejectsWrongPasswordAndRendersWithoutChangingFile() {
        val pdf = File(dir, "protected.pdf")
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        com.tom_roush.pdfbox.android.PDFBoxResourceLoader.init(context)
        com.tom_roush.pdfbox.pdmodel.PDDocument().use { doc ->
            repeat(2) { doc.addPage(com.tom_roush.pdfbox.pdmodel.PDPage()) }
            val policy = com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy(
                "owner-fixture", "reader-fixture", com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission())
            policy.encryptionKeyLength = 128
            doc.protect(policy)
            doc.save(pdf)
        }
        val original = pdf.readBytes()
        open(dir)
        tap("row:protected.pdf")
        type("pdfPassword", "incorrect")
        tap("pdfUnlock")
        awaitThat { shows("தவறான கடவுச்சொல்") }
        type("pdfPassword", "reader-fixture")
        tap("pdfUnlock")
        await("pdfRendered")
        node("pdfRendered").performTouchInput { swipeUp() }
        awaitThat { shows("2 / 2") }
        node("pdfRendered").performTouchInput { swipeDown() }
        awaitThat { shows("1 / 2") }
        back()
        await("row:protected.pdf")
        assertEquals(dir.path, ui.current!!.path)
        assertTrue(original.contentEquals(pdf.readBytes()))
    }

    @Test fun anArchiveIsMadeLookedIntoAndExtracted() {
        File(dir, "Trip").mkdirs()
        File(dir, "Trip/day1.txt").writeText("first day")
        open(dir)
        hold("row:Trip")
        tap("actCompress")
        tap("archiveOk")
        awaitThat { File(dir, "Trip.zip").isFile }
        settle()
        File(dir, "Trip").deleteRecursively()
        rule.runOnUiThread { Hub.filesChanged() }
        tap("row:Trip.zip")
        tap("row:Trip")
        await("row:day1.txt")
        tap("extract")
        awaitThat { File(dir, "Trip/Trip/day1.txt").isFile || File(dir, "Trip/day1.txt").isFile }
        settle()
        val out = listOf(File(dir, "Trip/Trip/day1.txt"), File(dir, "Trip/day1.txt")).first { it.isFile }
        assertEquals("first day", out.readText())
    }

    @Test fun anArchiveIsExtractedWithOneTapFromTheSelection() {
        File(dir, "Trip").mkdirs()
        File(dir, "Trip/day1.txt").writeText("first day")
        open(dir)
        hold("row:Trip")
        tap("actCompress")
        tap("archiveOk")
        awaitThat { File(dir, "Trip.zip").isFile }
        settle()
        File(dir, "Trip").deleteRecursively()
        rule.runOnUiThread { Hub.filesChanged() }
        await("row:Trip.zip")
        awaitThat { !exists("row:Trip") }

        hold("row:Trip.zip")
        await("actExtract")
        // Extract and every other action are on the screen at once.
        for (tag in listOf("actExtract", "actCopy", "actMove", "actDelete", "actRename", "actShare", "actOpenWith", "actAsText", "actCompress", "actDetails")) node(tag).assertIsDisplayed()
        tap("actExtract")
        awaitThat { File(dir, "Trip/Trip/day1.txt").isFile || File(dir, "Trip/day1.txt").isFile }
        settle()
        val out = listOf(File(dir, "Trip/Trip/day1.txt"), File(dir, "Trip/day1.txt")).first { it.isFile }
        assertEquals("first day", out.readText())
        assertTrue("the archive itself stays", File(dir, "Trip.zip").isFile)
        await("row:Trip")
    }

    @Test fun wifiTransferSwitchesOnShowsTheCodeAndSwitchesOff() {
        rule.runOnUiThread { ui.push(Screen.Wifi) }
        await("wifiWarning")
        // The page also says what to do without a Wi-Fi router, and leads to the hotspot switch.
        await("wifiOtherWays")
        await("wifiHotspot")
        tapScrolled("wifiStart")
        awaitThat { exists("wifiUrl") || exists("wifiFailed") }
        if (exists("wifiUrl")) {
            val server = Hub.wifi
            assertNotNull(server)
            assertTrue(server!!.url.startsWith("http://"))
            assertEquals(6, server.code.length)
            await("wifiCode")
            // The address can be sent by message, with or without the code.
            await("wifiShare")
            await("wifiShareCode")
            // The screen says whether another device has come through; before anyone has, it says so.
            await("wifiContact")
            assertEquals(0, server.contacts)
            val address = URI(server.url)
            Socket(address.host, address.port).use { socket ->
                socket.soTimeout = 10_000
                socket.getOutputStream().write(("GET / HTTP/1.1\r\nHost: " + address.host + ":" + address.port + "\r\nConnection: close\r\n\r\n").toByteArray())
                socket.getOutputStream().flush()
                assertTrue(socket.getInputStream().readBytes().toString(Charsets.UTF_8).startsWith("HTTP/1.1 200"))
            }
            awaitThat { server.contacts > 0 && shows(server.lastPeer) }
            // A browser that uses https by itself: first it stops at the phone's own certificate,
            // and the screen says what to choose there, without the old red notice.
            assertTrue(server.encryptedOffered)
            val strict = SSLContext.getInstance("TLS").apply { init(null, null, null) }
            val stopped = try {
                (strict.socketFactory.createSocket(address.host, address.port) as SSLSocket).use { it.soTimeout = 10_000; it.startHandshake() }
                false
            } catch (e: IOException) { true }
            assertTrue("an unknown certificate was accepted silently", stopped)
            awaitThat { server.httpsWaiting && exists("wifiHttpsWaiting") && exists("wifiPrint") }
            // Then the person chooses to go on: the page is answered and the notice changes.
            val phone = CertificateFactory.getInstance("X.509").generateCertificate(ByteArrayInputStream(server.certificate!!))
            val store = KeyStore.getInstance(KeyStore.getDefaultType()).apply { load(null, null); setCertificateEntry("phone", phone) }
            val trust = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm()).apply { init(store) }
            val going = SSLContext.getInstance("TLS").apply { init(null, trust.trustManagers, null) }
            (going.socketFactory.createSocket(address.host, address.port) as SSLSocket).use { socket ->
                socket.soTimeout = 10_000
                socket.startHandshake()
                socket.outputStream.write(("GET / HTTP/1.1\r\nHost: " + address.host + ":" + address.port + "\r\n\r\n").toByteArray())
                socket.outputStream.flush()
                assertTrue(socket.inputStream.readBytes().toString(Charsets.UTF_8).startsWith("HTTP/1.1 200"))
            }
            awaitThat { !server.httpsWaiting && server.lastEncrypted && exists("wifiHttpsUsed") && !exists("wifiHttpsWaiting") }
            val before = server.code
            tapScrolled("wifiNewCode")
            awaitThat { Hub.wifi?.code != null }
            assertNotNull(before)
            tapScrolled("wifiStop")
            await("wifiStart")
            assertNull(Hub.wifi)
        } else {
            // This test device is on no local network; the screen must say so and start nothing.
            assertNull(Hub.wifi)
        }
    }

    @Test fun settingsHoldTheLanguageAndTheColours() {
        await("volume:primary")
        assertFalse("the language button has moved to Settings", exists("language"))
        tapScrolled("homeSettings")
        await("langTamil")
        tap("langEnglish")
        awaitThat { shows("Colours") }
        await("usageAccess")
        assertTrue(Hub.store.builtInViewers)
        tapScrolled("builtInViewers")
        assertFalse(Hub.store.builtInViewers)
        tapScrolled("builtInViewers")
        assertTrue(Hub.store.builtInViewers)
        tapScrolled("theme:DARK")
        awaitThat { ui.dark }
        assertEquals(ThemeChoice.DARK, Hub.store.theme)
        tapScrolled("theme:LIGHT")
        awaitThat { !ui.dark }
        tapScrolled("theme:DAY_NIGHT")
        awaitThat { ui.theme == ThemeChoice.DAY_NIGHT }
        // White by day, dark from seven in the evening to six in the morning, whatever the phone is set to.
        rule.runOnUiThread { ui.night = true }
        awaitThat { ui.dark }
        rule.runOnUiThread { ui.night = false }
        awaitThat { !ui.dark }
        assertEquals(ThemeChoice.DAY_NIGHT, Hub.store.theme)
        tapScrolled("langTamil")
        awaitThat { shows("நிறம்") }
    }

    @Test fun homeLanguageAboutGuideAndThePermissionPage() {
        await("volume:primary")
        assertFalse(shows("சேமிப்பகம்"))
        tapScrolled("homeSettings")
        tap("langEnglish")
        awaitThat { shows("Language") }
        rule.runOnUiThread { ui.home() }
        awaitThat { shows("Internal storage") }
        assertTrue(rule.onAllNodesWithText("Storage", substring = false, useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
        tap("menu")
        tap("openAbout")
        await("aboutVersion")
        assertTrue(shows("Version 0.10"))
        await("aboutPermissions")
        // The links the owner kept for this app: the store, the website and the source.
        assertTrue(shows("Tamilan Store"))
        assertTrue(shows("Official Website"))
        assertTrue(shows("GitHub Repository"))
        assertFalse(shows("DailyVault"))
        assertFalse(shows("Legacy Mirror"))
        tapScrolled("openGuide")
        awaitThat { shows("The permission it asks for") }
        rule.runOnUiThread { ui.home() }
        tapScrolled("volume:primary")
        await("pathBar")
        rule.runOnUiThread { ui.access = false }
        await("grant")
        rule.runOnUiThread { ui.access = true }
        await("pathBar")
    }

    private fun focused(tag: String): Boolean =
        rule.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().any { it.config.getOrNull(SemanticsProperties.Focused) == true }
    /** The Back key. The screen is drawn first: a screen that is not there yet cannot take the key, and the app would close. */
    private fun back() {
        rule.waitForIdle()
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
    }

    @Test fun aTextFileOpensInsideIsChangedAndSaved() {
        val notes = File(dir, "notes.txt")
        notes.writeText("first line\nsecond line\n")
        // Not text in UTF-8: it may be read here, and it must not be changed here.
        File(dir, "old.txt").writeBytes(byteArrayOf(0x41, 0xE9.toByte(), 0x42, 0x0A))
        open(dir)
        tap("row:notes.txt")
        await("textShown")
        awaitThat { shows("second line") }
        tap("textEdit")
        type("textField", "changed here")
        tap("textSave")
        awaitThat { notes.readText() == "changed here" }
        await("textShown")
        awaitThat { shows("changed here") }
        assertFalse("no half-written file is left beside it", dir.list()!!.any { it.endsWith(".part") })
        back()
        await("row:notes.txt")

        tap("row:old.txt")
        await("textReadOnly")
        assertFalse(exists("textEdit"))
        back()
        await("row:old.txt")
        assertEquals(4L, File(dir, "old.txt").length())
    }

    @Test fun aChangedTextAsksBeforeItIsLeft() {
        val notes = File(dir, "list.txt")
        notes.writeText("milk")
        open(dir)
        tap("row:list.txt")
        tap("textEdit")
        type("textField", "milk, rice")
        back()
        await("textDiscard")
        tap("textStay")
        await("textField")
        back()
        tap("textDiscard")
        await("row:list.txt")
        assertEquals("milk", notes.readText())
    }

    @Test fun aPictureOpensInsideAndStepsToTheNext() {
        for ((name, width) in listOf("a.png" to 40, "b.png" to 64)) {
            val bitmap = Bitmap.createBitmap(width, 30, Bitmap.Config.ARGB_8888)
            bitmap.eraseColor(0xFF0B6B62.toInt())
            File(dir, name).outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        File(dir, "broken.png").writeText("this is not a picture")
        open(dir)
        tap("row:a.png")
        await("pictureShown")
        awaitThat { shows("40 × 30") }
        awaitThat { shows("1 / 3") }
        node("pictureShown").performTouchInput { swipeLeft() }
        awaitThat { shows("64 × 30") }
        node("pictureShown").performTouchInput { swipeRight() }
        awaitThat { shows("40 × 30") }
        tap("pictureLarger")
        tap("pictureSmaller")
        tap("viewNext")
        awaitThat { shows("64 × 30") }
        tap("viewNext")
        // A file that only has a picture's name says so, and offers another app.
        await("pictureFailed")
        back()
        await("row:a.png")
    }

    /** Owner's request, 15 December 2026: copy, delete and rename each say "done" with what was done. */
    @Test fun everyActionSaysThatItIsDone() {
        File(dir, "a.txt").writeText("one")
        File(dir, "sub").mkdirs()
        open(dir)
        hold("row:a.txt")
        // What is ticked is named above the actions.
        awaitThat { textOf("selectionNames").contains("a.txt") }
        tap("actCopy")
        tap("row:sub")
        await("emptyFolder")
        tap("paste")
        awaitThat { File(dir, "sub/a.txt").isFile }
        await("messageDone")
        awaitThat { textOf("messageText").contains("நகலெடுக்கப்பட்டது") && textOf("messageText").contains("sub") }
        settle()

        hold("row:a.txt")
        tap("actDelete")
        tap("deleteOk")
        awaitThat { !File(dir, "sub/a.txt").exists() }
        awaitThat { exists("messageDone") && textOf("messageText").contains("தொட்டிக்கு") }
        settle()

        open(dir)
        hold("row:a.txt")
        tap("actRename")
        type("nameField", "b.txt")
        tap("nameOk")
        await("row:b.txt")
        awaitThat { exists("messageDone") && textOf("messageText").contains("b.txt") }
        assertTrue(File(dir, "b.txt").isFile)
    }

    /**
     * Owner's report, 15 December 2026: a ticked row near the bottom lay out of view once the
     * actions had taken the lower part of the screen. It is brought up to stand above them.
     */
    @Test fun theTickedRowStaysInViewAboveTheActions() {
        val names = (10..59).map { "file $it.txt" }
        for (name in names) File(dir, name).writeText("x")
        open(dir)
        await("row:file 10.txt")
        rule.waitForIdle()
        val list = node("fileList").fetchSemanticsNode().boundsInRoot
        fun row(name: String) = rule.onAllNodesWithTag("row:$name", useUnmergedTree = true).fetchSemanticsNodes().firstOrNull()
        // The last row that is wholly on the screen: the actions will take its place.
        val low = names.last { name -> row(name)?.let { it.positionInRoot.y + it.size.height <= list.bottom + 1f } == true }
        assertTrue("the folder must be longer than the screen", low != names.last())
        hold("row:$low")
        await("selectionBar")
        awaitThat {
            val ticked = row(low)
            val bar = node("selectionBar").fetchSemanticsNode().positionInRoot.y
            ticked != null && ticked.positionInRoot.y >= list.top - 1f && ticked.positionInRoot.y + ticked.size.height <= bar + 1f
        }
        assertTrue(textOf("selectionNames").contains(low))
    }

    @Test fun aVideoPlaysInsideAndPauses() {
        // Six seconds of a test picture with a tone, 160 × 120, H.264 and AAC in an MP4 file.
        val clip = InstrumentationRegistry.getInstrumentation().context.assets.open("clip.mp4").use { it.readBytes() }
        for (name in listOf("one.mp4", "two.mp4")) File(dir, name).writeBytes(clip)
        File(dir, "broken.mp4").writeText("this is not a video")
        open(dir)
        tap("row:one.mp4")
        await("videoSurface")
        // It starts by itself; the buttons stay for its first seconds.
        tap("videoPause")
        await("videoPlay")
        assertFalse(exists("videoFailed"))
        awaitThat { textOf("videoLength").startsWith("0:0") }
        awaitThat { textOf("videoPlace") == "2 / 3" }
        assertTrue(textOf("videoTitle").contains("one.mp4"))
        tap("videoNext")
        awaitThat { textOf("videoTitle").contains("two.mp4") }
        back()
        await("row:one.mp4")

        // A file that only has a video's name says so, and offers another app.
        tap("row:broken.mp4")
        await("videoFailed")
        await("videoOutside")
        back()
        await("row:broken.mp4")
    }

    @Test fun aSongPlaysInsideAndPauses() {
        // Twenty seconds of silence as a plain WAV file: 8000 samples a second, one channel, 16 bits.
        val samples = 160000
        val header = java.nio.ByteBuffer.allocate(44).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        header.put("RIFF".toByteArray()).putInt(36 + samples * 2).put("WAVE".toByteArray())
        header.put("fmt ".toByteArray()).putInt(16).putShort(1).putShort(1).putInt(8000).putInt(16000).putShort(2).putShort(16)
        header.put("data".toByteArray()).putInt(samples * 2)
        for (name in listOf("one.wav", "two.wav")) File(dir, name).writeBytes(header.array() + ByteArray(samples * 2))
        open(dir)
        tap("row:one.wav")
        await("soundSeek")
        awaitThat { shows("0:20") }
        assertFalse(exists("soundFailed"))
        awaitThat { shows("1 / 2") }
        await("soundPause")
        tap("soundPause")
        await("soundPlay")
        tap("soundNext")
        awaitThat { shows("2 / 2") }
        back()
        await("row:one.wav")
    }

    @Test fun anAppFileIsHandedToAnotherAppAndNeverInstalledFromHere() {
        File(dir, "demo.apk").writeText("not a real app file")
        open(dir)
        tap("row:demo.apk")
        await("apkOpenWith")
        await("apkInside")
        await("apkNote")
        // On the owner's phone the other app only showed the inside of the file; the note no longer promises an installation.
        assertTrue(shows("may only show what is inside") || shows("உள்ளே இருப்பதை மட்டும் காட்டலாம்"))
        // 0.4 had an Install button and the permission behind it; Play Protect blocked that version.
        assertFalse(exists("apkInstall"))
        assertFalse(exists("apkAllow"))
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        @Suppress("DEPRECATION")
        val asked = context.packageManager.getPackageInfo(context.packageName, android.content.pm.PackageManager.GET_PERMISSIONS).requestedPermissions.orEmpty()
        assertFalse("the install permission is not requested", asked.contains("android.permission.REQUEST_INSTALL_PACKAGES"))
        tap("apkClose")
        await("row:demo.apk")
    }

    @Test fun theToolsStandInTheGridAndHomeStaysWhereItWas() {
        await("volume:primary")
        assertFalse(shows("வகைகளும் கருவிகளும்"))
        for (tag in listOf("recent", "openBin", "openWifi", "openTasks", "homeSettings", "analyse", "duplicates", "topTen", "homeVault")) await(tag)
        tapScrolled("openBin")
        await("binKeeps")
        back()
        tapScrolled("openTasks")
        awaitThat { ui.screen == Screen.Tasks }
        back()
        tapScrolled("homeSettings")
        await("langTamil")
        var before = 0
        rule.runOnUiThread { before = ui.homeScroll.value }
        back()
        await("homeSettings")
        rule.waitForIdle()
        var after = -1
        rule.runOnUiThread { after = ui.homeScroll.value }
        assertEquals("home is where it was left", before, after)
        node("homeSettings").assertIsDisplayed()
    }

    @Test fun theCursorComesBackToWhatWasOpened() {
        // The folder that is opened is neither the first row nor the last one.
        for (name in listOf("a-first", "inner", "z-last")) File(dir, name).mkdirs()
        File(dir, "zebra.bin").writeText("z")
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        // As with a TV remote: no finger, so a row can hold the cursor.
        instrumentation.setInTouchMode(false)
        try {
            await("volume:primary")
            node("volume:primary").performSemanticsAction(SemanticsActions.OnClick)
            await("pathBar")
            back()
            await("volume:primary")
            awaitThat { focused("volume:primary") }

            open(dir)
            await("row:inner")
            node("row:inner").performSemanticsAction(SemanticsActions.OnClick)
            await("emptyFolder")
            back()
            await("row:inner")
            awaitThat { focused("row:inner") }
            assertFalse(focused("row:a-first"))
        } finally {
            instrumentation.setInTouchMode(true)
        }
    }
}
