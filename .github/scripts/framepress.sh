#!/usr/bin/env bash
# The vine-and-parchment window (Runes welcome text): at rest and with a finger held on its button (the face sinks).
# Run through smoke-test.yml with script=framepress.sh.
set -u
PKG=com.sualtikasifi.cizimhafiza
ACT="$PKG/com.sualtikasifi.cizimhafiza.debug.FrameDialogPreviewActivity"
OUT=smoke-out
mkdir -p "$OUT"
APK=$(ls cizim-hafiza/app/build/outputs/apk/debug/*.apk | head -1)
adb wait-for-device
adb shell input keyevent 82 || true
adb shell settings put global hide_error_dialogs 1 || true
sleep 20
adb install -r -t "$APK"
adb shell cmd locale set-app-locales "$PKG" --locales tr-TR || true
adb shell am force-stop "$PKG"
adb shell am start -W -n "$ACT"
sleep 7
adb exec-out screencap -p > "$OUT/frame_rest.png"
# the button: 540 across, ~78% down the 1080 x 2400 screen (the window is 1017 px wide, centred)
adb shell input swipe 540 1883 540 1883 3500 &
sleep 1.2
adb exec-out screencap -p > "$OUT/frame_pressed.png"
wait
adb logcat -d | grep -E "FATAL|AndroidRuntime" | head -40 > "$OUT/crash.txt" || true
ls -la "$OUT"
