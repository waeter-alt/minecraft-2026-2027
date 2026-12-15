#!/usr/bin/env bash
# Un vrai combattant en arene, pilote par PlayDriver (client/dev/PlayDriver.java) : capture en cours, jauge, nage,
# ramassage... tout ce que RouteShot (spectateur) ne prouve pas. A lancer depuis <worktree>/mod, sous heavy.sh, en
# arriere-plan :
#   bash "/c/Users/waete/.claude/skills/oneshot/heavy.sh" "pilote arene" -- bash ../atelier/scripts/pilote-arene.sh
#   SOLAS=1            shader Solas actif (regle dans run/client/config, recopie par preparePilote1, puis remis)
#   ORDRES=<fichier>   ordres PlayDriver (un par ligne) envoyes une fois le monde ouvert
#   EPAULE=1           garde la vue a l'epaule de ShoulderSurfing (defaut : premiere personne, sinon « look » tourne
#                      le joueur sans tourner la camera)
# Le monde n'a pas de colonie : UiShot, qui l'ouvre, renonce a l'attendre au bout de 2 min et ferme alors l'ecran ouvert.
# Les ordres ne partent qu'apres (uishot/done.txt, « ERROR timed out » y est normal) ; a la main, attendre ce fichier.
# Sans ORDRES, ou pour la suite : ecrire les ordres dans run/client1/playdriver/inbox.txt (ecrire a cote puis renommer) ;
# reponses dans run/client1/playdriver/outbox.txt, images dans run/client1/playdriver/out/<nom>.png, journal dans
# run/pilote-arene.log. Terminer par l'ordre « quit » : sans lui le client reste ouvert jusqu'au delai de heavy.sh.
# Entrer en arene (le monde a pu etre sauve dans une dimension d'arene ou en spectateur, que l'entree refuse) :
#   say /execute in minecraft:overworld run tp @s 0.5 200 0.5
#   say /gamemode creative
#   say /essai arene feu
#   waitchat 6000 à l'abri
set -u
MONDE="Arene Hub"
SRC="run/client/saves/$MONDE"
P=run/client1
IRIS=run/client/config/iris.properties
SHADER="Solas Shader V3.9.zip"
SS=run/client/config/shouldersurfing-client.toml
LOG=run/pilote-arene.log

[ -f gradlew ] || { echo "A lancer depuis <worktree>/mod"; exit 2; }
[ -f "$SRC/level.dat" ] || { echo "Monde « $MONDE » absent de run/client/saves : lancer ./gradlew syncEnv"; exit 1; }
if [ "${SOLAS:-0}" = 1 ] && [ ! -f "run/client/shaderpacks/$SHADER" ]; then
  echo "Shader absent : run/client/shaderpacks/$SHADER (lancer ./gradlew syncEnv)"; exit 1
fi
if [ -n "${ORDRES:-}" ] && [ ! -f "$ORDRES" ]; then echo "Fichier d'ordres introuvable : $ORDRES"; exit 2; fi

# le drapeau de test vit a la racine du depot principal
ROOT="$(cd "$(git rev-parse --git-common-dir)/.." && pwd)"
WT="$(basename "$(git rev-parse --show-toplevel)")"
FLAG="$ROOT/.claude/testing.flag"
SAUVE="$(mktemp -d)"
[ -f "$IRIS" ] && cp "$IRIS" "$SAUVE/iris.properties"
[ -f "$SS" ] && cp "$SS" "$SAUVE/ss.toml"
cleanup() {
  # un client reste apres un delai depasse ou une interruption : seulement le pilote1 de ce worktree
  powershell.exe -NoProfile -Command "Get-CimInstance Win32_Process -Filter \"name='java.exe'\" | Where-Object { \$_.CommandLine -like '*$WT*pilote1Run*' -and \$_.CommandLine -notlike '*GradleDaemon*' -and \$_.CommandLine -notlike '*gradle-launcher*' } | ForEach-Object { Stop-Process -Id \$_.ProcessId -Force; 'client arrete ' + \$_.ProcessId }"
  if [ "${SOLAS:-0}" = 1 ]; then
    if [ -f "$SAUVE/iris.properties" ]; then cp "$SAUVE/iris.properties" "$IRIS"; else rm -f "$IRIS"; fi
  fi
  [ -f "$SAUVE/ss.toml" ] && cp "$SAUVE/ss.toml" "$SS"
  rm -f "$P/uishot/request.properties" "$FLAG"
  rm -rf "$SAUVE"
}
trap cleanup EXIT
echo "Client PlayDriver en arene (pilote-arene.sh)" > "$FLAG"

if [ "${SOLAS:-0}" = 1 ]; then
  mkdir -p "$(dirname "$IRIS")"; touch "$IRIS"
  sed -i '/^\(enableShaders\|shaderPack\)=/d' "$IRIS"
  [ -n "$(tail -c1 "$IRIS")" ] && echo >> "$IRIS"
  printf 'enableShaders=true\nshaderPack=%s\n' "$SHADER" >> "$IRIS"
fi

if [ "${EPAULE:-0}" != 1 ] && [ -f "$SS" ]; then
  sed -i 's/^\(\s*default_perspective\s*=\s*\).*/\1"FIRST_PERSON"/; s/^\(\s*remember_last_perspective\s*=\s*\).*/\1false/' "$SS"
fi

# monde neuf a chaque lancement, ordres et reponses d'avant effaces
rm -rf "$P/saves/$MONDE" "$P/playdriver" "$P/uishot"
mkdir -p "$P/saves" "$P/playdriver" "$P/uishot"
cp -r "$SRC" "$P/saves/$MONDE"
rm -f "$P/saves/$MONDE/session.lock"
# un joueur sauve mort rouvre le monde sur l'ecran de mort
python - "$P/saves/$MONDE" <<'PY'
import glob, gzip, struct, sys
cle = b'\x05\x00\x06Health'
for f in [sys.argv[1] + "/level.dat"] + glob.glob(sys.argv[1] + "/playerdata/*.dat"):
    d = gzip.open(f).read()
    i = d.find(cle)
    if i >= 0 and struct.unpack('>f', d[i + len(cle):i + len(cle) + 4])[0] <= 0:
        d = d[:i + len(cle)] + struct.pack('>f', 20.0) + d[i + len(cle) + 4:]
        with gzip.open(f, 'wb') as out:
            out.write(d)
        print("  joueur ranime :", f)
PY
# UiShot ouvre le monde depuis l'ecran titre ; « none » ne capture rien et laisse le client ouvert
printf 'world=%s\nscreen=none\n' "$MONDE" > "$P/uishot/request.properties"

echo "commit $(git rev-parse --short HEAD), SOLAS=${SOLAS:-0}"
: > "$LOG"
./gradlew runPilote1 --console=plain > "$LOG" 2>&1 &
GRADLE=$!
if [ -n "${ORDRES:-}" ]; then
  while kill -0 "$GRADLE" 2>/dev/null && [ ! -f "$P/uishot/done.txt" ]; do sleep 2; done
  if kill -0 "$GRADLE" 2>/dev/null; then
    cp "$ORDRES" "$P/playdriver/inbox.tmp" && mv "$P/playdriver/inbox.tmp" "$P/playdriver/inbox.txt"
    echo "ordres envoyes"
  fi
fi
wait "$GRADLE"
code=$?
grep -a -E "Using shaderpack|Shaders are disabled" "$LOG" | cut -c1-200 | head -3
grep -a "soundCategory_master" "$P/options.txt"
echo "pilote-arene : code $code, images $(ls "$P/playdriver/out" 2>/dev/null | wc -l)"
exit $code
