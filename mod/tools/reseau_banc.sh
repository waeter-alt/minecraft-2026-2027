#!/usr/bin/env bash
# Mesure et captures de l'animation du reseau magique (mod/docs/reseau-magique.md). A lancer depuis mod/, sous heavy.sh :
#   bash tools/reseau_banc.sh monde                    (re)fait le monde Reseau_banc depuis SandboxV2 : 30 huttes, + scenario des livraisons
#   bash tools/reseau_banc.sh mesure <nom> [livraisons] ShaderBench sans capture en rafale (livraisons=-1 : aucun transfert, la ville au repos)
#   bash tools/reseau_banc.sh mesure|images <nom> <livraisons> <huttes>  ville ordinaire : si peu de huttes envoient quelque chose toutes les 10 s
#   COULEURS=1 ou 2 bash tools/reseau_banc.sh images ...  planche des 20 couleurs, ou deux villes voisines (la moitie des huttes joue la seconde)
#   bash tools/reseau_banc.sh images <nom> [livraisons] suites d'images (depart, arrivee, entrepot, loin, nuit), sans puis avec Solas
# Resultats dans run/reseau-banc/<nom>/. Rien d'autre que « ./gradlew syncEnv » n'est suppose fait.
set -eu
[ -f gradlew ] || { echo "A lancer depuis mod/"; exit 2; }
MONDE=Reseau_banc
PACK="Solas Shader V3.9.zip"
RACINE="$(cd "$(git rev-parse --git-common-dir)/.." && pwd)"
DRAPEAU="$RACINE/.claude/testing.flag"
trap 'rm -f "$DRAPEAU"' EXIT
mkdir -p "$(dirname "$DRAPEAU")"; echo "Banc du reseau magique ($*)" > "$DRAPEAU"

case "${1:-}" in
monde)
  rm -rf run/server/world run/server/scenario run/server/reseau; mkdir -p run/server/scenario run/reseau-banc
  cp -r run/client/saves/SandboxV2 run/server/world; rm -f run/server/world/session.lock
  echo eula=true > run/server/eula.txt
  printf 'scenario=reseau\nticks=3000\nevery=1000\nstop=true\n' > run/server/scenario/request.properties
  ./gradlew runServer --console=plain -q > run/reseau-banc/serveur.log 2>&1 || true
  cp run/server/scenario/done.txt run/reseau-banc/scenario.txt
  rm -rf "run/client/saves/$MONDE"; cp -r run/server/world "run/client/saves/$MONDE"; rm -f "run/client/saves/$MONDE/session.lock"
  grep -v INFO run/reseau-banc/scenario.txt ;;
mesure|images)
  OUT="run/reseau-banc/$2"; S=run/client/shaderbench
  rm -rf "$OUT" "$S" run/client/reseau; mkdir -p "$OUT" "$S/configs" run/client/reseau
  # monde neuf a chaque passage : la mesure d'avant ne doit pas peser sur la suivante
  rm -rf "run/client/saves/$MONDE"; cp -r run/server/world "run/client/saves/$MONDE"; rm -f "run/client/saves/$MONDE/session.lock"
  printf 'livraisons=%s\nhuttes=%s\ncouleurs=%s\n' "${3:-10}" "${4:-1000}" "${COULEURS:-0}" > run/client/reseau/request.properties
  python - "$1${COULEURS:-0}" run/reseau-banc/scenario.txt > "$S/poses.txt" <<'PY'
import math, sys
mode, f = sys.argv[1:]
w, huts = None, []
for l in open(f, encoding='utf-8'):
    p = l.split()
    if l.startswith('INFO entrepot'): w = tuple(map(int, p[2:5]))
    if l.startswith('INFO hutte'): huts.append(tuple(map(int, p[2:5])))
h = max(huts, key=lambda h: math.dist(h, w))
def pose(nom, cible, dist, angle, haut, temps=6000, vise=8):
    a = math.radians(angle)
    x, y, z = cible[0] + math.cos(a) * dist, cible[1] + haut, cible[2] + math.sin(a) * dist
    dx, dy, dz = cible[0] - x, cible[1] + vise - y, cible[2] - z
    print(nom, round(x, 2), round(y, 2), round(z, 2), round(math.degrees(math.atan2(-dx, dz)), 1), round(-math.degrees(math.atan2(dy, math.hypot(dx, dz))), 1), temps)
if mode.startswith('mesure'):
    pose('entrepot', w, 26, 60, 2)
    pose('ciel', w, 60, 60, 60, vise=0)
    pose('loin', w, 170, 60, 30)
elif mode == 'images1':
    # la planche est un mur de cercles dans le champ, 24 blocs devant la camera (dev/PlancheCouleurs)
    for nom, temps in (('rafale_planche', 6000), ('rafale_planche_nuit', 18000)):
        print(nom, w[0] + 65, w[1] + 2, w[2] + 112, 0.0, -29.0, temps)
elif mode == 'images2':
    pose('rafale_villes', w, 75, 60, 30, vise=4)
    pose('rafale_villes_nuit', w, 75, 60, 30, 18000, vise=4)
else:
    a = math.degrees(math.atan2(w[2] - h[2], w[0] - h[0]))
    pose('rafale_hutte', h, 17, a + 180, 3, vise=9)
    pose('rafale_entrepot', w, 28, 60, 3, vise=12)
    pose('rafale_entrepot_nuit', w, 28, 60, 3, 18000, vise=12)
    pose('rafale_ciel', w, 60, 60, 60, vise=0)
    pose('rafale_ville', w, 75, 60, 26, vise=4)
    pose('rafale_loin', w, 170, 60, 12)
    pose('rafale_loin_nuit', w, 170, 60, 12, 18000)
PY
  touch "$S/configs/off.txt"; cp "run/client/shaderpacks/$PACK.txt" "$S/solas.txt"
  if [ "$1" = mesure ]; then REPET=3; RAFALE=0; else REPET=1; RAFALE=${RAFALE:-50}; fi
  printf 'world=%s\npack=%s\nconfigs=shaderbench/configs\nposes=shaderbench/poses.txt\nsize=%s\ndistance=12\nframes=600\nrepeat=%s\nfinal=shaderbench/solas.txt\nrafale=%s\nrafale_pas=4\nfoule_ticks=210\nquit=true\n' \
    "$MONDE" "$PACK" "${TAILLE:-1600x900}" "$REPET" "$RAFALE" > "$S/request.properties"
  ./gradlew runClient --console=plain -q > "$OUT/client.log" 2>&1 || true
  cp -r "$S/out/." "$S/done.txt" run/client/reseau/mesures.csv "$OUT/"
  rm -rf run/client/reseau
  cat "$S/done.txt"; cut -d, -f1-8 "$OUT/results.csv"; tail -n 40 "$OUT/mesures.csv" ;;
*) sed -n 2,9p "$0"; exit 2 ;;
esac
