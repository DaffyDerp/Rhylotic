#!/usr/bin/env bash
# After journey 8: the locked note's words must not be anywhere the app stores data in plain text
# (database and its WAL, version history, search index, undo files, caches, preferences).
set -u
OUT=$1; mkdir -p "$OUT"
PKG=com.daffyderp.rhylotic
adb shell am force-stop $PKG
hits=$(adb shell "run-as $PKG sh -c 'grep -rl \"Bluefin harbour\" . 2>/dev/null'" | tr -d '\r')
adb shell "run-as $PKG sh -c 'find . -type f'" > "$OUT/files.txt"
if [ -n "$hits" ]; then
  echo "The locked note's text is stored in plain text in:"; echo "$hits"
  echo "$hits" > "$OUT/plaintext-hits.txt"
  exit 1
fi
echo "No plain text of the locked note in $(wc -l < "$OUT/files.txt") app files."
