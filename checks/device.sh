#!/usr/bin/env bash
set -euo pipefail
package=com.flamex111.dotly
mkdir -p device-results
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb install -r -t app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell pm grant "$package" android.permission.POST_NOTIFICATIONS
adb shell appops set "$package" SYSTEM_ALERT_WINDOW allow
adb shell cmd notification allow_listener "$package/.DotlyNotificationListener"
adb shell input keyevent 82
adb logcat -c
# Record only the disposable CI emulator populated by IslandDeviceTest.
adb shell 'echo $$ >/data/local/tmp/dotly-recorder; exec screenrecord --size 576x1280 --bit-rate 2200000 --time-limit 145 /sdcard/demo.mp4' &
recorder=$!
adb shell am instrument -w "$package.test/androidx.test.runner.AndroidJUnitRunner" | tee device-results/result.txt
if kill -0 "$recorder" 2>/dev/null; then
  adb shell 'kill -2 "$(cat /data/local/tmp/dotly-recorder)"' || true
fi
wait "$recorder" || true
adb pull /sdcard/demo.mp4 device-results/ || true
adb pull "/sdcard/Android/data/$package/files/screens" device-results/ || true
adb logcat -d -s AndroidRuntime > device-results/errors.txt
grep -q 'OK (' device-results/result.txt
