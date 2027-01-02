package com.universalrp.rpastrology.desktop

import com.universalrp.rpastrology.engine.RpContext
import java.io.File

/** Process-wide JVM services shared by the window and the integration tests. */
class DesktopRuntime(
    cacheDirectory: File = defaultCacheDirectory()
) {
    val context: RpContext = RpContext(cacheDirectory)

    companion object {
        fun defaultCacheDirectory(): File =
            File(System.getProperty("java.io.tmpdir"), "rp-astrology-desktop").apply { mkdirs() }
    }
}
