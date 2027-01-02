#!/usr/bin/env bash
# Fluidité avant et après un chantier : même monde, même vue, alternés A B A B. Depuis mod/, tout commité dans src/ :
#   ONESHOT_SEUL=1 ONESHOT_TIMEOUT=6000 bash ~/.claude/skills/oneshot/heavy.sh "fps guerre" -- bash tools/guerre_simple/fps_avant_apres.sh <commit A>
# Seul mod/src change d'un côté à l'autre (outils, mods et réglages restent ceux d'ici) ; il est remis à HEAD à la fin, quoi qu'il arrive.
# Monde : Guerre_fps, fait par tools/guerre_simple/monde_fps.txt. Lance fps_banc.sh (runClient) ; résultats dans run/fps-banc/guerre-*/.
set -u
cd "$(dirname "$0")/../.."
A="${1:?commit A}"
git diff --quiet HEAD -- src && [ -z "$(git ls-files -o --exclude-standard -- src)" ] || { echo "src/ a des changements non commités : refusé"; exit 2; }
# Ce que A avait et que HEAD n'a plus reste sur le disque après une remise à HEAD : à retirer, sinon B le compile aussi
ici() { git restore --source=HEAD -- src; git diff -z --name-only --relative --diff-filter=D "$A" HEAD -- src | xargs -0 -r rm -f; git add src 2>/dev/null; }
trap ici EXIT
for passe in a1 b1 a2 b2; do
  case $passe in a*) git restore --source="$A" -- src ;; b*) ici ;; esac
  ./gradlew classes --console=plain -q > "run/fps-compile-$passe.log" 2>&1 || { echo "$passe ne compile pas : run/fps-compile-$passe.log"; exit 1; }
  echo "== $passe ($(date +%T))"
  MONDE=Guerre_fps DH=0 DISTANCE="${DISTANCE:-10}" SIMULATION=8 bash tools/fps_banc.sh guerre "guerre-$passe"
done
