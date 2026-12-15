package com.universalrp.smartfiles.core

import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.io.RandomAccessFile
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.SynchronousQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * The page a computer on the same Wi-Fi opens to exchange files with the phone.
 *
 * What protects the phone's files (see docs/smart-file-manager.md):
 *  - it runs only while the person keeps it switched on, and only on the Wi-Fi address;
 *  - only one chosen folder is visible, and every path is resolved and checked against it;
 *  - a six-digit code shown on the phone is needed; five wrong codes lock the door until the
 *    person asks for a new code on the phone;
 *  - a request that changes anything must be a POST from the page itself (secret header, and the
 *    Origin and Host must be this server), so a link or another website cannot trigger it;
 *  - a file is always sent as a download, never shown as a page, and the page builds its list
 *    from text only, so a file's name or content cannot run as script;
 *  - a deletion from the computer goes to the phone's recycle bin;
 *  - the "Download" button of the page fetches one file with a ticket: a long random word that
 *    only a signed-in page can ask for, that names that one file and nothing else, and that
 *    stops working after ten minutes, at sign-out, at a new code and when the page is switched off.
 *
 * What does not: the plain form is not encrypted. Someone who records the Wi-Fi traffic can read
 * the files that are sent and the session. Use it on a network you trust.
 *
 * A browser that will only use the encrypted form (https) is answered on the same port with the
 * phone's own certificate ([SelfSigned]). That keeps a listener out, but the browser cannot check
 * who it is talking to, so it is not a reason to use this on a network that is not trusted.
 */
class WifiServer(
    root: File,
    private val address: InetAddress,
    private val options: Options,
    private val asset: (String) -> ByteArray?,
    private val events: (Event) -> Unit = {},
    private val bin: ((File) -> Boolean)? = null,
    /** Answer a browser that uses https with the phone's own certificate. */
    private val offerEncrypted: Boolean = true,
) {
    class Options(
        val allowUpload: Boolean,
        val allowChange: Boolean,
        val showHidden: Boolean,
        val deviceName: String,
        val language: String,
    )

    enum class EventKind { SIGNED_IN, WRONG_CODE, LOCKED, DOWNLOAD, UPLOAD, NEW_FOLDER, RENAME, DELETE }
    class Event(val kind: EventKind, val peer: String, val name: String = "", val at: Long = System.currentTimeMillis(),
                val encrypted: Boolean = false)

    companion object {
        const val MAX_WRONG_CODES = 5
        private const val MAX_HEAD = 16 * 1024
        private const val MAX_SESSIONS = 8
        private const val MAX_ACCEPTED = 32
        private const val MAX_WORKERS = 24
        /** A connection that sends nothing is closed after this long. */
        private const val IDLE_CONNECTION_MS = 10_000
        private const val REQUEST_MS = 30_000
        private const val SESSION_IDLE_MS = 30L * 60 * 1000
        /** How long a download ticket can start (or continue) the download of its one file. */
        const val TICKET_MS = 10L * 60 * 1000
        private const val MAX_TICKETS = 64
        private const val COOKIE = "sfm"
        private val random = SecureRandom()

        private fun hex(bytes: Int): String = ByteArray(bytes).also { random.nextBytes(it) }.joinToString("") { "%02x".format(it) }
        fun newCode(): String = "%06d".format(random.nextInt(1_000_000))

        internal fun same(a: String, b: String): Boolean =
            MessageDigest.isEqual(a.toByteArray(Charsets.UTF_8), b.toByteArray(Charsets.UTF_8))

        /** Strict percent-decoding: null for a broken escape or bytes that are not UTF-8. */
        fun decode(s: String, plusIsSpace: Boolean): String? {
            val out = ByteArrayOutputStream(s.length)
            var i = 0
            while (i < s.length) {
                val c = s[i]
                when {
                    c == '%' -> {
                        if (i + 2 >= s.length) return null
                        val hi = Character.digit(s[i + 1], 16)
                        val lo = Character.digit(s[i + 2], 16)
                        if (hi < 0 || lo < 0) return null
                        out.write(hi * 16 + lo)
                        i += 3
                    }
                    c == '+' && plusIsSpace -> { out.write(' '.code); i++ }
                    c.code > 127 -> return null
                    else -> { out.write(c.code); i++ }
                }
            }
            return try {
                Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(out.toByteArray())).toString()
            } catch (e: CharacterCodingException) { null }
        }

        fun json(s: String): String = buildString(s.length + 2) {
            append('"')
            for (c in s) when {
                c == '"' -> append("\\\"")
                c == '\\' -> append("\\\\")
                c < ' ' || c == '<' || c == '>' || c == '&' || c == '\u2028' || c == '\u2029' || c.code == 0x7f ->
                    append("\\u%04x".format(c.code))
                else -> append(c)
            }
            append('"')
        }
    }

    private class Session(val token: String, @Volatile var seen: Long, val encrypted: Boolean)
    /**
     * Lets a browser's own downloader fetch one file. That downloader is a separate program part:
     * on a TV browser it does not carry the page's sign-in, and it turns the phone's own
     * certificate away. So the ticket is accepted on both forms of the address, and the page of
     * such a browser uses the plain one for this one file (see docs/smart-file-manager.md).
     */
    private class Ticket(val file: File, val until: Long, val owner: String)
    private class Request(val method: String, val path: String, val query: Map<String, String>,
                          val headers: Map<String, String>, val input: InputStream, val peer: String,
                          val encrypted: Boolean)
    private class Reply(val status: Int, val text: String) : Exception()

    private val root: File = root.canonicalFile
    private val sessions = ConcurrentHashMap<String, Session>()
    private val tickets = ConcurrentHashMap<String, Ticket>()
    /** For tests: the clock the tickets run out by. */
    @Volatile internal var now: () -> Long = { System.currentTimeMillis() }
    private val wrong = AtomicInteger(0)
    private val contactCount = AtomicInteger(0)
    private val refusedCount = AtomicInteger(0)
    private var server: ServerSocket? = null
    private var pool: ThreadPoolExecutor? = null

    @Volatile var code: String = newCode(); private set
    @Volatile var locked = false; private set
    @Volatile var port = 0; private set
    @Volatile var lastActivity = System.currentTimeMillis(); private set

    // What the phone's screen shows so that a person can tell where a failed try stopped:
    // whether any device reached the phone at all, and whether it was turned away.
    /** Requests that arrived from the local network. */
    val contacts: Int get() = contactCount.get()
    @Volatile var lastPeer = ""; private set
    @Volatile var lastContact = 0L; private set
    /** Connections from outside the local network, which are closed unanswered. */
    val refused: Int get() = refusedCount.get()
    @Volatile var lastRefused = ""; private set
    /** A browser used the encrypted form (https) here at least once. */
    @Volatile var httpsTried = false; private set
    /**
     * The newest https try did not get through and nothing has been answered since: the browser
     * is showing its certificate warning, or (without a certificate) cannot go on at all.
     * It ends as soon as any request is answered, so the phone never keeps an old warning.
     */
    @Volatile var httpsWaiting = false; private set
    /** The request answered last came over the encrypted form. */
    @Volatile var lastEncrypted = false; private set
    private val encryptedCount = AtomicInteger(0)
    /** Requests answered over the encrypted form. */
    val encryptedRequests: Int get() = encryptedCount.get()
    @Volatile private var own: SelfSigned? = null
    /** Devices whose browser has gone on past the certificate warning. */
    private val accepted: MutableSet<String> = ConcurrentHashMap.newKeySet()
    /** True when a browser that uses https can be answered. */
    val encryptedOffered: Boolean get() = own != null
    /** SHA-256 of the phone's certificate as a browser shows it, or empty. */
    val fingerprint: String get() = own?.fingerprint ?: ""
    /** The certificate itself (it is public), or null when https is not answered. */
    val certificate: ByteArray? get() = own?.certificate?.encoded
    /** Called (on a worker thread) when one of the values above changes. */
    @Volatile var onContact: (() -> Unit)? = null
    val running: Boolean get() = server?.isClosed == false
    val url: String get() = "http://${address.hostAddress}:$port"
    private val hostHeader: String get() = "${address.hostAddress}:$port"

    /** Starts on the first free port of [ports]. Returns the port. */
    @Synchronized fun start(ports: IntRange = 8080..8099): Int {
        check(server == null) { "already started" }
        var last: IOException? = null
        for (p in ports) {
            try {
                server = ServerSocket(p, 16, address)
                break
            } catch (e: IOException) { last = e }
        }
        val s = server ?: throw last ?: IOException("no free port")
        port = s.localPort
        // A new key and certificate for every start, in memory only. A phone that cannot make
        // one goes on with the plain form alone.
        own = if (offerEncrypted) try { SelfSigned.make(address) } catch (e: Exception) { null } else null
        // A browser opens several connections at once and keeps spare ones open without sending
        // anything; with too few workers those spare ones would shut the real requests out.
        val workers = ThreadPoolExecutor(2, MAX_WORKERS, 30, TimeUnit.SECONDS, SynchronousQueue()) { r ->
            Thread(r, "smartfiles-wifi").apply { isDaemon = true }
        }
        pool = workers
        Thread({
            while (!s.isClosed) {
                val socket = try { s.accept() } catch (e: IOException) { break }
                try {
                    workers.execute { handle(socket) }
                } catch (e: RejectedExecutionException) {
                    try { socket.close() } catch (x: IOException) { }
                }
            }
        }, "smartfiles-wifi-accept").apply { isDaemon = true }.start()
        return port
    }

    @Synchronized fun stop() {
        try { server?.close() } catch (e: IOException) { }
        server = null
        pool?.shutdownNow()
        pool = null
        own = null
        sessions.clear()
        tickets.clear()
    }

    /** A new code from the phone: unlocks the door and signs every computer out. */
    fun renewCode() {
        code = newCode()
        wrong.set(0)
        locked = false
        sessions.clear()
        tickets.clear()
    }

    val signedIn: Int get() = sessions.size

    // ---------------------------------------------------------------- one connection

    private fun handle(socket: Socket) {
        socket.use {
            try {
                val peer = it.inetAddress
                // Only computers of the same local network; a forwarded port from outside is refused.
                if (!(peer.isSiteLocalAddress || peer.isLoopbackAddress || peer.isLinkLocalAddress)) {
                    refusedCount.incrementAndGet()
                    lastRefused = peer.hostAddress ?: "?"
                    onContact?.invoke()
                    return
                }
                it.soTimeout = IDLE_CONNECTION_MS
                val input = BufferedInputStream(it.getInputStream(), 64 * 1024)
                val output = BufferedOutputStream(it.getOutputStream(), 64 * 1024)
                input.mark(1)
                val first = input.read()
                if (first < 0) return
                input.reset()
                contactCount.incrementAndGet()
                lastPeer = peer.hostAddress ?: "?"
                lastContact = System.currentTimeMillis()
                if (first == 0x16) {
                    // The first byte of an encrypted (https) greeting.
                    httpsTried = true
                    val certificate = own
                    if (certificate == null) {
                        // Closing at once lets the browser fall back to plain http without a long wait.
                        httpsWaiting = true
                        onContact?.invoke()
                        return
                    }
                    val channel = TlsChannel(certificate.context, input, output)
                    try {
                        channel.handshake()
                    } catch (e: IOException) {
                        stoppedAtCertificate(peer.hostAddress ?: "?")
                        return
                    } catch (e: RuntimeException) {
                        stoppedAtCertificate(peer.hostAddress ?: "?")
                        return
                    }
                    val secureIn = BufferedInputStream(channel.input, 16 * 1024)
                    val secureOut = BufferedOutputStream(channel.output, 16 * 1024)
                    try {
                        // As with the plain form: a spare connection that asks nothing is closed
                        // after the short wait, so that it does not hold a worker.
                        secureIn.mark(1)
                        if (secureIn.read() < 0) return
                        secureIn.reset()
                        it.soTimeout = REQUEST_MS
                        serve(secureIn, secureOut, peer.hostAddress ?: "?", true)
                    } finally {
                        try { secureOut.flush() } catch (e: IOException) { }
                        channel.close()
                    }
                    return
                }
                it.soTimeout = REQUEST_MS
                serve(input, output, peer.hostAddress ?: "?", false)
            } catch (e: SocketException) {
            } catch (e: IOException) {
            } catch (e: RuntimeException) {
                // A fault in one connection must not take the whole page down.
            }
        }
    }

    /** Reads one request from a connection of either form and answers it. */
    private fun serve(input: InputStream, output: OutputStream, peer: String, encrypted: Boolean) {
        val request = try { parse(input, peer, encrypted) } catch (r: Reply) {
            answered(encrypted, peer)
            text(output, r.status, r.text)
            return
        }
        if (request == null) {
            // The connection ended before a whole request arrived.
            onContact?.invoke()
            return
        }
        answered(encrypted, peer)
        lastActivity = System.currentTimeMillis()
        try {
            route(request, output)
        } catch (r: Reply) {
            text(output, r.status, r.text)
        }
        output.flush()
    }

    private fun answered(encrypted: Boolean, peer: String) {
        httpsWaiting = false
        lastEncrypted = encrypted
        if (encrypted) {
            encryptedCount.incrementAndGet()
            if (accepted.size >= MAX_ACCEPTED) accepted.clear()
            accepted.add(peer)
        }
        onContact?.invoke()
    }

    /**
     * The browser ended the greeting when it saw the certificate: it is asking its person first.
     * A browser whose person has already chosen to go on still begins many connections this way
     * and repeats them at once, so a device that has been answered before is not reported again.
     */
    private fun stoppedAtCertificate(peer: String) {
        if (!accepted.contains(peer)) httpsWaiting = true
        onContact?.invoke()
    }

    private fun parse(input: InputStream, peer: String, encrypted: Boolean): Request? {
        val head = ByteArrayOutputStream(1024)
        var state = 0
        while (state < 4) {
            if (head.size() >= MAX_HEAD) throw Reply(431, "Request header too large")
            val b = input.read()
            if (b < 0) return null
            head.write(b)
            state = when (b) {
                '\r'.code -> if (state == 2) 3 else 1
                '\n'.code -> if (state == 1) 2 else if (state == 3) 4 else 0
                else -> 0
            }
        }
        val lines = String(head.toByteArray(), Charsets.ISO_8859_1).split("\r\n").filter { it.isNotEmpty() }
        val first = lines.firstOrNull()?.split(' ') ?: throw Reply(400, "Bad request")
        if (first.size != 3 || !first[2].startsWith("HTTP/1.")) throw Reply(400, "Bad request")
        val method = first[0]
        if (method != "GET" && method != "POST") throw Reply(405, "Method not allowed")
        val target = first[1]
        if (!target.startsWith("/")) throw Reply(400, "Bad request")
        val rawPath = target.substringBefore('?')
        val path = decode(rawPath, false) ?: throw Reply(400, "Bad request")
        val query = HashMap<String, String>()
        if (target.contains('?')) {
            for (pair in target.substringAfter('?').split('&')) {
                if (pair.isEmpty()) continue
                val key = decode(pair.substringBefore('='), true) ?: throw Reply(400, "Bad request")
                val value = decode(pair.substringAfter('=', ""), true) ?: throw Reply(400, "Bad request")
                query[key] = value
            }
        }
        val headers = HashMap<String, String>()
        for (line in lines.drop(1)) {
            val colon = line.indexOf(':')
            if (colon <= 0) throw Reply(400, "Bad request")
            headers[line.substring(0, colon).trim().lowercase()] = line.substring(colon + 1).trim()
        }
        if (headers.containsKey("transfer-encoding")) throw Reply(411, "Length required")
        // The address typed into the browser must be this server's own: a web page elsewhere that
        // points a made-up name at this address ("DNS rebinding") is turned away here.
        if (headers["host"] != hostHeader) throw Reply(400, "Bad host")
        return Request(method, path, query, headers, input, peer, encrypted)
    }

    private fun session(r: Request): Session? {
        val cookies = r.headers["cookie"] ?: return null
        val value = cookies.split(';').map { it.trim() }.firstOrNull { it.startsWith("$COOKIE=") }?.substring(COOKIE.length + 1) ?: return null
        val s = sessions[value] ?: return null
        val time = System.currentTimeMillis()
        if (time - s.seen > SESSION_IDLE_MS) { sessions.remove(value); return null }
        // A sign-in made on the encrypted form is not taken on the plain one, or the other way round.
        if (s.encrypted != r.encrypted) return null
        s.seen = time
        return s
    }

    private fun fromThisPage(r: Request): Boolean {
        val origin = r.headers["origin"]
        // The page's own address in the same form (plain or encrypted) as this connection.
        return origin == null || origin == (if (r.encrypted) "https://$hostHeader" else "http://$hostHeader")
    }

    /** A request that changes something: signed in, a POST, from this page, with the page's secret. */
    private fun mayChange(r: Request): Session {
        if (r.method != "POST") throw Reply(405, "Method not allowed")
        val s = session(r) ?: throw Reply(401, "Sign in first")
        if (!fromThisPage(r)) throw Reply(403, "Refused")
        val token = r.headers["x-sfm-token"] ?: throw Reply(403, "Refused")
        if (!same(token, s.token)) throw Reply(403, "Refused")
        return s
    }

    private fun route(r: Request, out: OutputStream) {
        when (r.path) {
            "/" -> if (r.method == "GET") page(out, "index.html", "text/html; charset=utf-8") else throw Reply(405, "Method not allowed")
            "/app.js" -> page(out, "app.js", "text/javascript; charset=utf-8")
            "/app.css" -> page(out, "app.css", "text/css; charset=utf-8")
            "/favicon.ico" -> throw Reply(404, "Not found")
            "/api/state" -> state(r, out)
            "/api/login" -> login(r, out)
            "/api/logout" -> logout(r, out)
            "/api/ticket" -> ticket(r, out)
            "/api/list" -> list(r, out)
            "/dl" -> download(r, out)
            "/api/upload" -> upload(r, out)
            "/api/mkdir" -> mkdir(r, out)
            "/api/rename" -> rename(r, out)
            "/api/delete" -> delete(r, out)
            else -> throw Reply(404, "Not found")
        }
    }

    // ---------------------------------------------------------------- replies

    private fun reason(status: Int) = when (status) {
        200 -> "OK"; 206 -> "Partial Content"; 400 -> "Bad Request"; 401 -> "Unauthorized"; 403 -> "Forbidden"
        404 -> "Not Found"; 405 -> "Method Not Allowed"; 409 -> "Conflict"; 411 -> "Length Required"
        413 -> "Payload Too Large"; 416 -> "Range Not Satisfiable"; 423 -> "Locked"; 431 -> "Request Header Fields Too Large"
        507 -> "Insufficient Storage"; else -> "Error"
    }

    private fun head(out: OutputStream, status: Int, type: String, length: Long, extra: List<String>) {
        val sb = StringBuilder()
        sb.append("HTTP/1.1 ").append(status).append(' ').append(reason(status)).append("\r\n")
        sb.append("Content-Type: ").append(type).append("\r\n")
        sb.append("Content-Length: ").append(length).append("\r\n")
        sb.append("Connection: close\r\n")
        sb.append("Cache-Control: no-store\r\n")
        sb.append("X-Content-Type-Options: nosniff\r\n")
        sb.append("X-Frame-Options: DENY\r\n")
        sb.append("Referrer-Policy: no-referrer\r\n")
        sb.append("Cross-Origin-Resource-Policy: same-origin\r\n")
        sb.append("Content-Security-Policy: default-src 'none'; script-src 'self'; style-src 'self'; connect-src 'self'; img-src 'self' data:; form-action 'self'; base-uri 'none'; frame-ancestors 'none'\r\n")
        for (line in extra) sb.append(line).append("\r\n")
        sb.append("\r\n")
        out.write(sb.toString().toByteArray(Charsets.ISO_8859_1))
    }

    private fun send(out: OutputStream, status: Int, type: String, body: ByteArray, extra: List<String> = emptyList()) {
        head(out, status, type, body.size.toLong(), extra)
        out.write(body)
        out.flush()
    }

    private fun text(out: OutputStream, status: Int, message: String) {
        try {
            send(out, status, "application/json", ("{\"error\":" + json(message) + "}").toByteArray(Charsets.UTF_8))
        } catch (e: IOException) { }
    }

    private fun page(out: OutputStream, name: String, type: String) {
        val bytes = asset(name) ?: throw Reply(404, "Not found")
        send(out, 200, type, bytes)
    }

    // ---------------------------------------------------------------- signing in

    private fun state(r: Request, out: OutputStream) {
        val s = session(r)
        val body = StringBuilder("{")
        body.append("\"signedIn\":").append(s != null)
        body.append(",\"locked\":").append(locked)
        body.append(",\"name\":").append(json(options.deviceName))
        body.append(",\"lang\":").append(json(options.language))
        if (s != null) {
            body.append(",\"token\":").append(json(s.token))
            body.append(",\"upload\":").append(options.allowUpload)
            body.append(",\"change\":").append(options.allowChange && bin != null)
        }
        body.append("}")
        send(out, 200, "application/json", body.toString().toByteArray(Charsets.UTF_8))
    }

    private fun body(r: Request, max: Int): String {
        val length = r.headers["content-length"]?.toIntOrNull() ?: throw Reply(411, "Length required")
        if (length < 0 || length > max) throw Reply(413, "Too large")
        val bytes = ByteArray(length)
        var got = 0
        while (got < length) {
            val n = r.input.read(bytes, got, length - got)
            if (n < 0) throw Reply(400, "Bad request")
            got += n
        }
        return String(bytes, Charsets.UTF_8)
    }

    private fun login(r: Request, out: OutputStream) {
        if (r.method != "POST") throw Reply(405, "Method not allowed")
        if (!fromThisPage(r)) throw Reply(403, "Refused")
        val given = body(r, 64).trim()
        synchronized(wrong) {
            if (locked) throw Reply(423, "Locked")
            if (given.length != code.length || !same(given, code)) {
                val count = wrong.incrementAndGet()
                if (count >= MAX_WRONG_CODES) {
                    locked = true
                    events(Event(EventKind.LOCKED, r.peer, encrypted = r.encrypted))
                    throw Reply(423, "Locked")
                }
                events(Event(EventKind.WRONG_CODE, r.peer, encrypted = r.encrypted))
                try { Thread.sleep(300) } catch (e: InterruptedException) { }
                throw Reply(403, (MAX_WRONG_CODES - count).toString())
            }
            wrong.set(0)
        }
        if (sessions.size >= MAX_SESSIONS) {
            sessions.entries.minByOrNull { it.value.seen }?.let { sessions.remove(it.key) }
        }
        val id = hex(16)
        val s = Session(hex(16), System.currentTimeMillis(), r.encrypted)
        sessions[id] = s
        events(Event(EventKind.SIGNED_IN, r.peer, encrypted = r.encrypted))
        send(out, 200, "application/json", ("{\"token\":" + json(s.token) + "}").toByteArray(),
            listOf("Set-Cookie: $COOKIE=$id; Path=/; HttpOnly; SameSite=Strict" + if (r.encrypted) "; Secure" else ""))
    }

    private fun logout(r: Request, out: OutputStream) {
        val s = mayChange(r)
        sessions.entries.removeIf { it.value === s }
        tickets.entries.removeIf { it.value.owner == s.token }
        send(out, 200, "application/json", "{}".toByteArray())
    }

    // ---------------------------------------------------------------- files

    private fun visible(name: String): Boolean =
        name != Trash.BIN_NAME && !(name.startsWith(".sfm-") && name.endsWith(".part")) && (options.showHidden || !name.startsWith("."))

    /** The file a page path names, or a refusal. Nothing outside the shared folder can be named. */
    private fun resolve(path: String?): File {
        if (path == null || path.indexOf('\u0000') >= 0) throw Reply(400, "Bad path")
        val parts = path.split('/').filter { it.isNotEmpty() }
        if (parts.any { it == "." || it == ".." || it.contains('\\') || !visible(it) }) throw Reply(404, "Not found")
        val file = try { File(root, parts.joinToString("/")).canonicalFile } catch (e: IOException) { throw Reply(404, "Not found") }
        if (file != root && !file.path.startsWith(root.path.trimEnd('/') + "/")) throw Reply(404, "Not found")
        return file
    }

    private fun relative(file: File): String = if (file == root) "/" else "/" + file.relativeTo(root).path

    private fun list(r: Request, out: OutputStream) {
        if (r.method != "GET") throw Reply(405, "Method not allowed")
        session(r) ?: throw Reply(401, "Sign in first")
        val dir = resolve(r.query["path"] ?: "/")
        val files = dir.listFiles() ?: throw Reply(404, "Not found")
        val shown = files.filter { visible(it.name) }
            .sortedWith { a, b -> if (a.isDirectory != b.isDirectory) (if (a.isDirectory) -1 else 1) else Names.natural(a.name, b.name) }
        val sb = StringBuilder("{\"path\":").append(json(relative(dir))).append(",\"free\":").append(dir.usableSpace).append(",\"items\":[")
        shown.forEachIndexed { i, f ->
            if (i > 0) sb.append(',')
            val d = f.isDirectory
            sb.append("{\"n\":").append(json(f.name)).append(",\"d\":").append(d)
                .append(",\"s\":").append(if (d) 0 else f.length()).append(",\"m\":").append(f.lastModified()).append('}')
        }
        sb.append("]}")
        send(out, 200, "application/json", sb.toString().toByteArray(Charsets.UTF_8))
    }

    /** Gives the signed-in page a ticket for one file. */
    private fun ticket(r: Request, out: OutputStream) {
        val s = mayChange(r)
        val file = resolve(r.query["path"])
        if (!file.isFile) throw Reply(404, "Not found")
        val time = now()
        tickets.entries.removeIf { it.value.until < time }
        if (tickets.size >= MAX_TICKETS) tickets.entries.minByOrNull { it.value.until }?.let { tickets.remove(it.key) }
        val word = hex(16)
        tickets[word] = Ticket(file, time + TICKET_MS, s.token)
        send(out, 200, "application/json", ("{\"ticket\":" + json(word) + "}").toByteArray())
    }

    private fun ticketed(word: String): File {
        val t = tickets[word] ?: throw Reply(403, "This download link has run out. Press Download again.")
        // It ends with the sign-in it came from.
        if (now() > t.until || sessions.values.none { it.token == t.owner }) {
            tickets.remove(word)
            throw Reply(403, "This download link has run out. Press Download again.")
        }
        // The file is named again from the shared folder, so a ticket never reaches a file that
        // was moved out of sight (hidden, binned, or replaced by a link) after it was given.
        return try { resolve(relative(t.file)) } catch (e: IllegalArgumentException) { throw Reply(404, "Not found") }
    }

    private fun download(r: Request, out: OutputStream) {
        if (r.method != "GET") throw Reply(405, "Method not allowed")
        val word = r.query["ticket"]
        val file = if (word != null) ticketed(word) else {
            session(r) ?: throw Reply(401, "Sign in first")
            resolve(r.query["path"])
        }
        if (!file.isFile) throw Reply(404, "Not found")
        val length = file.length()
        var start = 0L
        var end = length - 1
        var status = 200
        val range = r.headers["range"]
        if (range != null && range.startsWith("bytes=") && !range.contains(',')) {
            val spec = range.substring(6)
            val a = spec.substringBefore('-').trim()
            val b = spec.substringAfter('-', "").trim()
            val ok = when {
                a.isEmpty() -> b.toLongOrNull()?.let { n -> start = (length - n).coerceAtLeast(0); n > 0 } ?: false
                else -> a.toLongOrNull()?.let { s -> start = s; if (b.isNotEmpty()) end = minOf(b.toLongOrNull() ?: -1, length - 1); s < length && end >= s } ?: false
            }
            if (!ok) {
                head(out, 416, "application/json", 0, listOf("Content-Range: bytes */$length"))
                return
            }
            status = 206
        }
        val count = end - start + 1
        val ascii = file.name.map { if (it.code in 32..126 && it != '"' && it != '\\') it else '_' }.joinToString("")
        val encoded = file.name.toByteArray(Charsets.UTF_8).joinToString("") { b ->
            val c = b.toInt() and 0xff
            if (c.toChar().isLetterOrDigit() && c < 128 || c.toChar() in "-._~") c.toChar().toString() else "%%%02X".format(c)
        }
        val extra = arrayListOf("Content-Disposition: attachment; filename=\"$ascii\"; filename*=UTF-8''$encoded", "Accept-Ranges: bytes")
        if (status == 206) extra += "Content-Range: bytes $start-$end/$length"
        // Always a download and never a page: an uploaded HTML file must not run here as script.
        head(out, status, "application/octet-stream", count.coerceAtLeast(0), extra)
        if (start == 0L) events(Event(EventKind.DOWNLOAD, r.peer, file.name, encrypted = r.encrypted))
        RandomAccessFile(file, "r").use { raf ->
            raf.seek(start)
            val buffer = ByteArray(64 * 1024)
            var left = count
            while (left > 0) {
                val n = raf.read(buffer, 0, minOf(buffer.size.toLong(), left).toInt())
                if (n < 0) break
                out.write(buffer, 0, n)
                left -= n
                lastActivity = System.currentTimeMillis()
            }
        }
        out.flush()
    }

    private fun name(r: Request): String {
        val name = r.query["name"] ?: throw Reply(400, "Bad name")
        if (!Names.isValid(name) || !visible(name)) throw Reply(400, "Bad name")
        return name
    }

    private fun upload(r: Request, out: OutputStream) {
        mayChange(r)
        if (!options.allowUpload) throw Reply(403, "Sending files is switched off")
        val dir = resolve(r.query["path"])
        if (!dir.isDirectory) throw Reply(404, "Not found")
        val wanted = name(r)
        val length = r.headers["content-length"]?.toLongOrNull() ?: throw Reply(411, "Length required")
        if (length < 0) throw Reply(400, "Bad request")
        val free = dir.usableSpace
        if (free in 1 until length) throw Reply(507, "Not enough free space")
        val part = File(dir, ".sfm-" + UUID.randomUUID().toString().take(8) + ".part")
        var got = 0L
        try {
            FileOutputStream(part).use { stream ->
                val buffer = ByteArray(64 * 1024)
                while (got < length) {
                    val n = r.input.read(buffer, 0, minOf(buffer.size.toLong(), length - got).toInt())
                    if (n < 0) break
                    stream.write(buffer, 0, n)
                    got += n
                    lastActivity = System.currentTimeMillis()
                }
            }
        } catch (e: IOException) {
            part.delete()
            throw e
        }
        if (got < length) {
            part.delete()
            throw IOException("upload ended early")
        }
        // Never over an existing file: the phone's copy stays, the new one gets a number.
        val final = synchronized(this) {
            val target = File(dir, Names.keepBoth(wanted, false) { File(dir, it).exists() })
            if (!part.renameTo(target)) { part.delete(); throw Reply(507, "Could not save the file") }
            target
        }
        events(Event(EventKind.UPLOAD, r.peer, final.name, encrypted = r.encrypted))
        send(out, 200, "application/json", ("{\"name\":" + json(final.name) + "}").toByteArray(Charsets.UTF_8))
    }

    private fun mkdir(r: Request, out: OutputStream) {
        mayChange(r)
        if (!options.allowUpload) throw Reply(403, "Sending files is switched off")
        val dir = resolve(r.query["path"])
        if (!dir.isDirectory) throw Reply(404, "Not found")
        val folder = File(dir, name(r))
        if (folder.exists()) throw Reply(409, "That name is taken")
        if (!folder.mkdir()) throw Reply(507, "Could not make the folder")
        events(Event(EventKind.NEW_FOLDER, r.peer, folder.name, encrypted = r.encrypted))
        send(out, 200, "application/json", "{}".toByteArray())
    }

    private fun changeable(r: Request): File {
        mayChange(r)
        if (!options.allowChange || bin == null) throw Reply(403, "Renaming and deleting from the computer is switched off")
        val file = resolve(r.query["path"])
        if (file == root || !file.exists()) throw Reply(404, "Not found")
        return file
    }

    private fun rename(r: Request, out: OutputStream) {
        val file = changeable(r)
        val target = File(file.parentFile, name(r))
        if (target.exists()) throw Reply(409, "That name is taken")
        if (!file.renameTo(target)) throw Reply(507, "Could not rename")
        events(Event(EventKind.RENAME, r.peer, target.name, encrypted = r.encrypted))
        send(out, 200, "application/json", "{}".toByteArray())
    }

    private fun delete(r: Request, out: OutputStream) {
        val file = changeable(r)
        val name = file.name
        if (bin?.invoke(file) != true) throw Reply(507, "Could not move it to the recycle bin")
        events(Event(EventKind.DELETE, r.peer, name, encrypted = r.encrypted))
        send(out, 200, "application/json", "{}".toByteArray())
    }
}
