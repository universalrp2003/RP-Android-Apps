package com.universalrp.rpastrology.engine

import java.io.File

/** Loads the desktop CMake output without changing the Android loader. */
internal object RpNativeLoader {
    @Volatile
    private var loaded = false

    @Synchronized
    fun loadSwissEph() {
        if (loaded) return
        val windows = System.getProperty("os.name").orEmpty().lowercase().contains("win")
        val fileName = if (windows) "swisseph_jni.dll" else "libswisseph.so"
        val libraryName = if (windows) "swisseph_jni" else "swisseph"

        val explicitDirectory = System.getProperty("rpastrology.native.dir")
        val composeResources = System.getProperty("compose.application.resources.dir")
        val bundled = explicitDirectory?.let { File(it, fileName) }?.takeIf { it.isFile }
            ?: composeResources?.let { File(File(it, "native"), fileName) }?.takeIf { it.isFile }
            ?: findBesideApplication(fileName)
        if (bundled != null) {
            System.load(bundled.absolutePath)
        } else {
            // Also supports a normal Gradle run with -Djava.library.path set.
            System.loadLibrary(libraryName)
        }
        loaded = true
    }

    /**
     * installDist puts the application jar and the native library in the same
     * lib directory. Looking beside the code source makes the portable bundle
     * work regardless of the directory from which its launcher is started.
     */
    private fun findBesideApplication(fileName: String): File? {
        val locations = mutableListOf<File>()
        val codeSource = RpNativeLoader::class.java.protectionDomain.codeSource?.location
        if (codeSource != null && codeSource.protocol == "file") {
            val source = runCatching { File(codeSource.toURI()) }.getOrNull()
            if (source != null) {
                val directory = if (source.isDirectory) source else source.parentFile
                if (directory != null) {
                    locations += directory
                    locations += File(directory, "lib")
                }
            }
        }
        locations += File(System.getProperty("user.dir"), "lib")
        return locations.asSequence()
            .map { File(it, fileName) }
            .firstOrNull { it.isFile }
    }
}
