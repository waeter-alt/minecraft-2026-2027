# Conception : fermes, le champ fait partie du plan de la ferme

Chantier `fermes-champ`, branche `feature/fermes-champ`. La référence est la fiche de cadrage `.claude/oneshot/fermes-champ/fiche.md`, qui n'est pas versionnée. Ce document explique comment on la remplit, critère par critère. Il a été écrit le 2026-12-07 après une exploration en lecture seule du code et du jar `mod/libs/minecolonies-1.1.1041-1.21.1.jar`.

---

## 0. En bref

Le chantier se découpe en quatre lots de code et un lot de preuves.

| Lot | Contenu | Fichiers principaux |
|---|---|---|
| A. Retrait des champs | plus de champs à épouvantail : catalogue, pose, semis, bonus, paquets, écrans | `Farms`, `BuildingUnlocks`, `CatalogueIndex`, `SurvivalHandlerMixin`, `CropChoiceScreen`, `HutNav`, mixins, réseau |
| B. Générateur de fermes | `mod/tools/merge_farms.py` réécrit les 5 niveaux de chaque ferme du jar en y ajoutant un champ étiqueté | nouveau script, `mod/src/main/resources/interregne_fermes/` |
| C. Servir les fermes | `StructurePacksMixin` lit nos fermes à la place de celles du jar, comme pour la caserne | `StructurePacksMixin`, nouvelle classe `BlueprintOverrides`, `Caserne`, nouvelle classe `FarmPlans` |
| D. Planter et protéger | le champ est planté mûr après chaque construction, amélioration ou réparation, puis protégé | nouvelle classe `production/FarmFields`, `Farms`, `HutProduction`, `InstantBuilder` |
| E. Preuves | JUnit, GameTests, contrôle des blueprints, rendus et captures | `FarmBlueprintTest`, `FarmsTest`, `FarmFieldTests`, `render_fermes.py` |

Principe clé : **le champ est décrit dans le blueprint par des étiquettes de position** (`interregne_champ`), posées sur chaque case de terre. Le code n'a pas à deviner où se trouve le champ. Il lit ces positions dans le bloc de la hutte, déjà converties en coordonnées du monde, rotation et miroir compris, par `IBlueprintDataProviderBE.getWorldTagNamePosMap()` de Structurize. MineColonies utilise le même mécanisme pour `groundlevel`, `sit` et `work`, donc ça marche sur une hutte tournée.

---

## 1. Ce que l'exploration a montré (faits qui orientent la conception)

1. **Les fermes du jar** (`blueprints/minecolonies/<style>/agriculture/horticulture/`) : 19 styles et 24 variantes, soit 120 fichiers. Chaque variante a **la même taille et le même décalage d'ancre sur ses 5 niveaux**, comme on le voulait déjà.
   - Les variantes `altfarmer` sont dans les quatre `medieval*`.
   - **Caledonia nomme sa variante `alfarmer`, sans « t »**. Le motif de fichier doit donc accepter `(alt|al)?farmer[1-5]`.
   - Cavern a deux sous-dossiers, `default/farmer` et `megahall/farmer`. C'est le même cas que la caserne Cavern, déjà gérée par `index.txt`.
   - `chickenfarmer` (ancientathens, colonial) n'est pas une ferme. Le motif ancré sur le nom de fichier l'exclut.
2. **Épouvantails dans les fermes** (`minecolonies:blockhutfield`) :

   | Ferme | Épouvantails |
   |---|---|
   | caledonia `alfarmer` | 2 à 5 selon le niveau |
   | cavern (les deux variantes) | 2 |
   | incan | 1 à 3 |
   | lostcity | 2 |
   | `medieval*/farmer1` | 1, au niveau 1 seulement |
   | truedwarven | 2 à 10 |

   Cela recoupe la fiche. Ces fermes ont souvent déjà des parcelles de terre autour de leurs épouvantails, et cavern `default/farmer1` contient même 94 blocs de terre labourée.
3. **`StylePacks.EXCLUDED` n'existe pas sur `origin/main`.** C'est une modification non commitée de la copie principale de Duncan. Elle exclut les packs « Cavern », « Stalactite Caves » (truedwarven), « Jungle Treehouse » (jungle), « Dark Oak Treehouse » (darkoak) et « Warped Netherlands » (warped). Restent donc **14 styles proposés** : acacia, birch, caledonia, fortress, incan, lostcity, les quatre medieval, nordic, original, pagoda et spacewars. Cela fait 19 variantes et 95 fichiers. Voir la question Q1.
4. **Les plans de champ de ferme du catalogue ne sont pas ancrés sur l'épouvantail.** Leur ancre est un bloc quelconque (`decorationcontroller`, `dirt`, `cobblestone`, `water`, substitution…), et l'épouvantail est *à l'intérieur*. Filtrer sur `anchorId` ne suffit donc pas : le critère fiable est « **le plan contient au moins un `blockhutfield`** ». D'autres plans hors des dossiers `fields` en contiennent aussi (cavern `connectors/quadfieldinsert`, `player_spaces/workshopfields`), et le même critère les attrape. Les champs de Plantation sont ancrés sur `blockhutplantationfield` et ne contiennent jamais d'épouvantail, donc ils ne sont pas touchés.
5. **`FieldsScreen` sert aussi la Plantation** : il porte le titre « Champs » pour le fermier et « Parcelles » pour la Plantation. Le supprimer comme le demande la lettre de la fiche casserait les champs de Plantation, que la fiche garde. **On garde donc `FieldsScreen` et on cache seulement la page du fermier** (`BuildingFarmer.FarmerFieldsModuleView`) dans `HutNav`. On retire aussi la branche `FarmField` de `FieldsScreen`. C'est une correction d'implémentation, pas un choix de gameplay. Elle est signalée en Q4.
6. **Les fermes d'origine échouent déjà à `check_blueprints.py`.** Sur les 120 fichiers du jar, on compte 1339 problèmes, dont 217 toits sans calage, 108 sorties de hutte bloquées vers l'avant, 53 sans parvis et 20 sans baie de porte. Les casernes fusionnées échouent aussi (2334 problèmes). La forme d'origine des bâtiments MineColonies ne respecte pas nos règles (porte au bord, toits calés), et la corriger, ce serait refaire le bâtiment, ce que la fiche réserve à Duncan. La preuve du critère 2 se fait donc en **« aucun problème ajouté par rapport au plan d'origine, et zéro problème dans la zone ajoutée »** (voir §6 et Q2).
7. **Les étiquettes de position** se trouvent dans l'entité de la hutte du blueprint, sous `blueprintDataProvider.posTagMap`. C'est une liste de `{tagPos:{x,y,z} relatif à la hutte, tagNameList:[{tagName}]}`. Les cinq coins de la boîte sont dans `corner1` et `corner2`, eux aussi relatifs à la hutte. `InstantBuilder.syncBlueprintData` recopie déjà ces données dans le bloc posé.
8. **Une réparation ne repasse pas par `HutProduction.afterConstruction`** (`InstantBuilder.complete` exclut `WorkOrderType.REPAIR`). Or une réparation repose le plan, donc de l'air sur les cases des plantes : **sans correctif, un champ réparé reste nu.** Il faut replanter aussi après une réparation, notamment après une guerre.
9. **Les cultures** : `Farms.Crop.ripe()` et `Farms.Crop.farmland()` existent déjà, en privé. `farmland()` choisit `getPreferredFarmland()` pour les cultures MineColonies : `floodedFarmland` pour le riz, `farmland` de MineColonies pour les autres, et la `farmland` vanilla pour blé, carotte, patate et betterave. `MinecoloniesCropBlockMixin` (survie hors biome) reste nécessaire.
10. **Les outils de capture** : les rendus isométriques (`render_relais.py`, `render_caserne.py`) remplacent les blocs MineColonies par une texture de substitution, donc **ils ne montrent ni le riz ni le maïs**. Les captures en jeu passent par `PlayDriver` (`say` pour une commande, `look`, `shot`), qui est déjà en place.

---

## 2. Architecture d'ensemble

```
merge_farms.py (hors jeu)                      en jeu
───────────────────────────                    ──────────────────────────────────────────────
jar MineColonies ──► ferme N + champ N  ──►    StructurePacksMixin ──► BlueprintOverrides.override(path)
                      étiquettes                                         ├─ Caserne.override   (barracksN)
                      interregne_champ                                   └─ FarmPlans.override (farmerN, altfarmerN, alfarmerN)
                      ▼
 resources/interregne_fermes/<style>/…/farmerN.blueprint + index.txt
                                                FarmChoice (culture choisie) ─► InstantBuilder.complete
                                                   BUILD / UPGRADE ─► HutProduction.afterConstruction ─► FarmFields.plant
                                                   REPAIR (ferme)  ─────────────────────────────────────► FarmFields.plant
                                                FarmFields : index des cases ◄── onTrample / onBreak (annulés)
```

---

## 3. Lot A : retrait des champs à épouvantail

### A1. Production (`production/Farms.java`)
- `produce` : `amount = yield(level, Config.PRODUCTION_PER_LEVEL.get())`, avec une nouvelle méthode statique pure `yield(int level, int perLevel)` testable en JUnit. On retire `fieldsOf`, `farmsOf`, `cropsGrown`, `allowSeed`, `plantField` et `inSownField`, ainsi que les `onBreak` et `onTrample` actuels (ils partent dans `FarmFields`, voir le lot D). La javadoc de la classe est réécrite : une ferme, une culture, un champ décoratif qui fait partie du plan.
- `Crop.ripe()` et `Crop.farmland()` passent en visibilité paquet (`FarmFields` est dans le même paquet). Ils ne deviennent pas publics.
- `Config.FIELD_BONUS` reste. Son commentaire devient « par parcelle de la Plantation » (seul `Plantations` s'en sert).

### A2. Semis et réseau
Fichiers supprimés :

| Fichier | Rôle |
|---|---|
| `mixin/FarmFieldUpdateSeedMessageMixin.java` | contrôle du semis côté serveur |
| `mixin/client/WindowFieldMixin.java` | fenêtre de semis côté client |
| `network/FarmCropsSyncPayload.java` | paquet des cultures de la colonie |
| `client/ClientFarmCrops.java` | cache client de ce paquet |

Retraits dans les fichiers qui restent :
- les deux entrées correspondantes de `interregne.mixins.json` ;
- les deux cibles correspondantes dans les listes de `InterregneMod` (lignes 59 et 109 : `FarmFieldUpdateSeedMessage` et `WindowField`) ;
- l'enregistrement dans `colony/ColonyNetwork.java` et l'envoi dans `region/CrateStockSync.java` (ligne 51).
- `CropChoiceScreen` perd `openForField`, la section « cultures de tes fermes » et le texte « Le champ renforce… ». Il ne reste que `openForFarm`.
- `UiScenarios` perd la cible `crops` et garde `crops-ferme`.

### A3. Fiche de la ferme
`HutNav.pages()` ajoute `!(view instanceof BuildingFarmer.FarmerFieldsModuleView)` : la page « Champs » disparaît de la ferme. `ModuleScreens` garde sa branche `FieldsModuleView` pour la Plantation. `FieldsScreen` perd le cas `FarmField` (ligne 119). `ModuleViewWindowMixin` retire `BuildingFarmer.FarmerFieldsModuleView` de sa liste. `docs/outils-de-test.md` remplace l'exemple `only=farmer-fields`, qui n'existe plus, par une autre page, et `docs/refonte-ui.md` est mis à jour (lignes 110 et 168).

### A4. Catalogue et pose
- `BuildingUnlocks` : nouvelle signature `kindOfPlan(folder, anchorId, boolean scarecrow)` et nouveau `PlanKind.FARM_FIELD`, toujours refusé par `planRefusal`. Message : « Les champs de ferme n'existent plus : chaque ferme a désormais son propre champ, qui grandit avec elle. » `refusal(colony, anchor, path, scarecrow)` le transmet.
- `SurvivalHandlerMixin.interregne$townHallUnlocks` calcule `scarecrow` à partir du `Blueprint` : un bloc de la palette est `ModBlocks.blockScarecrow`. Une pose par la baguette ou par le menu de MineColonies est ainsi refusée elle aussi.
- `CatalogueIndex` : dans la boucle des plans sans hutte, `continue` si le plan contient un épouvantail, avec le même test sur la palette. Le test passe par un utilitaire partagé `BuildingUnlocks.hasScarecrow(Blueprint)`, ou un équivalent côté commun. On retire aussi le texte « Champ décoratif : jamais récolté… » de `aboutDeco`.
- `BuildingUnlocksTest` : les cas `FIELD` sont mis à jour (un plan avec épouvantail donne `FARM_FIELD`, qui est refusé), et les cas Plantation restent `FIELD`, jamais refusés.

### A5. Les épouvantails qui restent (vieux mondes, objet en main)
Dans `FarmFields`, deux abonnés :
- `BlockEvent.EntityPlaceEvent` annule la pose de `blockScarecrow` par un joueur, avec le message ci-dessus ;
- `PlayerInteractEvent.RightClickBlock` sur un épouvantail annule l'ouverture de la fenêtre de MineColonies et affiche le même message.

Un champ déjà posé dans un vieux monde reste donc inerte et ne fait pas planter le jeu. Le fermier ne le travaille pas (`EntityAIWorkFarmerMixin` reste), et il ne compte plus dans la production. Ses plantes ne sont plus protégées. Le rapport le dira. Voir Q3 : bloquer la pose de l'épouvantail touche-t-il au gameplay ?

---

## 4. Lot B : générateur `mod/tools/merge_farms.py`

On le construit sur le modèle de `merge_barracks.py`, dont on importe les fonctions (`jar`, `load`, `decode`, `encode`, `offset`, `rotate_xz`, la lecture de `groundlevel`), comme `render_caserne.py` importe `render_relais.py`. On n'extrait pas de bibliothèque commune : ce serait un refactor hors sujet.

### B1. Entrées et sorties
- Entrée : toutes les variantes `(alt|al)?farmer` du jar, ou seulement les styles passés en argument. Une table `EXCLUDED` reprend les cinq dossiers exclus par le catalogue (voir Q1).
- Sortie :
  - `mod/src/main/resources/interregne_fermes/<chemin dans le pack><prefixe>farmer<N>.blueprint` ;
  - `index.txt`, une variante par ligne sans le niveau, par exemple `medievaloak/agriculture/horticulture/altfarmer` ou `cavern/agriculture/horticulture/megahall/farmer` ;
  - `fields.json` (cases étiquetées par niveau, relatives à la hutte), lu seulement par les tests et les rendus.
- Le script est idempotent, comme `merge_barracks.py`.

### B2. Algorithme, par variante
1. Charger les 5 niveaux, puis vérifier qu'ils ont la même taille, le même décalage et le même `facing` de hutte. Sinon le script s'arrête et le signale.
2. **Niveau du sol** `yg` : l'étiquette `groundlevel` de la hutte, sinon le bas du plan, comme le fait `merge_barracks.py`. Attention, l'étiquette de `lostcity/farmer5` est aberrante (1588, -1, -1949) : on l'ignore si elle sort de la boîte.
3. **Côté du champ** : par défaut l'**arrière**, à l'opposé du `facing` de la hutte, qui est le côté de l'entrée chez MineColonies. On ne touche jamais l'avant, donc la porte ne bouge pas. La table `SIDE = {variante: 'back'|'left'|'right'}` permet de choisir un autre côté pour un style qu'on aura vu de dessus (`render_plans.py`).
4. **Forme du champ** : un rectangle collé au bord de la boîte d'origine, côté choisi.
   - Largeur `W` = largeur de la boîte de ce côté moins 2 (une marge de chaque côté), bornée entre 5 et 15.
   - Profondeur en rangées de culture : **3, 4, 5, 6 et 7 aux niveaux 1 à 5**. Le champ grandit en s'éloignant du bâtiment, et sa surface va d'environ 15 à environ 105 cases.
   - Une bordure d'un bloc fait le tour du rectangle du niveau 5 : c'est le bûchage (log) le plus fréquent du plan d'origine, couché dans l'axe du bord, ou `oak_log` par défaut.
5. **Cases d'un niveau N**, au niveau du sol `yg` :
   - les rangées du champ N sont en `minecraft:farmland[moisture=7]`, avec de l'air au-dessus. On les étiquette `interregne_champ` dans la hutte ;
   - les rangées des niveaux supérieurs, pas encore cultivées, sont en `minecraft:coarse_dirt` (une jachère). Le niveau 1 montre ainsi déjà la place du champ du niveau 5, sans trou ;
   - sous la terre labourée, une couche de `minecraft:dirt`, puis `structurize:blocksubstitution` jusqu'au bas de la boîte ;
   - au-dessus de `yg+1`, de l'air jusqu'au haut de la boîte, ce qui dégage arbres et talus, comme le fait `pad_blueprints.py`.
6. **Agrandissement de la boîte** (même règle que `merge_barracks.py` et `pad_blueprints.py`) : la nouvelle boîte est l'union de la boîte d'origine et de la bordure du niveau 5. Elle est la même pour les 5 niveaux. Les cases ajoutées hors du champ sont en substitution sous `yg` et en air au-dessus. On met à jour `primary_offset`, `corner1` et `corner2` de l'entité de la hutte, ainsi que les positions des entités et des entités-blocs.
7. **Retrait des épouvantails** : chaque `minecolonies:blockhutfield` devient le bloc qui l'entoure le plus souvent dans la même couche (ses 4 voisins), ou de l'air au-dessus de `yg`. Son entité-bloc est supprimée. Pour les styles qui ont déjà des parcelles autour de leurs épouvantails (caledonia `alfarmer`, incan, lostcity, truedwarven, `medieval*/farmer1`), une table `REUSE` permet d'étiqueter aussi ces parcelles comme champ, à la place d'un champ ajouté ou en plus de lui. Le choix se fait après l'avoir vu de dessus. Par défaut, on ajoute le champ et les parcelles restent du décor.
8. **Garde-fous avant d'écrire** (le script ne laisse aucun fichier à moitié écrit) :
   - aucune case du champ (bordure comprise) ne tombe dans la boîte d'origine, donc pas de chevauchement avec le bâtiment ;
   - chaque case étiquetée est une terre labourée avec de l'air au-dessus et de la terre en dessous ;
   - le nombre de cases étiquetées augmente strictement d'un niveau au suivant ;
   - il ne reste aucun `blockhutfield` ;
   - `check_blueprints.check()` ne trouve **aucun problème nouveau** par rapport au même fichier d'origine. On compare après avoir ramené les coordonnées dans le repère de la hutte, puisque l'agrandissement décale l'origine de la boîte. Pour cela, `check_blueprints.py` reçoit une fonction `problems_relative(root)`, qui renvoie des coordonnées relatives à la hutte, et une option `--baseline-jar`.

### B3. Pourquoi des étiquettes plutôt qu'un fichier de positions lu par le code
Les étiquettes voyagent avec le blueprint, et Structurize les tourne et les reflète avec la hutte. Le code n'a donc ni rotation à refaire (contrairement à `DepotDecor.place`) ni fichier à garder en phase. Pour 105 étiquettes au plus par hutte, le coût est négligeable.

---

## 5. Lot C : servir nos fermes à la place de celles du jar

- Nouvelle classe `colony/FarmPlans`, qui reprend la structure de `Caserne` :
  - `VARIANTS` lit `/interregne_fermes/index.txt` ;
  - `override(Path)` reconnaît `^(alt|al)?farmer[1-5]\.blueprint$` et renvoie `/interregne_fermes/<variante><N>.blueprint` ;
  - `served(Path)` répond si la ressource existe.
- Nouvelle classe `colony/BlueprintOverrides.override(Path)` : elle essaie `Caserne.override`, puis `FarmPlans.override`. `StructurePacksMixin` l'appelle à la place de `Caserne.override`, aux trois mêmes endroits : un blueprint, ses octets envoyés aux clients, et la liste d'un dossier pour le catalogue. Le message d'avertissement devient générique.
- Rien d'autre à faire pour l'aperçu, le fantôme du niveau 5 des voisins (`farmer5`, lu par le même chemin) et le catalogue (la liste du dossier passe par le même `readAllBytes`).
- On n'a pas besoin de cacher les fermes non converties : avec Q1 réglée, toutes celles qui sont proposées le sont.

---

## 6. Lot D : planter et protéger (`production/FarmFields.java`, nouveau)

### D1. Planter
- `cells(ServerLevel, BlockPos hut)` renvoie l'ensemble `getWorldTagNamePosMap().get("interregne_champ")` lu dans le bloc de la hutte (`IBlueprintDataProviderBE`). L'ensemble est vide si la hutte n'a pas d'étiquette, par exemple une ferme d'un vieux monde.
- `plant(ServerLevel, BlockPos hut, Crop)` traite chaque case :
  - si le dessus n'est ni de l'air ni une culture, on ne touche à rien (un joueur y a posé quelque chose) ;
  - sinon on efface d'abord la plante, avec `UPDATE_CLIENTS` sans voisinage : l'ancienne plante tomberait sur la nouvelle terre ;
  - puis on pose `crop.farmland()` dessous et `crop.ripe()` dessus.

  Le riz va donc sur `floodedFarmland`, les cultures MineColonies sur leur `farmland`, les autres sur la `farmland` vanilla. Toutes sont posées mûres (dernier `age`). L'ensemble des cases est enregistré dans l'index (D2). Ce code reprend `plantField`, qui marchait déjà pour les 19 cultures.
- Appels :
  - `HutProduction.afterConstruction` : `else if (id.equals(Huts.FARMER)) FarmFields.plant(level, building.getPosition(), Farms.cropOf(server, building))` ;
  - `InstantBuilder.complete` : pour une réparation d'une ferme (`REPAIR`), le même appel, dans le même `try` (fait n°8).

  Le changement de culture est couvert de lui-même. `FarmChoice.onChoice` enregistre la nouvelle culture avant `proceed`. La pose du niveau suivant remet de l'air sur toutes les cases, puis `plant` pose la nouvelle culture sur le nouveau sol, et l'ancienne n'existe plus.

### D2. Protéger
- L'index vit en mémoire seulement : `Map<ResourceKey<Level>, Map<BlockPos hut, Set<BlockPos>>>`. Il est rempli par `plant` et, à la demande, quand un évènement tombe dans une colonie dont les fermes ne sont pas encore indexées. Dans ce cas, on lit `cells()` de chaque ferme. Ça arrive après un redémarrage, sans rien enregistrer.
- Une entrée dont la hutte n'est plus une ferme (démolie) est retirée quand on la croise. L'index est vidé à `ServerStoppedEvent`.
- `protects(Level, pos)` : vrai si `pos` ou `pos.below()` est une case du champ.
- `onTrample(FarmlandTrampleEvent)` est annulé si la case est protégée. C'est le cas de toute entité, y compris les citoyens et les animaux.
- `onBreak(BreakEvent)` est annulé si la case est protégée, sauf en créatif (même règle qu'aujourd'hui).
- Le fermier ne touche pas au champ : `EntityAIWorkFarmerMixin` annule déjà `prepareForFarming`. Notre champ n'est pas une extension `FarmField`, donc l'IA de MineColonies ne le connaît même pas. On corrige seulement la javadoc.

---

## 7. Lot E : tests et preuves

### E1. JUnit
- `FarmsTest` : `Farms.yield(level, perLevel) == level * perLevel` pour les niveaux 1 à 5, avec `perLevel` à 1 et à 3. Le test ne passe par aucune colonie : c'est ce que `produce` appelle, et il n'y a plus de terme de champ.
- `FarmBlueprintTest` lit `interregne_fermes/index.txt` et, pour chaque variante, ses 5 fichiers. Il les lit à la manière de `BlueprintGroundTest`, par la palette, sans `Blueprint`, puisque Create n'est pas chargé. Il vérifie, comme la procédure le demande pour une hutte :
  - une seule hutte de fermier à l'ancre ;
  - la même taille et le même décalage aux 5 niveaux ;
  - aucun `blockhutfield` ;
  - des cases `interregne_champ` en nombre strictement croissant, chacune en terre labourée avec de l'air au-dessus et un bloc plein dessous ;
  - aucune case de champ dans la boîte d'origine, lue dans le jar sur le classpath de test ;
  - pas d'air sous `yg` dans la zone ajoutée.

  Pour le sol et l'entrée, on applique `BlueprintGroundTest` et `BlueprintEntranceTest` aux nouvelles fermes **en mode « pas de régression »** : la baie de porte trouvée est la même que dans le plan du jar, à la même place à tous les niveaux si elle l'était déjà, et il n'y a pas d'air sous le sol en dehors de ce que le plan d'origine avait déjà (voir Q2).
- `BuildingUnlocksTest` est mis à jour (A4).

### E2. GameTests (`dev/gametest/FarmFieldTests`, nouveau, `batch = "farmField"`)
Le serveur de GameTests n'a pas de colonie, donc on pose les plans avec `StructurePlacer` et `CreativeStructureHandler`, comme `BlueprintGroundTests`, puis on appelle `FarmFields.plant` sur la hutte posée.
1. `servedFarmsHaveAField` : pour chaque style proposé, `StructurePacks.getBlueprint(pack, ".../farmerN.blueprint")` renvoie notre plan (au moins une case `interregne_champ`, aucun épouvantail), et `getBlueprintData` renvoie les octets de notre fichier. On le vérifie au moins pour Medieval Oak, Caledonia `alfarmer` (le nom sans « t ») et un style dont la boîte a grandi.
2. `fieldIsPlantedAndFollowsTheCrop` : on pose Medieval Oak `farmer1` **tourné de 90°**, on plante le blé, puis on vérifie que chaque case porte du blé `age=7` sur de la `farmland`. On pose ensuite `farmer2` au même endroit et on plante le riz : chaque case porte un riz mûr sur `floodedFarmland`, il ne reste plus un seul blé, et il y a plus de cases qu'au niveau 1. On recommence avec `farmer3` et le maïs. Pour finir, quelques centaines de `randomTick` forcés sur les cases ne doivent rien changer, ni sol redevenu terre ni plante cassée (risque R3).
3. `fieldResistsTramplingAndBreaking` : un zombie tombe de 3 blocs sur une case (`fallOn`), et un joueur fictif en survie la casse (`gameMode.destroyBlock`). La terre et la plante restent. Un joueur fictif en créatif, lui, peut casser.
4. `noScarecrowPlans` : `BuildingUnlocks.refusal` refuse un plan de champ de ferme (par exemple `original/infrastructure/fields/basicfield`) et ne refuse pas un champ de Plantation.

Ce n'est pas couvert par les GameTests : le passage par `FarmChoice`, `InstantBuilder` et `afterConstruction` avec un vrai bâtiment de colonie (un stand-in ne suffit pas). Cette jonction est couverte par un scénario en jeu (E3) et par la relecture.

### E3. Ça se voit (critère 4)
- **Rendus isométriques** avec `mod/tools/render_fermes.py`, qui reprend `render_caserne.py` et lit `interregne_fermes/index.txt` : chaque variante proposée aux niveaux 1 et 5, et 3 variantes aux 5 niveaux. Les 3 variantes proposées sont Medieval Oak `farmer`, Caledonia `alfarmer` (une grande ferme qui avait des épouvantails) et Nordic (boîte profonde). Le rendu pose une plante de substitution sur les cases étiquetées pour montrer l'emprise. Les images vont dans `screenshots/fermes/` et le rendu en masse passe par `heavy.sh`.
- **Captures en jeu** pour les 3 mêmes variantes, avec trois cultures dont le riz et le maïs (proposition : blé, riz, maïs). On ajoute une commande de dev `/playtest ferme <pack> <variante> <niveau> <culture>` dans `PlaytestBot`. Elle pose le plan avec `InstantBuilder`, ou à défaut avec `StructurePlacer`, puis appelle `FarmFields.plant`. On la pilote ensuite avec `PlayDriver` (`say`, `look`, `shot`) : vue de près, de dos, et en coupe. La coupe se fait avec une seconde pose décalée et rognée, ou une vue rasante au bord du champ, faute d'outil de coupe en jeu. C'est le client du worktree, avec `.claude/testing.flag` levé.
- Ce qu'on regarde sur chaque image, et que le rapport liste image par image : aucun bloc en l'air, aucun trou, aucune plante sur un sol qui ne lui convient pas, aucun chevauchement entre le champ et le bâtiment, la porte au même endroit.

---

## 8. Risques

| # | Risque | Parade |
|---|---|---|
| R1 | Les étiquettes ne suivent pas la rotation ou le miroir comme prévu. | Le GameTest 2 pose tourné de 90°. En cas d'échec, on retombe sur un `fields.json` tourné à la main (méthode de `DepotDecor`). |
| R2 | La forme d'origine des fermes échoue à `check_blueprints` et aux tests d'entrée et de sol (fait n°6). | La preuve passe en « pas de régression » (Q2). Corriger les bâtiments eux-mêmes est hors mandat. |
| R3 | La terre de MineColonies ou la `floodedFarmland` sèche ou redevient de la terre sans eau, et la plante saute. | La terre vanilla avec une culture dessus ne sèche pas. Le GameTest 2 force des `randomTick`. En cas d'échec, une rangée d'eau sous la bordure, ou la `moisture` maximale reposée à chaque cycle de production. |
| R4 | Un champ à l'arrière tombe sur un talus, dans le vide (darkoak et jungle sur pilotis, `yg` haut) ou sur un style sans terrain sensé (spacewars). | Ces styles sont presque tous exclus (Q1). Pour les autres : le choix `SIDE` par variante après la vue de dessus, et la question Q5 pour un style qui ne s'y prête pas (décision réservée). |
| R5 | La boîte grandit : sur un vieux monde, une ferme améliorée vers notre plan peut mordre sur un voisin posé juste derrière. | Hors périmètre (migration), mais le rapport le dit. Dans un monde neuf, l'aperçu du niveau 1 montre déjà la boîte du niveau 5. |
| R6 | Une réparation ou une guerre laisse le champ nu. | Replantation après `REPAIR` (D1). À vérifier en jeu après `/guerre` si le temps le permet. |
| R7 | Le paquet de l'entité de hutte grossit avec les étiquettes (au plus environ 110). | C'est négligeable : une liste de positions envoyée une fois. |
| R8 | La copie principale de Duncan contient des changements non commités (`StylePacks.EXCLUDED`). | On ne la touche pas. Le chantier réplique la liste dans le script (Q1). |
| R9 | L'explosion, le piston ou le seau d'eau ne sont pas couverts par la protection. | C'est hors fiche (piétinement et casse seulement). Le rapport le note. |

---

## 9. Preuve de chaque critère de « fini »

| Critère | Preuve |
|---|---|
| 1. Les champs de ferme ont disparu | `./gradlew build` vert. `FarmsTest` (production sans bonus). `BuildingUnlocksTest` et le GameTest 4 (plan refusé, Plantation acceptée). Un grep de `allowSeed`, `plantField`, `cropsGrown`, `openForField`, `WindowFieldMixin`, `FarmFieldUpdateSeedMessageMixin`, `FarmCropsSync`, `ClientFarmCrops`, `FarmField` (hors Plantation), `inSownField` et `"crops"` dans UiScenarios qui ne doit rien trouver. UiShot `screen=building:farmer` sans page « Champs », et `building:plantation` avec sa page « Parcelles ». |
| 2. Les 5 niveaux de chaque style sont réécrits | `merge_farms.py` sans erreur sur les 14 styles proposés (19 variantes, 95 fichiers). Ses garde-fous, dont « pas de problème nouveau » face à `check_blueprints`. `check_blueprints.py --baseline-jar` à OK sur `interregne_fermes`. `FarmBlueprintTest` vert. `BlueprintGroundTest` et `BlueprintEntranceTest` en mode « pas de régression » verts. Les rendus montrent la porte au même endroit. |
| 3. Le champ est planté et protégé | GameTests 2 et 3 verts dans `run/gametest.log`. Relecture de la jonction `afterConstruction` et `REPAIR`. Scénario en jeu E3 (construction, puis amélioration avec changement de culture). |
| 4. Ça se voit, et c'est propre | `screenshots/fermes/` : rendus aux niveaux 1 et 5 de chaque variante, et aux 5 niveaux de 3 variantes. Captures en jeu de près, de dos et en coupe, avec blé, riz et maïs. Une liste de contrôle image par image dans le rapport. |
| 5. Build, JUnit, GameTests et `checkEnv` verts | `./gradlew build`, `test`, `runGameTestServer` et `checkEnv` via `heavy.sh`, sans `PROBLÈME`. |

« Fini » ne voudra pas dire « testé en jeu par un humain » : le rapport le dira.

---

## 10. Ordre de réalisation (vagues)

1. **Vague 1, sans tâche lourde** : `merge_farms.py`, ses garde-fous, `check_blueprints --baseline-jar`, la génération des 95 fichiers, puis la vue de dessus (`render_plans.py`) pour régler `SIDE` et `REUSE`. On commite le script et les plans.
2. **Vague 2, code** : lots A, C et D, puis `FarmsTest`, `FarmBlueprintTest` et `BuildingUnlocksTest`. Ensuite un build et un JUnit, via `heavy.sh`.
3. **Vague 3** : les GameTests `FarmFieldTests`, et `runGameTestServer`.
4. **Vague 4** : les rendus (`render_fermes.py`), la commande `/playtest ferme` et les captures en jeu avec `PlayDriver`.
5. **Vague 5** : la documentation (`outils-de-test.md`, `refonte-ui.md`, `procedure-nouvelle-hutte.md` si on ajoute une note sur `interregne_fermes`), puis `checkEnv` et le rapport.

---

## 11. Questions pour Duncan (non tranchées ici)

- **Q1. Quels styles traiter ?** La fiche nomme les 19 styles, mais dit aussi d'ignorer ceux de `StylePacks.EXCLUDED`. Cette liste n'existe que dans ta copie non commitée. Elle exclut cavern, truedwarven, jungle, darkoak et warped. Proposition : on traite les 14 styles proposés, et les 5 exclus gardent leur ferme d'origine (épouvantails compris, mais inertes, voir A5). Faut-il aussi traiter les 5 exclus, au cas où cette liste ne serait pas mergée ?
- **Q2. Preuve par « pas de régression ».** Les fermes d'origine de MineColonies échouent déjà à `check_blueprints` (1339 problèmes : toits sans calage, entrée qui ne donne pas sur le bord, etc.). Obtenir un OK absolu demanderait de refaire les bâtiments, ce qui t'est réservé. Proposition : aucun problème nouveau, et zéro problème dans le champ ajouté. D'accord ?
- **Q3.** Bloquer la pose d'un épouvantail et son clic droit (message « Les champs de ferme n'existent plus… »), est-ce bien dans le cadre du retrait des champs, ou est-ce un changement de gameplay à valider ?
- **Q4.** `FieldsScreen` sert aussi les parcelles de la Plantation. On le garde et on cache seulement la page « Champs » de la ferme, au lieu de le supprimer comme le dit la lettre de la fiche. Ça te va ?
- **Q5.** Pour un style où un champ à l'arrière ou sur le côté casse l'allure (bâtiment sur pilotis, ferme futuriste spacewars, cité perdue), et si les parcelles existantes ne suffisent pas : on laisse ce style sans champ, ou on attend ton avis ? Le cas sera listé au rapport, sans être tranché.
- **Q6.** Pour les styles qui ont déjà des parcelles autour de leurs épouvantails (caledonia `alfarmer`, incan, lostcity, `medieval*/farmer1`), faut-il **planter ces parcelles existantes** à la place d'un champ ajouté ? Ce serait plus fidèle au bâtiment, mais le champ ne grandirait pas forcément niveau par niveau.
