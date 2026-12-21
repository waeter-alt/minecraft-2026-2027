#!/usr/bin/env bash
# Monde de test accidenté du chantier terraformation : terrain normal (pas plat) d'une graine fixe, avec autour du point
# d'apparition un plat, une pente douce, une pente forte, une forêt dense, un creux et une rive, mesurés par le jeu.
# Rien n'est supposé déjà en place dans run/ (doc : .claude/oneshot/terraformation/monde-accidente.md).
#
#   cd mod && bash tools/monde_accidente.sh              fabrique run/client/saves/Terrain_accidente
#   cd mod && bash tools/monde_accidente.sh avant        fonde une ville et pose 5 bâtiments sans préparer le sol, mesure
#                                                        (run/client/saves/Terrain_accidente_avant, rapport terrain-avant-done.txt dedans)
#   cd mod && bash tools/monde_accidente.sh j1           rejoue les 4 poses du joueur naïf j1 (Forteresse), lissage actif,
#                                                        mesure (a) à (e) de chaque bâtiment (run/client/saves/Terrain_accidente_j1,
#                                                        rapport terrain-j1-done.txt dedans) ; images : tools/routeshot_copie.sh
#   cd mod && bash tools/monde_accidente.sh territoire   fonde une ville sur le plat, lissage du territoire forcé, mesure
#                                                        (run/client/saves/Terrain_accidente_territoire, rapport territoire-done.txt dedans)
#   cd mod && bash tools/monde_accidente.sh captures-territoire <dossier>   trois vues aériennes avant puis après le lissage
#                                                        (RouteShot, client caché, commande de dev /territoire_mesure entre les deux)
#   cd mod && bash tools/monde_accidente.sh captures <dossier>   photographie ces bâtiments (RouteShot, client caché),
#                                                        trois vues et une coupe de profil chacun, images copiées dans <dossier>
#
# Git Bash, client Minecraft fermé, sous le verrou heavy.sh quand un agent le lance. GRAINE=<n> pour essayer une autre graine.
#
# 1. sauvegarde run/server/server.properties, écrit le sien (terrain normal, graine fixe, paisible), run/server/eula.txt et
#    le fichier des marchés impériaux déjà semés (sinon le mod poserait des Entrepôts de la Couronne près de l'apparition) ;
# 2. ./gradlew runServer : le scénario terrain-accidente (dev/TerrainAccidente) lit le terrain autour de l'apparition, choisit
#    un plat qui a tous les autres types à portée de son premier territoire, y met l'apparition et écrit les emplacements
#    dans interregne_terrain_accidente.txt, à la racine du monde ;
# 3. refuse le résultat si done.txt manque ou contient FAIL / ERROR ;
# 4. copie le monde dans run/client/saves (l'ancien va dans run/client/saves-old), sans données de joueur, en créatif avec
#    les commandes (joueur_arbitre.sh le remet en survie pour un joueur agent : JOUEUR_MONDE=Terrain_accidente) ;
# 5. rétablit server.properties, même en cas d'échec (trap).
set -euo pipefail

MODE="${1:-monde}"
GRAINE="${GRAINE:-20261221}"
NOM=Terrain_accidente
AVANT=Terrain_accidente_avant

cd "$(dirname "$0")/.."
SERVER=run/server
SAVES=run/client/saves
OLD=run/client/saves-old
PROPS="$SERVER/server.properties"
mkdir -p "$SERVER/scenario" "$SAVES" "$OLD"

python -I -c "import nbtlib" 2>/dev/null || python -m pip install --quiet nbtlib

# level.dat d'un monde livré : créatif, commandes, aucun joueur enregistré
livrer() {  # $1 = dossier du monde dans run/client/saves
  rm -f "$1/session.lock"
  rm -rf "$1/playerdata" "$1/stats" "$1/advancements"
  python -I -X utf8 - "$1/level.dat" <<'PY'
import sys
import nbtlib
from nbtlib.tag import Byte, Int
path = sys.argv[1]
f = nbtlib.load(path, gzipped=True)
f['Data']['allowCommands'] = Byte(1)
f['Data']['GameType'] = Int(1)
if 'Player' in f['Data']:
    del f['Data']['Player']
f.save(path, gzipped=True)
d = nbtlib.load(path, gzipped=True)['Data']
print('level.dat relu : GameType=%d (1 = créatif) allowCommands=%d Difficulty=%d' % (int(d['GameType']), int(d['allowCommands']), int(d.get('Difficulty', -1))))
if int(d['GameType']) != 1 or int(d['allowCommands']) != 1:
    sys.exit('ÉCHEC : level.dat non corrigé')
PY
}

ranger() {  # $1 = nom du monde dans run/client/saves : l'ancien part dans saves-old
  if [ -d "$SAVES/$1" ]; then
    rm -rf "${OLD:?}/${1}_precedent"
    mv "$SAVES/$1" "$OLD/${1}_precedent"
  fi
}

serveur() {  # $1 = nom du monde dans run/server, $2 = scénario, $3 = ticks, $4 = graine ou vide
  SAUVEGARDE=""
  if [ -f "$PROPS" ]; then
    SAUVEGARDE="$(mktemp "$SERVER/server.properties.avant_accidente.XXXXXX")"
    cp "$PROPS" "$SAUVEGARDE"
  fi
  trap 'rm -f "$SERVER/scenario/request.properties"; if [ -n "$SAUVEGARDE" ]; then mv -f "$SAUVEGARDE" "$PROPS"; else rm -f "$PROPS"; fi' EXIT
  cat > "$PROPS" <<PROPS
level-name=$1
motd=$1
level-type=minecraft\:normal
level-seed=$4
generate-structures=true
gamemode=creative
difficulty=peaceful
spawn-monsters=false
spawn-protection=0
max-tick-time=-1
online-mode=false
view-distance=6
simulation-distance=6
PROPS
  echo "eula=true" > "$SERVER/eula.txt"
  rm -f "$SERVER/scenario/done.txt"
  printf 'scenario=%s\nticks=%s\nevery=2000\nstop=true\n' "$2" "$3" > "$SERVER/scenario/request.properties"
  LOG="$SERVER/monde_accidente_$2.log"
  echo "monde_accidente : scénario $2 sur $1 par ./gradlew runServer (journal : $LOG)"
  ./gradlew runServer --console=plain > "$LOG" 2>&1 || true
  DONE="$SERVER/scenario/done.txt"
  [ -f "$DONE" ] || { echo "ÉCHEC : $DONE absent, voir $LOG" >&2; exit 1; }
  cat "$DONE"
  if grep -qE '^(FAIL|ERROR)' "$DONE"; then
    echo "ÉCHEC : le scénario $2 n'est pas entièrement vert" >&2
    exit 1
  fi
}

case "$MODE" in
  monde)
    rm -rf "${SERVER:?}/$NOM"
    mkdir -p "$SERVER/$NOM/data"
    # Marchés impériaux déjà semés : rien n'est posé tout seul près de l'apparition
    python -I -c "
import gzip, struct, sys
def s(t): b=t.encode(); return struct.pack('>H', len(b)) + b
data = b'\x0a' + s('') + b'\x0a' + s('data') + b'\x0c' + s('sites') + struct.pack('>i', 0) + b'\x01' + s('seeded') + b'\x01' + b'\x00' + b'\x03' + s('DataVersion') + struct.pack('>i', 3955) + b'\x00'
gzip.open(sys.argv[1], 'wb').write(data)
" "$SERVER/$NOM/data/interregne_market_sites.dat"
    serveur "$NOM" terrain-accidente 200 "$GRAINE"
    [ -f "$SERVER/$NOM/interregne_terrain_accidente.txt" ] || { echo "ÉCHEC : emplacements non écrits" >&2; exit 1; }
    ranger "$NOM"
    cp -r "$SERVER/$NOM" "$SAVES/$NOM"
    rm -rf "${SERVER:?}/$NOM"
    livrer "$SAVES/$NOM"
    echo "monde_accidente : $SAVES/$NOM prêt (graine $GRAINE), emplacements :"
    grep -v '^#' "$SAVES/$NOM/interregne_terrain_accidente.txt"
    ;;
  avant)
    [ -f "$SAVES/$NOM/level.dat" ] || bash "$0" monde
    rm -rf "${SERVER:?}/$AVANT"
    cp -r "$SAVES/$NOM" "$SERVER/$AVANT"
    rm -f "$SERVER/$AVANT/session.lock"
    serveur "$AVANT" terrain-avant 40000 ""
    ranger "$AVANT"
    cp -r "$SERVER/$AVANT" "$SAVES/$AVANT"
    rm -rf "${SERVER:?}/$AVANT"
    cp "$SERVER/scenario/done.txt" "$SAVES/$AVANT/terrain-avant-done.txt"
    cp "$SERVER/scenario/terrain-avant-shots.txt" "$SAVES/$AVANT/terrain-avant-shots.txt"
    livrer "$SAVES/$AVANT"
    echo "monde_accidente : $SAVES/$AVANT prêt, mesures dans $SAVES/$AVANT/terrain-avant-done.txt"
    ;;
  j1)
    [ -f "$SAVES/$NOM/level.dat" ] || bash "$0" monde
    J1=Terrain_accidente_j1
    rm -rf "${SERVER:?}/$J1"
    cp -r "$SAVES/$NOM" "$SERVER/$J1"
    rm -f "$SERVER/$J1/session.lock"
    serveur "$J1" terrain-j1 30000 ""
    ranger "$J1"
    cp -r "$SERVER/$J1" "$SAVES/$J1"
    rm -rf "${SERVER:?}/$J1"
    cp "$SERVER/scenario/done.txt" "$SAVES/$J1/terrain-j1-done.txt"
    livrer "$SAVES/$J1"
    echo "monde_accidente : $SAVES/$J1 prêt, mesures dans $SAVES/$J1/terrain-j1-done.txt"
    ;;
  territoire)
    [ -f "$SAVES/$NOM/level.dat" ] || bash "$0" monde
    TER=Terrain_accidente_territoire
    rm -rf "${SERVER:?}/$TER"
    cp -r "$SAVES/$NOM" "$SERVER/$TER"
    rm -f "$SERVER/$TER/session.lock"
    serveur "$TER" territoire-mesure 12000 ""
    ranger "$TER"
    cp -r "$SERVER/$TER" "$SAVES/$TER"
    rm -rf "${SERVER:?}/$TER"
    cp "$SERVER/scenario/done.txt" "$SAVES/$TER/territoire-done.txt"
    livrer "$SAVES/$TER"
    echo "monde_accidente : $SAVES/$TER prêt, mesures dans $SAVES/$TER/territoire-done.txt"
    ;;
  captures-territoire)
    DEST="${2:?dossier des images}"
    [ -f "$SAVES/$NOM/interregne_terrain_accidente.txt" ] || bash "$0" monde
    COPIE=${NOM}_t8
    rm -rf "${SAVES:?}/$COPIE"
    cp -r "$SAVES/$NOM" "$SAVES/$COPIE"
    rm -f "$SAVES/$COPIE/session.lock"
    # Vues aériennes autour de l'emplacement plat (centre du territoire), avant puis après /territoire_mesure
    read -r PX PY PZ < <(grep -E '^plat ' "$SAVES/$NOM/interregne_terrain_accidente.txt" | awk '{print $2, $3, $4}')
    RS=run/client/routeshot
    mkdir -p "$RS/out" "$DEST"
    rm -f "$RS"/out/t8-*.png "$RS/done.txt"
    python -I - "$PX" "$PY" "$PZ" > "$RS/shots.txt" <<'PY'
import math, sys
x, y, z = (float(v) for v in sys.argv[1:4])
def look(nom, cx, cy, cz):
    dx, dy, dz = x - cx, y - cy, z - cz
    yaw = math.degrees(math.atan2(-dx, dz))
    pitch = math.degrees(math.atan2(-dy, math.hypot(dx, dz)))
    return "%s %.1f %.1f %.1f %.1f %.1f 6000" % (nom, cx, cy, cz, yaw, pitch)
for moment in ("avant", "apres"):
    print(look("t8-%s-sud-est" % moment, x + 75, y + 70, z + 75))
    print(look("t8-%s-nord-ouest" % moment, x - 75, y + 70, z - 75))
    print("t8-%s-haut %.1f %.1f %.1f 0.0 89.9 6000" % (moment, x, y + 150, z + 0.5))
    if moment == "avant":
        print("cmd territoire_mesure")
PY
    printf 'world=%s\nshots=routeshot/shots.txt\nsize=1280x720\nsettle=200\nquit=true\n' "$COPIE" > "$RS/request.properties"
    trap 'rm -f "$RS/request.properties"' EXIT
    echo "monde_accidente : RouteShot sur $COPIE (journal : run/monde_accidente_territoire.log)"
    ./gradlew runClient --console=plain > run/monde_accidente_territoire.log 2>&1 || true
    [ -f "$RS/done.txt" ] || { echo "ÉCHEC : $RS/done.txt absent" >&2; exit 1; }
    cat "$RS/done.txt"
    cp "$RS"/out/t8-*.png "$DEST/"
    rm -rf "${SAVES:?}/$COPIE"
    grep -q ERROR "$RS/done.txt" && { echo "AVERTISSEMENT : RouteShot signale une erreur" >&2; }
    echo "monde_accidente : images dans $DEST"
    ;;
  captures)
    DEST="${2:?dossier des images}"
    [ -f "$SAVES/$AVANT/terrain-avant-shots.txt" ] || { echo "ÉCHEC : lancer d'abord « monde_accidente.sh avant »" >&2; exit 1; }
    COUPES=${AVANT}_coupes
    rm -rf "${SAVES:?}/$COUPES"
    cp -r "$SAVES/$AVANT" "$SAVES/$COUPES"
    rm -f "$SAVES/$COUPES/session.lock"
    RS=run/client/routeshot
    mkdir -p "$RS/out" "$DEST"
    rm -f "$RS"/out/vague0-*.png "$RS/done.txt"
    cp "$SAVES/$AVANT/terrain-avant-shots.txt" "$RS/shots.txt"
    printf 'world=%s\nshots=routeshot/shots.txt\nsize=1280x720\nsettle=60\nquit=true\n' "$COUPES" > "$RS/request.properties"
    trap 'rm -f "$RS/request.properties"' EXIT
    echo "monde_accidente : RouteShot sur $COUPES (journal : run/monde_accidente_captures.log)"
    ./gradlew runClient --console=plain > run/monde_accidente_captures.log 2>&1 || true
    [ -f "$RS/done.txt" ] || { echo "ÉCHEC : $RS/done.txt absent" >&2; exit 1; }
    cat "$RS/done.txt"
    cp "$RS"/out/vague0-*.png "$DEST/"
    rm -rf "${SAVES:?}/$COUPES"
    grep -q ERROR "$RS/done.txt" && { echo "AVERTISSEMENT : RouteShot signale une erreur" >&2; }
    echo "monde_accidente : images dans $DEST"
    ;;
  *)
    echo "usage : monde_accidente.sh [monde|avant|j1|territoire|captures <dossier>|captures-territoire <dossier>]" >&2
    exit 2
    ;;
esac
