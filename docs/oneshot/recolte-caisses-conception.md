# Conception — La récolte (mini-jeu de collecte du Dépôt régional)

Chantier `recolte-caisses`, branche `feature/recolte-caisses`. Référence : la fiche de cadrage (`.claude/oneshot/recolte-caisses/fiche.md`) et la maquette jouable `mod/docs/maquette-caisses.html`, commitée avec ce document.
Chemins Java relatifs à `mod/src/main/java/fr/kodistan/interregne/`.

## 0. Ce que fait le code aujourd'hui (lu le 2026-12-04)

- `region/Regions.produce` (appelé toutes les 20 ticks par `runComptoirs`) :
  1. vide d'abord `comptoir.stock` vers l'entrepôt (`CrateStores.storeInWarehouse`) ;
  2. range la production directement à l'entrepôt ;
  3. ne garde dans `comptoir.stock` que le surplus, jusqu'à `Config.COMPTOIR_STORAGE` (32) ;
  4. bloque `progress` à un intervalle quand tout est plein.
- `region/RegionData.Comptoir` : `pos`, `level`, `stock`, `progress`, `lastTime`. Ces champs appartiennent à la colonie (clé `dimension#id`), pas au bloc.
- `region/DepotRegional.onAction` : `COMPTOIR_OPEN`, et `COMPTOIR_TAKE` qui met la réserve dans l'inventaire.
  - Portée de 8 blocs pour toutes les actions, permission ACCESS_HUTS.
  - Répond par `sendWindow` → `OpenComptoirPayload`.
- `client/hut/DepotBody` : un état statique (`state`) rempli par `HutBodies.receive`, une carte héros « RÉSERVE » avec sa jauge, le bouton « Prendre N caisses », et l'onglet « Caisses » (stock d'entrepôt).
- Modèle mine : `economy/mine/MineCollect` (STARTS par joueur, horloge murale, `acceptedHits`, une collecte par partie), `MineTuning` (chiffres NON VALIDÉS), `MineStock` (calcul pur, testé en JUnit), `MinePillage` (appelé par `war/WarAssaults.destroyBuilding` l. 1127), `client/hut/MineBody` (le jeu remplace la carte héros, résultat + boutons sous la scène), `client/hut/filons/*` (jeu pur testable, scène, sons UI).
- `war/WarAssaults.hasAssault(colony)` existe et est public.
- Config : `comptoirStorage = 32` est aussi dans `mod/env/config/interregne-server.toml` (l. 287).

## 1. Architecture générale

Trois couches, comme pour la mine : calcul pur (JUnit), serveur (GameTests), client (UiShot).

```
region/
  DepotTuning.java      NOUVEAU  tous les chiffres de La récolte, marqués NON VALIDÉ
  DepotReserve.java     NOUVEAU  arithmétique pure (plafond, production, encaissement avec report, juge de partie)
  DepotCollect.java     NOUVEAU  côté serveur : départ de partie, encaissement, refus en assaut
  DepotPillage.java     NOUVEAU  réserve pillée vers l'assaillant
  CrateSink.java        NOUVEAU  interface « où vont les caisses encaissées » (entrepôt réel ou inventaire de test)
  Regions.java          MODIFIÉ  produce() : réserve seule, plus de rangement auto ; routage des nouvelles actions
  RegionData.java       MODIFIÉ  Comptoir : + carryMilli, + spoils (butin par type) ; save/load
  DepotRegional.java    MODIFIÉ  portée par action, sendWindow enrichi
  CrateStores.java      MODIFIÉ  + warehouseRoom(colony, crate), + sink(colony)
Config.java             MODIFIÉ  comptoirStorage → comptoirReserve "48,60,80,120,240"
network/
  RegionActionPayload   MODIFIÉ  + COMPTOIR_GAME_START, COMPTOIR_CASH, COMPTOIR_CASH_BONUS
  OpenComptoirPayload   MODIFIÉ  + reserve (plafond du niveau), room, carryMilli, spoils, assault
war/WarAssaults.java    MODIFIÉ  pillage de la réserve à côté de MinePillage
client/hut/DepotBody    MODIFIÉ  devient un corps à état (comme MineBody) : jauge, 3 boutons, jeu, résultat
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

Pas de nouveau type de paquet : `RegionActionPayload` a déjà `crate` et `amount`, qui transportent le score. Il suffit donc de nouvelles constantes d'action, sans nouvel enregistrement réseau.

## 2. Critère 1 — La réserve remplace le rangement automatique

### Config
- `Config.COMPTOIR_STORAGE` (IntValue) est remplacé par `COMPTOIR_RESERVE`, une chaîne `comptoirReserve`, défaut `"48,60,80,120,240"`. Commentaire : « Crates a Dépôt régional's reserve holds at levels 1 to 5; production stops when full ».
- Lecture par niveau dans `DepotReserve.cap(level)`, avec `Regions.parseInts` rendu visible au package (le repli est `{48,60,80,120,240}`).
- `mod/env/config/interregne-server.toml` : la ligne `comptoirStorage = 32` est remplacée par `comptoirReserve = "48,60,80,120,240"`. NeoForge corrige seul un fichier de config existant : la clé inconnue est retirée et la nouvelle est ajoutée avec sa valeur par défaut.
- La maquette affiche `8/16/28/44/64`. La fiche, validée plus tard, dit `48/60/80/120/240`, et c'est la fiche qui fait foi.

### Production (`Regions.produce`)
- Supprimé : le bloc « Crates kept inside move to the warehouse » et l'appel `storeInWarehouse(made)`.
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

### Destination (`CrateSink`)
`interface CrateSink { int room(Crate); int store(Crate, int); }`
- En jeu : `CrateStores.sink(colony)`.
  - `room` additionne, sur `warehouse.getItemHandlerCap()` (toutes les étagères), la place pour ce type de caisse : un slot vide vaut `STACK_SIZE` (16), un slot du même type vaut `16 − count`.
  - `store` = `storeInWarehouse` existant.
  - Sans entrepôt chargé, `room = 0`.
- En GameTest : un `ItemStackHandler(n)` réel avec de vraies `ItemStack` de caisses. « Entrepôt plein » = un handler plein.
- Garde-fou si `store` range moins que `sent` (écart entre la somme des slots et `getRackForStack`) :
  - `base = min(stock, stored × 100 / (100 + p))`, bonus = `stored − base`, report inchangé ;
  - cela donne au plus moins d'une caisse en trop, et c'est journalisé en `debug`.

### Côté serveur (`DepotCollect.onAction`, branché par `Regions.onAction`)
- Actions `COMPTOIR_GAME_START`, `COMPTOIR_CASH` (sans jouer), `COMPTOIR_CASH_BONUS` (`amount` = prises, `crate` = ressources tombées).
- Portée : `DepotTuning.COLLECT_REACH = 0`, donc de partout. `DepotRegional.onAction` garde ses 8 blocs pour `OPEN` et `TAKE` seulement.
- Colonie retrouvée par `DepotRegional.ownerOf(level, pos)` et permission ACCESS_HUTS, avec un message rouge si elle manque (comme la mine).
- Assaut : critère 4.
- Encaissement :
  - `DepotReserve.cash` sur la réserve de la colonie, puis `sink.store`, puis mise à jour `stock`/`carryMilli` et `data.touch()` ;
  - message doré : « 20 caisses de bois envoyées à l'entrepôt (dont 3 de bonus de la récolte). », plus le reste éventuel : « L'entrepôt est plein : 7 caisses restent dans la réserve. » ;
  - erreurs : « Réserve vide. », « Pas d'entrepôt : les caisses attendent dans la réserve. » ;
  - puis `sendWindow` pour rafraîchir la fiche.
- Le butin (`spoils`) est encaissé dans le même geste, type par type et avec le même pourcentage. Ses fractions ne sont pas reportées (voir questions).
- « Prendre dans l'inventaire » (`COMPTOIR_TAKE`) : son code n'est pas modifié. Il prend aussi le butin après la réserve propre, sinon ce butin ne sortirait jamais de l'inventaire du Dépôt (voir questions).

### Preuves
- JUnit : `cash` sans bonus, avec bonus, report qui s'accumule et redevient une caisse, room = 0, room partielle (les deux exemples ci-dessus), stock 0, bonus 40 %.
- GameTest `DepotTests.cashWithAndWithoutBonus` : sink de 27 slots, réserve 17.
  - Sans bonus : 17 rangées, réserve 0, report 0.
  - Réserve 17 et 23 % : 20 rangées, report 910.
  - Second encaissement avec un report qui passe 1000 : une caisse de plus.
- GameTest `DepotTests.fullWarehouseKeepsTheRest` : sink presque plein, room = 9. On vérifie que `stored = sent ≤ 9`, que la réserve garde le reste et que rien n'est perdu.

## 4. Critère 3 — Bonus contrôlé par le serveur

`DepotTuning` (en tête : « NON VALIDÉ par Duncan (2026-12-04) ») :
- `GAME_SECONDS = 10`, `READY_SECONDS = 0.9` ;
- `BONUS_PER_CATCH = 1`, `BONUS_MAX = 40` ;
- `RATE0 = 4`, `RATE1 = 8`, `FALL0 = 70`, `FALL1 = 140` : ce sont les chiffres du jeu, que le client lit ici ;
- `MAX_PLAUSIBLE_CATCHES = 60` : intégrale de la cadence 4 → 8 sur 10 s, soit au plus 60 ressources lâchées ;
- `GAME_MIN_MS = GAME_SECONDS × 1000` (le compte à rebours de 0,9 s sert de marge réseau, comme `MineTuning.GAME_MIN_MS`), `GAME_MAX_MS = 120 000` ;
- `COLLECT_REACH = 0`, `CASH_DURING_ASSAULT = false`, `PILLAGE_PERCENT = 100` ;
- `bonusPercent(catches) = max(0, min(BONUS_MAX, catches × BONUS_PER_CATCH))`.

`DepotReserve.acceptedCatches(elapsedMs, catches, missed)` :
- −1 hors [MIN, MAX], si `catches < 0` ou `missed < 0`, ou si `catches + missed > MAX_PLAUSIBLE_CATCHES + 2` (marge d'arrondi des apparitions) ;
- sinon `min(catches, MAX_PLAUSIBLE_CATCHES)`.

`DepotCollect` garde `STARTS : Map<UUID, Start(BlockPos depot, long millis)>`, l'horloge murale `Util.getMillis()`, exactement comme `MineCollect`. Le départ est retiré après un encaissement bonus réussi : une partie vaut un encaissement. Une partie refusée donne : « Cette partie de la récolte n'est plus valable : rejoue, ou encaisse sans jouer. »

### Preuves
- JUnit `DepotReserveTest` :
  - `acceptedCatches` : trop court, trop vieux, négatif, triché (500 → 60), normal ;
  - `bonusPercent` : 0, 23, 40, 60 → 40.
- GameTest `DepotTests.serverJudgesTheGame`. Il passe par une méthode package `DepotCollect.judge(start, nowMs, catches, missed)`, qui évite d'attendre 10 s réelles dans le GameTest :
  - score triché ramené au plafond (bonus 40 %) ;
  - partie trop courte refusée (rien ne bouge dans la réserve) ;
  - partie expirée refusée ;
  - pas de départ enregistré : refusée ;
  - partie d'un autre Dépôt : refusée.

## 5. Critère 4 — Assaut

- Encaisser (avec ou sans jeu) pendant `WarAssaults.hasAssault(colony)` → message rouge `DepotCollect.ASSAULT` : « Assaut en cours : les caisses restent dans la réserve jusqu'à la fin de l'assaut. »
- Le départ de partie reste permis : jouer ne sert à rien tant que l'encaissement est refusé, et le bouton grisé l'indique.
- `DepotPillage.pillage(RegionData data, IColony defender, IColony attacker, @Nullable Comptoir attackerDepot, CrateSink attackerWarehouse) → Pillage(taken, toReserve, toWarehouse, lost)` :
  - `taken` = stock du défenseur × `PILLAGE_PERCENT` / 100, plus tout son butin ; le report du défenseur est remis à 0 ;
  - si l'assaillant a un Dépôt, tout va dans `attackerDepot.spoils[type]`, hors plafond. Si le type est celui de l'assaillant, on pourrait l'ajouter à `stock`, mais alors il compterait dans le plafond. On met donc **toujours** le pillage dans `spoils`, ce qui garde « hors plafond » simple et visible ;
  - sinon on range dans l'entrepôt de l'assaillant (`sink.store`), le reste est perdu.
- Branchement dans `WarAssaults.destroyBuilding`, juste après `MinePillage` :
  - condition : `building instanceof BuildingDepotRegional && hut.equals(data.comptoir(defender).pos)`, pour qu'un Dépôt en double ne pille pas deux fois ;
  - la surcharge monde de `DepotPillage` trouve `DepotRegional.of(attacker)` et `CrateStores.sink(attacker)`.
- Message ajouté à l'annonce existante :
  - « — réserve du Dépôt pillée : 34 caisses de bois vers la réserve de Brumeval » ;
  - ou « … vers l'entrepôt de Brumeval (12 perdues) » ;
  - ou « … perdues (pas de Dépôt ni d'entrepôt) ».
- Ce sont des caisses et pas des couronnes : `assault.loot` et `assault.pillaged` ne bougent pas (sinon le calcul du plafond de butin en couronnes, l. 1077, serait faussé).

### Preuves
GameTest `DepotTests.anAssaultPillagesTheReserve`, avec trois cas :
- l'assaillant a un Comptoir : tout va dans `spoils`, même au-delà de son plafond ;
- pas de Dépôt, sink de 2 slots : 32 rangées, le reste perdu ;
- ni l'un ni l'autre : tout est perdu.

On vérifie aussi que la réserve du défenseur est vide et son report à 0.

## 6. Critère 5 — Le mini-jeu en Java (`client/hut/recolte/`)

### Découpage
- **`RecolteGame`** (sans Minecraft, testé en JUnit comme `FilonsGame`), sur le repère de la maquette, 320 × 200 :
  - états `IDLE`, `READY`, `PLAY`, `DONE` ;
  - `update(dt)` borné à 0,05 s ;
  - `moveTo(mouseX)` : caisse qui suit avec inertie (`bx += (tx − bx) × min(1, dt × 16)`), et compensation du recul de caméra (`worldX = (mouseX − W/2 × (1 − zoom)) / zoom`) ;
  - apparitions `spawnItem(p)` : dispersion `60 + 140 p` autour de la précédente, chute `FALL0 → FALL1`, gravité 60, dérive, rotation ;
  - prise si `|dx| < BOX_W/2 − 3` au passage du rebord ; rebond (`vy = −60`, `vx = ±70`) si `|dx| < BOX_W/2 + 4` ;
  - raté au sol (`GROUND = 176`), avec « série perdue » si la série était ≥ 5 ;
  - séries et paliers `MILESTONES` (10, 20, 30, 40 max, 50, 65, 80) ;
  - ressort du tas (`hv += ((target − hx) × 220 − hv × 14) × dt`, `heapHeight(n) = 5 + 3,3 n^0,76`), écrasement, tremblement, flash, punch, glow, zoom (`min(1, 150/(BOX_H + hx + 40))`, borné à 0,62) ;
  - particules (étoiles 35 %), floaters (« +1 % », « Série ×N ! »), bannière (1,6 s), confettis de fin ;
  - événements de son mis en file (`catch(streak)`, `miss`, `bonk`, `tick`, `milestone(max)`, `end`) que `DepotBody` vide vers `RecolteSounds`. Le jeu reste donc pur ;
  - `freeze(state, caught, missed, best, t, …)` pour UiShot ;
  - `Random` injecté.
- **`Canvas`** : petite aide au-dessus de `PoseStack`, qui garde les unités de la maquette.
  - `push/translate/rotate/scale/pop`, `rect(x, y, w, h, argb)` en flottants (via `pose().translate` + `fill` sur une grille ×4, ou par un `VertexConsumer` direct sur `RenderType.gui()` pour les sous-pixels), `triangle`/`poly` (toits, fanions, tas en Bézier échantillonnée en 12 segments, rayons dorés, étoiles), gradient vertical (`fillGradient`), alpha global.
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
  - fin = 0-4-7-12 espacé de 100 ms. File temporisée jouée par `tick()`.

### Intégration dans `DepotBody` (sur le modèle de `MineBody`)
- Le corps passe d'un état statique à une instance : champs `game`, `gameDepot`, `frozen`, `lastFrame`, `scene*`, `pendingPreview`. `state` reste statique, car il est rempli par `receive`.
- `busy()` : jeu non `IDLE`. `escape()` : arrête la partie. `removed()` : abandon. `mouseClicked` : avale les clics pendant la partie et pendant le verrou de 0,8 s du résultat. Pas de capture de souris : la caisse suit le curseur, et `mouseX` de `render` est converti en x maquette (borné à la scène).
- Pendant la partie, la scène remplace la carte « RÉSERVE ». Hauteur = largeur × 200/320.
- Quitter l'onglet ou ouvrir la fenêtre d'un autre Dépôt arrête la partie, comme pour la mine.
- « Récolter » envoie `COMPTOIR_GAME_START`, puis `game.start()`.

### Preuves
- JUnit `RecolteGameTest` :
  - compte à rebours de 0,9 s ;
  - cadence : environ 60 apparitions en 10 s (seed fixe) ;
  - prise au centre ; rebond au bord ; raté au sol ;
  - série et « série perdue » ;
  - paliers déclenchés une seule fois, dans l'ordre ;
  - bonus plafonné à 40 ;
  - le tas dépasse sa cible puis y revient (ressort) ;
  - le zoom ne descend pas sous 0,62 ;
  - fin à 10 s, verrou de 0,8 s ;
  - `abort` ramène à `IDLE`.
- UiShot, cibles nouvelles :
  - `block:depot-recolte-debut` : `READY`, compte à rebours ;
  - `depot-recolte-milieu` : `PLAY`, environ 22 prises, bannière « Beau tas ! », items en vol ;
  - `depot-recolte-max` : `PLAY`, 45 prises, glow 1, rayons, jauge arc-en-ciel, zoom reculé ;
  - `depot-recolte-fin` : `DONE` + boutons ;
  - une variante par skin, à une seule échelle : `depot-recolte-ble`, `-brique`, `-pierre`, `-minerai`.
- Tailles par défaut, plus `1553x1011@4` vérifié en premier. Les lignes `!` de `done.txt` à 0 ; chaque image regardée une à une et comparée à la maquette (ouverte dans un navigateur au même état si besoin).

## 7. Critère 6 — Fiche hutte du Dépôt

Nouvelle vue « réserve » de `DepotBody` :
- Carte héros « RÉSERVE · RÉGION » : `stock / plafond caisses`.
  - Sous-titre : « Prochaine dans 1 min 20 », ou en ambre « Réserve pleine : production arrêtée ».
  - Butin, s'il y en a : « + 34 caisses pillées », avec le détail par type au survol.
  - `heroGauge(stock, reserve)`.
- Bouton principal « Récolter » (`bigButton`). Au survol, la règle courte : « Attrape les ressources qui tombent pendant 10 s : +1 % de caisses par prise, jusqu'à +40 %. Le jeu ne retire jamais de caisse. »
  - Grisé avec un motif court : « Réserve vide », « Pas d'entrepôt », « Entrepôt plein », « Assaut en cours ».
- Ligne de deux boutons (`buttonPair`, qui se replie déjà à l'étroit) : « Encaisser sans jouer (N) » et « Prendre (N) » (l'existant, vers l'inventaire).
  - Libellés de repli courts : `List.of("Encaisser N caisses", "Encaisser N", "N")`, comme `MineBody`.
- Note : rythme du niveau suivant (l'existant).
- Résultat (état `DONE`, sous la scène) : « Encaisser 17 + 3 caisses » (bouton vert) / « Rejouer » / « Retour ».
  - Le survol détaille : « 17 de la réserve et 3 de bonus (+23 %) partent à l'entrepôt ; 0,91 reporté à la prochaine collecte. » Et si l'entrepôt est trop petit : « L'entrepôt ne prend que 9 caisses : 8 restent dans la réserve. »
  - Le calcul est fait côté client avec `DepotReserve.cash(stock, carryMilli, bonus, room)`, le même code que le serveur, à partir des champs du paquet.
- `OpenComptoirPayload` passe de `storage` à `reserve` et gagne :
  - `room` : `CrateStores.sink(colony).room(crate)`, borné à 9 999 ;
  - `carryMilli` ;
  - `spoils` : total des caisses pillées ; le détail par type dans un `int[]` de longueur `Crate.values().length` ;
  - `assault` : booléen.
- Préférence de la mémoire « prix dans le bouton » : il n'y a pas de prix en couronnes ici. Le chiffre des caisses va dans le bouton, ce qui est l'équivalent.

### Preuves
UiShot :
- `comptoir` (réserve à moitié) ;
- `comptoir-pleine` (« production arrêtée ») ;
- `comptoir-nowarehouse` (boutons grisés, motif) ;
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

Le rapport dira que rien n'a été testé à la main en jeu, notamment le ressenti de la souris, le son et une vraie partie contre un vrai entrepôt MineColonies.

## 9. Ordre d'implémentation proposé (vagues)

1. **Serveur pur** : `DepotTuning`, `DepotReserve` + JUnit, Config + toml.
2. **Serveur monde** : `RegionData` (carry, spoils, NBT rétrocompatible : clés absentes → 0), `Regions.produce`, `CrateSink`/`CrateStores`, `DepotCollect`, payloads, `DepotPillage` + `WarAssaults`, puis `DepotTests`.
3. **Client jeu** : `recolte/*` + `RecolteGameTest`.
4. **Client fiche** : `DepotBody`, `HutBodies`, `UiScenarios`, `outils-de-test.md`.
5. **Vérification** : build, tests, GameTests, UiShot (2 tours au plus), checkEnv.

Les vagues 2 et 3 sont indépendantes (le contrat commun est `DepotTuning` + `DepotReserve`) et peuvent être faites en parallèle par deux agents, sans tâche lourde simultanée.

## 10. Risques

| Risque | Parade |
|---|---|
| Rendu flottant sous matrice : `GuiGraphics.fill` prend des entiers. | `Canvas` écrit directement des quads flottants dans `RenderType.gui()` (même chemin que `fill`). Repli : grille ×4 sous `scale(¼)`. À valider dès la vague 3 par une capture. |
| Texte trop petit ou trop gros selon l'échelle GUI. | Plancher 1,0 GUI ; captures `@4` et `854x480@2`. |
| Coût de rendu (environ 60 items, plus de 70 particules de confettis, tas de 6 × 7 sprites, cité). | Quelques centaines de quads par image, négligeable. Batch unique `bufferSource` et pas de `flush` par quad. |
| Écart entre `room` (somme des slots) et `getRackForStack` (étagères acceptées). | Garde-fou de §3 (au plus moins d'une caisse) ; GameTest sur sink réel ; un vrai entrepôt reste à tester en jeu. |
| Défenseur et assaillant de types différents. | Butin rangé dans `spoils` par type (voir questions). |
| Fichier de config d'un serveur existant avec `comptoirStorage`. | NeoForge corrige seul. `env/config` mis à jour pour `checkEnv`/`syncEnv`. `launcher/pack/` ne contient pas ce toml (vérifié). |
| Saves existantes : stock au-dessus du nouveau plafond, ou caisses déjà à l'entrepôt. | Stock gardé ; rien n'est retiré à l'entrepôt. |
| Un Dépôt en ruines après un assaut continue-t-il de produire ? `runComptoirs` ne regarde pas `WarRuinsData`. C'était déjà le cas avant. | Hors périmètre, signalé dans le rapport. |
| « Prendre dans l'inventaire » reste possible pendant un assaut (à 8 blocs, sur place). | Conservé tel quel, comme le demande la fiche ; signalé (voir questions). |
| `DepotBody` passe d'un état statique à des champs d'instance. | Une seule instance (`HutBodies.DEPOT`), comme `MINE` : sans risque. |

## 11. Ce qui n'est PAS fait

- Pas de modèle Blockbench.
- Pas de changement de la mine ni des filons. Rien n'est extrait en commun : `FilonsSounds` et la scène sont trop différents pour qu'un code partagé vaille la peine.
- Pas d'équilibrage : tout reste NON VALIDÉ.
- Pas de push ni de PR.

## 12. Questions pour Duncan (non tranchées ici)

1. **Butin d'un autre type**. L'assaillant ne produit pas forcément le même type de caisse que le défenseur. La conception range le pillage dans un « butin » par type, à côté de la réserve, hors plafond. Il est encaissé avec la réserve, avec le même bonus, et ses fractions ne sont pas reportées. Le mini-jeu ne montre que les ressources de la colonie. Ça convient ?
2. **« Prendre dans l'inventaire »** prend aussi le butin, et reste possible pendant un assaut (sur place, à 8 blocs) puisque la fiche dit « conservé tel quel ». Faut-il le bloquer pendant un assaut, comme l'encaissement ?
3. **Plafonds** : la maquette dit `8/16/28/44/64`, la fiche `48/60/80/120/240`. On suit la fiche. À confirmer en playtest.
4. **Pillage du Dépôt en double** : seul le Dépôt actif (celui dont la position est enregistrée) déclenche le pillage. Un Dépôt en trop qui tombe ne prend rien.
