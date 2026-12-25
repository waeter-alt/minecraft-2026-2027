#!/usr/bin/env bash
# Plusieurs passages de fps_banc.sh d'affilée (chacun fait un runClient : le verrou machine reconnaît ce mot).
# bash tools/fps_lot.sh "VAR=val … scénario nom" "scénario nom" …
cd "$(dirname "$0")/.."
for p in "$@"; do eval "env ${p% * *} bash tools/fps_banc.sh $(awk '{print $(NF-1), $NF}' <<< "$p")"; done
