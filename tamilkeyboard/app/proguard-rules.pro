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
#
# Exception proven 23 December 2026: the release candidate variant runs the
# full editor flow against this MINIFIED build with the DEBUG androidTest APK,
# whose code references R.id.* at runtime. R8 stripped the then-unreferenced
# R$id class from the release dex and the tests died with
# NoClassDefFoundError. Keep R so the test APK's references resolve against
# the release app (field values are read live, so resource shrinking stays
# consistent). Pinned by tools/tests/test_keyboard_ime_smoke.py.
-keep class com.universalrp.tamilkeyboard.R { *; }
-keep class com.universalrp.tamilkeyboard.R$* { *; }
# Same failure for the other app classes the lane's editor tests reference by
# name at runtime: R8 renames them in the release dex and the debug test APK
# then dies with NoClassDefFoundError (FittingKeyButton first, 23 December
# 2026). Manifest components (SetupActivity, AboutActivity, KeyboardService,
# DrawingProvider) keep their names via AGP's manifest rules and need no rule
# here. tools/tests/test_keyboard_ime_smoke.py computes this set from the
# androidTest sources and fails until every member is kept below.
-keep class com.universalrp.tamilkeyboard.FittingKeyButton { *; }
-keep class com.universalrp.tamilkeyboard.KeyLayoutPolicy { *; }
# Manifest rules keep component class names only; members are still renamed.
# The lane tests call KeyboardService.restricted(...) by name, so keep the
# members of any manifest class they reference beyond a class literal
# (computed from the test sources by test_keyboard_ime_smoke.py).
-keepclassmembers class com.universalrp.tamilkeyboard.KeyboardService { *; }
