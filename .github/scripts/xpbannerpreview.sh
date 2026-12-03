#!/usr/bin/env bash
# Opens the debug-only XpBannerPreviewActivity (the home event banner) with the kinds of events a panel can start, and screenshots each.
# Run through .github/workflows/smoke-test.yml with script=xpbannerpreview.sh.
set -u

PKG=com.sualtikasifi.cizimhafiza
ACT="$PKG/com.sualtikasifi.cizimhafiza.debug.XpBannerPreviewActivity"
OUT=smoke-out
mkdir -p "$OUT"
APK=$(ls cizim-hafiza/app/build/outputs/apk/debug/*.apk | head -1)
adb wait-for-device
adb shell input keyevent 82 || true
adb shell settings put global hide_error_dialogs 1 || true
sleep 20
adb install -r -t "$APK"
case_() { # name mult minutes label
  adb shell am force-stop "$PKG"
  if [ -n "${4+x}" ]; then adb shell am start -W -n "$ACT" --es mult "$2" --es minutes "$3" --es label "$4"
  else adb shell am start -W -n "$ACT" --es mult "$2" --es minutes "$3"; fi
  sleep 2
  adb exec-out screencap -p > "$OUT/$1.png"
  adb logcat -d | grep -E "FATAL EXCEPTION" -A12 > "$OUT/crash_$1.txt" || true
  adb logcat -c
}
case_ default 2.0 15
case_ long 2.0 15 "Çok uzun bir etkinlik adı burada yazılı ve bitmiyor hâlâ devam ediyor evet"
case_ newline 1.5 30 "Satır bir
Satır iki"
case_ emoji 2.0 30 "🎉🎉🎉"
case_ empty 2.0 30 ""
case_ spaces 2.0 30 "   "
case_ ten 10.0 30 "On kat"
case_ one 1.0 30 "Bir"
case_ days 2.0 100000 "Uzun"
case_ tiny 1.05 1 "Az"
ls -la "$OUT"
