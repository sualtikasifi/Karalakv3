#!/usr/bin/env bash
# Opens the debug-only XpOfferPreviewActivity (the double-XP question) in both of its steps and takes a screenshot of each.
# Run through .github/workflows/smoke-test.yml with script=xpofferpreview.sh.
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
for step in Ask Started; do
  adb shell am force-stop "$PKG"
  adb shell am start -W -n "$PKG/com.sualtikasifi.cizimhafiza.debug.XpOfferPreviewActivity" --es step "$step"
  sleep 4
  adb exec-out screencap -p > "$OUT/xp_offer_$step.png"
done
# Pressed states: hold a finger on each button and take a screenshot while it is down (1080 x 2400 screen).
press() { # name x y
  adb shell am force-stop "$PKG"
  adb shell am start -W -n "$PKG/com.sualtikasifi.cizimhafiza.debug.XpOfferPreviewActivity" --es step "$4"
  sleep 4
  adb shell input swipe "$2" "$3" "$2" "$3" 4000 &
  sleep 1.5
  adb exec-out screencap -p > "$OUT/xp_offer_pressed_$1.png"
  wait
}
press watch 540 1524 Ask
press skip 540 1703 Ask
press play 540 1524 Started
adb logcat -d | grep -E "FATAL|AndroidRuntime" | head -40 > "$OUT/crash.txt" || true
ls -la "$OUT"
