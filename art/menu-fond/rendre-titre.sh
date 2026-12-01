#!/usr/bin/env bash
# Rend les images du titre animé en trois couches (fond = grands cercles, fixe = lettres, avant = O-couronne et épée ;
# intro + boucle pour les couches animées, fond transparent) avec Chrome sans fenêtre, dans
# ../menu-titre/frames/titre-*. Chrome cale parfois : on le relance à partir de la
# dernière image reçue. Démarre et arrête lui-même les deux petits serveurs. Il faut du réseau (polices Cinzel).
# Usage (Git Bash, depuis art/menu-fond) : bash rendre-titre.sh
cd "$(dirname "$0")/../menu-titre" || exit 1
CHROME="${CHROME:-/c/Program Files/Google/Chrome/Application/chrome.exe}"
PROFILE="${TMPDIR:-/tmp}/kodistan-rendu-chrome"
Q=1.25
N_INTRO=40   # TINTRO 3.2 s * TFPS 12.5
N_BOUCLE=100 # LOOP 8 s * TFPS 12.5
kill_chrome(){ powershell -NoProfile -Command "Get-CimInstance Win32_Process -Filter \"Name='chrome.exe'\" | Where-Object { \$_.CommandLine -like '*kodistan-rendu-chrome*' } | ForEach-Object { Stop-Process -Id \$_.ProcessId -Force -ErrorAction SilentlyContinue }"; }
count(){ ls "frames/$1" 2>/dev/null | wc -l; }
rm -rf frames/titre-fixe frames/titre-intro-fond frames/titre-boucle-fond frames/titre-intro-avant frames/titre-boucle-avant
python recevoir.py >/dev/null 2>&1 & PID_R=$!
python -m http.server 8094 --bind 127.0.0.1 >/dev/null 2>&1 & PID_H=$!
sleep 2
run(){ # $1 = dossier = type de rendu, $2 = nombre d'images attendu
  "$CHROME" --headless=new --user-data-dir="$PROFILE" --window-size=1700,1100 --disable-background-timer-throttling     --disable-renderer-backgrounding --mute-audio "http://127.0.0.1:8094/rendu.html?titre=1&q=$Q&kind=$1&from=$(count "$1")" >/dev/null 2>&1 &
  local last=-1 idle=0
  while [ "$(count "$1")" -lt "$2" ]; do
    sleep 3; local c; c=$(count "$1")
    if [ "$c" -eq "$last" ]; then idle=$((idle+1)); [ $idle -ge 8 ] && break; else idle=0; fi; last=$c
  done
  kill_chrome; sleep 1
}
kill_chrome
for k in "titre-fixe 1" "titre-intro-fond $N_INTRO" "titre-boucle-fond $N_BOUCLE" "titre-intro-avant $N_INTRO" "titre-boucle-avant $N_BOUCLE"; do
  set -- $k
  for _ in $(seq 1 10); do [ "$(count "$1")" -ge "$2" ] && break; run "$1" "$2"; done
  echo "$1=$(count "$1")"
done
kill $PID_R $PID_H 2>/dev/null
