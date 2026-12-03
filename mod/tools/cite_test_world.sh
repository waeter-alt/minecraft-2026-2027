#!/usr/bin/env bash
# Refait le monde de test Cite_test de rien, depuis un simple clone : rien n'est supposé déjà en place dans run/.
#
#   cd mod && bash tools/cite_test_world.sh          (Git Bash, client Minecraft fermé)
#
# 1. écrit run/server/server.properties (monde plat, surface en Y -40, level-name=Cite_test, max-tick-time=-1),
#    run/server/eula.txt et run/server/scenario/request.properties (scenario=cite, stop=true) ;
# 2. lance ./gradlew runServer : le scénario `cite` (dev/CiteScenario) génère la cité en 3000 -42 0, fixe les règles
#    du monde de test, écrit run/server/scenario/done.txt et arrête le serveur ;
# 3. refuse le résultat si done.txt manque ou contient une ligne FAIL / ERROR ;
# 4. range l'ancien run/client/saves/Cite_test dans run/client/saves-old/Cite_test_precedent, puis copie le nouveau.
#
# Pourquoi la surface en Y -40 : le générateur reçoit le fleuve en Y -42 ; le sol hors de la cité tombe alors juste au
# dessus du fleuve. Sur le monde plat par défaut (herbe en Y -61), le fondu poserait un mur d'eau de près de 19 blocs
# au bord de la zone (docs/oneshot/cite-b1-conception.md §5.1). CiteScenario refuse de générer sur un autre sol.
#
# Ensuite, pour partager le monde : ./gradlew publishSave -Psave="Cite_test", puis commit de env/saves.json.
set -euo pipefail
cd "$(dirname "$0")/.."

SERVER=run/server
rm -rf "$SERVER/Cite_test" "$SERVER/scenario/done.txt"
mkdir -p "$SERVER/scenario"

# Les clés absentes sont complétées par le serveur à son premier démarrage.
cat > "$SERVER/server.properties" <<'EOF'
level-name=Cite_test
motd=Cite_test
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

echo "cite_test_world : génération par ./gradlew runServer (journal : $SERVER/cite_test_world.log)"
./gradlew runServer --console=plain > "$SERVER/cite_test_world.log" 2>&1 || true

DONE="$SERVER/scenario/done.txt"
if [ ! -f "$DONE" ]; then
  echo "ÉCHEC : $DONE absent, voir $SERVER/cite_test_world.log" >&2
  exit 1
fi
cat "$DONE"
if grep -qE '^(FAIL|ERROR)' "$DONE" || ! grep -q '^PASS génération terminée sans échec' "$DONE"; then
  echo "ÉCHEC : le scénario cite n'est pas entièrement vert, le monde n'est pas copié" >&2
  exit 1
fi
[ -f "$SERVER/Cite_test/level.dat" ] || { echo "ÉCHEC : $SERVER/Cite_test/level.dat absent" >&2; exit 1; }

SAVES=run/client/saves
OLD=run/client/saves-old
mkdir -p "$SAVES" "$OLD"
if [ -d "$SAVES/Cite_test" ]; then
  rm -rf "$OLD/Cite_test_precedent"
  mv "$SAVES/Cite_test" "$OLD/Cite_test_precedent"
fi
cp -r "$SERVER/Cite_test" "$SAVES/Cite_test"
rm -f "$SAVES/Cite_test/session.lock"
echo "cite_test_world : $SAVES/Cite_test prêt (ancien monde dans $OLD/Cite_test_precedent)"
