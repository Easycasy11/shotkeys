#!/usr/bin/env bash
# Installs ShotKeys on the CI emulator, drives the real UI and takes screenshots.
# Exits non-zero only on a real crash, so the screenshots always get committed.
set -uo pipefail

PKG=com.easycasy11.shotkeys
mkdir -p screenshots

ui_dump() {
  adb shell uiautomator dump /sdcard/ui.xml > /dev/null 2>&1
  adb shell cat /sdcard/ui.xml > /tmp/ui.xml 2>/dev/null
  echo "   ui dump: $(wc -c < /tmp/ui.xml 2>/dev/null || echo 0) bytes"
}

focus() {
  echo "   focus: $(adb shell dumpsys window 2>/dev/null | grep -m1 mCurrentFocus | tr -d '\r')"
}

tap_text() {
  local needle="$1"
  local tries=0
  while [ "$tries" -lt 8 ]; do
    ui_dump
    local coords
    coords=$(python3 scripts/tap_text.py /tmp/ui.xml "$needle")
    if [ -n "$coords" ]; then
      echo "tapping '$needle' at $coords"
      adb shell input tap $coords
      return 0
    fi
    tries=$((tries + 1))
    sleep 1
  done
  echo "could not find '$needle' on screen"
  return 1
}

echo "== device =="
adb wait-for-device
adb shell settings put global window_animation_scale 0
adb shell settings put global transition_animation_scale 0
adb shell settings put global animator_duration_scale 0
adb shell getprop ro.build.version.release

echo "== install =="
adb install -r apk/app-debug.apk
adb shell pm list packages | grep "$PKG"

echo "== screen size =="
SIZE_LINE=$(adb shell wm size | tr -d '\r' | sed -n 's/.*: *//p' | head -1)
W=${SIZE_LINE%x*}
H=${SIZE_LINE#*x}
case "$W" in ''|*[!0-9]*) W=1080 ;; esac
case "$H" in ''|*[!0-9]*) H=2280 ;; esac
echo "   screen ${W}x${H}"

echo "== permissions =="
adb shell appops set "$PKG" SYSTEM_ALERT_WINDOW allow
adb shell pm grant "$PKG" android.permission.POST_NOTIFICATIONS 2>/dev/null || true

echo "== home screen =="
adb logcat -c
adb shell am start -n "$PKG/.MainActivity"
sleep 5
adb exec-out screencap -p > screenshots/01-home.png

echo "== capture: tap the big capture button =="
focus
tap_text "capture" || {
  echo "   falling back to fixed coordinates for the capture button"
  adb shell input tap $(( W / 2 )) $(( H * 21 / 100 ))
}
sleep 4
focus
adb exec-out screencap -p > screenshots/02-consent-explainer.png

echo "== tap our button, then the system dialog =="
tap_text "كمّل" || tap_text "Continue" || {
  echo "   falling back to fixed coordinates for the continue button"
  adb shell input tap $(( W / 2 )) $(( H * 62 / 100 ))
}
sleep 4
focus
adb exec-out screencap -p > screenshots/03-system-dialog.png
tap_text "START NOW" || tap_text "Start now" || tap_text "ابدأ الآن" || {
  echo "   falling back to fixed coordinates for START NOW"
  adb shell input tap $(( W * 74 / 100 )) $(( H * 64 / 100 ))
}
sleep 6

echo "== editor =="
adb exec-out screencap -p > screenshots/04-editor.png

echo "== draw an arrow =="
tap_text "tool_arrow" || true
sleep 1
adb shell input swipe $(( W * 30 / 100 )) $(( H * 38 / 100 )) $(( W * 68 / 100 )) $(( H * 52 / 100 )) 400
sleep 1

echo "== blur a region =="
tap_text "tool_blur" || true
sleep 1
adb shell input swipe $(( W * 30 / 100 )) $(( H * 60 / 100 )) $(( W * 72 / 100 )) $(( H * 70 / 100 )) 400
sleep 2
adb exec-out screencap -p > screenshots/05-editor-blur.png

echo "== save =="
tap_text "save" || true
sleep 3
adb exec-out screencap -p > screenshots/06-saved.png

echo "== gallery =="
adb shell am start -n "$PKG/.GalleryActivity"
sleep 3
adb exec-out screencap -p > screenshots/07-gallery.png

echo "== service + logcat =="
adb shell dumpsys activity services "$PKG" > screenshots/service-state.txt 2>&1 || true
adb logcat -d > logcat.txt

echo "----- crash check -----"
if grep -q "FATAL EXCEPTION" logcat.txt; then
  echo "CRASH FOUND:"
  grep -A 30 "FATAL EXCEPTION" logcat.txt
  exit 1
fi
echo "no FATAL EXCEPTION in logcat"
grep -E "$PKG" logcat.txt | tail -20 || true
ls -l screenshots
exit 0
