#!/usr/bin/env bash
# The guessing screen at rest (nothing typed, so the send button and the used-up joker tiles are veiled): checks the veil lies on each painted button edge to edge.
set -u
PKG=com.sualtikasifi.cizimhafiza
ACT="$PKG/com.sualtikasifi.cizimhafiza.debug.ChestPreviewActivity"
OUT=smoke-out
mkdir -p "$OUT"
APK=$(ls cizim-hafiza/app/build/outputs/apk/debug/*.apk | head -1)
adb wait-for-device
adb shell input keyevent 82 || true
adb shell settings put global hide_error_dialogs 1 || true
sleep 20
adb install -r -t "$APK"
# no soft keyboard: the answer field would ask for one and cover the screen
for ime in $(adb shell ime list -s | tr -d '\r'); do adb shell ime disable "$ime" >/dev/null 2>&1; done
adb shell cmd locale set-app-locales "$PKG" --locales tr-TR || true
adb shell am force-stop "$PKG"
adb shell am start -W -n "$ACT" --es tier silver --es state guess
sleep 7
adb exec-out screencap -p > "$OUT/guess_veil.png"
adb logcat -d | grep -E "FATAL|AndroidRuntime" | head -40 > "$OUT/crash.txt" || true
ls -la "$OUT"
