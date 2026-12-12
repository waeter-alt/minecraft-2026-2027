# Conception : l'Influence appartient à la colonie (oneshot influence-colonie-1)

Rédigée le 2026-12-12 après exploration en lecture seule de `feature/influence-colonie` (partie de `origin/main` 278fa3cd) et de `feature/arenes-gameplay`. Référence : `.claude/oneshot/influence-colonie-1/fiche.md`.

## 0. À lire d'abord : écarts entre la fiche et le code

Aucun critère de « fini » n'est impossible. Cinq points s'écartent cependant de ce que la fiche suppose. Ils sont aussi posés en questions.

1. **Arènes : 4 appels, pas 2, plus un conflit certain.** Sur `feature/arenes-gameplay`, les gains sont bien en `ArenaScoring.java:183` et `:275`. S'y ajoutent un achat de kit payé en Influence, `ArenaLoadout.java:394` (`Influence.tryRemove(server, joueur, prix…)`), et une lecture en `ArenaLoadout.java:395` et `:441` (`Influence.get(server, joueur)`). Cette branche ajoute aussi `tryRemove`, `take`, `balance` et `of` à `politics/Influence.java`, avec le test JUnit `politics/InfluenceTryRemoveTest`. Elle modifie enfin `InterregneHud` et `DeathRule`. Le merge entrera donc en conflit sur `Influence.java`. L'API ci-dessous (§2) fournit un équivalent de chacun de ces appels, pour que l'adaptation reste mécanique.
2. **Le trône n'a aucun classement aujourd'hui.** `ThroneScreen` affiche la dîme, les édits (faveur ou disgrâce, visés par le **nom d'un joueur connecté**) et le trésor. Pour que le trône montre un classement des colonies (règle 3), il faut un bloc d'affichage nouveau. Proposition au §4.4 : un « Classement des colonies » compact, visible par tous. Les édits visent alors une colonie choisie dans ce classement. C'est un ajout d'UI que la fiche implique sans le décrire.
3. **Il n'existe pas de textes « en » à traduire.** Les textes joueurs touchés sont tous des chaînes françaises écrites en dur dans le Java. Les fichiers `lang/*.json` ne parlent d'Influence que pour les bannières « Étoile d'Influence ». Le critère « fr et en » se vérifie donc sur ces chaînes françaises. Seules les clés `interregne.arena.kit.refused.influence` de la branche des arènes auront une version en/fr à reformuler au merge.
4. **Le rang requis pour déclarer la guerre est vérifié deux fois.** `Alliances.onAction` (serveur) et `HubDiplomacyPage` (client) exigent `Action.EDIT_PERMISSIONS`, que seuls le propriétaire et les officiers ont par défaut, pour **toutes** les actions diplomatiques. La règle 5 ne nomme que la déclaration de guerre et l'intendance. La conception lève le rang pour la déclaration seulement : c'est le plus étroit et le plus réversible. On obtient alors une incohérence : un simple membre peut déclarer une guerre, mais pas y mettre fin (paix, capitulation) ni lancer d'assaut. La question est posée.
5. **« Membre de la colonie » n'a pas de définition unique dans le code.** `isColonyMember` de MineColonies est vrai pour **tout** joueur inscrit dans la colonie, y compris aux rangs « Hostile » et « Neutre » (bytecode : `players.containsKey(uuid)`). Avec une Influence commune et la règle 5, un joueur marqué hostile pourrait dépenser l'Influence de la colonie par l'Intendance. La conception retient la définition déjà utilisée par la banque et `ImperialBank.colonyOf` : un rang qui a `ACCESS_HUTS`, soit propriétaire, officier et ami par défaut (§1).

## 1. Identifier la colonie d'un joueur (règle 5)

Nouvelle classe **`politics/Membership.java`**, seule définition de « la colonie de ce joueur » :

- `isMember(IColony, UUID)` : `perms.hasPermission(perms.getRank(uuid), Action.ACCESS_HUTS)`. Elle marche hors ligne, ce qu'il faut pour les arènes et les commandes. Variante `isMember(IColony, Player)`.
- `colonyOf(Collection<IColony>, UUID)` : d'abord la colonie dont il est propriétaire, sinon celle où il est membre. En cas d'ex-aequo, l'id le plus petit l'emporte, pour un résultat déterministe. La fonction est pure et se teste avec des colonies factices (proxys, comme dans `InfluenceSourcesTests`).
- `colonyOf(MinecraftServer, UUID)` : même chose sur `IColonyManager.getAllColonies()`, **indépendamment de la dimension où se trouve le joueur**. L'actuel `ImperialBank.colonyOf(player)` cherche dans `player.level()` : il renverrait `null` dans une instance d'arène ou de donjon (dimensions de `PortalService`), et les gains d'arène seraient perdus.
- `onlineMembers(MinecraftServer, IColony)` : les joueurs connectés dont c'est la colonie. Ce sont les destinataires de la synchro.

`ImperialBank.colonyOf(ServerPlayer)` délègue désormais à `Membership.colonyOf(server, uuid)`, pour que l'or et l'Influence du HUD parlent de la même colonie. Le résultat ne change que dans les cas limites (joueur dans une autre dimension, membre de plusieurs colonies) : voir les risques (§6).

Les dépenses (`IntendanceDesk.onAction`, `Alliances.onAction` pour `DECLARE_WAR`) remplacent `isColonyMember` par `Membership.isMember`. Les autres usages de `isColonyMember` (notifications, récap de guerre, synchro diplomatie) ne bougent pas : hors périmètre.

## 2. Stockage : `politics/Influence.java` réécrit

`SavedData` sous le même nom `interregne_influence`. Une vieille sauvegarde n'est pas compatible, ce que la fiche accepte : le tag change de `points` à `colonies`, et l'ancien est ignoré. Le stockage passe à `Map<Integer, Long>` (id de colonie → points), jamais négatif. La clé est l'id entier, comme `Wars`, `Alliances`, `AllyAid` et `ColonyGone.purge` : toutes les colonies vivent dans l'Overworld (risque noté au §6).

API publique, statique comme aujourd'hui :

| Méthode | Rôle | Remplace |
|---|---|---|
| `get(server, int colony)` | réserve de la colonie | `get(server, UUID)` |
| `add(server, int colony, long amount, String reason)` → nouveau total | gain, ou retrait plafonné à zéro si le montant est négatif ; journalise ; synchro des membres connectés avec le delta | `add(server, UUID…)` |
| `remove(server, int colony, long amount, reason)` → retiré | retrait plafonné (disgrâce, dîme impayée) | `remove(server, UUID…)` |
| `trySpend(server, int colony, long amount, reason)` → boolean | dépense atomique, tout ou rien (guerre, intendance) | `tryRemove` des arènes |
| `ofPlayer(server, UUID)` | Influence de la colonie du joueur, 0 sans colonie | lecture des arènes |
| `giveToColonyOf(server, UUID player, amount, reason)` → crédité (0 sans colonie, gain perdu, règle 1) | **l'appel « donner à la colonie de ce joueur » des arènes** ; présence | `ArenaScoring:183/:275` |
| `trySpendFromColonyOf(server, UUID player, amount, reason)` → boolean | dépense par un joueur, refusée sans colonie | `ArenaLoadout:394` |
| `ranking(Collection<IColony>)` → `List<Standing(id, name, influence)>` | toutes les colonies, y compris à 0, triées par Influence décroissante puis par nom | `ranking(server)` |
| `forget(server, int colony)`, `colonyIds(server)` | nettoyage d'une colonie disparue | — |
| `sync(ServerPlayer)` | envoie la valeur de sa colonie (0 sans colonie) | idem |

Les anciennes signatures à `UUID` sont **supprimées** et non gardées en alias. Tout appel oublié, y compris ceux des arènes au merge, casse alors la compilation au lieu de créditer le mauvais compte en silence.

Les méthodes d'instance package-private (`credit`, `take`, `balance`, `of(Map)`) servent au test JUnit, comme sur la branche des arènes.

**Synchro.** `InfluenceSyncPayload(long influence, long delta)` garde sa forme. `add` et `trySpend` l'envoient à `Membership.onlineMembers`. Un joueur peut aussi changer de colonie (rang modifié, colonie quittée). Pour ce cas, `Politics.onServerTick` relit chaque minute la valeur de chaque joueur connecté et ne renvoie que ce qui a changé (`Map<UUID, Long> LAST_SENT`, delta 0, pas d'animation). La valeur est aussi envoyée à la connexion.

## 3. Sources, dépenses et règles

| Lieu | Aujourd'hui | Après |
|---|---|---|
| `Politics.rewardPresence` (l.114) | +1 au joueur | `giveToColonyOf`. Sans colonie : rien n'est crédité et le plafond quotidien n'est pas consommé (`addPresence` sauté) |
| `Tithe.deliver` (l.119) | au livreur | `add(colony.getID())`, avec la colonie déjà calculée par la méthode |
| `Tithe.tick` (l.155), dîme impayée | retiré au propriétaire | `remove(colony.getID())` ; message « … : la colonie perd N d'Influence » |
| `Edicts.favor` / `disgrace` | joueur | prennent un `IColony` ; proclamation « La colonie X reçoit la faveur impériale (+N d'Influence) » |
| `Diplomacy.settle`, victoire (l.338-341) | propriétaire du vainqueur | `add(winner.getID())`, toujours payée (plus de cas « sans propriétaire ») |
| `InfluenceSources.give` | propriétaire | `add(colony.getID())` ; ne renvoie `false` que si la colonie est `null` |
| `Diplomacy.declareWar` (l.186-198) | Influence du joueur | `trySpend(colony.getID(), cost)` après les contrôles de route et de trésor. Le refus devient « Déclarer la guerre coûte N d'Influence de votre colonie : il lui en manque. » La vérification et le débit sont regroupés dans `Diplomacy.chargeDeclaration(server, colony, cost)` (public, testable) |
| `Alliances.onAction` | `mayAct = EDIT_PERMISSIONS` pour tout | `mayAct(colony, player, action)` extrait et testable : `DECLARE_WAR` exige `Membership.isMember`, le reste est inchangé. Côté client, `HubDiplomacyPage` utilise la même règle pour activer le bouton |
| `IntendanceDesk.canPay` / `charge` (l.255-265) | Influence du joueur | colonie payée (`payload.colony`) : `trySpend(colony.getID())`. Messages : « Il faut N d'Influence à votre colonie pour régler cela. » `charge` devient public pour le GameTest |
| `pvp/DeathRule` (l.127-130, l.246-249) | −`PVP_INFLUENCE_LOSS` au tué | **supprimé**, avec sa ligne du récap de mort. L'or porté tombe toujours |
| `Config.PVP_INFLUENCE_LOSS` | réglage | supprimé ; ligne `pvpInfluenceLoss` retirée de `mod/env/config/interregne-server.toml`. Les commentaires de `warDeclarationCost`, `crownsPerInfluence`, de la présence, de la faveur et de la pénalité de dîme passent à « la colonie » |
| `/influence` (l.185-200) | le tien + top 10 joueurs | « Influence de votre colonie (Nom) : N », ou « Vous n'appartenez à aucune colonie : pas d'Influence. », puis le top 10 des **colonies**. Le texte vient d'une fonction pure `Politics.rankingText(...)` |
| `/influence donner|retirer` | `<joueur>` | `<colonie>` : id entier comme `/commerce`, avec suggestions « id (nom) » |
| `/interregne edit faveur|disgrace` | `<joueur>` | `<colonie>` (id) |
| `ColonyGone.purge` / `referenced` | — | `Influence.forget(id)` ; `colonyIds` ajouté à `referenced` pour les colonies supprimées serveur éteint |
| `IntendanceScenario` | crédite le payeur | crédite `colony.getID()` |

**Réserve d'une colonie qui disparaît.**
- **Colonie supprimée** : la réserve est perdue avec elle (`ColonyGone.purge`). C'est le choix simple et réversible demandé par les consignes de lancement. Il est posé en question.
- **Colonie abandonnée** (« [abandoned] » chez MineColonies) : rien ne change. La réserve reste à la colonie, les membres restants la gardent, et elle figure au classement avec le nom de propriétaire que MineColonies affiche.

## 4. Affichage (client)

1. **HUD** (`InterregneHud`) : la même étoile violette, avec la valeur reçue (celle de la colonie). Pas de changement visuel. Sans colonie, il affiche 0, ce qui est exact.
2. **Infobulle des fenêtres** (`ParchmentScreen.walletHint`) : « Influence de votre colonie : N. », ou « Sans colonie, pas d'Influence. »
3. **Hub de colonie.** `IntendanceQuotePayload` et `DiplomacySyncPayload` reçoivent un champ `influence` : celle de la colonie **affichée**, pas forcément celle du HUD si le joueur est membre de plusieurs colonies. Les autres changements :
   - `HubIntendancePage` (l.129, 286) et `HubDiplomacyPage` (l.190) lisent ce champ ;
   - l'infobulle « l'Influence est la tienne » devient « … ; l'Influence est celle de votre colonie » ;
   - le manque affiché devient « N Influence de la colonie ».
4. **Trône** (`OpenThronePayload` + `ThroneScreen`) : la liste `standings` (id, nom, Influence, top 8) s'ajoute. Pour tous, un bloc compact « Classement des colonies » met en valeur la colonie du joueur. Pour les Intendants, les édits visent une colonie choisie par un sélecteur « ◀ Nom (✦ N) ▶ » au lieu du nom de joueur. Le champ texte reste pour le montant du trésor. `ThroneActionPayload.target` porte l'id de la colonie en texte.
5. **Tableau des Intendants** (`IntendantBoardBlock.picture`) : `Influence.get(server, colony.getID())`. La colonne propriétaire reste. Le tri était déjà fait par Influence.
6. **Récap de guerre** (`WarRecapScreen`) : la tuile s'appelle « Influence de la colonie ».
7. **Données factices UiShot** (`UiScenarios`, `DevOverrides`) : les constructeurs des 4 charges utiles changées sont mis à jour (13 appels au total), et les cibles `throne`, `throne-member`, `board`, `board-member`, `hud` et `hub` montrent des colonies.

## 5. Fichiers touchés

Serveur : `politics/Influence.java` (réécrit), `politics/Membership.java` (nouveau), `Politics.java`, `Tithe.java`, `Edicts.java`, `Diplomacy.java`, `Alliances.java`, `InfluenceSources.java`, `ThroneBlock.java`, `IntendantBoardBlock.java`, `ColonyGone.java`, `colony/IntendanceDesk.java`, `economy/ImperialBank.java`, `pvp/DeathRule.java`, `Config.java`, `dev/IntendanceScenario.java`.

Réseau : `network/IntendanceQuotePayload.java`, `DiplomacySyncPayload.java`, `OpenThronePayload.java` (`ThroneActionPayload` garde sa forme).

Client : `client/hud/InterregneHud.java` (commentaires seulement), `client/ui/ParchmentScreen.java`, `client/hut/HubIntendancePage.java`, `HubDiplomacyPage.java`, `client/blocks/ThroneScreen.java`, `client/war/WarRecapScreen.java`, `client/dev/UiScenarios.java`.

Tests :
- `dev/gametest/InfluenceSourcesTests.java` est adapté (les assertions portent sur les ids de colonie) ;
- `dev/gametest/InfluenceColonyTests.java` est nouveau ;
- `src/test/java/fr/kodistan/interregne/politics/InfluenceStoreTest.java` est nouveau ;
- `routes/AllianceRoadTest.java` a un constructeur de `DiplomacySyncPayload` à suivre.

Config et docs :
- `mod/env/config/interregne-server.toml` ;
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
- **Changement de comportement de `ImperialBank.colonyOf`** (délégation) : l'or régional du HUD et le `Tithe` voient désormais la colonie du joueur, même hors Overworld. C'est voulu, mais il faut le vérifier en GameTest (EconomyTests) et au passage complet.
- **Une colonie pour plusieurs membres** : la présence rapporte maintenant à la colonie N points par intervalle pour N membres connectés, donc une grande colonie gagne plus vite. Cet équilibrage est hors périmètre ; le rapport le signale.
- **Id de colonie dans l'Overworld seulement** : une colonie fondée dans une autre dimension pourrait avoir le même id qu'une colonie de l'Overworld. Ce choix est cohérent avec `Wars` et `Alliances`, et le jeu n'en fonde pas ailleurs.
- **Trône plus chargé** : le bloc de classement doit tenir à 3 échelles GUI sans troncature. C'est vérifié par UiShot + `LayoutProbe`.
- **GameTest de mort en PvP** : `DeathRule.onDeath` avec des `FakePlayer` déplace l'inventaire et lâche les pièces. Si un `FakePlayer` est exclu par la règle, on tombe sur une preuve par la source (aucune référence à `Influence` dans `pvp/`) plus un GameTest sur la seule ligne de récap.

## 7. Preuve de chaque critère de « fini »

| Critère | Preuve |
|---|---|
| Deux membres d'une même colonie voient la même Influence | GameTest `InfluenceColonyTests.membersShareOneReserve` : colonie factice (proxy `IPermissions` : propriétaire A, ami B, rang `Rank` construit avec `ACCESS_HUTS`). `ofPlayer(A) == ofPlayer(B)`, et `onlineMembers`/`colonyOf` les rattachent tous deux à la même colonie |
| Un gain de l'un se voit chez l'autre | `aGainOfOneShowsForTheOther` : `giveToColonyOf(A, 7)` → `ofPlayer(B)` vaut +7 ; la liste des destinataires de la synchro contient A et B |
| Sans colonie : aucun gain, aucune dépense | `noColonyNoInfluence` : `giveToColonyOf(C sans colonie)` renvoie 0 et le stockage reste inchangé ; `trySpendFromColonyOf(C)` renvoie false ; `Membership.colonyOf` vaut null |
| La mort en PvP ne retire plus d'Influence | `pvpDeathKeepsInfluence` : réserve semée, `DeathRule.onDeath` avec un tueur `FakePlayer` → réserve et stockage identiques, et le récap ne contient pas « Influence ». `PVP_INFLUENCE_LOSS` absent (compilation) |
| Guerre et intendance débitent la colonie, un simple membre peut payer | `simpleMemberDeclaresWar` : `Alliances.mayAct(colonie, ami, DECLARE_WAR)` est vrai (faux pour un hostile), puis `Diplomacy.chargeDeclaration` débite la colonie de `warDeclarationCost`. `simpleMemberPaysIntendance` : un ami `FakePlayer` avec un trésor de colonie factice approvisionné → `IntendanceDesk.charge` débite `influenceFor(gold)` de la colonie |
| Le classement liste des colonies | `rankingListsColonies` : `Influence.ranking([3 colonies factices])` triées, colonie à 0 comprise ; `Politics.rankingText` contient les noms des colonies et aucun nom de joueur |
| JUnit sur le stockage | `InfluenceStoreTest` : crédit, plancher à zéro, `take` tout ou rien, montant négatif refusé, aller-retour `save`/`load`, `forget` |
| UiShot à 3 échelles : c'est la colonie qui s'affiche | Un seul lancement client (verrou, client muet) avec les cibles `hud`, `block:throne`, `block:throne-member`, `block:board`, `block:board-member`, et `hub` en pages Intendance et Diplomatie, aux échelles GUI 2, 3 et 4. Lecture des planches, plus le rapport `LayoutProbe` sans débordement |
| Plus aucun texte « Influence personnelle » | `grep -rniE "la tienne|ton influence|ta influence|personnelle|il t'en reste"` sur `mod/src/main` (sans réponse attendue pour l'Influence), et relecture des chaînes modifiées (§3, §4) |
| fr et en | Chaînes françaises du Java ; aucune clé en/fr existante à changer (§0.3) |
| `checkEnv` OK, doc à jour, rapport | `./gradlew checkEnv` via le verrou, sans `PROBLÈME` ; docs du §5 ; rapport avec la note sur les arènes et le rappel « non testé en jeu par un humain » |

Ordre de travail proposé :
1. Stockage, `Membership` et JUnit.
2. Sources et dépenses côté serveur, puis GameTests.
3. Charges utiles et client, puis UiShot.
4. Config, docs, `checkEnv`.

Preuve ciblée à chaque vague (`compileJava`, `test --tests 'fr.kodistan.interregne.politics*'`, un passage de GameTests), puis le contrôle complet à la fin.
