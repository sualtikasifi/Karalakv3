#!/usr/bin/env bash
# The game's popup windows (rating prompt, Google sign-in prompt, chest-lost notice), one picture each.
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
for state in win_rating win_signin win_chestlost; do
  adb shell am force-stop "$PKG"
  adb shell am start -W -n "$PKG/com.sualtikasifi.cizimhafiza.debug.ChestPreviewActivity" --es tier silver --es state "$state"
  sleep 6
  dismiss_anr
  adb exec-out screencap -p > "$OUT/$state.png"
done
ls -la "$OUT"
