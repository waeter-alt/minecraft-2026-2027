# Conception : citadelle impériale à 80 % (chantier `cite-reduction`)

Branche `feature/cite-reduction`, tirée de `feature/cite-imperiale` au commit `4b118d3e`. Ce commit est la **référence 100 %** de tout le chantier. La branche `feature/cite-imperiale`, le worktree `mc-cite-imperiale` et le monde `Cite_test` ne sont jamais modifiés.

Coordonnées : celles du plan. L'origine est la fontaine, x va vers l'est, z vers le sud. Dans les mondes de test, x monde = x plan + 3000 et z monde = z plan.

---

## 0. En bref

1. **Ce qu'on mesure.** L'hexagone actuel fait 172 725 blocs². Il se partage ainsi : les quartiers 26/27 en font 41 %, la plateforme du palais 22 %, la ville dans le V 29 %, et le reste est fait de murs et de bandes.
2. **Ce qui bloque.** De la fontaine au dos du palais, tout est fixe et d'un seul tenant : le croissant, centré sur le Bassin haut, puis l'escalier de 106 blocs, le bassin, le canal et l'avenue, et enfin le palais. Le nord ne peut donc pas raccourcir. Même en vidant la ville, on n'atteint pas -20 % : si les quartiers 26/27 et la plateforme gardent leur forme, la ville devrait perdre 68 % de sa surface. **Les 80 % ne s'obtiennent qu'en réduisant les quartiers 26/27**, des zones vides bornées par les murs. Ils gardent environ 66 % de leur surface. C'est la question n° 1 pour Duncan (§9). Le chantier la prend comme **hypothèse de travail** : sans elle, aucun monde 80 % n'existe à comparer, et la version 100 % reste intacte.
3. **La nouvelle enceinte** a pour sommets (0, -290), (±226, -175), (±172, 80) et (0, 150). Elle fait **80,8 %** de l'aire actuelle et mesure 452 × 440 blocs. La porte sud, l'axe, la place, l'escalier et le palais ne bougent pas. Les côtés rentrent de 19 blocs au nord et de 73 au sud-ouest et au sud-est, et le sommet nord descend de 10 blocs.
4. **La méthode.** Un script déterministe, `reduire_plan.py`, recalcule le plan 80 % à partir du plan 100 % lu dans git. Chaque élément du plan reçoit l'un de ces traitements : fixe, mobile, enveloppe ou retiré (§2). Les placements faits à la main sont écrits dans le script, pas dans les JSON : le plan 80 % se reconstruit en une commande.
5. **La loi.** Le contrôleur `check_plan_logique.py` reçoit un contrôle C11 (aucune emprise sur le rempart, une tour ou un mur intérieur). Il doit finir à 0 erreur sur le JSON comme sur le plan généré.
6. **Le reste.**
   - La rangée SO est retirée.
   - Il ne reste qu'un vendeur de chevaux, celui de `SudShops`.
   - L'étoile à 8 branches est faite dans Blockbench.
   - Le monde `Cite_test_80` est généré et publié à côté de `Cite_test`.
   - Une planche compare les mêmes vues, et une vue du ciel de chaque version est rendue à la même échelle par une carte calculée sur le serveur.

---

## 1. Mesures sur le plan 100 %

Calculées le 2026-12-07 sur `4b118d3e` (rastérisation au bloc, comme le contrôleur).

| Zone | Aire (blocs²) | Part de l'hexagone | Gardé avec l'enceinte du §2.2 |
|---|---|---|---|
| Hexagone entier | 172 725 | 100 % | **80,8 %** |
| Quartiers 26/27 (6 terrasses `zone_libre`) | 70 237 | 41 % | ≈ 66 % |
| Plateforme du palais | 37 575 | 22 % | ≈ 98 % |
| Ville dans le V | 50 530 | 29 % | ≈ 95 % (les pointes du V, coupées par les nouveaux murs SO et SE) |

**La chaîne fixe du nord.** La place du croissant et l'arc des étals sont des anneaux centrés sur le Bassin haut, en (0, -140). Viennent ensuite le grand escalier (z -24 à -130), le bassin (rayon 12), le canal du palais, l'avenue (z -190 à -153), le palais (z -250 à -190) et le jardin secret, qui descend jusqu'à z -277. Toutes ces pièces sont fixes (fiche, point 3) et collées les unes aux autres. **Aucune ne peut se rapprocher de la fontaine sans être redessinée.** La seule marge en z se trouve derrière le jardin secret (sommet nord à -300, soit 23 blocs) et dans les 12 blocs entre les écuries (z 124) et la porte sud (z 138).

**Le sens de cette réduction.** Elle retire surtout du vide : les quartiers 26/27 et les bords. **La marche de la porte sud au palais garde sa longueur**, et les vues à hauteur d'yeux sur l'axe et la place changeront peu. La planche doit le montrer franchement. Raccourcir la marche demanderait de toucher l'escalier ou le croissant, deux pièces réservées, ou de reculer la porte sud (option S2, §9 question 2). Le chantier ne fait ni l'un ni l'autre.

---

## 2. Architecture

### 2.1 Quatre traitements

| Traitement | Ce qui arrive à la forme | Éléments |
|---|---|---|
| **Fixe** | Rien. Mêmes coordonnées, au bloc près. | Palais, avenue, Bassin haut, canal de l'escalier, canal du croissant, fontaine, place du croissant, arc des étals, grand escalier et ses paliers, terrasse, jardins du palais (`plan-palais.json` : parterres, labyrinthe, verger, belvédères, jardin secret), porte sud, barbacane et pont (`PorteSud`, `PontLevis`, `Rempart.GATE`), péages, toute la ville qui tient dans la nouvelle enceinte. |
| **Mobile** | Translation seule : même taille, même forme, même façade. | Les éléments de la ville en conflit avec la nouvelle enceinte (§2.4), ainsi que les portes ouest et est, qui suivent leur mur. |
| **Enveloppe** | Forme recalculée à partir des murs. | Hexagone, tours d'angle (centre au nouveau coin, rayon 22 inchangé), murs intérieurs (V et palais), quartiers 26/27, plateforme et sol de la plateforme, extrémités du canal du palais, rues qui vont jusqu'aux portes ouest et est, campagne (forêt NO, roches NE, champs), hameaux, routes vers les hameaux, bornes `MIN`/`MAX` de génération. |
| **Retiré** | Supprimé du plan, du générateur et des documents. | `rangee_grand_rue_ouest` (`sud_rangee`) et son parvis `parvis_rangee_grand_rue_ouest`. |

Le classement « fixe / mobile » reprend la fiche : seules bougent les pièces non fixes qu'il faut déplacer pour tenir dans l'enceinte. Le classement « enveloppe » s'applique aux pièces **bornées par les murs par nature**. Pour celles qui figurent dans la liste du point 3 (quartiers 26/27, extrémités du canal du palais, bord de la plateforme), l'application est **une hypothèse de travail**, listée au §9.

### 2.2 La nouvelle enceinte

```
hexagone 100 % : (0,-300) (245,-175) (245,80) (0,150) (-245,80) (-245,-175)   aire 172 725
hexagone  80 % : (0,-290) (226,-175) (172,80) (0,150) (-172,80) (-226,-175)   aire 139 520  (80,8 %)
```

Pourquoi ces sommets :
- **Sud (0, 150) inchangé** : la porte sud, la barbacane, le pont, le point d'apparition (`CiteScenario.SPAWN_Z = 138`) et les 12 constantes de `PorteSud`, `PontLevis` et `Rempart` restent tels quels.
- **Nord (0, -290)** : 13 blocs derrière le jardin secret, assez pour le rempart (6) et le bastion. À -285, le labyrinthe et le verger touchent le mur.
- **Coins nord (±226, -175)** : la tour d'angle (rayon 22) doit rester à au moins 24 blocs du sommet du belvédère en (±200, -178). En dessous de 224, elle mord le belvédère, une pièce réservée.
- **Coins sud (±172, 80)** : c'est le réglage qui amène l'aire à 80 % ±3. Le pied du V, coupé par le nouveau mur, finit en (±142,8, 91,9).

Points qui en découlent, à recalculer par le script et non à recopier :
- les portes ouest et est en (±200,6, -55) ;
- l'intersection du canal du palais avec les murs du palais ;
- les sommets intérieurs des quartiers.

### 2.3 Le script `mod/tools/cite_imperiale/reduire_plan.py`

Python standard (`json`, `subprocess`, `math`), sans dépendance.

- **Entrée.** Le plan 100 % lu par `git show 4b118d3e:<chemin>`, pour `plan.json` et chaque annexe présente. Le script ne relit jamais le plan 80 % : il peut donc être relancé à volonté, et ses sorties sont toujours les mêmes.
- **Sortie.**
  - Il réécrit `plan.json` et les annexes concernées, dans le même format et avec la même indentation, pour garder des diffs lisibles. Il ajoute une clé `_reduction` qui indique la référence, l'enceinte et le traitement.
  - Il écrit `mod/docs/img/cite-reduction/rapport-reduction.txt` : l'aire avant et après, la liste des éléments par traitement, et le vecteur de translation de chaque élément mobile. Pour chaque pièce fixe, il vérifie que la forme est identique, ou identique à une translation près, et l'écrit.
- **Placements à la main.** Un dictionnaire `PLACEMENTS = {id: {"rect": …, "porte": …, "y": …}}` en tête de script donne la position finale des éléments mobiles. C'est le seul endroit où l'implémenteur tranche une position.
- **Enveloppes.** Les polygones sont découpés par l'hexagone 80 % rétréci d'une marge (Sutherland-Hodgman, l'hexagone étant convexe). Les marges sont celles d'aujourd'hui : 7 pour les quartiers, environ 7 au nord et 5 le long des murs du palais pour la plateforme. Les extrémités ancrées sur une tour d'angle suivent leur tour, comme le canal du palais : (∓230, -168) devient (∓211, -168), à 15 blocs du coin comme avant.
- **Campagne** (tout ce qui est hors les murs, à l'ouest et à l'est) :
  - la forêt NO, les roches NE, les hameaux, les parcelles de la forêt et de la mine, et les routes vers les hameaux sont translatés de 19 blocs vers la ville, le décalage des coins nord ;
  - les champs, le fleuve, le moulin, les faubourgs, les péages et le pont de la porte ne bougent pas ;
  - les champs sont recoupés par les nouvelles bornes.
- **Option `--verifier`.** Elle ne fait que recalculer et comparer. Son code de sortie vaut 1 si les JSON du dépôt diffèrent de ce que le script produirait. C'est la preuve que le plan livré est bien celui du script.

`plan-circulation.json` passe par le même script. `hub`, chemins, places, ponts et dégagés y reçoivent le même traitement. Le hub ne change pas, puisque le centre est fixe. Les chemins changent :
- ceux qui finissent sur un mur ou une poterne sont recalés : `diagonale_so`, `liaison_route_se`, `boucle_des_colombages`, les quatre allées d'accès aux quartiers ;
- les portes des quartiers sont rentrées à au moins 10 blocs du mur. Aujourd'hui, (±180, 26) se trouverait à 3 blocs du nouveau mur.

### 2.4 Les conflits à résoudre

Ce sont les éléments de la ville que la nouvelle enceinte coupe, mesurés sur les emprises effectives (après les `deplace` de B1). Le seuil est de 6 blocs du rempart et de 24 du centre d'une tour.

| Élément | Conflit | Proposition (à affiner sous le contrôleur) |
|---|---|---|
| `maisons_a_colombages_ouest`, lot `m3` (10 × 12) | Hors du nouveau mur SO | Il passe à la place de la rangée retirée : x -56…-46, z 62…74, façade ouest sur `diagonale_so`, comme la rangée. Les lots `m1` et `m2` restent. Le polygone du groupe est réduit à `m1` + `m2`, et `m3` devient un lot autonome (même `MaisonColombages`). |
| `kiosque_a_musique` (19 × 19) | À 1 bloc du mur | Translation de 6 à 8 blocs vers le nord. Le `sentier_du_kiosque` suit. |
| `boucle_des_colombages` | Finit hors les murs | Tracé raccourci pour finir sur `diagonale_so` sans passer par l'ancien `m3`. |
| `diagonale_so` (fin) et poterne SO | (-125, 112) hors les murs | La fin vient sur le nouveau mur SO (vers (-105, 104)). La Route SO part de cette nouvelle poterne et rejoint son tracé d'aujourd'hui à (-140, 135), le péage restant en place. |
| `tour_du_mage` (cercle de rayon 10) | À 4 à 5 blocs du mur SE | Translation de 6 à 8 blocs vers le nord-ouest. Sa porte (104, 88) et sa façade ouest vers `diagonale_so` suivent. |
| `atelier_d_armes` (30 × 23) | À 4 blocs du mur | Translation de 6 blocs vers le nord. L'allée de sa porte suit. |
| `arbre_du_mage` (décor) | Sur le mur | Il va à la place libérée de l'ancien `m3`, ou dans le pré au nord du pigeonnier, au choix de l'implémenteur, sans aucun chemin dessus. |
| `parcelle_maisons_colonie_b` | À 4 blocs du mur | Translation de 2 à 3 blocs vers le nord-ouest, ou retrait du bord est. C'est une parcelle de Duncan : **sans changer sa taille** (point réservé). |
| `cour_au_linge` (11 × 11) | À 1 bloc du mur | Translation de 6 blocs vers le nord ou l'ouest. Le bout de `allee_colonies` suit. |
| `liaison_route_se` et poterne SE | Finit hors les murs | Même traitement que la poterne SO. |
| Quartiers 26/27 : portes et allées d'accès | À 3 blocs du mur | Portes rentrées. Les allées suivent. |

L'espace libéré par la rangée (x -59…-46, z 62…90, 13 × 28) accueille `m3`. Le reste devient le dégagé `place_de_l_ancienne_rangee`, pavé, qui sert de respiration sur `diagonale_so`. C'est ce que permet la fiche (point 4).

### 2.5 Le générateur Java

**Une seule source pour les bornes.** Une classe `cite/CiteBounds.java` porte `MIN_X`, `MAX_X`, `MIN_Z` et `MAX_Z`. Elles valent l'ancienne campagne décalée comme au §2.3 : `MIN_X = -501`, `MAX_X = 541`, `MIN_Z = -440`, `MAX_Z = 470`. `CiteGenerator`, `CiteClearance` et `rues/Rues.java`, qui dupliquent tous trois `-520/560/-440/470`, s'y réfèrent. La classe porte aussi un test qui vérifie que la campagne du plan (polygones de terrain, fleuve et routes, recoupés) tient dans ces bornes, avec le `FADE` de 140 blocs.

**Constantes à dériver de l'enceinte** (lue dans `CitePlan`), au lieu de les écrire en dur :

| Fichier | Aujourd'hui | Demain |
|---|---|---|
| `CiteTerrain.cityBase` (l. 229) | `Math.abs(x) / 245` | `Math.abs(x) / plan.halfWidth()` (max \|x\| de l'hexagone, soit 226) |
| `decor/Verdure` | `X0..Z1 = ±252, -302..152` | Boîte de l'hexagone + 7 |
| `decor/Ceinture` | `X0..Z1 = ±330, -380..230` | Boîte de l'hexagone + 85 au nord, à l'est et à l'ouest (l'écart d'aujourd'hui), z1 inchangé à 230 |
| `CiteTerrain.cityBase` | `160/150`, `125`, `175` en z | **Inchangés** : ils décrivent la pente porte sud → fontaine → palais, qui ne bouge pas |
| `palais/Canaux.BASSIN_Z`, `GrandEscalier`, `PorteSud`, `PontLevis`, `Rempart.GATE` | Fixes | **Inchangés** (chaîne fixe et porte sud) |

**Audit des valeurs résiduelles.** `mod/tools/cite_imperiale/audit_reduction.py` passe sur `mod/src/main/java/.../cite/**` et `mod/src/test/java/.../cite/**`. Il recherche les littéraux de l'ancienne enceinte : 245, -245, 252, 302, 238, 330, 380, 520, 560, 230 au sens du canal, (±150, 107), (±250, -55), (±245, -55). Il échoue si l'un d'eux reste sans le commentaire `// reduction: inchangé, <raison>`. Ce marqueur ne vaut que pour une constante qui ne dépend pas de l'enceinte (par exemple `TourDuMage`, où 245 est un angle).

**Tests qui portent des coordonnées de mur :**
- `CitePreviewTest` (l. 64 et 69, colonnes en x ±245) ;
- `CiteWallsOpeningsTest` (l. 108, coin (-245, 80)) ;
- `MurailleVueTest` (l. 82 à 91, coupes en x 232…258).

Les coordonnées sont lues dans `plan.hexagon` : coin, porte ouest et mur est.

`CiteWalls`, `Rempart`, `Courtines` et `Tour` lisent déjà l'hexagone, les tours et les murs intérieurs dans `CitePlan`, et les portes ouest et est se trouvent là où les routes croisent le mur. Ils ne demandent donc aucun changement de code. `ZonesLibres` pose ses maisons dans les polygones des quartiers. Il s'adapte seul, mais le nombre de maisons posées baissera ; on le relève dans le rapport.

### 2.6 Le contrôleur : contrôle C11

Dans `check_plan_logique.py`, le contrôle `ctrl11_enceinte` vérifie que chaque bâtiment, lot, place, dégagé et chemin de l'intérieur ne pose aucune case sur `wall_cells()` (rempart, tours, murs intérieurs). Il fait exception pour :
- la porte sud et la barbacane ;
- les poternes déclarées ;
- les ponts.

Il vérifie aussi qu'aucun élément dont le centre est dans l'enceinte ne déborde hors de l'hexagone. Une erreur vaut **C11**.

Tests à ajouter dans `test_check_plan_logique.py` :
- un bâtiment poussé de 3 blocs sur le rempart donne une erreur C11 ;
- le plan livré en donne 0.

Aujourd'hui, C9 ne regarde que les recouvrements entre bâtiments, et rien ne vérifiait qu'un bâtiment restait dans les murs. C'était sans risque tant que l'enceinte ne bougeait pas, ce qui n'est plus le cas.

### 2.7 Retrait de la rangée

- **Plan :**
  - l'entrée `rangee_grand_rue_ouest` sort de `plan-boutiques.json` ;
  - son bloc `batiments` et son dégagé `parvis_rangee_grand_rue_ouest` sortent de `plan-circulation.json`.
- **Générateur :**
  - l'enregistrement `Rangee.ID` sort de `sud/Sud.java` ;
  - `Rangee.lane()`, que seule `Ruelle` utilise, est déplacé dans `Ruelle` ;
  - `Rangee.java` est supprimé, avec ses échantillons de `CitePreviewTest` s'il y en a.
- **Tests :** `CiteCirculationTest` (l. 193-194) et `test_check_plan_logique.py`. Le compte des lots passe de 25 à 21, et `m3` y est un lot autonome.
- **Documents :**
  - `cite-imperiale-plan-logique.md` : lignes des §1.5, §1.6, §5.3 et §8.1, avec un nouveau §11 ;
  - `cite-imperiale-concepts.md`, question 5 ;
  - `passation-cite-b1.md` (toit de la rangée) ;
  - les légendes de `render_plan_logique.py`.
- **Ce qui reste.** Les mentions **historiques** restent dans les comptes rendus datés (§10 du plan logique, rapport B1), avec une note « retirée le 2026-12-07 ».

**Une seule rangée existe dans les données.** La fiche parle de « deux rangées » : celle de la Grand-rue ouest et celle du sud-ouest `[-59,62,-46,90]`. Or c'est **le même élément** : son id est `rangee_grand_rue_ouest` et son nom « Rangée de boutiques de la rue du Sud-Ouest ». Aucun autre `sud_rangee` n'est posé, ni par le JSON ni par le Java. Les trois ruelles sont des chemins depuis B1 et restent en place. On le signale au §9 (question 4).

### 2.8 Un seul vendeur de chevaux

C'est `SudShops` qui fait foi (noms Bai, Alezan, Pie, Noir de jais, Étalon de parade ; prix de son catalogue).
- **Ce qui part :**
  - `services/Stables.java` ;
  - l'entrée `"palefrenier", new Stables()` de `services/Services.java` (l. 47) ;
  - `data/interregne/cite_services/chevaux.json` ;
  - `ServiceData.parseHorses` et `ServiceData.horses()`, avec leur ligne de journal.
- **`Robes` :** `COATS` reste la liste des textures (roncin, alezan, palefroi, destrier, parade), associée **par rang** aux `SudShops.HORSES`, comme `SudShops.spawn` le fait déjà. On corrige la javadoc, qui dit « ids de chevaux.json ».
- **Client :** dans `client/cite/ServiceScreen.java`, les cas `ecuries` (faux état UiShot) et `palefrenier` (action `BUY_HORSE`) sortent si plus rien ne les ouvre. `UiScenarios` suit.
- **Tests :**
  - `dev/gametest/ServicesTests.java` (l. 399 à 460) : les trois GameTests du palefrenier passent sur le comportement `SudShops.Stable` (achat, robe, refus au-delà de `MAX_HORSES`) ;
  - `RobesTest` suit.
- **Preuve :** la clé `palefrenier` n'est plus passée qu'une fois à `ShopBehaviour.register` (grep et test unitaire).

Rien ne change pour le monde `Cite_test` : son PNJ porte la clé `palefrenier`, et il prend le comportement `SudShops`, qui gagnait déjà une fois sur deux.

### 2.9 L'étoile à 8 branches

**Le modèle.** Dans `art/cite-kit/bbmodel/devanture_enchanteur.bbmodel`, les cubes `etoile_0` à `etoile_4` (5 branches, angles arrondis par B1) sont remplacés par 4 barres qui passent par le même centre (8, 21,4, 5) :
- une verticale et une horizontale, longues, à 0° ;
- deux diagonales, plus courtes, à ±45° autour de z.

Ces deux angles sont permis en 1.21.1 : il n'y a donc plus aucun arrondi. Le cube `etoile_coeur` et les éclats restent.

**La fabrication.** Le modèle est fait dans **Blockbench par son MCP** (`risky_eval`), comme en B1. Format `java_block`, cible 1.9-1.21.5. L'export va dans `mod/src/main/resources/assets/interregne/models/block/devanture_enchanteur.json` du **worktree**.
- `kb.js` garde `KB.ROOT` en dur sur `mc-cite-blockbench`, une règle du dépôt non respectée (rapport B1, point 8). L'export se fait donc en donnant le chemin du worktree de façon explicite. Le chemin de `kb.js` n'est pas corrigé dans ce chantier : c'est un autre sujet, qu'on signale.
- Si le MCP ne répond pas, on n'a aucun repli par script : on l'écrit dans « questions ».

**La preuve.** `KitResourcesTest.kitModelsLoadIn1211` doit être vert, et une capture en jeu de près de la devanture doit être prise dans `Cite_test_80`.

### 2.10 Le monde `Cite_test_80`

Le script `mod/tools/cite_test_world.sh <nom>` prend désormais **un nom obligatoire** et n'en a aucun par défaut. Ainsi, un appel sans argument ne peut plus régénérer `Cite_test` par erreur.
- Il refuse le nom `Cite_test` sans `--ecraser-cite-test` explicite. Cette option sert de garde-fou ; elle n'est pas utilisée dans ce chantier.
- `level-name` et `motd` prennent le nom donné. Le dossier serveur et le rangement dans `saves-old` portent ce nom.
- `server.properties` est sauvegardé au début et rétabli à la fin, même en cas d'échec (`trap`). Cela répond au point 17 du rapport B1 : les autres scénarios ne tournent plus sur le monde plat.
- `CiteScenario` ne dépend pas du nom.

Ensuite :
- on lance `./gradlew publishSave -Psave="Cite_test_80"` depuis le worktree ;
- on commite `mod/env/saves.json`. **Le diff ne doit montrer qu'un bloc ajouté** : l'entrée `Cite_test` (url, sha256, taille) reste identique à l'octet près ;
- `./gradlew syncEnv` puis `checkEnv` dans le worktree doivent installer les deux mondes dans `run/client/saves/`.

Le monde 80 % est généré après le retrait de la borne (`7c90fa74`). **La borne du pied d'escalier est donc absente de `Cite_test_80` et reste dans `Cite_test`**, qu'on ne republie pas (§9, question 6).

### 2.11 Le comparatif

**On ne travaille que sur des copies jetables.** Ouvrir un monde dans le client réécrit `level.dat` et les données du joueur. Les captures se font donc sur `run/client/saves/_cmp_100` (copie de `Cite_test`) et `_cmp_80` (copie de `Cite_test_80`), supprimées à la fin. La méthode RouteShot est celle de B1 (`docs/oneshot/cite-b1-conception.md`, `mod/docs/oneshot/cite-b1-poses.txt`), avec 3 poses de chauffe à jeter.

**Les poses.** Elles sont écrites dans `mod/docs/oneshot/cite-reduction-poses.txt`, une liste par monde. Le centre ne bouge pas : la plupart des poses sont donc **identiques dans les deux mondes**, et les hauteurs y sont relues séparément.

| Vue (fiche, point 8) | Pose |
|---|---|
| Porte sud | `porte_sud_depuis_barbacane` et `axe_sud_1_z128` de B1 |
| Axe jusqu'à la fontaine | `axe_sud_2` à `axe_sud_6` de B1 |
| Place | `place_sud`, `place_est` et `place_ouest` de B1. Les deux dernières montent légèrement en pitch pour qu'on voie le rempart, plus proche en 80 %. |
| Montée au palais | `escalier_1_pied`, `escalier_3_palier_C` et `escalier_6_haut` de B1 |
| Emplacement de la rangée | Nouvelle pose sur `diagonale_so`, en (-40, 76), regard vers l'ouest. Le 100 % montre la rangée, le 80 % la maison `m3` et le dégagé. |
| Écuries | Nouvelle pose sur l'axe, en (2, 112), regard vers l'ouest |
| Devanture de l'enchanteur | Nouvelle pose de près, à 4 blocs de la devanture (porte en (94, 41)) |
| **En plus** : les coins qui changent | Coin SO (kiosque, mur), coin SE (tour du mage, atelier) et quartier 26 vu depuis le palier B : c'est là que la différence se voit. |

**La vue du ciel.** Une capture à 180 blocs d'altitude est voilée par le brouillard (rapport B1, §4). À la place, on ajoute le scénario serveur `citemap` à `dev/ScenarioRunner`. Pour chaque colonne de la boîte `CiteBounds` autour de (3000, 0), il lit le bloc le plus haut et sa `MapColor`, ombrée selon la hauteur comme une carte vanilla. Il écrit un PNG à **1 pixel par bloc**, donc à la même échelle pour les deux mondes, dans `run/server/scenario/cite-map.png`.

Le script `mod/tools/cite_map.sh <monde>` fait tout le passage :
1. il copie le monde dans `run/server/_carte_<monde>` ;
2. il lance le scénario ;
3. il range l'image dans `mod/docs/img/cite-reduction/ciel_<monde>.png` ;
4. il supprime la copie et rétablit `server.properties`.

Le scénario est léger à écrire (une centaine de lignes, sur le modèle de `CiteScenario`). C'est la seule vue où les 80 % se lisent d'un coup.

**La planche.** `mod/tools/cite_imperiale/planche_comparatif.py` (PIL, déjà présent) écrit `mod/docs/img/cite-reduction/planche.png` :
- une ligne par vue, « 100 % » à gauche et « 80 % » à droite, chaque ligne légendée ;
- en bas, les deux cartes du ciel côte à côte, à la même échelle, avec une barre de 50 blocs et le contour de l'hexagone 100 % en pointillé sur la carte 80 %.

La planche est **une image**, pas un document à lire (mémoire `feedback-no-md-to-read`). Le rapport final la décrit dans le chat.

---

## 3. Fichiers touchés

| Fichier | Changement |
|---|---|
| `mod/tools/cite_imperiale/reduire_plan.py` | **Nouveau.** Transformation 100 % → 80 %, placements, `--verifier`, rapport |
| `mod/tools/cite_imperiale/audit_reduction.py` | **Nouveau.** Audit des littéraux de l'ancienne enceinte |
| `mod/tools/cite_imperiale/planche_comparatif.py` | **Nouveau.** La planche |
| `mod/tools/cite_imperiale/check_plan_logique.py`, `test_check_plan_logique.py` | C11 et ses tests, compte des lots (21) |
| `mod/tools/cite_imperiale/render_plan_logique.py` | Légendes (rangée retirée) ; rendu refait sur le plan 80 % |
| `mod/src/main/resources/interregne/cite_imperiale/plan.json`, `plan-palais.json`, `plan-boutiques.json`, `plan-decor.json`, `plan-vie.json`, `plan-rues.json`, `plan-circulation.json` | Réécrits par le script |
| `cite/CiteBounds.java` | **Nouveau.** Bornes de génération |
| `cite/CiteGenerator.java`, `CiteClearance.java`, `rues/Rues.java` | Bornes lues dans `CiteBounds` |
| `cite/CitePlan.java` | `halfWidth()` et boîte de l'hexagone |
| `cite/CiteTerrain.java`, `decor/Verdure.java`, `decor/Ceinture.java` | Constantes dérivées de l'enceinte |
| `cite/sud/Sud.java`, `sud/Ruelle.java`, `sud/Rangee.java` (supprimé) | Retrait de la rangée |
| `cite/maisons/QuartierMaisons.java` | Seulement si le lot `m3` autonome l'exige (un groupe à un seul lot) |
| `cite/services/Services.java`, `Stables.java` (supprimé), `ServiceData.java`, `Robes.java`, `data/.../cite_services/chevaux.json` (supprimé) | Un seul vendeur |
| `client/cite/ServiceScreen.java`, `client/dev/UiScenarios.java` | Cas des écuries |
| `dev/gametest/ServicesTests.java`, tests `RobesTest`, `CiteCirculationTest`, `CitePreviewTest`, `CiteWallsOpeningsTest`, `MurailleVueTest`, tests de bornes | Suivent |
| `dev/ScenarioRunner.java` + nouveau `dev/CiteMapScenario.java` | Carte vue du ciel |
| `art/cite-kit/bbmodel/devanture_enchanteur.bbmodel`, `assets/.../models/block/devanture_enchanteur.json` | Étoile à 8 branches (Blockbench) |
| `mod/tools/cite_test_world.sh`, nouveau `mod/tools/cite_map.sh` | Nom en paramètre, `server.properties` rétabli |
| `mod/env/saves.json` | Ajout de `Cite_test_80` |
| `mod/docs/cite-imperiale-plan-logique.md` (§11 neuf), `cite-imperiale-concepts.md`, `passation-cite-b1.md`, nouvelle `mod/docs/passation-cite-reduction.md`, `mod/docs/oneshot/cite-reduction-poses.txt`, `mod/docs/img/cite-reduction/` | Documents et preuves |

---

## 4. Points d'extension

- **`reduire_plan.py` est paramétré par l'enceinte et `PLACEMENTS`.** Si Duncan veut 85 % ou 75 %, il suffit de changer les quatre sommets, de relancer le script et le contrôleur, puis de régénérer.
- **L'option S2**, une porte sud reculée pour raccourcir la marche, se brancherait sur ce même script, avec une translation de la porte, de la barbacane et du pont. Il faudrait alors convertir en dérivées les constantes de `PorteSud`, `PontLevis`, `Rempart.GATE` et `CiteScenario.SPAWN_Z`, qu'on laisse en dur tant qu'elles ne bougent pas. On ne l'implémente pas.
- **`citemap`** servira à toute future comparaison de génération : B2, ou les colonies.

---

## 5. Risques

| Risque | Parade |
|---|---|
| `CiteTerrain` : passer de `/245` à `/226` relève le sol de la ville de quelques dixièmes de bloc. Un arrondi peut alors changer une marche, une rampe (`rampToSquare`) ou une hauteur de parcelle. | `pathsClear`, `doorsReachPath`, `CiteAxeSudTest`, `PiedEscalierTest` et le marcheur le voient. Si un défaut apparaît, la parade est de normaliser la pente latérale par une constante de forme qui vaut 245 au même endroit, ce qui garde la ville identique. Le choix est à noter dans le §11. |
| Les quartiers 26/27 réduits d'un tiers. `ZonesLibres` y pose moins de maisons, et une terrasse peut devenir trop étroite près des coins sud. | Le rapport du script compte les maisons posées avant et après. Une terrasse de moins de 30 × 22 (`PX`, `PZ`) est signalée. Rien n'est forcé. |
| Une poterne déplacée. Le perçage du rempart suit la rue (Q10 de B1), mais le péage reste sur l'ancien tracé de la route. | Le contrôle 2 (impasses) et le nouveau C11 le voient. Le tracé de la route jusqu'au péage est déclaré dans le script. |
| Un élément mobile déplacé change de hauteur de terrain (`y` des emprises, entorse 5 du §7 du plan). | Le `y` de chaque `PLACEMENTS` est pris dans le terrain 80 % (`CiteTerrain`, pas un voisin). `movedPlotsMeetTheirStreet` le vérifie. |
| Modifier `Cite_test` par mégarde : captures, carte, script du monde. | Uniquement des copies `_cmp_*` et `_carte_*`. Le script du monde refuse `Cite_test`. `git diff mod/env/saves.json` ne montre qu'un ajout. On vérifie aussi que le `sha256` du zip `Cite_test` déjà téléchargé n'a pas changé. |
| Gradle et clients en parallèle : en B1, des tests ont échoué pour cette raison. | Toutes les tâches lourdes passent par `heavy.sh`, une à la fois, dans l'ordre du §7. Un seul agent écrit à la fois dans le même fichier. |
| Blockbench MCP absent. | On le dit dans « questions », sans repli par script (fiche, point 6). |
| L'écart avec la fiche : celle-ci annonçait environ 440 × 400 blocs, et l'enceinte proposée fait 452 × 440. | Le critère mesuré est l'aire (80 % ±3), et elle est tenue. La profondeur ne peut pas descendre plus bas sans redessiner une pièce fixe (§1). On l'écrit dans le §11 et le rapport. |

---

## 6. Comment chaque critère de « fini » sera prouvé

| # | Critère | Preuve |
|---|---|---|
| 1 | Enceinte et plan réduits, aire à 80 % ±3 | `python mod/tools/cite_imperiale/reduire_plan.py --verifier` : aire 100 % (lue dans `4b118d3e`) et aire 80 %, ratio entre 0,77 et 0,83, code de sortie 0, JSON du dépôt identiques à la sortie du script. `audit_reduction.py` : zéro littéral restant sans justification. Bornes : `CiteBounds` et son test. |
| 2 | Le plan reste la loi | `check_plan_logique.py --variante toutes` à **0 erreur** sur le JSON, puis sur le plan généré (`--res build/cite-plan-effectif`, export `CitePlanExport` du jour) ; C11 compris. JUnit : `pathsClear`, `doorsReachPath`, `movedPlotsMeetTheirStreet`, `roofsClosed`, `CiteCirculationTest` (dont `movedPlotsHaveTheirNewShapeAndHeight`), `CiteAxeSudTest`, `PiedEscalierTest`, marcheur (`SceneWalker`) porte sud → palais. Recouvrements : C9. Débords hors de l'enceinte : C11. |
| 3 | Le fixe reste fixe | Rapport du script : liste des pièces fixes, avec « forme identique, translation (0, 0) » pour chacune. Le contrôle 7 du contrôleur est inchangé. Toute pièce de la liste de la fiche que le script a dû recalculer (les enveloppes) figure au §9 et dans le rapport. |
| 4 | Rangée retirée | `grep -rn "rangee_grand_rue_ouest\|sud_rangee\|Rangee\b"` : aucun résultat dans `plan*.json`, `cite/**/*.java` et les tests. Dans les documents, seules restent les mentions historiques datées. Capture de l'emplacement dans les deux mondes. |
| 5 | Un seul vendeur de chevaux | Les fichiers `chevaux.json` et `Stables.java` n'existent plus. `grep -rn 'register(.*"palefrenier"\|STABLE'` ne trouve qu'un enregistrement. GameTests des écuries verts (`ServicesTests`, sur `SudShops`), `RobesTest` vert. |
| 6 | Étoile à 8 branches | Diff du `.bbmodel` (4 barres, angles 0 et ±45). Export dans `assets/`. `kitModelsLoadIn1211` vert. Capture de près dans `Cite_test_80`, et aucun « Failed to load model » dans le `latest.log` du client de captures. |
| 7 | `Cite_test_80` généré et publié | `done.txt` du scénario en `PASS génération terminée sans échec`. `publishSave` réussi. `git diff mod/env/saves.json` ne montre qu'un bloc ajouté. Après `syncEnv`, `run/client/saves/Cite_test` et `Cite_test_80` sont présents tous les deux, et `checkEnv` ne signale aucun `PROBLÈME`. |
| 8 | Comparatif | `mod/docs/img/cite-reduction/` contient les captures 100 % et 80 % de chaque pose, `ciel_Cite_test.png` et `ciel_Cite_test_80.png` (même nombre de pixels par bloc, vérifié par le script de la planche) et `planche.png`. Visite décrite dans `passation-cite-reduction.md` et dans le rapport. |
| 9 | Tout est vert | `./gradlew build`, `test` (JUnit), `runGameTestServer` (« All N required tests passed »), `checkEnv` sans `PROBLÈME`, tous lancés **après le dernier commit de code**. Heures en UTC dans le §11 et le rapport. Passation écrite. **Rien n'est testé en jeu par un humain**, et le rapport le dit. |

---

## 7. Ordre de travail

Une tâche lourde à la fois, par `heavy.sh`.

1. **Lourd** : `./gradlew syncEnv` dans le worktree neuf. Ce passage télécharge aussi `Cite_test`, qui servira au comparatif.
2. **Léger, vague A, en parallèle par zone** :
   - **zone plan** : `reduire_plan.py`, C11, audit ;
   - **zone Java enceinte** : `CiteBounds`, constantes, tests de murs ;
   - **zone vendeur** : chevaux ;
   - **zone Blockbench** : étoile, par le MCP.

   Une seule zone écrit dans un fichier donné. La zone plan possède les JSON, la zone Java possède `cite/*.java` sauf `services/` et `sud/` ; la zone vendeur possède `services/`, `client/cite/`, `dev/gametest/ServicesTests` ; le retrait de la rangée (`sud/`, tests de circulation) va à la zone plan.
3. **Léger** : `check_plan_logique.py` à 0, puis `reduire_plan.py --verifier` et `audit_reduction.py`.
4. **Lourd** : `./gradlew build`, puis `./gradlew test` (dont l'export `CitePlanExport`). Ensuite contrôleur sur `--res build/cite-plan-effectif`, en léger.
5. **Lourd** : `runGameTestServer`.
6. **Lourd** : `bash tools/cite_test_world.sh Cite_test_80`.
7. **Lourd** : `cite_map.sh Cite_test`, puis `cite_map.sh Cite_test_80`.
8. **Lourd** : client de captures sur `_cmp_100`, puis sur `_cmp_80`. Lever `testing.flag` dans le dépôt principal seulement s'il n'existe pas déjà, et ne supprimer que le sien.
9. **Léger** : planche et documents. **Lourd** : `publishSave -Psave="Cite_test_80"`, puis `checkEnv`.
10. **Deux tours de vérification** (fiche). Tout correctif de code relance les étapes 4, 5 et 6, ainsi que les captures concernées.

---

## 8. Hors périmètre, rappel

- B2 : les boutiques selon leurs concepts, la bourse de l'HdV, et tout modèle Blockbench autre que l'étoile.
- Les prix et les catalogues, sauf l'alignement des chevaux.
- `kb.js` (chemin absolu) et la republication de `Cite_test`.

---

## 9. Questions pour Duncan

Ce sont des décisions réservées ou des ambiguïtés. Aucune n'est tranchée ici : chaque fois, le chantier applique une hypothèse de travail, que la version 100 % intacte permet de juger.

1. **Quartiers 26/27, plateforme et canal du palais.** Sans réduire les quartiers 26/27, les 80 % sont impossibles (§1) : ils font 41 % de la surface, et le nord est fixe. Le chantier les fait suivre le nouveau mur. Ils gardent environ 66 % de leur surface, avec moins de maisons posées par `ZonesLibres`. Pour la même raison, le bord de la plateforme et le bout du canal du palais suivent les coins nord, déplacés de 19 blocs. Est-ce que Duncan accepte de réduire ces pièces de la liste « fixe » ? Sinon, il faut renoncer aux 80 % ou redessiner les jardins du palais.
2. **La marche porte sud → palais garde sa longueur.** La réduction retire surtout du vide sur les côtés. Veut-il en plus un axe sud plus court (option S2 : porte, barbacane et pont reculés d'une douzaine de blocs, environ 2 h) ? Ou un croissant et un escalier resserrés ? Ces pièces sont réservées.
3. **L'enceinte proposée** fait 452 × 440 au lieu des « environ 440 × 400 » de la fiche. L'aire de 80,8 % est tenue, mais la profondeur est bloquée par la chaîne fixe du nord. Ça lui va ?
4. **« Deux rangées »** : les données n'en contiennent qu'une (`rangee_grand_rue_ouest`, « rue du Sud-Ouest », `[-59,62,-46,90]`), sous deux noms. Le chantier retire celle-là seulement. Pensait-il aussi aux trois ruelles, qui sont des chemins pavés sans vendeur ? Elles restent.
5. **Les déplacements imposés par le nouveau mur** (§2.4) : la maison `m3` sur l'ancienne place de la rangée, puis le kiosque, la tour du mage, l'atelier d'armes, la cour au linge, l'arbre du mage, et sa parcelle colonie B de 2 à 3 blocs. Aucun ne change de taille. Ils sont à valider en jeu.
6. **La borne du pied d'escalier.** Elle est absente de `Cite_test_80`, mais reste dans `Cite_test`, qu'on ne republie pas. La comparaison du pied d'escalier montre donc cette différence. Faudra-t-il republier `Cite_test` plus tard, une fois son choix fait ?
7. **Robes et noms des chevaux.** Les noms de `SudShops` font foi, mais les robes sont associées par rang. « Pie » porte la robe grise pommelée du palefroi, et « Étalon de parade », en gris vanilla, porte la robe blanche caparaçonnée. On garde cette association, ou il faut renommer ou repeindre ?
8. **Toujours ouvertes depuis B1**, non traitées ici : l'allée de l'hôtel de ville depuis le palier C, le prix des armures en diamant, la marge du joaillier, Q9 (particules de la banque), Q13 (ardoise de l'église), Q14 (portes décentrées).
