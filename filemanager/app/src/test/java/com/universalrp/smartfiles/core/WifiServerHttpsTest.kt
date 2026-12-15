package com.universalrp.smartfiles.core

import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.net.InetAddress
import java.security.KeyStore
import java.security.MessageDigest
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import javax.net.ssl.TrustManagerFactory

/** A browser that will only use the encrypted form (https) on the phone's address. */
class WifiServerHttpsTest {
    private val t = Temp()
    private val shared = t.dir("shared")
    private val events = ArrayList<WifiServer.Event>()
    private var server: WifiServer? = null

    @After fun clean() { server?.stop(); t.clean() }

    private fun start(change: Boolean = false): WifiServer {
        val s = WifiServer(
            shared, InetAddress.getLoopbackAddress(),
            WifiServer.Options(true, change, false, "Test phone", "en"),
            asset = { name -> ("asset:$name").toByteArray() },
            events = { synchronized(events) { events.add(it) } },
            bin = { f -> f.deleteRecursively() },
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
    private var agreed = ""
    private var shown: X509Certificate? = null

    /**
     * [trusting] is what the person does by choosing "go on anyway": from then on the browser
     * accepts this one certificate of the phone, and no other.
     */
    private fun socket(trusting: Boolean, version: String?): SSLSocket {
        val context = SSLContext.getInstance("TLS")
        if (trusting) {
            val phone = CertificateFactory.getInstance("X.509").generateCertificate(ByteArrayInputStream(server!!.certificate!!))
            val store = KeyStore.getInstance(KeyStore.getDefaultType())
            store.load(null, null)
            store.setCertificateEntry("phone", phone)
            val trust = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
            trust.init(store)
            context.init(null, trust.trustManagers, null)
        } else {
            context.init(null, null, null)
        }
        val socket = context.socketFactory.createSocket(InetAddress.getLoopbackAddress(), server!!.port) as SSLSocket
        socket.soTimeout = 15_000
        if (version != null) socket.enabledProtocols = arrayOf(version)
        return socket
    }

    private fun call(method: String, target: String, body: ByteArray? = null, headers: Map<String, String> = emptyMap(),
                     auth: Boolean = true, version: String? = null): Resp {
        val s = server!!
        socket(true, version).use { socket ->
            socket.startHandshake()
            agreed = socket.session.protocol
            shown = socket.session.peerCertificates[0] as X509Certificate
            val all = LinkedHashMap<String, String>()
            all["Host"] = "127.0.0.1:${s.port}"
            if (auth && cookie.isNotEmpty()) all["Cookie"] = "sfm=$cookie"
            if (auth && token.isNotEmpty() && method == "POST") all["X-SFM-Token"] = token
            if (body != null || method == "POST") all["Content-Length"] = (body?.size ?: 0).toString()
            all.putAll(headers)
            val head = StringBuilder("$method $target HTTP/1.1\r\n")
            for ((k, v) in all) head.append(k).append(": ").append(v).append("\r\n")
            head.append("\r\n")
            val out = socket.outputStream
            out.write(head.toString().toByteArray(Charsets.ISO_8859_1))
            if (body != null) out.write(body)
            out.flush()
            val raw = ByteArrayOutputStream()
            socket.inputStream.copyTo(raw)
            val bytes = raw.toByteArray()
            val text = String(bytes, Charsets.ISO_8859_1)
            val split = text.indexOf("\r\n\r\n")
            if (split < 0) return Resp(0, emptyMap(), ByteArray(0))
            val lines = text.substring(0, split).split("\r\n")
            val map = lines.drop(1).associate { it.substringBefore(':').lowercase() to it.substringAfter(':').trim() }
            return Resp(lines[0].split(' ')[1].toInt(), map, bytes.copyOfRange(split + 4, bytes.size))
        }
    }

    private fun plain(method: String, target: String, cookieValue: String = ""): Int {
        val s = server!!
        java.net.Socket(InetAddress.getLoopbackAddress(), s.port).use { socket ->
            socket.soTimeout = 10_000
            val head = "$method $target HTTP/1.1\r\nHost: 127.0.0.1:${s.port}\r\n" +
                (if (cookieValue.isNotEmpty()) "Cookie: sfm=$cookieValue\r\n" else "") + "\r\n"
            socket.getOutputStream().write(head.toByteArray(Charsets.ISO_8859_1))
            socket.getOutputStream().flush()
            val raw = ByteArrayOutputStream()
            try { socket.getInputStream().copyTo(raw) } catch (e: IOException) { }
            return String(raw.toByteArray(), Charsets.ISO_8859_1).substringBefore("\r\n").split(' ').getOrNull(1)?.toIntOrNull() ?: 0
        }
    }

    private fun signIn(s: WifiServer): Resp {
        val r = call("POST", "/api/login", s.code.toByteArray(), auth = false)
        assertEquals(200, r.status)
        cookie = Regex("sfm=([0-9a-f]+)").find(r.headers["set-cookie"]!!)!!.groupValues[1]
        token = Regex("\"token\":\"([0-9a-f]+)\"").find(r.text)!!.groupValues[1]
        return r
    }

    @Test fun aBrowserThatUsesHttpsGetsTheSamePageOnTheSamePort() {
        val s = start()
        assertTrue(s.encryptedOffered)
        assertFalse(s.httpsTried)
        val r = call("GET", "/")
        assertEquals(200, r.status)
        assertEquals("asset:index.html", r.text)
        assertEquals("nosniff", r.headers["x-content-type-options"])
        assertTrue(s.httpsTried)
        assertTrue(s.lastEncrypted)
        assertFalse(s.httpsWaiting)
        assertEquals(1, s.encryptedRequests)
        assertEquals(1, s.contacts)
        // The plain address goes on working next to it.
        assertEquals(200, plain("GET", "/"))
        assertFalse(s.lastEncrypted)
        assertEquals(1, s.encryptedRequests)
    }

    @Test fun theCertificateShownToTheBrowserIsTheOneThePhoneNames() {
        val s = start()
        call("GET", "/")
        val shown = shown!!
        val print = MessageDigest.getInstance("SHA-256").digest(shown.encoded).joinToString(":") { "%02X".format(it) }
        assertEquals(s.fingerprint, print)
        shown.verify(shown.publicKey)
        assertEquals(listOf<Any?>(7, "127.0.0.1"), shown.subjectAlternativeNames.first())
    }

    @Test fun aCertificateAcceptedOnceDoesNotCoverTheNextStart() {
        val first = start()
        assertEquals(200, call("GET", "/").status)
        val old = first.certificate!!
        first.stop()
        assertEquals(null, first.certificate)
        val second = start()
        assertFalse(old.contentEquals(second.certificate!!))
    }

    @Test fun bothCurrentVersionsWork() {
        start()
        assertEquals(200, call("GET", "/", version = "TLSv1.3").status)
        assertEquals("TLSv1.3", agreed)
        // Android 8 and 9 and older TV browsers have 1.2 only.
        assertEquals(200, call("GET", "/", version = "TLSv1.2").status)
        assertEquals("TLSv1.2", agreed)
    }

    @Test fun aBrowserThatStopsAtTheCertificateIsShownAsWaitingUntilSomethingIsAnswered() {
        val s = start()
        val told = java.util.concurrent.atomic.AtomicInteger(0)
        s.onContact = { told.incrementAndGet() }
        // A browser before the person has chosen to go on: it does not accept the certificate.
        val refused = try { socket(false, null).use { it.startHandshake() }; false } catch (e: IOException) { true }
        assertTrue("an unknown certificate must not be accepted silently", refused)
        val until = System.currentTimeMillis() + 5_000
        while (!s.httpsWaiting && System.currentTimeMillis() < until) Thread.sleep(20)
        assertTrue(s.httpsTried)
        assertTrue(s.httpsWaiting)
        assertEquals(0, s.encryptedRequests)
        assertTrue(told.get() >= 1)
        // The person goes on: the notice ends.
        assertEquals(200, call("GET", "/").status)
        assertFalse(s.httpsWaiting)
        assertTrue(s.lastEncrypted)
        // A browser that has gone on still begins connections that it ends at the certificate
        // and repeats at once. That is not shown as waiting again.
        val before = s.contacts
        try { socket(false, null).use { it.startHandshake() } } catch (e: IOException) { }
        val wait = System.currentTimeMillis() + 5_000
        while (s.contacts == before && System.currentTimeMillis() < wait) Thread.sleep(20)
        Thread.sleep(100)
        assertEquals(before + 1, s.contacts)
        assertFalse(s.httpsWaiting)
    }

    @Test fun signingInOverHttpsGivesACookieForHttpsOnly() {
        val s = start()
        val r = signIn(s)
        val set = r.headers["set-cookie"]!!
        assertTrue(set.contains("; Secure")); assertTrue(set.contains("HttpOnly")); assertTrue(set.contains("SameSite=Strict"))
        assertEquals(1, s.signedIn)
        synchronized(events) {
            assertEquals(WifiServer.EventKind.SIGNED_IN, events.last().kind)
            assertTrue(events.last().encrypted)
        }
        assertEquals(200, call("GET", "/api/list?path=/").status)
        // The same sign-in is not taken on the plain form.
        assertEquals(401, plain("GET", "/api/list?path=/", cookie))
    }

    @Test fun theOriginMustBeThisPageInItsEncryptedForm() {
        val s = start()
        val port = s.port
        assertEquals(403, call("POST", "/api/login", s.code.toByteArray(), mapOf("Origin" to "http://127.0.0.1:$port"), auth = false).status)
        assertEquals(403, call("POST", "/api/login", s.code.toByteArray(), mapOf("Origin" to "https://evil.example"), auth = false).status)
        assertEquals(200, call("POST", "/api/login", s.code.toByteArray(), mapOf("Origin" to "https://127.0.0.1:$port"), auth = false).status)
    }

    @Test fun aLargeFileGoesBothWaysUnchangedOverHttps() {
        val s = start(); signIn(s)
        val bytes = ByteArray(3 * 1024 * 1024 + 123)
        java.util.Random(7).nextBytes(bytes)
        assertEquals(200, call("POST", "/api/upload?path=/&name=big.bin", bytes).status)
        assertArrayEquals(bytes, File(shared, "big.bin").readBytes())
        val back = call("GET", "/dl?path=/big.bin")
        assertEquals(200, back.status)
        assertArrayEquals(bytes, back.body)
        val part = call("GET", "/dl?path=/big.bin", headers = mapOf("Range" to "bytes=1000000-1000099"))
        assertEquals(206, part.status)
        assertArrayEquals(bytes.copyOfRange(1000000, 1000100), part.body)
    }

    @Test fun aTicketFromTheEncryptedPageAlsoWorksForADownloaderThatUsesThePlainForm() {
        val s = start(); signIn(s)
        File(shared, "film.bin").writeBytes(ByteArray(70_000) { (it % 251).toByte() })
        val made = call("POST", "/api/ticket?path=/film.bin")
        assertEquals(200, made.status)
        val word = Regex("\"ticket\":\"([0-9a-f]{32})\"").find(made.text)!!.groupValues[1]
        // A TV browser's downloader turns the phone's own certificate away, so it asks plainly.
        assertEquals(200, plain("GET", "/dl?ticket=$word"))
        val secure = call("GET", "/dl?ticket=$word", auth = false)
        assertEquals(200, secure.status); assertEquals(70_000, secure.body.size)
        // The sign-in itself still does not cross over: only the one ticketed file does.
        assertEquals(401, plain("GET", "/dl?path=/film.bin", cookie))
        assertEquals(401, plain("GET", "/api/list?path=/", cookie))
        synchronized(events) {
            val downloads = events.filter { it.kind == WifiServer.EventKind.DOWNLOAD }
            assertEquals(listOf(false, true), downloads.map { it.encrypted })
        }
    }

    @Test fun aWrongCodeIsCountedOverHttpsToo() {
        val s = start()
        repeat(WifiServer.MAX_WRONG_CODES) { call("POST", "/api/login", "000000x".toByteArray(), auth = false) }
        assertTrue(s.locked)
        assertEquals(423, call("POST", "/api/login", s.code.toByteArray(), auth = false).status)
    }

    @Test fun aGreetingThatIsNotRealIsDroppedWithoutHarm() {
        val s = start()
        java.net.Socket(InetAddress.getLoopbackAddress(), s.port).use { socket ->
            socket.soTimeout = 8_000
            // Looks like the start of https, then nonsense.
            socket.getOutputStream().write(byteArrayOf(0x16, 0x03, 0x01, 0x00, 0x05, 1, 2, 3, 4, 5))
            socket.getOutputStream().flush()
            val raw = ByteArrayOutputStream()
            try { socket.getInputStream().copyTo(raw) } catch (e: IOException) { }
            assertFalse(String(raw.toByteArray(), Charsets.ISO_8859_1).contains("HTTP/1.1"))
        }
        assertEquals(200, call("GET", "/").status)
        assertEquals(200, plain("GET", "/"))
    }
}
