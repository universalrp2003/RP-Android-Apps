package com.rpideas.secretmessage.wifitest

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaRecorder
import android.os.Build
import androidx.core.content.ContextCompat
import java.io.File

/**
 * Private, bounded AAC recording adapter. The owner must use
 * VoiceNoteCapture, enforce resumed/verified-chat lifecycle, and call its failure hook on [failed].
 * Platform size/duration limits are a second guard, not a substitute for foreground teardown.
 */
internal class AndroidVoiceNoteRecorder(
    private val context: Context,
    private val failed: () -> Unit,
) : VoiceNoteCapture.Recorder {
    private val directory = File(context.applicationContext.cacheDir, DIRECTORY)
    override val file: File = makeFile(directory)
    private var media: MediaRecorder? = null
    private var started = false

    @Suppress("DEPRECATION")
    override fun start() {
        check(media == null && !started)
        check(ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
        val r = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) MediaRecorder(context.applicationContext) else MediaRecorder()
        media = r
        r.setOnErrorListener { _, _, _ -> failed() }
        r.setOnInfoListener { _, what, _ ->
            if (what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_DURATION_REACHED ||
                what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_FILESIZE_REACHED) failed()
        }
        r.setAudioSource(MediaRecorder.AudioSource.MIC)
        r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
        r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
        r.setAudioChannels(1)
        r.setAudioSamplingRate(16_000)
        r.setAudioEncodingBitRate(32_000)
        r.setMaxDuration(VoiceNoteCapture.MAX_DURATION_MS.toInt())
        r.setMaxFileSize(VoiceNoteCapture.MAX_BYTES)
        r.setOutputFile(file.absolutePath)
        r.prepare()
        r.start()
        started = true
    }

    override fun finish() {
        val r = checkNotNull(media)
        check(started)
        // No asynchronous limit callback should mutate a draft after the explicit stop.
        r.setOnErrorListener(null)
        r.setOnInfoListener(null)
        try { r.stop() } finally {
            started = false
            // Keep the reference until release succeeds so discard can retry a failed release.
            r.release()
            media = null
        }
    }

    override fun discard() {
        val r = media
        media = null
        var released = true
        if (r != null) {
            runCatching { r.setOnErrorListener(null); r.setOnInfoListener(null) }
            if (started) runCatching { r.stop() }
            started = false
            released = runCatching { r.release() }.isSuccess
        }
        val deleted = !file.exists() || file.delete()
        check(released && deleted) { "Could not release or remove private voice note" }
    }

    companion object {
        private const val DIRECTORY = "secret-voice-notes"
        private const val PREFIX = "voice-note-"
        private const val SUFFIX = ".m4a"
        private fun makeFile(directory: File): File {
            check(directory.isDirectory || directory.mkdirs()) { "Could not create private voice-note directory" }
            return File.createTempFile(PREFIX, SUFFIX, directory)
        }
        /** Run only when no recorder is active, before the first session after process start. */
        fun clearStale(context: Context): Boolean {
            val directory = File(context.applicationContext.cacheDir, DIRECTORY)
            if (!directory.exists()) return true
            if (!directory.isDirectory) return false
            val files = directory.listFiles() ?: return false
            var ok = true
            files.filter { it.isFile && it.name.startsWith(PREFIX) && it.name.endsWith(SUFFIX) }.forEach {
                if (!it.delete()) ok = false
            }
            return ok
        }
    }
}

/** Once per process; never clear a draft owned by a live activity during recreation. */
internal object VoiceNoteCache {
    private var cleared: Boolean? = null
    @Synchronized fun ensureCleared(context: Context): Boolean {
        cleared?.let { return it }
        return AndroidVoiceNoteRecorder.clearStale(context).also { cleared = it }
    }
}
