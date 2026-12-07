#!/usr/bin/env bash
# The login-streak window after a missed day (debug-only LoginMissedPreviewActivity): at rest and with a finger held on each button.
# Run through .github/workflows/smoke-test.yml with script=loginmissed.sh.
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
start() { adb shell am force-stop "$PKG"; adb shell am start -W -n "$PKG/com.sualtikasifi.cizimhafiza.debug.LoginMissedPreviewActivity"; sleep 4; }
start
adb exec-out screencap -p > "$OUT/login_missed_rest.png"
# 1080x2400: probe the two buttons with a held finger
for pt in "ad 330 1700" "restart 760 1700"; do
  set -- $pt
  start
  adb shell input swipe "$2" "$3" "$2" "$3" 2500 &
  sleep 0.9
  adb exec-out screencap -p > "$OUT/login_missed_pressed_$1.png"
  wait
done
adb logcat -d | grep -E "FATAL|AndroidRuntime" | head -40 > "$OUT/crash.txt" || true
ls -la "$OUT"
