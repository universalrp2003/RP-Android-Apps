package com.universalrp.smartfiles.core

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.InetAddress
import java.net.Socket
import java.nio.file.Files

class WifiServerTest {
    private val t = Temp()
    private val shared = t.dir("shared")
    private val binned = ArrayList<String>()
    private val events = ArrayList<WifiServer.EventKind>()
    private var server: WifiServer? = null

    @After fun clean() { server?.stop(); t.clean() }

    private fun start(upload: Boolean = true, change: Boolean = false, hidden: Boolean = false, encrypted: Boolean = true): WifiServer {
        val s = WifiServer(
            shared, InetAddress.getLoopbackAddress(),
            WifiServer.Options(upload, change, hidden, "Test phone", "en"),
            asset = { name -> ("asset:$name").toByteArray() },
            events = { synchronized(events) { events.add(it.kind) } },
            bin = { f -> binned.add(f.name); f.deleteRecursively() },
            offerEncrypted = encrypted,
        )
        s.start(0..0)
        server = s
        return s
    }

    private class Resp(val status: Int, val headers: Map<String, String>, val body: ByteArray) {
        val text: String get() = String(body, Charsets.UTF_8)
    }

    private var cookie = ""
    private var token = ""

    private fun call(method: String, target: String, body: ByteArray? = null, headers: Map<String, String> = emptyMap(),
                     host: String? = null, auth: Boolean = true, declaredLength: Int? = null): Resp {
        val s = server!!
        Socket(InetAddress.getLoopbackAddress(), s.port).use { socket ->
            socket.soTimeout = 10_000
            val all = LinkedHashMap<String, String>()
            all["Host"] = host ?: "127.0.0.1:${s.port}"
            if (auth && cookie.isNotEmpty()) all["Cookie"] = "other=1; sfm=$cookie"
            if (auth && token.isNotEmpty() && method == "POST") all["X-SFM-Token"] = token
            if (body != null || method == "POST") all["Content-Length"] = (declaredLength ?: body?.size ?: 0).toString()
            all.putAll(headers)
            val head = StringBuilder("$method $target HTTP/1.1\r\n")
            for ((k, v) in all) if (v.isNotEmpty()) head.append(k).append(": ").append(v).append("\r\n")
            head.append("\r\n")
            val out = socket.getOutputStream()
            out.write(head.toString().toByteArray(Charsets.ISO_8859_1))
            if (body != null) out.write(body)
            out.flush()
            if (declaredLength != null && declaredLength > (body?.size ?: 0)) socket.shutdownOutput()
            val raw = ByteArrayOutputStream()
            try { socket.getInputStream().copyTo(raw) } catch (e: java.io.IOException) { }
            val bytes = raw.toByteArray()
            val text = String(bytes, Charsets.ISO_8859_1)
            val split = text.indexOf("\r\n\r\n")
            if (split < 0) return Resp(0, emptyMap(), ByteArray(0))
            val lines = text.substring(0, split).split("\r\n")
            val map = lines.drop(1).associate { it.substringBefore(':').lowercase() to it.substringAfter(':').trim() }
            return Resp(lines[0].split(' ')[1].toInt(), map, bytes.copyOfRange(split + 4, bytes.size))
        }
    }

    private fun signIn(s: WifiServer) {
        val r = call("POST", "/api/login", s.code.toByteArray(), auth = false)
        assertEquals(200, r.status)
        cookie = Regex("sfm=([0-9a-f]+)").find(r.headers["set-cookie"]!!)!!.groupValues[1]
        token = Regex("\"token\":\"([0-9a-f]+)\"").find(r.text)!!.groupValues[1]
    }

    @Test fun thePageOpensButNoFileIsShownBeforeTheCode() {
        start(); t.file("shared/a.txt")
        assertEquals("asset:index.html", call("GET", "/").text)
        assertEquals(401, call("GET", "/api/list?path=/").status)
        assertEquals(401, call("GET", "/dl?path=/a.txt").status)
        assertEquals(401, call("POST", "/api/upload?path=/&name=x.txt", "x".toByteArray()).status)
        val state = call("GET", "/api/state").text
        assertTrue(state.contains("\"signedIn\":false"))
        assertFalse("no secret before signing in", state.contains("token"))
    }

    @Test fun theCookieCannotBeReadByScriptAndIsNotSentFromOtherSites() {
        val s = start()
        val r = call("POST", "/api/login", s.code.toByteArray(), auth = false)
        val set = r.headers["set-cookie"]!!
        assertTrue(set.contains("HttpOnly")); assertTrue(set.contains("SameSite=Strict"))
        assertEquals("nosniff", r.headers["x-content-type-options"])
        assertEquals("DENY", r.headers["x-frame-options"])
        assertTrue(r.headers["content-security-policy"]!!.contains("default-src 'none'"))
    }

    @Test fun fiveWrongCodesLockTheDoorUntilThePhoneGivesANewCode() {
        val s = start()
        val wrong = if (s.code == "000000") "111111" else "000000"
        for (left in 4 downTo 1) {
            val r = call("POST", "/api/login", wrong.toByteArray(), auth = false)
            assertEquals(403, r.status)
            assertTrue(r.text.contains("\"$left\""))
        }
        assertEquals(423, call("POST", "/api/login", wrong.toByteArray(), auth = false).status)
        assertTrue(s.locked)
        assertEquals("even the right code is refused while locked", 423, call("POST", "/api/login", s.code.toByteArray(), auth = false).status)
        assertTrue(events.contains(WifiServer.EventKind.LOCKED))
        val old = s.code
        s.renewCode()
        assertFalse(s.locked)
        assertEquals(403, call("POST", "/api/login", (if (old == s.code) wrong else old).toByteArray(), auth = false).status)
        signIn(s)
    }

    @Test fun aNewCodeSignsEveryComputerOut() {
        val s = start(); signIn(s)
        assertEquals(200, call("GET", "/api/list?path=/").status)
        s.renewCode()
        assertEquals(401, call("GET", "/api/list?path=/").status)
    }

    @Test fun theListShowsTheFolderWithoutHiddenFilesTheBinOrHalfUploads() {
        val s = start(); signIn(s)
        t.file("shared/b.txt", "12345"); t.dir("shared/Folder"); t.file("shared/.hidden"); t.file("shared/${Trash.BIN_NAME}/x")
        t.file("shared/.sfm-abcd1234.part"); t.file("shared/a\"<b>.txt")
        val text = call("GET", "/api/list?path=/").text
        assertTrue(text.startsWith("{\"path\":\"/\""))
        assertTrue(text.contains("{\"n\":\"Folder\",\"d\":true"))
        assertTrue(text.contains("{\"n\":\"b.txt\",\"d\":false,\"s\":5"))
        assertTrue("odd names are escaped", text.contains("a\\\"\\u003cb\\u003e.txt"))
        assertFalse(text.contains("hidden")); assertFalse(text.contains(Trash.BIN_NAME)); assertFalse(text.contains(".part"))
        assertTrue(text.indexOf("Folder") < text.indexOf("b.txt"))
        assertEquals(404, call("GET", "/api/list?path=/.hidden").status)
        assertEquals(404, call("GET", "/dl?path=/${Trash.BIN_NAME}/x").status)
    }

    @Test fun hiddenFilesAreShownWhenThePhoneAllowsItButNeverTheBin() {
        val s = start(hidden = true); signIn(s)
        t.file("shared/.hidden"); t.file("shared/${Trash.BIN_NAME}/x")
        val text = call("GET", "/api/list?path=/").text
        assertTrue(text.contains(".hidden")); assertFalse(text.contains(Trash.BIN_NAME))
    }

    @Test fun nothingOutsideTheSharedFolderCanBeNamed() {
        val s = start(change = true); signIn(s)
        t.file("secret.txt", "S"); t.file("shared/in.txt", "I")
        Files.createSymbolicLink(File(shared, "link").toPath(), t.root.toPath())
        for (path in listOf("/..", "/../", "/../secret.txt", "/%2e%2e/secret.txt", "/a/../../secret.txt", "/..%2fsecret.txt",
            "/%2e%2e%2fsecret.txt", "/link/secret.txt", "/..\\secret.txt", "/%00", "//../secret.txt")) {
            for (api in listOf("/api/list?path=", "/dl?path=")) {
                val r = call("GET", api + path)
                assertTrue("$api$path gave ${r.status}", r.status == 404 || r.status == 400)
                assertFalse(r.text.contains("secret"))
            }
            assertTrue(call("POST", "/api/delete?path=$path").status in listOf(400, 404))
            assertTrue(call("POST", "/api/upload?path=$path&name=x.txt", "x".toByteArray()).status in listOf(400, 404))
        }
        assertEquals("S", File(t.root, "secret.txt").readText())
        assertEquals(0, binned.size)
        assertEquals(400, call("GET", "/api/list?path=%zz").status)
        assertEquals(400, call("GET", "/api/list?path=%ff%fe").status)
        assertEquals(400, call("POST", "/api/upload?path=/&name=..%2f..%2fevil.txt", "x".toByteArray()).status)
        assertEquals(400, call("POST", "/api/upload?path=/&name=..", "x".toByteArray()).status)
        assertFalse(File(t.root, "evil.txt").exists())
    }

    @Test fun aFileIsAlwaysSentAsADownloadWholeOrInPart() {
        val s = start(); signIn(s)
        t.file("shared/page.html", "<script>alert(1)</script>"); t.file("shared/பாடல்.mp3", "0123456789")
        val page = call("GET", "/dl?path=/page.html")
        assertEquals(200, page.status)
        assertEquals("application/octet-stream", page.headers["content-type"])
        assertTrue(page.headers["content-disposition"]!!.startsWith("attachment;"))
        val song = call("GET", "/dl?path=/" + java.net.URLEncoder.encode("பாடல்.mp3", "UTF-8"))
        assertEquals("0123456789", song.text)
        assertTrue(song.headers["content-disposition"]!!.contains("filename*=UTF-8''%E0%AE%AA"))
        val part = call("GET", "/dl?path=/page.html", headers = mapOf("Range" to "bytes=8-12"))
        assertEquals(206, part.status); assertEquals("alert", part.text); assertEquals("bytes 8-12/25", part.headers["content-range"])
        assertEquals("</script>", call("GET", "/dl?path=/page.html", headers = mapOf("Range" to "bytes=16-")).text)
        assertEquals("ipt>", call("GET", "/dl?path=/page.html", headers = mapOf("Range" to "bytes=-4")).text)
        assertEquals(416, call("GET", "/dl?path=/page.html", headers = mapOf("Range" to "bytes=99-")).status)
        assertEquals(404, call("GET", "/dl?path=/").status)
        assertTrue(events.contains(WifiServer.EventKind.DOWNLOAD))
    }

    @Test fun anUploadArrivesWholeAndNeverReplacesAFileOnThePhone() {
        val s = start(); signIn(s)
        t.file("shared/a.txt", "phone's own")
        val r = call("POST", "/api/upload?path=/&name=a.txt", "from the computer".toByteArray())
        assertEquals(200, r.status)
        assertEquals("{\"name\":\"a (1).txt\"}", r.text)
        assertEquals("phone's own", File(shared, "a.txt").readText())
        assertEquals("from the computer", File(shared, "a (1).txt").readText())
        t.dir("shared/sub")
        assertEquals(200, call("POST", "/api/upload?path=/sub&name=" + java.net.URLEncoder.encode("தமிழ் கோப்பு.txt", "UTF-8").replace("+", "%20"), "த".toByteArray()).status)
        assertEquals(1, File(shared, "sub").list()!!.size)
        assertEquals(200, call("POST", "/api/upload?path=/&name=empty.txt", ByteArray(0)).status)
        assertEquals(0L, File(shared, "empty.txt").length())
    }

    @Test fun anUploadThatBreaksOffLeavesNothing() {
        val s = start(); signIn(s)
        call("POST", "/api/upload?path=/&name=big.bin", "only part".toByteArray(), declaredLength = 5000)
        assertEquals(0, shared.list()!!.size)
    }

    @Test fun aChangeNeedsThePagesSecretItsOwnOriginAndAPost() {
        val s = start(change = true); signIn(s)
        t.file("shared/a.txt")
        val body = "x".toByteArray()
        assertEquals("no secret header", 403, call("POST", "/api/upload?path=/&name=x.txt", body, headers = mapOf("X-SFM-Token" to "")).status)
        assertEquals("wrong secret", 403, call("POST", "/api/upload?path=/&name=x.txt", body, headers = mapOf("X-SFM-Token" to "0".repeat(32))).status)
        assertEquals("another website", 403, call("POST", "/api/upload?path=/&name=x.txt", body, headers = mapOf("Origin" to "http://evil.example")).status)
        assertEquals("a plain link", 405, call("GET", "/api/delete?path=/a.txt").status)
        assertEquals(405, call("GET", "/api/upload?path=/&name=x.txt").status)
        assertEquals(403, call("POST", "/api/login", s.code.toByteArray(), headers = mapOf("Origin" to "http://evil.example"), auth = false).status)
        assertEquals(listOf("a.txt"), shared.list()!!.toList())
        assertEquals(200, call("POST", "/api/upload?path=/&name=x.txt", body, headers = mapOf("Origin" to "http://127.0.0.1:${s.port}")).status)
    }

    @Test fun aRequestForAnotherHostNameIsTurnedAway() {
        val s = start(); signIn(s)
        assertEquals(400, call("GET", "/api/list?path=/", host = "evil.example:${s.port}").status)
        assertEquals(400, call("GET", "/", host = "localhost:${s.port}").status)
        assertEquals(400, call("GET", "/", host = "127.0.0.1").status)
    }

    @Test fun thePhoneCanTellWhichDeviceReachedIt() {
        val s = start()
        val told = java.util.concurrent.atomic.AtomicInteger(0)
        s.onContact = { told.incrementAndGet() }
        assertEquals(0, s.contacts)
        assertEquals("", s.lastPeer)
        assertEquals(200, call("GET", "/").status)
        assertEquals(1, s.contacts)
        assertEquals("127.0.0.1", s.lastPeer)
        assertTrue(s.lastContact > 0)
        assertEquals(1, told.get())
        // A request that is turned away still counts: the device did reach the phone.
        assertEquals(400, call("GET", "/", host = "evil.example").status)
        assertEquals(2, s.contacts)
        assertEquals(0, s.refused)
        assertFalse(s.httpsTried)
    }

    @Test fun withoutACertificateAnHttpsGreetingIsClosedAtOnceAndNoted() {
        val s = start(encrypted = false)
        assertFalse(s.encryptedOffered)
        assertEquals("", s.fingerprint)
        val began = System.currentTimeMillis()
        Socket(InetAddress.getLoopbackAddress(), s.port).use { socket ->
            socket.soTimeout = 8_000
            // The first bytes a browser sends when it tries https:// on this address.
            socket.getOutputStream().write(byteArrayOf(0x16, 0x03, 0x01, 0x02, 0x00, 0x01, 0x00, 0x01, 0xfc.toByte(), 0x03, 0x03))
            socket.getOutputStream().flush()
            assertEquals(-1, socket.getInputStream().read())
        }
        assertTrue("closed without waiting", System.currentTimeMillis() - began < 4_000)
        assertTrue(s.httpsTried)
        assertTrue(s.httpsWaiting)
        // The notice on the phone ends as soon as the plain address is used.
        assertEquals(200, call("GET", "/").status)
        assertFalse(s.httpsWaiting)
        assertFalse(s.lastEncrypted)
    }

    @Test fun spareConnectionsThatSendNothingDoNotShutOutARealRequest() {
        val s = start()
        val spare = (1..12).map { Socket(InetAddress.getLoopbackAddress(), s.port) }
        try {
            Thread.sleep(200)
            assertEquals(200, call("GET", "/").status)
            assertEquals(200, call("GET", "/app.js").status)
            // They sent nothing, so they are not counted as a device that reached the page.
            assertEquals(2, s.contacts)
        } finally {
            for (socket in spare) try { socket.close() } catch (e: java.io.IOException) { }
        }
    }

    @Test fun sendingToThePhoneCanBeSwitchedOff() {
        val s = start(upload = false); signIn(s)
        assertEquals(403, call("POST", "/api/upload?path=/&name=x.txt", "x".toByteArray()).status)
        assertEquals(403, call("POST", "/api/mkdir?path=/&name=new").status)
        assertEquals(0, shared.list()!!.size)
        assertTrue(call("GET", "/api/state").text.contains("\"upload\":false"))
    }

    @Test fun renamingAndDeletingAreOffUnlessThePhoneAllowsThem() {
        val s = start(change = false); signIn(s)
        t.file("shared/a.txt")
        assertEquals(403, call("POST", "/api/delete?path=/a.txt").status)
        assertEquals(403, call("POST", "/api/rename?path=/a.txt&name=b.txt").status)
        assertEquals(listOf("a.txt"), shared.list()!!.toList())
        assertEquals(0, binned.size)
    }

    @Test fun whenAllowedADeletionGoesToTheBinAndARenameNeverReplaces() {
        val s = start(change = true); signIn(s)
        t.file("shared/a.txt", "A"); t.file("shared/b.txt", "B"); t.dir("shared/d")
        assertEquals(409, call("POST", "/api/rename?path=/a.txt&name=b.txt").status)
        assertEquals("B", File(shared, "b.txt").readText())
        assertEquals(400, call("POST", "/api/rename?path=/a.txt&name=" + java.net.URLEncoder.encode("a/b", "UTF-8")).status)
        assertEquals(200, call("POST", "/api/rename?path=/a.txt&name=c.txt").status)
        assertEquals("A", File(shared, "c.txt").readText())
        assertEquals(200, call("POST", "/api/delete?path=/d").status)
        assertEquals(listOf("d"), binned)
        assertEquals("the shared folder itself cannot be deleted", 404, call("POST", "/api/delete?path=/").status)
        assertEquals(200, call("POST", "/api/mkdir?path=/&name=new").status)
        assertEquals(409, call("POST", "/api/mkdir?path=/&name=new").status)
    }

    @Test fun malformedRequestsAreRefusedWithoutHarm() {
        val s = start(); signIn(s)
        assertEquals(411, call("POST", "/api/upload?path=/&name=x.txt", "5\r\nhello\r\n0\r\n\r\n".toByteArray(), headers = mapOf("Transfer-Encoding" to "chunked")).status)
        assertEquals(431, call("GET", "/", headers = mapOf("X-Padding" to "a".repeat(20_000))).status)
        assertEquals(405, call("DELETE", "/api/delete?path=/a").status)
        assertEquals(404, call("GET", "/nothing").status)
        assertEquals(413, call("POST", "/api/login", ByteArray(500), auth = false).status)
        assertEquals(0, shared.list()!!.size)
    }

    private fun ticketFor(path: String): String {
        val r = call("POST", "/api/ticket?path=$path")
        assertEquals(200, r.status)
        return Regex("\"ticket\":\"([0-9a-f]{32})\"").find(r.text)!!.groupValues[1]
    }

    @Test fun aTicketFetchesItsOneFileWithoutTheSignInAndMoreThanOnce() {
        val s = start(); signIn(s)
        t.file("shared/song.mp3", "0123456789"); t.file("shared/other.txt", "other")
        val word = ticketFor("/song.mp3")
        // A browser's downloader asks again after the browser itself has asked, and carries no cookie.
        repeat(2) {
            val got = call("GET", "/dl?ticket=$word", auth = false)
            assertEquals(200, got.status); assertEquals("0123456789", got.text)
            assertTrue(got.headers["content-disposition"]!!.startsWith("attachment;"))
            assertEquals("application/octet-stream", got.headers["content-type"])
        }
        val rest = call("GET", "/dl?ticket=$word", headers = mapOf("Range" to "bytes=4-"), auth = false)
        assertEquals(206, rest.status); assertEquals("456789", rest.text)
        // The ticket names its file: a path beside it changes nothing, and it opens no list.
        assertEquals("0123456789", call("GET", "/dl?ticket=$word&path=/other.txt", auth = false).text)
        assertEquals(401, call("GET", "/api/list?path=/&ticket=$word", auth = false).status)
        assertEquals(403, call("GET", "/dl?ticket=" + "0".repeat(32), auth = false).status)
        assertEquals(403, call("GET", "/dl?ticket=", auth = false).status)
    }

    @Test fun aTicketIsGivenOnlyToTheSignedInPageAndOnlyForAFileInTheSharedFolder() {
        val s = start()
        t.file("shared/a.txt", "a"); t.dir("shared/Folder"); t.file("shared/.hidden.txt", "h"); t.file("secret.txt", "s")
        assertEquals(401, call("POST", "/api/ticket?path=/a.txt").status)
        signIn(s)
        assertEquals(405, call("GET", "/api/ticket?path=/a.txt").status)
        assertEquals(403, call("POST", "/api/ticket?path=/a.txt", headers = mapOf("X-SFM-Token" to "wrong")).status)
        assertEquals(403, call("POST", "/api/ticket?path=/a.txt", headers = mapOf("Origin" to "http://evil.example")).status)
        assertEquals(404, call("POST", "/api/ticket?path=/Folder").status)
        assertEquals(404, call("POST", "/api/ticket?path=/.hidden.txt").status)
        assertEquals(404, call("POST", "/api/ticket?path=/../secret.txt").status)
        assertEquals(404, call("POST", "/api/ticket?path=/missing.txt").status)
        assertEquals(200, call("POST", "/api/ticket?path=/a.txt").status)
    }

    @Test fun aTicketRunsOutAfterTenMinutesAtSignOutAndAtANewCode() {
        val s = start(); signIn(s)
        t.file("shared/a.txt", "a")
        var clock = 1_000_000L
        s.now = { clock }
        val timed = ticketFor("/a.txt")
        clock += WifiServer.TICKET_MS
        assertEquals(200, call("GET", "/dl?ticket=$timed", auth = false).status)
        clock += 1
        assertEquals(403, call("GET", "/dl?ticket=$timed", auth = false).status)

        val left = ticketFor("/a.txt")
        assertEquals(200, call("POST", "/api/logout").status)
        assertEquals(403, call("GET", "/dl?ticket=$left", auth = false).status)

        cookie = ""; token = ""
        signIn(s)
        val renewed = ticketFor("/a.txt")
        s.renewCode()
        assertEquals(403, call("GET", "/dl?ticket=$renewed", auth = false).status)
    }

    @Test fun aTicketDoesNotReachAFileThatWasTakenAwayOrHiddenAfterwards() {
        val s = start(); signIn(s)
        val file = t.file("shared/a.txt", "a")
        val word = ticketFor("/a.txt")
        assertTrue(file.renameTo(File(shared, ".a.txt")))
        assertEquals(404, call("GET", "/dl?ticket=$word", auth = false).status)
        assertTrue(File(shared, ".a.txt").delete())
        t.dir("shared/a.txt")
        assertEquals(404, call("GET", "/dl?ticket=$word", auth = false).status)
    }

    @Test fun signingOutEndsTheSession() {
        val s = start(); signIn(s)
        assertEquals(200, call("POST", "/api/logout").status)
        assertEquals(401, call("GET", "/api/list?path=/").status)
        assertNotNull(s.url); assertNull(null)
    }

    @Test fun percentDecodingIsStrict() {
        assertEquals("a b/ç", WifiServer.decode("a%20b/%C3%A7", false))
        assertEquals("a b", WifiServer.decode("a+b", true))
        assertEquals("a+b", WifiServer.decode("a+b", false))
        assertNull(WifiServer.decode("%", false)); assertNull(WifiServer.decode("%4", false)); assertNull(WifiServer.decode("%zz", false))
        assertNull(WifiServer.decode("%c3%28", false))
        assertEquals(6, WifiServer.newCode().length)
    }
}
