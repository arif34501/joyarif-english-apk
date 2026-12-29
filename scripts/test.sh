#!/usr/bin/env bash
# Runs on the CI emulator, in airplane mode.
set -euxo pipefail
PKG=com.ariful.joyarif_english
adb shell cmd connectivity airplane-mode enable
test "$(adb shell settings get global airplane_mode_on | tr -d '\r')" = 1
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
run() {
  adb shell am instrument -w -e class "$PKG.AppTest#$1" "$PKG.test/androidx.test.runner.AndroidJUnitRunner" | tee "out/test-$1.txt"
  grep -q "^OK (1 test)" "out/test-$1.txt"
}
mkdir -p out/shots
trap 'adb pull /sdcard/Android/data/$PKG/files/shots/. out/shots/ || true; adb logcat -d > out/logcat.txt || true' EXIT
run write
adb shell am force-stop $PKG
run verify
adb pull /sdcard/Android/data/$PKG/files/shots/. out/shots/
# The release APK itself must install and start.
adb uninstall $PKG
adb install out/EnglishLearning.apk
adb shell am start -W -n $PKG/.MainActivity
sleep 8
adb shell pidof $PKG
adb exec-out screencap -p > out/shots/7-release-apk.png
