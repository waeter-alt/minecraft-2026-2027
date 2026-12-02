#!/usr/bin/env bash
# Régénère tous les livrables du lot A puis lance check_assets.py (voir build_all.py).
set -euo pipefail
HERE="$(cd "$(dirname "$0")" && pwd)"
exec python "$HERE/build_all.py" "$@"
