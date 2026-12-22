#!/usr/bin/env bash
# Runs Rhylotic's Maestro journeys on a connected emulator, one at a time, each from a fresh app state,
# and keeps for every flow: a screen recording, logcat, Maestro's JUnit report and debug output, and
# (when it fails) a screenshot and the view hierarchy of the moment it failed.
#
#   tools/e2e/run-flows.sh <apk> [out-dir] [flow names...]
#
# With no names it runs every .maestro/*.yaml (sub-flows live in .maestro/common and are not journeys).
# A flow's host-side check, if any, is tools/e2e/checks/<flow>.sh (run after a passing flow, with the
# output dir as $1). Explore flows (.maestro/explore/*.yaml, by name only) end with a hierarchy dump.
# Always exits 0 so the emulator shuts down cleanly; the result is in <out-dir>/status (passed|failed).
set -u
APK=$1
OUT=${2:-e2e-out}
shift 2 || shift $#
PKG=com.daffyderp.rhylotic
ROOT=$(cd "$(dirname "$0")/../.." && pwd)
mkdir -p "$OUT"/{videos,logcat,junit,maestro,failures,checks}
OUT=$(cd "$OUT" && pwd)
export MAESTRO_CLI_NO_ANALYTICS=1 MAESTRO_CLI_ANALYSIS_NOTIFICATION_DISABLED=true MAESTRO_DISABLE_UPDATE_CHECK=true

# CI's emulator sometimes dies under the software renderer (twice on 2026-12-21, with no crash in the
# app), and adb then waits for the lost device for ever: every adb call here gives up after a while.
adb() { timeout 90 "$(command -v adb)" "$@"; }

device_ok() { [ "$(timeout 20 "$(command -v adb)" shell echo up 2>/dev/null | tr -d '\r')" = up ]; }

setup_device() {
  # The phone: no animations' worth of flakiness from system dialogs, a known clock format, portrait.
  adb shell settings put global hide_error_dialogs 1
  adb shell settings put secure anr_show_background 0
  adb shell settings put secure show_ime_with_hard_keyboard 1
  adb shell settings put system accelerometer_rotation 0
  adb shell input keyevent KEYCODE_WAKEUP; adb shell wm dismiss-keyguard || true
  # Root adbd (google_apis images allow it) before Maestro connects, so a flow can move the clock
  # forward (version history keeps one version per ten minutes) without restarting adbd mid-flow.
  adb root >/dev/null 2>&1 && sleep 3 && adb wait-for-device
  adb shell settings put global auto_time 0
  adb shell settings put global auto_time_zone 0
  # A fresh install of the build under test.
  adb uninstall "$PKG" >/dev/null 2>&1 || true
  adb install -r "$APK"
}

# The emulator segfaults in its software renderer (SwiftShader GL) in Settings; the restart uses the
# other one (ANGLE over SwiftShader Vulkan).
restart_emulator() {
  echo "::warning::The emulator died; starting it again"
  # What the machine knows about the death, for the report.
  { date; free -m; ps -eo pid,rss,etimes,args --sort=-rss | cut -c1-150 | head -8; sudo dmesg -T 2>/dev/null | tail -40; ls -la /var/crash /tmp/android-*/ 2>/dev/null | head -20; } > "$OUT/emulator-death-$(date +%s).txt" 2>&1
  pkill -9 -f qemu-system 2>/dev/null; pkill -9 -f "emulator.*-avd" 2>/dev/null; sleep 3
  rm -f "$HOME"/.android/avd/test.avd/*.lock
  adb kill-server; adb start-server
  nohup "$ANDROID_HOME/emulator/emulator" -port 5554 -avd test -no-window -gpu swangle_indirect -no-snapshot \
    -noaudio -no-boot-anim -camera-back emulated > "$OUT/emulator-restart.log" 2>&1 &
  for _ in $(seq 1 60); do
    [ "$(timeout 10 "$(command -v adb)" shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = 1 ] && break
    sleep 5
  done
  sleep 10
  for k in window_animation_scale transition_animation_scale animator_duration_scale; do adb shell settings put global $k 0.0; done
  setup_device
}

flows=()
if [ $# -gt 0 ]; then
  for n in "$@"; do
    n=${n%.yaml}
    if [ -f "$ROOT/.maestro/$n.yaml" ]; then flows+=("$ROOT/.maestro/$n.yaml")
    elif [ -f "$ROOT/.maestro/explore/$n.yaml" ]; then flows+=("$ROOT/.maestro/explore/$n.yaml")
    else ls "$ROOT"/.maestro/"$n"*.yaml >/dev/null 2>&1 && for f in "$ROOT"/.maestro/"$n"*.yaml; do flows+=("$f"); done || echo "::warning::No flow named $n"
    fi
  done
else
  for f in "$ROOT"/.maestro/*.yaml; do flows+=("$f"); done
fi

adb wait-for-device
setup_device || { echo "::error::The APK didn't install"; echo failed > "$OUT/status"; exit 0; }

python3 "$ROOT/tools/e2e/host_hooks.py" 8765 > "$OUT/host-hooks.log" 2>&1 &
HOOKS=$!
trap 'kill $HOOKS 2>/dev/null' EXIT

record_start() { # $1 = flow name. 170 s segments (screenrecord stops at 180 s) until told to stop.
  adb shell "rm -rf /sdcard/e2e; mkdir -p /sdcard/e2e"
  adb shell "i=0; while [ ! -f /sdcard/e2e/stop ]; do screenrecord --size 720x1600 --bit-rate 3000000 --time-limit 170 /sdcard/e2e/$1-part\$i.mp4 || break; i=\$((i+1)); done" > /dev/null 2>&1 &
  REC=$!
  sleep 1
}
record_stop() { # $1 = flow name
  adb shell "touch /sdcard/e2e/stop; pkill -INT screenrecord" || true
  for _ in $(seq 1 20); do kill -0 $REC 2>/dev/null || break; sleep 0.5; done
  kill $REC 2>/dev/null || true
  sleep 1
  local tmp; tmp=$(mktemp -d)
  adb pull /sdcard/e2e/. "$tmp" >/dev/null 2>&1 || true
  local parts=("$tmp"/*.mp4)
  if [ -e "${parts[0]}" ]; then
    if [ ${#parts[@]} -eq 1 ]; then mv "${parts[0]}" "$OUT/videos/$1.mp4"
    elif command -v ffmpeg >/dev/null; then
      for p in $(ls "$tmp"/*.mp4 | sort -V); do echo "file '$p'"; done > "$tmp/list.txt"
      ffmpeg -loglevel error -f concat -safe 0 -i "$tmp/list.txt" -c copy "$OUT/videos/$1.mp4" || mv "$tmp"/*.mp4 "$OUT/videos/"
    else mv "$tmp"/*.mp4 "$OUT/videos/"; fi
  else echo "::warning::No video for $1"; fi
  rm -rf "$tmp"
}

pass=0; fail=0
: > "$OUT/results.tsv"
retried=" "
queue=("${flows[@]}")
while [ ${#queue[@]} -gt 0 ]; do
  flow=${queue[0]}; queue=("${queue[@]:1}")
  name=$(basename "$flow" .yaml)
  device_ok || restart_emulator
  echo "::group::$name"
  start=$(date +%s)
  # Fresh state for every journey: no data, no granted permissions, normal font size, portrait.
  adb shell am force-stop "$PKG"
  adb shell pm clear "$PKG" >/dev/null
  adb shell settings put system font_scale 1.0
  adb shell settings put system user_rotation 0
  adb shell cmd statusbar collapse >/dev/null 2>&1 || true
  adb shell input keyevent KEYCODE_HOME
  adb logcat -c || true
  record_start "$name"
  timeout 1200 maestro test "$flow" \
      --format junit --output "$OUT/junit/$name.xml" \
      --test-output-dir "$OUT/maestro/$name" --debug-output "$OUT/maestro/$name/debug" --flatten-debug-output \
      > "$OUT/maestro/$name.log" 2>&1
  code=$?
  # The device went away under the journey: that says nothing about the app, so it runs once more.
  if [ $code -ne 0 ] && ! device_ok; then
    kill $REC 2>/dev/null
    cp "$OUT/maestro/$name.log" "$OUT/maestro/$name-emulator-died.log" 2>/dev/null
    if [[ "$retried" != *" $name "* ]]; then
      retried="$retried$name "; queue=("$flow" "${queue[@]}")
      echo "::warning::The emulator died during $name; it will run again"; echo "::endgroup::"; continue
    fi
    fail=$((fail+1)); echo -e "$name\tfailed\t0" >> "$OUT/results.tsv"
    echo "::error::The emulator died twice during $name"; echo "::endgroup::"; continue
  fi
  record_stop "$name"
  adb logcat -d > "$OUT/logcat/$name.txt" 2>&1 || true
  case "$flow" in
    */explore/*)
      adb exec-out screencap -p > "$OUT/failures/$name.png" || true
      maestro hierarchy > "$OUT/failures/$name-hierarchy.json" 2>/dev/null || true ;;
  esac
  if [ $code -eq 0 ] && [ -x "$ROOT/tools/e2e/checks/$name.sh" ]; then
    "$ROOT/tools/e2e/checks/$name.sh" "$OUT/checks/$name" > "$OUT/checks/$name.log" 2>&1 || code=$?
    [ $code -eq 0 ] || echo "::error::Host check for $name failed (see checks/$name.log)"
  fi
  secs=$(( $(date +%s) - start ))
  cat "$OUT/maestro/$name.log" | tail -40
  if [ $code -eq 0 ]; then pass=$((pass+1)); echo -e "$name\tpassed\t$secs" >> "$OUT/results.tsv"
  else
    fail=$((fail+1)); echo -e "$name\tfailed\t$secs" >> "$OUT/results.tsv"
    echo "::error::Flow $name failed"
    adb exec-out screencap -p > "$OUT/failures/$name.png" 2>/dev/null || true
    maestro hierarchy > "$OUT/failures/$name-hierarchy.json" 2>/dev/null || true
    grep -n "FATAL EXCEPTION\|AndroidRuntime" -A 30 "$OUT/logcat/$name.txt" | head -80 > "$OUT/failures/$name-crash.txt" || true
    [ -s "$OUT/failures/$name-crash.txt" ] || rm -f "$OUT/failures/$name-crash.txt"
  fi
  echo "::endgroup::"
done
adb shell settings put system font_scale 1.0
echo "passed=$pass failed=$fail"
if [ $fail -eq 0 ] && [ $pass -gt 0 ]; then echo passed > "$OUT/status"; else echo failed > "$OUT/status"; fi
exit 0
