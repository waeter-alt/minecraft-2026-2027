#!/usr/bin/env bash
# Joue des ordres PlayDriver (client/dev/PlayDriver) sur une copie d'un monde, client pilote1 caché et muet, et garde la copie
# pour la mesurer ensuite (tools/terrain_carte.py).
#
#   cd mod && bash ~/.claude/skills/oneshot/heavy.sh <étiquette> -- bash tools/pilote_essai.sh <monde> <ordres|main> <dossier des images> [nom de la copie]
#
#   <monde>    nom d'un monde de run/client/saves
#   <ordres>   fichier d'ordres, un par ligne (# ignoré), finissant par « quit » ; « main » : aucun, on écrit soi-même
#              run/client1/playdriver/inbox.txt (autre fichier puis mv), réponses dans outbox.txt, finir par « quit »
#   GARDER_VUE=1 devant : la vue aérienne reste comme l'essai d'avant l'a tournée (sinon nord en haut)
#   [copie]    dossier gardé dans run/client1/saves (défaut Pilote_essai), effacé et recopié à chaque lancement
set -euo pipefail
MONDE="${1:?monde}"; ORDRES="${2:?fichier d ordres ou main}"; DEST="${3:?dossier des images}"; COPIE="${4:-Pilote_essai}"
[ "$ORDRES" = main ] || ORDRES="$(realpath "$ORDRES")"
mkdir -p "$DEST"; DEST="$(realpath "$DEST")"
cd "$(dirname "$0")/.."
P=run/client1
FLAG="$(git rev-parse --path-format=absolute --git-common-dir)/../.claude/testing.flag"
WT="$(basename "$(git rev-parse --show-toplevel)")"
[ -f "run/client/saves/$MONDE/level.dat" ] || { echo "ÉCHEC : run/client/saves/$MONDE absent (./gradlew syncEnv)" >&2; exit 2; }
rm -rf "$P/saves/${COPIE:?}" "$P/playdriver" "$P/uishot"
mkdir -p "$P/saves" "$P/playdriver" "$P/uishot" "$(dirname "$FLAG")"
# La vue aérienne tournée par l'essai d'avant ne doit pas changer les coordonnées des clics de celui-ci
[ "${GARDER_VUE:-0}" = 1 ] || rm -f "$P/interregne/vue-aerienne.txt"
cp -r "run/client/saves/$MONDE" "$P/saves/$COPIE"; rm -f "$P/saves/$COPIE/session.lock"
echo "pilote_essai : client caché sur $COPIE ($(date -Iseconds))" > "$FLAG"
printf 'world=%s\nscreen=none\n' "$COPIE" > "$P/uishot/request.properties"
fin() {
  # un client resté ouvert (ordres sans « quit ») : seulement le pilote1 de ce worktree
  powershell.exe -NoProfile -Command "Get-CimInstance Win32_Process -Filter \"name='java.exe'\" | Where-Object { \$_.CommandLine -like '*$WT*pilote1Run*' -and \$_.CommandLine -notlike '*GradleDaemon*' -and \$_.CommandLine -notlike '*gradle-launcher*' } | ForEach-Object { Stop-Process -Id \$_.ProcessId -Force; 'client arrêté ' + \$_.ProcessId }" || true
  rm -f "$P/uishot/request.properties" "$FLAG"
}
trap fin EXIT
./gradlew runPilote1 --console=plain > run/pilote_essai.log 2>&1 &
GRADLE=$!
if [ "$ORDRES" != main ]; then
  while kill -0 "$GRADLE" 2>/dev/null && [ ! -f "$P/uishot/done.txt" ]; do sleep 2; done
  if kill -0 "$GRADLE" 2>/dev/null; then
    grep -v '^#' "$ORDRES" > "$P/playdriver/inbox.tmp" && mv "$P/playdriver/inbox.tmp" "$P/playdriver/inbox.txt"
  fi
fi
wait "$GRADLE" || true
cp "$P"/playdriver/out/*.png "$DEST/" 2>/dev/null || echo "aucune image" >&2
cp "$P/playdriver/outbox.txt" "$DEST/outbox-$COPIE.txt"
grep -a "ERREUR" "$P/playdriver/outbox.txt" && echo "AVERTISSEMENT : un ordre a échoué" >&2
echo "pilote_essai : $(ls "$DEST"/*.png 2>/dev/null | wc -l) images dans $DEST, monde gardé dans $P/saves/$COPIE"
