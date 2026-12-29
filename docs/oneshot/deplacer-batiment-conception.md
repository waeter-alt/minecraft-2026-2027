# Déplacer un bâtiment (R54) : conception

Lecture seule faite sur le mod, MineColonies 1.1.1041, Structurize 1.0.793 et Minecraft 1.21.1 (sources décompilées). Rien n'a encore tourné : ce qui repose sur la lecture et reste à prouver est marqué **[à prouver]**.

## 0. Contradictions, points réservés, à confirmer

**Aucun critère n'est impossible.** Aucune méthode publique ne manque dans `routes/`, `walls/`, `tutorial/`, `commerce/`. Choix pris faute de réponse, tous « à confirmer » :

1. **Blocs du joueur dans le bâtiment** : ils partent avec lui, à la même place. L'avertissement s'affiche avant de valider. La maquette n'a pas de texte pour ce cas ; proposition : « Tes blocs à l'intérieur suivront. »
2. **Blocs du joueur sur le nouvel emplacement** : refus, jamais d'écrasement.
3. **La ville ne peut pas ramper** : un bâtiment apporte du territoire. S'il pouvait se poser sur la terre qu'il est seul à apporter, on avancerait sans fin, gratuitement. Le nouvel emplacement doit donc être sur une terre tenue par un autre bâtiment.
4. **Refusés aussi** : bâtiment jamais construit (niveau 0), bâtiment en ruine (à réparer d'abord).
5. **Bâtiments liés** (annexe d'un plan, tours d'une caserne) : l'ensemble se déplace en un bloc.
6. **Coupure du serveur pendant l'opération** : le déplacement est **annulé** au redémarrage, pas terminé. La fiche admet les deux.
7. **Pause** : le déplacement sauvegarde le monde deux fois dans le même tick. Objectif 250 ms, à mesurer (§ 4.4).

## 1. Principe

MineColonies n'a **aucune fonction de déplacement**. `pickUp` ne garde que le niveau ; `destroy()` renvoie habitants et demandes et lâche le stock. Ces deux chemins sont interdits ici.

- **On garde le même objet `IBuilding`** et on change ses positions sur place. Modules, réglages, compétences, logements, ouvriers et demandes sont des références ou des jetons vers cet objet : ils n'ont pas à être recréés.
- **On déplace les vrais blocs**, pas le plan : coffres et contenu exact, retouches du joueur, cadres, tableaux, bêtes.
- **Tout se passe dans un seul tick serveur.** `RegisteredStructureManager.cleanUpBuildings` détruit un bâtiment dont le bloc de hutte n'est pas à sa position : aucun état intermédiaire ne doit être visible.

Écarté : détruire puis recréer depuis le NBT (perd jetons et références) ; recharger toute la colonie depuis un NBT remappé (casse les références des entités et des vues client).

## 2. Déroulé serveur

`Deplacement.executer(joueur, demande)`, dans l'ordre :

| # | Étape | Si échec |
|---|---|---|
| 1 | Refus revérifiés sur l'état actuel (§ 5) | message, rien n'a changé |
| 2 | Capture des blocs, entités et NBT ; calcul de tout ce qui sera écrit | idem |
| 3 | Barrière 1 : sauvegarde complète, puis copie de secours et marqueur (§ 4) | idem, copie supprimée |
| 4 | Retrait de l'ancien bâtiment sans butin, sol du biome à sa place | arrêt de sûreté (§ 4.3) |
| 5 | Sol du nouvel emplacement, puis pose des blocs et entités | idem |
| 6 | Positions de la colonie, puis données du mod | idem |
| 7 | Habitants et joueurs dégagés, IA remises à zéro | idem |
| 8 | Comptage des objets avant/après, invariants | idem |
| 9 | Barrière 2 : sauvegarde complète, marqueur supprimé | idem |
| 10 | Vues client, poussière, son, bandeau | sans conséquence |

Un seul déplacement à la fois sur le serveur ; les suivants attendent leur tour. Cela n'ajoute ni prix ni délai de recharge.

Retirer d'abord l'ancien bâtiment permet aussi de le décaler d'un bloc ou de le tourner sur place (l'ancienne et la nouvelle emprise se recouvrent).

## 3. Ce qui suit, et comment

### 3.1 Transformation

`Transformation(ancienneAncre, nouvelleAncre, rotation, emprise)` : une position **dans l'emprise** est tournée autour de l'ancre (`RotationMirror.applyToPos`) puis translatée ; **hors emprise**, elle est inchangée (étang du pêcheur, zone du bûcheron, points de patrouille). Les directions suivent la même rotation. Pas de miroir : la touche R ne fait que tourner.

### 3.2 Blocs

- Capture avec `BlueprintUtil.createBlueprint(..., saveEntities = true, ...)`, rotation avec `Blueprint.setRotationMirrorRelative` : palette, NBT, `tagPosMap` et entités tournent ensemble.
- **Masque** : le plan du niveau actuel dit ce qui appartient au bâtiment. Sont pris : les cellules écrites par le plan (son air intérieur compris) et tout bloc non naturel de l'emprise. Le terrain reste sur place : ces cellules deviennent des blocs de substitution. Plan introuvable : refus.
- Les blocs accrochés dehors (torche, échelle, panneau) qui ne tiendraient plus sont pris aussi.
- `structure_void` et le tag `BLUEPRINT_BLACKLIST` sont perdus par Structurize : relevés à part, sinon refus.
- Retrait : l'entité de bloc est enlevée **avant** le bloc, écriture `UPDATE_CLIENTS | UPDATE_KNOWN_SHAPE`. `onRemove` ne trouve alors rien à lâcher. **[à prouver par comptage]**
- `TileEntityRack` écrit `pos` (position de son bâtiment) en absolu : à remapper. Entités : UUID conservés.
- Les ajustements de pose (doubles coffres, portes, lits) sont vérifiés bloc par bloc après pose.

### 3.3 Colonie MineColonies

| Donnée | Traitement |
|---|---|
| `AbstractSchematicProvider.location` (final, sert au `hashCode`), `rotationMirror`, `lowerCorner`, `higherCorner`, `parentSchematic` | sorti de toute collection indexée, réécrit, remis |
| `RegisteredStructureManager.buildings` (`ImmutableMap`), `leisureSites`, `mysticalSites`, `minChunk`/`maxChunk` | carte reconstruite, listes remappées, bornes recalculées |
| `buildingExtensions` et leur `ExtensionId`, `workingPositions` | clé et valeur refaites si l'extension est dans l'emprise ; `buildingId` toujours refait |
| `containerList`, `tileEntity`, `cachedStandingPosition` | remappés ; entité de bloc rattachée ; cache vidé |
| Lits, fours, stands, ruches, tonneaux, bibliothèques, tapis d'école, places assises, tombes, tours, puits et échelle du mineur | remappés |
| `EnchanterStationsModule.buildingToGatherFrom`, `Barracks.towers`, `BarracksTower.barracks` | parcours de **tous** les bâtiments : ils citent d'autres huttes |
| Habitants : `bedPos`, `lastPosition`, `nextRespawnPos`, `statusPosition` ; visiteurs : `sittingPosition` | remappés |
| Métiers : `workBuildingPos`, `posToDrainFrom`, étangs ; interactions `PosBasedInteraction.pos` | remappés, puis `AbstractJob.resetAI()` |
| Demandes : `BuildingBasedRequester.location`, `AbstractRequestResolver.location`, `Delivery.start/target`, `StaticLocation.pos` | parcours de tout le magasin d'identités : après rechargement, ce sont des copies séparées. Jetons inchangés |
| `AbstractWorkOrder.location/claimedBy`, `TravellingManager.target`, `wayPoints`, `freePositions`, `RaidManager.lastBuilding` | remappés |
| `ChunkClaimData.claimingBuildings` | anciennes revendications retirées, nouvelles ajoutées, sans le message de taille de ville |
| Journal d'événements | laissé tel quel : historique |

**Remappeur** : réflexion bornée à des racines explicites (bâtiment, modules, demandes, habitants, métiers, extensions). Il traite `BlockPos`, tableaux, collections, clés et valeurs de cartes, tuples et `StaticLocation`. Il ne suit jamais un lien vers `Level`, `IColony` ou une entité. Une liste de champs écrite à la main oublierait en silence le prochain module ajouté ; le test § 8.3 attrape un oubli du remappeur.

Les vues client reçoivent `ColonyViewRemoveBuildingMessage(colony, ancienId)` puis la nouvelle vue.

### 3.4 Données du mod indexées par position

| Donnée | Traitement |
|---|---|
| `production/FarmFieldsData` | `forget(ancien)`, puis cellules transformées. Pas de `plant()` : les cultures sont déjà déplacées |
| `production/Farms.Data` (`colonyId:pos`) | culture transférée |
| `mines/MinesData.huts` | entrée entière transférée : objets en attente et expédition comprises |
| `economy/RegionalTreasury.bank` | `setBank` avec la nouvelle position |
| `region/RegionData.comptoir.pos`, `region/MarketSites`, `routes/PosteCommercialBlock` | bloc autonome dans l'emprise : refus « bloc du joueur ». La fiche ne prévoit pas de déplacer un poste commercial |
| `war/WarRuinsData` | sans objet : bâtiment en ruine refusé |
| `ArtisanRecipes.SYNCED`, `Workshops.MESH_GONE_SINCE`, `ServiceHuts.FED`, `TourelleTirs.ETATS`, `MagicNetwork.CIRCLES`, `MinePiles` | caches : ancienne clé oubliée, recalcul |

On ne poste pas `BuildingConstructionModEvent` et on n'appelle pas `HutProduction.afterConstruction` : ils redonneraient XP, étapes de tuto, bêtes ou arbres. C'est une faille de gain gratuit si on l'oublie.

### 3.5 Sols et personnes

- **Ancien emplacement** : base `DemolitionSite.reboucher` et `InstantBuildHandler.peau`. Hauteur raccordée aux bords, matière du biome (herbe, sable…), eau contenue. Contrôle après : aucune colonne creuse, aucun bloc sans appui laissé par le bâtiment.
- **Nouvel emplacement** : `SolAuto.etudier` et `Terrassier.appliquer`, comme une pose normale, évalués avec l'ancien bâtiment retiré.
- **Personnes** : tout habitant, visiteur, bête ou joueur dont la boîte touche l'une des deux emprises. Celui qui était dans le bâtiment part avec lui à la même place relative s'il y tient debout ; sinon, sol libre le plus proche hors emprise, relié à l'extérieur. Un dormeur est réveillé, un passager descendu. Un joueur reconnecté dans l'emprise est dégagé à la connexion.

## 4. Coupure au milieu

### 4.1 Pourquoi un journal

La colonie (`minecolonies_colony_manager`, un `SavedData`), les données du mod, les chunks, les entités et les joueurs sont dans des fichiers séparés, écrits à des moments différents. Sans protection, une coupure donne deux bâtiments, ou aucun.

### 4.2 Mécanisme : copie de secours, annulation au démarrage

1. **Barrière 1** : `MinecraftServer.saveEverything(true, true, true)`, puis `IOUtilities.waitUntilIOWorkerComplete()` (NeoForge écrit les `SavedData` dans un autre fil). Le disque contient exactement l'état d'avant.
2. Copie dans `<monde>/interregne/deplacement/` des fichiers qui vont changer : `.mca` des régions touchées (`region`, `entities`, `poi`), `data/*.dat` et `playerdata` des connectés. Copie forcée sur disque, puis **marqueur** écrit en dernier, par renommage atomique, avec la taille et l'empreinte de chaque fichier.
3. Mutation en mémoire, dans le même tick.
4. **Barrière 2** : même sauvegarde. Puis suppression du marqueur, puis de la copie.

**Au démarrage**, sur `ServerAboutToStartEvent`, avant l'ouverture des mondes **[ordre à prouver]** :

- marqueur présent et copie intacte : les fichiers sont restaurés, puis le marqueur est supprimé. Une coupure pendant la restauration la fait simplement recommencer ;
- copie sans marqueur : supprimée, rien n'avait commencé ;
- marqueur présent mais copie abîmée : le serveur refuse de démarrer avec un message clair, plutôt que d'ouvrir un monde à moitié écrit.

| Coupure | Sur le disque | Au redémarrage |
|---|---|---|
| avant le marqueur | état d'avant | ancien emplacement |
| entre marqueur et barrière 2 | état d'avant | ancien emplacement |
| pendant la barrière 2 (chunks écrits, colonie non, ou l'inverse) | mélange | restauré : ancien emplacement |
| après suppression du marqueur | état d'après | nouvel emplacement |

Pourquoi pas un journal « à rejouer » avec le contenu des coffres : il faudrait une logique de reprise par fichier, et un joueur sauvegardé cinq minutes plus tôt ne correspondrait plus au coffre rejoué (objets perdus ou doublés). La copie ne contient aucune logique métier.

### 4.3 Arrêt de sûreté

Tout est calculé et vérifié avant la première écriture. Si une exception survient malgré tout entre 4 et 9, le marqueur est conservé et le serveur s'arrête ; le redémarrage restaure l'état d'avant. Continuer à jouer avec un marqueur présent est interdit : la restauration effacerait ce qui a été joué depuis. De même, si le marqueur ne peut pas être supprimé, il est d'abord neutralisé par écriture, sinon arrêt.

### 4.4 Coût

Seules des méthodes publiques servent, sans access transformer. Mesure exigée sur SandboxV2 et sur une grande ville : durée de chaque barrière et de la copie. Au-delà de 250 ms, la barrière 2 se limite aux chunks touchés (accès à ajouter pour `ChunkMap.save`). La barrière 1 reste complète : c'est elle qui aligne coffres et joueurs. La durée finale est écrite dans le rapport.

## 5. Refus et avertissement

`DeplacementRegles` est appelé à l'ouverture, à la validation et à l'exécution. Le client fait un contrôle d'affichage ; **le serveur décide**.

| Cas | Source | Message proposé |
|---|---|---|
| Hôtel de ville | type | « L'hôtel de ville ne se déplace pas. » (et pas de bouton) |
| Assaut | `WarAssaults.hasAssault` | « Impossible de déplacer pendant un assaut. » |
| Sans droit | permission `MANAGE_HUTS`, liée à la ville du bâtiment | « Tu n'as pas le droit de déplacer ce bâtiment. » |
| En chantier, démolition, amélioration | `ConstructionManager.siteAt`, `InstantBuilder.busy`, ordres de travail | « Ce bâtiment est en chantier. » |
| Niveau 0 | niveau | « Ce bâtiment n'est pas encore construit. » |
| En ruine | `WarRuinsData` | « Répare d'abord ce bâtiment. » |
| Hors ville, ou terre tenue par lui seul | revendications des chunks | « Hors de ta ville. » |
| Sur un autre bâtiment | emprises au **niveau max**, hors lui-même et ses annexes | texte existant de `PlacementOverlap` |
| Sur un chantier | `ConstructionManager` | idem |
| Sur une muraille | `WallRegistry.emprise`, `WallTrace.touche` | texte existant |
| Sur une route, talus compris | `RouteRegistry.inBand`, `onRoad`, `roadBlock` | « Une route passe ici. » |
| Sur un chemin tracé à la main | non enregistré : `DIRT_PATH` en surface | « Un chemin passe ici. » |
| Sur des blocs du joueur | bloc non naturel (`Terrain.natural`) | « Des blocs posés ici seraient détruits. » |
| Sol impossible, cité impériale, caserne | `SolAuto.refus`, `ChunkClaimCiteMixin`, `CaserneRules` | textes existants |
| Même place, même sens | comparaison | pas d'envoi |

Un chemin à la main sur sol dur est en gravier, comme le gravier naturel : le jeu ne peut pas les distinguer. Le gravier entouré d'un autre sol est traité comme un chemin ; un faux refus vaut mieux qu'un chemin coupé.

**Côté départ** : une route reliée au poste commercial ou arrivant contre le bâtiment n'est pas dans son emprise, donc pas modifiée. Si une dalle de route est **dans** l'emprise de départ, le déplacement est refusé. `TerresVeille` réagit seul au changement de terres : à vérifier par test, car une route pourrait s'adapter après coup.

**Avertissement « blocs du joueur »** : comparaison du monde au plan, en ignorant ce que le jeu change seul (cultures, humidité, portes, étagères, feux). Le serveur renvoie le nombre et les positions ; ils sont surlignés. Le premier « Entrée » affiche l'avertissement, le second valide. Le serveur refuse une validation sans avertissement vu si le compte n'est pas nul.

## 6. Client

- **`client/build/DeplacementMode`** (nouveau), sur le modèle de `PathTool`/`TerraTool` : survol (jaune, nom au-dessus), prise au clic, fantôme en main, vert ou rouge, ancien emplacement en pointillés, chevrons et étiquette « Entrée » côté façade (`FaceAvant`, `DoorSide`).
- **Crochets courts dans `BuildMode` et `BuildModeScreen`** : clic mains vides sur un bâtiment (aujourd'hui sans effet), R, Entrée, Échap. Échap lâche le bâtiment sans fermer le mode construction.
- **Fiche** : bouton secondaire « Déplacer » au-dessus de « Réparer, démolir… » dans `client/hut/HutScreen.renderSide` (c'est la fiche commune, et non `HutBody`). Absent pour l'hôtel de ville et le niveau 0. Le contenu défilant perd la hauteur du bouton.
- **Textes de la maquette repris tels quels** : « Tourner », « Valider », « Annuler », « Déplacer ici », « Entrée », « Habitation déplacée » (nom du bâtiment accordé en genre). Bandeau envoyé par `network/BandeauPayload`, sans toucher `client/tutorial/`.
- **Fantôme** : le plan du niveau actuel via `BlueprintPreviewData`. Les retouches du joueur n'y figurent pas ; l'avertissement le compense.
- **Réseau** : `DeplacementDemandePayload` (ville, bâtiment, ancre, rotation, avertissement vu) et `DeplacementReponsePayload` (accord, refus, blocs du joueur). Enregistrés avec les autres dans la classe d'enregistrement du mod, pas dans `routes/RoutesNetwork`.

## 7. Fichiers

**Nouveaux**, paquet `fr.kodistan.interregne.deplacement` : `Deplacement`, `DeplacementRegles`, `Transformation`, `CaptureBatiment`, `SolAncien`, `Occupants`, `RemappageColonie`, `RemappageMod`, `CopieDeSecours`, les deux payloads ; `client/build/DeplacementMode` ; tests dans `dev/gametest/` et `src/test/java/`.

**Retouches petites et localisées** : `client/build/BuildMode`, `BuildModeScreen`, `client/hut/HutScreen`, enregistrement réseau, `mines/MinesData`, `production/Farms` et `FarmFieldsData` (une méthode de transfert chacun), caches statiques du § 3.4 (une méthode `oublier`), `colony/DemolitionSite` seulement si `reboucher` doit être paramétré, `client/dev/UiScenarios`, `mod/docs/outils-de-test-cibles.md`.

**Jamais modifiés** : `routes/*`, `walls/*`, `tutorial/*`, `client/tutorial/*`, `commerce/*`, `client/hut/RelaisBody.java`, donjons, `neo_version`, tests existants de ces paquets.

**Points d'extension** : une nouvelle donnée du mod indexée par position s'ajoute dans `RemappageMod` ; un nouveau refus dans `DeplacementRegles` ; un nouveau type de bâtiment est couvert sans code et testé d'office par l'énumération du registre.

## 8. Preuve de chaque critère

1. **Exploration et critique** : ce document, puis la critique indépendante avant le code.
2. **Deux accès** : scénarios UiShot `deplacer-fiche`, `deplacer-survol`, `deplacer-pose`, `deplacer-refus`, `deplacer-avertissement`, `deplacer-fini`, à côté de la maquette, en `1553x1011@4` et `1280x720@3`. Un parcours PlayDriver par accès.
3. **Rien ne se perd** : GameTest **par type**, énuméré depuis le registre des bâtiments de MineColonies, nos huttes comprises ; un type sans plan utilisable fait échouer le test au lieu d'être sauté. Seule exception écrite : l'hôtel de ville.
   - Préparation : niveau, style, nom, habitants logés, ouvriers et compétences, réglages non par défaut, demande ouverte, livraison en cours, objets marqués (nombre et composants) dans **chaque** conteneur, champ planté.
   - Contrôle A : comptage objet par objet, case par case.
   - Contrôle B : NBT de la colonie avant, remappé par un **second remappeur indépendant**, égal au NBT après. Les écarts tolérés (heures, caches) sont listés un par un.
   - Contrôle C : aucune position de l'ancienne emprise ne reste, ni dans le NBT ni dans les données du mod.
   - Contrôle D : sauvegarde, rechargement, mêmes contrôles ; puis ouvrier au travail, demande livrée, amélioration réussie au nouvel endroit avec la bonne rotation.
   - Quatre rotations, décalage d'un bloc, rotation sur place, aller-retour égal à l'état de départ ; caserne avec tours, annexes, mine en expédition, enchanteur lié.
4. **Coupure** : test de `CopieDeSecours` avec **chaque combinaison** de fichiers avant/après (« chunks écrits, colonie non » et l'inverse compris), restauration interrompue puis reprise, copie abîmée. Puis scénario réel : arrêt brutal (`Runtime.halt`) du serveur de test à chaque étape de 2 à 9, redémarrage, bâtiment présent **une seule fois**, contenu complet.
5. **Refus** : un GameTest par ligne du § 5, en envoyant la demande au serveur sans passer par l'écran, et en vérifiant que rien n'a changé. Messages capturés.
6. **Blocs du joueur** : à l'intérieur, dans un mur, accroché dehors, coffre plein ajouté, cadre avec objet ; validation sans avertissement refusée ; destination occupée refusée.
7. **Ancien emplacement** : test colonne par colonne (matière du biome, ni trou ni bloc flottant), à plat, en pente, au bord de l'eau, avec sous-sol. Captures plaine, désert, taïga enneigée, de près et de loin.
8. **Personne coincé** : habitant endormi, ouvrier, visiteur, bête, joueur à l'étage, joueur à la cave, joueur sur le nouvel emplacement. Après 10 s : aucun dans un bloc, tous peuvent sortir.
9. **Gratuit et illimité** : bourse, Trésor, stock, XP, étapes de tuto et territoire identiques après 20 déplacements de suite.
10. **Routes** : refus sur route, talus, chemin et muraille ; empreinte des dalles, portes et tracés identique avant et après, puis encore après le passage de `TerresVeille`. Suite `portes-routes` existante verte, sans la modifier.

## 9. Risques

| Risque | Parade |
|---|---|
| Position oubliée dans MineColonies : l'ouvrier va au mauvais endroit | racines explicites, contrôles B et C sur chaque type |
| Objets lâchés ou doublés par `onRemove` | entité de bloc retirée d'abord, comptage avant la barrière 2 |
| `hashCode` changé dans un `HashSet` | retrait avant, remise après ; vérification d'appartenance |
| Pause visible | mesure, repli § 4.4 |
| Restauration avec un fichier déjà ouvert | exécutée avant l'ouverture des mondes ; scénario d'arrêt brutal |
| Plan modifié depuis la construction | le masque prend aussi tout bloc non naturel de l'emprise |
| Très grand bâtiment (entrepôt niveau 5) | mesuré à part : c'est le pire cas de durée |
| Fusion avec `portes-routes-84db6d` | crochets courts, aucune écriture dans ses fichiers |

Hors périmètre : hôtel de ville, déplacement des murailles et des routes, étape de tuto, donjons, anciennes sauvegardes.

## 10. Découpage : 6 tâches

| Tâche | Contenu | Dépend de |
|---|---|---|
| T1 Positions | `Transformation`, `RemappageColonie`, `RemappageMod`, transferts et caches ; remappeur NBT de test | aucune |
| T2 Monde | `CaptureBatiment`, `SolAncien`, `Occupants` ; tests des critères 7 et 8 | `Transformation` (T1, livrée en premier) |
| T3 Coupure | `CopieDeSecours`, restauration, combinaisons de fichiers, mesures | aucune |
| T4 Règles et déroulé | `DeplacementRegles`, `Deplacement`, payloads ; tests des critères 5, 6, 9, 10 | T1, T2, T3 |
| T5 Client | `DeplacementMode`, crochets, fiche, textes, UiShot | payloads de T4, livrés en premier |
| T6 Preuves | test par type, arrêt brutal, PlayDriver, captures des trois biomes | T4, T5 |

T1, T2 et T3 ont des fichiers disjoints. T1 commence par `Transformation`, T4 par les payloads, pour libérer T2 et T5 tôt.
