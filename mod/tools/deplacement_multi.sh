#!/usr/bin/env bash
# Personne ne sent un déplacement de bâtiment : serveur dédié et deux vrais clients cachés (scénario deplacement-multi). Depuis mod/ :
#   ONESHOT_SEUL=1 ONESHOT_TIMEOUT=5400 bash ~/.claude/skills/oneshot/heavy.sh "deplacer multi runPilote1+2" -- bash tools/deplacement_multi.sh <monde>
# <monde> : dossier de monde copié avant de commencer (jamais modifié). Sorties dans run/deplacement-multi/ : done.txt (verdict),
# ticks.csv (durée de chaque tick du serveur), images-duncan.csv et images-luca.csv (images par seconde et la plus longue).
set -u
cd "$(dirname "$0")/.."
R=run/deplacement-multi
rm -rf "$R"; mkdir -p "$R"
rm -f run/server/scenario/done.txt run/client1/images.csv run/client2/images.csv
printf 'scenario=deplacement-multi\nticks=24000\nevery=24000\nstop=false\n' > "$R/request.properties"
export SCENARIO="$R/request.properties" MONDE="${1:?dossier du monde}" INTERREGNE_IMAGES=1
export INTERREGNE_TICKS="$(cygpath -m "$PWD/$R/ticks.csv")"
bash tools/partie_finale.sh fichier tools/partie_finale/deplacement_multi.txt
code=$?
cp run/server/scenario/done.txt "$R/" 2>/dev/null
cp run/client1/images.csv "$R/images-duncan.csv" 2>/dev/null
cp run/client2/images.csv "$R/images-luca.csv" 2>/dev/null
cat "$R/done.txt" 2>/dev/null || { echo "pas de done.txt"; exit 1; }
[ $code = 0 ] && ! grep -q -E '^(FAIL|ERROR)' "$R/done.txt"
