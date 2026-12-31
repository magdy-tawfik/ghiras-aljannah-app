#!/usr/bin/env bash
set -eu
set -o pipefail
PKG=com.magdytawfik.ghiras
mkdir -p evidence
adb shell wm size 540x1120
adb shell wm density 280
adb shell settings put global window_animation_scale 0
adb shell settings put global transition_animation_scale 0
adb shell settings put global animator_duration_scale 0
adb shell pm grant "$PKG" android.permission.ACCESS_FINE_LOCATION || true
adb shell pm grant "$PKG" android.permission.ACCESS_COARSE_LOCATION || true
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell am start -W -n "$PKG/.MainActivity" | tee evidence/startup.txt
sleep 15
adb exec-out screencap -p > evidence/00-launch.png || true
adb shell dumpsys meminfo "$PKG" > evidence/meminfo-after-launch.txt || true
adb shell am force-stop "$PKG"
adb logcat -c || true
set +e
timeout 600 adb shell am instrument -w "$PKG.test/androidx.test.runner.AndroidJUnitRunner" | tee evidence/instrumentation.txt
TEST_RC=${PIPESTATUS[0]}
set -e
# INSTRUMENTATION_CODE is 0 even when the target process dies, so read the output too
if grep -qE 'FAILURES!!!|Process crashed|INSTRUMENTATION_FAILED|shortMsg=' evidence/instrumentation.txt; then
  TEST_RC=1
fi
adb logcat -d -b crash > evidence/logcat-crash.txt || true
adb logcat -d > evidence/logcat-full.txt || true
adb shell dumpsys meminfo "$PKG" > evidence/meminfo.txt || true
for f in $(adb shell run-as "$PKG" ls files/shots | tr -d '\r'); do
  adb exec-out run-as "$PKG" cat "files/shots/$f" > "evidence/$f"
done
adb logcat -d -s WebViewChromium:* chromium:* > evidence/logcat-webview.txt || true
adb logcat -d -s GhirasTest:* > evidence/test-steps.txt || true
adb logcat -d -s GhirasApp:* > evidence/app-load.txt || true
ls -l evidence
exit "$TEST_RC"
