#!/usr/bin/env bash
# The "Profili Düzenle" title with a curve, in the three line modes (auto, one line, two lines).
set -u
PKG=com.sualtikasifi.cizimhafiza
OUT=smoke-out
mkdir -p "$OUT"
APK=$(ls cizim-hafiza/app/build/outputs/apk/debug/*.apk | head -1)
adb wait-for-device
adb shell input keyevent 82 || true
adb install -r -t "$APK"
adb shell cmd locale set-app-locales "$PKG" --locales tr >/dev/null 2>&1 || true
shot_with() { # name prefs-body
  adb shell am force-stop "$PKG"
  adb shell "run-as $PKG sh -c 'mkdir -p shared_prefs && echo \"<?xml version=\\\"1.0\\\" encoding=\\\"utf-8\\\" standalone=\\\"yes\\\" ?><map>$2</map>\" > shared_prefs/title_nudge.xml'"
  adb shell am start -W -n "$PKG/com.sualtikasifi.cizimhafiza.debug.ChestPreviewActivity" --es tier silver --es state avatar_picker
  sleep 6
  for i in 1 2 3; do
    adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1 || true
    b=$(adb shell cat /sdcard/u.xml 2>/dev/null | grep -o 'text="Wait"[^>]*bounds="\[[0-9]*,[0-9]*\]\[[0-9]*,[0-9]*\]"' | grep -o '\[[0-9]*,[0-9]*\]\[[0-9]*,[0-9]*\]' | head -1)
    [ -z "$b" ] && break
    nums=$(echo "$b" | tr -c '0-9' ' '); set -- $nums
    adb shell input tap $(( ($1+$3)/2 )) $(( ($2+$4)/2 )); sleep 2
  done
  adb exec-out screencap -p > "$OUT/$1.png"
}
shot_with plain ''
shot_with oval_auto '<string name=\"Profili Düzenle#oval\">20</string>'
shot_with oval_one '<string name=\"Profili Düzenle#oval\">20</string><string name=\"Profili Düzenle#lines\">1</string>'
shot_with oval_two '<string name=\"Profili Düzenle#oval\">20</string><string name=\"Profili Düzenle#lines\">2</string>'
ls -la "$OUT"
