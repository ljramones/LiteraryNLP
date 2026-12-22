#!/usr/bin/env bash
# Isolated, reproducible setup of Python BookNLP 1.0.7 (git 3d900fc) with the "small" model,
# used only as a reference to compare the Java library against.
#
#   reference/python-booknlp/setup.sh                            # verify / finish an existing setup, offline
#   LITNLP_ALLOW_DOWNLOADS=1 reference/python-booknlp/setup.sh   # allowed to download what is missing
#
# Everything is created under $RUN (default <repo>/.work/python-booknlp, git-ignored); see env.sh.
# Outside $RUN this script only READS: the BookNLP clone (via `git archive`) and the files in
# this directory. It never installs anything globally and never uploads anything.
#
# What it may download (only with LITNLP_ALLOW_DOWNLOADS=1, only if missing):
#   1. uv-managed CPython $LITNLP_PYTHON_VERSION                -> $RUN/python
#   2. PyPI wheels pinned with sha256 in requirements.lock
#      + en_core_web_sm-3.7.1 wheel (GitHub release, hashed)    -> $RUN/uv-cache, $RUN/.venv
#   3. the three BookNLP small model files over HTTPS            -> $RUN/models  (sha256: models.sha256)
#   4. google/bert_uncased_L-{2,4,8}_H-256_A-4 from the HF Hub   -> $RUN/hf-cache (pins: hf-snapshots.txt,
#                                                                   hf-files.sha256)
# It is idempotent: anything present and verified is left alone.
set -euo pipefail

# shellcheck source=env.sh
source "$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd -P)/env.sh"

ALLOW="${LITNLP_ALLOW_DOWNLOADS:-0}"
MODEL_BASE_URL="https://people.ischool.berkeley.edu/~dbamman/booknlp_models"
LOCK="$LITNLP_PYREF_DIR/requirements.lock"
MODELS_SHA="$LITNLP_PYREF_DIR/models.sha256"
HF_PINS="$LITNLP_PYREF_DIR/hf-snapshots.txt"
HF_FILES_SHA="$LITNLP_PYREF_DIR/hf-files.sha256"
SRC="$RUN/src"
MODELS="$RUN/models"

log() { printf '[setup] %s\n' "$*" >&2; }
die() { printf '[setup] ERROR: %s\n' "$*" >&2; exit 1; }
# Logs show $RUN instead of the absolute path.
redact() { sed -e "s#${RUN}#\$RUN#g"; }

# Called before any step that needs the network. Refuses unless downloads were allowed.
allow_network() {
    if [ "$ALLOW" != "1" ]; then
        die "$1 is missing and would have to be downloaded. Re-run with LITNLP_ALLOW_DOWNLOADS=1 to allow downloads into \$RUN."
    fi
    unset UV_OFFLINE
    export UV_PYTHON_DOWNLOADS=automatic
}

for tool in uv git tar curl shasum; do
    command -v "$tool" >/dev/null 2>&1 || die "required tool not found on PATH: $tool"
done
for f in "$LOCK" "$MODELS_SHA" "$HF_PINS" "$HF_FILES_SHA"; do
    [ -f "$f" ] || die "missing checked-in file: ${f#"$LITNLP_REPO_ROOT"/}"
done
log "RUN=${RUN#"$LITNLP_REPO_ROOT"/} (downloads allowed: $([ "$ALLOW" = 1 ] && echo yes || echo no))"
mkdir -p "$RUN/out" "$MODELS"

# --- 1. BookNLP source: pristine export of the pinned commit (the clone is only read) -------------
git -C "$BOOKNLP_CLONE" cat-file -e "${BOOKNLP_REV}^{commit}" 2>/dev/null \
    || die "BookNLP clone at \$BOOKNLP_CLONE does not contain commit $BOOKNLP_REV"
if [ "$(cat "$SRC/.litnlp-booknlp-rev" 2>/dev/null || true)" != "$BOOKNLP_REV" ]; then
    log "exporting booknlp $BOOKNLP_REV -> \$RUN/src"
    rm -rf "${RUN:?}/src"
    mkdir -p "$SRC"
    git -C "$BOOKNLP_CLONE" archive "$BOOKNLP_REV" | tar -x -C "$SRC"
    echo "$BOOKNLP_REV" > "$SRC/.litnlp-booknlp-rev"
else
    log "booknlp source already exported at $BOOKNLP_REV"
fi

# --- 2. uv-managed CPython inside $RUN/python ------------------------------------------------------
if ! uv python find "$LITNLP_PYTHON_VERSION" >/dev/null 2>&1; then
    allow_network "CPython $LITNLP_PYTHON_VERSION"
    log "installing uv-managed CPython $LITNLP_PYTHON_VERSION into \$RUN/python"
    uv python install --no-bin "$LITNLP_PYTHON_VERSION" 2>&1 | redact >&2
    export UV_OFFLINE=1 UV_PYTHON_DOWNLOADS=never
fi

# --- 3. virtual environment ---------------------------------------------------------------------------
venv_version="$("$LITNLP_PY" -I -c 'import platform; print(platform.python_version())' 2>/dev/null || true)"
if [ "$venv_version" != "$LITNLP_PYTHON_VERSION" ]; then
    log "creating venv \$RUN/.venv (Python $LITNLP_PYTHON_VERSION)"
    uv venv --clear --python "$LITNLP_PYTHON_VERSION" "$LITNLP_VENV" 2>&1 | redact >&2
else
    log "venv present (Python $venv_version)"
fi

# --- 4. locked packages (sha256-verified) ------------------------------------------------------------
# sync makes the venv exactly the lock; it removes booknlp, which step 5 puts back.
# First try offline (everything already in $RUN/uv-cache); only then, if allowed, online.
sync_log="$TMPDIR/uv-sync-offline.log"
if uv pip sync --python "$LITNLP_PY" --require-hashes "$LOCK" >"$sync_log" 2>&1; then
    redact <"$sync_log" >&2
else
    log "offline 'uv pip sync' could not satisfy requirements.lock from \$RUN/uv-cache:"
    redact <"$sync_log" | sed 's/^/[setup]   | /' >&2
    allow_network "one or more locked Python packages"
    log "downloading locked packages"
    uv pip sync --python "$LITNLP_PY" --require-hashes "$LOCK" 2>&1 | redact >&2
    export UV_OFFLINE=1
fi

# --- 5. BookNLP itself, without its declared deps (tensorflow is never imported) ---------------------
# Built without isolation from the venv's own setuptools/wheel, so no extra downloads.
uv pip install --python "$LITNLP_PY" --no-deps --no-build-isolation --reinstall-package booknlp "$SRC" 2>&1 | redact >&2
rm -rf "${RUN:?}/src/build" "${RUN:?}/src/booknlp.egg-info"

# --- 6. BookNLP small model files: HTTPS only, verified against models.sha256 -------------------------
while read -r sha name; do
    [ -n "${name:-}" ] || continue
    target="$MODELS/$name"
    if [ ! -f "$target" ]; then
        allow_network "model file $name"
        log "downloading $name"
        curl -q --fail --location --proto '=https' --proto-redir '=https' --tlsv1.2 --retry 3 \
            --silent --show-error -o "$target.part" "$MODEL_BASE_URL/$name"
        got="$(shasum -a 256 "$target.part" | cut -d' ' -f1)"
        if [ "$got" != "$sha" ]; then
            rm -f "$target.part"
            die "sha256 mismatch for downloaded $name: got $got, expected $sha"
        fi
        mv "$target.part" "$target"
    fi
done < "$MODELS_SHA"
(cd "$MODELS" && shasum -a 256 -c "$MODELS_SHA" >&2) || die "model checksum verification failed in \$RUN/models"

# --- 7. Hugging Face base models (tokenizer vocab + config; weights are overwritten by BookNLP) -----
hf_ok() {
    local repo="$1" commit="$2" dir
    dir="$HF_HOME/hub/models--${repo//\//--}"
    [ "$(cat "$dir/refs/main" 2>/dev/null || true)" = "$commit" ] || return 1
    local f
    for f in config.json vocab.txt pytorch_model.bin; do
        [ -f "$dir/snapshots/$commit/$f" ] || return 1
    done
}
missing_hf=()
while read -r repo commit; do
    case "$repo" in ''|'#'*) continue ;; esac
    hf_ok "$repo" "$commit" || missing_hf+=("$repo")
done < "$HF_PINS"
if [ "${#missing_hf[@]}" -gt 0 ]; then
    allow_network "Hugging Face base model(s) ${missing_hf[*]}"
    log "fetching ${missing_hf[*]} (revision main) into \$RUN/hf-cache"
    HF_HUB_OFFLINE=0 TRANSFORMERS_OFFLINE=0 \
        "$LITNLP_PY" -I "$LITNLP_PYREF_DIR/prefetch_hf.py" "${missing_hf[@]}" 2>&1 | redact >&2
    while read -r repo commit; do
        case "$repo" in ''|'#'*) continue ;; esac
        hf_ok "$repo" "$commit" || die "$repo: main no longer resolves to pinned commit $commit (see \$HF_HOME/hub)"
    done < "$HF_PINS"
fi
(cd "$HF_HOME/hub" && shasum -a 256 -c "$HF_FILES_SHA" >&2) || die "HF file checksum verification failed"

# --- 8. offline smoke test: every artefact loads with the network disabled ---------------------------
log "offline smoke test"
HF_HUB_OFFLINE=1 TRANSFORMERS_OFFLINE=1 "$LITNLP_PY" -I -X utf8 - "$HF_PINS" <<'PY' 2>&1 | redact >&2
import platform, sys
import numpy, spacy, tokenizers, torch, transformers
from importlib.metadata import version
from transformers import BertModel, BertTokenizer
transformers.logging.set_verbosity_error()
repos = [l.split()[0] for l in open(sys.argv[1], encoding="utf-8") if l.strip() and not l.startswith("#")]
for r in repos:
    BertTokenizer.from_pretrained(r, do_lower_case=False, do_basic_tokenize=False)
    BertModel.from_pretrained(r)
spacy.load("en_core_web_sm", disable=["ner"])
import booknlp.booknlp  # noqa: F401
print("python", platform.python_version(), platform.machine())
for p in ("booknlp", "torch", "transformers", "tokenizers", "huggingface-hub", "numpy", "spacy",
          "en-core-web-sm", "setuptools"):
    print(" ", p, version(p))
PY
log "ok: \$RUN is ready; run reference/python-booknlp/run.sh <input.txt> <outdir>"
