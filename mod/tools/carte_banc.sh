#!/usr/bin/env bash
# Essai de Diorama : le scénario « carte » de fps_banc.sh, avec et sans le mod, chaque passage repartant d'une carte vide.
# Depuis mod/ : DIORAMA=<jar> bash ~/.claude/skills/oneshot/heavy.sh "banc fps carte" -- bash tools/carte_banc.sh <nom> <variante> …
# « sans » = la pile actuelle ; « avec » = le mod en plus, mini-carte et radar coupés ; « rapide » = avec, en « Quality: Fast » ;
# « cpu » = tuiles fabriquées par le processeur ; « rapidecpu » = les deux ; « connue » = avec, la carte du passage précédent gardée
# (terrain déjà dessiné) ; « seul » = avec, sans Xaero ; « finale » = rapide,
# sans Xaero ; « tout » = réglage
# d'origine, qui dessine aussi toute la sauvegarde.
# SCENARIO=carte_ouvre : seulement l'ouverture, trois fois. MODESTE=1 et les autres variables de fps_banc.sh passent telles quelles. Résultats : run/fps-banc/<nom>-<rang>-<variante>/
set -u
cd "$(dirname "$0")/.."
NOM="${1:?nom}"; shift
C=run/client; JAR="$C/mods/$(basename "${DIORAMA:?chemin du jar de Diorama}")"
finir() { rm -f "$JAR"; [ "${1:-}" = connue ] || rm -rf "$C/diorama"; rm -f "$C"/gc_*.log gc_*.log; [ -n "${SONDE:-}" ] && kill "$SONDE" 2>/dev/null; }
trap finir EXIT
rang=0
for v in "$@"; do
  rang=$((rang + 1)); OUT="run/fps-banc/$NOM-$rang-$v"
  finir "$v"
  if [ "$v" != sans ]; then
    cp "$DIORAMA" "$JAR"
    mkdir -p "$C/diorama"
    case "$v" in rapide*|finale) q=FAST ;; *) q=FANCY ;; esac
    # Sans « tout », rien que le terrain vu : par défaut, en solo, Diorama dessine toute la sauvegarde en tâche de fond
    [ "$v" = tout ] && t=true || t=false
    # « defaultsMoved » : sinon Diorama remet lui-même gpuBaking à vrai
    case "$v" in *cpu) g=false ;; *) g=true ;; esac
    printf '{"minimap": false, "radarOnMinimap": false, "radarOnMap": false, "webMap": "OFF", "mapSavedChunks": %s, "defaultsMoved": 2, "quality": "%s", "gpuBaking": %s}\n' "$t" "$q" "$g" > "$C/diorama/config.json"
  fi
  # Mémoire vue de Windows et de la carte graphique, toutes les 5 s ; le tas Java est dans gc_*.log
  ( while sleep 5; do echo "$(date +%T) $(nvidia-smi --query-gpu=memory.used --format=csv,noheader,nounits 2>/dev/null) $(powershell.exe -NoProfile -NonInteractive -Command "(Get-Process java -ErrorAction SilentlyContinue | Sort-Object WorkingSet64 | Select-Object -Last 1).WorkingSet64 / 1MB -as [int]" | tr -d '\r')"; done > "$C/../memoire.txt" ) &
  SONDE=$!
  # COUPER sans effet : il évite seulement que syncEnv retire le jar à l'essai
  coupe=aucun-mod; case "$v" in seul|finale) coupe=xaeroworldmap ;; esac
  JVM="-Xlog:gc:file=gc_%p.log" COUPER="${COUPER:-$coupe}" bash tools/fps_banc.sh "${SCENARIO:-carte}" "$NOM-$rang-$v"
  kill "$SONDE" 2>/dev/null
  cp "$C"/gc_*.log run/memoire.txt "$OUT/" 2>/dev/null
  [ -d "$C/diorama" ] && { cp "$C/diorama/config.json" "$OUT/diorama_config.json"; du -sm "$C/diorama" > "$OUT/diorama_disque.txt"; }
done
