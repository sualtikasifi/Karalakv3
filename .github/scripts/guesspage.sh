#!/usr/bin/env bash
# The drawing screen on the new scene picture: at rest, and each painted button held down.
set -u
PKG=com.sualtikasifi.cizimhafiza
OUT=smoke-out
mkdir -p "$OUT"
APK=$(ls cizim-hafiza/app/build/outputs/apk/debug/*.apk | head -1)
adb wait-for-device
adb shell input keyevent 82 || true
adb install -r -t "$APK"
# no soft keyboard at all: the answer field asks for it on its own and it would cover the buttons being looked at
for ime in $(adb shell ime list -s | tr -d '\r'); do adb shell ime disable "$ime" >/dev/null 2>&1; done
adb shell cmd locale set-app-locales "$PKG" --locales tr >/dev/null 2>&1 || true
adb shell am force-stop "$PKG"
adb shell am start -W -n "$PKG/com.sualtikasifi.cizimhafiza.debug.ChestPreviewActivity" --es tier silver --es state guess
sleep 7
# the slow emulator may show "Pixel Launcher isn't responding": Wait
dismiss_anr() {
  for i in 1 2 3; do
    adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb pull /sdcard/ui.xml "$OUT/_tmp.xml" >/dev/null 2>&1
    xy=$(python3 - "$OUT/_tmp.xml" <<'PY'
import sys, re, xml.etree.ElementTree as ET
try: tree = ET.parse(sys.argv[1])
except Exception: sys.exit(0)
for n in tree.iter('node'):
    if (n.get('text') or '') == 'Wait':
        m = re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', n.get('bounds') or '')
        if m:
            x1, y1, x2, y2 = map(int, m.groups()); print((x1 + x2) // 2, (y1 + y2) // 2); break
PY
)
    [ -z "$xy" ] && return 0
    echo "tap Wait at $xy"; adb shell input tap $xy; sleep 2
  done
}
dismiss_anr
# the answer field opens the keyboard on its own: hide it (the first Back only closes the keyboard)
kb_up() { adb exec-out screencap -p > "$OUT/_kb.png"; python3 - "$OUT/_kb.png" <<'PY'
import sys
from PIL import Image
r, g, b = Image.open(sys.argv[1]).convert('RGB').getpixel((540, 2040))
print(1 if min(r, g, b) > 200 else 0)
PY
}
for i in 1 2 3; do
  dismiss_anr
  if [ "$(kb_up)" = "1" ]; then adb shell input keyevent 4; sleep 3; else break; fi
done
dismiss_anr
shoot() { # name: dismiss the ANR dialog until a dump shows none, then take the picture
  for t in 1 2 3 4; do
    dismiss_anr
    adb exec-out screencap -p > "$OUT/$1.png"
    adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb pull /sdcard/ui.xml "$OUT/_tmp.xml" >/dev/null 2>&1
    grep -q "isn't responding" "$OUT/_tmp.xml" 2>/dev/null || break
  done
}
shoot guess_rest
hold() { # name x y
  dismiss_anr
  adb shell input swipe $2 $3 $2 $3 2500 &
  sleep 1
  shoot guess_$1
  wait
}
hold tile 411 2196
hold send 882 1974
hold back 78 196
ls -la "$OUT"
