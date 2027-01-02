#!/usr/bin/env bash
# Fluidité avant et après un chantier : même monde, même vue, alternés A B A B. Depuis mod/, tout commité dans src/ :
#   ONESHOT_SEUL=1 ONESHOT_TIMEOUT=6000 bash ~/.claude/skills/oneshot/heavy.sh "fps guerre" -- bash tools/guerre_simple/fps_avant_apres.sh <commit A>
# Seul mod/src change d'un côté à l'autre (outils, mods et réglages restent ceux d'ici) ; il est remis à HEAD à la fin, quoi qu'il arrive.
# Monde : Guerre_fps, fait par tools/guerre_simple/monde_fps.txt. Lance fps_banc.sh (runClient) ; résultats dans run/fps-banc/guerre-*/.
set -u
cd "$(dirname "$0")/../.."
A="${1:?commit A}"
[ -z "$(git status --porcelain -- src)" ] || { echo "src/ a des changements non commités : refusé"; exit 2; }
trap 'git restore --source=HEAD -- src' EXIT
for passe in a1 b1 a2 b2; do
  case $passe in a*) git restore --source="$A" -- src ;; b*) git restore --source=HEAD -- src ;; esac
  ./gradlew classes --console=plain -q > "run/fps-compile-$passe.log" 2>&1 || { echo "$passe ne compile pas : run/fps-compile-$passe.log"; exit 1; }
  echo "== $passe ($(date +%T))"
  MONDE=Guerre_fps DISTANCE="${DISTANCE:-10}" SIMULATION=8 bash tools/fps_banc.sh guerre "guerre-$passe"
done
