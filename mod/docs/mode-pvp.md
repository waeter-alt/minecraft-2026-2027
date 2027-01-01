# Mode PvP : les arènes

Document de conception des lots 1 à 4 du mode PvP. Ce texte dit **comment** on le construit, **pourquoi** ces choix, **où ça peut casser** et **comment on le teste**. Il sert de référence aux tâches d'implémentation (liste à la fin).

**État au 2026-12-03 : les lots 1 à 4 (T1 à T12) sont codés** sur `feature/mode-pvp`, avec build, JUnit et GameTests verts. Chaque partie livrée porte un paragraphe « **Livré** » qui dit ce qui a été fait et où le code s'écarte du texte de conception. Rien n'a encore été testé par un humain en jeu : l'état, les commandes et le test à deux comptes sont dans [`passation-arenes-pvp.md`](passation-arenes-pvp.md).

**Suite : lots 5 à 8 (chantier `arenes-gameplay`, 2026-12-09 et 2026-12-10).** Gimmicks des 7 arènes, reconstruction des builds, zones sûres en hauteur avec guichet, nouveaux objets et interactions communs, modèles Blockbench, défauts connus des lots 1 à 4. La conception et ce qui a été livré sont dans [`arenes-gameplay.md`](arenes-gameplay.md) ; l'état, les commandes et ce qui se teste en jeu dans [`passation-arenes-pvp.md`](passation-arenes-pvp.md). Ce que ce chantier change dans le présent document : les 7 arènes sont actives (§3.1 et §3.9 : plus seulement les Portes) ; le fichier d'arène gagne `zonesSures`, `tremplins`, `equipement`, `gimmick`, `objectifs` typés et `ancrages` (format en §9 d'`arenes-gameplay.md`, en plus du §7.1 ici) ; le guichet s'ouvre tant qu'on est dans sa zone sûre (remplace la fenêtre de 15 s du §4.1) ; la protection d'apparition part à la sortie de la zone sûre (§3.6) ; les blocs de commande ne portent plus aucune mécanique des arènes (pièges, portails, capteurs et Cœur passent en Java) ; les modèles provisoires du lot 3 sont remplacés par des modèles Blockbench.

Révision 2 (2026-12-02) : corrigée après une relecture adversariale. Ce qui a été retenu, nuancé ou écarté est récapitulé en [section 13](#13-relecture-ce-qui-a-changé).

> Lecture rapide pour Duncan : chaque partie commence par « En jeu » (ce que le joueur voit), puis « Comment » (la technique). Les points où il faut ta décision sont regroupés dans « Questions ouvertes », tout en bas.

## Sommaire

1. [Principe](#1-principe)
2. [Ce qui existe déjà et qu'on réutilise](#2-ce-qui-existe-déjà-et-quon-réutilise)
3. [Lot 1 : le socle](#3-lot-1--le-socle)
4. [Lot 2 : guichet et kits](#4-lot-2--guichet-et-kits)
5. [Lot 3 : les objets communs](#5-lot-3--les-objets-communs)
6. [Lot 4 : HUD et son](#6-lot-4--hud-et-son)
7. [Fichiers de données (formats)](#7-fichiers-de-données-formats)
8. [Réglages (Config)](#8-réglages-config)
9. [Risques](#9-risques)
10. [Plan de test](#10-plan-de-test)
11. [Hors périmètre](#11-hors-périmètre)
12. [Questions ouvertes](#12-questions-ouvertes)
13. [Relecture : ce qui a changé](#13-relecture-ce-qui-a-changé)

---

## 1. Principe

Le PvP est un **mode de jeu à part**. On y entre, on y perd son inventaire de survie le temps de la partie (il est mis à l'abri), on y joue avec des kits fournis par l'arène, on y meurt sans rien perdre, et on en ressort avec exactement ce qu'on avait en entrant, plus l'Influence gagnée. C'est le **principal moyen de gagner de l'Influence**.

- Une seule arène ouverte par jour, à tour de rôle sur les 7.
- Mêlée générale : chacun pour soi, sauf les joueurs d'une **même colonie**, qui ne peuvent pas se blesser.
- Rythme nerveux : réapparition en 4 s, bonus sur socles, munitions à ramasser, annonces façon League of Legends.

Tout le code vit dans un nouveau paquet `fr.kodistan.interregne.arena` (serveur et logique) et `fr.kodistan.interregne.client.arena` (HUD, écrans, rendus). Le paquet `pvp/` actuel (zones sûres, règle de mort en survie) ne change pas, sauf des gardes « pas dans une arène » (voir 3.5).

---

## 2. Ce qui existe déjà et qu'on réutilise

| Existant | Où | Usage dans le mode PvP |
|---|---|---|
| **Influence** (une réserve par joueur, `SavedData`, synchro client avec le « +5 » flottant) | `politics/Influence.java` | `Influence.add(server, joueur, montant, raison)` pour chaque gain. Pour payer un kit : **`Influence.remove` ne convient pas tel quel** (il plafonne à zéro et ne refuse jamais) ; on ajoute `Influence.tryRemove` qui vérifie le solde et retire dans le même appel, ou renvoie faux sans rien toucher. |
| **Règle de mort en survie** (Couronnes portées et sacs à dos qui tombent au sol à chaque mort ; Couronnes détruites dans la lave et le vide) | `pvp/DeathRule.java` | Doit **ne rien faire** dans une arène (garde explicite, en plus de l'annulation de la mort, voir 3.6). |
| **Protection après réapparition** (3 s, saute au premier coup donné) | `war/AssaultRespawn.java` (`PROTECTED`, `onIncomingDamage`) | Même logique, copiée dans `arena/` (pas de factorisation : le code d'assaut est figé et testé). |
| **Colonie d'un joueur** | `ImperialBank.colonyOf(ServerPlayer)` | **Pas utilisée dans l'arène** : elle cherche dans `player.level()` (les colonies MineColonies sont rangées par dimension, donc rien dans une dimension d'arène) et prend la première colonie qui donne `ACCESS_HUTS`, même à un non-membre. La colonie d'arène est lue **une fois à l'entrée**, dans l'Overworld, par le rang (gestion de la colonie), et mémorisée dans la session (voir 3.7). |
| **Couleur d'une colonie** | `colony/ColonyColors` + `mixin/PlayerTeamColorMixin` | Le contour prend déjà la couleur RGB de la colonie (le mixin remplace `getTeamColor`). Il suffit que `ColonyColors.sync()` lise la colonie de la session pour un joueur en arène, sinon il lui efface sa couleur à l'entrée (même cause que ci-dessus). |
| **Légionnaire et archère GeckoLib** (5 niveaux de modèle chacun) | `war/EntLegionnaire`, `war/EntArcher`, rendu `client/WarRenderers`, ressources `geo/entity/<nom>_N.geo.json`, `textures/entity/war/<nom>_N.png`, `animations/entity/<nom>.animation.json` | Les soldats de la bannière de renforts réutilisent **les fichiers de modèle**, pas les classes : `EntLegionnaire` hérite d'un pilleur MineColonies (`AbstractEntityMinecoloniesRaider`), ce qu'on s'interdit dans l'arène (voir 5.6). |
| **Système de musique** (pools `music.<pool>.<morceau>`, `ZoneTracker`, pack de musiques activé tout seul) | `music/`, `client/music/`, `docs/musiques.md` | Nouvelle source « Arène ». Le mécanisme d'activation de pack (`MusicPack`) sert aussi au pack privé de l'annonceuse. |
| **HUD du mod** (Influence, Couronnes, onglets de touches) | `client/hud/InterregneHud` | Masqué dans l'arène, remplacé par le HUD PvP. Sa palette (violet d'Influence `0xFFB27CFF`, or, vert gain, rouge perte) est reprise. |
| **Shoulder Surfing** (plugin déjà branché) | `client/camera/CombatCameraPlugin` | Position du viseur en vue épaule, pour le cercle de la batte (6.1). |
| **Style des écrans** | `client/ui/` (`ParchmentScreen`, `Ui`, `Palette`, `Icon`) | Menu du guichet, écran de réapparition. |
| **UiShot / UiScenarios** | `client/dev/` | Une cible par écran et par élément de HUD. |
| **GameTests** | `dev/gametest/` | Fichiers `Arena*Tests`. |

**Pile RPG Series dans le pack** (`mod/env/mods.txt`) : Wizards 3.1.3, Paladins 3.1.3, Rogues 3.1.3, Archers 3.1.3, Arsenal 1.5.0, Armory 1.5.2, Jewelry 2.5.1, Relics 1.4.0, Spell Engine 1.10.9, Runes 1.3.2, Accessories 1.1.0-beta.52 (emplacements de bijoux et de grimoire), Better Combat 2.3.0. Les jars sont dans `mod/run/.env-cache/mods/` après `syncEnv`.

**Create 6.0.9** est déjà là pour les arènes (`libs/create-1.21.1-6.0.9.jar` en dev, `launcher/pack/mods/create.pw.toml` pour les joueurs).

---

## 3. Lot 1 : le socle

### 3.1 Les arènes : d'où elles viennent

**Constat important.** Le monde de test `Arene Hub` (installé par `syncEnv`) contient le **hub et 4 arènes Ø104 d'une série plus ancienne** (Feu/forge, Air, Nature, Glace : voir `atelier/docs/MANIFEST.md`, ligne « Monde final Arene Hub, version Ø104 », et la datapack `datapacks/atelier/` du monde, qui ne pose que ces 4-là). Les **7 arènes** du mode PvP (Croissant de glace, Feu, Jungle suspendue, Piège/Laboratoire, Abysses, Ténèbres, Portes) sont celles du monde **`Arene Semaine`**, qui n'est pas un monde de test partagé.

En revanche, tout ce qui fabrique `Arene Semaine` **est versionné dans git** :

- la structure `.nbt` **actuelle** de chaque arène dans `atelier/exports/` : `croissant.nbt`, `feu2.nbt`, `jungle.nbt`, `piege.nbt`, `abysses.nbt`, `tenebres.nbt`, `portes.nbt` ;
- l'emplacement de chacune dans `atelier/exports/semaine.json` (centre, hauteur de pose, heure, biome) ;
- l'ordre de pose dans `atelier/scripts/semaine.py`.

**Ce qu'on ne prend pas** :
- les `semaine_croissant/feu/jungle/piege.nbt` et `semaine_abysses*.nbt` : ce sont des **correctifs** « ancienne version posée → version actuelle », calculés par `maj_semaine.py` et `maj_semaine_abysses.py` à partir de `sauvegardes/*_avant_*.nbt`, pour mettre à jour un monde déjà posé. Les `exports/<f>.nbt` sont déjà la version actuelle ; empiler les correctifs dessus décalerait ou abîmerait la pose ;
- `piege_entites.nbt` : il contient des cadres, des mannequins et un tableau **déjà présents** dans `piege.nbt` (`MANIFEST.md` : « à reposer seuls après avoir retiré les doublons »). Le poser créerait des doublons. Le Piège n'a pas de « roue géante » en entité : `piege.nbt` ne contient qu'une colle de Create (`super_glue`), posée avec la structure.

**Choix : on importe les arènes à partir de ces structures, pas en copiant des fichiers de région.** Les `.nbt` sont copiés dans le mod (`mod/src/main/resources/data/interregne/structure/arene/`), et le serveur les pose lui-même. Pourquoi :

| | Structures `.nbt` dans le mod (retenu) | Copie de régions d'un monde modèle |
|---|---|---|
| Marche depuis un simple clone, sur un serveur neuf | oui : les fichiers voyagent dans le jar | non : il faut le monde modèle sur la machine (`Arene Semaine` n'est pas publié ; `Arene Hub` n'a pas les bonnes arènes) |
| Poids | ~1,7 Mo de `.nbt` pour les 7 | dizaines de Mo de régions, à télécharger à part |
| Refonte d'une arène (lots 5-8) | on remplace un `.nbt`, le serveur repose | il faut refaire et republier un monde |
| Retirer ce qui gêne (barrières, blocs de commande dangereux, surbrillance) | filtré pendant la pose | il faudrait éditer les régions |
| Remise en état après un piège qui modifie les blocs | on repose (3.3) | il faudrait recopier les régions |

**Contrôle de la pose** : après l'import, on compare la pose au monde `Arene Semaine` avec `atelier/scripts/verif_monde_semaine.py` (chez qui a ce monde, Duncan) ; c'est une vérification de la tâche T1, pas un outil du serveur. Le monde `Arene Hub` reste une **référence visuelle** ; il n'est pas utilisé par le code.

**Résultat de la comparaison (T1, 2026-12-02).** `Arene Semaine` est un monde plat (bedrock, terre jusqu'à Y85, herbe en Y86). Toutes les arènes sauf la Jungle **reposent sur ce sol** : les cases que leur structure ne définit pas étaient de la terre (de 65 000 pour le Croissant à 270 000 pour le Feu), le Piège creuse ses fosses dedans (116 trous dans son plancher Y86, plus de 1 100 cases d'air qui donnent dessus) et 4 947 blocs de sable et de gravier des Abysses sont posés directement dessus. Posées dans le vide, elles montreraient des trous sur le vide et le sable des Abysses tomberait. D'où le champ `sol` (7.1) : sous l'emprise de ses structures, l'arène retrouve ce sol à chaque pose (3.3). L'eau des Abysses, elle, reste où la structure la met (pas d'océan autour) : les couches `semaine_abysses_air_*` ne sont pas nécessaires (GameTest `lesAbyssesStayAsBuilt`).

### 3.2 Les dimensions : une par arène

**En jeu** : chaque arène est un monde à part, une île flottant dans le vide (l'arène sur son bloc de terre, voir `sol` en 7.1), avec son ciel, son heure et son ambiance.

**Choix : 7 dimensions, une par arène** (`interregne:arene_croissant`, `arene_feu`, `arene_jungle`, `arene_piege`, `arene_abysses`, `arene_tenebres`, `arene_portes`), chacune avec l'arène posée **centrée en X0 Z0**, plutôt qu'une seule dimension `interregne:arene` contenant les 7. Pourquoi :

1. **L'heure.** Les Ténèbres se jouent à minuit, les autres en plein jour. Dans `Arene Semaine`, ce sont des blocs de commande `time set` qui la fixent. Or `/time set` change l'heure de **toutes** les dimensions du serveur : dans notre serveur, il figerait l'heure des colonies. Avec une dimension par arène, l'heure est fixée par le **type de dimension** (`fixed_time`), sans commande : deux types suffisent, `interregne:arene_jour` (6000) et `interregne:arene_nuit` (18000).
2. **L'ambiance** (couleur de l'herbe, de l'eau, du ciel, particules) : fixée par un **biome à nous** par arène (voir plus bas), plus besoin de `fillbiome`.
3. **Les coordonnées.** Chaque arène a été conçue dans son propre monde, centre X0 Z0 (voir `atelier/docs/arene_*.md`). En la posant au même endroit, toutes les coordonnées des fiches (apparitions, pièges, salles) restent vraies, et les blocs de commande qui visent des coordonnées absolues (pièges du Piège, portails des Portes) continuent de viser juste.
4. **La musique** : « dans une dimension d'arène » suffit, sans zone à régler (c'est ce que Duncan a décidé dans la branche des musiques).
5. **Le coût** : une dimension vide où personne ne joue ne coûte presque rien (aucun tronçon chargé, rien ne tourne). Seule l'arène ouverte du jour vit.

Fichiers (données, dans le jar) :

- `data/interregne/dimension_type/arene_jour.json`, `arene_nuit.json` : `fixed_time`, `has_skylight`, `ambient_light` (0 pour la nuit), `min_y` 0, `height` 384 (la Jungle monte à Y315).
- `data/interregne/worldgen/biome/arene_<id>.json` : **un biome à nous par arène**, avec les effets visuels du biome d'origine (couleurs, particules, son d'ambiance), **aucun spawner** (`spawners` vides, `spawn_costs` vide) et `has_precipitation: false` (ni pluie, ni neige, ni orage, ni foudre, même quand il pleut dans l'Overworld).
- `data/interregne/dimension/arene_<id>.json` : générateur `minecraft:flat`, `layers: []` (vide total), biome `interregne:arene_<id>`, aucune structure. Le sol sous l'arène n'est pas généré : c'est l'import qui le pose, seulement sous l'emprise des structures (un sol plat généré partout ferait une plaine infinie autour des arènes ouvertes, d'où l'on sortirait à pied).

**Serveur de GameTest** : `GameTestServer` construit ses dimensions à partir d'un registre **vide** et ignore celles des données ; le mixin `GameTestServerMixin` lui redonne les dimensions `interregne:*` des données, sinon aucun test d'arène ne trouverait sa dimension.

**Monde « expérimental »** : Minecraft déclare expérimental tout monde qui a une dimension en plus des trois siennes, et un monde solo s'arrête alors à chaque ouverture sur une question de sauvegarde (UiShot et RouteShot y restent bloqués). Le mixin `WorldDimensionsMixin` garde nos dimensions d'arène stables ; une dimension d'un autre mod rend toujours le monde expérimental.

**Vérifier une arène en jeu sans personne au clavier** : RouteShot accepte `dimension=interregne:arene_<id>` et `commands=arene importer <id>` (captures de T1 : Portes et Piège, posés sur leur sol, vide autour).

Les dimensions venant de données, elles s'ajoutent aussi à un **monde déjà existant** (comme le font les mods qui ajoutent des dimensions), pas seulement à un monde neuf.

**L'arène ne s'abîme pas.** Les arènes reposaient sur des gamerules posées par blocs de commande (`doFireTick false`, `doMobSpawning false`, `doWardenSpawning false`, `weather clear`). On retire ces commandes (3.3), mais les gamerules sont **globales** et restent actives sur le serveur. D'où des gardes **par dimension**, dans `arena/ArenaWorldGuard` :

| Menace | Garde |
|---|---|
| Monstres qui apparaissent (Ténèbres : lumière 0 ; creepers, endermen) | biomes sans spawner + annulation de toute apparition de monstre dans une dimension d'arène (`FinalizeSpawnEvent` et `MobSpawnEvent.SpawnPlacementCheck`), sauf nos entités (guichetier, soldats) |
| Feu qui se propage (Feu : feu + lave dans `feu2.nbt` ; sorts de feu) | petit **mixin serveur** sur `FireBlock.tick` et `LavaFluid.randomTick` : dans une dimension d'arène, la lecture de la règle `doFireTick` renvoie faux (le feu reste, ne se propage pas, comme dans `Arene Semaine`). Aucun événement NeoForge ne couvre la propagation du feu |
| Explosions qui cassent les builds (`mobGriefing` global, sorts) | `ExplosionEvent.Detonate` : liste des blocs touchés vidée dans une dimension d'arène (les dégâts aux joueurs restent) |
| Pluie, orage, foudre de l'Overworld | `has_precipitation: false` dans les biomes d'arène |
| Joueur qui casse ou pose | mode Aventure (3.5) |

### 3.3 La pose des arènes (import)

**Classe** `arena/ArenaImporter`. Une arène est (re)posée :
- **à chaque ouverture** (changement de jour, `/arene ouvrir`) ;
- au démarrage du serveur, pour l'arène ouverte du jour ;
- sur `/arene importer <id>`.

Reposer à chaque ouverture règle deux problèmes d'un coup : la montée de version d'une arène (lots 5-8) et la **remise en état** après des blocs de commande qui modifient l'arène (planchers du Piège, enclumes qui tombent, prismarine des Abysses). Une arène fermée au milieu d'un cycle de piège est propre à sa prochaine ouverture.

Étapes :

1. **Fermer** l'arène (personne ne peut entrer) et charger la zone (tronçons forcés le temps de la pose).
2. **Vider le volume** : toutes les entités dans la boîte de l'arène (sauf joueurs : il n'y en a pas, l'arène est fermée), puis tous les blocs remis à l'air, sauf sous l'emprise des structures d'une arène qui a un `sol` (7.1) : là, terre jusqu'à `sol - 1` et herbe en `sol`, comme dans `Arene Semaine`. Les entités d'un tronçon se chargent après ses blocs : l'import attend qu'elles soient là (jusqu'à 10 s) avant de vider, sinon les cadres d'une pose précédente, encore sur le disque, reviendraient à côté des nouveaux. L'import s'étale donc sur quelques ticks. Sans ce vidage, une nouvelle pose garde les cadres, mannequins et colles de Create de la précédente (un doublon par pose) et les blocs hors du nouveau volume. La boîte est donnée dans le fichier de l'arène (`boite`, voir 7.1).
3. Charger les couches de la structure (liste `couches` du fichier de l'arène, en pratique **une seule** : `exports/<f>.nbt`) via le `StructureTemplateManager` du serveur, et les poser au point indiqué, entités comprises, sans mise à jour des voisins (pas de sable qui tombe ni de Create qui démarre pendant la pose), avec `setLiquidSettings(LiquidSettings.IGNORE_WATERLOGGING)` (`setKeepLiquids` n'existe pas en 1.21.1 ; aucune eau de la dimension conservée dans les marches, bougies et lanternes : c'est ce qui noyait les Abysses dans `Arene Semaine`, posées dans l'océan ; dans le vide, le risque disparaît presque, on garde le réglage par sûreté). Le sable ne tombe pas : ce qu'il y a dessous (sol compris) est posé dans le même tick.
4. **Filtrer pendant la pose** (un `StructureProcessor` à nous) :
   - `minecraft:barrier` → air (décision de Duncan du 2026-11-08 : plus de parois invisibles ; c'est ce que faisaient les `sans_barrieres_*.nbt`) ;
   - **blocs de commande : liste de ce qu'on garde** (`arena/ArenaCommandFilter`), tout le reste est **vidé** : le bloc reste, sa commande devient vide. Le retirer couperait la chaîne qui en part : tous les portails des Portes pendent derrière un bloc répétitif dont la commande (`gamerule commandBlockOutput false`) est retirée, et chacune des 79 têtes de chaîne `glowing` des Ténèbres lance une chaîne de pièges à garder. **Cible locale obligatoire** : `@s`, ou un sélecteur borné (`distance=..N` ou `dx/dy/dz`) ; `@p` et `@a` nus atteignent les joueurs de toutes les dimensions et sont retirés. `execute` est suivi à travers `positioned`, `align`, `as`/`at` (cible locale), `anchored`, `facing`, `rotated`, `if`/`unless block|score|entity` ; `in`, `store` et le reste font retirer la commande. Gardés : `tp`/`teleport` d'une cible locale vers des coordonnées de la boîte (portails des Portes ; vers une entité : retiré), `effect give` sauf `glowing` (pièges : lenteur, cécité…), `setblock`/`fill`/`summon` limités à la boîte, sans bloc de commande, de structure ni de jigsaw (pièges du Piège, prismarine des Abysses), `playsound`, `particle` (spectateurs locaux), `title`/`tellraw` locaux, les **minuteries** des pièges (`scoreboard objectives add <x> dummy`, `scoreboard players set|add|remove|reset` sur un faux joueur `#…`), `damage` local (enclumes du Piège) et `kill` local limité à `type=item`. Retirés : `time`, `gamerule`, `difficulty`, `weather`, `setworldspawn`, `forceload`, `kill` sans filtre de type, `effect give … glowing` (326 blocs de commande dans les Ténèbres en posent : une surbrillance visible par tous, qui brouille le contour réservé à sa colonie et le repère « porteur de batte »), et tout ce qui n'est pas reconnu. Une commande retirée par prudence se remettra à la main dans la liste si un piège en a besoin ;
   - chaque bloc de commande rencontré (gardé ou retiré, avec sa commande) est écrit dans un rapport `logs/interregne-arenes-import.txt`, pour relecture.
5. **Assèchement des Abysses** : tranché pendant T1, **pas nécessaire**. L'eau qui noyait les Abysses dans `Arene Semaine` venait de l'océan autour ; dans leur dimension, l'eau reste où la structure la met (même nombre de blocs d'eau 100 ticks après la pose, GameTest `lesAbyssesStayAsBuilt`). Les volumes `semaine_abysses_air_*.nbt` ne sont pas copiés.
6. Mémoriser la version posée (`SavedData` `interregne_arenes`), libérer les tronçons, **ouvrir**.

La pose d'une grande arène fige le serveur quelques secondes (les Abysses font ~600 ko compressés). Une seule arène est posée à la fois (celle qui ouvre), à minuit ou au démarrage, avant ou sans joueurs dedans ; le journal l'annonce (« Arène des Abysses : pose en cours… »).

**GameTests** : le réglage `arena.autoImport` (vrai par défaut) est coupé dans le serveur de GameTest (propriété système dans la configuration de lancement `runGameTestServer`), pour ne pas poser une arène au démarrage de chaque série de tests. Le test d'import appelle l'import lui-même.

Commandes d'admin (permission 2) : `/arene importer <id>` (forcer une nouvelle pose), `/arene verifier <id>` (voir 3.9).

**Résultat sur les arènes posées en test** (rapport de pose) : Portes 48/54 blocs de commande gardés, Ténèbres 237/322, Piège 98/101, Abysses 7/9.

Les fichiers `.nbt` sont **copiés** de `atelier/exports/` vers `mod/src/main/resources/data/interregne/structure/arene/` (les noms gardent le nom d'origine). La refonte des builds (lots 5-8) remplacera ces copies.

### 3.4 Rotation : une arène par jour

**En jeu** : chaque jour, une arène différente est ouverte. Le message de connexion et le HUD disent laquelle.

- Le **jour** est le jour réel de la semaine, à l'heure de Paris (lundi = 1re arène de la liste… dimanche = 7e). La liste et son ordre sont dans `Config` (`arena.rotation`, par défaut l'ordre de `semaine.json` : Croissant, Feu, Jungle, Piège, Abysses, Ténèbres, Portes).
- **Forçage admin** : `/arene ouvrir <id>` (ouvre celle-ci et ferme les autres jusqu'au prochain `auto`), `/arene fermer` (aucune arène), `/arene auto` (retour à la rotation). Mémorisé dans le `SavedData`, donc tient après un redémarrage.
- **Pendant une partie** (permission 2) : `/arene gimmick` (l'événement de l'arène où l'on joue, tout de suite, sans préavis), `/arene largage` (largage en arène ouverte, coffre qui sort du sol en arène fermée), `/arene freekit` (tous les kits gratuits jusqu'à la fermeture ou un second `/arene freekit` ; un kit pris gratuit n'est pas acheté).
- **Changement de jour avec des joueurs dedans** : annonce 60 s avant minuit (heure de Paris) aux joueurs dedans, en titre à l'écran et dans le chat, seulement si l'arène de demain est une autre (`ArenaRuntime.warnBeforeMidnight`) ; puis sortie propre de tout le monde (comme `/arene quitter`), puis pose de l'arène du jour. La partie n'est pas prolongée et les kits achetés ne sont pas remboursés (question ouverte 8).
- Une arène dont le fichier est marqué `"active": false`, ou qui n'a pas 4 apparitions valides, **ne s'ouvre jamais** : la rotation saute ce jour-là (aucune arène), avec un message.

Logique pure (`ArenaRotation.open(LocalDate, override, list)`) testée en JUnit.

### 3.5 Entrer, sortir : l'inventaire n'est jamais perdu ni dupliqué

C'est la partie la plus sensible du mode. La règle d'or : **le fichier du joueur (`playerdata`) fait foi**, et la sauvegarde d'inventaire porte un **état** qui dit jusqu'où on est allé.

**Où vit le numéro de partie.** Dans `getPersistentData().getCompound("PlayerPersisted")` du joueur (`interregne_arene_partie`, plus `interregne_arene_retour` : position, angle et dimension de retour). NeoForge ne recopie que ce sous-tag lors d'un `Clone` (vraie mort, retour de l'End) : rangé ailleurs, le numéro disparaîtrait à la première vraie mort, et la sauvegarde serait prise pour une orpheline et jetée avec l'inventaire de survie dedans.

**La sauvegarde** : fichier `world/interregne/arene/<uuid-joueur>.dat`, écrit **atomiquement** (fichier temporaire, puis renommage). Champs : numéro de partie, **état** (`en_attente`, `validee`, `rendue`), colonie d'arène, et le contenu ci-dessous.

**Tout se fait dans un seul tick du serveur** (l'enregistrement automatique de Minecraft ne peut pas s'intercaler) ; seuls les plantages au milieu d'une étape sont à prévoir, et c'est ce que couvrent les états.

**Les exceptions attrapées comptent aussi** (corrigé en T2) : une exception levée pendant l'entrée (composant d'objet impossible à encoder, réflexion Accessories, écouteur d'un autre mod sur le retrait des effets) remonte jusqu'à Brigadier, qui l'attrape, et le serveur continue. Sans précaution, le joueur resterait vidé, sans numéro de partie, avec une sauvegarde `en_attente` que la réconciliation jetterait. Donc : une erreur avant que la sauvegarde soit sur le disque remet la grille et le curseur et annule l'entrée ; une erreur après pose le numéro de partie sur le joueur (la sauvegarde est celle de cette partie) et fait la sortie complète, qui rend tout. Si la sortie échoue elle aussi, la partie et la sauvegarde restent : `/arene quitter` réessaie, et la réconciliation fait la sortie à la connexion.

**La sortie ne doit pas échouer pour la même raison** (corrigé à la seconde relecture de T2) : l'exception qui a fait échouer l'entrée se reproduirait à l'identique au nettoyage de la sortie (l'effet qui l'a provoquée est toujours actif), à chaque nouvel essai, et l'inventaire de survie ne serait jamais rendu (joueur vidé, `/arene quitter` qui détruit à chaque fois ce qu'il a ramassé entre-temps). Donc chaque étape du nettoyage (grille et curseur, inventaire d'arène, Accessories, effets, modificateurs) et, dans la restitution, les effets, les emplacements Accessories, le mode et l'équipe sont **indépendants** : une erreur est journalisée et la suite continue, la restitution des objets a toujours lieu (des accessoires sans emplacement lisible vont dans l'inventaire). Et les écouteurs de connexion, déconnexion, arrêt, changement de dimension et tick attrapent toute exception : une exception sortie de `PlayerLoggedOutEvent` laisserait un joueur fantôme dans la `PlayerList` (ni enregistré ni retiré), sortie de `PlayerLoggedInEvent` elle l'expulserait à chaque connexion.

**Sauvegarde illisible ou impossible à écrire** (corrigé à la seconde relecture de T2). Une sauvegarde **présente mais illisible** (fichier tenu un instant par un antivirus, un logiciel de sauvegarde ou OneDrive sous Windows, ou abîmé) n'est jamais prise pour une sauvegarde absente : ce serait une partie orpheline, l'inventaire de survie perdu, puis écrasé par la sauvegarde de l'entrée suivante. Rien ne bouge (partie, inventaire d'arène et fichier restent, le joueur n'est même pas renvoyé hors de l'arène), le joueur et les admins en ligne sont prévenus une fois, et la sortie ou la réconciliation est retentée toutes les 10 s tant qu'il est en ligne, puis à chaque connexion. « Présente » se teste avec `Files.notExists` : un fichier dont on ne peut même pas vérifier l'existence compte comme là. Au démarrage, une sauvegarde illisible attend la connexion de son joueur sans arrêter la lecture des autres. Même règle quand la sauvegarde ne peut pas être marquée `rendue` (étape 1 de la sortie) : rien ne bouge, nouvel essai.

**Monde solo** (serveur intégré, celui de `runClient`) : Minecraft recharge l'**hôte** depuis la balise `Player` de `level.dat`, pas depuis `playerdata/<uuid>.dat`, et n'écrit cette balise qu'à un enregistrement complet du monde. Chaque enregistrement du fichier du joueur (étape 6 de l'entrée, étape 4 de la sortie) réécrit donc aussi `level.dat` pour l'hôte (`storageSource.saveDataTag`, entrée `accesstransformer.cfg`), et la réconciliation du démarrage lit le numéro de partie de l'hôte dans `level.dat`, comme le fera `PlayerList.load`.

**Entrée** (`/arene rejoindre` pour l'instant, voir question ouverte 2) :

1. Refusée si : aucune arène ouverte, joueur mort, en créatif/spectateur, déjà dans une dimension d'arène, une sauvegarde de ce joueur encore sur le disque (après une réconciliation : une sauvegarde à jeter part, une illisible reste ; écrire celle de l'entrée par-dessus détruirait la seule copie de ce qu'elle contient), sa colonie (3.7) attaquante ou défenseuse d'un assaut en cours ou d'une marche de guerre, ou ayant reçu un coup dans les `combatLockSeconds` dernières secondes (même règle pour `/arene quitter`).
2. On retire **la grille d'artisanat 2×2** (`inventoryMenu.getCraftSlots()`) et **l'objet tenu au curseur** (`containerMenu.getCarried()`), **puis** `player.closeContainer()`. Dans cet ordre (corrigé en T2) : fermer l'écran d'abord ne laisse rien à récupérer, Minecraft range la grille et le curseur dans l'inventaire, ou les **jette au sol** s'il est plein (`InventoryMenu.removed`, `clearContainer`).
3. On tire un **numéro de partie** (UUID) et la **colonie d'arène** du joueur (3.7).
4. On écrit la sauvegarde, état `en_attente` : inventaire complet (41 cases : barre, sac, armure, main gauche), grille 2×2 et curseur (rangés à part, rendus dans l'inventaire à la sortie), **tous les emplacements Accessories** (bijoux, grimoire de sorts, carquois : la pile RPG Series s'en sert ; API à vérifier dans `accessories-neoforge-1.1.0-beta.52`), XP (niveau, progression, total), effets actifs, vie, faim, saturation, mode de jeu, équipe de tableau des scores, position, angle et dimension de départ. Si l'écriture échoue : message au joueur, entrée annulée, rien d'autre ne bouge.
5. On vide tout (y compris grille, curseur, Accessories), on retire les effets, on écrit le numéro de partie et la position de retour dans `PlayerPersisted`, on passe le joueur en **mode Aventure** (il ne peut ni casser ni poser de bloc), on le téléporte à un point d'apparition, on lui donne le kit de base.
6. On **enregistre le fichier du joueur** (`PlayerList.save(ServerPlayer)`, `protected` : deux entrées `accesstransformer.cfg`, `PlayerList` **et** `IntegratedPlayerList`, qui la redéfinit pour le monde solo).
7. On réécrit la sauvegarde en état `validee`.

**Sortie** (`/arene quitter`, fermeture de l'arène, déconnexion, arrêt du serveur, passage dans une autre dimension par n'importe quel moyen, ou vraie mort malgré tout) :

0. Un drapeau **« sortie en cours »** est levé pour ce joueur : l'écouteur de changement de dimension l'ignore tant qu'il est levé (sinon la téléportation de retour relancerait la sortie au milieu d'elle-même).
1. On réécrit la sauvegarde en état `rendue`, **avant de toucher à quoi que ce soit** (corrigé à la seconde relecture de T2). Si l'écriture échoue, rien ne bouge : sortie suspendue et retentée (voir « Sauvegarde illisible ou impossible à écrire »). Écrite après la restitution, un échec de cette écriture puis de la suppression (même fichier, même verrou) laissait une sauvegarde `validee` à côté d'un joueur enregistré sans partie, et la réconciliation suivante la rendait une seconde fois **par-dessus** tout ce qu'il avait gagné depuis. Avant, c'est aussi sûr : rien n'est sur le disque avant l'enregistrement du joueur (étape 4), et un plantage entre les deux trouve « partie N + `rendue` », une sortie de plus.
2. On **détruit** la grille 2×2 et l'objet au curseur, **puis** `player.closeContainer()` (dans l'autre ordre, Minecraft les remettrait dans l'inventaire de survie fraîchement rendu : du matériel RPG sortirait gratuitement de l'arène). Quand le joueur quitte la dimension par un autre chemin (`/tp`, portail), Minecraft **jette** la grille et le curseur là où il se tenait (le joueur retiré de la dimension n'est plus « vivant » pour le menu) : ils sont détruits dès `EntityTravelToDimensionEvent`, avant le changement. On vide l'inventaire d'arène, **tous les emplacements Accessories**, on retire les effets et **tous les modificateurs d'attributs de l'arène** (taille, vitesse, saut, gravité, recul, voir lot 3). L'objet mis de côté par la batte (5.5) appartient au kit : il est détruit avec le reste. Chaque étape à part (voir « La sortie ne doit pas échouer pour la même raison »).
3. On restitue tout depuis la sauvegarde, case par case (grille et curseur d'origine rangés dans l'inventaire), mode de jeu et équipe d'origine. Ce qui ne trouve pas de place (inventaire plein, emplacement Accessories disparu) n'est **pas** jeté au sol, qui serait celui de l'arène : il attend dans `PlayerPersisted` (`interregne_arene_reste`, enregistré avec le reste) et lui est donné une fois sorti de l'arène, à ses pieds si son inventaire est toujours plein.
4. On retire le numéro de partie de `PlayerPersisted` et on **enregistre le fichier du joueur**.
5. On supprime la sauvegarde. Si la suppression échoue, elle est déjà `rendue` : jetée à la prochaine connexion, jamais rendue deux fois.
6. On téléporte le joueur à sa **position de départ** (sauf déconnexion et arrêt du serveur, voir plus bas), **puis** on retire `interregne_arene_retour` (un plantage entre les deux le retrouve à la connexion), on baisse le drapeau.

**Au retour d'un joueur** (connexion) et au démarrage du serveur, on réconcilie (logique pure `ArenaStashState`). Au démarrage, les joueurs sont hors ligne : on ne règle que les lignes « jeter la sauvegarde » (numéro lu dans `playerdata/<uuid>.dat`, `NeoForgeData.PlayerPersisted`) ; tout ce qui rend des objets attend la connexion du joueur.

| Joueur (`PlayerPersisted`) | Sauvegarde | Ce que ça veut dire | Action |
|---|---|---|---|
| pas de partie | absente | cas normal | rien (s'il se trouve dans une dimension d'arène : téléporté à `interregne_arene_retour`, voir déconnexion) |
| pas de partie | `en_attente` | plantage pendant l'entrée, avant l'enregistrement du joueur : l'inventaire est encore dans son fichier | **jeter la sauvegarde, ne rien restituer** (sinon duplication) |
| pas de partie, dans une arène | `validee` | le joueur a été enregistré dans l'arène, puis a perdu son numéro (ne devrait plus arriver grâce à `PlayerPersisted`) | **sortie complète** (le numéro remis sur le joueur et enregistré d'abord, puis on vide ce qu'il porte, on restitue), journal en erreur |
| pas de partie, hors des arènes | `validee` | sans doute une sauvegarde déjà rendue dont la suppression a échoué (ne devrait plus arriver : `rendue` est écrite en premier) | **rien ne bouge** : la rendre écraserait tout ce qu'il a gagné depuis. Sauvegarde renommée `<uuid>-<date>.a_verifier` (plus lue ni à la connexion ni au démarrage), journal en erreur, admins en ligne prévenus |
| pas de partie | `rendue` | plantage après l'enregistrement de sortie, avant la suppression | jeter la sauvegarde |
| partie N | N, `en_attente` ou `validee` | le joueur était dans l'arène | **sortie** : on ne reprend jamais une partie après une déconnexion |
| partie N | N, `rendue` | plantage pendant la sortie, avant l'enregistrement du joueur | **sortie** : les objets rendus avant le plantage n'avaient pas été enregistrés, rien ne double |
| toute | présente mais illisible (ou sans numéro ni état lisible) | fichier tenu par un autre programme, ou abîmé | **rien ne bouge** ; joueur et admins prévenus ; nouvel essai toutes les 10 s et à la connexion |
| partie N | absente ou autre numéro | ne devrait jamais arriver | on vide l'inventaire d'arène, on retire la partie, journal en erreur, admins en ligne prévenus |

**Cas par cas** :
- **Déconnexion** (`PlayerLoggedOutEvent`) : on fait la sortie **sans téléporter** (pas de changement de dimension sur un joueur en cours de retrait). Le joueur est enregistré dans l'arène, avec son inventaire de survie et sans partie ; à sa reconnexion, il est téléporté à `interregne_arene_retour`, **pas** à l'apparition du monde. Si la victime avait été frappée depuis moins de `killCreditSeconds`, la déconnexion compte comme une mort créditée au dernier frappeur (kill, shutdown éventuel).
- **Arrêt du serveur** : `ServerStoppingEvent` fait sortir tout le monde (même règle que la déconnexion) avant l'enregistrement final.
- **Mort** : annulée dans l'arène (3.6). Si une vraie mort passe malgré tout (un autre mod qui contourne l'événement), **aucune sortie ne se fait sur le cadavre** (corrigé en T2) : ce qui lui serait rendu disparaîtrait à la réapparition (`keepInventory` coupé, `DeathRule` ignoré en arène). Fermeture de l'arène, déconnexion ou arrêt du serveur pendant l'écran de mort laissent la partie et la sauvegarde en place ; un joueur enregistré mort voit sa réconciliation remise à sa réapparition. Le numéro de partie survit au `Clone` ; à la réapparition vanilla (`PlayerRespawnEvent`), on fait la sortie **au tick suivant** : pendant cet événement, la connexion pointe encore sur le joueur mort, et une téléportation déplacerait le cadavre au lieu du joueur. Les objets du kit tombés au sol restent dans l'arène, sont détruits à la fermeture et ne peuvent pas en sortir (l'inventaire d'arène est vidé à chaque sortie). `LivingDropsEvent` est en plus annulé pour tout joueur d'arène.
- **Changement de dimension non prévu** (`/tp` d'un admin, portail, autre mod) : `PlayerChangedDimensionEvent` d'une arène vers ailleurs déclenche la sortie, puis le joueur est renvoyé à **sa position de départ enregistrée**, pas là où on l'a envoyé (sinon toute faille de téléportation deviendrait un transport gratuit vers n'importe qui). Un joueur qui arrive dans une arène **sans** partie (hors créatif/spectateur) est renvoyé à `interregne_arene_retour` s'il en a une, sinon à l'apparition du monde.

**Accessories** : lu par réflexion (`AccessoriesCapability.getOptionally`, `getContainers`, puis `getAccessories` et `getCosmeticAccessories` de chaque emplacement, de simples `SimpleContainer` ; vérifié dans `accessories-neoforge-1.1.0-beta.52`), cosmétiques compris, rangés par nom d'emplacement et indice. Accessories n'est pas une dépendance du mod. Si son API ne correspond plus, l'entrée est refusée à tous (on ne saurait ni mettre à l'abri ni vider ces emplacements).

**Curios** (dans le pack depuis : sac Sophisticated au dos, anneau et collier de Jewelry, grimoire, parchemin, carquois et talisman de Spell Engine, reliques) : traité exactement comme Accessories par `ArenaCurios` (réflexion sur Curios API 9.5.1 : `CuriosApi.getCuriosInventory`, `getCurios`, puis `getStacks` et `getCosmeticStacks` de chaque type d'emplacement), mis à l'abri à l'entrée, vidé à l'entrée, à chaque mort d'arène et à la sortie, rendu à sa place. Un sac Sophisticated garde son contenu dans les données du monde sous l'identifiant porté par la pile : mis à l'abri puis rendu comme pile, il revient entier, et personne ne peut l'ouvrir entre-temps. Sans cela (relecture ARE-01, 2026-12-16), un livre de sorts ou une armure du kit glissés dans un emplacement Curios, ou dans le sac porté au dos, sortaient de l'arène. API illisible : entrée refusée à tous. GameTest : `ArenaCuriosTests`.

**Deux sorties trop généreuses, corrigées le 2026-12-16** (`ArenaReturnTests`) : la vie rendue était plafonnée au maximum du moment, avant que l'armure et les curios rendus ne le remontent (40 PV max, ressorti à 20/40) : elle est complétée aux ticks suivants, sauf coup reçu entre-temps. Et `/arene rejoindre` en pleine chute effaçait la chute puis ramenait au point de départ : l'entrée est refusée en pleine chute (« Pas en pleine chute : pose-toi d'abord. »).

**Fermeture de l'arène** (changement de jour, `/arene fermer`, `/arene importer` de l'arène ouverte) : tout le monde sort aussitôt, avec retour au départ. L'avertissement de 60 s attend la question ouverte 8.

**Sacs à dos** (Sophisticated Backpacks) : ce sont des objets, ils partent dans la sauvegarde comme le reste. **Coffre de l'Ender** : inaccessible dans l'arène (mode Aventure, pas de coffre de l'Ender dans les kits).

**Gardes à ajouter au code existant** : `DeathRule` (aucune perte de pièces), `SafeZoneGuard` et `AssaultRespawn` ne s'appliquent pas dans une dimension d'arène. `ColonyColors.sync()` lit la colonie de la session pour un joueur en arène (3.7).

### 3.6 Mort et réapparition

**En jeu** : à la mort, l'écran ne devient pas rouge ; la caméra s'élève au-dessus du lieu de la mort, un écran de réapparition montre un compte à rebours de 4 s, les **4 points d'apparition** (boutons sur une mini-carte, le plus éloigné des ennemis présélectionné) et le bouton « Changer de kit ». À la fin du compte à rebours, le joueur réapparaît au point choisi avec son kit, **invulnérable 3 s** (halo visible) ; l'invulnérabilité saute dès qu'il frappe.

**Comment** : dans une dimension d'arène, la mort vanilla **n'a jamais lieu**. Un écouteur `LivingDeathEvent` en priorité **la plus haute** l'annule, remet la vie au maximum, et fait passer le joueur en état **« mort d'arène »** pour la durée du compte à rebours, puis le fait réapparaître. Cet écouteur arrive **dans la même tâche que la sauvegarde d'inventaire** (T2) : sans lui, une mort dans l'arène serait une vraie mort vanilla. Il ne vise que les joueurs en partie (un joueur sans partie est renvoyé hors de l'arène dès qu'il y arrive, 3.5). Depuis T3 : état « mort d'arène » et point choisi, ci-dessous (`arena/ArenaDeath`, côté client `client/arena/ArenaDeathCamera` et `ArenaRespawnScreen`, paquets `ArenaDeathPayload` / `ArenaSpawnChoicePayload`). Le kit rendu à la réapparition reste le kit de base tant que les kits ne sont pas des données (T7) ; le bouton « Changer de kit » est grisé jusque-là.

**État « mort d'arène » (pas le mode Spectateur).** Le mode Spectateur est exclu : son menu (touches 1-9, molette) permet de se téléporter vers **n'importe quel joueur en ligne, dans n'importe quelle dimension** ; un mort d'arène pourrait se rendre chez un joueur de l'Overworld (base ennemie comprise), voler à travers les murs pour repérer l'arène, et la touche « contours » ferait briller tout le monde. À la place :
- le joueur reste en **Aventure**, rendu **invisible** (et ses objets en main masqués), **invulnérable** (nos gardes annulent tout dégât reçu), immobile (modificateurs d'attributs à identifiant fixe : vitesse 0, saut 0, gravité 0), sans collision (équipe temporaire `arene_morts`, règle de collision « jamais ») ;
- il est déplacé au **point de vue** de l'arène (champ `vueMort` du fichier, sinon 5 blocs au-dessus du haut de la boîte, en son centre), ce qui règle aussi la mort dans le vide (plus de dégâts du vide en boucle). Ce point est **toujours hors de la boîte** (`/arene verifier` refuse le contraire) : le mort garde une boîte de collision, et une flèche, un sort ou le grappin qui passerait par là s'arrêterait sur lui. En plus, aucun projectile ne le touche (`mixin/ArenaDeadPlayerMixin`, côté client par l'équipe `arene_morts`) ;
- toute attaque, utilisation d'objet ou interaction de sa part est annulée ; les soldats et sorts ne le ciblent pas ;
- côté client, la caméra est posée sur un point fixe au-dessus du lieu de la mort (entité caméra locale, `Minecraft.setCameraEntity`), et l'écran de réapparition s'affiche.

Pourquoi plutôt que la vraie mort :
- le joueur ne passe jamais par l'écran de mort vanilla, dont le bouton « Réapparaître » le renverrait dans le monde normal (lit, point d'apparition) ;
- aucun objet ne tombe, aucun écouteur de mort d'un autre mod ne se déclenche (MineColonies, Accessories, Spell Engine…), pas d'événement `Clone` ;
- les messages de mort vanilla sont remplacés par notre fil des kills (lot 4).

La chute dans le vide passe bien par la mort : les dégâts du vide déclenchent le même écouteur. Mais le vide vanilla ne frappe que 64 blocs sous le bas du monde, très loin sous une arène flottante : c'est `mortSous` (7.1) qui tue, vérifié à chaque tick pour tout joueur en partie passé sous cette hauteur (livré en T3 : le champ était lu mais rien ne s'en servait).

Ce que lâche un joueur tué : une partie de ses munitions (lot 3), rien d'autre.

Réglages : `arena.respawnSeconds` (4, entre 3 et 5), `arena.spawnProtectionTicks` (60), `arena.killCreditSeconds` (10).

### 3.7 Camps : les colonies

**En jeu** : les joueurs d'une même colonie ne peuvent pas se blesser (coups, flèches, sorts, zones), et se voient avec un **contour de la couleur de la colonie**, à travers les murs. Les alliés d'autres colonies sont des ennemis comme les autres.

**La colonie d'arène** est lue **une seule fois, à l'entrée**, dans l'**Overworld** (là où sont les colonies), avec `IColonyManager.getIColonyByOwner(overworld, joueur)` puis, à défaut, la première colonie où son **rang gère la colonie** (`getPermissions().getRank(joueur).isColonyManager()` : officier, ou rang personnalisé de genre « Gestion »). Jamais `isColonyMember` : dans MineColonies 1.1.1041, il répond vrai pour tout joueur inscrit dans la liste des permissions, Ami, Neutre et Hostile compris (corrigé en T2), ni une simple permission `ACCESS_HUTS`. Elle est mémorisée dans la session et dans la sauvegarde. Tout le reste (équipe, garde de dégâts, paquets, couleur) lit la colonie de la session, à travers un **résolveur** (`ArenaCamps.colonyOf(player)`) que les GameTests peuvent alimenter avec une colonie de remplacement.

**Comment : une équipe du tableau des scores par camp**, uniquement pour les joueurs dans une arène :
- `arene_c<idColonie>` pour une colonie ;
- `arene_j<8 premiers caractères de l'UUID>` pour un **joueur sans colonie**, seul dans son équipe.

Tout joueur d'arène est donc dans une équipe. C'est **obligatoire pour Spell Engine** : `net.spell_engine.internals.target.EntityRelations` ne regarde les équipes vanilla que si **les deux** entités en ont une ; sinon il applique `player_relations` de `config/spell_engine/server.json5`, qui dit `"minecraft:player": "FRIENDLY"` (les sorts de zone n'atteignent pas la cible, les soins de zone ennemis la soignent). On ne touche pas à cette config globale, qui règle aussi le PvP de survie.

Tir ami désactivé dans chaque équipe. Pourquoi des équipes vanilla :
- les flèches, Better Combat et Spell Engine les respectent déjà (`isAlliedTo`, `isAllowFriendlyFire`) : les sorts de soin visent la colonie, les sorts de dégâts l'épargnent, sans rien toucher à Spell Engine ;
- la couleur du contour, elle, vient déjà de `PlayerTeamColorMixin` (RGB de la colonie, via `ColonyColors`) : pas besoin de « la plus proche des 16 couleurs ».

En plus (ceinture et bretelles), un écouteur `LivingIncomingDamageEvent` annule tout dégât entre deux joueurs de même colonie d'arène, en remontant au vrai auteur (projectile, sort, soldat de renfort).

L'équipe d'origine du joueur est mémorisée dans la sauvegarde et remise à la sortie. Au démarrage du serveur, les équipes `arene_*` restées dans `scoreboard.dat` (plantage) sont supprimées.

**Contour visible seulement par sa colonie** : l'effet vanilla « Surbrillance » se voit par tout le monde, ce qu'on ne veut pas. **Petit mixin client** sur `Minecraft.shouldEntityAppearGlowing(Entity)` : vrai si le joueur regardé est dans la même colonie d'arène que soi (colonie envoyée par paquet). Seul mixin client du lot 1.

### 3.8 Score, kills, Influence

**Qui a tué ?** Pour chaque victime, on retient **le dernier joueur qui l'a frappée** et quand (`LivingDamageEvent.Post`, en remontant au propriétaire du projectile, du sort ou du soldat de renfort). À la mort :
1. l'auteur direct des dégâts mortels, s'il est un joueur (ou un soldat d'un joueur) ;
2. sinon le dernier frappeur, s'il a frappé dans les **10 dernières secondes** (chute dans le vide, lave, piège) ;
3. sinon personne (mort « bête » : la série de la victime s'arrête, personne ne gagne).

La déconnexion d'une victime frappée depuis moins de 10 s compte comme une mort créditée (3.5). Un frappeur sorti de la partie (sortie ou déconnexion) ne reçoit aucun kill : ses coups donnés sont oubliés à sa sortie.

**Le score** (classe de logique pure `ArenaScore`, testée en JUnit) :

| Événement | Règle |
|---|---|
| Kill | +1 kill |
| **Première goutte de sang** | premier kill depuis l'ouverture de l'arène du jour |
| **Multi-kill** (double, triple, quadra, penta) | chaque kill à moins de 10 s du précédent fait monter le compteur, **seulement sur des victimes distinctes** ; au-delà de 5, ça reste « penta » |
| **Série** (meurtre en série 3, carnage 4, invincible 5, domination 6, divin 7, légendaire 8+) | kills d'affilée sans mourir ; la mort la remet à zéro |
| **Shutdown** (interruption) | tuer un joueur qui avait une série d'au moins 3 |
| Objectif | point d'entrée `ArenaScore.objective(joueur, idObjectif, points)` : les gimmicks d'arène (lots 5-8) l'appelleront ; aucun objectif n'existe encore |
| Kill par un soldat de renfort | compte pour son propriétaire, mais au tarif « kill par renfort » (réduit), sans multi-kill |

**Contre le farm** (sans plafond de gains : décision de Duncan). Sans garde, tuer la même victime toutes les ~7 s (réapparition 4 s + protection 3 s, plus court que la fenêtre de multi-kill) enchaîne double, triple, quadra, penta, puis penta à chaque kill, plus la série : un second compte laissé immobile dans l'arène serait une source d'Influence illimitée. Règles proposées (à valider, question 14) :
- **même victime** retuée moins de `sameVictimSeconds` (120 s) après son dernier kill par le même tueur : le kill s'affiche dans le fil, mais **ne rapporte aucune Influence** et ne fait monter ni le multi-kill ni la série ;
- **victime inactive** (aucun déplacement ni action depuis `afkSeconds`, 30 s) : même traitement ;
- deux comptes connectés **depuis la même adresse IP** : leurs kills l'un sur l'autre ne rapportent rien (on ne refuse pas l'entrée : deux joueurs d'une même maison sont un cas réel).

**Influence** : **gain fixe**, sans plafond (choix de Duncan), un montant par type d'événement, tous dans `Config` (section 8). Les gains se cumulent (un shutdown en triple kill paie le kill, le triple et le shutdown). Versés immédiatement par `Influence.add(…, "arène : triple kill")`.

Le score de la session (kills, morts, meilleure série, Influence gagnée) vit en mémoire jusqu'à la sortie ; il est affiché dans le HUD et récapitulé dans le chat à la sortie.

**Livré en T4** (`arena/ArenaScore` pour la logique pure, `arena/ArenaScoring` pour le branchement serveur ; l'Influence est versée par un seul `Influence.add` par kill, avec la liste des événements comme raison). Précisions que la conception ne tranchait pas :
- **Série** : `influenceStreak` (2) se paie **à chaque kill fait en étant en série de 3 ou plus**, pas un montant croissant par palier. Les noms de palier (meurtre en série, carnage…) ne servent qu'à l'affichage.
- **Kill par renfort** : paie `influenceReinforcementKill` seul. Il ne compte ni pour la première goutte de sang, ni pour le multi-kill (et ne prolonge pas sa fenêtre), ni pour la série, ni pour l'interruption. Aucun soldat d'arène n'existe encore (T11) : le test se fait en JUnit.
- **Kill non payé** (même victime, victime inactive, même adresse) : affiché, compté dans les kills de la session, mais ni première goutte de sang, ni multi-kill, ni série, ni interruption, ni Influence. La mémoire « même victime » se compte depuis le dernier kill **payé** du couple, survit à la sortie du tueur (sortir et rentrer ne l'efface pas) et se vide à chaque nouvelle ouverture d'arène. Une victime jamais vue bouger n'est pas inactive.
- **Inactivité** : le compteur se remet à zéro sur une **vraie entrée du joueur**, jamais sur ce que le serveur voit de son corps. Sources : le paquet client `ArenaActivityPayload` (touche, bouton, souris, rotation de la **caméra**, au plus un par seconde), un coup donné, et, vu par le serveur, un changement d'emplacement de la barre, une utilisation d'objet (clic droit sur un objet ou un bloc, clic gauche sur un bloc) et un saut. Le saut vu par le serveur est **ignoré dans les 20 ticks qui suivent un coup reçu** : le recul soulève la victime et le serveur le prend pour un saut. Ne comptent pas : la rotation vue par le serveur (Shoulder Surfing tourne la caméra sans tourner le joueur), un déplacement (recul, corps d'un autre joueur : la poussée par collision ne rend donc pas actif), une téléportation du jeu (réapparition). Le client ne distingue pas une rotation imposée par le jeu d'un mouvement de souris : à la réapparition, la caméra de mort s'arrête et la téléportation remet l'angle du point d'apparition, et le client envoie un paquet pour ce virage. Le serveur **ignore donc le paquet d'activité pendant 40 ticks (2 s) après chaque réapparition** (`RESPAWN_GRACE_TICKS`) ; saut, emplacement, objet et coup donné comptent, eux, dès le premier tick. Le premier tick d'une session compte, pour que le compteur parte de l'entrée. Les morts ne comptent pas comme actifs, donc quelqu'un qui reste immobile à son point d'apparition reste inactif d'une vie à l'autre. GameTests : `ArenaIdleTests` (victime poussée, victime qui regarde autour d'elle, victime qui saute, chacune avec un témoin ; victime inactive tuée, qui réapparaît et dont le « paquet » du premier tick est ignoré : le second tueur n'est pas payé) ; ils appellent `ArenaScoring.clientActivity` à la place du paquet, que des joueurs factices ne peuvent pas envoyer : le vrai chemin du paquet n'est couvert que par le test à deux comptes.
- **Adresse IP** : celle de la connexion réseau ; une connexion qui n'en a pas (tests), ou dont l'adresse est de bouclage ou privée (tunnel playit.gg, proxy : tous les joueurs arrivent de 127.0.0.1), ne correspond jamais, et un avertissement est journalisé. Conséquence : derrière un tunnel, le contrôle « même adresse » ne protège plus de rien (le gain se teste donc normalement) ; il ne joue que sur un serveur joignable en direct. Le réparer demanderait le **PROXY protocol** (playit.gg sait l'envoyer, mais Minecraft et NeoForge ne le lisent pas sans un mod dédié) : hors périmètre, à décider seulement si le serveur de Luca passe par le tunnel en production. **Jamais de refus d'entrée par IP** (décision de Duncan, 2026-12-03) : la garde ne porte que sur les gains, l'entrée n'est jamais touchée.
- **Paquet `ArenaEventPayload`** : un par mort (`KILL`, avec tueur, victime, leurs colonies, la série et le multi-kill après ce kill, « par renfort »), plus un `FIRST_BLOOD` et un `SHUTDOWN` quand le kill les a gagnés ; sans tueur, `killer` vaut `NOBODY`. Le client les garde (`ClientArena.events()`) pour le fil des kills et les annonces de T5 ; aucun affichage n'existe encore (le fil de kills reste la ligne de chat de `ArenaKillCredit`).
- **Récapitulatif à la sortie** : une ligne de chat violette (kills, morts, meilleure série, Influence gagnée), puis le score du joueur est oublié.

### 3.9 Données des arènes

Toutes les positions d'une arène sont dans **un fichier de données par arène** : `data/interregne/arene/<id>.json` (format complet en 7.1). Le code n'a aucune coordonnée en dur. La refonte des builds n'aura qu'à remplir ces fichiers.

Contenu : `active`, dimension, version de pose, boîte de l'arène, couches de structure, type (`fermee` ou `ouverte`), 4 apparitions (une par point cardinal, avec l'angle de vue), 4 guichets, socles (avec leur type), zones de largage (arènes ouvertes), point de vue des morts, objectifs (vide pour l'instant), hauteur sous laquelle on est tué, annonce de bienvenue.

Les fichiers sont lus au chargement des données (`AddReloadListenerEvent`) : un `/reload` suffit après une modification. Une erreur de format désactive l'arène fautive (journal en erreur), pas le mod.

**Vérification** : `/arene verifier <id>` téléporte l'admin dans l'arène et contrôle chaque position (apparition et guichet : 2 blocs d'air au-dessus d'un bloc plein ; socle : bloc d'air, à plus de 3 blocs d'une entrée de portail ou d'un bloc de commande gardé ; zone de largage : ciel dégagé ; point de vue des morts : hors de la boîte). Il affiche un rapport avec les positions fautives. Le même contrôle tourne en GameTest.

**Données provisoires fournies** : l'arène **Les Portes** (plein jour, sans Create, la plus simple), `"active": true`, avec les apparitions prises dans `atelier/docs/arene_portes.md` (centre X0 Z0 : est 45 87 0, ouest -45 87 0, sud -15 87 43, nord -14 87 -43), les guichets 3 blocs vers l'intérieur, et 6 socles provisoires placés **à au moins 3 blocs des 16 entrées de portail** (8 couleurs × 2 lieux, relevées dans les blocs de commande de `portes.nbt` : la fiche n'en listait que 10 ; un socle sur une entrée téléporterait celui qui le ramasse). Le guichet sud est à 2 blocs de l'apparition (-15 87 41) : à 3, la case est occupée. Les 6 autres arènes ont un fichier **`"active": false`** avec seulement leurs couches et leurs apparitions de fiche, à compléter : elles ne s'ouvrent pas (pas de guichet ni de socle) tant qu'on ne les a pas passées à `true`.

---

## 4. Lot 2 : guichet et kits

### 4.1 Le guichetier

**En jeu** : à chacun des 4 points d'apparition, un comptoir tenu par un PNJ, « Changer de kit » (son nom affiché, sans autre panneau). Clic droit : le menu des kits.

**Comment** : entité à nous, `ArenaVendor` (pas un villageois, pas un citoyen MineColonies) : immobile, invulnérable, sans IA sauf regarder le joueur proche, non persistante. Elle est posée à l'ouverture de l'arène aux positions `guichets` du fichier de l'arène, et retirée à la fermeture. Le comptoir lui-même fait partie du build (lots 5-8) ; d'ici là, rien.

**Modèle** : provisoire (modèle humanoïde vanilla avec une texture à nous). La place du modèle définitif est prévue : source `art/guichetier/guichetier.bbmodel`, export GeckoLib `assets/interregne/geo/entity/guichetier.geo.json`, `animations/entity/guichetier.animation.json`, `textures/entity/guichetier.png`. Le rendu passe par une classe `VendorRenderer` qu'on remplacera par un rendu GeckoLib sans toucher à l'entité.

### 4.2 Le menu des kits

**En jeu** : une grille de cartes de kit. Chaque carte : icône de classe, nom, 3 à 5 icônes des objets principaux, et le bouton d'achat avec **le prix dedans** (étoile violette d'Influence + chiffre ; vert si payable ; gris avec « avoir/coût » en rouge sinon). Le kit de base est gratuit, toujours disponible. Le kit choisi est marqué.

**Règles** :
- Le kit est donné à la réapparition (et à l'entrée).
- **Changer de kit** : depuis l'écran de réapparition (pendant le compte à rebours ; appliqué à la réapparition), ou au guichet **seulement pendant la protection d'apparition** (3 s après la réapparition, le guichet étant au point d'apparition), avec un délai minimum de `kitSwapCooldownSeconds` (30 s) entre deux changements au guichet. Le changement **garde le nombre de munitions** (converti dans la munition du nouveau kit, plafonné à son plafond) et ne redonne pas d'armes neuves en pleine vie : sans ça, changer de kit au guichet serait un plein gratuit qui contourne les cristaux et le plafond.
- **Modèle de paiement** : par défaut, un kit payant est **acheté pour la session** (jusqu'à la sortie de l'arène), puis redonné gratuitement à chaque réapparition. Voir question ouverte 3.
- Payer = `Influence.tryRemove` (2.), dans le même tick que la vérification, refusé côté serveur si le solde ne suffit pas (le client n'est jamais cru).

### 4.3 Les kits en données

Un fichier par kit : `data/interregne/arene_kit/<id>.json` (format en 7.2). Chaque objet est décrit comme une pile Minecraft (identifiant, nombre, composants), donc enchantements et objets des mods RPG sont possibles. Le kit déclare aussi **sa munition** (lot 3) et où va chaque objet (case de barre, armure, main gauche, emplacement Accessories).

**Armes et armures incassables** : le chargeur ajoute le composant `minecraft:unbreakable` à toute pile qui a une durabilité. Raison : `spell_cost_durability_allowed` vaut `true` dans la config partagée de Spell Engine, chaque sort use l'arme, qui pourrait casser en pleine vie.

Un kit dont un objet est inconnu (mod absent) est désactivé au chargement, avec le nom de l'objet dans le journal.

**Kits provisoires proposés** (prix et contenu à équilibrer, c'est de la donnée) :

| Kit | Prix | Base | Munition |
|---|---|---|---|
| Base | gratuit | épée de fer, arc, armure de cuir, 16 flèches, 4 pains | flèches |
| Mage de feu | moyen | bâton de feu Wizards (`wizards:staff_fire`), robe de mage de feu, grimoire (`wizards:spell_book/fire`) | `runes:fire_stone` |
| Mage de givre | moyen | bâton de givre Wizards (`wizards:staff_frost`), robe de givre | `runes:frost_stone` |
| Paladin | moyen | marteau + bouclier Paladins, armure de paladin | `runes:healing_stone` |
| Archère | moyen | arc long Archers, armure d'archer | flèches |
| Voleur | moyen | dagues Rogues, armure de voleur | aucune (voir question 6) |
| Guerrier | moyen | hache double Rogues & Warriors, armure de guerrier | aucune |

Les identifiants Wizards ci-dessus sont relevés dans le jar (`mod/run/.env-cache/mods/wizards-neoforge-3.1.3+1.21.1.jar`, fichier de langue et `models/item/`) ; ceux des autres mods le seront de la même façon au moment d'écrire les fichiers, jamais devinés.

**Hors périmètre** : l'arbre Skill Tree par kit (lot ultérieur). Voir question ouverte 10 sur les points de compétence déjà acquis en survie.

**Livré en T7** (`arena/ArenaKit`, `ArenaKits`, `ArenaLoadout`, `ArenaKitParts`, `entity/ArenaVendor` ; client `ArenaKitScreen`, `VendorRenderer`) :
- **Guichetier** : `ArenaVendor extends PathfinderMob`, aucune classe MineColonies, invulnérable, immobile, regarde le joueur proche, non persistant. Posé à l'ouverture (`ArenaRuntime.onOpened`, par les trois chemins d'ouverture), **reposé sans doublon** par `ensureFixtures` à l'entrée d'un joueur puis toutes les 100 ticks tant que quelqu'un joue (il disparaîtrait sinon au déchargement des chunks), retiré à la fermeture. Rendu provisoire : modèle humanoïde vanilla, texture à nous `textures/entity/guichetier.png`.
- **Sept kits** dans `data/interregne/arene_kit/` : base (gratuit, flèches 16/32), mage de feu, mage de givre, paladin (runes 20/60), archère (flèches 32/64), voleur et guerrier (mode « recharge », sans munition). **Prix posés : 30 pour les kits « moyens »** : de la donnée, à valider par Duncan. Les kits RPG portent les six sorts de leur classe **sur le plastron**, jamais dans la main gauche : Better Combat la lit vide sous une arme à deux mains (bâtons, double hache, arc long), et les sorts disparaissaient (2026-12-31, contrôlé par `ArenaKitTest`). Identifiants relevés dans les jars ; un objet inconnu désactive le kit au chargement.
- **Acheté pour la session** (décision de Duncan) : redonné gratuitement à chaque réapparition, oublié à la sortie. Paiement par `Influence.tryRemove` côté serveur.
- **Changement de kit** : depuis l'écran de réapparition (appliqué à la réapparition ; un choix reçu alors que le joueur est déjà vivant est refusé, rien n'est débité), ou au guichet : le clic sur le guichetier **pendant la protection d'apparition** et à moins de 4 blocs ouvre une **fenêtre de 15 s** (la protection ne dure que 3 s, trop peu pour lire un menu) ; le joueur n'est pas protégé plus longtemps pour autant. Délai de 30 s entre deux changements au guichet. Les munitions sont converties et plafonnées, jamais un plein gratuit.
- **Écart** : le compte à rebours de réapparition (4 s) continue pendant le menu des kits ; geler le compte tant que le menu est ouvert est une question pour Duncan (passation, section 7).
- GameTests `ArenaKitTests` (avec des kits de test en objets vanilla : le serveur de GameTests ne charge pas les mods RPG) ; JUnit `ArenaKitTest`, `InfluenceTryRemoveTest`. UiShot `arene-guichet`, `arene-guichet-pauvre`, `arene-guichet-reapparition`.
- **Menu des kits** : le nom d'un kit passe sur autant de lignes qu'il faut, jamais coupé ; toutes les cartes prennent la hauteur de la plus haute. Quand la grille complète cacherait une rangée, les cartes passent en **compact** (sans l’icône de classe, déjà en tête des objets, marges serrées, bouton plus bas) : à `854x480@2`, les trois rangées tiennent sans défilement.

---

## 5. Lot 3 : les objets communs

### 5.1 Les socles

**En jeu** : un socle de même forme partout. L'objet flotte et tourne au-dessus ; un rayon de lumière monte, de la couleur de la rareté (blanc courant, bleu, violet, or). Après ramassage, un anneau se remplit sur le socle jusqu'à la réapparition. On ramasse en passant dessus.

**Comment** :
- Bloc `interregne:arena_pedestal` + entité de bloc. Le bloc est posé à l'ouverture de l'arène aux positions `socles` du fichier (après la pose de l'arène, 3.3).
- L'état (contenu, rareté, prochain retour) est géré côté serveur par l'arène ouverte (`ArenaRuntime`), et envoyé au client par la mise à jour de l'entité de bloc.
- Rendu client (`PedestalRenderer`) : objet tournant, rayon (même dessin que le rayon d'une balise vanilla, à la couleur de la rareté), anneau de progression au sol. Modèle du socle : provisoire (bloc JSON simple), à refaire dans Blockbench.
- Chaque socle a un **type** dans le fichier de l'arène : `cristal_petit`, `cristal_gros`, `bonus_petit` (Hâte ou Bond au hasard), `bonus_gros` (Rage ou Bouclier au hasard). Délais de retour dans `Config`.

### 5.2 Munitions de sorts façon Quake

**En jeu** : chaque kit a une munition et un plafond. Les cristaux petit (+5) et gros (+20) en redonnent, sans dépasser le plafond. Un joueur tué lâche une partie de ses munitions en cristaux (par défaut la moitié, arrondie en cristaux de 5). Le HUD affiche le nombre dans un coin.

**Le lien avec les sorts.** Ce qu'on a trouvé dans les jars :
- un sort RPG Series déclare son coût dans sa fiche, par exemple `data/wizards/spell/arcane_beam.json` → `"cost": { "item": { "id": "runes:arcane_stone" } }` ;
- Spell Engine cherche cet objet dans l'inventaire et dans les bourses à runes (`net.spell_engine.internals.cost.Ammo`) et le consomme ;
- les runes sont 6 objets : `runes:arcane_stone`, `fire_stone`, `frost_stone`, `healing_stone`, `lightning_stone`, `soul_stone` ;
- le réglage serveur `spell_cost_item_allowed` (`config/spell_engine/server.json5`) supprime le coût de **tous** les sorts, partout : inutilisable pour l'arène seule.

**Choix : convertir, pas unifier.** Un cristal ne crée pas une munition abstraite : il donne au joueur **des vraies runes du type de son kit** (ou des flèches pour un kit d'archer). Le « nombre de munitions » affiché est le nombre de ces objets dans son inventaire.

| | Convertir (retenu) | Unifier (une munition commune pour tous les sorts) |
|---|---|---|
| Toucher à Spell Engine | non : il consomme ses runes comme d'habitude | oui : mixin dans `Ammo.ammoForSpell` (code interne, change d'une version à l'autre) |
| Effet hors arène | aucun | à empêcher (le mixin devrait vérifier la dimension) |
| Archers (flèches) | même mécanisme | cas à part |
| Limite | un kit = une munition (on conçoit les kits autour d'une école de magie) | aucune |

Les runes et flèches ne peuvent pas sortir de l'arène : l'inventaire d'arène est vidé à la sortie. Les flèches tirées dans l'arène ne se ramassent pas (sinon on contourne le plafond). Les kits n'ont pas de bourse à runes ni d'enchantement « Infinité ».

### 5.3 Petits bonus (15-20 s)

- **Hâte** : vitesse de déplacement +40 %, traînée de particules derrière le joueur.
- **Bond** : force de saut ×2, aucun dégât de chute pendant la durée.

Appliqués par **modificateurs d'attributs** à identifiant fixe (`interregne:arene_hate`, …) plutôt que par effets de potion : on sait les retirer à coup sûr (sortie, mort), et ils ne se mélangent pas aux effets des sorts. Durée dans `Config`.

### 5.4 Gros bonus (retour 3 min après ramassage, sans annonce)

- **Rage** : le joueur grandit jusqu'à ×2,2 en 1 s, 3,96 blocs de haut (×1,5 jusqu'au 2026-12-14, puis « 1,5 fois plus grand » demandé par Duncan, ramené de 2,25 à 2,2 le 2026-12-15 pour passer les portes de 4 blocs ; il devient le géant, voir `docs/oneshot/arenes-geant-conception.md`) (attribut de **taille** `minecraft:generic.scale`, propre à la 1.21, modifié par paliers à chaque tick), gros recul sur ses coups (attribut de recul d'attaque), léger bonus de dégâts, pas lourds (léger tremblement de caméra pour les joueurs proches + poussière à chaque pas). À la fin, il rétrécit d'un coup avec un « pop » et de la fumée.
  - **Couloirs bas** : un joueur de ~2,7 blocs étoufferait ou resterait coincé dans les couloirs de 2-3 blocs des arènes fermées. À chaque palier, la taille visée est plafonnée à la **hauteur libre** au-dessus du joueur (il grandit seulement s'il y a la place, et rapetisse jusqu'à ce qu'elle suffise s'il entre dans un couloir bas), et les dégâts `IN_WALL` sont annulés pendant la Rage (filet).
- **Bouclier** : absorbe un gros montant de dégâts (cœurs d'absorption, en relevant l'attribut d'absorption maximale le temps du bonus) ; il disparaît quand il est vide ou à la fin.

Tout bonus actif est visible sur le joueur (aura de particules de sa couleur) et dans le HUD avec un compte à rebours. Le minuteur de 3 min part **du ramassage** ; aucune annonce de réapparition.

### 5.5 Batte de baseball

**En jeu** : ramassée, elle **remplace** l'objet en main (rendu après). Clic droit maintenu : elle se charge (vibre, brille). Relâchée près d'un ennemi : énorme recul façon Smash Bros, d'autant plus fort que la victime a perdu de vie ; arrêt sur image de 0,2 s à l'impact, puis éjection avec traînée d'étoiles ; son de batte + foule + « HOME RUN ». Elle se casse après **un** coup, ou au bout de 30 s. Un cercle autour du viseur se vide pendant les 30 s, orange puis rouge les 5 dernières secondes avec un tic-tac. Le porteur brille (visible de loin par tous).

**Comment** :
- Objet `interregne:arena_bat` avec une utilisation qui se charge comme un arc (clic droit maintenu : c'est ce que Minecraft sait faire proprement ; le clic gauche est déjà pris par Better Combat). Pas de fiche Better Combat pour la batte.
- L'objet en main avant la batte est mis de côté (dans la session) et rendu quand la batte se casse ; la batte ne peut pas être lâchée ni rangée. À la sortie de l'arène, l'objet mis de côté (un objet du kit) est détruit avec le reste de l'inventaire d'arène.
- Recul : `base + facteur × (vie manquante / vie max)`, multiplié par la charge (formule pure testée en JUnit, constantes dans `Config`).
- Arrêt sur image : paquet vers la victime et le frappeur, qui figent leur caméra et leurs mouvements 4 ticks ; le serveur applique la vitesse d'éjection après ces 4 ticks et suit la victime avec des particules d'étoiles pendant le vol.
- « Visible de loin » : effet Surbrillance vanilla (là, on veut justement que tout le monde le voie ; les blocs de commande qui posaient de la Surbrillance dans les Ténèbres sont retirés à la pose, 3.3, pour que ce repère reste unique).

### 5.6 Bannière de renforts

**En jeu** : on la plante ; 3 soldats tombent du ciel dans un nuage de poussière (2 légionnaires, 1 archère) ; ils attaquent les ennemis du joueur et épargnent sa colonie pendant 30 s, puis disparaissent en fumée. Leurs kills comptent pour le joueur, mais rapportent moins.

**Comment** :
- La bannière est un **objet** dont l'utilisation fait apparaître une **entité** bannière au sol (comme `SiegeBannerEntity`), pas un bloc : en mode Aventure, un joueur ne peut pas poser de bloc.
- **Entités à nous uniquement** : `ArenaSoldier` (mêlée) et `ArenaArcher`, simples créatures (`PathfinderMob`) qui ne connaissent pas MineColonies. **Jamais** de citoyen MineColonies, jamais de pilleur MineColonies (la classe `EntLegionnaire` du mode guerre en est un) : c'est ce qui a gelé le serveur pendant des heures en 2025.
- Elles réutilisent les **fichiers** de modèle, texture et animation GeckoLib du légionnaire et de l'archère (niveau 3 par défaut) avec un petit rendu à elles.
- Elles implémentent **`OwnableEntity`** (UUID du propriétaire) et surchargent **`isAlliedTo`** (allié du propriétaire et de sa colonie d'arène), **au lieu d'entrer dans une équipe** : une entité inscrite dans une équipe y reste par son UUID dans `scoreboard.dat` (global), et un plantage laisserait des entrées orphelines. Spell Engine sait déjà rattacher une entité `OwnableEntity` à son propriétaire (`summoned_relation_to_owner`). Cible : l'ennemi le plus proche à moins de 24 blocs, jamais le propriétaire ni sa colonie.
- Non persistantes (jamais enregistrées dans le monde), retirées à la fermeture de l'arène, à la sortie de leur propriétaire et au redémarrage.

### 5.7 Objets rares : largages et coffres

> Le socle doré a été retiré le 2026-12-15 : les arènes fermées n'ont plus que le coffre qui sort du sol (`arenes-retours-3/largages.md`). Ce qui suit sur le socle doré est historique.

La batte et la bannière ne se trouvent que là :

- **Arènes fermées** : toutes les ~5 min (5 min ± 1 min tiré au hasard), un socle au hasard devient **doré** (rayon or, son distinct) et porte l'un des deux objets. Une fois ramassé, il redevient normal.
- **Arènes ouvertes** : **largage de coffre**. Annonce (texte + son), colonne de lumière à l'endroit de l'impact (une des `zonesLargage` du fichier de l'arène) 10 s avant, le coffre descend lentement. L'ouvrir demande 3 s de clic droit maintenu, interrompues si on reçoit un coup. Il contient la batte ou la bannière.

Le coffre emblématique du site du launcher n'existe pas dans le mod (seulement sur `site/`) : coffre provisoire (modèle de coffre vanilla agrandi), à remplacer par un modèle Blockbench.

L'arène est `fermee` ou `ouverte` dans son fichier de données (Piège, Ténèbres, Abysses fermées ; Croissant, Feu, Jungle, Portes ouvertes ; confirmé par Duncan le 2026-12-03).

**Livré en T8 et T9** (`arena/ArenaPickups`, `ArenaPickupParts`, `ArenaAmmo`, `ArenaCooldowns`, `ArenaBonuses`, `RageScale`, `block/ArenaPedestalBlock`, `item/ArenaCrystalItem` ; client `PedestalRenderer`) :
- Socles posés à l'ouverture et reposés par `ensureFixtures`, sans jamais charger de chunk ; les minuteries ne tournent que si quelqu'un joue dans l'arène. Ramassage **au passage** (boîte au-dessus du socle), rayon de la couleur de la rareté, anneau de retour. Bloc provisoire en JSON simple (Blockbench pour le définitif, lots 5-8).
- Cristaux : de **vraies runes ou flèches** du kit, plafonnées. Pour un kit de mêlée (mode « recharge »), le cristal **raccourcit les temps de recharge** : petit = 25 % de la recharge restante, gros = 100 % (`crystalCooldownSmall`, `crystalCooldownLarge`, décision de Duncan pour le principe, proportion à valider en jeu). À la mort, la moitié des munitions tombe en petits cristaux (comptés avant le vidage de l'inventaire), qui durent 30 s et se convertissent au ramassage, sans jamais entrer dans un inventaire. Les flèches tirées dans l'arène ne se ramassent pas.
- Hâte, Bond, Rage, Bouclier par modificateurs d'attributs `interregne:arene_*`, retirés à la fin, à la mort d'arène et à la sortie. Rage : taille plafonnée à la hauteur libre à chaque tick, étouffement annulé, tremblement de caméra des joueurs proches (`ArenaShakePayload`, réglé par l'option vanilla « effets d'écran »).
- Socle doré dans les arènes fermées seulement (5 min ± 1). Comme seules les Portes (ouvertes) sont actives, `/arene dev socledore` le force pour les tests.
- Remarque de relecture encore ouverte : un socle qui devient doré perd son contenu normal, et un cristal ramassé par un kit de mêlée sans aucune recharge en cours est consommé pour rien. Mineur.
- GameTests `ArenaPickupTests`, `ArenaBonusTests` ; JUnit `AmmoTest`, `RageScaleTest`. UiShot `arene-hud-bonus`, `arene-socle`.

**Livré en T10** (`arena/ArenaBat`, `BatKnockback`, `ArenaBatParts`, `item/ArenaBatItem` ; client `BatClientParts`) : la batte prend la case en main (l'objet d'avant est gardé dans la session et rendu), ne peut être ni lâchée ni rangée (recréée dans sa case si elle en sort), se charge comme un arc (vibre, brille une fois pleine), frappe par un **vrai coup** (donc soumis aux gardes : allié, joueur protégé = rien, batte intacte), crédite le porteur, fige les deux joueurs 4 ticks puis éjecte la victime si elle est toujours là. Cassée après un coup ou à 30 s. Le cercle du viseur suit le viseur de Shoulder Surfing en vue épaule. « HOME RUN » s'écrit en grand au-dessus du viseur chez le frappeur et la victime, à l'arrêt sur image (au-dessus, pour ne jamais couvrir les annonces écrites sous le viseur). Rendu d'objet **provisoire** : objet plat tenu comme un outil (`models/item/arena_bat.json`, parent `item/handheld`), texture 16×16 à nous peinte par `mod/tools/gen_batte_texture.py` (Blockbench MCP ne répondait pas ; modèle définitif au lot 7). GameTests `ArenaBatTests`, JUnit `BatTest`, UiShot `arene-hud-batte`, `arene-hud-batte-epaule`, `arene-hud-batte-rouge`, `arene-hud-homerun`, `arene-batte-objet` (inventaire, en main, au sol).

**Retouche du 2026-12-12 (demande de Duncan)** :
- **Clic gauche simple** : en plus du coup, la victime reçoit une vitesse fixe le long du regard du frappeur (`BatKnockback.TAP_SPEED` 0,6, `TAP_LIFT` 0,4), soit environ 3 blocs de recul pour une victime au sol. La batte reste en main.
- **Charge** (clic droit maintenu) : une petite jauge verticale à droite du viseur (`client/arena/parts/BatGauge`, en unités d'interface, donc à l'échelle de l'interface ; elle suit le viseur de Shoulder Surfing). Elle monte avec la charge, blanche, jaune dès la moitié, puis rouge et tremblante une fois pleine (1 s).
- **Déclenchement** : au relâchement du clic droit, ou au **clic gauche pendant la charge** (le client relâche la charge au début de son tick, avant que le jeu n'avale le clic).
- **Coup chargé à fond = home run** : `BatKnockback.FULL_STRENGTH` (vitesse max, 6 blocs/tick) quelle que soit la vie de la victime ; la formule base + vie manquante ne joue plus que sous la pleine charge.
- **Visée** : regarder vers le haut lance la victime le long de la visée, jusqu'à 60°. À 45° et pleine charge, elle franchit le haut de n'importe quelle arène.
- **Cibles** : la batte frappe aussi le Mannequin d'entraînement.

**Sortie de l'arène = mort** (`arena/ArenaBounds`) : sortir de la `boite` d'une arène par un côté ou par le haut, plus une marge de 2 blocs, tue comme une chute sous `mortSous`. La mort passe par le même chemin : KO, crédit au dernier frappeur, annonce, foule, score. Le bas reste `mortSous`. La boîte contient toute l'arène, plateformes internes comprises, donc sauter d'une plateforme ne tue jamais. Le vérificateur d'arène signale tout arc de tremplin qui sortirait de la boîte. Un joueur en créatif n'est pas concerné par cette règle (il peut voler autour). Le Mannequin suit la même règle et la même limite basse. GameTests `ArenaBatTests` (clic gauche sur un joueur et sur le Mannequin, charge et jauge, éjection d'un joueur et du Mannequin, limites), JUnit `BatTest`, `ArenaBoundsTest`, `BatGaugeTest`, UiShot `arene-hud-charge` (`-vide`, `-jaune`, `-pleine`), RouteShot `batte-ejection-centre` (`tools/captures-arenes/piege-objets.txt`, commande `/arene dev ejecter <pos> <yaw>`).

**Livré en T11** (`arena/ArenaReinforcements`, `ArenaReinforcementParts`, `entity/ArenaSoldier`, `ArenaArcher`, `ArenaBannerEntity`, `item/ArenaBannerItem` ; client `ArenaTroopRenderer`) : soldats à nous (`PathfinderMob`, hiérarchie vérifiée sans MineColonies par un GameTest), modèles GeckoLib niveau 3 du légionnaire et de l'archère réutilisés, alliés du propriétaire et de sa colonie par `isAlliedTo` (aucune équipe de tableau des scores), 30 s puis fumée, partis à la sortie du propriétaire ; ils continuent de se battre pendant la mort d'arène de leur propriétaire. Kill payé `influenceReinforcementKill` ; seul `ArenaScoring.byReinforcement` reconnaît nos soldats par leur type (un loup ou une invocation reste un kill normal du propriétaire). GameTests `ArenaReinforcementTests`, UiShot `arene-renforts`, `arene-renforts-objet`.

**Livré en T12** (`arena/ArenaAirdrops`, `ArenaAirdropParts`, `entity/ArenaCrateEntity` ; client `AirdropClientParts`) : arènes ouvertes seulement, toutes les 5 min, annonce « LARGAGE » (type `AIRDROP` d'`ArenaEventPayload`), colonne de lumière 10 s avant, coffre qui descend lentement, texture à nous. Ouverture : 3 s de clic droit maintenu (`ArenaCrateHoldPayload` toutes les 5 ticks), interrompue par un coup réel reçu (un coup d'allié annulé n'interrompt rien), une attaque, un objet utilisé ou un éloignement. Remarque de relecture encore ouverte : l'ancien coffre non ouvert disparaît dès l'annonce du suivant, pas à son arrivée. GameTests `ArenaAirdropTests`, UiShot `arene-hud-annonce-largage`, `arene-coffre-largage`.

**Retouche du 2026-12-12 (Duncan) : ouverture en un clic.** Un simple clic droit à 3 blocs ou moins ouvre le coffre et donne l'objet **tout de suite** (`ArenaAirdrops.open`). Le maintien de 3 s, `ArenaCrateHoldPayload` et les interruptions ont disparu. Le serveur envoie ensuite `ArenaCrateOpenedPayload` (l'objet gagné et 8 leurres tirés parmi les vraies récompenses), et le joueur voit une révélation d'**1 s tout rond** (`client/arena/parts/AirdropRevealScreen`, chronologie pure `arena/AirdropReveal`) :
- une case unique au centre, une roue qui part à environ 27 objets/s et ralentit jusqu'à l'arrêt sur l'objet gagné à 0,6 s ;
- puis un éclat à la couleur de la rareté (flash, rayons, anneau, objet qui grossit, nom en gras) ;
- l'écran se ferme seul à 20 ticks.

Les sons sont ceux de GachaAddiction, appelés par leur nom, sans dépendance à ses classes : le clic à chaque objet qui passe, puis `gachaaddiction:level<rareté>` au verrouillage. Sans le mod, c'est le son de montée de niveau. La config de GachaAddiction n'est pas touchée : les autres coffres gardent son animation. Le joueur reste vulnérable pendant cette seconde, mais un coup ne reprend rien. La batte passe en rareté « rare », comme la bannière, pour que l'éclat soit coloré. Si un autre écran est ouvert, la révélation est sautée (l'objet est déjà donné). GameTests `arene_largage_clic`, `_loin`, `_coup` ; UiShot `arene-largage-revelation` (`-depart`, `-roue`, `-verrou`, `-recompense`, et `-mesure` qui journalise la durée réelle).

---

## 6. Lot 4 : HUD et son

### 6.1 Le HUD PvP

Dans une dimension d'arène, le HUD du mod (Influence, Couronnes, onglets de touches, bandeau de colonie) est masqué ; le HUD vanilla (vie, barre d'action, icônes d'effets) reste. Le HUD PvP s'ajoute :

| Élément | Place | Détail |
|---|---|---|
| Munitions | coin bas droit | icône de la munition du kit + nombre / plafond ; rouge sous 20 % |
| Série | **au-dessus** des munitions | compteur de kills d'affilée |
| Annonces | centre, en grand | « PREMIER SANG », « DOUBLÉ », « TRIPLÉ », « QUADRUPLÉ », « PENTAKILL », « SÉRIE MEURTRIÈRE »…, « INTERRUPTION » ; entrée en zoom, 2 s, puis fondu ; une file si plusieurs arrivent ensemble |
| Fil des kills | haut droit, **sous les icônes d'effets vanilla** | « tueur [icône] victime », 5 lignes, 6 s chacune ; couleurs : soi en or, sa colonie en couleur de colonie, autres en blanc. Le HUD vanilla dessine les effets en haut à droite (une rangée bénéfiques, une rangée néfastes) ; les sorts RPG en posent beaucoup dans l'arène. Le fil commence donc sous la dernière rangée occupée (0, 1 ou 2), recalculé à chaque image |
| Bonus actifs | haut gauche | icône + compte à rebours de chaque bonus |
| Influence de la session | haut gauche, sous les bonus | étoile violette + total gagné depuis l'entrée |
| Cercle de la batte | autour du **viseur** | se vide en 30 s, orange puis rouge les 5 dernières. En vue épaule (Shoulder Surfing, installé côté client), le viseur n'est plus au centre : le cercle est dessiné à la position du viseur fournie par l'API de Shoulder Surfing (déjà branchée, `CombatCameraPlugin`) ; sans ce mod, au centre de l'écran |
| Réapparition | écran plein | compte à rebours, 4 points sur une mini-carte, « Changer de kit » |

Tout suit l'échelle d'interface, sans troncature ni chevauchement à aucune échelle (vérifié par UiShot à `1553x1011@4`, `1553x1011@2`, `854x480@2`). Icônes plutôt que texte.

Les événements arrivent du serveur par un paquet `ArenaEventPayload` (type, tueur, victime, leurs colonies, série, multi-kill), envoyé aux joueurs de la dimension. Le client choisit l'annonce et sa variante (voir 6.2). Les munitions et bonus passent par un paquet d'état `ArenaStatePayload` à chaque changement.

Cibles UiShot à ajouter (`UiScenarios`) : `arene-hud` (avec **6 effets actifs**, bénéfiques et néfastes, pour vérifier le fil des kills), `arene-hud-annonce`, `arene-hud-batte` (cercle orange et rouge, **en vue épaule**), `arene-respawn`, `arene-guichet`, `arene-guichet-pauvre`, avec données factices (`DevOverrides`).

### 6.2 L'annonceuse (clips privés)

Les clips de Duncan sont dans `atelier/arenePVP/sorted/` (un dossier par phrase, variantes numérotées, `index.json`), **hors git**. Ils ne doivent **jamais** être commités ni aller dans le pack public.

**Constat** : le dossier `atelier/arenePVP/` n'est aujourd'hui **pas ignoré** par git (il apparaît en « non suivi » dans `git status` du dossier principal) : un `git add .` le commiterait. Première chose à faire : l'ajouter au `.gitignore` racine. Comme il n'est pas suivi, il **n'existe pas** dans un autre worktree ni dans un clone.

**Comment** :
1. Tâche Gradle `annonceusePrivee` (dans `mod/env.gradle`), lancée à la main par qui a les clips, avec deux paramètres :
   - `-Psource=<dossier sorted>` (par défaut `atelier/arenePVP/sorted` du checkout ; s'il est introuvable, message clair qui donne l'option, et arrêt) ;
   - `-Pcible=<dossier du jeu>` (par défaut le client de dev `mod/run/client` ; pour l'instance du launcher avec laquelle Duncan joue vraiment, le dossier de cette instance).
   Elle lit `index.json`, convertit chaque `.wav` en `.ogg` mono avec **ffmpeg** (Minecraft ne lit pas le WAV ; si ffmpeg manque, message clair et arrêt), retire les accents des noms (`doublée` → `doublee` : Minecraft refuse les accents dans les noms de ressources), et écrit un pack de ressources dans `<cible>/interregne/annonceuse/` : `pack.mcmeta`, `assets/interregne/sounds.json` (un événement `annonce.<cle>` par phrase, toutes ses variantes dedans : Minecraft en tire une au hasard), `assets/interregne/sounds/annonce/*.ogg`. Le dossier de dev est sous `mod/run/` (ignoré par git) ; celui d'une instance est hors du repo.
2. Le mod active ce dossier tout seul s'il existe, exactement comme le pack de musiques (`MusicPack`) : même code, deuxième dossier.
3. Le client joue `interregne:annonce.<cle>` seulement si l'événement de son existe ; sinon, **texte seul**. Tout marche sans les clips.
4. `checkEnv` ne le signale pas comme « local non partagé » : c'est une exception voulue à la règle « le repo est la seule source de vérité », à écrire dans le `CLAUDE.md` (section environnement partagé) dans la même PR.

**Correspondance événement → clip** (dossiers de `sorted/`) :

| Événement | Clip pour le tueur et sa colonie | Clip pour les autres |
|---|---|---|
| Entrée dans l'arène | `bienvenue` (ou la phrase de bienvenue de l'arène, voir question 11) | — |
| Première goutte de sang | `premier_sang` | `premier_sang` |
| Doublé | `doublée` | `doublée_ennemie` |
| Triplé | `triplée` | `triplée_ennemie` |
| Quadruplé | `quadruplé` | `quadruplé_ennemi` |
| Penta | **aucun clip** (il y a `sextuplé`, pas de quintuplé : question 7) | idem |
| Série de 3 | *(pas de clip)* | `meurtre_en_série_ennemie` |
| Série de 4 | `carnage` | `carnage_ennemi` |
| Série de 5 | `invincible` | `un_ennemi_est_invincible` |
| Série de 6 | `domination` | `un_ennemi_domine` |
| Série de 7 | `divin` | `l_ennemi_est_un_dieu` |
| Série de 8 et plus | `légendaire` | `un_ennemi_est_légendaire` |
| Shutdown | `interruption` | `interruption` |

`ace`, `bienvenue_dans_league_of_legends`, `bienvenue_dans_la_faille_de_l_invocateur` et `_a_verifier/` ne sont pas utilisés.

Le multi-kill prime sur la série quand les deux tombent sur le même kill (une seule voix à la fois, le texte affiche les deux).

### 6.3 Foule et sons des objets

- **Foule** : clameur à chaque kill, applaudissements plus longs pour un multi-kill ou un shutdown, joués pour tous les joueurs de l'arène (pas en positionnel : c'est « le public »).
- **Objets** : ramassage d'un socle (par rareté), socle doré qui apparaît, cristal, Hâte, Bond, Rage (grossissement, pas lourds, pop final), Bouclier (absorbe, se brise), batte (charge, tic-tac, impact, « HOME RUN »), bannière (plantée, soldats qui atterrissent, fumée), largage (annonce, descente, ouverture).
- Fichiers `.ogg` à trouver dans des banques libres (comme les voix des troupes, voir `credits-sons.md`) et rangés dans `mod/src/main/resources/assets/interregne/sounds/arene/`. En attendant, des sons vanilla font l'affaire, et « HOME RUN » est du texte (question 9).
- **`sounds.json`** : la branche des musiques (`claude/musiques-morceaux-223591`) ajoute 48 lignes **à la fin** de `mod/src/main/resources/assets/interregne/sounds.json` (entrées `music.creatif.*`). Les événements de l'arène (`arene.*`) sont donc regroupés **en tête du fichier**, juste après l'accolade ouvrante, pour que git fusionne sans conflit ; la PR le signale quand même.

### 6.4 Musique

- Nouvelle source `MusicSource.ARENE`, **la plus forte** : quand la dimension du joueur est une dimension d'arène et que la pool `arene` a au moins un morceau. Tirage au hasard, jamais deux fois le même d'affilée, comme la pool colonie. `ZoneTracker.update` reçoit un booléen « dans une arène » de plus (testé en JUnit).
- Les 6 morceaux sont sur la branche locale `claude/musiques-morceaux-223591`, **non fusionnée, qu'on ne fusionne pas**. Ils n'iront pas dans le mod : la branche les range dans le pack de musiques (`launcher/pack/interregne/musiques`, publié à part et installé par `syncEnv`). Sans eux, la pool est vide : la source Arène ne gagne pas et c'est la musique de Minecraft qui joue. C'est attendu ; une fois la branche fusionnée et `syncEnv` passé, l'arène jouera ses morceaux sans autre changement (le nom de pool `arene` est déjà celui de la branche).

**Livré en T5** (`client/arena/ArenaHudLayer`, `Announcer`, `ClientArena` ; serveur `arena/ArenaHud`, paquets `ArenaEnterPayload` et `ArenaStatePayload`) : une couche `interregne:arena_hud` au-dessus de la barre d'action. Le HUD du mod et le bandeau de colonie sont masqués tant que `ClientArena.inArena()` ; le paquet d'activité n'est plus envoyé hors de l'arène. Munitions en bas à droite (rouge sous 20 %, icône de recharge pour un kit de mêlée), série au-dessus, bonus et Influence de la session en haut à gauche, fil des kills en haut à droite sous les rangées d'effets vanilla (kill non payé grisé), annonces au centre une à la fois, nom de l'arène en grand à l'entrée. L'état arrive par paquet à chaque changement, jamais à chaque tick ; les comptes à rebours sont calculés côté client. UiShot `arene-hud` (6 effets, noms longs, kill non payé), `arene-hud-annonce` (PENTAKILL), `arene-hud-entree` (« Croissant de glace »). Remarques mineures de relecture encore ouvertes (journal du chantier `mode-pvp`) : la couleur du camp dans le fil et l'icône de la série, à revoir en jeu.

**Livré en T6** (`mod/env.gradle` tâche `annonceusePrivee`, `client/arena/AnnouncerPack`, `AnnouncerKeys`, `arena/ArenaSounds`, `music/MusicSource.ARENE`, `ZoneTracker`) :
- `./gradlew annonceusePrivee` parcourt les dossiers de `atelier/arenePVP/sorted/` (un dossier = une phrase, `index.json` en complément seulement, dossiers commençant par `_` ignorés), convertit en `.ogg` mono avec ffmpeg, retire les accents et écrit le pack dans le client de dev (`mod/run/client/interregne/annonceuse/`), dans `run/client2` s'il existe, et dans **chaque instance Prism qui a déjà joué** (`accounts.json` + `minecraft/logs/`) ; le dossier de construction du zip public (`zip-build`) est écarté et affiché comme tel. Source introuvable : message et arrêt sans échec. Le pack n'est jamais commité ; tout marche sans lui (texte seul).
- **Penta** : texte « PENTAKILL » seul ; clés réservées `penta` et `penta_ennemi` : déposer `sorted/penta/*.wav` puis relancer la tâche suffit, sans code. `sextuplé`, `ace`, `bienvenue*` ne sont jamais joués.
- **Entrée dans une arène** : nom en grand, pas de voix ; clé réservée `entree_<id>` (ex. `sorted/entree_portes/`). Le champ `bienvenue` des fichiers d'arène est lu mais sans effet.
- **Sons** : tous les événements `arene.*` sont en tête de `sounds.json` et pointent vers des sons vanilla. Foule, batte et « HOME RUN » pris dans des banques libres : candidats listés dans `credits-sons.md`, **pas encore téléchargés** (un téléchargement attend l'accord explicite de Duncan, fichier par fichier ; OpenGameArt refuse la lecture automatique, tailles et licences à confirmer à la main). Une fois un fichier récupéré, `python mod/tools/son_arene.py <événement> <fichier> --source … --auteur … --licence …` le convertit, branche `sounds.json` et remplit `credits-sons.md`, sans code.
- Musique : `MusicSource.ARENE` passe devant tout quand le joueur est dans une arène et que la pool `arene` a un morceau ; pool vide tant que la branche des musiques n'est pas fusionnée.
- JUnit `AnnouncerKeysTest`, `ZoneTrackerTest`.

---

## 7. Fichiers de données (formats)

### 7.1 Une arène : `data/interregne/arene/<id>.json`

```json
{
  "active": true,
  "nom": "Les Portes",
  "dimension": "interregne:arene_portes",
  "version": 1,
  "type": "ouverte",
  "boite": { "de": [-60, 60, -60], "a": [60, 140, 60] },
  "couches": [
    { "structure": "interregne:arene/portes", "origine": [-52, 68, -52] }
  ],
  "apparitions": [
    { "cote": "est",   "pos": [45, 87, 0],   "angle": 90 },
    { "cote": "sud",   "pos": [-15, 87, 43], "angle": 180 },
    { "cote": "ouest", "pos": [-45, 87, 0],  "angle": -90 },
    { "cote": "nord",  "pos": [-14, 87, -43], "angle": 0 }
  ],
  "guichets": [
    { "cote": "est", "pos": [42, 87, 0], "angle": 90 }
  ],
  "socles": [
    { "pos": [0, 87, 0], "type": "bonus_gros" },
    { "pos": [20, 87, 14], "type": "cristal_petit" }
  ],
  "zonesLargage": [ [0, 87, 20] ],
  "vueMort": [0, 145, 0],
  "objectifs": [],
  "mortSous": 40,
  "sol": 86,
  "bienvenue": "bienvenue"
}
```

- `active` : obligatoire et explicite. `false` = l'arène ne s'ouvre jamais (fichiers partiels des 6 autres arènes).
- `boite` : volume vidé avant chaque pose (3.3) ; il englobe toutes les couches.
- `couches` : posées dans l'ordre (en pratique une seule, l'export actuel) ; `origine` = coin nord-ouest-bas de la structure, en coordonnées de la dimension (centre de l'arène en X0 Z0). Les origines se déduisent de `semaine.json` en retirant le centre de l'arène dans `Arene Semaine` (exemple : le Feu posé en 204 56 -308 dans un monde où il est centré en 256 -256 → origine -52 56 -52).
- `angle` : orientation du regard, le `yaw` de Minecraft tel quel (0 regarde le sud, 90 l'ouest, 180 le nord, -90 l'est) : l'apparition est regarde vers l'ouest, donc 90.
- `sol` : facultatif. Hauteur de l'herbe du sol d'`Arene Semaine` (86) ; sous l'emprise des structures, l'import pose de la terre du bas de la boîte jusque-là, et l'herbe à cette hauteur, avant les structures (3.1, 3.3). Absent pour la Jungle, qui flotte.
- `version` : informative (rapport de pose) ; l'arène est de toute façon reposée à chaque ouverture.
- `vueMort` : facultatif (5 blocs au-dessus de la boîte, en son centre, sinon) ; toujours **hors** de la boîte (3.6).
- Les valeurs ci-dessus pour les Portes sont **provisoires** (la boîte et le socle d'exemple sont à relever en jeu) : `/arene verifier portes` les contrôle, y compris l'écart avec les entrées de portail.

### 7.2 Un kit : `data/interregne/arene_kit/<id>.json`

```json
{
  "nom": "Mage de feu",
  "icone": "wizards:staff_fire",
  "prix": 30,
  "ordre": 2,
  "munition": { "objet": "runes:fire_stone", "depart": 20, "plafond": 60 },
  "objets": [
    { "case": "barre:0", "pile": { "id": "wizards:staff_fire" } },
    { "case": "tete",    "pile": { "id": "wizards:fire_robe_head" } },
    { "case": "accessoire:spell_book", "pile": { "id": "wizards:spell_book/fire" } },
    { "case": "barre:8", "pile": { "id": "minecraft:bread", "count": 4 } }
  ]
}
```

- Identifiants de l'exemple relevés dans le jar de Wizards 3.1.3. Le nom de l'emplacement Accessories (`spell_book`) est à confirmer dans le jar d'Accessories / Spell Engine.
- `prix` 0 = gratuit ; le kit `base` est obligatoire et toujours gratuit.
- `pile` : format standard d'une pile d'objet Minecraft 1.21 (identifiant, nombre, composants). Le chargeur ajoute `minecraft:unbreakable` à toute pile qui a une durabilité (4.3).
- `case` : `barre:0`…`barre:8`, `sac:0`…`sac:26`, `tete`, `torse`, `jambes`, `pieds`, `main_gauche`, `accessoire:<emplacement>`.
- `munition` facultatif (kits de mêlée).

---

## 8. Réglages (Config)

Nouvelle section `arena` dans `Config.java` (valeurs par défaut proposées, toutes à équilibrer ; aucune n'est une décision de Duncan sauf le principe du gain fixe sans plafond) :

| Réglage | Défaut | Rôle |
|---|---|---|
| `rotation` | croissant, feu, jungle, piege, abysses, tenebres, portes | ordre des jours, lundi d'abord |
| `autoImport` | vrai | pose automatique au démarrage et à l'ouverture ; coupé en GameTest |
| `respawnSeconds` | 4 | compte à rebours de réapparition (3 à 5) |
| `spawnProtectionTicks` | 60 | invulnérabilité après réapparition |
| `killCreditSeconds` | 10 | fenêtre du dernier frappeur (et de la déconnexion créditée) |
| `multiKillSeconds` | 10 | écart max entre deux kills d'un multi-kill |
| `combatLockSeconds` | 10 | pas d'entrée ni de sortie volontaire si on a été frappé depuis moins que ça |
| `sameVictimSeconds` | 120 | même victime retuée avant ce délai : aucun gain |
| `afkSeconds` | 30 | victime inactive depuis ce délai : aucun gain |
| `kitSwapCooldownSeconds` | 30 | délai entre deux changements de kit au guichet |
| `influenceKill` | 5 | |
| `influenceFirstBlood` | 5 | |
| `influenceDouble` / `Triple` / `Quadra` / `Penta` | 3 / 6 / 10 / 20 | bonus en plus du kill |
| `influenceStreak` | 2 | à chaque kill fait en étant en série de 3 ou plus (voir 3.8) |
| `influenceShutdown` | 8 | |
| `influenceReinforcementKill` | 2 | kill par un soldat de renfort |
| `influenceObjectiveDefault` | 5 | si l'objectif ne précise rien |
| `ammoSmall` / `ammoLarge` | 5 / 20 | cristaux |
| `ammoDropShare` | 0.5 | part des munitions lâchée à la mort |
| `crystalRespawnSeconds` | 20 (petit), 45 (gros) | |
| `smallBonusSeconds` / `smallBonusRespawnSeconds` | 18 / 45 | Hâte, Bond |
| `bigBonusSeconds` / `bigBonusRespawnSeconds` | 20 / 180 | Rage, Bouclier |
| `rageScale` / `rageDamageBonus` | 2.2 / 0.2 | 1.5 jusqu'au 2026-12-14, 2.25 le 14/12 (ne passait plus les portes de 4 blocs) |
| `giantSweepReach` / `giantSlamRange` | 7 / 20 | portée du balayage, de l'onde du marteau-pilon (blocs) |
| `giantSlamChargeSeconds` / `giantChargeSpeed` | 5 / 0.1 | charge pleine du marteau-pilon ; vitesse du géant pendant la charge |
| `shieldAmount` | 20 | points de vie absorbés |
| `airdropMinutes` | 5 | arènes ouvertes |
| `batSeconds`, `batKnockbackBase`, `batKnockbackFactor` | 30, 1.5, 4.0 | |
| `reinforcementSeconds` | 30 | |

---

## 9. Risques

| Risque | Gravité | Parade |
|---|---|---|
| **Perte ou duplication d'inventaire** | très haute | protocole de 3.5 (numéro dans `PlayerPersisted`, sauvegarde à états, écriture atomique, tout en un tick, réconciliation) ; grille 2×2, curseur et Accessories couverts ; annulation de la mort livrée **avec** la sauvegarde (T2) ; GameTests qui simulent chaque plantage |
| **Emplacements Accessories** oubliés (bijoux, grimoire de sorts) | haute | sauvegardés, vidés et restitués explicitement par l'API Accessories, à l'entrée **et** à la sortie ; GameTest dédié. API d'un mod en bêta : à vérifier dans le jar au moment de coder |
| **Téléportation détournée** (sortie non prévue de la dimension = transport gratuit) | haute | pas de mode Spectateur (3.6) ; toute sortie non prévue renvoie à la position de départ enregistrée |
| **Farm d'Influence** (second compte, échange de kills) | haute | règles de 3.8 (victimes distinctes, même victime, inactivité, même IP) ; question 14 |
| Mauvaise colonie (dimension, `ACCESS_HUTS`) | haute | colonie lue à l'entrée dans l'Overworld par le rang (`isColonyManager`, pas `isColonyMember`), mémorisée (3.7) ; GameTest dédié |
| Sorts de zone sans effet sur un joueur sans équipe (`player_relations` FRIENDLY) | haute | chaque joueur d'arène a une équipe, solo s'il n'a pas de colonie (3.7) ; GameTest dédié |
| Blocs de commande des arènes qui touchent tout le serveur (`time set` figerait l'heure des colonies) | haute | liste de ce qu'on garde, tout le reste retiré à la pose (3.3) + rapport de pose à relire |
| Gamerules globales : monstres, feu, explosions, météo dans les arènes | haute | biomes à nous sans spawner ni précipitations, gardes par dimension (3.2) |
| Arène abîmée par un piège, doublons d'entités à chaque pose | moyenne | volume vidé puis arène reposée à chaque ouverture (3.3) |
| Pose d'une grande arène qui fige le serveur | moyenne | une seule arène posée à la fois, à minuit ou au démarrage, arène fermée pendant la pose |
| Create absent du serveur dédié | moyenne | les blocs Create deviennent de l'air (Piège, Abysses abîmés) ; à ajouter à la config du serveur de Luca. Le mod ne dépend pas de Create |
| Blocs de commande : comportement différent en dev et sur le serveur dédié | moyenne | en solo et en LAN ils tournent toujours ; sur le serveur dédié seulement si `enable-command-block=true`. Signalé dans le plan de test (10) |
| Mixin serveur du feu | basse | deux points d'entrée stables (`FireBlock.tick`, `LavaFluid.randomTick`) ; sans lui, le feu se propage dans le Feu (gênant, pas grave : l'arène est reposée à l'ouverture suivante) |
| Mixin client du contour | basse | cible stable et connue (`Minecraft.shouldEntityAppearGlowing`) ; sans lui, seul le contour manque |
| Kits qui référencent des objets d'un mod mis à jour | basse | kit désactivé au chargement, journal explicite |
| Soldats de renfort : IA qui bloque ou saute dans le vide | basse | non persistants, durée 30 s, retirés à la fermeture, hors équipes |
| Clips de l'annonceuse commités par erreur | haute (demande explicite de Duncan) | `.gitignore` dès la première tâche ; le pack généré est sous `mod/run/` (ignoré) ou hors du repo |

---

## 10. Plan de test

**JUnit** (logique pure, `./gradlew test`) :
- `ArenaRotationTest` : jour de la semaine → arène, forçage, retour à la rotation, arène inactive sautée.
- `ArenaScoreTest` : première goutte de sang une seule fois par ouverture ; multi-kill dans/hors fenêtre et **seulement sur victimes distinctes** ; série remise à zéro à la mort ; shutdown seulement si série ≥ 3 ; kill par renfort ; montants d'Influence cumulés ; **même victime 6 fois en 45 s → un seul kill payé, pas de multi-kill ni de série** ; victime inactive → rien ; même IP → rien.
- `ArenaStashStateTest` : table de réconciliation de 3.5, chaque ligne (logique pure sur l'état du joueur et de la sauvegarde).
- `ArenaDataTest` : lecture des fichiers d'arène et de kit (valides, champ manquant, `active` absent → refusé, objet inconnu → désactivé, durabilité → incassable).
- `AmmoTest` : cristaux et plafond ; part lâchée à la mort ; conversion de munitions au changement de kit.
- `BatTest` : formule de recul.
- `RageScaleTest` : taille plafonnée par la hauteur libre.
- `ZoneTrackerTest` (existant, complété) : la source Arène passe devant tout, et ne gagne pas avec une pool vide.
- `AnnouncerKeysTest` : retrait des accents, correspondance événement → clip, variante « ennemi ».
- `ArenaDeathFocusTest` : ce que regarde la caméra de mort (lieu de la mort ; après une chute sous `mortSous`, le dernier sol, sinon la hauteur `sol`).
- `ArenaOutlineTest` : qui voit qui en contour (même colonie vivante seulement ; ni autre colonie, ni sans colonie, ni mort, ni personne après la sortie). Le rendu lui-même (`MinecraftGlowMixin`) reste un test en jeu.

**GameTests** (`./gradlew runGameTestServer`, monde neuf à chaque fois, `arena.autoImport` coupé, Accessories, owo et la pile Spell Engine (Spell Engine, Spell Power, Cloth Config, playerAnimator) chargés par la cible `gametest` de `mod/env/mods.txt`). **Joueurs : construits comme `GameTestHelper.makeMockServerPlayerInLevel()`** (un vrai `ServerPlayer` avec une connexion factice, inscrit dans la `PlayerList`), avec en plus `NetworkRegistry.configureMockConnection` (sans quoi nos paquets de connexion font planter le test), un profil choisi (reconnexion avec le même UUID) et le mode survie (le monde de test est en créatif) ; voir `ArenaSessionTests`. **Jamais `FakePlayerFactory`** : le `FakePlayer` de NeoForge est invulnérable, sa mort ne déclenche pas `LivingDeathEvent`, il ne « tick » pas et n'est pas dans la `PlayerList` (impossible d'enregistrer son fichier) ; les tests de mort, tir ami, crédit de kill, protection, changement de dimension et plantage passeraient sans rien tester. **Colonies** : la « colonie de remplacement » d'`ImperialTradeTests` n'est pas inscrite dans `IColonyManager` ; elle est injectée par le résolveur `ArenaCamps` (3.7). **Deux pièges des joueurs factices** (sans client, ils n'envoient jamais leurs déplacements) : ils ne « tick » que là où ils sont arrivés dans la dimension, donc leurs 3 s d'invulnérabilité d'arrivée (`spawnInvulnerableTime`) doivent s'écouler **avant** de les téléporter ailleurs (`ArenaCombatTests` attend 65 ticks) ; et leur délai entre deux coups (`invulnerableTime`) ne redescend jamais, les tests le remettent à 0 avant chaque coup. Spell Engine ne touche une cible qu'en ligne de vue : le test des sorts de zone vide l'air autour des joueurs.
- Pose de l'arène des Portes dans sa dimension ; quelques blocs témoins ; barrières absentes ; aucune Surbrillance dans le rapport ; volume vidé avant une seconde pose (aucune entité en double) ; apparitions valides (`/arene verifier`).
- Entrée puis sortie : inventaire, armure, main gauche, Accessories, XP, effets identiques à l'octet près.
- **Grille 2×2 et curseur pleins** à l'entrée (sauvegardés et rendus) et pendant une sortie forcée (détruits, rien ne sort de l'arène).
- Plantages simulés (une ligne de la table de réconciliation par test).
- **Vraie mort forcée** dans l'arène (`kill` qui contourne l'annulation) : le numéro de partie survit au `Clone`, la sortie rend l'inventaire de survie.
- **Colonie d'un joueur une fois dans l'arène** : la colonie de la session est bien la sienne (membre, pas simple accès), et `ColonyColors` garde sa couleur.
- Mort dans l'arène : rien ne tombe, aucune Influence perdue, état « mort d'arène » (invisible, invulnérable, immobile, pas en Spectateur), réapparition au point choisi (**un autre que le présélectionné**, choix hors bornes ignoré), protection qui saute au premier coup.
- Chute sous `mortSous` : la caméra de mort regarde le dernier sol foulé, pas le vide sous l'arène.
- **Mort d'arène + changement de dimension** (téléportation vers un joueur de l'Overworld) : sortie complète et retour à la position de départ, pas chez la cible.
- Tir ami : mêlée et flèche entre deux joueurs de même colonie → aucun dégât ; entre deux colonies alliées → dégâts.
- **Sorts de zone** (Spell Engine) : entre deux colonies → dégâts ; contre un joueur sans colonie → dégâts ; soin de zone ennemi → ne soigne pas.
- Crédit du kill : victime poussée dans le vide 5 s après un coup → crédit ; 15 s après → personne ; déconnexion 5 s après un coup → crédit ; frappeur sorti (sortie ou déconnexion) avant la chute ou la déconnexion de sa victime → personne.
- Changement de dimension forcé → sortie complète, retour à la position de départ.
- Déconnexion : sortie sans téléportation, reconnexion → position de retour.
- **Gardes de dimension** : aucune apparition de monstre, feu qui ne se propage pas, explosion qui ne casse aucun bloc.
- Guichet : achat avec assez d'Influence (débit, kit donné), **sans assez (refus, solde inchangé)** ; changement de kit hors protection refusé ; munitions conservées au changement.
- Socles : ramassage, minuteur de retour ; munitions plafonnées.
- Rage et Bouclier : attributs posés puis **tous retirés** à la fin, à la mort et à la sortie ; **Rage dans un couloir de 2 blocs** : pas de dégât d'étouffement, taille plafonnée.
- Batte : objet en main mis de côté et rendu ; casse après un coup ; casse à 30 s.
- Renforts : 3 soldats, ne frappent pas la colonie du propriétaire, disparaissent à 30 s, kill crédité au tarif réduit, aucune entrée dans le tableau des scores.
- Largage : ouverture interrompue par un coup.

**UiShot** : les 6 cibles de 6.1, aux 3 tailles, zéro ligne `!` dans `done.txt`.

**En jeu, à la main** (avec un 2e joueur, Luca ou un compte de test) : ressenti du combat, son et annonces, **contour des alliés** (même colonie : contour à sa couleur à travers les murs ; autre colonie : aucun ; allié mort : contour coupé ; après la sortie : plus aucun), caméra de mort (chute, mort sous un plafond), Rage (tremblement, transition), batte (arrêt sur image, éjection), largage, musique, et un **arrêt brutal du serveur pendant une partie** (fermer la fenêtre) suivi d'une reconnexion.

**Attention dev / serveur** : en solo et en LAN, les blocs de commande gardés tournent toujours, quel que soit `enable-command-block` ; sur le serveur dédié de Luca, seulement si ce réglage est à `true`. Un piège qui marche en dev peut donc être inerte sur le serveur : à tester aussi avec `./gradlew runServer`.

---

## 11. Hors périmètre

Lots 5 à 8, à ne pas faire maintenant : gimmicks propres à chaque arène (pièges, portails, bruit, air), refonte des 7 builds, cibles d'accroche du grappin, modèles Blockbench définitifs (guichetier, socle, coffre, batte, bannière), arbre Skill Tree par kit, équilibrage fin.

Le point d'entrée des objectifs (`ArenaScore.objective`) et le champ `objectifs` des fichiers d'arène sont prévus pour eux.

---

## 12. Questions ouvertes

Duncan a répondu le 2026-12-03 (réponses dans `passation-arenes-pvp.md`, section 7) : 1, 3, 9, 10, 12, 13 et 14 sont tranchées et appliquées ; 2 (portail de la cité) et 8 (rythme des journées) attendent ; 4 (montants du §8, réglables), 6 (cristal des kits de mêlée = recharge), 7 (penta = texte seul) et 11 (pas de voix d'entrée pour l'instant, une clé par arène prête) ont été tranchées dans la fiche du chantier ; 5 a été laissée au choix technique (liste blanche gardée). Les questions nouvelles issues de l'implémentation sont dans la passation.

1. **Source des arènes** : `Arene Hub` contient l'ancienne série (hub + Feu/forge, Air, Nature, Glace en Ø104), pas les 7 arènes de la semaine. On part des `.nbt` d'`Arene Semaine` versionnés dans `atelier/exports/` (Croissant, Feu, Jungle, Piège, Abysses, Ténèbres, Portes) : d'accord ?
2. **Entrée dans l'arène** : pour l'instant `/arene rejoindre` et `/arene quitter`. Où les joueurs entrent-ils en jeu : un portail dans le bâtiment des portails de la cité impériale (ta vision : arène et donjons dans un seul bâtiment) ? Une touche ? Un PNJ ?
3. **Paiement des kits** : acheté pour la session (jusqu'à la sortie de l'arène), à chaque vie, ou débloqué pour toujours ?
4. **Montants d'Influence** par kill, série, shutdown, objectif : les valeurs de la section 8 sont des propositions.
5. **Blocs de commande des arènes** (pièges du Piège, capteurs des Ténèbres, portails des Portes) : on garde ceux de la liste de 3.3 en attendant les lots 5-8 (il faut alors `enable-command-block=true` sur le serveur de Luca), ou on les retire tous et les gimmicks attendent leur version en Java ?
6. **Kits de mêlée** (voleur, guerrier) : ils n'ont pas de munition. Que donne un cristal à un guerrier : rien, un peu de vie, une charge de compétence ?
7. **Penta kill** : la voix a « doublée », « triplée », « quadruplé » et « sextuplé », mais pas de quintuplé. On joue « sextuplé » pour un penta, du texte seul, ou tu enregistres la phrase ?
8. **Changement de jour avec des joueurs dans l'arène** : sortie de tout le monde à minuit (avec 60 s d'avertissement), ou on les laisse finir leur session ?
9. **Sons** : d'accord pour des sons de foule, de batte et un « HOME RUN » pris dans des banques libres en ligne ? Sinon, tu as des fichiers ?
10. **Points de compétence de survie** (Skill Tree) : dans l'arène, ils restent actifs (un joueur avancé est plus fort), ou on les neutralise jusqu'au lot des kits avec arbre ?
11. **Annonce de bienvenue par arène** : il y a des clips « forêt torturée », « brèche de cristal », « épreuve du solstice » : on les attribue à la Jungle, au Croissant et au Feu ?
12. **Arènes fermées ou ouvertes** (socle doré ou largage) : la répartition proposée en 5.7 te va ?
13. **L'annonceuse chez toi** : les clips ne vont jamais dans le pack public, donc seuls ceux qui lancent `annonceusePrivee` les entendent. Pour les entendre dans l'instance du launcher où tu joues vraiment, il faudra lancer la tâche avec `-Pcible=<dossier de l'instance>` : c'est bien voulu, ou tu veux que la tâche trouve l'instance toute seule ?
14. **Anti-farm sans plafond** : les règles de 3.8 (multi-kill sur victimes distinctes, rien pour une même victime retuée avant 2 min, rien pour une victime inactive, rien entre deux comptes de la même adresse IP) te vont ? Faut-il aller jusqu'à **refuser** deux comptes de la même IP dans une même arène (au risque de bloquer deux joueurs d'une même maison) ?

---

## 13. Relecture : ce qui a changé

Une relecture adversariale de la révision 1 a relevé 23 points. Retenus tels quels sauf mention.

| Point | Verdict | Où c'est corrigé |
|---|---|---|
| `ImperialBank.colonyOf` lit la dimension du joueur et accepte `ACCESS_HUTS` ; `ColonyColors` efface la couleur en arène | retenu (vérifié dans le code) | 2, 3.7, T3 |
| Mode Spectateur : téléportation vers n'importe quel joueur, toutes dimensions | retenu | 3.6 (état « mort d'arène » sans Spectateur), 3.5 (retour à la position de départ) |
| Numéro de partie perdu au `Clone` → sauvegarde jetée | retenu | 3.5 (`PlayerPersisted`, états `en_attente`/`validee`/`rendue`), annulation de la mort dans T2 |
| Grille 2×2, curseur, conteneur ouvert, Accessories à la sortie | retenu | 3.5 |
| Farm d'Influence (même victime, compte AFK) | retenu, **nuancé** : pas de refus d'entrée par IP ni de condition « la victime a infligé des dégâts » (un débutant qui fuit serait un kill sans valeur) ; remplacés par l'inactivité et le gain nul entre comptes d'une même IP. La règle « moins de 2 colonies présentes » est **écartée** : un second compte sans colonie compte déjà comme un autre camp, elle n'arrêterait pas le farm | 3.8, question 14 |
| Spell Engine : joueur sans équipe = FRIENDLY | retenu (vérifié dans `server.json5`) | 3.7 (équipe solo) |
| Correctifs `semaine_*`, `piege_entites`, roue de Create, assèchement des Abysses | retenu ; l'assèchement est **nuancé** : l'eau venait de l'océan d'`Arene Semaine`, absent du vide ; `setKeepLiquids(false)` + vérification, volumes d'air seulement si besoin | 3.1, 3.3 |
| Gamerules globales (monstres, feu, explosions, météo) | retenu | 3.2 |
| `FakePlayer` inutilisable, colonie de remplacement invisible | retenu | 10 |
| Déconnexion : réentrance, position de retour, `PlayerList.save` protégé | retenu | 3.5 |
| HUD : effets vanilla en haut à droite, série sous les munitions, viseur Shoulder Surfing | retenu ; choix : fil des kills **sous** les effets (on garde les effets vanilla visibles, utiles en combat) | 6.1 |
| Pose par-dessus l'ancienne, pièges qui abîment l'arène | retenu ; choix : vider puis reposer **à chaque ouverture** | 3.3 |
| T2 livré sans annulation de la mort ; import à chaque série de GameTests | retenu | T2, `autoImport` |
| `Influence.remove` ne refuse jamais | retenu | 2, 4.2 |
| Changement de kit = plein gratuit | retenu | 4.2 |
| Bannière bloc impossible en Aventure | retenu | 5.6 |
| Rage dans les couloirs bas | retenu | 5.4 |
| Annonceuse : instance du launcher, dossier absent d'un worktree | retenu | 6.2, question 13 |
| Branche des musiques et `sounds.json` | **nuancé** : la branche ne supprime rien, elle **ajoute** 48 lignes en fin de fichier ; le risque de conflit est réel, on regroupe nos entrées en tête de fichier | 6.3, 6.4 |
| Surbrillance des Ténèbres, liste de ce qu'on garde, dev ≠ serveur | retenu | 3.3, 10 |
| Socle d'exemple sur un portail, identifiants Wizards faux, arènes partielles ouvertes | retenu (identifiants relevés dans le jar) | 3.9, 7.1, 7.2 |
| Déconnexion pour échapper au kill | retenu | 3.5, 3.8 |
| Soldats dans une équipe → entrées orphelines | retenu | 5.6 |
| Armes de kit qui s'usent | retenu | 4.3 |

Relecture de T2 (code livré), 4 points, tous retenus :

| Point | Verdict | Où c'est corrigé |
|---|---|---|
| Exception attrapée pendant l'entrée : joueur vidé sans partie, sauvegarde jetée | retenu | 3.5 (« Les exceptions attrapées comptent aussi ») ; GameTests de panne à chaque étape |
| Sortie sur un joueur mort : inventaire rendu au cadavre, perdu à la réapparition | retenu | 3.5 (Mort) ; GameTests fermeture et déconnexion pendant l'écran de mort |
| Monde solo : l'hôte est rechargé depuis `level.dat`, pas `playerdata` | retenu ; choix : écrire `level.dat` plutôt que refuser l'arène en solo (les tests en jeu se font en solo) | 3.5 (Monde solo) ; GameTest avec un hôte |
| `isColonyMember` vrai pour Ami, Neutre et Hostile | retenu (vérifié dans le jar 1.1.1041) | 3.7 (rang de gestion) ; GameTest avec de vrais rangs |

Seconde relecture de T2, 3 points, tous retenus :

| Point | Verdict | Où c'est corrigé |
|---|---|---|
| Sauvegarde illisible traitée comme absente : orpheline, inventaire de survie perdu, puis écrasé par l'entrée suivante | retenu | 3.5 (« Sauvegarde illisible », entrée refusée tant qu'une sauvegarde reste) ; JUnit (ligne « illisible ») ; GameTest sortie, déconnexion, connexion et entrée sur une sauvegarde illisible |
| Nettoyage de la sortie qui échoue comme l'entrée : rien rendu, joueur fantôme à la déconnexion, expulsé à la connexion | retenu | 3.5 (« La sortie ne doit pas échouer pour la même raison ») ; GameTests avec un écouteur d'effets qui lève une exception, à l'entrée et à la déconnexion |
| Sauvegarde `validee` restée après une sortie réussie : rendue une seconde fois par-dessus l'inventaire actuel | retenu ; `rendue` écrite en premier, et `validee` sans partie hors des arènes mise de côté | 3.5 (sortie, étape 1 ; table) ; GameTests écriture impossible, `validee` dans et hors d'une arène |

---

## Tâches d'implémentation (lots 1 à 4)

Ordre conseillé : T1 → T2 → T3 → T4 → T5, puis T6 à T12. T2 est la tâche la plus sensible : elle ne se livre pas sans l'annulation de la mort.

| Id | Lot | Tâche | Zone à risque |
|---|---|---|---|
| T1 | 1 | Dimensions, biomes, gardes de dimension, données d'arène, import (vider puis reposer à chaque ouverture), rotation | oui (dimensions, mixin du feu) |
| T2 | 1 | Sessions, sauvegarde à états, entrée/sortie, colonie d'arène, **annulation de la mort** | oui (inventaire, Accessories) |
| T3 | 1 | État « mort d'arène », réapparition au choix, équipes par camp, contour, crédit du kill | oui (Spell Engine, mixin client) |
| T4 | 1 | Score, séries, anti-farm, gains d'Influence | non |
| T5 | 4 | HUD PvP de base | non |
| T6 | 4 | Annonceuse privée, foule, musique de l'arène | non |
| T7 | 2 | Guichetier et kits en données | oui (pile RPG, Accessories) |
| T8 | 3 | Socles, cristaux de munitions, petits bonus | oui (runes Spell Engine) |
| T9 | 3 | Rage, Bouclier, socle doré | non |
| T10 | 3 | Batte de baseball | non |
| T11 | 3 | Bannière de renforts et soldats d'arène | oui (entités GeckoLib) |
| T12 | 3 | Largages de coffres | non |
