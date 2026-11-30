package com.universalrp.tvguard

import android.os.storage.StorageManager
import com.universalrp.tvguard.hardware.StorageTruth
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class StorageTruthTest {
    @Test fun internalUuidAndUnmodifiedAndroidValues() {
        val result = StorageTruth.readInternal { uuid ->
            assertEquals(StorageManager.UUID_DEFAULT, uuid)
            2_600_000_000L to 15_000_000_000L
        }!!
        assertEquals(2_600_000_000L, result.availableBytes)
        assertEquals(15_000_000_000L, result.totalBytes)
        assertEquals(17, result.percentFree)
    }
    @Test fun rejectsErrorsAndInvalidReportsRatherThanGuessing() {
        assertNull(StorageTruth.readInternal { throw SecurityException() })
        assertNull(StorageTruth.readInternal { -1L to 100L })
        assertNull(StorageTruth.readInternal { 101L to 100L })
        assertNull(StorageTruth.readInternal { 0L to 0L })
        assertEquals(0, StorageTruth.readInternal { 0L to 100L }!!.percentFree)
    }
    @Test fun reportedLargeValueIsNeverScaledToCandidateDisk() {
        assertEquals(25_900_000_000L, StorageTruth.readInternal { 25_900_000_000L to 32_000_000_000L }!!.availableBytes)
    }
}
