# App Disabler R8 rules - deliberately narrow, same precedent as
# kurippu/app/proguard-rules.pro, voicenotes/proguard-rules.pro,
# launcher/proguard-rules.pro, announcer/proguard-rules.pro,
# podcast/proguard-rules.pro, tamilanstore/proguard-rules.pro,
# expensetracker/proguard-rules.pro, radio/proguard-rules.pro,
# equalizer/proguard-rules.pro, dailyvault/proguard-rules.pro,
# filemanager/app/proguard-rules.pro and
# weeklymoney/app/proguard-rules.pro.
#
# Everything else needs no keeps: activities/services/providers
# (incl. ShizukuProvider) are manifest-referenced, AndroidX/Compose
# publish consumer rules, and there is no other reflection, JNI,
# serialization or ServiceLoader surface in the app sources.
#
# The one exception is the Shizuku shell path: DisableManager.runShell
# invokes Shizuku's hidden newProcess method BY NAME via
# getDeclaredMethod("newProcess", String[].class, String[].class,
# String.class). R8 cannot see that reflective reference, so without
# this rule it would shrink/rename the method and every shell command
# (i.e. the app's core disable/enable actions) would fail at runtime.

-keepclassmembers class rikka.shizuku.Shizuku {
    java.lang.Process newProcess(java.lang.String[], java.lang.String[], java.lang.String);
}

# The error-prone @CanIgnoreReturnValue reference comes only from
# androidx.test on the androidTest classpath; its -dontwarn lives
# in test-proguard-rules.pro (testProguardFiles), not here.
#
# The release androidTest inherits THIS mapping: AGP applies the app
# mapping (-applymapping) to the androidTest R8 run, so any class the
# app obfuscates is also renamed in test-code references. Kotlin
# stdlib classes ship under their real names in both APKs, so renaming
# them app-side makes test references dangle. Proven 2026-12-22
# (candidate run 51039217316): the app mapping renames
# kotlin.jvm.internal.Intrinsics to w4.j while the androidTest mapping
# has no Intrinsics row, and the signed-TV instrumentation died with
# "Failed resolution of: Lw4/j;" since #420 enabled minification.
# A full -keep (not -keepnames) is required on both axes:
# keepnames stops renaming but unused members still shrink
# app-side, and applymapping strips these trees from the test
# dex entirely, so every stdlib/tracing member that test or
# runner code references must exist, under its real name, in
# this dex. Proven in stages on 2026-12-22: class-only
# keepnames still renamed methods (run 51041303971 died with
# NoSuchMethodError Intrinsics.e); class+member keepnames then
# still shrunk test-only members (run 51090552193 died with
# NoSuchMethodError FilesKt.readText$default, used only by
# SignedUpdateTest). The retained stdlib size is the accepted
# cost of correctness for the release-androidTest build type.
-keep class kotlin.** { *; }

# Same divergence family, proven 2026-12-22 (candidate run
# 51087976984): AndroidJUnitRunner.onCreate resolves
# androidx.tracing.Trace, which the runner does not bundle - it
# comes from the target app. The candidate renamed Trace
# app-side, so the post-upgrade instrumentation process died
# with NoClassDefFoundError (Failed resolution of
# Landroidx/tracing/Trace;) before producing any output; the seed
# phase passed only because the public 0.5.1 app ships real
# names. Full keep, exactly as for kotlin.** above.
-keep class androidx.tracing.** { *; }

# Same family again, proven 2026-12-22 (candidate run
# 51093200691 attempt 2): with kotlin/tracing kept, both
# SignedUpdateTest probes pass and TvFocusTest starts, then
# dies with NoClassDefFoundError (Failed resolution of
# Lkotlinx/coroutines/JobKt;) - compose test code references
# coroutines classes the test dex expects the target to
# provide under real names. Full keep, as above.
-keep class kotlinx.coroutines.** { *; }

# Same family again, proven in stages on 2026-12-22:
# TvFocusTest died resolving
# androidx.compose.ui.platform.InfiniteAnimationPolicy
# (run 51097022390 - unused by app code, so R8 shrank it from
# the candidate while compose test code expects the target to
# provide it), then androidx.compose.runtime
# MonotonicFrameClock$DefaultImpls (run 51099559496). One full
# keep for androidx.compose.** ends the per-class tail; the
# compose AAR consumer rules already keep most public API, so
# the incremental retention is internal classes and members
# only test code references.
-keep class androidx.compose.** { *; }

# Same family, proven 2026-12-22 (candidate run 51102104785):
# TvFocusTest then died with NoSuchMethodError on
# mutableIntObjectMapOf() in obfuscated j.s (androidx.collection
# MutableIntObjectMapKt - applymapping rewrote the test
# reference to the candidate name, but the member itself had
# shrunk app-side). lifecycle and savedstate ride along:
# createAndroidComposeRule drives the activity through exactly
# those trees, and each proven-only addition costs a full
# candidate run to rediscover.
-keep class androidx.collection.** { *; }
-keep class androidx.lifecycle.** { *; }
-keep class androidx.savedstate.** { *; }

# Same family, proven 2026-12-22 (candidate run 51104668254):
# TvFocusTest then died resolving
# com.google.common.util.concurrent.ListenableFuture, the
# Guava interface the concurrent-futures bridge exposes to
# compose-test code. androidx.concurrent rides along as its
# direct companion tree.
-keep class com.google.common.util.concurrent.** { *; }
-keep class androidx.concurrent.** { *; }
