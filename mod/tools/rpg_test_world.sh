#!/usr/bin/env bash
# Fabrique le monde de test RPG (sorts sur les armes, XP de colonie, montée de niveau) depuis un simple clone.
#
#   cd mod && bash tools/rpg_test_world.sh <nom>          (Git Bash, client Minecraft fermé)
#   ex. : bash tools/rpg_test_world.sh RPG_sorts_xp
#
# Le nom est obligatoire et ne prend que lettres, chiffres et _ (il sert dans des rm -rf). SandboxV2 est refusé : c'est
# la source, on ne l'écrase jamais.
#
# 1. si run/client/saves/SandboxV2 manque, ./gradlew syncEnv l'installe ;
# 2. copie SandboxV2 vers run/server/<nom>, sauvegarde run/server/server.properties et écrit le sien (level-name=<nom>),
#    run/server/eula.txt et run/server/scenario/request.properties (scenario=rpg, stop=true) ;
# 3. lance ./gradlew runServer : le scénario `rpg` (dev/RpgScenario) pose la table de liaison, les coffres d'armes et
#    de couronnes, remplit le trésor pour l'amélioration de l'hôtel de ville et d'une hutte, fixe le jour, passe en
#    difficulté paisible et retire les monstres (slimes compris), écrit
#    run/server/scenario/done.txt et arrête le serveur ;
# 4. refuse le résultat si done.txt manque, contient FAIL / ERROR ou n'a pas « PASS monde RPG prêt » ;
# 5. vérifie Difficulty=0 (paisible) dans level.dat, force allowCommands=1 (commandes et /gamemode creative permis),
#    renomme le monde affiché (LevelName=<nom>), retire playerdata (le joueur
#    apparaît devant la table, inventaire vide) et copie le monde vers run/client/saves/<nom> (l'ancien va dans
#    run/client/saves-old/<nom>_precedent) ;
# 6. rétablit server.properties, même en cas d'échec (trap).
#
# Le joueur reste en survie : en créatif, la liaison et les constructions sont gratuites et ne donnent aucune XP.
# Parcours de test : mod/docs/rpg-monde-test.md. Publication (./gradlew publishSave -Psave="<nom>") : à la main.
set -euo pipefail

NOM="${1:-}"
if [ -z "$NOM" ] || [ $# -ne 1 ]; then
  echo "REFUS : un nom de monde attendu. Usage : bash tools/rpg_test_world.sh <nom>   (ex. RPG_sorts_xp)" >&2
  exit 2
fi
if ! [[ "$NOM" =~ ^[A-Za-z0-9_]+$ ]]; then
  echo "REFUS : nom « $NOM » invalide, seuls lettres, chiffres et _ sont admis" >&2
  exit 2
fi
if [ "$NOM" = "SandboxV2" ]; then
  echo "REFUS : SandboxV2 est le monde source" >&2
  exit 2
fi

cd "$(dirname "$0")/.."

SOURCE=run/client/saves/SandboxV2
if [ ! -f "$SOURCE/level.dat" ]; then
  echo "rpg_test_world : $SOURCE absent, installation par ./gradlew syncEnv"
  ./gradlew syncEnv --console=plain
  [ -f "$SOURCE/level.dat" ] || { echo "ÉCHEC : $SOURCE toujours absent après syncEnv" >&2; exit 1; }
fi

SERVER=run/server
PROPS="$SERVER/server.properties"
mkdir -p "$SERVER/scenario"
SAUVEGARDE=""
if [ -f "$PROPS" ]; then
  SAUVEGARDE="$(mktemp "$SERVER/server.properties.avant_rpg.XXXXXX")"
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
cp -r "$SOURCE" "$SERVER/$NOM"
rm -f "$SERVER/$NOM/session.lock"

# Monde existant : seules ces clés comptent, les autres sont complétées par le serveur au démarrage.
cat > "$PROPS" <<EOF
level-name=$NOM
motd=$NOM
spawn-protection=0
max-tick-time=-1
online-mode=false
difficulty=peaceful
EOF
echo "eula=true" > "$SERVER/eula.txt"
printf 'scenario=rpg\nticks=40\nevery=20\nstop=true\n' > "$SERVER/scenario/request.properties"

LOG="$SERVER/rpg_test_world_$NOM.log"
echo "rpg_test_world : préparation de $NOM par ./gradlew runServer (journal : $LOG)"
./gradlew runServer --console=plain > "$LOG" 2>&1 || true

DONE="$SERVER/scenario/done.txt"
if [ ! -f "$DONE" ]; then
  echo "ÉCHEC : $DONE absent, voir $LOG" >&2
  exit 1
fi
cat "$DONE"
if grep -qE '^(FAIL|ERROR)' "$DONE" || ! grep -q '^PASS monde RPG prêt' "$DONE"; then
  echo "ÉCHEC : le scénario rpg n'est pas entièrement vert, le monde n'est pas copié" >&2
  exit 1
fi
[ -f "$SERVER/$NOM/level.dat" ] || { echo "ÉCHEC : $SERVER/$NOM/level.dat absent" >&2; exit 1; }

# level.dat (NBT compressé) relu et réécrit avec la seule bibliothèque standard de Python (pas de nbtlib) :
# - allowCommands=1 ;
# - Data.Player retiré : le serveur dédié garde le joueur solo de SandboxV2 (sa position, son inventaire), qui sinon
#   reprendrait sa place loin de la table au lieu d'apparaître devant, inventaire vide.
PYTHONIOENCODING=utf-8 python - "$SERVER/$NOM/level.dat" "$NOM" <<'PY'
import gzip, struct, sys
path, world = sys.argv[1], sys.argv[2]
data = gzip.open(path).read()
pos = 0
def take(n):
    global pos
    chunk = data[pos:pos + n]; pos += n
    return chunk
def name():
    (n,) = struct.unpack('>H', take(2)); return take(n).decode('utf-8')
FIXED = {1: 'b', 2: 'h', 3: 'i', 4: 'q', 5: 'f', 6: 'd'}
def payload(t):
    if t in FIXED:
        return struct.unpack('>' + FIXED[t], take(struct.calcsize(FIXED[t])))[0]
    if t in (7, 11, 12):
        (n,) = struct.unpack('>i', take(4))
        size = {7: 1, 11: 4, 12: 8}[t]
        return take(n * size)
    if t == 8:
        return name()
    if t == 9:
        (inner,) = struct.unpack('>b', take(1)); (n,) = struct.unpack('>i', take(4))
        return (inner, [payload(inner) for _ in range(n)])
    if t == 10:
        out = []
        while True:
            (inner,) = struct.unpack('>b', take(1))
            if inner == 0:
                return out
            out.append([inner, name(), payload(inner)])
    raise SystemExit("ÉCHEC : type NBT %d inconnu dans %s" % (t, path))
def write_name(s):
    b = s.encode('utf-8'); return struct.pack('>H', len(b)) + b
def dump(t, v):
    if t in FIXED:
        return struct.pack('>' + FIXED[t], v)
    if t in (7, 11, 12):
        return struct.pack('>i', len(v) // {7: 1, 11: 4, 12: 8}[t]) + v
    if t == 8:
        return write_name(v)
    if t == 9:
        inner, items = v
        return struct.pack('>bi', inner, len(items)) + b''.join(dump(inner, i) for i in items)
    return b''.join(struct.pack('>b', it) + write_name(n) + dump(it, iv) for it, n, iv in v) + b'\x00'
(root_type,) = struct.unpack('>b', take(1)); root_name = name(); root = payload(root_type)
level = next(v for t, n, v in root if n == 'Data')
flags = [e for e in level if e[1] == 'allowCommands']
if not flags:
    sys.exit("ÉCHEC : allowCommands introuvable dans " + path)
flags[0][2] = 1
# Paisible : un slime de SandboxV2, sauvé dans un chunk non chargé pendant le scénario, a tué le joueur au premier
# lancement client (Health 0, inventaire perdu). Le scénario passe déjà en paisible ; on le refuse si ce n'est pas écrit.
diff = [e for e in level if e[1] == 'Difficulty']
if not diff or diff[0][2] != 0:
    sys.exit("ÉCHEC : Difficulty=%s dans %s, paisible (0) attendu" % (diff[0][2] if diff else 'absent', path))
level[:] = [e for e in level if e[1] != 'Player']
# Nom affiché dans la liste des mondes : sans ça, la copie s'appelle encore « SandboxV2 » à côté de l'original.
level[:] = [e for e in level if e[1] != 'LevelName'] + [[8, 'LevelName', world]]
with gzip.open(path, 'wb') as f:
    f.write(struct.pack('>b', root_type) + write_name(root_name) + dump(root_type, root))
print("rpg_test_world : allowCommands=1, difficulté paisible, nom affiché « %s », joueur solo retiré dans %s" % (world, path))
PY

SAVES=run/client/saves
OLD=run/client/saves-old
mkdir -p "$SAVES" "$OLD"
if [ -d "$SAVES/$NOM" ]; then
  rm -rf "${OLD:?}/${NOM}_precedent"
  mv "$SAVES/$NOM" "$OLD/${NOM}_precedent"
fi
cp -r "$SERVER/$NOM" "$SAVES/$NOM"
rm -f "$SAVES/$NOM/session.lock" "$SAVES/$NOM/level.dat_old"
rm -rf "$SAVES/$NOM/playerdata"
echo "rpg_test_world : $SAVES/$NOM prêt (ancien monde éventuel dans $OLD/${NOM}_precedent)"
echo "Parcours de 10 min : mod/docs/rpg-monde-test.md"
