#!/usr/bin/env bash
# Lance le serveur de test (./gradlew runServer, monde normal, aucun joueur) sur un monde de run/monde-travail/ pour un
# scénario de dev du monde de playtest, puis range le monde et rétablit run/server. Chantier pretest-complet.
#
#   cd mod && bash tools/monde_playtest.sh <monde> <graine|-> <scénario> [clé=valeur ...]
#
#   graines               recherche de graine sans générer de monde (dev/GrainesScenario) ; <monde> est jetable
#   monde-pregen          génère un carré de chunks au statut full (dev/MondePregen) : cx= cz= rayon=
#   cite-monde-vegetation redécore les colonnes d'un masque (dev/CiteMondeVegetation) : masque= [x0= z0=]
#
# <graine> : la graine d'un monde neuf ; « - » pour un monde qui existe déjà dans run/monde-travail/<monde>.
# Un monde neuf est créé avec data/interregne_market_sites.dat (seeded=1) : sinon le mod poserait son premier
# Entrepôts de la Couronne près du point d'apparition, peut-être là où la cité doit arriver.
# L'EULA est reprise de side-projects/mc-jouer (déjà acceptée sur cette machine) ; si elle manque, le script s'arrête.
# Le serveur s'arrête tout seul (stop=true) ; le rapport est dans run/server/scenario/done.txt, recopié à côté du monde.
set -euo pipefail

MONDE="$1"; GRAINE="$2"; SCENARIO="$3"; shift 3
cd "$(dirname "$0")/.."
MOD="$(pwd)"
SERVER=run/server
TRAVAIL=run/monde-travail
EULA_SRC="$(cd "$MOD/../../../../.." && pwd)/mc-jouer/mod/run/server/eula.txt"
if ! grep -q "eula=true" "$EULA_SRC" 2>/dev/null; then
  echo "ÉCHEC : EULA acceptée introuvable ($EULA_SRC) ; on ne l'accepte pas soi-même" >&2
  exit 3
fi
mkdir -p "$SERVER/scenario" "$TRAVAIL"
cp "$EULA_SRC" "$SERVER/eula.txt"

PROPS="$SERVER/server.properties"
SAUVEGARDE=""
if [ -f "$PROPS" ]; then
  SAUVEGARDE="$(mktemp "$SERVER/server.properties.avant_monde.XXXXXX")"
  cp "$PROPS" "$SAUVEGARDE"
fi
retablir() {
  rm -f "$SERVER/scenario/request.properties"
  if [ -n "$SAUVEGARDE" ]; then mv -f "$SAUVEGARDE" "$PROPS"; else rm -f "$PROPS"; fi
  if [ -d "$SERVER/$MONDE" ]; then
    rm -rf "${TRAVAIL:?}/$MONDE"
    mv "$SERVER/$MONDE" "$TRAVAIL/$MONDE"
  fi
}
trap retablir EXIT

if [ "$GRAINE" = "-" ]; then
  [ -d "$TRAVAIL/$MONDE" ] || { echo "ÉCHEC : $TRAVAIL/$MONDE absent" >&2; exit 2; }
  rm -rf "${SERVER:?}/$MONDE"
  mv "$TRAVAIL/$MONDE" "$SERVER/$MONDE"
  SEED_LINE="level-seed="
else
  rm -rf "${SERVER:?}/$MONDE" "${TRAVAIL:?}/$MONDE"
  mkdir -p "$SERVER/$MONDE/data"
  python -c "
import gzip, struct, sys
def s(t): b=t.encode(); return struct.pack('>H', len(b)) + b
data = b'\x0a' + s('') + b'\x0a' + s('data') + b'\x0c' + s('sites') + struct.pack('>i', 0) + b'\x01' + s('seeded') + b'\x01' + b'\x00' + b'\x03' + s('DataVersion') + struct.pack('>i', 3955) + b'\x00'
gzip.open(sys.argv[1], 'wb').write(data)
" "$SERVER/$MONDE/data/interregne_market_sites.dat"
  SEED_LINE="level-seed=$GRAINE"
fi

cat > "$PROPS" <<PROPS
level-name=$MONDE
motd=$MONDE
level-type=minecraft\:${LEVEL_TYPE:-normal}
generate-structures=true
$SEED_LINE
gamemode=survival
difficulty=normal
spawn-monsters=true
spawn-protection=0
max-tick-time=-1
online-mode=false
view-distance=4
simulation-distance=4
PROPS
{
  echo "scenario=$SCENARIO"
  echo "ticks=${TICKS:-20000000}"
  echo "every=${EVERY:-1200}"
  echo "stop=true"
  for kv in "$@"; do echo "$kv"; done
} > "$SERVER/scenario/request.properties"
rm -f "$SERVER/scenario/done.txt"

LOG="$TRAVAIL/${MONDE}_${SCENARIO}.log"
echo "monde_playtest : $SCENARIO sur $MONDE (journal : $LOG)"
./gradlew runServer --console=plain > "$LOG" 2>&1 || true
DONE="$SERVER/scenario/done.txt"
if [ ! -f "$DONE" ]; then
  echo "ÉCHEC : $DONE absent, voir $LOG" >&2
  exit 1
fi
cp "$DONE" "$TRAVAIL/${MONDE}_${SCENARIO}_done.txt"
cat "$DONE" | tail -25
if grep -qE "^(FAIL|ERROR)" "$DONE"; then
  exit 1
fi
