#!/usr/bin/env bash
# Opens the debug-only ViolationPreviewActivity (the one violation window: reason, penalty, drawings) in each state, top and scrolled.
# Run through .github/workflows/smoke-test.yml with script=violationpreview.sh.
set -u

PKG=com.sualtikasifi.cizimhafiza
ACT="$PKG/com.sualtikasifi.cizimhafiza.debug.ViolationPreviewActivity"
OUT=smoke-out
mkdir -p "$OUT"
APK=$(ls cizim-hafiza/app/build/outputs/apk/debug/*.apk | head -1)
adb wait-for-device
adb shell input keyevent 82 || true
adb shell settings put global hide_error_dialogs 1 || true
sleep 20
adb install -r -t "$APK"
adb shell "run-as $PKG rm -f shared_prefs/title_nudge.xml" || true
for state in report warn locked ban name daily; do
  adb shell am force-stop "$PKG"
  adb logcat -c
  adb shell am start -W -n "$ACT" --es state "$state"
  sleep 4
  adb exec-out screencap -p > "$OUT/${state}_1.png"
  adb shell input swipe 540 1700 540 700 400; sleep 2
  adb exec-out screencap -p > "$OUT/${state}_2.png"
  adb shell input swipe 540 1700 540 700 400; sleep 2
  adb exec-out screencap -p > "$OUT/${state}_3.png"
  adb logcat -d | grep -E "FATAL EXCEPTION" -A14 > "$OUT/crash_$state.txt" || true
done
ls -la "$OUT"
