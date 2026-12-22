#!/usr/bin/env bash
# Run Python BookNLP 1.0.7 (git 3d900fc), small model, on one UTF-8 text file, fully OFFLINE,
# timed with /usr/bin/time -l (macOS: wall time + maximum resident set size).
#
#   reference/python-booknlp/run.sh <input.txt> <output_dir> [book_id]
#
# book_id defaults to the input file name without ".txt". Writes into <output_dir>:
#   <book_id>.{tokens,entities,quotes,supersense,book,book.html}   BookNLP outputs (untouched)
#   <book_id>.stdout.log / .stderr.log   process output; absolute $RUN / repo paths redacted
#   <book_id>.time.txt                   raw /usr/bin/time -l report
#   <book_id>.run-info.txt               command, UTC start/end, exit status, offline flags
# Requires a completed setup.sh. Reads only the input file and $RUN; writes only <output_dir>.
set -euo pipefail

# shellcheck source=env.sh
source "$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd -P)/env.sh"

die() { printf '[run] ERROR: %s\n' "$*" >&2; exit 1; }
[ $# -ge 2 ] && [ $# -le 3 ] || die "usage: run.sh <input.txt> <output_dir> [book_id]"
[ -f "$1" ] || die "input file not found: $1"
[ -x "$LITNLP_PY" ] || die "\$RUN/.venv missing; run setup.sh first"
[ -x /usr/bin/time ] || die "/usr/bin/time not found"

# Absolute paths first (relative to the caller's cwd), then shown repo-relative where possible.
abspath() { (cd "$(dirname "$1")" && printf '%s/%s\n' "$(pwd -P)" "$(basename "$1")"); }
show() {
    case "$1" in
        "$LITNLP_REPO_ROOT"/*) printf '%s\n' "${1#"$LITNLP_REPO_ROOT"/}" ;;
        *) printf '%s\n' "$1" ;;
    esac
}
mkdir -p "$2"
INPUT="$(show "$(abspath "$1")")"
OUTDIR="$(show "$(abspath "$2")")"
MODEL_PATH="$(show "$RUN/models")"
BOOK_ID="${3:-$(basename "$1" .txt)}"
DRIVER="$(show "$LITNLP_PYREF_DIR/run_small.py")"

# Offline: nothing may reach the network during a measured run.
export HF_HUB_OFFLINE=1 TRANSFORMERS_OFFLINE=1 UV_OFFLINE=1

# Run from the repository root so BookNLP's printed model_params contain relative paths only.
cd "$LITNLP_REPO_ROOT"
for name in $(cut -d' ' -f3 "$LITNLP_PYREF_DIR/models.sha256"); do
    [ -f "$MODEL_PATH/$name" ] || die "model file missing: $MODEL_PATH/$name (run setup.sh)"
done

PY_SHOWN="$(show "$LITNLP_PY")"
CMD=(/usr/bin/time -l -o "$OUTDIR/$BOOK_ID.time.txt"
     "$PY_SHOWN" -I -X utf8 "$DRIVER" "$MODEL_PATH" "$INPUT" "$OUTDIR" "$BOOK_ID")

redact() { sed -e "s#${RUN}#\$RUN#g" -e "s#${LITNLP_REPO_ROOT}#<repo>#g"; }

started="$(date -u +%Y-%m-%dT%H:%M:%SZ)"
set +e
"${CMD[@]}" >"$OUTDIR/$BOOK_ID.stdout.raw" 2>"$OUTDIR/$BOOK_ID.stderr.raw"
status=$?
set -e
ended="$(date -u +%Y-%m-%dT%H:%M:%SZ)"

redact <"$OUTDIR/$BOOK_ID.stdout.raw" >"$OUTDIR/$BOOK_ID.stdout.log"
redact <"$OUTDIR/$BOOK_ID.stderr.raw" >"$OUTDIR/$BOOK_ID.stderr.log"
rm -f "$OUTDIR/$BOOK_ID.stdout.raw" "$OUTDIR/$BOOK_ID.stderr.raw"

{
    echo "cwd=<repo>"
    echo "command=${CMD[*]}"
    echo "started_utc=$started"
    echo "ended_utc=$ended"
    echo "exit_status=$status"
    echo "HF_HUB_OFFLINE=$HF_HUB_OFFLINE TRANSFORMERS_OFFLINE=$TRANSFORMERS_OFFLINE"
} >"$OUTDIR/$BOOK_ID.run-info.txt"

real="$(awk '/ real /{print $1}' "$OUTDIR/$BOOK_ID.time.txt")"
rss="$(awk '/maximum resident set size/{print $1}' "$OUTDIR/$BOOK_ID.time.txt")"
printf '[run] %s: exit=%s wall=%ss maxrss=%s bytes -> %s\n' "$BOOK_ID" "$status" "$real" "$rss" "$OUTDIR" >&2
exit "$status"
