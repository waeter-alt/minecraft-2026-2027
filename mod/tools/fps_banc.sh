#!/usr/bin/env bash
# Fluidité ressentie (temps réel entre deux images), client caché, même monde, même trajet, mêmes réglages.
# Depuis mod/, sans autre Minecraft ouvert (le script refuse sinon) :
#   ONESHOT_SLOTS=1 bash ~/.claude/skills/oneshot/heavy.sh "banc fps" -- bash tools/fps_banc.sh pose [nom]
# Scénarios : tools/fpsbanc/*.txt (ordres : client/dev/BancFps.java). Résultats : run/fps-banc/<nom>/mesures.csv,
# une capture par ordre « image », les piles d'appels avec PROFIL=1.
# Variables : MONDE (source, copiée à chaque passage), DISTANCE, SIMULATION, TAILLE, SHADERS=1, DH=0, DHRAYON=128, TUTO=true, NEUF=1 (joueur sans ville), PROFIL=1,
#   MODESTE=1 (distance 8, 3 Go ou TAS=4G, 4 cœurs), COUPER="motif de jar…" (mods retirés le temps du passage), JVM="-D…"
set -u
cd "$(dirname "$0")/.."
SCRIPT="${1:?scénario}"; NOM="${2:-$SCRIPT}"
MONDE="${MONDE:-Couronne_vacante}"; COPIE=Banc_fps
C=run/client; OUT="run/fps-banc/$NOM"
[ -f "$C/saves/$MONDE/level.dat" ] || { echo "Monde absent : $C/saves/$MONDE (./gradlew syncEnv)"; exit 1; }
# Client ou serveur Minecraft (pas les démons Gradle)
jeux() { powershell.exe -NoProfile -NonInteractive -Command "(Get-CimInstance Win32_Process -Filter \"name='java.exe' or name='javaw.exe'\" | Where-Object { \$_.CommandLine -match 'modlauncher|forgeclient|forgeserver|DevLaunch|gametest' } | Measure-Object).Count" | tr -d '\r'; }
joueur() { powershell.exe -NoProfile -NonInteractive -Command "(Get-CimInstance Win32_Process -Filter \"name='java.exe' or name='javaw.exe'\" | Where-Object { \$_.CommandLine -match 'mc-jouer' -and \$_.CommandLine -match 'forgeclient|DevLaunch|modlauncher' } | Measure-Object).Count" | tr -d '\r'; }
[ "$(joueur)" = 0 ] || { echo "Quelqu'un joue depuis mc-jouer : passage refusé"; exit 3; }
# Un scénario qui mesure attend d'être seul (un serveur de test à côté fausse tout) ; des images seules n'en ont pas besoin
if grep -q '^mesure' "tools/fpsbanc/$SCRIPT.txt"; then
  for i in $(seq 60); do [ "$(jeux)" = 0 ] && break; [ "$i" = 1 ] && echo "Un autre Minecraft tourne : j'attends (15 min au plus)"; sleep 15; done
  [ "$(jeux)" = 0 ] || { echo "Un autre Minecraft tourne toujours : mesure refusée"; exit 3; }
fi
ROOT="$(cd "$(git rev-parse --git-common-dir)/.." && pwd)"; FLAG="$ROOT/.claude/testing.flag"
SAUVE="$(mktemp -d)"
cp "$C/options.txt" "$SAUVE/"; cp "$C/config/DistantHorizons.toml" "$C/config/iris.properties" "$SAUVE/"
mkdir -p "$SAUVE/mods"
remettre() {
  cp "$SAUVE/options.txt" "$C/options.txt"; cp "$SAUVE/DistantHorizons.toml" "$SAUVE/iris.properties" "$C/config/"
  mv "$SAUVE/mods/"*.jar "$C/mods/" 2>/dev/null
  rm -rf "$C/saves/$COPIE" "$SAUVE"; rm -f "$FLAG"
}
trap remettre EXIT
echo "Client caché : mesure de fluidité ($NOM)" > "$FLAG"
rm -rf "$C/saves/$COPIE" "$C/fpsbanc" "$OUT"; mkdir -p "$C/fpsbanc" "$OUT"
cp -r "$C/saves/$MONDE" "$C/saves/$COPIE"
# Un joueur sans ville ni progression, comme à la première connexion : dans la copie seulement
if [ "${NEUF:-0}" = 1 ]; then
  ( cd "$C/saves/$COPIE" && rm -rf minecolonies playerdata advancements stats data/minecolonies_colony_manager.dat data/interregne_tuto.dat \
      data/interregne_membres.dat data/interregne_regions.dat data/interregne_influence.dat data/interregne_regional_treasury.dat )
fi
cp "tools/fpsbanc/$SCRIPT.txt" "$C/fpsbanc/script.txt"
if [ "${MODESTE:-0}" = 1 ]; then
  DISTANCE="${DISTANCE:-8}"; SIMULATION="${SIMULATION:-6}"
  JVM="${JVM:-} -Xmx${TAS:-3G} -XX:ActiveProcessorCount=4"
fi
printf 'world=%s\nsize=%s\ndistance=%s\nsimulation=%s\ntuto=%s\nprofil=%s\nstyle=%s\n' "$COPIE" "${TAILLE:-1920x1080}" "${DISTANCE:-20}" \
  "${SIMULATION:-12}" "${TUTO:-false}" "$([ "${PROFIL:-0}" = 1 ] && echo true || echo false)" "${STYLE:-Pagoda}" > "$C/fpsbanc/request.properties"
[ "${DH:-1}" = 1 ] && DHM=DEFAULT || DHM=DISABLED
sed -i -E "s/^(\s*rendererMode = )\"[A-Z_]+\"/\1\"$DHM\"/" "$C/config/DistantHorizons.toml"
[ -n "${DHRAYON:-}" ] && sed -i -E "s/^(\s*lodChunkRenderDistanceRadius = )[0-9]+/\1$DHRAYON/" "$C/config/DistantHorizons.toml"
grep -q "^shaderPack=" "$C/config/iris.properties" || echo "shaderPack=" >> "$C/config/iris.properties"
if [ "${SHADERS:-0}" = 1 ]; then sed -i "s/^enableShaders=.*/enableShaders=true/; s/^shaderPack=.*/shaderPack=$(cd $C/shaderpacks && ls Solas*.zip | head -1)/" "$C/config/iris.properties"
else sed -i "s/^enableShaders=.*/enableShaders=false/" "$C/config/iris.properties"; fi
sed -i 's/^guiScale:.*/guiScale:4/' "$C/options.txt"
for motif in ${COUPER:-}; do mv "$C/mods/"*"$motif"*.jar "$SAUVE/mods/"; done
[ -n "${JVM:-}" ] && export JAVA_TOOL_OPTIONS="$JVM"
# Une autre tâche lourde pendant le passage (l'autre place du verrou) fausse la mesure : on le dit
# (ONESHOT_SEUL=1 prend les deux places : la deuxième est alors la nôtre)
VERROUS="${LOCALAPPDATA//\\//}/oneshot/locks"
nous() { [ -n "$(sed -n 's/^pid=//p' "$VERROUS/exclusif/owner" 2>/dev/null)" ] && cmp -s <(grep '^pid=' "$VERROUS/exclusif/owner") <(grep '^pid=' "$VERROUS/slot-2/owner"); }
( while [ -d "$SAUVE" ]; do [ -d "$VERROUS/slot-2" ] && ! nous && echo "tâche lourde à côté $(date +%T)" >> "$OUT/POLLUE"; sleep 5; done ) &
./gradlew runClient --console=plain ${COUPER:+-x syncEnvAuto} > "$OUT/client.log" 2>&1
autres="$(jeux)"; [ "$autres" = 0 ] || echo "ATTENTION : un autre Minecraft tourne à la fin du passage, mesure à refaire" | tee -a "$OUT/POLLUE"
cp -r "$C/fpsbanc/out/." "$OUT/" 2>/dev/null; cp "$C/fpsbanc/done.txt" "$OUT/" 2>/dev/null; cp "$C/logs/latest.log" "$OUT/" 2>/dev/null
cat "$OUT/done.txt" 2>/dev/null; column -s, -t "$OUT/mesures.csv" 2>/dev/null || cat "$OUT/mesures.csv"
[ -f "$OUT/POLLUE" ] && echo "MESURE POLLUÉE : voir $OUT/POLLUE"; true
