#!/usr/bin/env bash
# The emulator part of the Animal Sounds candidate. Every line is kept in one file, so a failure
# can be read from the run's notes without downloading a log.
set -euo pipefail
exec > >(tee /tmp/animalvoice-native.log) 2>&1
set -x
PKG=com.universalrp.animalvoice.experimental
[[ "$(adb get-serialno)" == emulator-* ]]

echo "STEP 1: install the published 0.22, open it, and update it to the signed 0.23 without removing it"
adb uninstall "$PKG" || true
adb install /tmp/animalvoice-previous/Animal-Sounds-v0.22.apk
# Nobody is here to answer Android's question about the microphone; a question left open would
# stay on top of the app and the start after the update would only bring it forward.
adb shell pm grant "$PKG" android.permission.RECORD_AUDIO
adb shell am start -W -n "$PKG/com.universalrp.animalvoice.MainActivity"
sleep 5
adb shell pidof "$PKG"
# Whole answers are read first and searched afterwards: a search that stops early would break the pipe.
state() { adb shell dumpsys package "$PKG"; }
owner() { adb shell cmd package list packages -U "$PKG" | tr -d '\r' | sed -n "s/^package:$PKG uid:\([0-9]*\)$/\1/p"; }
old="$(state)"; grep -q "versionName=0.22" <<<"$old"
before="$(owner)"
adb shell am force-stop "$PKG"
adb shell input keyevent KEYCODE_HOME
sleep 2
adb install -r /tmp/animalvoice/Animal-Sounds-v0.23.apk
new="$(state)"; grep -q "versionName=0.23" <<<"$new"; grep -q "versionCode=23 " <<<"$new"
after="$(owner)"
test -n "$before" && test "$before" = "$after"
adb shell am start -W -S -n "$PKG/com.universalrp.animalvoice.MainActivity"
sleep 5
for attempt in 1 2 3 4 5 6; do adb shell pidof "$PKG" && break; sleep 5; done
adb shell pidof "$PKG"
adb shell am force-stop "$PKG"
adb uninstall "$PKG"

echo "STEP 2: the screens at twice the text size in both languages, the bundled model, and the update feed read from this device"
adb install "$(find animalvoice/app/build/outputs/apk/debug -maxdepth 1 -name '*.apk' -print -quit)"
adb install "$(find animalvoice/app/build/outputs/apk/androidTest/debug -maxdepth 1 -name '*.apk' -print -quit)"
# Large-text layout check: the identify controls and the Settings screen must stay reachable at 2x font scale.
adb shell settings put system font_scale 2.0
adb shell am instrument -w -r "$PKG.test/androidx.test.runner.AndroidJUnitRunner" | tee /tmp/animalvoice-tests.txt
grep -F 'OK (17 tests)' /tmp/animalvoice-tests.txt
! grep -Eq 'FAILURES!!!|INSTRUMENTATION_FAILED|Process crashed|shortMsg=' /tmp/animalvoice-tests.txt
echo "::notice title=Animal Sounds emulator tests::17 tests passed on Android 15; the published 0.22 was updated to 0.23 without removing it"
