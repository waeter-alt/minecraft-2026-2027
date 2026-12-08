# Conception : chantier B2a « urbanisme et vie de la cité »

Chantier `cite-b2a`, branche `feature/cite-b2a`, tirée de `origin/main` (`a461e537`, cité 80 % mergée en PR #139). Ce document couvre toute la fiche `.claude/oneshot/cite-b2a/fiche.md` : les critères 1 à 12, les retours 1 à 4, 8 à 16 et 22 de Duncan du 2026-12-08. Il a été écrit après lecture seule du code. Aucune tâche lourde n'a été lancée.

Conventions :
- Les coordonnées sont celles du plan : origine au centre de la fontaine, x vers l'est, z vers le sud. En jeu, `3000 + x`, z.
- Les chemins sont donnés depuis `mod/`, sauf mention contraire.
- **Duncan** = décision réservée, notée aussi en §15.

---

## 0. Ce qu'il faut retenir

1. **Le plan reste la loi.** Toute pièce qui bouge (étals, Hôtel des Ventes, casino, crieur, parvis) change d'abord dans `plan-circulation.json` ou `plan.json`. Ensuite le générateur suit, et le contrôleur `tools/cite_imperiale/check_plan_logique.py` doit rester à 0 erreur, sur le JSON comme sur l'export `CitePlanExport`.
2. **Les remparts sont pilotés par une seule constante de hauteur de tour**, pour qu'une autre lecture de « doubler » (§2.2) ne coûte qu'une ligne.
3. **Quatre preuves nouvelles sont des tests** : vendeur et catalogue de chaque étal, aucun PNJ dans l'eau ou dans un bloc plein, arène du jour, onglet créatif unique. Le banc est prouvé par un GameTest, l'auberge par un JUnit sur le catalogue.
4. **Le travail Blockbench** (6 caisses, 8 peaux de marchands) passe par le MCP Blockbench, jamais par un script de repli. Si Blockbench ne répond pas, on le dit dans `questions`.
5. **Rien n'est publié.** Le monde des captures est un monde jetable, `Cite_b2a`, régénéré par `tools/cite_test_world.sh`. C'est B2b qui publie.

---

## 1. Références de remparts (recherche du 2026-12-08, sans téléchargement)

Cette recherche s'ajoute à celle de 2026-12-02, dans `mod/docs/cite-imperiale-murailles.md` (Carcassonne, Ávila, Rothenburg, Dubrovnik, Conwy).

| Réf. | Source | Ce qu'on en retient |
|---|---|---|
| R1 | Porte Narbonnaise de Carcassonne ([worldcitytrail.com](https://worldcitytrail.com/2024/11/14/porte-narbonnaise-in-carcassonne/), [gpsmycity.com](https://www.gpsmycity.com/attractions/porte-narbonnaise-(narbonne-gate)-43103.html), [croquis RIBA des tourelles](https://www.architecture.com/image-library/ribapix/image-information/poster/porte-narbonnaise-carcassonne-sketch-of-the-turrets-of-the-gateway-and-surrounding-roofs-seen-from-t/posterid/RIBA29980.html)) | Deux tours **à bec** (une proue vers l'assaillant) qui serrent un passage étroit et profond. Une grande salle de garde relie les deux tours au-dessus de la voûte. Meurtrières en bas, toits coniques qui dépassent nettement de la courtine. C'est le modèle de la nouvelle **sortie sud** (§3). |
| R2 | Remparts et portes de Rothenburg ([rothenburg.de, murs et portes](https://www.rothenburg.de/en/entdecken/lieblingsorte/stadtmauer-und-stadttore), [Spitalbastei, european-traveler.com](https://www.european-traveler.com/germany/walking-on-the-free-ramparts-and-town-walls-of-rothenburg-ob-der-tauber/), [europeforvisitors.com](https://europeforvisitors.com/germany/galleries/blg-d-rothenburg-walls-spitalbastei-gate.htm)) | Chemin de ronde **couvert** d'un toit en appentis sur poteaux de bois, et portes de ville en **tour-porte carrée** à étage et toit en bâtière. C'est le modèle des **portes entre quartiers** (§4) et des tronçons couverts de courtine (§2.4). |
| R3 | Guide de château, Planet Minecraft ([a-guide-to-castle-building-part-1](https://www.planetminecraft.com/blog/a-guide-to-castle-building-part-1/)) | Les mâchicoulis en dalles et en escaliers renversés qui dépassent du mur. Les tours doivent être plus larges que le mur qu'elles flanquent, et plus hautes que lui. Éviter les arêtes trop droites. |
| R4 | Builds de portes de ville sur Planet Minecraft ([The City Gate](https://www.planetminecraft.com/project/the-city-gate/), [Fantasy Medieval Gatehouse](https://www.planetminecraft.com/project/fantasy-medieval-gatehouse/), [Outer City/Castle Wall Set](https://www.planetminecraft.com/project/outer-citycastle-wall-set/)) | Le relief : chaque mur de porte a 3 à 4 plans de profondeur (socle taluté, nu du mur, pilastres, encorbellement). On n'y voit jamais un grand pan plat d'un seul bloc. La porte est encadrée de claveaux en escaliers renversés, et les créneaux sont décalés d'un demi-bloc sur les consoles. |
| R5 | GrabCraft, *Medieval City Gates* et *Medieval Wall Gate with Watchtower* ([1](https://www.grabcraft.com/minecraft/medieval-city-gates), [2](https://www.grabcraft.com/minecraft/medieval-wall-gate-with-watchtower)) | Proportions d'une porte de ville. Le passage fait environ 5 de large pour 7 de haut, la tour-porte dépasse le mur de 6 à 10 blocs, et les deux flancs ont des contreforts. |

**Les principes appliqués**, et la capture qui les justifie :
- **Capture 01** (sortie sud) : le défaut est un **grand pan plat** de 40 blocs, percé d'une arche basse, avec les deux tours cachées derrière. On inverse : les tours passent **devant**, à bec (R1), et le pan du milieu se creuse en 3 plans (R4).
- **Toutes les tours** doivent dominer la courtine (R3, R5). Aujourd'hui elles ne la dépassent que de 5 à 8 blocs (§2.1).
- **Courtines** : relief en plans et encorbellements (R4), tronçons de chemin de ronde couverts (R2), mâchicoulis continus (R3).

---

## 2. Remparts : tours, courtines (critère 1, points 2 et 3)

### 2.1 État actuel (lu dans le code)

- `cite/murailles/Tour.java › drawAll` : `deck = f + height`, où `f` est le sol de la tour (le chemin de ronde, `Rempart.Round.floor`). `height` vaut 8 pour COIN et BASTION, 6 pour JONCTION, 7 pour PORTE et 5 pour FLANC. Le sol `f` est à environ `g + wallHeight - PARAPET`, soit le sol plus 15 sur l'enceinte, dont la courtine fait 18 de haut. Une tour de flanc monte donc d'environ 20 blocs au-dessus de son pied, et une tour d'angle d'environ 23. Au-dessus du deck, il y a soit un toit conique (`Brush.cone`, pente 1,5), soit une terrasse.
- **Montée** : une **échelle** (`interior`) entre `f + 1` et `deck`, sans palier.
- Les tours de la porte (PORTE) sont dessinées par `PorteSud` à travers `Tour.draw`. Elles sont donc doublées aussi.
- Les bannières (`banners`) sont à `f + 4` et `f + 5`.

### 2.2 Lecture de « double de leur hauteur actuelle »

**Retenu, au pied de la lettre** : la hauteur de chaque tour, **mesurée du sol à son pied jusqu'à son deck**, double. Le toit suit, puisqu'il part du deck.

```
H0     = deck - gPied             (gPied = sol le plus bas sous l'emprise de la tour)
deck'  = gPied + 2 * H0           (soit height' = deck' - f)
```

En ordre de grandeur, une tour de flanc passe d'environ 20 à 40 blocs (elle dépasse le chemin de ronde de 25), et une tour d'angle d'environ 23 à 46.

Tout passe par **une seule constante**, `Tour.ECHELLE_HAUTEUR = 2.0`, et une seule méthode, `Tour.deck(Round, Rempart)`. Si Duncan pensait plutôt à « doubler ce qui dépasse de la courtine » (5 → 10, 8 → 16), il suffit de changer la formule dans `deck()`. **Duncan** : §15, question 1, avec les deux chiffrages.

### 2.3 Tours : ce qui change dans `Tour.java`

1. **`deck()`** calcule `deck'`. Tout ce qui lisait `f + height` lit `deck()`.
2. **Étages** : un plancher tous les 7 à 8 blocs entre `f` et `deck'` (`floors(f, deck')`). Chaque étage a une meurtrière ou une fenêtre par quart de tour, une lanterne et un peu de mobilier (tonneaux, râtelier, banc du kit), sur les deux tiers de la surface côté campagne, comme aujourd'hui. Les étages en bas de `f`, ceux qui donnent sur la ville, restent pleins : la tour est pleine sous le chemin de ronde, et on n'y touche pas.
3. **Escaliers « en conséquence »** :
   - pièce intérieure de rayon 4 ou plus (`rad - th >= 4` : COIN, BASTION, PORTE, JONCTION de rayon 8) : un **escalier à vis** autour d'un noyau d'un bloc, avec une marche par huitième de tour, des escaliers en pierre et une dalle au palier. Il sort au deck par une trappe ;
   - petite pièce (FLANC, rayon 6, intérieur 4) : l'escalier à vis tient s'il fait 1 bloc de large autour du noyau. Sinon on garde une échelle, **coupée à chaque étage par un palier décalé**. Plus de 25 barreaux d'un seul tenant.
   - Contrainte : `MurailleTest` (« chaque chemin de ronde s'atteint, au moins 90 % des cases, tours comprises ») doit atteindre le **deck** de chaque tour à terrasse. On y ajoute un test : chaque tour a un chemin praticable de `f` à son deck.
4. **Silhouette** : plus haute, la tour se lit comme un fût nu si rien ne la rythme. On ajoute :
   - un **cordon** à chaque étage, ce qui prolonge l'existant (« cordons crème tous les 8 blocs ») ;
   - un **anneau de consoles et de mâchicoulis** sous le deck (dalles et escaliers renversés en encorbellement, R3) ;
   - un **léger fruit** au pied : le rayon gagne +1 sur les 3 premiers blocs, côté campagne seulement, pour ne rien ajouter côté ville et ne pas toucher à C11 (§2.6) ;
   - les **bannières** remontent au tiers haut (`deck' - 6`, `deck' - 7`).
5. **Toits** : `Brush.cone` garde sa pente de 1,5, la flèche suit donc la largeur. Pour que la tour garde ses proportions, la pente passe à 2,0 au-delà d'un deck de 30 blocs au-dessus du pied (paramètre de `cone`). Les toits restent orientés vers le faîte (`check_blueprints.py` ne voit pas les remparts, `roofsClosed` les couvre).
6. **Terrasses des tours d'angle** (`garden`, `keep`) : elles montent avec le deck. La tourelle centrale (`keep`) garde sa hauteur au-dessus du deck.

### 2.4 Courtines : plus travaillées (`Courtines.java`, `Pierre.java`, `Habillage.java`)

Le tracé, l'épaisseur, la hauteur et les percements ne changent pas : c'est ce qui garde C11, `pathsClear` et `CiteWallsOpeningsTest` intacts. Seul l'habillage change, et uniquement sur la face campagne et au sommet :
- **Merlons** : un merlon sur deux reste `merlon_cite`. Les créneaux prennent une **dalle de couronnement** en saillie d'un demi-bloc, côté campagne (escaliers renversés sous la dalle). Tous les 3 merlons, un merlon haut de 2 blocs à meurtrière, ce qui casse la ligne droite du capture 01.
- **Mâchicoulis** : aujourd'hui « sur des tronçons ». Ils deviennent **continus** de part et d'autre de chaque tour et de chaque porte, sur 8 blocs (consoles de 2 escaliers renversés, une tous les 2 blocs, et un parapet posé sur les consoles).
- **Contreforts** : tous les 22 blocs, ils passent de 3 blocs de large à un **contrefort à ressauts** : 3 de large au pied, 2 à mi-hauteur, un glacis d'escaliers à chaque ressaut, coiffé sous le chemin de ronde.
- **Relief en plans** : socle taluté (existant), puis le nu du mur, puis, tous les 11 blocs entre deux contreforts, une **arcade aveugle** en retrait d'un bloc (pierre taillée, claveaux en escaliers). Elle remplace les « alcôves aveugles tous les 16 blocs », qui gardent leurs bannières.
- **Chemin de ronde couvert** (R2) : sur 1 tronçon sur 3 des murs latéraux sans hourd, un appentis de tuiles brunes sur poteaux de bois, côté ville. Il tient dans les 4 blocs du chemin de ronde et laisse 2,5 blocs de passage. `MurailleTest` (marche sur le chemin de ronde) le vérifie.
- Matières : la règle des **patchs de 3 à 6 blocs** de `Pierre` est gardée.

### 2.5 Fichiers touchés

`cite/murailles/Tour.java`, `Courtines.java`, `Pierre.java`, `Habillage.java` (si l'habillage y vit), `src/test/.../murailles/MurailleTest.java` (nouveau test : on monte jusqu'au deck), et `CourtinesTest`, si des comptes de blocs y sont figés. La taille totale du test « taille raisonnable » (le générateur copie environ 40 000 blocs par tick) est réévaluée, et le nouveau seuil justifié dans le commit.

### 2.6 Risques

- **C11** (l'emprise réelle du rempart) se calcule par une copie Python de `Rempart` dans `check_plan_logique.py` (`Rempart(m)`, `emprise_rempart`). Une tour plus haute ne change pas l'emprise. Le **fruit** du pied ne doit donc jamais dépasser `r + 2,5` (la limite actuelle de `drawAll`), et rien n'est ajouté côté ville.
- **Ombre et brouillard** : des tours de 46 blocs se voient de loin, et Distant Horizons ne pose pas de problème. Le coût en blocs est d'environ +10 000 par tour d'angle et +3 000 par tour de flanc, ce qui reste dans le budget par tick, réparti sur plusieurs ticks.
- **Toits qui chevauchent** : deux tours voisines (porte, jonctions) ne doivent pas se toucher par leurs toits élargis. Le test existant « les tours ne se chevauchent pas » y est étendu.

### 2.7 Preuve (critère 1)

- `CiteWallsOpeningsTest`, `MurailleTest` (avec le nouveau test du deck) et `CourtinesTest` sont verts.
- Le contrôleur est à 0 erreur, C11 compris, sur le JSON et sur l'export `CitePlanExport`.
- `MurailleVueTest`, hors jeu, dans `build/cite-shots/murailles/` (vues et coupes, avant et après), à regarder avant les captures.
- **Captures RouteShot** sur `Cite_b2a`, de jour, et de nuit sous le shader :
  - sortie sud de face (depuis le pont, `3000 -31 240`, regard nord), de dos (depuis l'axe, `3000 -31 128`, regard sud) et **en marchant à hauteur d'yeux** (3 poses sur z 230 → 165) ;
  - 2 tours de près : une tour de flanc du mur ouest, et une tour d'angle nord-ouest ;
  - une courtine **en coupe** : une pose en retrait dans la tranchée sud-ouest, plus la coupe hors jeu de `MurailleVueTest` ;
  - vue de dessous d'un escalier à vis (pose intérieure).

---

## 3. Sortie sud : `PorteSud`, `PontLevis`, abords (critère 1, point 1)

### 3.1 Contraintes gardées

- La boîte du châtelet est `Rempart.GATE = {-20, 138, 19, 160}`, et `PorteSud` dessine `X0..X1 = -20..19`, `Z0..Z1 = 141..159`. **La boîte ne bouge pas** : C11 l'exclut comme « porte_ville », et `CiteAxeSudTest`, le point d'apparition et la barbacane en dépendent.
- Le passage reste de 11 de large et d'au moins 6 de haut (assertion de `MurailleTest`), traversable de la ville à l'avant-porte.
- `DECK = 70`, la barbacane `DECK_Z0..DECK_Z1 = 160..245`, l'avant-porte en z 238 et le pont-levis ne bougent pas en plan.

### 3.2 Le nouvel ouvrage (modèle R1)

```
  campagne (sud, z grand)
      ___         ___
     /   \_______/   \        ← tours à bec : demi-cercle côté ville, proue côté campagne
    | T1 |  voûte  | T2 |       (pointe à z 159, la boîte est tenue)
     \___/‾‾‾‾‾‾‾‾‾\___/
  ville (nord)
```

- **Deux tours à bec** à la place des deux tours rondes PORTE. On garde le `Round` (id, centre, rayon) pour C11. Côté campagne, la tour prend une **proue** : deux pans qui se rejoignent en pointe, tracés dans `PorteSud` par un masque sur `Tour.draw` (le même mécanisme que `keep0`). Elles sont doublées (§2.2), avec meurtrières à chaque étage et toit conique haut (ardoise, pour qu'il se distingue des toits rouges de la ville).
- **Corps central** (entre les tours), en 3 plans (R4) :
  1. un socle taluté sur 3 blocs ;
  2. le nu du mur, percé d'une **grande arche brisée** encadrée de claveaux (escaliers de pierre taillée renversés), avec herse relevée et trous-meurtriers sous la voûte ;
  3. au-dessus de l'arche, une **bretèche** en encorbellement (3 consoles), puis la **salle de garde** à l'étage, qui relie les deux tours (fenêtres géminées), sous un toit en bâtière qui monte jusqu'au tiers des tours.
  - Le blason actuel (`blason`) reste, recentré au-dessus de la bretèche.
- **Côté ville** (vue de dos) : la façade a aujourd'hui un aspect brut, on lui donne un vrai revers. Arche de revers, deux escaliers droits qui montent au chemin de ronde de part et d'autre (dans la boîte, z 141 à 144), lanternes et bannières.
- **Abords** :
  - devant la porte, côté barbacane (z 160 à 170) : pavage en bandes (la chaussée et ses deux caniveaux), deux bornes du kit (qui éclairent, §11), des bancs ;
  - fin du `PontLevis` : les deux chaînes sont gardées, et le raccord tablier/avant-porte n'a plus de marche (assertion `MurailleTest` : pont traversable de bout en bout) ;
  - les murs de la barbacane (`sideWall`) prennent le même couronnement que les courtines (§2.4).
- Les **gardes** (`sentries`) gardent leurs 4 postes. Le contrôle des apparitions (§6) les couvre.

### 3.3 Fichiers, risques, preuve

- **Fichiers** : `cite/murailles/PorteSud.java` (`gatehouse`, `parapets`, `machicolation`, `passageDressing`, `blason`, et un nouveau `prow`), `Tour.java` (masque de proue), `PontLevis.java` (raccord) et `MurailleTest`.
- **Risques** :
  - le **sol du chemin de ronde de la porte**, `r.gateFloor = ground(0,150) + 19`, est lu par les courtines voisines (`walkAt`) : la salle de garde va au-dessus, jamais à ce niveau ;
  - la proue ne doit pas sortir de z 159 ;
  - `CiteAxeSudTest` regarde l'axe jusqu'à la porte : à repasser.
- **Preuve** : les mêmes captures qu'en §2.7 (face, dos, en marchant), plus `MurailleVueTest › chatelet`. **Duncan** : le ressenti (§15, question 2).

---

## 4. Transitions entre quartiers (critère 2, point 4, capture 09)

### 4.1 Ce qu'on voit sur la capture 09

On passe de la place pavée (le centre, Y78) à une terrasse résidentielle (Y82 ou Y86) par une **arche de mur intérieur** (V, 13 de haut, 6 d'épaisseur). Le chemin y est relevé par `Rues.level` (« un bloc de moins que le voisin, jusqu'à `MAX_LIFT = 6` »). Mais **autour du chemin**, le bord de terrasse reste une falaise : un mur de soutènement brut de 2 à 3 blocs, avec des marches de terre et d'herbe. Et l'arche elle-même n'est qu'un trou carré dans le mur (`passageDressing` ne pose ni herse ni pilastres sur un mur intérieur, puisque la condition est `w.outer`).

### 4.2 La conception

Une nouvelle structure, `cite/murailles/PortesDeVille.java`, est dessinée dans la passe des remparts, après les courtines. On la lance pour **chaque percement d'un mur intérieur** : `Cote.outer == false`, avec un `Opening` dont la rue est un chemin du plan. Elle fait deux choses.

**a. La porte de ville** (modèle R2/R5) :
- une **tour-porte carrée** à cheval sur le mur : la largeur du passage plus 2 × 3 blocs, et 2 blocs de saillie de chaque côté du mur. Elle monte de 8 au-dessus du chemin de ronde intérieur et finit par un toit en bâtière de tuiles rouges (dans l'axe du mur) ;
- un arc en plein cintre à claveaux, une herse relevée, un étage à fenêtres et des bannières de part et d'autre ;
- le chemin de ronde la traverse par une porte à chaque face latérale : il reste continu, ce que `MurailleTest` vérifie.

**b. Le seuil** : on remplace la falaise par un ouvrage, de part et d'autre du mur, sur toute la longueur où la différence de niveau dépasse 1 :
- moins de 4 blocs à monter : une **rampe douce**, 1 bloc de montée pour 4 de longueur, comme `CiteTerrain.RAMP_RUN`, sur la largeur du chemin plus 2 ;
- 4 blocs ou plus : un **escalier large** (la largeur du chemin plus 2, giron de 2 blocs : une marche d'escalier puis un bloc plein), avec un palier tous les 4 blocs de montée ;
- des deux côtés de la rampe ou de l'escalier : un **mur de soutènement habillé** (pierre taillée, cordon, couronnement en dalles, muret et lanternes) qui suit la pente. Le terrain en contrebas est **adouci** en talus d'herbe à 1 bloc par bloc sur 3 blocs, au lieu de la marche brute.

**Niveaux.** On lit les deux niveaux sur `CiteTerrain.ground` d'un côté et de l'autre du mur, le long du chemin. La rampe ou l'escalier tient **dans la bande du chemin** (`CiteClearance` : les cases réservées sont celles du chemin). C'est ce qui garde `pathsClear` vert : un escalier n'est pas un obstacle (les marches se montent, `CitePathsTest` le sait déjà pour le grand escalier). Il faut le vérifier sur les cas ajoutés.

**Ordre des passes.** `Rues.level` relève déjà la chaussée. On fait passer la rampe **après** le pavage (couche `rues`), dans une passe à part `seuils` de la couche `decor`. Elle ne fait que **poser les marches et les murs habillés** sur des cases dont la hauteur est déjà celle de la rue. Le contrat est simple : le seuil ne creuse jamais sous la chaussée et ne monte jamais au-dessus. On ne touche pas à la hauteur, seulement à la forme et au bord.

### 4.3 Fichiers, risques, preuve

- **Fichiers** :
  - nouveaux : `cite/murailles/PortesDeVille.java`, `cite/rues/Seuils.java` ;
  - modifiés : `Murailles.register` (une ligne par structure), `Courtines.java` (le passage d'un mur intérieur laisse la tour-porte se dessiner : `passageDressing` ne pose plus rien dans la boîte réservée) et `Rempart.java` (une méthode `cityGates()` qui donne la boîte de chaque tour-porte, pour que les autres passes n'y posent rien) ;
  - `tools/cite_imperiale/check_plan_logique.py`, dans la copie Python de `Rempart`, **seulement si** la saillie de 2 blocs de la tour-porte entre dans l'emprise contrôlée par C11. La tour-porte est un « percement que le générateur ouvre pour une rue » : on l'ajoute à `passages`, pas à `walls`, et un test de `test_check_plan_logique.py` le couvre.
- **Risques** :
  - la saillie de la tour-porte côté terrasse peut toucher une parcelle de `ZonesLibres` ou une allée d'accès 26/27. On garde 3 blocs de marge (`reservedNear` est déjà utilisé par `ZonesLibres`) ;
  - les passages des murs intérieurs ne sont peut-être pas tous à la même hauteur : la rampe est calculée percement par percement.
- **Preuve** :
  - `pathsClear` (`CitePathsTest`) vert, 0 case bloquée, et `doorsReachPath` vert ;
  - **avant/après au même endroit** : la pose de la capture 09 est retrouvée sur le monde B1/80 % (`Cite_test_80`, copie jetable), au passage du mur intérieur entre la place et la terrasse. La même pose est prise sur `Cite_b2a`, de jour et de nuit, plus une vue de dos depuis la terrasse et une coupe hors jeu (`MurailleVueTest`, avec une nouvelle vue `porte-ville-*`) ;
  - un test `SeuilsTest` : sur chaque percement de mur intérieur, deux cases voisines de la bande du chemin ne diffèrent jamais de plus d'un bloc, et aucune case de bord du seuil ne fait de marche de plus d'un bloc vers le terrain.

---

## 5. Hôtel des Ventes et casino tournés (critère 3, point 8, capture 10)

### 5.1 Lecture de la capture

Sur la capture 10, prise depuis le haut de l'escalier, regard vers le sud, les flèches bordeaux partent de l'HdV (à gauche, donc à l'est) et du casino (à droite, à l'ouest). Elles tournent vers le **nord**, c'est-à-dire vers la place et la fontaine. La banque et la taverne ont leur façade au **nord**, sur `anneau_fontaine` (§1.5 du plan logique). Les deux bâtiments passent donc **façade nord**.

### 5.2 Changements du plan (`plan-circulation.json › batiments`, `parvis`)

| Bâtiment | Emprise (inchangée) | Avant | Après |
|---|---|---|---|
| `hotel_des_ventes` | [28, 12, 61, 42] | façade ouest, porte (28, 27), regarde `parvis_hdv` | **façade nord**, porte (44,5, 12), regarde `parvis_hdv` |
| `casino` | [-63, 12, -28, 42] | façade est, porte (-28, 21), regarde `parvis_casino` | **façade nord**, porte (-45,5, 12), regarde `parvis_casino` |
| `parvis_hdv` | [10, 14, 27,5, 28,5] | devant l'arche ouest | **[36, 8, 53, 12]**, entre `anneau_fontaine` (bord sud vers z 8,8 en x 44,5) et la façade |
| `parvis_casino` | [-27,5, 14, -10, 28,5] | | **[-53, 8, -36, 12]** |

- La porte (44,5, 12) est au bord de l'emprise et centrée sur la façade nord (C4), et le parvis la relie à `anneau_fontaine`. Les anciennes emprises de parvis (côté axe) redeviennent du pavage de la place, pas du dégagé : elles sont rendues à la place de la fontaine et à `axe_sud`.
- **C10** : la rotation change la largeur de façade (30 → 33 pour l'HdV). C'est un avertissement, comme les 6 rotations de B1, pas une erreur.
- **Générateur** : `centre/HotelDesVentes.java` et `jeux/CasinoImperial.java` lisent façade et porte dans `CiteCirculation` (les rotations de B1). Il faut vérifier que le **porche couvert** de l'HdV et la **cour** du casino suivent la nouvelle façade. Le porche et les doubles entrées sont refaits par B2b : B2a se contente de ce qui fait passer `doorsReachPath`. S'ils ne peuvent pas suivre, on les **retire** plutôt que de laisser une double entrée (retour 5), et on le note pour B2b.
- **Risque** : la façade nord regarde l'arrière des anciens étals 04 à 07 et 13 à 16. Ils disparaissent avec le nouveau marché (§6), donc les deux changements vont dans **le même commit de plan**.

### 5.3 Preuve

`doorsReachPath` vert. Contrôleur à 0 erreur (C4, C5, C9, C11) sur le JSON et l'export. Une **vue du ciel de la place** (RouteShot à environ 60 blocs au-dessus de (0, 10), à la verticale, plus la carte `citemap` d'un pixel par bloc), et une vue à hauteur d'yeux de chaque façade depuis l'anneau.

---

## 6. Place du marché, marchands et crieur (critères 4 et 5, points 9 à 11)

### 6.1 La géométrie (capture 10, les 4 arcs rouges)

L'élément `etals_du_marche` (`plan.json`, kind `marche`, `arc [0, -140, 144, 149, 60, 120]`) porte aujourd'hui 14 étals sur le bord sud du croissant. Le cercle rouge de Duncan est **centré sur la fontaine**.

**Après** :
- `etals_du_marche` devient un **anneau autour de la fontaine** : `arc [0, 0, r0, r1, 0, 360]`. On vérifie d'abord que `Shape._in_angle` (Python) et `Shape.contains` (Java) acceptent 0 → 360. Sinon on prend 4 éléments `etals_marche_ne/no/se/so` à 90° chacun : la solution de repli, choisie au moment de l'écrire.
- **8 étals au plus**, 2 par arc, sur les 4 diagonales (centres à 45°, 135°, 225° et 315°, ±11° de part et d'autre). Les 4 allées N, S, E et O restent **dégagées** :
  - N : `axe_croissant`, x de -6 à 6 ;
  - S : `axe_sud` et l'entrée de l'anneau ;
  - E et O : vers le croissant.
- Rayon des centres : **r ≈ 19**, à ajuster au bloc près par le contrôleur. Ses bornes :
  - à l'intérieur, le décor de la fontaine va jusqu'à r 14 (`Fontaine.build` : bancs et massifs jusqu'à |dx| = 14). On garde au moins 3 blocs de promenade entre ce décor et l'arrière des étals ;
  - à l'extérieur, la place de la fontaine fait r 30 et `anneau_fontaine` passe en z 19 (bande de z 17 à 21) entre x -18 et 18 : les étals du sud doivent rester au nord de z 16.
- **Comptoir tourné vers l'extérieur**, vers la circulation entre les étals et l'anneau. L'arrière de chaque étal donne sur la promenade de la fontaine, et ses bancs s'y adossent. C'est le choix qui laisse la plus grande allée devant le comptoir. On le revérifie quand le rayon est fixé : si l'allée extérieure fait moins de 4 blocs, on tourne les comptoirs vers la fontaine.
- **Le croissant** perd ses 14 étals. On garde sa promenade, ses bannières, ses îlots et sa rangée de lampadaires (`promenade`, `banners`, `islands`). Il redevient un grand parvis pavé devant l'escalier, plus aéré, comme sur le cercle de Duncan. Les lots `etal_01` à `etal_19` sortent de `plan-circulation.json`.

**Lots** (`plan-circulation.json › batiments › etals_du_marche › lots`) : 8 cercles de rayon 2,5. La porte est au milieu du bord extérieur, la façade va « vers la place de la fontaine », et chaque lot regarde `fontaine`. Les ids disent le métier : `etal_fruits`, `etal_poissons`, `etal_viande`, `etal_fromages`, `etal_pain`, `etal_legumes`, `etal_volaille`, `etal_epices`.

### 6.2 Le générateur `place/Marche.java`

- `build` ne parcourt plus l'arc en s/u. Il pose **un étal par lot déclaré**, centré sur le lot, et tourné vers sa porte. Les méthodes `stall` (iu, iv de 0 à 4) et `gap` sont gardées telles quelles, puisque l'étal garde son dessin : plancher, auvent, comptoir, poteaux.
- Chaque lot donne trois choses, dans une table Java `Etals.METIERS` : **le vendeur** (§6.3), **l'auvent** (rouge, bleu ou vert, en alternant) et **2 caisses** de marchandises (§6.4). Les caisses ne sont plus tirées dans `CRATES[k % 4]`.
- Le vendeur est posé **derrière son comptoir** par `site.vendor(x, y, z, façade, id)`, au milieu de l'étal, sur le plancher (`iv == 2`, `iu == 2`).
- Le **colporteur** quitte l'étal du milieu. Il garde son catalogue (`colporteur.json`) et va au croissant, à un emplacement déclaré dans `plan-vie.json` (§6.5).
- `crowd` : les gardes et les clients sont replacés autour de l'anneau, sur les 4 allées (2 gardes, 6 clients au plus). Leurs emplacements sont calculés, mais le contrôle du §6.5 les vérifie.

### 6.3 Les marchands (`ShopkeeperEntity`, `gen_boutiques.py`)

**8 nouveaux vendeurs** (`shop/Vendors.java`, avec leur nom affiché). Chacun a un catalogue `data/interregne/cite_shops/<id>.json`, écrit par `tools/gen_boutiques.py`, et une peau `textures/entity/vendeur/<id>.png`.

| id | Nom affiché | Ce qu'il vend (minimum de la fiche en gras) | Caisses exposées |
|---|---|---|---|
| `fruitier` | Fruitier | **pommes**, baies sucrées, baies lumineuses, melon, citrouille, pomme dorée (rare) | pommes, (nouvelle) paniers de baies |
| `poissonnier` | Poissonnier | **cabillaud, saumon crus**, poisson tropical, encre, varech séché | poissons, poissons |
| `boucher` | Boucher | **bœuf, porc, mouton crus**, lapin, cuir | (nouvelle) viande, (nouvelle) viande |
| `fromager` | Fromager | **fromage** MineColonies (`cheddar_cheese`, `feta_cheese`, `creamcheese`), `butter`, seau de lait, `large_milk_bottle` | (nouvelle) fromages |
| `boulanger` | Boulanger | **blé**, `durum`, pain, `manchet_bread`, `flatbread`, `cornmeal` | (nouvelle) pains, (nouvelle) sacs de grain |
| `maraicher` | Maraîcher | **les 15 légumes MineColonies** (tomate, oignon, ail, maïs, riz, aubergine, poivron, chou, pois chiche, blé dur, soja, pois, menthe, poivre du Néant, courge musquée), pomme de terre, carotte, betterave | légumes, légumes |
| `volailler` | Volailler | poulet cru, œufs, plumes | (nouvelle) œufs |
| `epicier` | Épicier | sucre, miel, cacao, `soysauce`, poivre du Néant, menthe | (nouvelle) épices |

- **Aucun nom de lieu ni de personnage inventé** : seulement des noms de métier (mémoire `feedback-no-invented-lore`). Le crieur et la boutique du sud gardent leurs textes.
- **Prix.** Ils suivent la logique de `gen_boutiques.py` : prix par lot (`quantite`), et la ligne « Provisions » de l'aubergiste comme repère (pain à 10 les 4, pomme à 8 les 4). Une nouvelle règle, contrôlée par le script et par un test, empêche toute **boucle d'argent** : pour chaque objet, le prix de vente à l'unité d'un marchand du marché est **strictement supérieur** au plus haut prix de rachat à l'unité, chez tout vendeur de la cité, au rachat impérial de l'Hôtel des Ventes (`services/Appraisal`, `ResaleStock`) et au Comptoir. Si un prix doit s'écarter de cette logique : **Duncan** (§15, question 5).
- **Rachat.** Le rachat de viande et de poisson crus de l'aubergiste (§7) passe chez le boucher, le poissonnier et le volailler, ce qui est cohérent avec leur métier. Le maraîcher rachète les légumes vanilla (pomme de terre, carotte), le boulanger le blé.
- **Comportement** : aucun `ShopBehaviour` particulier. L'achat et la vente passent par `ShopService` tel qu'il est.
- **`objets_du_pack.txt`** (`src/test/resources/`) ne contient aucun objet `minecolonies:`. On y ajoute les objets MineColonies extraits du fichier de langue du jar `libs/minecolonies-1.1.1041-1.21.1.jar` (`assets/minecolonies/lang/fr_fr.json`, clés `item.minecolonies.*` et les 15 `block.minecolonies.<légume>`). L'extraction se fait par un petit script versionné dans `tools/`, pour la refaire à chaque nouvelle version du jar. `gen_boutiques.py › objet_connu` les accepte alors.

### 6.4 Caisses de marchandises (Blockbench)

Il en existe 4, dans `art/cite-kit/bbmodel/` : pommes, poissons, tissus, légumes. On en ajoute **6**, sur le même gabarit : la caisse de bois 14 × 11,5 × 14 de `caisse_marchandises_pommes`, et une seule texture par caisse.
- `caisse_marchandises_viande` : pièces de viande rouges et roses sur un lit de paille ;
- `caisse_marchandises_fromages` : meules jaunes entamées et une meule blanche ;
- `caisse_marchandises_pains` : miches et baguettes ;
- `caisse_marchandises_grain` : deux sacs de toile ouverts, l'un de blé, l'autre de maïs ;
- `caisse_marchandises_oeufs` : œufs dans la paille ;
- `caisse_marchandises_epices` : petits pots et bouquets de menthe et de poivrons.

Chaîne :
1. Blockbench par le MCP (`mcp__blockbench__*`), avec le hook de démarrage ou en secours `ensure-blockbench.ps1 -Wait`. On part du `.bbmodel` de la caisse de pommes : on recopie la caisse, on remplace le contenu, on peint la texture.
2. Projet en **cible 1.9-1.21.5**, et export par `art/cite-kit/blockbench-scripts/kb.js`. C'est la règle de B1 pour les 15 blocs sans modèle : 1.21.1 refuse les angles libres.
3. `.bbmodel` dans `art/cite-kit/bbmodel/`, et export dans `assets/interregne/models/block/` et `textures/block/`.
4. Une ligne dans `art/cite-kit/kit_models.py` (le tuple des caisses), puis `gen_kit.py` régénère `data/interregne/cite_kit/kit.json` et le blockstate, l'item et la langue.

**Preuve** : `KitResourcesTest › kitModelsLoadIn1211`, aucun « Failed to load model » dans le `latest.log` du client de captures, et une capture de chaque étal de près. **Si Blockbench ne répond pas** : rien de scripté à la place. Les étals concernés gardent une caisse existante (légumes ou pommes) et on le dit dans `questions`.

**Peaux des 8 vendeurs.** Elles se font de la même façon, dans Blockbench : 8 fiches ajoutées à `art/cite-vendeurs/vendeurs.js`, sur le modèle des fiches existantes (peau, cheveux, tablier, coiffe…), lues par `peintre.js` dans Blockbench, puis export en PNG 64 × 64. `CiteVieTest › everyVendorHasItsSkinAndEveryFigurantItsLines` vérifie que la peau existe. Sans Blockbench, le vendeur prend une peau par défaut du jeu (repli de `ShopRenderers`), et on le dit.

### 6.5 Crieur et contrôle des apparitions (critère 5, point 11)

**La cause.** `Marche.crowd` place le crieur au milieu de l'arc, à 8,5 blocs vers l'intérieur. Le milieu de l'arc du croissant tombe sur la fontaine : (0, ≈0), donc dans la vasque (capture 12).

**Correctif.**
- Le crieur reçoit un **emplacement déclaré** dans `plan-vie.json`, comme les autres PNJ de la vie de la cité : sur le dégagé en haut de `axe_sud`, en (0, 26), là où l'axe s'ouvre sur la place. Il regarde le nord, en plein dans le flux des joueurs qui arrivent de la porte sud. Cet emplacement est sur un chemin de rang 1, mais un PNJ immobile n'est pas un bloc : `pathsClear` ne le voit pas. On le met quand même au bord de la chaussée (x = 5), pas au milieu.
- Le colporteur est déplacé de la même façon (§6.2).

**Contrôle général** : `src/test/.../cite/build/CiteSpawnsClearTest.java` (JUnit, sur `CiteScene`, toute la ville en mémoire).
- Pour **chaque marqueur de vendeur et de figurant**, crieur et gardes compris (les marqueurs d'animaux sont listés en avertissement) :
  - la case des pieds et celle de la tête ne sont **ni pleines** (`scene.solidState == null`) **ni liquides** : aucune `FluidState` non vide dans aucune partie de la scène, ni l'eau du terrain (`terrain.water`) ;
  - la case sous les pieds est **pleine et sèche** ;
  - le marqueur est **à l'intérieur de la zone générée**.
- Le message d'échec donne l'id, la clé du marqueur, la position et ce qui gêne.
- Pour que le test ait une seule réponse, `CiteScene` gagne `fluid(x, y, z)`, sur le modèle de `solidState`.

**Filet à l'exécution.** Dans `CiteSpawns.apply`, avant de faire apparaître un vendeur ou un figurant : si la case est liquide ou pleine, on cherche la case libre la plus proche (rayon 3, même hauteur ±1), on journalise un `WARN`, et on n'invente jamais une position plus loin. Le test reste la preuve. Le filet protège seulement le monde de Duncan si le plan change plus tard.

### 6.6 Preuve (critères 4 et 5)

- **`MarcheEtalsTest`** (JUnit, sur `CiteScene` et `plan-circulation.json`) :
  - au plus 8 lots `etals_du_marche` ;
  - chaque lot est sur un des 4 arcs (angle à 20° au plus d'une diagonale) et les 4 allées N, S, E et O sont libres sur r de 15 à 30 ;
  - chaque lot a **un vendeur** (un marqueur dont la position tombe dans le cercle du lot) ;
  - l'id de ce vendeur a un `cite_shops/<id>.json` qui se lit (`ShopCatalog.parse`) avec **au moins une offre** ;
  - les 2 caisses de l'étal sont celles de son métier (table `Etals.METIERS`).
- Contrôleur à 0 erreur, sur le JSON et l'export.
- `CiteSpawnsClearTest` vert.
- `ShopCatalogTest` et `SudShopsTest` verts, plus une nouvelle assertion : aucune boucle d'argent (§6.3).
- **Captures** : chaque étal de près (8 poses, calculées par `CiteVendorPoses`, qui ajoute les nouveaux ids à ses vendeurs), une vue du ciel de la place, et le crieur de près.

---

## 7. Auberge : rien que MineColonies (critère 7, point 13)

### 7.1 L'état actuel

`gen_boutiques.py › aubergiste()` :
- la nuitée est un `minecraft:red_bed` portant `custom_data.service = nuitee`, traité par `boutiques/Aubergiste.java` ;
- 10 **plats** vanilla avec un composant `minecraft:food` qui porte les effets ;
- 4 **boissons** en `minecraft:potion` ;
- 7 **provisions** vanilla ;
- 12 **rachats** vanilla.

### 7.2 Le nouveau catalogue

Chaque plat et chaque boisson devient un objet MineColonies du jar `minecolonies-1.1.1041-1.21.1`. **Les effets actuels sont reportés à l'identique**, toujours portés par le composant `minecraft:food` de la ligne, comme aujourd'hui. Ce composant rend aussi chaque objet consommable, quelle que soit sa nourriture d'origine.

| Avant (vanilla) | Effets gardés | Après (MineColonies) |
|---|---|---|
| Potée du Croissant (`rabbit_stew`) | Régénération I 0:15, Résistance I 1:00 | `minecolonies:lamb_stew` (Ragoût d'agneau) |
| Rôti de sanglier (`cooked_porkchop`) | Force I 1:30 | `minecolonies:schnitzel` |
| Poulet aux herbes (`cooked_chicken`) | Vitesse I 2:00 | `minecolonies:spicy_grilled_chicken` |
| Truite du fleuve (`cooked_cod`) | Respiration aquatique 3:00, Grâce du dauphin 1:00 | `minecolonies:fish_dinner` |
| Tourte du chef (`pumpkin_pie`) | Absorption II 2:00 | `minecolonies:hand_pie` |
| Ragoût du mineur (`mushroom_stew`) | Célérité II 2:00, Vision nocturne 3:00 | `minecolonies:stew_trencher` |
| Pommes fumantes (`baked_potato`) | Résistance au feu 4:00 | `minecolonies:spicy_eggplant` |
| Brochette du festin (`cooked_mutton`) | Chance I 5:00 | `minecolonies:kebab` |
| Biscuits au miel (`cookie`, ×4) | Régénération I 0:08 | `minecolonies:muffin` (×4) |
| Festin impérial (`cooked_beef`) | Force I, Résistance I 3:00, Régénération I 0:20 | `minecolonies:steak_dinner` |
| Hydromel du Croissant (potion) | Régénération I 0:30, Vitesse I 1:00 | `minecolonies:mint_tea` |
| Cidre pétillant (potion) | Saut II 2:00, Chute lente 0:30 | `minecolonies:large_milk_bottle` |
| Bière brune de l'auberge (potion) | Résistance I 2:00, Nausée 0:08 | `minecolonies:large_soy_milk_bottle` |
| Vin chaud des remparts (potion) | Résistance au feu 3:00 | `minecolonies:corn_chowder` |
| Provisions (pain, pomme, bœuf cuit, poulet cuit, pomme de terre cuite, saumon cuit, seau de lait) | aucun | `manchet_bread`, `flatbread`, `cheddar_cheese`, `cooked_rice`, `rice_ball`, `pottage`, `baked_salmon` |

- **Noms.** On garde le nom de l'objet MineColonies, sans `custom_name` : appeler « Hydromel » une tasse de thé serait incohérent, et ce serait du texte inventé de plus. L'infobulle (`lore`) liste toujours les effets. Les anciens noms (« Potée du Croissant »…) disparaissent. Les garder sur les nouveaux plats revient à **Duncan** (§15, question 6).
- **Boissons.** MineColonies n'a aucune boisson alcoolisée. Les 4 boissons deviennent le thé, les deux grandes bouteilles et une soupe. **Duncan** (§15, question 6).
- **Nuitée.** C'est un service : `deliver` renvoie `EMPTY`, aucun objet n'est donné. Elle garde son `custom_data`, mais son **icône** devient un objet du mod, `interregne:enseigne_chope`, l'enseigne de la taverne du kit, avec `custom_name` « Nuitée à l'auberge ». Le catalogue ne contient alors plus aucun `minecraft:`, conformément à la lettre du critère, sans rien changer à `Aubergiste.rest`. **Duncan** (§15, question 7).
- **Rachat.** Les rachats vanilla passent aux marchands du marché (§6.3). Ce que l'aubergiste rachète devient des ingrédients MineColonies (tomate, oignon, riz, maïs, ail, chou, courge, blé dur), au prix du rachat vanilla actuel (16 pour environ 10).
- **Consommables.** Le critère veut que ce soient des objets « que les joueurs peuvent consommer ». Le composant `minecraft:food` de chaque ligne garantit la consommation. On vérifie aussi en jeu (GameTest) que la ligne livrée **se mange** : un joueur factice la consomme (`finishUsingItem`) et reçoit l'effet. Si un objet MineColonies refuse (bol rendu bizarre, animation), on le liste dans `questions` et on le remplace par un autre plat du tableau.

### 7.3 Fichiers, preuve

- **Fichiers** : `tools/gen_boutiques.py` (`aubergiste()`, `plat()` sans `custom_name` obligatoire, `boisson()` sur un objet MineColonies), `data/interregne/cite_shops/aubergiste.json` (régénéré), `src/test/resources/objets_du_pack.txt` (§6.3) et `dev/gametest/BoutiquesTests.java` (le test « on mange »).
- **Preuve** :
  - JUnit **`AubergisteSansVanillaTest`** : on lit `aubergiste.json` et on échoue sur **tout** `objet` qui commence par `minecraft:`, en offre comme en rachat. Chaque objet est soit dans `objets_du_pack.txt` sous `minecolonies:`, soit un `interregne:` (la nuitée seule, et le test le vérifie) ;
  - GameTest : un plat et une boisson se consomment et appliquent leurs effets ;
  - **capture de la boutique en jeu** : UiShot de l'écran de vente de l'aubergiste (cible existante de `ShopScreen`, avec le vrai catalogue) aux échelles GUI 2 et 3, plus RouteShot de l'aubergiste derrière son comptoir.

---

## 8. Quartiers résidentiels : 1 maison sur 3 (critère 6, point 12)

### 8.1 Où sont ces maisons

Sur la capture 11, ce sont les terrasses « zone libre », les quartiers 26/27, et `decor/ZonesLibres.java`. Chaque parcelle de 27 × 19 est soit nue (à peu près une fois sur six), soit **une paire de maisons** (`kind() → HOUSES`, le cas le plus fréquent), soit un usage joli (étang, verger, pré, bosquet, potager, enclos). Les **emprises** des quartiers 26/27 ne bougent pas (hors périmètre) : seul ce qui est posé dans les parcelles change.

Les groupes de maisons à colombages du centre-sud (`maisons/QuartierMaisons.java`, un lot déclaré par maison) **ne sont pas touchés** : ils sont en dehors des « quartiers résidentiels » de la fiche, et chaque maison y a son lot dans le plan. **Duncan** (§15, question 8).

### 8.2 Le tri

Dans `ZonesLibres.build`, après le calcul de `plots` :
1. On liste, **terrasse par terrasse** (un job par élément `zone_libre`), les parcelles `HOUSES`.
2. On les range par rangée (`cz`), puis par `cx`.
3. On garde la parcelle si `floorMod(cx + 2*cz + graine, 3) == 0`. C'est un **damier en diagonale** : sur chaque rangée, une parcelle sur trois garde ses maisons, décalée d'une rangée à l'autre. Les rues ne paraissent donc jamais vides sur plus de 2 parcelles de suite, et aucune parcelle de maisons n'a sa voisine bâtie dans la même rangée.
4. Une parcelle écartée devient **`BARE`** : `bare()` pose de l'herbe, quelques fleurs et un poteau d'angle. Elle est plane, puisque le sol vient de `site.ground`, au niveau de la terrasse. Elle est reliée aux chemins, puisque chaque parcelle est bordée des allées pavées de la grille (`lane`). C'est un emplacement de hutte : 27 × 19, plus grand que le gabarit des huttes à 5 niveaux de même taille (`procedure-nouvelle-hutte.md`).
5. Si une terrasse n'a qu'une ou deux parcelles `HOUSES`, on en garde une.

### 8.3 `QuartiersResidentielsTest`, adapté

- **Compte** : sur l'ensemble des terrasses, le nombre de parcelles bâties est entre 28 % et 40 % du nombre de parcelles `HOUSES` d'avant le tri. On le calcule par un accès de test au tri (`ZonesLibres.kinds(...)`, statique, visible du paquet).
- **Répartition** : sur chaque rangée qui compte au moins 3 parcelles, au moins une parcelle est bâtie, et jamais 2 parcelles bâties ne se touchent dans une rangée.
- **Toits** : la borne basse passe de 20 % à 6 % de la surface, et la borne haute de 60 % à 25 %. On réécrit le message : « les rues gardent des maisons ».
- **Parcelles libérées** : sur chaque parcelle `BARE`, toutes les colonnes intérieures sont à la même hauteur, d'herbe, et rien de plus de 1 bloc de haut n'y dépasse, sauf le poteau d'angle.

### 8.4 Preuve

Le test adapté est vert. Les cartes du ciel `citemap` des terrasses **avant** (sur `Cite_test_80`, copie jetable) et **après** (`Cite_b2a`), au même cadre. Une vue à hauteur d'yeux d'une rue de terrasse, regard vers le rempart (pose 4 de la passation de la réduction : `2905 -21 -60`).

---

## 9. Salle des portails : 4 portails, l'arène du jour (critère 8, point 14)

### 9.1 Le concept, écrit en clair (à garder dans la documentation)

**3 portails pour les 3 donjons et UN SEUL portail pour l'arène.** La destination du portail d'arène change chaque jour : une arène par jour de la semaine, en heure de Paris. La salle garde son ambiance.

### 9.2 Les arènes du jour

Les noms et l'ordre viennent de `atelier/docs/semaine.md`, généré par `sources/semaine.py`. On n'invente aucun nom :

| Jour | Arène (`semaine.md`) | Nom dans la fiche |
|---|---|---|
| 1 | Le Croissant | glace |
| 2 | Le Feu | feu |
| 3 | La Jungle | jungle |
| 4 | Le Piège | piège |
| 5 | Les Abysses | abysses |
| 6 | Les Ténèbres | ténèbres |
| 7 | Les Portes | portes |

**Hypothèse : jour 1 = lundi.** C'est l'ordre de la semaine française, mais aucun document ne le dit. Toute la correspondance vit dans `cite_portails.json`, donc la changer ne demande pas de code. **Duncan** (§15, question 9).

### 9.3 Code

- **`PortalDefs`** : la liste passe à `arene` (index 0), puis `donjon_1` à `donjon_3` (index 1 à 3). On a `ARENAS = 1`, `DUNGEONS = 3`, `COUNT = 4`. On ajoute une constante `ARENA_DAYS = 7`.
- **`GroupPosts.maxTarget`** lit `ARENA_DAYS` au lieu d'`ARENAS`. Le **tableau des groupes ne change pas de comportement**, puisqu'il propose toujours les arènes 1 à 7 : on n'y touche que pour qu'il ne se réduise pas à 1 (hors périmètre de la fiche, Duncan n'a pas tranché sur ce tableau).
- **Nouvelle classe `cite/eglise/ArenaDuJour.java`** (pure, testable sans serveur) :
  - `static final ZoneId PARIS = ZoneId.of("Europe/Paris")` ;
  - `static int jour(Instant)` renvoie un nombre de 1 à 7 (lundi = 1) à partir de `instant.atZone(PARIS).getDayOfWeek()` ;
  - `static Clock clock`, remplaçable par les tests, qui vaut `Clock.systemUTC()` par défaut.
- **`PortalConfig`** : l'entrée `arene` de `cite_portails.json` devient :
  ```json
  "arene": { "nom": "Arène du jour",
             "jours": { "1": { "nom": "Le Croissant", "destination": { "dimension": "", "x": null, … } },
                        …
                        "7": { "nom": "Les Portes", "destination": { … } } } }
  ```
  `Entry` gagne un champ facultatif `Map<Integer, Entry> days`. `PortalConfig.name(def)` renvoie, pour l'arène, « Arène du jour : <nom du jour> ». `PortalConfig.destination(def, instant)` renvoie la destination du jour, ou null si elle n'est pas remplie. Les destinations restent vides, puisque les arènes vivent dans le monde `Arene Semaine`, qui n'est pas sur le serveur de la cité. Le portail est donc **inactif**, et on s'inscrit dans sa file comme aujourd'hui. La lecture (`parse`) refuse un jour hors de 1 à 7, et le journalise.
- **`PortalService` et `PortalQueues`** lisent la destination **au moment du passage** et non à l'ouverture de l'écran : à minuit, la file de l'arène part vers l'arène du nouveau jour.
- **`PortalBlock.PORTAIL`** : `IntegerProperty.create("portail", 0, 3)`. Le blockstate `assets/interregne/blockstates/portail_surface.json` passe à 2 axes × 4 portails = 8 variantes. La couleur d'un portail se lit par `index < ARENAS` (`EgliseShots`).
- **`PortalScreen`** n'est **pas refait**. Il liste les lignes de `PortalService.state` : il en a 4, et le nom de l'arène porte le jour. S'il code en dur 10 lignes ou une grille 7 + 3, on change le minimum, et on le dit.

### 9.4 La salle (`SalleDesPortails.java`)

Aujourd'hui : une salle de x 8 à 18 et z 6 à 38, 5 travées par mur (`JAMBS = {8, 12, 16, 20, 24, 28}`), arènes 1 à 5 à l'ouest, arènes 6 et 7 puis les donjons à l'est.

Après :
- **mur ouest** : le **portail d'arène** dans les travées 2 et 3, réunies en une grande baie (cadre rouge et or, deux fois plus large). Ce portail unique doit se voir comme le portail principal. Les travées 1, 4 et 5 deviennent des **niches** (bannière, brasero, banc du kit), qui gardent le rythme des piliers et des lanternes ;
- **mur est** : les **3 donjons** dans les travées 2, 3 et 4 (cadres violet et noir, inchangés). Les travées 1 et 5 deviennent des niches ;
- tout le reste ne bouge pas : voûte, tapis rouge et or, lanternes, estrade, portier, gemme, livres flottants. C'est l'ambiance que Duncan aime.

### 9.5 Fichiers, risques, preuve

- **Fichiers** : `PortalDefs`, `PortalConfig`, `PortalService`, `PortalQueues`, `PortalBlock`, `SalleDesPortails`, `GroupPosts` (une ligne), `ArenaDuJour` (nouveau), `data/interregne/cite_portails.json`, le blockstate `portail_surface`, `EgliseBuildTest`, `EgliseLogicTest`, `EgliseShots`, `dev/gametest/EgliseTests.java` (`arene_1` et `arene_2` deviennent `arene`) et `mod/docs/cite-imperiale-eglise.md`.
- **Risques** :
  - les mondes déjà générés (`Cite_test_80`) gardent des blocs `portail=4..9` : au chargement, le jeu les ramène à l'état par défaut (`portail=0`), et ils deviennent tous des portails d'arène tant que la salle n'est pas regénérée. Ça ne change rien pour `Cite_b2a`. Pour le monde publié, c'est le rôle de B2b, qui republie ;
  - les inscriptions en file enregistrées (`PortalQueues`, clé `arene_N`) sont ignorées à la lecture, avec un journal.
- **Preuve** :
  - JUnit **`ArenaDuJourTest`** : un `Instant` à midi, heure de Paris, pour chaque jour du lundi au dimanche, donne les arènes 1 à 7. **Passage de minuit** : dimanche 23:59:59 Paris donne 7, lundi 00:00:00 donne 1. **Décalage** : un dimanche à 23:30 UTC en hiver, c'est lundi 00:30 à Paris, donc 1. Changement d'heure : le dernier dimanche de mars et d'octobre, à 01:59 et 03:00 Paris. Le nom du portail suit le jour ;
  - `EgliseBuildTest` : 4 portails dans la salle, et 8 variantes de blockstate ;
  - `EgliseTests` (GameTest) : le passage dans le portail d'arène met en file quand le jour n'a pas de destination ; avec une destination de test pour le jour figé, il téléporte ;
  - **capture de la salle**, depuis l'escalier, regard vers l'estrade, de jour et sous le shader.

---

## 10. Bancs : s'asseoir (critère 9, point 15)

### 10.1 Conception

- **Entité `interregne:siege`** (`cite/kit/Siege.java`) :
  - `Entity`, sans IA, sans gravité, invisible, de taille 0,0001, et **non sauvegardée** (`shouldBeSaved` à false) : rien ne traîne dans le monde ;
  - à chaque tick côté serveur, elle se supprime si elle n'a plus de passager, ou si le bloc sous elle n'est plus un banc ;
  - `getPassengersRidingOffset` est réglé pour que le joueur soit assis sur l'assise du modèle, qui fait 8/16 de haut ;
  - `getDismountLocationForPassenger` : on se relève **devant** le banc, du côté où il regarde, sinon sur le dessus.
  - Rendu client : un `NoopRenderer`, enregistré avec les autres rendus de la cité (`client/cite/ShopRenderers` ou son voisin).
- **Bloc** : `banc` reste une entrée du kit. `KitCatalog` gagne un drapeau `"assise": true`, posé par `kit_models.py › add(..., seat=True)`. `KitBlocks.create` construit alors un `KitSeatBlock extends KitFacingBlock`, dont `useWithoutItem` fait la chose suivante :
  - côté serveur, si le joueur ne se tient pas accroupi et si aucun siège n'occupe déjà le banc, on crée un siège au centre du bloc et on appelle `player.startRiding(siege)`. On renvoie `SUCCESS` ;
  - sinon on renvoie `PASS`.
  - **Maj relève le joueur** : c'est le comportement normal du jeu (`Player.rideTick` regarde `wantsToStopRiding`, c'est-à-dire l'accroupissement).
- **« Tous les bancs de la cité ».** On recense dans `cite/` tout ce que le générateur pose comme siège : `Mat.kit("banc", …)` (12 usages, dans `Tour`, `PorteSud`, `Taverne`, `Banque`, `Cathedrale`, `Tables`, `Ceinture`, `Marche`…) et les escaliers de bois posés seuls comme bancs (bancs d'église, de taverne, de jardin). Ces escaliers passent au `banc` du kit, sauf quand ils font partie d'une marche, d'un toit ou d'un comptoir. La liste des fichiers changés va dans le commit. Le repli `OAK_STAIRS` de `Mat.kit` ne sert que si le kit manque. Ce n'est jamais le cas dans le jeu.

### 10.2 Fichiers, preuve

- **Fichiers** : `cite/kit/Siege.java`, `KitSeatBlock.java` (nouveaux), `KitBlocks.java` (`create`), `KitCatalog.java`, `art/cite-kit/kit_models.py`, `gen_kit.py` (le drapeau), `data/interregne/cite_kit/kit.json`, `shop/ShopEntities.java` ou un `DeferredRegister` d'entités du kit, le rendu client, et les générateurs où des escaliers servent de banc.
- **Preuve** :
  - GameTest **`KitTests.sitOnBenchThenStandUp`** : on pose un banc, puis un joueur factice l'utilise (`useItemOn`, main vide) : `isPassenger()` est vrai et le véhicule est un `Siege`. On met `setShiftKeyDown(true)`, on attend 2 ticks : `isPassenger()` est faux, et le siège a disparu (`level.getEntitiesOfClass(Siege)` est vide). Un deuxième cas : on casse le banc pendant que le joueur est assis, et le siège disparaît ;
  - **capture** à la troisième personne (RouteShot ne fait que la vue du joueur) : on pose un figurant assis comme preuve visuelle si le client ne s'assoit pas tout seul. Sinon, une capture de UiShot ou RouteShot avec le joueur assis, si le scénario de captures permet d'appeler `startRiding` côté serveur avant la prise. C'est à vérifier à l'implémentation : si aucun outil ne permet la capture à la troisième personne, on le dit, et le GameTest reste la preuve.

---

## 11. Bornes lumineuses (critère 10, point 16, capture 06)

### 11.1 Ce qu'on voit, et le doute

La fiche nomme la **borne** du kit (`borne`, poteau de pierre, `light 0` dans `kit_models.py`). Mais la capture 06 montre surtout des **lampadaires** (`Lampadaires.lamp` : deux murets de deepslate surmontés de `lanterne_rue`), et `lanterne_rue` est déjà à `light=15`. Deux choses sont donc à faire.
1. **Ce que dit la fiche** : `borne` passe à **`light=9`** dans `kit_models.py`, puis on régénère avec `gen_kit.py`. `KitBlocks.decorate` applique déjà `lightLevel`.
2. **Le diagnostic des lampadaires.** Si les lanternes à 15 ne donnent pas de lumière la nuit, c'est un défaut à part. On mesure dans le monde régénéré, avec un scénario serveur, une variante de `citemap` qui lit `level.getBrightness(LightLayer.BLOCK, pos)` : la lumière de bloc à côté de 20 `lanterne_rue` et de 20 `borne` prises le long d'une rue.
   - Valeur attendue : 14 à côté d'une lanterne, 8 à côté d'une borne.
   - Si on lit 0 : la lumière n'a pas été calculée avant l'enregistrement du monde. Le générateur pose environ 40 000 blocs par tick, puis le scénario arrête le serveur. Dans ce cas, le scénario `cite` attend la fin des mises à jour de lumière avant `stop` (vidage de `ThreadedLevelLightEngine`, puis enregistrement), et le générateur force `lightEngine.checkBlock` sur chaque bloc qui émet de la lumière.
   - Si on lit 14 : la lumière est là, et le problème vient du rendu sous le shader. On le dit à Duncan avec la mesure et la capture.

### 11.2 Preuve

- Le relevé de lumière du scénario, versionné dans le rapport : valeur moyenne et valeur la plus basse.
- **Capture de nuit sous le shader** d'une rue de bornes et de lampadaires : `/time set midnight` dans le scénario de captures (le monde de test est figé à midi, donc on le règle pour cette pose), axe sud et diagonale SO.
- Une capture de jour pour comparer.

---

## 12. Onglet créatif unique « Cité impériale » (critère 11, point 22)

### 12.1 Conception

- `EgliseBlocks.TAB` (`cite_eglise`) **est supprimé**, ainsi que la clé `itemGroup.interregne.cite_eglise` de `fr_fr.json` et `en_us.json`.
- `KitBlocks.TAB` (`cite_kit`) liste **le kit, puis l'église et les portails**. Une petite classe `cite/CiteItems.java` tient la liste du domaine : `KitBlocks.items()`, puis `EgliseBlocks.items()`, plus tout futur registre de la cité. L'onglet affiche `CiteItems.all()`. C'est le seul endroit à compléter quand un domaine de la cité ajoute un objet.
- Ce que couvre déjà le kit : devantures, caisses (les 6 nouvelles comprises), jeux (`machine_a_sous`, `roue_roulette`, `table_jeu`, `cible_tir`, `tableau_scores`), bancs. Sont ajoutés par l'église : portail, pierre runique, vitraux, cadran, tableau des groupes.
- `Siege` est une entité sans objet : il n'est pas concerné. Les vendeurs n'ont pas d'œuf d'apparition, et on n'en ajoute pas.
- **La règle** est déjà dans `CLAUDE.md` (section « Nouveaux items, blocs, entités », « Onglet créatif dédié ») : on n'y touche pas.

### 12.2 Preuve

- GameTest **`KitTests.citeTabHoldsEveryCiteItem`** : on reconstruit les onglets (`CreativeModeTabs.tryRebuildTabContents(flags, true, registryAccess)`), puis on vérifie que :
  - chaque objet de `CiteItems.all()` est dans `KitBlocks.TAB.getDisplayItems()` ;
  - **aucun** n'est dans un autre onglet du mod (`Commerce`, `Couronnes`, `Crates`, `WarItems`, `MineCouronnes`, `Routes`), ni dans un onglet vanilla, en dehors de la recherche ;
  - l'onglet `interregne:cite_eglise` n'existe plus.
- Un JUnit complète : chaque objet `interregne:` enregistré par `KitBlocks.ITEMS` ou `EgliseBlocks.ITEMS` est dans `CiteItems.all()`. Ce test attrape un objet ajouté plus tard à un registre et oublié dans la liste.
- `EgliseBuildTest` (ligne 170, la clé de langue) est mis à jour.
- **Capture du menu créatif** : UiShot du `CreativeModeInventoryScreen` sur l'onglet de la cité, si UiShot sait ouvrir un écran vanilla. Sinon, un scénario client qui ouvre l'inventaire créatif sur l'onglet, puis une capture d'écran du client de test. C'est à voir à l'implémentation, et on le dit si ça ne passe pas.

---

## 13. Build, tests, monde de test, captures (critère 12)

1. **Tests légers** (sans verrou) : `python -I -X utf8 tools/gen_boutiques.py`, `art/cite-kit/gen_kit.py`, `check_plan_logique.py --variante toutes` et `test_check_plan_logique.py`.
2. **Tâches lourdes**, toujours par `heavy.sh`, une à la fois, en arrière-plan, depuis `mod/` du worktree :
   - `./gradlew syncEnv --console=plain` : premier passage dans ce worktree neuf ;
   - `./gradlew build --console=plain -q` : JUnit compris, et c'est aussi ce qui refait l'export `CitePlanExport`. Ensuite, contrôleur sur `--res build/cite-plan-effectif` ;
   - `./gradlew runGameTestServer > run/gametest.log 2>&1` : on attend « All N required tests passed » ;
   - `bash tools/cite_test_world.sh Cite_b2a` : monde jetable, **sans `publishSave`** ;
   - client du worktree (jamais celui de Duncan), RouteShot et UiShot, avec `.claude/testing.flag` créé puis supprimé. À la fin : suppression de toute `request.properties` en attente, retour en mode créatif ;
   - `./gradlew checkEnv --console=plain` : aucun `PROBLÈME`. Les deux avertissements connus (configs du `run/` de test) sont justifiés, pas recapturés, comme en B1 et dans la réduction.
3. **Poses** de captures dans `mod/docs/oneshot/cite-b2a-poses.txt`, images en JPG qualité 88 dans `mod/docs/img/cite-b2a/` (comme pour la réduction : les PNG pèsent trop lourd). Les « avant » sont pris sur une copie jetable de `Cite_test_80`.
4. **Documentation** :
   - §12 « B2a » ajouté à `mod/docs/cite-imperiale-plan-logique.md` : ce qui est fait, les écarts, les preuves datées ;
   - mise à jour de `cite-imperiale-murailles.md`, `cite-imperiale-eglise.md` (concept du portail unique, en clair) et `cite-imperiale-boutiques.md` (8 marchands, auberge) ;
   - une passation courte, `mod/docs/passation-cite-b2a.md`.
5. **`reduire_plan.py --verifier`** compare les JSON du dépôt à la sortie du script de réduction. Après B2a, il signalera forcément un écart : étals, parvis, façades. On le note dans le §12 du plan logique, avec la consigne suivante : le script et `reference_100/` sont figés à la réduction du 2026-12-07, et ne servent plus à vérifier le plan courant. **Duncan** (§15, question 10).

---

## 14. Découpage en tâches (10 au plus) et ordre

Les tâches marquées « lourd » prennent le verrou. Les autres peuvent tourner en parallèle, chacune dans **ses** fichiers.

| # | Tâche | Fichiers principaux | Dépend de | Lourd |
|---|---|---|---|---|
| T1 | **Plan** : 8 lots d'étals en anneau, HdV et casino au nord, parvis déplacés, crieur et colporteur dans `plan-vie.json`. Contrôleur à 0 erreur sur le JSON, et rendu `render_plan_logique.py`. | `plan.json`, `plan-circulation.json`, `plan-vie.json`, `check_plan_logique.py` (seulement si l'anneau 0 → 360 l'exige) | aucune | non |
| T2 | **Tours ×2 et courtines** (§2) | `Tour`, `Courtines`, `Pierre`, `Habillage`, `MurailleTest` | aucune | non (build en T10) |
| T3 | **Sortie sud** (§3) | `PorteSud`, `PontLevis` (et le masque de proue dans `Tour`, **après** T2) | T2 | non |
| T4 | **Portes de ville et seuils** (§4), et la copie C11 si besoin | `PortesDeVille`, `Seuils`, `Rempart.cityGates`, `Murailles`, `Courtines` (2 lignes, **après** T2), `SeuilsTest` | T2 | non |
| T5 | **Marché et apparitions** (§6, sauf Blockbench) : `Marche`, `Etals.METIERS`, `Vendors`, catalogues du marché dans `gen_boutiques.py`, extraction MineColonies dans `objets_du_pack.txt`, `CiteSpawnsClearTest`, `MarcheEtalsTest`, filet dans `CiteSpawns`, HdV et casino côté générateur (§5) | voir §5 et §6 | T1 | non |
| T6 | **Blockbench** : 6 caisses, 8 peaux, `kit_models.py` et `gen_kit.py` | `art/cite-kit/…`, `art/cite-vendeurs/vendeurs.js`, `assets/…` | aucune (T5 lit les ids des caisses) | **oui** (Blockbench) |
| T7 | **Auberge et quartiers** (§7, §8) | `gen_boutiques.py › aubergiste`, `aubergiste.json`, `AubergisteSansVanillaTest`, `ZonesLibres`, `QuartiersResidentielsTest`, `BoutiquesTests` | après T5 (le même `gen_boutiques.py`) | non |
| T8 | **Portails** (§9) | voir §9.5 | aucune | non |
| T9 | **Bancs, bornes, onglet** (§10, §11, §12) | `Siege`, `KitSeatBlock`, `KitBlocks`, `KitCatalog`, `kit_models.py` (après T6), `CiteItems`, `EgliseBlocks`, langue, `KitTests` | T6 (même `kit_models.py`) | non |
| T10 | **Intégration et preuves** : build, JUnit, GameTests, export et contrôleur, `Cite_b2a`, relevé de lumière, captures, `checkEnv`, documentation | voir §13 | toutes | **oui** |

**Vagues** :
- **vague 1** : T1, T2, T6 et T8 en parallèle. T6 seule prend le verrou.
- **vague 2** : T3, T4 et T5, puis T7 et T9.
- **vague 3** : T10. Entre les vagues, un seul `compileJava` léger, si rien ne tourne.

Les deux tours de vérification de la fiche portent sur les sorties de T10. Une seule correction par zone et par tour.

---

## 15. Décisions réservées à Duncan, et points ambigus

1. **« Doubler la hauteur » des tours** : retenu, du pied au deck (une tour de flanc d'environ 20 → 40 blocs, une tour d'angle d'environ 23 → 46). L'autre lecture, doubler ce qui dépasse le chemin de ronde (5 → 10 et 8 → 16, soit environ +25 % au total), tient en une ligne de `Tour.deck()`.
2. **Le ressenti des remparts et de la sortie sud** (tours à bec, salle de garde, bretèche, couronnements) : il est remonté avec les captures du §2.7. On ne le tranche pas à sa place.
3. **Les portes de ville entre quartiers** (§4) : tour-porte carrée à toit en bâtière, sur le modèle de Rothenburg. Si Duncan voulait plutôt une porte à deux tourelles rondes, comme la sortie sud, c'est à lui de le dire.
4. **Marché** : comptoirs tournés vers l'extérieur de l'anneau, et croissant **vidé de ses étals** (il garde promenade, bannières et lampadaires). C'est la lecture du cercle de la capture 10, à valider.
5. **Prix du marché** qui s'écarteraient de `gen_boutiques.py`, et la règle « vente > tout rachat » ajoutée pour empêcher une boucle d'argent.
6. **Auberge** : sans alcool dans MineColonies, les 4 boissons deviennent thé, lait, lait de soja et soupe de maïs. On perd les noms « Potée du Croissant », « Hydromel »… On les garde en `custom_name` sur les plats MineColonies, ou on prend les noms de MineColonies ?
7. **Nuitée** : son icône devient l'enseigne de la taverne (`interregne:enseigne_chope`) pour respecter « aucun objet `minecraft:` ». Le rachat de viande et de poisson crus passe de l'aubergiste au boucher, au poissonnier et au volailler.
8. **Maisons à colombages du centre-sud** (`QuartierMaisons`, une maison par lot déclaré) : elles ne sont pas réduites, seules les terrasses (`ZonesLibres`) le sont. Faut-il aussi y appliquer 1 sur 3 ?
9. **Jour 1 = lundi** pour la semaine des arènes (`semaine.md` numérote 1 à 7 sans nommer les jours). Les destinations restent vides, donc les portails sont inactifs, puisque les arènes vivent dans le monde `Arene Semaine`, à part. Il faudra décider comment elles arrivent sur le serveur (hors fiche).
10. **`reduire_plan.py --verifier`** : figé à la réduction du 2026-12-07, il ne vérifiera plus le plan courant après B2a.
11. **Plats MineColonies** : tous ceux du tableau du §7.2 sont dans le jar `minecolonies-1.1.1041-1.21.1`, d'après son fichier de langue. Ceux qui ne se consomment pas bien en jeu (vérifié par GameTest) seront listés dans le rapport et remplacés.
12. **Lampadaires sans lumière** (capture 06) : la fiche vise la `borne`, mais la capture montre surtout `lanterne_rue`, qui est déjà à 15. Si le relevé (§11.1) donne 0, c'est le calcul de la lumière à la génération qui est en défaut, et il est corrigé. S'il donne 14, c'est le rendu sous le shader, et on le remonte.

---

## 16. Ce que « fini » ne voudra pas dire

Rien de ce chantier ne sera testé en jeu par un humain. Les preuves seront le contrôleur, les tests (JUnit, GameTests) et des captures prises par RouteShot et UiShot sur un monde jetable. Le rapport final le dit, et il liste ce qui reste douteux pour B2b, qui part de cette branche sans validation en jeu entre les deux.
