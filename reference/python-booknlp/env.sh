# shellcheck shell=bash
# Shared environment for setup.sh and run.sh. Source it; do not execute it.
#
# It resolves $RUN (default: <repo>/.work/python-booknlp, git-ignored) and points HOME,
# TMPDIR and every cache that uv, pip, Hugging Face, torch, spaCy or Python could use at
# directories inside $RUN, so that nothing is read from or written to the real home
# directory (no ~/.cache, no ~/.local, no ~/booknlp_models).
#
# Overridable before sourcing:
#   RUN            isolated work directory (absolute path)
#   BOOKNLP_CLONE  read-only clone of github.com/booknlp/booknlp (default: <repo>/../booknlp)

if [ -z "${BASH_VERSION:-}" ] || [ -z "${BASH_SOURCE[0]:-}" ]; then
    echo "env.sh: must be sourced from bash (setup.sh / run.sh do this)" >&2
    return 2 2>/dev/null || exit 2
fi
LITNLP_PYREF_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd -P)"
LITNLP_REPO_ROOT="$(cd "$LITNLP_PYREF_DIR/../.." && pwd -P)"
RUN="${RUN:-$LITNLP_REPO_ROOT/.work/python-booknlp}"
BOOKNLP_CLONE="${BOOKNLP_CLONE:-$LITNLP_REPO_ROOT/../booknlp}"

# Pinned upstream revision: booknlp 1.0.7 + the 2024-07-12 model-URL fix.
BOOKNLP_REV=3d900fc2224e55960c3363826ae28539b77b4204
# Exact uv-managed CPython used for the recorded runs.
LITNLP_PYTHON_VERSION=3.10.22

case "$RUN" in
    /*) ;;
    *) echo "env.sh: RUN must be an absolute path" >&2; return 2 2>/dev/null || exit 2 ;;
esac
if [ "$RUN" = "/" ] || [ "$RUN" = "${HOME:-/}" ] || [ "${RUN%/}" = "${HOME%/}" ]; then
    echo "env.sh: refusing RUN=$RUN (must be a dedicated directory)" >&2
    return 2 2>/dev/null || exit 2
fi

export RUN BOOKNLP_CLONE BOOKNLP_REV LITNLP_PYTHON_VERSION LITNLP_REPO_ROOT LITNLP_PYREF_DIR

# Everything that might default to the home directory now lands in $RUN.
export HOME="$RUN/home"
export TMPDIR="$RUN/tmp"
export XDG_CACHE_HOME="$RUN/xdg/cache"
export XDG_DATA_HOME="$RUN/xdg/data"
export XDG_CONFIG_HOME="$RUN/xdg/config"
export XDG_STATE_HOME="$RUN/xdg/state"

# uv: cache, managed CPython, and no user/system uv.toml.
export UV_CACHE_DIR="$RUN/uv-cache"
export UV_PYTHON_INSTALL_DIR="$RUN/python"
export UV_PYTHON_BIN_DIR="$RUN/python/bin"
export UV_PYTHON_INSTALL_BIN=0
export UV_TOOL_DIR="$RUN/uv-tools"
export UV_TOOL_BIN_DIR="$RUN/uv-tools/bin"
export UV_NO_CONFIG=1
export UV_MANAGED_PYTHON=1
export UV_NO_PROGRESS=1
# Downloads are off unless setup.sh explicitly turns them on.
export UV_OFFLINE=1
export UV_PYTHON_DOWNLOADS=never

# pip is not used, but keep it contained if anything shells out to it.
export PIP_CACHE_DIR="$RUN/pip-cache"
export PIP_CONFIG_FILE=/dev/null
export PIP_DISABLE_PIP_VERSION_CHECK=1

# Hugging Face / torch / misc caches.
export HF_HOME="$RUN/hf-cache"
export HF_HUB_DISABLE_TELEMETRY=1
export HF_HUB_DISABLE_IMPLICIT_TOKEN=1
export HF_HUB_OFFLINE=1
export TRANSFORMERS_OFFLINE=1
export TORCH_HOME="$RUN/torch-cache"
export MPLCONFIGDIR="$RUN/xdg/mpl"
export DO_NOT_TRACK=1

# Python: no user site, no inherited path tweaks (scripts also run with -I).
export PYTHONNOUSERSITE=1
unset PYTHONPATH PYTHONHOME PYTHONSTARTUP VIRTUAL_ENV CONDA_PREFIX 2>/dev/null || true

LITNLP_VENV="$RUN/.venv"
LITNLP_PY="$LITNLP_VENV/bin/python"
export LITNLP_VENV LITNLP_PY

mkdir -p "$HOME" "$TMPDIR" "$XDG_CACHE_HOME" "$XDG_DATA_HOME" "$XDG_CONFIG_HOME" "$XDG_STATE_HOME" \
    "$UV_CACHE_DIR" "$UV_PYTHON_INSTALL_DIR" "$HF_HOME" "$TORCH_HOME" "$MPLCONFIGDIR" "$PIP_CACHE_DIR"
