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
# Known remaining issue (pre-existing since #420 enabled release
# minification; NOT caused by these rules): the signed-TV
# candidate's instrumentation run dies resolving an obfuscated
# class name (NoClassDefFoundError: Lw4/j;). Three variations were
# tried 2026-12-22 - keeping androidx.test/ui-test trees,
# -dontshrink, and the bundled-jar approach - and the failure was
# byte-identical every time, which points at the app-side R8
# output/mapping rather than anything in this file. Needs
# mapping-level diagnosis (which class w4.j is, and why the
# reference dangles) as separate work; do not add speculative
# keeps here. Tracked in docs/next-update-backlog.md.
#
# The app's own release never references the class (its candidate
# built clean since #420), so the rule lives here, not in
# proguard-rules.pro.

-dontwarn com.google.errorprone.annotations.**
