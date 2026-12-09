# Conception : chantier B2b « des boutiques qui disent ce qu'elles sont »

Chantier `cite-b2b`, branche `feature/cite-b2b`, tirée de `feature/cite-b2a` (`f8a98f94`, fin de B2a, aucun bloquant de structure signalé par son rapport). Ce document couvre toute la fiche `.claude/oneshot/cite-b2b/fiche.md` : critères 1 à 13, retours 5 à 7 et 17 à 21 de Duncan du 2026-12-08, décisions du 2026-12-03 et du 2026-12-08. Il a été écrit après lecture seule du code, des concepts, du plan logique, du rapport de B2a et des captures 02 à 05, 07, 13, 18 et 19. Aucune tâche lourde n'a été lancée.

Conventions :
- Coordonnées du plan : origine au centre de la fontaine, x vers l'est, z vers le sud. Repère local d'une structure : façade en `z = depth - 1`, tournée vers le sud (`Site`, `Frame`).
- Chemins donnés depuis `mod/`, sauf mention contraire. `cite/` = `src/main/java/fr/kodistan/interregne/cite/`.
- **Duncan** = décision réservée, reprise au §17.

**Révision du 2026-12-09** : ce document a été revu après deux critiques (conformité, robustesse). Les changements sont intégrés dans les sections concernées. Le §19 donne, critique par critique, ce qui a été retenu, ce qui a été écarté et pourquoi. Le découpage du §14 a été refait en 10 tâches.

---

## 0. Ce qu'il faut retenir

1. **Trois couches indépendantes**, pour que le travail avance en parallèle : (a) l'apparence, faite dans Blockbench (une seule instance, donc une seule file) ; (b) le code des nouveaux genres de blocs (portes, vitres, rambardes, lanternes, pièces géantes en tuiles, blocs animés) ; (c) les générateurs de structure. Les générateurs n'attendent pas Blockbench : `Mat.kit(id, repli)` pose déjà un bloc vanilla de remplacement tant que l'identifiant n'est pas enregistré. Tous les identifiants sont donc **fixés ici** (§3 et §6) avant la première ligne de code.
2. **Pièces géantes = assemblages de tuiles** (fiche, critère 2) : la pièce est modélisée entière dans Blockbench, puis découpée en tuiles de 3 × 3 × 3 blocs au plus à l'export (`kb.js`), car un modèle 1.21.1 ne sort pas de −16…32. Une tuile est rendue par **un** bloc `GeantBlock` (propriétés `part` et `facing`), et **chaque autre cellule occupée** par la pièce reçoit un bloc de remplissage invisible et solide, `geant_plein` (§4.2). La pièce est donc pleine pour la collision, les rayons, les marcheurs et `nothingFloats`. Elle se pose toujours par `Geant.put(...)`, jamais à la main.
3. **Trois blocs animés en code**, côté client seulement, sans paquet réseau ni mise à jour de lumière : l'ampoule du casino (BlockEntityRenderer, phase dans le blockstate), les aiguilles de l'horloge (GeckoLib, calées sur `level.getDayTime()`, le cadran du clocher étant une pièce géante fixe), et la bannière impériale en tissu (GeckoLib, animation d'ondulation faite dans Blockbench, sur le modèle du gonfanon de siège `art/etendard`). Leurs renderers redéfinissent `getViewDistance()` (64 blocs par défaut).
4. **Plus aucune double entrée** : la classe `sud/Portail.java` disparaît, avec ses appels. Le plan distingue désormais l'**entrée de parcelle** (`porte`, au bord de l'emprise, ce que lit déjà le contrôleur) et la **porte du bâtiment** (`porte_batiment`, nouvelle, où qu'elle soit dans l'emprise), qui peut être une **entrée ouverte** sans porte (`entree_ouverte`, HdV et forge). Entre les deux, aucun bloc de porte ni cadre. Le portail du palais n'est **pas** touché (zone réservée, §8.1).
5. **Portes dans le bon sens** : la règle est calibrée sur la forme réelle de la `DoorBlock` vanilla, et le côté extérieur se définit par la **marche depuis le chemin** (§9.2), pas par le ciel. Lecture du code : `Brush.door` est déjà juste pour le sens d'ouverture d'une porte simple. Le défaut vu par Duncan est donc d'abord **reproduit** sur une porte qu'il a vue (§9.3) avant toute correction. Aucun retournement global de `Brush.door` sans cette preuve.
6. **Le plan reste la loi.** Le contrôleur `tools/cite_imperiale/check_plan_logique.py` doit rester à 0 erreur sur le JSON et sur l'export `CitePlanExport`, et `check_concepts.py` à 0 erreur.
7. **Blockbench** passe par le MCP, avec le hook automatique et `ensure-blockbench.ps1 -Wait` en secours. S'il ne répond pas : on le dit dans `questions`, **jamais de repli par script**. Les générateurs restent alors sur leurs replis vanilla, et le critère 2 est déclaré non tenu pour ce qui manque.

---

## 1. État de départ (lu dans le code de `f8a98f94`)

| Sujet | Ce qui existe | Conséquence pour B2b |
|---|---|---|
| Kit | 95 blocs dans `data/interregne/cite_kit/kit.json`, générés par `art/cite-kit/gen_kit.py` depuis `kit_models.py`. Genres : `full`, `stairs`, `slab`, `pillar`, `mirror`, `facing`, `deco` (`KitBlocks.create`). 115 `.bbmodel` dans `art/cite-kit/bbmodel/`, export par `blockbench-scripts/kb.js` (cible 1.9-1.21.5 depuis B1). | Nouveaux genres à ajouter : `door`, `pane`, `fence`, `lantern`, `geant`, plus trois blocs à block entity (§4). |
| Palettes vanilla | Sur les 15 de `passation-cite-imperiale.md §7`, 7 sont faites depuis (tuiles rouge sombre et brune, crépis blanc et ocre, poutre brune, volets, lanterne suspendue). **Restent 10 identifiants** demandés par `build/Palettes.java` et absents du kit : `plancher`, `pierre_taillee`, `pierre_chainage`, `vitre_plombee`, `porte_cloutee`, `porte_sombre`, `rambarde`, `brique_cheminee`, `lanterne`, `haie`. | §5.1. |
| Doubles entrées | `sud/Portail.gate` : porte entre deux poteaux sous un linteau, au bord de la parcelle, et clôture sur le reste du rang. Appelée par Banque, HdV, Taverne, Cathédrale, Casino, MaisonColombages, palais/Cour, Apothicaire, Bazar, Bijouterie, Écuries, Forge, Tour du mage, et testée par `Portail.declared` dans AtelierArmes, Enchanteur et jeux/StandDeTir. C'est exactement l'objet des captures 02 à 04. | §8. |
| Portes | Toutes passent par `Brush.door(c, x, y, z, out, mat, rightHinge)`, qui pose `facing = out.getOpposite()`. `CiteDoorsTest.doorsReachPath` exige une porte **au rang du bord** de la parcelle, à ±1 du point déclaré : c'est ce qui a imposé les portails de B1. | §8, §9. |
| Enseignes | 13 `devanture_<métier>` (bloc d'environ 1,75 × 2), posées par `Devanture.put`, contrôlées par `ShopFrontSignsTest` (présence, mur derrière, place autour). Aucune règle de position par rapport à la porte : capture 05 (livre de l'enchanteur sur la façade latérale). | §10. |
| Auvents | `auvent_raye_{rouge,bleu,vert}`, un seul modèle incliné. Posés par `Marche`/`Etals`, `HotelDesVentes` (étals de la cour), `decor/Abords` (étals fleuriste et primeurs, capture 07), `Bazar`, `jeux/StandDeTir`, `QuartierMaisons`. | §11.1. |
| Robinets | `fontaine_bec` (bec et vasque). Posé par `place/Fontaine` (4 becs), et au palais par `Pen.BEC` : `GrandEscalier` l. 295 (le canal de l'escalier, capture 13), `Canaux` l. 233, `Cour` l. 351, `palais/Decor` l. 191. | §11.2. |
| Horloge | `CathedraleTour.clocks()` dessine 4 cadrans de 7 blocs en or, quartz et pierre noire, aiguilles fixes « dix heures dix », avec le bloc `cadran_horloge` (`EgliseBlocks.CADRAN`) au centre : c'est le « petit bloc enfoncé » des captures 14 et 15. Tour de 17 blocs (x 5…21, z 24…40), salle de l'horloge de h 25 à 35. | §11.3. |
| Bannières | `banniere_imperiale` (petite, capture 19), posée par `Detail.BANNIERE`, `decor/Mats.BANNIERE`, `jeux/Deco.BANNIERE`, la cathédrale, la salle des portails et le palais (`Pen.BANNIERE`, `Facades.banner` en colonnes de 5 ou 6). Au-dessus de la porte du palais : deux blocs en `palais/Cour` l. 169-170 (capture 18). Précédent d'un tissu animé : `client/war/SiegeBannerRenderer` (GeckoLib 4.8.4, déjà dans `build.gradle`). | §11.4. |
| Concepts | `tools/cite_imperiale/concepts.json` : emprise, porte locale et primitives de chaque concept. Les emprises sont celles du plan. Les portes des concepts sont **en retrait** du bord pour la banque (4 blocs), le casino (4), les écuries, l'atelier, l'enchanteur, la bijouterie, l'église (4). | §7, §8. |

Restes de B2a que B2b ne reprend pas (hors fiche, déjà en questions de B2a) : le tonneau vanilla des étals, les 52 offres de `gen_boutiques.py`, la borne murée, les terrasses d'angle sombres, le chat de tourelle, les fins de ligne. Ils restent dans le rapport de B2a.

---

## 2. Architecture d'ensemble

```
Blockbench (MCP, une file)          Code des blocs (kit/)                 Générateurs (cite/*)
  .bbmodel  ──kb.js──► modèles  ──►  KitCatalog ◄── kit.json ◄── gen_kit.py    Mat.kit(id, repli)  ──►  MemoryCanvas ──► ShapeFix ──► WorldCanvas
  geo + anim (GeckoLib)        ──►  GeantBlock, AmpouleBlock,                 Geant.put(...)
  découpe en tuiles 3×3×3          HorlogeBlock, BanniereTissuBlock, Foyer      Auvent.pose(...), Devanture.put(...)
```

- **Source des identifiants** : `art/cite-kit/kit_models.py` (comme aujourd'hui). Les nouveaux genres y reçoivent leurs champs (`kind`, et pour `geant` sa grille de tuiles). `gen_kit.py` écrit blockstates, loot, traductions, `kit.json` et la doc du kit. **À vérifier avant de le relancer** : `cite-imperiale-jeux.md` affirme qu'il « réécrit tous les `.bbmodel` », alors que `cite-imperiale-kit.md` dit le contraire. La première tâche qui le lance compare l'arbre `art/cite-kit/bbmodel/` avant et après (`git status`) et s'arrête s'il a réécrit des sources. Le code le confirme (`gen_kit.py` l. 282-284) : il réécrit le `.bbmodel` et les textures de **tout bloc qui a des cubes sans drapeau `bb`**. Règle : chaque nouveau bloc fait dans Blockbench est déclaré `bb=True` dans `kit_models.py` **avant** le premier passage de `gen_kit.py`, et un bloc sans modèle Blockbench n'a pas de `cubes` (il reste sur son repli). Sinon le script produirait en silence un modèle fait par script, ce que la fiche interdit.
- **Dimensions des pièces géantes** : une table unique, `data/interregne/cite_kit/geants.json` (id, taille en blocs l × h × p, point d'accroche, grille de tuiles, couleur de repli), écrite au §6 de ce document et lue à la fois par `Geant.put` (Java) et par `kb.js` (découpe). Ainsi le générateur connaît la place d'une pièce avant que son modèle existe, et pose un volume de repli (béton de couleur) en attendant. **Cellules occupées** : `kb.js` les calcule à l'export (une cellule est occupée si les cubes du modèle en couvrent au moins un quart) et les écrit dans un fichier à part, `data/interregne/cite_kit/geants_cellules.json`, propriété des tâches Blockbench. Tant qu'une pièce n'y figure pas, `Geant.put` considère toute sa boîte comme occupée.
- **Onglet** : tout nouveau bloc passe par `KitBlocks` ou `EgliseBlocks`, donc dans `CiteItems` et l'onglet « Cité impériale » (`KitBlocks.TAB`) ; `CiteItemsTest` le garde.

---

## 3. Noms fixés (à ne pas changer en route)

| Rôle | Identifiant | Genre |
|---|---|---|
| Plancher, pierre taillée, pierre de chaînage, brique de cheminée | `plancher`, `pierre_taillee`, `pierre_chainage`, `brique_cheminee` | `full` |
| Vitre plombée | `vitre_plombee` | `pane` (sous-classe d'`IronBarsBlock`) |
| Portes | `porte_cloutee`, `porte_sombre` | `door` (sous-classe de `DoorBlock`, `BlockSetType` bois) |
| Rambarde | `rambarde` | `fence` (sous-classe de `FenceBlock`), dans les tags `minecraft:fences` et `minecraft:wooden_fences` (§4.1) |
| Lanterne posée | `lanterne` | `lantern` (sous-classe de `LanternBlock`, debout et suspendue) |
| Haie | `haie` | `leaves` (sous-classe de `LeavesBlock`, `PERSISTENT` à vrai par défaut, sans tick aléatoire) : non occultante, comme un feuillage |
| Auvents | `auvent_raye_<c>` (incliné, remodelé) et `auvent_raye_<c>_droit` pour c = rouge, bleu, vert, orange, turquoise, jaune | `facing` |
| Robinet sans vasque | `fontaine_bec_seul` | `facing` |
| Bannière murale agrandie | `banniere_imperiale_grande` | `facing` (modèle de 2 × 3 blocs, **ancré sur sa cellule du milieu**, débordant d'un bloc vers le haut et vers le bas, d'un demi-bloc sur les côtés : −8…24 en x, −16…32 en y) |
| Bannière en tissu | `banniere_imperiale_tissu` | block entity GeckoLib |
| Horloge du clocher | `cadran_clocher` (pièce géante fixe, 11 × 11 × 1) et `horloge_clocher` (aiguilles seules, block entity GeckoLib, posé au centre du cadran) | `geant` + block entity |
| Horloge du lanternon | `horloge_lanternon` (cadran de 4 blocs et aiguilles, HdV) | block entity GeckoLib |
| Ampoule du casino | `ampoule_casino`, propriété de blockstate `phase` (booléen) | block entity + BlockEntityRenderer |
| Foyer d'effets (particules) | `foyer_effets`, propriété `effet` ∈ {fumee, etincelles, enchantement, bulles, scintillement, portail} | invisible, sans collision, `animateTick` ; compté comme de l'air par les contrôles (§4.3) |
| Pièces géantes | §6 | `geant` |
| Remplissage des pièces géantes | `geant_plein` | invisible, collision pleine, sans item ni butin (§4.2) |
| Grands vantaux | `vantail_<bois>` (pièce géante de façade, §7.1) | `geant` |

`cadran_horloge` (ancien) reste enregistré pour ne pas casser un monde existant, mais n'est plus posé. Même règle pour l'ancien `gemme_geante` (bloc de 1, toujours posé à l'intérieur de la bijouterie).

---

## 4. Code des nouveaux genres de blocs

### 4.1 Genres vanilla (`door`, `pane`, `fence`, `lantern`)

- `KitBlocks.create` gagne quatre cas. Chaque classe vanilla est sous-classée sans logique propre. Les blockstates sont ceux des blocs vanilla équivalents (multipart pour `pane` et `fence`, variantes `facing/half/hinge/open` pour `door`), écrits par `gen_kit.py`, qui pointent vers les modèles exportés de Blockbench : pour une porte, `bottom_left`, `bottom_left_open`, `bottom_right`, `bottom_right_open` et leurs `top_*` (8 modèles, et l'icône d'item en sprite) ; pour une vitre, `post`, `side`, `side_alt`, `noside`, `noside_alt` ; pour une rambarde, `post`, `side`, `inventory` ; pour une lanterne, debout et suspendue.
- `ShapeFix` joint déjà rambardes et vitres (`CrossCollisionBlock`, par `instanceof`). **En jeu**, c'est `FenceBlock.isSameFence` qui décide, et il exige le tag `minecraft:fences` (et compare `minecraft:wooden_fences`) : sans tag, la rambarde se déconnecterait à la première mise à jour de voisin. Le dépôt n'a pas de `data/minecraft/tags/block/fences.json` : la tâche du code l'ajoute (`rambarde` dans `fences` et `wooden_fences`), avec `mineable/axe`. Les vitres (`IronBarsBlock.attachsTo` : `instanceof IronBarsBlock`) n'ont pas besoin de tag. `Brush.door` vérifie `instanceof DoorBlock` : les portes du kit passent.
- **Portes du kit, item et butin** : `KitBlocks` enregistre aujourd'hui un `BlockItem` simple pour tout le kit (l. 46). Pour le genre `door`, il enregistre un `DoubleHighBlockItem`, sinon la porte posée depuis l'onglet n'aurait que sa moitié basse. `gen_kit.py` écrit pour `door` une table de butin avec la condition `half=lower` (comme les portes vanilla, sinon double butin) et un modèle d'item en sprite (`item/generated`, texture d'icône exportée), pas le modèle de bloc. Les tuiles `geant` et `geant_plein` n'ont **ni item ni butin** (l'item de la pièce est à part, ci-dessous), donc `KitBlocks` les saute.
- **Haie** : un cube plein `full` en `cutout` reste occultant, ses faces voisines seraient masquées et les trous de la texture montreraient le vide. D'où le genre `leaves` (non occultant, `skipRendering` entre haies comme le feuillage).
- **Drapeau `bb`** : tout nouveau bloc de ces genres est déclaré `bb=True` dans `kit_models.py` (§2).
- Rendu `cutout` pour vitre, haie, lanterne et portes (comme les volets).

### 4.2 Pièces géantes (`geant`)

- **Bloc de rendu** `kit/GeantBlock`, un par pièce : `HORIZONTAL_FACING` et `IntegerProperty PART` **commune, 0…63**. Une propriété propre à chaque pièce (0…n-1) ne marche pas : l'état est construit dans le constructeur parent, avant les champs de la sous-classe. `gen_kit.py` écrit donc un blockstate **complet** (64 parts × 4 orientations, rotation `y` dans le blockstate) : les parts au-delà de la dernière tuile pointent vers un modèle vide commun, `interregne:block/geant_vide`. Aucun « missing variant » au chargement. Une pièce a au plus 64 tuiles : la gemme (11 × 11 × 11) en a exactement 64 ; aucune pièce plus grosse n'est admise.
- **Remplissage** `kit/GeantPleinBlock` (`geant_plein`), un seul bloc pour toutes les pièces : `RenderShape.INVISIBLE`, collision et forme pleines, `noOcclusion`, `propagatesSkylightDown` vrai, ne bloque pas la lumière, ni item ni butin. `Geant.put` pose une tuile `GeantBlock` à l'ancre de chaque tuile, et `geant_plein` dans **chaque autre cellule occupée** (`geants_cellules.json`, §2). Ainsi la pièce est un volume plein et connexe : la collision n'est plus limitée à la cellule d'ancrage (les hitbox du kit sont ramenées à 0…16 par `clamp16`, `gen_kit.py` l. 148-158), les rayons de `ShopFrontSignsTest`, `SceneWalker` et le relevé de lumière voient la pièce, `setIfAir` et les PNJ ne peuvent plus l'occuper, et `nothingFloats` (connexité 6-voisins) la voit d'un seul tenant. La forme de collision de la cellule d'ancrage reste la boîte des cubes de sa tuile ramenée à la cellule.
- **Pose** `build/Geant.put(Canvas c, String id, int x, int y, int z, Direction out)` : lit `geants.json` et `geants_cellules.json`, pose tuiles et remplissage à leur décalage (ancre + grille, tournés selon `out`). Le point `(x, y, z)` est l'**ancre déclarée** de la pièce (par exemple « bas-milieu, contre le mur »). `Geant.cells(id, out)` rend les cellules occupées, pour les tests de place.
- **Casser** : la cascade passe par `playerWillDestroy` (appelé seulement quand un joueur casse le bloc), **pas par `onRemove`**. `onRemove` est appelé par `LevelChunk.setBlockState` quels que soient les drapeaux, donc aussi par `WorldCanvas` (`FLAGS = UPDATE_CLIENTS | UPDATE_KNOWN_SHAPE`, l. 16 et 54) lors d'une régénération ou d'un `/cite` : une cascade dans `onRemove` viderait des pièces fraîchement posées. La cascade ne retire une cellule que si elle porte encore la **même pièce** (même bloc `GeantBlock` avec la part attendue, ou `geant_plein` dans une cellule de la grille), et sans butin (aucune pluie d'items).
- **Lumière** : une tuile est éclairée avec la lumière de sa cellule d'ancrage. Comme le remplissage laisse passer la lumière, les ancres voient à peu près la lumière ambiante, mais deux tuiles voisines peuvent différer sous un avant-toit, près d'une lanterne ou de nuit (damier de carrés de 3 blocs). Contrôle : les captures de nuit (§13). Parade, pièce par pièce si le damier se voit : tuiles de 2 × 2 × 2 (champ `tuile` de `geants.json`, toujours ≤ 64 tuiles) ou texture émissive.
- **Item** : un seul item par pièce (`GeantItem`). En main et au sol, un modèle d'item exporté de Blockbench à échelle réduite (transformations `display`). Posé en créatif, il place toute la pièce si toutes ses cellules sont libres, sinon refuse avec un message court.
- **Repli** : tant que le bloc n'est pas enregistré, `Geant.put` remplit les cellules de la pièce d'un béton de la couleur dominante déclarée dans `geants.json`. Les croquis (`CiteShots`) et les tests de place fonctionnent donc dès la vague 1.

### 4.3 Blocs animés en code

| Bloc | Classes | Calcul testable en JUnit | Rendu |
|---|---|---|---|
| `ampoule_casino` | `jeux/AmpouleBlock`, `AmpouleBlockEntity`, client `AmpouleRenderer` | `Ampoules.allumee(long gameTime, boolean phase)` : allumée si `((gameTime / 10) + (phase ? 1 : 0)) % 2 == 0`. La phase est une **propriété de blockstate** (`phase`), car `Canvas` et `MemoryCanvas` ne posent que des `BlockState`, pas de données de block entity. Le générateur alterne `phase` le long du cadre. | Socle en modèle de bloc ; le globe allumé (émissif, `LightTexture.FULL_BRIGHT`) ou éteint est dessiné par le renderer. Lumière du bloc fixe (10) : le clignotement ne recalcule jamais la lumière. |
| `horloge_clocher` (aiguilles), `horloge_lanternon` (cadran + aiguilles) | `eglise/HorlogeBlock`, `HorlogeBlockEntity`, client `HorlogeRenderer` (`GeoBlockRenderer`) | `Aiguilles.angles(double dayTime)` → `{heures, minutes}` en degrés dans [0, 360). Convention Minecraft : `t = Math.floorMod(dayTime, 24000)` (`/time set` accepte des valeurs qui rendraient `%` négatif), 0 = 6 h. Heure = `(t / 1000 + 6) % 12`, minutes = `(t % 1000) * 60 / 1000`. Grande aiguille : 6° par minute. Petite : 30° par heure + 0,5° par minute. | Modèle GeckoLib : os `aiguille_heures` et `aiguille_minutes` (et, pour le lanternon seulement, cadran et chiffres), tournés en `setCustomAnimations`. L'interpolation se fait **sur le temps** (`dayTime + partialTick`, passé à `Aiguilles.angles`), jamais entre deux angles : sinon la grande aiguille ferait un tour à l'envers à chaque heure pleine, au passage de 354° à 0°. Le cadran du clocher est la pièce géante fixe `cadran_clocher` (modèle de bloc, donc visible de loin et dans les LOD) ; seules les aiguilles sont en block entity. |
| `banniere_imperiale_tissu` | `eglise/BanniereTissuBlock` (ou `kit/`), `BanniereTissuBlockEntity`, client `BanniereTissuRenderer` | Aucun (animation Blockbench). | Modèle et animation `ondule` faits dans Blockbench, en boucle, faible amplitude, décalage de phase par position pour que deux bannières voisines ne battent pas ensemble. |
| `foyer_effets` | `kit/FoyerBlock` | Table effet → particule vanilla, testée. | `RenderShape.INVISIBLE`, `animateTick` côté client : fumée de feu de camp, lave, enchantement, effet de potion, `electric_spark`, portail. |

- Les block entities sont enregistrées dans un nouveau `kit/KitBlockEntities` (appelé par `KitBlocks.register`) et leurs renderers dans le gestionnaire client existant de la cité (`client/cite/ShopRenderers`).
- **Culling** : des aiguilles de 5 blocs et une bannière de 9 dépassent leur bloc. Le renderer redéfinit la boîte de rendu (`getRenderBoundingBox` de l'extension NeoForge du renderer, à vérifier sur 21.1) aux dimensions de la pièce.
- **Distance d'affichage** : `BlockEntityRenderer.getViewDistance()` vaut 64 blocs par défaut ; au-delà, un block entity disparaît d'un coup. Les renderers de `horloge_clocher` et `banniere_imperiale_tissu` la portent à 256, celui de `horloge_lanternon` à 128, celui des ampoules la laisse à 64 (le panneau reste visible, seul le globe allumé disparaît au loin). Distant Horizons, s'il est retenu, n'affiche pas les block entities : le cadran du clocher, modèle de bloc, reste visible ; les aiguilles et la bannière en tissu non. C'est noté dans la passation.
- **Contrôles de scène** : `foyer_effets` (invisible, sans collision) est compté comme de l'air par `CiteChecks` (`nothingFloats`, place des enseignes, marcheur).
- Côté serveur, ces blocs n'ont **aucun tick** : rien n'est envoyé au client, tout se calcule à l'affichage.

---

## 5. Kit : palettes, auvents, robinets, bannières

### 5.1 Les 10 palettes encore vanilla (critère 2)

Modélisées dans Blockbench en 32 × (mémoire DA), cohérentes avec les tuiles et crépis existants. `Palettes.java` n'a **aucun** changement de nom à faire : il demande déjà ces identifiants. Une fois les blocs enregistrés, toute la ville passe dessus d'elle-même.

Il reste des blocs vanilla écrits en dur dans les générateurs (`st(Blocks.STONE_BRICKS)`, `Blocks.SPRUCE_FENCE`, `STONE_BRICK_WALL`, `PAVE_A` de `Bati`…). La fiche vise « les 15 palettes » : B2b remplace ces appels **dans les fichiers qu'il réécrit de toute façon** (les 15 concepts) par les `Palettes` correspondantes, et liste les autres dans le rapport sans y toucher (palais, remparts, maisons).

**Preuve** : nouveau JUnit `PalettesKitTest` : chaque `Mat` public de `Palettes` (et de `Detail`, `decor/Mats`, `jeux/Deco`, `EgliseMats` pour les identifiants du kit) désigne un identifiant présent dans `kit.json`, avec blockstate, modèle et textures (même contrôle que `KitResourcesTest`). Et au lancement du client de captures : aucun « Failed to load model » dans `latest.log`.

### 5.2 Auvents droit et incliné (critère 6, point 17)

- Deux modèles par couleur. **Incliné** : un pan de 16 px de profondeur qui descend de 8 px, accroché au mur. **Droit** : un pan horizontal de 16 px, avec un lambrequin festonné de 4 px sur son bord avant. Les deux ont le même rayage et la même tringle, pour se raccorder sans couture.
- Nouvelle aide `build/Auvent.pose(Canvas c, int x0, int x1, int y, int z, Direction out, String couleur, int profondeur)` : 1 rang incliné contre le mur, puis `profondeur - 1` rangs droits, le dernier avec lambrequin. **Une profondeur de 1 ne lève pas d'exception** (elle interromprait la génération en jeu et laisserait une ville à moitié posée) : elle pose un seul rang droit avec lambrequin, et l'écrit au journal (`LOGGER.warn`). La règle « plus aucun auvent entièrement incliné » est tenue par le contrôle de test ci-dessous, pas par le générateur. Pour un étal isolé (sans mur) : `Auvent.etal(...)`, un rang incliné de chaque côté et des rangs droits au milieu.
- Remplacements : `Marche`/`Etals`, `HotelDesVentes` (étals de la cour), `decor/Abords` (capture 07), `Bazar` (tentes, §7), `jeux/StandDeTir` (gradins), `QuartierMaisons` (colporteur), `Apothicaire` (auvent vert).
- **Preuve** : `CiteKitChecks.auventsCombines` (nouveau fichier de contrôles, propriété de la tâche place/décor, §14) sur la scène entière : tout auvent incliné a un auvent droit devant lui (dans le sens `facing`) ou de l'autre côté du faîte d'un étal ; aucun rang d'auvents n'est fait que d'inclinés. Et la capture 07 refaite au même endroit (les étals de `Abords`, retrouvés par leurs vendeurs « fleuriste » et « primeurs »).

### 5.3 Robinet sans vasque (critère 7, point 18)

- `fontaine_bec_seul` : le même bec de laiton, sans vasque, avec un filet d'eau modélisé qui tombe d'un bloc. La version avec vasque ne change pas.
- Règle de pose : **le bec qui verse dans un bassin ou un canal** prend la version sans vasque ; les autres gardent la vasque. Appliqué à `place/Fontaine` l. 97 et, au palais (point 18 = correction d'un défaut, donc admis malgré le hors-périmètre), à `GrandEscalier` l. 295 (capture 13), `Canaux` l. 233, `Cour` l. 351 et `palais/Decor` l. 191 : la tâche vérifie, site par site, que la cellule sous le bec est de l'eau, et ne change que ceux-là. Nouveau `Pen.BEC_SEUL` et `decor/Mats.FONTAINE_BEC_SEUL`.
- **Preuve** : JUnit sur la scène : tout `fontaine_bec` a un bloc non-eau sous lui, et tout `fontaine_bec_seul` verse dans l'eau. Plus la capture 13 refaite au même endroit (canal de l'escalier du palais).

### 5.4 Bannières (critère 9, points 20 et 21)

- **Murales** : `banniere_imperiale_grande`, environ 2 blocs de large sur 3 de haut, **ancrée sur sa cellule du milieu**, dos au mur, le modèle débordant d'un bloc vers le haut et vers le bas, et d'un demi-bloc sur les côtés. Un modèle 1.21.1 ne descend qu'à −16 : accrochée en haut, elle ne pourrait faire que 2 blocs de haut. Les sites `Detail.BANNIERE`, `decor/Mats.BANNIERE`, `jeux/Deco.BANNIERE`, la cathédrale et la salle des portails passent dessus. Au palais (`Pen.BANNIERE`, `Facades.banner`, `Meubles.banner`), même remplacement, puisque le point 21 vise toutes les bannières murales : les colonnes de 5 ou 6 petites bannières deviennent une seule grande. Là où la place manque (contrôle ci-dessous), la petite reste et le site est listé dans le rapport.
- **Place autour** : `CiteKitChecks.bannieresDegagees`, la même règle que `ShopFrontSignsTest` : mur plein derrière, cellules couvertes par le modèle vides (hors volets et jardinières plaqués).
- **Palais, au-dessus de la porte** (capture 18) : les deux blocs de `Cour` l. 169-170 sont remplacés par une `banniere_imperiale_tissu`, à l'échelle de l'arche : environ 5 blocs de large et 9 de haut, motif du blason de l'Empire (rosace à 8 branches, rouge `#8B1A2B`, or `#E9B44C`, crème `#FFF1D0`, mémoire DA).
- **Preuve** : captures de près et à 30 blocs de la porte du palais et de trois murs à bannières (dont celui de la capture 19), de jour.

---

## 6. Inventaire Blockbench (critère 2)

Le plan logique compte **53** entrées « Blocs Blockbench » dans les §10 des concepts. Les identifiants ci-dessous en sont la lecture ; plusieurs entrées tiennent dans un même fichier (le trophée d'armes réunit bouclier, lames et gardes ; l'arc du stand réunit arc, corde et flèche ; le crépi bleu nuit sert à l'HdV et à l'enchanteur). Le rapport donne la correspondance entrée par entrée.

| Concept | Pièces géantes (`geant`, l × h × p en blocs) | Blocs simples |
|---|---|---|
| Banque | `piece_or_geante` 5 × 5 × 1 | `marbre` (full), `colonne_fut` et `colonne_chapiteau` (facing, débordants, 2,5 de diamètre), `dalle_couverture` (full + dalle + escalier) |
| HdV | `bourse_geante` 9 × 11 × 3 (sac, cordon rouge sombre, deux pièces) | `crepi_bleu_nuit`, `poutre_laiton` (pillar), `horloge_lanternon` (§4.3), `devanture_hotel_des_ventes` remodelée en petite bourse |
| Casino | `nom_casino` 25 × 5 × 1 (« Kirri's Casino », nom tiré de `cite-imperiale-jeux.md`), `de_geant` 4 × 4 × 4 | `crepi_noir`, `crepi_violet` (partagé avec la tour du mage), `neon_cyan` (full, lumière 15), `ampoule_casino` (§4.3) |
| Taverne | `tonneau_geant` 8 × 8 × 6, creux de 4 × 4 au centre ; `chope_geante` 5 × 7 × 5 | — |
| Forge | `enclume_geante` 11 × 4 × 4, `marteau_geant` 7 × 2 × 2 | `pierre_noire`, `brique_sombre` |
| Écuries | `tete_cheval_geante` 8 × 8 × 2, `fer_cheval_geant` 5 × 5 × 1 | `bardage_clair`, `chaume` (full + dalle + escalier) |
| Atelier d'armes | `trophee_armes` 14 × 14 × 2 (bouclier de 8, deux lames croisées de 14, gardes dorées) | `peau_tendue` |
| Tour du mage | `etoile_geante` 5 × 5 × 1 (8 branches, comme l'étoile déjà faite de l'enchanteur) | `cristal_flottant` (deco, lumineux), `rune_lumineuse` (facing, lumineuse) |
| Enchanteur | `livre_geant` 14 × 8 × 2 (couverture bordeaux, pages lumineuses, tranchefile) | (`crepi_bleu_nuit`) |
| Apothicaire | `fiole_geante` 9 × 14 × 9 | `crepi_sauge`, `herbes_sechees` (deco suspendue) |
| Bazar | `sac_dos_geant` 7 × 8 × 3 | `toile_tente_{orange,turquoise,jaune}` (full + escalier), `tuile_turquoise` (full + dalle + escalier), `ballot` |
| Bijouterie | `gemme_taillee_geante` 11 × 11 × 11 | `cadre_dore` (pillar) |
| Stand de tir | `arc_geant` 19 × 16 × 1 (arc, corde en V, flèche) | `tuile_verte` (full + dalle + escalier), `fanion` |
| Marché | `panneau_arche` 12 × 4 × 1 (bleu à bandeau doré, sans texte) | — |
| Église | `rosace` 7 × 7 × 1 (vitrail lumineux) | — |
| Grandes portes (§7.1) | `vantail_bronze` (banque, 5 × 7 × 1), `vantail_bois` (casino 5 × 4, écuries 8 × 7, atelier et apothicaire 4 × 5, tour 4 × 6, enchanteur 4 × 4, bijouterie 3 × 5 : une seule pièce découpée à la taille, ou une pièce par taille si la découpe ne suffit pas) | — |
| Hors concepts (fiche) | `cadran_clocher` 11 × 11 × 1 | 10 palettes (§5.1), 12 auvents, `fontaine_bec_seul`, `banniere_imperiale_grande`, `banniere_imperiale_tissu`, `horloge_clocher` (aiguilles), `horloge_lanternon`, `geant_vide` (modèle vide) |

- **Textes joueur** : les noms d'objets sont descriptifs (« Bourse géante », « Tête de cheval géante »…), comme ceux du kit. Aucun texte de lore. La seule inscription peinte est « Kirri's Casino », écrite dans le concept.
- **Toits** : `dalle_couverture`, `chaume`, `tuile_turquoise`, `tuile_verte` sont des familles de toiture (full, escalier, dalle). Elles suivent la règle du faîte (mémoire `feedback-roof-orientation`) : `Toiture` les pose comme les autres tuiles, et `CiteChecks.roofsClimb` les contrôle sans changement (il lit `StairBlock`).
- **Volume réel** : environ 85 modèles (53 entrées des concepts, 10 palettes, 12 auvents, robinet, 2 bannières, 2 horloges, cadran, ampoule, vantaux). Le plan logique estimait déjà 7 à 8 h pour 53 pièces et 15 palettes (`cite-imperiale-plan-logique.md` l. 735) ; avec la découpe en tuiles et l'exigence de builds méticuleux, on compte **≈ 11 h de Blockbench**, réparties en trois tâches qui se suivent (§14), dont la première démarre dès la vague 1.
- **Ordre de priorité si le temps manque** : (1) les pièces qui portent une enseigne (une par concept), (2) les blocs de la fiche hors concepts (auvents, robinet, bannières, horloge), (3) les 10 palettes, (4) les matériaux de façade. Ce qui n'est pas fait reste sur son repli et est listé dans le rapport, et le critère 2 est déclaré non tenu pour ces blocs.

---

## 7. Les 15 concepts : ce que fait chaque générateur (critère 1)

Règles communes à chaque bâtiment :
- Construire selon la page du concept (silhouette, couleurs, enseigne, entrée, effet) et `concepts.json` (emprise, porte). L'emprise reste celle du plan.
- Supprimer l'appel à `Portail` ; poser la **seule** porte du bâtiment là où le concept la met, par `Brush.door` (ou une grande porte, §7.1), **au point `porte_batiment` que la tâche des entrées a déjà écrit dans le plan** (§8.2). Un générateur n'écrit pas `plan-circulation.json` : s'il ne peut pas tenir ce point, il le dit dans son rapport et la tâche d'intégration tranche le point technique (l'écart au concept, lui, remonte à Duncan).
- Entrée sans porte (HdV, forge) : la structure redéfinit `CiteStructure.entreeOuverte()` à vrai (§8.1), et laisse un seuil libre de 2 de haut au moins, de la largeur déclarée.
- Rien ne flotte : une pièce pendue (bourse de l'HdV, chope en potence de la taverne) est tenue par une accroche pleine qui la relie à la structure (chaîne ou chaînes du kit, potence de poutre) ; `nothingFloats` reste strict. Seuls `cristal_flottant` (tour du mage, flottant par concept) et `foyer_effets` (compté comme de l'air) en sont exemptés, par une liste explicite dans `CiteChecks`.
- Poser la devanture par `Devanture.put` au-dessus ou à côté de la porte, sur la façade d'entrée (§10), et la pièce géante par `Geant.put`.
- Plus de tuile rouge sur une boutique (concept, `check_concepts.py`).
- Effets par `foyer_effets`, jamais de couleur de repère inventée (banque : aucune particule, Q9 non tranchée).
- Aucune case à lumière 0 dans un volume fermé où un monstre tiendrait (relevé de B2a, repris sur les nouvelles structures).
- Ne pas modifier l'intérieur au-delà de ce qu'impose l'enveloppe : vendeurs et comptoirs restent demandés (`CentreCoupesTest.vendorsAndCountersAreAsked`).

| Concept | Fichier(s) | Changements |
|---|---|---|
| **Banque** (refonte) | `centre/Banque.java` | Temple : podium de 3 avec marches sur toute la façade, 6 colonnes de 10 (`colonne_fut`, `colonne_chapiteau`), cella aveugle en `marbre`, entablement avec filets dorés, fronton de 25 × 5 en `dalle_couverture`, `piece_or_geante` au centre. Quitte `Toiture`. Grande porte de bronze 5 × 7 au fond du portique (§7.1 : `vantail_bronze` sous un tympan, guichet de deux battants `porte_sombre`) : `porte_batiment` ≈ (78,5, 4). |
| **Hôtel des Ventes** (refonte) | `centre/HotelDesVentes.java` | Halle ouverte : mur de fond `crepi_bleu_nuit`, 4 piliers `colombage_droit`, deux pentes en ardoise pignon sur la place, charpente apparente, `poutre_laiton`. `bourse_geante` pendue sous le faîte au-dessus de l'arche, tenue par des chaînes au faîtage ; lanternon avec `horloge_lanternon`. L'entrée est l'arche ouverte (seuil couvert, sans porte, `entreeOuverte()`, `entree_ouverte` dans le plan) ; le porche couvert de B1 disparaît avec le portail. Étals de la cour : `Auvent.etal`. |
| **Casino** (refonte de l'enveloppe) | `jeux/CasinoImperial.java`, `jeux/Deco.java` | Cube à toit plat en `crepi_noir`, acrotère `crepi_violet`, bandeau `neon_cyan`, panneau de 31 × 10 qui dépasse du toit : fond violet, cadre d'or, `ampoule_casino` tout autour en phases alternées, `nom_casino` au centre. Dais doré de 13 sur deux poteaux, `de_geant` de chaque côté de la double porte de 5 (§7.1). Intérieur (jeux du mod) inchangé. |
| **Taverne** (ajout) | `centre/Taverne.java` | Couverture en `tuile_brune` ; `tonneau_geant` en porche (6 en saillie), passage de 4 × 4 vers la porte ; `chope_geante` en potence à l'angle (potence de poutre pleine, reliée au mur) ; cheminée avec `foyer_effets(fumee)` ; deux `lanterne_rue`. La porte du bâtiment est au fond du tonneau. |
| **Forge** (refonte) | `sud/Forge.java` | Bâtiment bas de 8 en `pierre_noire`, ardoise peu pentue, cheminée 5 × 5 de 22 en `brique_sombre` (`foyer_effets` fumée et étincelles au sommet), baie ouverte de 12 × 6 sur la forge allumée, `enclume_geante` et `marteau_geant` sur une console au-dessus. L'entrée est la baie (seuil ouvert, `entreeOuverte()`, `entree_ouverte` dans le plan). |
| **Écuries** (ajout) | `sud/Ecuries.java` | Couverture `chaume`, bardage `bardage_clair`, enclos de 12 × 10 côté rue avec foin, `tete_cheval_geante` à l'angle du pignon, `fer_cheval_geant` sur la porte charretière de 8 × 7 (§7.1, la seule porte, centrée). La porte latérale actuelle (`Brush.door(..., Direction.WEST, ...)`, l. 255 du fichier de départ) est **supprimée** : le concept ne prévoit qu'une porte. |
| **Atelier d'armes** (ajout) | `sud/AtelierArmes.java` | Pignon monté, ardoise gris-acier, étage en `peau_tendue`, `trophee_armes` sur le pignon, mannequins dehors. **Q14** : porte centrée, vitrine des deux côtés (§12). |
| **Tour du mage** (refonte) | `sud/TourDuMage.java` | Trois tambours décalés en `crepi_violet`, bord de chapeau, cône de 16 en `tuile_violette`, 3 `cristal_flottant` (`foyer_effets(enchantement)`), `etoile_geante` sur la porte en ogive centrée face au chemin, `rune_lumineuse`, allée directe vers `diagonale_se`. |
| **Enchanteur** (ajout) | `sud/Enchanteur.java` | Murs `crepi_bleu_nuit`, corniche dorée, `livre_geant` sur tout le haut de la façade, `foyer_effets(enchantement)` devant les pages. Devanture (grimoire et étoile à 8 branches, gardée) **déplacée** au-dessus de la porte, sur la façade ouest (capture 05). |
| **Apothicaire** (ajout) | `sud/Apothicaire.java` | Toit-terrasse, étage `crepi_sauge`, `fiole_geante` sur la terrasse avec `foyer_effets(bulles)` au col, auvent vert (`Auvent.pose`), `herbes_sechees`. **Q14** : porte centrée, vitrine des deux côtés. |
| **Bazar** (ajout) | `sud/Bazar.java` | Trois tentes en `toile_tente_*` qui avancent de 7 sur la rue, la centrale plus haute et au-dessus de la porte ; couverture `tuile_turquoise` ; `sac_dos_geant` au-dessus de la tente centrale ; `ballot` et caisses sur le côté. |
| **Bijouterie** (refonte de façade) | `sud/Bijouterie.java` | Toit plat, façade vitrée (`vitre_plombee`) dans un `cadre_dore`, porte de 3 × 5 centrée, `gemme_taillee_geante` sur le toit, `foyer_effets(scintillement)`. |
| **Stand de tir** (ajout) | `jeux/StandDeTir.java` (celui qui est enregistré ; `sud/StandDeTir.java` n'est pas touché) | Couverture `tuile_verte`, portique de deux poteaux de 14 avec `arc_geant` au-dessus de l'entrée, `fanion` sur la palissade, gradins en `Auvent.pose`. |
| **Marché** (ajout) | `place/Marche.java`, `place/Etals.java` | Deux arches (piles de 10 en `pierre_chainage`, linteau de bois, `panneau_arche`) aux pointes du croissant, 10 blocs de passage dans l'axe des rues. Auvents des 8 étals en `Auvent.etal`. Les arches sont sur des cases de chemin : elles doivent laisser `CitePathsTest.pathsClear` à 0 case bloquée (piles hors de la bande de passage). |
| **Église** (ajout) | `eglise/Cathedrale.java`, `CathedraleTour.java`, `EgliseMats.java` | **Q13** : nef et flèche en ardoise (§12). `rosace` sur la face du clocher qui regarde le parvis (côté sud), au-dessus du portail ; `foyer_effets(portail)` sur le parvis ; les 4 cadrans dessinés à la main sont retirés et remplacés par `horloge_clocher` (§11.3) ; bannières murales agrandies. |

### 7.1 Grandes portes

Les concepts demandent de grandes portes : banque 5 × 7, casino double porte de 5, écuries 8 × 7, tour 4 × 6, atelier et apothicaire 4 × 5, enchanteur 4 × 4, bijouterie 3 × 5. Une `DoorBlock` vanilla fait 1 × 2, et deux battants 2 × 2 au plus. Choix retenu, le seul qui garde une porte qui s'ouvre sans trou ni bloc devant l'entrée :
- la **baie** a la taille du concept, dans le plan du mur de façade (même rang `z` que la porte) ;
- au centre et en bas de la baie, un **guichet** de deux battants (`porte_cloutee` ou `porte_sombre`, 2 × 2), posé par `Brush.door`, qui est la `porte_batiment` ; pour une baie de 3 de large (bijouterie), un seul battant au centre ;
- le reste de la baie est rempli par une pièce géante de façade, `vantail_bronze` ou `vantail_bois` : les vantaux fermés et le tympan, avec l'encadrement. Elle est **dans le plan du mur**, pas devant : ce n'est ni un cadre isolé ni une double entrée au sens du §8.3 (un cadre isolé a le ciel ouvert avant et après) ;
- l'**ouverture réelle** est déclarée par la structure (`CiteStructure.baie()` : largeur et hauteur de la baie), lue par la règle 2 des enseignes (§10), qui se cale sur le **haut de la baie** et non sur le haut de la `DoorBlock`.

C'est un écart de fonction au concept (on n'ouvre que le guichet, pas toute la baie) : il est **remonté à Duncan** (§17) avec les captures, sans être tranché. Si Duncan préfère des baies entièrement ouvertes, le passage est une ligne par structure (`vantail` retiré, `entreeOuverte()` à vrai).

---

## 8. Plus aucune double entrée (critère 3, point 5)

### 8.1 Le modèle

- `plan-circulation.json › batiments › <id>` : `porte` garde son sens actuel, **l'entrée de la parcelle** sur son bord, à ≤ 1 bloc d'un chemin (contrôle C4, inchangé). Nouveau champ facultatif **`porte_batiment` [x, z]** : la porte réelle du bâtiment, n'importe où dans l'emprise. Absent = la porte du bâtiment est au bord, au point `porte` (cas des maisons et lots à façade au bord).
- Entre l'entrée de parcelle et la porte du bâtiment, le générateur dessine l'avant-cour du concept (marches du podium, tonneau-porche, enclos…), mais **jamais** de bloc de porte, de portillon, ni de cadre (poteaux et linteau isolés).
- Nouveau champ facultatif **`entree_ouverte: true`** : la porte du bâtiment est un seuil ouvert sans `DoorBlock` (HdV : arche ; forge : baie). Le point `porte_batiment` désigne alors le milieu du seuil. Côté Java, `CiteStructure.entreeOuverte()` (défaut faux) le dit aux tests qui construisent la structure seule : `CiteStructuresTest` et `SudBuildTest` (`doorOnEntrance`) exigent alors un seuil libre de 2 de haut à la place d'une porte, au lieu de signaler « no door at all ».
- Les maisons à jardin clos (`MaisonColombages`, l. 227) : la clôture garde une **ouverture** sans portillon ni poteaux en face de la porte.
- **Palais** : le portail de la cour d'honneur (`palais/Cour`, 4 battants) **n'est pas touché**. Le palais est hors périmètre et marqué « élément réservé » dans le plan ; ce portail est l'entrée d'une cour, pas un bloc posé devant la porte d'un bâtiment comme ceux des captures 02 à 04. `palais_imperial` est **exempté** de `noDoubleEntry` par une liste explicite dans le test (motif écrit à côté), et la question est remontée à Duncan (§17). La porte réelle du palais est déclarée en `porte_batiment` par la tâche des entrées (seul ajout au palais dans le plan, nécessaire pour `doorsReachPath`).
- `sud/Portail.java` est **supprimé** par la tâche d'intégration, une fois tous ses appels retirés (sinon une tâche parallèle qui l'appelle encore ne compilerait plus). `Portail.declared` (utilisé pour savoir si le plan déclare une porte) est remplacé dès la vague 1 par une méthode de `Site`, `Site.porteDeclaree()`, écrite par la tâche des entrées.

### 8.2 Ce qui change dans les outils

| Fichier | Changement |
|---|---|
| `CiteCirculation.java` | Lit `porte_batiment` et `entree_ouverte` dans `Door` (nouveaux champs facultatifs). |
| `plan-circulation.json` | **Une seule tâche l'écrit, celle des entrées (vague 1)**, pour **tous** les bâtiments : `porte_batiment` pour chaque concept dont la porte est en retrait (valeurs tirées de `concepts.json`, reportées dans le repère du plan après rotation), pour l'église, pour les maisons qui gardent un jardin devant, et pour le palais ; `entree_ouverte` pour l'HdV et la forge. **Exception Q14** : pour l'atelier d'armes et l'apothicaire, `concepts.json` déclare des portes décentrées ([23, 18] sur 30 de large, [5, 14] sur 18) ; la valeur écrite est la porte **centrée** (Q14, §12), et `concepts.json` est corrigé dans le même commit ([15, 18] et [9, 14]) pour rester cohérent avec `check_concepts.py` et C4. Les générateurs n'y écrivent plus (§7), ce qui supprime la sérialisation de B1 sur ce fichier. |
| `Site.java` | `porteDeclaree()` remplace `Portail.declared`, pour que les générateurs n'aient plus besoin de `Portail`. |
| `CiteStructure.java` | `entreeOuverte()` et `baie()` (§7.1), avec leurs défauts. |
| `check_plan_logique.py` (+ son test) | Nouveau contrôle léger : `porte_batiment`, s'il existe, est dans l'emprise et du côté de la façade déclarée (à moins de la moitié de la profondeur du bord de façade). C4 inchangé. |
| `CitePlanExport.java` | Écrit la porte générée trouvée dans `porte_batiment` quand ce champ est déclaré, et laisse `porte` (l'entrée de parcelle) intacte. |
| `CiteDoorsTest.java` | `doorsReachPath` : la porte du bâtiment est cherchée à ±1 de `porte_batiment` (ou au rang du bord si absent), et le marcheur (`SceneWalker`) doit aller de la case devant elle jusqu'au chemin **en passant par l'entrée de parcelle**. Si `entree_ouverte`, `findDoor` ne cherche pas de `DoorBlock` : il exige un seuil libre de 2 de haut au point déclaré, et le marcheur part de ce seuil. Nouveau test **`noDoubleEntry`** (ci-dessous). |
| `CiteStructuresTest.java`, `sud/SudBuildTest.java` | `doorOnEntrance` respecte `entreeOuverte()` (seuil libre exigé à la place de la porte). |

**Tests rouges pendant le chantier** : `noDoubleEntry`, `doorsOpenInward`, les nouvelles règles d'enseignes et le nouveau `doorsReachPath` seront rouges tant que les générateurs n'auront pas livré. Pour que les `test --tests` ciblés entre les vagues restent lisibles, ces tests commencent par `Assumptions.assumeTrue("1".equals(System.getenv("CITE_B2B_STRICT")))` : ils sont sautés par défaut, et une tâche de structure les lance avec `CITE_B2B_STRICT=1` en ne lisant que les fautes de ses propres bâtiments (l'environnement passe au JVM de test de Gradle). La tâche d'intégration retire ce garde-fou en premier.

### 8.3 La preuve automatique `noDoubleEntry`

Sur `CiteScene` (la ville entière en mémoire), pour chaque porte déclarée :
1. on prend le chemin le plus court du marcheur, de la case de rue devant `porte` jusqu'à la porte du bâtiment (ou jusqu'au seuil, si `entree_ouverte`) ;
2. aucune case de ce chemin, ni ses voisines latérales à hauteur d'homme, ne contient de `DoorBlock`, `FenceGateBlock` ou trappe ouverte, hormis la porte du bâtiment elle-même ;
3. aucune case de ce chemin n'est un **cadre isolé** : linteau plein à 2 blocs au-dessus du sol du marcheur, montants pleins des deux côtés, et ciel ouvert juste avant **et** juste après dans le sens de la marche (un porche couvert, comme celui de l'HdV ou le tonneau de la taverne, a un toit continu et n'est pas un cadre) ;
4. en plus, sur toute la scène : aucune porte n'a le ciel ouvert des deux côtés (une porte posée devant rien).

Exemption explicite, avec son motif dans le test : `palais_imperial` (portail de la cour d'honneur, zone réservée, §8.1). Le test donne la liste des cas fautifs. Les trois cas de Duncan (stand, écurie, boutique près de l'église : captures 02 à 04) sont aussi refaits **en capture**, aux mêmes endroits, et listés dans la passation.

---

## 9. Portes dans le bon sens (critère 4, point 6)

### 9.1 La règle, calibrée sur le jeu

Une porte vanilla fermée occupe une tranche de 3 px d'un côté de sa cellule, et pivote vers l'autre côté. Elle s'ouvre donc **à l'opposé du côté où est son battant fermé**. « S'ouvre vers l'intérieur, face extérieure sur la rue » veut dire : **le battant fermé est sur le côté rue de la cellule**.

Ce côté se lit sur la forme réelle (`state.getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO)`, fermée), donc sans supposer quoi que ce soit du sens de `facing`. C'est la leçon des toits : on calibre sur le jeu, pas sur sa propre convention.

**Ce que dit déjà le code** (lecture, à confirmer par le GameTest) : avec `out = SOUTH`, `Brush.door` pose `facing = NORTH` (`Brush.java` l. 254-266). La forme fermée d'une porte `facing = NORTH` est la tranche z 13…16, côté rue, et une porte s'ouvre à l'opposé de celui qui la pose, donc vers le nord, l'intérieur. `LocalCanvas` tourne les états de façon cohérente avec `Frame` (`Frame.java` l. 52-72, `LocalCanvas.java` l. 33-36). **Une porte simple posée par `Brush.door` est donc déjà dans le bon sens.** L'hypothèse de la première version (« cause commune = `Brush.door` ») est abandonnée.

Pistes qui peuvent expliquer le constat de Duncan (« portes à l'envers sur la quasi-totalité des bâtiments »), à départager par la reproduction du §9.3 :
- **charnières des doubles portes** : la plupart des façades posent deux battants ; avec `out = SOUTH`, `rightHinge = true` met la charnière à l'est. Les écuries (l. 89-90 du fichier de départ) posent `rightHinge = true` sur le battant ouest et `false` sur le battant est : les deux charnières sont **au milieu** et les poignées aux bords, à l'inverse d'une double porte vanilla. Vu de la rue, la paire paraît montée à l'envers ;
- **`out` faux à l'appel** (façade dessinée côté nord avec `Direction.SOUTH`, `out` calculés de la taverne) ;
- **portes des portails** (`Portail.gate`), que la suppression des portails règle de toute façon ;
- **face du modèle** : pour les portes du kit (`porte_cloutee`, `porte_sombre`), la face cloutée doit être du côté du battant fermé, côté rue.

### 9.2 Le contrôle

`CiteChecks.doorsOpenInward(MemoryCanvas c, CiteCirculation plan)` puis `CiteDoorsTest.doorsOpenInward` sur la scène entière. Pour chaque moitié basse de porte :
- côté battant = la face de la cellule touchée par la forme fermée ;
- côté **extérieur** = la cellule voisine **joignable depuis le chemin sans franchir de porte** : un remplissage (marcheur de `SceneWalker`, portes traitées comme des murs) part de toutes les cases de chemin et des entrées de parcelle du plan. Le ciel ne sert plus à rien : une porte au fond d'un porche, d'un portique ou d'un tonneau (banque, taverne, casino, bazar, apothicaire) a son côté rue couvert, et c'est justement elle qu'il faut contrôler ;
- **porte de bâtiment** (au point `porte_batiment`, ou au bord) : son côté extérieur doit être joignable, son côté intérieur non ; sinon, faute « porte sans dedans ni dehors » ;
- **faute de sens** si le battant fermé est du côté intérieur ;
- **faute de charnière** pour deux battants voisins dans le même mur : les charnières doivent être aux deux bords extérieurs de la paire (comme une double porte posée à la main en vanilla) ;
- portes intérieures (aucun côté joignable sans franchir de porte) : contrôlées seulement pour la charnière des doubles battants, et comptées à part ;
- porte au ciel ouvert des deux côtés : c'est le cas 4 de `noDoubleEntry`.

Un GameTest (`dev/gametest/PortesTests`, nouveau) confirme une fois dans le vrai jeu, sur une porte posée par `Brush.door(..., out = SOUTH, ...)` :
- **fermée**, la forme de collision est dans la tranche sud (z ≥ 13/16 de la cellule), côté rue ;
- après `use` par un joueur simulé placé au sud, la porte est ouverte, et la forme fermée n'occupe plus la tranche sud ;
- pour une paire posée par l'aide des doubles portes, les charnières sont aux bords extérieurs (lu sur `HINGE` et sur la forme ouverte, plaquée contre le bord est ou ouest).
On ne vérifie pas un « côté nord » de la forme ouverte : une porte ouverte se plaque contre un bord est ou ouest sur toute la profondeur de la cellule, il n'y a rien à mesurer au nord.

### 9.3 La correction

1. **Reproduire d'abord** le défaut sur une porte que Duncan a vue : une capture de près (de la rue et de l'intérieur, porte fermée puis ouverte) des portes des captures 02 à 04 et d'une boutique de la place, dans le monde jetable de la vague 1 ou par le GameTest. Le rapport dit laquelle des pistes du §9.1 explique ce qu'il a vu.
2. **Mesurer ensuite** : le contrôle tourne sur le code de départ et note le nombre de portes fautives (sens et charnière, séparément), réparti par fichier. C'est le nombre que le rapport donne (« portes retournées »).
3. **Si la mesure donne environ 0 faute alors que Duncan voit la quasi-totalité à l'envers**, le contrôle ne reproduit pas son constat : on ne corrige rien à l'aveugle. La tâche s'arrête sur ce point et le note en question pour Duncan, avec les captures de l'étape 1 (que veut dire « à l'envers » pour lui ?). Le critère 4 est alors déclaré non tenu.
4. Si le défaut est reproduit, la correction se fait **à sa cause** : une aide `Brush.doubleDoor(c, x, y, z, out, mat)` qui pose les charnières aux bords si ce sont les charnières ; l'`out` à l'appel s'il est faux. **Aucun retournement global de `Brush.door`** sans preuve par le GameTest que la règle de base est fausse.
5. Toutes les portes de la cité passent par `Brush.door` (remparts, palais compris) : si une correction commune les touche, c'est la correction d'un défaut, admise par la fiche, et le rapport donne le compte par zone.

---

## 10. Enseignes (critère 5, point 7)

Règle (Duncan) : **une enseigne va au-dessus ou à côté de la porte, sur la façade qui donne sur l'allée, et se lit depuis l'allée.**

Les règles de position et de lisibilité ont besoin du plan et de la rue : elles tournent sur **`CiteScene`** (la ville entière en mémoire), dans un nouveau test, `CiteSignsTest` (`cite/build/`), et non dans `ShopFrontSignsTest`. Celui-ci construit chaque structure seule sur `Site.flat`, sans plan ni rue ; et sur `Site.flat`, `Portail.declared(site)` (bientôt `Site.porteDeclaree()`) vaut faux, si bien que certains générateurs y prennent une autre variante que dans la ville : pour l'enchanteur, la devanture testée (l. 252, tour non décalée) n'est pas celle posée dans la cité (l. 135, branche `dz < 0`), qui est justement le cas de la capture 05.

`CiteSignsTest`, pour chaque boutique (les 13 métiers des devantures), retrouvée par sa parcelle dans le plan :
1. **même façade** : `facing` de la devanture = côté extérieur de la porte du bâtiment (§9.2) ; pour une entrée ouverte (HdV, forge), = direction de la façade déclarée dans le plan ;
2. **près de la porte** : décalage le long de la façade ≤ 3 blocs du bord de la baie, hauteur entre le **haut de la baie** (`CiteStructure.baie()`, §7.1 ; à défaut le haut de la `DoorBlock` ou du seuil) et 4 blocs au-dessus (« au-dessus ou à côté ») ;
3. **lisible depuis l'allée** : cinq points de vue à 1,6 bloc de haut : la case de chemin devant l'entrée de parcelle, et quatre cases de la rue regardée, à 6 et 12 blocs de part et d'autre de cette case. Un rayon vers le centre de la devanture ne doit traverser aucun bloc plein (`MemoryCanvas`, pas de 0,25 bloc ; `geant_plein` compte comme plein, `foyer_effets` comme de l'air). Il faut que le rayon depuis l'entrée passe, **et** au moins deux des quatre rayons de la rue ;
4. les règles actuelles (mur derrière, cellules autour vides) restent dans `ShopFrontSignsTest`, qui garde son rôle de test rapide sur structure seule.

`ShopFrontSignsTest` (l. 31-44) contient aujourd'hui `sud.StandDeTir`, qui n'est pas construit dans la ville, **et** `jeux.StandDeTir` (l. 43), celui de la ville. `sud.StandDeTir` en est retiré (la classe n'est pas supprimée, hors fiche).

La pièce géante de chaque concept est contrôlée par `CiteSignsTest` de la même façon pour la place (cellules libres de `Geant.cells`) et la visibilité depuis la rue regardée (règle 3), mais pas pour la distance à la porte : c'est l'emblème du bâtiment, il peut être sur le toit (fiole, gemme, chapeau).

---

## 11. Horloge, auvents, robinets, bannières : détails de preuve

### 11.1 Auvents : voir §5.2. Capture 07 refaite au même endroit, de jour.

### 11.2 Robinets : voir §5.3. Capture 13 refaite au même endroit, de jour.

### 11.3 Horloge (critère 8, point 19)

- **Taille** : cadran d'environ 11 blocs de diamètre sur chacune des 4 faces de la tour (17 de large), centré en h 30 dans la salle de l'horloge (h 25 à 35). Les ouvertures du beffroi (à partir de h 35) et la rosace (face sud, plus bas) bornent la taille ; la tâche ajuste d'un ou deux blocs si un conflit apparaît, et le dit. **Duncan** juge la taille sur capture.
- **Retrait du décor** : `CathedraleTour.dial()` et `clocks()` ne posent plus l'or, le quartz, l'encre ni `cadran_horloge` ; à la place, un mur plein, la pièce géante `cadran_clocher` (`Geant.put`) et, en son centre, un bloc `horloge_clocher` (aiguilles) par face, tourné vers l'extérieur. L'auvent de pierre au-dessus est gardé s'il ne coupe pas le cadran.
- **Preuve** : JUnit `AiguillesTest` : `dayTime` 0 → 6 h 00 (petite aiguille 180°, grande 0°) ; 6000 → 12 h 00 (0°, 0°) ; 18000 → 0 h 00 ; 1500 → 7 h 30 (225°, 180°) ; `-1000` → 5 h 00 (`Math.floorMod`) ; continuité sur un tour de 24 000 ticks par pas de 1 tick, **mesurée modulo 360** (l'écart angulaire le plus court entre deux pas vaut 0,36° pour la grande aiguille et 0,03° pour la petite, à 0,001° près : la grande repasse de 354° à 0° chaque heure, c'est attendu) ; et `angles(t + 0,5)` est entre `angles(t)` et `angles(t + 1)` modulo 360 (interpolation sur le temps, §4.3). Captures de la face sud à deux heures différentes (`/time set 1000` puis `/time set 9000`), de près et depuis le parvis.

### 11.4 Bannières : voir §5.4.

---

## 12. Q13 et Q14 du plan logique (critère 10)

La fiche demande d'appliquer « le choix déjà écrit dans le plan ». Aucun des deux n'a été répondu en clair par Duncan (`passation-cite-b1.md`, `passation-cite-reduction.md` : « restent ouvertes »). Ce qui est écrit dans le plan et ses données, et donc appliqué :
- **Q13, couverture de l'église** : **ardoise** (`tuile_ardoise`). C'est ce que propose la page 15 des concepts, ce que porte `concepts.json`, ce qu'impose `check_concepts.py` (aucune tuile rouge sur une boutique ou un service), et la règle de Duncan du 2026-12-03 « les toits rouges sont pour les maisons ». Réversible en une ligne (`EgliseMats`).
- **Q14, portes décentrées** de l'atelier d'armes et de l'apothicaire : **porte centrée, vitrine des deux côtés**. `plan-circulation.json` ne déclare pas `porte_decentree` pour ces deux bâtiments, et C4 refuse toute porte décentrée sans ce champ : le plan a donc écrit « centrée ». C'est aussi la première option de la question elle-même (« vitrine des deux côtés de la porte », plan logique l. 770, concepts l. 312). En revanche `concepts.json` porte encore les portes décentrées du dessin ([23, 18] pour l'atelier sur 30 de large, [5, 14] pour l'apothicaire sur 18) : elles ne sont **pas** recopiées dans `porte_batiment`. La tâche des entrées corrige `concepts.json` ([15, 18] et [9, 14]) et écrit les portes centrées dans le plan (§8.2), pour que `check_concepts.py`, C4 et le plan disent la même chose.

Les deux choix sont listés dans le rapport et rappelés en question (§17), puisque Duncan ne les a pas prononcés lui-même.

---

## 13. Monde, build, tests, captures, passation (critères 11 à 13)

1. **Léger** (sans verrou) : `gen_kit.py` (après le contrôle du §2), `check_concepts.py`, `check_plan_logique.py --variante toutes` et `test_check_plan_logique.py`, `check_blueprints.py` (aucun blueprint MineColonies n'est prévu ; on le lance quand même, il est rapide).
2. **Lourd**, toujours par `heavy.sh`, une tâche à la fois, en arrière-plan, depuis `mod/` du worktree :
   - `./gradlew syncEnv --console=plain` (premier passage dans le worktree neuf) ;
   - `./gradlew build --console=plain -q` : JUnit et export `CitePlanExport` ; puis contrôleur sur `--res build/cite-plan-effectif` ;
   - `./gradlew runGameTestServer > run/gametest.log 2>&1` : « All N required tests passed » ;
   - `bash tools/cite_test_world.sh Cite_b2b` : monde **jetable** pour les captures ;
   - client du worktree, RouteShot / PlayDriver / UiShot (onglet `creatif`), `.claude/testing.flag` créé puis supprimé, `request.properties` en attente supprimée à la fin ;
   - en dernier, `bash tools/cite_test_world.sh Cite_test_80` puis `./gradlew publishSave -Psave="Cite_test_80"` et commit de `mod/env/saves.json`. Si `gh` n'est pas authentifié : le dire, le monde reste prêt localement ;
   - `./gradlew checkEnv --console=plain` : aucun `PROBLÈME` ; avertissements connus (configs du `run/` de test) justifiés.
3. **Captures** (JPG qualité 88, `mod/docs/img/cite-b2b/`, poses dans `mod/docs/oneshot/cite-b2b-poses.txt`) :
   - pour **chaque** des 15 concepts : face à 30 blocs depuis la rue regardée, de près sur l'entrée et l'enseigne, de dos, et en **coupe** (sur une copie jetable, une tranche du bâtiment vidée par commande, comme la coupe de courtine de B2a) ; de jour, **et une vue de nuit de face pour chacun des 15** (la fiche demande jour et nuit) ; pour le casino, deux images de nuit à 10 ticks d'écart (clignotement). Les vues de nuit servent aussi au contrôle du damier de lumière des pièces géantes (§4.2). Une pose est une ligne de `cite-b2b-poses.txt` : les ≈ 76 vues (15 × 5, plus le casino) sont prises d'un seul lancement de client par lot de poses, pas une à une ;
   - les 3 cas de double entrée, la capture 07, la capture 13, l'horloge à deux heures, la porte du palais et trois murs à bannières, la capture 05 (devanture de l'enchanteur) ;
   - chaque nouveau bloc **en main, au sol et posé** : une planche par famille dans un monde jetable plat (UiShot `creatif` pour l'onglet) ;
   - **shader** : Solas n'est déclaré nulle part dans le dépôt (rapport B2a, q. 4). Sans décision, les captures se font sans shader, et le rapport le dit (§17).
4. **Contrôleur à 0 erreur**, `check_concepts.py` à 0 erreur, `latest.log` du client de captures sans « Failed to load model ».
5. **Documentation** : §13 « B2b » dans `cite-imperiale-plan-logique.md` (fait, écarts, preuves datées) ; `cite-imperiale-kit.md` (régénéré, plus une section « Pièces géantes » et « Blocs animés ») ; `cite-imperiale-concepts.md` §9 « Ce qui existe déjà » mis à jour ; passation `mod/docs/passation-cite-b2b.md` : où entrer dans `Cite_test_80`, et quoi regarder point par point pour B2a **et** B2b (critère 13).

---

## 14. Découpage en tâches (10) et ordre

**Règles** :
- Deux tâches sans lien de dépendance n'écrivent **jamais** le même fichier (elles tournent en même temps dans le même worktree). Les fichiers listés sont les seuls qu'une tâche écrit ; un fichier qu'elle doit toucher hors de sa liste est un point à remonter, pas une initiative.
- Blockbench n'a qu'une instance : T3, T4 et T5 se suivent. `kit_models.py`, `bb_hitboxes.json`, `kit.json`, `geants_cellules.json`, les `assets/interregne/{blockstates,models,textures,geo,animations}` et `lang/*.json` appartiennent à la tâche Blockbench en cours ; `gen_kit.py` et `kb.js` à partir de T4. T2 (code Java) n'y touche pas : elle écrit le code des genres, T4 écrit ce que `gen_kit.py` produit pour eux. Les clés de traduction dont le code de T2 a besoin (message de refus de `GeantItem`, noms des blocs nouveaux) sont listées par T2 dans son rapport et ajoutées aux `lang/*.json` par T4.
- Les générateurs n'attendent pas Blockbench (replis, §2) mais attendent T1 (`Site.porteDeclaree`, `CiteStructure.entreeOuverte`/`baie`, plan à jour) et T2 (`Geant.put`, `Auvent`, identifiants). `Detail.java` et `jeux/Deco.java` ne reçoivent que des **ajouts** (aucune constante renommée ni retirée), car d'autres tâches les lisent.
- **Compilation à chaque tâche** : toute tâche qui écrit du Java finit par `./gradlew compileJava compileTestJava --console=plain -q` puis ses tests ciblés (`test --tests …`), sous `heavy.sh`, avant son commit. Une casse se voit dans la tâche qui l'a faite, pas à l'intégration. Le verrou de `heavy.sh` sérialise ces passages.
- Les tests stricts du §8.2 (`CITE_B2B_STRICT`) restent sautés par défaut jusqu'à T10.

| # | Tâche | Fichiers (les seuls qu'elle écrit) | Après | Lourd |
|---|---|---|---|---|
| T1 | **Entrées et portes** (§8, §9, §10) : `porte_batiment` et `entree_ouverte` (lecture, contrôleur, export) ; **toutes** les entrées du plan, Q14 dans `concepts.json` ; `Site.porteDeclaree`, `CiteStructure.entreeOuverte`/`baie` ; `noDoubleEntry`, `doorsOpenInward` (côté extérieur par marche depuis le chemin, charnières), exemptions explicites de `nothingFloats` et `foyer_effets` compté comme air ; `CiteSignsTest` sur la scène ; `sud.StandDeTir` retiré de `ShopFrontSignsTest` ; `doorOnEntrance` pour les entrées ouvertes ; GameTest de porte ; **reproduction** du défaut de sens (§9.3 : capture de près ou GameTest), mesure avant correction notée ; correction à la cause seulement si reproduite (`Brush.doubleDoor`), sinon question ; ouverture sans portillon des jardins de `MaisonColombages` | `cite/CiteCirculation.java`, `build/Site.java`, `build/CiteStructure.java`, `build/Brush.java` (aide des doubles portes seulement), `maisons/MaisonColombages.java`, `tools/cite_imperiale/check_plan_logique.py`, `test_check_plan_logique.py`, `tools/cite_imperiale/concepts.json`, `resources/interregne/cite_imperiale/plan-circulation.json`, tests : `CitePlanExport.java`, `build/CiteDoorsTest.java`, `build/CiteChecks.java`, `build/SceneWalker.java`, `build/CiteStructuresTest.java`, `sud/SudBuildTest.java`, `ShopFrontSignsTest.java`, `build/CiteSignsTest.java` (nouveau), `dev/gametest/PortesTests.java` (nouveau) | aucune | oui : `test --tests` ciblés, GameTests, une capture de reproduction |
| T2 | **Code des nouveaux genres** (§4) : `door` (avec `DoubleHighBlockItem`), `pane`, `fence` (et tags), `lantern`, `leaves` ; `GeantBlock` (PART 0…63 commun, cascade par `playerWillDestroy`), `GeantPleinBlock`, `GeantItem`, `Geant.put`/`cells` (tuiles + remplissage, repli béton), `geants.json` (dimensions du §6) ; `AmpouleBlock` (phase en blockstate) + BE + renderer ; `HorlogeBlock` + BE + renderer GeckoLib (aiguilles, `getViewDistance`) ; `BanniereTissuBlock` + BE + renderer ; `FoyerBlock` ; `KitBlockEntities` ; `Auvent.pose`/`etal` (sans exception) ; tests `AiguillesTest` (modulo 360, `floorMod`), `AmpoulesTest`, `GeantTest` (pose, rotation, cellules, aucune cellule creuse, cascade qui épargne une autre pièce), `KitGenresTest` (item double pour les portes, tags de la rambarde), `PalettesKitTest` (`@Disabled` jusqu'à T5) | `cite/kit/*` (nouveaux), `kit/KitBlocks.java`, `kit/KitCatalog.java`, `build/Geant.java`, `build/Auvent.java` (nouveaux), `eglise/Horloge*.java`, `eglise/Aiguilles.java`, `eglise/BanniereTissu*.java`, `jeux/Ampoule*.java`, `jeux/Ampoules.java` (nouveaux), `client/cite/ShopRenderers.java` et renderers nouveaux, `data/interregne/cite_kit/geants.json`, `data/minecraft/tags/block/fences.json`, `wooden_fences.json`, `mineable/axe.json` (nouveaux), tests nouveaux | aucune | oui : compilation et tests ciblés |
| T3 | **Blockbench A, blocs des genres existants** (§5, §6), sans attendre le code : `plancher`, `pierre_taillee`, `pierre_chainage`, `brique_cheminee`, les 12 auvents, `fontaine_bec_seul`, `banniere_imperiale_grande` (ancrée au milieu), `devanture_hotel_des_ventes` remodelée, `neon_cyan`, et les matériaux de façade du §6 (`marbre`, colonnes, `dalle_couverture`, crépis, `poutre_laiton`, `pierre_noire`, `brique_sombre`, `bardage_clair`, `chaume`, `peau_tendue`, `cristal_flottant`, `rune_lumineuse`, `herbes_sechees`, toiles, `tuile_turquoise`, `tuile_verte`, `ballot`, `cadre_dore`, `fanion`). Chaque bloc déclaré `bb=True` avant `gen_kit.py` ; contrôle `git status` de `bbmodel/` avant et après le premier passage (§2) | `art/cite-kit/bbmodel/*`, `art/cite-kit/kit_models.py`, `bb_hitboxes.json`, `data/interregne/cite_kit/kit.json`, `assets/interregne/{blockstates,models,textures}/…`, `lang/{fr_fr,en_us}.json`, `loot_table/blocks/…` | aucune | Blockbench ; `gen_kit.py` (léger) |
| T4 | **Blockbench B, nouveaux genres et découpe** : `gen_kit.py` (genres `door` avec butin `half=lower` et icône en sprite, `pane`, `fence`, `lantern`, `leaves`, `geant` avec blockstate complet et `geant_vide`, blocs à block entity) et `kb.js` (découpe en tuiles, `geants_cellules.json`) ; modèles `porte_cloutee`, `porte_sombre` (face cloutée côté battant fermé), `vitre_plombee`, `rambarde`, `lanterne`, `haie`, `ampoule_casino`, `foyer_effets`, `geant_vide`, `horloge_clocher` (aiguilles), `horloge_lanternon`, `banniere_imperiale_tissu` (géo + animation `ondule`), `cadran_clocher` (première pièce géante, valide toute la chaîne de tuiles), `vantail_bronze`, `vantail_bois` | ceux de T3, plus `art/cite-kit/gen_kit.py`, `art/cite-kit/blockbench-scripts/kb.js`, `data/interregne/cite_kit/geants_cellules.json`, `assets/interregne/{geo,animations}/…` | T2, T3 | Blockbench ; un `test --tests KitResourcesTest` |
| T5 | **Blockbench C, pièces géantes des concepts** (§6), dans l'ordre de priorité du §6 (celles qui portent une enseigne d'abord) : `piece_or_geante`, `bourse_geante`, `nom_casino`, `de_geant`, `tonneau_geant`, `chope_geante`, `enclume_geante`, `marteau_geant`, `tete_cheval_geante`, `fer_cheval_geant`, `trophee_armes`, `etoile_geante`, `livre_geant`, `fiole_geante`, `sac_dos_geant`, `gemme_taillee_geante`, `arc_geant`, `panneau_arche`, `rosace` ; réactive `PalettesKitTest` | ceux de T4, plus `PalettesKitTest.java` | T4 | Blockbench ; tests du kit |
| T6 | **Centre** (§7) : banque (grande porte), HdV (entrée ouverte, bourse tenue par chaînes), taverne (chope en potence), casino (ampoules en phases, double porte de 5) ; bannières de `Detail` | `centre/Banque.java`, `centre/HotelDesVentes.java`, `centre/Taverne.java`, `build/Detail.java` (ajouts), `jeux/CasinoImperial.java`, `jeux/Deco.java` (ajouts) | T1, T2 | oui : compilation, tests ciblés |
| T7 | **Axe sud** (§7) : forge (entrée ouverte), écuries (porte charretière seule, porte latérale supprimée), apothicaire (Q14), bazar, bijouterie, stand de tir | `sud/Forge.java`, `sud/Ecuries.java`, `sud/Apothicaire.java`, `sud/Bazar.java`, `sud/Bijouterie.java`, `sud/Bati.java`, `jeux/StandDeTir.java` | T1, T2 | oui : compilation, tests ciblés |
| T8 | **Sud-est et église** (§7, §11.3, §12) : tour du mage (cristaux flottants), enchanteur (devanture au-dessus de la porte dans la variante de la ville, capture 05), atelier d'armes (Q14), église (Q13, rosace, `cadran_clocher` + aiguilles, particules du parvis, bannières de l'église et de la salle des portails) | `sud/TourDuMage.java`, `sud/Enchanteur.java`, `sud/AtelierArmes.java`, `eglise/Cathedrale.java`, `eglise/CathedraleTour.java`, `eglise/EgliseMats.java`, `eglise/SalleDesPortails.java` (bannières seulement) | T1, T2 | oui : compilation, tests ciblés |
| T9 | **Place, décor et palais** (§5.2 à §5.4) : arches du marché, auvents de `Etals`/`Abords`/`QuartierMaisons`, robinets sans vasque (fontaine et palais), bannières du décor et du palais, bannière en tissu de la porte du palais (pas le portail de la cour), contrôles `auventsCombines`, `bannieresDegagees`, test des becs | `place/Marche.java`, `place/Etals.java`, `place/Fontaine.java`, `decor/Abords.java`, `decor/Mats.java`, `maisons/QuartierMaisons.java`, `palais/Pen.java`, `palais/GrandEscalier.java`, `palais/Canaux.java`, `palais/Decor.java`, `palais/Facades.java`, `palais/Meubles.java`, `palais/Conseil.java`, `palais/Hall.java`, `palais/Cour.java` (bannière et bec seulement), tests : `build/CiteKitChecks.java` (nouveau), `build/CiteKitDecorTest.java` (nouveau) | T2 | oui : compilation, tests ciblés |
| T10 | **Intégration et preuves** (§13) : retrait du garde-fou `CITE_B2B_STRICT`, suppression de `sud/Portail.java`, `syncEnv`, build, JUnit, GameTests, export et contrôleur, `check_concepts.py`, relevé de lumière des nouvelles structures, monde jetable `Cite_b2b`, captures de jour et de nuit, planches des blocs (main, sol, posé), `latest.log`, `Cite_test_80` régénéré et publié, `checkEnv`, documentation et passation | `sud/Portail.java` (suppression), docs du §13, `mod/env/saves.json`, `mod/docs/img/cite-b2b/`, `mod/docs/oneshot/cite-b2b-poses.txt`, et toute retouche demandée par un test rouge (une par zone et par tour) | T1 à T9 | **oui** |

**Vagues** :
- vague 1 : T1, T2 et T3 en parallèle (T3 dans Blockbench, T1 et T2 en code) ;
- vague 2 : T4 dès T2 et T3 ; T6, T7, T8 dès T1 et T2, et T9 dès T2, en parallèle entre eux et avec T4 ;
- vague 3 : T5 après T4 ;
- vague 4 : T10, quand tout est fini.

**Durée estimée** : T1 ≈ 3 h, T2 ≈ 3 h, T3 ≈ 4 h 30, T4 ≈ 3 h, T5 ≈ 4 h, T6 ≈ 2 h 30, T7 ≈ 2 h 30, T8 ≈ 2 h, T9 ≈ 1 h 30, T10 ≈ 3 h 30. Chemin critique : T3 → T4 → T5 → T10 ≈ 15 h, sous le plafond de 18 h mais avec peu de marge (la conception et ses critiques en ont déjà pris une demi-heure). Parades : l'ordre de priorité du §6 (ce qui n'est pas modélisé reste sur son repli, listé, critère 2 déclaré non tenu pour ces blocs) ; T10 commence par les contrôles qui ne dépendent pas des modèles (build, JUnit, GameTests, contrôleur) avant les captures ; les captures se prennent par lots de poses, un client par lot.

---

## 15. Risques et parades

| Risque | Parade |
|---|---|
| Blockbench ne répond pas, ou trop lent pour 53 pièces et 30 blocs de plus | Hook + `ensure-blockbench.ps1 -Wait` ; sinon `questions`, jamais de repli par script. Priorités du §6. Les générateurs sont déjà justes sur leurs replis : le critère 1 (structure) ne dépend pas du critère 2 (apparence). |
| Modèles refusés par 1.21.1 (angles libres, cubes hors −16…32) | `kb.js` : cible 1.9-1.21.5, angles ramenés, découpe en tuiles ; `KitResourcesTest.kitModelsLoadIn1211` ; `latest.log` contrôlé. |
| `gen_kit.py` réécrit les `.bbmodel` (doc contradictoire) | Contrôle `git status` avant et après le premier passage (§2) ; arrêt s'il réécrit. |
| Le passage de `porte` en entrée de parcelle casse le contrôleur ou l'export | `porte` ne change pas de sens ; seul un champ s'ajoute. Contrôleur et `test_check_plan_logique.py` relancés par T1 avant toute structure. |
| Corriger un défaut de sens qu'on n'a pas reproduit (retournement global de `Brush.door`) | Interdit sans preuve (§9.3) : reproduction sur une porte vue par Duncan, GameTest de calibration, mesure avant/après par zone. Si la mesure ne reproduit pas le constat : question à Duncan, critère 4 non tenu. |
| Pièces géantes : collisions, place, culling, lumière, cascade | `geant_plein` dans chaque cellule occupée (§4.2) ; `Geant.cells` + tests de place ; `GeantTest` (aucune cellule creuse) ; cascade par `playerWillDestroy` et seulement sur la même pièce ; damier de lumière vérifié sur les vues de nuit, tuiles de 2 si besoin. |
| Block entities qui disparaissent au loin | `getViewDistance()` redéfini (§4.3) ; cadran du clocher en modèle de bloc. |
| Genres vanilla mal branchés (porte à moitié posée, double butin, rambarde déconnectée, haie en rayons X) | `DoubleHighBlockItem`, butin `half=lower`, tags `fences`/`wooden_fences`, genre `leaves` (§4.1) ; `KitGenresTest`. |
| Block entities côté serveur (perf) | Aucun tick, aucun paquet : calcul à l'affichage (`gameTime`, `dayTime`). Nombre borné (≈ 60 ampoules, 4 + 1 horloges, quelques bannières). |
| Arches du marché sur les chemins | Piles hors bande de passage, `CitePathsTest.pathsClear` à 0. |
| Bannières agrandies sans place (palais en colonnes) | `bannieresDegagees` ; repli sur la petite, listé. |
| Structures plus hautes (cheminée de 22, chapeau de 16, panneau du casino) qui sortent des bornes de génération ou font de l'ombre aux tests de vue | `CiteStructuresTest.insidePlot`, `nothingFloats`, `roofsClimb`, `roofsClosed` ; `CoinsVueTest` relancé. |
| Cases sombres dans les nouveaux volumes (tonneau, fiole, chapeau, halle) | Relevé de lumière de B2a sur les 15 structures, lanternes ajoutées où il donne 0. |
| Concurrence sur `plan-circulation.json` | Une seule tâche l'écrit (T1), pour tous les bâtiments ; les générateurs le lisent seulement (§8.2). |
| Tests stricts rouges pendant les vagues | Garde-fou `CITE_B2B_STRICT` (§8.2), retiré par T10. |
| Casse de compilation découverte tard | Compilation et tests ciblés à la fin de chaque tâche (§14). |
| Monde publié sans `gh` authentifié | Signalé, monde prêt localement (fiche). |

---

## 16. Chaque critère de « fini », et sa preuve

| Critère | Preuve automatique | Preuve visuelle | Tâche |
|---|---|---|---|
| 1. 15 concepts construits, clignotement en code | `CiteStructuresTest`, `CentreCoupesTest` verts ; `check_concepts.py` à 0 ; `AmpoulesTest` | 4 vues de jour par concept (face à 30, près, dos, coupe) et une de nuit pour chacun des 15, casino à 10 ticks d'écart | T6, T7, T8, T10 |
| 2. 53 pièces + 15 palettes dans Blockbench, au kit, dans l'onglet | `KitResourcesTest` (dont `kitModelsLoadIn1211`), `PalettesKitTest`, `CiteItemsTest`, `GeantTest` ; « Failed to load model » absent de `latest.log` | Planches « en main, au sol, posé », capture de l'onglet (UiShot `creatif`) | T2 à T5, T10 |
| 3. Aucune double entrée | `CiteDoorsTest.noDoubleEntry` (et `doorsReachPath` avec `porte_batiment` et `entree_ouverte`) ; `Portail.java` supprimé ; exemption du palais listée | Captures 02, 03, 04 refaites aux mêmes endroits | T1, T6 à T8, T10 |
| 4. Portes dans le bon sens | `CiteDoorsTest.doorsOpenInward` (sens et charnières, extérieur par marche depuis le chemin) à 0 faute sur toute la cité ; GameTest de calibration ; reproduction du défaut et nombre de portes retournées dans le rapport | Une porte de boutique fermée puis ouverte, de près, de la rue et de l'intérieur | T1, T6 à T8, T10 |
| 5. Enseignes au-dessus ou à côté de la porte, lisibles | `CiteSignsTest` (sur `CiteScene`) et `ShopFrontSignsTest` | Une capture par boutique (incluse dans les 4 vues), capture 05 refaite | T1, T6 à T8 |
| 6. Auvents droit et incliné combinés | `CiteKitChecks.auventsCombines` | Capture 07 refaite au même endroit | T2, T3, T9 |
| 7. Robinet sans vasque | Test des becs dans `CiteKitDecorTest` (eau sous `fontaine_bec_seul`, pas sous `fontaine_bec`) | Capture 13 refaite au même endroit | T3, T9 |
| 8. Horloge fonctionnelle | `AiguillesTest` | Face sud à deux heures, de près et depuis le parvis | T2, T4, T8 |
| 9. Bannières | `CiteKitChecks.bannieresDegagees` | Porte du palais de près et à 30, trois murs à bannières | T2, T3, T4, T6, T8, T9 |
| 10. Q13 et Q14 | `check_concepts.py` (avec `concepts.json` corrigé), contrôleur C4 (porte centrée) | Église et deux boutiques dans les vues du critère 1 | T1, T7, T8 |
| 11. Monde publié | `saves.json` commité (ou `gh` signalé) | — | T10 |
| 12. Build, JUnit, GameTests, `checkEnv`, contrôleur | sorties datées dans le §13 du plan logique | — | T10 |
| 13. Passation | `passation-cite-b2b.md` | — | T10 |

---

## 17. Décisions réservées à Duncan, et points ambigus

1. **Q13, ardoise de l'église, et Q14, portes centrées** : appliquées d'après le plan et les concepts (§12), mais Duncan ne les a jamais prononcées lui-même. Les deux se changent en une ligne.
2. **L'apparence de chaque boutique** : remontée avec les captures du §13, sans la trancher à sa place.
3. **Portail du palais** : le portail à 4 battants de la cour d'honneur est **gardé** (palais hors périmètre, élément réservé) et exempté de `noDoubleEntry`. La règle « aucune porte devant l'entrée, nulle part » pourrait le viser : est-ce qu'il devient une arche ouverte ?
4. **Taille du cadran de la cathédrale** (environ 11 blocs) : à juger sur capture ; la taille exacte dépend des ouvertures du beffroi.
5. **Shader des captures** : Solas n'est pas dans le dépôt. Sans sa déclaration (fichier du pack, version), les captures « de jour et de nuit sous le shader » se font sans shader, et le critère n'est prouvé qu'en partie (même écart qu'en B2a).
6. **Bannières du palais** : le point 21 vise toutes les bannières murales, palais compris, alors que le palais est hors périmètre. B2b les agrandit là où la place le permet et liste les autres.
7. **Blocs vanilla écrits en dur hors des 15 concepts** (remparts, palais, maisons) : listés, pas remplacés. Faut-il un chantier pour eux ?
8. **Arches du Marché impérial** : construites selon le concept 14, alors que B2a demandait encore (q. 9) s'il faut les garder, les déplacer ou les abandonner.
9. **Couleur des particules de la banque (Q9)** : toujours non choisie ; la banque n'a donc aucune particule.
11. **Grandes portes** (§7.1) : la baie a la taille du concept, mais seul un guichet de deux battants s'ouvre ; le reste est un vantail fixe. Écart de fonction au concept, à valider sur capture, ou baies entièrement ouvertes ?
12. **Sens des portes** : si la reproduction du §9.3 ne retrouve pas le défaut vu par Duncan, que veut dire « à l'envers » pour lui (sens d'ouverture, charnières, face du modèle) ?
13. **Porte latérale des écuries** : supprimée, le concept ne prévoyant qu'une porte charretière.
14. **Distant Horizons** : s'il est retenu, les aiguilles de l'horloge et la bannière en tissu (block entities) n'y apparaissent pas au loin.
15. **Écarts imposés par la construction** : tout écart à un concept rencontré en route (taille, position d'une pièce géante, profondeur d'un porche) est noté dans le rapport, bâtiment par bâtiment, avec sa capture, sans être tranché.

---

## 18. Ce que « fini » ne voudra pas dire

Rien de ce chantier ne sera testé en jeu par un humain. Les preuves seront le contrôleur, les tests (JUnit, GameTests) et des captures prises par des robots, sur un monde jetable puis sur `Cite_test_80` régénéré. Le rapport le dit, et la passation dit à Duncan où entrer et quoi regarder, point par point, pour B2a et B2b.

---

## 19. Révision du 2026-12-09 : critiques reçues et suite donnée

Deux critiques (conformité à la fiche, robustesse) ont relu la première version. Chaque point a été vérifié dans le code avant d'être retenu.

| # | Critique | Suite | Où |
|---|---|---|---|
| 1 | Pièces géantes creuses : une tuile de 3 × 3 × 3 ne pose qu'un bloc, hitbox ramenée à 0…16 (`clamp16`), on traverse les pièces ; `nothingFloats`, rayons, marcheur, `setIfAir` faussés | **Retenue** (vérifiée : `gen_kit.py` l. 148-158). Bloc de remplissage invisible et solide `geant_plein` dans chaque cellule occupée. | §0, §2, §3, §4.2 |
| 2 | L'hypothèse « cause commune = `Brush.door` » est contredite par la géométrie vanilla | **Retenue** (vérifiée : `Brush.java` l. 254-266). Reproduction d'abord, aucun retournement global sans preuve, question à Duncan si le contrôle ne retrouve pas son constat. Piste ajoutée : charnières des doubles portes au milieu (écuries l. 89-90), à confirmer par le GameTest. | §0, §9.1, §9.3, §17 |
| 3, 20 | Le critère couvert / ciel laisse sans contrôle les portes sous porche (banque, taverne, casino, bazar, apothicaire) | **Retenue**. L'extérieur est le côté joignable depuis le chemin sans franchir de porte. | §9.2 |
| 4 | Grandes portes des concepts impossibles en `DoorBlock` ; la règle 2 des enseignes se cale sur la `DoorBlock` | **Retenue**. Baie à la taille du concept, guichet de deux battants, vantail fixe dans le plan du mur ; règle 2 calée sur `baie()`. Écart de fonction remonté à Duncan. | §3, §6, §7.1, §10, §17 |
| 5, 17 | Entrées sans porte (HdV, forge, palais) : `doorOnEntrance`, `doorsReachPath`, `noDoubleEntry`, règle 1 des enseignes sans porte à lire | **Retenue** pour l'HdV et la forge (`entree_ouverte`, `entreeOuverte()`). Pour le palais, la critique 18 l'emporte : le portail n'est plus supprimé. | §7, §8.1, §8.2, §8.3, §10 |
| 6 | Horloge et bannière en block entity : disparaissent au-delà de 64 blocs ; DH ne les affiche pas | **Retenue**. `getViewDistance()` redéfini ; cadran du clocher en pièce géante fixe, aiguilles seules en block entity ; limite DH notée. | §3, §4.3, §17 |
| 7 | Bannière de 2 × 3 accrochée en haut : impossible sous −16 | **Retenue**. Ancrée sur sa cellule du milieu. | §3, §5.4 |
| 8, 22 | `onRemove` est appelé quels que soient les drapeaux : la cascade frapperait aussi la génération | **Retenue** (vérifiée : `WorldCanvas` l. 16 et 54). Cascade par `playerWillDestroy`, seulement sur la même pièce, sans butin. | §4.2 |
| 9, 24 | `AiguillesTest` faux sur sa propre spécification (354° → 0° chaque heure) ; `%` négatif ; interpolation qui tourne à l'envers | **Retenue**. Continuité modulo 360, `Math.floorMod`, interpolation sur le temps. | §4.3, §11.3 |
| 10 | Phase des ampoules : `Canvas` ne pose que des `BlockState` | **Retenue**. Propriété de blockstate `phase`. | §3, §4.3 |
| 11 | Rambarde sans tag `fences` ; haie `full` occultante | **Retenue** (vérifiée : pas de `tags/block/fences.json`). Tags ajoutés ; haie en genre `leaves`. | §3, §4.1 |
| 12 | `Auvent.pose` qui lève une exception casserait la génération en jeu | **Retenue**. Repli sur un rang droit et avertissement ; la règle est tenue par le test. | §5.2 |
| 13 | Éléments voulus flottants ou pendus signalés par `nothingFloats` | **Retenue**. Accroches pleines pour la bourse et la chope ; exemption explicite pour `cristal_flottant` ; `foyer_effets` compté comme de l'air. | §4.3, §7 |
| 14, 27 | Propriété des fichiers incomplète (`CiteChecks` chez T1 seulement) ; écuries « seule porte » et « porte latérale » ; 4 points de vue annoncés, « deux des trois rayons » ; `noDoubleEntry` rouge entre les vagues | **Retenue**. `CiteKitChecks` (nouveau, propriété de T9) ; porte latérale des écuries supprimée ; règle 3 réécrite (cinq points, l'entrée et deux sur quatre) ; garde-fou `CITE_B2B_STRICT`. | §5.2, §5.4, §7, §8.2, §10, §14 |
| 15 | Damier de lumière d'une tuile à l'autre | **Retenue** comme point à vérifier sur les vues de nuit, avec parade (tuiles de 2, texture émissive). | §4.2, §13 |
| 16, 29 | 7 h de Blockbench pour environ 85 modèles, intenable ; nuit pour 5 bâtiments seulement ; compilation tardive | **Retenue**. ≈ 11 h de Blockbench, dont 4 h 30 dès la vague 1 ; vue de nuit pour les 15 ; compilation et tests ciblés à la fin de chaque tâche ; priorités du §6 révisées. | §6, §13, §14, §16 |
| 18 | Personne n'écrit `plan-circulation.json` pour les maisons et le palais ; le palais est réservé | **Retenue**. T1 écrit toutes les entrées du plan ; le portail du palais est gardé, exempté et remonté à Duncan. | §8.1, §8.2, §14, §17 |
| 19 | `ShopFrontSignsTest` construit sur `Site.flat`, sans plan ni rue : il ne peut pas tester les règles 1 et 3, et l'enchanteur y prend une autre variante | **Retenue** (vérifiée : l. 52-53). Nouveau `CiteSignsTest` sur `CiteScene`. **Écartée en partie** : la critique dit que le test n'inclut pas la version de `jeux/` du stand de tir ; c'est faux, `jeux.StandDeTir` y est (l. 43), à côté de `sud.StandDeTir`, qui seul en est retiré. | §10 |
| 21 | Portes du kit : `BlockItem` simple (moitié basse seule), butin sans `half=lower`, modèle d'item hérité du bloc | **Retenue** (vérifiée : `KitBlocks.java` l. 46, `gen_kit.py` l. 286-288). `DoubleHighBlockItem`, butin conditionnel, icône en sprite. | §4.1, §14 (T2, T4) |
| 23 | Propriété `PART` propre à chaque pièce impossible ; 0…63 commune → « missing variant » | **Retenue**. `PART` 0…63 commune, blockstate complet, parts inutilisées vers `geant_vide`. | §4.2 |
| 25 | Q14 incohérente : `concepts.json` déclare des portes décentrées | **Retenue** (vérifiée). Portes centrées dans le plan, `concepts.json` corrigé par T1. | §8.2, §12 |
| 26 | `gen_kit.py` réécrit en silence modèle et textures de tout bloc sans drapeau `bb` | **Retenue** (vérifiée : l. 282-284). Déclaration `bb=True` obligatoire avant le premier passage. | §2, §4.1, §14 (T3) |
| 28 | Le GameTest de calibration vérifie un « côté nord » de la forme ouverte, non mesurable | **Retenue**. Il vérifie la tranche fermée côté rue, l'ouverture par `use` et les charnières. | §9.2 |

Aucune critique n'a été écartée en entier. Seule l'affirmation de la critique 19 sur le stand de tir de `jeux/` est fausse.
