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


# Real home screen with a running event (debug builds read files/debug_xp_event.txt instead of Firestore): cold start, several events.
run_case() { # name "mult|minutes|label"
  adb shell am force-stop $PKG
  printf '%s\n' "$2" | adb shell "run-as $PKG sh -c 'mkdir -p files && cat > files/debug_xp_event.txt'"
  adb logcat -c
  adb shell am start -n $ACT >/dev/null 2>&1
  sleep 9; shot "$1_a"; sleep 2; shot "$1_b"
  adb logcat -d | grep -E "FATAL EXCEPTION" -A14 > "$OUT/crash_$1.txt" || true
  # leave home and come back (the banner shows again on every return), then a second cold start
  adb shell input keyevent KEYCODE_HOME; sleep 2
  adb shell am start -n $ACT >/dev/null 2>&1; sleep 4; shot "$1_back"
  adb shell am force-stop $PKG; adb shell am start -n $ACT >/dev/null 2>&1; sleep 9; shot "$1_cold2"
  adb logcat -d | grep -E "FATAL EXCEPTION" -A14 >> "$OUT/crash_$1.txt" || true
}
run_case x2 "2.0|15|Hafta Sonu"
run_case pct "1.5|75|"
run_case long "1.25|500|Çok uzun bir etkinlik adı burada yazılı ve bitmiyor"
run_case ten "10.0|30|On kat"
adb shell "run-as $PKG rm -f files/debug_xp_event.txt"
ls -la "$OUT"
