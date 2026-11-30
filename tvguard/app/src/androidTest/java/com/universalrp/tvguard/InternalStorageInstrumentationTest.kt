package com.universalrp.tvguard

import android.app.usage.StorageStatsManager
import android.content.Context
import android.os.storage.StorageManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.universalrp.tvguard.hardware.StorageTruth
import com.universalrp.tvguard.overlay.OverlaySampler
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** Exercises the actual Android TV platform service, not an OEM Settings comparison. */
@RunWith(AndroidJUnit4::class)
class InternalStorageInstrumentationTest {
    @Test fun builtInVolumeReportedAndClearlyLabelled() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val stats = context.getSystemService(StorageStatsManager::class.java)
        val before = stats.getFreeBytes(StorageManager.UUID_DEFAULT)
        val reading = StorageTruth.internalAvailable(context)
        val after = stats.getFreeBytes(StorageManager.UUID_DEFAULT)
        assertNotNull(reading)
        // Other emulator processes can write between samples.
        assertTrue(kotlin.math.abs(reading!!.availableBytes - before) < 128L * 1024 * 1024)
        assertTrue(kotlin.math.abs(reading.availableBytes - after) < 128L * 1024 * 1024)
        assertTrue(reading.totalBytes > 0)
        val metric = OverlaySampler.storage(context)
        assertTrue(metric.available)
        assertEquals(metric.value, context.getString(R.string.overlay_internal_available, metric.value))
        assertTrue("available storage must start with a number", metric.value.first().isDigit())
        assertFalse(metric.value.contains(":"))
    }
}
