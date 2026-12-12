# Conception : l'Influence appartient à la colonie (oneshot influence-colonie-1)

Rédigée le 2026-12-12 après exploration en lecture seule de `feature/influence-colonie` (partie de `origin/main` 278fa3cd) et de `feature/arenes-gameplay`. Référence : `.claude/oneshot/influence-colonie-1/fiche.md`.

**Révision 1 (2026-12-12)** : deux critiques (conformité, robustesse) ont été relues contre le code. Toutes sont retenues, certaines avec une correction différente de celle proposée. Le détail est au §8, les questions pour Duncan au §9.

## 0. À lire d'abord : écarts entre la fiche et le code

Aucun critère de « fini » n'est impossible. Cinq points s'écartent cependant de ce que la fiche suppose. Chacun est repris en question au §9.

1. **Arènes : 4 appels, pas 2, plus un conflit certain.** Sur `feature/arenes-gameplay`, les gains sont bien en `ArenaScoring.java:183` et `:275`. S'y ajoutent un achat de kit payé en Influence, `ArenaLoadout.java:394` (`Influence.tryRemove(server, joueur, prix…)`), et une lecture en `ArenaLoadout.java:395` et `:441` (`Influence.get(server, joueur)`). Cette branche ajoute aussi `tryRemove`, `take`, `balance` et `of` à `politics/Influence.java`, avec le test JUnit `politics/InfluenceTryRemoveTest`. Elle modifie enfin `InterregneHud` et `DeathRule`. Le merge entrera donc en conflit sur `Influence.java`. L'API ci-dessous (§2) fournit un équivalent de chacun de ces appels, pour que l'adaptation reste mécanique.
2. **Le trône n'a aucun classement aujourd'hui.** `ThroneScreen` affiche la dîme, les édits (faveur ou disgrâce, visés par le **nom d'un joueur connecté**) et le trésor. Pour que le trône montre un classement des colonies (règle 3), il faut un bloc d'affichage nouveau (§4.4). C'est un ajout d'UI que la fiche implique sans le décrire.
3. **Il n'existe pas de textes « en » à traduire.** Les textes joueurs touchés sont tous des chaînes françaises écrites en dur dans le Java. Les fichiers `lang/*.json` ne parlent d'Influence que pour les bannières « Étoile d'Influence ». Le critère « fr et en » se vérifie donc sur ces chaînes françaises. Seules les clés `interregne.arena.kit.refused.influence` de la branche des arènes auront une version en/fr à reformuler au merge.
4. **Le rang requis pour déclarer la guerre est vérifié deux fois.** `Alliances.onAction` (serveur) et `HubDiplomacyPage` (client) exigent `Action.EDIT_PERMISSIONS`, que seuls le propriétaire et les officiers ont par défaut, pour **toutes** les actions diplomatiques. La règle 5 ne nomme que la déclaration de guerre et l'intendance. La conception lève le rang pour la déclaration seulement : c'est le plus étroit et le plus réversible. On obtient alors une incohérence : un simple membre peut déclarer une guerre, mais pas y mettre fin (paix, capitulation) ni lancer d'assaut.
5. **« Membre de la colonie » n'a pas de définition unique dans le code.** `isColonyMember` de MineColonies est vrai pour **tout** joueur inscrit, y compris aux rangs « Hostile » et « Neutre » (bytecode : `players.containsKey(uuid)`). À l'inverse, `hasPermission(getRank(uuid), ACCESS_HUTS)`, utilisé par la banque, est vrai pour un joueur **inconnu** dès que le rang Neutre a `ACCESS_HUTS`, car `getRank(UUID)` renvoie le rang Neutre (id 3) pour un UUID non inscrit. La conception combine les deux (§1) : inscrit, rang non hostile, et rang avec `ACCESS_HUTS`. Par défaut, cela donne propriétaire, officier et ami.

## 1. Identifier la colonie d'un joueur (règle 5)

Nouvelle classe **`politics/Membership.java`**, seule définition de « la colonie de ce joueur » **pour l'Influence** :

- `isMember(IColony, UUID)` : vrai si les trois conditions suivantes sont réunies :
  - `perms.getPlayers().containsKey(uuid)` : le joueur est inscrit ;
  - le rang n'est pas hostile (`rank != perms.getRankHostile()` et `!rank.isHostile()` s'il existe) ;
  - `perms.hasPermission(rank, Action.ACCESS_HUTS)`.

  Elle marche hors ligne, ce qu'il faut pour les arènes et les commandes. Variante `isMember(IColony, Player)`. Un joueur inscrit au rang Neutre auquel le propriétaire a donné `ACCESS_HUTS` compte comme membre : c'est le choix explicite du propriétaire. Un inconnu ne compte jamais.
- `colonyOf(Collection<IColony>, UUID)` : fonction **pure**. D'abord la colonie dont il est propriétaire, sinon celle où il est membre. En cas d'ex-aequo, l'id le plus petit l'emporte, pour un résultat déterministe (question au §9).
- `colonyOf(MinecraftServer, UUID)` : `colonyOf(IColonyManager.getColonies(server.overworld()), uuid)`. On cherche parmi les colonies **de l'Overworld**, quelle que soit la dimension où se trouve le joueur. Les arènes et donjons (dimensions de `PortalService`) restent donc couverts, et la clé reste cohérente avec `Wars`, `Alliances`, `ColonyGone.purge` et `InfluenceSources`, qui résolvent tous les ids dans l'Overworld. Une colonie fondée dans une autre dimension (possible, car `allowotherdimcolonies = true` dans `mod/env/config/minecolonies-server.toml:12`) n'a pas d'Influence : ses membres sont traités comme « sans colonie » (règle 1). Faut-il passer ce réglage à `false` ? C'est une question au §9.
- `onlineMembers(Collection<ServerPlayer>, IColony)` : fonction pure, filtre `isMember` sur la liste donnée. La version serveur lui passe `server.getPlayerList().getPlayers()`. Ce sont les destinataires de la synchro.

**Point d'injection pour les tests** (même motif que `ColonyGone.purge(..., IntFunction<IColony>)`). Chaque méthode d'`Influence` qui part d'un joueur a une surcharge qui prend les colonies en paramètre : `ofPlayer(server, Collection<IColony>, UUID)`, `giveToColonyOf(server, Collection<IColony>, UUID, …)` et `trySpendFromColonyOf(server, Collection<IColony>, UUID, …)`. La version courte passe les colonies de l'Overworld. Les GameTests appellent les surcharges avec des colonies factices.

**`ImperialBank.colonyOf` n'est pas modifiée** (révision : l'ancienne conception l'y faisait déléguer). Elle sert aussi à `AssaultRespawn`, `SiegeBanners`, `ColonyColors`, `EconomyCommands`, `WalletSync`, `Tithe` et `IntendantBoardBlock`, et la changer dépasserait le périmètre. Son défaut Neutre/`ACCESS_HUTS` (même défaut que celui corrigé ici) est posé en question au §9. Seul `Tithe` (calcul de la colonie qui reçoit la dîme) continue de l'utiliser, comme aujourd'hui. Dans les cas limites (joueur membre de plusieurs colonies, ou hors Overworld), l'or du HUD et l'Influence du HUD peuvent parler de deux colonies différentes. Le rapport le signale.

Les dépenses (`IntendanceDesk.onAction`, `Alliances.onAction` pour `DECLARE_WAR`) utilisent `Membership.isMember`. Un joueur refusé reçoit un message (règle 1 : « avec un message clair ») au lieu du `return` silencieux d'aujourd'hui :
- Intendance : « Seuls les membres de la colonie peuvent régler l'intendance : l'Influence est celle de la colonie. »
- Guerre : « Seuls les membres de la colonie peuvent déclarer une guerre en son nom. »

Ces textes sont des constantes publiques, que le GameTest compare (§7). Les autres usages de `isColonyMember` (notifications, récap de guerre, synchro diplomatie) ne bougent pas : hors périmètre.

## 2. Stockage : `politics/Influence.java` réécrit

`SavedData` sous le même nom `interregne_influence`. Une vieille sauvegarde n'est pas compatible, ce que la fiche accepte : le tag change de `points` à `colonies`, et l'ancien est ignoré. Le stockage passe à `Map<Integer, Long>` (id de colonie de l'Overworld → points), jamais négatif.

API publique, statique comme aujourd'hui :

| Méthode | Rôle | Remplace |
|---|---|---|
| `get(server, int colony)` | réserve de la colonie | `get(server, UUID)` |
| `add(server, int colony, long amount, String reason)` → nouveau total | gain, ou retrait plafonné à zéro si le montant est négatif ; journalise ; synchro des membres connectés avec le delta | `add(server, UUID…)` |
| `remove(server, int colony, long amount, reason)` → retiré | retrait plafonné (disgrâce, dîme impayée) | `remove(server, UUID…)` |
| `trySpend(server, int colony, long amount, reason)` → boolean | dépense atomique, tout ou rien (guerre, intendance) | `tryRemove` des arènes |
| `ofPlayer(server, [colonies,] UUID)` | Influence de la colonie du joueur, 0 sans colonie | lecture des arènes |
| `giveToColonyOf(server, [colonies,] UUID, amount, reason)` → crédité (0 sans colonie : gain perdu, règle 1) | **l'appel « donner à la colonie de ce joueur » des arènes** ; présence | `ArenaScoring:183/:275` |
| `trySpendFromColonyOf(server, [colonies,] UUID, amount, reason)` → boolean | dépense par un joueur, refusée sans colonie | `ArenaLoadout:394` |
| `ranking(Collection<IColony>)` → `List<Standing(id, name, influence)>` | toutes les colonies, y compris à 0, triées par Influence décroissante puis par nom | `ranking(server)` |
| `forget(server, int colony)`, `colonyIds(server)` | nettoyage d'une colonie disparue | — |
| `sync(ServerPlayer)` | envoie la valeur de sa colonie (0 sans colonie) | idem |

`add`, `remove` et `trySpend` ne vérifient pas que l'id existe : le stockage reste pur et testable. **La validation se fait aux points d'entrée qui reçoivent un id saisi** : commandes `/influence donner|retirer` et `/interregne edit`, et action du trône (§3, §4.4).

Les anciennes signatures à `UUID` sont **supprimées** à la fin du chantier, pas gardées en alias. Pendant l'implémentation, elles restent marquées `@Deprecated(forRemoval = true)` et délèguent à `ofPlayer` et `giveToColonyOf`, pour que chaque zone compile seule. Une dernière tâche les retire. Tout appel oublié, y compris ceux des arènes au merge, casse alors la compilation au lieu de créditer le mauvais compte en silence.

Les méthodes d'instance package-private (`credit`, `take`, `balance`, `of(Map)`) servent au test JUnit, comme sur la branche des arènes.

**Synchro.** `InfluenceSyncPayload` devient `(long influence, long delta, int colony)`, avec `colony = -1` sans colonie. Le client sait ainsi de quelle colonie le HUD parle (utile au hub, §4.3). `add` et `trySpend` l'envoient aux membres connectés (`onlineMembers`). Un joueur peut aussi changer de colonie (rang modifié, colonie quittée). Pour ce cas, `Politics.onServerTick` relit chaque minute la valeur de chaque joueur connecté et ne renvoie que ce qui a changé. Le suivi se fait dans `Map<UUID, Long> LAST_SENT` (delta 0, pas d'animation), qui retient aussi l'id de colonie envoyé. La connexion envoie la synchro **et** met `LAST_SENT` à jour. `LAST_SENT` est vidée pour le joueur sur `PlayerLoggedOutEvent`, et en entier sur `ServerStoppedEvent`. La table `MINUTES` voisine, qui a le même défaut aujourd'hui, est vidée aux mêmes endroits : même gestionnaire, deux lignes.

## 3. Sources, dépenses et règles

| Lieu | Aujourd'hui | Après |
|---|---|---|
| `Politics.rewardPresence` (l.114) | +1 au joueur | `giveToColonyOf`. Sans colonie : rien n'est crédité et le plafond quotidien n'est pas consommé (`addPresence` sauté) |
| `Tithe.deliver` (l.119) | au livreur | `add(colony.getID())`, avec la colonie déjà calculée par la méthode |
| `Tithe.tick` (l.155), dîme impayée | retiré au propriétaire | `remove(colony.getID())` ; message « … : la colonie perd N d'Influence » |
| `Edicts.favor` / `disgrace` | joueur | prennent un `IColony` ; proclamation « La colonie X reçoit la faveur impériale (+N d'Influence) » |
| `Diplomacy.settle`, victoire (l.338-341) | propriétaire du vainqueur | `add(winner.getID())`, toujours payée (plus de cas « sans propriétaire ») |
| `InfluenceSources.give` | propriétaire | `add(colony.getID())` ; ne renvoie `false` que si la colonie est `null` |
| `Diplomacy.declareWar` (l.185-198) | Influence du joueur | **L'ordre actuel est gardé : l'Influence est vérifiée avant tout débit du trésor.** La séquence est extraite dans `Diplomacy.payDeclaration(server, colony, cost, roadCost)` → refus ou `null` (public, testable) : 1) `Influence.get(colony) < cost` → refus « Déclarer la guerre coûte N d'Influence de votre colonie : il lui en manque. », sans rien débiter ; 2) `treasury.spend(colony, roadCost)` si une route est à tracer, sinon refus ; 3) `Influence.trySpend(colony, cost)`, et si par impossible il échoue, la route est remboursée au trésor (`treasury.deposit` ou équivalent) avant le refus |
| `Alliances.onAction` | `mayAct = EDIT_PERMISSIONS` pour tout | `mayAct(colony, player, action)` extrait et testable : `DECLARE_WAR` exige `Membership.isMember`, le reste est inchangé. Côté client, `HubDiplomacyPage` utilise la même règle pour activer le bouton. Refus de membre : message (§1) |
| `IntendanceDesk.canPay` / `charge` (l.244-265) | Influence du joueur, débitée après l'or | Colonie payée (`payload.colony`). `charge` (public pour le GameTest) : 1) `canPay` vérifie l'Influence de la colonie puis l'or disponible, sans rien débiter ; 2) `Influence.trySpend(colony, influenceFor(gold))` ; 3) `TreasuryPayment.pay`, et s'il échoue, l'Influence est rendue (`add`) avant le message de refus. Aucun chemin ne débite l'un sans l'autre. Message : « Il faut N d'Influence à votre colonie pour régler cela. » |
| `pvp/DeathRule` (l.127-130, l.246-249) | −`PVP_INFLUENCE_LOSS` au tué | **supprimé**, avec sa ligne du récap de mort. L'or porté tombe toujours |
| `Config.PVP_INFLUENCE_LOSS` | réglage | supprimé ; ligne `pvpInfluenceLoss` retirée de `mod/env/config/interregne-server.toml`. Les commentaires de `warDeclarationCost`, `crownsPerInfluence`, de la présence, de la faveur et de la pénalité de dîme passent à « la colonie » |
| `/influence` (l.185-200) | le tien + top 10 joueurs | « Influence de votre colonie (Nom) : N », ou « Vous n'appartenez à aucune colonie : pas d'Influence. », puis le top 10 des **colonies**. Le texte vient d'une fonction pure `Politics.rankingText(...)` |
| `/influence donner|retirer` | `<joueur>` | `<colonie>` : id entier comme `/commerce`, avec suggestions « id (nom) ». **L'id est validé** : `getColonyByWorld(id, server.overworld())` non nul, sinon erreur de commande « Aucune colonie n°N. » et rien n'est crédité |
| `/interregne edit faveur|disgrace` | `<joueur>` | `<colonie>` (id), même validation |
| `ColonyGone.purge` / `referenced` | — | `Influence.forget(id)` ; `colonyIds` ajouté à `referenced` pour les colonies supprimées serveur éteint |
| `IntendanceScenario` | crédite le payeur | crédite `colony.getID()` |

**Réserve d'une colonie qui disparaît.**
- **Colonie supprimée** : la réserve est perdue avec elle (`ColonyGone.purge`). C'est le choix simple et réversible demandé par les consignes de lancement. Il est posé en question (§9).
- **Colonie abandonnée** (« [abandoned] » chez MineColonies) : rien ne change. La réserve reste à la colonie, les membres restants la gardent, et elle figure au classement avec le nom de propriétaire que MineColonies affiche.

## 4. Affichage (client)

1. **HUD** (`InterregneHud`) : la même étoile violette, avec la valeur reçue (celle de la colonie). Pas de changement visuel. Il retient en plus l'id de colonie reçu (`InterregneHud.influenceColony()`). Sans colonie, il affiche 0, ce qui est exact.
2. **Infobulle des fenêtres** (`ParchmentScreen.walletHint`) : « Influence de votre colonie : N. », ou « Sans colonie, pas d'Influence. ». L'en-tête des fenêtres (`ColonyHubScreen` l.273, `ModuleScreen` l.179, qui passent par `walletHint`) parle donc explicitement de **votre** colonie, même quand le hub en affiche une autre. Leurs commentaires « The player's Influence » sont corrigés.
3. **Hub de colonie.** `IntendanceQuotePayload` et `DiplomacySyncPayload` reçoivent un champ `influence` : celle de la colonie **affichée**. Pour éviter une valeur figée après un gain ou une dépense d'un autre membre, la page lit `InterregneHud.influence()` (valeur vivante) **quand la colonie affichée est `InterregneHud.influenceColony()`**, et le champ de la charge utile sinon. C'est le cas courant : la synchro de l'Influence suffit, sans renvoyer les charges diplomatiques à chaque gain. Les autres changements :
   - `HubIntendancePage` (l.129, 286) et `HubDiplomacyPage` (l.190) passent par cette lecture ;
   - l'infobulle « l'Influence est la tienne » devient « … ; l'Influence est celle de votre colonie » ;
   - le manque affiché devient « N Influence de la colonie ».
   Le serveur revérifie toujours (§3) : une valeur périmée pour une colonie qui n'est pas celle du joueur ne fait qu'activer ou griser le bouton à tort, sans débit erroné.
4. **Trône** (`OpenThronePayload` + `ThroneScreen`) : la liste `standings` (id, nom, Influence) contient **toutes** les colonies de l'Overworld, triées (révision : l'ancienne conception la limitait au top 8, ce qui empêchait de viser une petite colonie). L'affichage et les cibles sont séparés :
   - pour tous, un bloc compact « Classement des colonies » montre les 8 premières et met en valeur la colonie du joueur (avec son rang si elle est hors du top 8) ;
   - pour les Intendants, les édits visent une colonie choisie par un sélecteur « ◀ Nom (✦ N) ▶ » qui parcourt **toute** la liste.

   Le champ texte reste pour le montant du trésor. `ThroneActionPayload.target` porte l'id de la colonie en texte. Côté serveur (`ThroneBlock`), l'id est lu par un `parse` protégé (`NumberFormatException` attrapée), puis résolu par `getColonyByWorld(id, server.overworld())`. Une valeur invalide ou inconnue donne un message « Colonie introuvable. », jamais d'exception ni de crédit.
5. **Tableau des Intendants** (`IntendantBoardBlock.picture`) : `Influence.get(server, colony.getID())`. La colonne propriétaire reste. Le tri était déjà fait par Influence. La javadoc de `OpenBoardPayload.ColonyRow.influence` (« the Influence its owner holds ») et celle de `BoardScreen` (l.22, « owner's Influence ») sont corrigées.
6. **Récap de guerre** (`WarRecapScreen`) : la tuile s'appelle « Influence de la colonie ».
7. **Données factices UiShot** (`UiScenarios`) : les constructeurs des charges utiles changées sont mis à jour, et les cibles `throne`, `throne-member`, `board`, `board-member`, `hud` et `hub` montrent des colonies. La cible `throne` reçoit au moins 10 colonies, pour montrer le top 8 et le sélecteur au-delà.

## 5. Fichiers touchés

Serveur : `politics/Influence.java` (réécrit), `politics/Membership.java` (nouveau), `Politics.java`, `Tithe.java`, `Edicts.java`, `Diplomacy.java`, `Alliances.java`, `InfluenceSources.java`, `ThroneBlock.java`, `IntendantBoardBlock.java`, `ColonyGone.java`, `colony/IntendanceDesk.java`, `pvp/DeathRule.java`, `Config.java`, `dev/IntendanceScenario.java`. (`economy/ImperialBank.java` n'est plus touché.)

Réseau : `network/InfluenceSyncPayload.java`, `IntendanceQuotePayload.java`, `DiplomacySyncPayload.java`, `OpenThronePayload.java`, `OpenBoardPayload.java` (javadoc). `ThroneActionPayload` garde sa forme.

Client : `client/hud/InterregneHud.java`, `client/ui/ParchmentScreen.java`, `client/hut/HubIntendancePage.java`, `HubDiplomacyPage.java`, `ColonyHubScreen.java` et `ModuleScreen.java` (commentaires), `client/blocks/ThroneScreen.java`, `BoardScreen.java` (javadoc), `client/war/WarRecapScreen.java`, `client/dev/UiScenarios.java`.

Tests :
- `dev/gametest/InfluenceSourcesTests.java` est adapté (les assertions portent sur les ids de colonie) ;
- `dev/gametest/InfluenceColonyTests.java` est nouveau ;
- `src/test/java/fr/kodistan/interregne/politics/InfluenceStoreTest.java` est nouveau ;
- `routes/AllianceRoadTest.java` a un constructeur de `DiplomacySyncPayload` à suivre.

Config et docs :
- `mod/env/config/interregne-server.toml` ;
- `mod/README.md` (l.67 : « l'Influence vient du joueur qui clique » → « de la colonie ») ;
- `mod/docs/plan-de-test-playtest.md` (A5, l.33 : « L'Influence de la colonie qui déclare baisse de 20, chez tous ses membres ; pas celle des autres colonies ») ;
- `mod/docs/boucle-de-jeu-colonies.md` (section « Sources d'Influence » : « va à la colonie », plus de perte en PvP) ;
- `mod/docs/hub-colonie.md` (l.33) ;
- `mod/docs/cite-imperiale-palais.md` (l.42 : classement par Influence de la colonie, classement au trône) ;
- `mod/docs/outils-de-test.md` (nouveaux tests) ;
- `docs/arene-pvp-et-progression.md` si elle cite la perte d'Influence à la mort.

## 6. Risques

- **Merge avec les arènes** : conflit sur `Influence.java`, `InterregneHud`, `DeathRule` (l'exclusion des arènes ajoutée là-bas et la perte d'Influence retirée ici touchent la même méthode) et `InfluenceTryRemoveTest`. Adaptation au merge :
  - `ArenaScoring:183` → `Influence.giveToColonyOf(server, player.getUUID(), earned, …)` ;
  - `ArenaScoring:275` → `giveToColonyOf(server, killer.getUUID(), …)` ;
  - `ArenaLoadout:394` → `trySpendFromColonyOf` ;
  - `ArenaLoadout:395/441` → `ofPlayer` ;
  - `InfluenceTryRemoveTest` → `InfluenceStoreTest` ;
  - clés de langue `arena.kit.refused.influence` à reformuler.
  Le rapport doit le dire.
- **Deux définitions de « la colonie du joueur »** : `Membership` pour l'Influence, `ImperialBank.colonyOf` (inchangée) pour l'or régional, les sièges et la réapparition. Elles ne divergent que pour un joueur membre de plusieurs colonies, hors Overworld, ou Neutre avec `ACCESS_HUTS` sans inscription. Le rapport le signale (question au §9).
- **Une colonie pour plusieurs membres** : la présence rapporte maintenant à la colonie N points par intervalle pour N membres connectés, donc une grande colonie gagne plus vite. Cet équilibrage est hors périmètre ; le rapport le signale.
- **Colonies hors Overworld** : `allowotherdimcolonies = true`. Une telle colonie n'a pas d'Influence (§1), mais aucune réserve n'est partagée ni effacée par erreur, puisque la clé n'est jamais calculée depuis une autre dimension.
- **Trône plus chargé** : le bloc de classement et le sélecteur doivent tenir à 3 échelles GUI sans troncature. C'est vérifié par UiShot + `LayoutProbe`.
- **Mort en PvP** : une fois `PVP_INFLUENCE_LOSS` et l'appel supprimés, aucun code de `pvp/` ne touche l'Influence. La preuve est donc **structurelle** (compilation + grep), pas comportementale, et le rapport le dit tel quel (§7).

## 7. Preuve de chaque critère de « fini »

Les GameTests utilisent les surcharges injectables (§1) avec des colonies factices. Les proxys `IPermissions` reproduisent le comportement relevé dans le bytecode de MineColonies 1.1.1041 : `getRank(UUID)` renvoie le rang Neutre pour un UUID non inscrit, et `getPlayers()` ne contient que les inscrits. Le rapport dit clairement que ces tests prouvent la logique de `Membership`, pas le `Permissions` réel. Si l'implémentation parvient à construire un vrai `com.minecolonies.core.colony.permissions.Permissions` (constructeur `Permissions(Colony)`) sans colonie complète, le test « inconnu + Neutre » l'utilise de préférence.

| Critère | Preuve |
|---|---|
| Deux membres d'une même colonie voient la même Influence | GameTest `InfluenceColonyTests.membersShareOneReserve` : colonie factice (propriétaire A, ami B inscrit). `ofPlayer(server, colonies, A) == ofPlayer(server, colonies, B)` après un crédit non nul, et `colonyOf(colonies, A) == colonyOf(colonies, B)` |
| Un gain de l'un se voit chez l'autre | `aGainOfOneShowsForTheOther` : `giveToColonyOf(server, colonies, A, 7)` renvoie 7, puis `ofPlayer(server, colonies, B)` a augmenté de 7 ; `onlineMembers([A, B, C], colonie)` (liste de `FakePlayer` passée en paramètre) contient A et B, pas C |
| Sans colonie : aucun gain, aucune dépense | `noColonyNoInfluence` : C absent de toutes les colonies factices → `giveToColonyOf` renvoie 0, aucun id créé dans le stockage, `trySpendFromColonyOf` renvoie false, `colonyOf` vaut null. Plus `unknownNeutralIsNotMember` : rang Neutre avec `ACCESS_HUTS`, D non inscrit → `isMember` faux ; D inscrit au rang Hostile → faux ; ami inscrit → vrai. Plus `refusalMessages` : les constantes de refus (§1) existent et parlent de la colonie |
| La mort en PvP ne retire plus d'Influence | **Preuve structurelle**, dite comme telle au rapport : `PVP_INFLUENCE_LOSS` n'existe plus (compilation), `grep -rn Influence mod/src/main/java/fr/kodistan/interregne/pvp` est vide, et la ligne Influence du récap de mort a disparu (relecture du diff) |
| Guerre et intendance débitent la colonie, un simple membre peut payer | `simpleMemberDeclaresWar` : `Alliances.mayAct(colonie, ami, DECLARE_WAR)` est vrai (faux pour un hostile ou un inconnu), puis `Diplomacy.payDeclaration` débite la colonie de `warDeclarationCost`. `warRefusedKeepsTreasury` : Influence insuffisante + route à tracer → refus, trésor de la colonie **inchangé**. `simpleMemberPaysIntendance` : un ami `FakePlayer` avec un trésor de colonie factice approvisionné → `IntendanceDesk.charge` débite `influenceFor(gold)` de la colonie et l'or. `intendanceRefusedKeepsBoth` : Influence insuffisante → ni or ni Influence débités |
| Le classement liste des colonies | `rankingListsColonies` : `Influence.ranking([3 colonies factices])` triées, colonie à 0 comprise ; `Politics.rankingText` contient les noms des colonies et aucun nom de joueur |
| Ids saisis validés | `badColonyIdIsRejected` : la fonction de validation partagée par les commandes et le trône (`Politics.resolveColony(server, String)` ou équivalent) renvoie null pour « abc », « 99999 » et « -1 », et le stockage reste vide |
| JUnit sur le stockage | `InfluenceStoreTest` : crédit, plancher à zéro, `take` tout ou rien, montant négatif refusé, aller-retour `save`/`load`, `forget` |
| UiShot à 3 échelles : c'est la colonie qui s'affiche | Un lancement client (verrou, client muet) avec les cibles `hud`, `block:throne`, `block:throne-member`, `block:board`, `block:board-member`, et `hub` en pages Intendance et Diplomatie, aux échelles GUI 2, 3 et 4. Lecture des planches, plus le rapport `LayoutProbe` sans débordement |
| Plus aucun texte « Influence personnelle » | `grep -rniE "la tienne|ton influence|ta influence|personnelle|il t'en reste|player's influence|owner's influence|its owner holds"` sur `mod/src/main` et `mod/README.md`, `mod/docs` (sans réponse attendue pour l'Influence), et relecture des chaînes modifiées (§3, §4) |
| fr et en | Chaînes françaises du Java ; aucune clé en/fr existante à changer (§0.3) |
| `checkEnv` OK, doc à jour, rapport | `./gradlew checkEnv` via le verrou, sans `PROBLÈME` ; docs du §5 ; rapport avec la note sur les arènes et le rappel « non testé en jeu par un humain » |

## 8. Critiques de la révision 1 : ce qui a été retenu

| Critique | Verdict | Changement |
|---|---|---|
| Rang Neutre : un inconnu devient membre (bloquant) | **Juste** (bytecode et `ImperialBank.java:55-57` relus) | `isMember` exige l'inscription et un rang non hostile (§0.5, §1) ; GameTest `unknownNeutralIsNotMember`. Le même défaut dans `ImperialBank` est posé en question au lieu d'être corrigé ici : la banque, les sièges et la réapparition sont hors périmètre |
| `colonyOf` toutes dimensions vs clés Overworld | **Juste** (`allowotherdimcolonies = true`) | Recherche limitée aux colonies de `server.overworld()` ; le réglage MineColonies est une question, pas une décision du chantier |
| Or de route débité avant le refus d'Influence (relevé deux fois) | **Juste** | `payDeclaration` vérifie l'Influence avant le trésor, avec remboursement de sécurité ; `IntendanceDesk.charge` débite l'Influence puis l'or, et rend l'Influence si l'or échoue ; deux GameTests de non-débit |
| GameTests vides avec des proxys non enregistrés (relevé deux fois) | **Juste** | Surcharges injectables (§1) ; `onlineMembers` prend la liste des joueurs en paramètre ; limite des proxys dite au §7 |
| Trône : sélecteur limité au top 8 | **Juste** | Liste complète pour les cibles, top 8 pour l'affichage (§4.4) |
| Id de colonie non validé | **Juste** | Parse protégé et colonie existante exigée aux points d'entrée ; GameTest `badColonyIdIsRejected`. Le stockage, lui, reste sans validation (§2) |
| Valeur d'Influence figée dans le hub (relevé deux fois) | **Juste** | Le HUD connaît l'id de sa colonie ; le hub lit la valeur vivante pour la colonie du joueur (§4.3). L'en-tête dit « votre colonie », ce qui est exact |
| `LAST_SENT` jamais vidée | **Juste** | Vidée à la déconnexion et à l'arrêt, mise à jour à la connexion ; `MINUTES` vidée au même endroit |
| Fichiers et docs oubliés au §5 (relevé deux fois) | **Juste** | `BoardScreen`, `OpenBoardPayload`, `ColonyHubScreen`, `ModuleScreen`, `mod/README.md`, `plan-de-test-playtest.md` ajoutés ; motifs ajoutés au grep du §7 |
| Refus silencieux pour un non-membre | **Juste** | Messages de refus (§1) |
| Délégation d'`ImperialBank.colonyOf` hors périmètre | **Juste** | Délégation abandonnée (§1, §6) |
| §0 promet des questions absentes ; note commitée dans `docs/` | **Juste pour la première partie** | Section §9 ajoutée. Pour la seconde, la révision a été demandée sur ce chemin et commitée ici : la question de la garder dans la PR est posée au §9 |
| Test de mort en PvP presque vide | **Juste** | Le GameTest comportemental est retiré ; la preuve est structurelle et dite comme telle (§6, §7) |

Aucune critique n'a été écartée comme fausse.

## 9. Questions pour Duncan

Aucune ne bloque l'implémentation : chaque fois, la conception prend l'option la plus étroite et réversible.

1. **Réserve d'une colonie supprimée** : elle est perdue avec la colonie. Faut-il plutôt la reverser (à une autre colonie, au trésor impérial) ?
2. **Rang pour la diplomatie** : seul le droit de **déclarer** la guerre est ouvert à tout membre. Faut-il aussi ouvrir la paix, la capitulation, les assauts et les alliances aux simples membres, ou les laisser au propriétaire et aux officiers ?
3. **Qui est membre** : propriétaire, officier, ami, et tout rang inscrit auquel le propriétaire a donné l'accès aux huttes. Les rangs Neutre et Hostile (par défaut) ne peuvent ni gagner ni dépenser l'Influence de la colonie. Est-ce la bonne frontière ?
4. **Joueur membre de plusieurs colonies** : sa colonie est celle dont il est propriétaire, sinon celle d'id le plus petit. Faut-il interdire l'appartenance multiple, ou choisir autrement (rang le plus élevé, dernière rejointe) ?
5. **Colonies hors Overworld** : le serveur les autorise (`allowotherdimcolonies = true`), mais elles n'auraient pas d'Influence, ni de guerre ni d'alliance, comme aujourd'hui. Faut-il passer ce réglage à `false` ?
6. **Banque impériale** : `ImperialBank.colonyOf` (or du HUD, sièges, réapparition, couleurs) considère comme membre un joueur inconnu si le rang Neutre a l'accès aux huttes. Faut-il le corriger dans un chantier à part ?
7. **Classement au trône** : le trône gagne un bloc « Classement des colonies » (top 8, votre colonie en valeur), et les édits visent une colonie au lieu d'un joueur. Cette présentation te convient-elle ?
8. **Présence** : une colonie de 4 joueurs connectés gagne 4 fois plus d'Influence de présence qu'un joueur seul. Faut-il un plafond par colonie (équilibrage hors périmètre de ce chantier) ?
9. **Cette note de conception** est commitée dans `docs/oneshot/`, donc elle partira dans la PR. Faut-il la garder dans le dépôt ou la retirer avant la PR ?
