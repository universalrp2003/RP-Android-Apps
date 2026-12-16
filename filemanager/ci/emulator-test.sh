#!/usr/bin/env bash
# Runs inside the emulator step of .github/workflows/filemanager-candidate.yml.
# Every line of output also goes to one log, so a failed run can say which part failed.
set -euo pipefail
exec > >(tee -a /tmp/filemanager-native.log) 2>&1
PKG=com.universalrp.smartfiles

echo "STEP 1: install the debug build"
adb install -r filemanager/app/build/outputs/apk/debug/filemanager-debug.apk

# A person switches this on in Android's settings page; a test cannot tap there.
echo "STEP 2: give all files access"
adb shell appops set --uid "$PKG" MANAGE_EXTERNAL_STORAGE allow

echo "STEP 3: run the tests on the emulator"
gradle :filemanager:connectedDebugAndroidTest --no-daemon --stacktrace --max-workers=2

echo "STEP 4: install the published 0.9, open it, and update it to the signed 0.10 without removing it"
adb uninstall "$PKG" || true
adb install /tmp/filemanager-previous/Smart-File-Manager-v0.9.apk
adb shell appops set --uid "$PKG" MANAGE_EXTERNAL_STORAGE allow
# A person answers Android's question about notifications at the first start; nobody is here to
# answer it. Left open, the question stays on top of the app's task, and the start after the
# update only brings that question forward without starting the app (runs 49526176824, 49528158522).
adb shell pm grant "$PKG" android.permission.POST_NOTIFICATIONS
adb shell am start -W -n "$PKG/.MainActivity"
sleep 5
adb shell pidof "$PKG"
# Whole answers are read first and searched afterwards: a search that stops early would break the pipe.
state() { adb shell dumpsys package "$PKG"; }
owner() { adb shell cmd package list packages -U "$PKG" | tr -d '\r' | sed -n "s/^package:$PKG uid:\([0-9]*\)$/\1/p"; }
old="$(state)"; grep -q "versionName=0.9" <<<"$old"
before="$(owner)"
adb shell am force-stop "$PKG"
adb shell input keyevent KEYCODE_HOME
sleep 2
adb install -r /tmp/filemanager/Smart-File-Manager-v0.10.apk
new="$(state)"; grep -q "versionName=0.10" <<<"$new"
after="$(owner)"
test -n "$before" && test "$before" = "$after"
# All files access given to 0.9 is still there after the update.
access="$(adb shell appops get "$PKG" MANAGE_EXTERNAL_STORAGE)"; grep -q "allow" <<<"$access"
adb shell am start -W -S -n "$PKG/.MainActivity"
sleep 5
for attempt in 1 2 3 4 5 6; do adb shell pidof "$PKG" && break; sleep 5; done
adb shell pidof "$PKG"
# The app that is open is the new one, not a screen of Android.
top="$(adb shell dumpsys activity activities)"; grep -q "$PKG/.MainActivity" <<<"$top"
echo "STEP 5: finished"
