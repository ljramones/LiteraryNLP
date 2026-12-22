#!/usr/bin/env bash
# Regenerate runs/run-metadata.json and runs/pip-freeze.txt from $RUN and runs/logs (offline).
set -euo pipefail
# shellcheck source=env.sh
source "$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd -P)/env.sh"
cd "$LITNLP_REPO_ROOT"
exec "$LITNLP_PY" -I -X utf8 "$LITNLP_PYREF_DIR/collect_metadata.py"
