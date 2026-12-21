#!/usr/bin/env bash
# Prints the Gradle --tests filters for one share of the app's test classes.
#   tools/ci/app-test-shard.sh <shard 1..n> <n>
# Every file under app/src/test that holds a @Test is dealt out in turn, so a new class is always
# in exactly one share and none can be left out by accident.
set -euo pipefail
cd "$(dirname "$0")/../.."
shard=$1; total=$2; i=0
while read -r f; do
  if [ $(( i % total + 1 )) -eq "$shard" ]; then printf -- '--tests *.%s ' "$(basename "$f" .kt)"; fi
  i=$((i+1))
done < <(grep -rl --include='*.kt' '@Test' app/src/test | LC_ALL=C sort)
