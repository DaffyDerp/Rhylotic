#!/usr/bin/env bash
# After journey 15: the feedback file has the app, the phone and the recent log, and no note text.
set -u
OUT=$1; mkdir -p "$OUT"
PKG=com.daffyderp.rhylotic
adb shell "run-as $PKG cat cache/exports/rhylotic-feedback.txt" > "$OUT/rhylotic-feedback.txt" 2>&1
fail=0
for want in "Rhylotic feedback" "App: Rhylotic" "Device: " "Android: " "Screen: " "== Recent app log" "Nav: settings" "== Last crash report =="; do
  grep -qF "$want" "$OUT/rhylotic-feedback.txt" || { echo "The feedback file lacks: $want"; fail=1; }
done
for word in Ambergrist Larkspindle; do
  if grep -qi "$word" "$OUT/rhylotic-feedback.txt"; then echo "The feedback file has the note's word: $word"; fail=1; fi
done
[ $fail -eq 0 ] && echo "Feedback file: complete, and no note text."
exit $fail
