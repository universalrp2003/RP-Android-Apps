# Tamil Keyboard R8 rules - deliberately narrow, same precedent as
# kurippu/app/proguard-rules.pro, voicenotes/proguard-rules.pro,
# launcher/proguard-rules.pro, announcer/proguard-rules.pro,
# podcast/proguard-rules.pro, tamilanstore/proguard-rules.pro,
# expensetracker/proguard-rules.pro, radio/proguard-rules.pro,
# equalizer/proguard-rules.pro, dailyvault/proguard-rules.pro,
# filemanager/app/proguard-rules.pro,
# weeklymoney/app/proguard-rules.pro, appdisabler/app/proguard-rules.pro,
# tvguard/app/proguard-rules.pro, smsguard/proguard-rules.pro,
# oorarivippu/proguard-rules.pro, vasanthi/proguard-rules.pro,
# cleaner/proguard-rules.pro, vocalremover/proguard-rules.pro,
# animalvoice/app/proguard-rules.pro,
# smartgallery/app/proguard-rules.pro, voiceengine/proguard-rules.pro
# and speechengine/proguard-rules.pro.
#
# This module has no runtime dependencies at all (JUnit and the
# AndroidX test runners are test-only), so there is no library glue
# for R8 to break. The InputMethodService, activities and the
# DrawingProvider are manifest-referenced and kept by AGP's generated
# manifest rules. Surveyed when minify was enabled: no reflection,
# resource-by-name lookup (getIdentifier), JNI, serialization or
# ServiceLoader surface in the Java sources. Add a rule only when a
# minified-release regression is proven; crash stack traces can be
# retraced with the mapping.txt that R8 emits next to the release APK.
# The tamil-keyboard candidate workflows assemble the release.
