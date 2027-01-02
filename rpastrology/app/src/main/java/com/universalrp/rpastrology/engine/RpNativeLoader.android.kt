package com.universalrp.rpastrology.engine

/** Android keeps the original NDK library name and APK packaging unchanged. */
internal object RpNativeLoader {
    fun loadSwissEph() {
        System.loadLibrary("swisseph_jni")
    }
}
