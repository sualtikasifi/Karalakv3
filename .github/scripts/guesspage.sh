#!/usr/bin/env bash
# The drawing screen on the new scene picture: at rest, and each painted button held down.
set -u
PKG=com.sualtikasifi.cizimhafiza
OUT=smoke-out
mkdir -p "$OUT"
APK=$(ls cizim-hafiza/app/build/outputs/apk/debug/*.apk | head -1)
adb wait-for-device
adb shell input keyevent 82 || true
adb install -r -t "$APK"
adb shell cmd locale set-app-locales "$PKG" --locales tr >/dev/null 2>&1 || true
adb shell am force-stop "$PKG"
adb shell am start -W -n "$PKG/com.sualtikasifi.cizimhafiza.debug.ChestPreviewActivity" --es tier silver --es state guess
sleep 7
# the slow emulator may show "Pixel Launcher isn't responding": Wait
for i in 1 2 3; do adb shell input tap 322 1360; sleep 1; done
adb exec-out screencap -p > "$OUT/guess_rest.png"
hold() { # name x y
  adb shell input swipe $2 $3 $2 $3 2500 &
  sleep 1
  adb exec-out screencap -p > "$OUT/guess_$1.png"
  wait
}
hold tile 411 1303
hold send 883 1079
hold back 100 330
ls -la "$OUT"
