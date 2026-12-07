#!/usr/bin/env bash
# Opens the debug-only StakeOfferPreviewActivity (gold-duel offer window), at rest and with each pill pressed.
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
adb shell am force-stop "$PKG"
adb shell am start -W -n "$PKG/com.sualtikasifi.cizimhafiza.debug.StakeOfferPreviewActivity"
sleep 4
adb exec-out screencap -p > "$OUT/stake_offer_rest.png"
SIZE=$(adb shell wm size | grep -oE '[0-9]+x[0-9]+' | tail -1); W=${SIZE%x*}; H=${SIZE#*x}
# the pills sit at about 77% of the window's height; the window is centred
Y=$((H*50/100 + H*5/100)); 
for side in left right; do
  if [ $side = left ]; then X=$((W*30/100)); else X=$((W*68/100)); fi
  adb shell input swipe $X $Y $X $Y 1800 &
  sleep 1.2
  adb exec-out screencap -p > "$OUT/stake_offer_pressed_$side.png"
  wait
done
adb logcat -d | grep -E "FATAL|AndroidRuntime" | head -40 > "$OUT/crash.txt" || true
ls -la "$OUT"
