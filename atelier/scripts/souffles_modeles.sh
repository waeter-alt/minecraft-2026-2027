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

# Les iles (sources : atelier/scripts/souffles_blocs.py)
for m in pierre_blonde enduit_ciel carreaux_bassin dalle_lumineuse plafond_lames coeur_bleu; do
    "$PY" "$E" "$S/$m.bbmodel" $O --cube
done
"$PY" "$E" "$S/nuage.bbmodel" $O --cube --translucide
"$PY" "$E" "$S/margelle_blanche.bbmodel" $O --dalle
for m in colonne_blonde arc_blond_gauche arc_blond_droite garde_corps_poteau; do
    "$PY" "$E" "$S/$m.bbmodel" $O
done
"$PY" "$E" "$S/garde_corps_pan.bbmodel" $O --translucide
"$PY" "$E" "$S/garde_corps_objet.bbmodel" $O --translucide
for c in mauve rose_bleu pastel flamboyant; do
    "$PY" "$E" "$S/parterre_${c}_a.bbmodel" $O --plante
    "$PY" "$E" "$S/parterre_${c}_b.bbmodel" $O --plante
done
for m in cerisier_grappe lierre_rideau racines_pendantes; do
    "$PY" "$E" "$S/$m.bbmodel" $O --plante
done
# Le nid de brindilles (4.15.0) : ses branches debordent du cube, l'objet en main prend la version reduite
"$PY" "$E" "$S/nid_brindilles_a.bbmodel" $O --objet
"$PY" "$E" "$S/nid_brindilles_b.bbmodel" $O
"$PY" "$E" "$S/manche_a_air_molle.bbmodel" $O
"$PY" "$E" "$S/manche_a_air_demi.bbmodel" $O --objet
"$PY" "$E" "$S/manche_a_air_tendue.bbmodel" $O
"$PY" "$E" "$S/levier_girouette_gauche.bbmodel" $O --objet
"$PY" "$E" "$S/levier_girouette_droite.bbmodel" $O

# Les mecanismes du pied de la Tour (--objet : ceux qui debordent de leur bloc)
for m in roue_aubes_arret soufflet_gonfle tuyau_orgue_muet; do
    "$PY" "$E" "$S/$m.bbmodel" $O --objet
done
for m in roue_aubes_a roue_aubes_b soufflet_comprime tuyau_orgue_sonne bouton_carillon_repos bouton_carillon_enfonce bouton_carillon_rappel; do
    "$PY" "$E" "$S/$m.bbmodel" $O
done

# Les mecanismes de la version 2
for m in anneau_traction_repos deflecteur rotor_vent; do
    "$PY" "$E" "$S/$m.bbmodel" $O --objet
done
# le moulinet (4.33.0) : le baton seul pour le bloc, l'helice a part (RotorVentRendu), le moulinet entier pour l'objet
for m in anneau_traction_tire rotor_vent_arret rotor_vent_marche rotor_vent_helice; do
    "$PY" "$E" "$S/$m.bbmodel" $O
done

# Le coffre (4.37.0) : un modele anime, dessine par CoffreSoufflesRendu ; on regenere ses classes Java (texture : retouchee dans Blockbench,
# a reexporter a la main vers textures/entity/coffre_souffles.png)
"$PY" atelier/scripts/bbmodel_vers_java.py "$S/coffre_souffles.bbmodel" atelier/donjon/arene/src/main/java/fr/atelier/grappin --nom CoffreSouffles
