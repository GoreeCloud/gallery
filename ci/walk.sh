#!/bin/bash
# Uses the app on the connected emulator, once for each test, and keeps a picture of every screen.
# Usage: walk.sh FOLDER_WITH_BOTH_APKS [CLASS#TEST ...]   (SERIAL chooses the emulator when several are connected)
set -eu
adb=(adb); [ -n "${SERIAL:-}" ] && adb=(adb -s "$SERIAL")
case "$("${adb[@]}" shell getprop ro.hardware | tr -d '\r')" in
  ranchu*) ;;
  *) echo "This is not an emulator. Stopped before touching it."; exit 1 ;;
esac
sdk="$("${adb[@]}" shell getprop ro.build.version.sdk | tr -d '\r')"
folder=$1; shift
tests=("$@")
[ $# -gt 0 ] || tests=(WalkTest#walk WalkTest#sharedPhotosLoseTheirPlace AccessTest#withoutAnyPhotos AccessTest#withOnlySomePhotos LargeTextTest#everyPageAtTwiceTheSize LargeJobTest#restoringMoreThanOneQuestionHolds WidgetTest#everyWidgetInEverySize WidgetTest#coveringAndTaps WidgetTest#addingOne WidgetAccessTest#withoutAccess AlbumTest#menuInEveryLook AlbumTest#orderPinsAndCovers AlbumTest#archiveRenameAndDelete KeyboardTest#withoutTouching DamagedTest#oddFiles)
# Allowing only some photos came with Android 14. Older phones have no such question.
if [ $# -eq 0 ] && [ "$sdk" -lt 34 ]; then
  kept=(); for test in "${tests[@]}"; do [ "$test" = AccessTest#withOnlySomePhotos ] || kept+=("$test"); done; tests=("${kept[@]}")
fi
"${adb[@]}" install -r "$(find "$folder" -name 'app-debug.apk' | head -1)" >/dev/null
"${adb[@]}" install -r "$(find "$folder" -name 'app-debug-androidTest.apk' | head -1)" >/dev/null
for setting in window_animation_scale transition_animation_scale animator_duration_scale; do
  "${adb[@]}" shell settings put global "$setting" 0
done
# A slow test phone can say that its own system is late. That question would cover the app.
"${adb[@]}" shell settings put global hide_error_dialogs 1
rm -rf screens; mkdir screens
bad=0
for test in "${tests[@]}"; do
  # Each test starts like a new install.
  "${adb[@]}" shell pm clear com.goreecloud.gallery >/dev/null
  "${adb[@]}" shell am instrument -w -e class "com.goreecloud.gallery.$test" com.goreecloud.gallery.test/androidx.test.runner.AndroidJUnitRunner | tee walk.txt
  if [ "$sdk" -eq 30 ]; then
    # Android 11 scoped storage can block even run-as in Android/data.
    # Stage writes its synthetic evidence in the debug app's private files.
    shots=files/shots
  else
    shots=/sdcard/Android/data/com.goreecloud.gallery/files/shots
    "${adb[@]}" pull -q "$shots/." screens >/dev/null 2>&1 || true
  fi
  # The APK is debug-signed and the emulator-only guard above has passed.
  # Read only this test's own files, including the required finish marker.
  if ! grep -qx 'The test reached its end' "screens/finished-${test#*#}" 2>/dev/null; then
    while IFS= read -r name; do
      case "$name" in ""|.|..|*[!a-zA-Z0-9._-]*) continue ;; esac
      case "$name" in *.png|*.xml|covered-after.txt|finished-*) ;; *) continue ;; esac
      if ! "${adb[@]}" exec-out run-as com.goreecloud.gallery cat "$shots/$name" > "screens/$name"; then
        rm -f "screens/$name"
      fi
    done < <("${adb[@]}" shell run-as com.goreecloud.gallery ls -1 "$shots" 2>/dev/null | tr -d '\r')
  fi
  # A skipped test also counts as OK for Android, so each test has to say that it reached its end.
  if grep -q '^OK (' walk.txt && grep -qx 'The test reached its end' "screens/finished-${test#*#}" 2>/dev/null; then echo "PASSED  $test"; else
    echo "FAILED  $test"; bad=1
    # Each test uses the same failure names. Keep earlier failure evidence
    # rather than letting a later test overwrite it.
    for ext in png xml; do
      if [ -f "screens/missing.$ext" ]; then mv "screens/missing.$ext" "screens/missing-${test#*#}.$ext"; fi
    done
    # The test phone holds only made-up photos, so its log can be kept.
    "${adb[@]}" logcat -d -t 6000 > "screens/log-${test#*#}.txt" 2>/dev/null || true
  fi
done
rm -f screens/finished-*
exit $bad
