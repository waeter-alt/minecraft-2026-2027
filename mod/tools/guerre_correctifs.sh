#!/usr/bin/env bash
# Correctifs de guerre GUE-02, GUE-03, GUE-07 sur une vraie colonie (scénario guerre-correctifs) : copie SandboxV2 dans
# run/server/world et lance runServer, qui s'arrête seul. Depuis mod/, sous heavy.sh.
set -u
cd "$(dirname "$0")/.."
rm -rf run/server/world
cp -r run/client/saves/SandboxV2 run/server/world
rm -f run/server/world/session.lock
mkdir -p run/server/scenario
rm -f run/server/scenario/done.txt
echo eula=true > run/server/eula.txt
# Un autre serveur de test (autre worktree) peut tenir le port par défaut : un port à part, sans toucher au reste des réglages
if [ -f run/server/server.properties ]; then
  sed -i 's/^server-port=.*/server-port=25731/' run/server/server.properties
else
  echo server-port=25731 > run/server/server.properties
fi
printf 'scenario=guerre-correctifs\nticks=20000\nevery=500\nstop=true\n' > run/server/scenario/request.properties
./gradlew runServer --console=plain -q > run/guerre-correctifs.log 2>&1
echo "runServer : code $?"
cat run/server/scenario/done.txt 2>/dev/null || echo "pas de done.txt"
