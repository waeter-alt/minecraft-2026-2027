# Conception du chantier /oneshot `mode-pvp` : clore T4, puis T5 à T12

Écrit le 2026-12-03 par l'agent concepteur, à partir de la fiche `.claude/oneshot/mode-pvp/fiche.md`, de `mod/docs/mode-pvp.md` (la spécification, « la spéc » plus bas) et de `mod/docs/passation-arenes-pvp.md` (« la passation »). Exploration faite en lecture seule sur `feature/mode-pvp` (HEAD `c292ab4d`).

Ce document ne refait pas la spéc : il dit **comment** chaque tâche s'y prend dans le code tel qu'il est, **quels fichiers** elle touche, **où** sont les points de branchement demandés par Duncan, **ce qui peut casser**, et **comment chaque critère du « fini » sera prouvé**. En cas de désaccord, la fiche prime sur la spéc, et la spéc sur ce document.

---

## 0. État de départ (constaté dans le code)

- Paquet serveur `fr.kodistan.interregne.arena` : 24 classes (sessions, sauvegarde, mort, camps, score, import, rotation…). Client : `client/arena/` (`ClientArena`, `ArenaRespawnScreen`, `ArenaDeathCamera`, `ArenaActivitySender`).
- Réseau d'arène : `arena/ArenaNetwork` enregistre `ArenaDeathPayload`, `ArenaCampsPayload`, `ArenaEventPayload` (vers le client) et `ArenaSpawnChoicePayload`, `ArenaActivityPayload` (vers le serveur).
- T4 : `ArenaScore` (logique pure) et `ArenaScoring` (branchement) sont faits. L'activité vient déjà d'un paquet client (`ArenaActivitySender` : déplacement, saut, attaque, utilisation, rotation de la **caméra**, au plus une fois par seconde), d'un coup donné, et de la rotation vue par le serveur. Une poussée n'est plus une activité. `ArenaEventPayload` porte `paid` et la série réelle ; `ClientArena` garde l'heure de réception et vide ses événements à la sortie. `newOpening()` est appelé au changement de jour. GameTest `ArenaIdleTests.aVictimWhoStandsStillAndIsPushedPaysNothing` existe.
- Config : la section `arena` contient déjà tous les montants d'Influence du §8 de la spéc, **avec les valeurs du §8** (kill 5, première goutte 5, double/triple/quadra/penta 3/6/10/20, série 2, shutdown 8, renfort 2, objectif 5). Les réglages des lots 2-3 (munitions, bonus, batte, renforts, largage) n'existent pas encore.
- Kit : `ArenaSessions.giveBaseKit` en dur ; le bouton « Changer de kit » de `ArenaRespawnScreen` est grisé.
- `ArenaDefinition` lit déjà `guichets`, `socles` (types `cristal_petit|cristal_gros|bonus_petit|bonus_gros`), `zonesLargage`, `type` (`fermee|ouverte`), `bienvenue`.
- Musique : `MusicSource` = CITY, COLONY, SURVIVAL ; `ZoneTracker.update(...)` n'a pas de notion d'arène. `MusicPack` active `interregne/musiques/` s'il a un `pack.mcmeta`.
- HUD : `client/hud/InterregneHud` enregistre ses couches au-dessus de `VanillaGuiLayers.HOTBAR` ; rien n'y est masqué en arène.
- Troupes de guerre : `EntLegionnaire`/`EntArcher` héritent d'`AssaultTroop extends AbstractEntityMinecoloniesRaider` : **interdites dans l'arène**. Leur rendu `WarRenderers.TroopModel<T extends AssaultTroop>` est lié à cette classe ; les fichiers GeckoLib (`geo/entity/legionnaire_N.geo.json`, `archere_N`, `textures/entity/war/…`, `animations/entity/….animation.json`) sont réutilisables.
- Influence : `politics/Influence` a `get`, `add`, `remove` (plafonne à zéro, ne refuse jamais) ; **pas de `tryRemove`**.
- Prix dans le bouton : modèle existant dans `client/BuildWindowPricing.priceButton` et `Ui.priceLine` (feedback « price in button »).
- Clips de l'annonceuse : `atelier/arenePVP/sorted/` (dossier principal du dépôt uniquement, ignoré par git, ligne `atelier/arenePVP/` du `.gitignore`). Un dossier par phrase, `index.json`. Pas de dossier « penta ». ffmpeg est installé sur la machine (WinGet).
- Instance du launcher : Prism portable, installée par `launcher/scripts/prepare-instance.ps1` dans `<PrismDir>/instances/Interregne/` (sur la machine de Duncan, une telle instance existe ; son chemin ne doit **jamais** être écrit dans un fichier versionné).

---

## 1. Architecture d'ensemble

### 1.1 Découpage serveur / client

Tout reste dans les deux paquets existants. Nouvelles classes principales :

| Côté | Classe | Rôle |
|---|---|---|
| serveur | `arena/ArenaKits` | chargeur des kits (`AddReloadListenerEvent`, `data/interregne/arene_kit/*.json`) + logique pure de parsing (`ArenaKit.parse`) |
| serveur | `arena/ArenaKit` (record) | nom, icône, prix, ordre, munition (`objet`, `depart`, `plafond`) ou mode « recharge », liste d'objets par case |
| serveur | `arena/ArenaLoadout` | session de kit d'un joueur : kit choisi, kits achetés pour la session, dernier changement au guichet ; donne le kit (entrée, réapparition), conversion des munitions au changement |
| serveur | `arena/ArenaAmmo` (pur) | compte, plafond, part lâchée, conversion entre kits, réduction de recharge pour les kits de mêlée |
| serveur | `arena/ArenaPickups` | état des socles de l'arène ouverte (contenu, rareté, prochain retour, socle doré), ramassage au passage, tirage du socle doré |
| serveur | `arena/ArenaBonuses` | Hâte, Bond, Rage, Bouclier : modificateurs d'attributs à identifiants fixes, minuteurs, retrait garanti (fin, mort d'arène, sortie) |
| serveur | `arena/RageScale` (pur) | taille visée plafonnée par la hauteur libre |
| serveur | `arena/BatKnockback` (pur) | formule de recul |
| serveur | `arena/ArenaBat` | logique de la batte (mise de côté, 30 s, un coup, arrêt sur image) |
| serveur | `arena/ArenaAirdrops` | minuterie, annonce, colonne de lumière, descente, ouverture 3 s interrompue par un coup |
| serveur | `arena/ArenaHud` | envoi de `ArenaStatePayload` (munitions, bonus, batte, Influence de session, série) à chaque changement |
| serveur | `arena/ArenaRegistries` | `DeferredRegister` des blocs, entités de bloc, objets, entités et sons de l'arène (même modèle que `war/WarEntities`, `war/WarSounds`) |
| serveur | `arena/entity/ArenaVendor`, `ArenaSoldier`, `ArenaArcher`, `ArenaBannerEntity`, `ArenaCrateEntity` | entités à nous (`PathfinderMob` / `Entity`), **aucune** classe MineColonies dans leur hiérarchie |
| serveur | `arena/block/ArenaPedestalBlock` + `ArenaPedestalBlockEntity` | socle |
| serveur | `arena/item/ArenaBatItem`, `ArenaBannerItem`, `ArenaCrystalItem` | objets d'arène |
| client | `client/arena/ArenaHudLayer` | toutes les couches du HUD PvP |
| client | `client/arena/Announcer` (+ `AnnouncerKeys` pur) | file d'annonces centrales, choix du clip, son si l'événement existe |
| client | `client/arena/ArenaKitScreen` | menu des kits (guichet et écran de réapparition) |
| client | `client/arena/ArenaRenderers` | `PedestalRenderer`, `VendorRenderer`, `ArenaTroopRenderer`, rendu bannière et coffre |
| client | `client/arena/AnnouncerPack` | active `interregne/annonceuse/` comme `MusicPack` active les musiques |

Pourquoi des classes séparées plutôt que tout dans `ArenaSessions` (déjà 1 141 lignes) : chaque tâche du workflow touche ses fichiers à elle, ce qui limite les conflits entre vagues et garde `ArenaSessions` (la partie la plus sensible, l'inventaire) quasiment intacte. `ArenaSessions` ne reçoit que des **appels de nettoyage** à la sortie et à la mort (voir 1.3).

### 1.2 Flux réseau

| Paquet | Sens | Contenu | Tâche |
|---|---|---|---|
| `ArenaEventPayload` (existe) | → clients de la dimension | kill, première goutte, shutdown | T4 (fait), lu par T5/T6 |
| `ArenaEnterPayload` (nouveau) | → joueur | id et nom de l'arène, type, à l'entrée | T5 (nom en grand), T6 (point de voix d'entrée), T6 musique |
| `ArenaStatePayload` (nouveau) | → joueur | munition (objet, nombre, plafond, mode recharge), série, Influence de la session, bonus actifs (type, fin en ticks), batte (fin en ticks), kit courant | T5 (squelette, munitions/série/Influence), enrichi par T8-T10 |
| `ArenaKitsPayload` (nouveau) | → joueur | liste des kits (id, nom, icône, prix, objets principaux), kits achetés, kit courant, solde d'Influence, contexte (réapparition ou guichet), délai restant | T7 |
| `ArenaKitChoicePayload` (nouveau) | → serveur | id du kit voulu | T7 |
| `ArenaBatHitPayload` (nouveau) | → frappeur et victime | arrêt sur image (4 ticks) | T10 |
| `ArenaCrowdPayload` (facultatif) | — | inutile : la foule se joue côté client à la réception d'un `ArenaEventPayload` | — |

Le client n'est jamais cru : achat, changement de kit, ramassage, ouverture de coffre sont décidés par le serveur.

### 1.3 Nettoyage garanti (invariant du lot 1 à préserver)

La sortie d'arène doit rester sans perte ni duplication. Règle pour tout ajout des lots 2-4 :
- **tout modificateur d'attribut** a un identifiant fixe `interregne:arene_<nom>` et est retiré par `ArenaBonuses.clear(player)` ;
- `ArenaBonuses.clear`, `ArenaBat.clear`, `ArenaLoadout.forget`, `ArenaReinforcements.dismiss(owner)` sont appelés depuis **une seule** méthode `ArenaSessions.cleanupArenaState(player)` (nouvelle), invoquée dans la sortie (étape 2, chaque appel dans son propre `try`, comme les autres étapes indépendantes) et à l'entrée en état « mort d'arène » (`ArenaDeath`, là où le kit est retiré) ;
- l'objet mis de côté par la batte vit dans la session (`ArenaBat`), jamais dans l'inventaire de survie, et est simplement oublié à la sortie (il est du kit).

C'est le seul point où les nouvelles tâches touchent `ArenaSessions`/`ArenaDeath`, et chaque tâche ajoute son appel au même endroit. Les GameTests de sortie existants (`ArenaSessionTests`) doivent rester verts à chaque vague.

---

## 2. T4 : clore le score (annexe A)

### 2.1 Ce qui reste, concrètement

| Annexe A | État constaté | Reste à faire |
|---|---|---|
| 1. Activité faussée par Shoulder Surfing | paquet `ArenaActivityPayload` envoyé par `ArenaActivitySender` (entrées + rotation de la caméra) | **ajouter les entrées vues par le serveur** pour ne pas dépendre que du paquet : saut (`LivingEvent.LivingJumpEvent`), changement d'emplacement de la barre (comparaison de `getInventory().selected` à chaque tick dans `ArenaScoring.onServerTick`), utilisation d'objet (`LivingEntityUseItemEvent.Start`, `PlayerInteractEvent.RightClickItem/RightClickBlock/LeftClickBlock`). Chaque écouteur appelle `ArenaScoring.active(player)` (ignoré pour un mort d'arène, déjà le cas) |
| 2. Contournement par collision | le déplacement n'est plus une activité ; la collision ne change ni la caméra ni les entrées | rien dans le code ; **preuve** à ajouter (2.2) |
| 3. Première goutte au changement de jour | `newOpening()` appelé par `ArenaRuntime.update` | rien |
| 4. `HURT_UNTIL` | retiré | rien |
| 5. Tout `OwnableEntity` = renfort | ouvert | traité en **T11** (`byReinforcement` et `ArenaCombat` ne reconnaissent que `ArenaSoldier`/`ArenaArcher`) |
| 6. Paiement et série dans le paquet, vidage client | fait | rien |
| 7. PROXY protocol, ULA | ULA fait ; PROXY non | **documenter** (2.3) |

### 2.2 Preuves de T4

- **JUnit** (`ArenaScoringActivityTest`, compléter) : la rotation serveur seule compte, la position seule ne compte pas (existe) ; nouveau cas « un tick où seul l'emplacement de la barre change → actif » (extraire la comparaison dans une méthode pure `ArenaScoring.slotChanged(before, after)`).
- **GameTest** nouveau dans `ArenaIdleTests` : `aStillVictimWhoLooksAroundPays` — victime factice immobile 35 s, qui « regarde autour d'elle » **sans bouger la rotation du corps vue par le serveur** : le test appelle toutes les 20 ticks le chemin serveur du paquet (`ArenaScoring.onClientActivity` via une surcharge package-visible `clientActivity(ServerPlayer)`, puisqu'un joueur factice ne peut pas envoyer de paquet), puis elle est tuée → kill **payé** (Influence du tueur augmentée de `influenceKill`, `paid=true`). Témoin dans le même test : une seconde victime sans activité → `IDLE_VICTIM`, rien.
- **GameTest** `aStillVictimWhoJumpsPays` : saut forcé (`jumpFromGround()` + événement) toutes les 10 s → payé. Prouve le chemin « entrées serveur » sans paquet.
- Le GameTest existant de la poussée reste (point 2) ; on y ajoute une seconde poussée **pendant** le paquet d'activité du pousseur pour vérifier que l'activité de l'un ne se reporte pas sur l'autre.
- `./gradlew runGameTestServer` complet, et lecture du journal : les erreurs logguées (`domum_ornamentum`, écouteur d'effet cassé) sont classées « attendue par un test » ou « à corriger » dans le rapport.

### 2.3 Point 7 documenté

Paragraphe à ajouter dans `mode-pvp.md` 3.8 (« Adresse IP ») et dans la passation §6 : derrière playit.gg, toutes les connexions arrivent d'une adresse locale ; la garde « même IP » est alors **inopérante par construction**. La réparer demanderait le PROXY protocol (playit le propose, Minecraft/NeoForge ne le lit pas sans mod) : hors périmètre, à décider si le serveur de Luca passe par le tunnel en production. **Aucun refus d'entrée par IP** (décision de Duncan) : on ne touche pas à l'entrée.

---

## 3. T5 : HUD PvP de base

### 3.1 Couches

`client/arena/ArenaHudLayer`, enregistrée dans `RegisterGuiLayersEvent` (comme `InterregneHud.onRegisterLayers`). Une seule couche `interregne:arena_hud` au-dessus de `VanillaGuiLayers.HOTBAR`, qui dessine dans l'ordre :

| Élément | Source des données | Place |
|---|---|---|
| Nom de l'arène en grand (entrée) | `ArenaEnterPayload` | centre, 3 s, zoom puis fondu (même animation que les annonces) |
| Annonces | `Announcer` (file alimentée par `ClientArena.onEvent`) | centre ; zoom à l'entrée, 2 s, fondu ; une à la fois, file FIFO |
| Fil des kills | `ClientArena.events()` (heure de réception) | haut droit, **sous** les rangées d'effets vanilla (0, 1 ou 2 rangées, recalculées à chaque image depuis `player.getActiveEffects()` : bénéfiques / néfastes, visibles) ; 5 lignes, 6 s ; soi en or, sa colonie en couleur de colonie (`ClientColonyColors`), autres en blanc ; kill non payé en grisé avec une petite icône « 0 » |
| Munitions | `ArenaStatePayload` | bas droit ; icône de la munition + `n/plafond`, rouge sous 20 % ; kit de mêlée : icône de recharge, pas de chiffre |
| Série | `ArenaStatePayload` | au-dessus des munitions |
| Bonus actifs | `ArenaStatePayload` (T8-T9) | haut gauche, icône + compte à rebours |
| Influence de la session | `ArenaStatePayload` | haut gauche sous les bonus, étoile violette `0xFFB27CFF` + total |
| Cercle de la batte | `ArenaStatePayload` (T10) | autour du viseur (3.3) |

Masquage : `InterregneHud.render`, `renderKeyHints`, `renderCrates` et le bandeau de colonie sortent tout de suite quand `ClientArena.inArena()` (nouveau : vrai entre `ArenaEnterPayload` et le vidage des camps). Le HUD vanilla reste.

Mise à l'échelle : tout en coordonnées GUI (`guiGraphics` déjà à l'échelle), tailles de police vanilla ; annonces dessinées avec `pose().scale` borné pour que le texte le plus long (« SÉRIE MEURTRIÈRE », « Croissant de glace ») tienne dans 90 % de la largeur à `854x480@2` ; noms longs du fil coupés **par mesure** (`font.plainSubstrByWidth` + « … ») — la troncature d'un pseudo à largeur fixe est acceptable seulement avec l'infobulle impossible en HUD : on réduit d'abord l'icône d'écart, puis on coupe le nom de la victime à 12 caractères mesurés. UiShot doit le montrer sans chevauchement.

### 3.2 Serveur

`ArenaHud.push(player)` construit et envoie `ArenaStatePayload` : à l'entrée, à la réapparition, après chaque kill (série, Influence), et à chaque changement venant de T8-T10. Pas d'envoi par tick : un changement = un paquet ; les comptes à rebours sont calculés côté client à partir d'une **heure de fin en ticks de jeu du client** (`level.getGameTime()` + durée).

Influence de la session : `ArenaScore.Stats.influence()` existe déjà.

### 3.3 Viseur Shoulder Surfing

`CombatCameraPlugin` implémente l'API de plugin de Shoulder Surfing. Pour la position du viseur, on lira l'API au moment de coder (`ShoulderSurfing.getInstance()` / état de la caméra, à vérifier dans le jar du pack) ; repli : centre de l'écran. Isolé dans `ArenaHudLayer.crosshairPos()` pour que le cercle de la batte (T10) n'en dépende que par là.

### 3.4 Preuves T5

- Cibles UiShot (dans `UiScenarios`, données factices `DevOverrides` → `ClientArena.demo(...)`) : `arene-hud` (6 effets actifs, 5 lignes de fil dont un kill non payé et un nom long, munitions à 15 %, série 4, Influence 37), `arene-hud-annonce` (annonce « PENTAKILL » + file), `arene-hud-entree` (nom d'arène en grand, le plus long : « Croissant de glace »). Trois tailles : `1553x1011@4`, `1553x1011@2`, `854x480@2`. Critère : zéro ligne `!` dans `done.txt`, **et** l'agent regarde chaque image.
- JUnit `ArenaFeedLayoutTest` (pur) : rangées d'effets → décalage du fil ; expiration des lignes à 6 s ; ordre de la file d'annonces ; multi-kill prime sur la série.

---

## 4. T6 : annonceuse privée, foule, musique

### 4.1 Tâche Gradle `annonceusePrivee` (`mod/env.gradle`)

- **Source** : `-Psource=<dossier>` sinon `<racine du dépôt>/atelier/arenePVP/sorted` ; si absent (cas d'un worktree), le **worktree principal** trouvé par `git worktree list --porcelain` (première entrée). Absent partout : message clair, la tâche s'arrête **sans échec du build** (elle n'est dans aucune chaîne).
- **Cibles** : toujours le client de dev du checkout (`mod/run/client/interregne/annonceuse/`, sous `run/`, ignoré), **plus** chaque instance du launcher trouvée seule :
  1. `-Pcible=<dossier .minecraft>` s'il est donné (prioritaire, rien d'autre) ;
  2. sinon variable d'environnement `INTERREGNE_INSTANCE` ;
  3. sinon recherche : dossiers `PrismLauncher` dans `%APPDATA%`, `%LOCALAPPDATA%\Programs`, et à deux niveaux sous la racine de chaque lecteur (`X:\*\PrismLauncher`, `X:\*\*\PrismLauncher`) ; dans chacun, `instances/*/instance.cfg` dont le `name=` est celui de `launcher/prism-instance/instance.cfg`, ou dont `minecraft/mods` contient un jar `interregne`. Chaque instance trouvée reçoit le pack dans `<instance>/minecraft/interregne/annonceuse/`. Aucune trouvée : message, seule la cible de dev est écrite.
  Aucun chemin de machine n'est écrit dans un fichier versionné : la recherche n'utilise que des conventions (Prism, nom de l'instance du dépôt).
- **Conversion** : lit `index.json` (structure à relire dans le dossier au moment de coder), `ffmpeg -ac 1 -c:a libvorbis` vers `.ogg` mono, noms sans accents ni majuscules (`Normalizer.NFD` + retrait des diacritiques), `sounds.json` avec un événement `annonce.<cle>` par dossier, toutes ses variantes dedans ; `pack.mcmeta`. ffmpeg trouvé dans le `PATH` (ou `-Pffmpeg=`) ; absent : message clair, arrêt.
- **Incrémental** : un `.ogg` n'est reconverti que si le `.wav` est plus récent.

### 4.2 Activation et lecture côté client

- `client/arena/AnnouncerPack` : copie de `MusicPack.onAddPacks` sur le dossier `interregne/annonceuse`, id `interregne_annonceuse`, toujours actif s'il existe. Le code commun est extrait dans une petite méthode `MusicPack.folderPack(event, folder, id, label)` (seul refactor admis : deux usages identiques).
- `AnnouncerKeys` (pur, testé) : clé ASCII d'un nom de dossier ; table événement → (clé pour soi et sa colonie, clé pour les autres), reprise de la spéc 6.2, avec la variante « ennemi ».
- `Announcer.play(key)` : joue `interregne:annonce.<key>` seulement si `Minecraft.getSoundManager().getSoundEvent(rl) != null` (l'événement existe dans un pack chargé) ; sinon rien, le texte s'affiche quand même. **Tout marche sans le pack.**

### 4.3 Points de branchement demandés par Duncan

- **Penta kill** : texte « PENTAKILL » seul. Dans la table `AnnouncerKeys`, le penta a la clé `penta` (soi) et `penta_ennemi` (autres). Le jour où un dossier `sorted/penta/` (ou `penta_ennemi/`) existe, `annonceusePrivee` crée l'événement et le client le joue, **sans changer de code**. `sextuplé` n'est jamais associé au penta (test JUnit qui le vérifie).
- **Entrée dans une arène** : pas de voix. Le nom de l'arène s'affiche en grand (T5). Clé réservée `entree_<idArene>` (ex. `entree_portes`) : jouée si l'événement existe, donc dès que Duncan dépose ses enregistrements dans `sorted/entree_portes/` etc. Le champ `bienvenue` des fichiers d'arène n'est **pas** utilisé pour la voix (il pointait vers un clip LoL) : il reste lu, sans effet, et la doc le dit.
- Les clips `bienvenue*`, `ace`, `sextuplé*` et `_a_verifier/` ne sont jamais associés à un événement.

### 4.4 Foule et sons d'objets

- Événements de son dans `ArenaRegistries` + `sounds.json` (**en tête du fichier**, pour la fusion avec la branche des musiques) : `arene.foule.kill`, `arene.foule.grand` (multi-kill, shutdown), `arene.socle.<rarete>`, `arene.socle.dore`, `arene.cristal`, `arene.hate`, `arene.bond`, `arene.rage.debut`, `arene.rage.pas`, `arene.rage.pop`, `arene.bouclier.absorbe`, `arene.bouclier.brise`, `arene.batte.charge`, `arene.batte.tictac`, `arene.batte.impact`, `arene.batte.homerun`, `arene.renforts.plante`, `arene.renforts.atterrit`, `arene.renforts.fumee`, `arene.largage.annonce`, `arene.largage.descente`, `arene.largage.ouvre`.
- **Fichiers** : par décision de Duncan, foule, batte et « HOME RUN » sont pris dans des banques libres en ligne (OpenGameArt / freesound, comme les voix des troupes), rangés dans `assets/interregne/sounds/arene/`, la source de chaque fichier notée dans `mod/docs/credits-sons.md` (nouvelle section « Arène »). Les autres événements pointent vers des sons **vanilla** dans `sounds.json` (`"name": "minecraft:…", "type": "event"`), remplaçables plus tard sans code. Voir la question sur le téléchargement (section 12).
- La foule se joue côté client, non positionnelle (`SimpleSoundInstance.forUI` ou `forLocalAmbience`), à la réception de chaque `ArenaEventPayload` `KILL` payé ou non (le public applaudit un kill même s'il ne rapporte rien) ; « grand » pour multi ≥ 2 ou shutdown.

### 4.5 Musique

- `MusicSource.ARENE` en tête de l'enum (la plus forte).
- `ZoneTracker.update(..., boolean inArena, boolean areneReady)` : `ARENE` gagne si dans une arène et la pool `arene` a un morceau ; sinon l'ordre actuel. Appelant : `ClientMusic` (passer `ClientArena.inArena()` et l'état de la pool `arene`, même mécanique que la pool colonie).
- La pool reste vide tant que la branche des musiques n'est pas fusionnée (hors périmètre) : comportement attendu, la musique vanilla joue.

### 4.6 `CLAUDE.md` et `checkEnv`

- Dans la section « Environnement partagé » du `CLAUDE.md` du dépôt : une ligne « Exception voulue : le pack de l'annonceuse (`interregne/annonceuse/`) est privé, construit par `./gradlew annonceusePrivee` depuis `atelier/arenePVP/sorted/`, jamais commité ; tout marche sans lui. »
- `checkEnv` : ignore `run/client/interregne/annonceuse/` (ni `PROBLÈME` ni `AVERTISSEMENT`).

### 4.7 Preuves T6

- JUnit `AnnouncerKeysTest` : accents retirés (`doublée` → `doublee`, `légendaire` → `legendaire`) ; table complète de la spéc 6.2 ; penta → `penta`/`penta_ennemi`, jamais `sextuple` ; entrée → `entree_<id>`.
- JUnit `ZoneTrackerTest` complété : arène devant cité et colonie ; pool vide → ne gagne pas.
- Exécution réelle de `./gradlew annonceusePrivee` (tâche lourde, via le verrou) : liste des fichiers produits dans `mod/run/client/interregne/annonceuse/`, et ligne « instance trouvée : … » ; `git status` prouve qu'aucun clip n'est suivi.
- Client de dev lancé (UiShot) avec et sans le pack : le journal dit « Pack de l'annonceuse actif » ou rien, et aucun crash sans pack.

---

## 5. T7 : guichetier et kits en données

### 5.1 Kits

- Format de la spéc 7.2. `ArenaKit.parse` (pur) : champs obligatoires, `prix ≥ 0`, `base` obligatoire et gratuit, case valide, objet inconnu → kit désactivé + journal, durabilité → `minecraft:unbreakable` ajouté.
- Munition : `munition: {objet, depart, plafond}` **ou** `munition: {"recharge": true}` pour les kits de mêlée (voleur, guerrier) — décision de Duncan : le cristal recharge les compétences (5.3 ci-dessous, T8).
- Fichiers fournis : `base`, `mage_feu`, `mage_givre`, `paladin`, `archere`, `voleur`, `guerrier`, `elementaliste`. **Identifiants relevés dans les jars** de `mod/run/.env-cache/mods/` (fichiers de langue, `models/item/`), jamais devinés ; un identifiant introuvable → le kit est laissé hors du jeu (`"actif": false`) et signalé dans le rapport. Le nom de l'emplacement Accessories du grimoire est relevé dans le jar de Spell Engine/Accessories.
- **Prix** : la spéc ne donne que « moyen / cher » et un exemple à 30. Ce n'est pas un montant du §8 ; c'est de la donnée à équilibrer. Valeurs posées : moyen 30, cher 60, base 0 — **à faire valider par Duncan** (question 12.3).
- `ArenaSessions.giveBaseKit` devient `ArenaLoadout.give(player)` (kit courant, base par défaut). Appelé aux deux endroits actuels (entrée, réapparition).

### 5.2 Achat et changement

- **Acheté pour la session** (décision de Duncan) : `ArenaLoadout` garde l'ensemble des kits payés jusqu'à la sortie ; redonné gratuitement à chaque réapparition ; oublié à la sortie (`cleanupArenaState`).
- `Influence.tryRemove(server, uuid, montant, raison)` : nouvelle méthode, vérifie le solde et retire dans le même appel, renvoie faux sans rien toucher. Appelée côté serveur dans le traitement de `ArenaKitChoicePayload`.
- Changement : pendant la mort d'arène (écran de réapparition, appliqué à la réapparition) ou au guichet **seulement pendant la protection d'apparition**, avec `kitSwapCooldownSeconds` (30 s) entre deux changements au guichet. Le changement garde le nombre de munitions (converti, plafonné) et ne redonne pas d'armes neuves en pleine vie (au guichet : remplacement des objets du kit, munitions converties).

### 5.3 Guichetier

- `ArenaVendor extends PathfinderMob` : `setNoAi(false)` avec un seul `LookAtPlayerGoal`, `setInvulnerable(true)`, `isPushable` faux, non persistant (`shouldBeSaved()` faux / `checkDespawn` neutre), immobile (`NoGravity`, vitesse 0). Posé à l'ouverture (rappel dans `ArenaRuntime` après l'import réussi, aux `guichets` du fichier), retiré à la fermeture et au démarrage (balayage des entités de ce type dans les dimensions d'arène).
- Clic droit (`mobInteract`) → `ArenaKitsPayload` contexte « guichet ».
- `ArenaWorldGuard` laisse apparaître nos types (`ArenaVendor`, soldats, coffre) : liste blanche par type.
- Rendu provisoire : `VendorRenderer` (modèle humanoïde vanilla `PlayerModel`/`HumanoidModel` + **texture à nous** `textures/entity/guichetier.png`). Place du modèle définitif prévue (`art/guichetier/guichetier.bbmodel`, GeckoLib) : hors périmètre (lots 5-8), noté.

### 5.4 Écran des kits

- `ArenaKitScreen` dans le style `client/ui` (`ParchmentScreen`, `Ui`, `Palette`, `Icon`), compact, suit l'échelle. Grille de cartes (`ScrollGrid` si plus de cartes que de place) ; carte = icône, nom, 3 à 5 icônes d'objets, bouton d'achat **avec le prix dedans** (étoile d'Influence + chiffre ; vert si payable ; gris avec « avoir/coût » en rouge sinon ; « Gratuit » / « Acheté » / « Équipé »), même rendu que `BuildWindowPricing.priceButton`.
- `ArenaRespawnScreen` : le bouton « Changer de kit » s'active et ouvre `ArenaKitScreen` en contexte « réapparition » (retour à l'écran de réapparition à la fermeture, compte à rebours conservé).

### 5.5 Preuves T7

- JUnit `ArenaKitTest` : parsing valide, champ manquant, `base` absent ou payant → refusé, objet inconnu → désactivé, durabilité → incassable, munition « recharge ».
- JUnit `InfluenceTryRemoveTest` (logique extraite pure si `SavedData` gêne) : solde suffisant → débit ; insuffisant → faux, solde inchangé.
- GameTests `ArenaKitTests` : achat avec assez d'Influence (débit, kit donné à la réapparition suivante, redonné gratuitement à la suivante) ; sans assez (refus, solde inchangé) ; changement au guichet hors protection refusé ; deux changements à moins de 30 s refusés ; munitions conservées au changement ; sortie → kits achetés oubliés, inventaire de survie rendu identique (réutilise l'assertion d'`ArenaSessionTests`) ; guichetier posé à l'ouverture (4 entités aux positions du fichier), retiré à la fermeture, aucun à un redémarrage.
- UiShot `arene-guichet` (assez d'Influence) et `arene-guichet-pauvre` (pas assez, nom de kit long), 3 tailles, plus `arene-respawn` revérifiée avec le bouton actif.

---

## 6. T8 : socles, cristaux, petits bonus

### 6.1 Socle

- Bloc `interregne:arena_pedestal` + `ArenaPedestalBlockEntity` (contenu, rareté, fin de recharge en temps de jeu, doré). Posé après l'import (`ArenaRuntime`, rappel de fin d'import) aux `socles` du fichier ; l'import vide la boîte à chaque ouverture, donc pas de doublon.
- Ramassage **au passage** : `ArenaPickups.tick` (toutes les 4 ticks) teste les joueurs vivants en partie dans une boîte de 1×2×1 au-dessus du socle ; pas d'objet au sol (rien ne peut sortir de l'arène).
- Synchro client par la mise à jour de l'entité de bloc (`getUpdatePacket`/`getUpdateTag`).
- `PedestalRenderer` : objet tournant, rayon de la couleur de la rareté (dessin du rayon de balise vanilla, `BeaconRenderer.renderBeaconBeam`), anneau de recharge. Modèle du bloc : JSON simple provisoire, **à refaire dans Blockbench** (lots 5-8, et Blockbench MCP ne répond pas aujourd'hui : voir questions).

### 6.2 Cristaux et munitions

- Cristal petit +`ammoSmall` (5), gros +`ammoLarge` (20), plafonné : `ArenaAmmo.add(count, cap, n)`. Le gain se fait **en vraies runes ou flèches** du kit (spéc 5.2, « convertir, pas unifier »), insérées dans l'inventaire d'arène ; le nombre affiché est le compte de ces objets.
- **Kits de mêlée (décision de Duncan)** : le cristal **réduit les temps de recharge** des compétences, en proportion : petit = `ammoSmall/ammoLarge` (25 %) de la recharge restante, gros = 100 %. Réglages `crystalCooldownSmall` (0.25) et `crystalCooldownLarge` (1.0). Recharges concernées : celles de Spell Engine (gestionnaire de recharges du lanceur, API à relever dans le jar `spell_engine-…1.10.9` ; accès par réflexion isolé dans `ArenaCooldowns`, comme `ArenaAccessories`) et celles des objets vanilla (`player.getCooldowns()`). Si l'API Spell Engine ne correspond pas : seules les recharges vanilla sont réduites, journal en avertissement, et c'est dit dans le rapport.
- Mort : la victime lâche `floor(n × ammoDropShare / ammoSmall)` cristaux petits, sous forme d'**entités objet d'arène** (`ArenaCrystalItem`) ramassables, qui disparaissent après 30 s et à la fermeture ; ce qui reste de munitions part avec le kit. Rien pour un kit « recharge ».
- Flèches tirées non ramassables dans l'arène : `ArrowEntity.pickup = DISALLOWED` à l'apparition de toute flèche d'un joueur en partie (`EntityJoinLevelEvent`).
- `ArenaStatePayload` renvoyé à chaque changement du compte (écouteur de tick léger qui compare le compte au dernier envoyé, une fois par seconde, pour couvrir la consommation par Spell Engine).

### 6.3 Petits bonus

- Hâte : `MOVEMENT_SPEED` +40 % (`ADD_MULTIPLIED_BASE`, id `interregne:arene_hate`), particules de traînée côté serveur (`sendParticles` toutes les 4 ticks) ; Bond : `JUMP_STRENGTH` ×2 et `SAFE_FALL_DISTANCE` élevé (id `interregne:arene_bond`), plus annulation des dégâts de chute pendant la durée (filet). Durée `smallBonusSeconds` (18), retour `smallBonusRespawnSeconds` (45).
- Retirés à la fin, à la mort d'arène et à la sortie (`ArenaBonuses.clear`, 1.3).

### 6.4 Preuves T8

- JUnit `AmmoTest` : ajout plafonné, part lâchée arrondie en cristaux de 5, conversion entre kits, réduction de recharge petite/grosse.
- GameTests `ArenaPickupTests` : socles posés aux positions du fichier après import ; ramassage au passage, minuteur de retour (socle vide puis plein après le délai, horloge avancée) ; munitions plafonnées ; cristal sur un kit « recharge » → recharge vanilla réduite (`getCooldowns`) ; Hâte/Bond posent leurs modificateurs, **tous retirés** à la fin, à la mort d'arène et à la sortie ; flèches non ramassables ; cristaux lâchés à la mort.
- UiShot : `arene-hud` montre munitions et bonus (Hâte + Bond) ; capture RouteShot ou UiShot en monde d'un socle avec rayon (`arene-socle`, monde de test, `commands=arene importer portes`).

---

## 7. T9 : Rage, Bouclier, socle doré

- **Rage** : `SCALE` monté par paliers en 20 ticks jusqu'à `rageScale` (1.5), **plafonné par la hauteur libre** (`RageScale.target(desired, freeHeight, baseHeight)` pur ; hauteur libre mesurée par collision de la boîte agrandie au-dessus du joueur, chaque tick), `ATTACK_KNOCKBACK` relevé, `ATTACK_DAMAGE` +`rageDamageBonus` (20 %), dégâts `IN_WALL` annulés pendant la Rage. Tremblement de caméra des joueurs proches : petit paquet ou rien de plus que la poussière et le son des pas (le tremblement est du ressenti, à valider en jeu). Fin : retour à 1 en un tick, son « pop », fumée.
- **Bouclier** : `MAX_ABSORPTION` relevé de `shieldAmount` (20), `setAbsorptionAmount(20)` ; fin quand l'absorption tombe à 0 ou à la fin de `bigBonusSeconds` ; son de bris.
- Retour 3 min (`bigBonusRespawnSeconds` 180) **après le ramassage**, sans annonce.
- Aura de particules de la couleur du bonus, icône + compte à rebours au HUD.
- **Socle doré** (arènes `fermee` seulement) : `ArenaPickups` tire toutes les `goldPedestalMinutes ± goldPedestalJitter` un socle au hasard, qui devient doré (rayon or, son `arene.socle.dore`) et porte la batte ou la bannière (50/50) ; redevient normal une fois ramassé. Un socle doré non ramassé reste doré (pas d'empilement).

Preuves : JUnit `RageScaleTest` (plafond par hauteur libre, rétrécissement en couloir) ; GameTests `ArenaBonusTests` : attributs posés puis tous retirés (fin, mort, sortie) ; **Rage dans un couloir de 2 blocs** construit par le test → aucun dégât d'étouffement, taille ≤ hauteur libre ; Bouclier absorbe puis disparaît vide ; socle doré : avec une arène fermée de test (définition injectée) et une horloge avancée, un socle devient doré et donne la batte ou la bannière ; dans une arène ouverte, jamais. UiShot `arene-hud` avec Rage et Bouclier actifs.

---

## 8. T10 : batte de baseball

- `ArenaBatItem` (`UseAnim.BOW`, durée max 72000, charge lue à la relâche comme un arc). Pas de fiche Better Combat.
- Ramassage : l'objet en main est mis de côté dans `ArenaBat` (session), la batte prend sa case ; la batte ne peut ni être lâchée (`ItemTossEvent` annulé), ni rangée ailleurs (vérification à chaque tick : si la batte quitte la case, elle y est remise), ni sortir (vidée à la sortie avec l'inventaire d'arène).
- Relâche : cible = ennemi vivant le plus proche dans un cône de 3,5 blocs devant le joueur (pas un rayon d'une case, pour rester jouable avec la caméra épaule) ; recul `BatKnockback.of(base, factor, missing/max, charge)` ; arrêt sur image : `ArenaBatHitPayload` aux deux joueurs (le client fige caméra et entrées 4 ticks), le serveur applique la vitesse d'éjection 4 ticks plus tard et suit la victime avec des particules d'étoiles pendant le vol ; sons batte + foule + « HOME RUN » (texte en grand si le son n'existe pas). Une victime éjectée hors de l'arène meurt par `mortSous` : crédit au porteur par la règle du dernier frappeur.
- Casse après **un** coup ou à `batSeconds` (30) : objet mis de côté rendu dans la case.
- Porteur en Surbrillance vanilla (visible de tous, voulu).
- Cercle du viseur : `ArenaHudLayer`, arc qui se vide en 30 s, orange puis rouge les 5 dernières avec tic-tac (`arene.batte.tictac` chaque seconde côté client).

Preuves : JUnit `BatTest` (formule, charge bornée) ; GameTests `ArenaBatTests` : objet en main mis de côté et rendu ; casse après un coup ; casse à 30 s ; impossible à jeter ; sortie avec la batte en main → inventaire de survie identique, ni batte ni objet mis de côté dehors ; recul plus fort sur une victime blessée. UiShot `arene-hud-batte` (cercle orange puis rouge) **en vue épaule** et en vue normale.

---

## 9. T11 : bannière de renforts et soldats d'arène

- `ArenaBannerItem` : utilisation → entité `ArenaBannerEntity` au sol (pas un bloc : mode Aventure), qui fait tomber 3 soldats (2 `ArenaSoldier`, 1 `ArenaArcher`) dans un nuage de poussière, puis disparaît.
- `ArenaSoldier` / `ArenaArcher` : `PathfinderMob implements GeoEntity, OwnableEntity`, **aucune** classe MineColonies dans la hiérarchie (contrôlé par un test qui remonte `getSuperclass()` et refuse tout paquet `com.minecolonies`). Buts : `MeleeAttackGoal` / `RangedBowAttackGoal`, cible = ennemi le plus proche à moins de 24 blocs (joueur en partie, d'une autre colonie d'arène que le propriétaire, vivant), jamais le propriétaire, sa colonie, un mort d'arène. `isAlliedTo` : propriétaire et sa colonie (via `ArenaCamps`). Pas d'équipe de tableau des scores.
- Non persistants (`shouldBeSaved` faux), disparition en fumée à `reinforcementSeconds` (30), à la sortie ou la déconnexion du propriétaire, à la fermeture, au redémarrage (balayage par type).
- Rendu : `ArenaTroopRenderer` GeckoLib qui réutilise les **fichiers** du légionnaire et de l'archère, niveau 3 (`geo/entity/legionnaire_3.geo.json`, `textures/entity/war/legionnaire_3.png`, `animations/entity/legionnaire.animation.json`, idem `archere`). `WarRenderers.TroopModel` est lié à `AssaultTroop` : on écrit un modèle à nous de quelques lignes (ou on généralise `TroopModel` sur une petite interface `TroopLook { int getTroopLevel(); }` implémentée par `AssaultTroop` et nos soldats — préféré si le changement reste purement de typage, sans toucher au comportement des troupes de guerre).
- Annexe A point 5 : `ArenaScoring.byReinforcement` et `ArenaCombat` ne reconnaissent comme renfort que `ArenaSoldier`/`ArenaArcher` (tarif réduit `influenceReinforcementKill`). Un loup ou une invocation Spell Engine redevient un kill normal du propriétaire, comme aujourd'hui pour les dégâts.

Preuves : GameTests `ArenaReinforcementTests` : 3 soldats apparaissent ; ne frappent pas un joueur de la colonie du propriétaire ; frappent un ennemi ; disparaissent à 30 s ; kill crédité au propriétaire au tarif réduit, sans multi-kill ; **aucune entrée** dans le tableau des scores ; disparus à la sortie du propriétaire ; JUnit (ou GameTest) hiérarchie sans MineColonies. Capture en monde des soldats (RouteShot/UiShot `arene-renforts`) pour vérifier le rendu GeckoLib.

---

## 10. T12 : largages de coffres

- Arènes `ouverte` seulement, toutes les `airdropMinutes` (5) : `ArenaAirdrops` choisit une `zonesLargage`, annonce (texte au HUD via `ArenaEventPayload` d'un nouveau type `AIRDROP`, son `arene.largage.annonce`), colonne de lumière 10 s avant (particules `END_ROD` en colonne côté serveur, ou réutilisation du rayon des socles via une entité marqueur), puis `ArenaCrateEntity` qui descend lentement (vitesse fixe, sans gravité) jusqu'au sol.
- Ouverture : clic droit maintenu 3 s (`interact` démarre une progression par joueur, annulée si le joueur reçoit un coup — écouteur `LivingIncomingDamageEvent` — ou s'éloigne de plus de 3 blocs) ; à la fin, batte ou bannière donnée (50/50), coffre retiré avec un son.
- Non persistant, retiré à la fermeture. Un seul largage à la fois ; si le précédent n'est pas ouvert, il disparaît à l'arrivée du suivant.
- Coffre provisoire : modèle de coffre vanilla agrandi avec **texture à nous** (le coffre emblématique du site n'existe que dans `site/`) ; modèle Blockbench définitif hors périmètre.

Preuves : GameTests `ArenaAirdropTests` : largage seulement dans une arène ouverte ; coffre à une des zones ; ouverture 3 s → objet donné ; **ouverture interrompue par un coup** ; aucun largage dans une arène fermée. UiShot `arene-hud-annonce` avec l'annonce de largage.

---

## 11. Réglages ajoutés (`Config`, section `arena`)

Valeurs du §8 de la spéc, sans écart : `kitSwapCooldownSeconds` 30, `ammoSmall` 5, `ammoLarge` 20, `ammoDropShare` 0.5, `crystalRespawnSmallSeconds` 20, `crystalRespawnLargeSeconds` 45, `smallBonusSeconds` 18, `smallBonusRespawnSeconds` 45, `bigBonusSeconds` 20, `bigBonusRespawnSeconds` 180, `rageScale` 1.5, `rageDamageBonus` 0.2, `shieldAmount` 20, `goldPedestalMinutes` 5, `goldPedestalJitter` 1, `airdropMinutes` 5, `batSeconds` 30, `batKnockbackBase` 1.5, `batKnockbackFactor` 4.0, `reinforcementSeconds` 30.

Nouveaux (pas des prix ni des gains) : `crystalCooldownSmall` 0.25, `crystalCooldownLarge` 1.0 (kits de mêlée, décision de Duncan). Les montants d'Influence existent déjà avec les valeurs du §8 : un JUnit `ArenaConfigDefaultsTest` lit les défauts de `Config` et les compare au tableau du §8 (preuve du point 3 de la fiche).

---

## 12. Fichiers touchés

| Fichier / dossier | Tâches |
|---|---|
| `arena/ArenaScoring.java` (entrées serveur, renfort par type) | T4, T11 |
| `dev/gametest/ArenaIdleTests.java` | T4 |
| `test/.../arena/ArenaScoringActivityTest.java` | T4 |
| `mod/docs/mode-pvp.md` (3.8, 6.2, sections livrées), `mod/docs/passation-arenes-pvp.md` | T4, puis chaque tâche, puis passation finale |
| `network/ArenaEnterPayload`, `ArenaStatePayload`, `ArenaKitsPayload`, `ArenaKitChoicePayload`, `ArenaBatHitPayload` ; `arena/ArenaNetwork` | T5, T7, T10 |
| `arena/ArenaHud.java` ; `client/arena/ArenaHudLayer`, `Announcer`, `AnnouncerKeys`, `ClientArena` | T5, T6 |
| `client/hud/InterregneHud.java` (masquage en arène) | T5 |
| `client/dev/UiScenarios.java`, `DevOverrides.java` | T5, T7-T12 |
| `mod/env.gradle` (`annonceusePrivee`, exception `checkEnv`), `CLAUDE.md` (section environnement) | T6 |
| `client/arena/AnnouncerPack`, `client/music/MusicPack` (extraction), `client/music/ClientMusic`, `music/MusicSource`, `music/ZoneTracker` | T6 |
| `assets/interregne/sounds.json` (entrées `arene.*` en tête), `assets/interregne/sounds/arene/*.ogg`, `mod/docs/credits-sons.md` | T6 |
| `arena/ArenaKit`, `ArenaKits`, `ArenaLoadout` ; `data/interregne/arene_kit/*.json` ; `politics/Influence.java` (`tryRemove`) | T7 |
| `arena/entity/ArenaVendor`, `client/arena/ArenaKitScreen`, `ArenaRespawnScreen` (bouton actif), `VendorRenderer` ; texture `textures/entity/guichetier.png` | T7 |
| `arena/ArenaSessions.java` (`giveBaseKit` → `ArenaLoadout.give`, `cleanupArenaState`), `arena/ArenaDeath.java` (appel au nettoyage, kit choisi à la réapparition), `arena/ArenaRuntime.java` (pose des guichetiers, socles, minuteries après import, retrait à la fermeture), `arena/ArenaWorldGuard.java` (liste blanche de nos entités) | T7-T12 |
| `arena/ArenaRegistries` ; `InterregneMod` (enregistrement) ; `lang/fr_fr.json`, `en_us.json` | T7-T12 |
| `arena/block/ArenaPedestalBlock(+Entity)`, `ArenaPickups`, `ArenaAmmo`, `ArenaCooldowns`, `ArenaBonuses`, `item/ArenaCrystalItem` ; `PedestalRenderer` ; modèles/textures provisoires du socle et du cristal | T8, T9 |
| `arena/RageScale`, ajouts `ArenaBonuses` | T9 |
| `arena/item/ArenaBatItem`, `ArenaBat`, `BatKnockback` ; client : arrêt sur image, cercle | T10 |
| `arena/item/ArenaBannerItem`, `entity/ArenaBannerEntity`, `ArenaSoldier`, `ArenaArcher`, `ArenaReinforcements` ; `ArenaTroopRenderer` (ou `client/WarRenderers` généralisé par typage) ; `arena/ArenaCombat.java` | T11 |
| `arena/ArenaAirdrops`, `entity/ArenaCrateEntity`, rendu du coffre | T12 |
| `Config.java` (section `arena`) | T7-T12 |
| GameTests `ArenaKitTests`, `ArenaPickupTests`, `ArenaBonusTests`, `ArenaBatTests`, `ArenaReinforcementTests`, `ArenaAirdropTests` ; JUnit `ArenaKitTest`, `AmmoTest`, `RageScaleTest`, `BatTest`, `AnnouncerKeysTest`, `ArenaFeedLayoutTest`, `ArenaConfigDefaultsTest`, `ZoneTrackerTest` | toutes |

Ne sont **pas** touchés : `neo_version`, la config Spell Engine partagée, le code de guerre (`war/*` sauf éventuellement un typage de `TroopModel`), le worktree `mc-cite-imperiale`, la branche des musiques.

---

## 13. Points d'extension (pour les lots 5 à 8 et les enregistrements de Duncan)

| Point | Où | Ce qu'il suffit de faire plus tard |
|---|---|---|
| Voix « penta » | `AnnouncerKeys` : clés `penta`, `penta_ennemi` | déposer `sorted/penta/*.wav`, relancer `./gradlew annonceusePrivee` |
| Voix d'entrée par arène | clé `entree_<id>` jouée à `ArenaEnterPayload` | déposer `sorted/entree_<id>/*.wav`, relancer la tâche |
| Sons définitifs des objets | `sounds.json` (`arene.*` → vanilla aujourd'hui) | remplacer l'entrée par un `.ogg`, sans code |
| Objectifs d'arène | `ArenaScoring.objective(...)` (existe), champ `objectifs` | les gimmicks l'appellent |
| Nouveaux kits, kits avec arbre de compétences | `data/interregne/arene_kit/*.json` | un fichier par kit ; le mode « recharge » couvre déjà la mêlée |
| Positions des 6 autres arènes | `data/interregne/arene/<id>.json` (`active:false`) | remplir guichets, socles, zones de largage, puis `active:true` ; `/arene verifier` |
| Modèles Blockbench (guichetier, socle, batte, bannière, coffre) | renderers séparés de la logique (`VendorRenderer`, `PedestalRenderer`…) | remplacer le renderer, pas l'entité ni le bloc |
| Sortie au changement de jour | `ArenaRuntime.close` (commentaire existant) | quand Duncan aura décidé du rythme des journées |
| PROXY protocol | `ArenaScoring.address` | si le serveur passe par le tunnel en production |

---

## 14. Risques

| Risque | Gravité | Parade |
|---|---|---|
| Une nouvelle mécanique fait sortir un objet d'arène ou laisse un modificateur sur le joueur | très haute | nettoyage centralisé `cleanupArenaState` (1.3), identifiants d'attributs fixes, GameTest de sortie **par tâche** (inventaire identique à l'octet, aucun modificateur `interregne:arene_*` restant) |
| API Spell Engine des recharges (kits de mêlée) et de consommation des runes | haute | relevée dans le jar au moment de coder, réflexion isolée dans `ArenaCooldowns`, repli vanilla journalisé, dit dans le rapport |
| Identifiants d'objets RPG faux dans les kits | moyenne | relevés dans les jars ; kit désactivé au chargement sinon ; liste des kits actifs dans le rapport |
| Soldats d'arène qui héritent par erreur de MineColonies | très haute (gel 2025) | hiérarchie vérifiée par test ; renderer à nous ou typage minimal de `TroopModel` |
| Annonceuse : clips commités | haute | `.gitignore` déjà en place, pack sous `run/` ou hors dépôt ; `git status` dans la preuve T6 |
| Recherche de l'instance du launcher qui écrit au mauvais endroit | moyenne | n'écrit que dans une instance dont le nom ou les mods correspondent au dépôt, sous `minecraft/interregne/annonceuse/` uniquement ; affiche chaque cible |
| HUD qui chevauche les effets vanilla ou tronque | moyenne | placement calculé à chaque image, UiShot aux 3 tailles avec 6 effets et noms longs, revue des images par l'agent |
| Viseur Shoulder Surfing introuvable par l'API | basse | repli au centre, isolé dans une méthode |
| `sounds.json` en conflit avec la branche des musiques | basse | entrées `arene.*` en tête du fichier |
| Sons téléchargés : source non sûre ou non notée | moyenne | uniquement OpenGameArt / freesound, source notée dans `credits-sons.md`, fichier vérifié `OggS` ; voir question 12.1 |
| Charge des GameTests (6 nouveaux fichiers) et tests instables connus | basse | batches dédiés `arene_*` ; `ColonyGoneTests`/`CommerceTests` : il faut un second échec pour s'en inquiéter |
| Rage : joueur coincé malgré le plafond | moyenne | taille recalculée chaque tick, `IN_WALL` annulé ; ressenti à valider en jeu |
| Pose des socles/guichetiers avant la fin de l'import | moyenne | tout est fait dans le rappel de fin d'import de `ArenaRuntime`, jamais au même tick que le lancement |

---

## 15. Comment chaque critère du « fini » sera prouvé

| Critère de la fiche | Preuve |
|---|---|
| 1. T4 clos : activité par vraies entrées, collision fermée | JUnit `ArenaScoringActivityTest` ; GameTests `aStillVictimWhoLooksAroundPays`, `aStillVictimWhoJumpsPays`, `aVictimWhoStandsStillAndIsPushedPaysNothing` (existant, renforcé) |
| 1. Points 3, 4, 6 corrigés | déjà livrés (commits `5e61c7a4`, `bd88a74e`, `b12c4bc9`), tests existants `ArenaRuntimeDayTest`, `ArenaEventPayloadTest` relancés |
| 1. Point 7 documenté | paragraphe dans `mode-pvp.md` 3.8 et passation §6 |
| 2. T5 à T12 : critère d'acceptation de la spéc | pour chaque tâche, les preuves des sections 3 à 10, qui reprennent ligne à ligne le plan de test de la spéc (§10) |
| 3. Influence = §8, réglable | `ArenaConfigDefaultsTest` |
| 3. Penta : texte seul + branchement | `AnnouncerKeysTest` (clé `penta`, jamais `sextuple`) ; UiShot `arene-hud-annonce` « PENTAKILL » |
| 3. Entrée : nom en grand, pas de voix, branchement par arène | UiShot `arene-hud-entree` ; `AnnouncerKeysTest` (`entree_<id>`) |
| 3. Cristal des kits de mêlée = recharge | JUnit `AmmoTest` (proportion) ; GameTest cristal sur kit « recharge » |
| 3. Kit acheté pour la session | GameTests `ArenaKitTests` (redonné gratuit, oublié à la sortie) |
| 3. Sons libres avec source notée | `credits-sons.md`, section « Arène » ; chaque `.ogg` listé |
| 3. Points de compétence actifs | rien ne les neutralise : vérification par lecture (aucun code d'arène ne touche Skill Tree) dite dans le rapport |
| 3. Annonceuse privée, instance trouvée seule, marche sans | exécution de `annonceusePrivee` (journal des cibles) ; `git status` propre ; client lancé sans le pack sans erreur |
| 3. Jamais de refus d'entrée par IP | lecture de `ArenaSessions` (conditions d'entrée) ; GameTest d'entrée de deux joueurs (connexions sans adresse) inchangé |
| 4. Build, JUnit, GameTests verts | `./gradlew build`, `./gradlew test`, `./gradlew runGameTestServer` via `heavy.sh` ; « All N required tests passed » cité dans le rapport |
| 4. UiShot de chaque nouvel écran et élément du HUD, 3 échelles | cibles `arene-hud`, `arene-hud-annonce`, `arene-hud-entree`, `arene-hud-batte`, `arene-respawn`, `arene-guichet`, `arene-guichet-pauvre` ; zéro `!` dans `done.txt` ; images regardées |
| 4. `checkEnv` sans `PROBLÈME` | `./gradlew checkEnv` via `heavy.sh` |
| 4. Comparaison point par point avec la spéc | tableau dans le rapport final : chaque ligne des §3 à §8 et du §10 de la spéc → fait / écart / à valider en jeu |
| 5. Passation à jour | `passation-arenes-pvp.md` : état, commandes (`/arene ouvrir portes`, `/arene rejoindre`, `/arene quitter`, `/arene verifier portes`, `./gradlew annonceusePrivee`), monde (`SandboxV2` en solo pour un compte, serveur `runServer` du worktree pour deux comptes, l'EULA restant à accepter par Duncan), liste de ce qui se teste à deux comptes |

**Rappel** : « fini » ne veut pas dire « testé en jeu par un humain ». Restent à valider en jeu, et le rapport le dira : contour à deux comptes, caméra de mort, ressenti du combat, Rage (tremblement, couloirs), batte (arrêt sur image, éjection), renforts, largage, sons et annonces, positions provisoires des Portes.

---

## 16. Découpage pour le workflow (10 tâches au plus)

Dépendances : T4 d'abord (il touche `ArenaScoring`, que T11 retouche). T5 avant T6 (l'annonceur s'appuie sur la couche HUD) et avant T8-T10 (le paquet d'état). T7 avant T8 (la munition vient du kit). T8 avant T9 (socles). T9 avant T10/T11/T12 (le socle doré et le largage donnent batte et bannière ; T10/T11 peuvent exister avant comme objets, testés seuls).

| # | Tâche | Contenu |
|---|---|---|
| 1 | T4 | entrées serveur, GameTests d'inactivité, doc du point 7 |
| 2 | T5 | paquets `ArenaEnter`/`ArenaState`, `ArenaHudLayer`, masquage du HUD du mod, cibles UiShot |
| 3 | T6 | `annonceusePrivee`, `AnnouncerPack`, `Announcer`/`AnnouncerKeys`, foule, sons, musique `ARENE`, `CLAUDE.md`, `checkEnv` |
| 4 | T7 | kits en données, `tryRemove`, guichetier, écran des kits, nettoyage centralisé |
| 5 | T8 | socles, cristaux (runes/flèches, recharge mêlée), petits bonus |
| 6 | T9 | Rage, Bouclier, socle doré |
| 7 | T10 | batte |
| 8 | T11 | bannière, soldats, renfort par type |
| 9 | T12 | largages |
| 10 | Vérification | build, JUnit, GameTests, UiShot (toutes cibles, 3 tailles), `checkEnv`, comparaison point par point, passation |

Chaque tâche : `compileJava` léger pendant le travail, puis **un** build + tests ciblés via `heavy.sh`, puis commit (fichiers de la tâche seulement, message en français qui dit le pourquoi).

---

## 17. Questions pour Duncan (à ne pas trancher)

Reprises dans la sortie du concepteur :

1. **Téléchargement des sons** (foule, batte, « HOME RUN ») : la fiche dit de les prendre dans des banques libres. Un agent autonome ne télécharge pas de fichier sans un accord explicite pour ce téléchargement-là. Proposition : l'agent prépare la liste (titre, URL OpenGameArt/freesound, taille) et met des sons vanilla en attendant ; Duncan valide la liste, puis l'agent télécharge.
2. **Blockbench MCP ne répond pas** aujourd'hui (connexion refusée). Les modèles du socle, de la batte, de la bannière, du coffre, du cristal et du guichetier sont provisoires (hors périmètre pour les définitifs), mais même un provisoire « à nous » doit passer par Blockbench selon les règles du projet. Faut-il relancer Blockbench pour des provisoires, ou accepter des modèles JSON simples avec textures à nous jusqu'aux lots 5-8 ?
3. **Prix des kits** : la spéc dit « moyen / cher » (exemple 30). Proposition : base 0, moyen 30, cher 60 Influence. C'est de la donnée, pas un montant du §8 : à valider.
4. **Proportion du cristal pour les kits de mêlée** : proposition petit = 25 % de la recharge restante, gros = 100 % (même rapport que +5 / +20). À valider en jeu.
5. **Rotation du jour** : `ArenaRuntime` lit le jour avec `Clock.systemUTC()` puis le convertit à l'heure de Paris dans `ArenaRotation.today` : correct. Le changement de jour avec des joueurs dedans reste **non codé** (décision réservée) : les joueurs sont sortis sans avertissement si l'arène change (comportement actuel).
6. **Positions des Portes, caméra de mort, ressenti** : à valider en jeu (réservé).
7. Le champ `bienvenue` des fichiers d'arène pointait vers un clip LoL ; il n'est plus utilisé pour la voix. Le retirer des fichiers, ou le garder pour plus tard ?
