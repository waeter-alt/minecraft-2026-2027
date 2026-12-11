# Conception — Arènes, retours n°2 (visite solo + plus de munitions)

Fiche : `.claude/oneshot/arenes-retours-2/fiche.md`. Branche `feature/arenes-gameplay`, base `fffa84f9` (merge de `origin/main` déjà fait).
Document écrit après une lecture seule du code. Les numéros de point suivent la fiche.

## 0. À lire d'abord : dépendances et points qui ne tiennent pas tels quels

Aucun critère n'est impossible. Quatre points ne se prouvent pas comme la fiche le suppose, ou dépendent d'autre chose que ce chantier. Ils sont aussi repris dans les questions.

1. **Sorts sans runes (point 7) : dépendance à une PR qui n'est pas sur `main`.** Le retrait global du coût en runes, c'est la ligne `"spell_cost_item_allowed": false` de `mod/env/config/spell_engine/server.json5`. Elle vit dans le worktree `sorts-sans-runes-d5bc60`, non commitée à 18:50Z. Ce chantier retire les runes des kits de l'arène et ne refait pas ce travail. Conséquence : **sur cette branche, tant que cette PR n'est pas fusionnée, les sorts des kits mage feu, mage givre, élémentaliste et paladin ne se lancent plus dans l'arène**, faute de runes. Pour la visite seulement, je propose de poser le même réglage dans `mod/run/client/config/spell_engine/server.json5` du worktree. Ce fichier n'est pas versionné et sera remis en place après la visite. Le rapport le signalera.
2. **« Capturer une zone donne toujours de l'Influence » contre la garde anti-farm.** `objectiveNeedsOpponent` vaut `true` par défaut (`Config.ARENA_OBJECTIVE_NEEDS_OPPONENT`). Un objectif ne paie rien sans adversaire actif d'une autre colonie, ce qui est **exactement le cas d'une visite solo**. Duncan n'a donc pas pu voir d'Influence. Les tests prouveront l'Influence avec un adversaire présent. Pour la visite solo, le réglage passe à `false` dans le `serverconfig` du monde de visite, le temps de la visite, puis il est remis. Supprimer la garde en prod reste à Duncan.
3. **Performances du fumigène « avant/après ».** Le client de test caché est bridé à 30 images/s (`INTERREGNE_ARRIERE_PLAN`). Le nombre d'images par seconde n'y mesure donc rien. On mesurera le **temps CPU de rendu par image**, de `RenderFrameEvent.Pre` à `Post`, ce qui exclut l'attente du bridage, ainsi que le **nombre de particules vivantes** (`ParticleEngine.countParticles()`). Les deux mesures se font sur la même pose, avant puis après.
4. **« Un son plus fort ».** Minecraft plafonne le volume perçu d'un son à 1,0 : un volume supérieur n'agrandit que la portée. « Plus fort » se fera donc en **superposant plusieurs sons**, et « plus grave » en baissant leur hauteur. Un vrai fichier de son libre (`mod/tools/son_arene.py`) demanderait un téléchargement, donc l'accord de Duncan : ce n'est pas prévu.

Le reste est cohérent avec ce que la fiche déclare fixe. Les dégâts et le rayon de la grenade ne changent pas : le petit effet vient du rendu, pas de la puissance (voir 1.1).

---

## 1. Grenade : une vraie explosion

### 1.1 Constat
`ArenaItemParts.impact`, cas `GRENADE`, appelle `level.explode(..., GRENADE_POWER = 2.5, false, ExplosionInteraction.NONE)` puis joue `arene.objet.grenade` (le son vanilla `entity.generic.explode`, volume 2, hauteur 1). Avec `ExplosionInteraction.NONE`, l'explosion « n'interagit pas avec les blocs ». Le client choisit alors la particule **petite** : une seule bouffée `EXPLOSION` au lieu de l'`EXPLOSION_EMITTER`. C'est le « petit pet ». Les dégâts et le rayon viennent de `explode` : on n'y touche pas.

### 1.2 Architecture
- **Serveur** (`ArenaItemParts.impact`, cas grenade) : `explode` reste identique pour les dégâts et la poussée. On ajoute :
  - un `ArenaFxPayload.at(FX_CHANNEL = "objet", "grenade", at, 0xFFB040, 60, GRENADE_POWER)` envoyé à toute la dimension, ou dans un rayon de 64 blocs ;
  - une **secousse** `ArenaShakePayload(intensité, 10 ticks)` pour chaque joueur à moins de `GRENADE_SHAKE_RANGE = 14` blocs, lanceur compris. L'intensité vaut `2,2 × (1 − d/14)`, sur le modèle de `ArenaBonuses` (secousse de la Rage, `SHAKE_RANGE`). Le client la multiplie déjà par `screenEffectScale` : le réglage d'accessibilité vanilla est respecté ;
  - **son** : trois sons joués ensemble. `arene.objet.grenade` reste l'événement principal (volume 4, hauteur 0,6). S'y ajoutent `arene.objet.grenade_grave`, déclaré dans `sounds.json` sur `entity.generic.explode` (volume 3, hauteur 0,45), et `arene.objet.grenade_queue`, déclaré sur `entity.lightning_bolt.thunder` (volume 1,2, hauteur 1,6 : le claquement lointain). Ce sont deux nouveaux événements, avec sous-titres fr/en.
- **Client** (`ItemClientParts.onFx`, nouveau cas `grenade`), avec des particules vanilla seulement, en nombre fixe :
  - éclair : `FLASH` ×1 et `EXPLOSION_EMITTER` ×1 ;
  - gerbe : 40 `FLAME` et 25 `LAVA`, projetés en sphère à 0,35-0,6 bloc/tick ;
  - débris : 30 `BlockParticleOption(BLOCK, bloc sous l'impact)`, vitesse vers le haut, qui retombent ;
  - onde au sol : un anneau de 32 `POOF` à 1,5 bloc ;
  - fumée qui reste : 18 `CAMPFIRE_COSY_SMOKE` et 12 `LARGE_SMOKE` à faible vitesse ; la fumée de feu de camp dure environ 4 s.
  Le budget est d'environ 160 particules par grenade.
- Rien ne change dans `explode`, `sparesThrower` ni `ArenaWorldGuard`.

### 1.3 Fichiers
`arena/ArenaItemParts.java` (impact, constantes `GRENADE_SHAKE_RANGE` et `GRENADE_SHAKE_MAX`), `client/arena/parts/ItemClientParts.java` (dessin), `assets/interregne/sounds.json` et `lang/fr_fr.json`, `lang/en_us.json` (2 sous-titres). Nouvelle commande de dev `/arene dev objet <grenade|fumigene> <x> <y> <z>`, ajoutée à `ArenaItemParts.register` par `ArenaCommands.addDev` : elle fait atterrir un objet au point donné, pour les captures en rafale.

### 1.4 Preuve
- JUnit `GrenadeFxTest` : la secousse décroît de `GRENADE_SHAKE_MAX` à 0 et vaut 0 au-delà de 14 blocs. `GRENADE_POWER` vaut toujours 2,5 : un garde-fou contre un changement de dégâts non décidé.
- Rafale RouteShot : une passe `grenade` dans `tools/captures-arenes/piege.txt`. La commande `arene dev objet grenade …` est répétée toutes les 30 ticks devant une pose fixe, et 6 poses identiques sont prises à la suite (`grenade-1` à `grenade-6`), comme `piege-surtension-arcs-*`. La relecture vérifie l'éclair, la gerbe, les débris et la fumée qui reste. La secousse ne se voit pas sur une image : le JUnit et la relecture du code la couvrent.

---

## 2. Fumigène : presque instantané, opaque, large

### 2.1 Constat
`ArenaSmokeCloud` vit 8 s avec `RADIUS = 4`. Le client ajoute **6 `CAMPFIRE_COSY_SMOKE` par tick**, tirés au hasard dans le disque. La particule est translucide et monte lentement : le nuage met plusieurs secondes à se remplir et on voit à travers.

### 2.2 Architecture
- **Une particule à nous**, `interregne:arena_smoke` : un `SimpleParticleType` enregistré par un `DeferredRegister<ParticleType<?>>` dans `ArenaItemParts`, avec son fournisseur client dans `ItemClientParts` (`RegisterParticleProvidersEvent`). Son quad est grand (1,8 à 2,6 blocs), son alpha élevé (0,92), sa couleur gris fumée avec une légère variation, sa rotation lente. Elle est quasi immobile après sa poussée, ne monte pas, et sa durée de vie est donnée par le nuage (jusqu'à sa fin, avec un fondu sur la dernière seconde). Texture : les 12 images `minecraft:big_smoke_*` dans `assets/interregne/particles/arena_smoke.json`, sans nouveau fichier. Si Duncan veut une texture à nous, elle se dessine plus tard.
- **Montée en 0,5 s** : aux ticks 1 à 8 de vie du nuage, le client émet une bouffée d'environ 35 particules par tick, lancées du centre vers l'extérieur. Leur vitesse est calculée pour atteindre leur rayon cible au tick 10, avec un freinage de 0,8 par tick. Ensuite, un entretien léger d'environ 4 particules par tick remplace celles qui meurent. La forme est pure et testable : `ArenaSmokeCloud.radiusAt(tick)` donne le rayon couvert, plein dès le tick 10.
- **Plus large** : `RADIUS` passe de 4 à **6,5**, en sphère aplatie (hauteur 3,5). L'aveuglement (`pulse`) suit le même rayon : c'est le rayon de gameplay du nuage.
- **Opaque au centre, vu de l'intérieur aussi** : `ViewportEvent.RenderFog`, sur le modèle d'`AbyssesFx.onRenderFog`. Quand la caméra est dans un nuage, le brouillard est gris, avec `near = 0` et `far ≈ 2,5` blocs. Le rendu passe ainsi d'une fumée dense vue du dehors à un mur gris vu du dedans, sans dépendre du tri des particules translucides.
- Budget : environ 280 particules à la fin de la montée, environ 200 en régime établi, contre environ 600 à 800 `CAMPFIRE_COSY_SMOKE` aujourd'hui, qui vivent 4 à 6 s à raison de 6 par tick. Le passage à de grands quads opaques rend le nuage plus dense avec moins de particules.

### 2.3 Fichiers
`arena/entity/ArenaSmokeCloud.java` (rayon, `radiusAt`, émission client), `arena/ArenaItemParts.java` (registre de particule, texte de l'objet : « nuage de fumée de 8 s », inchangé), `client/arena/parts/ItemClientParts.java` (fournisseur, brouillard), nouvelle classe `client/arena/parts/ArenaSmokeParticle.java`, `assets/interregne/particles/arena_smoke.json`.

### 2.4 Preuve
- JUnit `SmokeCloudTest` : `radiusAt(10) ≥ RADIUS × 0,95`, `radiusAt(0) == 0`, croissance monotone, et `RADIUS ≥ 6`.
- GameTest (`ArenaItemTests`, à compléter) : un ennemi à 6 blocs du centre est aveuglé par `pulse`, pas un ennemi à 8 blocs.
- Rafale RouteShot, passe `fumigene` : `arene dev objet fumigene …` une fois, puis 6 poses prises toutes les 4 ticks environ depuis le même point (0 / 0,2 / 0,4 / 0,6 / 2 / 6 s), et une pose « dans le nuage ». La relecture vérifie la taille pleine vers 0,5 s et l'opacité.
- **Mesure avant/après** : un petit outil client de dev, `SmokeBench`, dans `client/dev/arena/` et activé par une passe RouteShot. Il note sur 3 s la moyenne et le 95e centile du temps CPU de rendu par image (`RenderFrameEvent.Pre`→`Post`, en nanosecondes) et le nombre de particules, sans nuage puis avec 3 nuages superposés. Il écrit le résultat dans `run/client/routeshot/mesures.txt`. On le lance une fois sur le commit de départ (worktree au commit `fffa84f9`, ou outil seul cherry-pické d'abord) et une fois après. Le critère : le temps de rendu avec 3 nuages ne dépasse pas l'ancien de plus de 20 %, et le nombre de particules est plus bas qu'avant. Les chiffres vont dans le rapport.

---

## 3. Jauge d'Influence : au centre pendant un gain, 5 fois plus longue

### 3.1 Constat
`client/arena/InfluenceGauge.java` dessine une plaque compacte en haut à gauche, sous les bonus. Pour une Influence à 2 ou 3 chiffres, elle mesure environ 40 px GUI. Les « +N » partent à gauche du viseur et volent vers la plaque. Le centre de l'écran contient : le viseur, la marque de touche et « +N PV » à droite (`HitMarkerHud`), les grandes annonces **sous** le viseur (`ArenaHudLayer.center`, à partir de `hauteur/2 + 14`), et la pile du haut au centre (bandeau d'événement, plaques d'objectifs, prime), connue par `GimmickHudLayer.LAST_CENTRE`.

### 3.2 Architecture
- **Nouvelle classe pure** `client/arena/InfluenceSpotlight.java`, sans Minecraft et testable en JUnit. Elle prend la taille d'écran en px GUI, l'échelle du HUD, le bas de la pile du haut (`topLimit`), le bord droit de la colonne de gauche, et les largeurs au repos et cible. Elle rend le rectangle « vedette » ou `null` s'il n'y a pas la place :
  - largeur cible = `min(5 × largeur au repos, 0,6 × largeur d'écran)`, jamais moins de 3,5 × ;
  - hauteur = celle de la jauge (18 px), plus 9 px pour la ligne de source quand la place le permet ;
  - centrée horizontalement, **au-dessus du viseur**, sous `topLimit + 4`. Elle évite une **zone de visée** de ±`AIM_CLEAR = 30` px GUI autour du viseur : son bord bas reste à 30 px au moins au-dessus ;
  - si ça ne tient pas (petit écran avec un gros bandeau en haut), elle se place **sous** les annonces (`centreBottom + 4`) et au-dessus de la barre d'action vanilla. S'il n'y a de place nulle part, la jauge s'allonge sur place en haut à gauche, sans se déplacer.
- **`InfluenceGauge`** prend un état d'animation, réglé sur l'horloge `now()` déjà gelable pour UiShot :
  - au premier gain : `GO` en 180 ms (glisse et s'allonge, accélération douce), puis `HOLD` 1 600 ms, prolongé à chaque nouveau gain jusqu'à 3 s au plus, puis `RETURN` en 250 ms ;
  - en vedette, la plaque longue montre l'icône, le total qui roule, le gain « +N » en grand dans la couleur de sa source (déjà dans `colour()`) et la source en clair : « Élimination », « Prime », « Série », « Objectif » (clés `interregne.arena.influence.source.*`, fr/en, rien d'inventé). La barre de progression de capture est conservée ;
  - les « +N » ne traversent plus l'écran : ils naissent dans la plaque vedette (petit saut et fondu de 300 ms). Le flash, le carillon et le roulement du chiffre restent.
- **Pas de chevauchement** : la jauge en vedette est dessinée par `ArenaHudLayer.topLeft`, qui dessine en premier, et sa boîte est déclarée par `GimmickHudLayer.cover(...)`. Les éléments libres dessinés après (marqueurs d'objectifs) s'écartent donc. Pour la pile du haut, on lit le bas de `LAST_CENTRE` de l'image précédente, via un nouvel accesseur `GimmickHudLayer.lastCentreBottom()`. Pour la colonne de gauche, on prend la largeur des bonus (`widest`).
- Échelle : tout se calcule dans l'espace déjà réduit par `scale` (l'échelle GUI suit). Le test 854×480 se fait en GUI 2, puisque l'échelle 3 n'est pas proposée à cette taille.

### 3.3 Fichiers
`client/arena/InfluenceGauge.java`, nouvelle classe `client/arena/InfluenceSpotlight.java`, `client/arena/GimmickHudLayer.java` (accesseur), `client/arena/ArenaHudLayer.java` (l'appel passe la hauteur d'écran et la boîte du viseur), `client/dev/arena/HudShots.java` (nouvelle démo `Demo.SPOTLIGHT`, figée au milieu de `HOLD` avec un « +12 Prime »), langues.

### 3.4 Preuve
- JUnit `InfluenceSpotlightTest` : pour 854×480 en GUI 2, et pour 1920×1080 en GUI 2, 3 et 4, avec ou sans bandeau du haut et colonne de bonus : le rectangle est dans l'écran, sa largeur est d'au moins 4 fois la largeur au repos (sauf plafond à 0,6 de la largeur d'écran, qui reste au moins 3,5 fois), il ne coupe ni la zone de visée, ni la boîte du bandeau du haut, ni la colonne de gauche. Avec un bandeau géant : repli sous les annonces, ou sur place.
- UiShot `arene-hud-influence` avec la nouvelle démo `SPOTLIGHT`, aux 3 tailles habituelles de l'outil, dont 854×480 : les captures sont relues, et `LayoutProbe` doit trouver 0 défaut de mise en page (chevauchement, coupure). On ajoute aussi une démo « vedette + annonce PENTAKILL + prime » pour le pire cas.

---

## 4. Texte de la Surcharge du Noyau

- `lang/fr_fr.json` : `interregne.arena.piege.overload_ours` devient « Les pièges frappent l'ennemi ».
- `lang/en_us.json` : « The traps strike the enemy ».
- `arena/gimmick/PiegeGimmick.java` l. 938 : le texte de repli `translatableWithFallback` est mis à jour de la même façon.
- `mod/docs/arenes-retours-1/5-6-noyau-surtension.md` : la citation est mise à jour si elle y figure.
- Preuve : JUnit `OverloadTextTest`. Il lit les deux fichiers de langue et compare les deux valeurs exactes. Il lit aussi `PiegeGimmick.java` comme texte et vérifie que « pas vous » n'y figure plus.

---

## 5. Surtension (Piège) : tout le monde plus vite, pièges sur le toit

### 5.1 Vitesse pendant la Surtension
- `PiegeGimmick.tick`, quand `surge` est vrai : chaque combattant (`fighters`) reçoit un modificateur transitoire `MOVEMENT_SPEED`, avec l'id `interregne:arene_surtension_vitesse`, l'opération `ADD_MULTIPLIED_BASE` et une valeur de `SURGE_SPEED = 0,30` (réglage `piege.surgeSpeed`, défaut 0,30, de 0 à 2). On utilise `addOrUpdateTransientModifier`, comme `ArenaBonuses.modify`. Le modificateur se cumule avec la Hâte, ce qui est voulu : « tout le monde plus vite ».
- **Retrait** dans `endSurge`, dans `onClose`, et par un balayage à chaque tick : tout joueur qui porte le modificateur sans être combattant d'un Piège en Surtension le perd. Ce balayage couvre la mort, la sortie, la zone sûre et la déconnexion. Un hook `ArenaSessions.addExitHook` retire aussi le modificateur à la sortie.
- Lisible : une ligne de bonus « Surtension » dans la pile du HUD, avec l'icône Vitesse et le temps restant de l'événement, ajoutée par un fournisseur `ArenaHud` comme le fait la Forge (`FeuGimmick`, `HUD_BONUS`). S'y ajoutent des étincelles aux pieds des joueurs qui courent, toutes les 10 ticks.

### 5.2 Pièges du toit
Le **toit** est la grande surface du labo à y=93, où l'on marche à y=94. C'est un anneau d'environ 16 à 36 blocs du centre, avec les consoles, le socle `bonus_gros` (0,94,-1) et les atterrissages des tremplins. Aujourd'hui, aucun piège n'y a son volume : les 6 pièges sont au rez-de-chaussée, à y 86-90.

On ajoute **3 pièges à console** du même format que ceux du labo (`gimmick.pieges` de `piege.json`, aucun code de type nouveau). Positions de départ, tirées de la carte du `.nbt`, à affiner par le script de vérification :

| id | type | volume (proposition) | idée |
|---|---|---|---|
| `toit_flechettes_ouest` | `flechettes` | x -34..-18, y 94..96, z -5..5 | la bande ouest entre le puits du Noyau et le bord |
| `toit_gaz_est` | `gaz` | x 20..31, y 94..97, z -12..-3 | le toit est, loin des atterrissages (22,94,-23) et (21,94,23) |
| `toit_trappe_nord` | `trappe` | plancher x -3..2, y 93, z -31..-24 ; volume y 93..96 | le toit s'ouvre **au-dessus du couloir des presses nord** : on tombe de 6 blocs devant les presses |

- **Consoles** : de 1 à 2 consoles par piège, posées sur le toit à 8-14 blocs de leur volume, avec une vue dégagée dessus. Ce sont des blocs `interregne:arena_console` ajoutés à `data/interregne/structure/arene/piege.nbt` par un script versionné, `mod/tools/piege_toit.py` (nbtlib, idempotent). Il vérifie qu'il y a de l'air à la position, un sol plein dessous, et que la console n'est ni dans un volume de piège, ni dans une zone sûre, ni sur un atterrissage ou un socle. C'est la même méthode que pour le plafond du ressort (`324e6527`).
- **Pendant la Surtension** : l'ordre de tir automatique (`autoOrder`) **alterne labo et toit** (L, T, L, T…). Une fonction pure, `PiegeGimmick.surgeOrder(labo, toit, random)`, le construit. Avec 15 s de Surtension et un tir toutes les 40 ticks, cela fait 7 tirs, dont 3 sur le toit : chaque piège du toit part **au moins une fois** par Surtension. La recharge de 2 s aux consoles s'applique au toit comme ailleurs. Les pièges du toit sont reconnus par le préfixe d'id `toit_`, une convention écrite dans la Javadoc et vérifiée par `validate`.
- Option non retenue sans accord : des **dalles à arcs sur le toit**. Il faudrait des mâts avec paratonnerre, puisque `PiegeFx` reconnaît une dalle à arc par le cuivre oxydé ciré avec un paratonnerre au-dessus. C'est un changement visible du build : voir les questions.

### 5.3 Fichiers
`arena/gimmick/PiegeGimmick.java` (vitesse, ordre alterné, fournisseur HUD), `arena/gimmick/PiegeParts.java` (hooks de sortie et HUD), `Config.java` (`surgeSpeed`), `data/interregne/arene/piege.json` (3 pièges), `structure/arene/piege.nbt` (consoles), `mod/tools/piege_toit.py`, `client/arena/parts/ItemClientParts.bonusEffect` (icône `surtension` → Vitesse), langues, `tools/captures-arenes/piege.txt` (poses du toit).

### 5.4 Preuve
- GameTest `ArenaPiegeTests.surtensionVitesse` : un combattant a sa `MOVEMENT_SPEED` au-dessus de `base × 1,25` pendant la Surtension, revient à la base après `endSurge`, et perd le modificateur s'il sort de l'arène ou meurt pendant la Surtension.
- JUnit `PiegeRoofTrapsTest`, sur le vrai `piege.json` et le vrai `piege.nbt`, comme `PiegeSpringCeilingTest` : au moins 3 pièges `toit_*` ; chaque volume est au-dessus du toit (y ≥ 94, sol plein à y=93 sous au moins 80 % des colonnes) ; le plancher de la trappe est à y=93 et couvert de blocs pleins ; chaque console est un bloc `arena_console` dans le `.nbt` ; aucune console n'est dans un volume, une zone sûre ou à moins de 2 blocs d'un atterrissage ou d'un socle.
- JUnit `PiegeSurgeOrderTest` : dans les `2 × toit` premiers tirs de `surgeOrder`, chaque piège du toit apparaît, et l'ordre alterne.
- GameTest `ArenaPiegeTests.toitPiege` : un ennemi dans le volume `toit_flechettes_ouest` prend des dégâts quand la console est tirée ; pour la trappe, le plancher s'ouvre puis se referme.
- RouteShot : poses `piege-toit-*` (vue d'ensemble du toit, chaque piège) en passe normale, et une passe `surtension-toit` qui maintient la Surtension et prend une rafale.

---

## 6. Zones capturables : Influence et bonus partout

### 6.1 État relevé (à confirmer par les tests)
Tous les objectifs ont `"points": 0`, donc `influenceObjectiveDefault` = **5 Influence**, payés par `ArenaScoring.objective` **seulement si un adversaire actif est présent** (voir 0.2).

| Arène | Objectif | Type | Bonus aujourd'hui | Verdict |
|---|---|---|---|---|
| Abysses | `coeur` | zone | une impulsion **repousse les ennemis**, rien pour soi ; en solo, rien du tout | **à corriger** (6.2) |
| Feu | `forge` | zone | Forge ardente 25 s (lave, feu), ligne HUD `forge_ardente`, mais l'**icône par défaut est Chance** | icône à corriger (Résistance au feu) |
| Croissant (glace) | `feu_tour` | zone | « Chaleur » 30 s pour le camp, message en or | à vérifier : ligne et icône dans le HUD ? Sinon, ajouter |
| Piège | `noyau` | zone | Surcharge + immunité aux pièges 15 s, titre | ajouter une ligne HUD « Surcharge » (icône Résistance) |
| Jungle | `relique` | porteur | Bénédiction tant qu'on porte | à vérifier : quelque chose au moment de la **capture** (fin de garde) ? |
| Ténèbres | `flamme` | porteur | lumière autour du porteur pendant la panne seulement | à vérifier ; faible hors panne |
| Portes | `porte_doree` | porte | saut, Vitesse 8 s, « munitions pleines » | `refill` devient « recharges à zéro » (point 7) |

### 6.2 Cœur des Abysses
Une **« Faveur du Cœur »** pour les gagnants (le camp dans la zone), pendant 30 s (`abysses.heartBonusSeconds`) :
- effets vanilla visibles : **Puissance de conduit** (respiration, vision claire sous l'eau, hâte de minage) et **Grâce du dauphin** (nage rapide) ;
- **vision claire** : `AbyssesFx.onRenderFog` ouvre le brouillard sombre des Abysses pour le joueur qui porte la Faveur. C'est l'effet le plus « ressenti » ;
- un halo de particules `GLOW` et `BUBBLE` autour du joueur toutes les 10 ticks, et un message dans la barre d'action : « Faveur du Cœur : nage rapide et vision claire (30 s) ». Ce texte décrit la mécanique, sans lore inventé ;
- une ligne HUD `coeur_abysses`, icône Puissance de conduit ;
- l'impulsion contre les ennemis reste.

Pas d'immunité au Maelström par défaut : ce serait un gros changement d'équilibre, réservé à Duncan (question).

### 6.3 Une seule mécanique de « bonus de zone » pour le HUD
On crée une petite classe `arena/ArenaZoneBonuses.java`. Elle tient une table joueur → (type, tick de fin, durée totale), avec un fournisseur `ArenaHud` qui ajoute des `ArenaStatePayload.Bonus`, et un nettoyage à la sortie, à la mort et à la fermeture. Les gimmicks l'appellent dans leur `onCapture` : Abysses (nouveau), Piège (Surcharge), Croissant (Chaleur), Jungle et Ténèbres (si 6.1 montre un manque). La Forge garde son fournisseur et reçoit seulement une icône. On n'abstrait pas plus : chaque gimmick garde son effet de jeu.

Le client complète `ItemClientParts.bonusEffect` : `forge_ardente` → Résistance au feu, `chaleur` → Régénération, `coeur_abysses` → Puissance de conduit, `surcharge` → Résistance, `surtension` → Vitesse, `flamme` → Vision nocturne, `benediction` → Saut. Ce sont les mêmes icônes que celles de `PedestalRenderer`.

Ténèbres et Jungle : si le test 6.4 montre qu'une capture n'apporte aucun bonus perceptible, on ajoute un bonus modéré, noté au rapport et soumis à Duncan :
- Flamme : 20 s de Vision nocturne et d'immunité à l'Obscurité pour le porteur ;
- Relique : la Bénédiction prolongée de 10 s après la capture.

### 6.4 Preuve
GameTest `ArenaZoneRewardTests` : une méthode par objectif des 7 arènes, en suivant le montage des GameTests de gimmick existants (`ArenaPiegeTests`…). Deux joueurs de colonies différentes, pour passer la garde de l'adversaire ; le capteur déclenche la capture par la même voie que `/arene dev objectif <id> capturer`. On vérifie :
1. l'Influence du capteur a augmenté (> 0) ;
2. le capteur a un bonus perceptible : une entrée dans `ArenaHud.state(capteur).bonuses()` **et/ou** un effet ou modificateur attendu (Puissance de conduit pour le Cœur).

Le tableau « zone → Influence → bonus » du rapport est généré à partir de ces tests et relu.

---

## 7. Plus de munitions

### 7.1 Ce qui disparaît
- **Format des kits** : la clé `munition` disparaît de `data/interregne/arene_kit/*.json` (8 fichiers) et du kit de secours `ArenaKits.FALLBACK_JSON`. `ArenaKit.parse` **refuse** une clé `munition` avec un message clair (« munition n'existe plus »). Aucune compatibilité avec un ancien fichier : tout est dans le dépôt.
- `ArenaKit.Ammo`, `ArenaKit.ammoAfterSwap` et `ArenaKit.recharge()` sont supprimés. Tous les kits sont désormais « à recharge ».
- `ArenaKits.ammo` et `ammoItem`, `ArenaLoadout.giveAmmo`, `ammo` et la partie munitions de `applyCrystal` et du changement de kit sont supprimés ; il n'y a plus de munitions de départ.
- `ArenaAmmo` est supprimé. `reducedCooldown` est déplacé dans `ArenaCooldowns`, et `AmmoTest` est remplacé par un test sur `ArenaCooldowns.reducedCooldown`.
- **HUD** : la plaque munitions de `ArenaHudLayer.bottomRight` (icône et compteur) disparaît, la plaque de série reste. Les champs `ammoItem`, `ammo`, `ammoCap` et `recharge` sont retirés de `ArenaStatePayload` et de `ArenaHud.State` (le codec change en même temps des deux côtés : aucun mélange de versions possible). `Layout.lowAmmo` est supprimé.
- `ArenaPickups.watchAmmo`, `LAST_AMMO`, `forgetAmmo` (sauf le `VOID_HIT` qu'il nettoie) et `dropCrystals` sont supprimés : la mort ne fait plus tomber de cristaux. Les éclats de vie (`ArenaLifeShards`) tombent déjà à chaque mort.
- `ArenaKitScreen` : la ligne « Munition : … » ou « Sans munition… » disparaît.
- Textes : `interregne.arena.kits.ammo`, `kits.recharge`, `ammo.full`, `hud.ammo` sont retirés. `streak.reward.plein` devient « Série de %s : compétences rechargées », et `event.frenesie.active` devient « Recharges à zéro, socles pleins ». Les cristaux sont renommés « Petit cristal de recharge » et « Gros cristal de recharge ».

### 7.2 Armes à flèches sans flèches
Le kit Base et l'Archère ont un arc. Ce dernier ne tire que si `Player.getProjectile` trouve une flèche. On ajoute un écouteur NeoForge `LivingGetProjectileEvent` dans `ArenaLoadout` ou une nouvelle `ArenaInfiniteArrows`. Pour un joueur **en partie dans une arène**, dont l'arme est un `ProjectileWeaponItem` et qui n'a pas de projectile, il fournit `new ItemStack(Items.ARROW)` portant le composant `INTANGIBLE_PROJECTILE`.

La flèche est consommée sur cette pile fournie, jamais dans l'inventaire. `onEntityJoin` met déjà `pickup = DISALLOWED` dans une arène. **À vérifier à l'implémentation** : le nom exact de l'événement dans NeoForge 21.1.x figé, et que l'arc composite d'Archers passe bien par `getProjectile`. S'il n'y passe pas, on se replie sur l'enchantement Infinité posé par le kit, avec une flèche invisible d'un emplacement réservé. On le dira.

### 7.3 Les socles : nouvelle répartition
Les types de socle des fichiers d'arène ne changent pas (`cristal_petit`, `cristal_gros`, `bonus_petit`, `bonus_gros`) : on ne touche à aucun des 7 `arene/*.json`. Seul leur **contenu tiré** change. Il est organisé en **familles**, une couleur par famille, qui est aussi celle du faisceau et de l'anneau du socle. Le son est donné par la taille :

| Famille | Couleur | Icône sur le socle | Effet |
|---|---|---|---|
| **Vie** | rouge `#FF4545` | éclat de vie (modèle existant) | petite : +6 PV ; grande : +12 PV et 2 cœurs d'absorption pendant 10 s |
| **Faim** | orange `#FF9A2E` | ration d'arène (nouveau petit modèle Blockbench) | faim pleine, saturation +8 |
| **Boost** | cyan `#3FE0FF` | cristaux (modèles existants, renommés « de recharge ») | petit : −50 % sur les recharges en cours et Vitesse I 4 s ; gros : toutes les recharges à zéro et Vitesse II 4 s. Il est **toujours pris**, même sans recharge en cours, grâce à l'élan |
| **Bonus** | rose `#FF6BD5` | icône de l'effet | hâte, bond, invisibilité, vampirisme, peau de fer (les effets du n°1) |
| **Objet** | vert `#6BE36B` | l'objet | grenade, fumigène, fiole, perle, totem (n°1) |
| Grand bonus | violet (épique, inchangé) | Rage / Bouclier | inchangé |
| Socle doré | or (légendaire, inchangé) | objet rare | inchangé |

Tirage par type de socle, à poids égaux à l'intérieur d'une famille :

| Socle | Vie | Faim | Boost | Bonus | Objet |
|---|---|---|---|---|---|
| `cristal_petit` | 35 % (petite) | 15 % | 25 % (petit) | — | 25 % |
| `cristal_gros` | 30 % (grande) | — | 30 % (gros) | — | 40 % |
| `bonus_petit` | — | — | — | 75 % | 25 % |
| `bonus_gros` | Rage ou Bouclier, inchangé | | | | |

Justification : un socle de cristal reste un socle de **ressource** (vie, recharge), le bonus petit reste un socle d'**effet**. Les objets, rares et forts, sont répartis partout sans dominer. La couleur dit ce qu'on va prendre avant même de lire l'icône.

Les socles `fixe` donnent le Boost de leur taille. La Frénésie (`refillCrystals`) remplit les socles de cristal en Boost, ce qui tient la promesse « socles pleins » sans pluie d'objets.

- Code : une classe pure `arena/ArenaPedestalDraw.java` (familles, poids, tirage, couleur) remplace `ArenaPickups.draw`, `ammo` et `DRAWS`. `ArenaPickups.take` appelle `ArenaPedestalEffects.apply(player, contenu)` (vie, faim, boost, en plus de `ArenaBonuses` et `ArenaItemParts.give`). `rarity` et `color` passent par la famille. `PedestalRenderer` et `display` montrent les nouvelles icônes.
- Contenus nouveaux : `vie_petite`, `vie_grande`, `ration`, `boost_petit`, `boost_gros`, ajoutés à `/arene dev socle`.
- `ArenaStreakRewards.refill` : toutes les recharges à zéro, pour tous les kits. La Porte dorée et la Frénésie en profitent.
- Asset : le modèle de la **ration** se fait dans Blockbench (`.bbmodel` dans `art/`, export dans `assets/`). Si le MCP Blockbench ne répond pas, on le signale aussitôt et la famille Faim affiche provisoirement l'icône d'effet Saturation, sans repli silencieux.

### 7.4 Runes
Après ce point, le grep de `runes:` et `_stone` dans `arene_kit/`, `arena/` et `dev/gametest/Arena*` doit être vide. Les sorts eux-mêmes dépendent de la PR `fix/sorts-sans-runes` (voir 0.1). On ne touche ni à `spell_engine/server.json5`, ni aux boutiques de la cité.

### 7.5 Preuve
- JUnit : `ArenaPedestalDrawTest` (remplace `ArenaPickupDrawTest`). Chaque type ne donne que ses familles ; sur 20 000 tirages avec une graine fixe, les fréquences sont à ±2 points des poids ; chaque famille a une couleur distincte ; aucun contenu « munition ». `ArenaKitTest` : les 8 kits se lisent sans `munition`, et une clé `munition` est refusée. Le test de `reducedCooldown` est déplacé.
- GameTests mis à jour : `ArenaPickupTests` (prise de vie, faim, boost ; plus de cristaux à la mort), `ArenaKitTests` (aucun kit ne donne de flèche ni de rune ; l'arc tire sans flèche en partie, si l'événement est disponible sur le serveur de test), `ArenaPortesTests` et `ArenaCommonTests` (la recharge remplace les munitions).
- UiShot : les captures du HUD n'ont plus de plaque munitions ; `LayoutProbe` à 0 défaut. RouteShot : `/arene dev socle` montre les nouveaux contenus, une pose par famille.

---

## 8. Ordre de travail proposé (vagues)

1. **Vague A, socle** : build, JUnit et un passage de GameTests sur `fffa84f9` (référence) ; mesure `SmokeBench` **avant** (l'outil s'écrit en premier).
2. **Vague B, en parallèle** (zones de fichiers séparées) :
   - B1 : point 7 (munitions, socles, kits, HUD munitions) ;
   - B2 : points 4 et 5 (texte, vitesse, toit : `piege.json`, `.nbt`, script) ;
   - B3 : points 1 et 2 (grenade, fumigène, particule, commande de dev).
3. **Vague C** : point 3 (jauge ; touche `ArenaHudLayer`, donc après B1, qui retire la plaque munitions du même fichier) et point 6 (`ArenaZoneBonuses` ; touche `ArenaHud` et les gimmicks, après B1 et B2).
4. **Vague D, preuves** : GameTests complets, UiShot (influence, HUD), RouteShot (grenade, fumigène, toit, socles), `SmokeBench` après, `checkEnv`, monde de visite et plan de test.

Les tâches lourdes passent une par une par `heavy.sh` (un jeu tourne : 1 créneau).

## 9. Risques

- **`ArenaStatePayload`** change de forme : tout appelant (HudShots, GameTests, `ArenaRespawnScreen`) doit suivre. Le compilateur les trouve tous.
- **Particule translucide et shader Solas** : le rendu des particules peut différer sous shader. Les captures se font sans shader ; le brouillard intérieur garantit l'opacité au centre quel que soit le tri. À regarder par Duncan sous Solas.
- **`LivingGetProjectileEvent` et arcs moddés** : voir 7.2. Le repli Infinité est prévu.
- **Modification du `.nbt` du Piège** (consoles) : risque de casser l'alignement des tests du `.nbt` existants (`PiegeSpringCeilingTest`, presses, dalles). Le script est idempotent, et les JUnit du `.nbt` sont relancés.
- **Trappe du toit au-dessus des presses** : un joueur peut mourir écrasé après la chute. C'est voulu, et le crédit va au tireur par la règle des 10 s, mais c'est un piège fort : à confirmer en visite.
- **Bonus de zone** : effets d'équilibre (Grâce du dauphin dans une arène sous l'eau). Les durées sont modérées et réglables, et la liste est donnée au rapport.
- **Vitesse de la Surtension** : le cumul avec la Hâte ou la Bénédiction peut rendre le Piège nerveux ; la valeur est réglable (`surgeSpeed`).
- **Visite solo** : sans adversaire, ni Influence ni pulsation (0.2). Le monde de visite coupe la garde le temps de la visite ; sinon Duncan reverra « rien ».

## 10. Monde de visite et plan de test solo (pour le rapport)

- Monde : `SandboxV2` du worktree (`mod/run/client/saves/`), créatif, commandes activées (vérifier `level.dat`). Les 7 arènes viennent du mod.
- Le temps de la visite : `objectiveNeedsOpponent = false` dans `saves/SandboxV2/serverconfig/interregne-server.toml`, et `spell_cost_item_allowed = false` dans `run/client/config/spell_engine/server.json5`, tant que la PR runes n'est pas fusionnée. Les deux sont remis à la fin et notés au rapport.
- Client lancé pour Duncan : `ONESHOT_ALLOW_CLIENT=1 ONESHOT_TIMEOUT=43200` devant `heavy.sh`.
- Plan solo (environ 10 min) :
  1. Piège : lancer une grenade au sol (éclair, gerbe, débris, fumée, secousse, son grave), puis un fumigène (plein en un clin d'œil, opaque, large ; entrer dedans).
  2. Tuer un mannequin ou capturer : la jauge vient au-dessus du viseur, longue, dit « +N Objectif », puis repart.
  3. `/arene dev evenement piege actif` : tout le monde court plus vite (ligne « Surtension » dans le HUD) ; monter sur le toit : fléchettes, gaz et trappe partent seuls, et à la console.
  4. `/arene dev objectif piege capturer` : le sous-titre dit « Les pièges frappent l'ennemi ».
  5. Abysses, `/arene dev objectif abysses capturer` : Faveur du Cœur (nage rapide, eau claire, icône, message).
  6. Chaque arène : une capture donne de l'Influence et une ligne de bonus.
  7. Kits : plus de compteur de munitions ; l'arc tire sans flèches ; un mage lance ses sorts sans runes.
  8. Socles : couleurs par famille ; prendre une vie, une ration, un boost, un bonus, un objet.
