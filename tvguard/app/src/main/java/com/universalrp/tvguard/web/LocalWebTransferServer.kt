package com.universalrp.tvguard.web

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.core.content.FileProvider
import com.universalrp.tvguard.capture.ScreenCaptureManager
import com.universalrp.tvguard.debloat.DebloatEngine
import com.universalrp.tvguard.launcher.TvAppCatalog
import com.universalrp.tvguard.memory.MemoryTrimmer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.EOFException
import java.io.InputStream
import java.io.OutputStream
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

object LocalWebTransferServer {

    @Volatile private var serverSocket: ServerSocket? = null
    @Volatile private var serverJob: Job? = null
    @Volatile private var features: HubFeatures = HubFeatures()
    private val clients = ConcurrentHashMap<Socket, Job>()

    /**
     * The apps the remote page last listed, by package. Only these can be opened or have their icon
     * fetched, so the page cannot be used to probe for, or start, an app the owner hid.
     */
    @Volatile private var listedApps: Map<String, String> = emptyMap()

    @Synchronized
    fun configure(features: HubFeatures) {
        val previous = this.features
        this.features = features
        // Abort in-flight requests as well as rejecting future ones when a control
        // is revoked. The file hub itself remains available if it is still enabled.
        if ((previous.remote && !features.remote) ||
            (previous.screenshot && !features.screenshot) ||
            (previous.ramBoost && !features.ramBoost)
        ) closeClients()
        if (previous.remote && !features.remote) PointerOverlay.hide()
    }

    private fun closeClients() {
        clients.forEach { (socket, job) ->
            job.cancel()
            runCatching { socket.close() }
        }
    }
    var activePort: Int = 8080
        private set

    val isRunning: Boolean
        get() = serverSocket?.isClosed == false && serverJob?.isActive == true

    fun getLocalIp(): String {
        try {
            val interfaces = NetworkInterface.getNetworkInterfaces() ?: return "127.0.0.1"
            for (intf in interfaces) {
                if (intf.isLoopback || !intf.isUp) continue
                for (addr in intf.inetAddresses) {
                    if (addr is Inet4Address && !addr.isLoopbackAddress) {
                        return addr.hostAddress ?: "127.0.0.1"
                    }
                }
            }
        } catch (_: Throwable) {}
        return "127.0.0.1"
    }

    fun getServerUrl(): String {
        return "http://${getLocalIp()}:$activePort"
    }

    @Synchronized
    fun start(context: Context, preferredPort: Int = 8080): Boolean {
        if (isRunning) return true

        val portsToTry = listOf(preferredPort, 8081, 8888, 8000)
        for (p in portsToTry) {
            try {
                serverSocket = ServerSocket(p)
                activePort = serverSocket!!.localPort
                break
            } catch (_: Throwable) {
                serverSocket = null
            }
        }

        val s = serverSocket ?: return false
        // Set the parent before launching so isRunning cannot race the accept loop.
        val parent = SupervisorJob()
        serverJob = parent
        CoroutineScope(Dispatchers.IO + parent).launch {
            try {
                while (isActive && !s.isClosed) {
                    val client = try { s.accept() } catch (_: Exception) { break }
                    // Lazy start lets completion close the socket even if its parent
                    // is cancelled just before the handler has a chance to run.
                    val job = launch(start = CoroutineStart.LAZY) {
                        try { runInterruptible(Dispatchers.IO) { handleClient(context.applicationContext, client) } }
                        catch (_: Exception) { /* Disconnected, revoked or stopped. */ }
                    }
                    clients[client] = job
                    job.invokeOnCompletion {
                        clients.remove(client, job)
                        runCatching { client.close() }
                    }
                    job.start()
                }
            } finally {
                runCatching { s.close() }
                parent.cancel()
                synchronized(this@LocalWebTransferServer) {
                    if (serverSocket === s) { serverSocket = null; serverJob = null }
                }
            }
        }
        return true
    }

    @Synchronized
    fun stop() {
        features = HubFeatures()
        PointerOverlay.hide()
        serverJob?.cancel()
        runCatching { serverSocket?.close() }
        closeClients()
        serverSocket = null
        serverJob = null
    }

    private fun handleClient(context: Context, socket: Socket) {
        socket.use { sock ->
            sock.soTimeout = 30000
            val input = BufferedInputStream(sock.getInputStream())
            val output = BufferedOutputStream(sock.getOutputStream())

            val rawHeaders = readHeaderString(input)
            if (rawHeaders.isBlank()) return

            val lines = rawHeaders.split("\r\n")
            val requestLine = lines.firstOrNull() ?: return
            val requestParts = requestLine.split(" ")
            if (requestParts.size < 2) return

            val method = requestParts[0].uppercase(Locale.ROOT)
            val fullUri = requestParts[1]
            val path = fullUri.substringBefore("?")
            val query = if (fullUri.contains("?")) fullUri.substringAfter("?") else ""
            val queryParams = parseQueryParams(query)

            // Hiding a dashboard button is not enough: reject direct requests too.
            if (!isRunning || !features.allows(path)) {
                sendJsonResponse(output, 403, "{\"success\":false,\"error\":\"Feature disabled\"}")
                return
            }

            // Extract headers
            val headersMap = mutableMapOf<String, String>()
            for (i in 1 until lines.size) {
                val headerLine = lines[i]
                val colonIdx = headerLine.indexOf(':')
                if (colonIdx > 0) {
                    headersMap[headerLine.substring(0, colonIdx).trim().lowercase(Locale.ROOT)] =
                        headerLine.substring(colonIdx + 1).trim()
                }
            }

            // Only this hub's own page may change anything; see HubRemote.sameOrigin.
            if (method != "GET" && !HubRemote.sameOrigin(headersMap)) {
                sendJsonResponse(output, 403, HubRemote.reply(false, "cross-site"))
                return
            }

            when {
                method == "GET" && (path == "/" || path == "/index.html") -> {
                    serveDashboard(context, output)
                }

                method == "GET" && path == "/download" -> {
                    val filename = queryParams["file"] ?: ""
                    serveFileDownload(filename, output, asAttachment = true)
                }

                method == "GET" && path == "/view" -> {
                    val filename = queryParams["file"] ?: ""
                    serveFileDownload(filename, output, asAttachment = false)
                }

                method == "GET" && path == "/api/icon" -> {
                    serveAppIcon(context, queryParams["pkg"] ?: "", output)
                }

                // Opening an address, following a link or a browser's prefetch must never press a
                // key, delete a file or switch the TV off.
                path in HubRemote.POST_ONLY && method != "POST" -> {
                    sendJsonResponse(output, 405, HubRemote.reply(false, "post"))
                }

                path == "/upload" -> {
                    val contentType = headersMap["content-type"] ?: ""
                    val contentLength = headersMap["content-length"]?.toLongOrNull() ?: 0L
                    handleUpload(context, input, output, contentType, contentLength, queryParams)
                }

                path == "/api/screenshot" -> {
                    handleApiScreenshot(context, output)
                }

                path == "/api/boost" -> {
                    val res = MemoryTrimmer.trim(context)
                    sendJsonResponse(output, 200, "{\"success\":true,\"freedMb\":${res.freedMb}}")
                }

                path == "/api/install" -> {
                    val error = triggerApkInstall(context, queryParams["file"] ?: "")
                    sendJsonResponse(output, 200, HubRemote.reply(error == null, error))
                }

                path == "/api/key" -> {
                    val code = queryParams["code"]?.toIntOrNull() ?: 0
                    if (HubRemote.validKeyCode(code)) {
                        val ok = sendKeyEvent(code, longPress = queryParams["long"] == "1")
                        sendJsonResponse(output, 200, HubRemote.reply(ok, "input"))
                    } else {
                        sendJsonResponse(output, 400, HubRemote.reply(false, "bad-request"))
                    }
                }

                path == "/api/text" -> {
                    val text = queryParams["text"] ?: ""
                    when {
                        text.isEmpty() || text.length > HubRemote.MAX_TEXT ->
                            sendJsonResponse(output, 400, HubRemote.reply(false, "bad-request"))
                        !HubRemote.typeable(text) ->
                            sendJsonResponse(output, 200, HubRemote.reply(false, "ascii"))
                        else ->
                            sendJsonResponse(output, 200, HubRemote.reply(sendTextToTv(text), "input"))
                    }
                }

                path == "/api/launch" -> {
                    // The reply carries a fixed reason word, never the requested name: untrusted
                    // query text spliced into JSON would let quotes or newlines break it.
                    val error = launchFromHub(context, queryParams["app"] ?: "")
                    sendJsonResponse(output, 200, HubRemote.reply(error == null, error))
                }

                path == "/api/pointer" -> {
                    val moved = PointerOverlay.move(
                        context,
                        queryParams["dx"]?.toIntOrNull() ?: 0,
                        queryParams["dy"]?.toIntOrNull() ?: 0
                    )
                    if (moved == null) {
                        sendJsonResponse(output, 200, HubRemote.reply(false, "overlay"))
                    } else {
                        val command = when {
                            queryParams["tap"] == "1" -> HubRemote.tapCommand(moved.at)
                            queryParams["hold"] == "1" -> HubRemote.holdCommand(moved.at)
                            else -> queryParams["scroll"]?.toIntOrNull()
                                ?.let { HubRemote.scrollCommand(moved.at, it, moved.screenHeight) }
                        }
                        val ok = command == null || runInput(command)
                        sendJsonResponse(output, 200, HubRemote.reply(ok, "root"))
                    }
                }

                path == "/api/power" -> {
                    val command = HubRemote.powerCommand(queryParams["action"] ?: "")
                    when {
                        command == null -> sendJsonResponse(output, 400, HubRemote.reply(false, "bad-request"))
                        !HubShell.available() -> sendJsonResponse(output, 200, HubRemote.reply(false, "root"))
                        else -> {
                            // Answer first: a TV that is already going down cannot.
                            sendJsonResponse(output, 200, HubRemote.reply(true))
                            runPowerCommandSoon(command)
                        }
                    }
                }

                path == "/delete" -> {
                    val filename = queryParams["file"] ?: ""
                    deleteFile(filename)
                    sendRedirect(output, "/")
                }

                else -> {
                    send404(output)
                }
            }
        }
    }

    private fun readHeaderString(input: InputStream): String {
        val baos = ByteArrayOutputStream()
        var lastFour = 0
        while (true) {
            val b = input.read()
            if (b == -1) break
            baos.write(b)
            if (baos.size() > 16_384) return "" // Reject unbounded request/part headers.
            lastFour = (lastFour shl 8) or (b and 0xFF)
            if (lastFour == 0x0D0A0D0A) break // \r\n\r\n
        }
        return baos.toString(StandardCharsets.UTF_8.name())
    }

    private fun parseQueryParams(query: String): Map<String, String> {
        val map = mutableMapOf<String, String>()
        if (query.isBlank()) return map
        val pairs = query.split("&")
        for (pair in pairs) {
            val idx = pair.indexOf("=")
            if (idx > 0) {
                val key = URLDecoder.decode(pair.substring(0, idx), "UTF-8")
                val value = URLDecoder.decode(pair.substring(idx + 1), "UTF-8")
                map[key] = value
            }
        }
        return map
    }

    private fun sanitizeFilename(name: String): String {
        return File(name).name.replace("[^a-zA-Z0-9._-]".toRegex(), "_")
    }

    private fun getDownloadsDir(): File {
        val dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    /** The hosted app store page. A web update adds an app; no APK needs to change. */
    private val STORE_URL = "https://universalrp2003.github.io/RP-Android-Apps/"

    /**
     * The store card shown above the remote control. Kept as its own function so a unit test can
     * check the link and the promise it makes without standing up the HTTP server.
     */
    internal fun storeCardHtml(): String = buildString {
        append("<div class=\"card\">")
        append("<h3>\uD83E\uDDED RP App Store</h3>")
        append("<p style=\"font-size: 13px; color: var(--muted); margin-bottom: 14px;\">Browse every RP app, download an APK, or open the install prompt that appears in the file list above.</p>")
        append("<a class=\"btn btn-outline\" style=\"display:block; text-align:center; text-decoration:none;\" href=\"" + STORE_URL + "\" target=\"_blank\" rel=\"noopener\">Open the RP App Store</a>")
        append("<p style=\"font-size: 12px; color: var(--muted); margin-top: 10px;\">The store is a web page, so it always lists the newest apps. Nothing needs reinstalling to see a new one.</p>")
        append("</div>")
    }

    private fun isTemporaryUpload(filename: String): Boolean =
        filename.startsWith(".tvguard-upload-") && filename.endsWith(".part")

    private fun findFile(rawFilename: String): File? {
        val filename = existingHubFileName(rawFilename) ?: return null
        if (isTemporaryUpload(filename)) return null
        for (directory in listOf(ScreenCaptureManager.getScreenshotDir(), getDownloadsDir())) {
            val file = File(directory, filename)
            // Do not follow a shared-storage symlink out of the advertised folders.
            val insideDirectory = try { file.canonicalFile.parentFile == directory.canonicalFile } catch (_: Exception) { false }
            if (insideDirectory && file.isFile) return file
        }
        return null
    }

    /**
     * Root or Shizuku can press a key in whatever app is on screen. Without either, Android only
     * lets an app send keys to its own window, so the last attempt works inside TV Guard alone.
     */
    private fun runInput(command: String): Boolean =
        HubShell.run(command) || executeInput(*command.removePrefix("input ").split(' ').toTypedArray())

    fun sendKeyEvent(keyCode: Int, longPress: Boolean = false): Boolean {
        val command = HubRemote.keyCommand(keyCode, longPress) ?: return false
        return runInput(command)
    }

    fun sendTextToTv(text: String): Boolean {
        if (!HubRemote.typeable(text)) return false
        val formatted = HubRemote.textArgument(text)
        // Treat browser text as data, not a shell expression (including $ and backticks).
        return HubShell.run("input text ${shellQuote(formatted)}") || executeInput("text", formatted)
    }

    /** Starting a process does not prove Android accepted its input event. */
    private fun executeInput(vararg arguments: String): Boolean {
        var process: Process? = null
        try {
            process = ProcessBuilder(listOf("input") + arguments).redirectErrorStream(true).start()
            return process.waitFor(4, TimeUnit.SECONDS) && process.exitValue() == 0
        } catch (interrupted: InterruptedException) {
            throw interrupted
        } catch (_: Exception) {
            return false
        } finally {
            process?.destroyForcibly()
        }
    }

    /** A restart outlives the request that asked for it, so it does not run on that request's thread. */
    private fun runPowerCommandSoon(command: String) {
        Thread({
            try {
                Thread.sleep(800)
                HubShell.run(command, timeoutSeconds = 20)
            } catch (_: Exception) {
                // Interrupted, or the TV went down mid-command: both are the expected end.
            }
        }, "tvguard-hub-power").apply { isDaemon = true }.start()
    }

    /** The apps on this TV that its own launcher shows: hidden apps and TV Guard itself are left out. */
    private fun readApps(context: Context): List<HubApp> = try {
        TvAppCatalog.loadApps(context, includeHidden = false, withIcons = false)
            .map { HubApp(it.packageName, it.appName) }
    } catch (interrupted: InterruptedException) {
        throw interrupted
    } catch (_: Exception) {
        emptyList()
    }

    private fun isInFront(): Boolean = try {
        val state = ActivityManager.RunningAppProcessInfo()
        ActivityManager.getMyMemoryState(state)
        state.importance == ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND
    } catch (_: Exception) {
        false
    }

    /**
     * Opens [intent], or says why not. Android 10 and later silently drop an activity started by
     * an app that is not on screen and may not draw over others; without this check the browser
     * would be told "opened" while nothing happened on the TV.
     */
    private fun startFromHub(context: Context, intent: Intent, shellCommand: String?): String? {
        val overlayAllowed = try { Settings.canDrawOverlays(context) } catch (_: Exception) { false }
        if (HubRemote.canStartActivities(Build.VERSION.SDK_INT, isInFront(), overlayAllowed)) {
            return try {
                context.startActivity(intent)
                null
            } catch (_: Exception) {
                // An app can disappear or reject the launch after it was queried.
                "not-found"
            }
        }
        if (shellCommand != null && HubShell.run(shellCommand)) return null
        return "blocked"
    }

    /** Null when the app was opened; otherwise one fixed reason word the page turns into a sentence. */
    private fun launchFromHub(context: Context, id: String): String? {
        if (id == HubRemote.SETTINGS_ID) {
            val intent = Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            return startFromHub(context, intent, HubRemote.SETTINGS_COMMAND)
        }
        // A page loaded before the hub restarted, or before an app was installed: read once more.
        if (id !in listedApps) listedApps = readApps(context).associate { it.packageName to it.name }
        if (id !in listedApps) return "not-found"
        val pm = context.packageManager
        val leanback = try { pm.getLeanbackLaunchIntentForPackage(id) } catch (_: Exception) { null }
        val intent = leanback
            ?: (try { pm.getLaunchIntentForPackage(id) } catch (_: Exception) { null })
            ?: return "not-found"
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val command = intent.component?.flattenToString()?.let { HubRemote.startCommand(it, leanback != null) }
        return startFromHub(context, intent, command)
    }

    private fun serveAppIcon(context: Context, pkg: String, out: OutputStream) {
        val png = if (pkg in listedApps) {
            try { appIconPng(context, pkg) } catch (_: Exception) { null }
        } else null
        if (png == null) {
            send404(out)
            return
        }
        val header = "HTTP/1.1 200 OK\r\n" +
                "Content-Type: image/png\r\n" +
                "X-Content-Type-Options: nosniff\r\n" +
                "Cache-Control: private, max-age=600\r\n" +
                "Content-Length: ${png.size}\r\n" +
                "Connection: close\r\n\r\n"
        out.write(header.toByteArray(StandardCharsets.UTF_8))
        out.write(png)
        out.flush()
    }

    private fun appIconPng(context: Context, pkg: String): ByteArray {
        val icon = context.packageManager.getApplicationIcon(pkg)
        val size = 96
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        try {
            icon.setBounds(0, 0, size, size)
            icon.draw(Canvas(bitmap))
            val bytes = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, bytes)
            return bytes.toByteArray()
        } finally {
            bitmap.recycle()
        }
    }

    private fun hubAsset(context: Context, name: String): String = try {
        context.assets.open("hub/$name").bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
    } catch (_: Exception) {
        ""
    }

    /** One file row's Delete: a form, so it is sent as POST and asks before it removes anything. */
    internal fun deleteFormHtml(encodedName: String): String =
        "<form method=\"POST\" action=\"/delete?file=$encodedName\" style=\"display:inline;\" " +
            "onsubmit=\"return confirm('Delete this file from the TV?');\">" +
            "<button type=\"submit\" style=\"color: var(--danger);\">Delete</button></form>"

    private fun serveDashboard(context: Context, out: OutputStream) {
        val policy = features
        val screenshots = ScreenCaptureManager.listScreenshots()
        val downloads = getDownloadsDir().listFiles { f ->
            f.isFile && !f.name.startsWith("TvGuard_Screenshot_") && !isTemporaryUpload(f.name)
        }?.sortedByDescending { it.lastModified() } ?: emptyList()

        val model = "${Build.MANUFACTURER} ${Build.MODEL}"
        val ip = getLocalIp()

        val html = buildString {
            append("<!DOCTYPE html><html lang=\"en\"><head>")
            append("<meta charset=\"UTF-8\"><meta name=\"viewport\" content=\"width=device-width, initial-scale=1.0\">")
            append("<title>TV Guard · ").append(htmlEscape(model)).append("</title>")
            // In the head, so the page is the right size before it is first drawn.
            append("<script>").append(hubAsset(context, "fit.js")).append("</script>")
            append("<style>")
            append(":root { --bg: #0B0F19; --card: #131B2B; --border: #1E293B; --cyan: #00E5FF; --text: #F8FAFC; --muted: #94A3B8; --green: #00E676; --danger: #FF5252; }")
            append("* { box-sizing: border-box; margin: 0; padding: 0; font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, sans-serif; }")
            append("body { background: var(--bg); color: var(--text); padding: 20px; }")
            append(".container { max-width: 920px; margin: 0 auto; }")
            append("header { display: flex; flex-wrap: wrap; gap: 10px; align-items: center; justify-content: space-between; border-bottom: 1px solid var(--border); padding-bottom: 16px; margin-bottom: 24px; }")
            append(".logo { font-size: 22px; font-weight: bold; color: var(--cyan); display: flex; flex-wrap: wrap; align-items: center; gap: 8px; }")
            append(".device-pill { background: #1E293B; padding: 6px 14px; border-radius: 20px; font-size: 13px; color: var(--muted); }")
            // The columns follow the room the cards really have, not the width the browser reports:
            // a phone in "Desktop site" mode reports 980 px (see assets/hub/fit.js).
            append(".grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(min(300px, 100%), 1fr)); gap: 16px; margin-bottom: 24px; }")
            append(".card { background: var(--card); border: 1px solid var(--border); border-radius: 12px; padding: 18px; margin-bottom: 20px; min-width: 0; container-type: inline-size; }")
            append(".card h3 { font-size: 16px; color: var(--cyan); margin-bottom: 12px; display: flex; flex-wrap: wrap; align-items: center; gap: 8px; overflow-wrap: anywhere; }")
            append(".btn { display: inline-block; background: var(--cyan); color: #0B0F19; border: none; font-weight: bold; padding: 10px 18px; border-radius: 8px; cursor: pointer; text-decoration: none; font-size: 14px; transition: 0.15s; }")
            append(".btn:hover { opacity: 0.9; transform: scale(1.02); }")
            append(".btn-danger { background: var(--danger); color: white; }")
            append(".btn-outline { background: transparent; border: 1px solid var(--cyan); color: var(--cyan); }")
            append(".drop-zone { border: 2px dashed #334155; border-radius: 10px; padding: 24px; text-align: center; cursor: pointer; margin-bottom: 12px; }")
            append(".drop-zone.dragover { border-color: var(--cyan); background: #17243B; }")
            append("table { width: 100%; border-collapse: collapse; margin-top: 10px; font-size: 14px; }")
            append("th, td { text-align: left; padding: 10px; border-bottom: 1px solid var(--border); }")
            // A long file name breaks instead of pushing the table past the edge of the phone.
            append("td:first-child { overflow-wrap: anywhere; }")
            append("td:nth-child(2), td:nth-child(3), td.action-links { white-space: nowrap; }")
            // On a phone each file is a block: name, then size and date, then its buttons.
            append("@container (max-width: 520px) { thead { display: none; } tr { display: block; padding: 10px 0; border-bottom: 1px solid var(--border); } td { display: inline-block; border: none; padding: 2px 10px 2px 0; } td:first-child { display: block; padding-bottom: 6px; } td.action-links { display: block; white-space: normal; padding-top: 8px; } }")
            append("th { color: var(--muted); font-size: 12px; text-transform: uppercase; }")
            append(".action-links a, .action-links button { display: inline-block; margin: 2px 6px 2px 0; font-size: 13px; text-decoration: none; color: var(--cyan); background: transparent; border: 1px solid var(--border); padding: 8px 12px; border-radius: 6px; cursor: pointer; }")
            append(".action-links a:hover, .action-links button:hover { border-color: var(--cyan); }")
            append(".remote-btn { background: #1E293B; color: var(--text); border: 1px solid #334155; border-radius: 8px; padding: 12px 14px; font-size: 13px; font-weight: bold; cursor: pointer; transition: 0.15s; user-select: none; touch-action: manipulation; }")
            append(".remote-btn:active { background: var(--cyan); color: #0B0F19; transform: scale(0.95); }")
            append(".remote-btn-ok { background: var(--cyan); color: #0B0F19; min-width: 54px; }")
            append(".remote-btn-power { background: rgba(255, 82, 82, 0.2); color: var(--danger); border-color: var(--danger); }")
            if (policy.remote) append(hubAsset(context, "remote.css"))
            append("</style></head><body>")
            append("<div class=\"container\">")
            append("<header>")
            append("<div class=\"logo\">🛡️ Android TV Guard <span style=\"font-size: 13px; color: var(--muted); font-weight: normal;\">Wi-Fi File Hub</span></div>")
            append("<div class=\"device-pill\">📺 ").append(htmlEscape(model)).append(" (").append(htmlEscape(ip)).append(")</div>")
            append("</header>")

            // Grid Cards
            append("<div class=\"grid\">")

            // Card 1: Upload
            append("<div class=\"card\" style=\"margin-bottom:0;\">")
            append("<h3>📥 Upload APK or Files to TV</h3>")
            append("<p style=\"font-size: 13px; color: var(--muted); margin-bottom: 12px;\">Send APKs, videos, or files directly to TV Download folder without any USB drive or cable.</p>")
            append("<form action=\"/upload\" method=\"POST\" enctype=\"multipart/form-data\">")
            append("<div class=\"drop-zone\" id=\"dropZone\">")
            append("<input type=\"file\" name=\"file\" id=\"fileInput\" style=\"display:none;\" onchange=\"updateFileName(this)\">")
            append("<div id=\"filePrompt\">📁 Click to select file or drag & drop here</div>")
            append("<div id=\"fileNameDisplay\" style=\"margin-top: 8px; font-weight: bold; color: var(--green);\"></div>")
            append("</div>")
            append("<button type=\"submit\" class=\"btn\" style=\"width: 100%;\">🚀 Upload Directly to TV</button>")
            append("</form>")
            append("</div>")

            // Card 2: only actions explicitly enabled in Expert settings.
            if (policy.remote && (policy.screenshot || policy.ramBoost)) {
            append("<div class=\"card\" style=\"margin-bottom:0;\">")
            append("<h3>📸 Quick TV Maintenance</h3>")
            append("<p style=\"font-size: 13px; color: var(--muted); margin-bottom: 16px;\">Control TV maintenance and capture screenshots remotely from your phone.</p>")
            append("<div style=\"display: flex; gap: 10px; flex-direction: column;\">")
            if (policy.screenshot) append("<button onclick=\"triggerScreenshot()\" class=\"btn btn-outline\" style=\"width: 100%; text-align: center;\">📸 Take TV Screenshot Now</button>")
            if (policy.ramBoost) append("<button onclick=\"triggerBoost()\" class=\"btn btn-outline\" style=\"width: 100%; text-align: center;\">⚡ Boost TV RAM Remotely</button>")
            append("</div>")
            append("<div id=\"actionResult\" style=\"margin-top: 14px; font-size: 13px; font-weight: bold;\"></div>")
            append("</div>")
            }

            append("</div>") // End grid

            // Card 3: the app store page, opened from this hub so the phone never has to
            // remember an address. The store is a hosted web page, so adding an app is a
            // web update, not a new APK.
            append(storeCardHtml())

            // Card 4: the remote. Its page lives in assets/hub so it can be read, and tested, as a
            // page; the app list in it is read from this TV on every load.
            if (policy.remote) {
                val apps = readApps(context)
                listedApps = apps.associate { it.packageName to it.name }
                append(HubRemote.cardHtml(hubAsset(context, "remote.html"), "$model · $ip", apps))
            }

            // Card 5: Screenshots Table (saved in /sdcard/Download/Screenshots/)
            append("<div class=\"card\">")
            append("<h3>📸 TV Screenshots (/sdcard/Download/Screenshots/) (").append(screenshots.size).append(" files)</h3>")
            if (screenshots.isEmpty()) {
                append("<p style=\"color: var(--muted); font-size: 13px; padding: 14px 0; text-align: center;\">No screenshots saved yet.</p>")
            } else {
                append("<table><thead><tr><th>Screenshot Name</th><th>Size</th><th>Date</th><th>Actions</th></tr></thead><tbody>")
                val sdf = SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault())
                for (file in screenshots) {
                    val sizeMb = String.format(Locale.US, "%.2f MB", file.length().toDouble() / (1024.0 * 1024.0))
                    val dateStr = sdf.format(Date(file.lastModified()))

                    val encodedName = hubUrlComponent(file.name)
                    append("<tr>")
                    append("<td>🖼️ ").append(htmlEscape(file.name)).append("</td>")
                    append("<td>").append(sizeMb).append("</td>")
                    append("<td>").append(dateStr).append("</td>")
                    append("<td class=\"action-links\">")
                    append("<a href=\"/download?file=").append(encodedName).append("\">Download</a>")
                    append("<a href=\"/view?file=").append(encodedName).append("\" target=\"_blank\">View</a>")
                    append(deleteFormHtml(encodedName))
                    append("</td>")
                    append("</tr>")
                }
                append("</tbody></table>")
            }
            append("</div>")

            // Card 6: Downloads & APKs Table (saved in /sdcard/Download/)
            append("<div class=\"card\">")
            append("<h3>📦 TV Downloads & Uploaded APKs (/sdcard/Download/) (").append(downloads.size).append(" files)</h3>")
            if (downloads.isEmpty()) {
                append("<p style=\"color: var(--muted); font-size: 13px; padding: 14px 0; text-align: center;\">No uploaded files or APKs in /sdcard/Download.</p>")
            } else {
                append("<table><thead><tr><th>File Name</th><th>Size</th><th>Date</th><th>Actions</th></tr></thead><tbody>")
                val sdf = SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault())
                for (file in downloads) {
                    val isApk = file.name.endsWith(".apk", ignoreCase = true)
                    val sizeMb = String.format(Locale.US, "%.2f MB", file.length().toDouble() / (1024.0 * 1024.0))
                    val dateStr = sdf.format(Date(file.lastModified()))

                    val encodedName = hubUrlComponent(file.name)
                    append("<tr>")
                    append("<td>").append(if (isApk) "📦 " else "📄 ").append(htmlEscape(file.name)).append("</td>")
                    append("<td>").append(sizeMb).append("</td>")
                    append("<td>").append(dateStr).append("</td>")
                    append("<td class=\"action-links\">")
                    append("<a href=\"/download?file=").append(encodedName).append("\">Download</a>")
                    if (isApk && policy.remote) {
                        append("<button data-file=\"").append(encodedName)
                            .append("\" onclick=\"installApk(decodeURIComponent(this.dataset.file))\">Install on TV</button>")
                    }
                    append(deleteFormHtml(encodedName))
                    append("</td>")
                    append("</tr>")
                }
                append("</tbody></table>")
            }
            append("</div>")

            // JavaScript
            append("<script>")
            append("const dropZone = document.getElementById('dropZone');")
            append("const fileInput = document.getElementById('fileInput');")
            append("dropZone.onclick = () => fileInput.click();")
            append("dropZone.ondragover = (e) => { e.preventDefault(); dropZone.classList.add('dragover'); };")
            append("dropZone.ondragleave = () => dropZone.classList.remove('dragover');")
            append("dropZone.ondrop = (e) => { e.preventDefault(); dropZone.classList.remove('dragover'); if (e.dataTransfer.files.length) { fileInput.files = e.dataTransfer.files; updateFileName(fileInput); } };")
            append("function updateFileName(input) { if (input.files.length) { document.getElementById('fileNameDisplay').innerText = 'Selected: ' + input.files[0].name; } }")
            append("function triggerScreenshot() {")
            append("  const res = document.getElementById('actionResult'); res.innerText = 'Capturing TV screenshot...'; res.style.color = '#00E5FF';")
            append("  fetch('/api/screenshot', { method: 'POST' }).then(r => r.json()).then(d => {")
            append("    if(d.success) { res.innerText = '✅ Screenshot saved: ' + d.filename; res.style.color = '#00E676'; setTimeout(() => location.reload(), 1200); }")
            append("    else { res.innerText = '❌ Failed: ' + (d.error || 'Unknown error'); res.style.color = '#FF5252'; }")
            append("  }).catch(e => { res.innerText = '❌ Error: ' + e; res.style.color = '#FF5252'; });")
            append("}")
            append("function triggerBoost() {")
            append("  const res = document.getElementById('actionResult'); res.innerText = 'Trimming TV memory...'; res.style.color = '#00E5FF';")
            append("  fetch('/api/boost', { method: 'POST' }).then(r => r.json()).then(d => {")
            append("    if(d.success) { res.innerText = 'Memory check: available RAM changed by ' + d.freedMb + ' MB (other activity can affect this)'; res.style.color = '#00E676'; }")
            append("    else { res.innerText = '❌ Failed to boost RAM'; res.style.color = '#FF5252'; }")
            append("  }).catch(e => { res.innerText = '❌ Error: ' + e; res.style.color = '#FF5252'; });")
            append("}")
            append("function installApk(name) {")
            append("  if(!confirm('Launch package installer on TV for ' + name + '?')) return;")
            append("  fetch('/api/install?file=' + encodeURIComponent(name), { method: 'POST' }).then(r => r.json()).then(d => {")
            append("    alert(d.success ? 'Install prompt opened on TV!' : (d.error === 'blocked' ? 'Android blocked the install prompt because another app is in front. Open TV Guard on the TV, or allow Display over other apps for it, and try again.' : 'Could not open the installer for that file.'));")
            append("  });")
            append("}")
            append("</script>")
            if (policy.remote) append("<script>").append(hubAsset(context, "remote.js")).append("</script>")

            append("</div></body></html>")
        }

        val bytes = html.toByteArray(StandardCharsets.UTF_8)
        val header = "HTTP/1.1 200 OK\r\n" +
                "Content-Type: text/html; charset=UTF-8\r\n" +
                "Content-Length: ${bytes.size}\r\n" +
                "Connection: close\r\n\r\n"
        out.write(header.toByteArray(StandardCharsets.UTF_8))
        out.write(bytes)
        out.flush()
    }

    private fun serveFileDownload(rawFilename: String, out: OutputStream, asAttachment: Boolean) {
        val file = findFile(rawFilename)
        if (file == null || !file.exists() || !file.isFile) {
            send404(out)
            return
        }

        val filename = file.name
        val mimeType = when {
            filename.endsWith(".png", ignoreCase = true) -> "image/png"
            filename.endsWith(".jpg", ignoreCase = true) || filename.endsWith(".jpeg", ignoreCase = true) -> "image/jpeg"
            filename.endsWith(".apk", ignoreCase = true) -> "application/vnd.android.package-archive"
            filename.endsWith(".mp4", ignoreCase = true) -> "video/mp4"
            filename.endsWith(".zip", ignoreCase = true) -> "application/zip"
            else -> "application/octet-stream"
        }

        val asciiName = sanitizeFilename(filename).take(180).ifBlank { "download" }
        val disposition = if (asAttachment) "attachment; filename=\"$asciiName\"; filename*=UTF-8''${hubUrlComponent(filename)}" else "inline"
        val header = "HTTP/1.1 200 OK\r\n" +
                "Content-Type: $mimeType\r\n" +
                "X-Content-Type-Options: nosniff\r\n" +
                "Content-Length: ${file.length()}\r\n" +
                "Content-Disposition: $disposition\r\n" +
                "Connection: close\r\n\r\n"

        out.write(header.toByteArray(StandardCharsets.UTF_8))
        FileInputStream(file).use { input ->
            val buf = ByteArray(32768)
            var n: Int
            while (input.read(buf).also { n = it } != -1) {
                out.write(buf, 0, n)
            }
        }
        out.flush()
    }

    /** Upload to a temporary file first: a stopped hub must not truncate an existing file. */
    private fun handleUpload(
        context: Context,
        input: InputStream,
        output: OutputStream,
        contentType: String,
        contentLength: Long,
        queryParams: Map<String, String>
    ) {
        var temp: File? = null
        try {
            require(contentLength > 0) { "Content-Length required" }
            // A low-storage TV box must not be fillable by one upload: hard cap, plus
            // enough free space afterwards for the temp copy and the published file.
            require(contentLength <= 512L * 1024 * 1024) { "Upload exceeds the 512 MB limit" }
            require(getDownloadsDir().usableSpace > contentLength * 2 + 64L * 1024 * 1024) { "Not enough free space for this upload" }
            val limited = ContentLengthInputStream(input, contentLength)
            var filename = queryParams["filename"] ?: queryParams["file"] ?: "upload_${System.currentTimeMillis()}"
            val multipart = contentType.contains("multipart/form-data", ignoreCase = true)
            val boundary = if (multipart) contentType.substringAfter("boundary=", "").trim().trim('"') else ""
            if (multipart) {
                require(boundary.isNotBlank() && boundary.length <= 200) { "Invalid multipart boundary" }
                val headers = readHeaderString(limited)
                require(headers.startsWith("--$boundary\r\n")) { "Invalid multipart header" }
                filename = "filename=\"([^\"]+)\"".toRegex().find(headers)?.groupValues?.get(1) ?: filename
            }
            filename = sanitizeFilename(filename).take(180).takeUnless { it.isBlank() || it == "." || it == ".." }
                ?: "upload_${System.currentTimeMillis()}"
            temp = File.createTempFile(".tvguard-upload-", ".part", getDownloadsDir())
            FileOutputStream(temp).use { fileOutput ->
                val buffer = ByteArray(32_768)
                var n: Int
                while (limited.read(buffer).also { n = it } != -1) {
                    if (Thread.currentThread().isInterrupted) throw InterruptedException("Upload cancelled")
                    fileOutput.write(buffer, 0, n)
                }
                fileOutput.flush()
            }
            if (Thread.currentThread().isInterrupted) throw InterruptedException("Upload cancelled")
            if (multipart) trimMultipartEnding(temp, boundary)
            val saved = SafeUploadStorage.publish(temp, getDownloadsDir(), filename)
            try { android.media.MediaScannerConnection.scanFile(context.applicationContext, arrayOf(saved.absolutePath), null, null) }
            catch (_: Exception) { }
            sendRedirect(output, "/")
        } catch (_: Exception) {
            // A disconnect or a feature switch may have closed the socket.
            runCatching { sendJsonResponse(output, 400, "{\"success\":false,\"error\":\"Upload incomplete\"}") }
        } finally {
            temp?.delete()
        }
    }

    /** Stops at the declared length instead of waiting for the browser to close. */
    private class ContentLengthInputStream(private val source: InputStream, private var remaining: Long) : InputStream() {
        override fun read(): Int {
            if (remaining == 0L) return -1
            val value = source.read()
            if (value == -1) throw EOFException("Incomplete upload")
            remaining--
            return value
        }

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
            if (length == 0) return 0
            if (remaining == 0L) return -1
            val count = source.read(buffer, offset, minOf(length.toLong(), remaining).toInt())
            if (count == -1) throw EOFException("Incomplete upload")
            remaining -= count
            return count
        }
    }

    /** Accept the one-file form used by the dashboard and remove its closing delimiter. */
    private fun trimMultipartEnding(file: File, boundary: String) {
        val marker = "\r\n--$boundary--\r\n".toByteArray(StandardCharsets.ISO_8859_1)
        java.io.RandomAccessFile(file, "rw").use { raf ->
            require(raf.length() >= marker.size) { "Incomplete multipart body" }
            val tail = ByteArray(marker.size)
            raf.seek(raf.length() - marker.size)
            raf.readFully(tail)
            require(tail.contentEquals(marker)) { "Invalid multipart ending" }
            raf.setLength(raf.length() - marker.size)
        }
    }

    private fun handleApiScreenshot(context: Context, out: OutputStream) {
        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val targetFile = File.createTempFile("TvGuard_Screenshot_${timestamp}_", ".png", ScreenCaptureManager.getScreenshotDir())
        var saved = false
        try {
            val path = shellQuote(targetFile.absolutePath)
            val result = DebloatEngine.executeRootCommand("screencap -p $path && chmod 664 $path")
            if (result.isSuccess && targetFile.length() > 1024) {
                saved = true
                ScreenCaptureManager.notifyMediaScanner(context, targetFile)
                sendJsonResponse(out, 200, "{\"success\":true,\"filename\":\"${targetFile.name}\"}")
            } else {
                sendJsonResponse(out, 500, "{\"success\":false,\"error\":\"Root screencap unavailable from web daemon\"}")
            }
        } finally {
            if (!saved) targetFile.delete()
        }
    }

    /** Null when the TV's installer was opened for the file; otherwise the reason. */
    private fun triggerApkInstall(context: Context, rawFilename: String): String? {
        val file = findFile(rawFilename)
        if (file == null || !file.exists() || !file.isFile) return "not-found"

        return try {
            val uri: Uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            // No shell fallback: the read grant on the file belongs to an activity TV Guard starts itself.
            startFromHub(context, intent, null)
        } catch (_: Throwable) {
            "not-found"
        }
    }

    private fun deleteFile(rawFilename: String) {
        val file = findFile(rawFilename)
        if (file != null && file.exists() && file.isFile) {
            file.delete()
        }
    }

    private fun sendJsonResponse(out: OutputStream, code: Int, json: String) {
        val bytes = json.toByteArray(StandardCharsets.UTF_8)
        val statusText = when (code) {
            200 -> "OK"; 400 -> "Bad Request"; 403 -> "Forbidden"; 404 -> "Not Found"
            405 -> "Method Not Allowed"; else -> "Internal Server Error"
        }
        val header = "HTTP/1.1 $code $statusText\r\n" +
                "Content-Type: application/json; charset=UTF-8\r\n" +
                "Content-Length: ${bytes.size}\r\n" +
                "Connection: close\r\n\r\n"
        out.write(header.toByteArray(StandardCharsets.UTF_8))
        out.write(bytes)
        out.flush()
    }

    private fun sendRedirect(out: OutputStream, location: String) {
        val header = "HTTP/1.1 302 Found\r\n" +
                "Location: $location\r\n" +
                "Content-Length: 0\r\n" +
                "Connection: close\r\n\r\n"
        out.write(header.toByteArray(StandardCharsets.UTF_8))
        out.flush()
    }

    private fun send404(out: OutputStream) {
        val body = "404 Not Found"
        val header = "HTTP/1.1 404 Not Found\r\n" +
                "Content-Type: text/plain\r\n" +
                "Content-Length: ${body.length}\r\n" +
                "Connection: close\r\n\r\n$body"
        out.write(header.toByteArray(StandardCharsets.UTF_8))
        out.flush()
    }
}
