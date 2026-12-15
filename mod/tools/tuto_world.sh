#!/usr/bin/env bash
# Refait de rien le monde du tutoriel « Tuto_premiere_connexion » : un monde plat neuf, en survie, paisible, où le
# joueur Dev arrive pour la première fois (sans données de joueur) au centre d'un terrain libre de 64 x 64, pour faire
# le parcours du tutoriel en entier (doc : docs/tutoriel.md). Rien n'est supposé déjà en place dans run/.
#
#   cd mod && bash tools/tuto_world.sh              (Git Bash, client Minecraft fermé)
#   cd mod && bash tools/tuto_world.sh --scenario   preuve serveur du parcours, sans rien copier
#
# Sans option :
# 1. sauvegarde run/server/server.properties, puis écrit le sien (monde plat, herbe en Y -40, level-name=Tuto_premiere_connexion,
#    survie, paisible), run/server/eula.txt et run/server/scenario/request.properties (scenario=tuto-monde, stop=true) ;
# 2. lance ./gradlew runServer : le scénario `tuto-monde` (dev/TutorielScenario.Monde) vérifie le terrain libre et fixe le
#    point d'apparition en son centre (rayon 0), écrit run/server/scenario/done.txt et arrête le serveur ;
# 3. refuse le résultat si done.txt manque ou contient une ligne FAIL / ERROR ;
# 4. range l'ancien run/client/saves/Tuto_premiere_connexion dans run/client/saves-old/Tuto_premiere_connexion_precedent,
#    copie le nouveau sans playerdata/ (ni stats/, ni advancements/) et y active les commandes (level.dat : allowCommands) ;
# 5. relit level.dat (survie, commandes, paisible, aucun joueur enregistré) et vérifie l'absence de playerdata/ ;
# 6. rétablit server.properties, même en cas d'échec (trap).
#
# Avec --scenario : même monde plat, nommé Tuto_scenario et refait à chaque fois, mais le scénario `tutoriel`
# (dev/TutorielScenario) y joue le parcours complet sur une vraie colonie ; le script affiche done.txt et échoue s'il
# manque une ligne PASS pour la fondation (sans ouverture du hub), pour chaque étape 1 à 21, pour la dotation de
# l'entrepôt relue dans ses rayons, et pour le 2e joueur (arrivée, Encaisser, une étape de bâtiment, recrutement sans
# achat), ou la ligne finale « PASS n/n phases ». Rien n'est copié dans les saves.
#
# Pourquoi l'herbe en Y -40 : la Mine à couronnes et certaines fermes creusent sous le sol ; le monde plat par défaut
# (herbe en Y -61, trois couches de terre sur la bedrock) n'en laisse pas la place.
set -euo pipefail

MODE=monde
if [ "${1:-}" = "--scenario" ]; then
  MODE=scenario
fi
if [ "$MODE" = scenario ]; then
  NOM=Tuto_scenario
  SCENARIO=tutoriel
  TICKS=400000
else
  NOM=Tuto_premiere_connexion
  SCENARIO=tuto-monde
  TICKS=200
fi

cd "$(dirname "$0")/.."

SERVER=run/server
PROPS="$SERVER/server.properties"
mkdir -p "$SERVER/scenario"
SAUVEGARDE=""
if [ -f "$PROPS" ]; then
  SAUVEGARDE="$(mktemp "$SERVER/server.properties.avant_tuto.XXXXXX")"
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
gamemode=survival
difficulty=peaceful
spawn-monsters=false
spawn-protection=0
max-tick-time=-1
online-mode=false
PROPS
echo "eula=true" > "$SERVER/eula.txt"
printf 'scenario=%s\nticks=%s\nevery=20000\nstop=true\n' "$SCENARIO" "$TICKS" > "$SERVER/scenario/request.properties"

LOG="$SERVER/tuto_world_$MODE.log"
echo "tuto_world : $NOM par ./gradlew runServer, scénario $SCENARIO (journal : $LOG)"
./gradlew runServer --console=plain > "$LOG" 2>&1 || true

DONE="$SERVER/scenario/done.txt"
if [ ! -f "$DONE" ]; then
  echo "ÉCHEC : $DONE absent, voir $LOG" >&2
  exit 1
fi
cat "$DONE"
if grep -qE '^(FAIL|ERROR)' "$DONE"; then
  echo "ÉCHEC : le scénario $SCENARIO n'est pas entièrement vert" >&2
  exit 1
fi

if [ "$MODE" = scenario ]; then
  manque=0
  for n in $(seq 1 21); do
    grep -qE "^PASS étape $n " "$DONE" || { echo "ÉCHEC : pas de ligne PASS pour l'étape $n" >&2; manque=1; }
  done
  exige() {
    grep -qE "^PASS $1" "$DONE" || { echo "ÉCHEC : pas de ligne PASS pour $2" >&2; manque=1; }
  }
  exige 'fondation sans hub' 'la fondation sans ouverture du hub'
  exige "dotation de l'entrepôt" "la dotation de l'entrepôt"
  exige '2e joueur :' "l'arrivée du 2e joueur"
  exige '2e joueur, Encaisser' "l'Encaisser du 2e joueur"
  exige '2e joueur, étape de bâtiment' "la visite d'une étape de bâtiment par le 2e joueur"
  exige '2e joueur, recrutement sans achat' 'le recrutement sans achat du 2e joueur'
  exige '[0-9]+/[0-9]+ phases du parcours' 'le bilan des phases'
  [ "$manque" = 0 ] || exit 1
  echo "tuto_world : scénario tutoriel vert (fondation sans hub, 21 étapes, dotation, 2e joueur)"
  exit 0
fi

grep -qE '^PASS terrain libre' "$DONE" && grep -qE "^PASS point d'apparition" "$DONE" \
  || { echo "ÉCHEC : terrain libre ou point d'apparition non confirmé" >&2; exit 1; }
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
# Un joueur neuf : aucune donnée de joueur, sinon Dev n'arriverait pas au point d'apparition ni sans la baguette
rm -rf "${SAVES:?}/$NOM/playerdata" "$SAVES/$NOM/stats" "$SAVES/$NOM/advancements"

# Un monde de serveur n'a pas allowCommands : sans lui, le monde solo ouvert par le client refuse /tp et /gamemode
python -I -c "import nbtlib" 2>/dev/null || python -m pip install --quiet nbtlib
python -I -X utf8 - "$SAVES/$NOM/level.dat" <<'PY'
import sys
import nbtlib
from nbtlib.tag import Byte
path = sys.argv[1]
f = nbtlib.load(path, gzipped=True)
f['Data']['allowCommands'] = Byte(1)
f.save(path, gzipped=True)
PY

# Relecture : ce que le client ouvrira vraiment
python -I -X utf8 - "$SAVES/$NOM" <<'PY'
import os
import sys
import nbtlib
save = sys.argv[1]
data = nbtlib.load(os.path.join(save, 'level.dat'), gzipped=True)['Data']
game_type = int(data['GameType'])
commands = int(data['allowCommands'])
difficulty = int(data.get('Difficulty', -1))
hardcore = int(data.get('hardcore', 0))
player = 'Player' in data
playerdata = os.path.exists(os.path.join(save, 'playerdata'))
print('level.dat relu : GameType=%d (0 = survie) allowCommands=%d Difficulty=%d (0 = paisible) hardcore=%d joueur enregistré=%s playerdata/=%s'
      % (game_type, commands, difficulty, hardcore, 'oui' if player else 'non', 'présent' if playerdata else 'absent'))
problems = []
if game_type != 0:
    problems.append('pas en survie')
if commands != 1:
    problems.append('commandes coupées')
if difficulty != 0:
    problems.append('pas paisible')
if hardcore:
    problems.append('hardcore')
if player:
    problems.append('un joueur est enregistré dans level.dat')
if playerdata:
    problems.append('playerdata/ présent')
if problems:
    print('ÉCHEC : ' + ', '.join(problems), file=sys.stderr)
    sys.exit(1)
PY
echo "tuto_world : $SAVES/$NOM prêt (ancien monde éventuel dans $OLD/${NOM}_precedent)"
