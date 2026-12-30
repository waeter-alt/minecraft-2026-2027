#!/usr/bin/env bash
# Déplacer un bâtiment pendant que le serveur est tué (scénario deplacement-coupure). Crée lui-même un monde plat neuf dans
# run/server/world, puis relance runServer tant que le scénario n'a pas écrit done.txt : chaque passage vérifie ce que le
# précédent a laissé, rejoue le déplacement et tue le serveur à l'étape suivante. Depuis mod/, sous heavy.sh.
#   ./tools/deplacement_coupure.sh                      toutes les étapes (ETAPES=7,12-chunks,fini pour en choisir)
#   ./tools/deplacement_coupure.sh mesure <monde>       durée de chaque tick pendant un déplacement, sur une COPIE de ce dossier de monde (NOMBRE=4)
set -u
MODE="${1:-coupure}"
MONDE=""
if [ "$MODE" = mesure ]; then
  MONDE="$(cd "${2:?dossier du monde}" && pwd)" || exit 2
  [ -f "$MONDE/level.dat" ] || { echo "pas un monde : $MONDE"; exit 2; }
fi
cd "$(dirname "$0")/.."
S=run/server
mkdir -p "$S/scenario"
rm -rf "$S/world"
rm -f "$S/scenario/done.txt" "$S/scenario/request.properties" "$S"/scenario/deplacement-coupure.*
echo eula=true > "$S/eula.txt"

# Les réglages du serveur reviennent à la fin
SAUVE=""
if [ -f "$S/server.properties" ]; then SAUVE="$(mktemp)"; cp "$S/server.properties" "$SAUVE"; fi
rendre() { if [ -n "$SAUVE" ]; then cp "$SAUVE" "$S/server.properties"; rm -f "$SAUVE"; else rm -f "$S/server.properties"; fi; }
trap rendre EXIT
cat > "$S/server.properties" <<FIN
server-port=25732
level-name=world
level-type=minecraft\:flat
generate-structures=false
spawn-monsters=false
difficulty=peaceful
online-mode=false
max-tick-time=-1
view-distance=10
FIN

if [ "$MODE" = mesure ]; then
  cp -r "$MONDE" "$S/world"
  rm -f "$S/world/session.lock"
  printf 'scenario=deplacement-mesure\nticks=12000\nevery=12000\nstop=true\nnombre=%s\n' "${NOMBRE:-4}" > "$S/scenario/request.properties"
  PASSAGES=1
else
  # Aucune arène à poser au démarrage : le scénario ouvre la sienne
  mkdir -p "$S/world/serverconfig"
  printf '[arena]\nautoImport = false\n' > "$S/world/serverconfig/interregne-server.toml"
  printf 'scenario=deplacement-coupure\nticks=4000\nevery=4000\nstop=true\netapes=%s\n' \
    "${ETAPES:-1,3,5,6,7,7-chunks,7-donnees,7-tout,8,9,10,11,11-tout,12,12-chunks,12-donnees,13,14,14-chunks,14-donnees,14-tout,fini}" > "$S/scenario/request.properties"
  PASSAGES=40
fi
for i in $(seq 1 $PASSAGES); do
  ./gradlew runServer --console=plain -q > "run/deplacement-$MODE-$i.log" 2>&1
  echo "passage $i : code $?"
  [ -f "$S/scenario/done.txt" ] && break
  # Sans demande laissée pour la suite, le serveur est tombé ailleurs que prévu
  [ -f "$S/scenario/request.properties" ] || { echo "arrêt imprévu, voir run/deplacement-$MODE-$i.log"; break; }
done
cat "$S/scenario/done.txt" 2>/dev/null || { echo "pas de done.txt"; exit 1; }
! grep -q -E '^(FAIL|ERROR)' "$S/scenario/done.txt"
