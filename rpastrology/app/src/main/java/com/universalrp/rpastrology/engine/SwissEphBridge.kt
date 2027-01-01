package com.universalrp.rpastrology.engine

import android.content.Context
import java.io.File

/**
 * Kotlin side of the vendored Swiss Ephemeris C library (libswisseph_jni).
 *
 * Swiss Ephemeris keeps global state (ephemeris path), so every native call
 * is serialized on this object. Callers always pass the tropical flags
 * ([SEFLG_SWIEPH] | [SEFLG_TRUEPOS] | [SEFLG_SPEED]) and apply the
 * ayanamsa in Kotlin — see [Ayanamsa].
 */
object SwissEphBridge {

    const val SE_SUN = 0
    const val SE_MOON = 1
    const val SE_MERCURY = 2
    const val SE_VENUS = 3
    const val SE_MARS = 4
    const val SE_JUPITER = 5
    const val SE_SATURN = 6
    const val SE_URANUS = 7
    const val SE_NEPTUNE = 8
    const val SE_PLUTO = 9
    const val SE_MEAN_NODE = 10
    const val SE_TRUE_NODE = 11
    // Earth sits outside the classic planet sequence in this vendored
    // numbering (swephexp.h:115) and is only ever asked for heliocentrically.
    const val SE_EARTH = 14

    const val SEFLG_SWIEPH = 2
    const val SEFLG_HELCTR = 8
    const val SEFLG_TRUEPOS = 16
    const val SEFLG_SPEED = 256

    const val SE_CALC_RISE = 1
    const val SE_CALC_SET = 2

    /** True geometric positions with speeds, against the DE431-based .se1 files. */
    const val FLAGS_TRUEPOS_SPEED = SEFLG_SWIEPH or SEFLG_TRUEPOS or SEFLG_SPEED

    /**
     * True heliocentric positions with speeds (swephexp.h:190 `SEFLG_HELCTR`
     * = 8 in this vendored build). Used only by the solar-system top view;
     * every chart/sky path keeps [FLAGS_TRUEPOS_SPEED] untouched.
     */
    const val FLAGS_HELCTR_SPEED =
        SEFLG_SWIEPH or SEFLG_TRUEPOS or SEFLG_SPEED or SEFLG_HELCTR

    @Volatile
    private var ephemerisReady = false

    init {
        System.loadLibrary("swisseph_jni")
    }

    /**
     * Extracts the bundled ephemeris data files into internal storage once
     * (the C library needs real files) and points Swiss Ephemeris at them.
     */
    @Synchronized
    fun ensureEphemerisFiles(context: Context): File {
        val dir = File(context.filesDir, "ephe")
        if (!ephemerisReady) {
            dir.mkdirs()
            val assetFiles = context.assets.list("ephe").orEmpty()
            for (name in assetFiles) {
                val outFile = File(dir, name)
                if (!outFile.exists() || outFile.length() == 0L) {
                    context.assets.open("ephe/$name").use { input ->
                        outFile.outputStream().use { output -> input.copyTo(output) }
                    }
                }
            }
            nativeSetEphePath(dir.absolutePath)
            ephemerisReady = true
        }
        return dir
    }

    @Synchronized
    fun julday(year: Int, month: Int, day: Int, hourUt: Double): Double =
        nativeJulday(year, month, day, hourUt)

    /** [longitude, latitude, distance, speedLon, speedLat, speedDist], tropical. */
    @Synchronized
    fun calcUt(jdUt: Double, planetId: Int, flags: Int): DoubleArray =
        nativeCalcUt(jdUt, planetId, flags)

    /**
     * House cusps for [houseSys] ('P' = Placidus). Returns 13 doubles:
     * index 0 = Ascendant, indices 1..12 = cusps 1..12, all tropical.
     */
    @Synchronized
    fun housesEx(jdUt: Double, flags: Int, lat: Double, lon: Double, houseSys: Char): DoubleArray =
        nativeHousesEx(jdUt, flags, lat, lon, houseSys.code)

    /** Julian Day (UT) of next sunrise/sunset at/after [jdUtStart]; -1 on failure. */
    @Synchronized
    fun riseTrans(jdUtStart: Double, lon: Double, lat: Double, rsmi: Int): Double =
        nativeRiseTrans(jdUtStart, lon, lat, rsmi)

    /** Sidereal time at Greenwich in hours. */
    @Synchronized
    fun sidtime(jdUt: Double): Double = nativeSidtime(jdUt)

    private external fun nativeSetEphePath(path: String)
    private external fun nativeJulday(year: Int, month: Int, day: Int, hourUt: Double): Double
    private external fun nativeCalcUt(jdUt: Double, planetId: Int, flags: Int): DoubleArray
    private external fun nativeHousesEx(
        jdUt: Double, flags: Int, lat: Double, lon: Double, houseSysChar: Int
    ): DoubleArray

    private external fun nativeRiseTrans(
        jdUtStart: Double, lon: Double, lat: Double, rsmi: Int
    ): Double

    private external fun nativeSidtime(jdUt: Double): Double
}
