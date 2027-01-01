#!/usr/bin/env bash
# Partie finale du pré-test : un serveur dédié (runServer) et deux clients PlayDriver cachés (runPilote1 = Duncan,
# runPilote2 = Luca), sous UNE prise du verrou machine « client ». Depuis mod/, en arrière-plan :
#   ONESHOT_TIMEOUT=14400 bash ~/.claude/skills/oneshot/heavy.sh "partie finale" -- bash tools/partie_finale.sh acte 4
#   … partie_finale.sh tout          les actes 1 à 7 à la suite
#   … partie_finale.sh essai         tools/partie_finale/essai.txt (mise au point)
#   … partie_finale.sh fichier <déroulé>
#   … partie_finale.sh acte "2 run/x.txt"   actes et déroulés à la suite
# Variables :
#   MONDE=<dossier>       monde de départ (« depart monde ») ; défaut : le monde livré par M2 (pretest-monde)
#   CLIENTS=2             2 : exception validée par Duncan, la nuit et quand il ne joue pas (11 Go libres exigés) ;
#                         1 : un seul client (7 Go)
#   VUE=6                 distance d'affichage du serveur et des clients, en chunks (à deux clients)
#   XMX_SERVEUR=4G XMX_CLIENT=3G   mémoire maximale des JVM du jeu
# Avant de lancer : aucun jeu (jeux.txt de heavy.sh, jeu Steam/Epic/Xbox, Minecraft de Duncan, processus inconnu de plus
# de 2,5 Go comme Polaris) et assez de RAM libre. Pendant la partie, le même garde tourne toutes les 20 s : si un jeu
# démarre, la partie arrête proprement ses propres processus (PID notés dans run/partie-finale/<acte>/pids.txt) et sort
# en code 3. Distance d'affichage courte (6 chunks) pour le serveur et les clients, rendue telle quelle à la fin.
# Sorties : run/partie-finale/<acte>/ (deroule.log, resultat.txt, journaux, relevés), états entre actes dans
# run/partie-finale/etats/, captures dans .claude/oneshot/pretest-complet/captures/partie/.
set -u
main() {
cd "$(dirname "$0")/.."
[ -f gradlew ] || { echo "A lancer depuis <worktree>/mod"; exit 2; }
MODE="${1:-essai}"
case "$MODE" in
  acte) ACTES="${2:?numéro de l acte manquant}" ;;
  tout) ACTES="1 2 3 4 5 6 7" ;;
  essai) ACTES="essai" ;;
  fichier) ACTES="fichier" ; FICHIER="${2:?déroulé}" ;;
  *) echo "usage : partie_finale.sh acte N | tout | essai | fichier <déroulé>"; exit 2 ;;
esac
CLIENTS="${CLIENTS:-2}"; export CLIENTS
# Copie locale du monde livré par M2 (pretest-monde/mod/run/monde-travail/Couronne_vacante), prise une fois qu'il est figé
MONDE="${MONDE:-run/partie-finale/monde-livre}"
if [ "$CLIENTS" = 2 ]; then RAM_MIN=11264; VUE="${VUE:-6}"
else
  # repli à un client, souvent pendant que Duncan joue : JVM plus petites, vue courte
  RAM_MIN=4608; VUE=4
  export XMX_SERVEUR="${XMX_SERVEUR:-2G}" XMX_CLIENT="${XMX_CLIENT:-2G}"
fi
ROOT="$(cd "$(git rev-parse --git-common-dir)/.." && pwd)"
WT="$(basename "$(git rev-parse --show-toplevel)")"
TOP="$(git rev-parse --show-toplevel)"
CAPTURES="$TOP/.claude/oneshot/pretest-complet/captures/partie"
FLAG="$ROOT/.claude/testing.flag"
EULA_SRC="$ROOT/../mc-jouer/mod/run/server/eula.txt"
[ -f "$EULA_SRC" ] || EULA_SRC="$(cd "$ROOT/.." && pwd)/mc-jouer/mod/run/server/eula.txt"

# verrou déjà pris : on attend jusqu'à ATTENTE_GARDE s (défaut 1800) que le jeu se ferme ou que la RAM revienne
for i in $(seq 0 $(( ${ATTENTE_GARDE:-1800} / 60 ))); do
  python -I -X utf8 tools/partie_finale.py garde "$RAM_MIN"
  g=$?
  [ $g = 0 ] && break
  [ "$i" -lt $(( ${ATTENTE_GARDE:-1800} / 60 )) ] && sleep 60
done
[ $g = 0 ] || { echo "partie_finale : pas de lancement (code $g)"; exit $g; }
if ! grep -q "eula=true" "$EULA_SRC" 2>/dev/null; then
  echo "partie_finale : EULA introuvable ou non acceptée ($EULA_SRC) : on ne l'accepte pas à la place de Duncan."; exit 5
fi

SAUVE="$(mktemp -d)"
cp run/server/server.properties "$SAUVE/server.properties" 2>/dev/null
cp run/server/ops.json "$SAUVE/ops.json" 2>/dev/null
cp run/server/config/interregne-server.toml "$SAUVE/interregne-server.toml" 2>/dev/null
cp run/client/options.txt "$SAUVE/options.txt" 2>/dev/null
cleanup() {
  # deux passes : un client que Gradle lançait encore pendant l'arrêt n'apparaît qu'après la première
  powershell.exe -NoProfile -Command "Get-CimInstance Win32_Process -Filter \"name='java.exe'\" | Where-Object { (\$_.CommandLine -like '*$WT*pilote1Run*' -or \$_.CommandLine -like '*$WT*pilote2Run*' -or \$_.CommandLine -like '*$WT*serverRun*') -and \$_.CommandLine -notlike '*GradleDaemon*' -and \$_.CommandLine -notlike '*gradle-wrapper*' } | ForEach-Object { Stop-Process -Id \$_.ProcessId -Force; 'arrêté ' + \$_.ProcessId }"
  sleep 30
  powershell.exe -NoProfile -Command "Get-CimInstance Win32_Process -Filter \"name='java.exe'\" | Where-Object { (\$_.CommandLine -like '*$WT*pilote1Run*' -or \$_.CommandLine -like '*$WT*pilote2Run*' -or \$_.CommandLine -like '*$WT*serverRun*') -and \$_.CommandLine -notlike '*GradleDaemon*' -and \$_.CommandLine -notlike '*gradle-wrapper*' } | ForEach-Object { Stop-Process -Id \$_.ProcessId -Force; 'arrêté ' + \$_.ProcessId }"
  [ -f "$SAUVE/server.properties" ] && cp "$SAUVE/server.properties" run/server/server.properties
  [ -f "$SAUVE/ops.json" ] && cp "$SAUVE/ops.json" run/server/ops.json
  [ -f "$SAUVE/interregne-server.toml" ] && cp "$SAUVE/interregne-server.toml" run/server/config/interregne-server.toml
  [ -f "$SAUVE/options.txt" ] && cp "$SAUVE/options.txt" run/client/options.txt
  rm -f "$FLAG"
  rm -rf "$SAUVE"
}
trap cleanup EXIT
echo "Partie finale : serveur dédié + $CLIENTS client(s) PlayDriver ($MODE ${2:-})" > "$FLAG"

mkdir -p run/server run/partie-finale/etats "$CAPTURES"
rm -rf run/server/scenario
[ -n "${SCENARIO:-}" ] && { mkdir -p run/server/scenario; cp "$SCENARIO" run/server/scenario/request.properties; }   # scénario serveur joué avec les clients
rm -f run/client1/interregne/vue-aerienne.txt run/client2/interregne/vue-aerienne.txt   # vue aérienne : nord en haut au départ
cp "$EULA_SRC" run/server/eula.txt
# sorts sans runes, comme chez les joueurs : sinon le serveur garde le réglage d'origine et le Mage ne lance rien
mkdir -p run/server/config/spell_engine && cp env/config/spell_engine/server.json5 run/server/config/spell_engine/server.json5
PORT=25751
RCON_PORT=25752
RCON_PASS="partie-$RANDOM$RANDOM"
touch run/server/server.properties
for kv in "server-port=$PORT" "enable-rcon=true" "rcon.port=$RCON_PORT" "rcon.password=$RCON_PASS" "online-mode=false" \
          "spawn-protection=0" "allow-flight=true" "view-distance=$VUE" "simulation-distance=4" "max-players=4" "motd=Partie finale"; do
  k="${kv%%=*}"
  sed -i "/^$k=/d" run/server/server.properties
  echo "$kv" >> run/server/server.properties
done
# Copiées dans run/client1 et run/client2 par preparePilote : distance courte pour les deux clients
sed -i -e "s/^renderDistance:.*/renderDistance:$VUE/" -e 's/^simulationDistance:.*/simulationDistance:4/' run/client/options.txt

echo "commit $(git rev-parse --short HEAD), monde $MONDE, clients $CLIENTS, actes $ACTES"
code=0
for A in $ACTES; do
  if [ "$A" = fichier ]; then D="$FICHIER"; A="$(basename "$FICHIER" .txt)"; elif [ -f "$A" ]; then D="$A"; A="$(basename "$A" .txt)"; elif [ "$A" = essai ]; then D=tools/partie_finale/essai.txt; else D="tools/partie_finale/acte$A.txt"; A="acte$A"; fi
  [ -f "$D" ] || { echo "Déroulé introuvable : $D"; code=2; break; }
  R="run/partie-finale/$A"
  rm -rf "$R" && mkdir -p "$R"
  # Le second client n'est lancé que si CLIENTS=2 : un déroulé à deux clients joue alors seul le client 1
  # un seul client : déroulé du mode repli s'il existe (Luca simulé côté serveur), sinon l'acte sans les lignes de Luca
  # (et sans le contrôle « ok/ko » qui suivait une ligne retirée : il aurait lu la réponse de Duncan)
  if [ "$CLIENTS" = 1 ] && [ -f "tools/partie_finale/repli/$A.txt" ]; then D="tools/partie_finale/repli/$A.txt"; fi
  if [ "$CLIENTS" = 1 ]; then
    awk '/^[ \t]*(2:|client-(start|quit|kill) 2|capture 2 )/ { retire=1; next } retire && /^(ok|ko)(-sortie)? / { next } { retire=0; print }' "$D" > "$R/deroule.txt"
  else cp "$D" "$R/deroule.txt"; fi
  echo "=== $A ($D)"
  python -I -X utf8 tools/partie_finale.py jouer "$R/deroule.txt" "$A" "$R" "$MONDE" "$PORT" "$RCON_PORT" "$RCON_PASS" "$CAPTURES" "$RAM_MIN"
  c=$?
  cp run/server/logs/latest.log "$R/serveur-latest.log" 2>/dev/null
  cp run/client1/logs/latest.log "$R/client1-latest.log" 2>/dev/null
  cp run/client2/logs/latest.log "$R/client2-latest.log" 2>/dev/null
  cp run/client1/playdriver/outbox.txt "$R/client1-outbox.txt" 2>/dev/null
  cp run/client2/playdriver/outbox.txt "$R/client2-outbox.txt" 2>/dev/null
  echo "=== $A : code $c, $(head -1 "$R/resultat.txt" 2>/dev/null)"
  [ $c = 0 ] || code=$c
  [ $c = 3 ] && break   # jeu détecté : on s'arrête là
done
return $code
}; main "$@"; exit $?   # une seule ligne : bash a tout lu avant de lancer, on peut retoucher ce fichier pendant un passage
