package com.rpideas.secretmessage.wifitest

import android.Manifest
import android.content.pm.PackageManager
import android.os.SystemClock
import androidx.core.content.ContextCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** Emulator microphone/encoder smoke only: does not establish audible sound or a two-phone transfer. */
@RunWith(AndroidJUnit4::class)
class VoiceNoteRecordingNativeTest {
    @Test fun recordsAndRemovesShortPrivateDraft() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        assertEquals(PackageManager.PERMISSION_GRANTED, ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO))
        lateinit var capture: VoiceNoteCapture
        capture = VoiceNoteCapture { id -> AndroidVoiceNoteRecorder(context) { capture.failed(id) } }
        try {
            assertNotNull(capture.start(SystemClock.elapsedRealtime(), true, true, true, false))
            Thread.sleep(1500)
            assertTrue("Could not finalize emulator AAC recording", capture.stop(SystemClock.elapsedRealtime()))
            val file = capture.draft()!!
            assertTrue(file.length() in 1..VoiceNoteCapture.MAX_BYTES)
            capture.cancel(); assertFalse(file.exists()); assertFalse(capture.cleanupFailed)
        } finally { capture.close() }
    }
}
