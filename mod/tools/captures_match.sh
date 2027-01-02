#!/usr/bin/env bash
# L'écran de match, pris dans la vraie arène du Feu (client/dev/arena/MatchShots), en un seul client caché et muet.
# Depuis mod/, sous le verrou machine :
#   bash ~/.claude/skills/oneshot/heavy.sh "captures match" -- bash tools/captures_match.sh <dossier>
#   CIBLES=arene-match-moi,arene-match-barre   seulement celles-là ; TAILLES=1280x720@3   une seule taille
#   SOLAS=1   avec le shader des joueurs
set -u
[ -f gradlew ] || { echo "À lancer depuis mod/"; exit 2; }
SORTIE="${1:?dossier de sortie}"
C=run/client
U=$C/uishot
OPT=$C/options.txt
IRIS=$C/config/iris.properties
SON='^soundCategory_master:'
[ -f "$C/saves/Arene Hub/level.dat" ] || ./gradlew syncEnv --console=plain -q || exit 1
mkdir -p "$SORTIE" "$U" "$(dirname "$IRIS")"
touch "$OPT" "$IRIS"
VOLUME="$(grep "$SON" "$OPT" || true)"
SAUVE="$(mktemp)"
cp "$IRIS" "$SAUVE"
fin() {
  sed -i "/$SON/d" "$OPT"
  [ -z "$VOLUME" ] || printf '%s\n' "$VOLUME" >> "$OPT"
  cp "$SAUVE" "$IRIS"
  rm -f "$SAUVE" "$U/request.properties"
}
trap fin EXIT
sed -i "/$SON/d" "$OPT" && echo 'soundCategory_master:0.0' >> "$OPT"
if [ "${SOLAS:-0}" = 1 ]; then
  sed -i '/^\(enableShaders\|shaderPack\)=/d' "$IRIS"
  printf '\nenableShaders=true\nshaderPack=Solas Shader V3.9.zip\n' >> "$IRIS"
fi
rm -f "$U/done.txt" "$U"/out/arene-match-*.png
printf 'world=Arene Hub\nscreen=%s\nsizes=%s\ncommands=%s\nquit=true\n' "${CIBLES:-arene-match}" \
  "${TAILLES:-1280x720@3,1920x1080@2,1920x1080@4,854x480@2}" \
  "execute as @a run arene quitter;execute as @a run essai arene feu" > "$U/request.properties"
./gradlew runClient --console=plain > run/captures-match.log 2>&1
code=$?
cp "$U"/out/arene-match-*.png "$SORTIE"/ 2>/dev/null
cp "$U/done.txt" "$SORTIE"/ 2>/dev/null
echo "code $code, $(ls "$SORTIE"/*.png 2>/dev/null | wc -l) images dans $SORTIE"
grep -a "ERROR" "$U/done.txt" | head
exit $code
