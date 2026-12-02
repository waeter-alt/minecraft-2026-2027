# Mode PvP : les arènes

Document de conception des lots 1 à 4 du mode PvP. Rien n'est encore codé : ce texte dit **comment** on va le construire, **pourquoi** ces choix, **où ça peut casser** et **comment on le testera**. Il sert de référence aux tâches d'implémentation (liste à la fin).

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

---

## 1. Principe

Le PvP est un **mode de jeu à part**. On y entre, on y perd son inventaire de survie le temps de la partie (il est mis à l'abri), on y joue avec des kits fournis par l'arène, on y meurt sans rien perdre, et on en ressort avec exactement ce qu'on avait en entrant, plus l'Influence gagnée. C'est le **principal moyen de gagner de l'Influence**.

- Une seule arène ouverte par jour, à tour de rôle sur les 7.
- Mêlée générale : chacun pour soi, sauf les joueurs d'une **même colonie**, qui ne peuvent pas se blesser.
- Rythme nerveux : réapparition en 4 s, bonus sur socles, munitions à ramasser, annonces façon League of Legends.

Tout le code vit dans un nouveau paquet `fr.kodistan.interregne.arena` (serveur et logique) et `fr.kodistan.interregne.client.arena` (HUD, écrans, rendus). Le paquet `pvp/` actuel (zones sûres, règle de mort en survie) ne change pas, sauf deux gardes « pas dans une arène » (voir 3.4).

---

## 2. Ce qui existe déjà et qu'on réutilise

| Existant | Où | Usage dans le mode PvP |
|---|---|---|
| **Influence** (une réserve par joueur, `SavedData`, synchro client avec le « +5 » flottant) | `politics/Influence.java` | `Influence.add(server, joueur, montant, raison)` pour chaque gain ; `Influence.remove` pour payer un kit. Rien à changer. |
| **Règle de mort en survie** (pièces et Influence perdues en PvP, sacs à dos qui tombent) | `pvp/DeathRule.java` | Doit **ne rien faire** dans une arène (garde explicite, en plus de l'annulation de la mort, voir 3.5). |
| **Protection après réapparition** (3 s, saute au premier coup donné) | `war/AssaultRespawn.java` (`PROTECTED`, `onIncomingDamage`) | Même logique, copiée dans `arena/` (pas de factorisation : le code d'assaut est figé et testé). |
| **Colonie d'un joueur** | `ImperialBank.colonyOf(ServerPlayer)` | Camps de l'arène. |
| **Couleur d'une colonie** | `colony/ColonyColors` | Couleur du contour des alliés. |
| **Légionnaire et archère GeckoLib** (5 niveaux de modèle chacun) | `war/EntLegionnaire`, `war/EntArcher`, rendu `client/WarRenderers`, ressources `geo/entity/<nom>_N.geo.json`, `textures/entity/war/<nom>_N.png`, `animations/entity/<nom>.animation.json` | Les soldats de la bannière de renforts réutilisent **les fichiers de modèle**, pas les classes : `EntLegionnaire` hérite d'un pilleur MineColonies (`AbstractEntityMinecoloniesRaider`), ce qu'on s'interdit dans l'arène (voir 5.6). |
| **Système de musique** (pools `music.<pool>.<morceau>`, `ZoneTracker`, pack de musiques activé tout seul) | `music/`, `client/music/`, `docs/musiques.md` | Nouvelle source « Arène ». Le mécanisme d'activation de pack (`MusicPack`) sert aussi au pack privé de l'annonceuse. |
| **HUD du mod** (Influence, Couronnes, onglets de touches) | `client/hud/InterregneHud` | Masqué dans l'arène, remplacé par le HUD PvP. Sa palette (violet d'Influence `0xFFB27CFF`, or, vert gain, rouge perte) est reprise. |
| **Style des écrans** | `client/ui/` (`ParchmentScreen`, `Ui`, `Palette`, `Icon`) | Menu du guichet, écran de réapparition. |
| **UiShot / UiScenarios** | `client/dev/` | Une cible par écran et par élément de HUD. |
| **GameTests** | `dev/gametest/` | Un fichier `ArenaTests` (et suivants). |

**Pile RPG Series dans le pack** (`mod/env/mods.txt`) : Wizards 3.1.3, Paladins 3.1.3, Rogues 3.1.3, Archers 3.1.3, Elemental Wizards 3.2.2, Arsenal 1.5.0, Armory 1.5.2, Jewelry 2.5.1, Relics 1.4.0, Spell Engine 1.10.9, Runes 1.3.2, Accessories 1.1.0-beta.52 (emplacements de bijoux et de grimoire), Better Combat 2.3.0.

**Create 6.0.9** est déjà là pour les arènes (`libs/create-1.21.1-6.0.9.jar` en dev, `launcher/pack/mods/create.pw.toml` pour les joueurs).

---

## 3. Lot 1 : le socle

### 3.1 Les arènes : d'où elles viennent

**Constat important.** Le monde de test `Arene Hub` (installé par `syncEnv`) contient le **hub et 4 arènes Ø104 d'une série plus ancienne** (Feu/forge, Air, Nature, Glace : voir `atelier/docs/MANIFEST.md`, ligne « Monde final Arene Hub, version Ø104 », et la datapack `datapacks/atelier/` du monde, qui ne pose que ces 4-là). Les **7 arènes** du mode PvP (Croissant de glace, Feu, Jungle suspendue, Piège/Laboratoire, Abysses, Ténèbres, Portes) sont celles du monde **`Arene Semaine`**, qui n'est pas un monde de test partagé.

En revanche, tout ce qui fabrique `Arene Semaine` **est versionné dans git** :

- les structures `.nbt` de chaque arène dans `atelier/exports/` (`croissant.nbt`, `feu2.nbt`, `jungle.nbt`, `piege.nbt`, `abysses.nbt`, `tenebres.nbt`, `portes.nbt`) et leurs correctifs (`semaine_croissant.nbt`, `semaine_feu.nbt`, `semaine_jungle.nbt`, `semaine_piege.nbt`, `semaine_abysses*.nbt`) ;
- l'emplacement de chacune dans `atelier/exports/semaine.json` (centre, hauteur de pose, heure, biome) ;
- l'ordre de pose dans `atelier/scripts/semaine.py`, `maj_semaine.py` et `maj_semaine_abysses.py`.

**Choix : on importe les arènes à partir de ces structures, pas en copiant des fichiers de région.** Les `.nbt` sont copiés dans le mod (`mod/src/main/resources/data/interregne/structure/arene/`), et le serveur les pose lui-même au premier démarrage. Pourquoi :

| | Structures `.nbt` dans le mod (retenu) | Copie de régions d'un monde modèle |
|---|---|---|
| Marche depuis un simple clone, sur un serveur neuf | oui : les fichiers voyagent dans le jar | non : il faut le monde modèle sur la machine (`Arene Semaine` n'est pas publié ; `Arene Hub` n'a pas les bonnes arènes) |
| Poids | ~1,7 Mo de `.nbt` pour les 7 | dizaines de Mo de régions, à télécharger à part |
| Refonte d'une arène (lots 5-8) | on remplace un `.nbt`, on monte le numéro de version de l'arène, le serveur repose | il faut refaire et republier un monde |
| Retirer ce qui gêne (barrières, blocs de commande dangereux) | filtré pendant la pose | il faudrait éditer les régions |
| Entités (roue géante de Create dans le Piège) | posées avec la structure (`piege_entites.nbt`) | copiées telles quelles |

Le monde `Arene Hub` reste une **référence visuelle** ; il n'est pas utilisé par le code.

### 3.2 Les dimensions : une par arène

**En jeu** : chaque arène est un monde à part, flottant dans le vide, avec son ciel, son heure et son biome.

**Choix : 7 dimensions, une par arène** (`interregne:arene_croissant`, `arene_feu`, `arene_jungle`, `arene_piege`, `arene_abysses`, `arene_tenebres`, `arene_portes`), chacune avec l'arène posée **centrée en X0 Z0**, plutôt qu'une seule dimension `interregne:arene` contenant les 7. Pourquoi :

1. **L'heure.** Les Ténèbres se jouent à minuit, les autres en plein jour. Dans `Arene Semaine`, ce sont des blocs de commande `time set` qui la fixent. Or `/time set` change l'heure de **toutes** les dimensions du serveur : dans notre serveur, il figerait l'heure des colonies. Avec une dimension par arène, l'heure est fixée par le **type de dimension** (`fixed_time`), sans commande : deux types suffisent, `interregne:arene_jour` (6000) et `interregne:arene_nuit` (18000).
2. **Le biome** (couleur de l'herbe, de l'eau, du ciel, particules) : fixé par le générateur de la dimension (générateur plat sans couche, biome unique), plus besoin de `fillbiome`.
3. **Les coordonnées.** Chaque arène a été conçue dans son propre monde, centre X0 Z0 (voir `atelier/docs/arene_*.md`). En la posant au même endroit, toutes les coordonnées des fiches (apparitions, pièges, salles) restent vraies, et les blocs de commande qui visent des coordonnées absolues (pièges du Piège, portails des Portes) continuent de viser juste.
4. **La musique** : « dans une dimension d'arène » suffit, sans zone à régler (c'est ce que Duncan a décidé dans la branche des musiques).
5. **Le coût** : une dimension vide où personne ne joue ne coûte presque rien (aucun tronçon chargé, rien ne tourne). Seule l'arène ouverte du jour vit.

Fichiers (données, dans le jar) :

- `data/interregne/dimension_type/arene_jour.json`, `arene_nuit.json` : `fixed_time`, `has_skylight`, `ambient_light` (0 pour la nuit), `min_y` 0, `height` 384 (la Jungle monte à Y315).
- `data/interregne/dimension/arene_<id>.json` : générateur `minecraft:flat`, `layers: []` (vide total), `biome` de l'arène, aucune structure.

Les dimensions venant de données, elles s'ajoutent aussi à un **monde déjà existant** (comme le font les mods qui ajoutent des dimensions), pas seulement à un monde neuf.

### 3.3 La pose des arènes (import)

**Classe** `arena/ArenaImporter`. Au démarrage du serveur (`ServerStartedEvent`), pour chaque arène dont la **version posée** (mémorisée dans un `SavedData` `interregne_arenes`, par dimension) diffère de la **version voulue** (champ `version` du fichier de l'arène, voir 7.1) :

1. Charger les couches de la structure (liste `couches` du fichier de l'arène : base, puis correctifs, dans l'ordre de `semaine.py`), via le `StructureTemplateManager` du serveur.
2. Les poser l'une après l'autre au point indiqué, entités comprises (`StructurePlaceSettings` sans `ignoreEntities`), drapeaux de pose sans mise à jour des voisins (pas de sable qui tombe, d'eau qui coule ou de Create qui démarre pendant la pose).
3. **Filtrer pendant la pose** (un `StructureProcessor` à nous) :
   - `minecraft:barrier` → air (décision de Duncan du 2026-11-08 : plus de parois invisibles ; c'est ce que faisaient les `sans_barrieres_*.nbt`) ;
   - **blocs de commande** dont la commande agit sur tout le serveur → air : `time`, `gamerule`, `difficulty`, `weather`, `setworldspawn`, `forceload`, `kill @e` sans filtre de type. Les autres blocs de commande (pièges, portails) sont gardés ; ils ne marchent que si `enable-command-block=true` (voir question ouverte 5) ;
   - chaque bloc de commande rencontré (gardé ou retiré) est écrit dans un rapport `logs/interregne-arenes-import.txt`, pour relecture.
4. Écrire la nouvelle version dans le `SavedData`, puis enregistrer.

La pose d'une grande arène fige le serveur quelques secondes (les Abysses font ~600 ko compressés). C'est une fois par version, au démarrage, avant que les joueurs n'arrivent ; le journal l'annonce (« Arène des Abysses : pose en cours… »). Une arène en cours de pose est **fermée**. Les arènes sont posées une par une, une par seconde, pour ne pas faire un seul gel géant.

Commandes d'admin (permission 2) : `/arene importer <id>` (forcer une nouvelle pose), `/arene verifier <id>` (voir 3.9).

Les fichiers `.nbt` sont **copiés** de `atelier/exports/` vers `mod/src/main/resources/data/interregne/structure/arene/` (les noms gardent le nom d'origine). La refonte des builds (lots 5-8) remplacera ces copies.

### 3.4 Rotation : une arène par jour

**En jeu** : chaque jour, une arène différente est ouverte. Le message de connexion et le HUD disent laquelle.

- Le **jour** est le jour réel de la semaine, à l'heure de Paris (lundi = 1re arène de la liste… dimanche = 7e). La liste et son ordre sont dans `Config` (`arena.rotation`, par défaut l'ordre de `semaine.json` : Croissant, Feu, Jungle, Piège, Abysses, Ténèbres, Portes).
- **Forçage admin** : `/arene ouvrir <id>` (ouvre celle-ci et ferme les autres jusqu'au prochain `auto`), `/arene fermer` (aucune arène), `/arene auto` (retour à la rotation). Mémorisé dans le `SavedData`, donc tient après un redémarrage.
- **Changement de jour avec des joueurs dedans** : annonce 60 s avant, puis sortie propre de tout le monde (comme `/arene quitter`). Voir question ouverte 8.

Logique pure (`ArenaRotation.open(LocalDate, override, list)`) testée en JUnit.

### 3.5 Entrer, sortir, mourir : l'inventaire n'est jamais perdu ni dupliqué

C'est la partie la plus sensible du mode. La règle d'or : **le fichier du joueur (`playerdata`) fait foi** ; la sauvegarde d'inventaire n'est valable que si le fichier du joueur dit qu'il est dans cette partie-là.

**Entrée** (`/arene rejoindre` pour l'instant, voir question ouverte 2) :

1. Refusée si : aucune arène ouverte, joueur mort, en créatif/spectateur, en assaut ou en marche de guerre, ou ayant reçu un coup dans les 10 dernières secondes.
2. On tire un **numéro de partie** (UUID).
3. On écrit **sur disque, tout de suite**, le fichier `world/interregne/arene/<uuid-joueur>.dat` : numéro de partie, inventaire complet (41 cases : barre, sac, armure, main gauche), **emplacements Accessories** (bijoux, grimoire de sorts, carquois : la pile RPG Series s'en sert), XP (niveau, progression, total), effets actifs, vie, faim, saturation, mode de jeu, équipe de tableau des scores, position, angle et dimension de départ. Écriture **atomique** : fichier temporaire, puis renommage. Rien d'autre ne se passe si l'écriture échoue (message au joueur, entrée annulée).
4. Seulement ensuite : on vide tout, on retire les effets, on met le numéro de partie dans les données persistantes du joueur (`interregne_arene_partie`), on le passe en **mode Aventure** (il ne peut ni casser ni poser de bloc : les arènes ne s'abîment pas), on le téléporte à un point d'apparition, on lui donne le kit de base.
5. On **enregistre le fichier du joueur** immédiatement (`server.getPlayerList()` → sauvegarde de ce joueur), pour que le numéro de partie soit sur disque.

**Sortie** (`/arene quitter`, fermeture de l'arène, déconnexion, arrêt du serveur, ou passage dans une autre dimension par n'importe quel moyen) :

1. On vide l'inventaire d'arène (kit, munitions, objets ramassés), on retire les effets et **tous les modificateurs d'attributs de l'arène** (taille, vitesse, saut, recul, voir lot 3).
2. On restitue tout depuis le fichier de sauvegarde, case par case, puis on remet le joueur à sa position de départ, dans son mode de jeu et son équipe d'origine.
3. On retire le numéro de partie du joueur et on **enregistre le fichier du joueur**.
4. On supprime le fichier de sauvegarde.

**Au retour d'un joueur** (connexion) et au démarrage du serveur, on réconcilie :

| Fichier du joueur | Fichier de sauvegarde | Ce que ça veut dire | Action |
|---|---|---|---|
| pas de partie | absent | cas normal | rien |
| pas de partie | présent | plantage entre l'étape 3 et l'étape 5 de l'entrée (l'inventaire est encore dans le fichier du joueur), ou entre l'étape 3 et l'étape 4 de la sortie (déjà restitué et enregistré) | **supprimer la sauvegarde, ne rien restituer** (sinon duplication) |
| partie N | partie N | le joueur était dans l'arène | **sortie** (étapes 1 à 4) : on ne reprend jamais une partie après une déconnexion |
| partie N | absente ou autre numéro | ne devrait jamais arriver | on vide l'inventaire d'arène, on retire la partie, on journalise en erreur, on prévient les admins en ligne |

Pourquoi ça tient :
- **Plantage pendant l'entrée** : tant que le fichier du joueur n'est pas réenregistré avec le numéro de partie, c'est l'ancien fichier (inventaire plein, hors arène) qui sera relu. La sauvegarde orpheline est jetée.
- **Plantage pendant la sortie** : tant que le fichier du joueur n'est pas réenregistré sans numéro de partie, il dit « dans l'arène » et la sauvegarde existe encore : on refait la sortie. Les objets restitués avant le plantage n'avaient pas été enregistrés, donc rien ne double.
- **Déconnexion** : on fait la sortie pendant la déconnexion (`PlayerLoggedOutEvent`, avant l'enregistrement de son fichier).
- **Arrêt du serveur** : `ServerStoppingEvent` fait sortir tout le monde avant l'enregistrement final.
- **Mort** : n'existe pas dans l'arène (voir 3.6), donc rien ne tombe, ni dans l'arène ni ailleurs.
- **Changement de dimension forcé** (`/tp` d'un admin, portail, autre mod) : `PlayerChangedDimensionEvent` d'une arène vers ailleurs déclenche la sortie, puis le joueur reste là où on l'a envoyé. Un joueur qui arrive dans une arène **sans** partie (hors créatif/spectateur) est renvoyé à l'apparition du monde.

**Sacs à dos** (Sophisticated Backpacks) : ce sont des objets, ils partent dans la sauvegarde comme le reste. **Coffre de l'Ender** : inaccessible dans l'arène (mode Aventure, pas de coffre de l'Ender dans les kits).

**Gardes à ajouter au code existant** : `DeathRule` (aucune perte de pièces ni d'Influence) et `SafeZoneGuard` ne s'appliquent pas dans une dimension d'arène. `AssaultRespawn` non plus.

### 3.6 Mort et réapparition

**En jeu** : à la mort, l'écran ne devient pas rouge ; la caméra s'élève au-dessus du corps, un écran de réapparition montre un compte à rebours de 4 s, les **4 points d'apparition** (boutons sur une mini-carte, le plus éloigné des ennemis présélectionné) et le bouton « Changer de kit ». À la fin du compte à rebours, le joueur réapparaît au point choisi avec son kit, **invulnérable 3 s** (halo visible) ; l'invulnérabilité saute dès qu'il frappe.

**Comment** : dans une dimension d'arène, la mort vanilla **n'a jamais lieu**. Un écouteur `LivingDeathEvent` en priorité **la plus haute** l'annule, remet la vie au maximum, et fait passer le joueur en état « mort d'arène » : mode Spectateur sur place pour la durée du compte à rebours, puis réapparition. Pourquoi plutôt que la vraie mort :
- le joueur ne passe jamais par l'écran de mort vanilla, dont le bouton « Réapparaître » le renverrait dans le monde normal (lit, point d'apparition) ;
- aucun objet ne tombe, aucun écouteur de mort d'un autre mod ne se déclenche (MineColonies, Accessories, Spell Engine…), pas d'événement `Clone` qui recopie le joueur ;
- les messages de mort vanilla sont remplacés par notre fil des kills (lot 4).

Les dégâts reçus après la « mort » (chute dans le vide, lave) sont ignorés pendant l'état mort. La chute dans le vide passe bien par la mort : les dégâts du vide déclenchent le même écouteur.

Ce que lâche un joueur tué : une partie de ses munitions (lot 3), rien d'autre.

Réglages : `arena.respawnSeconds` (4, entre 3 et 5), `arena.spawnProtectionTicks` (60).

### 3.7 Camps : les colonies

**En jeu** : les joueurs d'une même colonie ne peuvent pas se blesser (coups, flèches, sorts, zones), et se voient avec un **contour de la couleur de la colonie**, à travers les murs. Les alliés d'autres colonies sont des ennemis comme les autres.

**Comment : une équipe du tableau des scores par colonie**, uniquement pour les joueurs dans une arène (équipe `arene_c<id>`, tir ami désactivé, couleur la plus proche de celle de la colonie parmi les 16 couleurs de Minecraft). Pourquoi des équipes vanilla :
- les flèches, Better Combat et **Spell Engine** les respectent déjà : Spell Engine décide qui est allié par `Entity.isAlliedTo` et `isAllowFriendlyFire` (vérifié dans `net.spell_engine.internals.target.EntityRelations`), donc les sorts de soin visent les membres de la colonie et les sorts de dégâts les épargnent, sans rien toucher à Spell Engine ;
- le contour reprend automatiquement la couleur de l'équipe.

En plus (ceinture et bretelles), un écouteur `LivingIncomingDamageEvent` annule tout dégât entre deux joueurs de même colonie dans une arène, en remontant au vrai auteur (projectile, sort, soldat de renfort).

L'équipe d'origine du joueur est mémorisée dans la sauvegarde et remise à la sortie. Un joueur sans colonie est seul dans son camp.

**Contour visible seulement par sa colonie** : l'effet vanilla « Surbrillance » se voit par tout le monde, ce qu'on ne veut pas. Il faut un **petit mixin client** sur `Minecraft.shouldEntityAppearGlowing(Entity)` : vrai si le joueur regardé est dans la même équipe d'arène que soi. Seul mixin du lot 1.

### 3.8 Score, kills, Influence

**Qui a tué ?** Pour chaque victime, on retient **le dernier joueur qui l'a frappée** et quand (`LivingDamageEvent.Post`, en remontant au propriétaire du projectile, du sort ou du soldat de renfort). À la mort :
1. l'auteur direct des dégâts mortels, s'il est un joueur (ou un soldat d'un joueur) ;
2. sinon le dernier frappeur, s'il a frappé dans les **10 dernières secondes** (chute dans le vide, lave, piège) ;
3. sinon personne (mort « bête » : la série de la victime s'arrête, personne ne gagne).

**Le score** (classe de logique pure `ArenaScore`, testée en JUnit) :

| Événement | Règle |
|---|---|
| Kill | +1 kill |
| **Première goutte de sang** | premier kill depuis l'ouverture de l'arène du jour |
| **Multi-kill** (double, triple, quadra, penta) | chaque kill à moins de 10 s du précédent fait monter le compteur ; au-delà de 5, ça reste « penta » |
| **Série** (meurtre en série 3, carnage 4, invincible 5, domination 6, divin 7, légendaire 8+) | kills d'affilée sans mourir ; la mort la remet à zéro |
| **Shutdown** (interruption) | tuer un joueur qui avait une série d'au moins 3 |
| Objectif | point d'entrée `ArenaScore.objective(joueur, idObjectif, points)` : les gimmicks d'arène (lots 5-8) l'appelleront ; aucun objectif n'existe encore |
| Kill par un soldat de renfort | compte pour son propriétaire, mais au tarif « kill par renfort » (réduit), sans multi-kill |

**Influence** : **gain fixe**, sans plafond (choix de Duncan), un montant par type d'événement, tous dans `Config` (section 8). Les gains se cumulent (un shutdown en triple kill paie le kill, le triple et le shutdown). Versés immédiatement par `Influence.add(…, "arène : triple kill")`.

Le score de la session (kills, morts, meilleure série, Influence gagnée) vit en mémoire jusqu'à la sortie ; il est affiché dans le HUD et récapitulé dans le chat à la sortie.

### 3.9 Données des arènes

Toutes les positions d'une arène sont dans **un fichier de données par arène** : `data/interregne/arene/<id>.json` (format complet en 7.1). Le code n'a aucune coordonnée en dur. La refonte des builds n'aura qu'à remplir ces fichiers.

Contenu : dimension, version de pose, couches de structure, type (`fermee` ou `ouverte`), 4 apparitions (une par point cardinal, avec l'angle de vue), 4 guichets, socles (avec leur type), zones de largage (arènes ouvertes), objectifs (vide pour l'instant), hauteur sous laquelle on est tué (vide), annonce de bienvenue.

Les fichiers sont lus au chargement des données (`AddReloadListenerEvent`) : un `/reload` suffit après une modification. Une erreur de format désactive l'arène fautive (journal en erreur), pas le mod.

**Vérification** : `/arene verifier <id>` téléporte l'admin dans l'arène et contrôle chaque position (apparition et guichet : 2 blocs d'air au-dessus d'un bloc plein ; socle : bloc d'air ; zone de largage : ciel dégagé). Il affiche un rapport avec les positions fautives. Le même contrôle tourne en GameTest.

**Données provisoires fournies** : l'arène **Les Portes** (plein jour, sans Create, la plus simple), avec les apparitions prises dans `atelier/docs/arene_portes.md` (centre X0 Z0 : est 45 87 0, ouest -45 87 0, sud -15 87 43, nord -14 87 -43), les guichets 3 blocs vers l'intérieur, et 6 socles provisoires. Les 6 autres arènes ont un fichier avec seulement leurs couches de structure et leurs apparitions de fiche, à compléter (elles restent fermées tant qu'elles n'ont pas 4 apparitions valides).

---

## 4. Lot 2 : guichet et kits

### 4.1 Le guichetier

**En jeu** : à chacun des 4 points d'apparition, un comptoir tenu par un PNJ. Clic droit : le menu des kits.

**Comment** : entité à nous, `ArenaVendor` (pas un villageois, pas un citoyen MineColonies) : immobile, invulnérable, sans IA sauf regarder le joueur proche, non persistante. Elle est posée à l'ouverture de l'arène aux positions `guichets` du fichier de l'arène, et retirée à la fermeture. Le comptoir lui-même fait partie du build (lots 5-8) ; d'ici là, rien.

**Modèle** : provisoire (modèle humanoïde vanilla avec une texture à nous). La place du modèle définitif est prévue : source `art/guichetier/guichetier.bbmodel`, export GeckoLib `assets/interregne/geo/entity/guichetier.geo.json`, `animations/entity/guichetier.animation.json`, `textures/entity/guichetier.png`. Le rendu passe par une classe `VendorRenderer` qu'on remplacera par un rendu GeckoLib sans toucher à l'entité.

### 4.2 Le menu des kits

**En jeu** : une grille de cartes de kit. Chaque carte : icône de classe, nom, 3 à 5 icônes des objets principaux, et le bouton d'achat avec **le prix dedans** (étoile violette d'Influence + chiffre ; vert si payable ; gris avec « avoir/coût » en rouge sinon). Le kit de base est gratuit, toujours disponible. Le kit choisi est marqué.

**Règles** :
- Le kit est donné à la réapparition (et à l'entrée).
- **Changer de kit** : au guichet, ou pendant le compte à rebours de réapparition (bouton de l'écran de réapparition). Le nouveau kit est donné à la réapparition suivante ; au guichet, tout de suite (l'ancien est retiré, munitions comprises).
- **Modèle de paiement** : par défaut, un kit payant est **acheté pour la session** (jusqu'à la sortie de l'arène), puis redonné gratuitement à chaque réapparition. Voir question ouverte 3.
- Payer = `Influence.remove`, refusé côté serveur si le solde ne suffit pas (le client n'est jamais cru).

### 4.3 Les kits en données

Un fichier par kit : `data/interregne/arene_kit/<id>.json` (format en 7.2). Chaque objet est décrit comme une pile Minecraft (identifiant, nombre, composants), donc enchantements et objets des mods RPG sont possibles. Le kit déclare aussi **sa munition** (lot 3) et où va chaque objet (case de barre, armure, main gauche, emplacement Accessories).

Un kit dont un objet est inconnu (mod absent) est désactivé au chargement, avec le nom de l'objet dans le journal.

**Kits provisoires proposés** (prix et contenu à équilibrer, c'est de la donnée) :

| Kit | Prix | Base | Munition |
|---|---|---|---|
| Base | gratuit | épée de fer, arc, armure de cuir, 16 flèches, 4 pains | flèches |
| Mage de feu | moyen | bâton de feu Wizards, robe de mage de feu | `runes:fire_stone` |
| Mage de givre | moyen | bâton de givre Wizards, robe de givre | `runes:frost_stone` |
| Paladin | moyen | marteau + bouclier Paladins, armure de paladin | `runes:healing_stone` |
| Archère | moyen | arc long Archers, armure d'archer | flèches |
| Voleur | moyen | dagues Rogues, armure de voleur | aucune (voir question 6) |
| Guerrier | moyen | hache double Rogues & Warriors, armure de guerrier | aucune |
| Élémentaliste | cher | bâton Elemental Wizards, bijoux Jewelry | une seule rune (à choisir) |

Les identifiants exacts des objets seront relevés dans les jars au moment d'écrire les fichiers (ils figurent dans `data/<mod>/…` et `assets/<mod>/models/item/`).

**Hors périmètre** : l'arbre Skill Tree par kit (lot ultérieur). Voir question ouverte 10 sur les points de compétence déjà acquis en survie.

---

## 5. Lot 3 : les objets communs

### 5.1 Les socles

**En jeu** : un socle de même forme partout. L'objet flotte et tourne au-dessus ; un rayon de lumière monte, de la couleur de la rareté (blanc courant, bleu, violet, or). Après ramassage, un anneau se remplit sur le socle jusqu'à la réapparition. On ramasse en passant dessus.

**Comment** :
- Bloc `interregne:arena_pedestal` + entité de bloc. Le bloc est posé à l'ouverture de l'arène aux positions `socles` du fichier (s'il manque), retiré s'il n'est plus dans le fichier.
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

- **Rage** : le joueur grandit jusqu'à ×1,5 en 1 s (attribut de **taille** `minecraft:generic.scale`, propre à la 1.21, modifié par paliers à chaque tick), gros recul sur ses coups (attribut de recul d'attaque), léger bonus de dégâts, pas lourds (léger tremblement de caméra pour les joueurs proches + poussière à chaque pas). À la fin, il rétrécit d'un coup avec un « pop » et de la fumée.
- **Bouclier** : absorbe un gros montant de dégâts (cœurs d'absorption, en relevant l'attribut d'absorption maximale le temps du bonus) ; il disparaît quand il est vide ou à la fin.

Tout bonus actif est visible sur le joueur (aura de particules de sa couleur) et dans le HUD avec un compte à rebours. Le minuteur de 3 min part **du ramassage** ; aucune annonce de réapparition.

### 5.5 Batte de baseball

**En jeu** : ramassée, elle **remplace** l'objet en main (rendu après). Clic droit maintenu : elle se charge (vibre, brille). Relâchée près d'un ennemi : énorme recul façon Smash Bros, d'autant plus fort que la victime a perdu de vie ; arrêt sur image de 0,2 s à l'impact, puis éjection avec traînée d'étoiles ; son de batte + foule + « HOME RUN ». Elle se casse après **un** coup, ou au bout de 30 s. Un cercle autour du viseur se vide pendant les 30 s, orange puis rouge les 5 dernières secondes avec un tic-tac. Le porteur brille (visible de loin par tous).

**Comment** :
- Objet `interregne:arena_bat` avec une utilisation qui se charge comme un arc (clic droit maintenu : c'est ce que Minecraft sait faire proprement ; le clic gauche est déjà pris par Better Combat). Pas de fiche Better Combat pour la batte.
- L'objet en main avant la batte est mis de côté (dans la session) et rendu quand la batte se casse ; la batte ne peut pas être lâchée ni rangée.
- Recul : `base + facteur × (vie manquante / vie max)`, multiplié par la charge (formule pure testée en JUnit, constantes dans `Config`).
- Arrêt sur image : paquet vers la victime et le frappeur, qui figent leur caméra et leurs mouvements 4 ticks ; le serveur applique la vitesse d'éjection après ces 4 ticks et suit la victime avec des particules d'étoiles pendant le vol.
- « Visible de loin » : effet Surbrillance vanilla (là, on veut justement que tout le monde le voie).

### 5.6 Bannière de renforts

**En jeu** : on la plante ; 3 soldats tombent du ciel dans un nuage de poussière (2 légionnaires, 1 archère) ; ils attaquent les ennemis du joueur et épargnent sa colonie pendant 30 s, puis disparaissent en fumée. Leurs kills comptent pour le joueur, mais rapportent moins.

**Comment** :
- **Entités à nous uniquement** : `ArenaSoldier` (mêlée) et `ArenaArcher`, simples créatures (`PathfinderMob`) qui ne connaissent pas MineColonies. **Jamais** de citoyen MineColonies, jamais de pilleur MineColonies (la classe `EntLegionnaire` du mode guerre en est un) : c'est ce qui a gelé le serveur pendant des heures en 2025.
- Elles réutilisent les **fichiers** de modèle, texture et animation GeckoLib du légionnaire et de l'archère (niveau 3 par défaut) avec un petit rendu à elles.
- Elles portent l'UUID de leur propriétaire et sont dans son équipe d'arène (donc Spell Engine et le tir ami les traitent comme lui). Cible : l'ennemi le plus proche à moins de 24 blocs, jamais le propriétaire ni sa colonie.
- Non persistantes (jamais enregistrées dans le monde), retirées à la fermeture de l'arène, à la sortie de leur propriétaire et au redémarrage.

### 5.7 Objets rares : socle doré et largages

La batte et la bannière ne se trouvent que là :

- **Arènes fermées** : toutes les ~5 min (5 min ± 1 min tiré au hasard), un socle au hasard devient **doré** (rayon or, son distinct) et porte l'un des deux objets. Une fois ramassé, il redevient normal.
- **Arènes ouvertes** : **largage de coffre**. Annonce (texte + son), colonne de lumière à l'endroit de l'impact (une des `zonesLargage` du fichier de l'arène) 10 s avant, le coffre descend lentement. L'ouvrir demande 3 s de clic droit maintenu, interrompues si on reçoit un coup. Il contient la batte ou la bannière.

Le coffre emblématique du site du launcher n'existe pas dans le mod (seulement sur `site/`) : coffre provisoire (modèle de coffre vanilla agrandi), à remplacer par un modèle Blockbench.

L'arène est `fermee` ou `ouverte` dans son fichier de données (proposition : Piège, Ténèbres, Abysses fermées ; Croissant, Feu, Jungle, Portes ouvertes ; à confirmer).

---

## 6. Lot 4 : HUD et son

### 6.1 Le HUD PvP

Dans une dimension d'arène, le HUD du mod (Influence, Couronnes, onglets de touches, bandeau de colonie) est masqué ; le HUD vanilla (vie, barre d'action) reste. Le HUD PvP s'ajoute :

| Élément | Place | Détail |
|---|---|---|
| Munitions | coin bas droit | icône de la munition du kit + nombre / plafond ; rouge sous 20 % |
| Annonces | centre, en grand | « PREMIER SANG », « DOUBLÉ », « TRIPLÉ », « QUADRUPLÉ », « PENTAKILL », « SÉRIE MEURTRIÈRE »…, « INTERRUPTION » ; entrée en zoom, 2 s, puis fondu ; une file si plusieurs arrivent ensemble |
| Fil des kills | haut droit | « tueur [icône] victime », 5 lignes, 6 s chacune ; couleurs : soi en or, sa colonie en couleur de colonie, autres en blanc |
| Bonus actifs | haut gauche | icône + compte à rebours de chaque bonus |
| Série | sous les munitions | compteur de kills d'affilée |
| Influence de la session | haut gauche, sous les bonus | étoile violette + total gagné depuis l'entrée |
| Cercle de la batte | autour du viseur | se vide en 30 s, orange puis rouge les 5 dernières |
| Réapparition | écran plein | compte à rebours, 4 points sur une mini-carte, « Changer de kit » |

Tout suit l'échelle d'interface, sans troncature ni chevauchement à aucune échelle (vérifié par UiShot à `1553x1011@4`, `1553x1011@2`, `854x480@2`). Icônes plutôt que texte.

Les événements arrivent du serveur par un paquet `ArenaEventPayload` (type, tueur, victime, leurs colonies, série, multi-kill), envoyé aux joueurs de la dimension. Le client choisit l'annonce et sa variante (voir 6.2). Les munitions et bonus passent par un paquet d'état `ArenaStatePayload` à chaque changement.

Cibles UiShot à ajouter (`UiScenarios`) : `arene-hud`, `arene-hud-annonce`, `arene-hud-batte`, `arene-respawn`, `arene-guichet`, `arene-guichet-pauvre`, avec données factices (`DevOverrides`).

### 6.2 L'annonceuse (clips privés)

Les clips de Duncan sont dans `atelier/arenePVP/sorted/` (un dossier par phrase, variantes numérotées, `index.json`), **hors git**. Ils ne doivent **jamais** être commités ni aller dans le pack public.

**Constat** : le dossier `atelier/arenePVP/` n'est aujourd'hui **pas ignoré** par git (il apparaît en « non suivi » dans `git status`) : un `git add .` le commiterait. Première chose à faire : l'ajouter au `.gitignore` racine.

**Comment** :
1. Tâche Gradle `annonceusePrivee` (dans `mod/env.gradle`), lancée à la main par qui a les clips : lit `atelier/arenePVP/sorted/index.json`, convertit chaque `.wav` en `.ogg` mono avec **ffmpeg** (Minecraft ne lit pas le WAV ; si ffmpeg manque, message clair et arrêt), retire les accents des noms (`doublée` → `doublee` : Minecraft refuse les accents dans les noms de ressources), et écrit un pack de ressources dans `mod/run/client/interregne/annonceuse/` (ignoré par git, comme tout `mod/run/`) : `pack.mcmeta`, `assets/interregne/sounds.json` (un événement `annonce.<cle>` par phrase, toutes ses variantes dedans : Minecraft en tire une au hasard), `assets/interregne/sounds/annonce/*.ogg`.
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

### 6.4 Musique

- Nouvelle source `MusicSource.ARENE`, **la plus forte** : quand la dimension du joueur est une dimension d'arène et que la pool `arene` a au moins un morceau. Tirage au hasard, jamais deux fois le même d'affilée, comme la pool colonie. `ZoneTracker.update` reçoit un booléen « dans une arène » de plus (testé en JUnit).
- Les 6 morceaux sont sur la branche locale `claude/musiques-morceaux-223591`, **non fusionnée, qu'on ne fusionne pas**. Sans eux, la pool est vide : la source Arène ne gagne pas et c'est la musique de Minecraft qui joue. C'est attendu ; quand la branche des musiques sera fusionnée, l'arène jouera ses morceaux sans autre changement (le nom de pool `arene` est déjà celui de la branche).

---

## 7. Fichiers de données (formats)

### 7.1 Une arène : `data/interregne/arene/<id>.json`

```json
{
  "nom": "Les Portes",
  "dimension": "interregne:arene_portes",
  "version": 1,
  "type": "ouverte",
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
    { "pos": [28, 87, 6], "type": "cristal_petit" }
  ],
  "zonesLargage": [ [0, 87, 20] ],
  "objectifs": [],
  "mortSous": 40,
  "bienvenue": "bienvenue"
}
```

- `couches` : posées dans l'ordre ; `origine` = coin nord-ouest-bas de la structure, en coordonnées de la dimension (centre de l'arène en X0 Z0). Les origines se déduisent de `semaine.json` et `maj_semaine*.py` en retirant le centre de l'arène dans `Arene Semaine` (exemple : `semaine_feu` posé en 204 56 -308 dans un monde où le Feu est centré en 256 -256 → origine -52 56 -52).
- `angle` : orientation du regard (degrés, 0 = nord, comme le `yaw` de Minecraft décalé).
- `version` : à augmenter pour que le serveur repose l'arène.
- Les valeurs ci-dessus pour les Portes sont **provisoires** : `/arene verifier portes` les contrôle.

### 7.2 Un kit : `data/interregne/arene_kit/<id>.json`

```json
{
  "nom": "Mage de feu",
  "icone": "wizards:fire_staff",
  "prix": 30,
  "ordre": 2,
  "munition": { "objet": "runes:fire_stone", "depart": 20, "plafond": 60 },
  "objets": [
    { "case": "barre:0", "pile": { "id": "wizards:fire_staff" } },
    { "case": "tete",    "pile": { "id": "wizards:fire_robe_head" } },
    { "case": "accessoire:spell_book", "pile": { "id": "wizards:spell_book_fire" } },
    { "case": "barre:8", "pile": { "id": "minecraft:bread", "count": 4 } }
  ]
}
```

- `prix` 0 = gratuit ; le kit `base` est obligatoire et toujours gratuit.
- `pile` : format standard d'une pile d'objet Minecraft 1.21 (identifiant, nombre, composants).
- `case` : `barre:0`…`barre:8`, `sac:0`…`sac:26`, `tete`, `torse`, `jambes`, `pieds`, `main_gauche`, `accessoire:<emplacement>`.
- `munition` facultatif (kits de mêlée).

---

## 8. Réglages (Config)

Nouvelle section `arena` dans `Config.java` (valeurs par défaut proposées, toutes à équilibrer ; aucune n'est une décision de Duncan sauf le principe du gain fixe sans plafond) :

| Réglage | Défaut | Rôle |
|---|---|---|
| `rotation` | croissant, feu, jungle, piege, abysses, tenebres, portes | ordre des jours, lundi d'abord |
| `respawnSeconds` | 4 | compte à rebours de réapparition (3 à 5) |
| `spawnProtectionTicks` | 60 | invulnérabilité après réapparition |
| `killCreditSeconds` | 10 | fenêtre du dernier frappeur |
| `multiKillSeconds` | 10 | écart max entre deux kills d'un multi-kill |
| `combatLockSeconds` | 10 | pas d'entrée ni de sortie volontaire si on a été frappé depuis moins que ça |
| `influenceKill` | 5 | |
| `influenceFirstBlood` | 5 | |
| `influenceDouble` / `Triple` / `Quadra` / `Penta` | 3 / 6 / 10 / 20 | bonus en plus du kill |
| `influenceStreak` | 2 par palier (série 3, 4, 5…) | |
| `influenceShutdown` | 8 | |
| `influenceReinforcementKill` | 2 | kill par un soldat de renfort |
| `influenceObjectiveDefault` | 5 | si l'objectif ne précise rien |
| `ammoSmall` / `ammoLarge` | 5 / 20 | cristaux |
| `ammoDropShare` | 0.5 | part des munitions lâchée à la mort |
| `crystalRespawnSeconds` | 20 (petit), 45 (gros) | |
| `smallBonusSeconds` / `smallBonusRespawnSeconds` | 18 / 45 | Hâte, Bond |
| `bigBonusSeconds` / `bigBonusRespawnSeconds` | 20 / 180 | Rage, Bouclier |
| `rageScale` / `rageDamageBonus` | 1.5 / 0.2 | |
| `shieldAmount` | 20 | points de vie absorbés |
| `goldPedestalMinutes` / `goldPedestalJitter` | 5 / 1 | |
| `airdropMinutes` | 5 | arènes ouvertes |
| `batSeconds`, `batKnockbackBase`, `batKnockbackFactor` | 30, 1.5, 4.0 | |
| `reinforcementSeconds` | 30 | |

---

## 9. Risques

| Risque | Gravité | Parade |
|---|---|---|
| **Perte ou duplication d'inventaire** | très haute | protocole de 3.5 (fichier du joueur fait foi, écriture atomique, réconciliation) ; GameTests qui simulent chaque plantage ; aucun autre chemin de sortie que la routine de sortie |
| **Emplacements Accessories** oubliés (bijoux, grimoire de sorts) | haute | sauvegardés et restitués explicitement par l'API Accessories ; GameTest dédié. API d'un mod en bêta : à vérifier dans le jar au moment de coder |
| Blocs de commande des arènes qui touchent tout le serveur (`time set` figerait l'heure des colonies) | haute | filtrés à la pose (3.3) + rapport de pose à relire |
| Pose d'une grande arène qui fige le serveur | moyenne | une arène à la fois au démarrage, une fois par version ; arène fermée pendant la pose |
| Create absent du serveur dédié | moyenne | les blocs Create deviennent de l'air (Piège, Abysses abîmés) ; à ajouter à la config du serveur de Luca. Le mod ne dépend pas de Create |
| Entités Create (roue du Piège) mal posées | moyenne | vérifiée à l'œil en jeu ; si ça casse, le Piège reste fermé |
| Mort annulée : un autre mod qui tue sans passer par l'événement de mort | basse | le joueur ne peut pas mourir « vraiment » sans cet événement ; filet : un joueur d'arène qui réapparaît par l'écran vanilla est traité comme une sortie |
| Mixin client du contour | basse | cible stable et connue (`Minecraft.shouldEntityAppearGlowing`) ; sans lui, seul le contour manque |
| Kits qui référencent des objets d'un mod mis à jour | basse | kit désactivé au chargement, journal explicite |
| Soldats de renfort : IA qui bloque ou saute dans le vide | basse | non persistants, durée 30 s, retirés à la fermeture |
| Clips de l'annonceuse commités par erreur | haute (demande explicite de Duncan) | `.gitignore` dès la première tâche ; le pack généré est sous `mod/run/` (déjà ignoré) |

---

## 10. Plan de test

**JUnit** (logique pure, `./gradlew test`) :
- `ArenaRotationTest` : jour de la semaine → arène, forçage, retour à la rotation.
- `ArenaScoreTest` : première goutte de sang une seule fois par ouverture ; multi-kill dans la fenêtre et hors fenêtre ; série remise à zéro à la mort ; shutdown seulement si série ≥ 3 ; kill par renfort ; montants d'Influence cumulés.
- `ArenaDataTest` : lecture des fichiers d'arène et de kit (valides, champ manquant, objet inconnu → désactivé).
- `AmmoTest` : cristaux et plafond ; part lâchée à la mort.
- `BatTest` : formule de recul.
- `ZoneTrackerTest` (existant, complété) : la source Arène passe devant tout, et ne gagne pas avec une pool vide.
- `AnnouncerKeysTest` : retrait des accents, correspondance événement → clip, variante « ennemi ».

**GameTests** (`./gradlew runGameTestServer`, monde neuf à chaque fois, joueurs `FakePlayerFactory`) :
- Pose de l'arène des Portes dans sa dimension ; quelques blocs témoins ; barrières absentes ; apparitions valides (`/arene verifier`).
- Entrée puis sortie : inventaire, armure, main gauche, Accessories, XP, effets identiques à l'octet près.
- Plantages simulés : sauvegarde orpheline sans partie dans le joueur → jetée, rien de restitué ; partie dans le joueur + sauvegarde → restitution unique.
- Mort dans l'arène : rien ne tombe, aucune Influence perdue, réapparition au point choisi, invulnérabilité qui saute au premier coup.
- Tir ami : mêlée et flèche entre deux joueurs de même colonie (colonie de remplacement, voir `ImperialTradeTests`) → aucun dégât ; entre deux colonies alliées → dégâts.
- Crédit du kill : victime poussée dans le vide 5 s après un coup → crédit ; 15 s après → personne.
- Changement de dimension forcé → sortie complète.
- Guichet : achat avec assez d'Influence (débit, kit donné), sans assez (refus, rien de débité).
- Socles : ramassage, minuteur de retour ; munitions plafonnées.
- Rage et Bouclier : attributs posés puis **tous retirés** à la fin, à la mort et à la sortie.
- Batte : objet en main mis de côté et rendu ; casse après un coup ; casse à 30 s.
- Renforts : 3 soldats, ne frappent pas la colonie du propriétaire, disparaissent à 30 s, kill crédité au tarif réduit.
- Largage : ouverture interrompue par un coup.

**UiShot** : les 6 cibles de 6.1, aux 3 tailles, zéro ligne `!` dans `done.txt`.

**En jeu, à la main** (avec un 2e joueur, Luca ou un compte de test) : ressenti du combat, son et annonces, contour des alliés, Rage (tremblement, transition), batte (arrêt sur image, éjection), largage, musique, et un **arrêt brutal du serveur pendant une partie** (fermer la fenêtre) suivi d'une reconnexion.

---

## 11. Hors périmètre

Lots 5 à 8, à ne pas faire maintenant : gimmicks propres à chaque arène (pièges, portails, bruit, air), refonte des 7 builds, cibles d'accroche du grappin, modèles Blockbench définitifs (guichetier, socle, coffre, batte, bannière), arbre Skill Tree par kit, équilibrage fin.

Le point d'entrée des objectifs (`ArenaScore.objective`) et le champ `objectifs` des fichiers d'arène sont prévus pour eux.

---

## 12. Questions ouvertes

1. **Source des arènes** : `Arene Hub` contient l'ancienne série (hub + Feu/forge, Air, Nature, Glace en Ø104), pas les 7 arènes de la semaine. On part des `.nbt` d'`Arene Semaine` versionnés dans `atelier/exports/` (Croissant, Feu, Jungle, Piège, Abysses, Ténèbres, Portes) : d'accord ?
2. **Entrée dans l'arène** : pour l'instant `/arene rejoindre` et `/arene quitter`. Où les joueurs entrent-ils en jeu : un portail dans le bâtiment des portails de la cité impériale (ta vision : arène et donjons dans un seul bâtiment) ? Une touche ? Un PNJ ?
3. **Paiement des kits** : acheté pour la session (jusqu'à la sortie de l'arène), à chaque vie, ou débloqué pour toujours ?
4. **Montants d'Influence** par kill, série, shutdown, objectif : les valeurs de la section 8 sont des propositions.
5. **Blocs de commande des arènes** (pièges du Piège, capteurs des Ténèbres, portails des Portes) : on les garde en attendant les lots 5-8 (il faut alors `enable-command-block=true` sur le serveur), ou on les retire tous et les gimmicks attendent leur version en Java ?
6. **Kits de mêlée** (voleur, guerrier) : ils n'ont pas de munition. Que donne un cristal à un guerrier : rien, un peu de vie, une charge de compétence ?
7. **Penta kill** : la voix a « doublée », « triplée », « quadruplé » et « sextuplé », mais pas de quintuplé. On joue « sextuplé » pour un penta, du texte seul, ou tu enregistres la phrase ?
8. **Changement de jour avec des joueurs dans l'arène** : sortie de tout le monde à minuit (avec 60 s d'avertissement), ou on les laisse finir leur session ?
9. **Sons** : d'accord pour des sons de foule, de batte et un « HOME RUN » pris dans des banques libres en ligne ? Sinon, tu as des fichiers ?
10. **Points de compétence de survie** (Skill Tree) : dans l'arène, ils restent actifs (un joueur avancé est plus fort), ou on les neutralise jusqu'au lot des kits avec arbre ?
11. **Annonce de bienvenue par arène** : il y a des clips « forêt torturée », « brèche de cristal », « épreuve du solstice » : on les attribue à la Jungle, au Croissant et au Feu ?
12. **Arènes fermées ou ouvertes** (socle doré ou largage) : la répartition proposée en 5.7 te va ?
13. **L'annonceuse chez les autres joueurs** : les clips ne vont jamais dans le pack public, donc seuls ceux qui ont le dossier en local les entendront (toi). C'est bien voulu ?
