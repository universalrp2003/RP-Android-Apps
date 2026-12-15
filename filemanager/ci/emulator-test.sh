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

echo "STEP 4: install the signed release file fresh and open it"
adb uninstall "$PKG" || true
adb install /tmp/filemanager/Smart-File-Manager-v0.5.apk
adb shell am start -W -n "$PKG/.MainActivity"
sleep 5
adb shell pidof "$PKG"
echo "STEP 5: finished"
