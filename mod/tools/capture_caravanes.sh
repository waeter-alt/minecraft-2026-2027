#!/usr/bin/env bash
# L'image de l'écran « Les caravanes » (textures/gui/tutoriel/caravanes.png), prise en jeu : un serveur dédié local, un
# client caché qui photographie avec Solas (runPilote1, « Duncan ») et un second qui joue l'ennemi (runPilote2, « Luca »).
# Recette expliquée dans docs/outils-de-test.md, section 4 bis. Depuis mod/, en arrière-plan :
#   ONESHOT_SEUL=1 bash ~/.claude/skills/oneshot/heavy.sh "image caravanes" -- bash tools/capture_caravanes.sh
# ONESHOT_SEUL=1 : un serveur et deux clients prennent environ 8 Go, rien d'autre de lourd ne tient à côté. Si un jeu
# démarre ou si la mémoire manque, partie_finale.py arrête la prise (code 3) : relancer plus tard.
# Variables :
#   DEROULE=<fichier>   un autre déroulé que celui du bas de ce fichier (syntaxe : tête de tools/partie_finale.py)
#   INTERACTIF=1        après le déroulé, lit run/caravanes/prise/suite.txt jusqu'à une ligne « fin » (pour recadrer)
#   PRISE=<image>       ne lance pas le jeu : redécoupe cette prise entière
#   DECOUPE="620 590 1380"   gauche, haut et largeur du cadre dans la prise 2560x1440 (hauteur : 224/730 de la largeur)
#   LIVRER=1            recopie l'image découpée dans les textures du mod
# Sorties : run/caravanes/prise/ (journaux), run/client1/playdriver/out/caravanes-*.png (prises entières),
# run/caravanes/caravanes.png (prise caravanes-2 découpée) et planche.png (les trois prises découpées, pour choisir).
set -u
main() {
cd "$(dirname "$0")/.."
[ -f gradlew ] || { echo "A lancer depuis <worktree>/mod"; exit 2; }
[ -n "${PRISE:-}" ] && { decouper "$PRISE"; return $?; }
MONDE=run/client/saves/ColoniesV2
SHADER="Solas Shader V3.9.zip"
[ -f "$MONDE/level.dat" ] && [ -f "run/client/shaderpacks/$SHADER" ] || { echo "Monde ou shader absent : ./gradlew syncEnv"; exit 1; }
ls run/client/mods run/server/mods | grep -c icys-better-horses | grep -qx 2 || { echo "Icy's Better Horses absent du client ou du serveur (la caravane aurait sa mule de repli) : ./gradlew syncEnv"; exit 1; }
ROOT="$(cd "$(git rev-parse --git-common-dir)/.." && pwd)"
WT="$(basename "$(git rev-parse --show-toplevel)")"
FLAG="$ROOT/.claude/testing.flag"
EULA="$ROOT/../mc-jouer/mod/run/server/eula.txt"
[ -f run/server/eula.txt ] && EULA=run/server/eula.txt
grep -q "eula=true" "$EULA" 2>/dev/null || { echo "EULA non acceptée ($EULA) : à accepter par une personne."; exit 5; }
RAM_MIN="${RAM_MIN:-10240}"
for i in $(seq 0 3); do
  python -I -X utf8 tools/partie_finale.py garde "$RAM_MIN"; g=$?
  [ $g = 0 ] && break
  sleep 20
done
[ $g = 0 ] || exit $g

R=run/caravanes/prise
rm -rf "$R" run/client1/playdriver && mkdir -p "$R"
SAUVE="$(mktemp -d)"
RENDRE="run/client/options.txt run/client/config/iris.properties run/server/server.properties run/server/ops.json run/server/config/interregne-server.toml"
for f in $RENDRE; do [ -f "$f" ] && cp --parents "$f" "$SAUVE/"; done
cleanup() {
  [ -n "${VEILLE:-}" ] && kill "$VEILLE" 2>/dev/null
  powershell.exe -NoProfile -Command "Get-CimInstance Win32_Process -Filter \"name='java.exe'\" | Where-Object { (\$_.CommandLine -like '*$WT*pilote1Run*' -or \$_.CommandLine -like '*$WT*pilote2Run*' -or \$_.CommandLine -like '*$WT*serverRun*') -and \$_.CommandLine -notlike '*GradleDaemon*' -and \$_.CommandLine -notlike '*gradle-wrapper*' } | ForEach-Object { Stop-Process -Id \$_.ProcessId -Force; 'arrêté ' + \$_.ProcessId }"
  for f in $RENDRE; do if [ -f "$SAUVE/$f" ]; then cp "$SAUVE/$f" "$f"; else rm -f "$f"; fi; done
  rm -f "$FLAG"; rm -rf "$SAUVE"
}
trap cleanup EXIT
echo "Image des caravanes : serveur dédié + 2 clients PlayDriver cachés (capture_caravanes.sh)" > "$FLAG"

PORT=25761 RCON_PORT=25762 RCON_PASS="caravanes-$RANDOM$RANDOM"
mkdir -p run/server run/client/config
rm -rf run/server/scenario run/client1/uishot run/client2/uishot
[ "$EULA" = run/server/eula.txt ] || cp "$EULA" run/server/eula.txt
regler() {  # fichier clé=valeur…
  local f="$1" kv; shift; touch "$f"
  [ -n "$(tail -c1 "$f")" ] && echo >> "$f"
  for kv in "$@"; do sed -i "/^${kv%%=*}=/d" "$f"; echo "$kv" >> "$f"; done
}
regler run/server/server.properties "server-port=$PORT" "enable-rcon=true" "rcon.port=$RCON_PORT" "rcon.password=$RCON_PASS" \
  "online-mode=false" "spawn-protection=0" "allow-flight=true" "view-distance=8" "simulation-distance=6" "max-players=4"
regler run/client/config/iris.properties "enableShaders=true" "shaderPack=$SHADER"
sed -i 's/^renderDistance:.*/renderDistance:8/' run/client/options.txt
# Le premier client a recopié ses réglages : le second, qu'on ne photographie pas, se passe de Solas et voit moins loin
( until grep -aq "playdriver\] actif" run/client1/logs/latest.log 2>/dev/null && [ -f "$R/client1.log" ]; do sleep 1; done
  sed -i 's/^enableShaders=.*/enableShaders=false/' run/client/config/iris.properties
  sed -i 's/^renderDistance:.*/renderDistance:3/' run/client/options.txt ) &
VEILLE=$!
rm -f run/client1/logs/latest.log

if [ -n "${DEROULE:-}" ]; then cp "$DEROULE" "$R/deroule.txt"; else deroule > "$R/deroule.txt"; fi
echo "commit $(git rev-parse --short HEAD), monde $MONDE"
# Trois jeux à la fois : le tas rend ce qu'il n'utilise pas (partie_finale.py passe ces mots après -Xmx)
SERRE="-XX:+UseSerialGC -XX:TieredStopAtLevel=1 -XX:MinHeapFreeRatio=10 -XX:MaxHeapFreeRatio=25"
XMX_SERVEUR="${XMX_SERVEUR:-1100M} $SERRE" XMX_CLIENT="${XMX_CLIENT:-2200M} $SERRE" CLIENTS=2 \
  python -I -X utf8 tools/partie_finale.py jouer "$R/deroule.txt" caravanes "$R" "$MONDE" "$PORT" "$RCON_PORT" "$RCON_PASS" "" "$RAM_MIN"
code=$?
grep -a -m1 "Using shaderpack" run/client1/logs/latest.log | cut -c1-160
[ $code = 0 ] || return $code
decouper run/client1/playdriver/out/caravanes-2.png
}
decouper() {
  mkdir -p run/caravanes
  python -X utf8 - "$1" ${DECOUPE:-620 590 1380} <<'PY' || return 1
import glob, os, sys
from PIL import Image
prise, x, y, l = sys.argv[1], *map(int, sys.argv[2:5])
def cadre(f):
    im = Image.open(f).convert("RGB")
    assert im.size == (2560, 1440), "%s : %s au lieu de 2560x1440" % (f, im.size)
    return im.crop((x, y, x + l, y + round(l * 224 / 730))).resize((730, 224), Image.LANCZOS)
cadre(prise).save("run/caravanes/caravanes.png", optimize=True)
prises = sorted(glob.glob(os.path.join(os.path.dirname(prise), "caravanes-*.png"))) or [prise]
planche = Image.new("RGB", (730, 228 * len(prises)))
for i, f in enumerate(prises):
    planche.paste(cadre(f), (0, 228 * i))
planche.save("run/caravanes/planche.png")
print("run/caravanes/caravanes.png, 730x224, depuis", prise)
PY
  [ "${LIVRER:-0}" = 1 ] && cp run/caravanes/caravanes.png src/main/resources/assets/interregne/textures/gui/tutoriel/caravanes.png
  return 0
}
deroule() { cat <<'FIN'
== Le monde, la route impériale
depart monde
serveur-start
rcon gamerule doMobSpawning false
rcon gamerule doDaylightCycle false
rcon gamerule doWeatherCycle false
rcon time set 3500
rcon weather clear
rcon commerce relais 1 3
rcon commerce tresor 1 20000
rcon commerce empire 1 route
ok-rcon lancée

== Duncan photographie (ville 1), Luca attaque (ville 2)
client-start 1
1: connect localhost:$PORT
ok connecté
rcon mc colony setowner 1 Duncan
rcon gamemode spectator Duncan
rcon tp Duncan 52 73 308 150 6
1: taille 2560 1440 2
# F1 : interface et noms masqués
1: tape 290
dors 5
client-start 2
2: connect localhost:$PORT
ok connecté
rcon mc colony setowner 2 Luca
rcon gamemode survival Luca
rcon effect give Luca minecraft:resistance infinite 4 true
rcon item replace entity Luca weapon.mainhand with minecraft:iron_sword
rcon tp Luca 52 73 308 90 0

== La caravane d'achat va aux Entrepôts et revient chargée, vers l'est
config caravanBlocksPerSecond 3
rcon commerce empire 1 acheter bois 20
ok-rcon partie
dors 115
# Le temps ralenti (2 ticks par seconde) laisse photographier chaque instant du coup d'épée
rcon tick rate 2
config caravanBlocksPerSecond 1
rcon commerce etat
rcon data get entity @e[type=interregne:conducteur,limit=1] Pos
ok-rcon \[(3[5-9]|4[0-9]|5[0-6])\.\d+d, [\d.]+d, 30[45] :: la caravane est sur la ligne droite
# Robe alezane, celle de la maquette : la première robe du mod est noire
rcon execute as @e[tag=interregne_caravan,nbt={Tame:1b}] run data merge entity @s {BH_Coat:4}

== L'assaut de la ville 2 sur la ville 1 : le jeu cerne lui-même Luca de rouge chez Duncan
rcon war assaut-de 2 1 1 0
ok-rcon Attaque lancée
# La bataille commence une fois le terrain chargé et le point de départ trouvé
1: wait 200

== Les prises, placées par rapport au conducteur
rcon execute at @e[type=interregne:conducteur,limit=1] run fill ~-3 ~ ~1 ~4 ~2 ~5 air replace #minecraft:replaceable
rcon execute at @e[type=interregne:conducteur,limit=1] run fill ~-3 ~ ~1 ~4 ~2 ~5 air replace #minecraft:flowers
rcon execute at @e[type=interregne:conducteur,limit=1] run tp Luca ~-1.9 ~1.1 ~2.8 -120 -20
rcon execute at @e[type=interregne:conducteur,limit=1] run tp Duncan ~1.8 ~0.6 ~4.6 145 4
1: wait 5
2: hit cart
ok horse_cart
rcon execute as Luca at @s run tp @s ^ ^ ^0.6
1: shot caravanes-1
rcon execute as Luca at @s run tp @s ^ ^ ^0.6
1: shot caravanes-2
ok caravanes-2
rcon execute as Luca at @s run tp @s ^ ^ ^0.6
1: shot caravanes-3
FIN
}
main "$@"; exit $?   # une seule ligne : bash a tout lu avant de lancer, on peut retoucher ce fichier pendant un passage
