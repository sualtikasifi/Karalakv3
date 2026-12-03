#!/usr/bin/env bash
# Opens the debug-only WordSignPreviewActivity (the drawing screen's word sign) with a two-line phrase, a word with tails and a short one.
# Run through .github/workflows/smoke-test.yml with script=wordsignpreview.sh.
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
i=0
for w in 'Salyangoz\nkabuğu' 'Papağan' 'Kedi' 'Yağmur\nbulutu' 'Dağ evi'; do
  i=$((i+1))
  adb shell am force-stop "$PKG"
  adb shell am start -W -n "$PKG/com.sualtikasifi.cizimhafiza.debug.WordSignPreviewActivity" --es word "$w"
  sleep 3
  adb exec-out screencap -p > "$OUT/sign_$i.png"
done
adb logcat -d | grep -E "FATAL|AndroidRuntime" | head -40 > "$OUT/crash.txt" || true
ls -la "$OUT"
