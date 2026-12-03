#!/usr/bin/env bash
# Opens the debug-only XpBannerPreviewActivity (the home event banner: three events, then a long and an empty name) and screenshots it.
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
shot() { sleep 2; adb exec-out screencap -p > "$OUT/$1.png"; }
adb shell am start -W -n "$ACT"; shot banners
adb shell am force-stop "$PKG"
adb shell am start -W -n "$ACT" --es label "Hafta Sonu" --ed mult 2.0 --el minutes 15; shot one
adb shell am force-stop "$PKG"
adb shell am start -W -n "$ACT" --es label "Çok uzun bir etkinlik adı burada yazılı" --ed mult 1.25 --el minutes 500; shot long
adb shell am force-stop "$PKG"
adb shell am start -W -n "$ACT" --ed mult 2.0 --el minutes 1; shot noname
adb logcat -d | grep -E "FATAL|AndroidRuntime" | head -40 > "$OUT/crash.txt" || true
ls -la "$OUT"
