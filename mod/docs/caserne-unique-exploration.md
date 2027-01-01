# La caserne devient un seul bâtiment : exploration (point 15)

Écrit le 2026-12-01 pour le point 15 de [plan-semaine-retours-playtest-ariuk.md](plan-semaine-retours-playtest-ariuk.md). **La piste A est codée depuis le 2026-12-02** (branche `feature/caserne-unique`) : voir « Ce qui a été fait » en fin de document. À supprimer une fois le chantier mergé (ou abandonné).

Convention : **[Lu]** = lu dans notre code ou dans le jar MineColonies 1.1.1041 / Structurize 1.0.793 décompilé (classe, méthode, ligne). **[Hypothèse]** = déduit, à vérifier en jeu ou par un test avant de promettre.

## Résumé (recommandation)

1. **Recommandation : piste A.** La caserne devient elle-même un bâtiment de garde (nouvelle classe qui hérite de `AbstractBuildingGuards`, branchée sur l'entrée de registre `minecolonies:barracks` par un mixin sur `BuildingEntry`). Plus aucune tour-bâtiment n'existe, donc il n'y a rien à cacher.
2. C'est **obligatoire** pour héberger des gardes : l'IA d'un garde vérifie que son lieu de travail est un `AbstractBuildingGuards` et, sinon, lui retire son métier [Lu].
3. **Capacité `8 × niveau`** : 8, 16, 24, 32, 40. Aujourd'hui, une caserne pleine donne au maximum 2, 8, 18, 32, 40 places (et non « 8 au niveau 1 » comme l'écrit le plan). Le bond ne touche donc que les niveaux 1 à 3, il est nul aux niveaux 4 et 5.
4. **Blueprints** : les 23 styles ont déjà une caserne **de la même taille aux 5 niveaux**. Le travail consiste à fondre la géométrie des tours dans `barracksN` aux emplacements du niveau 5 avec un script générique, puis à **relire chaque style à l'œil**. Les tours ne sont pas toujours aux coins : en `medievalspruce`, trois sont alignées au nord et une est au sud-est.
5. **Il manque un mécanisme** : Structurize ne sait pas remplacer un seul fichier d'un style. Il faudra un petit mixin de lecture des blueprints (c'est une hypothèse, mais le point d'accroche est identifié).
6. **Guerre** : la caserne devient une seule cible, une seule ruine et une seule réparation. C'est plus simple qu'aujourd'hui, où il y a 1 + 4 cibles. En contrepartie, la caserne tombe 5 fois plus vite et rapporte 5 fois moins de butin : à repondérer.
7. **Où se tiennent les gardes** : par défaut, ils patrouillent autour de la caserne. Pour avoir des archères **sur les tours**, il faut une étape en plus : des positions taguées dans le blueprint et un mixin du déplacement de garde (taille M).
8. **Mondes existants** : aucun des mondes de test partagés ne contient de caserne ni de tour de caserne (lu dans les fichiers de colonie). Le rattrapage est presque gratuit, mais une vieille caserne chargée dans la nouvelle classe ferait planter la sauvegarde si on ne la protège pas (voir § 7).
9. **Effort** : environ 6 à 7 jours avec `medievalspruce` seul, environ 9 à 10 jours avec les 23 styles convertis. La piste B coûte autant ou plus et laisse une dette permanente : il faudrait cacher les tours dans chaque écran, présent ou futur.
10. **À trancher par Duncan** : piste A, styles à convertir, archères sur les tours (oui/non), prix et points de structure de la caserne, et le niveau de déblocage (le niveau 2 est déjà décidé).

---

## 1. La caserne MineColonies aujourd'hui

### Classes [Lu]
- `BuildingBarracks extends AbstractBuilding` (**pas** un bâtiment de garde). Modules enregistrés (`ModBuildingsInitializer` l. 102-112) : `MIN_STOCK`, `BARRACKS_STATS_MODULE`. Aucun `GuardBuildingModule`.
  - `registerBlockPosition` : chaque `blockHutBarracksTower` trouvé dans son plan devient une tour rattachée (`towers`, `addBarracks`), avec le même style.
  - `onDestroyed` : remplace les blocs de hutte des tours par de l'air.
  - `onColonyTick` : espions payés en or pendant un raid. Les raids sont coupés chez nous, c'est donc du code mort.
  - `getClaimRadius(newLevel)` : 3 chunks si toutes les tours sont au niveau 4 ou plus, 2 sinon. Cette méthode **redéfinit** celle d'`AbstractBuilding` : notre bonus `AbstractBuildingMixin.interregne$roomierBorder` (`Walls.BUILDING_CLAIM_BONUS = 2`) ne s'applique donc **pas** à la caserne aujourd'hui.
- `BuildingBarracksTower extends AbstractBuildingGuards` (**bâtiment de garde**). Modules (l. 113-130) : `KNIGHT_/RANGER_/DRUID_BARRACKS_WORK` (des `GuardBuildingModule` dont la taille vaut `getBuildingLevel`), `GUARD_TOOL`, `GUARD_ENTITY_LIST`, `GUARD_SETTINGS`, `MIN_STOCK`, `BED`, `STATS_MODULE`.
  - `requestUpgrade` refuse si `niveau de la tour >= niveau de la caserne` (message `needbarracks`) : **une tour ne dépasse jamais sa caserne**.
  - `canDeconstruct() = false` : une tour ne se démolit pas seule. `getClaimRadius = 0`.
- `AbstractBuilding.destroy()` détruit aussi les bâtiments « enfants » (`getChildren`) : les tours sont des enfants de la caserne.
- `BarracksTowerHandler` / `HutPlacementHandler` : un bloc de hutte de tour posé par le plan de la caserne ne coûte rien.

**Les hypothèses du plan sont confirmées** : les places de garde vivent dans les tours ; `BuildingBarracksTower` est un bâtiment de garde, `BuildingBarracks` non.

### Blueprints [Lu, script de lecture dans le scratchpad, hors repo]
- **Correction du plan** : `barracksN` ne contient **pas que** des blocs de hutte de tour. Il contient la caserne elle-même (en `medievalspruce` : 252 blocs au niveau 1, un petit donjon central, et 2064 au niveau 5), le bloc de hutte de la caserne (`13,9,10`, pas tout à fait au centre de la boîte 21×21×20), et **1, 2, 3, 4 puis 4** blocs de hutte de tour. La géométrie d'une tour est un autre plan, `barrackstowerN` (7×9×7 au niveau 1, 7×15×7 au niveau 5), posé par l'ordre de chantier de la tour.
- Chaque bloc de hutte de tour du plan de caserne porte dans son entité le chemin du plan de tour à utiliser (`path: military/barrackstower1.blueprint`, `schematicName` vide, donc niveau 0) et une orientation (`facing`) qui varie selon l'emplacement.
- Le bloc de hutte de la caserne porte les coins de la boîte entière (`corner1 -13,-9,-10` → `corner2 7,11,9`) : **les coins de la caserne englobent déjà les emplacements des tours**.

### Enchaînement aujourd'hui [Lu]
Le joueur pose la caserne (un ordre, un prix), et les blocs de hutte des tours apparaissent au niveau 0. Il ouvre ensuite **chaque tour** et paie son chantier (`InstantBuilder.proceed` → `BuildCosts.forLevel(niveau)`, le même prix que n'importe quel bâtiment de ce niveau), et recommence à chaque niveau, sans jamais dépasser la caserne. Pour une caserne niveau 5 avec 4 tours niveau 5, cela fait 5 + 4×5 = 25 ordres et 5 fois le coût d'un bâtiment.

### Places aujourd'hui [Lu]
`WorkerBuildingModuleMixin` : une tour de caserne a `2 × son niveau` places, partagées entre ses modules (`GuardBuildingModule.isFull` compte tous les gardes du bâtiment). Places maximales selon le niveau N de la caserne : `min(N, 4) × 2N` = **2, 8, 18, 32, 40**. Exception : le style Calédonie a ses 4 tours dès le niveau 1, soit 8, 16, 24, 32, 40. Une tour de garde seule a `niveau` places (1 à 5).

## 2. Notre côté : ce qui suppose des tours-bâtiments [Lu]

| Endroit | Ce qui suppose des tours | Piste A | Piste B |
|---|---|---|---|
| `garrison/Garrison.java` `cap`, `count`, `freePlace`, `enlist`, `dismiss`, `enlistGuest`, `welcomeBack` | Parcourt les `GuardBuildingModule` **de tous les bâtiments** : rien n'est propre aux tours. | Marche tel quel dès que la caserne porte des `GuardBuildingModule`. | Marche tel quel. |
| `mixin/WorkerBuildingModuleMixin.java` l. 41 | `instanceof BuildingBarracksTower ? 2 × niveau : niveau` | Remplacer par `caserne ? 8 × niveau`. | Inchangé ou ajusté. |
| `mixin/GuardBuildingModuleMixin` (pas d'embauche, invités hors capacité), `GuardSleepMixin`, `GuardNapMixin` (les gardes ne dorment jamais, donc pas besoin de lits) | Générique. | OK. | OK. |
| `colony/UniqueHuts.java` | `barracks` est déjà unique. | Inchangé. | Inchangé. |
| `colony/InstantBuilder.java` | Un ordre = un prix = un chantier, **pour le bâtiment de l'ordre seulement** : `complete` monte le niveau du seul bâtiment commandé. `syncBlueprintData` pousse les données de plan dans **toutes** les huttes du plan. | Rien à faire : un seul bâtiment. | Il faudrait monter le niveau des 4 tours à la main dans `complete`. |
| `client/catalogue/CatalogueIndex.java` l. 133 et `HIDDEN` | `barrackstower` est une carte de la catégorie Armée (pas dans `HIDDEN`). | À retirer (ajouter à `HIDDEN`). | Idem. |
| `client/hut/HutNav.isGuardTower`, `HutScreen` (page GARNISON), `HubOverviewPage` l. 49 (« les tours d'une caserne arrivent au niveau 0 ») | Traitent `barrackstower` comme une tour de garde. | Ajouter `barracks` à `isGuardTower`. | Il faut empêcher ces écrans de s'ouvrir sur une tour. |
| `client/hut/GarrisonBody.java` l. 92/97, `Garrison.buy` l. 236, `UiScenarios` l. 545, `WarAssaults` l. 2203, `WarMarches` (« rentrent aux tours ») | Textes « places dans les tours ». | Reformuler (« dans la caserne et les tours de garde »). | Idem. |
| `mixin/client/BOWindowMixin` l. 59 | Redirige `WindowBarracksBuilding` vers notre `HutScreen`. | La vue change de classe : rediriger la nouvelle fenêtre. | Inchangé. |
| `garrison/GarrisonCommands` `/garnison poser caserne` | Pose une caserne **sans tours**, donc 0 place aujourd'hui. | Donne directement `8 × niveau` places. | Doit aussi créer les tours. |
| `client/hut/MineGuardsScreen`, `SettingsScreen` | Listent les `AbstractBuildingGuards.View` (réglages de patrouille, garde de mine). | La caserne y apparaît comme une seule entrée, normal. | Les 4 tours y apparaîtraient : **fuite** à boucher. |
| `docs/fiche-hutte.md` l. 30 | « Caserne : positions des tours, espions ». | À réécrire (espions morts, plus de positions de tours). | Idem. |

## 3. Les deux architectures

### A. La caserne est un bâtiment de garde (piste principale, recommandée)

**Faisabilité [Lu]**
- L'IA des gardes **exige** un bâtiment de garde : `AbstractEntityAIGuard.getExpectedBuildingClass()` renvoie `AbstractBuildingGuards.class`, et le constructeur d'`AbstractEntityAIBasic` (l. 99-102) retire son métier au citoyen si son lieu de travail n'en est pas un. Elle utilise `getGuardPos`, `getTask`, `getPositionToFollow`, `getRallyLocation`, `isTightGrouping` et la patrouille d'`AbstractBuildingGuards`. Donc : **nouvelle classe `extends AbstractBuildingGuards`** (nom de plan `barracks`, niveau max 5, `canDeconstruct` selon la règle actuelle), avec une vue `extends AbstractBuildingGuards.View`.
- `RegisteredStructureManager.hasGuardBuildingNear` accepte `IGuardBuilding || BuildingBarracks` : la nouvelle classe est un `IGuardBuilding`, c'est couvert. La bannière de ralliement (`ItemBannerRallyGuards`) et la garde de mine fonctionnent avec tout `IGuardBuilding` / `AbstractBuildingGuards.View`.
- Seul `BarracksStatisticsModule` caste vers `BuildingBarracks` : on le remplace par `STATS_MODULE`.

**Point d'accroche [Lu]** : NeoForge ne permet pas de réenregistrer `minecolonies:barracks`. `BuildingEntry` garde dans des champs privés le producteur du bâtiment, celui de la vue et la liste des modules, et `produceBuilding` / `produceBuildingView` les lisent. Il faut un **mixin sur le constructeur de `BuildingEntry`** (`@Mutable @Shadow` sur ces trois champs, injection à la fin du constructeur) : si `registryName == minecolonies:barracks`, il branche notre classe et la liste de modules `KNIGHT_BARRACKS_WORK`, `RANGER_BARRACKS_WORK`, `GUARD_TOOL`, `GUARD_ENTITY_LIST`, `GUARD_SETTINGS`, `STATS_MODULE`, sans druide, sans stock minimum et sans espions. Le bloc `blockHutBarracks` ne change pas. Le mixin tourne des deux côtés (client et serveur), comme le reste du mod.
- La capacité passe par `WorkerBuildingModuleMixin` (déjà là) : `8 × niveau`.
- Rayon de revendication : la nouvelle classe ne redéfinit pas `getClaimRadius`, notre bonus s'applique (3 chunks aux niveaux 1-3, 4 aux niveaux 4-5) [Lu, calcul d'après `AbstractBuildingMixin`]. C'est plus que les 2-3 d'aujourd'hui : à valider, ou à redéfinir.

**Sauvegarde [Lu]** : `AbstractBuildingGuards.deserializeNBT` lit la position de garde (`guard`) avec `NBTUtils.readBlockPos`, qui renvoie `null` si la clé manque, et `serializeNBT` la réécrit sans test. Une caserne d'une ancienne sauvegarde chargée dans la nouvelle classe aurait donc une position de garde `null`, ce qui ferait planter la sauvegarde [Hypothèse probable : `writeBlockPos(null)`]. La nouvelle classe doit reprendre `getID()` par défaut. L'entrée `barrackstower` reste enregistrée, pour que les anciens mondes se chargent.

**Où se tiennent les gardes** [Lu] : une seule position de garde par bâtiment (`guardPos`, la hutte par défaut) et une seule patrouille de groupe (`arrivedAtPatrolPoint` attend que **tous** les gardes du bâtiment soient arrivés). Par défaut (tâche « patrouille »), les 8 à 40 gardes patrouillent en un seul groupe autour de la caserne. En tâche « garde », ils s'entassent autour du bloc de hutte.
- **Archères sur les tours (proposé, taille M)** : ajouter dans les plans fusionnés des positions taguées en haut des tours (le format le permet : `posTagMap`, déjà utilisé par MineColonies, par exemple `groundlevel` sur la caserne ; `getLocationsFromTag` existe dans `AbstractBuildingContainer`). Ensuite, un mixin sur `AbstractEntityAIGuard.guardMovement` (et sur le point de référence de `getTaskReferencePoint`) répartit les gardes de la caserne sur ces postes, les archères en haut.
  - [Hypothèse] Les gardes arrivent à monter en haut des tours : escaliers ou échelles dans le plan, sinon il faudra les téléporter.
  - [Hypothèse] Une patrouille groupée de 40 gardes reste fluide.

**Risques A** : un mixin sur un objet de registre MineColonies (le jar est figé, donc risque faible) ; la protection de l'ancienne sauvegarde ; le comportement d'un gros groupe de gardes.

**Effort A** (hors blueprints) : environ 3 jours de code (classe et mixin du registre 1 j, capacité, textes et catalogue 0,5 j, guerre 0,25 j, postes sur les tours 1 j, protection de la sauvegarde 0,25 j), plus les tests (1 j).

### B. Tours-bâtiments cachées en coulisses (repli)

**Faisabilité [Lu]** : techniquement, c'est déjà presque comme ça. Si le plan fusionné garde les 4 blocs de hutte de tour, MineColonies crée 4 `BuildingBarracksTower` enfants. Chaque tour a sa propre position de garde : les gardes se répartissent sur 4 points sans travail en plus.

**Ce qu'il faut cacher ou piloter, pour respecter la règle « le joueur n'interagit jamais avec une tour »** :
1. le clic sur le bloc de hutte de tour (`AbstractBlockHut.useItemOn`, à rediriger vers la caserne) ;
2. le cassage du bloc (`ColonyPermissionEventHandler` détruit le bâtiment) ;
3. la carte du catalogue ;
4. la liste des bâtiments du hub et de l'hôtel de ville (`HubOverviewPage`, `ColonyHubScreen`) ;
5. la fiche citoyen (« travaille à : tour de caserne » et sa position) ;
6. `MineGuardsScreen` et `SettingsScreen`, dont les réglages doivent descendre de la caserne vers ses 4 tours ;
7. la bannière de ralliement (on sélectionne une tour en cliquant son bloc) ;
8. la montée de niveau des 4 tours à chaque chantier de caserne (`InstantBuilder.complete` ne monte que le bâtiment commandé) ;
9. la guerre : `planTargets` prend **tous** les bâtiments comme cibles, il faut écarter les tours ;
10. les réparations (une par bâtiment ruiné) et le compteur de ruines du bouton « Tout reconstruire ».

Chaque futur écran qui liste des bâtiments devra s'en souvenir : c'est une **dette permanente**. Un oubli montre une tour au joueur, et c'est exactement ce que Duncan refuse.

**Effort B** : environ 4 jours de code et de tests, plus les mêmes blueprints que A, plus un risque de fuite à chaque évolution. Son seul vrai avantage, la répartition des gardes sur 4 tours, s'obtient aussi en A avec les postes tagués.

**Verdict** : A. Une classe et un mixin à un seul endroit, contre une dizaine de rustines dispersées.

## 4. Blueprints

### Styles réellement proposés [Lu]
Le catalogue propose **tous** les packs de style non désactivés, sauf « Couronne Vacante » et les packs locaux (`StylePacks.isOffered`). Les 23 packs du jar ne dépendent que de structurize et minecolonies, ils sont donc tous proposés. Une variante `alt…` est une deuxième caserne du même style (`CatalogueIndex.build` regroupe les variantes).

Mesures sur le jar (script de lecture). « Remplacés/creusés » : blocs de la caserne écrasés par un bloc de tour, ou vidés par l'air de la tour, au niveau 1 puis au niveau 5. Ce sont des chiffres approximatifs : seul `medievalspruce` a été mesuré avec la rotation de chaque emplacement.

| Style (dossier) | Taille, identique aux 5 niveaux | Tours au niv. 1→5 | Plan de tour | Tours hors boîte | Remplacés/creusés niv. 1 → niv. 5 |
|---|---|---|---|---|---|
| Médiéval sapin (`medievalspruce`) | 21×21×20 | 1,2,3,4,4 | 7×9→15×7 | non | 16/19 → 326/38 |
| Médiéval chêne / bouleau / chêne noir | 21×21×20 | 1,2,3,4,4 | 7×9→15×7 | non | 16/19 → 343/42 |
| `alt` des 4 médiévaux | 27×26×27 | 1,2,3,4,4 | 7×9→20×7 | non | 0 à 19 / 0 → 98 à 305 / 3 à 149 |
| Savane urbaine (`acacia`), Cabanes jungle, La Comté, Guerres spatiales | 37/32/31/31 de côté | 1,2,3,4,4 | **1×1×1** (la tour est déjà dessinée dans la caserne) | non | 0/0 |
| Bouleau urbain (`birch`) | 31×23×31 | 1,2,3,4,4 | 8×17×8 | non | 110/71 → 284/138 |
| Calédonie | 19×29×39 | **4,4,4,4,4** | 7×32×7 | **oui** | 110/80 → 1117/260 |
| Colonial | 26×19×25 | 1,2,3,4,4 | 6×5×6 | non | 6/39 → 26/43 |
| Cabanes chêne noir (`darkoak`) | 26×26×26 | 1,2,3,4,4 | 10×21×10 | **oui** | 51/4 → 152/8 |
| Forteresse (+ `alt`) | 48×21×16 (16×16×32) | 1,2,3,4,4 | 4×5×3 | oui (non pour `alt`) | faible |
| Inca | 30×12×12 | 1,2,3,4,4 | 3×5×3 | non | ~0 |
| Nordique | 30×18×29 | 1,2,3,4,4 | 9×16×9 | **oui** | 46/17 → 0/0 |
| Original | 23×24×23 | 1,2,3,4,4 | 8×19×8 | **oui** | 44/38 → 0/1 |
| Japon médiéval (`pagoda`) | 31×29×31 | 1,2,3,4,4 | 11×19×11 | non | 76/65 → 35/43 |
| Oasis du désert (`sandstone`) | 23×20×23 | 1,2,3,4,4 | 6×20×6 | non | 0/10 → 99/4 |
| Grottes à stalactites (`truedwarven`) | 32×22×32 | 1,2,3,4,4 | 12×21×12 | non | 30/25 → 63/119 |
| Terres du Nether (`warped`) | 27×23×27 | 1,2,3,4,4 | 10×24×10 | **oui** | 13/11 → 86/72 |
| Athènes antique | 30×18×30 | 1,2,3,4,4 | 4 plans différents (`…towerleft/right/upper/lower`) | à mesurer | à mesurer |
| Cité perdue des mesas | 23×24×23 | 1,2,3,4,4 | `lostcitybarrackstowerN` | à mesurer | à mesurer |
| Caverne (`default`, `alternative`, `megahall`) | variable | modulaire (0 ou 1 tour par plan pour 2 variantes) | 8×6×8, 7×6×7 | oui (`default`) | cas à part |

Constats [Lu] :
- **La mise à la même taille est déjà faite** par MineColonies pour tous les styles : `pad_blueprints.py` n'est utile que pour l'autre moitié de son travail (la substitution sous la hutte, contre le sol « mangé » du point 5). Tel quel, il ne lit que nos plans (`ROOT = …/blueprints/interregne/interregne`) : il faudra lui passer un chemin. `check_blueprints.py` (orientation des toits) s'applique tel quel aux fichiers produits.
- **Le plan de tour de chaque emplacement est écrit dans l'entité du bloc de hutte de tour** (`path`). Un seul script générique couvre Athènes (4 tours différentes) et la Cité perdue. Il lit le plan de caserne du niveau N, prend les emplacements du niveau 5, colle à chacun le plan de tour du niveau N tourné selon son `facing`, retire les blocs de hutte de tour (le bloc posé dessous les remplace), garde le bloc de hutte de la caserne, ajoute les tags de postes de garde et réécrit le fichier.
- Dans les 5 styles marqués « hors boîte », une tour dépasse la boîte de la caserne : il faut agrandir la boîte (et recaler l'offset et les coins), comme le fait `pad_blueprints.py`.

### Le mécanisme de remplacement manque [Lu + Hypothèse]
Structurize range les packs par nom (`StructurePacks.discoverPackAtPath` : `packMetas.put(pack.getName(), pack)`). Un pack de même nom remplace **tout** le style, pas un fichier. Les plans de caserne vivent dans le jar MineColonies, qu'on ne modifie pas.

Proposition : un mixin sur la lecture d'un plan (`StructurePacks.getBlueprint(String, Path, boolean, Provider)` et `getBlueprintData`) qui, pour `<pack>/…/barracksN.blueprint`, lit à la place notre fichier `blueprints/interregne/surcharges/<dossier du style>/…`, des deux côtés.
- [Hypothèse] Ces deux méthodes couvrent toutes les lectures : la prévisualisation, le chantier, le catalogue (`walk`) et l'envoi au client. À vérifier en lisant tous les appelants. Taille S à M.

### Risque esthétique [Lu, rendu ASCII de `medievalspruce` fusionné, vue de dessus]
Les tours ne sont **pas aux 4 coins**. En Médiéval (les 4 essences), trois emplacements sont alignés le long du bord nord (`x = 3, 9, 15`, `z = 5`) et un au sud-est (`15, 15`). Au niveau 1 fusionné, on obtient un petit donjon central d'environ 11 de haut et quatre tourelles de 9 de haut, isolées dans une cour vide de 21×20, sans muraille entre elles. C'est lisible, mais ça ressemble à un chantier abandonné plutôt qu'à un fort.

Aux niveaux 3 à 5, la tour écrase jusqu'à 340 blocs de la caserne (chemins de ronde, murs) : il faut regarder en jeu si les raccords restent propres.

Les styles où la tour vaut 1×1×1 (Savane urbaine, Jungle, La Comté, Guerres spatiales) dessinent déjà leurs tours dans la caserne : là, « les 4 tours dès le niveau 1 » n'est vrai que si le plan de niveau 1 les contient déjà. À regarder style par style.

**Proposition** : convertir `medievalspruce` d'abord, montrer le niveau 1 à Duncan en jeu (UiShot et visite), puis décider : enchaîner tous les styles, reprendre le niveau 1 à la main dans Blockbench/Structurize (un mur bas entre les tours), ou **ne proposer la caserne que dans les styles convertis**.

**Effort blueprints** : script et mécanisme 1,5 j, essai `medievalspruce` 0,5 j, puis environ 0,5 h à 1 h de relecture par variante (~28 variantes × 5 niveaux), soit 2 à 3 j pour tout convertir.

## 5. Guerre [Lu]
- Aujourd'hui, `WarAssaults.planTargets` prend **chaque** bâtiment de niveau ≥ 1 comme cible : la caserne **et** chacune de ses tours, avec `SP = 15 + 10 × niveau` points de structure chacune et un butin par bâtiment (`takeLoot`).
- La ruine (`destroyBuilding`) balaie tous les « blocs dessinés » de la boîte du bâtiment (`footprintBlocks`, via `getCorners`). Comme la boîte de la caserne englobe déjà les tours, **ruiner la caserne détruit déjà ses tours**, qui restent pourtant des cibles à part.
  - [Hypothèse] Le balayage peut aussi supprimer les blocs de hutte des tours (seule la hutte de la caserne est épargnée), sans passer par `destroy()` : des tours orphelines. Un défaut latent d'aujourd'hui, qui disparaît avec A.
- « Tout reconstruire » (`onRebuildAll`) lance une réparation par bâtiment ruiné, avec le plan de ce bâtiment. La caserne réparée revient donc **sans** ses tours, qui ont chacune leur réparation.
- **Avec A** : une cible, une ruine, une réparation avec le plan fusionné. La caserne et ses tours se reconstruisent d'un bloc, ce que demande le plan.
  - En contrepartie, la caserne d'un seul bloc a 5 fois moins de points de structure et rapporte 5 fois moins de butin. Proposition : un multiplicateur de SP pour la caserne (par exemple ×3) et un butin à part. À trancher.
- « Garnison figée » : `Garrison.buy` refuse déjà l'achat pendant un assaut. Pour les chantiers de caserne pendant un assaut, rien ne les bloque aujourd'hui [Lu : `InstantBuilder.tryTakeOver` ne teste pas `WarAssaults.hasAssault`]. C'est à ajouter, comme le plan le demande.

## 6. Équilibre et dépendances
- **Places** [calcul d'après le code] : aujourd'hui, au maximum 2, 8, 18, 32, 40 (Calédonie : 8, 16, 24, 32, 40). Avec A : 8, 16, 24, 32, 40. **Le bond est seulement aux niveaux 1 à 3** (+6, +8, +6), rien aux niveaux 4 et 5.
- **Déblocage** : la refonte du catalogue (`docs/catalogue-refonte-decisions`, sur sa branche) a validé **Tour de garde et Caserne au niveau 2 de l'hôtel de ville**, avec la note « 8 places d'un coup, à équilibrer plus tard ». Un bâtiment ne dépasse jamais l'hôtel de ville (`TownHallCap`), donc une caserne de niveau 1 donne 8 places dans une colonie d'hôtel de ville 2. Pistes : laisser tel quel (le prix des gardes, 60 à 550 couronnes l'un, freine déjà), ou passer la caserne au niveau 3.
- **Prix** : aujourd'hui, la caserne complète coûte la caserne plus 4 tours, soit environ 5 fois `COST_PER_LEVEL × niveau` cumulé. Avec « un seul prix par niveau » (`BuildCosts.forLevel`), elle devient **5 fois moins chère**. Proposition : un multiplicateur de prix propre à la caserne. À trancher.
- **Rayon de revendication** : voir § 3 (3 ou 4 chunks avec notre bonus, contre 2 ou 3 aujourd'hui).

## 7. Mondes existants [Lu]
- Lu dans les fichiers de colonie des copies locales de **Test_garnison, Test_garnison_zero, SandboxV2, ColoniesV2, Test_archeres, Test_etendard** : **aucune caserne ni tour de caserne** (seulement des tours de garde). Le monde du playtest d'Ariuk n'a pas été lu (il est chez Luca).
- Coût d'un rattrapage, si un monde en contient :
  - au chargement de la colonie, les gardes des tours passent dans la caserne (`dismiss` puis `enlist` gratuit, comme `welcomeBack`) ;
  - les tours-bâtiments sont détruites (`destroy`) sans toucher aux blocs, puis une réparation gratuite pose le plan fusionné ;
  - la position de garde nulle est protégée (§ 3).

  Taille S (0,5 j), test compris. **Recommandation : un reset des mondes d'alpha plutôt qu'un rattrapage**, mais garder la protection de la position de garde (elle coûte 3 lignes et évite un plantage de sauvegarde).

## 8. Plan de mise en œuvre proposé (piste A)

| # | Étape | Taille | Test |
|---|---|---|---|
| 1 | Mixin de surcharge des plans (`StructurePacks`) et dossier `blueprints/interregne/surcharges/` ; lecture de tous les appelants | S-M | Un faux `barracks1` surchargé apparaît dans la prévisualisation et est posé tel quel (UiShot du catalogue). |
| 2 | Script `mod/tools/merge_barracks.py` : fusion générique (chemin de tour lu dans l'entité, rotation, retrait des huttes de tour, boîte agrandie si besoin, tags de postes, substitution sous la hutte) | M | `check_blueprints.py` passe ; relancer le script ne change plus rien. |
| 3 | Essai `medievalspruce` niveaux 1 à 5, **revu en jeu par Duncan** (point d'arrêt) | S | Visite et UiShot, fantôme niveau max des voisins. |
| 4 | Classe caserne-garde + mixin `BuildingEntry` + vue + modules ; position de garde protégée ; caserne à 8 × niveau dans `WorkerBuildingModuleMixin` | M | GameTest « caserne niveau 1 → 8 places ; niveau 2 → 16 » ; une colonie avec une caserne se sauvegarde et se recharge. |
| 5 | Retrait de `barrackstower` du catalogue ; `HutNav`, `BOWindowMixin`, `GarrisonBody`, textes « tours » ; `/garnison poser caserne` ; `fiche-hutte.md` | S | UiShot de la fenêtre de caserne (page GARNISON) à 3 échelles. |
| 6 | Achat, départ en assaut, retour des survivants avec des gardes logés dans la caserne | S | GameTest : achat → `depart` → `welcomeBack` (sur le modèle d'`AllyAidTests`). |
| 7 | Guerre : multiplicateur de SP et de butin de la caserne, chantier refusé pendant un assaut | S | `WarScenario` : ruine de la caserne puis « Tout reconstruire » : tours rebâties d'un bloc. |
| 8 | Postes des gardes sur les tours (tags et mixin `guardMovement`) | M | Capture en jeu : archères en haut des tours en tâche « garde ». |
| 9 | Conversion des autres styles retenus et relecture | L | `check_blueprints.py`, une capture par style au niveau 1 et au niveau 5. |
| 10 | Mondes : reset ou rattrapage (§ 7) | S | Chargement d'un monde avec ancienne caserne : pas de plantage. |

Total : environ 6 à 7 jours jusqu'à l'étape 8 avec `medievalspruce` seul, environ 9 à 10 jours avec l'étape 9 complète. Découpage en PR : 1 à 3 (plans), 4 à 7 (code), 8 (postes), 9 (styles).

## Questions à trancher par Duncan
1. **Architecture** : piste A (la caserne est un bâtiment de garde, plus aucune tour-bâtiment), oui ou non ?
2. **Styles** : convertir les 23 styles (~28 variantes), ou seulement une liste courte (par exemple les 4 médiévaux), en retirant la caserne des autres styles ?
3. **Aspect du niveau 1** après l'essai `medievalspruce` : garder les tours isolées dans une cour vide, ou retoucher le niveau 1 (mur bas entre les tours) ?
4. **Archères sur les tours** (étape 8, environ 1 jour) : maintenant, plus tard, ou jamais (les gardes patrouillent autour de la caserne) ?
5. **Prix** : un multiplicateur pour la caserne (aujourd'hui, caserne et tours coûtent environ 5 fois un bâtiment), ou le prix normal d'un bâtiment ?
6. **Guerre** : points de structure et butin de la caserne multipliés (proposé ×3), ou une cible comme une autre ?
7. **Équilibre** : 8 places dès le niveau 1 avec la caserne débloquée à l'hôtel de ville niveau 2 (décision du catalogue), ou caserne déplacée au niveau 3 ?
8. **Mondes** : reset des mondes d'alpha (recommandé), ou rattrapage automatique (0,5 j) ? Le monde du playtest d'Ariuk contient-il une caserne ?
9. **Rayon de revendication** de la caserne : prendre notre bonus général (3 ou 4 chunks), ou garder 2 ou 3 comme MineColonies ?

---

## Ce qui a été fait (2026-12-02)

Branche `feature/caserne-unique`, partie de `feature/mode-construction` (21b9c30). Piste A, avec des valeurs par défaut **à valider par Duncan**. Rien n'a été vu en jeu : aucun client n'a été lancé.

### Code
- `garrison/BuildingCaserne` (hérite d'`AbstractBuildingGuards`) et sa vue ; `mixin/BuildingEntryMixin` la branche sur `minecolonies:barracks` quand l'entrée de registre est construite, avec les modules chevalier, archer, outil, liste d'ennemis, réglages de garde et statistiques (ni druide, ni stock minimum, ni espions, ni lits). La position de garde d'une ancienne caserne sauvegardée retombe sur la hutte (non testé, voir plus bas).
- `garrison/Caserne` : **toutes les valeurs à trancher sont là, nulle part ailleurs** (tableau ci-dessous). `garrison/CaserneRules` : refus d'un chantier de caserne pendant un assaut (garnison figée), et refus de construire une caserne dont un des 4 coins sort de la colonie (`InstantBuilder.tryTakeOver`). Le panneau de pose du mode construction l'annonce en rouge (`PlacementCheck`).
- `WorkerBuildingModuleMixin` : `PLACES_PAR_NIVEAU × niveau` places pour la caserne, partagées entre légionnaires et archères (`Garrison` et `GarrisonRoster` n'ont pas changé : ils parcourent déjà tous les `GuardBuildingModule`). Une tour de caserne d'un ancien monde garde ses `2 × niveau`.
- Prix : `BuildCosts.forLevel(type, niveau)` = prix normal × `MULTIPLICATEUR_PRIX` pour la caserne ; branché au serveur (`InstantBuilder`) et aux trois affichages (fiche, fenêtre de construction, catalogue). Un seul ordre par niveau, plus aucun chantier de tour.
- Guerre : la caserne a `MULTIPLICATEUR_POINTS_DE_STRUCTURE` fois les points de structure d'un bâtiment de son niveau, et se ruine puis se répare d'un bloc (une seule cible). Le butin n'a **pas** été repondéré.
- Catalogue : `barrackstower` caché ; la caserne n'est proposée que si son plan fusionné existe (`Caserne.VARIANTS`, lu dans `interregne_caserne/index.txt`). Depuis la conversion complète, c'est le cas dans **les 23 styles** (30 variantes).
- Fenêtre : la caserne s'ouvre comme une tour de garde (`HutNav.isGuardTower`) : page GARNISON avec places utilisées / totales, une ligne « Légionnaires : n · Archères : m · places partagées, 8 par niveau », bouton Rappeler, réglages de garde (patrouille, garde de mine) dans la colonne de gauche. Elle reste dans la coquille commune `HutScreen` (pas de `HutBody` à part : la page GARNISON existante suffisait). **Espions** : pas affichés, ils ne servent qu'aux raids, coupés chez nous. **Bannière de ralliement** : héritée d'`AbstractBuildingGuards`, elle marche avec la caserne comme avec une tour de garde [Hypothèse, non essayé] ; aucun bouton ajouté.
- Textes « dans les tours » / « rentrent aux tours » remplacés par « garnison » (achat, guerre, marches).

### Valeurs par défaut à valider (`garrison/Caserne.java`)

| Constante | Valeur | Pourquoi ce choix |
|---|---|---|
| `PLACES_PAR_NIVEAU` | 8 (8, 16, 24, 32, 40) | décision du plan |
| `MULTIPLICATEUR_PRIX` | ×3 | caserne + 4 tours coûtaient environ ×5 ; à ×1, 8 places coûteraient le prix d'une maison |
| `RAYON_REVENDICATION` | 3, 3, 3, 4, 4 chunks | notre bonus général (avant : 2 ou 3) |
| `NIVEAU_HOTEL_DE_VILLE` | 2 | décidé dans la refonte du catalogue et **appliqué par cette branche-là**, pas ici : la constante n'est que documentaire tant que les deux branches ne sont pas fusionnées |
| `MULTIPLICATEUR_POINTS_DE_STRUCTURE` | ×3 | proposé au § 5 |
| `VARIANTS` / `STYLES` | les 23 styles, 30 variantes (lus dans `index.txt`, pas une liste à tenir) | chaque style qu'un joueur peut choisir doit avoir sa caserne (demande de Duncan, 2026-12-02) |

### Plans
- `python -I -X utf8 mod/tools/merge_barracks.py [style…]` lit le jar MineColonies et écrit chaque caserne fusionnée **au même chemin que dans le pack** : `resources/interregne_caserne/<style>/military/[<sous-dossier>/]<alt>barracksN.blueprint`, plus `index.txt` (une variante par ligne). `StructurePacksMixin` les lit à la place des fichiers du jar aux trois endroits où Structurize lit un plan (un plan, ses octets envoyés au client, un dossier entier pour le catalogue). Ce dossier n'est pas un pack Structurize.
- **Règles de fusion** (script) : chaque tour est posée à l'emplacement de sa hutte au **niveau 5**, tournée selon la hutte. Elle ne remplace que sa silhouette : ses blocs, et l'air sous son sommet dans ses colonnes ; l'air autour d'elle dans sa boîte ne creuse plus la caserne. Ni l'air d'une tour ni sa hutte (remplacée par de l'air) ne creusent un bloc qui tient une tuile déjà posée (le bloc dessous et celui de derrière, côté faîte) : sans ça le toit se trouait au contact d'une tour (sapin niveau 5, Cité perdue niveaux 2 et 3, où l'emplacement de tour du niveau 5 tombe sur le toit). Le chemin de tour noté dans la hutte n'est pas fiable (vide, `scans/…`, mauvais dossier, nom `lostcitybarrackstowerN`) : le script retrouve le fichier par son nom dans le dossier de la caserne.
- **Boîte commune aux 5 niveaux** : quand une tour dépasse, la boîte grandit pour les 5 niveaux à la fois (substitution sous le sol, air au-dessus, comme `pad_blueprints.py`), la hutte reste à l'ancre, l'offset et les coins de la hutte sont recalés. Boîtes agrandies : Athènes antique 30×18×30 → 30×19×30, Calédonie 19×29×39 → 19×32×39, cabanes chêne noir (`darkoak`) 26×26×26 → 32×26×32, nordique 30×18×29 → 31×18×31, Nether (`warped`) 27×23×27 → 29×23×29. Original et forteresse, annoncés « hors boîte » au § 4, n'ont plus besoin de grandir : ce qui dépassait n'était que l'air de la boîte de tour, qui n'est plus collé.
- **Styles où la tour est dessinée dans la caserne** (acacia, jungle, La Comté, guerres spatiales, Cité perdue ; leur `barrackstowerN` ne fait qu'un bloc, la hutte) et **colonial** (les « tours » y sont les pavillons d'angle du bâtiment, le plan de tour n'est qu'une tourelle de toit) : MineColonies n'y dessine les tours qu'au fil des niveaux, et basses au début. Duncan veut les 4 tours dès le niveau 1 partout (2026-12-02) : `merge_barracks.py` (`DRAWN_TOWERS`, `graft_drawn_towers`) **greffe les tours manquantes** en recopiant des colonnes entières (pilotis, fondations, toit) d'une tour déjà dessinée :
  - acacia, jungle, La Comté, guerres spatiales : la tour d'un emplacement de référence, tournée vers chaque emplacement où elle manque. Sous `first_form` (acacia 3, jungle 2, La Comté 3, guerres spatiales 2), les 4 emplacements prennent la tour de référence de ce niveau-là, parce que les tours de niveau 1 de MineColonies n'y dépassent le mur que d'un bloc ou deux ; au-dessus, seuls les emplacements encore vides la prennent, à la forme du niveau. La montée de niveau garde donc la même tour ou l'agrandit, jamais l'inverse.
  - Cité perdue et colonial : pas de rotation, chaque emplacement reprend sur place sa propre tour du niveau 2 au niveau 1 (Cité perdue : deux blocs-tours de deux emplacements, le second n'apparaissait qu'au niveau 2 ; colonial : le niveau 1 n'avait que la moitié arrière du bâtiment, les deux pavillons d'angle avant se dressent désormais seuls sur leurs piliers).
  - Les feuilles ne sont ni copiées ni creusées (un arbre voisin d'une tour de La Comté flottait en morceaux). Jungle : la boîte prend un bloc de haut (32×22×32), une tour étant greffée un bloc plus haut que sa référence.
  - Vérifié par `CaserneTest.fourTowersStandFromLevelOne` (qui a trouvé colonial) et sur les rendus des 5 niveaux de chaque style greffé.
- **Tours en l'air et murs mangés** (playtest 2026-12-30, corrigé) : au niveau 1 à 3, le Pagoda (japonais médiéval) et l'Athènes antique n'ont pas encore dessiné les ailes qui portent les tours du niveau 5 : `RAISED` prolonge le corps du bâtiment sous la tour jusqu'au sol (Pagoda), `DRAWN_TOWERS` greffe l'aile du niveau 3 (Athènes) ou la tour d'angle (Inca). Et la « substitution solide » d'un plan de tour (« le mur est ici ») ne remplace plus un vrai mur de la caserne. `ROOMS` : le contenu d'une tour qui percerait un toit bas n'est pas posé.
- **Cavernes** : trois variantes dans des sous-dossiers (`alternative`, `default`, `megahall`), toutes converties ; `alternative` et `megahall` n'ont aucune hutte de tour (rien à coller).
- **Morceaux qui flottent** : `python -I -X utf8 mod/tools/check_flottants.py --casernes` (sans option : tous les plans que le catalogue propose, une vingtaine de secondes). Un écart voulu par le style se note dans `VOULUS`, avec sa raison. Planches avec le terrain à sa vraie hauteur, à côté du plan du jar : `mod/tools/planches_plans.py`. Même calcul en JUnit : `CaserneTest.nothingFloats`.
- `check_blueprints.py` : on ne compte que les problèmes **absents** des plans MineColonies d'origine (caserne et tours, recalées). Il en reste 9, tous au niveau 5 des 4 médiévaux (2 ou 3 chacun) : des escaliers de créneau d'une tour lus comme « toit à l'envers ». Vu bloc par bloc : ce sont les créneaux de la tour posés contre la dernière tuile du toit de la caserne, la vérification prend leur voisinage pour un pan de toit. **Pas corrigé** (rien à corriger dans le plan) ; à regarder en jeu. Gros plans pour trancher (3 vues par cas, en coupe) : `screenshots/caserne/toits-a-l-envers/`. La tuile creusée par la tour (sapin niveau 5) est corrigée. Les tours greffées recopient aussi les défauts de leur modèle (24 tuiles « rien dessous » de la tour jungle de niveau 3, déjà chez MineColonies), et 3 escaliers de déco enterrés sous le sol en guerres spatiales niveaux 1 et 2 sont signalés à tort (invisibles).
- Rendus isométriques (pas des captures en jeu) : `mod/tools/render_caserne.py <style> [alt]` ou `<ligne de index.txt>`, une planche par variante dans `screenshots/caserne/` (magenta = texture moddée absente du rendu, pas du jeu ; la substitution sous le sol n'est pas dessinée, d'où des casernes qui semblent flotter, ex. Cité perdue).
- **Aucun style exclu** : les 23 styles (30 variantes) ont leur caserne unique.

### Tests
- JUnit `garrison/CaserneTest` : places et rayon par niveau, fichiers surchargés (dont une caverne en sous-dossier), **toutes les casernes du jar MineColonies ont leur plan fusionné** (liste du jar = `index.txt`), et pour chaque variante : les 5 fichiers présents, une seule hutte de caserne à l'ancre, aucune hutte de tour, même taille aux 5 niveaux ; et à chaque niveau, près de chaque emplacement de tour du niveau 5, une colonne d'au moins 4 blocs au-dessus du sol, sans qu'une tour rapetisse d'un niveau à l'autre (`fourTowersStandFromLevelOne` : vérifie qu'une tour est là, pas son aspect).
- GameTests `dev/gametest/CaserneTests` : l'entrée de registre fabrique bien une `BuildingCaserne` (bâtiment de garde, une réserve légionnaire et une archère) ; **niveau 1 → 8 places, niveau 2 → 16, niveau 5 → 40** ; Structurize lit bien le plan fusionné (plan, liste du dossier, octets) en sapin, en nordique (boîte agrandie) et en caverne (sous-dossier).
- **Pas testé** : achat d'un garde logé dans la caserne, départ en assaut et retour des survivants (il faut une vraie colonie : scénario ou partie), rechargement d'une ancienne caserne sauvegardée (la sauvegarde complète passe par le système de requêtes d'une colonie), capture UiShot de la fenêtre (exige le client). **Le comportement de 8 à 40 gardes autour d'une seule hutte n'a jamais été observé.**
- Non fait : archères sur les tours (postes tagués, § 3, étape 8).

### Mondes existants
Pas de rattrapage (alpha). Dans un monde qui a déjà une caserne : elle devient une `BuildingCaserne`, mais ses anciennes tours restent des bâtiments à part, visibles dans les listes, avec leurs gardes. Améliorer une de ces vieilles tours peut planter (`BuildingBarracksTower` suppose une `BuildingBarracks`). Recommandation : repartir de mondes neufs ; aucun monde de test partagé ne contient de caserne (§ 7).
