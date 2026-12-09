#!/usr/bin/env bash
# Carte vue du ciel d'un monde de la cité, 1 pixel par bloc, sans toucher au monde lui-même.
#
#   cd mod && bash tools/cite_map.sh <monde>          (Git Bash, client Minecraft fermé)
#   ex. : bash tools/cite_map.sh Cite_test   puis   bash tools/cite_map.sh Cite_test_80
#
# Le monde est lu dans run/client/saves/<monde> (installé par syncEnv ou par tools/cite_test_world.sh) et n'est jamais
# ouvert : le serveur tourne sur une copie jetable. C'est pourquoi Cite_test est admis ici, à la différence de
# cite_test_world.sh. Le nom ne prend que lettres, chiffres et _ (il sert dans des rm -rf).
#
# 1. copie le monde dans run/server/_carte_<monde> ;
# 2. sauvegarde run/server/server.properties et écrit le sien (level-name=_carte_<monde>, max-tick-time=-1) ;
# 3. lance ./gradlew runServer avec le scénario `citemap` (dev/CiteMapScenario) sur la boîte des bornes 100 %
#    (-520..560, -440..470 autour de 3000, 0), la même pour tous les mondes : les cartes se comparent pixel à pixel ;
# 4. range l'image dans docs/img/cite-reduction/ciel_<monde>.png ;
# 5. supprime la copie et rétablit server.properties, même en cas d'échec (trap).
set -euo pipefail

if [ "$#" -ne 1 ] || [ -z "${1:-}" ]; then
  echo "REFUS : un nom de monde obligatoire. Usage : bash tools/cite_map.sh <monde>   (ex. Cite_test_80)" >&2
  exit 2
fi
MONDE="$1"
if ! [[ "$MONDE" =~ ^[A-Za-z0-9_]+$ ]]; then
  echo "REFUS : nom « $MONDE » invalide, seuls lettres, chiffres et _ sont admis" >&2
  exit 2
fi

cd "$(dirname "$0")/.."

SOURCE="run/client/saves/$MONDE"
[ -f "$SOURCE/level.dat" ] || { echo "REFUS : $SOURCE/level.dat absent (lancer ./gradlew syncEnv ou tools/cite_test_world.sh)" >&2; exit 2; }

SERVER=run/server
PROPS="$SERVER/server.properties"
COPIE="_carte_$MONDE"
IMAGE_SORTIE="docs/img/cite-reduction/ciel_$MONDE.png"
mkdir -p "$SERVER/scenario" "$(dirname "$IMAGE_SORTIE")"
SAUVEGARDE=""
if [ -f "$PROPS" ]; then
  SAUVEGARDE="$(mktemp "$SERVER/server.properties.avant_carte.XXXXXX")"
  cp "$PROPS" "$SAUVEGARDE"
fi
retablir() {
  rm -f "$SERVER/scenario/request.properties"
  rm -rf "${SERVER:?}/${COPIE:?}"
  if [ -n "$SAUVEGARDE" ]; then
    mv -f "$SAUVEGARDE" "$PROPS"
  else
    rm -f "$PROPS"
  fi
}
trap retablir EXIT

rm -rf "${SERVER:?}/${COPIE:?}" "$SERVER/scenario/done.txt" "$SERVER/scenario/cite-map.png"
cp -r "$SOURCE" "$SERVER/$COPIE"
rm -f "$SERVER/$COPIE/session.lock"

# Le monde existe déjà : son level.dat fixe le générateur ; seules ces clés comptent.
cat > "$PROPS" <<EOF
level-name=$COPIE
motd=$COPIE
gamemode=creative
difficulty=peaceful
spawn-monsters=false
spawn-protection=0
max-tick-time=-1
online-mode=false
EOF
echo "eula=true" > "$SERVER/eula.txt"
printf 'scenario=citemap\ncx=3000\ncz=0\nx0=-520\nx1=560\nz0=-440\nz1=470\nchunks=24\nticks=40000\nevery=100\nstop=true\n' \
  > "$SERVER/scenario/request.properties"

LOG="$SERVER/cite_map_$MONDE.log"
echo "cite_map : carte de $MONDE par ./gradlew runServer (journal : $LOG)"
./gradlew runServer --console=plain > "$LOG" 2>&1 || true

DONE="$SERVER/scenario/done.txt"
if [ ! -f "$DONE" ]; then
  echo "ÉCHEC : $DONE absent, voir $LOG" >&2
  exit 1
fi
tail -n 3 "$DONE"
if grep -qE '^(FAIL|ERROR)' "$DONE" || ! grep -q '^PASS carte écrite' "$DONE"; then
  echo "ÉCHEC : le scénario citemap n'a pas écrit la carte" >&2
  exit 1
fi
mv -f "$SERVER/scenario/cite-map.png" "$IMAGE_SORTIE"
echo "cite_map : $IMAGE_SORTIE prêt"
