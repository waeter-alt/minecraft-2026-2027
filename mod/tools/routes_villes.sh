#!/usr/bin/env bash
# Trois routes commerciales sur terrain naturel, puis une ville qui grandit sur chacune : la route recule, contourne, passe
# dessous (scénario routes-villes, dev/RouteVilles). Images « avant » et « après » aux mêmes endroits, à hauteur de joueur.
# Tout est créé ici : le monde (graine fixe, GRAINE=<n> pour une autre), les villes, les poses.
#
#   cd mod && bash tools/routes_villes.sh monde               run/client/saves/Routes_avant et Routes_apres, rapport dans chacun
#   cd mod && bash tools/routes_villes.sh captures <dossier>  rv-avant-*.png et rv-apres-*.png (RouteShot, client caché et muet) ;
#                                                             TAILLE=1280x720 pour une autre fenêtre
#
# Git Bash, client Minecraft fermé, sous le verrou heavy.sh quand un agent le lance.
set -euo pipefail
cd "$(dirname "$0")/.."
SERVER=run/server
SAVES=run/client/saves
PROPS="$SERVER/server.properties"
NOM=Routes_villes
FLAG="$(git rev-parse --path-format=absolute --git-common-dir)/../.claude/testing.flag"

case "${1:-}" in
  monde)
    mkdir -p "$SERVER/scenario" "$SAVES"
    rm -rf "${SERVER:?}/$NOM" "$SERVER/scenario/routes_avant" "$SERVER/scenario/done.txt"
    mkdir -p "$SERVER/$NOM/data"
    # Marchés impériaux déjà semés : rien n'est posé tout seul près de l'apparition
    python -I -c "
import gzip, struct, sys
def s(t): b=t.encode(); return struct.pack('>H', len(b)) + b
data = b'\x0a' + s('') + b'\x0a' + s('data') + b'\x0c' + s('sites') + struct.pack('>i', 0) + b'\x01' + s('seeded') + b'\x01' + b'\x00' + b'\x03' + s('DataVersion') + struct.pack('>i', 3955) + b'\x00'
gzip.open(sys.argv[1], 'wb').write(data)
" "$SERVER/$NOM/data/interregne_market_sites.dat"
    SAUVE=""
    if [ -f "$PROPS" ]; then SAUVE="$(mktemp "$SERVER/server.properties.avant_routes.XXXXXX")"; cp "$PROPS" "$SAUVE"; fi
    [ -e "$FLAG" ] && MIEN= || MIEN=1
    [ -z "$MIEN" ] || echo "routes_villes : serveur de test" > "$FLAG"
    trap 'rm -f "$SERVER/scenario/request.properties"; [ -z "$MIEN" ] || rm -f "$FLAG"; if [ -n "$SAUVE" ]; then mv -f "$SAUVE" "$PROPS"; else rm -f "$PROPS"; fi' EXIT
    cat > "$PROPS" <<PROPS
level-name=$NOM
level-type=minecraft\:normal
level-seed=${GRAINE:-20261221}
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
    printf 'scenario=routes-villes\nticks=80000\nevery=2000\nstop=true\n' > "$SERVER/scenario/request.properties"
    ./gradlew runServer --console=plain > "$SERVER/routes_villes.log" 2>&1 || true
    [ -f "$SERVER/scenario/done.txt" ] || { echo "ÉCHEC : pas de rapport, voir $SERVER/routes_villes.log" >&2; exit 1; }
    cat "$SERVER/scenario/done.txt"
    if grep -qE '^(FAIL|ERROR)' "$SERVER/scenario/done.txt"; then echo "ÉCHEC : scénario pas entièrement vert" >&2; exit 1; fi
    for etat in avant apres; do
      rm -rf "${SAVES:?}/Routes_$etat"
      if [ "$etat" = avant ]; then mv "$SERVER/scenario/routes_avant" "$SAVES/Routes_avant"; else mv "$SERVER/$NOM" "$SAVES/Routes_apres"; fi
      rm -f "$SAVES/Routes_$etat/session.lock"
      sed "s/^rv-/rv-$etat-/" "$SERVER/scenario/routes-$etat-shots.txt" > "$SAVES/Routes_$etat/poses.txt"
      cp "$SERVER/scenario/done.txt" "$SAVES/Routes_$etat/rapport.txt"
    done
    ;;
  captures)
    DEST="${2:?dossier des images}"
    [ -f "$SAVES/Routes_apres/level.dat" ] || bash "$0" monde
    for etat in avant apres; do
      TAILLE="${TAILLE:-1280x720}" SETTLE="${SETTLE:-200}" INTERREGNE_ARRIERE_PLAN=1 bash tools/routeshot_copie.sh "$SAVES/Routes_$etat" "$SAVES/Routes_$etat/poses.txt" "$DEST" rv
    done
    ;;
  *)
    echo "usage : routes_villes.sh monde | captures <dossier>" >&2; exit 2 ;;
esac
