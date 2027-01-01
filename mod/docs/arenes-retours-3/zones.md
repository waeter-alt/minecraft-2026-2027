# Zones à capturer très visibles (critère 5)

## Ce qu'on voit

| Élément | Détail |
|---|---|
| Sol | teinté à la couleur de l'état, suit le relief (marches, table de la Forge), découpé en cercle |
| Liseré | anneau vif au sol, au rayon exact compté par le serveur |
| Paroi | anneau de lumière translucide de 4,5 blocs, dense au pied, léger vers le haut, liseré au sommet |
| Progression | le pied de la paroi et un arc au sol se remplissent, depuis le nord, dans le sens horaire |
| Colonne | au centre, coupée au premier plafond (`PedestalBeam`, 48 blocs au plus) |
| Vu de dedans | ni paroi ni colonne, rien que l'anneau et un remplissage léger au sol (lot 2, maquette de l'écran de match : la paroi et le voile d'écran mettaient tout le combat à la couleur du cercle) ; tout revient en fondu sur 0,75 bloc en sortant (`ZoneStyle.outside`) |

Couleurs : libre = or, à moi = vert, à l'ennemi = rouge, contestée = orange clignotant. Une colline qui n'a pas encore
ouvert à sa nouvelle place est pâle, sans colonne. La porte et la relique ne sont pas des zones.

## Code

- `client/arena/ZoneStyle` : état, couleur, clignotement, remplissage, relief (sans Minecraft, testé par `ZoneStyleTest`).
- `client/arena/ZoneRenderer` : rendu dans le monde, avec le rayon de balise translucide de Minecraft et une texture
  blanche à nous (`textures/misc/zone_white.png`), pour qu'Iris le traite comme une balise. Relief relu chaque seconde
  (la lave du Feu bouge).
- Le voile d'écran (`ZoneTintHud`) a été retiré.
- `ArenaObjectives` (serveur) envoie `rayon` et `hauteur` ; rien n'y a été changé par cette tâche.

## Preuves

- UiShot `screen=arene-zone` : `arene-zone` (dedans, à moi, en cours), `-ennemi`, `-conteste`, `-loin` (libre, à
  16 blocs).
- RouteShot : `ARENES=feu POSES_FICHIER=tools/captures-arenes/retours3-zones-feu.txt SOLAS=1 bash ../atelier/scripts/controle-routeshot.sh`.
- Vraie capture : `SOLAS=1 bash ../atelier/scripts/pilote-arene.sh`, entrer par `/essai arene feu`, se téléporter sur
  la Forge ; `press toggleShaders` bascule le shader (utile dans les deux sens : `syncEnvAuto` peut remettre
  `enableShaders=false` après que le script l'a activé, vérifier le journal).
