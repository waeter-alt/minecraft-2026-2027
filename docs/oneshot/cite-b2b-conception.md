# Conception : chantier B2b « des boutiques qui disent ce qu'elles sont »

Chantier `cite-b2b`, branche `feature/cite-b2b`, tirée de `feature/cite-b2a` (`f8a98f94`, fin de B2a, aucun bloquant de structure signalé par son rapport). Ce document couvre toute la fiche `.claude/oneshot/cite-b2b/fiche.md` : critères 1 à 13, retours 5 à 7 et 17 à 21 de Duncan du 2026-12-08, décisions du 2026-12-03 et du 2026-12-08. Il a été écrit après lecture seule du code, des concepts, du plan logique, du rapport de B2a et des captures 02 à 05, 07, 13, 18 et 19. Aucune tâche lourde n'a été lancée.

Conventions :
- Coordonnées du plan : origine au centre de la fontaine, x vers l'est, z vers le sud. Repère local d'une structure : façade en `z = depth - 1`, tournée vers le sud (`Site`, `Frame`).
- Chemins donnés depuis `mod/`, sauf mention contraire. `cite/` = `src/main/java/fr/kodistan/interregne/cite/`.
- **Duncan** = décision réservée, reprise au §17.

---

## 0. Ce qu'il faut retenir

1. **Trois couches indépendantes**, pour que le travail avance en parallèle : (a) l'apparence, faite dans Blockbench (une seule instance, donc une seule file) ; (b) le code des nouveaux genres de blocs (portes, vitres, rambardes, lanternes, pièces géantes en tuiles, blocs animés) ; (c) les générateurs de structure. Les générateurs n'attendent pas Blockbench : `Mat.kit(id, repli)` pose déjà un bloc vanilla de remplacement tant que l'identifiant n'est pas enregistré. Tous les identifiants sont donc **fixés ici** (§3 et §6) avant la première ligne de code.
2. **Pièces géantes = assemblages de tuiles** (fiche, critère 2) : un seul bloc par pièce, `GeantBlock`, avec une propriété `part` et un `facing`. La pièce est modélisée entière dans Blockbench, puis découpée en tuiles de 3 × 3 × 3 blocs au plus à l'export (`kb.js`), car un modèle 1.21.1 ne sort pas de −16…32. Elle se pose toujours par `Geant.put(...)`, jamais à la main.
3. **Trois blocs animés en code**, côté client seulement, sans paquet réseau ni mise à jour de lumière : l'ampoule du casino (BlockEntityRenderer, phase calculée sur `gameTime`), l'horloge (GeckoLib, aiguilles calées sur `level.getDayTime()`), et la bannière impériale en tissu (GeckoLib, animation d'ondulation faite dans Blockbench, sur le modèle du gonfanon de siège `art/etendard`).
4. **Plus aucune double entrée** : la classe `sud/Portail.java` disparaît, avec ses 13 appels. Le plan distingue désormais l'**entrée de parcelle** (`porte`, au bord de l'emprise, ce que lit déjà le contrôleur) et la **porte du bâtiment** (`porte_batiment`, nouvelle, où qu'elle soit dans l'emprise). Entre les deux, aucun bloc de porte ni cadre.
5. **Portes dans le bon sens** : la règle est calibrée sur la forme réelle de la `DoorBlock` vanilla (le battant fermé est du côté d'où l'on ouvre, et s'ouvre vers l'autre côté), pas sur une convention supposée. Un contrôle compte les portes à l'envers **avant** la correction (le rapport donne ce nombre), puis exige zéro après.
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

- **Source des identifiants** : `art/cite-kit/kit_models.py` (comme aujourd'hui). Les nouveaux genres y reçoivent leurs champs (`kind`, et pour `geant` sa grille de tuiles). `gen_kit.py` écrit blockstates, loot, traductions, `kit.json` et la doc du kit. **À vérifier avant de le relancer** : `cite-imperiale-jeux.md` affirme qu'il « réécrit tous les `.bbmodel` », alors que `cite-imperiale-kit.md` dit le contraire. La première tâche qui le lance compare l'arbre `art/cite-kit/bbmodel/` avant et après (`git status`) et s'arrête s'il a réécrit des sources.
- **Dimensions des pièces géantes** : une table unique, `data/interregne/cite_kit/geants.json` (id, taille en blocs l × h × p, point d'accroche, grille de tuiles), écrite au §6 de ce document et lue à la fois par `Geant.put` (Java) et par `kb.js` (découpe). Ainsi le générateur connaît la place d'une pièce avant que son modèle existe, et pose un volume de repli (béton de couleur) en attendant.
- **Onglet** : tout nouveau bloc passe par `KitBlocks` ou `EgliseBlocks`, donc dans `CiteItems` et l'onglet « Cité impériale » (`KitBlocks.TAB`) ; `CiteItemsTest` le garde.

---

## 3. Noms fixés (à ne pas changer en route)

| Rôle | Identifiant | Genre |
|---|---|---|
| Plancher, pierre taillée, pierre de chaînage, brique de cheminée | `plancher`, `pierre_taillee`, `pierre_chainage`, `brique_cheminee` | `full` |
| Vitre plombée | `vitre_plombee` | `pane` (sous-classe d'`IronBarsBlock`) |
| Portes | `porte_cloutee`, `porte_sombre` | `door` (sous-classe de `DoorBlock`, `BlockSetType` bois) |
| Rambarde | `rambarde` | `fence` (sous-classe de `FenceBlock`) |
| Lanterne posée | `lanterne` | `lantern` (sous-classe de `LanternBlock`, debout et suspendue) |
| Haie | `haie` | `full`, rendu `cutout`, sans pourrissement |
| Auvents | `auvent_raye_<c>` (incliné, remodelé) et `auvent_raye_<c>_droit` pour c = rouge, bleu, vert, orange, turquoise, jaune | `facing` |
| Robinet sans vasque | `fontaine_bec_seul` | `facing` |
| Bannière murale agrandie | `banniere_imperiale_grande` | `facing` (modèle de 2 × 3 blocs, débordant) |
| Bannière en tissu | `banniere_imperiale_tissu` | block entity GeckoLib |
| Horloges | `horloge_clocher` (cadran d'environ 11 blocs) et `horloge_lanternon` (cadran de 4 blocs, HdV) | block entity GeckoLib |
| Ampoule du casino | `ampoule_casino` | block entity + BlockEntityRenderer |
| Foyer d'effets (particules) | `foyer_effets`, propriété `effet` ∈ {fumee, etincelles, enchantement, bulles, scintillement, portail} | invisible, sans collision, `animateTick` |
| Pièces géantes | §6 | `geant` |

`cadran_horloge` (ancien) reste enregistré pour ne pas casser un monde existant, mais n'est plus posé. Même règle pour l'ancien `gemme_geante` (bloc de 1, toujours posé à l'intérieur de la bijouterie).

---

## 4. Code des nouveaux genres de blocs

### 4.1 Genres vanilla (`door`, `pane`, `fence`, `lantern`)

- `KitBlocks.create` gagne quatre cas. Chaque classe vanilla est sous-classée sans logique propre. Les blockstates sont ceux des blocs vanilla équivalents (multipart pour `pane` et `fence`, variantes `facing/half/hinge/open` pour `door`), écrits par `gen_kit.py`, qui pointent vers les modèles exportés de Blockbench : pour une porte, `bottom_left`, `bottom_left_open`, `bottom_right`, `bottom_right_open` et leurs `top_*` (8 modèles, et l'icône d'item en sprite) ; pour une vitre, `post`, `side`, `side_alt`, `noside`, `noside_alt` ; pour une rambarde, `post`, `side`, `inventory` ; pour une lanterne, debout et suspendue.
- `ShapeFix` joint déjà rambardes et vitres (`CrossCollisionBlock`) : rien à faire. `Brush.door` vérifie `instanceof DoorBlock` : les portes du kit passent.
- Rendu `cutout` pour vitre, haie, lanterne et portes (comme les volets).

### 4.2 Pièces géantes (`geant`)

- **Bloc** `kit/GeantBlock` : `HORIZONTAL_FACING` et `IntegerProperty PART` (0…n-1, n ≤ 64 par pièce). Chaque état pointe vers le modèle de sa tuile. Forme de collision : la boîte englobante des cubes de la tuile, écrite par `kb.js` dans `bb_hitboxes.json` (comme aujourd'hui). `noOcclusion`.
- **Pose** `build/Geant.put(Canvas c, String id, int x, int y, int z, Direction out)` : lit `geants.json`, pose chaque tuile à son décalage (ancre + grille, tournés selon `out`). Le point `(x, y, z)` est l'**ancre déclarée** de la pièce (par exemple « bas-milieu, contre le mur »). `Geant.cells(id, out)` rend les cellules occupées, pour les tests de place.
- **Casser une tuile** retire toute la pièce (`onRemove` parcourt la grille depuis `PART`). Les générateurs écrivent sans mise à jour des voisins : aucun effet en génération.
- **Item** : un seul item par pièce. En main et au sol, un modèle d'item exporté de Blockbench à échelle réduite (transformations `display`). Posé en créatif, il place toute la pièce si toutes ses cellules sont libres, sinon refuse avec un message court.
- **Repli** : tant que le bloc n'est pas enregistré, `Geant.put` remplit les cellules de la pièce d'un béton de la couleur dominante déclarée dans `geants.json`. Les croquis (`CiteShots`) et les tests de place fonctionnent donc dès la vague 1.

### 4.3 Blocs animés en code

| Bloc | Classes | Calcul testable en JUnit | Rendu |
|---|---|---|---|
| `ampoule_casino` | `jeux/AmpouleBlock`, `AmpouleBlockEntity`, client `AmpouleRenderer` | `Ampoules.allumee(long gameTime, int phase)` : allumée si `((gameTime / 10) + phase) % 2 == 0`. Le générateur alterne `phase` 0/1 le long du cadre. | Socle en modèle de bloc ; le globe allumé (émissif, `LightTexture.FULL_BRIGHT`) ou éteint est dessiné par le renderer. Lumière du bloc fixe (10) : le clignotement ne recalcule jamais la lumière. |
| `horloge_clocher`, `horloge_lanternon` | `eglise/HorlogeBlock`, `HorlogeBlockEntity`, client `HorlogeRenderer` (`GeoBlockRenderer`) | `Aiguilles.angles(long dayTime)` → `{heures, minutes}` en degrés. Convention Minecraft : `dayTime % 24000`, 0 = 6 h. Heure = `(t / 1000 + 6) % 12`, minutes = `(t % 1000) * 60 / 1000`. Grande aiguille : 6° par minute. Petite : 30° par heure + 0,5° par minute. | Modèle GeckoLib : cadran, chiffres, os `aiguille_heures` et `aiguille_minutes`, tournés en `setCustomAnimations` d'après `level.getDayTime()` (interpolé sur `partialTick`). Une seule classe, deux tailles : deux fichiers géo, ou un facteur d'échelle par bloc. |
| `banniere_imperiale_tissu` | `eglise/BanniereTissuBlock` (ou `kit/`), `BanniereTissuBlockEntity`, client `BanniereTissuRenderer` | Aucun (animation Blockbench). | Modèle et animation `ondule` faits dans Blockbench, en boucle, faible amplitude, décalage de phase par position pour que deux bannières voisines ne battent pas ensemble. |
| `foyer_effets` | `kit/FoyerBlock` | Table effet → particule vanilla, testée. | `RenderShape.INVISIBLE`, `animateTick` côté client : fumée de feu de camp, lave, enchantement, effet de potion, `electric_spark`, portail. |

- Les block entities sont enregistrées dans un nouveau `kit/KitBlockEntities` (appelé par `KitBlocks.register`) et leurs renderers dans le gestionnaire client existant de la cité (`client/cite/ShopRenderers`).
- **Culling** : un cadran de 11 blocs et une bannière de 10 dépassent leur bloc. Le renderer redéfinit la boîte de rendu (`getRenderBoundingBox` de l'extension NeoForge du renderer, à vérifier sur 21.1) aux dimensions de la pièce.
- Côté serveur, ces blocs n'ont **aucun tick** : rien n'est envoyé au client, tout se calcule à l'affichage.

---

## 5. Kit : palettes, auvents, robinets, bannières

### 5.1 Les 10 palettes encore vanilla (critère 2)

Modélisées dans Blockbench en 32 × (mémoire DA), cohérentes avec les tuiles et crépis existants. `Palettes.java` n'a **aucun** changement de nom à faire : il demande déjà ces identifiants. Une fois les blocs enregistrés, toute la ville passe dessus d'elle-même.

Il reste des blocs vanilla écrits en dur dans les générateurs (`st(Blocks.STONE_BRICKS)`, `Blocks.SPRUCE_FENCE`, `STONE_BRICK_WALL`, `PAVE_A` de `Bati`…). La fiche vise « les 15 palettes » : B2b remplace ces appels **dans les fichiers qu'il réécrit de toute façon** (les 15 concepts) par les `Palettes` correspondantes, et liste les autres dans le rapport sans y toucher (palais, remparts, maisons).

**Preuve** : nouveau JUnit `PalettesKitTest` : chaque `Mat` public de `Palettes` (et de `Detail`, `decor/Mats`, `jeux/Deco`, `EgliseMats` pour les identifiants du kit) désigne un identifiant présent dans `kit.json`, avec blockstate, modèle et textures (même contrôle que `KitResourcesTest`). Et au lancement du client de captures : aucun « Failed to load model » dans `latest.log`.

### 5.2 Auvents droit et incliné (critère 6, point 17)

- Deux modèles par couleur. **Incliné** : un pan de 16 px de profondeur qui descend de 8 px, accroché au mur. **Droit** : un pan horizontal de 16 px, avec un lambrequin festonné de 4 px sur son bord avant. Les deux ont le même rayage et la même tringle, pour se raccorder sans couture.
- Nouvelle aide `build/Auvent.pose(Canvas c, int x0, int x1, int y, int z, Direction out, String couleur, int profondeur)` : 1 rang incliné contre le mur, puis `profondeur - 1` rangs droits, le dernier avec lambrequin. **Une profondeur de 1 est refusée** (exception) : plus aucun auvent entièrement incliné. Pour un étal isolé (sans mur) : `Auvent.etal(...)`, un rang incliné de chaque côté et des rangs droits au milieu.
- Remplacements : `Marche`/`Etals`, `HotelDesVentes` (étals de la cour), `decor/Abords` (capture 07), `Bazar` (tentes, §7), `jeux/StandDeTir` (gradins), `QuartierMaisons` (colporteur), `Apothicaire` (auvent vert).
- **Preuve** : `CiteChecks.auventsCombines` sur la scène entière : tout auvent incliné a un auvent droit devant lui (dans le sens `facing`) ou de l'autre côté du faîte d'un étal ; aucun rang d'auvents n'est fait que d'inclinés. Et la capture 07 refaite au même endroit (les étals de `Abords`, retrouvés par leurs vendeurs « fleuriste » et « primeurs »).

### 5.3 Robinet sans vasque (critère 7, point 18)

- `fontaine_bec_seul` : le même bec de laiton, sans vasque, avec un filet d'eau modélisé qui tombe d'un bloc. La version avec vasque ne change pas.
- Règle de pose : **le bec qui verse dans un bassin ou un canal** prend la version sans vasque ; les autres gardent la vasque. Appliqué à `place/Fontaine` l. 97 et, au palais (point 18 = correction d'un défaut, donc admis malgré le hors-périmètre), à `GrandEscalier` l. 295 (capture 13), `Canaux` l. 233, `Cour` l. 351 et `palais/Decor` l. 191 : la tâche vérifie, site par site, que la cellule sous le bec est de l'eau, et ne change que ceux-là. Nouveau `Pen.BEC_SEUL` et `decor/Mats.FONTAINE_BEC_SEUL`.
- **Preuve** : JUnit sur la scène : tout `fontaine_bec` a un bloc non-eau sous lui, et tout `fontaine_bec_seul` verse dans l'eau. Plus la capture 13 refaite au même endroit (canal de l'escalier du palais).

### 5.4 Bannières (critère 9, points 20 et 21)

- **Murales** : `banniere_imperiale_grande`, environ 2 blocs de large sur 3 de haut, accrochée à sa cellule du haut, dos au mur, le modèle débordant vers le bas et sur les côtés (comme les devantures). Les sites `Detail.BANNIERE`, `decor/Mats.BANNIERE`, `jeux/Deco.BANNIERE`, la cathédrale et la salle des portails passent dessus. Au palais (`Pen.BANNIERE`, `Facades.banner`, `Meubles.banner`), même remplacement, puisque le point 21 vise toutes les bannières murales : les colonnes de 5 ou 6 petites bannières deviennent une seule grande. Là où la place manque (contrôle ci-dessous), la petite reste et le site est listé dans le rapport.
- **Place autour** : `CiteChecks.bannieresDegagees`, la même règle que `ShopFrontSignsTest` : mur plein derrière, cellules couvertes par le modèle vides (hors volets et jardinières plaqués).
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
| Hors concepts (fiche) | — | 10 palettes (§5.1), 12 auvents, `fontaine_bec_seul`, `banniere_imperiale_grande`, `banniere_imperiale_tissu`, `horloge_clocher` |

- **Textes joueur** : les noms d'objets sont descriptifs (« Bourse géante », « Tête de cheval géante »…), comme ceux du kit. Aucun texte de lore. La seule inscription peinte est « Kirri's Casino », écrite dans le concept.
- **Toits** : `dalle_couverture`, `chaume`, `tuile_turquoise`, `tuile_verte` sont des familles de toiture (full, escalier, dalle). Elles suivent la règle du faîte (mémoire `feedback-roof-orientation`) : `Toiture` les pose comme les autres tuiles, et `CiteChecks.roofsClimb` les contrôle sans changement (il lit `StairBlock`).
- **Ordre de priorité si le temps manque** : (1) les pièces qui portent une enseigne (une par concept), (2) les 10 palettes, (3) les blocs de la fiche hors concepts, (4) les matériaux de façade. Ce qui n'est pas fait reste sur son repli et est listé dans le rapport.

---

## 7. Les 15 concepts : ce que fait chaque générateur (critère 1)

Règles communes à chaque bâtiment :
- Construire selon la page du concept (silhouette, couleurs, enseigne, entrée, effet) et `concepts.json` (emprise, porte). L'emprise reste celle du plan.
- Supprimer l'appel à `Portail` ; poser la **seule** porte du bâtiment là où le concept la met, par `Brush.door` ; déclarer cette porte en `porte_batiment` (§8).
- Poser la devanture par `Devanture.put` au-dessus ou à côté de la porte, sur la façade d'entrée (§10), et la pièce géante par `Geant.put`.
- Plus de tuile rouge sur une boutique (concept, `check_concepts.py`).
- Effets par `foyer_effets`, jamais de couleur de repère inventée (banque : aucune particule, Q9 non tranchée).
- Aucune case à lumière 0 dans un volume fermé où un monstre tiendrait (relevé de B2a, repris sur les nouvelles structures).
- Ne pas modifier l'intérieur au-delà de ce qu'impose l'enveloppe : vendeurs et comptoirs restent demandés (`CentreCoupesTest.vendorsAndCountersAreAsked`).

| Concept | Fichier(s) | Changements |
|---|---|---|
| **Banque** (refonte) | `centre/Banque.java` | Temple : podium de 3 avec marches sur toute la façade, 6 colonnes de 10 (`colonne_fut`, `colonne_chapiteau`), cella aveugle en `marbre`, entablement avec filets dorés, fronton de 25 × 5 en `dalle_couverture`, `piece_or_geante` au centre. Quitte `Toiture`. Porte de bronze 5 × 7 (deux battants `porte_sombre` sous un tympan) au fond du portique : `porte_batiment` ≈ (78,5, 4). |
| **Hôtel des Ventes** (refonte) | `centre/HotelDesVentes.java` | Halle ouverte : mur de fond `crepi_bleu_nuit`, 4 piliers `colombage_droit`, deux pentes en ardoise pignon sur la place, charpente apparente, `poutre_laiton`. `bourse_geante` pendue sous le faîte au-dessus de l'arche, lanternon avec `horloge_lanternon`. L'entrée est l'arche ouverte (seuil couvert, sans porte) ; le porche couvert de B1 disparaît avec le portail. Étals de la cour : `Auvent.etal`. |
| **Casino** (refonte de l'enveloppe) | `jeux/CasinoImperial.java`, `jeux/Deco.java` | Cube à toit plat en `crepi_noir`, acrotère `crepi_violet`, bandeau `neon_cyan`, panneau de 31 × 10 qui dépasse du toit : fond violet, cadre d'or, `ampoule_casino` tout autour en phases alternées, `nom_casino` au centre. Dais doré de 13 sur deux poteaux, `de_geant` de chaque côté de la double porte. Intérieur (jeux du mod) inchangé. |
| **Taverne** (ajout) | `centre/Taverne.java` | Couverture en `tuile_brune` ; `tonneau_geant` en porche (6 en saillie), passage de 4 × 4 vers la porte ; `chope_geante` en potence à l'angle ; cheminée avec `foyer_effets(fumee)` ; deux `lanterne_rue`. La porte du bâtiment est au fond du tonneau. |
| **Forge** (refonte) | `sud/Forge.java` | Bâtiment bas de 8 en `pierre_noire`, ardoise peu pentue, cheminée 5 × 5 de 22 en `brique_sombre` (`foyer_effets` fumée et étincelles au sommet), baie ouverte de 12 × 6 sur la forge allumée, `enclume_geante` et `marteau_geant` sur une console au-dessus. L'entrée est la baie (seuil ouvert). |
| **Écuries** (ajout) | `sud/Ecuries.java` | Couverture `chaume`, bardage `bardage_clair`, enclos de 12 × 10 côté rue avec foin, `tete_cheval_geante` à l'angle du pignon, `fer_cheval_geant` sur la porte charretière de 8 × 7 (la seule porte, centrée). La porte latérale (`Direction.WEST`, l. du fichier) est vérifiée par le contrôle de sens (§9). |
| **Atelier d'armes** (ajout) | `sud/AtelierArmes.java` | Pignon monté, ardoise gris-acier, étage en `peau_tendue`, `trophee_armes` sur le pignon, mannequins dehors. **Q14** : porte centrée, vitrine des deux côtés (§12). |
| **Tour du mage** (refonte) | `sud/TourDuMage.java` | Trois tambours décalés en `crepi_violet`, bord de chapeau, cône de 16 en `tuile_violette`, 3 `cristal_flottant` (`foyer_effets(enchantement)`), `etoile_geante` sur la porte en ogive centrée face au chemin, `rune_lumineuse`, allée directe vers `diagonale_se`. |
| **Enchanteur** (ajout) | `sud/Enchanteur.java` | Murs `crepi_bleu_nuit`, corniche dorée, `livre_geant` sur tout le haut de la façade, `foyer_effets(enchantement)` devant les pages. Devanture (grimoire et étoile à 8 branches, gardée) **déplacée** au-dessus de la porte, sur la façade ouest (capture 05). |
| **Apothicaire** (ajout) | `sud/Apothicaire.java` | Toit-terrasse, étage `crepi_sauge`, `fiole_geante` sur la terrasse avec `foyer_effets(bulles)` au col, auvent vert (`Auvent.pose`), `herbes_sechees`. **Q14** : porte centrée, vitrine des deux côtés. |
| **Bazar** (ajout) | `sud/Bazar.java` | Trois tentes en `toile_tente_*` qui avancent de 7 sur la rue, la centrale plus haute et au-dessus de la porte ; couverture `tuile_turquoise` ; `sac_dos_geant` au-dessus de la tente centrale ; `ballot` et caisses sur le côté. |
| **Bijouterie** (refonte de façade) | `sud/Bijouterie.java` | Toit plat, façade vitrée (`vitre_plombee`) dans un `cadre_dore`, porte de 3 × 5 centrée, `gemme_taillee_geante` sur le toit, `foyer_effets(scintillement)`. |
| **Stand de tir** (ajout) | `jeux/StandDeTir.java` (celui qui est enregistré ; `sud/StandDeTir.java` n'est pas touché) | Couverture `tuile_verte`, portique de deux poteaux de 14 avec `arc_geant` au-dessus de l'entrée, `fanion` sur la palissade, gradins en `Auvent.pose`. |
| **Marché** (ajout) | `place/Marche.java`, `place/Etals.java` | Deux arches (piles de 10 en `pierre_chainage`, linteau de bois, `panneau_arche`) aux pointes du croissant, 10 blocs de passage dans l'axe des rues. Auvents des 8 étals en `Auvent.etal`. Les arches sont sur des cases de chemin : elles doivent laisser `CitePathsTest.pathsClear` à 0 case bloquée (piles hors de la bande de passage). |
| **Église** (ajout) | `eglise/Cathedrale.java`, `CathedraleTour.java`, `EgliseMats.java` | **Q13** : nef et flèche en ardoise (§12). `rosace` sur la face du clocher qui regarde le parvis (côté sud), au-dessus du portail ; `foyer_effets(portail)` sur le parvis ; les 4 cadrans dessinés à la main sont retirés et remplacés par `horloge_clocher` (§11.3) ; bannières murales agrandies. |

---

## 8. Plus aucune double entrée (critère 3, point 5)

### 8.1 Le modèle

- `plan-circulation.json › batiments › <id>` : `porte` garde son sens actuel, **l'entrée de la parcelle** sur son bord, à ≤ 1 bloc d'un chemin (contrôle C4, inchangé). Nouveau champ facultatif **`porte_batiment` [x, z]** : la porte réelle du bâtiment, n'importe où dans l'emprise. Absent = la porte du bâtiment est au bord, au point `porte` (cas des maisons et lots à façade au bord).
- Entre l'entrée de parcelle et la porte du bâtiment, le générateur dessine l'avant-cour du concept (marches du podium, tonneau-porche, enclos…), mais **jamais** de bloc de porte, de portillon, ni de cadre (poteaux et linteau isolés).
- Les maisons à jardin clos (`MaisonColombages`) : la clôture garde une **ouverture** sans portillon ni poteaux en face de la porte. Le portail du palais (`palais/Cour`, 4 battants au bord de la cour) devient une **arche ouverte**, sans battants : c'est la règle « nulle part » appliquée à la lettre (point 17, q. 3).
- `sud/Portail.java` est **supprimé**. `Portail.declared` (utilisé pour savoir si le plan déclare une porte) est remplacé par une méthode de `Site` ou de `CiteCirculation`.

### 8.2 Ce qui change dans les outils

| Fichier | Changement |
|---|---|
| `CiteCirculation.java` | Lit `porte_batiment` dans `Door` (nouveau champ facultatif). |
| `plan-circulation.json` | `porte_batiment` pour chaque concept dont la porte est en retrait (valeurs tirées de `concepts.json`, reportées dans le repère du plan après rotation), pour l'église, et pour les maisons qui gardent un jardin devant. |
| `check_plan_logique.py` (+ son test) | Nouveau contrôle léger : `porte_batiment`, s'il existe, est dans l'emprise et du côté de la façade déclarée (à moins de la moitié de la profondeur du bord de façade). C4 inchangé. |
| `CitePlanExport.java` | Écrit la porte générée trouvée dans `porte_batiment` quand ce champ est déclaré, et laisse `porte` (l'entrée de parcelle) intacte. |
| `CiteDoorsTest.java` | `doorsReachPath` : la porte du bâtiment est cherchée à ±1 de `porte_batiment` (ou au rang du bord si absent), et le marcheur (`SceneWalker`) doit aller de la case devant elle jusqu'au chemin **en passant par l'entrée de parcelle**. Nouveau test **`noDoubleEntry`** (ci-dessous). |

### 8.3 La preuve automatique `noDoubleEntry`

Sur `CiteScene` (la ville entière en mémoire), pour chaque porte déclarée :
1. on prend le chemin le plus court du marcheur, de la case de rue devant `porte` jusqu'à la porte du bâtiment ;
2. aucune case de ce chemin, ni ses voisines latérales à hauteur d'homme, ne contient de `DoorBlock`, `FenceGateBlock` ou trappe ouverte, hormis la porte du bâtiment elle-même ;
3. aucune case de ce chemin n'est un **cadre isolé** : linteau plein à 2 blocs au-dessus du sol du marcheur, montants pleins des deux côtés, et ciel ouvert juste avant **et** juste après dans le sens de la marche (un porche couvert, comme celui de l'HdV ou le tonneau de la taverne, a un toit continu et n'est pas un cadre) ;
4. en plus, sur toute la scène : aucune porte n'a le ciel ouvert des deux côtés (une porte posée devant rien).

Le test donne la liste des cas fautifs. Les trois cas de Duncan (stand, écurie, boutique près de l'église : captures 02 à 04) sont aussi refaits **en capture**, aux mêmes endroits, et listés dans la passation.

---

## 9. Portes dans le bon sens (critère 4, point 6)

### 9.1 La règle, calibrée sur le jeu

Une porte vanilla fermée occupe une tranche de 3 px d'un côté de sa cellule, et pivote vers l'autre côté. Elle s'ouvre donc **à l'opposé du côté où est son battant fermé**. « S'ouvre vers l'intérieur, face extérieure sur la rue » veut dire : **le battant fermé est sur le côté rue de la cellule**.

Ce côté se lit sur la forme réelle (`state.getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO)`, fermée), donc sans supposer quoi que ce soit du sens de `facing`. C'est la leçon des toits : on calibre sur le jeu, pas sur sa propre convention.

### 9.2 Le contrôle

`CiteChecks.doorsOpenInward(MemoryCanvas c)` puis `CiteDoorsTest.doorsOpenInward` sur la scène entière. Pour chaque moitié basse de porte :
- côté battant = la face de la cellule touchée par la forme fermée ;
- côté **intérieur** = la cellule voisine couverte (bloc plein au-dessus à ≤ 12 blocs), côté **extérieur** = la cellule voisine au ciel ouvert, ou case de chemin, ou entrée de parcelle ;
- **faute** si le battant est du côté intérieur ;
- portes intérieures (couvert des deux côtés) : contrôlées seulement pour la cohérence des doubles battants (charnières opposées), et comptées à part ;
- porte au ciel ouvert des deux côtés : c'est le cas 4 de `noDoubleEntry`.

Un GameTest (`dev/gametest/KitTests` ou nouveau `PortesTests`) confirme une fois dans le vrai jeu : une porte posée par `Brush.door(..., out = SOUTH, ...)` est ouverte par `use`, et le battant ouvert est bien du côté nord (intérieur).

### 9.3 La correction

1. **Mesurer d'abord** : la tâche lance le contrôle sur le code de départ et note le nombre de portes fautives (c'est le nombre que le rapport donne, « portes retournées »), réparties par fichier.
2. Si presque toutes sont fautives (ce que dit Duncan), la cause est commune : `Brush.door` (`facing = out.getOpposite()`). On la corrige **là, une fois**, et on relance.
3. Les fautes qui restent viennent d'un `out` faux à l'appel (façade dessinée côté nord avec `Direction.SOUTH`, porte latérale des écuries, `Taverne` et ses `out` calculés…) : corrigées à l'appel.
4. Toutes les portes de la cité passent par `Brush.door` (remparts, palais compris) : la correction globale les retourne aussi. C'est la correction d'un défaut, admise par la fiche, et le rapport donne le compte par zone.

---

## 10. Enseignes (critère 5, point 7)

Règle (Duncan) : **une enseigne va au-dessus ou à côté de la porte, sur la façade qui donne sur l'allée, et se lit depuis l'allée.**

`ShopFrontSignsTest` étendu, pour chaque boutique (les 13 métiers des devantures) :
1. **même façade** : `facing` de la devanture = côté extérieur de la porte du bâtiment (§9) ;
2. **près de la porte** : décalage le long de la façade ≤ 3 blocs du bord de la porte, hauteur entre le haut de la porte et 4 blocs au-dessus (« au-dessus ou à côté ») ;
3. **lisible depuis l'allée** : depuis la case de chemin devant l'entrée de parcelle, à 1,6 bloc de haut, puis depuis deux cases de la rue regardée situées à 6 et 12 blocs de part et d'autre, un rayon vers le centre de la devanture ne traverse aucun bloc plein (`MemoryCanvas`, pas de 0,25 bloc) ; au moins deux des trois rayons passent ;
4. les règles actuelles (mur derrière, cellules autour vides) restent.

La pièce géante de chaque concept est contrôlée de la même façon pour la place (cellules libres de `Geant.cells`) et la visibilité depuis la rue regardée, mais pas pour la distance à la porte : c'est l'emblème du bâtiment, il peut être sur le toit (fiole, gemme, chapeau).

---

## 11. Horloge, auvents, robinets, bannières : détails de preuve

### 11.1 Auvents : voir §5.2. Capture 07 refaite au même endroit, de jour.

### 11.2 Robinets : voir §5.3. Capture 13 refaite au même endroit, de jour.

### 11.3 Horloge (critère 8, point 19)

- **Taille** : cadran d'environ 11 blocs de diamètre sur chacune des 4 faces de la tour (17 de large), centré en h 30 dans la salle de l'horloge (h 25 à 35). Les ouvertures du beffroi (à partir de h 35) et la rosace (face sud, plus bas) bornent la taille ; la tâche ajuste d'un ou deux blocs si un conflit apparaît, et le dit. **Duncan** juge la taille sur capture.
- **Retrait du décor** : `CathedraleTour.dial()` et `clocks()` ne posent plus l'or, le quartz, l'encre ni `cadran_horloge` ; à la place, un mur plein et un bloc `horloge_clocher` par face, tourné vers l'extérieur. L'auvent de pierre au-dessus est gardé s'il ne coupe pas le cadran.
- **Preuve** : JUnit `AiguillesTest` : `dayTime` 0 → 6 h 00 (petite aiguille 180°, grande 0°) ; 6000 → 12 h 00 (0°, 0°) ; 18000 → 0 h 00 ; 1500 → 7 h 30 (225°, 180°) ; continuité sur un tour de 24 000 ticks (aucun saut sauf au passage de 12 h). Captures de la face sud à deux heures différentes (`/time set 1000` puis `/time set 9000`), de près et depuis le parvis.

### 11.4 Bannières : voir §5.4.

---

## 12. Q13 et Q14 du plan logique (critère 10)

La fiche demande d'appliquer « le choix déjà écrit dans le plan ». Aucun des deux n'a été répondu en clair par Duncan (`passation-cite-b1.md`, `passation-cite-reduction.md` : « restent ouvertes »). Ce qui est écrit dans le plan et ses données, et donc appliqué :
- **Q13, couverture de l'église** : **ardoise** (`tuile_ardoise`). C'est ce que propose la page 15 des concepts, ce que porte `concepts.json`, ce qu'impose `check_concepts.py` (aucune tuile rouge sur une boutique ou un service), et la règle de Duncan du 2026-12-03 « les toits rouges sont pour les maisons ». Réversible en une ligne (`EgliseMats`).
- **Q14, portes décentrées** de l'atelier d'armes et de l'apothicaire : **porte centrée, vitrine des deux côtés**. `plan-circulation.json` ne déclare pas `porte_decentree` pour ces deux bâtiments, et C4 refuse toute porte décentrée sans ce champ : le plan a donc écrit « centrée ».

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
   - pour **chaque** des 15 concepts : face à 30 blocs depuis la rue regardée, de près sur l'entrée et l'enseigne, de dos, et en **coupe** (sur une copie jetable, une tranche du bâtiment vidée par commande, comme la coupe de courtine de B2a) ; de jour, plus une vue de nuit pour le casino (clignotement : deux images à 10 ticks d'écart), la forge, la tour du mage, l'enchanteur et la rosace ;
   - les 3 cas de double entrée, la capture 07, la capture 13, l'horloge à deux heures, la porte du palais et trois murs à bannières, la capture 05 (devanture de l'enchanteur) ;
   - chaque nouveau bloc **en main, au sol et posé** : une planche par famille dans un monde jetable plat (UiShot `creatif` pour l'onglet) ;
   - **shader** : Solas n'est déclaré nulle part dans le dépôt (rapport B2a, q. 4). Sans décision, les captures se font sans shader, et le rapport le dit (§17).
4. **Contrôleur à 0 erreur**, `check_concepts.py` à 0 erreur, `latest.log` du client de captures sans « Failed to load model ».
5. **Documentation** : §13 « B2b » dans `cite-imperiale-plan-logique.md` (fait, écarts, preuves datées) ; `cite-imperiale-kit.md` (régénéré, plus une section « Pièces géantes » et « Blocs animés ») ; `cite-imperiale-concepts.md` §9 « Ce qui existe déjà » mis à jour ; passation `mod/docs/passation-cite-b2b.md` : où entrer dans `Cite_test_80`, et quoi regarder point par point pour B2a **et** B2b (critère 13).

---

## 14. Découpage en tâches (12 au plus) et ordre

**Règles** : deux tâches parallèles n'écrivent jamais le même fichier. Blockbench n'a qu'une instance : les tâches Blockbench (T3, T4, T5) se suivent. Les générateurs n'attendent pas Blockbench (replis, §2). `kit_models.py`, `gen_kit.py`, `kit.json` et `assets/interregne/lang/*.json` appartiennent à la tâche Blockbench en cours ; T2 les touche seulement avant T3.

| # | Tâche | Fichiers (les seuls qu'elle écrit) | Après | Lourd |
|---|---|---|---|---|
| T1 | **Entrées et portes, l'outillage** (§8, §9, §10) : `porte_batiment` (lecture, contrôleur, export), `noDoubleEntry`, `doorsOpenInward` (mesure avant correction, notée), GameTest de porte, correction de `Brush.door`, extension de `ShopFrontSignsTest`, suppression de `Portail` **dans les fichiers hors concepts** (`MaisonColombages`, `palais/Cour`, et les appels de murailles/palais si le contrôle de sens les touche) ; `Portail.java` est supprimé par T8, la dernière des tâches de structure | `CiteCirculation.java`, `check_plan_logique.py`, `test_check_plan_logique.py`, `CitePlanExport.java`, `CiteDoorsTest.java`, `CiteChecks.java`, `ShopFrontSignsTest.java`, `build/Brush.java`, `maisons/MaisonColombages.java`, `palais/Cour.java` (portail seulement), `dev/gametest/PortesTests.java` (nouveau) | aucune | non |
| T2 | **Code des nouveaux genres** (§4) : `door`, `pane`, `fence`, `lantern`, `geant` (`GeantBlock`, `Geant.put`, `geants.json`, item de pose), `AmpouleBlock`+BE+renderer, `HorlogeBlock`+BE+renderer GeckoLib, `BanniereTissuBlock`+BE+renderer, `FoyerBlock`, `KitBlockEntities`, aide `Auvent` (§5.2), gestion des nouveaux genres dans `gen_kit.py`, tests `AiguillesTest`, `AmpoulesTest`, `GeantTest` (pose, rotation, cellules), `PalettesKitTest` (attendu rouge tant que T3 n'a pas fini : marqué `@Disabled` jusqu'à T3, qui le réactive) | `cite/kit/*` (nouveaux), `KitBlocks.java`, `KitCatalog.java`, `build/Geant.java`, `build/Auvent.java` (nouveaux), `eglise/Horloge*.java`, `eglise/BanniereTissu*.java`, `jeux/Ampoule*.java` (nouveaux), `client/cite/ShopRenderers.java` et renderers nouveaux, `data/interregne/cite_kit/geants.json`, `art/cite-kit/gen_kit.py`, `art/cite-kit/blockbench-scripts/kb.js` (découpe en tuiles), tests nouveaux | aucune | non |
| T3 | **Blockbench A** (§5) : 10 palettes, 12 auvents, `fontaine_bec_seul`, `banniere_imperiale_grande`, `banniere_imperiale_tissu` (géo + animation), `horloge_clocher` et `horloge_lanternon` (géo), `ampoule_casino`, `neon_cyan`, `foyer_effets` (modèle vide), `devanture_hotel_des_ventes` remodelée ; `gen_kit.py` ; réactive `PalettesKitTest` | `art/cite-kit/bbmodel/*`, `art/cite-kit/kit_models.py`, `bb_hitboxes.json`, `kit.json`, `assets/interregne/{blockstates,models,textures,geo,animations}/…`, `lang/{fr_fr,en_us}.json`, `PalettesKitTest.java` | T2 | Blockbench |
| T4 | **Blockbench B** : pièces géantes et matériaux de la banque, de l'HdV, du casino, de la taverne, de la forge, des écuries, de l'atelier (§6) | mêmes dossiers que T3 | T3 | Blockbench |
| T5 | **Blockbench C** : tour du mage, enchanteur, apothicaire, bazar, bijouterie, stand de tir, marché, rosace, toitures `chaume`/`tuile_turquoise`/`tuile_verte`/`dalle_couverture` | mêmes dossiers que T3 | T4 | Blockbench |
| T6 | **Centre** (§7) : banque, HdV, taverne, casino ; `porte_batiment` des 4 dans `plan-circulation.json` ; bannières des fichiers du centre | `centre/Banque.java`, `HotelDesVentes.java`, `Taverne.java`, `Detail.java`, `jeux/CasinoImperial.java`, `jeux/Deco.java`, `plan-circulation.json` (entrées du centre) | T1, T2 | non |
| T7 | **Axe sud** (§7) : forge, écuries, apothicaire, bazar, bijouterie, stand de tir ; Q14 apothicaire | `sud/Forge.java`, `Ecuries.java`, `Apothicaire.java`, `Bazar.java`, `Bijouterie.java`, `Bati.java`, `jeux/StandDeTir.java`, `plan-circulation.json` (entrées de ces 6) | T6 (fichier `plan-circulation.json` partagé : sérialisé) | non |
| T8 | **Sud-est et église** (§7, §11.3, §12) : tour du mage, enchanteur, atelier d'armes (Q14), église (Q13, rosace, horloge, particules du parvis, bannières de l'église et de la salle des portails), puis **suppression de `sud/Portail.java`** (plus aucun appel) | `sud/Portail.java` (suppression), `sud/TourDuMage.java`, `Enchanteur.java`, `AtelierArmes.java`, `eglise/Cathedrale.java`, `CathedraleTour.java`, `EgliseMats.java`, `SalleDesPortails.java` (bannières seulement), `plan-circulation.json` (entrées de ces 4) | T7 (même raison) | non |
| T9 | **Place, décor et palais** (§5.2 à §5.4) : arches du marché, auvents de `Etals`/`Abords`/`QuartierMaisons`, robinets sans vasque (fontaine et palais), bannières du décor et du palais, bannière en tissu de la porte du palais, contrôles `auventsCombines`, `bannieresDegagees`, test des robinets | `place/Marche.java`, `Etals.java`, `Fontaine.java`, `decor/Abords.java`, `decor/Mats.java`, `maisons/QuartierMaisons.java`, `palais/Pen.java`, `GrandEscalier.java`, `Canaux.java`, `palais/Decor.java`, `Facades.java`, `Meubles.java`, `Conseil.java`, `Hall.java`, et `palais/Cour.java` (après T1), tests nouveaux | T1, T2 | non |
| T10 | **Intégration et preuves** (§13) : `syncEnv`, build, JUnit, GameTests, export et contrôleur, `check_concepts.py`, relevé de lumière des nouvelles structures, monde jetable `Cite_b2b`, toutes les captures, planches des blocs (main, sol, posé), `latest.log`, `Cite_test_80` régénéré et publié, `checkEnv`, documentation et passation | docs du §13, `mod/env/saves.json`, `mod/docs/img/cite-b2b/`, `mod/docs/oneshot/cite-b2b-poses.txt`, et toute retouche demandée par un test rouge (une par zone) | toutes | **oui** |

**Vagues** :
- vague 1 : T1 et T2 en parallèle ;
- vague 2 : T3 (Blockbench) dès T2 ; T6 et T9 dès T1 et T2, en parallèle avec T3 ;
- vague 3 : T4 après T3 ; T7 après T6 ;
- vague 4 : T5 après T4 ; T8 après T7 ;
- vague 5 : T10, quand tout est fini. Entre les vagues, un seul `compileJava` ou `test --tests` ciblé, sous `heavy.sh`, si rien d'autre ne tourne.

Il reste 2 tâches de marge sur les 12 permises, pour les corrections des deux tours de vérification (une correction par zone et par tour).

**Durée estimée** : T1 ≈ 2 h, T2 ≈ 3 h, T3 à T5 ≈ 7 h au total (la file critique), T6 ≈ 2 h 30, T7 ≈ 2 h 30, T8 ≈ 2 h, T9 ≈ 1 h 30, T10 ≈ 3 h. Chemin critique : T2 → T3 → T4 → T5 → T10 ≈ 13 h, sous le plafond de 18 h, avec peu de marge : l'ordre de priorité du §6 s'applique si Blockbench prend du retard.

---

## 15. Risques et parades

| Risque | Parade |
|---|---|
| Blockbench ne répond pas, ou trop lent pour 53 pièces et 30 blocs de plus | Hook + `ensure-blockbench.ps1 -Wait` ; sinon `questions`, jamais de repli par script. Priorités du §6. Les générateurs sont déjà justes sur leurs replis : le critère 1 (structure) ne dépend pas du critère 2 (apparence). |
| Modèles refusés par 1.21.1 (angles libres, cubes hors −16…32) | `kb.js` : cible 1.9-1.21.5, angles ramenés, découpe en tuiles ; `KitResourcesTest.kitModelsLoadIn1211` ; `latest.log` contrôlé. |
| `gen_kit.py` réécrit les `.bbmodel` (doc contradictoire) | Contrôle `git status` avant et après le premier passage (§2) ; arrêt s'il réécrit. |
| Le passage de `porte` en entrée de parcelle casse le contrôleur ou l'export | `porte` ne change pas de sens ; seul un champ s'ajoute. Contrôleur et `test_check_plan_logique.py` relancés par T1 avant toute structure. |
| Correction globale de `Brush.door` qui retourne des portes justes ailleurs (palais, remparts) | Mesure avant/après sur la scène entière, par zone ; le contrôle exige 0 faute partout, donc une porte retournée à tort se voit. GameTest de calibration. |
| Pièces géantes : collisions, place, culling | `Geant.cells` + tests de place ; boîte de rendu redéfinie pour les block entities ; collision par tuile tirée de `bb_hitboxes.json`. |
| Block entities côté serveur (perf) | Aucun tick, aucun paquet : calcul à l'affichage (`gameTime`, `dayTime`). Nombre borné (≈ 60 ampoules, 4 + 1 horloges, quelques bannières). |
| Arches du marché sur les chemins | Piles hors bande de passage, `CitePathsTest.pathsClear` à 0. |
| Bannières agrandies sans place (palais en colonnes) | `bannieresDegagees` ; repli sur la petite, listé. |
| Structures plus hautes (cheminée de 22, chapeau de 16, panneau du casino) qui sortent des bornes de génération ou font de l'ombre aux tests de vue | `CiteStructuresTest.insidePlot`, `nothingFloats`, `roofsClimb`, `roofsClosed` ; `CoinsVueTest` relancé. |
| Cases sombres dans les nouveaux volumes (tonneau, fiole, chapeau, halle) | Relevé de lumière de B2a sur les 15 structures, lanternes ajoutées où il donne 0. |
| Concurrence sur `plan-circulation.json` | T6 → T7 → T8 sérialisées sur ce fichier ; chacune n'y écrit que ses entrées. |
| Monde publié sans `gh` authentifié | Signalé, monde prêt localement (fiche). |

---

## 16. Chaque critère de « fini », et sa preuve

| Critère | Preuve automatique | Preuve visuelle | Tâche |
|---|---|---|---|
| 1. 15 concepts construits, clignotement en code | `CiteStructuresTest`, `CentreCoupesTest` verts ; `check_concepts.py` à 0 ; `AmpoulesTest` | 4 vues par concept (face à 30, près, dos, coupe), nuit pour 5 d'entre eux, casino à 10 ticks d'écart | T6, T7, T8, T10 |
| 2. 53 pièces + 15 palettes dans Blockbench, au kit, dans l'onglet | `KitResourcesTest` (dont `kitModelsLoadIn1211`), `PalettesKitTest`, `CiteItemsTest`, `GeantTest` ; « Failed to load model » absent de `latest.log` | Planches « en main, au sol, posé », capture de l'onglet (UiShot `creatif`) | T2 à T5, T10 |
| 3. Aucune double entrée | `CiteDoorsTest.noDoubleEntry` (et `doorsReachPath` avec `porte_batiment`) ; `Portail.java` supprimé | Captures 02, 03, 04 refaites aux mêmes endroits | T1, T6 à T8, T10 |
| 4. Portes dans le bon sens | `CiteDoorsTest.doorsOpenInward` à 0 faute sur toute la cité ; GameTest de calibration ; nombre de portes retournées dans le rapport | Une porte de boutique ouverte, de près | T1, T10 |
| 5. Enseignes au-dessus ou à côté de la porte, lisibles | `ShopFrontSignsTest` étendu | Une capture par boutique (incluse dans les 4 vues), capture 05 refaite | T1, T6 à T8 |
| 6. Auvents droit et incliné combinés | `CiteChecks.auventsCombines` | Capture 07 refaite au même endroit | T2, T3, T9 |
| 7. Robinet sans vasque | Test des becs (eau sous `fontaine_bec_seul`, pas sous `fontaine_bec`) | Capture 13 refaite au même endroit | T3, T9 |
| 8. Horloge fonctionnelle | `AiguillesTest` | Face sud à deux heures, de près et depuis le parvis | T2, T3, T8 |
| 9. Bannières | `bannieresDegagees` | Porte du palais de près et à 30, trois murs à bannières | T2, T3, T6, T8, T9 |
| 10. Q13 et Q14 | `check_concepts.py`, contrôleur C4 (porte centrée) | Église et deux boutiques dans les vues du critère 1 | T7, T8 |
| 11. Monde publié | `saves.json` commité (ou `gh` signalé) | — | T10 |
| 12. Build, JUnit, GameTests, `checkEnv`, contrôleur | sorties datées dans le §13 du plan logique | — | T10 |
| 13. Passation | `passation-cite-b2b.md` | — | T10 |

---

## 17. Décisions réservées à Duncan, et points ambigus

1. **Q13, ardoise de l'église, et Q14, portes centrées** : appliquées d'après le plan et les concepts (§12), mais Duncan ne les a jamais prononcées lui-même. Les deux se changent en une ligne.
2. **L'apparence de chaque boutique** : remontée avec les captures du §13, sans la trancher à sa place.
3. **Portail du palais** : la règle « aucune porte devant l'entrée, nulle part » transforme le portail à 4 battants de la cour d'honneur en arche ouverte. Si Duncan voulait garder une grille ou des battants à la cour du palais, c'est à lui de le dire.
4. **Taille du cadran de la cathédrale** (environ 11 blocs) : à juger sur capture ; la taille exacte dépend des ouvertures du beffroi.
5. **Shader des captures** : Solas n'est pas dans le dépôt. Sans sa déclaration (fichier du pack, version), les captures « de jour et de nuit sous le shader » se font sans shader, et le critère n'est prouvé qu'en partie (même écart qu'en B2a).
6. **Bannières du palais** : le point 21 vise toutes les bannières murales, palais compris, alors que le palais est hors périmètre. B2b les agrandit là où la place le permet et liste les autres.
7. **Blocs vanilla écrits en dur hors des 15 concepts** (remparts, palais, maisons) : listés, pas remplacés. Faut-il un chantier pour eux ?
8. **Arches du Marché impérial** : construites selon le concept 14, alors que B2a demandait encore (q. 9) s'il faut les garder, les déplacer ou les abandonner.
9. **Couleur des particules de la banque (Q9)** : toujours non choisie ; la banque n'a donc aucune particule.
10. **Écarts imposés par la construction** : tout écart à un concept rencontré en route (taille, position d'une pièce géante, profondeur d'un porche) est noté dans le rapport, bâtiment par bâtiment, avec sa capture, sans être tranché.

---

## 18. Ce que « fini » ne voudra pas dire

Rien de ce chantier ne sera testé en jeu par un humain. Les preuves seront le contrôleur, les tests (JUnit, GameTests) et des captures prises par des robots, sur un monde jetable puis sur `Cite_test_80` régénéré. Le rapport le dit, et la passation dit à Duncan où entrer et quoi regarder, point par point, pour B2a et B2b.
