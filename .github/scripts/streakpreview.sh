#!/usr/bin/env bash
# The streak-rescue window (debug-only StreakRescuePreviewActivity): at rest and with a finger held on each button. Run through smoke-test.yml with script=streakpreview.sh.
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
adb shell cmd locale set-app-locales "$PKG" --locales tr-TR || true
shot() { adb exec-out screencap -p > "$OUT/streak_$1.png"; }
adb shell am start -W -n "$PKG/com.sualtikasifi.cizimhafiza.debug.StreakRescuePreviewActivity" --ei days 1
sleep 4
shot rest
# 1080x2400: the card is about 440dp wide and centred; probe the ad and dismiss buttons with a held finger
for pt in "ad 540 1500" "dismiss 540 1672"; do
  set -- $pt
  adb shell input swipe "$2" "$3" "$2" "$3" 2500 &
  sleep 0.9
  shot "pressed_$1"
  wait
  sleep 1
done
adb logcat -d | grep -E "FATAL|AndroidRuntime" | head -40 > "$OUT/crash.txt" || true
ls -la "$OUT"
