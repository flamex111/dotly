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
adb shell am instrument -w "$package.test/androidx.test.runner.AndroidJUnitRunner" | tee device-results/result.txt
adb pull "/sdcard/Android/data/$package/files/screens" device-results/ || true
adb logcat -d -s AndroidRuntime > device-results/errors.txt
grep -q 'OK (' device-results/result.txt
