#!/usr/bin/env bash
# Personne ne sent un déplacement de bâtiment : serveur dédié et deux vrais clients cachés (scénario deplacement-multi). Depuis mod/ :
#   ONESHOT_SEUL=1 ONESHOT_TIMEOUT=5400 bash ~/.claude/skills/oneshot/heavy.sh "deplacer multi runPilote1+2" -- bash tools/deplacement_multi.sh <monde>
# <monde> : dossier de monde copié avant de commencer (jamais modifié). Sorties dans run/deplacement-multi/ : done.txt (verdict),
# ticks.csv (durée de chaque tick du serveur), images-duncan.csv et images-luca.csv (images par seconde et la plus longue).
set -u
cd "$(dirname "$0")/.."
R=run/deplacement-multi
rm -rf "$R"; mkdir -p "$R"
rm -f run/server/scenario/done.txt run/client1/images.csv run/client2/images.csv
printf 'scenario=deplacement-multi\nticks=24000\nevery=24000\nstop=false\n' > "$R/request.properties"
export SCENARIO="$R/request.properties" MONDE="${1:?dossier du monde}" INTERREGNE_IMAGES=1 PILOTES_SANS_HORIZONS="${PILOTES_SANS_HORIZONS:-}"
export INTERREGNE_TICKS="$(cygpath -m "$PWD/$R/ticks.csv")"
# Un serveur dédié ne partage pas son processeur avec les jeux des joueurs : à lui la moitié des cœurs, l'autre aux deux clients
export XMX_SERVEUR="${XMX_SERVEUR:-3G}" XMX_CLIENT="${XMX_CLIENT:-2800M -XX:ActiveProcessorCount=4}"
powershell.exe -NoProfile -NonInteractive -Command '
  $n = [Environment]::ProcessorCount; $bas = [long][Math]::Pow(2, $n / 2) - 1; $haut = $bas * [long][Math]::Pow(2, $n / 2)
  $faits = @{}; $ici = (Get-Location).Path
  $tard = (Get-Date).AddMinutes(30)
  while (-not (Test-Path run/deplacement-multi/fini) -and (Get-Date) -lt $tard) {
    Get-CimInstance Win32_Process | Where-Object { $_.Name -eq "java.exe" -and $_.CommandLine -like "*$(Split-Path (Split-Path $ici) -Leaf)*" -and -not $faits[$_.ProcessId] } | ForEach-Object {
      $m = if ($_.CommandLine -like "*serverRun*") { $haut } elseif ($_.CommandLine -match "pilote[12]Run") { $bas } else { 0 }
      if ($m) { (Get-Process -Id $_.ProcessId).ProcessorAffinity = [IntPtr]$m; $faits[$_.ProcessId] = 1; "coeurs $m pour $($_.ProcessId)" }
    }
    "$(Get-Date -Format HH:mm:ss) libre $([int]((Get-CimInstance Win32_OperatingSystem).FreePhysicalMemory/1024))" + (($faits.Keys | ForEach-Object { " ; $_ " + [int]((Get-Process -Id $_ -ErrorAction SilentlyContinue).PrivateMemorySize64/1MB) }) -join "")
    Start-Sleep 5
  }' > "$R/coeurs.txt" 2>&1 &
bash tools/partie_finale.sh fichier tools/partie_finale/deplacement_multi.txt
code=$?
touch "$R/fini"
cp run/server/scenario/done.txt "$R/" 2>/dev/null
cp run/client1/images.csv "$R/images-duncan.csv" 2>/dev/null
cp run/client2/images.csv "$R/images-luca.csv" 2>/dev/null
cat "$R/done.txt" 2>/dev/null || { echo "pas de done.txt"; exit 1; }
[ $code = 0 ] && ! grep -q -E '^(FAIL|ERROR)' "$R/done.txt"
