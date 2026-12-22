# Conception — Route vers la citadelle + charrettes (`routes-citadelle`)

Branche `feature/routes-citadelle`, fiche `.claude/oneshot/routes-citadelle/fiche.md`. Document du concepteur (exploration en lecture seule, 2026-12-22). Chemins Java relatifs à `mod/src/main/java/fr/kodistan/interregne/`.

## 0. À lire d'abord : points où la fiche ne colle pas au code

1. **« Arrivée au bout du pont, côté campagne » contre « la route ne traverse pas les terres de la cité ».** Les terres protégées valent la zone de la cité (`CityZone` : enceinte, tours, barbacane, et le pont seulement de son départ aux murailles jusqu'à 75 % de sa longueur) **plus `cite.marge` = 120 blocs**, plus `RouteCite.BUFFER` = 8. `RouteCite.bridgeEnd` (déjà écrit, déjà utilisé par toute route dont un bout tombe dans les terres) place donc l'arrivée sur l'axe du pont, mais **environ 100 à 130 blocs au sud du bout réel du pont** (le test `RouteCiteTest` le chiffre : la boîte du pont finit vers z = 2235, la route s'arrête après 2235 + 120 + 8). Paver le reste toucherait le monde de Duncan, interdit. **Choix retenu (à confirmer)** : l'arrivée est `RouteCite.bridgeEnd`, premier bloc hors des terres sur l'axe du pont sud. La capture aérienne montrera l'écart entre la fin de la route et le pont ; c'est à Duncan de dire s'il l'accepte, s'il veut un chemin non destructif dans les terres (seulement la couche de surface, sans terrassement), ou une marge plus petite au sud.
2. **Le point 5 (départ à la porte de la muraille) existe déjà.** `RouteEnds.of` part de la porte de la muraille quand la ville en a une (`atGate`), sinon de la **porte de l'hôtel de ville** (`atDoor`), puis du bord du territoire (`atBorder`), et non du Relais comme le dit la fiche. On garde ce comportement (« comme aujourd'hui ») ; seuls des tests sont ajoutés. Partir du Relais quand il n'y a pas de muraille est une question.
3. **Portée.** Une ville peut être fondée à 3000 blocs du centre ; la fin des terres au sud est à environ 400 blocs du centre. Une ville au nord est donc à **environ 3400 blocs à vol d'oiseau de l'arrivée**, et sa route doit en plus contourner les terres. Monter la portée des seules routes impériales est sans contradiction, mais l'arpentage et le calcul coûtent plus cher (voir risques R1, R2).
4. **Jonction sur une route commerciale entre deux voisins.** Le registre (`RouteRegistry.pathBetween` / `extend`) ne sait suivre qu'une chaîne de branches qui mènent au même bout (même `pairB`). Rejoindre la route commerciale A–B pour aller à l'Empire demande un vrai graphe routier (A–B puis la route impériale de A). **Choix retenu (à confirmer)** : une nouvelle route impériale ne se greffe que sur une route qui mène déjà à l'Empire (route impériale d'une autre ville ou branche d'une telle route). Le long d'une route commerciale, le planificateur la suit déjà sans obstacle (`RouteRegistry.overlay`), mais le tronçon reste compté dans la nouvelle route.
5. **Porte sur une diagonale.** Une porte n'existe que sur un tronçon nord-sud ou est-ouest, sans tour dessus (`WallLayout.direction`). Pour « ajouter la porte au plus près », le jeu doit donc **modifier le tracé** : déplacer une tour, ou insérer deux points qui créent un court tronçon droit. Le tracé construit n'est plus exactement celui que le joueur a dessiné, il y a plus de tours, et le prix change. L'aperçu du planificateur doit montrer le tracé corrigé avant paiement.

## 1. Partie 1 : la route

### 1.1 Arrivée unique à la porte sud (`ImperialGate`, `MarketSites`)

- **Une seule destination quand le monde a une cité.** `ImperialGate.docks()` renvoie la **porte sud** comme destination unique dès que `RouteCite.zone(level)` n'est pas nulle. Pas de bloc posé : c'est un point enregistré. Les comptoirs `marche_imperial` (`MarketSites`) ne restent des destinations que dans un monde **sans** cité (SandboxV2, GameTests), pour ne casser ni `ImperialTradeTests` ni `RouteButtonTests`.
- **Pose unique au chargement.** Nouveau `commerce/PorteSudSeed` (sur le modèle d'`ImperialMarketSeed` et de `cite/sud/EnseigneEnchanteur`), lancé sur `ServerStartedEvent` (pas dans un `GameTestServer`). S'il y a une zone de cité et qu'aucun point n'est enregistré, il calcule `RouteCite.bridgeEnd(zone, CiteGarde.marge())`, prend le sol (`MOTION_BLOCKING_NO_LEAVES - 1`, chunk chargé) et l'enregistre dans `MarketSites` (nouveau champ `porteSud` : un long, plus 0 = aucun, sauvegardé). Le point ne bouge plus ensuite, même si `cite.marge` change ; une commande d'admin `/commerce empire porte [recalculer]` l'affiche ou le recalcule. Rien n'est écrit dans le monde : on ne touche pas à la cité (`cite_verrouillee.txt` reste intact).
- `ImperialGate.Dock` gagne un champ `porteSud` (booléen) pour l'interface (« Porte sud de la Cité impériale » au lieu de « Entrepôts de la Couronne ») et pour la carte du royaume (`KingdomMap`, `MapStatePayload` : un repère à la porte sud).
- Textes : `ImperialRoutes.fail` et `open` (« Entrepôts de la Couronne trop loin… ») deviennent « la porte sud de la Cité impériale » quand la destination est la porte. Aucun lieu nouveau inventé : « Cité impériale » et « porte sud » existent déjà dans le code et la mémoire.

### 1.2 Toute ville autorisée est joignable (`RoutePlanning`, `FondationLimites`)

- `FondationLimites.RAYON_ROYAUME_DEFAUT = 3000` devient la constante dont `Config.FONDATION_RAYON_ROYAUME` tire sa valeur par défaut. Le config peut être changé par un admin : le test lie les valeurs par défaut.
- `RoutePlanning.MAX_DISTANCE` (2600) reste pour les routes entre villes. Nouvelle constante `RoutePlanning.MAX_DISTANCE_IMPERIALE = 3800`, utilisée seulement par `ImperialRoutes.open` (nouvelle surcharge `study(..., maxDistance)`). La marge couvre 3000 + environ 400 (centre → fin des terres au sud) + 400.
- **Test JUnit `PorteeRouteImperialeTest`** (`routes/`) : sur la `CityZone` de `CitePlan.load()` placée en (0, 0), avec `MARGE` = valeur par défaut de `cite.marge`, il prend les quatre points à `RAYON_ROYAUME_DEFAUT` du centre (N, E, O, et S-E). Il vérifie que leur distance à `bridgeEnd` est au plus `MAX_DISTANCE_IMPERIALE`, et que `RoutePlanning.depasse(a, b, MAX_DISTANCE_IMPERIALE)` est faux (méthode pure extraite du test `distSqr` actuel).
- Le refus « trop loin » de l'interface (`RelaisStatePayload.Dock.TOO_FAR`, texte de `RelaisBody`) cite la portée impériale et non plus `MAX_DISTANCE`.
- Arpentage : la bande `RouteSurvey.halfWidth` plafonne à 256 ; le détour autour des terres (`RouteCite.detour`) s'ajoute déjà. `PLAN_BUDGET_MILLIS` (6 s) passe à 12 s pour les routes impériales seulement (paramètre de `Study`). Voir R1.

### 1.3 Jonction avec une route impériale existante (`RouteRegistry`, `ImperialRoutes`)

- **L'Empire devient un bout de route nommé.** Constante `RouteRegistry.EMPIRE = -1` (même valeur que `Contract.IMPERIAL`). `ImperialRoutes.open` construit son bout B avec `colony = EMPIRE` (aujourd'hui 0). Dans `RouteRegistry.joinable` / `joinRoads`, la condition `to <= 0` devient `to == 0`, pour qu'une nouvelle route vers l'Empire puisse se greffer sur une route dont `pairB == EMPIRE`. Le planificateur sait déjà finir sur une route existante (`RoutePlanner.joinMask`, `plan.joined`, `junction`), et `record` déjà retenir `joinRoad`/`joinAt`.
- **Chemin des caravanes.** `ImperialRoutes.complete` enregistre `registry.pathBetween(colony, EMPIRE)` (branche + route rejointe jusqu'à la porte) au lieu de `registry.path(dernière route)`. `pathBetween` / `extend` le font déjà pour une branche dont le `pairB` est commun.
- **Audit de -1 (obligatoire, liste à cocher dans le code)** : `colonyIds()` filtre déjà `id > 0` ; à vérifier : `forgetColony`, `Road.without`, `hooks`, `rehook`, `colonies(road)` et `RoadDesk` (nom des villes d'une route : afficher « Empire »), `AllianceRoad`, `WarRoad.warRoad`, `RoadDecay`, et tout `getColonyByWorld(colonyB)` (doit tolérer null). Les routes impériales déjà bâties (colony B = 0) ne sont pas migrées : pas de compatibilité de sauvegarde (mémoire `feedback-no-old-save-compat`).
- **Pas rebâti, pas repayé en double.** Un plan `joined` ne contient que la branche : seule la branche se construit. **Prix recommandé (à confirmer)** : une route qui se greffe coûte la moitié de `imperialRoadCost`. Le prix plein est payé avant l'étude (comme aujourd'hui), puis `imperialRoadJoinShare` (config, 0,5 par défaut) est rendu au trésor quand le plan revient `joined`, avec un message au joueur. Rien n'est versé à la ville qui a bâti le tronçon rejoint (à confirmer).
- **Usure.** Si la route rejointe disparaît (`decay`), `pathBetween` renvoie null : la caravane ne part pas, et le Relais affiche « route coupée » (état `Dock.FAILED` réutilisé, texte dédié).

### 1.4 Achat de caisses par la route (`Contracts`, `Contract`, `RelaisDesk`, `RelaisBody`)

- **Modèle.** Nouveau sens de contrat impérial : `seller = Contract.IMPERIAL`, `buyer = ville` (aujourd'hui la vente a `buyer = IMPERIAL`). `Contract.achatImperial()` = `seller == IMPERIAL`. Nouveaux champs sauvegardés : `phase` (`ALLER` à vide, `RETOUR` chargé) et `escrow` (déjà présent).
- **Commande.** `Contracts.buyImperial(player, server, buyer, porte, crate, quantity)`. Elle exige : être membre de la ville, Relais niveau 1 ou plus, route ouverte (`ImperialRoutes.pathOf`), quantité de 1 à `maxImperial()`, capacité du Relais, stock de l'Empire suffisant, entrepôt présent. Prix = `round(ImperialMarket.buyTotal(crate, q) × imperialBuyMarkup)`, avec `imperialBuyMarkup` = **1,5 par défaut (à confirmer)** : une brique à 60 au comptoir coûte 90 par la route. Le prix est payé tout de suite par `RegionalTreasury.spend` (banque régionale seule, pas la bourse). Le stock de l'Empire baisse **à la commande** : le prix est fixé et affiché, donc pas de surprise à l'arrivée.
- **Trajet aller-retour.** Phase `ALLER` : la caravane part de la ville à vide sur le chemin de la route. Arrivée à la porte : chargement, chemin inversé, `progress = 0`, phase `RETOUR`. Arrivée en ville : `deliver()` existant (range dans l'entrepôt, réessaie si plein, rebrousse chemin si l'entrepôt n'existe plus). `Contracts.tickImperial` gère les deux sens : `contract.imperial() || contract.achatImperial()` passe par la branche impériale du tick (pas d'alliance requise).
- **Pillage (à confirmer)** : à l'aller, la caravane ne porte rien, la commande est annulée et le prix rendu ; au retour, les caisses tombent au sol comme pour les autres caravanes (`DepotPillage` / code de mort existant), sans remboursement.
- **Interface (onglet « Empire » du Relais, `client/hut/RelaisBody.empire`)** : une fois la route ouverte, un sélecteur segmenté **Vendre | Acheter** en tête. Côté Acheter : type de caisse (segmenté), quantité (stepper, plafond `maxCrates`), une ligne « stock de l'Empire : N · au comptoir de la cité : X », puis **le prix dans le bouton** avec `kit.priceButton(..., "Acheter et faire venir", coût, trésor, raison)` (icônes pièces + chiffres, vert si payable ; sinon gris avec « avoir/coût » en rouge ; mémoire `feedback-price-in-button`). `RelaisStatePayload.Imperial` gagne `buyCurve` (base d'achat, élasticité, bornes, majoration), pour calculer le total côté client comme `estimate()` le fait pour la vente. Un test JUnit vérifie que le calcul client égale `buyTotal × majoration` du serveur.
- **Réseau** : `RelaisActionPayload.BUY_IMPERIAL` (nouvelle action), traitée dans `RelaisDesk` ; garde anti double-clic (`cite.shop.DoubleAchat.repete`) comme `MarketBlock`.
- **Commande d'admin / test** : `/commerce empire <ville> acheter <caisse> <n>` (à documenter dans `mod/docs/outils-de-test.md`, section 4 bis).
- **Ligne du contrat** dans l'onglet Contrats (`RelaisBody.row`) : « Achat à l'Empire · 3 × brique », avec le pourcentage et « aller » ou « retour ».

### 1.5 Départ à la porte de la muraille

Déjà fait (voir 0.2). À ajouter : un GameTest `RouteImperialeDepartTests` qui monte une ville factice avec muraille et porte (comme `RouteButtonTests`) et vérifie que `RouteEnds.of` vers la porte sud renvoie `gate >= 0` ; et sans muraille, la porte de l'hôtel de ville.

### 1.6 Muraille redessinée : porte automatique partout (`walls/WallLayout`, `Walls`, `client/walls/WallPlannerScreen`)

**Nouvelle fonction pure** `WallLayout.accommoder(points, closed, userGates, onRoad)` → `Accommodement(List<Point> points, List<Point> gates, List<String> notes)`, utilisée **au même endroit** par le serveur (`Walls.java` l. 125, à la place de `crossings` seul) et par l'aperçu du planificateur (`WallPlannerScreen` l. 602 et 1834), plus `dev/WallRoadScenario`. Pour chaque passage de route trouvé par `crossings` :

1. Si le milieu du passage peut porter une porte (tronçon droit, hors tour, calculé avec la **plus grande taille de tour de tous les niveaux**, `WallLevels.of(5).towerSize()`, pour que l'amélioration ne rende jamais une porte invalide), on garde la porte.
2. Sinon, si un point du tracé (tour) est à moins de `ROAD_CLEAR` de la route : on déplace ce point le long d'un de ses deux tronçons avec `offRoad` (déjà écrit pour l'éditeur), en essayant les deux voisins. On garde le premier déplacement qui rend le passage valide, sans croiser un autre passage.
3. Sinon (diagonale, coin trop serré) : on insère deux points `P1`, `P2` de part et d'autre du passage pour faire un tronçon droit (nord-sud ou est-ouest, l'axe le plus perpendiculaire à la route) de longueur `2 × GATE_HALF + 1 + 2 × demi-tour(niveau 5) + 2`, centré sur la route. Le tronçon est relié au tracé d'origine par les deux bouts.
4. On recalcule `crossings` sur le tracé modifié, au plus 3 tours. Ce qui reste impossible reste rouge, comme aujourd'hui (filet de sécurité, jamais de coupure silencieuse).

`Walls` vérifie `MAX_POINTS` **avant** l'accommodement (les points ajoutés ne comptent pas contre le joueur) et enregistre le tracé accommodé. Une amélioration de niveau relit ce tracé (`WallUpgradeTest` doit rester vert). L'aperçu montre les tours déplacées et les portes ajoutées avant le paiement, avec une ligne d'aide « Porte ajoutée sur la route » (texte court, sans troncature).

**Tests** (`WallRoadCrossingTest` étendu ; la règle `neverSilentlyCut` reste, et ces cas exigent en plus `!refused()` et `cut == 0`) :
- `roadThroughACornerIsRefused` devient `roadThroughACornerGetsAGate` (coin d'un anneau) ;
- route sur une tour au milieu d'un tronçon ;
- route en diagonale sur un tronçon diagonal (`roadAcrossADiagonalStretch` doit maintenant passer) ;
- route à 45° qui touche un coin ;
- deux routes proches (9 blocs) sur un coin ;
- deux routes de part et d'autre d'une même tour ;
- muraille ouverte dont le bout tombe sur la route ;
- muraille fermée dont la couture (point 0) est sur la route ;
- porte du joueur déjà près de la route : pas de doublon ;
- le tracé accommodé reste valide aux niveaux 1 à 5 (`WallLevels.of(n)`) ;
- idempotence : accommoder deux fois donne le même tracé ;
- l'accommodement ne déplace aucun point loin de la route (pas de tour déplacée de plus de `2 × ROAD_CLEAR + 4`).

Plus **un GameTest** `MurailleRouteTests` : une route enregistrée dans `RouteRegistry` sur sol plat, une muraille tracée par le chemin serveur (`Walls`, comme `WallRoadScenario`) avec un coin sur la route, chantier terminé. On vérifie qu'une porte `OK` couvre la route et qu'aucun bloc de muraille n'est sur l'axe de la route.

### 1.7 Tutoriel et message de blocage

- `tutorial/Parcours` : nouvel objectif `ROUTE_IMPERIALE` (« Ouvre la route impériale », « Depuis ton Relais commercial : tes caravanes vendent et achètent des caisses à l'Empire. »), une tâche action `ROUTE`, prérequis `MURAILLES` et `RELAIS`, dans l'ordre décidé : muraille, puis Relais, puis route. Le texte du `RELAIS` dit aussi « … et la route vers l'Empire ». Il n'y a ni récompense nouvelle ni lore : `TutorialRewards` reste tel quel sauf décision. Accroche serveur : `ImperialRoutes.complete` → `Tutorial.action(colony, null, Parcours.ROUTE)`. Côté client (`client/tutorial/conseils/Cartes`, `Acte1`, `Anchors`) : une ancre sur le bouton « Ouvrir la route impériale » de l'onglet Empire et un conseil cadré, sur le modèle de `muraille.construire`.
- **Message de blocage** : `region/CrateRequirements` l. 138 (« Caisses manquantes pour ce chantier : … ») et `client/hut/UpgradeOffer` (l. 76/93 « Il manque des caisses ») ajoutent un renvoi. Avec un Relais : « Achète-les au Relais commercial, onglet Empire. » Sans Relais : « Un Relais commercial permet de les acheter à l'Empire. » La carte du tuto « Améliore l'hôtel de ville » (`Cartes` l. 312, `suivi.raison()`) reprend la même phrase quand il manque des caisses. Vérification : grep « brique », « Caisses manquantes », « Il manque des caisses » après la modification.

## 2. Partie 2 : les charrettes (Icy's Better Horses 2.1.8)

Lu dans le jar (javap, `en_us.json`) :
- l'objet est `icys-better-horses:horse_cart_gear` (`HorseCartItem`) ; son type (`CartType.BUGGY` petit buggy, `CartType.WAGON` grand chariot) est rangé dans l'objet (`HorseCartItem.setType` / `storedType`) ;
- il se met dans le **harnais de la selle améliorée** (`bh_getGearContainer`, même emplacement que le harnais planeur) ; l'entité `HorseCartEntity` est créée par `HorseCartEntity.spawnFor(horse)` / `bindTo` ; l'état côté cheval tient dans `IHorseData.bh_hasCartGear`, `bh_getCartType`, `bh_mayUseLargeCart` et l'attachement `BhHorseAttachments.CART` ;
- le grand chariot est **réservé aux chevaux de trait** (`Refusal.DRAFT_ONLY`, « Only draft horses can pull the large cart ») ;
- le mod refuse de siffler ou de téléporter un cheval attelé (« Unhitch the cart before calling or teleporting this horse »). Comme `MontureSiffletMixin` **remplace** son sifflet, c'est notre `Montures.venir` qui doit refuser : il le fait déjà (`MontureEntites.attele`, l. 611), comme `partir`, `revendre` et `ranger`.

Première tâche de l'implémenteur : lire en bytecode (`javap -c`) le chemin d'attelage du mod (le clic droit du cheval avec l'objet, `HorseCartItem`, `CartRig.bind`), pour attacher par le même chemin et jamais à moitié.

### 2.1 Vente (grille)
- `resources/data/interregne/cite_shops/palefrenier.json` (le Sellier, déjà en grille) gagne deux offres : `horse_cart_gear` avec le type BUGGY, nommée « Charrette », et `horse_cart_gear` avec le type WAGON, nommée « Grand chariot », via `minecraft:item_name` et la donnée de type que lit `HorseCartItem` (format exact à reprendre du bytecode). **Prix recommandés (à confirmer)** : 250 et 600 Couronnes (pour repère, harnais planeur 300).
- `EcurieService.Sellier.detail` : le détail dépend du type (`HorseCartItem.storedType`), pas seulement du nom d'objet (les deux offres ont le même). Textes :
  - Charrette : « Se fixe à la selle améliorée : ton cheval la tire, avec des places et un coffre. Attelle-la chez le palefrenier avant de partir. Un cheval attelé ne vient pas quand tu siffles : dételle-le d'abord. »
  - Grand chariot : même texte, plus « Réservé aux chevaux de trait. »
- La fenêtre du Sellier n'existe qu'aux écuries de la cité. Pour les écuries de ville, voir 2.2.

### 2.2 Atteler depuis l'écran du palefrenier (`client/ecurie/BoxScreen`, `EcurieService`, `Montures`)
- La fiche d'un cheval (`BoxScreen.fiche`) gagne une rangée **Charrette** à trois choix : Aucune, Charrette, Grand chariot. Chaque tuile montre l'objet du mod. Un choix est actif si le joueur a l'objet dans son inventaire ; sinon la tuile propose de l'**acheter et l'atteler**, avec le prix dans le bouton (même règle de prix). Le Grand chariot est grisé avec la raison « Réservé aux chevaux de trait » si `bh_mayUseLargeCart` est faux (le client le sait par `EcurieStatePayload.Vue`, nouveau booléen `trait`). L'écran sert aux écuries impériales comme aux écuries de ville : `EcurieService.agir` et `actionVille` traitent la nouvelle action `ATTELER`.
- **Serveur** (`Montures.partir(..., CartType charrette)`) : après `preparer` et avant `addFreshEntity`, il prend un objet de ce type dans l'inventaire (ou débite l'achat), le met dans le harnais et crée la charrette par le chemin du mod. En cas de refus du mod (`switchRefusal`), il rend l'objet et affiche le message en français.
- **Ranger un cheval attelé (à confirmer, QoL)** : chez le palefrenier, « Ranger » dételle tout seul et rend la charrette au joueur, si son coffre est vide. Sinon le refus actuel reste, avec un texte plus clair. Le sifflet ne change pas : il refuse.
- Persistance : `MontureEntites.apparence` garde déjà `charrette` ; on garantit qu'aucune `HorseCartEntity` orpheline ne reste quand le cheval rentre au box (la retirer avec lui).
- Commande d'admin de test : `/ecurie atteler <joueur> charrette|chariot` (preuve en jeu sans clic).

### 2.3 Caravanes des marchands (`commerce/Contracts.showOrHide`, `CaravanEntities`)
- Quand le mod est là (`Montures.disponible()`), la marionnette n'est plus une mule : c'est un cheval de trait du mod (`MontureEntites.creer(race de trait)`, sans IA, silencieux, étiqueté `PUPPET_TAG`), qui tire un **Grand chariot** (même chemin d'attelage qu'en 2.2). Sans le mod, la mule d'aujourd'hui reste.
- L'UUID de la charrette est ajouté au contrat (non sauvegardé, comme `driver`). `removePuppet` la retire, et le nettoyage des orphelins la reconnaît par l'étiquette. La charrette est **invulnérable** (`setInvulnerable`), sinon `HorseCartEntity.hurt` → `breakIntoItems` ferait tomber une charrette gratuite. Le pillage reste la mort du cheval, comme celle de la mule aujourd'hui.
- `movePuppet` déplace le cheval. Si la charrette ne suit pas un cheval sans cavalier (`CartRig.freezeWhenUnridden`, à vérifier en bytecode), `movePuppet` place aussi la charrette derrière le cheval (`axleBehind` du type, lacet du cheval) : c'est le repli prévu, voir R6.
- `client/commerce/CaravanRenderers` : rien à changer pour la charrette, le moteur de rendu du mod la dessine. Conducteur et escorte restent tels quels.

## 3. Fichiers touchés (par vague, pour éviter les conflits)

| Vague | Lot | Fichiers |
|---|---|---|
| A (parallèle) | A1 murailles | `walls/WallLayout.java`, `walls/Walls.java`, `client/walls/WallPlannerScreen.java`, `dev/WallRoadScenario.java`, tests `walls/WallRoadCrossingTest.java` (+ nouveaux cas), `dev/gametest/MurailleRouteTests.java` |
| A (parallèle) | A2 porte sud, portée, jonction | `commerce/ImperialGate.java`, `commerce/PorteSudSeed.java` (nouveau), `region/MarketSites.java`, `commerce/ImperialRoutes.java`, `routes/RoutePlanning.java`, `routes/RouteRegistry.java` (EMPIRE, joinable), `routes/RoadDesk.java`, `colony/FondationLimites.java`, `Config.java` (section routes impériales), `commerce/KingdomMap.java`, `commerce/MapStatePayload.java`, `commerce/CommerceCommands.java` (`empire porte`), tests `routes/PorteeRouteImperialeTest.java`, GameTests `RouteImperialeDepartTests`, `ImperialJonctionTests` |
| B (après A2) | B1 achat | `commerce/Contract.java`, `commerce/Contracts.java`, `commerce/RelaisDesk.java`, `commerce/RelaisActionPayload.java`, `commerce/RelaisStatePayload.java`, `client/hut/RelaisBody.java`, `client/dev/UiScenarios.java`, `commerce/CommerceCommands.java` (`acheter`), `Config.java` (`imperialBuyMarkup`, `imperialRoadJoinShare`), GameTest `ImperialAchatTests`, JUnit `commerce/AchatImperialTest` |
| B (parallèle à B1) | B2 tuto + messages | `tutorial/Parcours.java`, `tutorial/Tutorial.java` (accroche), `client/tutorial/conseils/*`, `client/tutorial/Anchors.java`, `region/CrateRequirements.java`, `client/hut/UpgradeOffer.java` |
| B (parallèle) | B3 charrettes écurie | `ecurie/Montures.java`, `ecurie/MontureEntites.java`, `ecurie/EcurieService.java`, `ecurie/EcurieActionPayload.java`, `ecurie/EcurieStatePayload.java`, `client/ecurie/BoxScreen.java`, `client/ecurie/EcurieClient.java` (cibles UiShot), `resources/data/interregne/cite_shops/palefrenier.json`, `resources/assets/interregne/lang/fr_fr.json` si besoin, GameTest `EcurieCharretteTests` |
| C (après B1) | C1 caravanes en chariot | `commerce/Contracts.java` (partie marionnette), `commerce/Contract.java` (UUID charrette) |
| D | preuves | voir section 5 ; `mod/docs/outils-de-test.md` (commandes, cibles UiShot) |

`Contracts.java` est touché par B1 puis C1 : les deux lots se suivent. `Config.java` est touché par A2 et B1, dans deux sections distinctes.

## 4. Risques

- **R1, coût de l'étude** : une route de 3400 blocs qui contourne les terres arpente une bande jusqu'à 512 de large, plus la boîte de détour. Il faut compter plusieurs minutes de chargement de chunks (`RouteSurvey` : 48 en chargement, 8 ms par tick), et le planificateur peut dépasser son budget. Mesure : le banc hors ligne `RouteBench` sur un terrain plat de 3400 × 600 avec la zone de la cité ; si le plan échoue, budget de 12 s et gros pas. La jonction réduit le cas courant (les villes du nord se greffent sur une route déjà bâtie).
- **R2, chunks générés** : l'arpentage génère des chunks jamais visités (taille de la sauvegarde, Distant Horizons). C'est déjà le cas des routes actuelles, en plus long. À signaler à Duncan.
- **R3, pseudo-ville -1** : un endroit du registre qui suppose `colonyB > 0` ou appelle MineColonies avec -1. Mesure : la liste d'audit du 1.3 et un GameTest de jonction qui passe par `pathBetween`, `hooks`, `forgetColony` et `broadcast`.
- **R4, accommodement des murailles** : déplacer une tour peut créer un nouveau passage, ou faire sortir le tracé de la ville (`inColony`) ou d'un bâtiment (statut rouge). Mesure : au plus 3 tours, un rouge plutôt qu'une coupure, et les cas de test du 1.6. Le coût affiché doit être celui du tracé accommodé (client et serveur appellent la même fonction).
- **R5, attelage par code** : le mod peut supposer un joueur (`switchType(ServerPlayer, …)`, `attachChest(Player…)`). Mesure : lire le bytecode d'abord ; dans le pire cas, poser l'objet dans le harnais et laisser `CartRig.tick` créer la charrette (`syncCartEntity`).
- **R6, charrette d'une marionnette sans IA** : `CartRig.freezeWhenUnridden` peut figer la charrette. Repli : la placer nous-mêmes à chaque `movePuppet`. Sinon, mule gardée et question à Duncan.
- **R7, conversion des chevaux** : le mod convertit les chevaux existants. Une mule de caravane ne doit pas l'être ; un cheval de race du mod l'est déjà. À vérifier dans le GameTest des caravanes (le mod est chargé en GameTest : ligne `gametest icys-better-horses`).
- **R8, monde de test avec cité** : la preuve en jeu demande une `CityZone` enregistrée (`MusicSync.setCityZone`, faite par `CiteGenerator` ou `GardesPalais`). Il faut vérifier que la copie de `Cite_test_80` l'a (`/commerce empire porte` doit répondre). Sinon, prendre la copie de `Couronne_vacante` produite par `syncEnv` si elle existe, **jamais** celle de `mc-jouer`.
- **R9, conflits avec d'autres chantiers** : le tutoriel (refonte récente) et `RelaisBody` sont touchés par d'autres sessions. Petits diffs, sans réorganisation.

## 5. Preuve de chaque critère de « fini »

| Critère | Preuve |
|---|---|
| JUnit verts (routes, commerce, walls, ecurie) | `heavy.sh` → `./gradlew test --console=plain --tests 'fr.kodistan.interregne.routes*' --tests '…commerce*' --tests '…walls*' --tests '…ecurie*'` ; sortie Gradle gardée dans `.claude/oneshot/routes-citadelle/preuves/junit.txt`. Le compte de `WallRoadCrossingTest` passe de 17 à 28 cas ou plus ; `WallUpgradeTest` vert ; `PorteeRouteImperialeTest` ; `AchatImperialTest` (prix client = serveur, majoration). |
| GameTests sans nouveau rouge | Un passage `./gradlew runGameTestServer > run/gametest.log`, comparé à la liste rouge de `main` (ou de `jouer`) ; nouveaux : `MurailleRouteTests`, `RouteImperialeDepartTests`, `ImperialJonctionTests` (route greffée : payée à moitié, chemin complet jusqu'à la porte), `ImperialAchatTests` (commande payée au trésor, stock baissé, aller puis retour, caisses **dans l'entrepôt** de la ville, pillage aller remboursé, pillage retour sans remboursement, sauvegarde en cours de route), `EcurieCharretteTests` (atteler un cheval de trait au grand chariot, refus pour un autre cheval, sifflet refusé une fois attelé, rangement qui rend la charrette), caravane en chariot (marionnette + charrette créées puis retirées, charrette invulnérable). |
| Route impériale ouverte jusqu'à la porte sud, captures au sol et aériennes | Copie de `Cite_test_80` (voir R8) → RouteShot, avec `commands=` : `/playtest fonder Essai` à environ 900 blocs au sud-est de la porte, `/commerce relais <id> 1`, `/commerce tresor <id> 5000`, `/commerce empire <id> route`, `imperialRoadSeconds` abaissé dans le config du run, puis les poses : départ à la porte de la ville, milieu, arrivée sur l'axe du pont (au sol, face au nord), vue aérienne de toute la route et de son arrivée. Contact sheet dans `preuves/`. |
| Caravane d'achat livrée | `ImperialAchatTests` (caisses comptées dans l'entrepôt), plus en jeu la commande `/commerce empire <id> acheter brique 3` dans le même run RouteShot : ligne de log « [route impériale] achat livré » (ajoutée) et capture du chariot sur la route (`show=true`, pose près du point de passage). |
| Charrette attelée depuis l'écran du palefrenier | UiShot `screen=ecurie:charrette` (fiche du box avec la rangée Charrette : choix actif, achat possible, grand chariot grisé) à **1280x720@3** et 1920x1080@2, et `relais` voir ligne suivante ; capture en jeu : RouteShot ou PlayDriver avec `/ecurie atteler <joueur> chariot` sur un cheval de trait, pose de côté puis de trois quarts. |
| UI compacte, rien de coupé | Cibles UiShot nouvelles : `block:relais-empire-achat`, `-achat-pauvre`, `-achat-vide` (stock de l'Empire à 0), `-porte-sud` (onglet Empire avec la destination « Porte sud »), `-jonction`, `ecurie-charrette`, `ecurie-charrette-trait`, et `muraille` (aperçu avec une porte ajoutée), chacune à 1280x720@3 et à une seconde échelle. Revue des images par l'agent (troncature, chevauchement, prix dans le bouton). |
| `checkEnv` sans PROBLÈME | `heavy.sh` → `./gradlew checkEnv --console=plain`, sortie dans `preuves/checkenv.txt`. |

Rien de tout cela ne vaut un test en jeu par un humain : le rapport le dit.

## 6. Décisions recommandées, à confirmer par Duncan

1. Arrivée au premier bloc hors des terres sur l'axe du pont sud, sans rien construire dans les terres (écart d'environ 100 blocs avec le pont).
2. Destination unique « Porte sud de la Cité impériale » dans un monde qui a une cité ; les comptoirs `marche_imperial` ne servent plus de destination de route dans ce monde.
3. Achat payé par la banque régionale seule, majoration ×1,5 sur le prix du comptoir (brique à 60 → 90), prix fixé et stock retiré à la commande.
4. Caravane d'achat en aller-retour : pillée à l'aller → remboursée ; pillée au retour → caisses perdues, au sol.
5. Jonction seulement sur une route qui mène déjà à l'Empire ; la route greffée coûte 50 % ; rien n'est versé au bâtisseur du tronçon commun.
6. Sans muraille, la route part de la porte de l'hôtel de ville (comportement actuel), pas du Relais.
7. Le jeu modifie le tracé de la muraille (tour déplacée, tronçon droit ajouté) pour poser la porte ; l'aperçu le montre avant paiement.
8. Prix des charrettes : Charrette 250, Grand chariot 600 ; vente au Sellier (cité) et achat-attelage dans l'écran du palefrenier (cité et ville).
9. Ranger un cheval attelé chez le palefrenier le dételle et rend la charrette, si son coffre est vide.
10. Les caravanes de marchands deviennent un cheval de trait avec un grand chariot quand le mod de chevaux est là ; sinon la mule.
