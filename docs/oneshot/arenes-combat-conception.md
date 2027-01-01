# Conception du chantier /oneshot `arenes-combat` (Arènes, lot 2 : les kits et l'écran de match)

Référence : fiche `.claude/oneshot/arenes-combat/fiche.md` (10 critères). Ce document dit comment chaque critère sera codé, quels fichiers il touche, ce qui peut casser et comment on le prouve.
Sources : les trois explorations (`exploration-kits.md`, `exploration-match.md`, `exploration-socle.md`, même dossier), les maquettes validées (images et sources `kits.py`, `kits_textes.py`, `kits.modele.html`, `hud.py`, `hud.modele.html`), le tableau de bord (A2, A4, A10, A15) et une relecture ciblée du code. Rien n'a été compilé ni lancé : tout ce qui est marqué « à prouver » l'est vraiment.

**Révision 2 (01/01/2027)** : deux relectures critiques, 24 problèmes. Ce qui a été suivi, nuancé ou écarté est au §15. Le découpage du §12 remplace l'ancien.

Chemins depuis la racine du worktree. `J/` = `mod/src/main/java/fr/kodistan/interregne/`, `R/` = `mod/src/main/resources/`, `P/` = `.claude/oneshot/arenes-combat/preuves/`.

## 0. À lire avant de coder

**Aucun critère n'est impossible.** Mais la fiche, la maquette et le code se contredisent sur treize points. Pour chacun, le choix par défaut est écrit ici, réversible, et remonté en question à Duncan. Aucune décision réservée (prix, équilibrage, qui dépense l'Influence) n'est tranchée.

| # | Écart | Choix par défaut |
|---|---|---|
| E1 | Critère 1 : les valeurs de niveau 2 des bonus (`<20\|30>` dans `kits_textes.py`) **n'existent pas** dans le moteur ; l'arbre n'a qu'un niveau par bonus | Variantes en données à nous (§3.4). Pour 4 bonus portés par un effet (Rythme, Vengeance, Concentration de soin, Frénésie meurtrière), faisabilité à prouver ; en cas d'échec, la fiche n'annonce pas d'amélioration pour ce bonus et c'est écrit dans « reste » |
| E2 | Critère 1 : la maquette a des chiffres faux (voleur : puissance 5 et 5,7, pas 5,4 et 6,8) et des textes inexacts (liste §4.4) | L'écran lit le moteur, donc il différera de l'image validée. Les textes sont corrigés pour dire ce que fait le sort |
| E3 | Critère 3 : la fiche dit « Reprendre mon équipement », la maquette validée dit « Retirer le kit » (« Retirer » en étroit) | Libellé de la maquette ; la fonction est la même |
| E4 | Critère 2 : « tout est verrouillé sauf la classe du joueur ». Le code donne un kit de base gratuit ; un joueur sans classe, sans ville et sans équipement n'aurait rien pour se battre | Le kit de base reste, invisible dans l'écran : c'est ce que porte « Mon équipement » quand le joueur n'a ni arme ni armure (§5.3) |
| E5 | Tableau de bord (31/12, proposition) : « on garde son équipement par défaut ». Le code donne le kit de base à l'entrée | À l'entrée : le dernier build équipé s'il est encore débloqué, sinon « Mon équipement » (état de départ de la maquette : aucun kit porté) |
| E6 | Critère 3 : mettre les vraies affaires en jeu crée soit une duplication, soit une perte | « Mon équipement » est une **copie** prêtée (armure, armes, accessoires) ; la sauvegarde reste la seule vérité (§5) |
| E7 | La fenêtre de 15 s et le délai de 30 s du guichet empêchent de lire une fiche et d'essayer des builds | Supprimés : on **équipe** librement tant qu'on est dans sa salle, près du guichetier. Changer retire les effets et invocations du build quitté (§3.6), sinon on sortirait avec les boucliers de trois builds |
| E8 | « Quitter l'arène » n'existe que dans l'ancien menu ; la maquette ne le montre pas | Bouton discret sous le personnage, au premier niveau de l'écran seulement (§6.2) |
| E9 | Critère 4 : préavis de 10 s, alors que « durée des événements » est hors périmètre (A3) | Seul le préavis change (5 → 10 s, Feu 8 → 10, Ténèbres 3 → 10). Le cycle s'allonge d'autant. Durées actives intouchées |
| E10 | Critère 4 : la maquette ne dessine que la Forge et l'éruption. Manquent 6 objectifs, 7 événements, relique, flamme, porte, deux collines, 12 icônes, 7 consignes | Règles, textes et icônes proposés §8 ; rien de tout cela n'a été vu par Duncan |
| E11 | Critère 4 : « Un coffre tombe » est faux dans Piège, Abysses et Ténèbres (il sort du sol) ; le délai réel est 11 ou 19 s, pas 6 | « Un coffre arrive » dans ces trois arènes ; le minuteur du repère lit l'heure réelle |
| E12 | Critère 7 : la fiche ne nomme que `place()`. `start()` fige aussi (chargement synchrone de 64 à 100 chunks). Les GameTests ne posent pas d'arène (`autoImport=false`) | Mesurer les deux, étaler les deux ; preuve sur serveur dédié, pas en GameTest (§10) |
| E13 | Critère 3 : « Reprendre mon équipement » marche **à tout moment**, mais la maquette ne montre ce bouton que dans l'écran du guichetier, qui ne s'ouvre que dans la salle de départ | La fiche l'emporte : `RETIRER` est accepté partout dans l'arène, vivant, combat compris. Hors de la salle, un bouton « Reprendre mon équipement » dans l'inventaire (§5.5, §6.5). Ce bouton n'est dans aucune maquette : question à Duncan. Équiper un build reste au guichetier |

Autres limites dites d'avance :
- Critère 3, « redémarrage du serveur, GameTests à l'appui » : un GameTest ne redémarre pas un serveur. Le GameTest rejoue la réconciliation (modèle existant d'`ArenaSessionTests`) ; le vrai arrêt brutal se joue avec `tools/partie_finale.sh serveur-kill`.
- Critère 1 : 15 bonus dépendent de la roulade et la mêlée dépend de Better Combat, absent des GameTests. Ces essais passent par un vrai client.
- Critère 9 : la fiche demande de refusionner `origin/main` et la branche du lot 1 avant la vérification finale. Les agents du chantier n'ont pas le droit de fusionner : c'est un geste de la session qui pilote (§12).
- Critère 8 : `fps_banc.sh` refuse de partir si un autre Minecraft tourne. Si Duncan joue, la mesure attend.

## 1. Vue d'ensemble

```
Serveur                                              Client
ArenaBuilds (données, 16 builds)  ──┐
ArenaBuildsData (SavedData joueur)  ├─ ArenaBuildsPayload ──▶ EcranBuilds (3 niveaux, Mannequin)
ArenaBuildFiches (chiffres moteur) ─┘        ◀── ArenaBuildActionPayload (débloquer, améliorer, équiper, retirer)
                                     ArenaBuildStatePayload ──▶ l'état seul, après chaque action
ArenaLoadout (règles du guichet) ──▶ ArenaBuildLoan (objets marqués, sorts, bonus, arbre isolé)
                                     ArenaOwnGear (copie de l'équipement du joueur)

ArenaMatchInfo (prochain événement, coffre, gains) ─ extra d'ArenaGimmickPayload ─▶ MatchHud (panneau, horloge, annonce unique, repères)
ArenaImporter (pose étalée)
```

Trois principes tiennent tout le chantier :
1. **L'inventaire d'arène est jetable.** La sortie détruit déjà tout ce que porte le joueur (`ArenaSessions.stripArenaGear`) et rend la sauvegarde. On ne touche pas à ce contrat : tout ce qui est prêté, copie de l'équipement personnel comprise, est de l'équipement d'arène.
2. **Sous un build, rien ne vient du joueur.** Tenue prêtée, arbre isolé, accessoires en sauvegarde. Les chiffres d'un build sont donc les mêmes pour tous : le serveur les calcule une fois et les envoie.
3. **Les ajouts au réseau passent par `extra`** (`CompoundTag` d'`ArenaGimmickPayload`) et par des paquets neufs. Aucun record existant ne change de forme.

## 2. Fondations (tâche T0, seule à écrire les fichiers partagés)

Règle de T0 : **à la fin, tout compile et l'ancien système de kits marche encore.** On ajoute, on fait migrer les lecteurs, on ne retire que ce qui n'a plus aucun lecteur. Le reste part avec son dernier lecteur (T2, T8, T11).

| Ajout | Fichiers |
|---|---|
| Réglages : `arena.buildUnlockPrice` 50, `arena.buildUpgradePrice` 100 ; `arena.eventNoticeSeconds` 10 (**nouvelle clé** : `eventWarningSeconds` vaut déjà 5 dans les `interregne-server.toml` écrits, un simple changement de défaut n'y changerait rien) ; `arena.placeBudgetMs` 8 | `J/Config.java`, `mod/env/config/` si la clé y figure |
| `eventWarningSeconds` retiré **avec ses sept lecteurs, migrés par T0** : `AbyssesGimmick:255`, `ArenaFrenzy:50`, `CroissantGimmick:166`, `FeuGimmick:353`, `JungleGimmick:200`, `PiegeGimmick:237`, `PortesGimmick:331`. Les GameTests qui comptaient 5 s sont corrigés dans le même geste | `J/arena/gimmick/`, tests concernés |
| `kitSwapCooldownSeconds` **reste** : son lecteur est `ArenaLoadout`, réécrit par T2. La clé part en T8 | |
| Paquets neufs : `ArenaBuildsPayload` (fiches et état, à l'ouverture), `ArenaBuildStatePayload` (état seul), `ArenaBuildActionPayload` (joueur → serveur). Les anciens `ArenaKitsPayload` et `ArenaKitChoicePayload` restent jusqu'à T8. `leaveLocked` passe dans `ArenaLeavePayload` (lecteurs : `ArenaSessions:630`, `ArenaKitScreen:103, 235`) | `J/network/`, `J/arena/ArenaNetwork.java`, `ArenaSessions.java`, `ArenaKitScreen.java` |
| Petites coupes dans des fichiers que personne d'autre ne touche ensuite, ou qui iraient à deux tâches : appel de `refundKits` (`ArenaRuntime:554-558`), textes de remboursement (`AdminActions:205`, `AdminServeurPage:126`), branche `recharge()` d'`ArenaFrenzy:107` (toujours vraie), branche RESPAWN de `ClientArena:200-203`, `KitShots` et sa ligne dans `ArenaShots:85` | les fichiers cités |
| Annonce « L'arène change à minuit » : nouvelle sorte `MINUIT` d'`ArenaEventPayload`, **ajoutée à la fin**, envoyée par `ArenaRuntime.warnBeforeMidnight` à la place du titre vanilla (le message du chat reste). Elle part pendant un match : elle doit passer par l'annonce unique | `J/network/ArenaEventPayload.java`, `ArenaRuntime.java` |
| Contrat des clés `extra` (§8.1), écrit en constantes | nouveau `J/arena/match/MatchKeys.java` |
| Format et lecture des builds : record `ArenaBuild`, registre `ArenaBuilds` (rechargeable comme `ArenaKits`) | nouveaux `J/arena/build/ArenaBuild.java`, `ArenaBuilds.java`, `R/data/interregne/arene_build/*.json` (16) |
| `ArenaBuildItems.tenue(build, niveau)` : les piles marquées, avec le conteneur de sorts de l'arme (§3.1). Une seule fabrique pour le prêt (T1), les fiches (T3) et le personnage (T4) | `J/arena/build/ArenaBuildItems.java` |
| `ArenaBuildLoan` qui sait déjà poser et retirer les **objets** ; bonus, arbre et effets viennent en T1. Signatures et corps vides pour `ArenaOwnGear`, `ArenaBuildsData`, `ArenaBuildFiches`, `ArenaBuildParts`, `ArenaMatchInfo`, et côté client `BuildClientParts`, `MatchClientParts`, inscrits une fois pour toutes | `J/arena/build/`, `J/arena/match/`, `J/arena/ArenaRegistries.java`, `J/client/arena/parts/ArenaClientParts.java` |
| Clés de langue (fr, en) de l'écran des builds, des refus, du panneau, des consignes et des annonces. Les textes des 16 builds, 55 sorts et 45 bonus sont à T3 | `R/assets/interregne/lang/fr_fr.json`, `en_us.json` |
| Sons nouveaux (tic du préavis) sur des sons existants | `R/assets/interregne/sounds.json`, `J/arena/ArenaSounds.java` (+ `ArenaSoundsSubtitleTest`, `ArenaSoundsReplacedTest`) |
| Mods des GameTests : lignes `gametest combat-roll`, `gametest critical-strike`, `gametest sophisticated-core`, `gametest sophisticated-backpacks`, puis `syncEnv`. Si l'un d'eux empêche le serveur de GameTests de démarrer, le retirer et le dire : l'essai passe alors sur un vrai client | `mod/env/mods.txt` |
| Classes de captures vides inscrites : `BuildShots`, `MatchShots` ; `ArenaShots.reset()` remet à zéro les nouvelles parties | `J/client/dev/arena/` |

Commandes de mise au point : chaque tâche inscrit les siennes depuis ses propres fichiers par `ArenaCommands.addDev` (modèle `ArenaKitParts`), personne ne touche `ArenaTestCommands` : `/arene dev build <id> [1|2]` (T1), `/arene dev builds debloquer|oublier` (T2), `/arene dev match <état>` (T5).

**Fichiers de langue : un seul propriétaire à la fois.** T0, puis T3, puis T9, puis T11. T4, T5, T6, T8 et T10 n'y écrivent jamais : une correction voulue s'écrit dans `.claude/oneshot/arenes-combat/textes-a-corriger.md` (clé, texte actuel, texte proposé, raison) et T11 l'applique.

### Format d'un build (`R/data/interregne/arene_build/feu_meteore.json`)
```json
{ "classe": "feu", "rang": 0,
  "sorts": ["wizards:fire_blast", "wizards:fire_slash", "wizards:fire_meteor", "wizards:fire_hydra"],
  "ameliorations": { "wizards:fire_slash": ["skill_tree_rpgs:fire_tier_2_spell_2_modifier_2"] },
  "bonus": ["skill_tree_rpgs:fire_tier_1_passive_2", "skill_tree_rpgs:fire_tier_1_passive_1"],
  "bonus_niveau_2": { "skill_tree_rpgs:fire_tier_1_passive_2": "interregne:arene/fire_tier_1_passive_2_n2" },
  "bonus_ajoute": "skill_tree_rpgs:fire_tier_2_passive_2" }
```
- Identifiant du build : `<classe>_<nom>` (`feu_meteore`). Nom, étiquettes, « Fort », « Faible » : clés de langue `interregne.arena.build.<id>.*`.
- Tenue : `ClasseRpg.tenues.get(1)` au niveau 1 (diamant), `get(2)` au niveau 2 (netherite). Rien n'est recopié dans le JSON. Flèches : `ClasseRpg.fleches`.
- Liste des sorts, modificateurs et bonus : `kits_textes.py` (`BL`) et le tableau §4 d'`exploration-kits.md`. Poudre de choc prend **deux** modificateurs. Les nœuds `_root` et les modificateurs de sort d'arme ne sont jamais prêtés.
- Un test JUnit (`ArenaBuildsTest`) vérifie : 16 builds, 2 par classe, 4 sorts (3 pour l'archer), 2 bonus + 1, tous les identifiants présents dans les jars (même méthode que `theRpgKitsCarryTheirClassSpells`).

## 3. Prêter un build (T1) : `J/arena/build/ArenaBuildLoan.java`

API : `apply(ServerPlayer, ArenaBuild, int niveau)`, `clear(ServerPlayer)`, `reapply(ServerPlayer)` (réapparition, reconnexion), `worn(ServerPlayer)`. Tout est idempotent : le crochet de sortie peut passer deux fois.

### 3.1 Objets
- Armure, arme(s), flèches : piles neuves, incassables, **marquées** par un `CUSTOM_DATA` `{interregne_arene_pret: "<build>"}`. Le retrait se fait par la marque, plus par type d'objet : c'est la fin du piège de `ArenaLoadout.swap`, qui emportait un objet ramassé du même type.
- Les **sorts actifs** vont dans le composant `spell_container` de l'arme prêtée, dans l'ordre de la maquette : `PlacesArme` ne lit que l'arme tenue, un sort prêté ailleurs n'apparaît pas dans la barre. Le voleur reçoit deux dagues, les deux avec le conteneur.
- **Ce conteneur a toujours un `pool` non vide et un `max_spell_count` égal au nombre de sorts du build** (sort propre compris). Avec un pool vide, `PlacesArme` range tous les sorts parmi les sorts propres, et `BarreSorts` n'en montre qu'un : c'est le cas de l'arc, dont le conteneur par défaut n'a pas de pool. Le pool est celui du livre de la classe (`archers:spell_book/archer` dans l'ancien kit). Le type d'accès par défaut de l'arme est gardé.
- Contrôle : pour les 32 variantes, `PlacesArme.de(arme prêtée)` donne un sort propre au plus (aucun pour l'archer), tous les autres liés, aucun sort absent. En GameTest : les composants par défaut des armes n'existent qu'avec les mods chargés.
- Grappin, paravoile, trident ajoutés par arène : inchangés (`ArenaEquipment`), leurs emplacements sont réservés avant de poser le build.

### 3.2 Bonus et modificateurs
Une entrée dans `((SpellContainerSource.Owner) player).serverSideSpellContainers()` : clé `interregne:arene_build`, accès NONE, `spell_ids` = bonus + modificateurs du niveau, puis `SpellContainerSource.setDirtyServerSide(player)`. En mémoire seulement : un plantage ne laisse rien. À reposer quand le `ServerPlayer` est recréé (reconnexion). La mort d'arène ne recrée pas le joueur, mais `reapply` est appelé à chaque réapparition, sans risque.

### 3.3 Isoler l'arbre du joueur
Sous un build, trois sortes de récompenses de l'arbre sont retirées : conteneurs de sorts étrangers (clés autres que la nôtre), modificateurs d'attribut `puffish_skills:*`, attributs conditionnels. Pour ces derniers il faut **deux** gestes : vider la liste (`removeConditionalModifier`) **et** ôter les modificateurs `skill_tree_rpgs:*` déjà posés sur les attributs, que la méthode laisse en place et que plus rien n'enlèverait. Puffish les repose à chaque point dépensé, niveau gagné ou remise à zéro.

**Choix : pas de mixin.** `ArenaBuildLoan.tick` repasse à chaque tick serveur sur les joueurs sous build et retire ce qui est revenu. Les identifiants étant aléatoires, il faut lire les modificateurs des attributs du joueur par espace de noms (les attributs qu'il possède, pas tout le registre). T1 mesure ce parcours pour 20 joueurs ; au-dessus de 0,1 ms par tick, il ne se fait plus que si la table de sorts, la liste conditionnelle ou les points de l'arbre ont changé. Un mixin sur `SkillsMod.updateRewards` serait plus net, mais c'est un internal tiers : `CLAUDE.md` demande l'accord de Duncan avant. On n'y recourt que si le GameTest « point dépensé pendant un match » montre une fuite que le balayage ne ferme pas, et alors c'est une question, pas un contournement.

Retour à la normale (sortie, ou passage à « Mon équipement ») : `SkillsAPI.updateRewards(player, …)` pour les trois récompenses. Jamais `Skill.unlock` ni `resetSkills`, qui écrivent dans l'arbre enregistré.

### 3.4 Niveau 2
- Tenue netherite, un modificateur par sort (tableau de l'exploration), 3e bonus.
- Bonus plus forts : fichiers de sort à nous, `R/data/interregne/spell/arene/<bonus>_n2.json`, copies du bonus avec chance, durée ou nombre modifiés. Au niveau 2 on prête **la copie à la place de l'original**, jamais les deux (recharges internes séparées).
- Quatre valeurs sont portées par un effet (Rythme 5 → 8 %, Vengeance 5 → 8 %, Concentration de soin 5 → 8 %, Frénésie meurtrière 10 → 15 %). Il faut un effet à nous (`interregne:arene_<nom>_n2`, enregistré en Java, modificateur d'attribut à la valeur voulue) et une copie de tout bonus qui donne cet effet (Élan donne une charge de Rythme : il lui faut sa copie au niveau 2 de Précision). À prouver un par un ; voir E1.
- Rien n'est rééquilibré : les valeurs de niveau 2 sont celles de la maquette validée.

### 3.5 Bonus qui dépendent de la mort
L'arène annule la vraie mort. *Frénésie meurtrière* exige une cible à 0 % de vie après le coup : à prouver en premier. Si elle ne part pas, la déclencher depuis `ArenaKillCredit` (même effet, même durée, lus dans le sort). *Tromper la mort* et *Défenseur ardent* agissent avant les dégâts : attendus bons, à prouver.

### 3.6 Changer de build ne laisse rien du précédent
Sans délai entre deux changements, un joueur à l'abri pourrait lancer bouclier, bannière et loup avec un build, en prendre un autre, recommencer, puis sortir avec tout. `ArenaBuildLoan.clear`, appelé à tout changement et à tout retrait :
- **Effets** : ceux que peuvent donner **tous les sorts du registre**, pas seulement ceux des 16 builds : sous « Mon équipement » le joueur lance ses propres sorts, qui resteraient sur lui en prenant un build. La liste se calcule dans les données des sorts (identifiants d'effet des impacts), elle n'est pas écrite à la main. Un effet donné en ce moment par l'arène (bonus, prime, objectif) est gardé.
- **Charges, incantation en cours** : annulées.
- **Invocations et pièges posés** dont il est le propriétaire, dans l'arène : loup, élémentaire, hydre, bannière, puits de lumière, barrière, piège à ours, murs. T1 établit la liste des classes d'entités.
- Les recharges des sorts ne sont **pas** remises à zéro. La vie n'est pas rendue.
GameTest : bouclier, bannière et loup lancés, changement de build, plus rien ; un bonus d'arène en cours est toujours là.

### 3.7 Fichiers
Nouveaux : `J/arena/build/ArenaBuildLoan.java`, `ArenaBuildParts.java` (écouteurs : tick, connexion), `ArenaBuildEffects.java` (effets n2), `R/data/interregne/spell/arene/*.json`. Touché : `J/arena/ArenaKillCredit.java`, seulement si §3.5 l'exige. `ArenaSessions` et `ArenaDeath` ne changent pas : la sortie passe par `ArenaSessions.addExitHook`, la réapparition appelle déjà `ArenaLoadout.give` (`ArenaDeath:277`), la reconnexion passe par l'écouteur d'`ArenaBuildParts`.

## 4. Les fiches chiffrées (T3) : `J/arena/build/ArenaBuildFiches.java`

### 4.1 Règle
Un texte de fiche est une clé de langue avec des **jetons**, jamais un nombre en dur. Exemple : `"{n:launch_count} météores tombent sur la cible. Chacun : {d:0} dégâts au centre, moins au bord. Rayon de {n:area.radius} blocs."`

| Jeton | Lu où |
|---|---|
| `{d:i}`, `{h:i}` | dégâts ou soin de l'impact `i` : `SpellEstimation.estimate` sur un joueur habillé du build, multiplié par `power_modifier.power_multiplier` des modificateurs prêtés (`SpellModifiers.of`) |
| `{n:chemin}` | valeur brute du sort, par chemin dans sa définition (le sort résolu est sérialisé par son codec, le chemin y est cherché) ; suffixes de format `%`, `s`, `blocs` |
| `{e:effet:attribut}`, `{max:effet}` | montant du modificateur d'attribut d'un effet, nombre de charges |
| Recharge, portée, incantation (bandeau de la fiche) | `SpellParameters.getCooldownDuration`, `getRange` / `getMaxRange`, `getCastDuration`. La recharge interne d'un bonus (`cost.cooldown`) est affichée : 10 à 60 s selon le bonus, elle change beaucoup sa valeur |
| `[mot]` | contrôle, en bleu (gel, étourdissement…), comme la maquette |

L'encadré « Amélioration » n'a **aucun texte de chiffres écrit** : le serveur calcule chaque jeton aux niveaux 1 et 2, le client affiche une ligne « libellé, valeur 1 → valeur 2 » pour chaque jeton qui diffère, plus la phrase du modificateur (clé `…amelioration`). Un bonus dont le niveau 2 n'a pas pu être créé n'affiche donc rien de faux.

### 4.2 Calcul
Les chiffres ne dépendent pas du joueur (principe 2). `ArenaBuildFiches` les calcule pour les 32 variantes au premier besoin et à chaque rechargement des données, sur un faux joueur serveur (`FakePlayerFactory`) habillé de la tenue prêtée, modificateurs d'objets appliqués à la main (un faux joueur ne tique pas), conteneur de build posé. Résultat gardé en mémoire et envoyé dans `ArenaBuildsPayload` : par build, par entrée, la liste des valeurs de jetons aux deux niveaux. Le client garde les textes, le serveur les nombres.

**Risque** : bonus de panoplie et Critical Strike (la tenue du voleur y troque ses dégâts contre de la chance de critique) mal reproduits sur un faux joueur. Garde-fou : GameTest `fichesMatchAWornBuild` (écrit en T9, quand le prêt et les fiches existent), qui habille un joueur de test par `ArenaBuildLoan.apply` et compare chaque jeton de dégâts à `SpellEstimation` sur ce joueur, pour les 32 variantes. S'il échoue, repli : calculer sur le joueur de test lui-même au démarrage du serveur de jeu n'est pas possible, donc on corrige l'habillage du faux joueur jusqu'à l'égalité ; pas de valeur recopiée en secours.

### 4.3 Preuve « jamais recopié »
Test JUnit `FichesSansChiffreTest` : lit toutes les clés `interregne.arena.build.*` de `fr_fr.json` et échoue sur tout chiffre hors d'un jeton. Liste d'exceptions dans le test, courte et justifiée, pour les seules valeurs qui n'existent que dans le code Java d'un mod tiers (à établir par T3 ; chaque exception est contrôlée par l'essai en jeu et citée dans le rapport).

### 4.4 Textes à corriger par rapport à la maquette
Tous viennent de la lecture des données (exploration §4 à §6) : Projectiles arcaniques (le projectile en plus part un tir sur trois), Évocation (l'effet dure 2 s de plus, pas la canalisation), Rayon arcanique (donne aussi du saut), Tir puissant niveau 2 (4 flèches), Lévitation (4 charges, jusqu'à 80 %), Pénitence (3 charges), Dernier rempart (rend aussi de la vie, 5 charges), Bannière (vitesse de tir aussi), Défenseur ardent (coup mortel, soin), Nova et Pics (« subit plus de dégâts de givre » = critique assuré ; un coup direct dégèle), Conviction chez le Justicier (ne recharge que Frappes bénies, il n'a pas Soin rapide). Style : direct, factuel, ce que fait le sort (demande A2). Chaque texte passe les deux questions de `mod/docs/ui-textes.md` ; la description de ce qu'on va débloquer ou équiper se garde.

## 5. Règles du guichet, déblocage, « Mon équipement » (T2)

### 5.1 `J/arena/ArenaLoadout.java`, réécrit
- **Ce que porte le joueur** : un build à un niveau, ou « Mon équipement ». `give` (entrée, réapparition) et `swap` passent par `ArenaBuildLoan` / `ArenaOwnGear`.
- **Ouvrir** : clic droit sur le guichetier, règle `counterRule` actuelle (joueur apparu dans sa salle et encore dedans), distance 4.
- **Agir** (`onAction`) : chaque action revérifie côté serveur. `DEBLOQUER`, `AMELIORER`, `EQUIPER` : en jeu, vivant, dans sa salle, à moins de `COUNTER_KEEP` du guichetier. `RETIRER` : en jeu et vivant, **n'importe où dans l'arène** (E13). Plus de fenêtre de 15 s, plus de délai de 30 s (E7).
- **Cadence** : une action à moins de 10 ticks de la précédente du même joueur est ignorée, et le serveur renvoie l'état. Un double clic ou un client modifié ne fait pas payer les autres.
- **Actions** : `DEBLOQUER(build)`, `AMELIORER(build)`, `EQUIPER(build)`, `RETIRER`. Les fiches (32 variantes) ne partent qu'à l'ouverture, dans `ArenaBuildsPayload` ; après chaque action le serveur renvoie l'état seul (`ArenaBuildStatePayload` : niveaux, build porté, Influence, raison du refus). L'écran ne devine rien.
- Règles : débloquer exige « pas déjà débloqué » ; améliorer exige niveau 1 ; équiper exige débloqué. Débloquer n'équipe pas (maquette : deux gestes). La possession est revérifiée dans le même appel que le paiement : deux clics rapides ne paient qu'une fois.
- **Supprimé** : `Session.owned`, `paid`, `refundKits` (rembourser un achat définitif donnerait build et Influence), `forget` pour la possession, tout le contexte RESPAWN (`chooseAtRespawn`, `tick`, `deadSince`), l'écouteur `ArenaKitParts:55`. `ArenaKitParts.onChoice` ne fait plus rien jusqu'à T8, qui le retire avec le paquet.
- **`dropUnpaid` n'est pas supprimé mais remplacé** : `give` (entrée **et** chaque réapparition) revérifie que le build est possédé, à ce niveau. Possédé au niveau 1 seulement : rendu au niveau 1. Pas possédé : « Mon équipement ».
- `/arene freekit` : garde son sens de soirée d'essai. Tant qu'il est actif, tout build s'équipe aux deux niveaux sans rien enregistrer : ni `niveaux`, ni `porte` pour un build non possédé. À l'arrêt de la soirée, le contrôle de `give` ramène chacun à ce qu'il possède à sa prochaine apparition (le test d'`ArenaKitTests:206-219` est gardé, adapté).

### 5.2 Possession : `J/arena/build/ArenaBuildsData.java` (`SavedData` `interregne_arenes_builds`, modèle `ClassesData`)
Par joueur : `niveaux` (build → 1 ou 2, achats seulement) et `porte` (dernier build équipé, vide = Mon équipement).
- Les deux builds de la classe du joueur (`ClassesData.Entree.classe()`) sont au niveau 1 **par calcul**, jamais écrits. Sans classe choisie : tout est verrouillé.
- Si le joueur change de classe, les builds de l'ancienne ne sont gardés que s'il les avait achetés ou améliorés (un niveau 2 enregistré vaut déblocage).
- `setDirty` à chaque achat ; l'achat et `Influence.trySpend` se font dans le même tick, avant la réponse.

### 5.3 Paiement (règle actuelle, gardée et dite dans le rapport)
`ArenaCamps.colonyOf(player)` (ville lue à l'entrée) puis `Influence.trySpend`, tout ou rien, journalisé. **Tout membre de la ville peut dépenser, sans contrôle de rôle.** Le déblocage appartient au joueur, pas à la ville. Sans ville : refus, avec la raison affichée. Admin invisible : gratuit, rien d'enregistré.

### 5.4 « Mon équipement » : `J/arena/build/ArenaOwnGear.java`
- La sauvegarde d'entrée (`ArenaStash`) n'est **jamais** ouverte en écriture par ce chantier. `ArenaOwnGear` la lit **une fois** (à l'entrée, ou au premier besoin après une reconnexion), garde en mémoire la liste des piles à prêter, l'oublie à la sortie, et pose des **copies marquées** (`interregne_arene_pret: "perso"`), incassables. Plus de lecture du disque à chaque réapparition.
- Sauvegarde illisible : kit de base, ligne au journal, message au joueur. Jamais d'exception pendant une réapparition.
- **Liste blanche, emplacement par emplacement.** Ce qui n'est pas dans ce tableau n'est pas copié.

| Emplacement | Ce qui est copié |
|---|---|
| Tête, torse, jambes, pieds | une pièce d'armure (`ArmorItem`) |
| Barre rapide | un objet non empilable qui s'use (armes, arcs, boucliers, outils) |
| Main gauche | **le même filtre que la barre rapide** : ni totem ni pommes dorées, qui reviendraient neufs à chaque réapparition |
| Curios et Accessories | seulement les emplacements de bijoux, de grimoire, de parchemin et de relique (T2 relève les noms réels) ; jamais `back`, jamais un emplacement inconnu |

- **Refusé partout, même dans un emplacement permis** : tout objet qui contient ou désigne un stockage. Test commun : mods `sophisticatedbackpacks` et `sophisticatedcore`, composants `CONTAINER` et `BUNDLE_CONTENTS` non vides, tout objet qui expose un inventaire (`Capabilities.ItemHandler.ITEM`), et le totem. Un sac Sophisticated garde son contenu dans les données du monde, sous l'identifiant porté par la pile : sa copie ouvrirait le **vrai** sac, et ce qu'on en sortirait serait détruit à la sortie. `Appraisal.isBackpack` et `hasContents` sont privés : les rendre visibles plutôt que les recopier.
- Arcs : pas de flèches à copier, l'arène les donne déjà sans compter (`ArenaInfiniteArrows`) ; à vérifier avec un arc personnel.
- Sous « Mon équipement », l'arbre et les sorts du joueur sont actifs (`ArenaBuildLoan.clear` rétablit les récompenses).
- Rien à copier (ni arme ni armure) : le kit de base actuel (`arene_kit/base.json`) est donné à la place (E4). `ArenaKit` et `ArenaKits` ne gardent que lui ; les six autres fichiers `arene_kit/*.json` partent.
- **Armure sans arme** : l'armure est copiée, et l'épée et l'arc du kit de base viennent en plus. Une armure seule laissait le joueur sans rien pour se battre. Les outils et les armes en bois ou en pierre ne comptent pas comme des armes.
- Mort : comme un build, la copie revient à la réapparition. Usure et consommation : sans effet sur les vraies affaires.

**Pourquoi rien ne se perd ni ne se double** : hors de l'arène, seule la sauvegarde rend des objets, et elle n'a pas bougé. Dans l'arène, tout est détruit à la sortie de celui qui le porte. Cela ne vaut que pour des piles qui **portent** leur contenu, d'où la liste blanche ci-dessus. Restent trois fuites possibles, à fermer et à tester :
1. un objet marqué posé dans un conteneur de l'arène (coffre de l'Ender surtout) : contrôle des 7 structures (script sur les `.nbt`) et refus d'ouvrir un conteneur de bloc en arène s'il en existe ;
2. un objet marqué jeté au sol : il reste dans la dimension d'arène, la pose suivante retire les entités ; un joueur qui le ramasse le perd à sa sortie ;
3. un objet marqué trouvé sur un joueur hors arène (cas qu'on n'a pas prévu) : garde de dernier recours à la connexion et à la sortie, qui le détruit et l'écrit au journal. Un GameTest échoue si cette garde trouve quoi que ce soit dans les scénarios normaux.

### 5.5 « Reprendre » à tout moment (E13)
- Hors de la salle, le retrait est à sens unique : reprendre un build demande le guichetier, donc une réapparition. C'est ce qui évite d'en faire un changement de tenue en plein combat.
- Il ne rend ni vie ni recharge, et retire les effets du build (§3.6). `porte` devient « Mon équipement » : la réapparition suivante le garde.
- Mort : le bouton n'existe pas (l'inventaire est fermé) ; on reprend dès l'apparition.
- Aucune condition de combat : la fiche dit « à tout moment ». Duncan peut en vouloir une : question.

### 5.6 GameTests (`J/dev/gametest/ArenaBuildTests.java`, `ArenaOwnGearTests.java` ; `ArenaKitTests` et les cinq tests RESPAWN réécrits ou retirés)
- Verrous : build d'une autre classe refusé sans paiement ; les deux builds de sa classe équipables ; sans classe, rien.
- Paiement : débité une fois ; double action dans le même tick ; Influence insuffisante, solde intact ; niveau 2 sans niveau 1 refusé ; sans ville refusé ; acquis relu après `ArenaBuildsData.load` (équivalent du redémarrage).
- Prêt : sorts dans l'arme, bonus et modificateurs dans l'entrée serveur, niveau 2 = copies ; retrait complet à la sortie ; rien après reconnexion hors arène.
- Arbre : attributs et conteneurs identiques avant l'entrée et après la sortie ; point dépensé pendant le match, toujours isolé au tick suivant, rendu à la sortie.
- Inventaire, pour un build **et** pour « Mon équipement », avec un inventaire de départ garni (armure enchantée, accessoire, consommables, conteneur) : entrée, mort, changement de build, retrait, sortie, déconnexion en match, entrée interrompue, réconciliation après arrêt. Comparaison des **données complètes** du joueur avant et après (NBT d'inventaire, accessoires, Curios), pas de la liste `inv`.
- **Sac à dos** Sophisticated rempli, porté au dos puis au torse, puis dans la barre : pas copié ; contenu lu dans les données du monde avant l'entrée et après la sortie, identique.
- Main gauche : totem, puis pile de pommes dorées : rien de copié, rien après deux réapparitions. Bouclier : copié.
- `RETIRER` loin de la salle, et juste après un coup reçu : accepté. `EQUIPER` au même endroit : refusé.
- Fin de `/arene freekit` : build non possédé et niveau 2 non payé perdus à la réapparition ; `porte` jamais écrit.
- Vingt actions dans le même tick : une seule traitée, un seul débit.
- Sauvegarde illisible à la réapparition : kit de base, aucune exception.
- Objet marqué jeté puis ramassé par un autre, qui sort : rien ne survit hors arène.

## 6. L'écran des builds (T4) : `J/client/arena/builds/EcranBuilds.java`

Remplace `J/client/arena/ArenaKitScreen.java`. T4 écrit le nouvel écran à côté de l'ancien ; **T8 supprime l'ancien** une fois T2 et T4 finis, avec ses lecteurs (`GuichetGuide:93`, `PlayDriver:229`, `KitClientParts`, paquets).

### 6.1 Structure (reprise de `kits.modele.html`, mêmes mesures en pixels d'interface)
- Fenêtre `min(largeur − 12, 560) × min(hauteur − 12, 286)`, centrée, bandeau de titre de 18 : retour « ‹ », titre, Influence de la ville (icône + nombre), « ✕ ».
- Colonne du personnage à gauche (29 % de la largeur, bornée 104 à 150 ; 70 au niveau fiche si la fenêtre fait moins de 340), le reste à droite.
- Trois niveaux, un seul écran, un état `niveau` :
  1. **Classes** (« Choisis ta classe ») : grille 4 × 2, un personnage par classe dans sa tenue ; classe sans build débloqué : grisée, cadenas au centre, cliquable.
  2. **Builds** (titre : nom de la classe) : deux cartes. En-tête coloré, nom et étoiles de niveau, étiquettes, « Fort : », « Faible : », liste des sorts (icône + nom, icônes seules si la carte est étroite). Verrouillée : terne, cadenas dans l'en-tête, bouton « Débloquer » avec le prix dedans en bas de carte.
  3. **Fiche** (« Classe · Build ») : liste « Sorts » puis « Bonus » (le 3e bonus grisé avant le niveau 2), panneau de l'entrée choisie (icône, nom, recharge, portée, incantation, texte, encadré « Amélioration » violet, doré « Amélioré » une fois acquis). En bas à droite : « Débloquer » seul si verrouillé ; sinon « Améliorer » (tant que niveau 1) et « Équiper » (devient la plaque verte « Équipé »). Fiche verrouillée : tout l'écran terne, cadenas sur le personnage.
- Équiper et améliorer n'existent que dans la fiche. Débloquer existe sur la carte et dans la fiche.
- Prix dans le bouton ; pas assez d'Influence : bouton gris et « 32/50 » en rouge (règle maison et maquette). Sans ville : bouton gris, raison dessous.
- Annonces « DÉBLOQUÉ » et « NIVEAU 2 » (gerbe, 1,6 s) à la réponse du serveur, pas au clic.

### 6.2 Le personnage
- `J/client/rpg/classes/Mannequin.java` gagne `habiller(List<ItemStack> armure, ItemStack main, ItemStack gauche)` ; la méthode par préfixes reste pour l'écran des classes.
- Il montre : le build survolé ou ouvert, sinon ce que le joueur porte. « Mon équipement » = les vraies piles du joueur, envoyées par le serveur (armure, mains) quand il porte un build, lues sur le joueur local sinon. Survol d'« Améliorer » : aperçu de la tenue de niveau 2.
- Sous le personnage : libellé (« Mon équipement », « Feu météore », « Niveau 1 » + étoiles, « Verrouillé »). Quand un build est porté : bouton « Retirer le kit » (E3), à tous les niveaux. Au niveau Classes seulement : « Quitter l'arène » en dessous, bouton secondaire, désactivé par `leaveLocked` comme aujourd'hui (E8).
- Le personnage est animé (pose, léger suivi de la souris) : c'est le poste de coût du critère 8 pour cet écran. Huit personnages au niveau Classes : mesurer, et figer ceux qui ne sont pas survolés si la mesure le demande.

### 6.3 Contraintes
- Tous les boutons passent par les peintres de `J/client/ui/Ui.java` (ils appellent `PlayDriver.seen`) : sinon l'écran n'est pas pilotable.
- Textes longs : retour à la ligne par mots, jamais de troncature ; liste en icônes seules quand la largeur manque ; nom sur deux lignes (« Tranche et découpe »). À 854×480 échelle 2 et 1920×1080 échelle 4 (480×270), tout doit tenir : c'est le cas serré de la maquette.
- `openDemo` : données de démonstration tirées d'`ArenaBuilds`, plus aucun `spell_book`.

### 6.4 Captures (`J/client/dev/arena/BuildShots.java`)
`arene-builds-classes`, `-builds` (classe du joueur), `-fiche`, `-fiche-amelioree`, `-classe-verrouillee`, `-fiche-verrouillee`, `-pauvre`, `-sans-ville`, `-mon-equipement`, `-inventaire` : les 7 moments de la maquette plus trois. Les cibles `arene-guichet*` partent en T0 (`KitShots.java` supprimé).

### 6.5 Le bouton de l'inventaire (`J/client/arena/builds/BoutonInventaire.java`)
Dans l'arène, sous un build, l'inventaire du joueur porte au-dessus de son cadre un bouton « Reprendre mon équipement » (ajouté par `ScreenEvent.Init.Post`, aucun mixin). Au survol : « Pour remettre un build : le guichetier », parce que le geste ne se défait pas sur place. Absent sous « Mon équipement » et hors de l'arène. Le client le sait par `ArenaBuildStatePayload`, que T2 envoie aussi à l'entrée, à chaque apparition et à la sortie. Contrôler qu'il ne couvre ni les onglets de Curios et d'Accessories, ni le bord de l'écran à l'échelle 4.

## 7. Guichet, accueil, code mort (T8)

- **Étiquette « Changer de kit »** : deux défauts distincts. Lettres grisées : la seconde passe de `EtiquetteVendeur` teste la profondeur, l'étal masque. Texte coupé par le bord de l'écran : étiquette dans le monde, caméra proche. Solution unique : pour `arena_vendor` seulement, l'étiquette est dessinée **sur le HUD**, projetée au-dessus du guichetier et bornée aux marges de l'écran (même technique que les repères d'objectif), quand le joueur est **dans sa salle de départ** (`inSafeZone`, déjà envoyé au client) et à moins de 12 blocs. **Pas de lancer de rayon** : l'étal entoure le guichetier de blocs pleins, il passerait pour un mur et l'étiquette disparaîtrait là où on la veut. La salle suffit : le guichetier d'une autre salle est hors de portée ; `VendorRenderer.renderNameTag` ne dessine plus rien pour lui. Les boutiques de la cité (`ShopRenderers`) ne changent pas. Aucune structure retouchée, donc pas de `version` à monter. Le guichetier reste en partie caché par son étal : dit dans le rapport, c'est le travail des blocs (lot 3).
- **Bulle et guides** : `GuichetGuide.java:50-51`. La seconde phrase (« Celui de base est gratuit… ») devient fausse. Proposé, une seule phrase utile à la décision : « Les builds de ta classe sont à toi. Les autres se débloquent avec l'Influence de ta ville. » La première phrase double l'étiquette : coupée.
- **Accueil** : `AccueilScreen:43` « Choisir mon kit » garde son trajet (mène au guichetier). Relire `accueil/Textes.java` : rien ne doit parler de kit payant à chaque partie.
- **Code mort** (exploration socle §5) : client `KitClientParts.respawn` / `respawnAt`, branche de `onKits`, `ClientArena:200-202` ; langue `kits.respawn_in`, `kits.choose`, `kit.refused.alive`, `kit.next`, `interregne.arena.kit.<id>` ; `ArenaKit.recharge()` (toujours vrai ; son seul lecteur, `ArenaFrenzy:107`, est simplifié en T0) ; `kitSwapCooldownSeconds` ; les deux anciens paquets et leurs lignes d'`ArenaNetwork` ; `ArenaStatePayload.kit` seulement s'il est confirmé sans lecteur (c'est un record partagé : le laisser vaut mieux qu'un doute). Chaque suppression est précédée d'une recherche de symbole.
- **Docs**, chacune avec la tâche qui code : `mod/docs/mode-pvp.md` §4.2, §4.3, §7.2, l.366-386 et l.643-665, et `passation-arenes-pvp.md` (T2) ; `mod/docs/arenes-gameplay.md`, événements et écran de match (T5), puis guichet l.69 et 207-214 (T8) ; `outils-de-test.md` (T8). Les scripts neufs de T7 et T10 portent leur mode d'emploi en tête. Scénarios : `tools/partie_finale/arene_kits.txt` (cassé depuis le lot 1) réécrit avec `useent vendor` ; `tools/essais_touches/kits_arene.txt` réécrit.

## 8. L'écran de match

### 8.1 Serveur (T5) : `J/arena/match/ArenaMatchInfo.java`, fournisseur d'état (`ArenaEvents.addStateProvider`)

Clés ajoutées à `extra` (toutes en **heure absolue** `gameTime`, jamais en compte à rebours : sinon `push` enverrait un paquet par seconde et par joueur) :

| Clé | Contenu |
|---|---|
| `prochain` | `{id, a}` : prochain événement et heure de son début (`ArenaEventClock.dueIn(id)` + préavis), le plus proche, le premier déclaré à égalité. Absent pendant un événement actif |
| `preavis` | longueur du préavis en ticks |
| `coffres` | liste `{x, y, z, a, etat}` : place, heure d'arrivée, `ANNONCE` / `AU_SOL` / `OUVERT` ; deux coffres possibles |
| `gainObjectif`, `gainKill` | montants d'Influence (0 quand `unpaid`) |
| `dedans` | pour chaque objectif de zone : nombre de camps présents, et si le camp du joueur y est |

Renvoi à chaque transition, et quand l'horloge est décalée (`force()`, arrêt faute de joueurs, écart de 10 s entre événements).

Préavis à 10 s : `Config.ARENA_EVENT_NOTICE_SECONDS` ; `FeuGimmick:111, 353` suit seul ; `TenebresGimmick:73, 199` lit la config au lieu de `FLICKER_SECONDS`. Effets client du préavis bornés aux **3 dernières secondes** pour le voile des Ténèbres (`TenebresFx.flickerOff`) et la secousse du Feu (`FeuFx.onTick`) ; brouillard, ciel et Abysses durent les 10 s. Un seul son de préavis par événement (celui de l'arène quand il existe, sinon `arene.evenement.preavis`), plus un tic par seconde.

Retirés côté serveur : titre vanilla « SURCHARGE » (`PiegeGimmick:1199`), **dont le sens passe dans l'annonce de capture** (« Tous les pièges contre toi ! » pour le camp adverse, §8.2), barres d'action qui redisent une plaque de bonus (`FeuGimmick:1417, 1510, 1548`, `AbyssesGimmick:612`). Les consignes de survie du Croissant (« Froid ! Rejoins un brasero ») restent en barre d'action : elles sont continues, pas des annonces. Le titre « L'arène change à minuit » s'affiche bien **pendant** un match (une minute avant minuit, à tous les joueurs de l'arène) : il passe par l'annonce unique (sorte `MINUIT`, posée en T0).

Tests : `ArenaMatchInfoTest` (prochain événement, égalité, pendant un actif), `ArenaEventClockTest` complété, GameTest « aucun paquet d'état au repos pendant 5 s ».

### 8.2 Client (T6) : `J/client/arena/match/`

| Classe | Rôle | Remplace |
|---|---|---|
| `PanneauObjectif` (`HudPart` TOP_CENTER, ordre 0) | le seul panneau : icône, consigne, sous-ligne ou barre, gain | `ObjectiveHud.Panel`, la barre de capture d'`InfluenceGauge` |
| `HorlogeEvenement` (dessinée à droite du panneau, même hauteur) | nom du prochain événement + « m:ss » ; préavis : clignote, « N s » ; actif : « Fin dans » + « N s » | `EventBannerHud` |
| `Annonces` + `AnnonceHud` | **une** annonce à la fois, à 18,6 % de la hauteur (y 134 sur 720) | dessin d'`Announcer`, `BountyHud.Banner`, flashs d'objectif, bandeau d'événement |
| `Reperes` | losange + icône + distance, sur l'objectif, le coffre, le porteur ; au bord de l'écran : flèche **et** distance | `ObjectiveHud.Arrows` (qui passe au champ de vision réel) |
| `PlaqueInfluence` | plaque fixe en haut à gauche, éclat violet au gain | glissement et grossissement d'`InfluenceGauge` |
| `PlaquesBonus` | à droite de la barre de sorts (`BoiteSorts.lire()`), repli à droite de la barre rapide quand elle est nulle | plaques du haut gauche d'`ArenaHudLayer:357-379` |
| `IconesMatch` | icônes 12×12, rangées **par identifiant** d'objectif et d'événement | icônes par type |

Touchés : `ArenaHudLayer.java` (fil à 3 lignes avec crâne, retrait des plaques et de l'annonce), `GimmickHudLayer.java` (retrait des parties remplacées), `InfluenceGauge.java` et `InfluenceSpotlight` (+ `InfluenceSpotlightTest`), `BountyHud.java` (garde la flèche et la plaque « Prime »), `ZoneStyle.java` (+ `ZoneStyleTest`), `Announcer.java` (garde la file des voix).

**Panneau, par état** (couleur du cadre = couleur du cercle au sol = couleur du repère) :

| État | Consigne | Sous-ligne |
|---|---|---|
| Libre, moi dehors | « Prends <objectif> » (blanc, cadre or) | effet de l'objectif (`.effect`), gain « +N » à droite (absent si `unpaid`, avec « Pas d'adversaire : aucun gain ») |
| Je prends | « Reste dans le cercle » (vert) | « Tu prends <objectif> » + barre |
| Contesté, moi dedans | « Chasse l'ennemi » (orange, clignote) | « Cercle contesté » + barre figée |
| Contesté, moi dehors | « Entre dans le cercle » (orange) | « Cercle contesté » |
| L'ennemi prend | « Bloque l'ennemi » (rouge) | « Il prend <objectif> » + barre |
| Je vide la barre ennemie | « Reste dans le cercle » (vert) | « Tu reprends <objectif> » + barre |
| Mon camp prend, moi dehors | « Aide ton camp » (vert) | « Il prend <objectif> » + barre |
| Entre deux | « Prochain objectif » (gris) | « dans N s » |
| Relique, Flamme : libre / je porte / allié / ennemi | « Prends la Relique » / « Garde la Relique ! » + barre / « Protège le porteur » / « Tue le porteur » | nom du porteur |
| Flamme avant la première panne | « Prochain objectif » (gris) | « à la première panne » |
| Porte dorée : fermée / ouverte | « Prochain objectif » + « dans N s » / « Passe la porte dorée » | « Fermeture dans N s » |
| Deux collines (12 joueurs et plus) | le panneau suit celle où je suis, sinon la plus proche | l'autre n'a que son repère |

« Vous êtes deux dans le cercle » (maquette) devient « Cercle contesté » : vrai à trois comme à deux. Vocabulaire repris d'`accueil/Textes.java`.

**Annonces : règle de priorité.** Une file, un seul emplacement.
1. Le **préavis** tient la place pendant ses 10 s : « <Événement> dans », grand chiffre, consigne.
2. Une annonce courte (élimination, capture, coffre, prime, 2 à 3,2 s) qui arrive pendant un préavis le remplace le temps de sa durée, puis le préavis revient ; l'horloge à côté du panneau n'a jamais cessé de compter.
3. Hors préavis : dans l'ordre d'arrivée ; une annonce en attente depuis plus de 3 s est jetée, sauf la prime sur moi.
4. Les gains se voient aussi sur la plaque d'Influence : une annonce jetée ne cache aucun gain.
5. **Sons et voix partent à l'arrivée de l'événement, pas à l'affichage** : retarder ou jeter une annonce ne retarde ni ne supprime sa voix (la file des voix d'`Announcer` reste, `AnnouncerKeysTest`).

**Tableau complet des messages temporaires.** Tout ce que l'exploration a relevé (§1.6 et §2) a une place décidée. « File » = l'annonce unique.

| Message | Décision | Texte |
|---|---|---|
| Préavis d'un événement | file, règle 1 | « <Événement> dans », chiffre, consigne |
| Début d'un événement | file | « <Événement> ! » + effet |
| Élimination par moi | file | « <Pseudo> éliminé » + « +N » |
| DOUBLÉ à SEXTUPLÉ, séries, PREMIER SANG, INTERRUPTION | file, titre de la même annonce que l'élimination | titre actuel |
| Récompense de série (`StreakRewardHud`) | fondue : seconde ligne de l'annonce de série | « Recharges à zéro »… |
| **Capture par mon camp** | file | « <Objectif> pris » + effet pour moi + « +N » |
| **Capture par l'ennemi** | file, en rouge, **sans gain** | « <Camp ou pseudo> prend <Objectif> » + ce que cela change **contre moi** (tableau suivant) |
| Objectif lâché, porte ouverte | file | « Relique lâchée », « La porte dorée est ouverte » |
| Objectif rendu, déplacé | panneau et repère seulement, avec le son actuel | la consigne change d'elle-même |
| Coffre annoncé | file | « Un coffre tombe » ou « Un coffre arrive » + « Le premier arrivé garde l'objet » |
| Prime sur moi | file (jamais jetée), puis plaque « Prime » sous l'Influence | « Ta tête est mise à prix » + « Tout le monde voit où tu es » |
| Prime sur un autre | file | « Prime sur <Pseudo> » + gain ; la flèche dorée reste |
| Nom de l'arène à l'entrée | file, en premier | nom de l'arène |
| Minuit | file | « L'arène change à minuit » + « Dans N s, tu seras ramené là d'où tu es venu » |
| Objet ramassé (`PickupFlashHud`) | l'éclat des bords reste ; le nom passe dans la file, en dernière priorité (jeté si la place est prise) | nom de l'objet |
| « Zone sûre » (`SafeZoneHud`) | gardée où elle est : un état permanent, pas une annonce | inchangé |
| Marqueur de touche, « +N PV », jauge de batte, barre d'action qui répond à un geste (piège posé, coffre ouvert, bannière, batte) ou qui commande une survie (froid) | gardés : retour d'un geste, au viseur ou en barre d'action | inchangé |

**Ce que la capture ennemie change contre moi.** T6 vérifie chaque ligne dans le gimmick avant de l'écrire ; si l'objectif ne fait rien contre l'autre camp, la ligne dit ce que le preneur gagne.

| Objectif | Seconde ligne proposée |
|---|---|
| noyau | « Tous les pièges contre toi ! » (texte actuel du jeu) |
| forge | « Sa lame brûle : garde tes distances » |
| feu_tour | « Il ne craint plus le froid » |
| coeur | « Il nage vite et voit clair sous l'eau » |
| relique | « Il court plus vite et se soigne » |
| flamme | « Il voit dans le noir » |
| porte_doree | « Il court plus vite quelques secondes » |

**Consignes de préavis** (7 à écrire, celle du Feu vient de la maquette). Une consigne dit **quoi faire**, pas ce qui va arriver : le nom de l'événement le dit déjà. Chacune doit être vraie : T6 la vérifie dans le gimmick, et n'invente rien.

| Événement | Consigne proposée |
|---|---|
| éruption | « Quitte le sous-sol : la lave monte » (maquette) |
| blizzard | « Rejoins un brasero » |
| orage | « Ne reste pas à découvert » |
| surtension | « Éloigne-toi des pièges » |
| brouillage | « Prends ton portail maintenant : sa sortie va changer » |
| panne | « Seule la Flamme éclairera : prends-la » (avant la première panne, elle n'existe pas encore : la chercher ne sert à rien) |
| maelström | « Éloigne-toi du centre » |
| frénésie | « Lance tous tes sorts : ils vont se recharger » (les recharges tombent à zéro au début : garder ses sorts ferait perdre des lancers) |

Frénésie : les recharges sont remises à zéro toutes les 5 ticks (`ArenaFrenzy.REFILL_TICKS`), pas raccourcies ; le texte de l'actif devient « Sorts sans recharge, cœurs sur les socles » (les socles de bonus ne se remplissent pas).

**Icônes** : 6 viennent de la maquette (enclume, volcan, coffre, crâne, couronne, flamme). 12 à dessiner en 12×12 dans le même style, en code comme `accueil/Icones.java` : tour de feu, noyau, cœur, relique, porte, blizzard, orage, surtension, brouillage, panne, maelström, frénésie.

**Couleurs** (`ZoneStyle`) : or `#FFC940`, vert `#6FE05A`, rouge `#FF5A48`, contesté `#FF9A2E`, coffre `#5FD0FF` (panache et colonne du coffre compris).

**Largeur** : panneau 220 + horloge 62 + écart 4 = 286 px d'interface. En petite fenêtre ou à l'échelle 4, ils toucheraient la plaque d'Influence et le fil. Règle : l'ensemble garde l'échelle de référence du HUD (`1,95 / guiScale` au-dessus de 2) ; si la place manque encore, la sous-ligne du panneau disparaît d'abord, puis le fil passe sous le panneau. Jamais de texte coupé.

### 8.3 Captures (`J/client/dev/arena/MatchShots.java`)
Une cible par état de la maquette : `arene-match-libre`, `-moi`, `-conteste`, `-ennemi`, `-pris`, `-dos`, `-alerte`, `-eruption`, `-largage`, `-coffre`, `-kill`, `-prime` ; plus `-pris-ennemi`, `-serie`, `-porteur`, `-porte`, `-attente`, `-deux-collines`, `-sans-sorts` (repli des bonus). Les anciennes cibles `arene-evenement-*`, `arene-objectif-*`, `arene-jauge-*` sont retirées ou redirigées. Ces captures posent un état factice : elles ne prouvent ni l'envoi ni le minutage, d'où §11, critère 4.

## 9. Ce qui est mesuré et rendu sans rien changer

**Tableau « coups pour éliminer », build contre build** (décision réservée, on mesure seulement). Il compte tout ce qui blesse : **sorts, coups d'arme et flèches**. La cible est un joueur de test qui **porte vraiment** le build visé (`ArenaBuildLoan.apply` : tenue, bonus permanents, panoplie), pas une armure posée sur un mannequin.

1. **Sorts et flèches** : GameTest `ArenaBuildDamageTests`, hors de la suite normale (`-Ptests=`). Dégâts réels de chaque sort et d'une flèche à pleine tension. 16 builds contre 16, niveau 1 contre 1 et 2 contre 2, plus 2 contre 1 (l'avantage que donne l'amélioration).
2. **Coups d'arme** : Better Combat est absent des GameTests et multiplie chaque coup d'un enchaînement. Mesure sur un **vrai client** : pour chaque arme de build, un enchaînement complet contre une cible, dégâts relevés coup par coup. Ce relevé donne le multiplicateur de chaque coup ; le GameTest donne le dégât de base contre les 16 cibles. Les cases de mêlée sont donc un produit de deux mesures, et le tableau le dit. Deux d'entre elles sont contrôlées en direct sur le client.
3. **Bonus qui dépendent du hasard ou d'une recharge** (Déviation, Tromper la mort, Protection divine…) : hors du tableau principal, qui compte sans eux ; une colonne les nomme, avec le nombre de coups qu'ils font gagner quand ils partent.

Rendu dans `P/coups-pour-eliminer.md` :
- **le tableau demandé**, 16 × 16 : coups d'arme (ou flèches) pour éliminer, et nombre de lancers du sort le plus fort ; un par niveau ;
- le détail par sort contre chacun des 16 builds ;
- les soins par lancer, et Lévitation niveau 2 (80 % annoncés) ;
- ce qui n'a pas pu être mesuré.

## 10. Pose d'une arène sans gel (T7) : `J/arena/ArenaImporter.java`

1. **Mesurer d'abord, sur le code d'avant.** `INTERREGNE_TICKS=<fichier>` (`J/dev/ReleveTicks.java`) sur un serveur dédié, `rcon arene ouvrir <id>` pour les 7 arènes, premier puis second passage. Script : `mod/tools/arene_pose_ticks.sh` (modèle `tools/deplacement_multi.sh:13`), crée tout ce qu'il lui faut. Des marques dans le journal séparent **cinq phases** : fermeture de l'arène précédente (`close`), chargement des chunks, lecture du modèle, pose, et **les 10 s qui suivent « posée »**. Sans cette dernière, le gel des fluides serait imputé à la mauvaise étape. Sortie : tick le plus long et nombre de ticks au-dessus de 50 ms, par arène et par phase.
   Deux situations : un joueur dans l'overworld ; **un changement d'arène avec un joueur dedans** (`joueur.sh`), la durée de chaque sortie étant écrite au journal pour en déduire le coût à 10 joueurs, qu'on ne peut pas réunir ici.
2. **Étaler.** `Job` devient une suite d'étapes, avec un budget par tick (`arena.placeBudgetMs`, 8 ms) :
   - MODÈLE : lu **hors du fil du serveur** (gzip, NBT, 217 235 blocs aux Abysses). `StructureTemplateManager.get` sert déjà depuis les fils de génération du jeu. Un échec de lecture donne le même refus qu'aujourd'hui.
   - CHUNKS : billets non bloquants **de niveau FULL** (chargés, sans ticks), on attend que chaque chunk soit là. Plus aucun `getChunk` synchrone. Le niveau FULL suffit au chargement des entités.
   - ENTITÉS : attente du chargement des entités, puis retrait (ordre actuel gardé, sinon doublons).
   - BALAYAGE : boucle à nous, section par section ; une section vide est sautée d'un test.
   - POSE : boucle à nous sur les blocs du modèle, **dans l'ordre du modèle**, avec le filtre et les drapeaux d'aujourd'hui (pas `placeInWorld` par petites boîtes, qui retraite tout à chaque appel). L'accès à la liste des blocs se fait par `filterBlocks` ou par un accès élargi ; T7 choisit et le dit.
   - ENTITÉS DU MODÈLE : une seule fois (Piège).
   - RÉVEIL : voir point 3.
   - FIN : libération, `markPlaced`, `writeReport`, rappels ; les rappels sont lancés hors du parcours de `JOBS`.
   `J/deplacement/Tranches.java` fait déjà ce découpage pour les bâtiments : à réutiliser s'il accepte des écritures dans le monde, sinon la suite d'étapes est écrite à la main.
3. **Le monde ne vit pas pendant la pose.** Chaque bloc d'eau, de lave, de sable ou de gravier posé programme un tick (165 645 blocs d'eau aux Abysses, 5 363 de lave au Feu). Étalés dans des chunks actifs, ces ticks partiraient sur une arène à moitié posée : eau qui coule dans les vides, sable qui tombe avant son support.
   - Pendant la pose, les chunks sont au niveau FULL : **aucun tick programmé ne part**. Il faut donc que personne ne soit dans l'arène (point 5).
   - Une fois tout posé, les ticks en attente sont **reprogrammés à partir de maintenant**, 3 000 fluides et 100 blocs par tick au plus (valeurs de `DonjonInstances:212`, à ajuster sur la mesure), puis les chunks deviennent actifs et la fin attend que tout soit écoulé. `DonjonInstances.spread` fait ce travail pour un conteneur : le rendre visible et l'appeler. Reprogrammer depuis l'heure présente est indispensable : en retard, ils partiraient tous au premier tick.
   - On étale plutôt qu'on ne vide : vider changerait l'arène finie là où l'eau ou le sable bouge aujourd'hui.
4. **Fermeture** (`ArenaRuntime.close`, `ArenaSessions.closeArena`) : aujourd'hui tous les joueurs sortent dans le même tick (réserve écrite deux fois, fichier joueur, téléportation). Si la mesure donne plus de 50 ms pour 10 joueurs, sortir **un joueur par tick** : l'arène est fermée aux entrées dès le premier, la pose suivante ne démarre qu'après le dernier, et une déconnexion ou un arrêt du serveur entre-temps suit le chemin normal de sortie. Sinon ne rien changer, et donner le chiffre.
5. **Personne dans une arène en cours de pose.** Le portail est fermé (PREPARING), mais un admin invisible entre aujourd'hui dans n'importe quelle arène : `enterHidden` refuse tant qu'`ArenaImporter.busy(arène)`, avec le message de préparation existant ; un admin déjà dans l'arène visée est sorti avant la pose.
6. Sans aucun joueur connecté (démarrage), le budget est levé : le serveur démarre aussi vite qu'avant.
7. Contrat gardé : `Job.done()` / `result()` (`ArenaImportTests`, `ArenaLayoutCheck`), état PREPARING jusqu'au portail, repose à chaque ouverture (c'est elle qui répare une arène abîmée), arrêt du serveur en pleine pose = rien de marqué posé, billets rendus.
8. **Même arène qu'avant** : pour les 7 arènes, empreinte bloc à bloc (état et données de bloc) et compte des entités, pose d'un coup contre pose étalée, une fois les ticks écoulés. L'ancienne pose est relevée **avant** le changement de code. Les écarts dus à l'eau qui coule sont listés et regardés, pas ignorés.
9. **But** : pendant la fermeture, la pose et les 10 s suivantes, aucun tick plus long que le plus long tick de la même mesure sans pose, à 10 ms près. Le résultat réel est écrit tel quel dans le rapport.

Risques : pose plus longue (quelques secondes au lieu d'une, plus l'écoulement des fluides), donc portail PREPARING plus longtemps ; lumière recalculée en différé.

## 11. Preuve de chaque critère

Toute commande lourde : `bash ~/.claude/skills/oneshot/heavy.sh "<étiquette>" -- …`, en arrière-plan, depuis `mod/`. Clients cachés et muets.

| Critère | Preuve | Ce qu'elle ne prouve pas |
|---|---|---|
| 1. 16 builds, fiches justes | `ArenaBuildsTest`, `FichesSansChiffreTest` (JUnit). GameTests : `fichesMatchAWornBuild` (32 variantes), `PlacesArme` sur les 32 armes prêtées, un essai par sort (lancer, dégât ou effet attendu lu dans la fiche) et par bonus déclenchable côté serveur, aux deux niveaux. Client (`tools/pilote_essai.sh`, 8 scénarios réécrits, 2 lancements) : roulade (15 bonus), mêlée, barre de sorts. Registre `P/essais-builds.md` : une ligne par sort et bonus, « essayé, conforme / écart / non essayé » | Le ressenti, les effets visuels |
| 2. Verrous, déblocage, amélioration | GameTests §5.6 ; captures §6.4 | |
| 3. Personnage, rien perdu ni doublé | GameTests §5.6 (données complètes du joueur, sac à dos rempli, « Reprendre » hors de la salle) ; `tools/partie_finale.sh` avec `serveur-kill` et `client-kill`, `releve` / `compare`, pour un build et pour « Mon équipement » ; captures `-mon-equipement` et survol d'un build | Le vrai redémarrage n'est prouvé que par `partie_finale` |
| 4. Écran de match | Captures §8.3 ; tests `AnnoncesTest` (priorités, préavis repris, voix non retardées, capture ennemie sans gain), `ArenaMatchInfoTest` ; un vrai match par `atelier/scripts/pilote-arene.sh` dans le Feu : préavis de 10 s chronométré dans le journal, coffre suivi jusqu'à l'ouverture | Les 6 autres arènes en vrai match : captures seulement, dit dans « reste » si non jouées |
| 5. Guichet, textes, code mort | Captures du guichetier dans les **4 salles des 7 arènes** (modèle `uishot_arenes.sh` du lot 1, adapté) ; recherche des symboles retirés = 0 ; `arene-builds-*` sans grimoire | |
| 6. Rien de coupé | Toutes les cibles en `sizes=1920x1080@1,@2,@3,@4` et `854x480@2` ; lire le rapport UiShot (une échelle non appliquée y est signalée) ; relecture des textes avec les deux questions | Jugé à l'œil, par Fable |
| 7. Pose sans gel | §10 : relevé avant, relevé après, 7 arènes, deux passages, cinq phases ; changement d'arène avec un joueur dedans ; empreinte des 7 arènes identique | Le coût à 10 joueurs est déduit d'une sortie, pas mesuré à 10 |
| 8. FPS | **Par la session qui pilote, pas par une tâche**, quand plus aucun agent ne travaille, ou dans un worktree à part : `fps.sh` change de commit (`git checkout --detach`) et changerait le code sous les autres. `fps_banc.sh`, paires alternées avant / après (modèle `fps.sh` du lot 1), au même endroit du Feu ; joueur en **survie** avec l'écran de match (le banc actuel est en spectateur) ; écran des builds ouvert, niveau Classes (8 personnages) | Avec shader : non mesuré, dit |
| 9. Tests | `origin/main` et la branche du lot 1 refusionnées **avant** (§12). `./gradlew build`, `tools/gametest_repete.sh 3`, `./gradlew checkEnv` ; contre-visite par un agent neuf, 3 à 5 captures | |
| 10. PR | Ouverte par la session qui pilote, jamais fusionnée par elle | |

Dix captures au plus dans `P/`, compressées : 3 des builds, 4 du match, 1 du guichet, 2 au choix du juge.

## 12. Tâches et dépendances

Deux tâches qui peuvent tourner ensemble n'ont aucun fichier en commun. Toutes travaillent dans le même dossier : chacune garde le projet compilable à chaque enregistrement, et si une compilation échoue dans le fichier d'un autre, elle attend au lieu de le corriger.

| Tâche | Contenu | Après | Fichiers en propre |
|---|---|---|---|
| T0 | Contrat et fondations §2 | | fichiers partagés, langue |
| T1 | Prêt de build : bonus, arbre isolé, niveau 2, nettoyage §3 | T0 | `ArenaBuildLoan`, `ArenaBuildItems`, `data/…/arene_build/`, `ArenaBuildParts`, `ArenaBuildEffects`, `data/…/spell/arene/`, `ArenaKillCredit` |
| T2 | Guichet, possession, « Mon équipement », « Reprendre » §5 | T0 | `ArenaLoadout`, `ArenaKit*`, `ArenaOwnGear`, `ArenaBuildsData`, `Appraisal`, `ArenaCommands`, tests des kits, `mode-pvp.md` |
| T3 | Fiches chiffrées et textes des builds §4 | T0 | `ArenaBuildFiches`, langue |
| T4 | Écran des builds, bouton de l'inventaire §6 | T0 | `client/arena/builds/`, `Mannequin`, `BuildShots` |
| T5 | Match, serveur §8.1 | T0 | `arena/match/`, `arena/gimmick/`, `arena/objective/`, `ArenaAirdrops` |
| T6 | Match, client §8.2 | T0 | `client/arena/match/`, couches du HUD, `MatchShots` |
| T7 | Pose étalée §10 | T0 | `ArenaImporter`, `ArenaRuntime`, `ArenaSessions`, `DonjonInstances`, script |
| T8 | Étiquette, bulle, retrait de l'ancien système §7 | T2, T4, T5, T6 | `EtiquetteVendeur`, `VendorRenderer`, `GuichetGuide`, anciens paquets et écran, `Config`, `PlayDriver` |
| T9 | Banc des builds sur serveur : chaque sort, chaque bonus, fiches comparées, corrections | T1, T3 | tests d'essai, puis les fichiers de T1 et T3, langue |
| T10 | Banc en vrai client (roulade, mêlée) et tableau des coups §9 | T1 | `ArenaBuildDamageTests`, `tools/essais_builds/`, `P/` |
| T11 | Textes : corrections demandées, clés mortes, relecture | T8, T9 | langue, tests de langue |

- T4 et T6 dessinent sur des données de démonstration au format du contrat ; le trajet complet (guichetier → écran → équiper, avec le vrai serveur) est prouvé en T8.
- T10 ne corrige pas les fichiers de T1 : un défaut trouvé s'écrit dans `.claude/oneshot/arenes-combat/essais-defauts.md` et dans « reste ». T9 le corrige s'il tourne encore, sinon la phase de vérification.
- **Par la session qui pilote, pas par une tâche** : refusionner `origin/main` et `claude/arenes-arrivee-7fb62b` une fois T0 à T11 finis et avant le contrôle complet (rien à fusionner le 01/01 à 01:00Z, `main` peut avancer) ; les FPS ; la PR.
- Un passage de GameTests par tâche, un seul lancement client par tâche visuelle.

## 13. Risques, par ordre de gravité

1. **Perte ou duplication par « Mon équipement »** : fermée par la liste blanche, le refus de tout stockage, la copie marquée et les trois gardes de §5.4 ; la preuve est la comparaison des données complètes.
2. **Isolation de l'arbre qui fuit** entre deux ticks ou par une récompense non prévue : test « arbre identique avant et après », sinon question sur le mixin.
3. **Niveau 2 des bonus portés par un effet** (E1) : à prouver tôt par T1 ; l'écran ne ment jamais, il n'affiche que des écarts réels.
4. **Faux joueur mal habillé** pour les fiches (panoplies, Critical Strike) : `fichesMatchAWornBuild`.
5. **Frénésie meurtrière** qui ne part jamais en arène : §3.5.
6. **Volume d'essais** (55 sorts, 45 bonus, deux niveaux) dans l'échéance : le gros passe en GameTest ; ce qui n'est pas essayé est listé, pas supposé.
7. **Préavis à 10 s** : effets client trop longs (bornés), GameTests qui comptaient 5 s (à relancer et corriger).
8. **Largeur du haut de l'écran** à l'échelle 4 : règle de repli §8.2, captures aux 4 échelles.
9. **Pose étalée** : fluides réveillés trop tôt ou tous ensemble, ordre des entités, chunks libérés trop tôt, rappels pendant le parcours. L'empreinte des 7 arènes tranche.
10. **A3 et A11 à A14** changeront événements et objectifs au lot 3 : textes et icônes rangés par identifiant, pas par arène.

## 14. Choix par défaut à lister dans le rapport

Prix 50 et 100 (maquette) ; équilibrage mesuré, rien changé ; tout membre de la ville dépense l'Influence ; E1 à E13 ; « Reprendre » permis en plein combat, bouton dans l'inventaire ; effets et invocations retirés au changement de build ; textes de capture ennemie proposés ; le déblocage appartient au joueur ; consommables non copiés dans « Mon équipement » ; titres de multi-éliminations gardés ; panneau sur la colline la plus proche ; consignes, textes d'objectif et 12 icônes proposés sans validation ; pas de mixin sur puffish ; étiquette du guichetier sur le HUD, étal intouché.

## 15. Suite donnée aux relectures critiques

**Suivies** : sac à dos et stockages (§5.4) ; main gauche (§5.4) ; conteneur à pool non vide (§3.1) ; chunks sans ticks pendant la pose (§10.3) ; ticks de fluide étalés à la fin et mesure prolongée (§10.1, §10.3) ; modèle lu hors du fil du serveur et fermeture mesurée (§10.2, §10.4) ; effets au changement de build (§3.6) ; attributs conditionnels (§3.3) ; compilation de T0 et fichiers sans propriétaire (§2, §12) ; cadence et sauvegarde illisible (§5.1, §5.4) ; fin de freekit, signalée deux fois (§5.1) ; admin invisible (§10.5) ; « Reprendre » à tout moment (§5.5) ; ordre de retrait des anciens paquets (T8) ; capture ennemie (§8.2) ; tableau complet des messages (§8.2) ; étiquette et étal (§7) ; coups d'arme, flèches et builds portés (§9) ; consignes (§8.2) ; refusion (§12) ; FPS (§11).

**Nuancées**
- *Refuser les sorts dans la salle de départ* (proposé en variante) : non retenu, on ne pourrait plus y essayer un build. Le nettoyage au changement suffit.
- *Balayage de l'arbre seulement sur changement* : le parcours des attributs d'un joueur est court. On mesure d'abord, on ne complique qu'au-dessus de 0,1 ms par tick pour 20 joueurs.
- *Gel des fluides juste après la pose* : plausible et traité, mais pas constaté. Aujourd'hui les chunks sont libérés dans le même tick, donc ce gel peut aussi n'arriver qu'à l'entrée du premier joueur. La mesure « avant » dira où il tombe.
- *Sortir un ou deux joueurs par tick à la fermeture* : seulement si la mesure le demande, car cela touche au chemin qui rend les inventaires.
- *Frénésie* : les recharges sont bien remises à zéro ; la ligne citée (`reduce(player, 1.0)` dans `full`) ne s'exécute jamais, `recharge()` étant toujours vrai. C'est `ArenaStreakRewards.refill` qui le fait. Même effet, texte corrigé.

**Écartée en partie**
- *Sept classes de GameTests utilisent l'API supprimée* : faux pour six d'entre elles. `ArenaKits.all`, `stack`, `resetForTest`, `overrideForTest`, `ArenaLoadout.openCounter`, `setFreeKits` et `freeKits` restent (kit de base, soirée d'essai). Seuls `PortalArenaTests:267-280` et `ArenaKitTests` lisent ce qui part. Les sept fichiers sont quand même confiés à T2.

Aucune critique n'est écartée en entier.
