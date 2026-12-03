# Passation : mode PvP (arènes), lots 1 à 4

Écrit le 2026-12-02 à la demande de Duncan, pour reprendre le chantier à l'identique. Branche `feature/mode-pvp`, worktree `.claude/worktrees/mode-pvp`, tirée de `origin/main` (6cd074a, PR #134). **Rien n'est poussé, aucune PR n'est ouverte.**

La conception complète est dans [`mode-pvp.md`](mode-pvp.md). Ce document-ci dit où on en est et comment reprendre.

## 1. Objectif

Faire du PvP un **mode de jeu à part**, avec ses propres objectifs, et le moyen principal de gagner de l'Influence. Le combat doit être rapide et nerveux, dans 7 arènes (Croissant de glace, Feu, Jungle suspendue, Piège/Laboratoire, Abysses, Ténèbres, Portes), avec une arène ouverte par jour.

Le chantier est découpé en 8 lots. **Duncan a choisi de faire les lots 1 à 4 d'abord**, testables dans une seule arène, puis de les tester lui-même avant les lots 5 à 8 :

| Lot | Contenu | État |
|---|---|---|
| 1 | Socle : dimensions, pose des arènes, rotation, entrée/sortie sans perte, mort et réapparition, camps, score et Influence | **presque fini** (T1 à T4) |
| 2 | Guichet tenu par un PNJ et kits en données | pas commencé (T7) |
| 3 | Objets communs : socles, munitions, bonus, batte, renforts, socle doré, largages | pas commencé (T8 à T12) |
| 4 | HUD PvP et son : annonces, fil des kills, annonceuse privée, foule, musique | pas commencé (T5, T6) |
| 5-8 | Gimmick propre à chaque arène, refonte des 7 builds avec guichets et cibles de grappin, modèles Blockbench, vérification finale | hors de cette passation |

Le travail a été fait par un workflow autonome (`mode-pvp-moteur`, run `wf_df45de18-6f1`, script dans le dossier de session de Claude). Ce workflow a été **arrêté** pour la passation, après la relecture n°2 de T4.

## 2. Ce qui est fait (commits, du plus ancien au plus récent)

| Commit | Tâche | Contenu |
|---|---|---|
| `b67deac` | Conception | Document de conception des lots 1 à 4 |
| `bfd0c4f` | Conception | Conception corrigée après une relecture adversariale (24 problèmes relevés, dont 4 bloquants) |
| `419d5d9` | T1 | Les 7 arènes dans leurs dimensions, posées et gardées |
| `77af4ac` | T1 | Les blocs de commande gardés n'écrivent plus aux ops |
| `0996227` | T1 | Un échec de pose ne ferme plus l'arène les semaines suivantes |
| `d6b8201` | T2 | Entrer et sortir de l'arène sans rien perdre ni dupliquer |
| `a38a38c` | T2 | Aucune perte d'inventaire sur erreur d'entrée, mort, solo ou mauvais rang |
| `9071280` | T2 | Une sauvegarde illisible ou un nettoyage en panne ne coûte plus l'inventaire |
| `18f990a` | T3 | Mort sans Spectateur, réapparition au choix, camps par colonie |
| `e83f94c` | T3 | Les morts n'arrêtent plus les tirs, un joueur sorti ne tue plus personne |
| `8f316e5` | T3 | La caméra de mort montre le lieu de la chute, le choix du point est vraiment testé |
| `efeedde` | T4 | Score, séries et gains d'Influence, avec les trois gardes contre le farm |
| `a802c6f` | T4 | Le recul ne rend plus la victime active, un tunnel ne bloque plus tout gain |
| `fd6c207b` | T4 | L'activité vient des entrées du joueur (saut, coups, objets), plus de la caméra (annexe A, 1) |
| `bd88a74e` | T4 | Une poussée n'est plus une activité ; retrait de `HURT_UNTIL` (annexe A, 2 et 4) |
| `c31fabd1` | T4 | Test : une victime immobile poussée ne rapporte rien (annexe A, 2) |
| `5e61c7a4` | T4 | Le changement de jour remet la première goutte à zéro (annexe A, 3) |
| `19936303` | T4 | Les IPv6 privées (`fc00::/7`) ne comptent pas comme une adresse publique (annexe A, 7, partiel) |
| `b12c4bc9` | T4 | Le fil des kills indique si le kill a payé et garde la vraie série (annexe A, 6) |

Le code est dans `mod/src/main/java/fr/kodistan/interregne/arena/` (plus quelques mixins dans `mixin/` et l'écran de réapparition côté client). Les données sont dans `mod/src/main/resources/data/interregne/` : `dimension_type/`, `dimension/`, `worldgen/biome/`, `structure/arene/`, `arene/<id>.json`.

## 3. Décisions prises, avec le pourquoi

### Décidées par Duncan (conversation du 2026-12-02)

- **Le PvP est un mode à part**, principal moyen de gagner de l'Influence, **sans quota**.
- **Influence = gain fixe** par kill, série, shutdown et objectif, réglable dans la config. Claude recommandait plutôt « les objectifs créent l'Influence, les kills la déplacent » ; Duncan a choisi le gain fixe, plus simple et lisible.
- **Les arènes vivent dans des dimensions dédiées**, pas dans l'overworld.
- **4 points d'apparition** aux points cardinaux de chaque arène, sans lien avec les colonies. **Mêlée générale** : les joueurs d'une même colonie ne se blessent pas, les alliés d'autres colonies si.
- **Guichet tenu par un PNJ vendeur de kits**, modélisé par nous, à chacun des 4 spawns. Un kit de base gratuit, plus des builds payants plus ou moins chers.
- **Objets communs** : munitions de sorts à ramasser façon Quake, Hâte, Bond, Rage (le joueur devient géant et ses coups repoussent plus), Bouclier (Rage et Bouclier réapparaissent 3 min après le ramassage, sans annonce), batte de baseball (30 s, cercle autour du viseur, se casse après un coup), bannière de 3 renforts. Batte et renforts sont rares : socle doré dans les arènes fermées, largages dans les ouvertes.
- **Gimmicks des arènes** (lots 5 et plus) : arrêtés dans la mémoire du projet. Ténèbres = la lumière clignote puis s'éteint de temps en temps. Abysses = combat sous l'eau (tout le monde a la cape lestée, les poches d'air ne servent plus).
- **Cibles d'accroche de grappin** à disséminer dans toutes les arènes (lot 6).
- **Rejeté** : la « bourse d'arène » à encaisser, qui pousserait à encaisser tout de suite pour rejouer tranquille.

### Prises pendant la conception et l'implémentation (à valider par Duncan)

- **7 dimensions, une par arène**, et non une seule dimension pour les 7. Raison : l'heure (minuit aux Ténèbres) se fixe par type de dimension, alors que `/time set` changerait l'heure de tout le serveur, colonies comprises. Autres raisons : l'ambiance par biome, et les coordonnées des fiches qui restent vraies si chaque arène est centrée en X0 Z0. C'est conforme au choix « dimension dédiée », mais plus fin que ce qui avait été demandé.
- **Les arènes sont posées depuis les structures `.nbt` d'`atelier/exports/`**, copiées dans le mod, et non depuis le monde `Arene Hub`. Constat : `Arene Hub` ne contient que **l'ancienne série de 4 arènes Ø104**. Les 7 arènes actuelles viennent du monde `Arene Semaine`, qui n'est pas partagé. Les `.nbt` voyagent dans le jar, donc ça marche depuis un simple clone. Les correctifs `semaine_*.nbt` et `piege_entites.nbt` ne sont pas utilisés (ils créeraient des doublons). Chaque pose remet aussi le sol de terre sous l'emprise de l'arène (champ `sol`).
- **Gardes par dimension** plutôt que des gamerules globales : pas de monstres, pas de propagation du feu (mixin sur `FireBlock`/`LavaFluid`), pas de pluie. Les blocs de commande sont filtrés à la pose (liste blanche : pièges, portails) et n'écrivent plus aux ops (mixin `ArenaCommandBlockMixin`).
- **Mixins de test** : `GameTestServerMixin` (le serveur de GameTests ignorait les dimensions des données) et `WorldDimensionsMixin` (sinon le monde solo est déclaré « expérimental » et bloque UiShot/RouteShot à l'ouverture).
- **Seules les Portes sont actives** pour l'instant (4 apparitions, 4 guichets, 6 socles, zones de largage, point de vue des morts provisoires). Les 6 autres arènes ont `active:false` : il leur manque les positions, qui viendront avec la refonte des builds. La rotation saute un jour dont l'arène est inactive. Le Croissant n'a qu'une apparition connue (est, 40 87 0).
- **Sauvegarde de l'inventaire à états** (`en_attente` → `validee` → `rendue`), écrite de façon atomique dans `world/interregne/arene/<uuid>.dat`, avec une table de réconciliation à la connexion et au démarrage. Elle couvre aussi la grille d'artisanat 2x2, le curseur, l'XP, les effets et les Accessories. Une sauvegarde illisible n'est jamais traitée comme absente : action `HOLD`, rien ne bouge, nouvel essai toutes les 10 s, admins prévenus. En solo, l'écriture de `level.dat` pour l'hôte est gérée.
- **Mort d'arène sans mode Spectateur** : le joueur passe en Aventure, invisible et immobile, au point de vue des morts placé au-dessus de l'arène. Raison : le menu du Spectateur permet de se téléporter vers n'importe quel joueur, y compris hors de l'arène. Réapparition au point choisi, protection 3 s qui saute au premier coup. Un mort ne bloque pas les projectiles (mixin `ArenaDeadPlayerMixin`).
- **Camps** : une équipe vanilla par colonie dans l'arène (Spell Engine ne respecte l'équipe vanilla que si les deux entités en ont une). Contour à la couleur de sa colonie, à travers les murs (`MinecraftGlowMixin`). La colonie retenue est celle dont le joueur est membre, pas seulement celle qu'il possède.
- **Kill crédité au dernier frappeur** pendant 10 s (chute, vide, lave), seulement s'il est encore en partie.
- **Anti-farm sans plafond** : 0 gain pour une même victime retuée avant 2 min, pour une victime inactive depuis 30 s (le recul et les sauts ne comptent pas comme de l'activité), et entre deux comptes de même IP. Les adresses locales, de bouclage ou privées (tunnel playit.gg) sont ignorées pour cette comparaison, sinon tous les joueurs passés par le tunnel partageraient une IP. Le multi-kill ne compte que des victimes distinctes.
- **Les clips de l'annonceuse** (`atelier/arenePVP/`) sont ajoutés au `.gitignore`. Prévu : un pack de ressources privé construit en local par une tâche Gradle. Ils ne vont jamais dans git ni dans le pack public.

## 4. Ce qui reste, dans l'ordre

1. **Clore T4 (score).** La relecture n°2 de T4 a tourné juste avant l'arrêt : ses remarques sont reprises en annexe A. Prochaine action exacte : traiter ces remarques, puis écrire le GameTest manquant (victime immobile 30 s, deux coups avec recul, kill non payé `IDLE_VICTIM`), puis lancer `./gradlew runGameTestServer` (ce n'a pas été fait après `a802c6f`).
2. **T5 : HUD PvP de base.** Annonces au centre, fil des kills, série, Influence de la session, avec une cible UiScenarios et des captures UiShot à plusieurs échelles. Aujourd'hui, le fil des kills n'est qu'une ligne de chat.
3. **T6 : son.** Annonceuse privée (tâche Gradle qui construit le pack depuis `atelier/arenePVP/sorted/`), foule, musique de l'arène (pool `arene`).
4. **T7 : guichetier et menu des kits en données.** Le bouton « Changer de kit » de l'écran de réapparition est désactivé en attendant.
5. **T8 : socles, cristaux de munitions, petits bonus.**
6. **T9 : Rage, Bouclier, socle doré.**
7. **T10 : batte de baseball.**
8. **T11 : bannière de renforts et soldats d'arène** (entités à nous, jamais de vrais citoyens MineColonies).
9. **T12 : largages de coffres.**
10. **Vérification complète** : build, JUnit, GameTests, UiShot de tous les écrans à plusieurs échelles, `checkEnv`, comparaison point par point à la spécification. Puis ouvrir la PR (merge décidé par Duncan).

Le détail de chaque tâche (périmètre, critère d'acceptation) est à la fin de `mode-pvp.md`, section « Tâches d'implémentation ». Pour relancer le workflow, il suffit de reprendre son script à partir de T4 (le résultat de chaque agent est dans le journal du run).

## 5. État des tests

**Vérifié automatiquement :**
- `./gradlew build` et `./gradlew test` (JUnit) verts au dernier commit d'implémentation (`a802c6f`).
- GameTests : 109/109 au dernier passage (après `8f316e5`). **Non relancés après les deux commits de T4.**
- JUnit dédiés : `ArenaStashStateTest` (une ligne par cas de réconciliation), `ArenaKillCreditTest`, tests de `ArenaScore` (séries, shutdown, gardes).
- GameTests dédiés : pose des arènes (dont `lesAbyssesStayAsBuilt`), entrée et sortie avec de vrais fichiers et de vraies reconnexions, `ArenaCombatTests` (état de mort, réapparition au point choisi, protection, dégâts dans une même colonie et entre alliés, dégâts de zone et soins Spell Engine, vide à 5 s et 15 s, déconnexion).
- UiShot : écran de réapparition (cible `arene-respawn`, 3 tailles, aucune ligne `!`), regardé par l'agent. RouteShot : captures des Portes et du Piège posés dans leur dimension.

**Pas vérifié :**
- **Rien n'a été testé avec un vrai client en partie réelle.**
- Arrêt brutal du serveur en pleine partie, puis reconnexion : seulement simulé par GameTests (le serveur dédié du worktree exige d'accepter l'EULA, ce que seul Duncan peut faire).
- Test à deux joueurs : contour de la couleur de sa colonie à travers les murs, rien chez une autre colonie, contour coupé sur un allié mort, plus de contour après la sortie. Il faut deux clients et un second compte.
- Caméra de mort (point de vue au-dessus de l'arène, recadrage après une chute) et ressenti de l'écran de réapparition.
- Positions provisoires des Portes (guichets, socles, point de vue des morts `0 121 0`) : à valider en jeu.
- Garde « même IP » : seulement en JUnit (les connexions de test n'ont pas d'adresse).
- Rendu de la mini-carte de l'écran de réapparition dans une vraie arène (UiShot l'a capturée dans SandboxV2).
- `./gradlew checkEnv` n'a pas été lancé dans ce worktree.

## 6. Problèmes connus

- **Tests instables préexistants, sans lien avec les arènes** : `ColonyGoneTests.theContractsOfADeletedColonyAreRefunded` (« getPermissions ») et `CommerceTests` (escorte) ont échoué chacun une fois, puis sont repassés.
- **Une sauvegarde mise de côté** (`.a_verifier`) n'a pas d'outil de restitution en jeu : un admin doit la traiter à la main. Ce cas ne devrait plus se produire.
- **Si un autre mod casse la gestion des effets**, les effets d'arène peuvent rester sur le joueur à sa sortie. Seuls les objets sont garantis.
- **Changement de jour avec des joueurs dans l'arène** : `ArenaRuntime.close()` ne fait que journaliser. L'avertissement de 60 s et la sortie propre ne sont pas faits (question ouverte).
- **Deux clients sur la même machine** ont la même IP et ne se rapportent donc rien l'un à l'autre, sauf derrière le tunnel (adresses locales ignorées). C'est écrit dans `mode-pvp.md` 3.8.
- **Derrière playit.gg, la garde « même IP » ne protège de rien** : toutes les connexions arrivent d'une adresse locale, ignorée. La réparer demanderait le PROXY protocol (playit l'envoie, Minecraft/NeoForge ne le lit pas sans mod) : hors périmètre, à décider si le serveur de Luca passe par le tunnel en production. Jamais de refus d'entrée par IP (décision de Duncan). Détail dans `mode-pvp.md` 3.8.
- **Le chemin réel du paquet d'activité n'est pas couvert par GameTest** : les joueurs factices ne peuvent pas envoyer `ArenaActivityPayload`, les tests appellent `ArenaScoring.clientActivity` directement. L'envoi par `ArenaActivitySender`, l'enregistrement dans `ArenaNetwork` et le passage par `onClientActivity` ne sont vérifiés que par lecture et par le test à deux comptes. Cas connu et corrigé côté serveur : à la réapparition, la caméra remise en place par le jeu fait envoyer un paquet par le client ; le serveur ignore le paquet 40 ticks après `rebase()` (`ArenaScoring.clientPacketCounts`). Le GameTest `anIdleVictimStaysIdleAcrossARespawn` simule ce paquet au tick de la réapparition, il ne prouve pas le délai réel du client : **à vérifier en jeu** : un compte immobile 30 s, tué, qui réapparaît sans toucher à rien, puis retué dans les 30 s qui suivent sa réapparition. Le journal du serveur doit dire « sans gain (IDLE_VICTIM) » pour le second kill. À deux comptes, mettre d'abord `sameVictimSeconds` à 0 dans la config serveur, sinon la garde « même victime » passe avant et le journal dit `SAME_VICTIM` ; à trois comptes, le second kill vient du troisième.
- **Toute entité apprivoisée par un joueur** (loup, invocation Spell Engine) compte aujourd'hui comme « soldat de renfort » pour le tarif réduit. À restreindre quand les soldats d'arène existeront (T11).
- **La musique de l'arène reste muette** tant que la branche locale `claude/musiques-morceaux-223591` (pool `arene`, 6 morceaux publiés dans la release `env-musiques`) n'est pas poussée et mergée. Elle n'est **pas** mergée dans `feature/mode-pvp`, exprès.

## 7. Questions ouvertes pour Duncan

Reprises de `mode-pvp.md` section 12 :

1. Source des arènes : les `.nbt` actuels d'`atelier/exports/` plutôt qu'`Arene Hub` (ancienne série) : d'accord ?
2. Entrée dans l'arène : `/arene rejoindre|quitter` pour l'instant. En jeu : portail dans le bâtiment des portails de la cité impériale, touche ou PNJ ?
3. Paiement des kits : acheté pour la session, à chaque vie, ou débloqué pour toujours ?
4. Montants d'Influence (`mode-pvp.md` section 8) : est-ce qu'ils conviennent ?
5. Blocs de commande : on garde la liste blanche (pièges, portails ; exige `enable-command-block=true` sur le serveur de Luca), ou on les retire tous en attendant les gimmicks en Java ?
6. Kits de mêlée (voleur, guerrier) : que leur donne un cristal de munitions ?
7. Penta kill : clip « sextuplé », texte seul, ou nouvel enregistrement ?
8. Changement de jour avec des joueurs dans l'arène : sortie forcée à minuit avec 60 s d'avertissement, ou on les laisse finir ?
9. Sons de foule, de batte et « HOME RUN » : pris dans des banques libres, ou fichiers fournis ?
10. Points de compétence de survie (Skill Tree) actifs dans l'arène, ou neutralisés jusqu'au lot des kits avec arbre ?
11. Clips de bienvenue par arène (forêt torturée, brèche de cristal, épreuve du solstice) : pour la Jungle, le Croissant et le Feu ?
12. Répartition arènes fermées (Piège, Ténèbres, Abysses) / ouvertes (Croissant, Feu, Jungle, Portes) : d'accord ?
13. Annonceuse dans l'instance du launcher : lancer la tâche à la main avec le dossier de l'instance, ou la tâche doit-elle trouver l'instance seule ?
14. Anti-farm : faut-il en plus refuser l'entrée à deux comptes de même IP, au risque de bloquer deux joueurs d'une même maison ?

### Réponses de Duncan (2026-12-03)

Duncan a répondu point par point. Ces réponses priment sur les questions ci-dessus.

- **1 : oui**, on prend les `.nbt` d'`atelier/exports/`.
- **2 : portail** dans le bâtiment des portails de la cité impériale (pas `/arene`, pas de PNJ pour l'instant).
- **3 : kit acheté pour la session.**
- **4 : non tranché dans l'échange** (à redemander avant T7).
- **5 : peu importe.** Choix technique laissé à l'agent ; à documenter dans le commit.
- **6 : ne sait pas.** Question à reposer quand le lot des kits de mêlée arrive.
- **7 : Duncan n'a pas compris la question.** Reformuler avant de trancher.
- **8 : rythme du jour pas décidé**, un reboot est probable. Ne pas coder de sortie forcée à minuit tant que ce n'est pas tranché.
- **9 : sons pris sur le web** (banques libres).
- **10 : oui**, les points de compétence de survie sont actifs dans l'arène.
- **11 : Duncan ne comprend pas le mot « clips ».** Reformuler avant de trancher.
- **12 : oui**, répartition fermées/ouvertes telle qu'écrite.
- **13 : l'annonceuse se débrouille seule**, tout est dans le workspace : la tâche doit trouver l'instance toute seule.
- **14 : non, surtout pas.** Pas de refus d'entrée par IP. C'est un événement privé entre gens connus : on ne bloque personne. La garde « même IP » sur les gains reste, mais sans refus à l'entrée. Cette question venait de la passation d'origine (écrite par l'agent précédent) ; elle n'avait pas été tranchée.

## 8. Fichiers encore ouverts

Aucun : le worktree est propre, tout est commité. Aucun serveur ni client de test ne tourne, et `.claude/testing.flag` n'est pas levé. L'agent « correction T4 n°2 » a été arrêté juste après son démarrage, sans avoir rien modifié.

## Annexe A : relecture n°2 de T4, à traiter (prochaine action)

État au 2026-12-03 (HEAD `b12c4bc9`) : les remarques 1, 3, 4 et 6 sont traitées dans le code, la 2 est partielle, la 5 est ouverte (T11), la 7 est partielle (PROXY protocol ouvert). Commits dans la table de la section 2. Tests relancés le 2026-12-03 sur `b12c4bc9` : `./gradlew build` réussi ; `./gradlew cleanTest test` : 238 tests JUnit, 0 échec ; `./gradlew runGameTestServer` : « All 111 required tests passed ». Les GameTests passent, mais le journal contient des erreurs logguées (blocs `domum_ornamentum` non créés, et traces du test de l'écouteur d'effet cassé), non analysées.

1. **Important. La garde « victime inactive » se trompe avec Shoulder Surfing** (`ArenaScoring.java:231`). L'environnement partagé utilise une caméra découplée : tourner la souris sans marcher ne change pas la rotation que le serveur voit. Un joueur qui guette un couloir pendant 30 s est donc noté inactif, et son tueur ne gagne rien. Correctif proposé : détecter l'activité à partir des entrées réelles du joueur (petit paquet client « actif », au plus une fois par seconde, ou entrées serveur : saut, changement d'emplacement, utilisation d'objet), puis tester en jeu un joueur immobile qui regarde autour de lui.
2. **Important. On contourne la garde d'inactivité par collision** (`ArenaScoring.java:235, 266` ; `ArenaTeams.java:60-66`). Frôler un second compte resté inactif le pousse : il compte alors comme actif, et le kill est payé (multi-kill compris). Correctif : le même que le point 1, ou ignorer les déplacements quand un autre joueur vivant est au contact, ou mettre `collisionRule NEVER` sur les équipes vivantes de l'arène.
3. Mineur. La première goutte de sang et la mémoire « même victime » ne se remettent à zéro qu'à la fermeture d'une arène. Si la même arène reste ouverte plusieurs jours (forçage), il n'y a qu'une seule première goutte de sang. Correctif : appeler `newOpening()` quand le jour change.
4. Mineur. `HURT_UNTIL` n'est pas vidé dans `onExit` : petite fuite mémoire.
5. Mineur. Tout `OwnableEntity` d'un joueur compte comme renfort (tarif réduit). Il faut reconnaître nos soldats par leur type (T11).
6. Mineur. `ArenaEventPayload` n'indique pas si le kill a été payé, et envoie `streak=0` pour un kill non payé. Côté client, `ClientArena.events` n'est jamais vidé à la sortie. À régler avant le HUD (T5) : champ `paid`, série réelle du tueur, vidage à la sortie, heure de réception.
7. Mineur. Derrière playit.gg, la garde « même IP » est désactivée, et les adresses IPv6 ULA (`fc00::/7`) ne sont pas traitées comme locales. Il faudrait le PROXY protocol, et un GameTest de la garde d'inactivité réellement câblée.
