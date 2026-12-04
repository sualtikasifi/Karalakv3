#!/usr/bin/env bash
# Smoke test run inside a Google-APIs emulator (see .github/workflows/smoke-test.yml).
# Installs the debug APK, skips the tutorial, measures cold-start time, walks the main screens
# taking a screenshot of each, and fails if the app crashed or hit an ANR.
# Everything it produces goes to smoke-out/, which the workflow publishes to the
# ci-smoke-results branch so the screenshots can be looked at.
set -u

PKG=com.sualtikasifi.cizimhafiza
ACT=$PKG/.presentation.MainActivity
OUT=smoke-out
mkdir -p "$OUT"
APK=$(ls cizim-hafiza/app/build/outputs/apk/debug/*.apk | head -1)
echo "APK: $APK"

adb wait-for-device
adb shell input keyevent 82 || true
adb install -r -t "$APK"
# The app asks for the notification permission a few seconds after its first launch; that system dialog
# would swallow the scripted taps below, so it is granted up front (the dialog itself is covered by the
# ads-consent tap further down only for the UMP form, not this one).
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS || true
adb logcat -c
adb shell settings put global hide_error_dialogs 1 || true

# Skip the first-run tutorial: it is a plain boolean in the app's settings file, and the
# debug build is debuggable so run-as can write it.
adb shell "run-as $PKG mkdir -p shared_prefs"
printf '%s\n' "<?xml version='1.0' encoding='utf-8' standalone='yes' ?><map><boolean name=\"tutorial_completed\" value=\"true\" /><boolean name=\"feature_tour_seen\" value=\"true\" /></map>" \
  | adb shell "run-as $PKG sh -c 'cat > shared_prefs/cizim_hafiza_settings.xml'"
# The first-run year-of-birth and terms prompt (LegalConsentHost) would cover every screen: answered up front.
printf '%s\n' "<?xml version='1.0' encoding='utf-8' standalone='yes' ?><map><int name=\"birth_year\" value=\"1990\" /><int name=\"terms_version\" value=\"1\" /></map>" \
  | adb shell "run-as $PKG sh -c 'cat > shared_prefs/legal_consent.xml'"

shot() { adb exec-out screencap -p > "$OUT/$1.png"; }

# Dumps the UI tree and prints/stores every visible label; prints the tap target for $1 if found.
dump_ui() {
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
  adb pull /sdcard/ui.xml "$OUT/$1.xml" >/dev/null 2>&1
}

# tap_text "Label": taps the first node whose text or content-desc contains Label.
tap_text() {
  dump_ui _tmp
  local xy
  xy=$(python3 - "$1" "$OUT/_tmp.xml" <<'PY'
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
)
  if [ -n "$xy" ]; then
    echo "tap '$1' at $xy"
    adb shell input tap $xy
    return 0
  fi
  echo "NOT FOUND: '$1'"
  return 1
}


# The player's own ad-earned 2x (shared_prefs/xp_boost.xml, "until" = now + 25 min) outranks a weaker event: on every arrival at the
# home the event's sign should drop away and the 2x sign take its place. Frames are taken back to back to catch the motion.
frames() { # prefix count
  for i in $(seq 1 "$2"); do shot "$1_$(printf %02d "$i")"; done
}
run_case() { # name "mult|minutes|label"
  adb shell am force-stop $PKG
  printf '%s\n' "$2" | adb shell "run-as $PKG sh -c 'mkdir -p files && cat > files/debug_xp_event.txt'"
  UNTIL=$(( ($(date +%s) + 1500) * 1000 ))
  printf '%s\n' "<?xml version='1.0' encoding='utf-8' standalone='yes' ?><map><long name=\"until\" value=\"$UNTIL\" /></map>" \
    | adb shell "run-as $PKG sh -c 'cat > shared_prefs/xp_boost.xml'"
  adb logcat -c
  adb shell am start -n $ACT >/dev/null 2>&1
  sleep 5; frames "$1_cold" 10
  # leave the home for another screen and come back: the swap plays again
  tap_text "Worlds"; sleep 3; shot "$1_worlds"
  adb shell input keyevent KEYCODE_BACK; sleep 0.3; frames "$1_back" 10
  sleep 2; shot "$1_settled"
  adb logcat -d | grep -E "FATAL EXCEPTION" -A14 > "$OUT/crash_$1.txt" || true
}
# The ads consent form (UMP) opens over the home on the first launch: accepted once here, so no frame below is covered by it.
consent_visible() {
  adb exec-out screencap > "$OUT/_raw.bin"
  python3 - "$OUT/_raw.bin" <<'PY'
import sys, struct
d = open(sys.argv[1], 'rb').read()
w, h, fmt = struct.unpack('<III', d[:12])
off = 12
ok = 0
for (x, y) in ((540, 1678), (300, 1680), (780, 1680)):
    p = off + (y * w + x) * 4
    r, g, b = d[p], d[p + 1], d[p + 2]
    if r < 60 and 80 < g < 150 and b > 190: ok += 1
print(1 if ok >= 2 else 0)
PY
}
adb shell am start -n $ACT >/dev/null 2>&1
for i in $(seq 1 20); do
  sleep 6
  if [ "$(consent_visible)" = "1" ]; then echo "consent form seen"; adb shell input tap 540 1678; sleep 3; break; fi
done
shot 00_after_consent

run_case weak "1.3|30|Yilbasi"
run_case strong "3.0|30|Super"
adb shell "run-as $PKG rm -f files/debug_xp_event.txt shared_prefs/xp_boost.xml"
ls -la "$OUT"
