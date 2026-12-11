#!/usr/bin/env bash
# Refait de rien le monde de test Fermes_galerie : toutes les fermes servies (interregne_fermes/index.txt), une rangée par
# variante, niveaux 1 à 5 d'ouest en est, un panneau devant chaque ferme. Rien n'est supposé déjà en place dans run/.
#
#   cd mod && bash tools/fermes_galerie_world.sh          (Git Bash, client Minecraft fermé)
#
# 1. sauvegarde run/server/server.properties, puis écrit le sien (monde plat, herbe en Y -40, level-name=Fermes_galerie,
#    créatif, paisible, sans monstres), run/server/eula.txt et run/server/scenario/request.properties
#    (scenario=fermes-galerie, stop=true) ;
# 2. lance ./gradlew runServer : le scénario `fermes-galerie` (dev/FarmGalleryScenario) fonde une colonie à Dev, réclame
#    les chunks de la grille et construit chaque ferme comme un joueur, niveau après niveau (demande d'amélioration,
#    choix de culture, chantier InstantBuilder, champ planté mûr), puis pose allées et panneaux, fixe le point
#    d'apparition face à la rangée 1, écrit run/server/scenario/done.txt et arrête le serveur ;
# 3. refuse le résultat si done.txt manque ou contient une ligne FAIL / ERROR ;
# 4. range l'ancien run/client/saves/Fermes_galerie dans run/client/saves-old/Fermes_galerie_precedent, copie le nouveau
#    et y active les commandes (level.dat : allowCommands) ;
# 5. rétablit server.properties, même en cas d'échec (trap).
#
# Pourquoi l'herbe en Y -40 : certaines fermes creusent sous leur champ ; le monde plat par défaut (herbe en Y -61, trois
# couches de terre sur la bedrock) n'en laisse pas la place.
#
# Ensuite, pour partager le monde : ./gradlew publishSave -Psave="Fermes_galerie", puis commit de env/saves.json.
set -euo pipefail
NOM=Fermes_galerie

cd "$(dirname "$0")/.."

SERVER=run/server
PROPS="$SERVER/server.properties"
mkdir -p "$SERVER/scenario"
SAUVEGARDE=""
if [ -f "$PROPS" ]; then
  SAUVEGARDE="$(mktemp "$SERVER/server.properties.avant_galerie.XXXXXX")"
  cp "$PROPS" "$SAUVEGARDE"
fi
retablir() {
  rm -f "$SERVER/scenario/request.properties"
  if [ -n "$SAUVEGARDE" ]; then
    mv -f "$SAUVEGARDE" "$PROPS"
  else
    rm -f "$PROPS"
  fi
}
trap retablir EXIT

rm -rf "${SERVER:?}/$NOM" "$SERVER/scenario/done.txt"

cat > "$PROPS" <<PROPS
level-name=$NOM
motd=$NOM
level-type=minecraft\:flat
generator-settings={"layers"\:[{"block"\:"minecraft\:bedrock","height"\:1},{"block"\:"minecraft\:stone","height"\:20},{"block"\:"minecraft\:dirt","height"\:3},{"block"\:"minecraft\:grass_block","height"\:1}],"biome"\:"minecraft\:plains","structure_overrides"\:[],"features"\:false,"lakes"\:false}
generate-structures=false
level-seed=
gamemode=creative
difficulty=peaceful
spawn-monsters=false
spawn-animals=false
spawn-npcs=false
spawn-protection=0
max-tick-time=-1
online-mode=false
PROPS
echo "eula=true" > "$SERVER/eula.txt"
printf 'scenario=fermes-galerie\nticks=400000\nevery=10000\nstop=true\n' > "$SERVER/scenario/request.properties"

LOG="$SERVER/fermes_galerie_world.log"
echo "fermes_galerie_world : génération de $NOM par ./gradlew runServer (journal : $LOG)"
./gradlew runServer --console=plain > "$LOG" 2>&1 || true

DONE="$SERVER/scenario/done.txt"
if [ ! -f "$DONE" ]; then
  echo "ÉCHEC : $DONE absent, voir $LOG" >&2
  exit 1
fi
cat "$DONE"
if grep -qE '^(FAIL|ERROR)' "$DONE" || ! grep -qE '^PASS [0-9]+/[0-9]+ fermes au bon niveau' "$DONE"; then
  echo "ÉCHEC : le scénario fermes-galerie n'est pas entièrement vert, le monde n'est pas copié" >&2
  exit 1
fi
[ -f "$SERVER/$NOM/level.dat" ] || { echo "ÉCHEC : $SERVER/$NOM/level.dat absent" >&2; exit 1; }

SAVES=run/client/saves
OLD=run/client/saves-old
mkdir -p "$SAVES" "$OLD"
if [ -d "$SAVES/$NOM" ]; then
  rm -rf "${OLD:?}/${NOM}_precedent"
  mv "$SAVES/$NOM" "$OLD/${NOM}_precedent"
fi
cp -r "$SERVER/$NOM" "$SAVES/$NOM"
rm -f "$SAVES/$NOM/session.lock"
# Un monde de serveur n'a pas allowCommands : sans lui, le monde solo ouvert par le client refuse /tp et /gamemode
python -I -c "import nbtlib" 2>/dev/null || python -m pip install --quiet nbtlib
python -I -X utf8 - "$SAVES/$NOM/level.dat" <<'PY'
import sys
import nbtlib
from nbtlib.tag import Byte, Int
path = sys.argv[1]
f = nbtlib.load(path, gzipped=True)
data = f['Data']
data['allowCommands'] = Byte(1)
data['GameType'] = Int(1)
f.save(path, gzipped=True)
print('level.dat : allowCommands=%d GameType=%d' % (int(data['allowCommands']), int(data['GameType'])))
PY
echo "fermes_galerie_world : $SAVES/$NOM prêt (ancien monde éventuel dans $OLD/${NOM}_precedent)"
