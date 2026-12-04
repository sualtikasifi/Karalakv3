#!/usr/bin/env bash
# The tutorial welcome screen with a finger held on "Eğitimi atla": at rest, mid-press and after. Run through smoke-test.yml with script=skippress.sh.
set -u
PKG=com.sualtikasifi.cizimhafiza
ACT=$PKG/.presentation.MainActivity
OUT=smoke-out
mkdir -p "$OUT"
APK=$(ls cizim-hafiza/app/build/outputs/apk/debug/*.apk | head -1)
adb wait-for-device
adb shell input keyevent 82 || true
adb shell settings put global hide_error_dialogs 1 || true
sleep 20
adb install -r -t "$APK"
adb shell pm clear $PKG >/dev/null 2>&1 || true
adb shell cmd locale set-app-locales "$PKG" --locales tr-TR || true
shot() { adb exec-out screencap -p > "$OUT/skip_$1.png"; }
adb shell am start -n $ACT >/dev/null
sleep 12
shot rest
# a finger held on the middle of "Eğitimi atla" (about 540, 1770 on 1080x2400); it is a swipe with no movement, so it never lifts
adb shell input swipe 540 1770 540 1770 2600 &
sleep 0.9
shot pressed
wait
# the speaker button of the tutorial's drawing screen: start the tutorial, tap it, and the icon should flip (muted)
adb shell am force-stop $PKG
adb shell pm clear $PKG >/dev/null 2>&1 || true
adb shell cmd locale set-app-locales "$PKG" --locales tr-TR || true
adb shell am start -n $ACT >/dev/null
sleep 12
adb shell input tap 541 1591
sleep 5
shot draw_sound_on
adb shell input tap 816 180
sleep 1.5
shot draw_sound_off
adb shell input tap 816 180
sleep 1.5
shot draw_sound_on_again
