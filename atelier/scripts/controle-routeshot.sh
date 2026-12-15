#!/usr/bin/env bash
# Captures RouteShot des arenes (poses de tools/captures-arenes/<id>.txt), une arene et une passe par lancement de client,
# sous heavy.sh depuis <worktree>/mod.
#   ARENES="feu portes"        n'en faire que certaines (defaut : les 7)
#   PASSES="repos eruption"    n'en faire que certaines passes (defaut : repos + toutes celles declarees dans le fichier)
#   POSES_FICHIER=<fichier>    lire les poses et passes dans ce fichier au lieu de tools/captures-arenes/<arene>.txt
#                              (une seule arene dans ARENES, ex. ARENES=piege POSES_FICHIER=tools/captures-arenes/piege-objets.txt)
#   OUT=<dossier>              ou ranger les images (defaut : verif-controle/routeshot) : <OUT>/<arene>/ pour le repos,
#                              <OUT>/<arene>-<passe>/ pour une passe
#   SOLAS=1                    shader Solas actif le temps des captures (run/client/config/iris.properties, puis remis)
# Passe "repos" : toutes les poses qui n'appartiennent a aucune passe declaree, sans HUD.
# Passe declaree dans le fichier de poses, sur une ligne
#   #! passe|<nom>|<prefixe des poses>|<rejoindre oui/non>|<reglages k=v,...>|<commandes;...>|<commandes repetees;...>|<periode en ticks>
# : poses dont le nom commence par le prefixe, HUD visible, reglages de interregne-server.toml changes le temps du client
# puis remis, commandes lancees une fois l'arene ouverte, commandes repetees ensuite toutes les <periode> ticks.
#
# Copie versionnee (retours 1, T11) du script du chantier arenes-gameplay : a lancer depuis <worktree>/mod, sous heavy.sh.
# Passes des retours 1 : piege-presses, piege-surtension, surtension (Surcharge du Noyau), abysses courants et maelstrom,
# feu forge-ardente, jungle benediction (toutes declarees dans mod/tools/captures-arenes/<arene>.txt par les generateurs
# atelier/scripts/arene_pvp_<arene>.py).
#
# Ce que ce script corrige par rapport aux passes precedentes (2026-12-10) :
# - ShoulderSurfing ouvre le jeu en vue a l'epaule : la camera etait 2,4 blocs derriere chaque pose, dans le mur pour
#   toutes les poses prises dans une zone sure. Le client est lance en premiere personne (reglage remis ensuite).
# - "arene rejoindre" refuse un joueur deja dans une dimension d'arene : la fonction le renvoie au hub juste avant.
# - L'arene n'ouvre qu'apres sa pose, quelques ticks apres les commandes : "arene rejoindre" et "arene dev ..." places
#   dans les commandes echouaient ("Aucune arene n'est ouverte"), donc ni guichetier (il n'est pose que pendant qu'un
#   joueur est dans l'arene) ni gimmick declenche. Ils passent par une fonction de datapack differee de 100 ticks, et
#   trois poses d'attente (retirees du resultat) laissent a cette fonction le temps de tourner avant la premiere vraie pose.
set -u
# racine du depot principal (le drapeau de test y vit) et nom du worktree courant (pour n'arreter que son client)
ROOT="$(cd "$(git rev-parse --git-common-dir)/.." && pwd)"
WT="$(basename "$(git rev-parse --show-toplevel)")"
OUT="${OUT:-$ROOT/.claude/oneshot/arenes-retours-1/verif-controle/routeshot}"
RS=run/client/routeshot
CFG=run/client/config/interregne-server.toml
SS=run/client/config/shouldersurfing-client.toml
IRIS=run/client/config/iris.properties
SHADER="Solas Shader V3.9.zip"
DP="run/client/saves/Arene Hub/datapacks/oneshotcaptures"
FLAG="$ROOT/.claude/testing.flag"
if [ "${SOLAS:-0}" = 1 ] && [ ! -f "run/client/shaderpacks/$SHADER" ]; then
  echo "Shader absent : run/client/shaderpacks/$SHADER (lancer ./gradlew syncEnv)"; exit 1
fi
SAUVE="$(mktemp -d)"
mkdir -p "$OUT" "$RS"
echo "Captures RouteShot des arenes (controle-routeshot.sh)" > "$FLAG"
cp "$CFG" "$SAUVE/server.toml"
[ -f "$SS" ] && cp "$SS" "$SAUVE/ss.toml"
[ -f "$IRIS" ] && cp "$IRIS" "$SAUVE/iris.properties"
cleanup() {
  cp "$SAUVE/server.toml" "$CFG" 2>/dev/null
  [ -f "$SAUVE/ss.toml" ] && cp "$SAUVE/ss.toml" "$SS"
  if [ "${SOLAS:-0}" = 1 ]; then
    if [ -f "$SAUVE/iris.properties" ]; then cp "$SAUVE/iris.properties" "$IRIS"; else rm -f "$IRIS"; fi
  fi
  rm -f "$RS/request.properties" "$RS/shots.txt" "$FLAG"
  rm -rf "$DP" "$SAUVE"
}
trap cleanup EXIT
if [ "${SOLAS:-0}" = 1 ]; then
  mkdir -p "$(dirname "$IRIS")"; touch "$IRIS"
  sed -i '/^\(enableShaders\|shaderPack\)=/d' "$IRIS"
  [ -n "$(tail -c1 "$IRIS")" ] && echo >> "$IRIS"
  printf 'enableShaders=true\nshaderPack=%s\n' "$SHADER" >> "$IRIS"
fi
if [ -f "$SS" ]; then
  sed -i 's/^\(\s*default_perspective\s*=\s*\).*/\1"FIRST_PERSON"/; s/^\(\s*remember_last_perspective\s*=\s*\).*/\1false/' "$SS"
  grep -E "^\s*(default_perspective|remember_last_perspective)" "$SS"
fi
echo "commit $(git rev-parse --short HEAD)"

# $1 arene, $2 nom de passe, $3 fichier de poses (deja filtre), $4 rejoindre oui/non, $5 reglages, $6 commandes, $7 repetees,
# $8 periode, $9 gui, $10 dossier de sortie
run() {
  local a=$1 passe=$2 poses=$3 rejoindre=$4 reglages=$5 cmds=$6 rep=$7 periode=$8 gui=$9 dest=${10}
  cp "$SAUVE/server.toml" "$CFG"
  local kv
  IFS=',' read -ra kvs <<< "$reglages"
  for kv in "${kvs[@]}"; do
    [ -z "$kv" ] && continue
    grep -q -E "^\s*${kv%%=*}\s*=" "$CFG" || echo "  reglage inconnu : ${kv%%=*}"
    sed -i "s/^\(\s*${kv%%=*}\s*=\s*\).*/\1${kv#*=}/" "$CFG"
  done
  rm -rf "$DP"; mkdir -p "$DP/data/oneshotcaptures/function"
  echo '{"pack":{"pack_format":48,"description":"captures RouteShot des arenes"}}' > "$DP/pack.mcmeta"
  {
    if [ "$rejoindre" = oui ]; then
      # "arene rejoindre" refuse un joueur deja dans une dimension d'arene, ou RouteShot l'a mis : retour au hub d'abord
      echo "execute in minecraft:overworld run tp @a 0.5 200 0.5"
      echo "gamemode adventure @a"; echo "execute as @a run arene rejoindre"; echo "gamemode spectator @a"
    fi
    echo "$cmds" | tr ';' '\n' | sed '/^\s*$/d'
    [ -n "$rep" ] && echo "schedule function oneshotcaptures:boucle ${periode:-40}t"
  } > "$DP/data/oneshotcaptures/function/debut.mcfunction"
  if [ -n "$rep" ]; then
    { echo "$rep" | tr ';' '\n' | sed '/^\s*$/d'; echo "schedule function oneshotcaptures:boucle ${periode:-40}t"; } \
      > "$DP/data/oneshotcaptures/function/boucle.mcfunction"
  fi
  # Un joueur sauve mort (passe precedente, autre outil) rouvre la save sur l'ecran de mort : aucune pose, aucune entree
  # en partie (2026-12-11). Sante remise a 20 dans level.dat et playerdata avant le lancement.
  python - "run/client/saves/Arene Hub" <<'PY'
import glob, gzip, struct, sys
cle = b'\x05\x00\x06Health'
for f in [sys.argv[1] + "/level.dat"] + glob.glob(sys.argv[1] + "/playerdata/*.dat"):
    d = gzip.open(f).read()
    i = d.find(cle)
    if i >= 0 and struct.unpack('>f', d[i + len(cle):i + len(cle) + 4])[0] <= 0:
        d = d[:i + len(cle)] + struct.pack('>f', 20.0) + d[i + len(cle) + 4:]
        with gzip.open(f, 'wb') as out:
            out.write(d)
        print("  joueur ranime :", f)
PY
  rm -rf "$RS/out" "$RS/done.txt"
  # trois poses d'attente a la place de la premiere : la fonction differee tourne pendant ce temps
  { local first; first=$(head -1 "$poses")
    for k in 1 2 3; do echo "_attente$k ${first#* }"; done
    cat "$poses"; } > "$RS/shots.txt"
  cat > "$RS/request.properties" <<REQ
world=Arene Hub
shots=routeshot/shots.txt
dimension=interregne:arene_$a
size=1280x720
settle=${SETTLE:-60}
distance=8
gui=$gui
quit=true
commands=arene importer $a;arene ouvrir $a;schedule function oneshotcaptures:debut 100t
REQ
  timeout 900 ./gradlew runClient --console=plain > "$dest.log" 2>&1
  local code=$?
  powershell.exe -NoProfile -Command "Get-CimInstance Win32_Process -Filter \"name='java.exe'\" | Where-Object { \$_.CommandLine -like '*$WT*' -and \$_.CommandLine -notlike '*GradleDaemon*' -and \$_.CommandLine -notlike '*gradle-launcher*' } | ForEach-Object { Stop-Process -Id \$_.ProcessId -Force; 'client arrete ' + \$_.ProcessId }"
  rm -rf "$dest"; mkdir -p "$dest"; cp -r "$RS/out/." "$dest/" 2>/dev/null; rm -f "$dest"/_attente*.png
  grep -v "^_attente" "$RS/done.txt" > "$dest-done.txt" 2>/dev/null
  # ce que les commandes differees ont repondu (echecs compris)
  grep -a "Server thread/" "$dest.log" | grep -a -E "Arène|commande de développement|rejoint|a rejoint l'arène" | cut -c1-220 > "$dest-commandes.txt"
  echo "$a/$passe : code $code, poses $(wc -l < "$poses"), captures $(ls "$dest" | wc -l), $(tail -1 "$dest-done.txt" 2>/dev/null || echo 'done absent')"
}

for a in ${ARENES:-croissant feu jungle piege portes tenebres abysses}; do
  # POSES_FICHIER : un autre fichier de poses que celui de l'arene (ex. tools/captures-arenes/piege-objets.txt)
  F="${POSES_FICHIER:-tools/captures-arenes/$a.txt}"
  POSES=$(tr -d '\r' < "$F" | grep -v '^#' | grep -v '^\s*$')
  # passes declarees
  mapfile -t DECL < <(tr -d '\r' < "$F" | grep '^#! passe|')
  PREFIXES=()
  for d in "${DECL[@]}"; do IFS='|' read -r _ _ pfx _ <<< "$d"; PREFIXES+=("$pfx"); done
  for p in ${PASSES:-repos $(for d in "${DECL[@]}"; do IFS='|' read -r _ n _ <<< "$d"; echo "$n"; done)}; do
    if [ "$p" = repos ]; then
      echo "$POSES" > "$SAUVE/poses.txt"
      for pfx in "${PREFIXES[@]}"; do grep -v "^$pfx" "$SAUVE/poses.txt" > "$SAUVE/p2.txt"; mv "$SAUVE/p2.txt" "$SAUVE/poses.txt"; done
      [ -s "$SAUVE/poses.txt" ] && run "$a" repos "$SAUVE/poses.txt" oui "" "" "" "" false "$OUT/$a"
      continue
    fi
    trouve=
    for d in "${DECL[@]}"; do
      IFS='|' read -r _ nom pfx rej regl cmds rep per <<< "$d"
      [ "$nom" = "$p" ] || continue
      trouve=1
      echo "$POSES" | grep "^$pfx" > "$SAUVE/poses.txt"
      [ -s "$SAUVE/poses.txt" ] && run "$a" "$nom" "$SAUVE/poses.txt" "$rej" "$regl" "$cmds" "$rep" "$per" true "$OUT/$a-$nom"
    done
    [ -n "$trouve" ] || echo "$a : passe $p inconnue"
  done
done
echo fini
