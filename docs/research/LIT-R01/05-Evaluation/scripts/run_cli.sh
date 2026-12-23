#!/bin/bash
# Runs the LiteraryNLP command-line reader over every generated book, for one compiled snapshot.
# Usage: run_cli.sh <classes-dir> <inputs-dir> <raw-out-dir> <label>
# Commands: analyze, first-reading, retrospective, check, questions --json. Every stdout, stderr and exit
# code is kept. Nothing is retried, and a first run is never overwritten (the script refuses an existing
# output directory).
set -u
CP="$1"; IN="$2"; OUT="$3/$4"; LABEL="$4"
if [ -e "$OUT" ]; then echo "refusing to overwrite $OUT"; exit 3; fi
mkdir -p "$OUT"
MAIN=org.dynamisengine.literarynlp.cli.Main
for b in "$IN"/*.book.json; do
  n=$(basename "$b" .book.json)
  extra=()
  if [ -f "$IN/$n.setting.json" ]; then extra=(--setting "$IN/$n.setting.json"); fi
  for cmd in analyze first-reading retrospective check questions; do
    args=("$cmd" "$b")
    case "$cmd" in
      questions) args+=(--json --top 20 ${extra[@]+"${extra[@]}"});;
      retrospective|check) args+=(${extra[@]+"${extra[@]}"});;
    esac
    java -cp "$CP" "$MAIN" "${args[@]}" > "$OUT/$n.$cmd.out" 2> "$OUT/$n.$cmd.err"
    echo "$LABEL $n $cmd exit=$?" >> "$OUT/EXIT-CODES.txt"
    # The setting variant of X7 runs again without the setting, so both conditions are recorded.
    if [ ${#extra[@]} -gt 0 ] && [ "$cmd" != analyze ] && [ "$cmd" != first-reading ]; then
      java -cp "$CP" "$MAIN" "$cmd" "$b" $( [ "$cmd" = questions ] && echo "--json --top 20" ) > "$OUT/$n.nosetting.$cmd.out" 2> "$OUT/$n.nosetting.$cmd.err"
      echo "$LABEL $n.nosetting $cmd exit=$?" >> "$OUT/EXIT-CODES.txt"
    fi
  done
done
