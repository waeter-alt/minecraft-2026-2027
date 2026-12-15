# Cité impériale — concept de chaque boutique et service

Chantier A (`cite-plan-logique`), critère 4 de la fiche. **Proposition soumise à Duncan : rien de ce qui suit n'est construit**, la reconstruction se fait en B, après son go.

Une page par boutique ou service, soit 15 pages. Le tableau des groupes est retiré du plan pour l'instant (Duncan, 2026-12-03) : sa page est supprimée. L'hôtel de ville est exclu : c'est une hutte MineColonies posée par Duncan.

## Le parti pris

Chaque page répond à une seule question : **quel aspect fait comprendre au joueur, de loin, ce que vend ce bâtiment ?**

- **Le bâtiment est l'enseigne.** Une boutique n'est jamais « une maison avec un panneau ». L'enseigne est grande, souvent l'élément principal de la façade.
- **Le toit rouge est réservé aux maisons.** Chaque boutique a sa couleur et sa forme.
- **Parti pris caricatural.** Les exemples de Duncan donnent le ton : la banque en temple romain austère, le casino moderne avec ses néons qui clignotent.
- **Ses références 09 à 11 sont une inspiration, jamais un modèle à copier** : la façade-visage d'une boutique de masques, la cible géante traversée d'une flèche, la maison en forme de coffre. Aucune page ne reprend l'une de ces trois idées.

Conventions des pages :
- **Rôle** : repris mot pour mot de `cite-imperiale-batiments.md`, sans lore ajouté. `check_concepts.py` le vérifie.
- **Tailles** : en blocs, ordres de grandeur. L'emprise reste celle du plan (`plan.json`), sauf déplacement décidé dans le plan logique.
- **Matériaux** : les blocs du kit (`data/interregne/cite_kit/kit.json`) ou des `Palettes` sont nommés par leur id. Le reste est noté « à modéliser » : c'est du travail Blockbench pour B.
- **Effets** : on s'en tient aux particules et lumières vanilla nommées (fumée, lave, enchantement, portail…). Aucune couleur de repère nouvelle n'est inventée. La couleur de la banque est une question ouverte.
- **Croquis** : vue isométrique de volume et de couleur, à la même échelle pour tous (9 px par bloc), avec un personnage de 2 blocs et une flèche « entrée ». La façade est toujours le côté gauche du croquis ; à droite, la même façade vue de face depuis la rue, à la même échelle, pour lire l'enseigne. Ce n'est pas un modèle : il fixe la silhouette, les couleurs et la taille de l'enseigne, rien de plus. Les croquis sont produits par `mod/tools/cite_imperiale/croquis_iso.py` depuis `concepts.json`.

Rappel commun à toutes les pages pour B : **les devantures `devanture_armurier`, `devanture_casino`, `devanture_enchanteur`, `devanture_forgeron`, `devanture_hotel_des_ventes` et `devanture_joaillier` font partie des 15 blocs sans modèle en jeu** (cubes violet et noir, fiche §B). Leur cause est à trouver avant de modéliser quoi que ce soit de neuf.

Sommaire : [Banque](#1-banque-impériale--banque_imperiale) · [Hôtel des Ventes](#2-hôtel-des-ventes--hotel_des_ventes) · [Casino](#3-casino--casino) · [Taverne](#4-taverne-auberge--taverne_auberge) · [Forge](#5-forge--forge) · [Écuries](#6-écuries--ecuries) · [Atelier d'armes](#7-atelier-darmes--atelier_d_armes) · [Tour du mage](#8-tour-du-mage--tour_du_mage) · [Enchanteur](#9-enchanteur--enchanteur) · [Apothicaire](#10-apothicaire--apothicaire) · [Bazar](#11-bazar--bazar) · [Bijouterie](#12-bijouterie--bijouterie) · [Stand de tir](#13-stand-de-tir-à-larc--stand_de_tir_a_l_arc) · [Marché](#14-étals-de-la-fontaine--etals_de_la_fontaine) · [Église](#15-église-et-clocher-portails--eglise_et_clocher_portails)

---

## 1. Banque impériale — `banque_imperiale`

### 1. Rôle
Guichets pour déposer / retirer des Couronnes

### 2. Ce qui le fait reconnaître de loin
Un temple romain caricatural, blanc et austère, avec une pièce d'or géante au fronton : le seul bâtiment de la ville tout en colonnes.

### 3. Silhouette
- Podium de 3 blocs de haut, avec des marches sur toute la largeur de la façade.
- Six colonnes rondes de 10 blocs, en portique devant une cella aveugle.
- Entablement épais, puis un fronton triangulaire peu pentu (5 blocs de haut sur 25 de large).
- Pas de fenêtre en façade, pas de cheminée, pas d'auvent : l'austérité fait partie du message.

### 4. Couleurs et matériaux
- Marbre blanc et pierre claire : colonnes, cella, fronton (à modéliser : marbre, fût de colonne, chapiteau). En attendant, `crepi_blanc` et `pierre_taillee`.
- Couverture en dalles de pierre claire, presque plate (à modéliser).
- Or pour la pièce du fronton et les filets de l'entablement.
- Bronze sombre pour la porte.

### 5. Enseigne
La **pièce d'or géante** au centre du fronton, environ 5 × 5 blocs pour tenir dans ses 5 blocs de haut. Le kit a déjà `enseigne_piece`, mais en petit : il faut une version géante. Le fronton entier (25 × 5) sert de cadre à l'enseigne.

### 6. Entrée
Une porte de bronze haute (5 × 7), centrée sur la façade, au fond du portique, en haut des marches du podium. Elle regarde l'anneau de la fontaine (plan logique, `regarde: anneau_fontaine`).

### 7. Effet
Particules de repère prévues par l'idée « bâtiments repères » (mémoire `landmark-particles`). Leur teinte n'est pas choisie : c'est une question à Duncan, aucune n'est proposée ici. Le croquis n'en montre donc aucune.

### 8. Croquis
![Croquis de la banque impériale](img/concepts/banque_imperiale.png)

### 9. Ce qui existe déjà
- Structure `centre/Banque.java` (ailes et `Toiture`), palette `PIERRE_NOBLE` avec un toit `ARDOISE`.
- Devanture `devanture_banque`, vendeur `banquier`, coffre `data/interregne/bank_vault.json`.
- **Depuis B2b (2026-12-09)** : Temple sur podium (`centre/Banque.java`, sans `Toiture`) : marches, portique à colonnes (`colonne_fut`, `colonne_chapiteau`, `marbre`), fronton, `piece_or_geante` au fronton, double porte `porte_sombre` au fond du portique (`porte_batiment` [78.5, 4]). Pas de particules (Q9). Captures : `img/cite-b2b/vues/` et `img/cite-b2b/coupes/`.

### 10. Ce qu'il faut en B
- Refaire la structure en temple : podium, portique, cella, fronton. Elle quitte `Toiture` : un fronton n'a pas d'ailes, ce qui supprime aussi ses défauts de pignon.
- Blocs Blockbench : fût et chapiteau de colonne, marbre, dalle de couverture, pièce géante (assemblage de tuiles ou rendu de block entity, question 5 du plan logique).
- Particules de repère, une fois la teinte choisie.

---

## 2. Hôtel des Ventes — `hotel_des_ventes`

### 1. Rôle
L'Empire rachète n'importe quel objet à prix fixe et le revend plus cher

### 2. Ce qui le fait reconnaître de loin
Une grande halle ouverte sur la place, avec une bourse géante, pleine de pièces d'or, suspendue au-dessus de l'arche.

### 3. Silhouette
- Halle profonde : un mur de fond plein, et une façade entièrement ouverte sur quatre piliers de bois.
- Grand toit à deux pentes, pignon sur la place, charpente apparente sous le débord.
- Un petit lanternon d'horloge sur le faîte.

### 4. Couleurs et matériaux
- Bleu nuit pour le mur de fond et le lanternon (crépi bleu nuit, à modéliser).
- Laiton pour la poutre de rive et les cerclages (à modéliser).
- Bois sombre pour les piliers et la charpente (`colombage_droit`).
- Couverture en ardoise bleutée (`tuile_ardoise`, ou une variante bleue à modéliser).

### 5. Enseigne
La **bourse géante** (choix de Duncan, 2026-12-03, à la place du marteau de commissaire-priseur) : un sac de cuir doré d'environ 9 blocs de large et 11 de haut avec son col, noué d'un cordon rouge sombre, d'où dépassent deux pièces d'or. Elle pend à une corde sous le faîte, dans le pignon ouvert, au-dessus de l'entrée, en or sur la charpente sombre. L'horloge du lanternon (cadran de 4 blocs) complète l'ensemble.

### 6. Entrée
Toute la façade est une grande arche ouverte entre les piliers. Le comptoir du commissaire-priseur est visible depuis la place, dans l'axe de la halle.

### 7. Effet
Pas de particules. Le soir, des lanternes (`lanterne_suspendue`) éclairent le comptoir sous la charpente.

### 8. Croquis
![Croquis de l'Hôtel des Ventes](img/concepts/hotel_des_ventes.png)

### 9. Ce qui existe déjà
- Structure `centre/HotelDesVentes.java` (ailes et `Toiture`), palette `COLOMBAGES` : son toit actuel est en tuile rouge, comme celui des maisons.
- Devanture `devanture_hotel_des_ventes`, qui fait partie des blocs sans modèle en jeu.
- Vendeur `commissaire_priseur`, catalogue `cite_shops/commissaire_priseur.json`, service de rachat `cite_services/rachat.json` (`AuctionHouse`, `ResaleStock`).
- **Depuis B2b (2026-12-09)** : Halle ouverte (`centre/HotelDesVentes.java`) : arche sans porte (`entree_ouverte`), `bourse_geante` tenue par des chaînes sous le pignon, toit bleu. Captures : `img/cite-b2b/vues/` et `img/cite-b2b/coupes/`.

### 10. Ce qu'il faut en B
- Refaire la structure en halle ouverte : la toiture à ailes disparaît.
- Blocs Blockbench : bourse géante (sac, cordon, pièces d'or), cadran d'horloge, crépi bleu nuit, poutre de laiton.
- Le stock initial de l'Hôtel des Ventes est déjà au programme de B (fiche).

---

## 3. Casino — `casino`

### 1. Rôle
Parier ses Couronnes, avec un gros lot : du stuff très rare (objets uniques de RPG Series)

### 2. Ce qui le fait reconnaître de loin
Une façade noire et « moderne », barrée d'un immense panneau violet cerclé d'ampoules qui clignotent : la seule devanture lumineuse de la ville.

### 3. Silhouette
- Grand cube à toit plat, sans pente : il tranche avec tout le reste de la ville.
- Le panneau lumineux dépasse du toit, comme une façade de cinéma.
- Un dais lumineux avance au-dessus de l'entrée, sur deux poteaux dorés.
- Deux dés géants (4 × 4 × 4) posés de part et d'autre de la porte.

### 4. Couleurs et matériaux
- Noir pour les murs (à modéliser : un crépi noir laqué).
- Violet profond pour l'acrotère du toit plat.
- Or pour le cadre du panneau, le dais et ses poteaux (`lustre_dore` à l'intérieur).
- Un bandeau néon cyan sur toute la largeur de la façade (à modéliser, bloc lumineux).
- Blanc et noir pour les dés.

### 5. Enseigne
Le **panneau** de 31 × 10 blocs : fond violet, cadre doré cerclé d'ampoules, et le nom du casino en lettres géantes. Le nom est « Kirri's Casino » (`cite-imperiale-jeux.md`).

### 6. Entrée
Double porte sombre de 5 blocs, centrée, sous le dais lumineux de 13 blocs de large, entre les deux dés.

### 7. Effet
Les ampoules du cadre clignotent en alternance : c'est l'effet demandé par Duncan. Le bandeau néon reste allumé jour et nuit.

### 8. Croquis
![Croquis du casino](img/concepts/casino.png)

### 9. Ce qui existe déjà
- Structure `jeux/CasinoImperial.java` : toit actuel en tuile rouge et en ardoise.
- Devanture `devanture_casino`, qui fait partie des blocs sans modèle en jeu.
- Vendeur « Changeur du casino » (`croupier`, `ChangeurBehaviour`), catalogue `cite_shops/croupier.json`.
- Les jeux sont les blocs du mod Kirri's Casino (`cite-imperiale-jeux.md`). `machine_a_sous`, `table_jeu` et `roue_roulette` ne sont plus posés.
- **Depuis B2b (2026-12-09)** : `jeux/CasinoImperial.java` : panneau `nom_casino` violet cadré d'or sur dais doré à deux poteaux, `ampoule_casino` en deux phases (clignotement en code, `Ampoules`), dés géants, double porte de 5 à guichet (`vantail_*`). Le dais a 3 rangs de profondeur, et non 4 : avec 4, depuis l'entrée de la parcelle, il cachait entièrement le nom géant (correctif du 2026-12-09). Le `neon_cyan` éclaire enfin (lumière 15). Captures : `img/cite-b2b/vues/` et `img/cite-b2b/coupes/`.

### 10. Ce qu'il faut en B
- Refaire l'enveloppe en cube à toit plat avec le panneau en façade ; l'intérieur (jeux du mod) ne change pas.
- Blocs Blockbench : ampoule (allumée et éteinte, pour le clignotement), néon, crépi noir, lettres du nom, face de dé.
- Clignotement : un bloc qui alterne entre deux états, sur un minuteur. C'est du code, à chiffrer en B.

---

## 4. Taverne-auberge — `taverne_auberge`

### 1. Rôle
Lieu de rendez-vous, plats à effets, lits

### 2. Ce qui le fait reconnaître de loin
Un tonneau géant couché forme le porche, et une chope de bière géante, mousse comprise, pend à l'angle de la façade.

### 3. Silhouette
- Maison haute de trois à quatre étages, à soubassement de pierre et étages de bois sombre.
- Grand toit à deux pentes, faîtage parallèle à la façade, et une cheminée de pierre.
- Le tonneau (8 blocs de diamètre) avance de 6 blocs sur la rue : on entre par son fond ouvert.

### 4. Couleurs et matériaux
- Soubassement en pierre (`pierre_taillee`, `soubassement_pierre_moussue`).
- Étages en bois sombre (`colombage_brun`, `plancher`).
- Couverture en bardeaux bruns (`tuile_brune`).
- Tonneau en douelles de chêne cerclées de fer (le kit a `tonneau_couche`, à refaire en géant).
- Chope ambrée à mousse blanche.

### 5. Enseigne
La **chope géante** : 5 blocs de diamètre, 7 de haut, accrochée en potence à l'angle de la façade. Le tonneau-porche est la seconde enseigne. Le kit a `enseigne_chope`, à agrandir.

### 6. Entrée
Par le tonneau : un passage de 4 × 4 au centre de la façade, sous la chope.

### 7. Effet
Fumée de cheminée (particules de feu de camp vanilla). Deux lanternes (`lanterne_rue`) de part et d'autre du tonneau.

### 8. Croquis
![Croquis de la taverne-auberge](img/concepts/taverne_auberge.png)

### 9. Ce qui existe déjà
- Structure `centre/Taverne.java` (ailes et `Toiture`), palette `COLOMBAGES` avec crépi ocre : toit actuel en tuile rouge.
- Devanture `devanture_taverne`, vendeur `aubergiste` (`boutiques/Aubergiste.java`), catalogue `cite_shops/aubergiste.json`.
- **Depuis B2b (2026-12-09)** : `centre/Taverne.java` : entrée en tonneau (`tonneau_geant`), `chope_geante` en potence, double porte cloutée du kit (`Palettes.PORTE`) au fond du tonneau (`porte_batiment` [-78.5, 4]). Captures : `img/cite-b2b/vues/` et `img/cite-b2b/coupes/`.

### 10. Ce qu'il faut en B
- Garder la structure à ailes, passer la couverture en `tuile_brune` et ajouter le tonneau-porche. Les défauts de pignon de `Toiture` se corrigent dans la passe des toits.
- Blocs Blockbench : tonneau géant (douelle, cerclage), chope géante.

---

## 5. Forge — `forge`

### 1. Rôle
Réparation payante en Couronnes et forges en libre-service

### 2. Ce qui le fait reconnaître de loin
Une très grande cheminée de briques sombres qui fume et crache des étincelles, au-dessus d'un bâtiment bas et noir dont la baie ouverte laisse voir le feu.

### 3. Silhouette
- Bâtiment bas et massif (8 blocs aux murs), toit à faible pente.
- Cheminée carrée de 5 × 5 qui monte à 22 blocs : le point le plus haut de son quartier.
- Une large baie ouverte de 12 × 6 en façade, sur la forge allumée.
- Enclume et marteau géants posés sur une console au-dessus de la baie.

### 4. Couleurs et matériaux
- Pierre noire pour les murs (à modéliser, une pierre volcanique sombre).
- Briques sombres pour la cheminée (à modéliser, plus sombres que `brique_cheminee`).
- Ardoise pour la couverture (`tuile_ardoise`).
- Fer gris pour l'enclume, acier clair pour le marteau, orange de braise dans la baie.

### 5. Enseigne
L'**enclume géante** (11 × 4 blocs) et son **marteau** (7 blocs de long), au-dessus de la baie, sur toute sa largeur. Le kit a `enseigne_enclume`, à agrandir.

### 6. Entrée
La baie entière : on entre de plain-pied, face au feu, au centre de la façade.

### 7. Effet
Fumée en haut de la cheminée, étincelles de lave vanilla autour du sommet et devant la baie. La lueur de la braise éclaire la rue la nuit.

### 8. Croquis
![Croquis de la forge](img/concepts/forge.png)

### 9. Ce qui existe déjà
- Structure `sud/Forge.java` : toit actuel en tuile rouge et en tuile brune.
- Devanture `devanture_forgeron`, qui fait partie des blocs sans modèle en jeu.
- Vendeur `forgeron`, catalogue `cite_shops/forgeron.json`, réparation par `SudShops.Smith` (le service `services/Forge.java` et `cite_services/forge.json` sont retirés depuis la réduction 80 %).
- **Depuis B2b (2026-12-09)** : `sud/Forge.java` : baie ouverte sans porte (`entree_ouverte`), `enclume_geante` et `marteau_geant` au-dessus, cheminée carrée de 22 blocs qui fume. Correctif du 2026-12-09 : la console de brique passe de 4 à 2 rangs et monte d'un bloc, au niveau de l'égout du toit. L'enclume y est posée et dépasse d'un rang vers la rue, et le marteau dépasse de l'enclume d'un rang. Avant, depuis l'entrée, on ne voyait que le dessous de la console. Captures : `img/cite-b2b/vues/` et `img/cite-b2b/coupes/`.

### 10. Ce qu'il faut en B
- Refaire la structure : bâtiment bas, baie ouverte, cheminée géante.
- Blocs Blockbench : enclume géante, marteau géant, pierre noire, brique sombre.
- Le plan logique rapproche la forge de l'axe sud : à refaire à son nouvel emplacement.

---

## 6. Écuries — `ecuries`

### 1. Rôle
5 chevaux à acheter en Couronnes, chacun avec ses stats et son skin ; le cheval de parade est le plus fort

### 2. Ce qui le fait reconnaître de loin
Une longue grange de bois clair, une tête de cheval géante en enseigne sur le pignon, un fer à cheval doré au-dessus de la grande porte, et l'enclos devant, côté rue.

### 3. Silhouette
- Grange longue et basse (36 × 14), toit à deux pentes, faîtage parallèle à la rue.
- Grande porte charretière de 8 × 7 au centre.
- Enclos de 12 × 10 en façade, avec ses bottes de foin : on voit les chevaux depuis la rue.

### 4. Couleurs et matériaux
- Bois clair pour la grange (à modéliser : bardage de bois clair).
- Couverture couleur paille (à modéliser : chaume ou bardeau doré).
- Porte en bois plus sombre, fer à cheval en or.
- Clôtures de bois (`rambarde`), foin.

### 5. Enseigne
La **tête de cheval** de profil, 8 × 8 blocs, à l'angle du pignon. Le **fer à cheval doré** (5 blocs) surmonte la porte. Le kit a `enseigne_fer_a_cheval`, à agrandir.

### 6. Entrée
La porte charretière, centrée. Le plan logique tourne la façade vers l'axe sud.

### 7. Effet
Aucun. Ce sont les chevaux de l'enclos qui animent la façade.

### 8. Croquis
![Croquis des écuries](img/concepts/ecuries.png)

### 9. Ce qui existe déjà
- Structure `sud/Ecuries.java` : toit actuel en tuile rouge.
- Devanture `devanture_ecuries`, vendeur `palefrenier`, catalogue `cite_shops/palefrenier.json`, vente par `SudShops` (`services/Stables.java` et `cite_services/chevaux.json` sont retirés depuis la réduction 80 %).
- **Depuis B2b (2026-12-09)** : `sud/Ecuries.java` : porte charretière seule (porte latérale supprimée), `tete_cheval_geante` et `fer_cheval_geant`, toit de `chaume`. Correctif du 2026-12-09 : la tête est décalée de 2 blocs, pour que son encolure repose sur le faîtage. Avant, elle flottait à côté du pignon. Captures : `img/cite-b2b/vues/` et `img/cite-b2b/coupes/`.

### 10. Ce qu'il faut en B
- Changer la couverture et ajouter l'enclos en façade. Si la rotation de façade change la largeur (contrôle 10 du plan logique), refaire la structure.
- Blocs Blockbench : tête de cheval géante, fer à cheval géant, bardage clair, couverture paille.
- Les 5 textures de chevaux sont déjà au programme de B (fiche).

---

## 7. Atelier d'armes — `atelier_d_armes`

### 1. Rôle
Vend le stuff des classes physiques : guerrier, assassin, paladin, archer… Atelier d'artisan : mannequins, cuir, métal, forge, armures exposées

### 2. Ce qui le fait reconnaître de loin
Deux épées géantes croisées sur un bouclier, accrochées au pignon, au-dessus d'une vitrine de mannequins en armure.

### 3. Silhouette
- Atelier à deux niveaux, pignon sur rue.
- Pignon haut et pointu, qui sert de fond au bouclier.
- Longue vitrine au rez-de-chaussée, et deux mannequins armés dehors, de part et d'autre.

### 4. Couleurs et matériaux
- Soubassement en pierre grise (`pierre_taillee`).
- Étage en cuir et bois (à modéliser : peaux tendues).
- Couverture en ardoise gris-acier (`tuile_ardoise`).
- Acier clair pour les lames, gardes dorées, bouclier bleu acier.

### 5. Enseigne
Les **épées croisées sur le bouclier** : bouclier de 8 blocs de diamètre, lames de 14 blocs, sur toute la hauteur du pignon. Le kit a `enseigne_epee`, à agrandir.

### 6. Entrée
Porte de 4 × 5 à droite de la vitrine. Avec la règle « porte centrée sur la façade », soit la vitrine passe des deux côtés de la porte, soit la porte décentrée est justifiée dans le plan logique (`porte_decentree`).

### 7. Effet
Aucun.

### 8. Croquis
![Croquis de l'atelier d'armes](img/concepts/atelier_d_armes.png)

### 9. Ce qui existe déjà
- Structure `sud/AtelierArmes.java` : toit actuel en tuile rouge et en tuile brune.
- Devanture `devanture_armurier`, qui fait partie des blocs sans modèle en jeu.
- Vendeur `armurier`, catalogue `cite_shops/armurier.json`, mannequins `mannequin_armure` (lui aussi sans modèle en jeu).
- **Depuis B2b (2026-12-09)** : `sud/AtelierArmes.java` : `trophee_armes` (bouclier et épées croisées) en façade, porte centrée (Q14), vitrine des deux côtés. Captures : `img/cite-b2b/vues/` et `img/cite-b2b/coupes/`.

### 10. Ce qu'il faut en B
- Changer la couverture, monter le pignon, ajouter la vitrine et les mannequins extérieurs.
- Blocs Blockbench : bouclier géant, lame géante, garde, peau tendue.

---

## 8. Tour du mage — `tour_du_mage`

### 1. Rôle
Vend le stuff des différentes classes de magie. Ambiance tailleur fantastique : tissus, bois, dominante violette

### 2. Ce qui le fait reconnaître de loin
Une tour violette légèrement torse, coiffée d'un chapeau de mage pointu et étoilé, autour de laquelle flottent des cristaux.

### 3. Silhouette
- Tour ronde de 16 blocs de diamètre, en trois tambours légèrement décalés : elle a l'air de se tordre.
- Large bord de chapeau, puis un cône pointu de 16 blocs.
- Trois cristaux en lévitation autour du dernier tambour.

### 4. Couleurs et matériaux
- Violet pour la tour (à modéliser : pierre ou crépi violet).
- Couverture en tuile violette (`tuile_violette`), avec des étoiles dorées.
- Cristaux cyan, porte violet sombre, rune bleu pâle.

### 5. Enseigne
Le **chapeau pointu** est l'enseigne : 19 blocs de diamètre au bord, 16 de haut. Une **étoile dorée** de 5 blocs surmonte la porte. Le kit a `enseigne_etoile`, à agrandir.

### 6. Entrée
Porte en ogive de 4 × 6, centrée face au chemin, avec une rune lumineuse au-dessus. Une allée directe la relie au chemin : c'est la correction de l'anomalie 05 (tour sans accès).

### 7. Effet
Particules d'enchantement vanilla qui montent autour des cristaux ; la rune et les cristaux émettent de la lumière.

### 8. Croquis
![Croquis de la tour du mage](img/concepts/tour_du_mage.png)

### 9. Ce qui existe déjà
- Structure `sud/TourDuMage.java`, déjà en `tuile_violette`.
- Devanture `devanture_mage`, vendeur `mage`, catalogue `cite_shops/mage.json` (avec l'Orbe d'Oblivion), `livre_flottant` (sans modèle en jeu), `arbre_du_mage` dans `plan-boutiques.json`.
- **Depuis B2b (2026-12-09)** : `sud/TourDuMage.java` : chapeau pointu, `etoile_geante` à 8 branches, `cristal_flottant` autour de la tour. Captures : `img/cite-b2b/vues/` et `img/cite-b2b/coupes/`.

### 10. Ce qu'il faut en B
- Reprendre la structure : tambours décalés, bord de chapeau, cristaux, porte face à l'allée.
- Blocs Blockbench : cristal flottant, étoile géante, rune lumineuse.

---

## 9. Enchanteur — `enchanteur`

### 1. Rôle
Vend des enchantements vanilla ; tables d'enchantement utilisables

### 2. Ce qui le fait reconnaître de loin
Un livre géant grand ouvert couvre toute la façade, au-dessus de la porte, et ses pages luisent.

### 3. Silhouette
- Maison étroite et haute (14 de large), pignon sur rue.
- Le livre ouvert, 14 × 8, occupe tout le haut de la façade, en léger relief.

### 4. Couleurs et matériaux
- Bleu nuit pour les murs (à modéliser : crépi bleu nuit).
- Corniche dorée.
- Couverture en ardoise (`tuile_ardoise`).
- Couverture du livre en cuir bordeaux, pages crème lumineuses, tranchefile dorée.

### 5. Enseigne
Le **livre ouvert**, 14 × 8 blocs. Le kit a `enseigne_livre`, à agrandir.

### 6. Entrée
Porte de 4 × 4 centrée sous le livre.

### 7. Effet
Particules d'enchantement vanilla qui s'envolent des pages ; les pages émettent de la lumière.

### 8. Croquis
![Croquis de l'enchanteur](img/concepts/enchanteur.png)

### 9. Ce qui existe déjà
- Structure `sud/Enchanteur.java`, déjà en ardoise.
- Devanture `devanture_enchanteur`, qui fait partie des blocs sans modèle en jeu.
- Vendeur `enchanteur`, catalogue `cite_shops/enchanteur.json`, `ruelle_enchanteur` dans `plan-boutiques.json`.
- **Depuis B2b (2026-12-09)** : `sud/Enchanteur.java` : `crepi_bleu_nuit`, corniche dorée, `livre_geant` (pages lumineuses) sur le haut de la façade, devanture au-dessus de la porte dans la variante de la ville (capture 05). Captures : `img/cite-b2b/vues/` et `img/cite-b2b/coupes/`.

### 10. Ce qu'il faut en B
- Ajouter le livre en façade et passer les murs en bleu nuit.
- Blocs Blockbench : livre géant en tuiles (couverture, pages lumineuses, tranchefile), crépi bleu nuit.

---

## 10. Apothicaire — `apothicaire`

### 1. Rôle
Vend potions et ingrédients ; alambics utilisables

### 2. Ce qui le fait reconnaître de loin
Une énorme fiole verte bouchée, posée sur le toit en terrasse, qui laisse échapper des bulles.

### 3. Silhouette
- Maison basse à toit-terrasse, pour porter la fiole.
- Fiole ronde de 9 blocs de diamètre, col de 4 blocs, bouchon de liège.
- Auvent vert en façade, avec des bottes d'herbes suspendues.

### 4. Couleurs et matériaux
- Soubassement en pierre (`pierre_taillee`), étage en crépi vert sauge (à modéliser).
- Terrasse en dalles sombres.
- Fiole en verre vert (à modéliser : verre teinté de la fiole géante), bouchon de liège.
- Vitrine de verre coloré turquoise, herbes séchées vertes.

### 5. Enseigne
La **fiole géante** du toit, 9 × 14 blocs. Le kit a `enseigne_fiole` et `pot_geant` : la fiole est leur version géante.

### 6. Entrée
Porte de 4 × 5 sous l'auvent. Même remarque de centrage que l'atelier d'armes.

### 7. Effet
Bulles qui montent du col de la fiole (particules vanilla d'effet de potion).

### 8. Croquis
![Croquis de l'apothicaire](img/concepts/apothicaire.png)

### 9. Ce qui existe déjà
- Structure `sud/Apothicaire.java`, palette `COLOMBAGES` : toit actuel en tuile rouge.
- Devanture `devanture_apothicaire`, vendeur `apothicaire`, catalogue `cite_shops/apothicaire.json`, `pot_geant`.
- **Depuis B2b (2026-12-09)** : `sud/Apothicaire.java` : `fiole_geante` sur le toit, `herbes_sechees`, porte centrée (Q14). Captures : `img/cite-b2b/vues/` et `img/cite-b2b/coupes/`.

### 10. Ce qu'il faut en B
- Passer au toit-terrasse, poser la fiole, ajouter l'auvent et les herbes.
- Blocs Blockbench : fiole géante (panse, col, bouchon), herbes suspendues, crépi vert sauge.
- Le plan logique rapproche l'apothicaire de l'axe sud.

---

## 11. Bazar — `bazar`

### 1. Rôle
Articles courants : sacs à dos (Sophisticated Backpacks, déjà dans le pack), objets moddés, objets utiles

### 2. Ce qui le fait reconnaître de loin
Trois tentes rayées multicolores qui débordent sur la rue, et un sac à dos géant accroché au-dessus de la tente centrale.

### 3. Silhouette
- Bâtiment ocre en retrait, dont les tentes avancent de 7 blocs sur la rue.
- Trois tentes à deux pentes, la centrale plus haute.
- Le sac à dos géant (7 × 8) dépasse du toit.
- Des ballots et des caisses empilés sur le côté.

### 4. Couleurs et matériaux
- Ocre pour les murs (`crepi_ocre`).
- Couverture turquoise (à modéliser).
- Toiles rayées : orange et crème, turquoise et crème, jaune et violet (à modéliser : toiles de tente rayées ; le kit a `auvent_raye_bleu`, `auvent_raye_vert`).
- Cuir brun pour le sac.

### 5. Enseigne
Le **sac à dos géant**, 7 × 8 blocs, avec sa poche et son rabat. Le kit a `enseigne_sac`, à agrandir.

### 6. Entrée
Sous la tente centrale, la plus haute, au centre de la façade.

### 7. Effet
Aucun.

### 8. Croquis
![Croquis du bazar](img/concepts/bazar.png)

### 9. Ce qui existe déjà
- Structure `sud/Bazar.java`, palette `COLOMBAGES` avec crépi ocre : toit actuel en tuile rouge.
- Devanture `devanture_bazar`, vendeur `marchand_bazar`, catalogue `cite_shops/marchand_bazar.json`, `ruelle_bazar` dans `plan-boutiques.json`, caisses `caisse_marchandises_*` (sans modèle en jeu).
- **Depuis B2b (2026-12-09)** : `sud/Bazar.java` : trois tentes rayées (`Bati.toilePente`), `sac_dos_geant`, `ballot`, toit `tuile_turquoise`. Captures : `img/cite-b2b/vues/` et `img/cite-b2b/coupes/`.

### 10. Ce qu'il faut en B
- Ajouter les tentes en façade et le sac géant, changer la couverture.
- Blocs Blockbench : toiles rayées (3 couleurs), sac à dos géant, ballot.
- Le plan logique rapproche le bazar de l'axe sud.

---

## 12. Bijouterie — `bijouterie`

### 1. Rôle
Pierres et bijoux du mod Jewelry (RPG Series, déjà dans le pack)

### 2. Ce qui le fait reconnaître de loin
Une gemme géante taillée, bleue, posée sur le toit d'une façade étroite toute de verre et d'or.

### 3. Silhouette
- Petit bâtiment étroit et haut (11 de façade, 14 de haut), à toit plat.
- Gemme taillée de 11 blocs de haut sur le toit.
- Façade presque entièrement vitrée, dans un cadre doré.

### 4. Couleurs et matériaux
- Pierre blanche pour les murs (`crepi_blanc`).
- Or pour le cadre de façade et l'acrotère.
- Verre clair pour la façade (`vitre_plombee`, ou une vitre claire à modéliser).
- Gemme bleu vif (`gemme_geante`, agrandie).

### 5. Enseigne
La **gemme géante**, 11 × 11 blocs. Le kit a `gemme_geante` et `enseigne_gemme`, à agrandir.

### 6. Entrée
Porte de 3 × 5 au centre de la façade vitrée.

### 7. Effet
Scintillement autour de la gemme (particules vanilla de type « étincelle »).

### 8. Croquis
![Croquis de la bijouterie](img/concepts/bijouterie.png)

### 9. Ce qui existe déjà
- Structure `sud/Bijouterie.java`, toit en ardoise.
- Devanture `devanture_joaillier`, qui fait partie des blocs sans modèle en jeu.
- Vendeur `joaillier`, catalogue `cite_shops/joaillier.json`, `ruelle_bijouterie` dans `plan-boutiques.json`.
- **Depuis B2b (2026-12-09)** : `sud/Bijouterie.java` : `gemme_taillee_geante` au-dessus du toit, `cadre_dore`, vitrine. Captures : `img/cite-b2b/vues/` et `img/cite-b2b/coupes/`.

### 10. Ce qu'il faut en B
- Refaire la façade en verre et or, passer au toit plat, poser la gemme.
- Blocs Blockbench : gemme géante en tuiles, cadre doré.
- Le plan logique rapproche la bijouterie de l'axe sud.

---

## 13. Stand de tir à l'arc — `stand_de_tir_a_l_arc`

### 1. Rôle
Mini-jeu : tirer sur des cibles mouvantes, avec un tableau des scores

### 2. Ce qui le fait reconnaître de loin
Un portique en forme d'arc bandé géant, flèche encochée pointée vers le ciel, au-dessus de l'entrée.

Ce n'est pas la cible géante traversée d'une flèche de la référence 10 : ici, c'est l'arme qui fait l'enseigne, pas la cible.

### 3. Silhouette
- Pavillon de tir en bois, toit à deux pentes vert forêt, pignon sur rue.
- Devant le pavillon, le portique : deux poteaux de 14 blocs, de part et d'autre du pavillon, l'arc de 19 blocs posé dessus et qui dépasse le toit, la corde tirée en V, la flèche verticale.
- Derrière, le pas de tir de 30 blocs, longé d'une palissade basse, avec des bottes de paille et les cibles au fond.

### 4. Couleurs et matériaux
- Bois pour le pavillon et la palissade (`colombage_brun`, `plancher`).
- Couverture vert forêt (à modéliser).
- Arc en bois sombre, corde crème, flèche au fût clair et pointe d'acier.
- Fanions sur la palissade (à modéliser).

### 5. Enseigne
L'**arc bandé** et sa **flèche** : 19 × 16 blocs, au-dessus de l'entrée. Plus large et plus haut que le pavillon : c'est l'enseigne qu'on voit, pas la maison.

### 6. Entrée
Sous le portique, au centre de la façade du pavillon. Le plan logique tourne la façade vers l'axe sud.

### 7. Effet
Aucun.

### 8. Croquis
![Croquis du stand de tir à l'arc](img/concepts/stand_de_tir_a_l_arc.png)

### 9. Ce qui existe déjà
- Structure `jeux/StandDeTir.java` (celle qui est enregistrée ; `sud/StandDeTir.java` existe aussi) : toit actuel en tuile rouge.
- Devanture `devanture_stand_de_tir`, vendeur `maitre_archer`, catalogue `cite_shops/maitre_archer.json`, jeu `ArcheryGame`, `pas_de_tir`, `tableau_scores`, `cible_tir` (sans modèle en jeu).
- **Depuis B2b (2026-12-09)** : `jeux/StandDeTir.java` : `arc_geant` au-dessus de la porte, toit `tuile_verte`, `fanion`, plus de porche devant la porte. Correctif du 2026-12-09 : les deux poteaux montent jusqu'à la flèche de l'arc, qui repose sur eux par la pointe et l'empennage. Le second poteau est avancé d'un bloc, sous l'empennage. Avant, l'arc flottait. Captures : `img/cite-b2b/vues/` et `img/cite-b2b/coupes/`.

### 10. Ce qu'il faut en B
- Ajouter le portique et changer la couverture.
- Blocs Blockbench : arc géant (segments), corde, flèche géante, fanion.

---

## 14. Étals de la fontaine — `etals_de_la_fontaine`

### 1. Rôle
Achat / vente de caisses, prix selon le stock

### 2. Ce qui le fait reconnaître de loin
Une arche d'entrée de marché à chacune des deux pointes du croissant, avec un grand panneau, et au centre de la place, autour de la fontaine, les auvents rayés des étals.

### 3. Silhouette
- Une arche de pierre et de bois à chaque pointe du croissant : deux piles de 10 blocs, un linteau, un panneau au-dessus.
- Autour de la fontaine, les 8 étals existants sous leurs auvents rayés, comptoir tourné vers la fontaine, et leurs caisses de marchandises en façade.

### 4. Couleurs et matériaux
- Pierre claire pour les piles (`pierre_chainage`), bois pour le linteau.
- Panneau bleu à bandeau doré.
- Auvents rayés bleu et blanc, vert et blanc (`auvent_raye_bleu`, `auvent_raye_vert`), étals en bois (`etal_marche`), caisses (`caisse_marchandises_*`).

### 5. Enseigne
Le **panneau de l'arche**, 12 × 4 blocs, à chaque entrée du marché.

### 6. Entrée
Sous chaque arche, 10 blocs de passage, dans l'axe de la rue qui part de la pointe du croissant.

### 7. Effet
Aucun.

### 8. Croquis
![Croquis des étals de la fontaine](img/concepts/etals_de_la_fontaine.png)

Le croquis montre une seule pointe : l'arche et deux étals.

### 9. Ce qui existe déjà
- Structure `place/Marche.java`, en deux passes : le décor du croissant (promenade, bannières, îlots, lampadaires) sur l'arc `etals_du_marche`, qui ne porte plus d'étal depuis B2a, puis 8 étals de 5 blocs en anneau autour de la fontaine (`etals_de_la_fontaine`, lots `etal_*` de `plan-circulation.json`), les allées nord, sud, est et ouest laissées libres.
- Vendeur `crieur_marche` (`boutiques/CrieurMarche.java`), `etal_marche`, `auvent_raye_*`, `caisse_marchandises_*`. L'étal et les 3 caisses font partie des blocs sans modèle en jeu.
- **Depuis B2b (2026-12-09)** : Arches du marché (concept 14), auvents incliné et droit combinés (`Auvent.etal`), becs sans vasque `fontaine_bec_seul` dans la fontaine. Captures : `img/cite-b2b/vues/` et `img/cite-b2b/coupes/`.

### 10. Ce qu'il faut en B
- Ajouter les deux arches aux pointes du croissant.
- Blocs Blockbench : panneau d'arche. Les étals et caisses sont déjà au programme des blocs sans modèle.

---

## 15. Église et clocher (portails) — `eglise_et_clocher_portails`

### 1. Rôle
Un seul bâtiment : un petit portail par arène (7) et par donjon (3). Le clocher est le repère le plus haut de la ville après le palais

### 2. Ce qui le fait reconnaître de loin
Le clocher, repère le plus haut après le palais, et une grande rosace lumineuse au-dessus du portail : on comprend que c'est le lieu des portails.

### 3. Silhouette
- On garde la silhouette actuelle, jugée réussie : nef longue, clocher en façade, flèche pointue.
- Seule nouveauté de forme : une grande rosace sur la face du clocher qui regarde le parvis.

### 4. Couleurs et matériaux
- Pierre claire pour la nef et le clocher (palette actuelle de l'église, `EgliseMats`).
- Couverture de la nef et flèche en ardoise (`tuile_ardoise`) : à valider par Duncan, puisque la silhouette « réussie » est aujourd'hui couverte autrement.
- Rosace en vitrail lumineux (à modéliser).

### 5. Enseigne
La **rosace lumineuse**, 7 blocs de diamètre, au-dessus du portail.

### 6. Entrée
Le grand portail en ogive, centré au pied du clocher, côté parvis (sud).

### 7. Effet
Particules de portail vanilla qui flottent sur le parvis, pour annoncer la salle des portails. La rosace émet de la lumière.

### 8. Croquis
![Croquis de l'église et du clocher](img/concepts/eglise_et_clocher_portails.png)

### 9. Ce qui existe déjà
- Structure `eglise/Cathedrale.java` (avec `CathedraleTour`, `Gothique`) et salle `eglise/SalleDesPortails.java` : toit et flèche actuels en tuile rouge.
- Vendeurs `portier_portails` et `colporteur` (catalogue `cite_shops/colporteur.json`), portails `PortalBlock`, définitions `data/interregne/cite_portails.json`, parvis `parvis_de_l_eglise` dans `plan-decor.json`.
- **Depuis B2b (2026-12-09)** : `eglise/Cathedrale.java`, `CathedraleTour.java` et `EgliseMats` : couverture en ardoise (`EgliseMats.TOIT`, Q13), `rosace` lumineuse, `cadran_clocher` (pièce géante) et `horloge_clocher` (aiguilles qui suivent l'heure) (blocs d'aiguilles relevés dans la save sur les faces est, sud et ouest ; la face nord n'en a pas), grandes bannières dans les bas-côtés. Correctif du 2026-12-09 : derrière l'autel, plus de grande bannière devant le vitrail de l'abside. Il n'en reste que là où le mur est plein. Captures : `img/cite-b2b/vues/` et `img/cite-b2b/coupes/`.

### 10. Ce qu'il faut en B
- Changer la couverture si Duncan valide l'ardoise, percer la rosace, ajouter les particules du parvis.
- Blocs Blockbench : rosace en vitrail.
- Les destinations des portails sont hors périmètre de B (fiche).

---

## Questions pour Duncan

1. **Validation de chaque concept** : c'est le point d'arrêt du chantier A.
2. **Couleur des particules de la banque** (mémoire `landmark-particles` : une couleur propre, non choisie). Aucune n'est proposée.
3. **Couverture de l'église** : la silhouette est jugée réussie, mais elle est aujourd'hui couverte comme les maisons. Passer en ardoise, ou garder ?
4. **Enseignes géantes** : un modèle de bloc tient dans 3 × 3 × 3 blocs au plus. Assemblage de blocs-tuiles ou rendu de block entity ? (question 5 du plan logique.)
5. **Rangée de boutiques SO et ruelles** (`sud_rangee`, `sud_ruelle`) : elles n'ont pas de vendeur identifié, donc pas de page ici. Leur donner des métiers existants, ou les traiter comme des maisons ? *Rangée retirée le 2026-12-07 (cité 80 %, décision de Duncan) : la question ne vaut plus que pour les ruelles, devenues des chemins en B1.*
6. **Portes décentrées** (atelier d'armes, apothicaire) : vitrine des deux côtés de la porte, ou exception justifiée ?
