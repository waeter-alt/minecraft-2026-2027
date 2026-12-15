#!/usr/bin/env bash
# Refait un monde de test de la cité de rien, depuis un simple clone : rien n'est supposé déjà en place dans run/.
#
#   cd mod && bash tools/cite_test_world.sh <nom>          (Git Bash, client Minecraft fermé)
#   ex. : bash tools/cite_test_world.sh Cite_test_80
#
# Le nom est obligatoire, sans valeur par défaut : un appel sans argument ne peut plus régénérer Cite_test par erreur.
# Il ne prend que lettres, chiffres et _ (ni /, ni .., ni espace), puisqu'il sert dans des rm -rf. Cite_test, le monde
# 100 % publié, est refusé sauf avec --ecraser-cite-test.
#
# 1. sauvegarde run/server/server.properties, puis écrit le sien (monde plat, surface en Y -40, level-name=<nom>,
#    max-tick-time=-1), run/server/eula.txt et run/server/scenario/request.properties (scenario=cite, stop=true) ;
# 2. lance ./gradlew runServer : le scénario `cite` (dev/CiteScenario) génère la cité en 3000 -42 0, fixe les règles
#    du monde de test, écrit run/server/scenario/done.txt et arrête le serveur ;
# 3. refuse le résultat si done.txt manque ou contient une ligne FAIL / ERROR ;
# 4. range l'ancien run/client/saves/<nom> dans run/client/saves-old/<nom>_precedent, puis copie le nouveau ;
# 5. rétablit server.properties, même en cas d'échec (trap) : les autres scénarios ne tournent plus sur le monde plat.
#
# Pourquoi la surface en Y -40 : le générateur reçoit le fleuve en Y -42 ; le sol hors de la cité tombe alors juste au
# dessus du fleuve. Sur le monde plat par défaut (herbe en Y -61), le fondu poserait un mur d'eau de près de 19 blocs
# au bord de la zone (docs/oneshot/cite-b1-conception.md §5.1). CiteScenario refuse de générer sur un autre sol.
#
# Ensuite, pour partager le monde : ./gradlew publishSave -Psave="<nom>", puis commit de env/saves.json.
#
# --foule-entites (mesure seulement, jamais pour un monde publié) : génère avec l'ancienne foule en entités, marcheurs
# compris, par ./gradlew runServer -Pinterregne.fouleEntites=true (docs/cite-imperiale-foule.md, mesure avant/après).
set -euo pipefail

NOM=""
ECRASER_CITE_TEST=0
FOULE_ENTITES=0
for arg in "$@"; do
  case "$arg" in
    --ecraser-cite-test) ECRASER_CITE_TEST=1 ;;
    --foule-entites) FOULE_ENTITES=1 ;;
    -*) echo "REFUS : option inconnue $arg" >&2; exit 2 ;;
    *)
      if [ -n "$NOM" ]; then echo "REFUS : un seul nom de monde attendu" >&2; exit 2; fi
      NOM="$arg" ;;
  esac
done
if [ -z "$NOM" ]; then
  echo "REFUS : nom du monde obligatoire. Usage : bash tools/cite_test_world.sh <nom>   (ex. Cite_test_80)" >&2
  exit 2
fi
if ! [[ "$NOM" =~ ^[A-Za-z0-9_]+$ ]]; then
  echo "REFUS : nom « $NOM » invalide, seuls lettres, chiffres et _ sont admis" >&2
  exit 2
fi
if [ "$NOM" = "Cite_test" ] && [ "$ECRASER_CITE_TEST" -ne 1 ]; then
  echo "REFUS : Cite_test est le monde 100 % publié ; ajouter --ecraser-cite-test pour le refaire vraiment" >&2
  exit 2
fi

cd "$(dirname "$0")/.."

SERVER=run/server
PROPS="$SERVER/server.properties"
mkdir -p "$SERVER/scenario"
SAUVEGARDE=""
if [ -f "$PROPS" ]; then
  SAUVEGARDE="$(mktemp "$SERVER/server.properties.avant_cite.XXXXXX")"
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

# Les clés absentes sont complétées par le serveur à son premier démarrage.
cat > "$PROPS" <<EOF
level-name=$NOM
motd=$NOM
level-type=minecraft\:flat
generator-settings={"layers"\:[{"block"\:"minecraft\:bedrock","height"\:1},{"block"\:"minecraft\:stone","height"\:20},{"block"\:"minecraft\:dirt","height"\:3},{"block"\:"minecraft\:grass_block","height"\:1}],"biome"\:"minecraft\:plains","structure_overrides"\:[],"features"\:false,"lakes"\:false}
generate-structures=false
level-seed=
gamemode=creative
difficulty=peaceful
spawn-monsters=false
spawn-protection=0
max-tick-time=-1
online-mode=false
EOF
echo "eula=true" > "$SERVER/eula.txt"
printf 'scenario=cite\nticks=60000\nevery=500\nstop=true\n' > "$SERVER/scenario/request.properties"

LOG="$SERVER/cite_test_world_$NOM.log"
GRADLE_OPTS_FOULE=()
if [ "$FOULE_ENTITES" -eq 1 ]; then
  GRADLE_OPTS_FOULE=(-Pinterregne.fouleEntites=true)
  echo "cite_test_world : ancienne foule en entités (--foule-entites), monde de mesure seulement"
fi
echo "cite_test_world : génération de $NOM par ./gradlew runServer (journal : $LOG)"
./gradlew runServer --console=plain "${GRADLE_OPTS_FOULE[@]}" > "$LOG" 2>&1 || true

DONE="$SERVER/scenario/done.txt"
if [ ! -f "$DONE" ]; then
  echo "ÉCHEC : $DONE absent, voir $LOG" >&2
  exit 1
fi
cat "$DONE"
if grep -qE '^(FAIL|ERROR)' "$DONE" || ! grep -q '^PASS génération terminée sans échec' "$DONE"; then
  echo "ÉCHEC : le scénario cite n'est pas entièrement vert, le monde n'est pas copié" >&2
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
echo "cite_test_world : $SAVES/$NOM prêt (ancien monde éventuel dans $OLD/${NOM}_precedent)"
