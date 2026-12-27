#!/usr/bin/env bash
# Monde de test accidenté du chantier terraformation : terrain normal (pas plat) d'une graine fixe, avec autour du point
# d'apparition un plat, une pente douce, une pente forte, une forêt dense, un creux et une rive, mesurés par le jeu, plus
# (terraformation v2) « raide16 », une pente de 16 blocs de dénivelé, et « creux24 », un trou boisé de 24.
# Rien n'est supposé déjà en place dans run/ (doc : .claude/oneshot/terraformation/monde-accidente.md).
#
#   cd mod && bash tools/monde_accidente.sh              fabrique run/client/saves/Terrain_accidente
#   cd mod && bash tools/monde_accidente.sh avant        fonde une ville et pose 7 bâtiments sans préparer le sol, mesure
#                                                        (run/client/saves/Terrain_accidente_avant, rapport terrain-avant-done.txt dedans)
#   cd mod && bash tools/monde_accidente.sh essai        ville « Essai » de Dev (hôtel de ville niveau 2, huit bâtiments finis, stock) à
#                                                        essayer en créatif (run/client/saves/Essai_creatif)
#   cd mod && bash tools/monde_accidente.sh j1           rejoue les 4 poses du joueur naïf j1 (Forteresse), lissage actif,
#                                                        mesure (a) à (e) de chaque bâtiment (run/client/saves/Terrain_accidente_j1,
#                                                        rapport terrain-j1-done.txt dedans) ; images : tools/routeshot_copie.sh
#   cd mod && bash tools/monde_accidente.sh territoire   fonde une ville sur le plat, lissage du territoire forcé, mesure
#                                                        (run/client/saves/Terrain_accidente_territoire, rapport territoire-done.txt dedans)
#   cd mod && bash tools/monde_accidente.sh rivale       fonde la ville rivale du tuto sur six terrains (plat, pente, colline,
#                                                        rive, forêt, raide) et la contrôle (run/client/saves/Terrain_accidente_rivale,
#                                                        rapport rivale-done.txt et poses rivale-sites-shots.txt dedans) ;
#                                                        SITES="nom,x,z;..." les choisit au lieu de les chercher
#   cd mod && bash tools/monde_accidente.sh captures-territoire <dossier>   trois vues aériennes avant puis après le lissage
#                                                        (RouteShot, client caché, commande de dev /territoire_mesure entre les deux)
#   cd mod && bash tools/monde_accidente.sh captures <dossier>   photographie les emplacements du monde « avant » (RouteShot,
#                                                        client caché) : trois vues à hauteur d'yeux et une vue aérienne chacun,
#                                                        deux vues de la ville, une coupe de profil par bâtiment (sol-*.png)
#   cd mod && bash tools/monde_accidente.sh captures-pose <dossier>   l'aperçu de pose joué par PlayDriver (client pilote1 caché) :
#                                                        fantôme de l'Entrepôt sur la pente forte vu des quatre côtés, face avant
#                                                        à 15, 50 et 100 blocs, emplacements raide16 et creux24 (pose-*.png)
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
  printf 'scenario=%s\nticks=%s\nevery=2000\nstop=true\nsites=%s\n' "$2" "$3" "${SITES:-}" > "$SERVER/scenario/request.properties"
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

# Ordres PlayDriver des captures de l'aperçu de pose ($1 = fichier des emplacements). L'Entrepôt est posé en fantôme, jamais
# construit : sur la pente forte vu des quatre côtés à 40 blocs (la capture 1 de Duncan : déblai du côté opposé à la caméra
# en « cap0 », du côté de la caméra en « cap180 »), la face avant à 15, 50 et 100 blocs sur la pente forte et dans la forêt
# (sol presque plat), et les deux emplacements que la v1 refuse. Repères : fenêtre 1280 x 720 à l'échelle 3 (écran de 427 x 240), carte
# « Entrepôt » du catalogue en 173,133, milieu de l'écran en 213,120. La caméra aérienne se place au-dessus du joueur, tournée
# comme lui (look <cap> 0), inclinée de 58° ; « scroll 40 » la recule au plus loin (110 blocs), « scroll -n » la rapproche
# d'un facteur 0,88^n : 0,746 = 100 blocs, 6,168 = 50, 7,913 = 40, 15,586 = 15.
ordres_pose() {
  python -I - "$1" <<'ORDRES_PY'
import sys
spots = {}
for line in open(sys.argv[1], encoding="utf-8"):
    line = line.split("#")[0].split()
    if len(line) == 4:
        spots[line[0]] = tuple(int(v) for v in line[1:])
ZOOM = {100: 0.746, 50: 6.168, 40: 7.913, 15: 15.586}
def ouvrir(spot, cap, dz=0):
    x, y, z = spots[spot]
    return ["say /tp @s %d %d %d" % (x, y + 3, z + dz), "wait 20", "look %d 0" % cap, "useitem", "wait 10", "clickat 173 133", "click Placer", "wait 10"]
def vue(nom, distance):
    return ["scroll 40", "scroll -%s" % ZOOM[distance], "wait 30", "shot " + nom]
FERMER = ["key 256", "close", "wait 5"]
o = ["wait 100", "say /gamemode creative", "taille 1280 720 3", "say /territoire_mesure", "waitchat 3000 Territoire lissé", "close",
     # l'hôtel de ville se bâtit en 30 s : avant, le catalogue est verrouillé
     "wait 800"]
for cap in (0, 90, 180, 270):
    o += ouvrir("forte", cap) + ["clickat 213 120", "wait 20"] + vue("pose-forte-cap%d" % cap, 40) + FERMER
for spot in ("forte", "foret"):
    # le joueur dix blocs au nord de l'emplacement, puis dix crans de flèche haut : le fantôme recule sur l'emplacement,
    # sa façade et sa flèche restent au milieu de l'image aux trois distances
    o += ouvrir(spot, 0, -10) + ["clickat 213 120", "wait 20"] + ["key 265"] * 10 + ["wait 20"]
    for distance in (15, 50, 100):
        o += vue("pose-face-%s-%d" % (spot, distance), distance)
    o += FERMER
for spot in ("raide16", "creux24"):
    o += ouvrir(spot, 0) + ["clickat 213 120", "wait 20"] + vue("pose-%s" % spot, 40) + FERMER
o += ["state", "quit"]
sys.stdout.reconfigure(encoding="utf-8", newline="\n")
print("\n".join(o))
ORDRES_PY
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
  essai)
    # Monde à essayer en créatif (Duncan, 2026-12-23) : la ville « Essai » de Dev, hôtel de ville niveau 2 et huit bâtiments
    # finis, stock à l'entrepôt et au trésor ; les emplacements accidentés restent nus pour la terraformation (dev/VilleEssai).
    [ -f "$SAVES/$NOM/level.dat" ] || bash "$0" monde
    ESSAI=Essai_creatif
    rm -rf "${SERVER:?}/$ESSAI"
    cp -r "$SAVES/$NOM" "$SERVER/$ESSAI"
    rm -f "$SERVER/$ESSAI/session.lock"
    serveur "$ESSAI" ville-essai 6000 ""
    ranger "$ESSAI"
    cp -r "$SERVER/$ESSAI" "$SAVES/$ESSAI"
    rm -rf "${SERVER:?}/$ESSAI"
    livrer "$SAVES/$ESSAI"
    echo "monde_accidente : $SAVES/$ESSAI prêt"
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
  rivale)
    [ -f "$SAVES/$NOM/level.dat" ] || bash "$0" monde
    RIV=Terrain_accidente_rivale
    rm -rf "${SERVER:?}/$RIV"
    cp -r "$SAVES/$NOM" "$SERVER/$RIV"
    rm -f "$SERVER/$RIV/session.lock"
    # Rouge ou vert, le monde se garde : c'est lui qu'on photographie pour comprendre
    ( serveur "$RIV" rivale-sites 60000 "" ) && VERDICT=0 || VERDICT=1
    ranger "$RIV"
    cp -r "$SERVER/$RIV" "$SAVES/$RIV"
    rm -rf "${SERVER:?}/$RIV"
    cp "$SERVER/scenario/done.txt" "$SAVES/$RIV/rivale-done.txt"
    cp "$SERVER/scenario/rivale-sites-shots.txt" "$SAVES/$RIV/"
    livrer "$SAVES/$RIV"
    echo "monde_accidente : $SAVES/$RIV prêt, mesures dans $SAVES/$RIV/rivale-done.txt"
    exit $VERDICT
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
    # champ de vision large du client de test (96° en hauteur) : de plus loin, la ville n'est qu'un point
    print(look("t8-%s-sud-est" % moment, x + 45, y + 45, z + 45))
    print(look("t8-%s-nord-ouest" % moment, x - 45, y + 45, z - 45))
    print("t8-%s-haut %.1f %.1f %.1f 0.0 89.9 6000" % (moment, x, y + 100, z + 0.5))
    if moment == "avant":
        print("cmd territoire_mesure")
        # la fondation met le joueur en créatif à l'hôtel de ville : sans ça son personnage est dans l'image
        print("cmd gamemode spectator @a")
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
    rm -f "$RS"/out/sol-*.png "$RS/done.txt"
    cp "$SAVES/$AVANT/terrain-avant-shots.txt" "$RS/shots.txt"
    printf 'world=%s\nshots=routeshot/shots.txt\nsize=1280x720\nsettle=60\nquit=true\n' "$COUPES" > "$RS/request.properties"
    trap 'rm -f "$RS/request.properties"' EXIT
    echo "monde_accidente : RouteShot sur $COUPES (journal : run/monde_accidente_captures.log)"
    ./gradlew runClient --console=plain > run/monde_accidente_captures.log 2>&1 || true
    [ -f "$RS/done.txt" ] || { echo "ÉCHEC : $RS/done.txt absent" >&2; exit 1; }
    cat "$RS/done.txt"
    cp "$RS"/out/sol-*.png "$DEST/"
    rm -rf "${SAVES:?}/$COUPES"
    grep -q ERROR "$RS/done.txt" && { echo "AVERTISSEMENT : RouteShot signale une erreur" >&2; }
    echo "monde_accidente : images dans $DEST"
    ;;
  captures-pose)
    # L'aperçu de pose (fantôme, voile du sol, flèche de la face avant) vu comme un joueur : client pilote1 (PlayDriver) sur une
    # copie neuve du monde, ville fondée par /territoire_mesure, catalogue ouvert à la baguette, bâtiment choisi, fantôme posé
    # au milieu de l'écran. ORDRES=<fichier> remplace les ordres ; ORDRES=main n'en envoie aucun (on écrit soi-même dans
    # run/client1/playdriver/inbox.txt, réponses dans outbox.txt, finir par « quit »).
    DEST="${2:?dossier des images}"
    [ -f "$SAVES/$NOM/interregne_terrain_accidente.txt" ] || bash "$0" monde
    P=run/client1
    COPIE=${NOM}_pose
    WT="$(basename "$(git rev-parse --show-toplevel)")"
    rm -rf "$P/saves/$COPIE" "$P/playdriver" "$P/uishot"
    mkdir -p "$P/saves" "$P/playdriver" "$P/uishot" "$DEST"
    cp -r "$SAVES/$NOM" "$P/saves/$COPIE"
    rm -f "$P/saves/$COPIE/session.lock"
    if [ -z "${ORDRES:-}" ]; then
      ORDRES="$P/playdriver/ordres-pose.txt"
      ordres_pose "$SAVES/$NOM/interregne_terrain_accidente.txt" > "$ORDRES"
    fi
    [ "$ORDRES" = main ] || [ -f "$ORDRES" ] || { echo "ÉCHEC : ordres introuvables : $ORDRES" >&2; exit 2; }
    # UiShot ouvre le monde ; sans ville il renonce au bout de 2 min (« ERROR timed out » dans done.txt, normal), puis PlayDriver joue
    printf 'world=%s\nscreen=none\n' "$COPIE" > "$P/uishot/request.properties"
    fin_pose() {
      # un client resté ouvert (ordres sans « quit », délai dépassé) : seulement le pilote1 de ce worktree
      powershell.exe -NoProfile -Command "Get-CimInstance Win32_Process -Filter \"name='java.exe'\" | Where-Object { \$_.CommandLine -like '*$WT*pilote1Run*' -and \$_.CommandLine -notlike '*GradleDaemon*' -and \$_.CommandLine -notlike '*gradle-launcher*' } | ForEach-Object { Stop-Process -Id \$_.ProcessId -Force; 'client arrêté ' + \$_.ProcessId }" || true
      rm -f "$P/uishot/request.properties"
    }
    trap fin_pose EXIT
    echo "monde_accidente : PlayDriver sur $COPIE (journal : run/monde_accidente_pose.log)"
    ./gradlew runPilote1 --console=plain > run/monde_accidente_pose.log 2>&1 &
    GRADLE=$!
    if [ "$ORDRES" != main ]; then
      while kill -0 "$GRADLE" 2>/dev/null && [ ! -f "$P/uishot/done.txt" ]; do sleep 2; done
      if kill -0 "$GRADLE" 2>/dev/null; then
        cp "$ORDRES" "$P/playdriver/inbox.tmp" && mv "$P/playdriver/inbox.tmp" "$P/playdriver/inbox.txt"
        echo "ordres envoyés"
      fi
    fi
    wait "$GRADLE" || true
    grep -a "ERREUR" "$P/playdriver/outbox.txt" && echo "AVERTISSEMENT : un ordre PlayDriver a échoué (run/client1/playdriver/outbox.txt)" >&2
    ls "$P"/playdriver/out/pose-*.png > /dev/null 2>&1 || { echo "ÉCHEC : aucune image pose-*.png, voir run/monde_accidente_pose.log et $P/playdriver/outbox.txt" >&2; exit 1; }
    cp "$P"/playdriver/out/pose-*.png "$DEST/"
    cp "$P/playdriver/outbox.txt" "$DEST/pose-outbox.txt"
    rm -rf "${P:?}/saves/$COPIE"
    echo "monde_accidente : $(ls "$DEST"/pose-*.png | wc -l) images dans $DEST"
    ;;
  *)
    echo "usage : monde_accidente.sh [monde|avant|j1|territoire|captures <dossier>|captures-territoire <dossier>|captures-pose <dossier>]" >&2
    exit 2
    ;;
esac
