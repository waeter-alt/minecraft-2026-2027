#!/usr/bin/env bash
# Banc des builds dans un vrai client caché et muet (voir banc_client.py). Depuis mod/ :
#   ONESHOT_TIMEOUT=3600 bash ~/.claude/skills/oneshot/heavy.sh "client builds" -- bash tools/essais_builds/client.sh [barre armes direct roulade | roulade:frost_2_2,…]
# Sorties : run/essais_builds/ (ordres, images, outbox-Essai_builds.txt, releve.txt).
set -euo pipefail
cd "$(dirname "$0")/../.."
O=run/client/options.txt; SON='^soundCategory_master:'
NEUF=0; [ -f "$O" ] || NEUF=1
VOLUME="$(grep "$SON" "$O" 2>/dev/null || true)"
fin() {
  rm -rf "run/client/saves/Essai_builds" "run/client1/saves/Essai_builds"
  # Le volume de Duncan, pas tout le fichier : ses autres réglages ont pu changer pendant le banc
  if [ "$NEUF" = 1 ]; then rm -f "$O"; return; fi
  sed -i "/$SON/d" "$O"
  [ -z "$VOLUME" ] || printf '%s\n' "$VOLUME" >> "$O"
}
trap fin EXIT
python -X utf8 tools/essais_builds/banc_client.py preparer "$@"
touch "$O"
sed -i "/$SON/d" "$O" && echo 'soundCategory_master:0.0' >> "$O"
bash tools/pilote_essai.sh Essai_builds run/essais_builds/ordres.txt run/essais_builds Essai_builds
python -X utf8 tools/essais_builds/banc_client.py lire run/essais_builds/outbox-Essai_builds.txt > run/essais_builds/releve.txt
