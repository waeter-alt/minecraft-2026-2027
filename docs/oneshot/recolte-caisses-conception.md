# Conception — La récolte (mini-jeu de collecte du Dépôt régional)

Chantier `recolte-caisses`, branche `feature/recolte-caisses`. Référence : la fiche de cadrage (`.claude/oneshot/recolte-caisses/fiche.md`) et la maquette jouable `mod/docs/maquette-caisses.html`, commitée avec ce document.
Chemins Java relatifs à `mod/src/main/java/fr/kodistan/interregne/`.

Version 2 (2026-12-04) : révisée après la critique. Le bilan des critiques (retenues, écartées, remontées) est au §13. Les questions pour Duncan sont au §12.

## 0. Ce que fait le code aujourd'hui (lu le 2026-12-04)

- `region/Regions.produce` (appelé toutes les 20 ticks par `runComptoirs`) :
  1. vide d'abord `comptoir.stock` vers l'entrepôt (`CrateStores.storeInWarehouse`) ;
  2. range la production directement à l'entrepôt ;
  3. ne garde dans `comptoir.stock` que le surplus, jusqu'à `Config.COMPTOIR_STORAGE` (32) ;
  4. bloque `progress` à un intervalle quand tout est plein.
- `region/RegionData.Comptoir` : `pos`, `level`, `stock`, `progress`, `lastTime`. Ces champs appartiennent à la colonie (clé `dimension#id`), pas au bloc.
- `region/DepotRegional.onAction` : `COMPTOIR_OPEN`, et `COMPTOIR_TAKE` qui met la réserve dans l'inventaire (une seule boucle sur `comptoir.stock`, un seul type de caisse).
  - Portée de 8 blocs testée **avant** tout, y compris `OPEN` (l. 111-114) ; permission ACCESS_HUTS.
  - Répond par `sendWindow` → `OpenComptoirPayload`.
- `region/Regions.onAction` : envoie `COMPTOIR_OPEN`/`COMPTOIR_TAKE` à `DepotRegional`, **toute autre action** à `MarketBlock`. `RegionActionPayload` : `OPEN = 0`, `TAKE = 1`, `MARKET_BUY = 2`, `MARKET_SELL = 3`.
- `region/CrateStores.warehouse(colony)` ne renvoie l'entrepôt que si son chunk est chargé (`level.isLoaded` + tile entity). `storeInWarehouse` passe par `TileEntityWareHouse.getRackForStack`, qui ne choisit qu'une étagère avec `getFreeSlots() > 0`. `warehouseRacks` (= `getItemHandlerCap()` du bâtiment) combine les étagères **et** l'inventaire propre du bloc de hutte.
- Ouverture de la fiche : seul `mixin/client/BOWindowMixin` (clic sur le bloc) envoie `COMPTOIR_OPEN`. Le hub (`HubBuildingsPage` → `HutScreen.openWith`) et la fiche citoyen (`HutScreen.openFrom`) créent la `HutScreen` sans rien envoyer. `HutBody` n'a pas de point d'entrée à l'ouverture.
- `client/hut/DepotBody` : un état statique (`state`) rempli par `HutBodies.receive`, une carte héros « RÉSERVE » avec sa jauge, le bouton « Prendre N caisses », et l'onglet « Caisses » (stock d'entrepôt). Sans état pour ce bâtiment : « chargement ».
- Modèle mine : `economy/mine/MineCollect` (STARTS par joueur, horloge murale, une collecte par partie, colonie cherchée dans `player.level()`), `MineTuning` (chiffres NON VALIDÉS), `MineStock` (calcul pur ; `acceptedHits` refuse seulement hors délai ou `hits > shots`, puis **plafonne**), `MinePillage` (appelé par `war/WarAssaults.destroyBuilding` l. 1127), `client/hut/MineBody` (le jeu remplace la carte héros ; `removed()` abandonne la partie), `client/hut/filons/*`.
- `war/WarAssaults.hasAssault(colony)` existe et est public. `takeLoot` traite à part le cas de la tranche de dev où l'assaillant est le défenseur. L'annonce dit « — rien à piller » quand `loot = 0` et `pillaged = 0`.
- MineColonies (`mod/env/config/minecolonies-server.toml`) : `forceloadcolony = true`, `loadtime = 10` (min), `colonyloadstrictness = 3`. Une colonie dont aucun membre n'est proche depuis 10 min n'est plus chargée, et même chargée, seule une partie de ses chunks l'est.
- Config : `comptoirStorage = 32` est aussi dans `mod/env/config/interregne-server.toml` (l. 287).

## 1. Architecture générale

Trois couches, comme pour la mine : calcul pur (JUnit), serveur (GameTests), client (UiShot).

```
region/
  DepotTuning.java      NOUVEAU  tous les chiffres de La récolte, marqués NON VALIDÉ
  DepotReserve.java     NOUVEAU  arithmétique pure (plafond, production, encaissement avec report, juge de partie)
  DepotCollect.java     NOUVEAU  côté serveur : départ de partie, encaissement, refus en assaut, nettoyage à la déconnexion
  DepotPillage.java     NOUVEAU  réserve pillée vers l'assaillant
  CrateSink.java        NOUVEAU  interface « où vont les caisses encaissées » (entrepôt réel ou inventaire de test)
  Regions.java          MODIFIÉ  produce() : réserve seule, plus de rangement auto ; routage explicite des actions
  RegionData.java       MODIFIÉ  Comptoir : + carryMilli, + spoils (butin par type) ; save/load
  DepotRegional.java    MODIFIÉ  OPEN sans portée pour les membres, TAKE prend aussi le butin, sendWindow enrichi
  CrateStores.java      MODIFIÉ  + hasWarehouse, + rackRoom (règles de getRackForStack), + sink(colony)
Config.java             MODIFIÉ  comptoirStorage → comptoirReserve "48,60,80,120,240"
network/
  RegionActionPayload   MODIFIÉ  + COMPTOIR_GAME_START = 4, COMPTOIR_CASH = 5, COMPTOIR_CASH_BONUS = 6
  OpenComptoirPayload   MODIFIÉ  + reserve, nextReserve, room, warehouse (état à 3 valeurs), carryMilli, spoils, assault
war/WarAssaults.java    MODIFIÉ  pillage de la réserve à côté de MinePillage, annonce corrigée
client/hut/HutBody      MODIFIÉ  + default void opened(IBuildingView) (appelé à chaque ouverture de HutScreen)
client/hut/HutScreen    MODIFIÉ  appelle body.opened(building) dans init() au premier passage, quel que soit le chemin d'ouverture
mixin/client/BOWindowMixin MODIFIÉ  n'envoie plus COMPTOIR_OPEN pour le Dépôt (c'est opened() qui le fait, une seule fois)
client/hut/DepotBody    MODIFIÉ  devient un corps à état (comme MineBody) : jauge, boutons, jeu, résultat, upgradeGains
client/hut/HutBodies    MODIFIÉ  previewRecolte(...) pour UiShot
client/hut/recolte/     NOUVEAU  RecolteGame, RecolteScene, RecolteSprites, RecolteCity, RecolteSkins, RecolteSounds, Canvas
client/dev/UiScenarios  MODIFIÉ  cibles comptoir-* mises à jour + cibles depot-recolte-*
dev/gametest/DepotTests.java  NOUVEAU  GameTests
src/test/.../region/DepotReserveTest.java, src/test/.../client/hut/recolte/RecolteGameTest.java  NOUVEAUX (JUnit)
mod/env/config/interregne-server.toml  MODIFIÉ  clé comptoirReserve
mod/docs/outils-de-test.md  MODIFIÉ  cibles UiShot de La récolte
mod/docs/maquette-caisses.html  AJOUTÉ (référence)
```

Pourquoi `region/` et pas un package `economy/depot/` : le Comptoir, ses données et `CrateStores` y vivent déjà. La mine avait son package parce qu'elle était une hutte nouvelle.

Pas de nouveau type de paquet : `RegionActionPayload` a déjà `crate` et `amount`, qui transportent le score. Il suffit de nouvelles constantes d'action, **numérotées explicitement** (4, 5, 6 : 2 et 3 sont au marché), et d'un routage explicite dans `Regions.onAction` : `0, 1 → DepotRegional`, `4, 5, 6 → DepotCollect`, `2, 3 → MarketBlock`, tout autre numéro ignoré (aujourd'hui, une action inconnue part au marché).

## 2. Critère 1 — La réserve remplace le rangement automatique

### Config
- `Config.COMPTOIR_STORAGE` (IntValue) est remplacé par `COMPTOIR_RESERVE`, une chaîne `comptoirReserve`, défaut `"48,60,80,120,240"`. Commentaire : « Crates a Dépôt régional's reserve holds at levels 1 to 5; production stops when full ».
- `DepotReserve.cap(int[] caps, int level)` reste pur (niveau ramené dans [1,5]) ; la lecture de la chaîne se fait dans `Regions.reserveCaps()` avec `Regions.parseInts` (repli `{48,60,80,120,240}`).
- `mod/env/config/interregne-server.toml` : la ligne `comptoirStorage = 32` est remplacée par `comptoirReserve = "48,60,80,120,240"`. NeoForge corrige seul un fichier de config existant : la clé inconnue est retirée et la nouvelle est ajoutée avec sa valeur par défaut.
- La maquette affiche `8/16/28/44/64`. La fiche, validée plus tard, dit `48/60/80/120/240`, et c'est la fiche qui fait foi.

### Production (`Regions.produce`)
- Supprimé : le bloc « Crates kept inside move to the warehouse » et l'appel `storeInWarehouse(made)`. `produce` ne cherche plus d'entrepôt du tout : la production ne dépend donc plus des chunks chargés.
- Nouveau calcul pur `DepotReserve.produce(stock, cap, progress, elapsed, interval) → Produced(stock, progress, made)` :
  - `progress += elapsed`, puis `made = min(progress / interval, max(0, cap - stock))` ;
  - `progress -= made * interval` ;
  - si la réserve est pleine après production, `progress = min(progress, interval)`. Comme aujourd'hui : la production attend sans s'accumuler, et une caisse est « prête » dès qu'on libère de la place.
  - Un stock déjà au-dessus du plafond (plafond baissé en config, niveau perdu) est gardé tel quel et rien n'est produit, sur le modèle de `MineStock.produce`.
- Le butin pillé (`spoils`, critère 4) ne compte pas dans le plafond.
- Particules et son seulement si `made > 0` (inchangé).
- `produce` devient `static` package-visible avec une surcharge sans effets de monde, pour le GameTest.

### Preuves
- JUnit `DepotReserveTest` :
  - plafonds par niveau, et niveau hors bornes ramené dans [1,5] ;
  - production normale ;
  - production qui atteint le plafond pile, puis s'arrête : `made = 0`, `progress` bloqué à `interval` ;
  - rattrapage long (catch-up) plafonné ;
  - stock au-dessus du plafond conservé.
- GameTest `DepotTests.productionFillsTheReserveThenStops` :
  - un Comptoir réel de `RegionData`, une colonie stub (même technique que `MineTests.stub`) et `pos` = position du test ;
  - avance `lastTime` pour simuler N intervalles ;
  - vérifie que le stock monte, qu'il s'arrête au plafond, que rien n'est parti ailleurs (la colonie stub n'a pas d'entrepôt, et le code ne doit plus en chercher).

## 3. Critère 2 — Encaisser

### Calcul pur (`DepotReserve.cash`)
Entrées : `stock` (caisses), `carryMilli` (0..999), `percent`, `room` (caisses que l'entrepôt peut prendre). On pose `unit = 10 × (100 + percent)` millièmes par caisse de réserve.

- Tout rentre : `raw = stock × unit + carry` et `sent = raw / 1000`.
  - Si `sent ≤ room` : `base = stock`, `newCarry = raw % 1000`.
- Sinon :
  - `base = min(stock, (room × 1000 + 999 − carry) / unit)` : la plus grande base dont le résultat tient dans `room` ;
  - `sent = (base × unit + carry) / 1000` ;
  - `newCarry = (base × unit + carry) % 1000`.
- Résultat : `Cash(base, sent, bonus = sent − base, newCarry)`.

Les fractions sont reportées en millièmes, comme `MineTuning.MILLI`. Ce qui ne rentre pas reste dans la réserve : on ne retire que `base` caisses.

Exemple vérifié à la main :
- stock 17, bonus 23 %, report 0, room 100 → 17 × 1230 = 20 910 → 20 caisses envoyées (dont 3 de bonus), 910 reportés. C'est l'affichage de la maquette (`showCalc`).
- même chose avec room 10 → base = (10 999)/1230 = 8, sent = 9 840/1000 = 9, report 840.

Deuxième fonction pure, pour le cas où l'entrepôt a pris moins que prévu (voir « Ranger d'abord ») : `DepotReserve.settle(stock, carry, percent, stored) → Cash`. C'est `cash(stock, carry, percent, room = stored)`, avec une différence : si `sent < stored` (l'entrepôt a pris jusqu'à une caisse de plus que ce que la base justifie, car `unit ≤ 1400`), l'écart est compté en bonus et le report est remis à 0. Le joueur ne perd jamais rien ; il peut gagner au plus une caisse, une seule fois.

### Destination (`CrateSink`)
`interface CrateSink { Reach reach(); int room(Crate); int store(Crate, int); }`, avec `Reach = NONE` (pas d'entrepôt), `UNLOADED` (entrepôt construit, chunk non chargé), `READY`.
- En jeu : `CrateStores.sink(colony)`.
  - `reach` : `CrateStores.hasWarehouse(colony)` (un `IWareHouse` existe, chargé ou non) et `warehouse(colony) != null`.
  - `room` = `CrateStores.rackRoom(colony, crate)`, calculé **avec les règles de `getRackForStack`** : on parcourt `warehouse.getContainers()` (API `IBuildingContainer`, vérifiée par javap), on ne garde que les tile entities `AbstractTileEntityRack` avec `getFreeSlots() > 0`, et on compte sur **leur** inventaire seulement (jamais l'inventaire propre du bloc de hutte) : un slot vide vaut `STACK_SIZE` (16), une pile partielle du même type `16 − count`. Les étagères sans slot libre ne comptent pas, même si elles ont des piles partielles.
  - `store` = `storeInWarehouse` existant.
- En GameTest : `RackSink`, un faux entrepôt fait de plusieurs `ItemStackHandler` qui applique la même règle (une étagère n'est choisie que si elle a un slot vide). C'est ce qui permet de reproduire, dans un test, le cas « des piles partielles dans des étagères pleines ».

### Ranger d'abord, compter ensuite (côté serveur)
Le serveur ne fait plus confiance à `room` pour décider : 
1. `plan = cash(stock, carry, percent, sink.room(crate))` ;
2. `stored = sink.store(crate, plan.sent)` ;
3. si `stored == plan.sent` : on applique `plan` ; sinon on applique `settle(stock, carry, percent, stored)` et on journalise l'écart en `debug`.

Le client montre l'estimation (« Encaisser 17 + 3 ») ; le message du serveur donne toujours les chiffres réellement rangés. Avec `rackRoom` aligné sur `getRackForStack`, l'écart ne vient plus que d'une pile partielle qui ferme une étagère en cours de rangement : il est rare et borné par la règle de `settle`.

### Entrepôt non chargé (critique bloquante, voir §13 et question 1)
« Encaisser de partout » a deux limites physiques que la conception ne peut pas lever seule :
- l'entrepôt doit être **chargé**. C'est le cas quand un membre est dans la colonie, ou depuis moins de `loadtime = 10` min, et seulement si le chunk de l'entrepôt fait partie de ceux que `colonyloadstrictness = 3` garde chargés ;
- même dimension que la colonie (voir plus bas).

Comportement retenu sans trancher la question : rien n'est perdu, rien n'est inventé.
- `Reach.UNLOADED` : l'encaissement est refusé avec le message « L'entrepôt de <colonie> est trop loin pour être chargé : reviens dans la colonie pour encaisser. Les caisses attendent dans la réserve. » Le bouton « Encaisser » est grisé avec le motif « Entrepôt hors de portée » (distinct de « Pas d'entrepôt »).
- `Reach.NONE` : « Pas d'entrepôt : les caisses attendent dans la réserve. »
- On ne force **pas** le chargement du chunk (`level.getChunk`, ticket de chargement) : cela touche au chargement des colonies MineColonies, et la fiche réserve ces choix d'architecture à Duncan. On ne change pas non plus la destination.
- On peut toujours jouer : le score reste valable 120 s (§4) et le résultat reste affiché (§7).

### Côté serveur (`DepotCollect.onAction`, branché par `Regions.onAction`)
- Actions `COMPTOIR_GAME_START` (4), `COMPTOIR_CASH` (5, sans jouer), `COMPTOIR_CASH_BONUS` (6 ; `amount` = prises, `crate` = ressources ratées).
- Portée : `DepotTuning.COLLECT_REACH = 0`, donc de partout dans la dimension, sous les limites ci-dessus.
- Colonie retrouvée par `DepotRegional.ownerOf(player.serverLevel(), pos)`. Si elle n'est pas trouvée, message gris « Ce Dépôt est dans une autre dimension : rejoins-la pour encaisser. » au lieu du silence. Permission ACCESS_HUTS, avec un message rouge si elle manque (comme la mine).
- Assaut : critère 4.
- Encaissement : « ranger d'abord » ci-dessus, puis mise à jour `stock`/`carryMilli` et `data.touch()` ;
  - message doré : « 20 caisses de bois envoyées à l'entrepôt (dont 3 de bonus de la récolte). », plus le reste éventuel : « L'entrepôt est plein : 7 caisses restent dans la réserve. » ;
  - erreurs : « Réserve vide. », « Pas d'entrepôt… », « L'entrepôt de … est trop loin… » ;
  - puis `sendWindow` pour rafraîchir la fiche.
- Le butin (`spoils`) est encaissé dans le même geste, type par type, avec le même pourcentage et la même règle « ranger d'abord ». Ses fractions ne sont pas reportées (question 2).
- « Prendre dans l'inventaire » (`COMPTOIR_TAKE`) : **son comportement pour la réserve propre est inchangé** (même boucle, même portée de 8 blocs, même message « Ton inventaire est plein. »). Son **code change** pour une seule chose : après la réserve, il prend aussi le butin, type par type. Sans cela, le butin pillé n'aurait pas d'autre sortie que l'encaissement. (La v1 disait « son code n'est pas modifié » : c'était faux.)

### Ouverture de la fiche à distance (critique retenue)
- `HutBody` gagne `default void opened(IBuildingView building)`, appelé par `HutScreen.init()` à la première initialisation de l'écran. Tous les chemins (clic sur le bloc, hub de colonie, fiche citoyen) passent par `new HutScreen`, donc tous l'appellent.
- `DepotBody.opened` oublie l'état d'une visite précédente (`state = null`, donc « chargement » le temps de la réponse, jamais un état périmé) et envoie `COMPTOIR_OPEN`.
- `BOWindowMixin` n'envoie plus `COMPTOIR_OPEN` pour le Dépôt, pour éviter deux envois (et deux sons de tonneau).
- `DepotRegional.onAction` : la portée de 8 blocs ne s'applique plus qu'à `COMPTOIR_TAKE`. `OPEN` est permis de partout : `open()` vérifie déjà ACCESS_HUTS, et un non-membre reçoit seulement le message gris existant.

### Preuves
- JUnit : `cash` sans bonus, avec bonus, report qui s'accumule et redevient une caisse, room = 0, room partielle (les deux exemples ci-dessus), stock 0, bonus 40 % ; `settle` avec `stored` < prévu, et `stored` d'une caisse au-dessus de ce que la base justifie (bonus +1, report 0).
- GameTest `DepotTests.cashWithAndWithoutBonus` : `RackSink` de 2 étagères de 27 slots, réserve 17.
  - Sans bonus : 17 rangées, réserve 0, report 0.
  - Réserve 17 et 23 % : 20 rangées, report 910.
  - Second encaissement avec un report qui passe 1000 : une caisse de plus.
- GameTest `DepotTests.fullWarehouseKeepsTheRest` : `RackSink` presque plein (room = 9) : `stored = sent ≤ 9`, la réserve garde le reste, rien n'est perdu.
- GameTest `DepotTests.partialStacksInFullRacksDoNotCount` : une étagère sans slot vide mais avec des piles partielles. `room` ne les compte pas, et ce qui est rangé égale ce qui est annoncé.
- GameTest `DepotTests.unloadedWarehouseRefuses` : sink `UNLOADED` → refus, réserve intacte.
- Limite dite au rapport : le chemin réel `getRackForStack` d'un vrai entrepôt MineColonies n'est pas exercé par les GameTests (pas d'entrepôt construit dans un GameTest). Seul un test en jeu le couvre.

## 4. Critère 3 — Bonus contrôlé par le serveur

`DepotTuning` (en tête : « NON VALIDÉ par Duncan (2026-12-04) ») :
- `GAME_SECONDS = 10`, `READY_SECONDS = 0.9` ;
- `BONUS_PER_CATCH = 1`, `BONUS_MAX = 40` ;
- `RATE0 = 4`, `RATE1 = 8`, `FALL0 = 70`, `FALL1 = 140` : ce sont les chiffres du jeu, que le client lit ici ;
- `MAX_PLAUSIBLE_CATCHES = ceil((RATE0 + RATE1) / 2 × GAME_SECONDS) + 1 = 61` : intégrale de la cadence sur la partie, plus l'apparition de t = 0. Calculé, pas écrit en dur : si Duncan change la cadence, le plafond suit ;
- `GAME_MIN_MS = GAME_SECONDS × 1000` (le compte à rebours de 0,9 s sert de marge réseau, comme `MineTuning.GAME_MIN_MS`), `GAME_MAX_MS = 120 000` ;
- `COLLECT_REACH = 0`, `CASH_DURING_ASSAULT = false`, `PILLAGE_PERCENT = 100` ;
- `bonusPercent(catches) = max(0, min(BONUS_MAX, catches × BONUS_PER_CATCH))`.

`DepotReserve.acceptedCatches(elapsedMs, catches, missed)`, **calqué sur `MineStock.acceptedHits`** (la v1 refusait une partie au-delà de 62 ressources, ce qui contredisait la fiche « score triché ramené au plafond ») :
- −1 hors [GAME_MIN_MS, GAME_MAX_MS], ou si `catches < 0` ou `missed < 0` ;
- sinon `min(catches, MAX_PLAUSIBLE_CATCHES)`. Un score de 500 est **ramené** à 61, donc à un bonus de 40 %.

`DepotCollect` garde `STARTS : Map<UUID, Start(BlockPos depot, long millis)>`, l'horloge murale `Util.getMillis()`, exactement comme `MineCollect`. Le départ est retiré :
- après un encaissement bonus réussi (une partie vaut un encaissement) ;
- après une partie refusée (trop courte, expirée, autre Dépôt) ;
- à la déconnexion (`PlayerLoggedOutEvent`, classe `@EventBusSubscriber` comme `region/ColonyEntry`). La mine n'a pas ce nettoyage ; on ne la modifie pas (hors périmètre).

Un encaissement bonus refusé pour une raison **qui n'est pas la partie** (entrepôt hors de portée, assaut, réserve vide) garde le départ : le joueur peut rentrer dans sa colonie et encaisser le même score tant que les 120 s ne sont pas écoulées.

Une partie refusée donne : « Cette partie de la récolte n'est plus valable : rejoue, ou encaisse sans jouer. »

### Preuves
- JUnit `DepotReserveTest` :
  - `acceptedCatches` : trop court, trop vieux, négatif, triché (500 → 61), normal ;
  - `bonusPercent` : 0, 23, 40, 61 → 40.
- GameTest `DepotTests.serverJudgesTheGame`. Il passe par une méthode package `DepotCollect.judge(start, nowMs, catches, missed)`, qui évite d'attendre 10 s réelles :
  - score triché ramené au plafond (bonus 40 %) ;
  - partie trop courte refusée (rien ne bouge dans la réserve, départ retiré) ;
  - partie expirée refusée ;
  - pas de départ enregistré : refusée ;
  - partie d'un autre Dépôt : refusée.

## 5. Critère 4 — Assaut

- Pendant `WarAssaults.hasAssault(colony)`, **le départ de partie et l'encaissement** (avec ou sans jeu) sont refusés avec le message rouge `DepotCollect.ASSAULT` : « Assaut en cours : les caisses restent dans la réserve jusqu'à la fin de l'assaut. » Le bouton « Récolter » est grisé avec le motif « Assaut en cours » ; serveur et bouton disent la même chose (la v1 permettait le départ tout en grisant le bouton).
- `DepotPillage.pillage(RegionData data, Comptoir defenderDepot, @Nullable Comptoir attackerDepot, CrateSink attackerWarehouse, Crate defenderCrate) → Pillage(taken[], toReserve, toWarehouse, lost, reason)`, dans cet ordre strict :
  1. **prendre** : `taken` = stock du défenseur × `PILLAGE_PERCENT` / 100, plus tout son butin, par type ;
  2. **vider** : retirer ces caisses du stock et du butin du défenseur, remettre son report à 0 ;
  3. **créditer** : si l'assaillant a un Dépôt, tout va dans `attackerDepot.spoils[type]`, hors plafond (même si le type est celui de l'assaillant : « hors plafond » reste simple et visible). Sinon, si l'entrepôt de l'assaillant est `READY`, `sink.store` ; le reste est perdu.
  - Dans la tranche de dev, l'assaillant peut être le défenseur (`defenderDepot == attackerDepot`). Grâce à l'ordre prendre → vider → créditer, le butin revient intact dans `spoils` et la réserve propre reste vide (donc la production repart, ce qui est normal : la réserve a été vidée). Ce cas a son GameTest.
- Branchement dans `WarAssaults.destroyBuilding`, juste après `MinePillage` :
  - condition : `building instanceof BuildingDepotRegional && hut.equals(data.comptoir(defender).pos)`, pour qu'un Dépôt en double ne pille pas deux fois ;
  - la surcharge monde de `DepotPillage` trouve `DepotRegional.of(attacker)` et `CrateStores.sink(attacker)`.
- Annonce :
  - « — réserve du Dépôt pillée : 34 caisses de bois vers la réserve de Brumeval » ;
  - ou « … vers l'entrepôt de Brumeval (12 perdues) » ;
  - ou « … perdues : Brumeval n'a ni Dépôt ni entrepôt » ;
  - ou « … perdues : l'entrepôt de Brumeval est trop loin pour être chargé » (cas courant : l'assaillant est chez le défenseur depuis plus de 10 min, sa colonie n'est plus chargée ; voir question 3).
  - La condition « — rien à piller » devient `loot == 0 && pillaged == 0 && depotTaken == 0` : on ne dit plus « rien à piller » juste après avoir pillé une réserve.
- Ce sont des caisses et pas des couronnes : `assault.loot` et `assault.pillaged` ne bougent pas (sinon le calcul du plafond de butin en couronnes, l. 1077, serait faussé).

### Preuves
GameTest `DepotTests.anAssaultPillagesTheReserve`, avec cinq cas :
- l'assaillant a un Comptoir : tout va dans `spoils`, même au-delà de son plafond ;
- pas de Dépôt, `RackSink` de 2 slots : 32 rangées, le reste perdu ;
- pas de Dépôt, entrepôt `UNLOADED` : tout est perdu, raison « trop loin » ;
- ni l'un ni l'autre : tout est perdu ;
- assaillant = défenseur : le butin se retrouve en entier dans `spoils`, le stock à 0.

On vérifie aussi que la réserve du défenseur est vide et son report à 0. Un JUnit vérifie le texte de l'annonce (fonction pure `DepotPillage.describe`).

## 6. Critère 5 — Le mini-jeu en Java (`client/hut/recolte/`)

### Découpage
- **`RecolteGame`** (sans Minecraft, testé en JUnit comme `FilonsGame`), sur le repère de la maquette, 320 × 200 :
  - états `IDLE`, `READY`, `PLAY`, `DONE` ;
  - `update(dt)` borné à 0,05 s ;
  - `moveTo(mouseX)` : caisse qui suit avec inertie (`bx += (tx − bx) × min(1, dt × 16)`), et compensation du recul de caméra (`worldX = (mouseX − W/2 × (1 − zoom)) / zoom`) ;
  - apparitions `spawnItem(p)` : dispersion `60 + 140 p` autour de la précédente, chute `FALL0 → FALL1`, gravité 60, dérive, rotation ;
  - prise si `|dx| < BOX_W/2 − 3` au passage du rebord ; rebond (`vy = −60`, `vx = ±70`) si `|dx| < BOX_W/2 + 4` ;
  - raté au sol (`GROUND = 176`), avec « série perdue » si la série était ≥ 5 ;
  - séries et paliers `MILESTONES` (10, 20, 30, 40 max, 50, 65, 80), **reproduits tels quels** (voir question 4 : 65 et 80 sont hors d'atteinte avec la cadence de la maquette) ;
  - ressort du tas (`hv += ((target − hx) × 220 − hv × 14) × dt`, `heapHeight(n) = 5 + 3,3 n^0,76`), écrasement, tremblement, flash, punch, glow, zoom (`min(1, 150/(BOX_H + hx + 40))`, borné à 0,62), **reproduits tels quels** (voir question 5 : le recul ne se voit qu'un instant, au dépassement du ressort) ;
  - particules (étoiles 35 %), floaters (« +1 % », « Série ×N ! »), bannière (1,6 s), confettis de fin ;
  - événements de son mis en file (`catch(streak)`, `miss`, `bonk`, `tick`, `milestone(max)`, `end`), datés en millisecondes de jeu ; `DepotBody` les vide vers `RecolteSounds`. Le jeu reste donc pur ;
  - `freeze(state, caught, missed, best, t, hx, …)` pour UiShot et pour les JUnit qui posent un état (paliers hauts, tas forcé) ;
  - `Random` injecté.
- **`Canvas`** : petite aide au-dessus de `PoseStack`, qui garde les unités de la maquette.
  - `push/translate/rotate/scale/pop`, `rect(x, y, w, h, argb)` en flottants (par un `VertexConsumer` direct sur `RenderType.gui()` pour les sous-pixels ; repli : grille ×4 sous `scale(¼)`), `triangle`/`poly` (toits, fanions, tas en Bézier échantillonnée en 12 segments, rayons dorés, étoiles), gradient vertical (`fillGradient`), alpha global.
  - C'est le point technique clé : dessiner en unités maquette sous une matrice (`scale = largeur/320`) reproduit les `translate`/`rotate`/`scale` du canvas HTML. Les sprites restent nets à toutes les échelles GUI, puisque le rendu se fait en vrais pixels écran et non en pixels GUI arrondis.
- **`RecolteSprites`** : `item(kind, x, y, rot, s)` pour bûche, brique, brin de blé (tige, feuille, épi en grains alternés, barbes en traits fins → quads de 0,35 de large), pierre et minerai ; `box(cx, skin, squash)` ; `heap(...)` (masse en deux tons, treillis de 6 rangées d'items qui grossissent, éclat, rayons dorés si glow) ; `star`. Couleurs copiées de la maquette.
- **`RecolteSkins`** : les 5 skins (`wood[3]`, `band`, `stamp`, `item`, `heap[2]`, `spark`, `rope`, `corners`, nom), indexés par `Crate` (`bois`, `brique`, `ble`, `pierre`, `minerai`). Le type vient de la région de la colonie, `OpenComptoirPayload.region`.
- **`RecolteCity`** : la cité au loin, telle que `imperialCity(t)` la dessine dans la maquette.
  - Colline, maisons étagées, cathédrale avec horloge et flèche, palais avec donjon et tourelles.
  - Grande bannière, remparts crénelés, 4 tours rondes, porte à deux tours avec herse, voile de brume.
  - Fanions animés aux couleurs de l'Empire (palette brumeuse de la maquette `HAZE`, dérivée du rouge `#8B1A2B` et de l'or `#E9B44C`).
- **`RecolteScene`** : l'ordre de dessin de `frame()`.
  - Ciel en dégradé, puis le monde sous zoom et tremblement : nuages, cité, collines, sol, caisse, tas, ressources (le blé se balance avec `sin(t/180 + rot×3) × 0,45`), particules, floaters.
  - Puis le HUD sans zoom : flash, barre de temps (rouge sous 30 %), nom de la caisse, jauge de bonus (arc-en-ciel `hsv(t×200)` au max), « +N % » qui saute, « Série ×N », bannière de palier, compte à rebours (0,9 s en 3 battements de 0,3 s).
  - Écran de fin compact en haut (`50,30 → 270,76`), qui laisse voir le tas.
  - Scissor sur le rectangle de la scène.
  - Texte : `Font.drawInBatch8xOutline` (contour noir, comme le `strokeText` de la maquette), échelle = taille maquette × s / 7, **plancher 1,0 en unités GUI** pour que les petits textes restent lisibles à toutes les échelles.
- **`RecolteSounds`** (comme `FilonsSounds`, `SimpleSoundInstance.forUI`) :
  - prise = `NOTE_BLOCK_PLING` (ou `HARP`), pitch `2^((SCALE[min(streak, 14)] − 12)/12)` : la gamme majeure de 0 à 24 demi-tons tient exactement dans la plage de pitch 0,5–2,0 ;
  - raté = `NOTE_BLOCK_BASS` grave ; rebond = `WOOD_HIT` ; tic = `NOTE_BLOCK_HAT` ;
  - palier = arpège `NOTE_BLOCK_BELL` 0-4-7-12-16 espacé de 60 ms, plus une octave au-dessus pour BONUS MAX ;
  - fin = 0-4-7-12 espacé de 100 ms.
  - **Cadence** : la file temporisée est vidée depuis `render` avec l'horloge `Util.getMillis()` (chaque note part quand son heure est passée), pas depuis `tick()` : le tick client de 50 ms arrondirait 60 ms à 50 ou 100 ms et casserait le rythme de la maquette.

### Intégration dans `DepotBody` (sur le modèle de `MineBody`)
- Le corps passe d'un état statique à une instance : champs `game`, `gameDepot`, `frozen`, `lastFrame`, `scene*`, `pendingPreview`. `state` reste statique, car il est rempli par `receive`.
- `busy()` : jeu en `READY` ou `PLAY`. `escape()` : arrête une partie en cours. `mouseClicked` : avale les clics pendant la partie et pendant le verrou de 0,8 s du résultat. Pas de capture de souris : la caisse suit le curseur, et `mouseX` de `render` est converti en x maquette (borné à la scène).
- `removed()` : une partie **en cours** est abandonnée (comme la mine). Une partie **finie** (`DONE`) garde son résultat (statique : dépôt, prises, ratés, heure de fin) : en rouvrant la fiche du même Dépôt dans les 120 s du départ, on retrouve « Encaisser 17 + 3 ». Au-delà, le résultat est effacé et la fiche dit « Partie expirée : rejoue ». C'est l'écart assumé avec la mine (dont le résultat se perd à la fermeture), pour tenir le critère 6 « résultat de la dernière partie ».
- Pendant la partie, la scène remplace la carte « RÉSERVE ». Hauteur = largeur × 200/320.
- Quitter l'onglet ou ouvrir la fenêtre d'un autre Dépôt arrête la partie, comme pour la mine.
- « Récolter » envoie `COMPTOIR_GAME_START`, puis `game.start()`.
- `upgradeGains` : « Réserve : N caisses (au lieu de M) » et le rythme, comme `MineBody` (« + Contient N »). Le paquet porte `nextReserve`.

### Preuves
- JUnit `RecolteGameTest` :
  - compte à rebours de 0,9 s ;
  - cadence : environ 60 apparitions en 10 s (seed fixe), jamais plus que `MAX_PLAUSIBLE_CATCHES` ;
  - prise au centre ; rebond au bord ; raté au sol ;
  - série et « série perdue » ;
  - paliers déclenchés une seule fois, dans l'ordre, **sur un état posé par `freeze`** (65 et 80 ne sont pas atteignables en vraie partie : dit dans le test) ;
  - bonus plafonné à 40 ;
  - le tas dépasse sa cible puis y revient (ressort) ;
  - zoom : vaut la formule de la maquette, reste 1 pour 45 prises au repos, recule pour un tas forcé (`hx` posé à 120) et ne descend jamais sous 0,62 ;
  - sons : les notes d'un arpège sont datées à 0, 60, 120… ms ;
  - fin à 10 s, verrou de 0,8 s ;
  - `abort` ramène à `IDLE`.
- UiShot, cibles nouvelles :
  - `block:depot-recolte-debut` : `READY`, compte à rebours ;
  - `depot-recolte-milieu` : `PLAY`, environ 22 prises, bannière « Beau tas ! », items en vol ;
  - `depot-recolte-max` : `PLAY`, 45 prises, glow 1, rayons, jauge arc-en-ciel. Plus de « zoom reculé » : à 45 prises, la maquette ne recule pas (zoom calculé 1,17 → 1) ;
  - `depot-recolte-recul` : état posé avec un tas forcé (`hx` 120), pour voir le rendu du recul de caméra tel que la maquette le code ;
  - `depot-recolte-fin` : `DONE` + boutons ;
  - une variante par skin, à une seule échelle : `depot-recolte-ble`, `-brique`, `-pierre`, `-minerai`.
- Tailles par défaut, plus `1553x1011@4` vérifié en premier. Les lignes `!` de `done.txt` à 0 ; chaque image regardée une à une et comparée à la maquette (ouverte dans un navigateur au même état si besoin).

## 7. Critère 6 — Fiche hutte du Dépôt

Nouvelle vue « réserve » de `DepotBody` :
- Carte héros « RÉSERVE · RÉGION » : `stock / plafond caisses`.
  - Sous-titre : « Prochaine dans 1 min 20 », ou en ambre « Réserve pleine : production arrêtée ».
  - Butin, s'il y en a : « + 34 caisses pillées », avec le détail par type au survol.
  - `heroGauge(stock, reserve)`.
- Ligne de deux boutons (`buttonPair`, qui se replie déjà à l'étroit), **comme le demande la fiche (« Récolter » à côté d'« Encaisser »)** : « Récolter » (vert, principal) et « Encaisser N » (sans jouer).
  - « Récolter », au survol : « Attrape les ressources qui tombent pendant 10 s : +1 % de caisses par prise, jusqu'à +40 %. Le jeu ne retire jamais de caisse. »
  - Les deux sont grisés avec un motif court : « Réserve vide », « Pas d'entrepôt », « Entrepôt hors de portée », « Entrepôt plein », « Assaut en cours ».
  - Libellés de repli courts : `List.of("Encaisser N caisses", "Encaisser N", "N")`, comme `MineBody`.
- En dessous, bouton secondaire « Prendre N » (l'existant, vers l'inventaire, à 8 blocs), qui compte aussi le butin.
- Note : rythme du niveau suivant (l'existant) ; la réserve du niveau suivant passe dans `upgradeGains`.
- Résultat (état `DONE`, sous la scène) : « Encaisser 17 + 3 caisses » (bouton vert) / « Rejouer » / « Retour ».
  - Le survol détaille : « 17 de la réserve et 3 de bonus (+23 %) partent à l'entrepôt ; 0,91 reporté à la prochaine collecte. » Et si l'entrepôt est trop petit : « L'entrepôt ne prend que 9 caisses : 8 restent dans la réserve. »
  - Le calcul est fait côté client avec `DepotReserve.cash(stock, carryMilli, bonus, room)`, le même code que le serveur, à partir des champs du paquet. C'est une estimation : le message du serveur donne les chiffres réels (§3).
  - Entrepôt hors de portée : le bouton est grisé « Entrepôt hors de portée », le résultat reste affiché jusqu'à expiration.
- `OpenComptoirPayload` passe de `storage` à `reserve` et gagne :
  - `nextReserve` (plafond du niveau suivant, −1 au max) ;
  - `warehouse` devient un octet `NONE/UNLOADED/READY` ;
  - `room` : `CrateStores.sink(colony).room(crate)`, borné à 9 999, 0 si non `READY` ;
  - `carryMilli` ;
  - `spoils` : le détail par type dans un `int[]` de longueur `Crate.values().length` ;
  - `assault` : booléen.
- Préférence de la mémoire « prix dans le bouton » : il n'y a pas de prix en couronnes ici. Le chiffre des caisses va dans le bouton, ce qui est l'équivalent.

### Preuves
UiShot :
- `comptoir` (réserve à moitié) ;
- `comptoir-pleine` (« production arrêtée ») ;
- `comptoir-nowarehouse` (boutons grisés, motif) ;
- `comptoir-horsportee` (« Entrepôt hors de portée ») ;
- `comptoir-entrepot-plein` (« Entrepôt plein ») ;
- `comptoir-assaut` ;
- `comptoir-butin` ;
- `depot-recolte-fin` (résultat avec reste et report) ;
- `comptoir-caisses`, inchangé.

Tailles : `1553x1011@4`, `1553x1011@2`, `854x480@2`. Zéro ligne `!`, inspection visuelle.

## 8. Critère 7 — Build, JUnit, GameTests, checkEnv

Une tâche lourde à la fois, via `heavy.sh`, dans le worktree :
1. `./gradlew build --console=plain -q` ;
2. `./gradlew test --console=plain` (`DepotReserveTest`, `RecolteGameTest`, plus l'existant) ;
3. `./gradlew runGameTestServer > run/gametest.log 2>&1` (`DepotTests` et tous les autres, en particulier `MineTests` et `WarRulesTests` : rien ne doit régresser) ;
4. client UiShot (avec `.claude/testing.flag`) ;
5. `./gradlew checkEnv --console=plain` : aucun `PROBLÈME`.

Le rapport dira que rien n'a été testé à la main en jeu, notamment le ressenti de la souris, le son, une vraie partie contre un vrai entrepôt MineColonies, et l'encaissement loin de la colonie.

## 9. Ordre d'implémentation (vagues)

1. **Contrats** : `DepotTuning`, `DepotReserve` + JUnit ; constantes et champs réseau.
2. **Serveur** (en série) : réserve et production (`RegionData`, `Regions`, `Config`, toml) → encaissement (`CrateSink`, `CrateStores`, `DepotCollect`, `DepotRegional`) → pillage → `DepotTests`.
3. **Client** (en parallèle du serveur) : `RecolteGame` + JUnit → rendu et sons → fiche (`DepotBody`, `HutBody`, `HutScreen`, mixin, `HutBodies`) → UiShot.
4. **Vérification** : build, tests, GameTests, UiShot (2 tours au plus), checkEnv.

Le découpage en tâches est dans la sortie du workflow ; deux tâches qui peuvent tourner ensemble ne touchent jamais les mêmes fichiers.

## 10. Risques

| Risque | Parade |
|---|---|
| Rendu flottant sous matrice : `GuiGraphics.fill` prend des entiers. | `Canvas` écrit directement des quads flottants dans `RenderType.gui()` (même chemin que `fill`). Repli : grille ×4 sous `scale(¼)`. À valider dès la première capture. |
| Texte trop petit ou trop gros selon l'échelle GUI. | Plancher 1,0 GUI ; captures `@4` et `854x480@2`. |
| Coût de rendu (environ 60 items, plus de 70 particules de confettis, tas de 6 × 7 sprites, cité). | Quelques centaines de quads par image, négligeable. Batch unique `bufferSource` et pas de `flush` par quad. |
| Encaissement impossible loin de la colonie (entrepôt non chargé). | Refus explicite, rien n'est perdu, score gardé 120 s ; parade de fond remontée (question 1). |
| Écart entre `room` et ce que `getRackForStack` accepte vraiment. | `rackRoom` suit les mêmes règles (étagères seules, slot libre requis) ; le serveur range d'abord puis compte (`settle`) ; GameTest avec `RackSink`. Un vrai entrepôt reste à tester en jeu. |
| Défenseur et assaillant de types différents. | Butin rangé dans `spoils` par type (question 2). |
| Assaillant = défenseur (tranche de dev). | Ordre prendre → vider → créditer, GameTest dédié. |
| Fichier de config d'un serveur existant avec `comptoirStorage`. | NeoForge corrige seul. `env/config` mis à jour pour `checkEnv`/`syncEnv`. `launcher/pack/` ne contient pas ce toml (vérifié). |
| Saves existantes : stock au-dessus du nouveau plafond, ou caisses déjà à l'entrepôt. | Stock gardé ; rien n'est retiré à l'entrepôt. |
| Un Dépôt en ruines après un assaut continue-t-il de produire ? `runComptoirs` ne regarde pas `WarRuinsData`. C'était déjà le cas avant. | Hors périmètre, signalé dans le rapport. |
| « Prendre dans l'inventaire » reste possible pendant un assaut (à 8 blocs, sur place). | Conservé tel quel pour la réserve, comme le demande la fiche ; signalé (question 6). |
| `DepotBody` passe d'un état statique à des champs d'instance. | Une seule instance (`HutBodies.DEPOT`), comme `MINE` : sans risque. |
| `HutBody.opened` est un nouveau point d'entrée commun. | Méthode `default` vide : aucun autre corps ne change de comportement. |

## 11. Ce qui n'est PAS fait

- Pas de modèle Blockbench.
- Pas de changement de la mine ni des filons. Rien n'est extrait en commun : `FilonsSounds` et la scène sont trop différents pour qu'un code partagé vaille la peine.
- Pas de chargement forcé de chunk, pas d'autre destination que l'entrepôt (décisions réservées).
- Pas d'équilibrage : tout reste NON VALIDÉ.
- Pas de push ni de PR.

## 12. Questions pour Duncan (non tranchées ici)

1. **Encaisser loin de la colonie** (bloquant pour « de partout »). Les caisses vont aux étagères de l'entrepôt, qui n'existent pour le serveur que si leur chunk est chargé : dans la colonie, ou moins de 10 min après le départ du dernier membre (`loadtime`), et pas tous les chunks (`colonyloadstrictness = 3`). Aujourd'hui, la conception refuse proprement (« Entrepôt hors de portée », rien perdu, score gardé 120 s). Parades possibles, toutes réservées : (a) charger le chunk de l'entrepôt le temps de l'encaissement (touche au chargement MineColonies) ; (b) livraison différée : les caisses encaissées attendent dans un « en route » et rentrent à l'entrepôt dès qu'il est chargé ; (c) une autre destination. Laquelle ?
2. **Butin d'un autre type**. L'assaillant ne produit pas forcément le même type de caisse que le défenseur. La conception range le pillage dans un « butin » par type, à côté de la réserve, hors plafond. Il est encaissé avec la réserve, avec le même bonus, et ses fractions ne sont pas reportées. Le mini-jeu ne montre que les ressources de la colonie. Ça convient ?
3. **Pillage sans Dépôt**. Pendant un assaut, la colonie de l'assaillant est souvent déchargée (il est chez le défenseur) : le repli « dans son entrepôt » perd alors presque toujours tout. La conception le dit exactement dans l'annonce. Faut-il plutôt garder ce butin dans les données de l'assaillant (il le récupérera en construisant un Dépôt), ou le laisser perdu ?
4. **Paliers 65 « DÉMESURÉ » et 80 « LÉGENDAIRE »** : avec la cadence de la maquette (4 → 8 par seconde sur 10 s), il tombe au plus environ 61 ressources. Ces paliers ne s'affichent donc jamais. On les garde tels quels ; faut-il monter la cadence, allonger la partie, ou baisser ces paliers ?
5. **Recul de caméra** : la formule de la maquette (`150/(BOX_H + tas + 40)`) ne descend sous 1 qu'au-delà d'environ 65 prises, inatteignables. La caméra ne recule qu'un instant au dépassement du ressort. On la garde telle quelle ; faut-il la rendre visible (par exemple un seuil plus bas) ?
6. **« Prendre dans l'inventaire »** prend aussi le butin, et reste possible pendant un assaut (sur place, à 8 blocs) puisque la fiche dit « conservé tel quel ». Faut-il le bloquer pendant un assaut, comme l'encaissement ?
7. **Plafonds** : la maquette dit `8/16/28/44/64`, la fiche `48/60/80/120/240`. On suit la fiche. À confirmer en playtest.
8. **Pillage du Dépôt en double** : seul le Dépôt actif (celui dont la position est enregistrée) déclenche le pillage. Un Dépôt en trop qui tombe ne prend rien.

## 13. Bilan de la critique (v1 → v2)

| # | Critique | Suite |
|---|---|---|
| 1, 10 | Encaisser de partout impossible : entrepôt non chargé | **Retenue en partie.** Le constat est juste (`CrateStores.warehouse` exige `isLoaded`, `loadtime = 10`). Comportement sûr ajouté (§3, état `UNLOADED`, message exact, score gardé). La parade de fond est une décision réservée : question 1. |
| 2, 11 | Fiche ouverte à distance sans état | **Retenue.** `HutBody.opened` appelé par `HutScreen.init`, `OPEN` sans portée, état périmé effacé (§3). |
| 3 | `room` surestime (inventaire du bloc de hutte, étagères sans slot libre) | **Retenue.** `rackRoom` aligné sur `getRackForStack` (`getContainers` + `getFreeSlots`, vérifiés par javap), serveur qui range d'abord puis compte (`settle`). Le garde-fou « moins d'une caisse » de la v1 était faux. |
| 4 | `acceptedCatches` refuse au lieu de plafonner | **Retenue.** Calqué sur `MineStock.acceptedHits` : on plafonne (§4). |
| 5 | Pillage vers un entrepôt déchargé : tout perdu | **Retenue.** Message exact, cas GameTest ; question 3. |
| 6 | Assaillant = défenseur | **Retenue.** Ordre prendre → vider → créditer, GameTest. |
| 7 | STARTS jamais vidé ; autre dimension silencieuse | **Retenue.** Nettoyage (succès, refus, déconnexion) ; message pour l'autre dimension. Pas de changement de la mine. |
| 8, 13 | « TAKE pas modifié » contradictoire ; départ permis en assaut contre bouton grisé ; numéros d'action | **Retenue.** TAKE change pour le butin seulement ; départ refusé en assaut ; actions 4/5/6 et routage explicite. |
| 9 | Sons calés sur le tick de 50 ms | **Retenue.** File vidée depuis `render` avec `Util.getMillis()`. |
| 12 | Paliers 65/80 inatteignables | **Retenue comme constat** (calcul refait : ~61 ressources au plus). La maquette est reproduite telle quelle ; changer est réservé : question 4. `MAX_PLAUSIBLE_CATCHES` est maintenant calculé (61). |
| 12 bis | Recul de caméra jamais visible | **Retenue comme constat** (zoom 1,17 à 45 prises, 1,04 à 61). Cible UiShot corrigée, cible `depot-recolte-recul` sur état forcé ; question 5. |
| 14 | « — rien à piller » après un pillage de réserve | **Retenue.** Condition corrigée (§5). |
| 15 | GameTests sur un faux sink, chemin réel jamais exercé | **Retenue en partie.** `RackSink` reproduit la règle des étagères et le cas des piles partielles ; un vrai entrepôt dans un GameTest n'est pas faisable simplement, la limite est dite au rapport. |
| 16 | Réserve du niveau suivant non affichée | **Retenue.** `upgradeGains` + `nextReserve`. |
| 17 | Résultat perdu à la fermeture | **Retenue.** Résultat `DONE` gardé jusqu'à l'expiration des 120 s (§6). |
| 18 | « Récolter » pas à côté d'« Encaisser » | **Retenue.** `buttonPair` Récolter / Encaisser, « Prendre » en dessous (§7). |

Aucune critique n'a été écartée comme fausse : toutes ont été vérifiées dans le code (`CrateStores`, `DepotRegional`, `HutScreen`, `BOWindowMixin`, `MineStock`, `WarAssaults`, `minecolonies-server.toml`, la maquette) et par javap pour l'API des étagères.
