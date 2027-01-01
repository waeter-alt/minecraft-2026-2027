#!/usr/bin/env bash
# Arbitre des parties jouées en direct par un agent (client/dev/JoueurDirect.java ; le joueur n'a que tools/joueur.sh).
# Doc : docs/outils-de-test.md, « Jouer en direct ». Git Bash, depuis n'importe où.
#
#   bash mod/tools/joueur_arbitre.sh demarrer <partie> [échelle GUI]   copie neuve du monde Tuto_premiere_connexion,
#        client caché et muet (run/joueur, verrou heavy.sh, ONESHOT_TIMEOUT 4 h par défaut), attend que le joueur soit en jeu
#   bash mod/tools/joueur_arbitre.sh reconnecter <partie>   quitte le monde (enregistré) et y revient
#   bash mod/tools/joueur_arbitre.sh arreter <partie>       enregistre et quitte, ferme le jeu, range le monde dans run/joueur/archives/
#   bash mod/tools/joueur_arbitre.sh commande "<commande>"  commande serveur (sans /) que le joueur ne voit pas
#   bash mod/tools/joueur_arbitre.sh etat                    partie en cours, client vivant ou non
#
# Autre monde que celui du tuto : JOUEUR_MONDE=<nom> (dans run/client/saves, ou JOUEUR_SOURCE=<dossier>), ouvert en survie.
# Échelle GUI : 0 = automatique (3 en 1280 × 720, ce qu'aurait un joueur dans cette fenêtre), sinon 1 à 4.
# Fenêtre : JOUEUR_FENETRE=1920x1080 (défaut 1280x720). Minecraft plafonne l'échelle à la fenêtre : 3 au plus en
# 1280 × 720, donc l'échelle 4 demande JOUEUR_FENETRE=1920x1080 (les X Y de joueur.sh sont alors sur 1920 × 1080).
# Compte : JOUEUR_NOM=Dev pour celui de runClient (défaut Joueur).
# Journal d'arbitre (jamais montré au joueur) : $JOUEUR_JOURNAUX/<partie>/journal.txt, par défaut
# .claude/oneshot/tuto-refonte/parties/<partie>/journal.txt à la racine du worktree. Captures : run/joueur/parties/<partie>/.
# Modèle du monde : run/joueur/modeles/Tuto_premiere_connexion, pris dans run/client/saves s'il y est neuf, sinon fabriqué
# par tools/tuto_world.sh (via heavy.sh) ; gardé pour que chaque partie démarre vite.
# (heavy.sh reconnaît ce client à la tâche Gradle runPiloteJoueur : verrou client, priorité basse, fenêtre cachée.)
set -u
cd "$(dirname "$0")/.." || exit 1
MOD="$(pwd)"
WORKTREE="$(cd .. && pwd)"
J=run/joueur
PILOTE=$J/pilote
MONDE="${JOUEUR_MONDE:-Tuto_premiere_connexion}"
MODELE="$J/modeles/$MONDE"
HEAVY="${JOUEUR_HEAVY:-$HOME/.claude/skills/oneshot/heavy.sh}"
JOURNAUX="$(cygpath -m "${JOUEUR_JOURNAUX:-$WORKTREE/.claude/oneshot/tuto-refonte/parties}")"
RACINE="$(cd "$(dirname "$(git rev-parse --git-common-dir)")" && pwd)"
FLAG="$RACINE/.claude/testing.flag"
NOM_WT="$(basename "$WORKTREE")"

vivant() {
  [ -f "$PILOTE/client.pid" ] && kill -0 "$(cat "$PILOTE/client.pid")" 2>/dev/null
}

# Les processus java de CE client (worktree + run/joueur dans la ligne de commande) : jamais ceux de quelqu'un d'autre
java_du_client() {
  powershell.exe -NoProfile -NonInteractive -Command "Get-CimInstance Win32_Process -Filter \"Name='java.exe'\" | Where-Object { \$_.CommandLine -like '*$NOM_WT*' -and \$_.CommandLine -like '*piloteJoueur*' } | ForEach-Object { \$_.ProcessId }" 2>/dev/null | tr -d '\r'
}

modele() {
  [ -f "$MODELE/level.dat" ] && return 0
  mkdir -p "$J/modeles"
  local src="${JOUEUR_SOURCE:-run/client/saves/$MONDE}"
  if [ "$MONDE" != Tuto_premiere_connexion ]; then
    [ -f "$src/level.dat" ] || { echo "ÉCHEC : monde $src introuvable" >&2; exit 1; }
    cp -r "$src" "$MODELE"
    rm -rf "$MODELE/session.lock" "$MODELE/playerdata"
    # Un monde livré s'ouvre en créatif pour Duncan ; le joueur agent, lui, joue en survie
    python - "$MODELE/level.dat" <<'PY'
import gzip, struct, sys
d = gzip.open(sys.argv[1]).read()
cle = b'\x03\x00\x08GameType'
i = d.find(cle) + len(cle)
assert i >= len(cle), "GameType absent de level.dat"
with gzip.open(sys.argv[1], 'wb') as out:
    out.write(d[:i] + struct.pack('>i', 0) + d[i + 4:])
PY
    echo "arbitre : modèle gardé dans $MODELE (survie)"
    return 0
  fi
  if [ ! -f "$src/level.dat" ] || [ -d "$src/playerdata" ]; then
    echo "arbitre : monde Tuto_premiere_connexion absent ou déjà joué, fabrication par tuto_world.sh (quelques minutes)"
    bash "$HEAVY" joueur-monde -- bash tools/tuto_world.sh || { echo "ÉCHEC : tuto_world.sh" >&2; exit 1; }
  fi
  [ -d "$src/playerdata" ] && { echo "ÉCHEC : $src a déjà été joué" >&2; exit 1; }
  cp -r "$src" "$MODELE"
  rm -f "$MODELE/session.lock"
  echo "arbitre : modèle gardé dans $MODELE"
}

options() {  # $1 = échelle GUI
  local version
  version=$(sed -n 's/^version://p' run/client/options.txt 2>/dev/null | tr -d '\r')
  # Les réglages d'un joueur qui découvre le jeu : français, échelle auto, vue raisonnable, réglages souris par défaut.
  # soundCategory_master:0.0 : client de test muet (règle du chantier), en plus du mode arrière-plan.
  cat > "$J/options.txt" <<OPT
version:${version:-3955}
lang:fr_fr
guiScale:$1
renderDistance:10
simulationDistance:10
fov:0.0
mouseSensitivity:0.5
invertYMouse:false
discreteMouseScroll:false
mouseWheelSensitivity:1.0
fullscreen:false
pauseOnLostFocus:false
soundCategory_master:0.0
onboardAccessibility:false
tutorialStep:none
skipMultiplayerWarning:true
joinedFirstServer:true
narrator:0
realmsNotifications:false
OPT
  mkdir -p "$J/config"
  rm -f "$J/config/interregne-touches.txt"   # un joueur neuf reçoit les touches du pack
  printf 'enableShaders=false\nshaderPack=\ndisableUpdateMessage=true\n' > "$J/config/iris.properties"
}

envoyer() {  # un ordre réservé à l'arbitre, par le même canal que le joueur
  JOUEUR_ARBITRE=1 JOUEUR_DELAI="${2:-600}" bash tools/joueur.sh "$1"
}

demarrer() {
  local partie="$1" echelle="${2:-0}"
  case "$partie" in ""|*[!A-Za-z0-9_-]*) echo "nom de partie : lettres, chiffres, - et _" >&2; exit 2 ;; esac
  vivant && { echo "ÉCHEC : un client joueur tourne déjà (partie $(sed -n 's/^partie=//p' "$PILOTE/partie.txt"))" >&2; exit 1; }
  [ -e "$J/saves/$partie" ] && { echo "ÉCHEC : la partie $partie existe déjà ($J/saves/$partie)" >&2; exit 1; }
  modele
  mkdir -p "$J/saves" "$PILOTE" "$JOURNAUX/$partie" "$J/parties/$partie"
  cp -r "$MODELE" "$J/saves/$partie"
  options "$echelle"
  rm -f "$J/interregne/vue-aerienne.txt"   # un joueur neuf n'a jamais tourné la vue
  rm -f "$PILOTE"/ordre.* "$PILOTE"/reponse.* "$PILOTE/etat.txt"
  printf 'partie=%s\njournal=%s\n' "$partie" "$JOURNAUX/$partie/journal.txt" > "$PILOTE/partie.txt"
  mkdir -p "$(dirname "$FLAG")" && echo "joueur $partie ($NOM_WT)" > "$FLAG"
  ONESHOT_TIMEOUT="${ONESHOT_TIMEOUT:-14400}" nohup bash "$HEAVY" "joueur-$partie" -- ./gradlew runPiloteJoueur -PjoueurMonde="$partie" -PjoueurFenetre="${JOUEUR_FENETRE:-1280x720}" -PjoueurNom="${JOUEUR_NOM:-Joueur}" --console=plain \
    > "$PILOTE/client.log" 2>&1 &
  echo $! > "$PILOTE/client.pid"
  echo "arbitre : client lancé (journal du lancement : $MOD/$PILOTE/client.log), attente de l'entrée en jeu"
  local limite=$(( $(date +%s) + ${JOUEUR_DEMARRAGE:-1800} ))
  until [ -f "$PILOTE/etat.txt" ] && grep -q '^en-jeu' "$PILOTE/etat.txt"; do
    if ! vivant; then echo "ÉCHEC : le client s'est arrêté, voir $PILOTE/client.log" >&2; tail -20 "$PILOTE/client.log" >&2; rm -f "$FLAG"; exit 1; fi
    # Le délai court à partir du vrai lancement, pas pendant la file du verrou (heavy.sh écrit « … » lancé)
    grep -q "» lancé" "$PILOTE/client.log" 2>/dev/null || limite=$(( $(date +%s) + ${JOUEUR_DEMARRAGE:-1800} ))
    [ "$(date +%s)" -ge $limite ] && { echo "ÉCHEC : pas en jeu après ${JOUEUR_DEMARRAGE:-1800} s" >&2; exit 1; }
    sleep 3
  done
  echo "arbitre : partie $partie prête, première capture $(sed -n 's/^en-jeu //p' "$PILOTE/etat.txt" | tr '\\' '/')"
  echo "arbitre : journal $JOURNAUX/$partie/journal.txt"
}

arreter() {
  local partie="$1"
  if vivant && [ -f "$PILOTE/etat.txt" ]; then
    envoyer "__quitter" 300 > /dev/null || echo "arbitre : le jeu n'a pas répondu à la fermeture"
    local limite=$(( $(date +%s) + 180 ))
    while vivant && [ "$(date +%s)" -lt $limite ]; do sleep 2; done
  fi
  if vivant; then
    echo "arbitre : le client ne s'est pas fermé seul, arrêt de ses propres processus"
    for p in $(java_du_client); do taskkill //PID "$p" //T //F > /dev/null 2>&1; done
    kill "$(cat "$PILOTE/client.pid")" 2>/dev/null
    sleep 3
  fi
  rm -f "$PILOTE/etat.txt" "$PILOTE/client.pid" "$FLAG"
  if [ -n "$partie" ] && [ -d "$J/saves/$partie" ]; then
    mkdir -p "$J/archives"
    local cible="$J/archives/${partie}_$(date +%Y%m%d-%H%M%S)"
    mv "$J/saves/$partie" "$cible" && echo "arbitre : monde rangé dans $cible"
  fi
  [ -n "$(java_du_client)" ] && echo "ATTENTION : un java de ce client tourne encore : $(java_du_client)" || echo "arbitre : client arrêté"
}

case "${1:-}" in
  demarrer) shift; demarrer "${1:-}" "${2:-0}" ;;
  reconnecter)
    vivant || { echo "ÉCHEC : aucun client joueur" >&2; exit 1; }
    envoyer "__reconnecter" 900 ;;
  commande)  # commande serveur invisible du joueur (argent, vitesse…) : joueur_arbitre.sh commande "effect give @a speed 60 2"
    shift
    vivant || { echo "ÉCHEC : aucun client joueur" >&2; exit 1; }
    envoyer "__commande $*" 120 ;;
  arreter) shift; arreter "${1:-$(sed -n 's/^partie=//p' "$PILOTE/partie.txt" 2>/dev/null)}" ;;
  etat)
    if vivant; then echo "client vivant, partie $(sed -n 's/^partie=//p' "$PILOTE/partie.txt"), $(cat "$PILOTE/etat.txt" 2>/dev/null || echo 'pas encore en jeu')"; else echo "aucun client joueur"; fi ;;
  *) sed -n '2,20p' "$0"; exit 2 ;;
esac
