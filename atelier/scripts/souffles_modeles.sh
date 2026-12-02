#!/usr/bin/env bash
# [claude-build] Exporte les .bbmodel de la Tour des Souffles (atelier/modeles/souffles) en modeles de bloc JSON et en textures
# (a relancer apres une retouche dans Blockbench). Usage, depuis la racine du depot : bash atelier/scripts/souffles_modeles.sh [python]
set -e
PY="${1:-python}"
S=atelier/modeles/souffles
E=atelier/scripts/bbmodel_vers_bloc.py
O="--dossier souffles --textures"
for sens in ascendante droite gauche; do
    "$PY" "$E" "$S/bouche_${sens}_eteinte.bbmodel" $O --objet
    "$PY" "$E" "$S/bouche_${sens}_active.bbmodel" $O
done
"$PY" "$E" "$S/bouche_descendante_eteinte.bbmodel" $O --objet --dessous
"$PY" "$E" "$S/bouche_descendante_active.bbmodel" $O
