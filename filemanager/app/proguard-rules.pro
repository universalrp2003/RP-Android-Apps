# Smart File Manager R8 rules - deliberately narrow, same precedent as
# kurippu/app/proguard-rules.pro, voicenotes/proguard-rules.pro,
# launcher/proguard-rules.pro, announcer/proguard-rules.pro,
# podcast/proguard-rules.pro, tamilanstore/proguard-rules.pro,
# expensetracker/proguard-rules.pro, radio/proguard-rules.pro,
# equalizer/proguard-rules.pro and dailyvault/proguard-rules.pro.
#
# Everything else needs no keeps: activities/services are
# manifest-referenced; AndroidX/Compose/Biometric publish consumer
# rules; Commons Compress, zip4j and XZ are used through direct class
# references only (verified by grep: no ServiceLoader/factory
# discovery); :shared is plain Kotlin with no reflection, JNI,
# serialization or ServiceLoader surface.
#
# The one exception is PDFBox-Android: it resolves font factories
# reflectively (its README carries ProGuard guidance for exactly this),
# so its classes stay unobfuscated. This widens the APK slightly -
# correctness of PDF reading wins over a few hundred KB here.

-keep class com.tom_roush.pdfbox.** { *; }
-keep class org.apache.pdfbox.** { *; }

# PDFBox's JPXFilter optionally uses Gemalto's JPEG2000 decoder, which
# is not bundled (the unminified APK has the same gap; only PDFs with
# JPEG2000 images would exercise it). Silence R8's missing-class error
# for the optional dependency - the pdfbox-android documented rule.
-dontwarn com.gemalto.jp2.**
