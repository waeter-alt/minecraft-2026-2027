#!/usr/bin/env bash
# Guerre simple : une bataille entière entre deux villes, sur un serveur dédié local, avec ses preuves. Depuis mod/, sous le verrou :
#   bash ~/.claude/skills/oneshot/heavy.sh "guerre réduit" -- bash tools/guerre_simple.sh reduit
#       sans client (environ 20 min) : table des forces, positions, ticks avec et sans bataille
#   ONESHOT_TIMEOUT=5400 bash ~/.claude/skills/oneshot/heavy.sh "guerre images" -- bash tools/guerre_simple/clients.sh 1|2
#       un ou deux clients cachés : images du rassemblement, de la brèche et du repli, positions, ticks
#   ONESHOT_TIMEOUT=7200 bash ~/.claude/skills/oneshot/heavy.sh "guerre à deux" -- bash tools/guerre_simple/clients.sh jeu
#       deux clients cachés qui jouent par les vrais écrans : attaquer, se rendre, s'allier, piller, se venger, se battre
#       INTERACTIF=1 : après le déroulé, lit run/guerre-simple/jeu_a_deux/suite.txt (mêmes ordres) jusqu'à une ligne « fin »
#       DEROULE=<fichier> : un autre déroulé que tools/guerre_simple/jeu_a_deux.txt
#   DEROULE=tools/guerre_simple/repli_archeres.txt ... guerre_simple.sh reduit : une ville sans muraille et des archères de niveau 3 (environ 6 min)
# Tout est créé ici : monde neuf (graine fixe), deux villes, mur, écoles, garnison. Le monde bâti est gardé d'un passage à l'autre
# dans run/guerre-simple/monde ; NEUF=1 le refait.
# Le terrain est relâché avant la mesure : la bataille paie ce que le jeu paie pour le charger. TERRAIN=gardé le tient chargé d'avance.
# Variables : TERRAIN=froid|gardé, GRAINE=<n>, LEG=12 ARC=8 (troupes de l'attaque), GARDES_LEG=8 GARDES_ARC=6 NIVEAU=1 (garnison), XMX_SERVEUR, XMX_CLIENT.
# Sorties, refaites à chaque passage : run/guerre-simple/<mode>/ (deroule.log, resultat.txt, mesure-troupes.txt et .csv,
# bataille-*.csv et -resume.txt, ticks.csv, ticks.txt, images/). Code 0 : tout est PASS ; 1 : un FAIL ; 3 : arrêté (jeu, mémoire).
set -u
main() {
cd "$(dirname "$0")/.."
MODE="${1:-reduit}"
case "$MODE" in
  reduit) CLIENTS=0 ; RAM_MIN=3584 ;;
  un_client) RAM_MIN=6144 ;;
  deux_clients|jeu_a_deux) RAM_MIN=9216 ;;
  *) echo "usage : guerre_simple.sh reduit, ou guerre_simple/clients.sh 1|2|jeu" >&2; exit 2 ;;
esac
[ -n "${CLIENTS:-}" ] || { echo "Avec des clients, passer par tools/guerre_simple/clients.sh (il prend le verrou client)." >&2; exit 2; }
case "${TERRAIN:=froid}" in froid) CHARGER=false ;; gardé) CHARGER=true ;; *) echo "TERRAIN=froid ou TERRAIN=gardé" >&2; exit 2 ;; esac
export CLIENTS XMX_SERVEUR="${XMX_SERVEUR:-3G}" XMX_CLIENT="${XMX_CLIENT:-2500M}"
SERVER=run/server
BASE=run/guerre-simple
NOM=guerre_simple
GRAINE="${GRAINE:-20261231}"
FLAG="$(git rev-parse --path-format=absolute --git-common-dir)/../.claude/testing.flag"

if ! grep -qE '^\s*eula\s*=\s*true' "$SERVER/eula.txt" 2>/dev/null; then
  echo "guerre_simple : contrat de Minecraft non accepté dans mod/$SERVER/eula.txt. Seul Duncan l'accepte (eula=true)."; exit 5
fi
# La place est prise : un peu de patience pour la mémoire, plutôt que tout refaire
for i in 1 2 3 4 5 6 7 8 9 10; do
  python -I -X utf8 tools/partie_finale.py garde "$RAM_MIN"; g=$?
  [ $g = 4 ] && [ "$i" -lt 10 ] || break
  sleep 60
done
[ $g = 0 ] || exit $g

mkdir -p "$SERVER/config" "$BASE" run/client
SAUVE="$(mktemp -d "$BASE/avant.XXXXXX")"
RENDUS="$SERVER/server.properties $SERVER/ops.json $SERVER/config/interregne-server.toml run/client/options.txt"
for f in $RENDUS; do [ -f "$f" ] && cp "$f" "$SAUVE/$(basename "$f")"; done
MOT="guerre_simple : bataille sur serveur de test ($MODE, $$)"
[ -e "$FLAG" ] || echo "$MOT" > "$FLAG"
menage() {
  # Seulement les JVM notées par le pilote de ce passage, et encore là
  for f in "$BASE/$MODE/pids.txt" "$BASE/monde-neuf/pids.txt"; do
    [ -f "$f" ] || continue
    for p in $(grep -oE 'jvm=[0-9]+' "$f" | cut -d= -f2); do
      powershell.exe -NoProfile -Command "Get-CimInstance Win32_Process -Filter 'ProcessId=$p' | Where-Object { \$_.Name -eq 'java.exe' -and \$_.CommandLine -match 'serverRun|pilote[12]Run' } | ForEach-Object { Stop-Process -Id \$_.ProcessId -Force; 'arrêté ' + \$_.ProcessId }"
    done
  done
  for f in $RENDUS; do if [ -f "$SAUVE/$(basename "$f")" ]; then cp "$SAUVE/$(basename "$f")" "$f"; else rm -f "$f"; fi; done
  rm -rf "$SAUVE" "${SERVER:?}/$NOM"
  rm -f "$SERVER/releves/mesure-troupes.csv" "$SERVER/releves/mesure-troupes.txt"; rmdir "$SERVER/releves" 2>/dev/null
  [ "$(cat "$FLAG" 2>/dev/null)" = "$MOT" ] && rm -f "$FLAG"
}
trap menage EXIT

PORT=25781; RCON_PORT=25782; RCON_PASS="guerre-$RANDOM$RANDOM"
cat > "$SERVER/server.properties" <<PROPS
level-name=$NOM
level-type=minecraft\:normal
level-seed=$GRAINE
gamemode=creative
difficulty=normal
spawn-monsters=false
spawn-animals=false
spawn-protection=0
max-tick-time=-1
online-mode=false
allow-flight=true
server-port=$PORT
enable-rcon=true
rcon.port=$RCON_PORT
rcon.password=$RCON_PASS
broadcast-rcon-to-ops=false
view-distance=6
simulation-distance=5
max-players=4
PROPS
if [ "$CLIENTS" != 0 ] && [ -f run/client/options.txt ]; then
  sed -i -e 's/^renderDistance:.*/renderDistance:6/' -e 's/^simulationDistance:.*/simulationDistance:5/' run/client/options.txt
fi

passage() {  # $1 = déroulé, $2 = dossier de sortie
  rm -rf "${BASE:?}/$2"; mkdir -p "$BASE/$2"
  python -I -X utf8 tools/guerre_simple/pilote.py "${3:-tools/guerre_simple/$1.txt}" "$2" "$BASE/$2" "$PORT" "$RCON_PORT" "$RCON_PASS" "$BASE/$2/images" "$RAM_MIN"
  local c=$?
  cp "$SERVER/logs/latest.log" "$BASE/$2/serveur.log" 2>/dev/null
  cp "$SERVER"/releves/mesure-troupes.* "$BASE/$2/" 2>/dev/null
  return $c
}

echo "commit $(git rev-parse --short HEAD), mode $MODE, terrain $TERRAIN, $(date '+%Y-%m-%d %H:%M:%S')"
if [ "${NEUF:-0}" = 1 ] || [ "$(cat "$BASE/graine.txt" 2>/dev/null)" != "$GRAINE" ] || [ ! -f "$BASE/monde/level.dat" ]; then
  rm -rf "$BASE/monde" "$BASE/graine.txt" "${SERVER:?}/$NOM"
  mkdir -p "$SERVER/$NOM/data"
  # Marchés impériaux déjà semés : rien ne se pose tout seul près de l'apparition
  python -I -c "
import gzip, struct, sys
def s(t): b=t.encode(); return struct.pack('>H', len(b)) + b
data = b'\x0a' + s('') + b'\x0a' + s('data') + b'\x0c' + s('sites') + struct.pack('>i', 0) + b'\x01' + s('seeded') + b'\x01' + b'\x00' + b'\x03' + s('DataVersion') + struct.pack('>i', 3955) + b'\x00'
gzip.open(sys.argv[1], 'wb').write(data)
" "$SERVER/$NOM/data/interregne_market_sites.dat"
  passage monde monde-neuf || { echo "guerre_simple : monde pas prêt, voir $BASE/monde-neuf/"; exit 1; }
  echo "$GRAINE" > "$BASE/graine.txt"
fi
# Lus par le déroulé comme des variables
python -I -X utf8 - "$BASE/vars.json" "LEG=${LEG:-12}" "ARC=${ARC:-8}" "GARDES_LEG=${GARDES_LEG:-8}" "GARDES_ARC=${GARDES_ARC:-6}" "NIVEAU=${NIVEAU:-1}" "TERRAIN=$TERRAIN" "CHARGER=$CHARGER" <<'PY'
import json, sys
v = json.load(open(sys.argv[1], encoding="utf-8"))
v.update(a.split("=", 1) for a in sys.argv[2:])
json.dump(v, open(sys.argv[1], "w", encoding="utf-8"), indent=1)
PY
passage "$MODE" "$MODE" "${DEROULE:-}"; code=$?
echo "Sorties :"; ls -l --time-style=+'%Y-%m-%d %H:%M:%S' "$BASE/$MODE" | tail -n +2
return $code
}; main "$@"; exit $?   # une seule ligne : bash a tout lu avant de lancer, on peut retoucher ce fichier pendant un passage
