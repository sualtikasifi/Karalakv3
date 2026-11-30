#!/usr/bin/env bash
# The gift window: a tap on a row opens the "send this gift?" confirmation (nothing is sent yet).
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
adb shell am start -W -n "$PKG/com.sualtikasifi.cizimhafiza.debug.ChestPreviewActivity" --es tier silver --es state gift
sleep 5
dismiss_anr
adb exec-out screencap -p > "$OUT/gift_rows.png"
# the 90-gold row
adb shell input tap 540 1030
sleep 2
dismiss_anr
adb exec-out screencap -p > "$OUT/gift_confirm_gold.png"
adb shell am force-stop "$PKG"
adb shell am start -W -n "$PKG/com.sualtikasifi.cizimhafiza.debug.ChestPreviewActivity" --es tier silver --es state gift_sent
sleep 4
dismiss_anr
adb exec-out screencap -p > "$OUT/gift_sent.png"
sleep 1
adb exec-out screencap -p > "$OUT/gift_sent_2.png"
ls -la "$OUT"
