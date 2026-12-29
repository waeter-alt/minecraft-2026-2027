#!/usr/bin/env bash
# Les herses des murailles vues par un joueur : ouvertes et fermées aux 5 niveaux dans les deux sens, la chute et la
# remontée image par image, la bulle et le bandeau (1280x720 aux échelles 2 et 3). Client caché et muet.
# Depuis <worktree>/mod, sous heavy.sh, en arrière-plan :
#   bash "/c/Users/waete/.claude/skills/oneshot/heavy.sh" "herses captures" -- bash tools/herses_captures.sh
# Le monde est une copie neuve de Fermes_galerie (plat, installé par ./gradlew syncEnv) ; la ville, ses murs et l'ennemie
# sont bâtis par /herses_banc (dev/HersesBanc). SOLAS=1 : shader Solas actif, réglage remis ensuite.
# MARCHE=1 : les troupes en marche (contour bleu, contour rouge) à la place des herses.
# Images dans run/client1/playdriver/out, réponses dans run/client1/playdriver/outbox.txt, journal dans run/herses.log.
set -u
cd "$(dirname "$0")/.."
SRC="run/client/saves/Fermes_galerie"
P=run/client1
LOG=run/herses.log
IRIS=run/client/config/iris.properties
SS=run/client/config/shouldersurfing-client.toml
[ -f "$SRC/level.dat" ] || { echo "Monde « Fermes_galerie » absent : ./gradlew syncEnv"; exit 1; }
WT="$(basename "$(git rev-parse --show-toplevel)")"
FLAG="$(cd "$(git rev-parse --git-common-dir)/.." && pwd)/.claude/testing.flag"
SAUVE="$(mktemp -d)"
[ -f "$IRIS" ] && cp "$IRIS" "$SAUVE/iris"
[ -f "$SS" ] && cp "$SS" "$SAUVE/ss"
cleanup() {
  powershell.exe -NoProfile -Command "Get-CimInstance Win32_Process -Filter \"name='java.exe'\" | Where-Object { \$_.CommandLine -like '*$WT*pilote1Run*' -and \$_.CommandLine -notlike '*GradleDaemon*' } | ForEach-Object { Stop-Process -Id \$_.ProcessId -Force }"
  if [ "${SOLAS:-0}" = 1 ]; then
    if [ -f "$SAUVE/iris" ]; then cp "$SAUVE/iris" "$IRIS"; else rm -f "$IRIS"; fi
  fi
  [ -f "$SAUVE/ss" ] && cp "$SAUVE/ss" "$SS"
  # Un autre agent peut tester en même temps : son drapeau reste
  grep -qF "$MOI" "$FLAG" 2>/dev/null && rm -f "$FLAG"
  rm -rf "$SAUVE"
}
MOI="Client PlayDriver, herses (herses_captures.sh)"
trap cleanup EXIT
[ -e "$FLAG" ] || echo "$MOI" > "$FLAG"
if [ "${SOLAS:-0}" = 1 ]; then
  mkdir -p "$(dirname "$IRIS")"; touch "$IRIS"
  sed -i '/^\(enableShaders\|shaderPack\)=/d' "$IRIS"
  printf '\nenableShaders=true\nshaderPack=Solas Shader V3.9.zip\n' >> "$IRIS"
fi
# Première personne : à l'épaule, « look » tourne le joueur sans tourner la caméra
[ -f "$SS" ] && sed -i 's/^\(\s*default_perspective\s*=\s*\).*/\1"FIRST_PERSON"/; s/^\(\s*remember_last_perspective\s*=\s*\).*/\1false/' "$SS"
rm -rf "$P/saves/Herses_banc" "$P/playdriver" "$P/uishot"
mkdir -p "$P/saves" "$P/playdriver"
cp -r "$SRC" "$P/saves/Herses_banc"
rm -f "$P/saves/Herses_banc/session.lock"
PYTHONIOENCODING=utf-8 python tools/herses_captures.py > "$P/playdriver/inbox.txt"
./gradlew runPilote1 --console=plain > "$LOG" 2>&1
code=$?
grep -a "ERREUR\|ÉCHEC" "$P/playdriver/outbox.txt"
echo "herses_captures : code $code, $(ls "$P/playdriver/out" 2>/dev/null | wc -l) images"
exit $code
