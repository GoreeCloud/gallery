#!/bin/bash
# Walks through the app on the connected emulator and keeps a picture of every screen.
# Usage: walk.sh FOLDER_WITH_BOTH_APKS   (SERIAL chooses the emulator when several are connected)
set -eu
adb=(adb); [ -n "${SERIAL:-}" ] && adb=(adb -s "$SERIAL")
case "$("${adb[@]}" shell getprop ro.hardware | tr -d '\r')" in
  ranchu*) ;;
  *) echo "This is not an emulator. Stopped before touching it."; exit 1 ;;
esac
app=$(find "$1" -name 'app-debug.apk' | head -1)
tests=$(find "$1" -name 'app-debug-androidTest.apk' | head -1)
"${adb[@]}" install -r "$app" >/dev/null
"${adb[@]}" install -r "$tests" >/dev/null
# Each walk starts like a new install.
"${adb[@]}" shell pm clear com.goreecloud.gallery >/dev/null
for setting in window_animation_scale transition_animation_scale animator_duration_scale; do
  "${adb[@]}" shell settings put global "$setting" 0
done
# A slow test phone can say that its own system is late. That question would cover the app.
"${adb[@]}" shell settings put global hide_error_dialogs 1
"${adb[@]}" shell am instrument -w com.goreecloud.gallery.test/androidx.test.runner.AndroidJUnitRunner | tee walk.txt
rm -rf screens
"${adb[@]}" pull /sdcard/Android/data/com.goreecloud.gallery/files/shots screens || true
grep -q '^OK (' walk.txt
# A skipped test also counts as OK for Android, so the walk itself must have reached its end.
[ -f screens/finished ] || { echo "The walk was skipped or stopped early."; exit 1; }
rm screens/finished
