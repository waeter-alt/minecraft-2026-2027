# Cité impériale — plan chiffré (étape 4, révisé le 2026-12-02)

> **À toi, Duncan :** dis-moi ce qui ne va pas sur l'image. On ne touche à aucun monde tant que ce plan n'est pas validé.

![Plan chiffré](img/cite-imperiale-plan.png)

- Plan posé sur ton dessin, pour vérifier que je n'ai rien inventé : [`img/cite-imperiale-plan-dessin.png`](img/cite-imperiale-plan-dessin.png).
- Liste des bâtiments (les numéros sont les mêmes) : [`cite-imperiale-batiments.md`](cite-imperiale-batiments.md).
- Données : `mod/src/main/resources/interregne/cite_imperiale/plan.json`. Pour regénérer les images : `python mod/tools/cite_imperiale/render_plan.py`. L'étape 5 lira ce même fichier pour générer la ville.

## Échelle

- **1 pixel de ton dessin = 1,2 bloc.** Les formes, les proportions et les positions viennent du dessin.
- Origine des coordonnées = **centre de la fontaine** ; x vers l'est, z vers le sud (comme dans Minecraft). L'emplacement dans le monde du serveur se choisit plus tard : il suffit de décaler.

| Mesure | Blocs | En sprint |
|---|---|---|
| Largeur de l'enceinte (rempart ouest → rempart est) | 490 | ≈ 90 s |
| Hauteur de l'enceinte (pointe nord → porte sud) | 450 | ≈ 80 s |
| Porte sud → fontaine | 150 | ≈ 27 s |
| Fontaine → palais | 220 | ≈ 40 s |
| Fontaine → n'importe quelle boutique | 50 à 150 | 10 à 27 s |
| Largeur du fleuve | 60 à 120 | — |

## Relief

Rien n'est plat : la ville monte du fleuve jusqu'au palais.

| Niveau | Altitude (Y) |
|---|---|
| Fleuve | 62 |
| Rive sud, champs, faubourgs | 64-68 |
| Porte sud, péages | 68-70 |
| Maisons du sud, écuries, stand de tir | 72-76 (rues en pente) |
| Place du Croissant et fontaine | 78 |
| Boutiques autour de la place | 79-82 (une à quatre marches de plus) |
| Église, hôtel de ville (dans le creux du croissant) | 84-86 (paliers) |
| Quartiers résidentiels ouest et est (tes huttes) | 78 / 82 / 86 (trois terrasses plates) |
| Grand escalier | de 78 à 100, en paliers sur 106 blocs |
| Palais et sa plateforme | 100 |
| Forêt NO, zone rocheuse NE | 74-105 (collines) |

## Ce que j'ai décidé en traçant (à vérifier)

1. **Ouest et est de la ville** (révisé le 2026-12-02 à ta demande) : ce sont tes **deux quartiers résidentiels MineColonies**, d'environ 35 000 blocs² chacun. La muraille en V a été ramenée vers le centre pour les agrandir. Chaque quartier est en trois terrasses plates (Y86 au nord, Y82, Y78 au sud) ; la rue qui le traverse reste sur la terrasse Y82. Je n'y pose rien.
2. **La porte sud** : sur ton dessin, c'est un long bâtiment qui avance au-dessus du fleuve. J'en ai fait une barbacane de 108 blocs, prolongée par un pont jusqu'à la rive sud.
3. **Les péages** sont hors les murs, sur la rive, juste avant les ponts SO et SE, comme sur ton dessin.
4. **Quartier des classes** (17 atelier d'armes, 18 tour du mage) : au sud-est de la place, avec l'enchanteur (20) et l'apothicaire (21), le long de la rue diagonale SE. **Côté sud-ouest** : bazar (22), bijouterie (23), forge (14), taverne (15) et casino (24), le long de la rue diagonale SO. Banque (8) et Hôtel des Ventes (9) bordent la fontaine côté est, taverne et casino côté ouest.
5. **La place du Croissant (6, 10)** (2026-12-02) : un marché en sourire de 162 × 35 sous le grand escalier, la fontaine au creux, les étals sur le bord extérieur et un canal sur le bord intérieur. Ses deux pointes se prolongent en rues qui traversent la muraille en V, puis les quartiers résidentiels, jusqu'aux portes ouest et est. **L'église (11)** et **l'hôtel de ville (7)** sont dans le creux du sourire, de part et d'autre de l'escalier.
6. **Les tours d'angle** ont un rayon de 22 blocs. Sur ton dessin, elles sont encore plus grosses (rayon 44 à l'échelle) ; je les ai réduites pour ne pas manger les quartiers.

## Coordonnées de chaque élément

| # | Élément | Emprise (x, z) | Taille | Sol |
|---|---|---|---|---|
| 1 | Palais impérial | x -50…50, z -250…-190 | 100 × 60 | Y100 |
| 1 | Plateforme du palais | x -205…205, z -280…-130 | polygone | Y100 |
| 2 | Grand escalier | x -15…15, z -130…-24 | 30 × 106 | Y89 |
| 6 | Place du Croissant (marché) | arc de centre (0, -140), rayons 115…150, de 55° à 125° | 162 × 35 (en arc) | Y78 |
| 6 | Place de la fontaine | centre (0, 0) | Ø 60 | Y78 |
| 7 | Parcelle hôtel de ville | x 17…50, z -92…-52 | 33 × 40 | Y84 |
| 8 | Banque impériale | x 65…92, z 0…25 | 27 × 25 | Y79 |
| 9 | Hôtel des Ventes | x 28…61, z 12…42 | 33 × 30 | Y79 |
| 10 | Étals du marché | arc de centre (0, -140), rayons 144…149, de 60° à 120° | 153 × 5 (en arc) | Y78 |
| 11 | Église et clocher (portails) | x -46…-19, z -100…-57 | 28 × 44 | Y84 (était 86 : à 86 le parvis tombait de 5 blocs en 3 rangs, il faut 1 bloc par marche ; même niveau que l'hôtel de ville), entrée au sud |
| 13 | Écuries | x -50…-14, z 100…124 | 36 × 24 | Y72 |
| 14 | Forge | x -98…-73, z 55…74 | 25 × 19 | Y78 |
| 15 | Taverne-auberge | x -92…-65, z 0…25 | 27 × 25 | Y79 |
| 16 | Tableau des groupes | x -46…-37, z -52…-50 | 10 × 3 | Y84, entrée au sud |
| 17 | Atelier d'armes | x 64…94, z 92…115 | 30 × 23 | Y76 |
| 18 | Tour du mage | centre (122, 88) | Ø 20 | Y76 |
| 20 | Enchanteur | x 94…108, z 32…50 | 14 × 18 | Y80 |
| 21 | Apothicaire | x 100…118, z 55…73 | 18 × 18 | Y78 |
| 22 | Bazar | x -105…-80, z 30…50 | 25 × 20 | Y80 |
| 23 | Bijouterie | x -118…-103, z 55…70 | 15 × 15 | Y78 |
| 24 | Casino | x -63…-28, z 12…42 | 35 × 30 | Y79 |
| 25 | Stand de tir à l'arc | x 26…71, z 66…86 | 45 × 20 | Y76 |
| 26 | Quartier résidentiel ouest (tes huttes) (terrasse Y86) | x -238…-47, z -168…-75 | polygone | Y86 |
| 26 | Quartier résidentiel ouest (tes huttes) (terrasse Y82) | x -238…-68, z -75…20 | polygone | Y82 |
| 26 | Quartier résidentiel ouest (tes huttes) (terrasse Y78) | x -238…-110, z 20…101 | polygone | Y78 |
| 27 | Quartier résidentiel est (tes huttes) (terrasse Y86) | x 47…238, z -168…-75 | polygone | Y86 |
| 27 | Quartier résidentiel est (tes huttes) (terrasse Y82) | x 68…238, z -75…20 | polygone | Y82 |
| 27 | Quartier résidentiel est (tes huttes) (terrasse Y78) | x 110…238, z 20…101 | polygone | Y78 |
| 29 | Maisons à colombages (sud-ouest) | x -48…-9, z 128…141 | polygone | Y74 |
| 29 | Maisons à colombages (ouest) | x -140…-71, z 76…106 | polygone | Y76 |
| 29 | Maisons à colombages (sud-est) | x 10…60, z 90…118 | polygone | Y74 |
| 30 | Parcelle maisons colonie A | x -45…-20, z 62…87 | 25 × 25 | Y76 |
| 30 | Parcelle maisons colonie B | x 20…45, z 120…131 | 25 × 11 | Y72 |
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

## Génération en jeu (étape 5)

Commande (op) : `/interregne cite generer <terrain|remparts|tout> <x> <y> <z> [sync]`
- `x z` : où poser la fontaine ; `y` : niveau du fleuve dans ce monde (Y62 dans le plan). Marche dans n'importe quel monde, superflat compris.
- Zone touchée : 1 081 × 911 blocs autour de la fontaine. Sur les 64 derniers blocs, le relief rejoint en pente le sol du monde existant.
- Sans `sync`, la génération avance par petits lots à chaque tick et le serveur continue de tourner. Avec `sync`, tout est fait d'un coup : c'est ce que font les captures de test.
- Durée mesurée : environ 7 min 30 la première fois (Minecraft crée environ 3 600 chunks), environ 40 s pour régénérer au même endroit.
- `/interregne cite annuler` arrête une génération en cours.

Couches faites : **terrain** (relief, terrasses avec murs de soutènement, fleuve, champs irrigués, forêt, zone rocheuse) et **remparts** (enceinte crénelée, 4 tours, murs intérieurs, passages voûtés là où passent les routes). À venir : rues et canaux, bâtiments, décor.

Vérification hors du jeu : `./gradlew test --tests "fr.kodistan.interregne.cite.*"` contrôle le relief et les portes, et dessine `mod/build/cite-preview.png`.
