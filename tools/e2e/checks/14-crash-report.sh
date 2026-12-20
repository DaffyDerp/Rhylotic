#!/usr/bin/env bash
# After journey 14: the crash report the app kept (the second crash's, shared, not dismissed) has the
# stack trace, the thread, the app and phone and the recent log, and none of the open note's words.
set -u
OUT=$1; mkdir -p "$OUT"
PKG=com.daffyderp.rhylotic
adb shell "run-as $PKG cat files/crash/last-crash.txt" > "$OUT/last-crash.txt" 2>&1
fail=0
for want in "Rhylotic crash report" "== Stack trace ==" "Thread: main" "App: Rhylotic" "Android: " "== Recent app log" "Nav: notes"; do
  grep -qF "$want" "$OUT/last-crash.txt" || { echo "The report lacks: $want"; fail=1; }
done
for word in Wintermoth Copperline thimbles; do
  if grep -qi "$word" "$OUT/last-crash.txt"; then echo "The report has the note's word: $word"; fail=1; fi
done
grep -qE "RemoteServiceException|CrashedByAdb" "$OUT/last-crash.txt" || { echo "The report lacks the adb-induced crash"; fail=1; }
[ $fail -eq 0 ] && echo "Crash report: complete, and no note text ($(wc -l < "$OUT/last-crash.txt") lines)."
exit $fail
