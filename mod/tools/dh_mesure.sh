#!/usr/bin/env bash
# Coût et rendu de Distant Horizons : ShaderBench (client caché) deux fois sur les mêmes vues, LOD coupés puis actifs.
# Depuis mod/, monde préchargé dans run/client/saves (défaut DH_Couronne_dh, voir docs/distant-horizons.md) :
#   bash ~/.claude/skills/oneshot/heavy.sh "dh mesure" -- bash tools/dh_mesure.sh
# Entrées : tools/shaderbench/dh/ (vues, réglages sans shader / Solas, requête). Résultats : run/dh-mesure/sans/ et
# run/dh-mesure/avec/ (results.csv + une capture par réglage et par vue). La config DH du client est remise à la fin.
set -u
cd "$(dirname "$0")/.."
MONDE="${MONDE:-DH_Couronne_dh}"
[ -f "run/client/saves/$MONDE/level.dat" ] || { echo "Monde absent : run/client/saves/$MONDE"; exit 1; }
CFG=run/client/config/DistantHorizons.toml
[ -f "$CFG" ] || { echo "Config DH absente : ./gradlew syncEnv"; exit 1; }
ROOT="$(cd "$(git rev-parse --git-common-dir)/.." && pwd)"
FLAG="$ROOT/.claude/testing.flag"
SAUVE="$(mktemp -d)"
cp "$CFG" "$SAUVE/dh.toml"
trap 'cp "$SAUVE/dh.toml" "$CFG"; rm -f "$FLAG"; rm -rf "$SAUVE"' EXIT
echo "Client caché : mesure Distant Horizons (ShaderBench)" > "$FLAG"
rm -rf run/dh-mesure && mkdir -p run/dh-mesure
for passe in sans avec; do
  mode=DEFAULT; [ $passe = sans ] && mode=DISABLED
  sed -i -E "s/^(\s*rendererMode = )\"[A-Z_]+\"/\1\"$mode\"/" "$CFG"
  grep -E '^\s*rendererMode' "$CFG"
  rm -rf run/client/shaderbench && mkdir -p run/client/shaderbench
  sed "s/^world=.*/world=$MONDE/" tools/shaderbench/dh/request.properties > run/client/shaderbench/request.properties
  ./gradlew runClient --console=plain > "run/dh-mesure/client-$passe.log" 2>&1
  cp -r run/client/shaderbench/out "run/dh-mesure/$passe"
  cp run/client/shaderbench/done.txt "run/dh-mesure/$passe/" 2>/dev/null
  cp run/client/logs/latest.log "run/dh-mesure/$passe/latest.log" 2>/dev/null
  echo "$passe : $(wc -l < "run/dh-mesure/$passe/results.csv") lignes"
done
