#!/usr/bin/env bash
# Contrôle en jeu du monde fini par RouteShot (client caché, muet, shader Solas), depuis <worktree>/mod, sous heavy.sh :
#   bash ~/.claude/skills/oneshot/heavy.sh M2-captures -- bash tools/cite_monde/controle_jeu.sh
# Variables : MONDE (défaut run/monde-travail/Couronne_vacante), OUT (défaut run/monde-travail/Couronne_vacante_travail/jeu),
#             POSES (fichier de poses ; défaut : calculées par poses_controle.py), DISTANCE (chunks, défaut 20).
# Le monde est COPIÉ dans run/client/saves (le monde fini n'est jamais ouvert ni enregistré par le client), la copie
# est effacée à la fin. Les commandes de contrôle (zone musicale, trésor, heure, météo) répondent dans <OUT>.log.
set -u
ROOT="$(cd "$(git rev-parse --git-common-dir)/.." && pwd)"
WT="$(basename "$(git rev-parse --show-toplevel)")"
MONDE="${MONDE:-run/monde-travail/Couronne_vacante}"
OUT="${OUT:-${MONDE}_travail/jeu}"
NOM="Couronne_vacante_controle"
RS=run/client/routeshot
IRIS=run/client/config/iris.properties
SS=run/client/config/shouldersurfing-client.toml
SHADER="Solas Shader V3.9.zip"
FLAG="$ROOT/.claude/testing.flag"
[ -f "run/client/shaderpacks/$SHADER" ] || { echo "Shader absent : run/client/shaderpacks/$SHADER (./gradlew syncEnv)"; exit 1; }
SAUVE="$(mktemp -d)"
mkdir -p "$OUT" "$RS"
echo "Contrôle en jeu du monde de playtest (controle_jeu.sh)" > "$FLAG"
[ -f "$IRIS" ] && cp "$IRIS" "$SAUVE/iris.properties"
[ -f "$SS" ] && cp "$SS" "$SAUVE/ss.toml"
cleanup() {
  if [ -f "$SAUVE/iris.properties" ]; then cp "$SAUVE/iris.properties" "$IRIS"; else rm -f "$IRIS"; fi
  [ -f "$SAUVE/ss.toml" ] && cp "$SAUVE/ss.toml" "$SS"
  rm -f "$RS/request.properties" "$RS/shots.txt" "$FLAG"
  rm -rf "run/client/saves/$NOM" "$SAUVE"
}
trap cleanup EXIT
mkdir -p "$(dirname "$IRIS")"; touch "$IRIS"
sed -i '/^\(enableShaders\|shaderPack\)=/d' "$IRIS"
[ -n "$(tail -c1 "$IRIS")" ] && echo >> "$IRIS"
printf 'enableShaders=true\nshaderPack=%s\n' "$SHADER" >> "$IRIS"
[ -f "$SS" ] && sed -i 's/^\(\s*default_perspective\s*=\s*\).*/\1"FIRST_PERSON"/; s/^\(\s*remember_last_perspective\s*=\s*\).*/\1false/' "$SS"
rm -rf "run/client/saves/$NOM"; cp -r "$MONDE" "run/client/saves/$NOM"
if [ -n "${POSES:-}" ]; then cp "$POSES" "$RS/shots.txt"
else python tools/cite_monde/poses_controle.py --sortie "$MONDE" > "$RS/shots.txt"; fi
# deux poses d'attente : le monde se charge et la lumière se calcule autour de la première vraie pose
{ first=$(head -1 "$RS/shots.txt"); for k in 1 2; do echo "_attente$k ${first#* }"; done; cat "$RS/shots.txt"; } > "$SAUVE/s.txt"
mv "$SAUVE/s.txt" "$RS/shots.txt"
rm -rf "$RS/out" "$RS/done.txt"
cat > "$RS/request.properties" <<REQ
world=$NOM
shots=routeshot/shots.txt
dimension=minecraft:overworld
size=1600x900
settle=${SETTLE:-80}
distance=${DISTANCE:-20}
gui=false
quit=true
commands=time set 1500;weather clear;interregne musique cite info;execute if block 11 104 1746 minecraft:air run say TRESOR-ANCRE-AIR;execute unless block 11 104 1746 minecraft:air run say TRESOR-ANCRE-PLEIN
REQ
timeout 1500 ./gradlew runClient --console=plain > "$OUT.log" 2>&1
code=$?
powershell.exe -NoProfile -Command "Get-CimInstance Win32_Process -Filter \"name='java.exe'\" | Where-Object { \$_.CommandLine -like '*$WT*' -and \$_.CommandLine -notlike '*GradleDaemon*' -and \$_.CommandLine -notlike '*gradle-launcher*' } | ForEach-Object { Stop-Process -Id \$_.ProcessId -Force; 'client arrete ' + \$_.ProcessId }"
rm -rf "$OUT"; mkdir -p "$OUT"; cp -r "$RS/out/." "$OUT/" 2>/dev/null; rm -f "$OUT"/_attente*.png
cp "$RS/done.txt" "$OUT/done.txt" 2>/dev/null
grep -a -E "Cité|cité|TRESOR|Zone musicale|foule|ERROR.*interregne|Exception" "$OUT.log" | cut -c1-240 > "$OUT/journal-cite.txt"
echo "code $code, captures $(ls "$OUT" | grep -c png), $(tail -1 "$OUT/done.txt" 2>/dev/null || echo 'done absent')"
