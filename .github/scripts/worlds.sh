#!/usr/bin/env bash
# Walks the first-launch tutorial in an emulator, step by step, with a screenshot (and a UI dump) after each:
# Opens the Levels (worlds) page in an emulator and takes screenshots: top, scrolled once, scrolled to the end.
# Run through .github/workflows/smoke-test.yml with script=worlds.sh.
set -u
PKG=com.sualtikasifi.cizimhafiza
ACT=$PKG/.presentation.MainActivity
OUT=smoke-out
mkdir -p "$OUT"
APK=$(ls cizim-hafiza/app/build/outputs/apk/debug/*.apk | head -1)
adb wait-for-device
adb shell input keyevent 82 || true
adb install -r -t "$APK"
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS || true
adb shell "run-as $PKG mkdir -p shared_prefs"
printf '%s\n' "<?xml version='1.0' encoding='utf-8' standalone='yes' ?><map><boolean name=\"tutorial_completed\" value=\"true\" /><boolean name=\"feature_tour_seen\" value=\"true\" /></map>" \
  | adb shell "run-as $PKG sh -c 'cat > shared_prefs/cizim_hafiza_settings.xml'"
# The first-run year-of-birth and terms prompt (LegalConsentHost) would cover every screen: answered up front.
printf '%s\n' "<?xml version='1.0' encoding='utf-8' standalone='yes' ?><map><int name=\"birth_year\" value=\"1990\" /><int name=\"terms_version\" value=\"1\" /></map>" \
  | adb shell "run-as $PKG sh -c 'cat > shared_prefs/legal_consent.xml'"
shot() { adb exec-out screencap -p > "$OUT/$1.png"; }
dump() { adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb pull /sdcard/ui.xml "$OUT/$1.xml" >/dev/null 2>&1; }
step() { sleep "${2:-2}"; clear_overlays; shot "$1"; dump "$1"; }

# System dialogs on this slow emulator ("Pixel Launcher isn't responding") and the ads consent form can land over
# the app at any moment and swallow taps; dismiss them whenever they are on screen.
clear_overlays() {
  local xy
  for label in "Wait" "Consent"; do
    xy=$(find_xy "$label")
    if [ -n "$xy" ]; then echo "overlay: tapping '$label' at $xy"; adb shell input tap $xy; sleep 2; fi
  done
  # the "What's new" window can open late, over any screen: close it with its X
  if [ -n "$(find_xy "What's new")" ]; then echo "closing What's new"; adb shell input tap 974 504; sleep 2; fi
}

# Centre of the first node whose text / description contains $1 ("" when there is none).
find_xy() {
  dump _tmp
  python3 - "$1" "$OUT/_tmp.xml" <<'PY'
import sys, re, xml.etree.ElementTree as ET
label, path = sys.argv[1].lower(), sys.argv[2]
try:
    tree = ET.parse(path)
except Exception:
    sys.exit(0)
for n in tree.iter('node'):
    t = (n.get('text') or '') + ' ' + (n.get('content-desc') or '')
    if label in t.lower():
        m = re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', n.get('bounds') or '')
        if m:
            x1, y1, x2, y2 = map(int, m.groups())
            print((x1 + x2) // 2, (y1 + y2) // 2)
            break
PY
}
adb shell am start -n $ACT
sleep 8
sleep 20
# Progress on the first world like a real player's (stars 2, 0, 3, 3, 3; the 6th is next), so the map shows stars on
# neighbouring stops: the database exists after the first start.
SQL="INSERT OR REPLACE INTO level_progress (worldId, levelIndex, bestStars, bestScore, lastPlayedEpochMillis) VALUES (1,1,2,0,1),(1,2,0,0,1),(1,3,3,0,1),(1,4,3,0,1),(1,5,3,0,1);"
adb shell am force-stop $PKG
adb shell "run-as $PKG sqlite3 databases/cizim_hafiza.db \"$SQL\"" || { adb root; sleep 3; adb shell "sqlite3 /data/data/$PKG/databases/cizim_hafiza.db \"$SQL\""; }
adb shell am start -n $ACT
sleep 15
# the second start can open the "What's new" window over the menu: close it with its X
clear_overlays
for _ in 1 2 3 4 5 6 7 8; do
  if [ -n "$(find_xy "What's new")" ]; then echo "closing What's new"; sleep 2; adb shell input tap 974 504; sleep 2; break; fi
  sleep 4
done
adb shell input tap 540 1678
sleep 4
clear_overlays
shot 00_menu
adb shell input tap 200 1488
sleep 4
clear_overlays
shot 01_worlds_top
adb shell input swipe 540 1700 540 700 400
sleep 2
shot 02_worlds_scrolled
adb shell input swipe 540 1700 540 300 400
adb shell input swipe 540 1700 540 300 400
sleep 2
shot 03_worlds_end
# Back to the top of the list, open the first world's level map.
adb shell input swipe 540 700 540 1900 400
adb shell input swipe 540 700 540 1900 400
sleep 2
adb shell input tap 540 790
sleep 5
clear_overlays
shot 04_levelmap
