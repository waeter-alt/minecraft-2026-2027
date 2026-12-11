# Conception : cité impériale, retouches n° 2 (enseignes, Bazar, stand de tir, livre de l'enchanteur, menu des écuries, PUB lumineux, musique de cité, portail d'arène)

Fiche : `.claude/oneshot/cite-retouches-2/fiche.md` (captures `captures/screen1.webp` à `screen10.webp`, toutes regardées). Branche `feature/cite-b2c`, worktree `.claude/worktrees/cite-b2c`, HEAD de départ `eba6264a`, **31 commits de retard** sur `origin/main` (`742485b6`, relevé le 2026-12-11).

Rédigé en lecture seule du code, sans tâche lourde. Les numéros de ligne sont ceux d'avant le merge de `main`.

---

## 0. À lire d'abord : points impossibles, contradictoires ou à faire trancher

Aucun n'est contourné en silence. Chacun est aussi dans « questions ».

1. **`check_blueprints.py` ne s'applique à aucun bâtiment de la cité.** Le script ne lit que des `.blueprint` MineColonies. Les bâtiments de la cité sont dessinés en Java (`CiteStructure`), et ce chantier ne touche aucun blueprint. Le critère de la fiche est donc vide. **Preuve équivalente**, utilisée de B1 à retouches-1 : `CiteChecks.roofsClimb` et `roofsClosed` sur la structure en mémoire, plus les tests de la cité (§9). On lance quand même `check_blueprints.py` pour le journal, sans en faire une preuve.
2. **`patchs-n1/UiScenarios.java` est identique au fichier actuel** (`diff` vide contre `HEAD`). Il n'y a donc aucun correctif à reprendre de ce fichier. Le seul correctif connu côté UiShot est le « faux vert », refait au §7.3 dans `UiShot.java` et `UiScenarios.java`.
3. **`MusicDebugCommand.java` et `pack.toml` du launcher : aucune description du correctif.** Ni le journal, ni le rapport, ni la conception du n° 1 ne disent quoi changer : le rapport ne fait que les nommer (question 14). Ce que la conception fait quand même :
   - `MusicDebugCommand` : le message « Zone de la cité : aucune (… `/interregne musique cite definir <rayon>`) » devient faux une fois la zone posée par la génération (§6.1). On le corrige pour qu'il dise que la génération de la cité la pose.
   - `pack.toml` : après le merge de `main` (qui touche ce fichier), on relance `launcher/scripts/refresh-index.ps1` et on vérifie que l'index est cohérent.
   - Tout autre correctif voulu par le n° 1 est **déclaré non refait, faute de description**, dans le rapport.
4. **« ArcheryScreen.java : la barre Abandonner recouvre le texte Temps/Score ».** La barre n'est pas dans `ArcheryScreen` : elle est dessinée par `ArcheryClient.onRenderGui` (`client/cite/ArcheryClient.java:141-155`, `y = guiHeight - 72`). C'est elle qui chevauche l'action bar vanilla (`guiHeight - 68`), où `ArcheryGame.java:446` écrit « Temps … Score … ». Le correctif porte sur `ArcheryClient.java` (§7.1).
5. **Le bazar perd son accès si on retire tout le « dallage avancé ».** La rampe `Bati.ramp(c, site, DOOR_X - 2, DOOR_X + 3, …)` (`Bazar.java:147`) occupe exactement x 7…12, sous la tente turquoise : c'est la marche sombre visible dans la capture 1. Elle sert à descendre du terrain du lot vers la rue. **Conception** : on retire la tente turquoise et le dallage en saillie devant la porte, mais on garde une marche **au ras de la rue**, dans le pavé de la rue et pas en avancée. Si le dénivelé du lot réel exige plus d'une marche, on le dit dans le rapport (question).
6. **Quatre façades portent déjà leur emblème (`Devanture`) dans le cadre rouge :** tour du mage (chapeau, `TourDuMage.java:671`), armurerie (blason, `AtelierArmes.java:146`), hôtel des ventes (`HotelDesVentes.java:99`, sur la poutre) et stand de tir (cible, `jeux/StandDeTir.java:244`).
   - Les tests imposent que chaque boutique garde son emblème (`KitResourcesTest`, `ShopFrontSignsTest`). Ils imposent aussi que les cellules autour de l'emblème restent vides et qu'il reste près de la porte (`CiteSignsTest` : au plus 3 blocs de la baie le long de la façade, de la rangée du haut de la baie jusqu'à 4 au-dessus).
   - **Conception** : l'enseigne de nom prend le centre du cadre, et l'emblème est **décalé à côté**, en restant dans ces règles. On ne supprime aucun emblème. Duncan doit valider ce décalage (question). Si un emblème ne peut se placer nulle part dans les règles, c'est la décision réservée « l'enseigne ne tient pas sans toucher à la structure » : on l'écrit dans le rapport, sans contourner.
7. **Tour du mage : la façade est un tambour rond.** Une enseigne plate de 7 blocs peut flotter devant la courbe sur les bords, ou y entrer. Elle est limitée à la partie plate entre les deux piliers sombres, et ses bords sont vérifiés par un test : rien ne flotte, rien n'est mangé (§9). Si « Magie et sortilèges » ne tient pas lisible dans cette largeur, c'est la décision réservée (question).
8. **Musique de la cité : `Empire` ne sauvegarde pas encore la zone.** La fiche dit « `Empire` sauvegarde la zone (`Empire.cityZone`) ». En réalité, `Empire.java:76` a le champ, mais `save` et `load` (`Empire.java:182-224`) ne l'écrivent ni ne le relisent. Après un redémarrage du serveur, la zone est donc perdue. Le chantier ajoute cette sauvegarde (§6.1). Le patch `musique-zone.patch` ne la contenait pas.
9. **`Cite_test_80` a bien été republié par le n° 1** (`3ed79b9b`), mais **avant** les commits de foule `0e9958bd` et `a3a8c29f`, et sans zone de musique. C'est pour ça qu'il est périmé. Il est régénéré et republié **une seule fois**, après le dernier commit qui change la cité (§8).
10. **Budget de 6 h pour onze modèles Blockbench, un écran, un merge et une republication.** C'est serré. L'ordre (§10) fait passer d'abord ce qui débloque le reste, et le rapport dira ce qui n'a pas tenu.

---

## 1. Base et étape 0

- `git merge origin/main` dans `feature/cite-b2c`. `main` touche `launcher/pack/pack.toml`, `UiShot.java` (`quit`, `ArrierePlan.redimensionner`) et `UiScenarios.java` : on résout en gardant les deux côtés, comme au n° 1.
- Puis, via `heavy.sh` : build, `./gradlew test`, un passage de GameTests, `checkEnv` sans PROBLÈME. Rien d'autre ne commence avant que ce soit vert.
- Dans la même étape : **vérifier que Blockbench (MCP) répond**, par exemple avec `get_project_info`. S'il ne répond pas, le dire tout de suite dans le journal et dans « questions », sans repli par script (`feedback-signal-unreachable-tools`). Dans ce cas, les tâches Java (§3, §5, §6, §7) avancent sur le béton de repli de `Geant.put`.
- Fichiers interdits : `CineShot.java`, `screenshots/cite-b2c-controle/`. Jamais de `git add -A` ni de `git add .`.

---

## 2. Système d'enseignes (commun aux points 1 à 10)

### 2.1 Choix : une pièce géante par enseigne

Le modèle de référence, `enseigne_entrepots`, est une **pièce géante** (`geants.json`) :
- modélisée dans Blockbench par un script (`art/cite-kit/blockbench-scripts/build5.js`, `R5.enseigne_entrepots`) ;
- découpée en tuiles de 3 × 3 × 3 par `KB.saveGeant` (`kb.js:319`) ;
- posée par `Geant.put(c, id, x, y, z, facing)`.

Toutes les nouvelles enseignes suivent ce même chemin. Ce que ça apporte, sans code nouveau :
- le bloc, l'item et l'onglet « Cité impériale » sont enregistrés automatiquement (`KitBlocks.java:96-102`, boucle sur `Geant.pieces()`) ;
- la collision, le volume plein (`geant_plein`) et le contrôle « rien ne flotte » sont déjà là ;
- le béton de repli (`repli`) permet de poser et de tester en Java **avant** que le modèle soit exporté ;
- la lumière se règle par pièce (`lumiere`, `KitBlocks.java:99`), et les faces lumineuses viennent de l'émission des cubes dans Blockbench, comme la rosace (12) et le livre géant (10).

**Pas de texte dynamique** (pas de bloc-entité qui dessine une police) : le texte est peint dans la texture, comme sur l'enseigne des Entrepôts. C'est ce qui donne le rendu net et identique sous Solas.

### 2.2 Script Blockbench `build6.js` (nouveau, `art/cite-kit/blockbench-scripts/`)

- **Police bâton complète 5 × 7** : majuscules, minuscules, accents utiles (É é è ô Ô), espace. Elle remplace la table `GLYPHES` de `build5.js`, qui n'a que les 12 lettres d'« ENTREPÔTS DE LA COURONNE ». Elle est reprise d'un seul bloc, pour que toutes les enseignes aient la même typographie, et une variante plus étroite (4 × 7) sert aux noms longs.
- **`ecrire(p, texte, cx, y, échelle, couleur, ombre, reflet)`** : même rendu que dans `build5.js` (ombre portée, reflet sur le haut des lettres). Les accents sont dessinés au-dessus du corps de la lettre, comme le Ô d'Entrepôts.
- **`panneau(id, l, h, fond, cadre, texte, icones)`** : fabrique commune du style Entrepôts. Elle produit :
  - un panneau peint de 1 pixel de relief ;
  - un cadre doré en cubes (`mat_or_poli`) ;
  - le texte centré ;
  - une icône peinte de chaque côté, ou un cimier en cubes au-dessus, selon la place.
- **`ecriteau(id, l, texte)`** : planche de bois sombre sur deux poteaux, lettres claires gravées (Forge, Écuries).
- **`neon(id, texte)`** : fond sombre et lettres en tubes (cubes fins à émission 15, `light_emission`), pour le PUB.
- **`calligraphie`** : police manuscrite peinte (environ 9 × 12 avec jambages, légère inclinaison), réduite aux lettres d'« Enchantements » et de « de qualité supérieure ». Elle sert à la texture du livre (§4.5).
- Chaque fonction se termine par `KB.saveGeant(id)`. Celui-ci écrit les tuiles, le blockstate, les cellules dans `geants_cellules.json` et le `.bbmodel` dans `art/cite-kit/bbmodel/`.

**Textes exacts** (accents compris, casse de la fiche) : `BAZAR`, `Apothicaire`, `FORGE`, `Stand de Tir`, `Enchantements` + `de qualité supérieure`, `Magie et sortilèges`, `Armurerie`, `Hôtel des ventes`, `Écuries`, `PUB`. Un test JUnit relit ces chaînes dans `build6.js` (§9), pour qu'une faute de frappe ne passe pas.

### 2.3 Table des pièces (`geants.json`, repère du modèle : face avant au nord, x vers l'est)

Les cotes sont des **cibles** relevées dans le code. La tâche T2a (§10) les confirme sur chaque structure bâtie seule, avant le modèle, et corrige la table si une cote est fausse.

| id | nom | taille l × h × p | lumière | fond / lettres / icône | où (repère du bâtiment) |
|---|---|---|---|---|---|
| `enseigne_bazar` | Enseigne du bazar | 8 × 3 × 1 | 0 | turquoise du toit / or / ballot et sac peints | mur de façade z = 18, x 6…13, yg+6…yg+8 |
| `enseigne_apothicaire` | Enseigne de l'apothicaire | 8 × 2 × 1 | 0 | vert sauge / crème / croix rouge (celle de l'emblème) | z = 14, x 5…12, f1+2…f1+3 (au-dessus de l'auvent) |
| `ecriteau_forge` | Écriteau de la forge | 4 × 3 × 1 | 0 | bois sombre / lettres claires | au sol devant le pilier droit de la baie, environ x 15…18, z 21…22 |
| `enseigne_stand_tir` | Enseigne du stand de tir | 9 × 3 × 1 | 0 | rouge et crème de la cible / blanc / deux flèches croisées en cimier | z = 16, x 1…9, g+7…g+9 |
| `enseigne_mage` | Enseigne de la tour du mage | 5 à 7 × 3 × 1 | 0 | violet nuit / or / petites étoiles | entre les piliers sombres, sous l'étoile : yg+8…yg+10, z = CZ+9 |
| `enseigne_armurerie` | Enseigne de l'armurerie | 8 × 2 × 1 | 0 | gris acier / or / épées croisées | z = 25, centrée sur la porte (x 10…13), yg+6…yg+7 |
| `enseigne_hotel_ventes` | Enseigne de l'hôtel des ventes | 16 × 2 × 1 | 0 | bleu nuit / or, cadre laiton (celui de la poutre) | sur la poutre, z = zf+1, x dm−8…dm+7, yBeam…yBase |
| `ecriteau_ecuries` | Écriteau des écuries | 5 × 3 × 1 | 0 | bois / lettres claires | enclos est, contre la clôture côté allée, z ≈ 27 |
| `enseigne_pub` | Enseigne lumineuse du PUB | 6 × 3 × 1 | 15 | fond sombre / tubes chauds (ambre) | façade au-dessus du tonneau, au-dessus de l'emblème (≥ yg+10), z = zq+1 |

Champs communs à toutes ces pièces :
- `tuile: 3`, `son: wood`, `repli` à la couleur du fond ;
- `accroche` : la cellule du bas, au centre du panneau (ou au pied d'un poteau pour les écriteaux).

Le PUB émet le niveau 15 : il éclaire sa façade la nuit. Les tubes des lettres sont émissifs, donc la lumière se voit encore sous Solas.

### 2.4 Règles de pose (Java)

- L'enseigne se pose par `Geant.put` après le mur, et **avant** les décors qui pourraient la recouvrir.
- Aucune cellule de la pièce ne recouvre une fenêtre, un emblème ni ses quatre voisines, une tente ou une lanterne. `Geant` vérifie déjà qu'une cellule n'est pas dessinée deux fois, et le test du §9 vérifie le reste.
- **Dos au mur** pour les panneaux : chaque cellule du panneau a un bloc plein derrière elle, ou une autre cellule de la pièce. Pour les écriteaux, chaque poteau repose sur un bloc plein.
- Les lang `block.interregne.<id>` (fr et en) sont ajoutés pour chaque pièce. `KitResourcesTest` les exige déjà pour les pièces de `geants.json`.

---

## 3. Points 1 à 4 et 6 à 10 : chaque façade

### 3.1 Bazar (capture 1) — `cite/sud/Bazar.java`
- **Retrait** : l'appel `tent(c, X0 + 6, yg + 6, "turquoise")` (`Bazar.java:139`, tente et poteaux), et la rampe de x 7…12 remplacée selon le §0.5. Les tentes orange et jaune et leurs étals restent.
- **Enseigne** `BAZAR` : x 6…13, yg+6…yg+8, contre le mur z = 18.
  - L'emblème `bazar` reste au-dessus de la porte (yg+4), et sa cellule du dessus (yg+5) reste vide.
  - Le sac à dos géant (yg+9) se retrouve posé sur l'enseigne au lieu de la tente, ce qui le soutient visuellement.
  - Les fenêtres de l'étage (x 3, 4, 15, 16) ne sont pas couvertes.
- Doc : `plan-circulation.json`, entrée `bazar`, champ `pourquoi_porte_batiment` (« sous la tente centrale ») mis à jour, plus la javadoc de la classe.

### 3.2 Apothicaire (capture 2) — `cite/sud/Apothicaire.java`
- `front()` (`:114`) : enseigne au-dessus de l'auvent vert (`Auvent.pose` à f1, f1 = yg+6), x 5…12, f1+2…f1+3, z = 14.
- L'emblème pendu au bord de l'auvent (z = 16) reste devant. L'enseigne commence au-dessus du haut de son dessin (f1+1,5) : elle n'est pas masquée de face.

### 3.3 Forge (capture 3) — `cite/sud/Forge.java`
- `console()` ou `yard()` : écriteau sur pieds à l'endroit entouré, devant le pilier droit de la baie, face à la rue. Pas d'écriteau suspendu : le mur noir et la console de l'enclume sont au-dessus.
- Vérifier qu'il ne coupe ni les rayons de la rue vers l'emblème `forgeron` (`CiteSignsTest`, règle 3), ni le passage d'un lampadaire.

### 3.4 Stand de tir (capture 4) — `cite/jeux/StandDeTir.java` (le stand fermé du n° 1 ; `sud/StandDeTir` n'est pas construit)
- **Porte** : la porte simple de 1 × 2 (`Brush.door` en DOOR_X = 3, `:242`) devient la porte des autres commerces.
  - On reprend le motif de l'apothicaire et de l'armurerie : `Geant.put(c, "vantail_bois_4x5", …)` + `Brush.doubleDoor`, baie x 2…5, g+1…g+5.
  - Le mur de pierre monte à g+3, les colombages commencent à g+4 : la baie coupe une rangée de colombage, comme chez l'armurerie.
- Ce qui bouge avec la porte :
  - le banc (`X0 + 1, ZF − 1`, `:227`), qui serait dans le passage ;
  - les deux jardinières (`DOOR_X ± 1`, `:251-252`) ;
  - l'emblème `stand_de_tir` (`DOOR_X + 3, g+5`), qui passe à x = 7 (2 blocs du bord de la baie, dans les règles).
  - Le coin du maître archer (comptoir x = 6, z 12…14) ne bouge pas.
- **Plan** : `plan-circulation.json`, `stand_de_tir_a_l_arc.porte` (`[50.5, 60]`) recalculé sur le centre de la nouvelle baie si `CiteDoorsTest` l'exige.
- **Enseigne** `Stand de Tir` : x 1…9, g+7…g+9 (panneau sur 2 rangs, cimier de flèches sur le 3e). Elle tient entre l'avant-toit (plafond + 1 = g+10) et la cellule au-dessus de l'emblème.
- **Cohérence avec le mini-jeu** : rien ne change dans le volume de tir (`ANCHOR_X + 1 … LANE_FREE_END`). `JeuxBuildTest` et les GameTests du tir (11) doivent rester verts, et le chemin porte → pas de tir doit rester libre (test du §9).

### 3.5 Tour du mage (capture 6) — `cite/sud/TourDuMage.java`, `entrance()` (`:658`)
- Enseigne sous l'étoile (étoile à yg+11), au-dessus de la rune (yg+7), entre les piliers : yg+8…yg+10.
- L'emblème `mage` (yg+9) se décale (§0.6) : à côté de la baie, dans les 3 blocs et entre yg+6 et yg+10, contre le mur.
- Commerce inchangé (hors périmètre).

### 3.6 Armurerie (capture 7) — `cite/sud/AtelierArmes.java`, `front()` (`:141`)
- Enseigne au-dessus de la porte (haut de la baie : yg+5), yg+6…yg+7.
- L'emblème `armurier` (yg+7, au centre du cadre) se décale sur le côté (§0.6). Le trophée (yg+9) ne bouge pas.

### 3.7 Hôtel des ventes (capture 8) — `cite/centre/HotelDesVentes.java`
- Enseigne de 16 × 2 devant la poutre de laiton (yBeam = yg+8) et sa rangée du dessus (yBase), centrée sur `dm`.
- L'emblème `hotel_des_ventes` (aujourd'hui `dm, yBase, zf+1`) monte à yBase+2, soit 4 rangées au-dessus du haut de l'arche, la limite haute de la règle 2. Sa cellule du dessous reste donc vide.
- La bourse géante (zf−2, sous le faîtage) ne bouge pas.

### 3.8 Écuries (capture 9) — `cite/sud/Ecuries.java`, `paddocksInFront()` (`:422`)
- Écriteau dans l'enclos est, contre sa clôture côté allée, face à la rue.
- Les chevaux du pré (`site.animal(…, 29 / 32)`) gardent une case libre où apparaître : `CiteSpawnsClearTest` le vérifie.

### 3.9 Auberge (capture 10) — `cite/centre/Taverne.java`, `facade()` (`:165`)
- `PUB` sur le mur de l'aile avant, au-dessus du tonneau (sommet du tonneau ≈ yg+6) **et** au-dessus de l'emblème `taverne` (yg+8, posé en zq+5). Il ne doit pas être masqué de face, d'où une pose à yg+10 ou plus, selon la hauteur réelle du mur (cote relevée en T2a).
- Le mur derrière est un mur de colombages : les cellules du PUB ont du plein derrière elles.

---

## 4. Point 5 : livre de l'enchanteur

### 4.1 Existant
`livre_geant` (14 × 8 × 2, lumière 10) a ses pages texturées par `mat_page_texte` : 16 × 16, **répétée sur chaque cellule**. C'est ce qui donne le motif brouillon de la capture 5. Le `.bbmodel` est dans le dépôt (`art/cite-kit/bbmodel/livre_geant.bbmodel`), mais pas le script qui l'a construit. `mat_page_texte` sert aussi à `devanture_enchanteur`, `tableau_intendants` et d'autres modèles (`build3.js`, `build4.js`) : **on ne la modifie pas**.

### 4.2 Conception
- Nouvelle texture propre au livre, `mat_livre_geant_pages` (de l'ordre de 256 × 128), posée **en une seule fois** sur la face des deux pages : plus de répétition. On ouvre `livre_geant.bbmodel` dans Blockbench, on change la texture et les UV des faces de page, puis on réexporte par `KB.saveGeant('livre_geant')`. La forme et les cellules ne changent pas, donc `geants_cellules.json` ne change pas.
- Contenu :
  - parchemin uni, quelques lignes d'écriture très pâles, seulement hors des cadres ;
  - le cercle de runes, gardé à droite en haut, redessiné net ;
  - le signet rouge au centre ;
  - **« Enchantements »** en calligraphie dans le cadre du haut (page gauche) ;
  - **« de qualité supérieure »** dans le cadre du bas, à cheval sur les deux pages : « de qualité » à gauche, « supérieure » à droite, le pli de la reliure passant entre les deux mots.
- Encre sombre (brun-noir), lettrines rehaussées d'or. La lumière 10 des pages reste : le texte se lit aussi la nuit.

---

## 5. Point 9 : menu des écuries

### 5.1 Existant
- Le palefrenier passe par `ShopScreen` → `CatalogScreen` (1 558 lignes) : onglets par catégorie, avec un onglet « Tout » dès qu'il y a 2 catégories ; fiche à droite.
- Trois mises en page selon la largeur : large ≥ 470, moyenne 360…469, **étroite < 360, sans fiche** (une barre d'achat sous les articles).
- `palefrenier.json` mélange les catégories : « Chevaux » contient les 5 chevaux (index 0…4), mais aussi la selle seule (5) et les 4 armures (13…16). « Divers » contient le reste.
- Les statistiques sont dans `SudShops.HORSES` (vitesse, saut, santé, robe vanilla). La robe de l'écurie est appliquée par `Robes.dress`, et le client la reçoit par `RobeLayer.receive(entityId, coat)`.

### 5.2 Deux parties nettes (données, pas d'économie)
- `palefrenier.json` : « Chevaux » ne garde que les 5 chevaux. Selle, armures, longe, nourriture et enseigne passent dans **« Objets »**. Index, prix et rachat ne changent pas.
- `CatalogScreen` : nouveau point d'extension `protected boolean tabAll()` (vrai par défaut). `StableScreen` le met à faux, si bien que les chevaux et les objets ne se mélangent jamais dans un onglet « Tout ». Deux onglets seulement : **Chevaux**, **Objets** (+ Revendre si rachat).
- Aucun changement du système d'achat. Le prix reste dans le bouton, et l'achat reste un par clic (`Stable.maxCount`). Si une bonne présentation demandait de toucher au système d'achat, c'est une décision réservée : on la note, sans la prendre.

### 5.3 Fiche d'un cheval : aperçu 3D et statistiques
- Nouvelle classe `client/cite/StableScreen extends ShopScreen`, choisie quand `vendor == SudShops.STABLE`, là où `ShopScreen` est ouvert (payload et `openForUiShot`).
- Points d'extension ajoutés à `CatalogScreen` (protégés, sans effet par défaut) :
  - `protected int pedestal(GuiGraphics, x, y, width, CatalogEntry)` : remplace le socle de l'objet dans la fiche ;
  - `protected int sheetExtra(GuiGraphics, x, y, width, CatalogEntry)` : lignes ajoutées sous le titre ;
  - `protected int buyBarExtra(…)` : même chose pour la barre d'achat de la mise en page étroite.
- **Aperçu** : un `Horse` créé côté client (`EntityType.HORSE.create(level)`, jamais ajouté au monde). On lui applique la robe vanilla de la ligne, la selle, l'armure d'or pour l'étalon de parade (`SudShops.parade`) et la robe de l'écurie (`Robes.COATS[ligne]`, passée à `RobeLayer` sous l'id de l'entité d'aperçu). Rendu par `InventoryScreen.renderEntityInInventory`. Le cheval tourne lentement tout seul, et se fait tourner en glissant la souris sur l'aperçu. Un seul cheval par écran : il est recréé seulement quand la sélection change.
- **Statistiques**, trois lignes « icône + barre + chiffre » :
  - icônes : les sprites vanilla des effets Vitesse et Saut amélioré (`MobEffectTextureManager`) et le cœur du HUD ;
  - vitesse : `speed × 42,16` en blocs/s, une décimale (même conversion que l'attribut vanilla) ;
  - saut : hauteur en blocs, d'après la formule vanilla de la force de saut ;
  - santé : `health / 2` en cœurs ;
  - barres graduées entre le minimum et le maximum d'un cheval vanilla (vitesse 0,1125…0,3375 ; saut 0,4…1,0 ; santé 15…30), pour que le joueur compare à un cheval sauvage ;
  - infobulle au survol de chaque ligne (le chiffre et sa signification), comme le veut `malus-design` / `feedback-hud-quality`.
- **Les trois mises en page** :
  - large et moyenne : la fiche montre l'aperçu à la place du socle, puis les statistiques, puis le pied fixe (quantité, bouton prix) ;
  - **étroite** (`w < 360`, donc 1024 × 768 à l'échelle 3) : la barre d'achat devient une **carte du cheval**, avec l'aperçu à gauche (au moins 40 px), les trois barres à droite et le bouton prix dessous. Les articles se replient pour lui laisser la place. Aucune troncature, aucun chevauchement (`feedback-responsive-ui`).
- Fiche commune des menus de commerce : `mod/docs/cite-imperiale-boutiques.md` et la maquette `mod/docs/maquette-boutiques.html` sont respectées (parchemin, onglets à gauche, prix dans le bouton, abordable ou non).

### 5.4 UiShot
- Nouvelles cibles dans `UiScenarios` :
  - `boutique-palefrenier-chevaux` : onglet Chevaux, Noir de jais sélectionné ;
  - `boutique-palefrenier-parade` : l'étalon, avec l'armure et la robe ;
  - `boutique-palefrenier-objets`.
- Elles attendent `StableScreen` (`expected`, §7.3).
- Tailles : `1024x768@3` (la plus petite surface d'interface, mise en page étroite), `1280x720@2` (moyenne), `1920x1080@2` (large).

---

## 6. Points hors façade de la fiche (« Réponses de Duncan »)

### 6.1 Musique de la cité
- `Empire.save` / `load` : écrire et relire la zone avec `CityZone.save()` / `CityZone.load(tag)`, qui existent déjà (`CityZone.java:62, 76`).
- `CiteGenerator.generate` (`musique-zone.patch`, relu contre le code actuel) :
  - `MusicSync.setCityZone(server, musicZone(plan, dim, x, z))` à la création du `Job`, quelle que soit la couche ;
  - `musicZone` **réutilise `CityZone.around(...)`** (il existe désormais : `CityZone.java:38`) au lieu de recopier le calcul du patch.
- Doc : le paragraphe « Définition » de `mod/docs/musiques.md` (texte du patch) ; `MusicDebugCommand` (§0.3).
- Tests :
  - JUnit : aller-retour `save`/`load` de l'Empire avec et sans zone ;
  - JUnit : `musicZone` sur le plan réel. La zone contient l'hexagone et toutes les tours ; elle ne déborde pas de plus de `MARGIN` au-delà ; elle est centrée sur les murs et pas sur la fontaine.

### 6.2 Stand de tir : vérifier les valeurs gardées
Le code dit bien `FEE = 25` (`ArcheryGame.java:68`), `PRIME_PER_POINT = 20` (`ArcheryScores.java:27`), rouge 5, bleue 7, or 10 (`ArcheryRange.TargetKind`). Un JUnit les fige, pour qu'un futur changement soit volontaire.

### 6.3 Portail d'arène : inactif, message « bientôt »
- Aujourd'hui, un portail sans destination inscrit le joueur dans une file (« n'est pas encore ouvert. Vous êtes inscrit : place … », `PortalService.java:141`).
- **Conception** : pour le portail `arene` seulement (`PortalDefs.ARENA`), sans destination, on n'inscrit plus.
  - Le message dit : « L'arène n'est pas encore ouverte. Revenez bientôt. » Il ne contient aucun nom de lieu inventé, ni de lore.
  - Dans `PortalScreen`, la ligne de l'arène affiche « Bientôt », son bouton est inactif avec la même infobulle, et le bandeau du haut ne promet plus d'envoi automatique pour l'arène.
  - Les donjons gardent leur file.
  - Aucune nouvelle ligne d'avertissement au démarrage : les avertissements de `PortalConfig` ne portent que sur un fichier mal écrit, pas sur une destination vide.
- Tests : JUnit/GameTest `PortalService.use` sur l'arène sans destination → `Result(ok=true)`, message « bientôt », et `QUEUES.position == 0` ; cible UiShot `portails` mise à jour.

---

## 7. Correctifs restés en patch au n° 1

### 7.1 Barre « Abandonner » (`ArcheryClient.java:141-155`)
La plaque passe au-dessus de l'action bar : son bas reste au-dessus de `guiHeight - 68 - 4` (y ≈ `guiHeight - 100`). Une cible UiShot `tir-abandon` (Maj maintenue simulée, action bar factice « Temps 42 s   Score 35 ») fait la preuve aux trois tailles.

### 7.2 Sous-titre d'annonce (`ArcheryGame.java:193`)
- Le sous-titre vanilla est dessiné à l'échelle 2. « 60 secondes, 5 cibles : rouge 5, bleue 7, or 10 » fait environ 550 px d'interface, bien plus que les 341 px d'un écran 1024 × 768 à l'échelle 3.
- Nouveau sous-titre : « Rouge 5 · Bleue 7 · Or 10 ». « 60 secondes » reste dans l'action bar et le message de départ.
- Un JUnit borne la longueur : largeur estimée × 2 ≤ 320 px.

### 7.3 UiShot « faux vert » (`UiShot.java:359-369`, `UiScenarios.java`)
- Règle générale : toute cible autre que `hud` (et ses variantes sans écran) qui se termine **sans écran** est un problème, `! no screen`.
- Les cibles `boutique:<vendeur>` reçoivent un `expected` : `ShopScreen`, `StableScreen` pour le palefrenier.
- Les vendeurs sans catalogue ouvrent leur vraie fenêtre : `maitre_du_tir` → `ArcheryScreen`, `commis_entrepots` → la fenêtre des Entrepôts. Si ce n'est pas possible, la cible est refusée avec un message, plutôt que de capturer un écran vide.
- Preuve : un passage UiShot où ces deux cibles montrent leur fenêtre, et un passage volontairement cassé (cible inconnue) qui compte 1 problème.

---

## 8. Mondes : captures, visite, `Cite_test_80`

- **Monde de capture jetable** : `bash tools/cite_test_world.sh Cite_retouches2`, régénéré après chaque lot de façades à capturer. Il n'est jamais publié, et il est **supprimé à la fin** (le n° 1 a laissé `Cite_perf_apres`, qui déclenche un AVERTISSEMENT `checkEnv`).
- **`Cite_test_80`** : `bash tools/cite_test_world.sh Cite_test_80`, puis `./gradlew publishSave -Psave="Cite_test_80"`, puis commit de `mod/env/saves.json`. On le fait **une seule fois**, après le dernier commit qui change la cité.
  - Avant de le publier, vérifier dans `level.dat` : créatif et commandes autorisées (`feedback-visit-world-creative-commands`). Le monde doit montrer la nouvelle foule, les enseignes et la zone de musique (`/musique` côté client : « tu es dedans » sur la place).
- C'est aussi le **monde de visite** de Duncan : il arrive par `./gradlew syncEnv`, il n'a rien à créer.

---

## 9. Preuves : comment chaque critère de « fini » sera montré

| Critère de la fiche | Preuve | Où |
|---|---|---|
| Enseignes posées, rien ne flotte, rien n'est recouvert | Nouveau JUnit `CiteEnseignesTest` (`src/test/.../cite/build/`). Pour chaque enseigne : la structure est bâtie seule ; chaque cellule de la pièce contient la pièce ; aucune cellule n'est dessinée par un autre élément ; les panneaux ont du plein derrière, les écriteaux reposent sur du plein ; la pièce reste dans la zone cible de sa façade ; elle ne couvre ni fenêtre ni emblème ni ses voisines. Sur la cité entière (`CiteScene`) : vue depuis la rue (règle 3 de `CiteSignsTest`, factorisée). | T2 |
| Emblèmes toujours conformes | `ShopFrontSignsTest`, `CiteSignsTest`, `KitResourcesTest`, `GeantTest` verts | T2 |
| Textes exacts | JUnit qui relit `build6.js` : les 11 chaînes exactes y sont, et chaque caractère a son glyphe | T1 |
| Bazar : tente turquoise et dallage avancé retirés, porte atteignable | JUnit : aucune toile turquoise en x 7…12, z 18…24 ; `SceneWalker` de la rue jusqu'à la porte | T2 |
| Stand : porte 4 × 5, mini-jeu intact | JUnit : `vantail_bois_4x5` présent, baie de 4 × 5, chemin porte → pas de tir libre ; `JeuxBuildTest` et les 11 GameTests du tir verts | T2 |
| Toits | `CiteChecks.roofsClimb` / `roofsClosed` (inchangés, les toits ne bougent pas) ; `check_blueprints.py` lancé pour le journal (§0.1) ; `check_concepts.py` sans nouvel échec | T2 |
| Captures de jour avec Solas, même cadrage que Duncan | `CitePoses` produit des poses `93_enseigne_<bâtiment>` (distance, cap et hauteur d'œil repris de chaque capture de Duncan), dans `build/cite-shots/enseignes/poses-enseignes.txt`. `ShaderBench` (seule voie qui charge Solas : `pack=Solas…`, `configs=` un dossier avec **la seule config livrée**, `frames=1`) rend chaque pose à 6000 sur `Cite_retouches2`. | T5 |
| Capture de nuit du PUB | Même pose, temps 18000 | T5 |
| Captures relues | Chaque image est ouverte et relue par l'agent : texte lisible, aucune lettre manquante, rien qui flotte, lumière du PUB visible, aucun damier ni texture manquante. Plans rapprochés, de dos et en coupe (`feedback-build-meticulous`) : RouteShot sans shader, suffisant pour la géométrie. | T5 |
| Menu des écuries à 3 échelles | UiShot `boutique-palefrenier-*` à `1024x768@3`, `1280x720@2`, `1920x1080@2` : 0 problème de mise en page, `StableScreen` attendu, aperçu et barres visibles à l'œil sur chaque image | T3 |
| Build, JUnit, GameTests, `checkEnv` | Contrôle final : `./gradlew build`, `./gradlew test`, `tools/gametest_repete.sh 3`, `./gradlew checkEnv` sans PROBLÈME | T6 |
| Monde de visite et `Cite_test_80` | §8 : `saves.json` commité, `syncEnv` le télécharge, `level.dat` vérifié | T6 |
| Rapport avant/après | Pour chaque point : capture de Duncan (avant) et capture Solas (après), plus ce qui reste | rapport |
| Musique | JUnit Empire et `musicZone` ; dans `Cite_test_80`, `/musique` dit « dedans » sur la place (capture du chat) | T4, T6 |
| Portail | JUnit/GameTest « bientôt », UiShot `portails` | T4 |
| Correctifs du n° 1 | UiShot `tir-abandon` ; JUnit du sous-titre ; UiShot faux vert (vrai et cassé exprès) | T4 |

« Fini » ne veut pas dire « testé en jeu par un humain » : le rapport le dit, avec un kit de visite court pour Duncan.

---

## 10. Découpage en tâches et ordre

```
T0  merge origin/main, base verte, Blockbench joignable ? ──┬─> T2a cotes + geants.json + lang + poses Java sur béton de repli + tests
                                                             ├─> T3  menu des écuries (StableScreen, catalogue, UiShot)
                                                             └─> T4  musique + Empire, portail, correctifs tir, UiShot faux vert, MusicDebugCommand, pack.toml
T2a ─> T1  Blockbench : build6.js (police, panneau, écriteau, néon), 9 pièces + livre retexturé (un seul Blockbench : séquentiel)
T1 + T2a ─> T2b  ajustements de pose après export (cellules réelles), tests verts
T2b + T3 + T4 ─> T5  captures (monde jetable, ShaderBench Solas jour/nuit, RouteShot de près, UiShot), relecture, corrections
T5 ─> T6  dernier commit cité ─> Cite_test_80 régénéré + publié, contrôle complet, checkEnv, nettoyage, rapport
```

**Propriété des fichiers** (une tâche à la fois par fichier, parmi celles qui tournent en parallèle) :
- **T1** : `art/cite-kit/**`, `assets/interregne/{models,blockstates,textures}/**` des nouvelles pièces et du livre, `geants_cellules.json`.
- **T2** : `geants.json`, `lang/*.json` (clés des pièces), les 8 fichiers de bâtiments (`sud/Bazar`, `Apothicaire`, `Forge`, `TourDuMage`, `AtelierArmes`, `Ecuries`, `jeux/StandDeTir`, `centre/HotelDesVentes`, `centre/Taverne`), `plan-circulation.json`, les tests de la cité, `CitePoses`.
- **T3** : `CatalogScreen` (points d'extension seulement), `ShopScreen` (choix de la classe), `StableScreen` (nouveau), `palefrenier.json`, les cibles `boutique-palefrenier-*` de `UiScenarios`.
- **T4** : `Empire`, `CiteGenerator`, `musiques.md`, `MusicDebugCommand`, `PortalService`, `PortalScreen`, `ArcheryClient`, `ArcheryGame` (sous-titre), `UiShot`, et les autres cibles de `UiScenarios`. **`UiScenarios` est partagé avec T3** : T4 y fait ses changements en premier et commite, puis T3 ajoute ses cibles.
- **T6** : `mod/env/saves.json`, `launcher/` (index).

**Tâches lourdes** : toutes via `heavy.sh`, une seule à la fois par tâche. Au plus un client par preuve visuelle, avec toutes ses cibles. GameTests : un passage par tâche, 3 passages au contrôle final.

---

## 11. Risques

- **Blockbench injoignable** : les tâches Java avancent sur le béton de repli. On le signale tout de suite, sans repli par script.
- **Lisibilité à distance** : 7 px de lettre par bloc, à 20 blocs, c'est juste. On préfère deux lignes à une police trop fine. La relecture des captures tranche, et on retouche si une lettre bave sous Solas.
- **Collisions avec les emblèmes** (§0.6) : les tests d'emblème restent l'arbitre. Un décalage qui les casse ne passe pas.
- **Tambour de la tour du mage** (§0.7) : contrôle « dos au mur » sur chaque cellule.
- **Nuit et lumière sous Solas** : `light_emission` peut paraître moins vif sous un shader. La lumière 15 du bloc assure au moins l'éclairage du mur. Si les tubes paraissent éteints sur la capture, on règle l'émission et on le signale.
- **Merge de `main`** : `UiShot` et `UiScenarios` sont modifiés des deux côtés. On garde la fermeture du client (`quit`) et `ArrierePlan.redimensionner`.
- **Rampe du bazar** (§0.5) : accès vérifié par `SceneWalker`.
- **Mise en page étroite du menu** : c'est la plus contrainte. La carte du cheval passe avant la grille d'objets.
- **Budget de 6 h** : si le temps manque, on renonce dans cet ordre, jusqu'à la limite fixée par la fiche : le glissement à la souris sur l'aperçu (la rotation automatique reste), puis les icônes peintes secondaires. Les textes, les captures et `Cite_test_80` ne sont jamais sacrifiés.

---

## 12. Hors périmètre (rappel)

Ce que vend le mage et le chantier RPG ; refaire un bâtiment au-delà de la zone entourée ; vieilles sauvegardes ; push, PR, merge ; destination réelle du portail d'arène ; arc géant, lisibilité des Entrepôts depuis l'axe, bannières restantes (questions du n° 1 non reprises par la fiche).
