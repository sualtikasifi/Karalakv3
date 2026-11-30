#!/usr/bin/env bash
# The quick-match "searching" scene: a few frames a second apart, to see it move.
set -u
PKG=com.sualtikasifi.cizimhafiza
OUT=smoke-out
mkdir -p "$OUT"
APK=$(ls cizim-hafiza/app/build/outputs/apk/debug/*.apk | head -1)
adb wait-for-device
adb shell input keyevent 82 || true
adb install -r -t "$APK"
adb shell cmd locale set-app-locales "$PKG" --locales tr >/dev/null 2>&1 || true
dismiss_anr() {
  for i in 1 2 3; do
    adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1 || true
    b=$(adb shell cat /sdcard/u.xml 2>/dev/null | grep -o 'text="Wait"[^>]*bounds="\[[0-9]*,[0-9]*\]\[[0-9]*,[0-9]*\]"' | grep -o '\[[0-9]*,[0-9]*\]\[[0-9]*,[0-9]*\]' | head -1)
    [ -z "$b" ] && return 0
    nums=$(echo "$b" | tr -c '0-9' ' '); set -- $nums
    adb shell input tap $(( ($1+$3)/2 )) $(( ($2+$4)/2 )); sleep 2
  done
}
adb shell am force-stop "$PKG"
adb shell am start -W -n "$PKG/com.sualtikasifi.cizimhafiza.debug.ChestPreviewActivity" --es tier silver --es state qm_search
sleep 4
shoot() { dismiss_anr; adb exec-out screencap -p > "$OUT/$1.png"; }
shoot qm_1; sleep 1; shoot qm_2; sleep 1; shoot qm_3
# the preview "finds" an opponent 30 s after it opens
sleep 24
for i in 4 5 6 7; do shoot qm_$i; sleep 0.4; done
ls -la "$OUT"
