package com.universalrp.smartfiles.core

import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLEngine
import javax.net.ssl.SSLEngineResult
import javax.net.ssl.SSLEngineResult.HandshakeStatus
import javax.net.ssl.SSLException

/**
 * The encrypted form of one connection, for the server side.
 *
 * The plain and the encrypted form share one port: the server looks at the first byte to tell
 * them apart, so the connection is already open when encryption begins. This class does the
 * encrypting on top of the two plain streams. One thread uses it, as the server's workers do.
 */
class TlsChannel(context: SSLContext, private val rawIn: InputStream, private val rawOut: OutputStream) {
    private val engine: SSLEngine = context.createSSLEngine().apply {
        useClientMode = false
        // Only the two current versions, and only ciphers that also protect against changes.
        val versions = supportedProtocols.filter { it == "TLSv1.3" || it == "TLSv1.2" }
        if (versions.isNotEmpty()) enabledProtocols = versions.toTypedArray()
        val ciphers = enabledCipherSuites.filter { it.contains("GCM") || it.contains("CHACHA20") }
        if (ciphers.isNotEmpty()) enabledCipherSuites = ciphers.toTypedArray()
    }
    private val packet = engine.session.packetBufferSize
    /** Encrypted bytes from the other side, not yet taken apart. Kept ready for reading. */
    private var netIn: ByteBuffer = ByteBuffer.allocate(packet).apply { limit(0) }
    /** Decrypted bytes, not yet handed to the reader. Kept ready for reading. */
    private var appIn: ByteBuffer = ByteBuffer.allocate(engine.session.applicationBufferSize).apply { limit(0) }
    private val netOut: ByteBuffer = ByteBuffer.allocate(packet)
    private val nothing: ByteBuffer = ByteBuffer.allocate(0)
    private var ended = false

    /** The agreed version, such as TLSv1.3. */
    val protocol: String get() = engine.session.protocol ?: ""

    /** Agrees the keys with the browser. Fails when the browser turns the certificate down. */
    @Throws(IOException::class)
    fun handshake() {
        engine.beginHandshake()
        var turns = 0
        while (true) {
            if (++turns > 10_000) throw SSLException("handshake does not end")
            when (engine.handshakeStatus) {
                HandshakeStatus.NEED_TASK -> tasks()
                HandshakeStatus.NEED_WRAP -> wrapOut(nothing)
                HandshakeStatus.NEED_UNWRAP -> if (!unwrapSome()) throw EOFException("closed during the handshake")
                HandshakeStatus.FINISHED, HandshakeStatus.NOT_HANDSHAKING -> return
                else -> throw SSLException("unexpected handshake state")
            }
        }
    }

    private fun tasks() {
        while (true) (engine.delegatedTask ?: return).run()
    }

    /** Encrypts [source] (or the engine's own messages when it is empty) and sends it. */
    private fun wrapOut(source: ByteBuffer) {
        do {
            netOut.clear()
            val result = engine.wrap(source, netOut)
            netOut.flip()
            if (netOut.hasRemaining()) rawOut.write(netOut.array(), netOut.position(), netOut.remaining())
            when (result.status) {
                SSLEngineResult.Status.OK -> { }
                SSLEngineResult.Status.CLOSED -> { rawOut.flush(); if (source.hasRemaining()) throw IOException("closed"); return }
                else -> throw SSLException("cannot encrypt: ${result.status}")
            }
            if (engine.handshakeStatus == HandshakeStatus.NEED_TASK) tasks()
            if (source.hasRemaining() && result.bytesConsumed() == 0 && result.bytesProduced() == 0) throw SSLException("cannot encrypt")
        } while (source.hasRemaining())
        rawOut.flush()
    }

    private fun fill(): Boolean {
        netIn.compact()
        if (!netIn.hasRemaining()) {
            val bigger = ByteBuffer.allocate(netIn.capacity() * 2)
            netIn.flip(); bigger.put(netIn); netIn = bigger
        }
        val n = rawIn.read(netIn.array(), netIn.position(), netIn.remaining())
        if (n > 0) netIn.position(netIn.position() + n)
        netIn.flip()
        return n > 0
    }

    /**
     * Takes one step with what the other side sent, reading more when needed.
     * False when the other side has closed.
     */
    private fun unwrapSome(): Boolean {
        while (true) {
            if (!netIn.hasRemaining() && !fill()) return false
            appIn.compact()
            val result = try { engine.unwrap(netIn, appIn) } finally { appIn.flip() }
            when (result.status) {
                SSLEngineResult.Status.OK -> {
                    val status = engine.handshakeStatus
                    val idle = result.bytesConsumed() == 0 && result.bytesProduced() == 0
                    // Nothing moved and the engine still waits for the other side: read more.
                    if (idle && (status == HandshakeStatus.NEED_UNWRAP || status == HandshakeStatus.NOT_HANDSHAKING)) {
                        if (!fill()) return false
                    } else return true
                }
                SSLEngineResult.Status.BUFFER_UNDERFLOW -> if (!fill()) return false
                SSLEngineResult.Status.BUFFER_OVERFLOW -> {
                    if (appIn.hasRemaining()) return true
                    val bigger = ByteBuffer.allocate(appIn.capacity() * 2)
                    bigger.limit(0)
                    appIn = bigger
                }
                SSLEngineResult.Status.CLOSED -> return false
                else -> throw SSLException("cannot decrypt")
            }
        }
    }

    val input: InputStream = object : InputStream() {
        override fun read(): Int {
            val one = ByteArray(1)
            return if (read(one, 0, 1) < 0) -1 else one[0].toInt() and 0xFF
        }

        override fun read(target: ByteArray, offset: Int, length: Int): Int {
            if (length == 0) return 0
            var turns = 0
            while (!appIn.hasRemaining()) {
                if (ended) return -1
                if (++turns > 100_000) throw SSLException("no progress")
                when (engine.handshakeStatus) {
                    HandshakeStatus.NEED_TASK -> tasks()
                    HandshakeStatus.NEED_WRAP -> wrapOut(nothing)
                    else -> if (!unwrapSome()) { ended = true; return -1 }
                }
            }
            val n = minOf(length, appIn.remaining())
            appIn.get(target, offset, n)
            return n
        }
    }

    val output: OutputStream = object : OutputStream() {
        override fun write(b: Int) = write(byteArrayOf(b.toByte()), 0, 1)
        override fun write(source: ByteArray, offset: Int, length: Int) {
            if (length > 0) wrapOut(ByteBuffer.wrap(source, offset, length))
        }
        override fun flush() = rawOut.flush()
    }

    /** Says goodbye properly, so that the browser knows the answer was complete. */
    fun close() {
        try {
            engine.closeOutbound()
            var turns = 0
            while (!engine.isOutboundDone && ++turns < 16) {
                netOut.clear()
                val result = engine.wrap(nothing, netOut)
                netOut.flip()
                if (netOut.hasRemaining()) rawOut.write(netOut.array(), netOut.position(), netOut.remaining())
                if (result.bytesProduced() == 0) break
            }
            rawOut.flush()
        } catch (e: IOException) {
        } catch (e: RuntimeException) {
        }
    }
}
