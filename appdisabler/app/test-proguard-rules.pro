# App Disabler androidTest R8 rules (releaseAndroidTest minification).
#
# One proven build-time need: androidx.test references error-prone's
# CanIgnoreReturnValue annotation, which is not bundled, and
# minifyReleaseAndroidTestWithR8 fails on it. Annotation types are
# not resolved at class-load time, so the -dontwarn changes no
# runtime behavior (same situation as the JP2 rule in
# filemanager/app/proguard-rules.pro). Bundling the real
# error_prone_annotations jar was tried and rejected: it drags in
# its own missing references (javax.lang.model.element.Modifier).
#
# Known issue update (diagnosed 2026-12-22, candidate run
# 51039217316): the signed-TV instrumentation died resolving Lw4/j;
# because the APP mapping renames kotlin.jvm.internal.Intrinsics to
# w4.j and AGP applies that mapping to this androidTest R8 run,
# rewriting test-code stdlib references to a name that exists in
# neither APK. The fix lives app-side (full -keep for kotlin.**,
# androidx.tracing.** and kotlinx.coroutines.** in
# proguard-rules.pro - keepnames alone still let test-only
# members shrink), not here; this
# file keeps
# its one proven
# build-time rule above. Tracked in docs/next-update-backlog.md;
# proven green on candidate run 51107280846.
#
# The app's own release never references the class (its candidate
# built clean since #420), so the rule lives here, not in
# proguard-rules.pro.

-dontwarn com.google.errorprone.annotations.**
