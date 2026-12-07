package com.rpideas.secretmessage.wifitest

import android.content.ActivityNotFoundException
import android.content.ContentValues
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

/** Synthetic document-provider I/O and two local workers; not an Internet or audible test. */
@RunWith(AndroidJUnit4::class)
class AttachmentUiNativeTest {
    @Test fun opensGenericPdfWithReadOnlyFileGrantAndHandlesLaunchFailures() {
        val app = InstrumentationRegistry.getInstrumentation().targetContext
        val dir = java.io.File(app.cacheDir, "secret-view-attachments").apply { mkdirs() }
        val file = java.io.File(dir, "viewer-test.pdf").apply { writeText("example") }
        var launched: Intent? = null
        var failure: RuntimeException? = null
        val context = object : ContextWrapper(app) {
            override fun startActivity(intent: Intent) {
                failure?.let { throw it }
                launched = intent
            }
        }
        try {
            assertEquals(MediaOpener.Result.Opened, MediaOpener.open(context, file, "${app.packageName}.files", "application/octet-stream"))
            val intent = launched!!
            assertEquals(Intent.ACTION_VIEW, intent.action)
            assertEquals("application/pdf", intent.type)
            assertEquals("content", intent.data!!.scheme)
            assertEquals(intent.data, intent.clipData!!.getItemAt(0).uri)
            assertTrue(intent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
            assertEquals(0, intent.flags and Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            failure = ActivityNotFoundException()
            assertEquals(MediaOpener.Result.NoViewer, MediaOpener.open(context, file, "${app.packageName}.files"))
            failure = SecurityException()
            assertTrue(MediaOpener.open(context, file, "${app.packageName}.files") is MediaOpener.Result.Unavailable)
        } finally { file.delete() }
    }

    @Test fun syntheticVoiceOfferRequiresConsentAndVerifiedCompletion() = runBlocking {
        val app = InstrumentationRegistry.getInstrumentation().targetContext
        val draft = AndroidVoiceNoteRecorder(app) { error("Recorder not started") }
        val bytes = ByteArray(AttachmentReceiveGuard.MAX_CHUNK + 20) { (it * 7).toByte() }
        val queue = LinkedBlockingQueue<Pair<Int, String>>()
        val a = VerifiedAttachmentChannel { text -> queue.offer(0 to text) }
        val b = VerifiedAttachmentChannel { text -> queue.offer(1 to text) }
        val ha = a.openVerified("bbbbbbbbbbbbbbbb " + "b".repeat(64))!!
        val hb = b.openVerified("aaaaaaaaaaaaaaaa " + "a".repeat(64))!!
        var sender: AttachmentUiController? = null
        var receiver: AttachmentUiController? = null
        try {
            draft.file.writeBytes(bytes)
            val sending = AttachmentUiController(app, a, ha).also { sender = it }
            val receiving = AttachmentUiController(app, b, hb).also { receiver = it }
            assertTrue(sending.sendVoice(draft.file) {})
            val offer = queue.poll(8, TimeUnit.SECONDS) ?: error("Offer not sent")
            val frame = AttachmentSignalCodec.decode(offer.second) as AttachmentSignalCodec.Frame.Offer
            assertTrue(frame.voice); assertEquals("audio/mp4", frame.mime)
            assertTrue(b.receive(offer.second))
            withTimeout(8_000) { receiving.worker.state.first { it.phase == AttachmentTransferEngine.Phase.OFFER_RECEIVED } }
            assertNull(receiving.playableVoice())
            assertNull(queue.poll(200, TimeUnit.MILLISECONDS)) // no payload before recipient acceptance
            assertTrue(receiving.accept())
            var count = 0
            while (true) {
                val item = queue.poll(8, TimeUnit.SECONDS) ?: error("Transfer stalled")
                if (item.first == 0) assertTrue(b.receive(item.second)) else assertTrue(a.receive(item.second))
                assertTrue(++count <= 12)
                val current = AttachmentSignalCodec.decode(item.second)
                if (item.first == 1 && current is AttachmentSignalCodec.Frame.Control &&
                    current.kind == AttachmentSignalCodec.ControlKind.RECEIVED) break
            }
            withTimeout(8_000) { receiving.worker.state.first { it.phase == AttachmentTransferEngine.Phase.COMPLETE } }
            assertArrayEquals(bytes, receiving.playableVoice()!!.readBytes())
            assertNull("Voice messages are not automatically exported", receiving.lastDownload)
        } finally {
            sender?.close(); receiver?.close(); a.close(); b.close(); draft.discard()
        }
    }

    @Test fun failedDownloadKeepsVerifiedPrivateFileForManualSave() = runBlocking {
        assumeTrue(Build.VERSION.SDK_INT >= 29)
        val app = InstrumentationRegistry.getInstrumentation().targetContext
        val resolver = app.contentResolver
        val source = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, "secret-auto-fail-source.bin")
            put(MediaStore.Downloads.MIME_TYPE, "application/octet-stream")
            put(MediaStore.Downloads.RELATIVE_PATH, "Download")
        })!!
        val target = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, "secret-auto-fail-manual.bin")
            put(MediaStore.Downloads.MIME_TYPE, "application/octet-stream")
            put(MediaStore.Downloads.RELATIVE_PATH, "Download")
        })!!
        val bytes = byteArrayOf(6, 3, 2, 9)
        val queue = LinkedBlockingQueue<Pair<Int, String>>()
        val a = VerifiedAttachmentChannel { text -> queue.offer(0 to text) }
        val b = VerifiedAttachmentChannel { text -> queue.offer(1 to text) }
        val ha = a.openVerified("bbbbbbbbbbbbbbbb " + "b".repeat(64))!!
        val hb = b.openVerified("aaaaaaaaaaaaaaaa " + "a".repeat(64))!!
        var sender: AttachmentUiController? = null
        var receiver: AttachmentUiController? = null
        try {
            resolver.openOutputStream(source)!!.use { it.write(bytes) }
            val sending = AttachmentUiController(app, a, ha).also { sender = it }
            val receiving = AttachmentUiController(app, b, hb, saveDownload = { _, _, _ -> error("storage full") }).also { receiver = it }
            assertTrue(sending.send(source))
            assertTrue(b.receive(queue.poll(8, TimeUnit.SECONDS)!!.second))
            withTimeout(8_000) { receiving.worker.state.first { it.phase == AttachmentTransferEngine.Phase.OFFER_RECEIVED } }
            assertTrue(receiving.accept())
            var count = 0
            while (true) {
                val item = queue.poll(8, TimeUnit.SECONDS) ?: error("Transfer stalled")
                if (item.first == 0) assertTrue(b.receive(item.second)) else assertTrue(a.receive(item.second))
                assertTrue(++count <= 12)
                val frame = AttachmentSignalCodec.decode(item.second)
                if (item.first == 1 && frame is AttachmentSignalCodec.Frame.Control && frame.kind == AttachmentSignalCodec.ControlKind.RECEIVED) break
            }
            withTimeout(8_000) { receiving.worker.state.first { it.phase == AttachmentTransferEngine.Phase.COMPLETE } }
            // Accepting no longer touches storage outside the app, so a broken download target can
            // no longer fail the transfer. That is the 1.2.0 rule and it is a real improvement: a
            // received file must not depend on Downloads being writable.
            assertNull(receiving.worker.issue.value)
            assertNull(receiving.lastDownload)
            assertTrue(receiving.canSave())
            // A save to a destination that cannot be opened must fail cleanly and keep the copy, so
            // the person can retry. This is what the old saveDownload-fails injection was testing;
            // the failure is now exercised where saving actually happens.
            // save() posts the work and reports whether it was queued, so the outcome is read from
            // the issue channel rather than from the return value.
            val badTarget = Uri.parse("content://com.rpideas.nonexistent.provider/nowhere")
            assertTrue(receiving.save(badTarget))
            withTimeout(8_000) { receiving.worker.issue.first { it == "Could not save the file." } }
            assertTrue("a failed save must not lose the received file", receiving.canSave())
            assertTrue(receiving.save(target))
            withTimeout(8_000) { receiving.worker.issue.first { it == "File saved." } }
            assertArrayEquals(bytes, resolver.openInputStream(target)!!.use { it.readBytes() })
        } finally {
            sender?.close(); receiver?.close(); a.close(); b.close()
            resolver.delete(source, null, null); resolver.delete(target, null, null)
        }
    }

    @Test fun selectedDocumentTransfersOnlyAfterConsentAndSavesToChosenUri() = runBlocking {
        assumeTrue(Build.VERSION.SDK_INT >= 29)
        val app = InstrumentationRegistry.getInstrumentation().targetContext
        val resolver = app.contentResolver
        fun create(name: String) = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, name)
            put(MediaStore.Downloads.MIME_TYPE, "application/octet-stream")
            put(MediaStore.Downloads.RELATIVE_PATH, "Download")
        })!!
        val source = create("secret-synthetic-source.bin")
        val destination = create("secret-synthetic-saved.bin")
        val bytes = ByteArray(AttachmentReceiveGuard.MAX_CHUNK + 83) { it.toByte() }
        val queue = LinkedBlockingQueue<Pair<Int, String>>()
        val a = VerifiedAttachmentChannel { text -> queue.offer(0 to text) }
        val b = VerifiedAttachmentChannel { text -> queue.offer(1 to text) }
        val handleA = a.openVerified("bbbbbbbbbbbbbbbb " + "b".repeat(64))!!
        val handleB = b.openVerified("aaaaaaaaaaaaaaaa " + "a".repeat(64))!!
        var sender: AttachmentUiController? = null
        var receiver: AttachmentUiController? = null
        try {
            resolver.openOutputStream(source)!!.use { it.write(bytes) }
            val sending = AttachmentUiController(app, a, handleA).also { sender = it }
            val receiving = AttachmentUiController(app, b, handleB).also { receiver = it }
            assertTrue(sending.send(source))
            val initial = queue.poll(8, TimeUnit.SECONDS) ?: throw AssertionError("Offer not sent")
            assertEquals(0, initial.first); assertTrue(b.receive(initial.second))
            withTimeout(8_000) { receiving.worker.state.first { it.phase == AttachmentTransferEngine.Phase.OFFER_RECEIVED } }
            assertNull(receiving.lastDownload) // nothing exported before explicit acceptance
            assertTrue(receiving.accept())
            var count = 0
            while (true) {
                val item = queue.poll(8, TimeUnit.SECONDS) ?: throw AssertionError("Transfer stalled")
                if (item.first == 0) assertTrue(b.receive(item.second)) else assertTrue(a.receive(item.second))
                assertTrue(++count <= 12)
                val frame = AttachmentSignalCodec.decode(item.second)
                if (item.first == 1 && frame is AttachmentSignalCodec.Frame.Control &&
                    frame.kind == AttachmentSignalCodec.ControlKind.RECEIVED) break
            }
            withTimeout(8_000) { sending.worker.state.first { it.phase == AttachmentTransferEngine.Phase.COMPLETE } }
            withTimeout(8_000) { receiving.worker.state.first { it.phase == AttachmentTransferEngine.Phase.COMPLETE } }
            // 1.2.0 rule: accepting a file receives it into encrypted storage and stops there.
            // Nothing reaches Downloads until the person explicitly saves it, so lastDownload must
            // still be null here. The earlier version of this test asserted the opposite and was
            // checking for automatic export that no longer exists.
            assertNull(receiving.lastDownload)
            assertTrue("a received file must be savable", receiving.canSave())
            assertTrue(receiving.save(destination))
            withTimeout(8_000) { receiving.worker.issue.first { it == "File saved." } }
            assertNotEquals(source, destination)
            assertArrayEquals(bytes, resolver.openInputStream(destination)!!.use { it.readBytes() })
            // Only an explicit save lands in Download/, and it is not left pending.
            resolver.query(destination, arrayOf(MediaStore.Downloads.RELATIVE_PATH, MediaStore.Downloads.IS_PENDING), null, null, null)!!.use {
                assertTrue(it.moveToFirst()); assertEquals("Download/", it.getString(0)); assertEquals(0, it.getInt(1))
            }
            // The duplicate source name must not have been overwritten.
            assertArrayEquals(bytes, resolver.openInputStream(source)!!.use { it.readBytes() })
        } finally {
            sender?.close(); receiver?.close(); a.close(); b.close()
            receiver?.lastDownload?.let { resolver.delete(it, null, null) }
            resolver.delete(source, null, null); resolver.delete(destination, null, null)
        }
    }
}
