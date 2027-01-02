/*
 * RP Astrology - thin JNI bridge over the vendored Swiss Ephemeris C library.
 *
 * Everything here is tropical/geometric by default: the Kotlin side passes
 * the calculation flags (SEFLG_SWIEPH | SEFLG_TRUEPOS | SEFLG_SPEED) and
 * applies the sidereal ayanamsa itself, because the exact "KP New" ayanamsa
 * used by the reference charts is a fitted linear formula in Kotlin
 * (see engine/Ayanamsa.kt), not one of Swiss Ephemeris' built-in modes.
 *
 * Swiss Ephemeris keeps global state (ephemeris path, sidereal mode,
 * topocentric observer). The Kotlin bridge serializes every call, so this
 * file needs no locking of its own.
 */
#include <jni.h>
#include <stdint.h>
#include <string.h>
#if defined(ANDROID) || defined(__ANDROID__)
#include <android/log.h>
#endif
#include "swephexp.h"

JNIEXPORT void JNICALL
Java_com_universalrp_rpastrology_engine_SwissEphBridge_nativeSetEphePath(
        JNIEnv *env, jobject thiz, jstring path) {
    const char *cpath = (*env)->GetStringUTFChars(env, path, NULL);
    if (cpath != NULL) {
        swe_set_ephe_path((char *) cpath);
        (*env)->ReleaseStringUTFChars(env, path, cpath);
    }
}

JNIEXPORT jdouble JNICALL
Java_com_universalrp_rpastrology_engine_SwissEphBridge_nativeJulday(
        JNIEnv *env, jobject thiz, jint year, jint month, jint day, jdouble hourUt) {
    return swe_julday(year, month, day, hourUt, SE_GREG_CAL);
}

/* Returns [longitude, latitude, distance, speedLon, speedLat, speedDist],
 * or an all-zero array when the calculation fails. */
JNIEXPORT jdoubleArray JNICALL
Java_com_universalrp_rpastrology_engine_SwissEphBridge_nativeCalcUt(
        JNIEnv *env, jobject thiz, jdouble jdUt, jint planetId, jint flags) {
    double xx[6] = {0};
    char serr[256] = {0};
    int32_t iflgret = swe_calc_ut(jdUt, planetId, flags, xx, serr);
    jdoubleArray out = (*env)->NewDoubleArray(env, 6);
    if (iflgret >= 0 && out != NULL) {
        (*env)->SetDoubleArrayRegion(env, out, 0, 6, xx);
    }
    return out;
}

/* Returns 13 doubles: index 0 = Ascendant, indices 1..12 = house cusps 1..12. */
JNIEXPORT jdoubleArray JNICALL
Java_com_universalrp_rpastrology_engine_SwissEphBridge_nativeHousesEx(
        JNIEnv *env, jobject thiz, jdouble jdUt, jint flags,
        jdouble lat, jdouble lon, jint houseSysChar) {
    double cusps[13] = {0};
    double ascmc[10] = {0};
    swe_houses_ex(jdUt, flags, lat, lon, houseSysChar, cusps, ascmc);
    cusps[0] = ascmc[0];
    jdoubleArray out = (*env)->NewDoubleArray(env, 13);
    if (out != NULL) {
        (*env)->SetDoubleArrayRegion(env, out, 0, 13, cusps);
    }
    return out;
}

/* Julian Day (UT) of the next sunrise (rsmi = SE_CALC_RISE) or sunset
 * (rsmi = SE_CALC_SET) at/after jdUtStart; -1 on failure. */
JNIEXPORT jdouble JNICALL
Java_com_universalrp_rpastrology_engine_SwissEphBridge_nativeRiseTrans(
        JNIEnv *env, jobject thiz, jdouble jdUtStart, jdouble lon, jdouble lat, jint rsmi) {
    double geopos[3] = {lon, lat, 0.0};
    double tret = 0.0;
    char serr[256] = {0};
    int32_t rc = swe_rise_trans(jdUtStart, SE_SUN, NULL, SEFLG_SWIEPH, rsmi,
                                geopos, 0.0, 0.0, &tret, serr);
    return rc >= 0 ? tret : -1.0;
}

/* Sidereal time at Greenwich, in hours. */
JNIEXPORT jdouble JNICALL
Java_com_universalrp_rpastrology_engine_SwissEphBridge_nativeSidtime(
        JNIEnv *env, jobject thiz, jdouble jdUt) {
    return swe_sidtime(jdUt);
}
