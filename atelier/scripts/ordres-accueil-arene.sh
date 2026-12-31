#!/usr/bin/env bash
# Ordres PlayDriver qui photographient l'accueil de l'arene (client/arena/accueil), chaque plan fige a un instant.
#   bash atelier/scripts/ordres-accueil-arene.sh [arene...] > ordres.txt      (sans argument : les 7)
#   TAILLES="1280x720@3 1920x1080@2" ...                                      (defaut : 1280x720@3)
# Puis, depuis mod/, sous heavy.sh : ORDRES=<ordres.txt> [SOLAS=1] bash ../atelier/scripts/pilote-arene.sh
# Images : <arene>-<plan>-<centiemes>-<taille>.png, et <arene>-guichet-<taille>.png pour la fleche et la bulle.
set -eu
ARENES=("$@"); [ $# -gt 0 ] || ARENES=(feu croissant jungle piege portes tenebres abysses)
IMAGES="1:500 2:180 2:330 3:120 3:400 3:610 4:120 4:240 5:200 6:40 6:130"
echo "say /execute in minecraft:overworld run tp @s 0.5 200 0.5"
echo "say /gamemode creative"
echo "wait 2000"
for a in "${ARENES[@]}"; do
  echo "say /essai arene $a"
  echo "waitchat 6000 à l'abri"
  echo "wait 9000"
  for t in ${TAILLES:-1280x720@3}; do
    d="${t%@*}"
    echo "taille ${d%x*} ${d#*x} ${t#*@}"
    for i in $IMAGES; do
      echo "say /arene dev accueil ${i%:*} ${i#*:}"
      echo "wait 3000"
      echo "shot $a-${i%:*}-${i#*:}-${t/@/-}"
    done
    echo "key 256"
    echo "wait 700"
    echo "shot $a-guichet-${t/@/-}"
  done
  echo "say /arene quitter"
  echo "wait 4000"
done
echo "quit"
