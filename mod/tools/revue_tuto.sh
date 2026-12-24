#!/usr/bin/env bash
# Revue du tuto : une partie de joueur_arbitre.sh sur une copie du monde publié, qu'on peut suspendre et reprendre
# (le client Minecraft est partagé entre les sessions). Git Bash, depuis mod/.
#
#   bash tools/revue_tuto.sh demarrer <partie> [<archive>]   monde publié neuf, ou suite d'un monde rangé (run/joueur/archives/…)
#   bash tools/revue_tuto.sh arreter                          enregistre, ferme le client, range le monde
#
# JOUEUR_SOURCE = dossier de Couronne_vacante publié (défaut : run/client/saves/Couronne_vacante).
set -u
cd "$(dirname "$0")/.." || exit 1
export JOUEUR_JOURNAUX="${JOUEUR_JOURNAUX:-$(pwd)/run/joueur/journaux}"
export JOUEUR_SOURCE="${JOUEUR_SOURCE:-run/client/saves/Couronne_vacante}"
mkdir -p "$JOUEUR_JOURNAUX"
case "${1:-}" in
  demarrer)
    partie="${2:?nom de partie}"
    if [ -n "${3:-}" ]; then
      # Un modèle au nom de l'archive, pour que l'arbitre le copie tel quel, données du joueur comprises
      nom="suite_$(basename "$3")"
      mkdir -p run/joueur/modeles
      [ -d "run/joueur/modeles/$nom" ] || cp -r "$3" "run/joueur/modeles/$nom"
      rm -f "run/joueur/modeles/$nom/session.lock"
      export JOUEUR_MONDE="$nom"
      # Le jeu retient le style par dossier de monde : la suite porte un autre nom, le choix la suit (sinon redemandé, G4)
      avant="$(basename "$3" | sed -E 's/_[0-9]{8}-[0-9]{6}$//')"
      styles=run/joueur/interregne-styles.txt
      style="$(sed -n "s/^solo:$avant=//p" "$styles" 2>/dev/null | tail -1 | tr -d '\r')"
      [ -n "$style" ] && ! grep -q "^solo:$partie=" "$styles" && echo "solo:$partie=$style" >> "$styles"
    else
      export JOUEUR_MONDE=Couronne_vacante
    fi
    bash tools/joueur_arbitre.sh demarrer "$partie" 0 ;;
  arreter) bash tools/joueur_arbitre.sh arreter ;;
  *) sed -n '2,9p' "$0"; exit 2 ;;
esac
