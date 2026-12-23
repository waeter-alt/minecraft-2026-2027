#!/usr/bin/env bash
# Soldats en campagne et serveur qui plante (scénario garnison-crash, GUE-01) : copie SandboxV2 dans run/server/world,
# puis relance runServer tant que le scénario n'a pas écrit done.txt (chaque passage vérifie le précédent, joue
# l'étape suivante et tue le serveur sans arrêt propre). Depuis mod/, sous heavy.sh. ETAPES=... pour n'en jouer que certaines.
set -u
cd "$(dirname "$0")/.."
rm -rf run/server/world
cp -r run/client/saves/SandboxV2 run/server/world
rm -f run/server/world/session.lock
mkdir -p run/server/scenario
rm -f run/server/scenario/done.txt run/server/scenario/garnison-crash.state
echo eula=true > run/server/eula.txt
# Un autre serveur de test (autre worktree) peut tenir le port par défaut : un port à part, sans toucher au reste des réglages
if [ -f run/server/server.properties ]; then
  sed -i 's/^server-port=.*/server-port=25731/' run/server/server.properties
else
  echo server-port=25731 > run/server/server.properties
fi
printf 'scenario=garnison-crash\nticks=20\nevery=20\nstop=true\netapes=%s\n' \
  "${ETAPES:-depart-sauve,depart-sans-sauve,retour-sauve,retour-sans-sauve,mort-sauve}" > run/server/scenario/request.properties
for i in 1 2 3 4 5 6 7 8; do
  ./gradlew runServer --console=plain -q > "run/garnison-crash-$i.log" 2>&1
  echo "passage $i : code $?"
  [ -f run/server/scenario/done.txt ] && break
done
cat run/server/scenario/done.txt 2>/dev/null || echo "pas de done.txt"
