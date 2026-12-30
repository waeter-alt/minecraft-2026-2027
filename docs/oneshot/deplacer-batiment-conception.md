# Déplacer un bâtiment (R54) : conception, version 2

> **Les § 2 et 4 sont remplacés** (décision de Duncan du 29/12 : aucun arrêt du serveur) par [deplacer-batiment-sans-arret.md](deplacer-batiment-sans-arret.md). Le reste vaut toujours.

Révisée après deux critiques indépendantes (§ 11 : ce qui a été retenu, corrigé, écarté). Lecture seule faite sur le mod, MineColonies 1.1.1041, Structurize 1.0.793 et Minecraft 1.21.1 / NeoForge 21.1.268 (sources décompilées). Rien n'a encore tourné : ce qui reste à démontrer est marqué **[à prouver]**.

## 0. Choix à confirmer

Aucun critère n'est impossible, aucune méthode publique ne manque dans `routes/`, `walls/`, `tutorial/`, `commerce/`. Choix pris faute de réponse :

1. **Blocs du joueur dans le bâtiment** : ils partent avec lui. Avertissement avant de valider, texte proposé : « Tes blocs à l'intérieur suivront. »
2. **Blocs du joueur sur le nouvel emplacement** : refus, jamais d'écrasement.
3. **Refusés aussi** : bâtiment jamais construit, bâtiment en ruine.
4. **Bâtiments liés** (annexe d'un plan, tours d'une caserne) : l'ensemble se déplace en un bloc.
5. **Terres de la ville** : un déplacement les change, comme une pose. Refus si une route se retrouvait dans les terres gagnées, ou si un bâtiment, un champ, une muraille ou une porte se retrouvait hors de la ville.
6. **Mine** : le puits suit, à la même profondeur ; les galeries repartent de zéro au nouvel endroit, les anciennes restent sous terre.
7. **Carrière** : la fosse déjà creusée suit, à la même profondeur ; l'ancienne est rebouchée.
8. **Accès en mode construction** : une carte « Déplacer » s'ajoute au catalogue, à côté de « Chemin » et « Terraformation » (§ 6.1). La maquette ne montre pas comment on arrive au survol.
9. **Coupure du serveur** : le déplacement est annulé au redémarrage, pas terminé. La fiche admet les deux.
10. **Erreur grave pendant l'opération** (disque plein, exception) : le serveur s'arrête net et redémarre dans l'état d'avant. En solo, le jeu se ferme.

## 1. Principe

MineColonies n'a aucune fonction de déplacement. `pickUp` ne garde que le niveau ; `destroy()` renvoie habitants et demandes et lâche le stock. Ces deux chemins sont interdits ici.

- **On garde le même objet `IBuilding`** et on change ses positions. Modules, réglages, compétences, logements, ouvriers et demandes sont des références ou des jetons vers cet objet.
- **On déplace les vrais blocs**, pas le plan : coffres et contenu exact, retouches du joueur, cadres.
- **On déplace les vraies entités**, sans les recréer quand c'est possible.
- **Tout se passe dans un seul tick serveur.** `RegisteredStructureManager.cleanUpBuildings` détruit un bâtiment dont le bloc de hutte n'est pas à sa position : aucun état intermédiaire ne doit être visible.

Écarté : détruire puis recréer depuis le NBT (perd jetons et références) ; recharger toute la colonie depuis un NBT remappé (casse les références des entités et des vues client).

## 2. Déroulé serveur

**Préparation, sur plusieurs ticks si besoin.** La demande entre dans une file, une seule à la fois pour le serveur. Un ticket garde chargés tous les chunks des deux emprises (marge d'un chunk) et des colonnes de mine ou de carrière. On attend `ServerLevel.areEntitiesLoaded` sur chacun : Minecraft charge les entités après les blocs, et un cadre pas encore chargé resterait en arrière. Au bout de 10 s : « Impossible pour l'instant, réessaie. » Rien n'a changé.

**Exécution, dans un seul tick** (`Deplacement.executer`) :

| # | Étape | Si échec |
|---|---|---|
| 1 | Refus revérifiés sur l'état actuel (§ 5) | message, rien n'a changé |
| 2 | Menus fermés (§ 3.6) | idem |
| 3 | Barrière 1 : tout enregistrer, puis **vérifier sur disque** (§ 4) | message, rien n'a changé |
| 4 | Capture des blocs, entités et NBT ; calcul de tout ce qui sera écrit | idem |
| 5 | Retrait de l'ancien bâtiment sans butin, sol du biome à sa place | arrêt net (§ 4.4) |
| 6 | Sol du nouvel emplacement, pose des blocs et entités | idem |
| 7 | Positions de la colonie, puis données du mod ; tout marqué « à enregistrer » (§ 3.3) | idem |
| 8 | Habitants et joueurs dégagés, IA remises à zéro | idem |
| 9 | Comptage des objets et des entités avant/après, invariants | idem |
| 10 | Copie de secours, puis barrière 2, vérifiée ; copie supprimée | idem, restauration au démarrage |
| 11 | Vues client, poussière, son, bandeau | sans conséquence |

Retirer d'abord l'ancien bâtiment permet aussi de le décaler d'un bloc ou de le tourner sur place.

## 3. Ce qui suit, et comment

### 3.1 Transformation

`Transformation(ancienneAncre, nouvelleAncre, rotation, emprise)` : une position **dans l'emprise** est tournée autour de l'ancre puis translatée ; **hors emprise**, elle est inchangée (étang du pêcheur, zone du bûcheron, points de patrouille, champs). Les directions tournent aussi. Pas de miroir. Elle a un inverse exact.

### 3.2 Blocs et entités

- **Blocs** : capture par `BlueprintUtil.createBlueprint` avec `saveEntities = false` et **`name = null`**, rotation par `Blueprint.setRotationMirrorRelative` (palette, NBT et `tagPosMap` ensemble). `createBlueprint` réécrit les coins de la hutte source : les vraies valeurs (coins, nom, chemin du plan) sont relevées avant et remises dans le NBT capturé.
- **Masque** : le plan du niveau actuel dit ce qui appartient au bâtiment, air intérieur compris. On prend aussi tout bloc de l'emprise qui n'est ni sol ni végétation sauvage (`Terrain.natural` **ou** `Terrain.clearable`). Le reste du terrain ne bouge pas. Plan introuvable : refus.
- **Hutte d'un seul bloc** (boîte postale, réserve) : niveau maximum 0 et aucun plan. Masque = son bloc et son contenu, emprise = sa position. « Niveau maximum 0 » n'est jamais confondu avec « niveau 0, jamais construit ».
- Les blocs accrochés dehors (torche, échelle, panneau) qui ne tiendraient plus sont pris aussi. `structure_void` et le tag `BLUEPRINT_BLACKLIST` sont perdus par Structurize : relevés à part, sinon refus.
- **Retrait** : entité de bloc enlevée **avant** le bloc, écriture `UPDATE_CLIENTS | UPDATE_KNOWN_SHAPE` : `onRemove` n'a rien à lâcher. **[à prouver par comptage]**
- `TileEntityRack` écrit la position de son bâtiment en absolu : à remapper. Doubles coffres, portes et lits vérifiés bloc par bloc après pose.
- **Entités mobiles** (bêtes, objets au sol, montures, visiteurs, habitants, joueurs) : la vraie entité est déplacée, jamais sérialisée. Aucun UUID ne peut donc exister deux fois.
- **Entités fixes** (cadres, tableaux, supports d'armure) : NBT relevé, entité retirée sans butin, recréée tournée avec le même UUID. Nombre et contenu comptés avant et après ; un écart arrête l'opération au lieu d'être seulement journalisé.
- **Blocs de Create dans un plan** (mine à couronnes : roues, presses) : tournés comme les autres, réseau de rotation reconstruit par Create. **[à prouver]**

### 3.3 Colonie MineColonies

| Donnée | Traitement |
|---|---|
| `AbstractSchematicProvider.location` (final, sert au `hashCode`), `rotationMirror`, `lowerCorner`, `higherCorner`, `parentSchematic` | sorti de toute collection indexée, réécrit, remis |
| `RegisteredStructureManager.buildings` (`ImmutableMap`), `leisureSites`, `mysticalSites`, `minChunk`/`maxChunk` | carte reconstruite, listes remappées, bornes recalculées |
| `buildingExtensions` et leur `ExtensionId`, `workingPositions` | clé et valeur refaites si l'extension est dans l'emprise ; `buildingId` toujours refait |
| `containerList`, `tileEntity`, `cachedStandingPosition` | remappés ; entité de bloc rattachée ; cache vidé |
| Lits, fours, stands, ruches, tonneaux, bibliothèques, tapis d'école, places assises, tombes, tours | remappés |
| `EnchanterStationsModule.buildingToGatherFrom`, `Barracks.towers`, `BarracksTower.barracks` | parcours de **tous** les bâtiments : ils citent d'autres huttes |
| Habitants : `bedPos`, `lastPosition`, `nextRespawnPos`, `statusPosition` ; visiteurs : `sittingPosition` | remappés |
| Métiers : `workBuildingPos`, `posToDrainFrom`, étangs ; interactions `PosBasedInteraction.pos` | remappés, puis `AbstractJob.resetAI()` |
| Demandes : `BuildingBasedRequester.location`, `AbstractRequestResolver.location`, `Delivery.start/target`, `StaticLocation.pos` | parcours de tout le magasin d'identités : après rechargement, ce sont des copies séparées. Jetons inchangés |
| `AbstractWorkOrder.location/claimedBy`, `WorkOrderMiner.minerBuilding`, `TravellingManager.target`, `wayPoints`, `freePositions`, `RaidManager.lastBuilding` | remappés |
| `ChunkClaimData.claimingBuildings` | anciennes revendications retirées, nouvelles ajoutées, sans le message de taille de ville |
| Mine et carrière | § 3.5 |
| Journal d'événements | laissé tel quel : historique |

**Remappeur** : réflexion bornée à des racines explicites (bâtiment, modules, demandes, habitants, métiers, extensions). Il traite `BlockPos`, tableaux, collections, clés et valeurs de cartes, tuples et `StaticLocation`. Il ne suit jamais un lien vers `Level`, `IColony` ou une entité. Une liste de champs écrite à la main oublierait en silence le prochain module ; le test § 8.3 attrape un oubli.

**Marquage obligatoire.** `Colony.getColonyTag` rend un NBT gardé en mémoire, refait seulement si `isDirty`, et la barrière 1 vient de le remettre à faux : sans marquage, la barrière 2 écrirait l'ancienne colonie. Après l'étape 7 : `colony.markDirty()`, gestionnaires de bâtiments, d'habitants et d'ordres marqués, `setDirty()` sur chaque `SavedData` du mod touché. L'étape 9 lit `getColonyTag()` et exige la nouvelle position dedans et l'ancienne absente ; une exception avalée par MineColonies est ainsi vue.

Les vues client reçoivent `ColonyViewRemoveBuildingMessage(colony, ancienId)` puis la nouvelle vue.

### 3.4 Données du mod indexées par position

**Règle : tout se transfère, rien ne s'oublie**, sauf un pur affichage. Ces tables ne sont pas toutes enregistrées, donc un contrôle du NBT ne voit pas leur perte.

| Donnée | Traitement |
|---|---|
| `production/FarmFieldsData` | `forget(ancien)`, puis cellules transformées. Pas de `plant()` : les cultures sont déjà déplacées |
| `production/Farms.Data`, `colony/FarmChoice.PENDING_CROP` | culture transférée |
| `production/ServiceHuts` : `COMPOST`, `LEFTOVER`, `CARRIED`, `LAST_COMPOST`, `CARE`, `CURED`, `FED` | clé transférée (stock, soins acquis, bonus de l'école et de la bibliothèque) |
| `production/Workshops` : `HEAT`, `MESH_LIFE`, `MESH_GONE_SINCE` | clé transférée. **Faille sinon** : `supplyMeshes` redonne un tamis neuf dès que `MESH_LIFE` est vide ; prendre le tamis, déplacer, recommencer donnerait des tamis sans fin |
| `mines/MinesData.huts` | entrée entière transférée : réglages, objets en attente, expédition |
| `economy/RegionalTreasury.bank` | `setBank` avec la nouvelle position |
| `region/RegionData.comptoir.pos` | position de la hutte du Dépôt régional, donc transférée. Laissée vide ou fausse, la production repartirait sans rattrapage |
| `garrison/TourelleTirs.ETATS`, `production/ArtisanRecipes.SYNCED` | clé transférée |
| `economy/mine/MineCollect.STARTS`, `region/DepotCollect.STARTS` | partie de collecte en cours : position transférée ; un message client avec l'ancienne position est refusé sans effet |
| `region/MarketSites`, `routes/PosteCommercialBlock` | blocs autonomes, pas des huttes : dans l'emprise, le déplacement est refusé |
| `war/WarRuinsData` | sans objet : bâtiment en ruine refusé |
| `MagicNetwork.CIRCLES` | affichage seul : ancienne clé oubliée |

T2 refait le relevé des cartes statiques et `SavedData` indexées par position ou par texte `ville:position` avant de coder : ce tableau est un minimum.

On ne poste pas `BuildingConstructionModEvent` et on n'appelle pas `HutProduction.afterConstruction` : ils redonneraient XP, étapes de tuto, bêtes ou arbres.

**Dépôt régional** : ses pièces Create (moteurs cachés, courroies, moulin) ne sont pas dans son plan, et les ailes du moulin deviennent une structure mobile, une entité. `DepotDecor.refresh` ne remonte pas le moulin si son palier existe déjà. Donc : nouvelle méthode `DepotDecor.retirer` avant la capture (palier d'abord, pour que Create rende les ailes en blocs, puis toutes les pièces, sans butin), décor hors du masque et du compte des blocs du joueur, `DepotDecor.refresh` au nouvel endroit. **[à prouver aux quatre rotations]**

### 3.5 Mine et carrière

Leur trou est **sous** le bâtiment, hors du plan du niveau. S'il restait en place, le critère 7 tomberait, et le mineur viserait des galeries inaccessibles.

**Carrière** (`simplequarry`, `mediumquarry`) : la fosse est décrite par un second plan (« shaft »), posé à `hutte.below(2)` et creusé par un ouvrier de la **mine**.
- Volume de la fosse = ce plan, jusqu'à la couche atteinte (tout s'il est fini). Il suit comme le bâtiment : creusé au nouvel endroit sans donner d'objets, rebouché à l'ancien (pierre selon la profondeur, sol du biome en surface).
- `isFinished` et l'avancement (`progressPos`, en coordonnées du plan, rangé dans la **mine**) sont inchangés. Ni minerai gratuit, ni travail perdu.
- L'ordre `WorkOrderMiner` en cours est remappé, position et rotation. Il ne compte pas comme « en chantier », sinon une carrière au travail serait toujours refusée.
- Une carrière et sa mine se déplacent séparément.

**Mine** (`miner`) :
- `ladderLocation` et `cobbleLocation` remappés. La colonne du puits est recreusée sous la nouvelle échelle jusqu'au niveau le plus profond déjà atteint, **à la même altitude absolue** (l'altitude fait le minerai), avec échelle et parois ; l'ancienne est rebouchée.
- `MineNode` range ses coordonnées en entiers et son parent en `Vec2i`, que le remappeur ne voit pas : chaque niveau est reconstruit par `new MinerLevel(mine, profondeur, panneau)`, galeries à neuf. Niveau courant et réglages gardés ; ordres de galerie en cours annulés proprement.
- Les anciennes galeries restent des cavités souterraines, sans ouverture en surface.

**Refus propres** : la colonne ou la fosse croiserait un bâtiment, un tunnel de route, un autre puits, des blocs non naturels, ou descendrait sous le monde. L'eau et la lave au contact sont bouchées par des parois.

### 3.6 Menus ouverts

`ContainerRack.stillValid` répond toujours vrai et garde l'inventaire de l'ancienne entité de bloc : un second joueur pourrait reprendre les objets une deuxième fois, et perdrait ce qu'il dépose. Avant la barrière 1, `closeContainer()` chez **tout joueur membre de la ville ou présent sur ses terres** dont le menu n'est pas son propre inventaire. L'objet au curseur lui revient. Rien ne peut se rouvrir dans le même tick.

### 3.7 Sols et personnes

- **Ancien emplacement** : base `DemolitionSite.reboucher` et `InstantBuildHandler.peau`. Hauteur raccordée aux bords, matière du biome, eau contenue. Contrôle : aucune colonne creuse, aucun bloc sans appui laissé par le bâtiment.
- **Nouvel emplacement** : `SolAuto.etudier` et `Terrassier.appliquer`, comme une pose normale, évalués avec l'ancien bâtiment retiré. Les arbres sauvages sont abattus en entier (`ArbresEmprise`).
- **Personnes** : tout habitant, visiteur, bête ou joueur dont la boîte touche l'une des deux emprises. Celui qui était dedans part avec le bâtiment à la même place relative s'il y tient debout ; sinon, sol libre le plus proche hors emprise, relié à l'extérieur. Dormeur réveillé, passager descendu.
- **Point de réapparition** : le lit d'un joueur dans l'emprise suit (`setRespawnPosition`, angle tourné).
- **Joueurs absents** : `DeplacementsData` (`SavedData`) garde la liste numérotée des transformations ; chaque joueur porte le numéro du dernier déplacement vu. À la connexion et au retour d'une autre dimension (arène), on applique ceux qu'il a manqués à sa position et à son lit, puis on le dégage. Un joueur nouveau part du numéro courant.
- **Après une restauration** : un joueur dont le numéro dépasse celui du monde a gardé l'état d'après. C'est le cas de l'hôte en solo, lu dans `level.dat` avant tout événement du mod. La restauration laisse une note avec la transformation annulée ; on applique son inverse, puis on dégage.

## 4. Coupure au milieu

### 4.1 Le problème

La colonie, les données du mod, les chunks, les entités et les joueurs sont dans des fichiers séparés, écrits à des moments différents. De plus, **Minecraft avale les erreurs d'écriture** : `SavedData.save` et `ChunkMap.save` les écrivent au journal, puis marquent la donnée comme enregistrée. Une barrière ne vaut donc que si on relit le disque.

### 4.2 Mécanisme

1. **Barrière 1** : `MinecraftServer.saveEverything(true, true, true)`, puis `IOUtilities.waitUntilIOWorkerComplete()`. Vérifiée (§ 4.3). Le disque contient alors l'état d'avant.
2. Les étapes 4 à 9 ne changent que la mémoire. Tous les chunks utiles sont déjà chargés et rien ne s'enregistre pendant le tick : **le disque reste à l'état d'avant**, sans marqueur.
3. **Copie de secours**, lue sur le disque juste avant la barrière 2, quand on sait ce qui a changé :
   - le NBT des **seuls chunks modifiés** (`isUnsaved`, toutes dimensions), et pour les mêmes le NBT d'entités et de points d'intérêt, plus les chunks où quelqu'un a été dégagé ; un chunk absent est noté absent ;
   - les fichiers `data/*.dat` de la ville et du mod, le `playerdata` des connectés ; un fichier absent est noté absent, pour être supprimé à la restauration.

   Un seul fichier, `<monde>/interregne/deplacement.dat`, avec empreinte : écrit sous un nom temporaire, forcé sur disque, relu, puis renommé d'un coup. **Sa présence est le marqueur.** Il n'y a donc jamais de copie incomplète avec marqueur.
4. **Barrière 2**, même enregistrement, vérifiée. Puis suppression du fichier : c'est l'instant où le déplacement devient définitif.

Lire par chunk plutôt que copier les `.mca` (10 à 14 Mo l'un) règle aussi le cas des gros chunks rangés dans un `.mcc` à part. La lecture se fait par un petit lecteur en lecture seule, car le serveur tient les régions ouvertes ; la restauration écrit par `RegionFile`, qui gère `.mca` et `.mcc`.

**Au démarrage**, sur `ServerAboutToStartEvent`. L'ordre est vérifié dans le code : cet événement précède `loadLevel` en solo comme en serveur dédié.

- fichier présent et sain : chunks et fichiers restaurés, vérifiés, note laissée pour § 3.7, puis fichier supprimé. Une coupure pendant la restauration la fait recommencer ;
- fichier temporaire seul : supprimé ;
- fichier présent mais abîmé (panne de disque) : le serveur ne démarre pas. Le message donne la marche à suivre : remettre la dernière sauvegarde du monde, puis supprimer `interregne/deplacement.dat`. Un fichier vide `interregne/deplacement-ignorer` force le démarrage.

| Coupure | Sur le disque | Au redémarrage |
|---|---|---|
| jusqu'au renommage de la copie | état d'avant, pas de marqueur | ancien emplacement |
| entre le renommage et la barrière 2 | état d'avant, marqueur | restauré à l'identique : ancien emplacement |
| pendant la barrière 2 (chunks écrits, colonie non, ou l'inverse) | mélange, marqueur | restauré : ancien emplacement |
| après suppression du marqueur | état d'après | nouvel emplacement |

### 4.3 Vérifier une barrière

Après chaque barrière, on relit : le NBT de chaque chunk touché (blocs, entités) et de chaque `SavedData` concerné, comparé à ce que la mémoire produit dans le même tick ; la colonie doit porter la bonne position. À la barrière 1, on vérifie les chunks des deux emprises, `data/*.dat` et `playerdata`.

- Barrière 1 en échec : tout est re-marqué à enregistrer, message « La sauvegarde du monde a échoué. Rien n'a bougé. »
- Barrière 2 en échec : une seconde tentative, puis arrêt net ; le marqueur reste.

### 4.4 Arrêt net

Tout est calculé avant la première écriture. Si une exception survient malgré tout à partir de l'étape 5, continuer serait dangereux, et un arrêt **normal** aussi : il enregistrerait le monde à moitié déplacé, et `ServerStopping` ferait sortir les joueurs d'arène en supprimant leur inventaire rangé (`ArenaStash`). On écrit donc la raison au journal et on coupe le processus par `Runtime.halt`, sans événement ni sauvegarde. La barrière 1 datant du même tick, personne ne perd rien. L'arrêt est derrière une interface, remplacée dans les tests.

### 4.5 Durée

Objectif : 250 ms au total. Mesures exigées, par étape, sur SandboxV2 **et** sur « Routes test » (397 Mo), avec l'entrepôt niveau 5 et la carrière moyenne. La barrière 2 est légère, puisque la première vient de tout écrire.

Si le total dépasse 250 ms : pendant la préparation (§ 2), les chunks en attente sont enregistrés par petits lots sur les ticks précédents, ce qui vide presque la barrière 1. Dans tous les cas, la file laisse passer entre deux déplacements dix fois la durée du précédent, 5 s au plus : un joueur seul ne le remarque pas, et personne ne peut geler le serveur en enchaînant. Les durées vont dans le rapport ; au-delà de 500 ms malgré cela, c'est « Pas réussi ».

La lumière est recalculée après le tick : une coupure juste après la barrière 2 peut laisser une ombre fausse, corrigée à la première modification du chunk. Accepté.

## 5. Refus et avertissement

`DeplacementRegles` est appelé à l'ouverture, à la validation et à l'exécution. Le client fait un contrôle d'affichage ; **le serveur décide**.

| Cas | Source | Message proposé |
|---|---|---|
| Hôtel de ville | type | « L'hôtel de ville ne se déplace pas. » (et pas de bouton) |
| Assaut | `WarAssaults.hasAssault` | « Impossible de déplacer pendant un assaut. » |
| Sans droit | permission `MANAGE_HUTS`, liée à la ville du bâtiment | « Tu n'as pas le droit de déplacer ce bâtiment. » |
| En chantier, démolition, amélioration | `ConstructionManager.siteAt`, `InstantBuilder.busy`, ordres de travail **sauf `WorkOrderMiner`** | « Ce bâtiment est en chantier. » |
| Niveau 0 alors que le maximum dépasse 0 | niveau | « Ce bâtiment n'est pas encore construit. » |
| En ruine | `WarRuinsData` | « Répare d'abord ce bâtiment. » |
| Hors de la ville | revendications des chunks | « Hors de ta ville. » |
| Sur un autre bâtiment ou un chantier | emprises au **niveau max**, hors lui-même et ses annexes | texte existant de `PlacementOverlap` |
| Sur une muraille | `WallRegistry.emprise`, `WallTrace.touche` | texte existant |
| Sur une route, talus compris | `RouteRegistry.inBand`, `onRoad`, `roadBlock` | « Une route passe ici. » |
| Route dans l'emprise de départ | idem | « Une route traverse ce bâtiment. » |
| Sur un chemin tracé à la main | non enregistré : `DIRT_PATH` en surface | « Un chemin passe ici. » |
| Sur des blocs du joueur | ni `Terrain.natural` ni `Terrain.clearable` | « Des blocs posés ici seraient détruits. » |
| Route dans les terres gagnées | § 5.1 | « Ta ville s'étendrait sur une route. » |
| Bâtiment, champ, muraille ou porte dans les terres perdues | § 5.1 | « Un champ se retrouverait hors de ta ville. » (et de même pour les autres) |
| Sous-sol de mine ou carrière | § 3.5 | « Le sous-sol est occupé ici. » |
| Sol impossible, cité impériale, caserne | `SolAuto.refus`, `ChunkClaimCiteMixin`, `CaserneRules` | textes existants |
| Même place, même sens | comparaison | pas d'envoi |

`Terrain.natural` ne connaît que le sol : seul, il refuserait un pré fleuri ou une forêt. `clearable` ajoute herbe, fleurs, neige et arbres sauvages, sans prendre les feuilles posées par un joueur.

Un chemin à la main sur sol dur est en gravier, comme le gravier naturel. Le gravier entouré d'un autre sol est traité comme un chemin ; un faux refus vaut mieux qu'un chemin coupé.

### 5.1 Terres d'après (`TerresFutures`)

Chaque bâtiment tient les chunks à 3 autour de lui, 4 aux niveaux 4 et 5. `TerresVeille` passe toutes les 100 ticks et recule, détourne ou ferme une route tombée sur des terres interdites. On calcule donc avant de valider la carte des chunks d'après, avec les mêmes règles que MineColonies (rayon, `maxColonySize`, chunks d'autres villes).

- **Gagnés** : pour chaque route, `TerresRoutes.interdites` avec les terres d'avant puis d'après, à partir de `RouteRegistry.cells`, `plan`, `hooks` et `TerresRoutes.bout`, tous publics. Une cellule nouvellement interdite, ou une bande de route qui touche un chunk gagné sans y être permise (le talus serait retouché) : refus. Mode de la cellule inconnu : traité comme au sol.
- **Perdus** : chunks que ce bâtiment était seul à tenir. Refus s'ils portent un bâtiment, une extension (MineColonies la supprime au premier nettoyage), une muraille ou une porte de route.

**La ville peut-elle ramper ?** Non, pas sans fin : MineColonies ne revendique rien au-delà de `maxColonySize` (20 chunks) autour du centre, réglage de notre pack. C'est la limite des poses normales, et l'hôtel de ville ne bouge pas. Aucune règle de plus.

### 5.2 Avertissement « blocs du joueur »

Le monde est comparé au plan. Sont ignorés : sol et végétation sauvage, ce que le jeu change seul (cultures, humidité, portes, étagères, feux), et **ce que le mod pose lui-même**, un producteur par règle : `RegionalBanks.HOARD` (mine à couronnes, banque), positions de `DepotDecor`, ruches et fleurs du rucher, plantes du fleuriste, pousses de `Forest`, cultures de `Plantations`. Une alerte à chaque déplacement apprendrait à ne plus la lire.

Le serveur renvoie le nombre et les positions, surlignées. Le premier « Entrée » affiche l'avertissement, le second valide. Le serveur refuse une validation sans avertissement vu si le compte n'est pas nul.

## 6. Client

### 6.1 Arriver au survol

Aujourd'hui le sceptre ouvre le catalogue, et la vue aérienne ne vient qu'avec un bâtiment en main. Le parcours existant ne change pas ; on ajoute :

- une carte « Déplacer » dans le catalogue, à côté de « Chemin » et « Terraformation » (`PathCard`), qui ouvre `BuildModeScreen` mains vides ;
- dans tout état « mains vides » de la vue (carte ci-dessus, ou catalogue refermé par Échap après un clic droit), le survol d'un bâtiment déplaçable le surligne et le clic le prend.

Avec un bâtiment du catalogue en main, un clic garde son sens actuel. Le texte « Choisis un bâtiment (Tab) » reste, sauf dans l'outil « Déplacer ».

### 6.2 Depuis la fiche

« Déplacer » appelle `DeplacementMode.prendre(bâtiment, écranDOrigine)` : `BuildModeScreen` s'ouvre, caméra sur le bâtiment, bâtiment en main. On ne passe ni par le catalogue, ni par le choix du style, ni par `BaguettePortee.ouvre()`, qui regarde où est le joueur et non le bâtiment. Si la fiche est ouverte de loin et que le bâtiment n'est pas chargé chez le client, le bouton est grisé avec « Approche-toi du bâtiment. »

| Geste | Effet |
|---|---|
| Échap, « Annuler », clic droit | rien n'a bougé ; retour à la fiche si on en vient, sinon mains vides dans la vue |
| Entrée, « Déplacer ici » | envoi ; boutons inactifs jusqu'à la réponse |
| Réponse « refus » | message, bâtiment toujours en main |
| Réponse « accord » | bandeau, vue gardée, mains vides : on peut enchaîner |

### 6.3 Écran

- **`client/build/DeplacementMode`** (nouveau), sur le modèle de `PathTool`/`TerraTool` : survol jaune et nom au-dessus, fantôme légèrement soulevé, contour vert ou rouge, ancien emplacement en pointillés, chevrons et étiquette « Entrée » côté façade (`FaceAvant`, `DoorSide`). Crochets courts dans `BuildMode` et `BuildModeScreen`.
- **Fiche** : bouton secondaire « Déplacer » au-dessus de « Réparer, démolir… » dans `client/hut/HutScreen.renderSide`. Absent pour l'hôtel de ville et un bâtiment jamais construit ; présent pour la boîte postale et la réserve, si leur fenêtre est la fiche commune. Sinon, la vue aérienne suffit, et le rapport le dit.
- **Textes de la maquette repris tels quels** : « Tourner », « Valider », « Annuler », « Déplacer ici », « Entrée », « Habitation déplacée ».
- **Accord en genre** : table du chantier, `client/build/GenreBatiment`. `Monde.pronom` ne connaît qu'une quinzaine de bâtiments et répond « le » pour les autres. Le client compose le bandeau à la réponse du serveur et l'affiche par `BandeauPayload.deliver`, sans toucher `client/tutorial/`. JUnit : tout type du registre est classé.
- **Fantôme** : plan du niveau actuel via `BlueprintPreviewData` ; pour une hutte d'un bloc, le bloc.
- **Réseau** : `DeplacementDemandePayload` (ville, bâtiment, ancre, rotation, avertissement vu, contrôle seul ou exécution) et `DeplacementReponsePayload` (accord, refus, blocs du joueur). Enregistrés dans `deplacement/DeplacementNetwork`.

## 7. Fichiers

**Nouveaux**, paquet `fr.kodistan.interregne.deplacement` : `Transformation`, `DeplacementNetwork` et les deux payloads, `RemappageColonie`, `RemappageMod`, `CaptureBatiment`, `SousSol`, `SolAncien`, `Occupants`, `DeplacementsData`, `BlocsDuJoueur`, `CopieDeSecours`, `LecteurRegion`, `Barriere`, `DeplacementRegles`, `TerresFutures`, `Deplacement` ; `client/build/DeplacementMode`, `client/build/GenreBatiment` ; tests dans `dev/gametest/` et `src/test/java/`.

**Retouches petites et localisées** : `client/build/BuildMode`, `BuildModeScreen`, `client/catalogue/CatalogueScreen` et `PathCard`, `client/hut/HutScreen`, `client/dev/UiScenarios` ; une méthode de transfert dans chaque classe du § 3.4 ; `region/DepotDecor.retirer` ; `colony/DemolitionSite` seulement si `reboucher` doit être paramétré ; `META-INF/accesstransformer.cfg` pour `ChunkMap.getChunks` ; docs de test.

**Jamais modifiés** : `routes/*`, `walls/*`, `tutorial/*`, `client/tutorial/*`, `commerce/*`, `client/hut/RelaisBody.java`, donjons, `neo_version`, tests existants de ces paquets.

**Points d'extension** : nouvelle donnée du mod indexée par position : `RemappageMod` ; nouveau refus : `DeplacementRegles` ; bloc posé par le mod dans une hutte : `BlocsDuJoueur`. Un nouveau type de bâtiment est couvert sans code et testé d'office.

## 8. Preuve de chaque critère

1. **Exploration et critique** : ce document et ses critiques.
2. **Deux accès** : UiShot `deplacer-fiche`, `deplacer-carte`, `deplacer-survol`, `deplacer-pose`, `deplacer-refus`, `deplacer-avertissement`, `deplacer-fini`, à côté de la maquette, en `1553x1011@4` et `1280x720@3`. Tests des gestes du § 6.2, fiche ouverte de loin comprise. Le parcours joué contre le vrai serveur revient au contrôle du chantier et à la contre-visite.
3. **Rien ne se perd**, GameTest **par type**, énuméré depuis le registre. Un type ni « avec plan » ni « d'un seul bloc » fait échouer le test. Seule exception écrite : l'hôtel de ville.
   - **Pour chaque type**, un déplacement et une rotation (qui change d'un type à l'autre) : niveau, style, nom, habitants, ouvriers et compétences, réglages non par défaut, objets marqués dans **chaque** conteneur, champ s'il en a.
     - A : comptage objet par objet, case par case, et entités.
     - B : NBT de la colonie d'avant, remappé par un **second remappeur indépendant**, égal au NBT d'après ; écarts tolérés listés un par un.
     - C : aucune position de l'ancienne emprise ne reste, ni dans le NBT, ni dans les données du mod, **ni dans les cartes statiques du § 3.4**, dont les valeurs sont comparées.
     - Bâtiment neuf en activité : zéro bloc du joueur annoncé.
   - **Sur des types représentatifs** (habitation, entrepôt avec livraison en cours, ferme, caserne avec tours, enchanteur lié, mine, carrière à mi-fosse, Dépôt, mine à couronnes, boîte postale) : quatre rotations, décalage d'un bloc, rotation sur place, aller-retour égal au départ, NBT rechargé, demande livrée, ouvrier au travail, amélioration réussie.
   - Mine : un cycle de minage réel après déplacement. Tamis : dix déplacements avec tamis retiré, aucun tamis donné. Second joueur : coffre ouvert et objet au curseur pendant le déplacement, total inchangé. Bâtiment en bordure avec champ lointain : refus.
   - **Budget** : les barrières et l'arrêt net sont remplacés dans ces tests ; le lot complet ajoute 2 min au plus à un passage de GameTests.
4. **Coupure**.
   - JUnit sur `CopieDeSecours` : chaque combinaison d'avant/après entre familles (chunks, entités, colonie, données du mod, joueurs), restauration interrompue puis reprise, copie abîmée, chunk passé en `.mcc` ou qui en revient, fichier absent avant.
   - Écriture impossible (fichier verrouillé) à chaque barrière : la barrière 1 annule, la barrière 2 garde le marqueur.
   - Aucun fichier du monde changé par la barrière 2 ne manque dans la copie.
   - Scénario réel : `Runtime.halt` à chaque étape de 4 à 10, redémarrage, bâtiment présent **une seule fois**, contenu complet ; un joueur en arène garde son inventaire ; un cas en solo, hôte à l'étage.
5. **Refus** : un GameTest par ligne du § 5, demande envoyée au serveur sans l'écran, et vérification que rien n'a changé. Forêt et prairie acceptées.
6. **Blocs du joueur** : à l'intérieur, dans un mur, accroché dehors, coffre plein ajouté, cadre avec objet ; validation sans avertissement refusée ; destination occupée refusée.
7. **Ancien emplacement** : test colonne par colonne, à plat, en pente, au bord de l'eau, avec sous-sol, fosse et puits rebouchés. Captures plaine, désert, taïga enneigée, de près et de loin.
8. **Personne coincé** : habitant endormi, ouvrier, visiteur, bête, joueur à l'étage, à la cave, sur le nouvel emplacement, hors ligne pendant le déplacement. Après 10 s : aucun dans un bloc, tous peuvent sortir. Un joueur mort réapparaît à son lit déplacé. Entités pas encore chargées : la demande attend.
9. **Gratuit et illimité** : bourse, Trésor, stock, XP et étapes de tuto identiques après 20 déplacements ; territoire identique une fois revenu au départ. Deux bâtiments alternés vers l'extérieur ne dépassent jamais `maxColonySize`.
10. **Routes** : refus sur route, talus, chemin, muraille, terres gagnées et perdues ; déplacement accepté : dalles, portes et tracés identiques avant, après, puis après deux passages de `TerresVeille`. Suite `portes-routes` verte, non modifiée.

## 9. Risques

| Risque | Parade |
|---|---|
| Position oubliée dans MineColonies | racines explicites, contrôles B et C sur chaque type |
| Objets lâchés ou doublés | entité de bloc retirée d'abord, menus fermés, comptage avant la barrière 2 |
| `hashCode` changé dans un `HashSet` | retrait avant, remise après ; vérification d'appartenance |
| Pause visible | mesure sur un vrai monde, § 4.5 |
| Chunk enregistré par le jeu pendant le tick | tout est chargé d'avance ; test : aucun fichier changé entre les deux barrières |
| Moulin ou réseau Create cassé | décor retiré et reposé ; test aux quatre rotations |
| Sous-sol de mine ou carrière | refus si occupé, ancien trou rebouché, tests dédiés |
| Fusion avec `portes-routes-84db6d` | crochets courts, aucune écriture dans ses fichiers |

Hors périmètre : hôtel de ville, déplacement des murailles et des routes, étape de tuto, donjons, anciennes sauvegardes.

## 10. Découpage : 6 tâches

| Tâche | Contenu | Dépend de |
|---|---|---|
| T1 Socle | `Transformation`, payloads et réseau, accès `ChunkMap` ; courte, libère les autres | aucune |
| T2 Positions | `RemappageColonie`, `RemappageMod`, transferts du § 3.4, niveaux de la mine, second remappeur de test | T1 |
| T3 Monde | blocs, entités, sols, sous-sol, personnes, blocs du joueur, décor du Dépôt | T1 |
| T4 Coupure et règles | `CopieDeSecours`, `Barriere`, restauration ; `DeplacementRegles`, `TerresFutures` | T1 |
| T5 Déroulé et preuves | `Deplacement`, file, menus, arrêt net ; test par type, arrêts brutaux, mesures | T2, T3, T4 |
| T6 Client | `DeplacementMode`, carte, fiche, textes, UiShot | T1 |

T2, T3, T4 et T6 ont des fichiers disjoints et tournent ensemble. T4 reçoit le résultat de `BlocsDuJoueur` en paramètre, sans dépendre de T3 ; T5 les branche.

## 11. Suite donnée aux critiques

Tout le reste est retenu tel quel. Corrigé ou écarté, après vérification dans le code :

| Critique | Suite |
|---|---|
| Create n'est pas chargé dans les GameTests | **Fausse.** `libs/create-1.21.1-6.0.10.jar` est en `localRuntime` dans `build.gradle`, donc présent dans tous les lancements de développement ; `env/mods.txt` n'a pas à le citer. Le moulin se teste en GameTest |
| Prendre le genre dans `Monde.pronom` | **Écartée.** Cette méthode ne connaît qu'une quinzaine de types et répond « le » pour les autres. Table propre |
| Ajouter une distance maximale à l'hôtel de ville | **Inutile.** La faille est réelle dans la version 1, mais `ChunkDataHelper` applique déjà `maxColonySize`. La règle « terre tenue par un autre » est supprimée |
| Refuser la carrière en attendant Duncan | **Écartée.** La fiche demande tous les types ; faire suivre la fosse ne perd rien et ne donne rien |
| Copier le dossier de l'arène, ou couper sans événement | Seconde voie retenue : rien d'autre n'est écrit pendant le tick |
| Copier `level.dat` pour l'hôte en solo | **Sans effet** : il est lu avant la restauration. Remplacé par les numéros de déplacement (§ 3.7) |
| Copier les `.mcc` | Réglé autrement : copie par chunk |
| Noter l'étape atteinte dans le marqueur | Devenu inutile : le marqueur n'existe plus que pendant la barrière 2 |
| L'arrêt de sûreté arrêterait tous les tests | Vrai ; arrêt et barrières remplaçables en test |
