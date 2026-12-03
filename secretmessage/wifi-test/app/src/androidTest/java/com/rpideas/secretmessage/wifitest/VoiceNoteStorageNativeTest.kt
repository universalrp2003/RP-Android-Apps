package com.rpideas.secretmessage.wifitest

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** Tests private-file lifecycle only; no microphone is opened and no audio is played. */
@RunWith(AndroidJUnit4::class)
class VoiceNoteStorageNativeTest {
    @Test fun privateDraftCleanupIsScopedAndIdempotent() {
        val app = InstrumentationRegistry.getInstrumentation().targetContext
        val directory = File(app.cacheDir, "secret-voice-notes")
        assertTrue(AndroidVoiceNoteRecorder.clearStale(app))
        val recorder = AndroidVoiceNoteRecorder(app) { throw AssertionError("No recorder was started") }
        val file = recorder.file
        val unrelated = File(directory, "unrelated.txt")
        try {
            assertEquals(directory.canonicalFile, file.parentFile?.canonicalFile)
            assertTrue(file.exists())
            unrelated.writeText("not a voice-note file")
            recorder.discard()
            recorder.discard()
            assertFalse(file.exists())
            val stale = File(directory, "voice-note-stale.m4a").apply { writeBytes(byteArrayOf(1, 2, 3)) }
            assertTrue(AndroidVoiceNoteRecorder.clearStale(app))
            assertFalse(stale.exists())
            assertTrue(unrelated.exists())
            assertTrue(AndroidVoiceNoteRecorder.clearStale(app))
        } finally {
            recorder.discard()
            unrelated.delete()
        }
    }
}
