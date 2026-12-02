# CitÃ© impÃ©riale â€” plan chiffrÃ© (Ã©tape 4, premier jet)

> **Ã€ toi, Duncan :** dis-moi ce qui ne va pas sur l'image. On ne touche Ã  aucun monde tant que ce plan n'est pas validÃ©.

![Plan chiffrÃ©](img/cite-imperiale-plan.png)

- Plan posÃ© sur ton dessin, pour vÃ©rifier que je n'ai rien inventÃ© : [`img/cite-imperiale-plan-dessin.png`](img/cite-imperiale-plan-dessin.png).
- Liste des bÃ¢timents (les numÃ©ros sont les mÃªmes) : [`cite-imperiale-batiments.md`](cite-imperiale-batiments.md).
- DonnÃ©es : `mod/src/main/resources/interregne/cite_imperiale/plan.json`. Pour regÃ©nÃ©rer les images : `python mod/tools/cite_imperiale/render_plan.py`. L'Ã©tape 5 lira ce mÃªme fichier pour gÃ©nÃ©rer la ville.

## Ã‰chelle

- **1 pixel de ton dessin = 1,2 bloc.** Les formes, les proportions et les positions viennent du dessin.
- Origine des coordonnÃ©es = **centre de la fontaine** ; x vers l'est, z vers le sud (comme dans Minecraft). L'emplacement dans le monde du serveur se choisit plus tard : il suffit de dÃ©caler.

| Mesure | Blocs | En sprint |
|---|---|---|
| Largeur de l'enceinte (rempart ouest â†’ rempart est) | 490 | â‰ˆ 90 s |
| Hauteur de l'enceinte (pointe nord â†’ porte sud) | 450 | â‰ˆ 80 s |
| Porte sud â†’ fontaine | 150 | â‰ˆ 27 s |
| Fontaine â†’ palais | 220 | â‰ˆ 40 s |
| Fontaine â†’ n'importe quelle boutique | 50 Ã  150 | 10 Ã  27 s |
| Largeur du fleuve | 60 Ã  120 | â€” |

## Relief

Rien n'est plat : la ville monte du fleuve jusqu'au palais.

| Niveau | Altitude (Y) |
|---|---|
| Fleuve | 62 |
| Rive sud, champs, faubourgs | 64-68 |
| Porte sud, pÃ©ages | 68-70 |
| Maisons du sud, Ã©curies, stand de tir | 72-76 (rues en pente) |
| Place de la fontaine | 78 |
| Boutiques autour de la place | 79-82 (une Ã  quatre marches de plus) |
| Ã‰glise, hÃ´tel de ville, maisons du nord | 82-84 (paliers) |
| Quartiers vides, zones de production | 82-86 (terrasses plates) |
| Grand escalier | de 78 Ã  100, en paliers sur 95 blocs |
| Palais et sa plateforme | 100 |
| ForÃªt NO, zone rocheuse NE | 74-105 (collines) |

## Ce que j'ai dÃ©cidÃ© en traÃ§ant (Ã  vÃ©rifier)

1. **Ouest et est de la ville** : la grande route en arc coupe chaque cÃ´tÃ© en deux. J'ai mis la **production au nord** de la route (120 Ã— 80, plate) et le **quartier vide des Intendants au sud**. Ton dessin ne dit pas lequel est oÃ¹.
2. **La porte sud** : sur ton dessin, c'est un long bÃ¢timent qui avance au-dessus du fleuve. J'en ai fait une barbacane de 108 blocs, prolongÃ©e par un pont jusqu'Ã  la rive sud.
3. **Les pÃ©ages** sont hors les murs, sur la rive, juste avant les ponts SO et SE, comme sur ton dessin.
4. **Quartier des classes** (17 atelier d'armes, 18 tour du mage) : Ã  l'est de la place, avec l'enchanteur (20) et l'apothicaire (21). **CÃ´tÃ© ouest** : bazar (22), bijouterie (23), forge (14), taverne (15) et casino (24) cÃ´te Ã  cÃ´te.
5. **L'Ã©glise (11)** est au nord-ouest de la place, au pied du grand escalier, sur un palier. Son clocher sera le repÃ¨re le plus haut aprÃ¨s le palais. L'**hÃ´tel de ville (7)** lui fait face, de l'autre cÃ´tÃ© de l'escalier.
6. **Les tours d'angle** ont un rayon de 22 blocs. Sur ton dessin, elles sont encore plus grosses (rayon 44 Ã  l'Ã©chelle) ; je les ai rÃ©duites pour ne pas manger les quartiers.

## CoordonnÃ©es de chaque Ã©lÃ©ment

| # | Élément | Emprise (x, z) | Taille | Sol |
|---|---|---|---|---|
| 1 | Palais impérial | x -50…50, z -250…-190 | 100 × 60 | Y100 |
| 2 | Grand escalier | x -15…15, z -130…-35 | 30 × 95 | Y89 |
| 6 | Place de la fontaine | centre (0, 0) | Ø 70 | Y78 |
| 7 | Parcelle hôtel de ville | x 22…72, z -85…-40 | 50 × 45 | Y82 |
| 8 | Banque impériale | x 45…75, z -35…-10 | 30 × 25 | Y79 |
| 9 | Hôtel des Ventes | x 45…80, z 8…38 | 35 × 30 | Y79 |
| 10 | Étals du marché | autour de la place | anneau | Y78 |
| 11 | Église et clocher (portails) | x -75…-22, z -85…-40 | 53 × 45 | Y84 |
| 13 | Écuries | x -150…-105, z 40…70 | 45 × 30 | Y74 |
| 14 | Forge | x -125…-100, z 10…30 | 25 × 20 | Y80 |
| 15 | Taverne-auberge | x -75…-45, z -35…-10 | 30 × 25 | Y79 |
| 16 | Tableau des groupes | x -55…-45, z -39…-36 | 10 × 3 | Y84 |
| 17 | Atelier d'armes | x 95…125, z 10…35 | 30 × 25 | Y82 |
| 18 | Tour du mage | centre (147, 22) | Ø 20 | Y82 |
| 20 | Enchanteur | x 95…115, z -27…-7 | 20 × 20 | Y81 |
| 21 | Apothicaire | x 118…136, z -25…-7 | 18 × 18 | Y81 |
| 22 | Bazar | x -120…-95, z -27…-7 | 25 × 20 | Y81 |
| 23 | Bijouterie | x -138…-123, z -22…-7 | 15 × 15 | Y81 |
| 24 | Casino | x -80…-45, z 8…38 | 35 × 30 | Y79 |
| 25 | Stand de tir à l'arc | x 105…150, z 45…65 | 45 × 20 | Y74 |
| 26 | Zone de production NO | x -235…-115, z -140…-60 | 120 × 80 | Y86 |
| 27 | Zone de production NE | x 115…235, z -140…-60 | 120 × 80 | Y86 |
| 28 | Quartier vide ouest (Intendants) | x -235…-120, z -45…62 | polygone | Y82 |
| 28 | Quartier vide est (Intendants) | x 120…235, z -45…62 | polygone | Y82 |
| 29 | Maisons à colombages (SO) | x -95…-10, z 40…145 | polygone | Y74 |
| 29 | Maisons à colombages (SE) | x 10…95, z 40…145 | polygone | Y74 |
| 29 | Maisons à colombages (nord) | x -70…-20, z -128…-90 | polygone | Y84 |
| 29 | Maisons à colombages (nord) | x 20…70, z -128…-90 | polygone | Y84 |
| 30 | Parcelle maisons colonie A | x -75…-50, z 45…70 | 25 × 25 | Y76 |
| 30 | Parcelle maisons colonie B | x 50…75, z 45…70 | 25 × 25 | Y76 |
| 30 | Parcelle maisons colonie C | x -75…-50, z 85…110 | 25 × 25 | Y72 |
| 30 | Parcelle maisons colonie D | x 50…75, z 85…110 | 25 × 25 | Y72 |
| 31 | Porte principale et barbacane-pont | x -20…20, z 138…246 | 40 × 108 | Y70 |
| 31 | Pont de la porte | x -8…8, z 246…330 | 16 × 84 | Y66 |
| 32 | Péage SO | x -150…-135, z 118…130 | 15 × 12 | Y68 |
| 32 | Péage SE | x 135…150, z 118…130 | 15 × 12 | Y68 |
| 35 | Faubourg sud-ouest | x -110…-30, z 350…405 | 80 × 55 | Y66 |
| 35 | Faubourg sud-est | x 30…110, z 350…405 | 80 × 55 | Y66 |
| 36 | Parcelles de la forêt | x -395…-285, z -135…-25 | 110 × 110 | Y74 |
| 37 | Parcelle de la mine | x 330…375, z -300…-255 | 45 × 45 | Y98 |
| 38 | Moulin du fleuve | x 195…230, z 250…285 | 35 × 35 | Y64 |
| 39 | Hameau ouest | x -470…-410, z -95…-25 | 60 × 70 | Y72 |
| 39 | Hameau est | x 390…445, z -110…-50 | 55 × 60 | Y74 |

## GÃ©nÃ©ration en jeu (Ã©tape 5)

Commande (op) : `/interregne cite generer <terrain|remparts|tout> <x> <y> <z> [sync]`
- `x z` : oÃ¹ poser la fontaine ; `y` : niveau du fleuve dans ce monde (Y62 dans le plan). Marche dans n'importe quel monde, superflat compris.
- Zone touchÃ©e : 1 081 Ã— 911 blocs autour de la fontaine. Sur les 64 derniers blocs, le relief rejoint en pente le sol du monde existant.
- Sans `sync`, la gÃ©nÃ©ration avance par petits lots Ã  chaque tick et le serveur continue de tourner. Avec `sync`, tout est fait d'un coup : c'est ce que font les captures de test.
- DurÃ©e mesurÃ©e : environ 7 min 30 la premiÃ¨re fois (Minecraft crÃ©e environ 3 600 chunks), environ 40 s pour rÃ©gÃ©nÃ©rer au mÃªme endroit.
- `/interregne cite annuler` arrÃªte une gÃ©nÃ©ration en cours.

Couches faites : **terrain** (relief, terrasses avec murs de soutÃ¨nement, fleuve, champs irriguÃ©s, forÃªt, zone rocheuse) et **remparts** (enceinte crÃ©nelÃ©e, 4 tours, murs intÃ©rieurs, passages voÃ»tÃ©s lÃ  oÃ¹ passent les routes). Ã€ venir : rues et canaux, bÃ¢timents, dÃ©cor.

VÃ©rification hors du jeu : `./gradlew test --tests "fr.kodistan.interregne.cite.*"` contrÃ´le le relief et les portes, et dessine `mod/build/cite-preview.png`.
