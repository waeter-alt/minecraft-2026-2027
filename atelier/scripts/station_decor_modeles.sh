#!/usr/bin/env bash
# [claude-build] Exporte les .bbmodel du decor de la Station en modeles de bloc JSON (a relancer apres une retouche dans Blockbench).
# Usage, depuis la racine du depot : bash atelier/scripts/station_decor_modeles.sh [python]
set -e
PY="${1:-python}"
S=atelier/modeles/station
E=atelier/scripts/bbmodel_vers_bloc.py
"$PY" "$E" "$S/pompe_station.bbmodel" --a-part volant_ --variantes voyant_eteint:arret=voyant_eteint,marche=voyant_allume --objet
"$PY" "$E" "$S/chaudiere.bbmodel" --variantes foyer_eteint:eteinte=foyer_eteint,allumee=feu_allume --objet
"$PY" "$E" "$S/cadran.bbmodel"
# le Vestiaire (atelier/scripts/vestiaire_3d.py)
"$PY" "$E" "$S/douche.bbmodel" --objet
"$PY" "$E" "$S/lavabo.bbmodel"
"$PY" "$E" "$S/banc.bbmodel" --a-part pied_g_ --a-part pied_d_ --objet
# les portes et barrages (atelier/scripts/station_portes_3d.py)
"$PY" "$E" "$S/vanne_station.bbmodel" --objet
"$PY" "$E" "$S/vanne_station_poteau.bbmodel"
"$PY" "$E" "$S/vanne_station_bras.bbmodel"
"$PY" "$E" "$S/echelle_station.bbmodel" --objet
"$PY" "$E" "$S/planche_station.bbmodel" --objet
"$PY" "$E" "$S/plaque_station.bbmodel" --objet
"$PY" "$E" "$S/plaque_station_enfoncee.bbmodel"
