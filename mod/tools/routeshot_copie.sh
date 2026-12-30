#!/usr/bin/env bash
# Photographie un monde avec RouteShot (client caché) sur une COPIE jetable : le monde source n'est jamais modifié, les
# coupes de profil (« cmd fill ... air ») peuvent donc vider ce qu'elles veulent. Écrit d'abord pour l'inspection de la
# partie j1 du chantier terraformation.
#
#   cd mod && bash ~/.claude/skills/oneshot/heavy.sh <étiquette> -- bash tools/routeshot_copie.sh <monde> <poses> <dossier des images> [préfixe]
#
#   <monde>    dossier d'un monde (run/client/saves/X, ou une archive run/joueur/archives/...)
#   <poses>    fichier de poses RouteShot (« nom x y z yaw pitch [heure] » ou « cmd ... ») ; lignes # ignorées
#   [préfixe]  préfixe commun des noms d'images (défaut j1) : seules ces images sont copiées dans le dossier
#
# Client caché et muet, testing.flag levé pendant le lancement et retiré à la fin, copie supprimée à la fin.
set -euo pipefail
MONDE="${1:?dossier du monde}"; POSES="${2:?fichier de poses}"; DEST="${3:?dossier des images}"; PREFIXE="${4:-j1}"
cd "$(dirname "$0")/.."
RACINE="$(git rev-parse --path-format=absolute --git-common-dir)/.."
FLAG="$RACINE/.claude/testing.flag"
COPIE=run/client/saves/RouteShot_copie
RS=run/client/routeshot
[ -f "$MONDE/level.dat" ] || { echo "ÉCHEC : $MONDE/level.dat absent" >&2; exit 2; }
if [ -f run/client/uishot/request.properties ]; then echo "ARRÊT : une requête UiShot d'un autre agent attend dans run/client/uishot" >&2; exit 3; fi
mkdir -p "$(dirname "$FLAG")" "$RS/out" "$DEST"
echo "routeshot_copie : client caché RouteShot ($(date -Iseconds))" > "$FLAG"
DH=run/client/config/DistantHorizons.toml
DH_SAUVE=""
trap 'rm -f "$FLAG" "$RS/request.properties"; rm -rf "${COPIE:?}"; [ -z "$DH_SAUVE" ] || mv -f "$DH_SAUVE" "$DH"' EXIT
# Distant Horizons dessine le relief tel que la graine le donne (sans routes ni maisons) tant que les vrais chunks ne sont pas
# affichés, et RouteShot photographiait ce relief-là : coupé le temps des captures
if [ -f "$DH" ]; then
  DH_SAUVE="$(mktemp "$DH.sauve.XXXXXX")"; cp "$DH" "$DH_SAUVE"
  sed -i -E 's/^(\s*rendererMode = )"[A-Z_]+"/\1"DISABLED"/' "$DH"
fi
rm -rf "${COPIE:?}"; cp -r "$MONDE" "$COPIE"; rm -f "$COPIE/session.lock"
# Client muet (règle des chantiers) : le son maître à 0 avant le lancement
OPTS=run/client/options.txt
if [ -f "$OPTS" ]; then
  grep -q '^soundCategory_master:' "$OPTS" && sed -i 's/^soundCategory_master:.*/soundCategory_master:0.0/' "$OPTS" || echo 'soundCategory_master:0.0' >> "$OPTS"
else
  echo 'soundCategory_master:0.0' > "$OPTS"
fi
rm -f "$RS"/out/"$PREFIXE"*.png "$RS/done.txt"
grep -v '^#' "$POSES" > "$RS/shots.txt"
printf 'world=RouteShot_copie\nshots=routeshot/shots.txt\nsize=%s\nsettle=%s\nquit=true\n' "${TAILLE:-1280x720}" "${SETTLE:-80}" > "$RS/request.properties"
./gradlew runClient --console=plain > run/routeshot_copie.log 2>&1 || true
[ -f "$RS/done.txt" ] || { echo "ÉCHEC : $RS/done.txt absent, voir run/routeshot_copie.log" >&2; exit 1; }
cat "$RS/done.txt"
cp "$RS"/out/"$PREFIXE"*.png "$DEST/"
cp "$RS/done.txt" "$DEST/done-$(basename "$POSES" .txt).txt"
