#!/usr/bin/env bash
# Opt-in ONNX parity tooling for the optional literarynlp-onnx module.
#
# Creates an isolated Python environment in .work/onnx-parity (pinned tokenizers, onnxruntime and
# numpy from scripts/onnx-parity/requirements.lock) and regenerates the commit-ready reference file
# literarynlp-onnx/src/test/resources/parity/minilm-reference.json from a LOCAL all-MiniLM-L6-v2
# ONNX export, plus the character-class table the Java tokenizer reads
# (literarynlp-onnx/src/main/resources/.../bert-char-classes.txt). It never downloads model weights. Python packages are downloaded only when
# LITNLP_ALLOW_DOWNLOADS=1 is set; without it the script uses an environment that already exists.
#
# Usage (from anywhere):
#   LITNLP_ALLOW_DOWNLOADS=1 scripts/setup-onnx-parity.sh            # create venv if needed, generate
#   scripts/setup-onnx-parity.sh                                     # regenerate with the existing venv
#   LITNLP_ALLOW_DOWNLOADS=1 scripts/setup-onnx-parity.sh --lock     # re-resolve the pinned lock file
#   scripts/setup-onnx-parity.sh --check                             # verify environment and model only
#
# Environment:
#   LITNLP_ALLOW_DOWNLOADS=1   permit package downloads from PyPI (opt-in)
#   LITERARYNLP_ONNX_MODEL_DIR model directory (LITNLP_ONNX_MODEL_DIR is also read; default: the Chroma
#                              library's cache, $HOME/.cache/chroma/onnx_models/all-MiniLM-L6-v2/onnx)
#   LITNLP_PARITY_PYTHON       interpreter request for uv (default: first of 3.14 3.13 3.12 found locally)
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
HERE_REL="scripts/onnx-parity"
WORK="$ROOT/.work/onnx-parity"
VENV="$WORK/venv"
MODEL_DIR="${LITERARYNLP_ONNX_MODEL_DIR:-${LITNLP_ONNX_MODEL_DIR:-$HOME/.cache/chroma/onnx_models/all-MiniLM-L6-v2/onnx}}"
OUT_REL="literarynlp-onnx/src/test/resources/parity/minilm-reference.json"
BOOK_REL="fixtures/dev/lantern-ferry.book.json"
CLASSES_REL="literarynlp-onnx/src/main/resources/org/dynamisengine/literarynlp/onnx/bert-char-classes.txt"

# Keep every cache, interpreter and config lookup inside .work/onnx-parity.
export UV_CACHE_DIR="$WORK/uv-cache"
export UV_PYTHON_INSTALL_DIR="$WORK/python"
export UV_PYTHON_DOWNLOADS=never
export UV_NO_CONFIG=1
export PIP_CONFIG_FILE=/dev/null
export PYTHONNOUSERSITE=1
export HF_HOME="$WORK/hf-home"
export HF_HUB_OFFLINE=1
export TOKENIZERS_PARALLELISM=false

MODE="generate"
case "${1:-}" in
    "") ;;
    --lock) MODE="lock" ;;
    --check) MODE="check" ;;
    -h|--help) sed -n '2,21p' "$0"; exit 0 ;;
    *) echo "unknown argument: $1 (try --help)" >&2; exit 2 ;;
esac

allow_downloads() {
    [ "${LITNLP_ALLOW_DOWNLOADS:-0}" = "1" ]
}

need_downloads() {
    if ! allow_downloads; then
        echo "error: $1 needs package downloads from PyPI." >&2
        echo "       Re-run with LITNLP_ALLOW_DOWNLOADS=1 to opt in (Python packages only; no model weights)." >&2
        exit 3
    fi
}

command -v uv >/dev/null 2>&1 || { echo "error: uv is required (https://docs.astral.sh/uv/)" >&2; exit 4; }

for f in model.onnx tokenizer.json vocab.txt config.json tokenizer_config.json special_tokens_map.json; do
    if [ ! -f "$MODEL_DIR/$f" ]; then
        echo "error: $f not found in the model directory ($MODEL_DIR)." >&2
        echo "       This script never downloads weights; point LITERARYNLP_ONNX_MODEL_DIR at a local export." >&2
        exit 5
    fi
done

pick_python() {
    if [ -n "${LITNLP_PARITY_PYTHON:-}" ]; then
        echo "$LITNLP_PARITY_PYTHON"
        return
    fi
    for v in 3.14 3.13 3.12; do
        if uv python find "$v" >/dev/null 2>&1; then
            echo "$v"
            return
        fi
    done
    echo "error: no local Python 3.12-3.14 found (set LITNLP_PARITY_PYTHON)" >&2
    exit 6
}

mkdir -p "$WORK"
cd "$ROOT"

if [ "$MODE" = "lock" ] || [ ! -f "$HERE_REL/requirements.lock" ]; then
    need_downloads "resolving $HERE_REL/requirements.lock"
    PY_REQ="$(pick_python)" || exit 6
    uv pip compile "$HERE_REL/requirements.in" --python "$PY_REQ" --universal --python-version 3.12 \
        --generate-hashes \
        --no-config --custom-compile-command "scripts/setup-onnx-parity.sh --lock" \
        --output-file "$HERE_REL/requirements.lock"
    [ "$MODE" = "lock" ] && { echo "lock written: $HERE_REL/requirements.lock"; exit 0; }
fi

LOCK_SHA="$(shasum -a 256 "$HERE_REL/requirements.lock" | cut -d' ' -f1)"
STAMP="$VENV/.literarynlp-lock-sha256"
if [ ! -x "$VENV/bin/python" ] || [ ! -f "$STAMP" ] || [ "$(cat "$STAMP")" != "$LOCK_SHA" ]; then
    if [ "$MODE" = "check" ]; then
        echo "parity environment missing or stale: run with LITNLP_ALLOW_DOWNLOADS=1" >&2
        exit 7
    fi
    need_downloads "creating $VENV"
    PY_REQ="$(pick_python)" || exit 6
    rm -rf "$VENV"
    uv venv --no-config --python "$PY_REQ" "$VENV"
    uv pip sync --no-config --python "$VENV/bin/python" --require-hashes "$HERE_REL/requirements.lock"
    echo "$LOCK_SHA" > "$STAMP"
fi

"$VENV/bin/python" -I -c '
import platform, sys
import numpy, onnxruntime, tokenizers
print("python", platform.python_version(), platform.machine(), platform.system(), platform.mac_ver()[0])
print("tokenizers", tokenizers.__version__)
print("onnxruntime", onnxruntime.__version__)
print("numpy", numpy.__version__)
' | tee "$WORK/versions.txt"
echo "requirements.lock sha256 $LOCK_SHA" >> "$WORK/versions.txt"

if [ "$MODE" = "check" ]; then
    echo "parity environment OK"
    exit 0
fi

"$VENV/bin/python" -I "$ROOT/$HERE_REL/make_reference.py" \
    --model-dir "$MODEL_DIR" \
    --book "$ROOT/$BOOK_REL" --book-label "$BOOK_REL" \
    --out "$ROOT/$OUT_REL" \
    --class-table "$ROOT/$CLASSES_REL"
echo "reference written: $OUT_REL"
echo "character classes written: $CLASSES_REL"
