#!/usr/bin/env bash
# Une vraie caravane (charrette, conducteur, escorte) suivie par un client, ses positions relevees a chaque tick, puis
# lues par caravane_recul.py. Monde : ColoniesV2 (route de 400 blocs avec virages et 25 blocs de montee).
# Depuis <worktree>/mod, sous heavy.sh, en arriere-plan :
#   bash "/c/Users/waete/.claude/skills/oneshot/heavy.sh" "caravane" -- bash tools/caravane_recul.sh <ordres> <releve>...
# <ordres> : ordres PlayDriver (tools/caravane_recul.txt) ; <releve> : noms donnes a l'ordre « caravane ».
set -u
MONDE="ColoniesV2"
SRC="run/client/saves/$MONDE"
P=run/client1
LOG=run/caravane.log
ORDRES="$1"; shift
[ -f "$SRC/level.dat" ] || { echo "Monde « $MONDE » absent : ./gradlew syncEnv"; exit 1; }
WT="$(basename "$(git rev-parse --show-toplevel)")"
FLAG="$(cd "$(git rev-parse --git-common-dir)/.." && pwd)/.claude/testing.flag"
cleanup() {
  powershell.exe -NoProfile -Command "Get-CimInstance Win32_Process -Filter \"name='java.exe'\" | Where-Object { \$_.CommandLine -like '*$WT*pilote1Run*' -and \$_.CommandLine -notlike '*GradleDaemon*' } | ForEach-Object { Stop-Process -Id \$_.ProcessId -Force }"
  rm -f "$P/uishot/request.properties" "$FLAG"
}
trap cleanup EXIT
echo "Client PlayDriver, caravane (caravane_recul.sh)" > "$FLAG"
rm -rf "$P/saves/$MONDE" "$P/playdriver" "$P/uishot"
mkdir -p "$P/saves" "$P/playdriver" "$P/uishot"
cp -r "$SRC" "$P/saves/$MONDE"
rm -f "$P/saves/$MONDE/session.lock"
printf 'world=%s\nscreen=none\n' "$MONDE" > "$P/uishot/request.properties"
: > "$LOG"
./gradlew runPilote1 --console=plain > "$LOG" 2>&1 &
GRADLE=$!
while kill -0 "$GRADLE" 2>/dev/null && [ ! -f "$P/uishot/done.txt" ]; do sleep 2; done
if kill -0 "$GRADLE" 2>/dev/null; then
  cp "$ORDRES" "$P/playdriver/inbox.tmp" && mv "$P/playdriver/inbox.tmp" "$P/playdriver/inbox.txt"
fi
wait "$GRADLE"; code=$?
tail -5 "$P/playdriver/outbox.txt" 2>/dev/null
for r in "$@"; do python tools/caravane_recul.py "$P/playdriver/$r.csv"; done
exit $code
