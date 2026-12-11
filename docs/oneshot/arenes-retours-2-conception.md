# Conception — Arènes, retours n°2 (visite solo + plus de munitions)

Fiche : `.claude/oneshot/arenes-retours-2/fiche.md`. Branche `feature/arenes-gameplay`, base `fffa84f9` (merge de `origin/main` déjà fait).
Document écrit après une lecture seule du code, puis **révisé après critique** (section R ci-dessous). Les numéros de point suivent la fiche.

## R. Révision après critique (2026-12-11)

Chaque critique a été vérifiée dans le code ou dans le `.nbt` (lecture nbtlib, origine `-52,68,-52`). Verdicts :

| # | Critique | Verdict | Où c'est corrigé |
|---|---|---|---|
| 1 | `toit_flechettes_ouest` contient la console (-23,94,-4) de `flechettes_bibliotheque` | **juste** (confirmé : `piege.json` et le `.nbt`) | 5.2 : volume déplacé à x -32..-23, z 5..12 |
| 2 | La trappe nord tombe sur les presses (carter en laiton y 90..92, plancher en barreaux et grilles) | **juste** sur la position. **Faux** sur l'étouffement : `ArenaTraps` ne remet un bloc du plancher que là où rien ne se tient (l. 1056) | 5.2 : trappe déplacée à l'ouest, x -32..-29, z -6..-3, sur 16 briques pleines, 6 blocs d'air dessous |
| 3 | La jauge au-dessus du viseur chevauche le titre vanilla (« SURCHARGE DU NOYAU ») | **juste** | 3.2 : la jauge évite la bande du titre quand un titre est affiché |
| 4 | L'Archère dépend des flèches pour ses sorts (`barrage`, `magic_arrow`) | **juste** | 0.1 et 7.2 |
| 5 | `SimpleParticleType` sans paramètre, budget faux, âge du nuage non synchronisé | **juste** sur les trois points | 2.2 |
| 6 | Brouillard annulé par `AbyssesFx`, pas de `ComputeFogColor`, sphère ≠ nuage visible | **juste** | 2.2 |
| 7 | La Surtension ne garantit pas que chaque piège du toit parte | **juste** (`autoFire` saute et décale l'alternance) | 5.2 et 5.4 |
| 8 | Commandes de dev fausses dans le plan solo, remise en état sans responsable | **juste** | 10 |
| 9 | Famille Faim faible, socle pris plein ou pas, `VOID_HIT` mort | **juste** | 7.3 et 7.1 |
| 10 | Débris sans bloc valide, mesure « avant » impossible dans l'ordre prévu | **juste** | 1.2 et 8 |
| 11 | Doublon du n°1 ; 9 des 11 consoles sont déjà à y=94 | **juste** | 5.2 : le script tient compte de toutes les consoles existantes |
| 12 | Doublon du n°2 + le plancher n'est pas en blocs pleins | **juste** | 5.2 |
| 13 | « Sol plein » ambigu pour les barreaux de fer | **juste** | 5.4 : définition écrite |
| 14 | Kits JSON écrits en dur dans des GameTests, invisibles au compilateur | **juste** (grep : `ArenaBonusTests`, `ArenaItemTests`, `ArenaCommonTests`, `ArenaKitTests`, `ArenaPickupTests`, `ArenaPortesTests`, `ArenaKits.FALLBACK_JSON`) | 7.1 et 7.5 |
| 15 | Le grep des runes oublie `client/arena` (`ArenaKitScreen` l. 424-451) | **juste** | 7.4 |
| 16 | Restes : `ArenaKitsPayload.recharge`, réglages `ammo*`, commentaires, `ArenaFeedLayoutTest` | **juste** | 7.1 |
| 17 | La jauge ignore le fil des éliminations et les éléments sous les annonces ; repli sur une valeur nulle ; position non figée | **juste** | 3.2 : position figée au départ, fil pris en compte, repli « sous les annonces » abandonné |
| 18 | Les tailles UiShot par défaut ne donnent que 2 échelles | **juste** (`UiShot.DEFAULT_SIZES` l. 52) | 3.4 : tailles explicites |
| 19 | La mesure CPU ne voit pas le coût GPU des grands quads ; budget faux | **juste** | 2.2 et 2.4 |
| 20 | Doublon du n°6 (brouillard) | **juste** | 2.2 |
| 21 | Doublon du n°8 (commandes) | **juste** | 10 |
| 22 | `serverconfig` partiel, `syncEnv` qui écrase, remise en état sans responsable | **juste** | 10 : monde de visite copié, réglages notés au rapport |
| 23 | Doublon du n°7 (Surtension) | **juste** | 5.2 |

## 0. À lire d'abord : dépendances et points qui ne tiennent pas tels quels

Aucun critère n'est impossible. Cinq points ne se prouvent pas comme la fiche le suppose, ou dépendent d'autre chose que ce chantier. Ils sont aussi repris dans les questions.

1. **Sorts sans coût en objet (point 7) : dépendance à une PR qui n'est pas sur `main`.** Le retrait global, c'est la ligne `"spell_cost_item_allowed": false` de `mod/env/config/spell_engine/server.json5`, dans le worktree `sorts-sans-runes-d5bc60`, non commitée à 18:50Z. Ce chantier ne refait pas ce travail. Conséquence, sur cette branche et tant que cette PR n'est pas fusionnée :
   - les sorts des kits **mage feu, mage givre, élémentaliste et paladin** ne se lancent plus, faute de runes ;
   - **deux sorts de l'Archère** ne se lancent plus non plus, faute de flèche : `archers:barrage` exige une flèche en inventaire (`cost.item = arrow`, `consume: false`) et `archers:magic_arrow` en consomme une. La flèche fournie à l'arc (7.2) ne passe pas par l'inventaire : elle ne compte pas pour Spell Engine.

   Le même réglage couvre les deux cas, puisqu'il coupe tout coût en objet. Pour la visite seulement, il est posé dans `mod/run/client/config/spell_engine/server.json5` du worktree (non versionné ; voir 10).
2. **« Capturer une zone donne toujours de l'Influence » contre la garde anti-farm.** `objectiveNeedsOpponent` vaut `true` par défaut (`Config.ARENA_OBJECTIVE_NEEDS_OPPONENT`). Un objectif ne paie rien sans adversaire actif d'une autre colonie, ce qui est **exactement le cas d'une visite solo**. Les tests prouvent l'Influence avec un adversaire présent. Le monde de visite coupe la garde (voir 10). Supprimer la garde en prod reste à Duncan.
3. **Performances du fumigène « avant/après ».** Le client de test caché est bridé à 30 images/s : le nombre d'images par seconde n'y mesure rien. On mesure le temps de rendu par image **GPU compris** (voir 2.4) et le nombre de particules vivantes, sur la même pose, avant puis après.
4. **« Un son plus fort ».** Minecraft plafonne le volume perçu d'un son à 1,0 : un volume supérieur n'agrandit que la portée. « Plus fort » se fait en **superposant plusieurs sons**, « plus grave » en baissant leur hauteur. Un vrai fichier de son libre demanderait un téléchargement, donc l'accord de Duncan : pas prévu.
5. **Titre vanilla et jauge.** La Surcharge du Noyau (et le stand de tir de la cité) envoient un titre vanilla. La jauge en vedette doit l'éviter : elle lit l'état du titre par un accesseur de mixin (3.2). C'est la seule touche de mixin du chantier.

Le reste est cohérent avec ce que la fiche déclare fixe. Les dégâts et le rayon de la grenade ne changent pas : le petit effet vient du rendu, pas de la puissance (voir 1.1).

---

## 1. Grenade : une vraie explosion

### 1.1 Constat
`ArenaItemParts.impact`, cas `GRENADE`, appelle `level.explode(..., GRENADE_POWER = 2.5, false, ExplosionInteraction.NONE)` puis joue `arene.objet.grenade` (le son vanilla `entity.generic.explode`, volume 2, hauteur 1). Avec `ExplosionInteraction.NONE`, le client choisit la particule **petite** : une seule bouffée `EXPLOSION` au lieu de l'`EXPLOSION_EMITTER`. C'est le « petit pet ». Les dégâts et le rayon viennent de `explode` : on n'y touche pas.

### 1.2 Architecture
- **Serveur** (`ArenaItemParts.impact`, cas grenade) : `explode` reste identique. On ajoute :
  - un `ArenaFxPayload.at(FX_CHANNEL = "objet", "grenade", at, 0xFFB040, 60, GRENADE_POWER)` envoyé aux joueurs à moins de 64 blocs ;
  - une **secousse** `ArenaShakePayload(intensité, 10 ticks)` pour chaque joueur à moins de `GRENADE_SHAKE_RANGE = 14` blocs, lanceur compris, d'intensité `GRENADE_SHAKE_MAX × (1 − d/14)` avec `GRENADE_SHAKE_MAX = 2,2`, sur le modèle de `ArenaBonuses` (Rage). Le client la multiplie déjà par `screenEffectScale` ;
  - **son** : trois sons joués ensemble. `arene.objet.grenade` (volume 4, hauteur 0,6), `arene.objet.grenade_grave` déclaré sur `entity.generic.explode` (volume 3, hauteur 0,45) et `arene.objet.grenade_queue` déclaré sur `entity.lightning_bolt.thunder` (volume 1,2, hauteur 1,6). Deux nouveaux événements, avec sous-titres fr/en.
- **Client** (`ItemClientParts.onFx`, nouveau cas `grenade`), particules vanilla seulement, en nombre fixe :
  - éclair : `FLASH` ×1 et `EXPLOSION_EMITTER` ×1 ;
  - gerbe : 40 `FLAME` et 25 `LAVA`, projetés en sphère à 0,35-0,6 bloc/tick ;
  - débris : 30 `BlockParticleOption(BLOCK, état)`. **Choix de l'état** : on descend depuis l'impact, sur 3 blocs au plus, jusqu'à un bloc solide qui a des particules de terrain (pas d'air, `getRenderShape() == MODEL`, ni barrière ni `LiquidBlock`). Sans résultat (grenade qui touche un joueur en l'air, barrière), repli sur `minecraft:stone`. **Dans l'eau** (le bloc de l'impact contient un fluide) : pas de débris, 30 `BUBBLE` et 12 `SPLASH` à la place. La règle est une fonction pure `GrenadeFx.debrisKind(...)` testée en JUnit ;
  - onde au sol : un anneau de 32 `POOF` à 1,5 bloc ;
  - fumée qui reste : 18 `CAMPFIRE_COSY_SMOKE` et 12 `LARGE_SMOKE` à faible vitesse (environ 4 s).
  Budget : environ 160 particules par grenade.
- Rien ne change dans `explode`, `sparesThrower` ni `ArenaWorldGuard`.

### 1.3 Fichiers
`arena/ArenaItemParts.java` (impact, constantes), `client/arena/parts/ItemClientParts.java` (dessin), nouvelle classe pure `client/arena/parts/GrenadeFx.java`, `assets/interregne/sounds.json`. Les sous-titres sont posés par la tâche des langues (voir 8). La commande de dev `/arene dev objet <grenade|fumigene> <x> <y> <z>` est écrite **avant**, par la tâche de mesure (voir 2.4 et 8), dans une nouvelle classe `arena/ArenaItemDev.java`.

### 1.4 Preuve
- JUnit `GrenadeFxTest` : la secousse décroît de `GRENADE_SHAKE_MAX` à 0 et vaut 0 au-delà de 14 blocs ; `GRENADE_POWER` vaut toujours 2,5 (garde-fou contre un changement de dégâts non décidé) ; `debrisKind` rend le repli pour l'air et la barrière, et « eau » pour un fluide.
- Rafale RouteShot : passe `grenade` dans un **nouveau** fichier de poses `tools/captures-arenes/piege-objets.txt` (pas `piege.txt`, que la tâche du toit modifie). La commande `arene dev objet grenade …` est répétée toutes les 30 ticks devant une pose fixe, 6 poses à la suite (`grenade-1` à `grenade-6`). La relecture vérifie l'éclair, la gerbe, les débris et la fumée. La secousse est couverte par le JUnit et la relecture du code.

---

## 2. Fumigène : presque instantané, opaque, large

### 2.1 Constat
`ArenaSmokeCloud` vit 8 s (`LIFE_TICKS = 160`) avec `RADIUS = 4`. Le client ajoute **6 `CAMPFIRE_COSY_SMOKE` par tick**, tirés au hasard dans le disque, tant que `tickCount < LIFE_TICKS - 20`. Rien n'est synchronisé (`defineSynchedData` vide) : l'âge vu par le client est son `tickCount` local. L'aveuglement (`pulse`) est une sphère de rayon `RADIUS + 0,5`.

### 2.2 Architecture
- **Une seule forme pour tout** : un ellipsoïde de demi-axe horizontal `RADIUS = 6,5` et de demi-hauteur `HALF_HEIGHT = 2,0`, centré à `position() + (0, 1,0, 0)`. Une fonction pure `ArenaSmokeCloud.inside(dx, dy, dz)` le décrit. Elle sert au **dessin** (placement des particules), au **brouillard** (caméra dans le nuage) et à l'**aveuglement** (`pulse`, sur les yeux du joueur). Un joueur sur un balcon 5 blocs au-dessus n'est donc plus aveuglé.
- **Âge synchronisé** : un `EntityDataAccessor<Integer> DATA_BORN` (le `gameTime` de naissance, écrit par le serveur au premier tick). Le client calcule `age = gameTime − born` et `remaining = LIFE_TICKS − age`. Un joueur qui commence à suivre le nuage tard (entrée, téléportation, distance de suivi) voit tout de suite le nuage plein, sans revoir la montée, et la fumée disparaît à la fin réelle du nuage serveur.
- **Une particule à nous**, `interregne:arena_smoke`, **avec options** : un `ParticleType<ArenaSmokeOptions>` (record `ArenaSmokeOptions(int life, float size)`, avec `MapCodec` et `StreamCodec`), enregistré par un `DeferredRegister<ParticleType<?>>` dans `ArenaItemParts`, fournisseur client dans `ItemClientParts` (`RegisterParticleProvidersEvent`). Les vitesses restent libres pour la poussée. Quad de 1,8 à 2,6 blocs, alpha 0,92, gris fumée avec une légère variation, rotation lente ; elle freine (0,8 par tick), ne monte pas, et fond sur ses 20 derniers ticks. Texture : les 12 images `minecraft:big_smoke_*` dans `assets/interregne/particles/arena_smoke.json`.
- **Montée en 0,5 s** : aux âges 1 à 8, le client émet 35 particules par tick, lancées du centre vers leur point cible dans l'ellipsoïde, avec une vitesse calculée pour l'atteindre au tick 10. Chacune reçoit `life = remaining − aléa(0..10)`, jamais plus que `remaining`. **Pas d'entretien** : aucune ne meurt avant la dernière demi-seconde. Un client qui découvre un nuage déjà monté (âge > 10) émet en une fois les 280 particules à leur place, immobiles, avec `life = remaining`. `ArenaSmokeCloud.radiusAt(age)` (pur) donne le rayon couvert, plein dès 10.
- **Budget réel** : **280 particules par nuage, fixe** pendant toute sa vie, contre 600 à 800 `CAMPFIRE_COSY_SMOKE` en régime établi aujourd'hui (6 par tick qui vivent 4 à 6 s). Le coût qui change de nature est le **remplissage GPU** : de grands quads translucides superposés. Il est mesuré (2.4) ; s'il dépasse le critère, on baisse le nombre (jusqu'à 180) avant la taille, et on le dit au rapport.
- **Opaque vu du dedans** : `ViewportEvent.RenderFog` (`near = 0`, `far ≈ 2,5`) et `ViewportEvent.ComputeFogColor` (gris fumée), quand la caméra est `inside` un nuage. Les deux écouteurs sont enregistrés avec `EventPriority.LOWEST` et `receiveCanceled = true`. Ils passent donc **après** `AbyssesFx`, qui annule `RenderFog`, et le nuage l'emporte dans les Abysses. La Faveur du Cœur (6.2) n'ajoute pas d'écouteur : elle se lit dans `AbyssesFx.onRenderFog` lui-même. L'ordre est donc défini : Abysses (avec ou sans Faveur), puis fumée.

### 2.3 Fichiers
`arena/entity/ArenaSmokeCloud.java` (ellipsoïde, `inside`, `radiusAt`, `DATA_BORN`, émission client), `arena/ArenaItemParts.java` (registre de particule), nouvelles classes `arena/ArenaSmokeOptions.java` et `client/arena/parts/ArenaSmokeParticle.java`, `client/arena/parts/ItemClientParts.java` (fournisseur, brouillard, couleur), `assets/interregne/particles/arena_smoke.json`, nouveau GameTest `dev/gametest/ArenaSmokeTests.java` (pas `ArenaItemTests`, que la tâche des munitions modifie).

### 2.4 Preuve
- JUnit `SmokeCloudTest` : `radiusAt(10) ≥ RADIUS × 0,95`, `radiusAt(0) == 0`, croissance monotone, `RADIUS ≥ 6` ; `inside` vrai à 6 blocs à l'horizontale, faux à 8, faux à 5 blocs au-dessus du centre ; la durée de vie donnée aux particules ne dépasse jamais `remaining`.
- GameTest `ArenaSmokeTests` : un ennemi à 6 blocs à l'horizontale est aveuglé par `pulse`, pas un ennemi à 8 blocs ni un ennemi 5 blocs au-dessus.
- Rafale RouteShot, passe `fumigene` dans `piege-objets.txt` : `arene dev objet fumigene …` une fois, puis 6 poses à 0 / 0,2 / 0,4 / 0,6 / 2 / 6 s depuis le même point, et une pose « dans le nuage ». La relecture vérifie la taille pleine vers 0,5 s et l'opacité.
- **Mesure avant/après**, `SmokeBench` (client, `client/dev/arena/`), activé par une passe RouteShot `fumigene-mesure` dans `piege-objets.txt`. Pendant ses 3 s de mesure, il appelle `RenderSystem.finish()` (un `glFinish`) à `RenderFrameEvent.Post`. Le temps `Pre`→`Post` compte alors le travail GPU de l'image, y compris le remplissage des quads translucides. Il note la moyenne et le 95e centile de ce temps, et le nombre de particules, sans nuage, avec 3 nuages superposés vus de l'extérieur, puis caméra dans un nuage. Il écrit `run/client/routeshot/mesures.txt`.
  - **Avant** : `SmokeBench` et la commande `/arene dev objet` sont écrits par la **première tâche**, sur le code actuel. La mesure « avant » se fait là, sur l'ancien nuage, sans autre worktree ni cherry-pick. Les chiffres sont recopiés dans `docs/oneshot/arenes-retours-2-mesures.md`.
  - **Après** : la tâche du fumigène relance la même passe et ajoute ses chiffres au même fichier.
  - Critère : avec 3 nuages, le temps GPU compris ne dépasse pas l'ancien de plus de 20 %, et le nombre de particules est plus bas qu'avant.

---

## 3. Jauge d'Influence : au centre pendant un gain, 5 fois plus longue

### 3.1 Constat
`client/arena/InfluenceGauge.java` dessine une plaque compacte en haut à gauche, sous les bonus (environ 40 px GUI). Les « +N » partent à gauche du viseur et volent vers la plaque. Au centre de l'écran on trouve : le viseur, la marque de touche et « +N PV » à droite (`HitMarkerHud`), les grandes annonces **sous** le viseur (`ArenaHudLayer.center`, à partir de `hauteur/2 + 14`), la pile du haut au centre (`GimmickHudLayer.LAST_CENTRE`), le fil des éliminations à droite (`killFeed`, dessiné juste après `topLeft`), les éléments `UNDER_CENTRE` et « en attente » de `GimmickHudLayer`, et le **titre vanilla** (couche `TITLE`, dessinée après `arena_hud`) : à l'échelle 4, de `h/2 − 40` à `h/2 − 4` environ, avec son sous-titre sous le centre.

### 3.2 Architecture
- **Classe pure** `client/arena/InfluenceSpotlight.java`, sans Minecraft, testable en JUnit. Entrées : taille d'écran en px GUI, bas de la pile du haut (`topLimit`), bord droit de la colonne de gauche, **boîte du fil des éliminations** (bord gauche et bas, de l'image précédente), **bande du titre vanilla** (haut, bas) ou rien, largeurs au repos et cible. Sortie : le rectangle « vedette », ou `null`.
  - largeur cible = `min(5 × largeur au repos, 0,6 × largeur d'écran, place libre entre la colonne de gauche et le fil)`, jamais moins de 3,5 × (sinon `null`) ;
  - hauteur = 18 px, plus 9 px pour la ligne de source si la place le permet ;
  - centrée, **au-dessus du viseur**, sous `topLimit + 4`, bord bas à au moins `AIM_CLEAR = 30` px au-dessus du viseur ;
  - **si un titre vanilla est affiché**, le bord bas passe aussi au-dessus de la bande du titre, avec 4 px de marge ;
  - **pas de repli « sous les annonces »** : cette zone est déjà pleine (annonces, sous-titre du titre, `UNDER_CENTRE`, « en attente ») et ses éléments ne lisent pas les boîtes déclarées. Si ça ne tient pas, `null` : la jauge s'allonge **sur place** en haut à gauche (largeur bornée par le fil), sans bouger.
- **Position figée au départ** : le rectangle est calculé une fois, au début du `GO`, puis gardé pendant `HOLD`. À chaque image, si la pile du haut, le fil ou un nouveau titre viennent le couper (même calcul de collision, pur et testé), la jauge passe directement en `RETURN`. Elle ne saute jamais d'une place à l'autre.
- **Titre vanilla** : l'accesseur de mixin existant `mixin/client/GuiSubtitlesAccessor` reçoit `@Accessor("title")` et `@Accessor("titleTime")` (champs de `Gui`). Le titre compte comme affiché quand `title != null && titleTime > 0`. La bande se calcule comme vanilla : échelle 4 autour de `h/2 − 10`. Le sous-titre est sous le viseur, donc déjà hors de la zone de la vedette.
- **`InfluenceGauge`** prend un état d'animation, réglé sur l'horloge `now()` déjà gelable pour UiShot :
  - au premier gain : `GO` en 180 ms (glisse et s'allonge, accélération douce), `HOLD` 1 600 ms, prolongé à chaque nouveau gain jusqu'à 3 s au plus, puis `RETURN` en 250 ms ;
  - en vedette, la plaque longue montre l'icône, le total qui roule, le gain « +N » en grand dans la couleur de sa source (`colour()`), et la source en clair : « Élimination », « Prime », « Série », « Objectif » (clés `interregne.arena.influence.source.*`, fr/en). La barre de progression de capture est conservée ;
  - les « +N » naissent dans la plaque vedette (petit saut et fondu de 300 ms). Le flash, le carillon et le roulement du chiffre restent.
- **Pas de chevauchement avec ce qui est dessiné après** : la boîte vedette est déclarée par `GimmickHudLayer.cover(...)`. Le **fil des éliminations** la lit aussi désormais : `killFeed` s'écarte des boîtes `COVERS` en plus de `LAST_CENTRE` (il descend sous la vedette). La pile du haut est lue à l'image précédente par un nouvel accesseur `GimmickHudLayer.lastCentreBottom()`. La boîte du fil est mémorisée à chaque image par `ArenaHudLayer` pour l'image suivante.
- Échelle : tout se calcule dans l'espace déjà réduit par `scale`.

### 3.3 Fichiers
`client/arena/InfluenceGauge.java`, nouvelle classe `client/arena/InfluenceSpotlight.java`, `client/arena/GimmickHudLayer.java` (accesseur), `client/arena/ArenaHudLayer.java` (entrées de la vedette, fil qui lit `COVERS`, boîte du fil mémorisée), `mixin/client/GuiSubtitlesAccessor.java` (deux accesseurs), `client/dev/arena/HudShots.java` (démos `SPOTLIGHT` et `SPOTLIGHT_WORST`).

### 3.4 Preuve
- JUnit `InfluenceSpotlightTest` : pour 854×480 en GUI 2, et 1553×1011 en GUI 2, 3 et 4, avec ou sans pile du haut, colonne de bonus, fil de 4 lignes et titre affiché : le rectangle est dans l'écran ; il mesure au moins 4 fois la largeur au repos (sauf plafond, jamais sous 3,5 fois) ; il ne coupe ni la zone de visée, ni la pile du haut, ni la colonne de gauche, ni le fil, ni la bande du titre. Avec une pile géante : `null`. La collision qui déclenche `RETURN` est testée.
- UiShot `arene-hud-influence` avec **`sizes=1553x1011@4,1553x1011@3,854x480@2`** (passées explicitement : les tailles par défaut ne donnent que 2 échelles) : démo `SPOTLIGHT` (figée au milieu de `HOLD`, « +12 Prime ») et démo `SPOTLIGHT_WORST` (vedette, annonce PENTAKILL, prime, 4 lignes de fil, titre « SURCHARGE DU NOYAU »). Captures relues, `LayoutProbe` à 0 défaut.

---

## 4. Texte de la Surcharge du Noyau

- `lang/fr_fr.json` : `interregne.arena.piege.overload_ours` devient « Les pièges frappent l'ennemi ». `lang/en_us.json` : « The traps strike the enemy ».
- `arena/gimmick/PiegeGimmick.java` l. 938 : le texte de repli `translatableWithFallback` est mis à jour de la même façon.
- `mod/docs/arenes-retours-1/5-6-noyau-surtension.md` : la citation est mise à jour si elle y figure.
- Preuve : JUnit `OverloadTextTest`, qui lit les deux fichiers de langue (valeurs exactes) et `PiegeGimmick.java` comme texte (« pas vous » n'y figure plus). Il est écrit par la tâche du Piège, après la tâche des langues.

---

## 5. Surtension (Piège) : tout le monde plus vite, pièges sur le toit

### 5.1 Vitesse pendant la Surtension
- `PiegeGimmick.tick`, quand `surge` est vrai : chaque combattant reçoit un modificateur transitoire `MOVEMENT_SPEED`, id `interregne:arene_surtension_vitesse`, opération `ADD_MULTIPLIED_BASE`, valeur `piege.surgeSpeed` (défaut 0,30, de 0 à 2), par `addOrUpdateTransientModifier` comme `ArenaBonuses.modify`. Il se cumule avec la Hâte, ce qui est voulu.
- **Retrait** dans `endSurge`, dans `onClose`, et par un balayage à chaque tick (tout porteur qui n'est pas combattant d'un Piège en Surtension le perd : mort, sortie, zone sûre, déconnexion), plus un hook `ArenaSessions.addExitHook`.
- Lisible : une ligne de bonus « Surtension » (type `surtension`) dans la pile du HUD, avec le temps restant de l'événement, ajoutée par un fournisseur `ArenaHud` comme la Forge. L'icône Vitesse est posée par la tâche des zones (6.3). Étincelles aux pieds des joueurs qui courent, toutes les 10 ticks.

### 5.2 Pièges du toit
Le **toit** est la grande surface du labo à y=93, où l'on marche à y=94. Aujourd'hui, aucun volume de piège n'y est, mais **9 des 11 consoles existantes y sont déjà** (y=94). Les volumes ci-dessous ont été choisis sur une lecture du `.nbt` : y 94 à 96 vides, aucune console existante dedans ni à moins de 3 blocs.

| id | type | volume | plancher | idée |
|---|---|---|---|---|
| `toit_flechettes_ouest` | `flechettes` | x -32..-23, y 94..96, z 5..12 | — | la bande sud-ouest du toit ; sol : 61 briques et 19 pierres lisses, aucun barreau |
| `toit_gaz_est` | `gaz` | x 20..31, y 94..97, z -12..-3 | — | le toit vitré est (100 verres, 20 pierres lisses), loin des atterrissages (22,94,-23) et (21,94,23) |
| `toit_trappe_ouest` | `trappe` | x -32..-29, y 93..96, z -6..-3 | x -32..-29, y 93, z -6..-3 | 16 briques pleines, **6 blocs d'air dessous** (y 87..92), sol en briques à y=86 : on tombe de 7 blocs **dans la bibliothèque**, dans le volume de `flechettes_bibliotheque` (x -33..-19, z -7..6). Pas de presse, pas de mécanisme Create |

- La trappe nord de la première version est **abandonnée** : son plancher était en barreaux, grilles et briques, et dessous il y avait le carter en laiton de `presse_nord_2` (y 90..92) et des roues dentées. Le risque d'étouffement, lui, n'existait pas : `ArenaTraps` ne remet un bloc du plancher que là où rien ne se tient.
- **Consoles** : 1 ou 2 par piège, posées sur le toit à 8-14 blocs de leur volume, vue dégagée. Blocs `interregne:arena_console` ajoutés à `data/interregne/structure/arene/piege.nbt` par un script versionné `mod/tools/piege_toit.py` (nbtlib, idempotent). Il vérifie : air à la position et au-dessus, sol plein dessous ; la console n'est dans **aucun** volume ni plancher de piège (anciens et nouveaux), ni dans une zone sûre, ni à moins de 2 blocs d'un atterrissage, d'un socle ou d'une **console existante** (les 11 de `piege.json`). Il refuse aussi un volume qui contient une console existante. C'est la même méthode que pour le plafond du ressort (`324e6527`).
- **Pendant la Surtension** : la sélection du tir automatique change. `autoFire` ne prend plus « le suivant dans une liste mélangée » : il applique une fonction pure, `PiegeGimmick.nextSurgeTrap(labo, toit, firedThisSurge, running, lastGroup)` :
  1. le groupe attendu alterne (labo, toit, labo…) ;
  2. dans ce groupe, un piège **pas encore parti** pendant cette Surtension passe en priorité, puis le reste dans l'ordre mélangé ;
  3. les pièges en cours (`running`) sont sautés ; si tout le groupe attendu est en cours, on prend l'autre groupe **sans** inverser l'alternance suivante ;
  4. un tir de console par un joueur pendant la Surtension compte comme « parti ».
  Avec 15 s et un tir toutes les 40 ticks (premier à +20), cela fait 7 tirs, dont 3 au moins sur le toit, et chaque piège du toit part au moins une fois, même si un joueur en tire un juste avant son tour. Les pièges du toit sont reconnus par le préfixe d'id `toit_` (Javadoc, vérifié par `validate`).
- Option non retenue sans accord : des **dalles à arcs sur le toit** (mâts avec paratonnerre, changement visible du build). Voir les questions.

### 5.3 Fichiers
`arena/gimmick/PiegeGimmick.java` (vitesse, `nextSurgeTrap`, fournisseur HUD, texte de repli du point 4), `arena/gimmick/PiegeParts.java` (hooks), `data/interregne/arene/piege.json` (3 pièges), `structure/arene/piege.nbt` (consoles), `mod/tools/piege_toit.py`, `tools/captures-arenes/piege.txt` (poses du toit), `dev/gametest/ArenaPiegeTests.java`, nouveaux JUnit. Le réglage `piege.surgeSpeed` est ajouté à `Config.java` par la tâche des langues et réglages (voir 8).

### 5.4 Preuve
- GameTest `ArenaPiegeTests.surtensionVitesse` : un combattant a sa `MOVEMENT_SPEED` au-dessus de `base × 1,25` pendant la Surtension, revient à la base après `endSurge`, et perd le modificateur s'il sort de l'arène ou meurt pendant la Surtension.
- GameTest `ArenaPiegeTests.surtensionToit` : Surtension complète forcée, une console de `toit_gaz_est` tirée par un joueur 1 tick avant le premier tir automatique ; à la fin, chacun des 3 pièges du toit est parti au moins une fois.
- JUnit `PiegeRoofTrapsTest`, sur le vrai `piege.json` et le vrai `piege.nbt` : au moins 3 pièges `toit_*` ; chaque volume est au-dessus du toit (y ≥ 93 pour la trappe, y ≥ 94 sinon) ; **sol plein** à y=93 sous au moins 80 % des colonnes de chaque volume, où « plein » veut dire un bloc à collision complète (`stone_bricks`, `smooth_stone`, `glass`…), **les barreaux de fer et les grilles de cuivre ne comptant pas** ; le plancher de la trappe est à y=93, fait **à 100 %** de blocs pleins au sens ci-dessus, avec de l'air sur les 6 blocs dessous ; chaque console est un bloc `arena_console` dans le `.nbt` ; aucune console (ancienne ou nouvelle) n'est dans un volume ou un plancher, une zone sûre, ou à moins de 2 blocs d'un atterrissage ou d'un socle.
- JUnit `PiegeSurgeOrderTest` sur `nextSurgeTrap` : alternance ; priorité aux pièges pas encore partis ; avec des pièges en cours et un tir de console avant son tour, les 3 pièges du toit apparaissent dans les 7 tirs.
- GameTest `ArenaPiegeTests.toitPiege` : un ennemi dans `toit_flechettes_ouest` prend des dégâts quand la console est tirée ; le plancher de `toit_trappe_ouest` s'ouvre puis se referme.
- JUnit `OverloadTextTest` (point 4).
- RouteShot : poses `piege-toit-*` (vue d'ensemble, chaque piège) dans `piege.txt`, et une passe `surtension-toit` qui maintient la Surtension et prend une rafale.

---

## 6. Zones capturables : Influence et bonus partout

### 6.1 État relevé (à confirmer par les tests)
Tous les objectifs ont `"points": 0`, donc `influenceObjectiveDefault` = **5 Influence**, payés par `ArenaScoring.objective` **seulement si un adversaire actif est présent** (voir 0.2).

| Arène | Objectif | Type | Bonus aujourd'hui | Verdict |
|---|---|---|---|---|
| Abysses | `coeur` | zone | une impulsion **repousse les ennemis**, rien pour soi ; en solo, rien du tout | **à corriger** (6.2) |
| Feu | `forge` | zone | Forge ardente 25 s, ligne HUD `forge_ardente`, mais l'**icône par défaut est Chance** | icône à corriger (Résistance au feu) |
| Croissant (glace) | `feu_tour` | zone | « Chaleur » 30 s pour le camp, message en or | à vérifier : ligne et icône dans le HUD ? Sinon, ajouter |
| Piège | `noyau` | zone | Surcharge + immunité aux pièges 15 s, titre | ajouter une ligne HUD « Surcharge » (icône Résistance) |
| Jungle | `relique` | porteur | Bénédiction tant qu'on porte | à vérifier : quelque chose au moment de la **capture** ? |
| Ténèbres | `flamme` | porteur | lumière autour du porteur pendant la panne seulement | à vérifier ; faible hors panne |
| Portes | `porte_doree` | porte | saut, Vitesse 8 s, « munitions pleines » | `refill` devient « recharges à zéro » (point 7) |

### 6.2 Cœur des Abysses
Une **« Faveur du Cœur »** pour les gagnants (le camp dans la zone), pendant 30 s (`abysses.heartBonusSeconds`, ajouté à `Config.java` par la tâche des langues et réglages) :
- effets vanilla visibles : **Puissance de conduit** et **Grâce du dauphin** ;
- **vision claire** : `AbyssesFx.onRenderFog` ouvre lui-même le brouillard sombre pour le joueur qui porte la Faveur (pas de nouvel écouteur ; voir 2.2 pour l'ordre avec la fumée) ;
- un halo de particules `GLOW` et `BUBBLE` toutes les 10 ticks, et un message dans la barre d'action : « Faveur du Cœur : nage rapide et vision claire (30 s) ». Le texte décrit la mécanique, sans lore inventé ;
- une ligne HUD `coeur_abysses`, icône Puissance de conduit ;
- l'impulsion contre les ennemis reste.

Pas d'immunité au Maelström par défaut : gros changement d'équilibre, réservé à Duncan (question).

### 6.3 Une seule mécanique de « bonus de zone » pour le HUD
Petite classe `arena/ArenaZoneBonuses.java` : table joueur → (type, tick de fin, durée totale), fournisseur `ArenaHud` qui ajoute des `ArenaStatePayload.Bonus`, nettoyage à la sortie, à la mort et à la fermeture. Les gimmicks l'appellent dans leur `onCapture` : Abysses (nouveau), Piège (Surcharge), Croissant (Chaleur), Jungle et Ténèbres (si 6.1 montre un manque). La Forge garde son fournisseur et reçoit seulement une icône.

Le client complète `ItemClientParts.bonusEffect` : `forge_ardente` → Résistance au feu, `chaleur` → Régénération, `coeur_abysses` → Puissance de conduit, `surcharge` → Résistance, `surtension` → Vitesse, `flamme` → Vision nocturne, `benediction` → Saut. Mêmes icônes que `PedestalRenderer`.

Ténèbres et Jungle : si le test 6.4 montre qu'une capture n'apporte aucun bonus perceptible, on ajoute un bonus modéré, noté au rapport et soumis à Duncan :
- Flamme : 20 s de Vision nocturne et d'immunité à l'Obscurité pour le porteur ;
- Relique : la Bénédiction prolongée de 10 s après la capture.

### 6.4 Preuve
GameTest `ArenaZoneRewardTests` : une méthode par objectif des 7 arènes, sur le montage des GameTests de gimmick existants. Deux joueurs de colonies différentes ; le capteur déclenche la capture par la même voie que `/arene dev objectif <id de l'objectif> capturer`. On vérifie l'Influence du capteur (> 0) et un bonus perceptible : une entrée dans `ArenaHud.state(capteur).bonuses()` **et/ou** l'effet attendu. Le tableau « zone → Influence → bonus » du rapport en est tiré.

---

## 7. Plus de munitions

### 7.1 Ce qui disparaît
- **Format des kits** : la clé `munition` disparaît des 8 `data/interregne/arene_kit/*.json` et de `ArenaKits.FALLBACK_JSON`. `ArenaKit.parse` **refuse** une clé `munition` avec un message clair. Aucune compatibilité avec un ancien fichier.
- **Kits JSON écrits en dur dans les GameTests** (chaînes, invisibles au compilateur) : `ArenaBonusTests` (l. 38), `ArenaItemTests` (l. 74), `ArenaCommonTests` (l. 64), `ArenaKitTests` (l. 82-96), `ArenaPickupTests` (l. 54-57), `ArenaPortesTests`. Tous perdent leur clé `munition`. Le grep de `"munition"` dans `src/main/java` et `src/test/java` doit être vide à la fin, hors message de refus de `ArenaKit.parse` et son test.
- `ArenaKit.Ammo`, `ammoAfterSwap` et `recharge()` sont supprimés : tous les kits sont « à recharge ». `ArenaKitsPayload.Kit.recharge` (champ et codec) disparaît aussi.
- `ArenaKits.ammo` et `ammoItem`, `ArenaLoadout.giveAmmo`, `ammo` et la partie munitions de `applyCrystal` et du changement de kit sont supprimés.
- `ArenaAmmo` est supprimé ; `reducedCooldown` part dans `ArenaCooldowns` ; `AmmoTest` est remplacé par un test sur `ArenaCooldowns.reducedCooldown`.
- **Réglages morts** retirés de `Config.java` : `ammoSmall`, `ammoLarge`, `ammoDropShare`, et `pickupsItemShare` (remplacé par les poids de 7.3). Si `checkEnv` signale ensuite une dérive de `mod/env/config/interregne-server.toml`, la tâche la règle par `./gradlew captureConfig`.
- **HUD** : la plaque munitions de `ArenaHudLayer.bottomRight` disparaît, la plaque de série reste. `ammoItem`, `ammo`, `ammoCap` et `recharge` sont retirés de `ArenaStatePayload` et de `ArenaHud.State`. `Layout.lowAmmo` est supprimé et `ArenaFeedLayoutTest` adapté.
- `ArenaPickups.watchAmmo`, `LAST_AMMO`, `forgetAmmo`, `dropCrystals` **et `VOID_HIT`** sont supprimés (son seul usage restant était `dropCrystals`). La mort ne fait plus tomber de cristaux ; les éclats de vie tombent déjà.
- `ArenaKitScreen` : la ligne « Munition : … » disparaît, ainsi que les runes des listes de démonstration (l. 424-437) et le test `endsWith("_stone") || endsWith("arrow")` (l. 451).
- Commentaires à jour : `ArenaSessions` (l. 116, cristaux à la mort), `CommonClientParts` (l. 199, « munitions pleines »), `ArenaHud`, `ArenaStreakRewards`.
- Textes (posés par la tâche des langues) : `interregne.arena.kits.ammo`, `kits.recharge`, `ammo.full`, `hud.ammo` retirés ; `streak.reward.plein` devient « Série de %s : compétences rechargées » ; `event.frenesie.active` devient « Recharges à zéro, socles pleins » ; cristaux renommés « Petit cristal de recharge » et « Gros cristal de recharge ».

### 7.2 Armes à flèches sans flèches
Le kit Base et l'Archère ont un arc. On ajoute un écouteur NeoForge `LivingGetProjectileEvent` dans une nouvelle classe `ArenaInfiniteArrows` : pour un joueur **en partie**, dont l'arme est un `ProjectileWeaponItem` sans projectile, il fournit `new ItemStack(Items.ARROW)` avec le composant `INTANGIBLE_PROJECTILE`. `onEntityJoin` met déjà `pickup = DISALLOWED` dans une arène. **À vérifier à l'implémentation** : le nom exact de l'événement dans NeoForge 21.1.x et le passage de l'arc d'Archers par `getProjectile`. Sinon, repli sur Infinité posé par le kit avec une flèche dans un emplacement réservé, dit au rapport.

**Sorts de l'Archère** : cet écouteur ne couvre pas le coût en objet de Spell Engine (`barrage`, `magic_arrow`). Ils dépendent du réglage global `spell_cost_item_allowed = false` de la PR `fix/sorts-sans-runes` (0.1). On ne met pas de flèche dans le kit pour les contourner : ce serait une munition, ce que la fiche retire. Le GameTest des kits vérifie que l'Archère n'a aucune flèche ; le lancement de `barrage` sans flèche n'est vérifié que si le réglage est actif sur le serveur de test (sinon le test le note et passe).

### 7.3 Les socles : nouvelle répartition
Les types de socle des fichiers d'arène ne changent pas (`cristal_petit`, `cristal_gros`, `bonus_petit`, `bonus_gros`) : aucun des 7 `arene/*.json` n'est touché. Le **contenu tiré** est organisé en **familles**, une couleur par famille (faisceau et anneau du socle) :

| Famille | Couleur | Icône sur le socle | Effet |
|---|---|---|---|
| **Vie** | rouge `#FF4545` | éclat de vie (modèle existant) | petite : +6 PV ; grande : +12 PV et 2 cœurs d'absorption 10 s |
| **Faim** | orange `#FF9A2E` | ration d'arène (petit modèle Blockbench) | **instantané** : faim pleine, saturation +8 et Régénération I 3 s |
| **Boost** | cyan `#3FE0FF` | cristaux (modèles existants, « de recharge ») | petit : −50 % sur les recharges en cours et Vitesse I 4 s ; gros : toutes les recharges à zéro et Vitesse II 4 s |
| **Bonus** | rose `#FF6BD5` | icône de l'effet | hâte, bond, invisibilité, vampirisme, peau de fer (n°1) |
| **Objet** | vert `#6BE36B` | l'objet | grenade, fumigène, fiole, perle, totem (n°1) |
| Grand bonus | violet (inchangé) | Rage / Bouclier | inchangé |
| Socle doré | or (inchangé) | objet rare | inchangé |

Tirage par type de socle, à poids égaux à l'intérieur d'une famille :

| Socle | Vie | Faim | Boost | Bonus | Objet |
|---|---|---|---|---|---|
| `cristal_petit` | 40 % (petite) | 10 % | 25 % (petit) | — | 25 % |
| `cristal_gros` | 30 % (grande) | — | 30 % (gros) | — | 40 % |
| `bonus_petit` | — | — | — | 75 % | 25 % |
| `bonus_gros` | Rage ou Bouclier, inchangé | | | | |

- **Faim, pourquoi la garder** : la faim est remise à 20 à chaque réapparition (`ArenaSessions.refresh`) et les kits ont 4 pains, donc elle ne compte que pour les longues vies. La ration la rend utile en combat : instantanée (le pain prend 1,6 s), avec une courte régénération. Sa part baisse à 10 %, au profit de la Vie. Retirer le pain des kits serait un changement de kit : question à Duncan, pas fait.
- **Socle plein ou pas** : un socle **Vie** n'est pas pris par un joueur à la vie pleine, un socle **Faim** pas par un joueur à faim pleine avec une saturation d'au moins 10. Il reste en place, comme aujourd'hui un cristal pour un joueur aux munitions pleines. **Boost**, **Bonus** et **Objet** sont toujours pris (le Boost grâce à sa Vitesse). La règle est une fonction pure `ArenaPedestalDraw.wanted(famille, vie pleine, faim pleine)`.
- Justification : un socle de cristal reste un socle de **ressource** (vie, recharge), le bonus petit reste un socle d'**effet**. Les objets sont répartis partout sans dominer. La couleur dit ce qu'on va prendre avant de lire l'icône.
- Les socles `fixe` donnent le Boost de leur taille. La Frénésie (`refillCrystals`) remplit les socles de cristal en Boost : « socles pleins » sans pluie d'objets.
- Code : une classe pure `arena/ArenaPedestalDraw.java` (familles, poids, tirage, couleur, `wanted`) remplace `ArenaPickups.draw`, `ammo` et `DRAWS`. `ArenaPickups.take` appelle `ArenaPedestalEffects.apply(player, contenu)`. `rarity` et `color` passent par la famille. `PedestalRenderer` et `display` montrent les nouvelles icônes.
- Contenus nouveaux : `vie_petite`, `vie_grande`, `ration`, `boost_petit`, `boost_gros`, ajoutés à `/arene dev socle`.
- `ArenaStreakRewards.refill` : toutes les recharges à zéro, pour tous les kits.
- Asset : la **ration** se modélise dans Blockbench (`.bbmodel` dans `art/`, export dans `assets/`). Si le MCP Blockbench ne répond pas, on le signale aussitôt ; la famille Faim affiche provisoirement l'icône d'effet Saturation, sans repli silencieux.

### 7.4 Runes
Après ce point, le grep de `runes:` et `_stone` dans `arene_kit/`, `arena/`, **`client/arena/`** et `dev/gametest/Arena*` doit être vide. Les sorts eux-mêmes dépendent de la PR `fix/sorts-sans-runes` (0.1). On ne touche ni à `mod/env/config/spell_engine/server.json5`, ni aux boutiques de la cité.

### 7.5 Preuve
- JUnit : `ArenaPedestalDrawTest` (remplace `ArenaPickupDrawTest`) : chaque type ne donne que ses familles ; sur 20 000 tirages à graine fixe, fréquences à ±2 points des poids ; couleurs distinctes ; `wanted` ; aucun contenu « munition ». `ArenaKitTest` : les 8 kits se lisent sans `munition`, une clé `munition` est refusée. Test de `reducedCooldown` déplacé. `ArenaFeedLayoutTest` adapté.
- GameTests mis à jour : `ArenaPickupTests` (prise de vie, faim, boost ; socle Vie laissé à un joueur plein ; plus de cristaux à la mort), `ArenaKitTests` (aucun kit ne donne de flèche ni de rune ; l'arc tire sans flèche en partie), `ArenaPortesTests` et `ArenaCommonTests` (la recharge remplace les munitions), `ArenaBonusTests` et `ArenaItemTests` (kits sans `munition`).
- UiShot : HUD sans plaque munitions, `LayoutProbe` à 0 défaut. RouteShot : `/arene dev socle`, une pose par famille, dans un nouveau fichier `tools/captures-arenes/socles.txt`.

---

## 8. Découpage en tâches (remplace l'ancien ordre par vagues)

Règle : deux tâches sans dépendance ne touchent jamais les mêmes fichiers. Les fichiers partagés par nature ont un seul propriétaire à la fois :
- **langues** (`fr_fr.json`, `en_us.json`) et **ajouts** à `Config.java` (`piege.surgeSpeed`, `abysses.heartBonusSeconds`) : tâche T1, en premier. Les autres tâches lisent ces clés sans toucher aux fichiers. Seule T4 retire ensuite des réglages de `Config.java` ;
- `ItemClientParts.java` : T3 (grenade, fumée) puis T7 (icônes de bonus) ;
- `ArenaHudLayer.java`, `HudShots.java` : T4 puis T6 ;
- `PiegeGimmick.java` : T5 puis T7 ;
- `ArenaItemParts.java` : T2 (une ligne d'enregistrement) puis T3 ;
- poses RouteShot : un fichier par tâche (`piege-objets.txt` pour T2 puis T3, `piege.txt` pour T5, `socles.txt` pour T4).

| Tâche | Contenu | Après |
|---|---|---|
| T1 | langues et réglages : toutes les clés fr/en du chantier, retraits et renommages, `Config` (ajouts) | — |
| T2 | `SmokeBench`, `/arene dev objet`, mesure « avant » | — |
| T3 | grenade et fumigène | T2 |
| T4 | munitions, kits, socles, HUD munitions, ration | T1 |
| T5 | Surcharge (texte de repli), vitesse de Surtension, pièges du toit | T1 |
| T6 | jauge d'Influence en vedette | T4 |
| T7 | bonus de zone et Faveur du Cœur, icônes | T3, T4, T5 |

Les tâches lourdes passent une par une par `heavy.sh` (un jeu tourne : 1 créneau).

## 9. Risques

- **`ArenaStatePayload` et `ArenaKitsPayload`** changent de forme : tout appelant (HudShots, GameTests, `ArenaRespawnScreen`, `ArenaKitScreen`) doit suivre. Le compilateur les trouve ; les kits JSON en chaînes des GameTests, non (7.1).
- **Particule translucide et shader Solas** : rendu à regarder par Duncan sous Solas. Le brouillard intérieur garantit l'opacité au centre.
- **Remplissage GPU** des grands quads : mesuré (2.4), avec un plan de repli (moins de particules).
- **`LivingGetProjectileEvent` et arcs moddés** : voir 7.2.
- **Sorts de l'Archère, des mages et du paladin** inutilisables sur cette branche tant que la PR des runes n'est pas fusionnée (0.1).
- **Mixin** : deux accesseurs ajoutés à `GuiSubtitlesAccessor` (champs `title` et `titleTime` de `Gui`). Noms vérifiés sur les mappings de la version figée à l'implémentation.
- **Modification du `.nbt` du Piège** (consoles) : les JUnit du `.nbt` (`PiegeSpringCeilingTest`, presses, dalles) sont relancés. Script idempotent.
- **Trappe du toit dans la bibliothèque** : chute de 7 blocs (environ 2 cœurs) dans le volume des fléchettes ; combo voulu avec `flechettes_bibliotheque`, à confirmer en visite.
- **Bonus de zone** : effets d'équilibre (Grâce du dauphin sous l'eau). Durées modérées et réglables, liste au rapport.
- **Vitesse de la Surtension** : réglable (`surgeSpeed`).

## 10. Monde de visite et plan de test solo (pour le rapport)

- **Monde** : une **copie** de `SandboxV2` nommée `Visite_arenes_2`, dans `mod/run/client/saves/` du worktree. On ne touche pas à `SandboxV2` lui-même (pas de dérive de monde pour `checkEnv`). Créatif, commandes activées (vérifier `level.dat`).
- **Garde anti-farm** : dans `Visite_arenes_2/serverconfig/`, on pose une **copie complète** de `mod/run/client/config/interregne-server.toml` (un fichier partiel remettrait les clés absentes aux défauts du code), avec seulement `objectiveNeedsOpponent = false`. Ce réglage ne vit que dans ce monde : rien à remettre.
- **Coût en objet des sorts** : `spell_cost_item_allowed = false` dans `mod/run/client/config/spell_engine/server.json5` du worktree, tant que la PR des runes n'est pas fusionnée. `checkEnv` signalera un **AVERTISSEMENT** de dérive de config : il est justifié au rapport. **Remise en état** : personne pendant la visite (le client tourne jusqu'à 12 h) ; le rapport dit à Duncan que le prochain `./gradlew syncEnv` du worktree remet le fichier, et que la fusion de la PR des runes le rend de toute façon identique.
- Client lancé pour Duncan : `ONESHOT_ALLOW_CLIENT=1 ONESHOT_TIMEOUT=43200` devant `heavy.sh`.
- Plan solo (environ 10 min), commandes vérifiées dans le code (`ArenaEvents` l. 104-109 : id de l'événement ; `ArenaObjectives` l. 265 : id de l'objectif) :
  1. Piège : lancer une grenade au sol (éclair, gerbe, débris, fumée, secousse, son grave), puis un fumigène (plein en un clin d'œil, opaque, large ; entrer dedans). Ou `/arene dev objet grenade <x> <y> <z>`.
  2. Capturer le Noyau : la jauge vient au-dessus du viseur, longue, dit « +5 Objectif », puis repart, sans toucher le titre.
  3. `/arene dev evenement surtension actif` : tout le monde court plus vite (ligne « Surtension ») ; monter sur le toit : fléchettes (sud-ouest), gaz (toit vitré est) et trappe (ouest, chute dans la bibliothèque) partent seuls, et à la console.
  4. `/arene dev objectif noyau capturer` : le sous-titre dit « Les pièges frappent l'ennemi ».
  5. Abysses, `/arene dev objectif coeur capturer` : Faveur du Cœur (nage rapide, eau claire, icône, message).
  6. Chaque arène : `/arene dev objectif <forge|feu_tour|relique|flamme|porte_doree> capturer` donne de l'Influence et une ligne de bonus.
  7. Kits : plus de compteur de munitions ; l'arc tire sans flèches ; un mage et l'Archère lancent leurs sorts sans runes ni flèches.
  8. Socles : couleurs par famille ; prendre une vie (pas à vie pleine), une ration, un boost, un bonus, un objet.
