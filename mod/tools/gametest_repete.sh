#!/usr/bin/env bash
# Lance les GameTests N fois de suite et rend un bilan lié au commit testé.
#
#   ./tools/gametest_repete.sh [N]        depuis mod/, en Git Bash (défaut N=3)
#
# Pourquoi : un seul passage vert ne prouve rien quand un test est instable, et
# run/gametest.log est réécrit par chaque lancement (un autre agent peut l'avoir
# écrasé avant qu'on le lise). Ici chaque passage a son propre journal, le bilan
# dit le commit, si l'arbre avait des changements non commités, et chaque test
# tombé avec son nombre d'échecs. Code de sortie 0 seulement si TOUS les passages
# sont verts sur un arbre propre.
set -u
N="${1:-3}"
cd "$(dirname "$0")/.." || exit 2
OUT="run/gametest-repete"
mkdir -p "$OUT"
rm -f "$OUT"/passage-*.log "$OUT"/bilan.txt

HEAD_SHA=$(git rev-parse --short HEAD)
DIRTY=$(git status --porcelain -- . | grep -v '^?? run/' | wc -l | tr -d ' ')

ok=0
for i in $(seq 1 "$N"); do
  log="$OUT/passage-$i.log"
  ./gradlew runGameTestServer --console=plain > "$log" 2>&1
  line=$(grep -a -E "required tests passed|required tests failed" "$log" | tail -1 | sed 's/^.*GameTestServer\]: //')
  # Arbre partagé par plusieurs agents : un fichier à moitié édité casse la compilation.
  # Ce n'est pas un test instable, et les passages suivants échoueraient pareil : on arrête.
  if [ -z "$line" ] && grep -a -q "BUILD FAILED" "$log"; then
    err=$(grep -a -m1 -E "error:|What went wrong" -A1 "$log" | tr -s ' \n' ' ' | sed 's/^.*[\\/]src[\\/]/src\//' | cut -c1-200)
    echo "passage $i : BUILD EN ÉCHEC avant les tests, passages suivants non lancés ($err)" >> "$OUT/bilan.txt"
    break
  fi
  # Arbre partagé par plusieurs agents : un fichier à moitié édité casse la compilation.
  # Ce n'est pas un test instable, et les passages suivants échoueraient pareil : on arrête.
  if [ -z "$line" ] && grep -a -q "BUILD FAILED" "$log"; then
    err=$(grep -a -m1 -E "error:|What went wrong" -A1 "$log" | tr -s ' \n' ' ' | sed 's/^.*[\\/]src[\\/]/src\//' | cut -c1-200)
    echo "passage $i : BUILD EN ÉCHEC avant les tests, passages suivants non lancés ($err)" >> "$OUT/bilan.txt"
    break
  fi
  [ -z "$line" ] && line="aucun résultat (le serveur n'a pas fini : voir $log)"
  echo "passage $i : $line" >> "$OUT/bilan.txt"
  grep -a "LogTestReporter\]: .* failed at" "$log" | sed 's/^.*LogTestReporter\]: //; s/ failed at [^!]*!/ :/' | cut -c1-200 \
    | sed 's/^/    /' >> "$OUT/bilan.txt"
  echo "$line" | grep -q "^All .* passed" && ok=$((ok + 1))
done

{
  echo "commit $HEAD_SHA, fichiers suivis modifiés hors run/ : $DIRTY"
  echo "verts : $ok/$N"
  echo "échecs par test :"
  grep -a -h "LogTestReporter\]: .* failed at" "$OUT"/passage-*.log | sed 's/^.*LogTestReporter\]: //; s/ failed at.*//' \
    | sort | uniq -c | sort -rn | sed 's/^/  /'
  echo "---"
  cat "$OUT/bilan.txt"
} > "$OUT/bilan.tmp" && mv "$OUT/bilan.tmp" "$OUT/bilan.txt"
cat "$OUT/bilan.txt"

[ "$ok" = "$N" ] && [ "$DIRTY" = 0 ]
