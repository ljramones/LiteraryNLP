#!/usr/bin/env bash
# Regenerate literarynlp-eval/src/test/resources/spacy/spacy-segmentation.json with spaCy, offline.
#
#   scripts/eval-spacy/run.sh
#
# Uses the existing Python BookNLP virtual environment (.work/python-booknlp/.venv: CPython 3.10.22,
# spaCy 3.7.5, en_core_web_sm 3.7.1) read-only: nothing is installed or downloaded. HOME, TMPDIR and
# every cache point into .work/eval-spacy, and every hub/telemetry switch is set offline.
# Override the interpreter with LITNLP_SPACY_PYTHON=/path/to/python if the venv lives elsewhere.
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd -P)"
SCRIPT_DIR="$ROOT/scripts/eval-spacy"
PY="${LITNLP_SPACY_PYTHON:-$ROOT/.work/python-booknlp/.venv/bin/python}"
WORK="$ROOT/.work/eval-spacy"
OUT="$ROOT/literarynlp-eval/src/test/resources/spacy/spacy-segmentation.json"

[ -x "$PY" ] || { echo "[eval-spacy] ERROR: no Python at ${PY#"$ROOT"/}; run reference/python-booknlp/setup.sh first" >&2; exit 1; }

mkdir -p "$WORK/home" "$WORK/tmp" "$WORK/xdg/cache" "$WORK/xdg/config" "$WORK/xdg/data"
export HOME="$WORK/home" TMPDIR="$WORK/tmp"
export XDG_CACHE_HOME="$WORK/xdg/cache" XDG_CONFIG_HOME="$WORK/xdg/config" XDG_DATA_HOME="$WORK/xdg/data"
export HF_HUB_OFFLINE=1 TRANSFORMERS_OFFLINE=1 HF_HUB_DISABLE_TELEMETRY=1 HF_HOME="$WORK/xdg/cache/hf"
export PIP_NO_INDEX=1 PIP_CONFIG_FILE=/dev/null UV_OFFLINE=1 DO_NOT_TRACK=1
export PYTHONNOUSERSITE=1 PYTHONHASHSEED=0
unset PYTHONPATH PYTHONHOME PYTHONSTARTUP VIRTUAL_ENV CONDA_PREFIX 2>/dev/null || true

cd "$WORK"
"$PY" -I "$SCRIPT_DIR/segment.py" "$ROOT" "$OUT"
