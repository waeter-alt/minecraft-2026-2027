#!/usr/bin/env bash
# La carte du royaume mesurée : le scénario « carte » de fps_banc.sh (fermée, ouverte, à l'ouverture), avec et sans Diorama,
# chaque passage repartant d'une carte jamais explorée.
# Depuis mod/ : bash ~/.claude/skills/oneshot/heavy.sh "banc fps carte" -- bash tools/carte_banc.sh <nom> <sans|avec|connue> …
# « sans » = le parchemin à plat ; « avec » = le relief ; « connue » = avec, le terrain du passage précédent gardé.
# SCENARIO=carte_ouvre : seulement l'ouverture, trois fois. MODESTE=1, SHADERS=1 et les autres variables de fps_banc.sh passent
# telles quelles. Résultats : run/fps-banc/<nom>-<rang>-<variante>/
set -u
cd "$(dirname "$0")/.."
NOM="${1:?nom}"; shift
C=run/client; SONDE=
finir() { [ "${1:-}" = connue ] || rm -rf "$C/diorama"; rm -f "$C"/gc_*.log; [ -n "$SONDE" ] && kill "$SONDE" 2>/dev/null; SONDE=; }
trap finir EXIT
rang=0
for v in "$@"; do
  rang=$((rang + 1)); OUT="run/fps-banc/$NOM-$rang-$v"
  finir "$v"
  # Mémoire vue de Windows et de la carte graphique, toutes les 5 s ; le tas Java est dans gc_*.log
  ( while sleep 5; do echo "$(date +%T) $(nvidia-smi --query-gpu=memory.used --format=csv,noheader,nounits 2>/dev/null) $(powershell.exe -NoProfile -NonInteractive -Command "(Get-Process java -ErrorAction SilentlyContinue | Sort-Object WorkingSet64 | Select-Object -Last 1).WorkingSet64 / 1MB -as [int]" | tr -d '\r')"; done > run/memoire.txt ) &
  SONDE=$!
  coupe=; [ "$v" = sans ] && coupe=diorama
  JVM="${JVM_PLUS:-} -Xlog:gc:file=gc_%p.log" COUPER="$coupe" bash tools/fps_banc.sh "${SCENARIO:-carte}" "$NOM-$rang-$v"
  kill "$SONDE" 2>/dev/null; SONDE=
  cp "$C"/gc_*.log run/memoire.txt "$OUT/" 2>/dev/null
  [ -d "$C/diorama" ] && { cp "$C/diorama/config.json" "$OUT/diorama_config.json"; du -sm "$C/diorama" > "$OUT/diorama_disque.txt"; }
done
exit 0
