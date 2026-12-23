#!/usr/bin/env bash
# Commande du joueur : un geste (ou plusieurs enchaînés) sur le jeu ouvert, puis une capture d'écran.
#
#   bash mod/tools/joueur.sh aide                 la liste des gestes
#   bash mod/tools/joueur.sh clic 640 360         un geste
#   bash mod/tools/joueur.sh "clic 640 360" "attendre 0.3" "clic 700 360"     plusieurs gestes d'affilée
#   bash mod/tools/joueur.sh "touche E ; clic 400 300"                        idem, séparés par « ; »
#
# Affiche seulement le chemin de la capture et « fait ». Le jeu est figé entre deux appels.
# Outil de l'arbitre : client lancé par tools/joueur_arbitre.sh, code client/dev/JoueurDirect.java,
# doc docs/outils-de-test.md (« Jouer en direct »).
set -u
cd "$(dirname "$0")/.." || exit 1
PILOTE=run/joueur/pilote

aide() {
cat <<'AIDE'
Tu joues à Minecraft sur ce PC. Chaque commande fait un geste avec la souris ou le clavier,
puis te donne une capture de l'écran (une image de 1280 × 720 pixels) : regarde-la avant le geste suivant.
Le jeu est en pause pendant que tu réfléchis, et il tourne pendant ton geste et environ 1 seconde après.

Les positions X Y sont des pixels de la capture : X de 0 (gauche) à 1279, Y de 0 (haut) à 719.
Quand un menu est ouvert, tu vois le pointeur de la souris sur la capture (une flèche blanche).
Sans menu ouvert, la souris tourne la tête du personnage : la petite croix au centre montre ce que tu vises.

Gestes :
  voir                        reprendre une capture, sans rien faire
  clic X Y                    clic gauche au point X Y (sans menu ouvert : tourne la tête vers ce point, puis clique)
  clic                        clic gauche là où tu es (sans menu : sur ce que vise la croix, par exemple pour frapper)
  clicdroit X Y / clicdroit   pareil avec le bouton droit (sans menu : utiliser l'objet en main, ouvrir, poser)
  clic X Y maj                clic en tenant Maj (aussi : ctrl, alt)
  double X Y                  double-clic
  survol X Y                  amener le pointeur au point X Y sans cliquer (sans menu : tourne la tête vers ce point)
  molette haut 3 / molette bas 1        tourner la molette de la souris là où est le pointeur
  molette X Y bas 2           amener le pointeur en X Y puis tourner la molette
  glisser X1 Y1 X2 Y2         appuyer en X1 Y1, glisser jusqu'à X2 Y2, relâcher (ajoute « droit » pour le bouton droit)
  glisser X1 Y1 X2 Y2 maj     pareil en tenant Maj du début à la fin (aussi : ctrl, alt)
  glisser X1 Y1 X2 Y2 en 3    pareil, en glissant pendant 3 secondes (0.5 sinon)
  glisser … en 3 images 6     pareil, avec 6 images prises pendant le geste (chemins affichés en plus)
  maintenir 3                 garder le bouton gauche appuyé 3 secondes (par exemple pour casser un bloc)
  maintenir droit 2           pareil avec le bouton droit
  viser X Y                   tourner la tête pour mettre ce point de l'image sous la croix
  regarder DX DY              tourner la tête de DX degrés vers la droite et DY vers le bas (négatif : gauche, haut)
  regarder 10% 0              pareil, en part du champ de vision (100 % = toute la largeur de l'écran)
  touche E                    appuyer une fois sur une touche
  touche Z pendant 2          garder une touche appuyée 2 secondes
  touche Z ESPACE pendant 1   plusieurs touches en même temps (ici : avancer en sautant)
  touche MAJ+E                touches combinées
  ecrire bonjour à tous       taper un texte au clavier
  attendre 3                  laisser le jeu tourner 3 secondes sans rien toucher

Le clavier est un clavier français (AZERTY). Noms des touches : les lettres et chiffres tels qu'écrits
sur le clavier, ECHAP, ESPACE, ENTREE, TAB, RETOUR (effacer), SUPPR, MAJ, CTRL, ALT,
HAUT, BAS, GAUCHE, DROITE (flèches), F1 à F10, F12.
Les durées sont en secondes (0.5 permis).
Comme dans Minecraft, F5 change de vue (par-dessus l'épaule, de face, par les yeux) ; par les yeux, viser est le plus précis.

Plusieurs gestes en une fois, entre guillemets, s'enchaînent sans pause (une seule capture à la fin) :
  joueur.sh "clic 300 200" "attendre 0.5" "clic 340 200"
AIDE
}

if [ $# -eq 0 ] || [ "$1" = aide ] || [ "$1" = help ] || [ "$1" = -h ] || [ "$1" = --help ]; then
  aide
  exit 0
fi

# Les gestes : un par argument s'il y en a plusieurs avec des espaces, sinon la ligne entière ; « ; » sépare aussi
ORDRES=()
multi=0
if [ $# -gt 1 ]; then
  for a in "$@"; do case "$a" in *" "*) multi=1 ;; esac; done
fi
if [ $multi = 1 ]; then
  for a in "$@"; do
    IFS=';' read -ra parts <<< "$a"
    for p in "${parts[@]}"; do p="${p#"${p%%[![:space:]]*}"}"; p="${p%"${p##*[![:space:]]}"}"; [ -n "$p" ] && ORDRES+=("$p"); done
  done
else
  IFS=';' read -ra parts <<< "$*"
  for p in "${parts[@]}"; do p="${p#"${p%%[![:space:]]*}"}"; p="${p%"${p##*[![:space:]]}"}"; [ -n "$p" ] && ORDRES+=("$p"); done
fi
for o in "${ORDRES[@]}"; do
  case "$o" in __*) [ "${JOUEUR_ARBITRE:-0}" = 1 ] || { echo "geste inconnu (voir : joueur.sh aide)"; exit 2; } ;; esac
done

if [ ! -f "$PILOTE/etat.txt" ] || ! grep -q '^en-jeu' "$PILOTE/etat.txt"; then
  echo "le jeu n'est pas ouvert"
  exit 1
fi

ID=$(( ($(date +%s) % 1000000) * 100 + RANDOM % 100 ))
rm -f "$PILOTE/reponse.txt"
{ echo "id=$ID"; printf '%s\n' "${ORDRES[@]}"; } > "$PILOTE/ordre.tmp"
mv -f "$PILOTE/ordre.tmp" "$PILOTE/ordre.txt"

LIMITE=$(( $(date +%s) + ${JOUEUR_DELAI:-400} ))
while :; do
  if [ -f "$PILOTE/reponse.txt" ] && grep -q "^id=$ID\$" "$PILOTE/reponse.txt" 2>/dev/null; then
    break
  fi
  if [ "$(date +%s)" -ge "$LIMITE" ]; then
    echo "le jeu ne répond pas"
    exit 1
  fi
  sleep 0.2
done

CAPTURE=$(sed -n 's/^capture=//p' "$PILOTE/reponse.txt" | tr '\\' '/' | tr -d '\r')
ETAT=$(sed -n 's/^etat=//p' "$PILOTE/reponse.txt" | tr -d '\r')
case "$ETAT" in
  fait)
    if [ -n "$CAPTURE" ]; then
      for i in "${CAPTURE%.png}"-*.png; do [ -f "$i" ] && echo "$i"; done
      echo "$CAPTURE"
    fi
    echo "fait"
    ;;
  incompris*)
    echo "ordre non compris : ${ETAT#incompris }"
    exit 2
    ;;
  *)
    echo "$ETAT"
    exit 1
    ;;
esac
