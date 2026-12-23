#!/usr/bin/env bash
# Captures every read-only CLI output of one build, with stdout, stderr and the exit code kept apart.
#
#   scripts/lit002a/capture-cli.sh <core-jar> <out-dir> <books-dir> [java options...]
#
# <books-dir> must hold syn20k/syn100k/syn300k.book.json (scripts/equivalence/MakeBooks.java). The five
# invented fixture stories are read from the repository. Extra arguments are passed to every JVM, for
# example -Duser.language=tr -Duser.country=TR. Each command runs in a fresh JVM.
# Files: <book>.<command>.out, .err, .exit, plus <book>.retrospective.json written by --out.
set -euo pipefail
here="$(cd "$(dirname "$0")" && pwd)"
repo="$(cd "$here/../.." && pwd)"
jar="$1"; out="$2"; books="$3"; shift 3
mkdir -p "$out"
J=(java "$@" -jar "$jar")
cap() {
  local name="$1"; shift
  set +e
  "${J[@]}" "$@" > "$out/$name.out" 2> "$out/$name.err"
  echo $? > "$out/$name.exit"
  set -e
}
for b in "$books/syn20k.book.json" "$books/syn100k.book.json" "$books/syn300k.book.json" \
         "$repo/fixtures/dev/lantern-ferry.book.json" "$repo/fixtures/confirmation/salt-clerk.book.json" \
         "$repo/fixtures/independent/tidewell-log.book.json" "$repo/fixtures/independent/heron-at-saltmarrow.book.json" \
         "$repo/fixtures/independent/bread-before-kings.book.json"; do
  n="$(basename "$b" .book.json)"
  extra=()
  [ "$n" = "lantern-ferry" ] && extra=(--setting "$repo/fixtures/dev/lantern-ferry.setting.json")
  cap "$n.analyze" analyze "$b"
  cap "$n.analyze-faithful" analyze "$b" --mode faithful
  cap "$n.first-reading" first-reading "$b"
  cap "$n.retrospective" retrospective "$b" ${extra[@]+"${extra[@]}"} --out "$out/$n.retrospective.json"
  cap "$n.check" check "$b" ${extra[@]+"${extra[@]}"}
  cap "$n.questions-json" questions "$b" ${extra[@]+"${extra[@]}"} --json --top 100000 --effects 3
  cap "$n.questions" questions "$b" ${extra[@]+"${extra[@]}"} --top 100000 --effects 3
done
