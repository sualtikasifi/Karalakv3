#!/usr/bin/env bash
# The Google sign-in window (painted art, arched title, description above the green button): at rest, then with a finger held
# on each button (they sink). Run through smoke-test.yml with script=signinwin.sh.
set -u
PKG=com.sualtikasifi.cizimhafiza
ACT="$PKG/com.sualtikasifi.cizimhafiza.debug.ChestPreviewActivity"
OUT=smoke-out
mkdir -p "$OUT"
APK=$(ls cizim-hafiza/app/build/outputs/apk/debug/*.apk | head -1)
adb wait-for-device
adb shell input keyevent 82 || true
adb shell settings put global hide_error_dialogs 1 || true
sleep 20
adb install -r -t "$APK"
LOC=${LOCALE:-tr-TR}
adb shell cmd locale set-app-locales "$PKG" --locales "$LOC" || true
adb shell am force-stop "$PKG"
adb shell am start -W -n "$ACT" --es tier silver --es state win_signin
sleep 6
adb exec-out screencap -p > "$OUT/signin_rest.png"
# where the cream button's label is: its width tells the picture's scale, and the green button sits a fixed distance above
adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
adb pull /sdcard/ui.xml "$OUT/_u.xml" >/dev/null 2>&1
XY=$(python3 - "$OUT/_u.xml" <<'PY'
import re, sys
x = open(sys.argv[1], encoding='utf-8').read()
for m in re.finditer(r'<node [^>]*>', x):
    n = m.group(0)
    t = (re.search(r' text="([^"]*)"', n) or [None, ''])[1]
    if t in ('Daha sonra', 'Later', 'Mais tarde', 'Más tarde'):
        b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', n)
        a = list(map(int, b.groups())); u = (a[2]-a[0]) / 560.0
        cx, cy = (a[0]+a[2])//2, (a[1]+a[3])//2
        print(cx, cy, cx, int(cy - 145*u)); break
PY
)
echo "buttons: $XY"
set -- $XY
if [ -n "${1:-}" ]; then
  adb shell input swipe $1 $2 $1 $2 3500 &
  sleep 1.2
  adb exec-out screencap -p > "$OUT/signin_press_cream.png"
  wait
  adb shell am force-stop "$PKG"
  adb shell am start -W -n "$ACT" --es tier silver --es state win_signin
  sleep 6
  adb shell input swipe $3 $4 $3 $4 3500 &
  sleep 1.2
  adb exec-out screencap -p > "$OUT/signin_press_green.png"
  wait
fi
adb logcat -d | grep -E "FATAL|AndroidRuntime" | head -40 > "$OUT/crash.txt" || true
ls -la "$OUT"
