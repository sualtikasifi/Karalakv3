#!/usr/bin/env bash
# Opens the debug-only ChestInfoPreviewActivity (the painted chest guide) in an emulator and takes a screenshot.
# Run through .github/workflows/smoke-test.yml with script=chestinfopreview.sh.
set -u

PKG=com.sualtikasifi.cizimhafiza
OUT=smoke-out
mkdir -p "$OUT"
APK=$(ls cizim-hafiza/app/build/outputs/apk/debug/*.apk | head -1)
adb wait-for-device
adb shell input keyevent 82 || true
adb shell settings put global hide_error_dialogs 1 || true
sleep 20
adb install -r -t "$APK"
adb shell am start -W -n "$PKG/com.sualtikasifi.cizimhafiza.debug.ChestInfoPreviewActivity"
sleep 8
adb exec-out screencap -p > "$OUT/chest_info.png"
# Pressed state: hold a finger on the "Got it" button and take a screenshot while it is down (1080 x 2400 screen).
adb shell input swipe 540 2015 540 2015 4000 &
sleep 1.5
adb exec-out screencap -p > "$OUT/chest_info_pressed.png"
wait
ls -la "$OUT"
