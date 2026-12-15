package com.universalrp.smartfiles

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.universalrp.smartfiles.core.ArchiveType
import com.universalrp.smartfiles.core.Archives
import com.universalrp.smartfiles.core.FileOps
import com.universalrp.smartfiles.core.Hashing
import com.universalrp.smartfiles.core.JobKind
import com.universalrp.smartfiles.core.LocalStorage
import com.universalrp.smartfiles.core.Storages
import com.universalrp.smartfiles.core.Trash
import com.universalrp.smartfiles.core.WifiServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.InetAddress
import java.net.Socket

/** The file engine on a real Android system: the same code as the unit tests, on the phone's own storage. */
@RunWith(AndroidJUnit4::class)
class EngineOnDeviceTest {
    @get:Rule val prepared = Prepared()
    private val made = ArrayList<File>()

    private fun folder(name: String) = Prepared.folder(name).also { made.add(it) }

    @After fun clean() { made.forEach(Prepared::clean) }

    private fun tree(dir: File): Map<String, String> =
        dir.walkTopDown().filter { it.isFile }.associate { it.relativeTo(dir).path to it.readText() }

    @Test fun everyArchiveKindIsMadeAndOpenedOnAndroid() {
        val dir = folder("archives")
        val source = File(dir, "Album").apply { mkdirs() }
        File(source, "a.txt").writeText("alpha")
        File(source, "deep/more").mkdirs()
        File(source, "deep/more/தமிழ் கோப்பு.txt").writeText("வணக்கம்")
        File(source, "big.bin").writeBytes(ByteArray(3_000_000) { (it % 251).toByte() })
        val expected = tree(source)
        for (type in listOf(ArchiveType.ZIP, ArchiveType.SEVEN_Z, ArchiveType.TAR_GZ, ArchiveType.TAR)) {
            val archive = File(dir, "out" + type.suffixes.first())
            Prepared.run(JobKind.COMPRESS) { Archives.create(it, type, listOf(source), archive) }
            assertTrue("$type was not written", archive.length() > 0)
            assertEquals("$type: nothing may be left under a temporary name", 0, dir.list()!!.count { it.endsWith(".part") })
            val listed = Archives.list(archive).filter { !it.isDir }.map { it.path }.toSet()
            assertEquals(type.name, expected.keys.map { "Album/$it" }.toSet(), listed)
            val target = File(dir, "x-" + type.name).apply { mkdirs() }
            var out: File? = null
            Prepared.run(JobKind.EXTRACT) { out = Archives.extract(it, archive, target) }
            assertEquals(type.name, expected, tree(File(out!!, "Album")))
        }
    }

    @Test fun copyMoveBinAndRestoreWorkOnTheSharedStorage() {
        val dir = folder("ops")
        val storage = LocalStorage()
        val ops = FileOps(Storages(listOf(storage)))
        val from = File(dir, "from").apply { mkdirs() }
        File(from, "one.txt").writeText("1")
        File(from, "sub").mkdirs()
        File(from, "sub/two.txt").writeText("22")
        val to = File(dir, "to").apply { mkdirs() }
        val copy = Prepared.run(JobKind.COPY) { ops.transfer(it, listOf(from.path), to.path, move = false) }
        assertEquals(0, copy.problemCount)
        assertEquals(tree(from), tree(File(to, "from")))
        Prepared.run(JobKind.COPY) { ops.transfer(it, listOf(File(from, "one.txt").path), File(to, "from").path, move = false) }
        assertEquals("the copy that met the same name was kept beside it", "1", File(to, "from/one (1).txt").readText())
        Prepared.run(JobKind.MOVE) { ops.transfer(it, listOf(File(from, "sub").path), to.path, move = true) }
        assertFalse(File(from, "sub").exists())
        assertEquals("22", File(to, "sub/two.txt").readText())

        assertTrue("the test folder must lie on a storage the app knows", Hub.trash.canBin(to))
        val entry = Hub.trash.bin(File(to, "sub"))
        assertFalse(File(to, "sub").exists())
        assertTrue(File(File(Hub.volumes.first { it.primary }.root, Trash.BIN_NAME), ".nomedia").exists())
        assertTrue(Hub.trash.list().any { it.id == entry.id })
        val back = Hub.trash.restore(entry)
        assertEquals(File(to, "sub"), back)
        assertEquals("22", File(back, "two.txt").readText())

        val sums = File(to, "sub/two.txt").inputStream().use { Hashing.all(it, { false }) { } }
        assertEquals("b6d767d2f8ed5d21a44b0e5886680cb9", sums!!["MD5"])
        Prepared.run(JobKind.DELETE) { ops.delete(it, listOf(to.path)) }
        assertFalse(to.exists())
    }

    // Named in numbers on purpose: on Android "the loopback address" is the IPv6 one, and the
    // page checks the Host line against the address it was started on.
    private val loopback = InetAddress.getByName("127.0.0.1")

    private fun http(port: Int, request: String): String {
        Socket(loopback, port).use { socket ->
            socket.soTimeout = 10_000
            socket.getOutputStream().apply { write(request.toByteArray(Charsets.ISO_8859_1)); flush() }
            val out = ByteArrayOutputStream()
            socket.getInputStream().copyTo(out)
            return out.toString("UTF-8")
        }
    }

    @Test fun theWifiPageIsServedFromTheAppAndNeedsTheCode() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val dir = folder("wifi")
        File(dir, "hello.txt").writeText("hello from the phone")
        val server = WifiServer(
            dir, loopback, WifiServer.Options(true, false, false, "Test phone", "ta"),
            asset = { name -> try { context.assets.open("wifi/$name").use { it.readBytes() } } catch (e: java.io.IOException) { null } },
        )
        val port = server.start(0..0)
        try {
            val host = "Host: 127.0.0.1:$port\r\n"
            for (page in listOf("/" to "<!doctype html>", "/app.js" to "'use strict'", "/app.css" to "color-scheme")) {
                val reply = http(port, "GET ${page.first} HTTP/1.1\r\n$host\r\n")
                assertTrue(page.first + " answered " + reply.take(60), reply.startsWith("HTTP/1.1 200 "))
                assertTrue(page.first, reply.contains(page.second))
            }
            assertTrue(http(port, "GET /api/list?path=/ HTTP/1.1\r\n$host\r\n").startsWith("HTTP/1.1 401 "))
            val login = http(port, "POST /api/login HTTP/1.1\r\n${host}Content-Length: 6\r\n\r\n${server.code}")
            assertTrue(login, login.startsWith("HTTP/1.1 200 "))
            val cookie = Regex("sfm=([0-9a-f]+)").find(login)
            assertNotNull(cookie)
            val list = http(port, "GET /api/list?path=/ HTTP/1.1\r\n${host}Cookie: sfm=${cookie!!.groupValues[1]}\r\n\r\n")
            assertTrue(list, list.contains("\"n\":\"hello.txt\""))
            val file = http(port, "GET /dl?path=/hello.txt HTTP/1.1\r\n${host}Cookie: sfm=${cookie.groupValues[1]}\r\n\r\n")
            assertTrue(file.endsWith("hello from the phone"))
            assertTrue(file.contains("Content-Disposition: attachment"))
        } finally {
            server.stop()
        }
    }
}
