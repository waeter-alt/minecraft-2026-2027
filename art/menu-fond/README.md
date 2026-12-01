# Écran titre sobre : panorama « crépuscule » + logo fixe

Remplace l'animation du coffre qui s'ouvre (`art/menu-titre/`, conservée : les sources servent encore, par exemple pour les donjons).

- **Fond** : panorama cubique FancyMenu (`config/fancymenu/panoramas/crepuscule/`). Un lac au crépuscule, des crêtes dans la brume, un château minuscule au loin, quelques étoiles et une lune. FancyMenu fait tourner le cube très lentement (`speed = 0.5` dans `properties.txt`, soit environ 0,75 degré par seconde : un tour en huit minutes). Pas de vidéo, donc pas de Watermedia ; ~3,9 Mo au total au lieu de 40 Mo.
- **Titre animé** : le logo « Surcharge arcanique » reste animé, sans le coffre. Trois images de même taille et au même endroit, empilées par le layout `kodistan_title.txt` (éléments `kodistan_titre_fond`, `_fixe`, `_avant`, ancrés au centre au-dessus des boutons, 212 x 110) :
  - `assets/kodistan/titre_fond.afma` : les grands cercles de runes qui tournent, derrière les lettres ;
  - `assets/kodistan/titre_fixe.png` : les lettres KODISTAN et « LA COURONNE VACANTE » ;
  - `assets/kodistan/titre_avant.afma` : le O-couronne (cercles, runes, triangles) avec ses petites couronnes qui orbitent, l'épée qui balance et ses éclairs.
  Les deux `.afma` (format d'animation de FancyMenu, natif, transparence comprise) bouclent sur 8 s ; ~5,5 Mo pour les trois, au lieu des 40 Mo du coffre plein écran. Pourquoi trois images : le halo des lettres et des cercles est du dégradé, très coûteux à encoder image par image ; en séparant ce qui bouge (peu de traits fins) de ce qui reste fixe, le poids est divisé par quatre. Ce qui n'a pas été repris de l'ancienne animation : l'écriture du logo à l'ouverture (intro, `--avec-intro` de `preparer_titre.py` la réintroduit pour ~3 Mo de plus), le bref tremblement coloré des lettres, les étincelles du coffre.

## Régénérer le fond (depuis ce dossier)
```
python generer_panorama.py                     # écrit les 6 faces dans mod/env/... et launcher/pack/...
python generer_panorama.py --apercu apercu.png # + une vue à plat pour juger l'ensemble
```
Tout est calculé (numpy + Pillow), reproductible, sans téléchargement. Les couleurs, l'heure du jour, la position du soleil, des crêtes et du château se règlent en tête de `generer_panorama.py`.
`properties.txt` (vitesse, champ de vision, inclinaison) se règle à la main dans les deux dossiers `panoramas/crepuscule/`.

## Régénérer le titre animé
Le titre est dessiné par `../menu-titre/rendu.html` (les mêmes fonctions que l'ancienne animation, mode `?titre=1` ; polices Cinzel chargées depuis Google Fonts : il faut du réseau).
1. `bash rendre-titre.sh` (Git Bash, depuis ce dossier) : lance Chrome sans fenêtre et range les images transparentes dans `../menu-titre/frames/titre-*` (ignoré par git, ~1 min).
2. `python preparer_titre.py` : recadre et réduit les images, encode les deux `.afma` avec l'encodeur de FancyMenu (jars dans `mod/run/client/mods`, donc `./gradlew syncEnv` d'abord ; ~1 min) et copie les trois fichiers dans `mod/env/` et `launcher/pack/`. Réglages : `--largeur-fond`, `--largeur-avant`, `--largeur`, `--pas-fond`, `--pas-avant` (une image sur N), `--avec-intro`.

Après toute modification : `launcher/scripts/refresh-index.ps1`, client relancé (FancyMenu ne relit les layouts qu'au démarrage).
