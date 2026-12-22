# App Disabler androidTest R8 rules (releaseAndroidTest minification).
#
# androidx.test (androidTest classpath only) references error-prone's
# CanIgnoreReturnValue annotation, which is not bundled.
# :appdisabler:minifyReleaseAndroidTestWithR8 fails without this.
# Annotation types are not resolved at class-load time, so the
# -dontwarn changes no runtime behavior (same situation as the JP2
# rule in filemanager/app/proguard-rules.pro). The app's own release
# does not reference the class - its candidate built clean before
# this file existed #420 - so the rule lives here, not in
# proguard-rules.pro.

-dontwarn com.google.errorprone.annotations.**
