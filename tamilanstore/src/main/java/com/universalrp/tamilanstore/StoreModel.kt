package com.universalrp.tamilanstore

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import android.app.Application
import android.content.ContentValues
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import java.io.File
import android.app.DownloadManager
import java.security.MessageDigest
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

data class Transfer(val appId: String = "", val bytes: Long = 0, val busy: Boolean = false,
    val verified: Boolean = false, val failed: Boolean = false,
    val failure: TransferFailure? = null)

/** Store self-update transfer, kept apart from the catalog transfer so the two can never share
 *  a DownloadManager request, a file, or a half-applied catalog entry. */
data class SelfTransfer(val bytes: Long = 0, val busy: Boolean = false,
    val verified: Boolean = false, val failed: Boolean = false)

class StoreModel(application: Application) : AndroidViewModel(application) {
    private val bundledText = application.assets.open("catalog.json").bufferedReader().use { it.readText() }
    private val bundled = Catalog.parse(bundledText)
    /** ISO day from the bundled catalog, shown on About. Derived, never typed. */
    val bundledUpdated: String = Catalog.updated(bundledText)
    private val catalogFile = File(application.filesDir, "catalog-last-good.json")
    var apps by mutableStateOf(runCatching { LiveCatalog.validate(catalogFile.readText(), bundled) }.getOrDefault(bundled))
        private set
    var catalogMessage by mutableStateOf("")
        private set
    var refreshing by mutableStateOf(false)
        private set
    var batch by mutableStateOf(UpdateBatchState())
        private set
    private var batchApps = emptyList<StoreApp>()
    private var expectedBatchCode: Long? = null
    var selfUpdate by mutableStateOf<SelfUpdateCheck.SelfRelease?>(null)
        private set
    var selfTransfer by mutableStateOf(SelfTransfer())
        private set
    private var selfJob: Job? = null
    private var selfDownloadId: Long = -1
    private val selfDir = File(application.cacheDir, "self-update").apply { mkdirs() }
    var selfCheckUnavailable by mutableStateOf(false)
        private set
    var openingNumber by mutableIntStateOf(0)
        private set
    var checkRevision by mutableIntStateOf(0)
        private set
    private var lastOpenCheck = -60_000L
    private var lastSelfCheck = -600_000L
    private var selfChecking = false
    /** Foreground metadata only; installer returns/rotation cannot start a refresh storm. */
    fun refreshOnOpen(ownVersion: String) {
        val now = android.os.SystemClock.elapsedRealtime()
        if (batch.active || refreshing || now - lastOpenCheck < 60_000) return
        lastOpenCheck = now
        openingNumber++
        refreshCatalog()
        if (!selfChecking && now - lastSelfCheck >= 600_000) {
            selfChecking = true; lastSelfCheck = now
            viewModelScope.launch {
                try {
                    val release = withTimeout(30_000) { SelfUpdateCheck.latestRelease() }
                    selfUpdate = release?.takeIf { SelfUpdateCheck.isNewerRelease(ownVersion, it.version) }
                    selfCheckUnavailable = false
                } catch (e: CancellationException) {
                    if (e !is TimeoutCancellationException) throw e
                    selfCheckUnavailable = true
                } catch (_: Exception) { selfCheckUnavailable = true }
                finally { selfChecking = false; checkRevision++ }
            }
        }
    }
    fun startBatch(plan: List<StoreApp>) {
        if (batch.active || _transfer.value.busy || job?.isActive == true || refreshing) return
        // Bind consent to the reviewed immutable catalog entries, not arbitrary supplied URLs.
        val eligible = plan.distinctBy { it.id }.filter { it in apps && InstalledStatus.resolve(installed(it), it.version) == AppStatus.UPDATE_AVAILABLE }
        if (eligible.isEmpty()) return
        batchApps = eligible.toList()
        batch = UpdateBatchState.start(eligible.map { it.id })
        startNextBatch()
    }
    fun currentBatchApp(): StoreApp? = batchApps.getOrNull(batch.index)
    private fun startNextBatch() {
        if (batch.stage != BatchStage.DOWNLOADING) return
        val app = currentBatchApp() ?: return
        val status = InstalledStatus.resolve(installed(app), app.version)
        if (status == AppStatus.CURRENT || status == AppStatus.NEWER_INSTALLED) {
            batch = batch.alreadyUpdated(); startNextBatch(); return
        }
        if (status != AppStatus.UPDATE_AVAILABLE) { batch = batch.pause(); return }
        downloadInternal(app)
    }
    fun markInstallerOpened(): Boolean {
        if (batch.stage != BatchStage.READY || expectedBatchCode == null) return false
        batch = batch.handedOff(); return true
    }
    fun installerReturned() {
        if (batch.stage != BatchStage.INSTALLING) return
        val index = batch.index
        val app = currentBatchApp() ?: return
        viewModelScope.launch {
            // RESULT_OK alone is not installation proof; wait briefly for PackageManager.
            var updated = false
            for (attempt in 0 until 20) {
                if (batch.stage != BatchStage.INSTALLING || batch.index != index) return@launch
                if (BatchInstallEvidence.confirmed(installed(app), app.version, expectedBatchCode)) { updated = true; break }
                delay(250)
            }
            if (batch.stage != BatchStage.INSTALLING || batch.index != index) return@launch
            managed.cancel()
            File(directory, "${app.id}.apk").delete()
            _transfer.value = Transfer()
            batch = batch.returned(updated)
            if (updated) startNextBatch() // cancellation/refusal never auto-advances
        }
    }
    fun pauseBatch() {
        if (!batch.active) return
        batch = batch.pause(); cancelTransport()
    }
    fun resumeBatch() {
        if (batch.stage != BatchStage.PAUSED || job?.isActive == true) return
        batch = batch.resume(); startNextBatch()
    }
    fun cancelBatch() {
        batch = UpdateBatchState(); batchApps = emptyList(); cancelTransport()
        if (job?.isActive != true) { directory.listFiles()?.forEach { it.delete() }; _transfer.value = Transfer() }
    }
    fun hidden() {
        // Screen-off/backgrounding never cancels user-requested transport. Installer handoff is
        // separately gated by MainActivity.foreground; no new batch approval survives process death.
    }
    val canRefreshCatalog: Boolean
        get() = _transfer.value.let { transfer ->
            CatalogRefreshPolicy.allowed(refreshing, batch.active, transfer.busy,
                transfer.verified, transfer.appId.isNotBlank(), transfer.failed)
        }
    fun refreshCatalog() {
        if (!canRefreshCatalog) return
        refreshing = true
        catalogMessage = "checking"
        viewModelScope.launch {
            try {
                val (text, next) = withContext(Dispatchers.IO) {
                    val text = LiveCatalog.fetch(getApplication())
                    text to LiveCatalog.validate(text, apps)
                }
                withContext(Dispatchers.IO) {
                    val pending = File(catalogFile.path + ".tmp")
                    try {
                        pending.writeText(text)
                        check(pending.renameTo(catalogFile))
                    } finally { pending.delete() }
                }
                apps = next
                catalogMessage = "live"
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: IllegalArgumentException) { catalogMessage = "rejected" }
            catch (_: org.json.JSONException) { catalogMessage = "rejected" }
            catch (_: Exception) { catalogMessage = "offline" }
            finally { refreshing = false; checkRevision++ }
        }
    }
    private val _transfer = MutableStateFlow(Transfer())
    val transfer = _transfer.asStateFlow()
    private var job: Job? = null
    private val directory = File(application.cacheDir, "verified-apks").apply { mkdirs() }
    private val managed = ManagedApkDownload(application)
    init {
        managed.restore()?.let { saved ->
            if (retainedAlreadyInstalled(saved)) discardRetained(saved)
            else {
                // Restore exactly the immutable release the user chose, not a newly refreshed version.
                apps = apps.map { if (it.id == saved.app.id) saved.app else it }
                downloadInternal(saved.app, saved)
            }
        }
    }
    /**
     * A retained download or verified copy whose release is already installed has nothing left to
     * do: for example the installer ran while this process was dead, so the return that normally
     * clears the transfer never arrived. Keeping it would hold "Refresh catalog" closed with no
     * installation left to perform, so it is dropped instead. Only the version decides; a copy for
     * a release that is still installable is never touched here.
     */
    fun reconcileRetainedTransfer() {
        val saved = managed.restore() ?: return
        val current = _transfer.value
        if (current.appId != saved.app.id || current.busy || !current.verified || batch.active) return
        if (retainedAlreadyInstalled(saved)) discardRetained(saved)
    }
    private fun retainedAlreadyInstalled(saved: ManagedApkDownload.Saved): Boolean {
        val installed = runCatching { installed(saved.app) }.getOrNull() ?: return false
        // Version comparison only: this decides whether to delete a cache file, never whether to install.
        val status = InstalledStatus.resolve(InstalledApp(installed.version, trustedSigner = true), saved.app.version)
        return status == AppStatus.CURRENT || status == AppStatus.NEWER_INSTALLED
    }
    private fun discardRetained(saved: ManagedApkDownload.Saved) {
        // Only called while no copy or verification job is active; still join any finished transport
        // job before deleting, exactly as cancelTransport does.
        viewModelScope.launch {
            withContext(NonCancellable) {
                job?.cancelAndJoin()
                withContext(Dispatchers.IO) {
                    managed.cancel()
                    File(directory, "${saved.app.id}.apk").delete()
                }
                _transfer.value = Transfer()
            }
        }
    }
    fun installed(app: StoreApp): InstalledApp? = StoreInventory.inspect(getApplication(), app)
    private fun cancelTransport() {
        val previous = job
        job = viewModelScope.launch {
            // Wait for any copy/verification to stop before deleting files or allowing a new ID.
            withContext(NonCancellable) {
                previous?.cancelAndJoin()
                withContext(Dispatchers.IO) {
                    managed.cancel()
                    directory.listFiles()?.forEach { it.delete() }
                }
                _transfer.value = Transfer()
            }
        }
    }
    fun cancel() { if (batch.active) pauseBatch() else cancelTransport() }
    fun download(app: StoreApp) {
        if (_transfer.value.busy || batch.active || job?.isActive == true || refreshing) return
        val status = InstalledStatus.resolve(installed(app), app.version)
        if (status != AppStatus.NOT_INSTALLED && status != AppStatus.UPDATE_AVAILABLE) return
        downloadInternal(app)
    }
    private fun downloadInternal(app: StoreApp, recovered: ManagedApkDownload.Saved? = null) {
        expectedBatchCode = null
        _transfer.value = Transfer(app.id, busy = true)
        job = viewModelScope.launch {
            var failureStage = TransferFailure.DOWNLOAD
            try {
                withContext(Dispatchers.IO) {
                    if (recovered == null) directory.listFiles()?.forEach { it.delete() }
                    val saved = recovered ?: managed.begin(app, apps)
                    val ready = File(directory, "${app.id}.apk")
                    val part = File(directory, "${app.id}.pending.apk")
                    try {
                        val restored = recovered != null && restorePrivateCopy(saved.id, ready) { verify(app, it) }
                        if (!restored) {
                            verifyGate(saved.id >= 0, TransferFailure.DOWNLOAD)
                            while (true) {
                                currentCoroutineContext().ensureActive()
                                val progress = managed.progress(saved)
                                _transfer.value = Transfer(app.id, progress.bytes, busy = true)
                                verifyGate(progress.bytes <= app.size, TransferFailure.SIZE)
                                if (progress.status == DownloadManager.STATUS_SUCCESSFUL) break
                                check(progress.status != DownloadManager.STATUS_FAILED) { "System download failed" }
                                delay(500)
                            }
                            failureStage = TransferFailure.APK
                            val source = managed.file(saved)
                            verifyGate(source.length() == app.size, TransferFailure.SIZE)
                            managed.openCompleted(saved).use { input -> part.outputStream().use { output ->
                                val buffer = ByteArray(64 * 1024)
                                var total = 0L
                                while (true) {
                                    currentCoroutineContext().ensureActive()
                                    val count = input.read(buffer)
                                    if (count < 0) break
                                    total += count
                                    verifyGate(total <= app.size, TransferFailure.SIZE)
                                    output.write(buffer, 0, count)
                                }
                                verifyGate(total == app.size, TransferFailure.SIZE)
                            } }
                            verify(app, part)
                            currentCoroutineContext().ensureActive()
                            failureStage = TransferFailure.STORAGE
                            verifyGate(part.renameTo(ready), TransferFailure.STORAGE)
                            managed.completed(saved)
                        }
                    } finally { part.delete() }
                }
                _transfer.value = Transfer(app.id, bytes = app.size, verified = true)
                if (batch.stage == BatchStage.DOWNLOADING && batch.currentId == app.id) batch = batch.ready()
            } catch (e: CancellationException) {
                // ViewModel disposal is not download cancellation. The persisted system ID and
                // private verified copy survive; only explicit Cancel removes them.
                throw e
            } catch (error: Exception) {
                managed.cancel()
                File(directory, "${app.id}.apk").delete()
                if (batch.active) batch = batch.pause()
                _transfer.value = Transfer(app.id, failed = true,
                    failure = (error as? TransferVerificationException)?.reason ?: failureStage)
            }
        }
    }
    /** The validated static-feed release shaped as the catalog entry [verify] expects, or null
     *  when only the API fallback answered (nothing store-verified to download). */
    fun selfUpdateApp(): StoreApp? = selfUpdate?.takeIf { it.downloadable }?.let { rel ->
        StoreApp(id = "tamilanstore", name = "Tamilan Store", tamilName = "தமிழன் அங்காடி",
            packageName = "com.universalrp.tamilanstore", version = rel.version, url = rel.apkUrl,
            size = rel.size, sha256 = rel.sha256, releaseUrl = rel.releaseUrl,
            whatsNewEn = rel.whatsNewEn, whatsNewTa = rel.whatsNewTa)
    }

    /**
     * Download the Store's own update through the same gates as any catalog app: pinned size,
     * SHA-256 and signer are re-checked by [verify] on the private copy before Android's installer
     * is ever offered the file. Never runs alongside a catalog transfer or batch.
     */
    fun startSelfUpdate() {
        val app = selfUpdateApp() ?: return
        if (selfTransfer.busy || selfTransfer.verified || selfJob?.isActive == true || _transfer.value.busy || batch.active || refreshing) return
        selfTransfer = SelfTransfer(busy = true)
        selfJob = viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    selfDir.listFiles()?.forEach { it.delete() }
                    val context = getApplication<Application>()
                    val manager = context.getSystemService(DownloadManager::class.java)
                        ?: throw TransferVerificationException(TransferFailure.DOWNLOAD)
                    val name = "Tamilan-Store-${app.version}.apk.transfer"
                    val request = DownloadManager.Request(android.net.Uri.parse(app.url))
                        .setTitle("Tamilan Store ${app.version}")
                        .setDescription("Tamilan Store · user-requested self-update")
                        .setMimeType("application/octet-stream")
                        .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE)
                        .setAllowedOverMetered(true)
                        .setDestinationInExternalFilesDir(context, Environment.DIRECTORY_DOWNLOADS, name)
                    selfDownloadId = manager.enqueue(request)
                    val ready = File(selfDir, "Tamilan-Store-${app.version}.apk")
                    val part = File(selfDir, "part.apk")
                    try {
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val progress = manager.query(DownloadManager.Query().setFilterById(selfDownloadId)).use { cursor ->
                                check(cursor != null && cursor.moveToFirst()) { "System download no longer exists" }
                                cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS)) to
                                    cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
                            }
                            selfTransfer = SelfTransfer(bytes = progress.second, busy = true)
                            verifyGate(progress.second <= app.size, TransferFailure.SIZE)
                            if (progress.first == DownloadManager.STATUS_SUCCESSFUL) break
                            check(progress.first != DownloadManager.STATUS_FAILED) { "System download failed" }
                            delay(500)
                        }
                        val source = File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), name)
                        verifyGate(source.length() == app.size, TransferFailure.SIZE)
                        val input = runCatching {
                            android.os.ParcelFileDescriptor.AutoCloseInputStream(manager.openDownloadedFile(selfDownloadId))
                        }.getOrElse { source.inputStream() }
                        input.use { stream -> part.outputStream().use { output ->
                            val buffer = ByteArray(64 * 1024)
                            var total = 0L
                            while (true) {
                                currentCoroutineContext().ensureActive()
                                val count = stream.read(buffer)
                                if (count < 0) break
                                total += count
                                verifyGate(total <= app.size, TransferFailure.SIZE)
                                output.write(buffer, 0, count)
                            }
                            verifyGate(total == app.size, TransferFailure.SIZE)
                        } }
                        verify(app, part)
                        currentCoroutineContext().ensureActive()
                        verifyGate(part.renameTo(ready), TransferFailure.STORAGE)
                    } finally {
                        part.delete()
                        manager.remove(selfDownloadId)
                        File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), name).delete()
                        selfDownloadId = -1
                    }
                }
                // Keep selfUpdate: verifiedSelfUpdateFile() rebuilds the entry from it, and the
                // banner switches to its Install button. It clears itself on the next launch,
                // when the installed version is no longer older than the published one.
                selfTransfer = SelfTransfer(bytes = app.size, verified = true)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                selfTransfer = SelfTransfer(failed = true)
            }
        }
    }

    fun cancelSelfUpdate() {
        val previous = selfJob
        selfJob = viewModelScope.launch {
            withContext(NonCancellable) {
                previous?.cancelAndJoin()
                withContext(Dispatchers.IO) {
                    val context = getApplication<Application>()
                    val manager = context.getSystemService(DownloadManager::class.java)
                    if (selfDownloadId >= 0) manager?.remove(selfDownloadId)
                    selfDownloadId = -1
                    selfDir.listFiles()?.forEach { it.delete() }
                    context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
                        ?.listFiles { f -> f.name.startsWith("Tamilan-Store-") && f.name.endsWith(".transfer") }
                        ?.forEach { it.delete() }
                }
                selfTransfer = SelfTransfer()
            }
        }
    }

    /** Reverify immediately before handing the self-update to Android's installer. */
    suspend fun verifiedSelfUpdateFile(): File {
        val app = selfUpdateApp() ?: error("No downloadable self-update")
        return withContext(Dispatchers.IO) {
            val file = File(selfDir, "Tamilan-Store-${app.version}.apk")
            verify(app, file)
            file
        }
    }

    // Reverify immediately before passing a read-only URI to Android's installer.
    suspend fun verifiedFile(app: StoreApp): File {
        val (file, code) = withContext(Dispatchers.IO) {
            val file = File(directory, "${app.id}.apk")
            file to verify(app, file)
        }
        if (batch.stage == BatchStage.READY && batch.currentId == app.id) expectedBatchCode = code
        return file
    }
    /**
     * Copy the already-verified private APK into the public Download/ folder. Android 10+
     * (API 29) writes through MediaStore.Downloads with no permission and no prompt; older
     * versions write the public directory under the WRITE_EXTERNAL_STORAGE grant the Activity
     * requests first. Nothing is re-downloaded and nothing is installed: the bytes are the same
     * verified copy the Install handoff would open, re-checked here before export.
     */
    fun saveToDownloads(app: StoreApp, onDone: (Boolean) -> Unit) {
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val file = File(directory, "${app.id}.apk")
                    verify(app, file)
                    val fileName = app.url.substringAfterLast('/')
                    if (Build.VERSION.SDK_INT >= 29) {
                        val resolver = getApplication<Application>().contentResolver
                        val values = ContentValues().apply {
                            put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                            put(MediaStore.Downloads.MIME_TYPE, "application/vnd.android.package-archive")
                            put(MediaStore.Downloads.IS_PENDING, 1)
                        }
                        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                            ?: error("MediaStore insert returned null")
                        try {
                            resolver.openOutputStream(uri)?.use { out ->
                                file.inputStream().use { it.copyTo(out) }
                            } ?: error("MediaStore stream unavailable")
                            values.clear()
                            values.put(MediaStore.Downloads.IS_PENDING, 0)
                            resolver.update(uri, values, null, null)
                        } catch (failure: Exception) {
                            resolver.delete(uri, null, null)
                            throw failure
                        }
                    } else {
                        @Suppress("DEPRECATION")
                        val public = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                        check(public.exists() || public.mkdirs())
                        file.copyTo(File(public, fileName), overwrite = true)
                    }
                }.isSuccess
            }
            onDone(ok)
        }
    }
    @Suppress("DEPRECATION")
    internal fun verify(app: StoreApp, file: File): Long {
        verifyGate(file.length() == app.size, TransferFailure.SIZE)
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) { val count = input.read(buffer); if (count < 0) break; digest.update(buffer, 0, count) }
        }
        verifyGate(hex(digest.digest()) == app.sha256, TransferFailure.HASH)
        val pm = getApplication<Application>().packageManager
        val flags = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
        val info = pm.getPackageArchiveInfo(file.absolutePath, flags) ?: throw TransferVerificationException(TransferFailure.APK)
        verifyGate(info.packageName == app.packageName && info.versionName == app.version, TransferFailure.IDENTITY)
        verifyGate(info.applicationInfo?.minSdkVersion?.let { it <= Build.VERSION.SDK_INT } == true, TransferFailure.SDK)
        val signatures = if (Build.VERSION.SDK_INT >= 28) info.signingInfo?.apkContentsSigners else info.signatures
        verifyGate(signatures?.size == 1, TransferFailure.SIGNER)
        verifyGate(hex(MessageDigest.getInstance("SHA-256").digest(signatures!![0].toByteArray())) == Catalog.signerFor(app.packageName), TransferFailure.SIGNER)
        val newCode = if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else info.versionCode.toLong()
        val installed = try { pm.getPackageInfo(app.packageName, flags) } catch (_: PackageManager.NameNotFoundException) { null }
        if (installed != null) {
            val status = InstalledStatus.resolve(this.installed(app), app.version)
            verifyGate(status != AppStatus.SIGNER_MISMATCH, TransferFailure.INSTALLED_SIGNER)
            verifyGate(status == AppStatus.UPDATE_AVAILABLE || status == AppStatus.CURRENT, TransferFailure.DOWNGRADE)

            val oldCode = if (Build.VERSION.SDK_INT >= 28) installed.longVersionCode else installed.versionCode.toLong()
            verifyGate(newCode >= oldCode, TransferFailure.DOWNGRADE)
            val oldSignatures = if (Build.VERSION.SDK_INT >= 28) installed.signingInfo?.apkContentsSigners else installed.signatures
            verifyGate(oldSignatures?.size == 1, TransferFailure.INSTALLED_SIGNER)
            verifyGate(hex(MessageDigest.getInstance("SHA-256").digest(oldSignatures!![0].toByteArray())) == Catalog.signerFor(app.packageName), TransferFailure.INSTALLED_SIGNER)
        }
        return newCode
    }
    private fun hex(bytes: ByteArray) = bytes.joinToString("") { "%02x".format(it.toInt() and 255) }
}
