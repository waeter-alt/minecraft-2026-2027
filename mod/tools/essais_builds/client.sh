#!/usr/bin/env bash
# Banc des builds dans un vrai client caché et muet (voir banc_client.py). Depuis mod/ :
#   ONESHOT_TIMEOUT=3600 bash ~/.claude/skills/oneshot/heavy.sh "client builds" -- bash tools/essais_builds/client.sh [barre armes direct roulade | roulade:frost_2_2,…]
# Sorties : run/essais_builds/ (ordres, images, outbox-Essai_builds.txt, releve.txt).
set -euo pipefail
cd "$(dirname "$0")/../.."
trap 'rm -rf "run/client/saves/Essai_builds" "run/client1/saves/Essai_builds"' EXIT
python -X utf8 tools/essais_builds/banc_client.py preparer "$@"
touch run/client/options.txt
sed -i '/^soundCategory_master:/d' run/client/options.txt && echo 'soundCategory_master:0.0' >> run/client/options.txt
bash tools/pilote_essai.sh Essai_builds run/essais_builds/ordres.txt run/essais_builds Essai_builds
python -X utf8 tools/essais_builds/banc_client.py lire run/essais_builds/outbox-Essai_builds.txt > run/essais_builds/releve.txt
