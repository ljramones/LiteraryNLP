#!/usr/bin/env bash
# Output equivalence of two builds of the core (used for the LIT-002 step 6 optimizations).
#
#   scripts/equivalence/check.sh <classes-before> <classes-after> [work-dir]
#
# Runs every read-only CLI command (analyze, first-reading, retrospective --out, check,
# questions --json --top all) on three synthetic books (20k, 100k, 300k words) and the five
# invented fixture stories, with both builds, then compares: byte for byte, and for
# `questions --json` (whose member order varies by JVM launch in 0.1.0, see CHARACTERIZATION.md)
# as parsed JSON values. Exit 0 only when every output is equal.
set -euo pipefail
here="$(cd "$(dirname "$0")" && pwd)"
repo="$(cd "$here/../.." && pwd)"
before="$1"; after="$2"; work="${3:-$repo/.work/equivalence}"
mkdir -p "$work"
java -cp "$before" "$here/MakeBooks.java" "$work"
run() {
  local cls="$1" out="$2"
  mkdir -p "$out"
  for b in "$work/syn20k.book.json" "$work/syn100k.book.json" "$work/syn300k.book.json" \
           "$repo/fixtures/dev/lantern-ferry.book.json" "$repo/fixtures/confirmation/salt-clerk.book.json" \
           "$repo/fixtures/independent/tidewell-log.book.json" "$repo/fixtures/independent/heron-at-saltmarrow.book.json" \
           "$repo/fixtures/independent/bread-before-kings.book.json"; do
    n="$(basename "$b" .book.json)"
    extra=()
    [ "$n" = "lantern-ferry" ] && extra=(--setting "$repo/fixtures/dev/lantern-ferry.setting.json")
    M=(java -cp "$cls" org.dynamisengine.literarynlp.cli.Main)
    "${M[@]}" analyze "$b" > "$out/$n.analyze" 2>&1
    "${M[@]}" first-reading "$b" > "$out/$n.first-reading" 2>&1
    "${M[@]}" retrospective "$b" ${extra[@]+"${extra[@]}"} --out "$out/$n.retrospective.json" > "$out/$n.retrospective" 2>&1
    "${M[@]}" check "$b" ${extra[@]+"${extra[@]}"} > "$out/$n.check" 2>&1
    "${M[@]}" questions "$b" ${extra[@]+"${extra[@]}"} --json --top 100000 --effects 3 > "$out/$n.questions" 2>&1
  done
}
rm -rf "$work/out-before" "$work/out-after"
run "$before" "$work/out-before"
run "$after" "$work/out-after"
python3 -I "$here/compare.py" "$work/out-before" "$work/out-after"
