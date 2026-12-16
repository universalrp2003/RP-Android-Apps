package com.universalrp.smartfiles

import android.content.Context
import android.media.MediaScannerConnection
import android.os.Handler
import android.os.Looper
import com.universalrp.smartfiles.core.ArchiveType
import com.universalrp.smartfiles.core.Archives
import com.universalrp.smartfiles.core.Fault
import com.universalrp.smartfiles.core.FaultException
import com.universalrp.smartfiles.core.FileOps
import com.universalrp.smartfiles.core.Job
import com.universalrp.smartfiles.core.JobEngine
import com.universalrp.smartfiles.core.JobKind
import com.universalrp.smartfiles.core.LocalStorage
import com.universalrp.smartfiles.core.Storages
import com.universalrp.smartfiles.core.Trash
import com.universalrp.smartfiles.core.WifiServer
import java.io.File
import java.io.IOException
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicBoolean

/** The one place that owns the file engine, the task list and the Wi-Fi page for the whole app. */
object Hub {
    lateinit var app: Context
        private set
    lateinit var store: Store
        private set
    val ready: Boolean get() = ::app.isInitialized

    val local = LocalStorage()
    val storages = Storages(listOf(local))
    val ops = FileOps(storages)
    @Volatile var volumes: List<Volume> = emptyList()
        private set
    val trash = Trash { volumes.map { it.root } }

    private val main = Handler(Looper.getMainLooper())
    private val listeners = CopyOnWriteArrayList<() -> Unit>()
    private val pending = AtomicBoolean(false)
    private val touched = HashMap<Long, List<String>>()
    private val announced = HashSet<Long>()

    /** Goes up whenever files may have changed, so open lists know to read their folder again. */
    @Volatile var generation = 0
        private set
    @Volatile var uiVisible = false

    val engine = JobEngine { job -> onJob(job) }

    @Volatile var wifi: WifiServer? = null
        private set
    @Volatile var wifiFolder: File? = null
        private set
    val wifiEvents = CopyOnWriteArrayList<WifiServer.Event>()

    @Synchronized fun init(context: Context) {
        if (ready) return
        app = context.applicationContext
        store = Store(app)
        refreshVolumes()
    }

    fun refreshVolumes() {
        volumes = try { Device.volumes(app) } catch (e: Exception) { emptyList() }
    }

    val tamil: Boolean
        get() = app.getSharedPreferences("app_interface_language", Context.MODE_PRIVATE).getString("language", "ta") != "en"

    fun listen(listener: () -> Unit) { listeners.add(listener) }
    fun unlisten(listener: () -> Unit) { listeners.remove(listener) }

    fun changed() {
        if (pending.compareAndSet(false, true)) main.post {
            pending.set(false)
            for (l in listeners) l()
        }
    }

    fun filesChanged() {
        generation++
        changed()
    }

    private fun onJob(job: Job) {
        if (job.finished) {
            val first = synchronized(announced) { announced.add(job.id) }
            if (first) {
                generation++
                val paths = synchronized(touched) { touched.remove(job.id) }.orEmpty() + listOfNotNull(job.result)
                rescan(paths)
                main.post { JobService.finished(app, job) }
            }
        }
        changed()
    }

    /** Tells Android's media index what changed, so the gallery and the categories follow. */
    fun rescan(paths: List<String>) {
        val list = paths.filter { it.startsWith("/") && !it.startsWith(app.noBackupFilesDir.path) && !it.contains("/" + Trash.BIN_NAME) }.distinct().take(300)
        if (list.isEmpty()) return
        try { MediaScannerConnection.scanFile(app, list.toTypedArray(), null, null) } catch (e: Exception) { }
    }

    private fun submit(kind: JobKind, refs: List<String>, destination: String?, touches: List<String>, work: (Job) -> Unit): Job {
        val title = refs.firstOrNull()?.substringAfterLast('/') ?: ""
        val job = engine.submit(kind, title, refs.size, destination) { j ->
            synchronized(touched) { touched[j.id] = touches }
            work(j)
        }
        JobService.start(app)
        return job
    }

    fun transfer(sources: List<String>, destDir: String, move: Boolean): Job {
        val made = sources.map { File(destDir, it.substringAfterLast('/')).path }
        return submit(if (move) JobKind.MOVE else JobKind.COPY, sources, destDir, made + (if (move) sources else emptyList())) {
            ops.transfer(it, sources, destDir, move)
        }
    }

    fun deleteForever(refs: List<String>): Job = submit(JobKind.DELETE, refs, null, refs) { ops.delete(it, refs) }

    fun toBin(refs: List<String>): Job = submit(JobKind.TRASH, refs, null, refs) { job ->
        job.totalFiles = refs.size
        for (ref in refs) {
            job.checkpoint()
            val file = File(ref)
            job.currentName = file.name
            try {
                trash.bin(file, checkpoint = { job.checkpoint() })
            } catch (e: FaultException) {
                job.problem(e.fault, file.name)
            } catch (e: IOException) {
                job.problem(Fault.CANNOT_DELETE, file.name, e.message ?: "")
            }
            job.fileDone()
        }
    }

    fun restore(entries: List<Trash.Entry>): Job = submit(JobKind.RESTORE, entries.map { it.originalPath }, null, entries.map { it.originalPath }) { job ->
        job.totalFiles = entries.size
        for (entry in entries) {
            job.checkpoint()
            job.currentName = entry.name
            try {
                trash.restore(entry)
            } catch (e: FaultException) {
                job.problem(e.fault, entry.name)
            } catch (e: IOException) {
                job.problem(Fault.CANNOT_WRITE, entry.name, e.message ?: "")
            }
            job.fileDone()
        }
    }

    fun emptyBin(entries: List<Trash.Entry>): Job = submit(JobKind.EMPTY_BIN, entries.map { it.name }, null, emptyList()) { job ->
        job.totalBytes = entries.sumOf { it.size }
        for (entry in entries) {
            job.checkpoint()
            job.currentName = entry.name
            val ok = trash.deleteForever(entry, { job.checkpoint() }) { bytes -> job.addBytes(bytes); job.fileDone() }
            if (!ok) job.problem(Fault.CANNOT_DELETE, entry.name)
        }
    }

    fun extract(archive: File, destDir: File, only: Set<String>?, password: CharArray?): Job =
        submit(JobKind.EXTRACT, listOf(archive.path), destDir.path, emptyList()) { job ->
            try { job.result = Archives.extract(job, archive, destDir, only, password).path } finally { password?.fill(0.toChar()) }
        }

    fun compress(type: ArchiveType, sources: List<File>, dest: File, password: CharArray? = null): Job =
        submit(JobKind.COMPRESS, sources.map { it.path }, dest.parent, emptyList()) { job ->
            try { job.result = Archives.create(job, type, sources, dest, password).path } finally { password?.fill(0.toChar()) }
        }

    /** Once a day: removes what has been in the recycle bin longer than the chosen time. */
    fun purgeBinIfDue() {
        val days = store.binDays
        val now = System.currentTimeMillis()
        if (days <= 0 || now - store.lastPurge < 24L * 60 * 60 * 1000) return
        store.lastPurge = now
        Thread({
            try { if (trash.purge(days) > 0) filesChanged() } catch (e: Exception) { }
        }, "smartfiles-purge").start()
    }

    // ---------------------------------------------------------------- Wi-Fi transfer

    /** Starts the page for another device. Returns false when the phone is on no local network. */
    @Synchronized fun startWifi(folder: File, deviceName: String): Boolean {
        stopWifi()
        val address = Device.localAddress() ?: return false
        val options = WifiServer.Options(store.wifiUpload, store.wifiChange, store.showHidden, deviceName, if (tamil) "ta" else "en")
        val server = WifiServer(
            folder, address, options,
            asset = { name -> try { app.assets.open("wifi/$name").use { it.readBytes() } } catch (e: IOException) { null } },
            events = { event ->
                wifiEvents.add(event)
                while (wifiEvents.size > 50) wifiEvents.removeAt(0)
                if (event.kind == WifiServer.EventKind.UPLOAD || event.kind == WifiServer.EventKind.NEW_FOLDER ||
                    event.kind == WifiServer.EventKind.RENAME || event.kind == WifiServer.EventKind.DELETE) generation++
                changed()
            },
            bin = { file -> try { trash.bin(file); true } catch (e: IOException) { false } },
        )
        // Runs on a server thread; changed() hands it over to the main thread.
        server.onContact = { changed() }
        try { server.start() } catch (e: IOException) { return false }
        wifiEvents.clear()
        wifi = server
        wifiFolder = folder
        JobService.start(app)
        changed()
        return true
    }

    @Synchronized fun stopWifi() {
        val server = wifi ?: return
        wifi = null
        wifiFolder = null
        try { server.stop() } catch (e: Exception) { }
        changed()
    }
}
