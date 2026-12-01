# Écran titre sobre : panorama « crépuscule » + logo fixe

Remplace l'animation du coffre qui s'ouvre (`art/menu-titre/`, conservée : les sources servent encore, par exemple pour les donjons).

- **Fond** : panorama cubique FancyMenu (`config/fancymenu/panoramas/crepuscule/`). Un lac au crépuscule, des crêtes dans la brume, un château minuscule au loin, quelques étoiles et une lune. FancyMenu fait tourner le cube très lentement (`speed = 0.5` dans `properties.txt`, soit environ 0,75 degré par seconde : un tour en huit minutes). Pas de vidéo, donc pas de Watermedia ; ~3,9 Mo au total au lieu de 40 Mo.
- **Logo** : `assets/kodistan/logo.png`, image fixe posée par le layout `kodistan_title.txt` (élément `kodistan_logo`, ancré en haut au centre, 220 x 116).

## Régénérer le fond (depuis ce dossier)
```
python generer_panorama.py                     # écrit les 6 faces dans mod/env/... et launcher/pack/...
python generer_panorama.py --apercu apercu.png # + une vue à plat pour juger l'ensemble
```
Tout est calculé (numpy + Pillow), reproductible, sans téléchargement. Les couleurs, l'heure du jour, la position du soleil, des crêtes et du château se règlent en tête de `generer_panorama.py`.
`properties.txt` (vitesse, champ de vision, inclinaison) se règle à la main dans les deux dossiers `panoramas/crepuscule/`.

## Régénérer le logo
Le logo est dessiné par `../menu-titre/rendu.html` (polices Cinzel, chargées depuis Google Fonts : il faut du réseau).
1. Dans `../menu-titre` : `python recevoir.py` et `python -m http.server 8094 --bind 127.0.0.1` (deux terminaux).
2. Chrome sans fenêtre sur `http://127.0.0.1:8094/rendu.html?logo=1` : écrit `frames/logo/0000.png` (fond transparent).
3. Ici : `python recadrer_logo.py` (recadre, réduit à 1000 px de large, copie dans `mod/env/` et `launcher/pack/`).

Après toute modification : `launcher/scripts/refresh-index.ps1`, client relancé (FancyMenu ne relit les layouts qu'au démarrage).
