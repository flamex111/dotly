#!/usr/bin/env bash
set -euo pipefail
package=com.flamex111.dotly
mkdir -p device-results
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb install -r -t app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell pm grant "$package" android.permission.POST_NOTIFICATIONS
adb shell appops set "$package" SYSTEM_ALERT_WINDOW allow
adb shell cmd notification allow_listener "$package/.DotlyNotificationListener"
adb shell wm size 864x1920
adb shell wm density 336
adb shell input keyevent 82
adb shell settings put global animator_duration_scale 1.0
adb logcat -c
# Collect frames as they are captured, even if the emulator exits early.
evidence() {
  adb pull -a "/sdcard/Android/data/$package/files/screens" device-results/ >/dev/null 2>&1 || true
}
adb logcat -s AndroidRuntime IslandCheck > device-results/errors.txt &
logs=$!
adb shell am instrument -w "$package.test/androidx.test.runner.AndroidJUnitRunner" >device-results/result.txt 2>&1 &
testpid=$!
while kill -0 "$testpid" 2>/dev/null; do
  sleep 12
  evidence
done
wait "$testpid" || true
kill "$logs" 2>/dev/null || true
cat device-results/result.txt
cat device-results/errors.txt
grep -q 'OK (' device-results/result.txt
# Keep the exact installed binary with its checks. Separate debug jobs may
# generate different Android debug signing keys.
cp app/build/outputs/apk/debug/app-debug.apk device-results/Dotly-0.7.0.apk
sha256sum device-results/Dotly-0.7.0.apk
