# Tutoriel n°1 : document de conception

Chantier `tutoriel-1`, branche `feature/tutoriel`, base `278fa3cd` (origin/main du 2026-12-12). Référence : `.claude/oneshot/tutoriel-1/fiche.md`.
Ce document a été écrit après une lecture seule du code. Aucune tâche lourde n'a été lancée.
**Révision 1 (2026-12-12)** : deux relectures critiques (conformité, robustesse) ont été intégrées. Le détail de ce qui a été retenu ou écarté, critique par critique, est en section 10. Les passages modifiés sont marqués « (rév. 1) ».

---

## 0. Ce que la fiche demande et que le code de `main` ne permet pas (à lire d'abord)

Points où un critère de la fiche est impossible, ou ambigu, face à ce qui est sur `main`. Aucun n'est contourné en silence. Chacun est repris dans les questions du résultat.

1. **« Hub de l'hôtel de ville : onglets, recherche, Intendance » : il n'y a pas de recherche sur `main`.**
   L'Université a été retirée. `ResearchManagerMixin` neutralise les recherches, et le menu de recherche promis dans l'hôtel de ville (mémoire `townhall-unlocks-and-research`) n'a jamais été construit. Le hub (`ColonyHubScreen`) a ces pages : Vue d'ensemble, Bâtiments, Citoyens, Intendance, Murailles, Diplomatie. Il a aussi ces outils : Carte, Statistiques, Réglages, Permissions, Apparence. Il n'a ni recherche ni champ de recherche.
   Le tuto du hub couvrira donc les onglets et l'Intendance. L'étape « recherche » n'est pas construite. Elle s'ajoutera dans le même moteur (une étape de guide de plus) quand le menu existera.

2. **« GameTest par étape, validée sur la vraie action » : le serveur de GameTests n'a aucune colonie MineColonies** (`outils-de-test.md` §2, et tous les tests existants travaillent sur des colonies de remplacement `Proxy`).
   Les GameTests valident donc chaque étape à partir du **point d'entrée réel de l'événement** :
   - pour une construction, un vrai `BuildingConstructionModEvent` posté sur le bus de MineColonies, comme le fait `InstantBuilder.complete` ;
   - pour une visite ou un tuto de première ouverture, `Tutorial.handle(joueur, colonie, action)`, le point d'entrée appelé par le gestionnaire de paquet une fois la colonie résolue (rév. 1, voir 5.3) ;
   - pour la Récolte et les Filons, le crochet appelé par `DepotCollect` et `MineCollect`.
   La chaîne complète (vrai chantier `InstantBuilder`, vrai `DepotCollect.onAction`, vrai `MineCollect.onAction`, sur une vraie colonie) est prouvée à part, par un scénario `tutoriel` sur `runServer`. C'est la seule façon d'avoir une vraie colonie sans client. Je le signale comme un écart de forme : ce sont deux preuves complémentaires, pas une seule.

3. **« Monde de test déposé dans les saves » : quelles saves ?**
   La règle du lancement interdit d'écrire dans le dépôt principal, sauf `.claude/testing.flag`. Le monde sera donc déposé dans `mod/run/client/saves/Tuto_premiere_connexion/` **du worktree**. Le client du worktree peut l'ouvrir tel quel. Le copier dans les saves du client de Duncan (dépôt principal) demande son accord ou celui du manager.

4. **Arbre de compétences : « comment gagner de l'XP ».**
   Sur `main`, les points de Puffish Skills viennent de `kill_entity` (`docs/arene-pvp-et-progression.md`, l.81). Le système d'XP maison est sur `feature/rpg-sorts-xp`, qui n'est pas mergée. Le texte du tuto décrira `main` : on gagne de l'XP en battant des créatures. Ce texte sera faux dès que le RPG sera mergé. Il est donc marqué « à revoir au merge du RPG » dans le code et dans `mod/docs/tutoriel.md`.

5. **Nudge vers la cité impériale : la direction n'existe que si la cité est connue du monde.** (rév. 1)
   La position vient de `CityZone`, déjà synchronisée au client pour la musique (`ClientMusic.setCityZone`). C'est la **zone musicale** de la cité : elle n'est posée que par `/interregne musique cite definir` (ou sa variante à rayon, `CityMusicCommands`), pas par la seule génération de la cité. Un monde neuf (dont le monde de test du tuto) n'a donc pas de direction connue tant que cette zone n'est pas définie. Dans ce cas, le message donne envie d'y aller sans donner de direction. On n'invente aucune géographie (`feedback-no-invented-lore`). Le monde de prod devra avoir sa zone définie : le rapport le rappellera.

6. **« 3 échelles GUI dont la plus petite » : lecture ambiguë.**
   La configuration la plus serrée du projet est `1553x1011@4` (celle de Duncan). L'échelle la plus petite au sens strict est `@1`. Les captures couvriront les deux lectures : `1553x1011@4`, `1553x1011@2`, `854x480@2` (le trio par défaut d'UiShot) et `1553x1011@1`.

---

## 1. Vue d'ensemble

Trois couches, de la plus générale à la plus spécifique :

```
           SERVEUR (vérité)                                   CLIENT (guidage)
┌─────────────────────────────────────┐        ┌──────────────────────────────────────────────┐
│ tutorial/Parcours      (étapes, pur)│        │ client/tutorial/ClientTutorial (état synchro)│
│ tutorial/TutorialData  (SavedData)  │ sync → │ client/tutorial/Guides  (sous-étapes d'écran)│
│ tutorial/Tutorial      (façade,     │        │ client/tutorial/Anchors (cibles du cadre)    │
│                         événements) │ ← act. │ client/tutorial/Overlay (projecteur, bulle,  │
│ tutorial/TutorialRewards            │        │                          flèches de menu)    │
│ tutorial/TutorialSpeed              │        │ client/tutorial/WorldArrows (flèche 3D)      │
│ tutorial/TutorialHooks (chantier 2) │        │ client/tutorial/TutorialHud (carte + bord)   │
└─────────────────────────────────────┘        │ client/tutorial/TutorialScreen (page du hub) │
                                               └──────────────────────────────────────────────┘
```

- **Le serveur décide de ce qui est fait.** Une étape du parcours se valide sur un événement serveur réel (construction finie, encaissement de la Récolte, ramassage des Filons) ou sur une visite signalée par le client (ouverture du hub, d'une fenêtre). Son état est stocké par colonie (constructions, actions) et par joueur (visites, tutos de première ouverture, tuto passé).
- **Le client montre comment le faire.** Il dérive de l'état synchronisé l'étape en cours, puis, écran par écran, la sous-étape à guider (« ouvre le catalogue », « choisis l'Entrepôt », « Placer », « Valider la construction »). Ces sous-étapes ne sont que de l'aide : elles avancent sur l'action réelle du joueur (écran ouvert, carte choisie, mode construction actif…), jamais sur un bouton « Suivant ».

Il n'y a aucun bouton « Suivant » nulle part. Les seuls contrôles propres au tuto sont « Passer le tuto » (dans la bulle et dans la page du hub) et « Reprendre / Rejouer » (dans la page du hub).

---

## 2. Le parcours de la colonie (lot 2)

### 2.1 Étapes

Chaque étape a un **objectif de colonie** (facultatif), validé une fois pour toute la colonie, et une **visite** (facultative), validée par chaque joueur. Pour un joueur, une étape est faite quand l'objectif de colonie est atteint **et** que sa visite à lui est faite. L'étape en cours d'un joueur est la première étape qui n'est pas faite pour lui.

| n° | Id | Objectif de colonie (serveur) | Visite par joueur (client → serveur) | Cible des flèches dans le monde |
|---|---|---|---|---|
| 1 | `hotel_de_ville` | `townhall` construit niveau ≥ 1 | — | aucune : le joueur pose l'hôtel de ville où il est. Guidage par le catalogue et le mode construction |
| 2 | `hub` | — | parcours du hub : cliquer « Bâtiments », puis « Intendance ». **Acceptée dès que le chantier de l'hôtel de ville est lancé** (rév. 1, voir 2.6) | au-dessus de l'hôtel de ville |
| 3 | `entrepot` | `warehouse` niveau ≥ 1 | — | hôtel de ville (« pose-le près de l'hôtel de ville ») |
| 4 | `depot` | `depot_regional` niveau ≥ 1 | — | hôtel de ville |
| 5 | `recolte` | premier encaissement au Dépôt, **avec la Récolte ou sans** (`COMPTOIR_CASH_BONUS` ou `COMPTOIR_CASH`, au moins une caisse envoyée) (rév. 1, voir 2.7) | ouvrir la fenêtre du Dépôt (pour un joueur qui n'a pas fait l'encaissement) | au-dessus du Dépôt |
| 6 | `banque` | `banque_regionale` niveau ≥ 1 | — | hôtel de ville |
| 7 | `mine` | `mine_couronnes` niveau ≥ 1 | — | hôtel de ville |
| 8 | `filons` | premier ramassage avec les Filons (`COLLECT_BONUS`, montant > 0) | ouvrir la fenêtre de la Mine | au-dessus de la Mine |
| 9 | `residence` | `residence` niveau ≥ 1 | — | hôtel de ville |
| 10 | `restaurant` | `cook` niveau ≥ 1 | — | hôtel de ville |
| 11 | `ferme` | `farmer` niveau ≥ 1 | — | hôtel de ville |
| 12 | `bucheron` | `lumberjack` niveau ≥ 1 | — | hôtel de ville |
| 13 | `poulailler` | `chickenherder` niveau ≥ 1 | — | hôtel de ville |
| 14 | `hotel_de_ville_2` | `townhall` niveau ≥ 2 | — | au-dessus de l'hôtel de ville |
| 15 | `fin` | — | message de fin affiché 10 s, ou fermé (voir 2.5) | aucune |

**Ordre fixe (rév. 1).** La première version groupait Résidence, Restaurant, Ferme, Bûcheron et Poulailler en une étape « dans l'ordre que le joueur veut ». C'était un écart à la fiche (« Ordre fixe », décision de Duncan) : ce sont maintenant cinq étapes, dans l'ordre de la fiche. Le parcours compte donc **15 étapes**. « Ordre fixe » veut dire que le **guidage** suit cet ordre (carte HUD, flèches, sous-étapes du catalogue). On n'empêche pas pour autant le joueur de construire un autre bâtiment : un objectif atteint en avance est coché tout de suite (et récompensé, et accéléré, voir 2.3), et le guidage le saute quand il y arrive.

Pour la visite des étapes 5 et 8 : celui qui fait la Récolte ou les Filons a aussi fait la visite. Un 2ᵉ joueur, pour qui l'objectif de colonie est déjà atteint, n'a qu'à ouvrir la fenêtre du Dépôt (ou de la Mine) pour voir la visite guidée du bouton « Récolter » (ou « Ramasser »). Cela suit la décision de la fiche : un 2ᵉ joueur ne refait pas les constructions, mais il a les visites des menus.

Une étape dont l'objectif est déjà atteint quand le joueur y arrive (bâtiment construit hors tuto, ou par un autre membre) est validée sans attendre. Au premier passage du serveur sur une colonie qu'il ne connaît pas encore, il relit les bâtiments existants de la colonie (`IColony.getBuildingManager()`) et coche les objectifs déjà atteints. Conséquence : une colonie déjà au niveau 2 d'hôtel de ville (SandboxV2, ColoniesV2…) n'a plus que des visites à faire. Ses récompenses ne sont jamais versées pour des constructions faites avant le tuto (voir 2.4).

### 2.2 Quelle colonie pour un joueur

- Avant d'avoir une colonie, le joueur est à l'étape 1. Cet état est purement joueur : rien n'est stocké côté colonie. (rév. 1) Le texte de l'étape 1 sans colonie couvre les deux cas : « Fonde ta colonie avec la baguette de construction, ou demande à un ami de t'ajouter à la sienne (hub → Permissions) ». Un joueur venu rejoindre un ami n'est donc pas poussé à fonder (voir aussi la question sur ce point).
- Colonie de référence d'un joueur : celle dont il est propriétaire (`IColonyManager.getIColonyByOwner`). Sinon, la première colonie dont il est membre (`Permissions`), par ordre de numéro.
- **Changement de colonie de référence (rév. 1).** MineColonies n'a aucun événement de permission : être ajouté dans Permissions ne prévient personne. `Tutorial` recalcule donc la colonie de référence de chaque joueur connecté **toutes les 100 ticks** (`ServerTickEvent.Post` ; quelques joueurs, une recherche dans la liste des colonies : coût négligeable), et aussi à la connexion, au changement de dimension et sur chaque événement de colonie reçu. Si elle a changé, il renvoie `TutorialSyncPayload`. Un joueur ajouté dans une colonie voit donc son tuto passer à l'étape de cette colonie en 5 s au plus, sans se reconnecter.
- **Numéro de colonie réutilisé (rév. 1).** MineColonies redonne le numéro d'une colonie supprimée (`ColonyList.nullIndices`) : la clé `dimension|numéro` ne suffit pas à reconnaître une colonie. Donc :
  - `ColonyDeletedModEvent` (déjà écouté par `politics/ColonyGone`) **efface** l'entrée de la colonie dans `TutorialData` ;
  - `ColonyCreatedModEvent` (déjà utilisé par `ColonyColors`) **remet à zéro** l'entrée : on n'hérite jamais d'un état laissé là, même si l'effacement a été manqué (crash) ;
  - en plus, l'entrée garde un repère de création de la colonie (jour de création si l'API le donne, sinon UUID du propriétaire à la création) : s'il ne correspond plus au premier accès, l'entrée est remise à zéro. Le repère exact se choisit à l'implémentation, après lecture de l'API, et il est documenté dans `mod/docs/tutoriel.md`.

### 2.3 Accélération des premières constructions

**Facteur proposé : ×4** (la durée est divisée par 4, arrondie au-dessus, minimum 5 s).

- Durées actuelles (`interregne-server.toml`) : niveau 1 = 30 s, niveau 2 = 52 s. Le parcours compte 10 constructions de niveau 1 (hôtel de ville, Entrepôt, Dépôt, Banque, Mine, et les 5 de base) et l'hôtel de ville niveau 2, soit 10 × 30 + 52 = **352 s d'attente** (rév. 1 : la première version en comptait 9 par erreur), près de 6 min sur un parcours visé de 15 min.
- Avec ×4 : 10 × 8 + 13 = **93 s**. Le spectacle du chantier (blocs qui volent, barre de progression) reste visible 8 s, ce qui suffit pour comprendre qu'on construit. À ×6 ou plus, le chantier ne durerait que 5 s : le joueur ne verrait plus le spectacle et n'apprendrait pas que les vraies constructions prennent du temps.
- **Ce qui est accéléré :** seul un ordre de construction ou d'amélioration (type d'ordre `BUILD` ou `UPGRADE` ; ni réparation, ni démolition, ni décoration) qui correspond à un objectif de colonie **pas encore atteint** du parcours : même type de bâtiment, même niveau visé. Par exemple, le premier Entrepôt niveau 1. Un deuxième Entrepôt, ou un Entrepôt niveau 2, n'est pas accéléré. Une fois le parcours de la colonie fini, plus rien n'est accéléré.
- Passer le tuto (5.2) n'arrête pas l'accélération des objectifs de la colonie : elle est attachée à la colonie, pas au joueur. Cela évite qu'un joueur qui passe le tuto pénalise ses co-équipiers qui le suivent.
- **Où :** `TutorialSpeed.seconds(IColony, IServerWorkOrder, int base)` est appelée dans le constructeur de `ConstructionSite` (`durationTicks`) et dans le message « Chantier lancé (durée …) » d'`InstantBuilder.proceed`. Côté client, **toute** durée de chantier affichée passe par la même fonction pure `TutorialSpeed.apply(base, accéléré)` (rév. 1 : liste complétée, établie par `grep secondsForLevel` dans `client/`) :
  - le catalogue (`CatalogueScreen` l.899) ;
  - la fenêtre de hutte (`HutScreen` l.1305, `UpgradeOffer`) ;
  - la vue d'ensemble du hub, « encore X environ » pendant le chantier de l'hôtel de ville (`HubOverviewPage` l.268) : aux étapes 1 et 14, elle annoncerait sinon 30 s ou 52 s pour un chantier de 8 s ou 13 s ;
  - la fenêtre de prix de construction de MineColonies (`BuildWindowPricing` l.105, appelée par un mixin).
  La tâche qui fait ce passage relance le même `grep` et n'en laisse aucun. Le drapeau « accéléré » vient du paquet de synchronisation : la liste des (bâtiment, niveau) encore accélérés pour la colonie du joueur. Sans ce passage, le catalogue annoncerait 30 s pour un chantier de 8 s.

### 2.4 Récompenses

Elles sont versées **une fois par colonie et par étape**, au moment où l'étape est faite pour la première fois dans la colonie **pendant le tuto** : pas pour un bâtiment qui existait avant (2.1), et pas deux fois si deux joueurs sont dans la colonie. Pour une étape de visite (2 et 15), c'est le premier membre qui la fait qui déclenche la récompense de la colonie ; « Rejouer les visites » ne la reverse pas. Les Couronnes vont au **trésor régional de la colonie** (`RegionalTreasury.credit`, qui n'est pas plafonné, comme un remboursement), pas dans la bourse d'un joueur. Ainsi, aucun joueur ne peut les récolter en boucle. Les caisses vont à l'entrepôt (`CrateStores.storeInWarehouse`, voir le repli plus bas). Pas d'Influence ni d'objet rare : ces deux cas sont réservés à Duncan (fiche).

(rév. 1) La fiche a décidé « récompense à chaque étape ». La première version ne donnait rien aux étapes 1, 2 et 11 sans le signaler : chaque étape a maintenant sa récompense, petite pour les étapes sans coût.

| Étape | Récompense proposée | Pourquoi |
|---|---|---|
| 1 Hôtel de ville | 5 Couronnes | symbolique : l'hôtel de ville est gratuit, et la fondation verse déjà 500 Couronnes au trésor (`foundingTreasury`) |
| 2 Hub | 5 Couronnes | symbolique, une fois par colonie |
| 3 Entrepôt | 10 Couronnes | à peu près son prix (8), l'étape ne coûte rien au joueur |
| 4 Dépôt | 10 Couronnes **+ 3 caisses du type de la région déposées dans la réserve du Dépôt** | sans ce dépôt, la réserve d'un Dépôt neuf est vide (1 caisse toutes les 300 s au niveau 1) : la Récolte de l'étape 5 répondrait « Réserve vide » |
| 5 Récolte | 10 Couronnes | |
| 6 Banque | 10 Couronnes | |
| 7 Mine | 10 Couronnes **+ 40 Couronnes de stock déposées dans la Mine** (`setStockMilli`) | une Mine neuve produit 100 Couronnes/h au niveau 1 : sans ce stock, le premier ramassage des Filons porterait sur 1 ou 2 Couronnes, et un bonus sur un montant aussi faible ne montre rien |
| 8 Filons | 10 Couronnes | |
| 9 à 12 Résidence, Restaurant, Ferme, Bûcheron | 5 Couronnes chacune | à peu près le prix d'un bâtiment de base |
| 13 Poulailler | 5 Couronnes **+ 1 caisse de bois + 1 caisse de pierre** à l'entrepôt | ce sont exactement les caisses demandées pour passer l'hôtel de ville au niveau 2 (`cratesLevel2 = bois:1,pierre:1`). Le Dépôt ne produit qu'un seul type de caisse, celui de la région : sans ce don, l'étape 14 pourrait être bloquée, faute de route ou de marché |
| 14 Hôtel de ville niveau 2 | 25 Couronnes | marque la fin des constructions |
| 15 Fin | 10 Couronnes | |

Bilan, comparé à l'économie actuelle :
- Couronnes versées au trésor : 5 + 5 + 6 × 10 + 4 × 5 + 5 + 25 + 10 = **130**, soit 26 % de la dotation de fondation (500). Plus 40 en stock de mine : 170 en tout, ou 1 h 42 de production d'une Mine niveau 1.
- Le parcours coûte 9 × 8 + 16 = 88 Couronnes (l'hôtel de ville niveau 1 est gratuit). Il rapporte un peu plus qu'il ne coûte. Ces récompenses n'ouvrent rien qu'un joueur n'aurait pas eu en une à deux heures de jeu.
- Les caisses données : 3 (type de la région) + 2. Au prix de rachat du Marché (25 l'une), cela vaut 125 Couronnes, et c'est le strict nécessaire pour que le parcours ne bloque pas.

**Caisses que l'entrepôt refuse (rév. 1).** `CrateStores.storeInWarehouse` renvoie le nombre réellement stocké, et 0 sans rien faire si l'entrepôt manque, si son bloc n'est pas chargé ou si ses rayons sont pleins. Ce qui n'a pas été stocké part dans une file `caissesEnAttente` de l'entrée de colonie (`TutorialData`). La file est retentée à chaque événement du tuto pour cette colonie, à chaque connexion d'un membre et toutes les 100 ticks (même passage que 2.2) tant qu'elle n'est pas vide. Tant qu'elle n'est pas vide, la carte HUD ajoute la ligne « N caisses en attente : fais de la place dans l'entrepôt ». Aucune caisse n'est perdue, et l'étape 14 ne reste pas bloquée en silence. Les 3 caisses du Dépôt vont dans sa réserve, qui n'a pas ce problème ; si la réserve est pleine, elles suivent la même file.

Les montants sont des constantes dans `TutorialRewards` (comme `MineTuning`), et un test JUnit plafonne le total des Couronnes versées au trésor à 30 % de `foundingTreasury` (6.1).

### 2.5 Fin du parcours, cité impériale et accroche du chantier n°2

- **Étape 15 :** une bulle (sur l'écran de jeu, sans assombrir) félicite le joueur. Elle donne envie d'aller voir la cité impériale, avec **seulement la direction** : un point cardinal parmi 8, calculé depuis `CityZone` côté client. (rév. 1) La première version ajoutait une distance arrondie : retirée, la fiche dit « seulement la direction ».
- (rév. 1) Hors écran, la souris est capturée par le jeu : la bulle ne peut pas recevoir de clic. Elle reste donc affichée 10 s, puis l'étape est validée (`FIN_LUE`). Elle se ferme aussi plus tôt si le joueur ouvre un écran (inventaire, chat…), ce qui valide aussi l'étape. Elle n'a ni bouton ni lien. Elle ne montre aucune flèche vers la cité et ne décrit pas ce qu'on y trouve (décision de Duncan du 2026-12-11). Le texte est pratique. La seule phrase d'ambiance possible reste un brouillon signalé (question 3). Sans `CityZone` connue, la phrase de direction est omise.
- **Accroche du chantier n°2 :** `TutorialHooks.afterParcours(ServerPlayer, IColony)`, une liste de `BiConsumer` appelés à la validation de l'étape 15, vide dans ce chantier. Côté données, `Parcours` garde ses étapes dans une liste ordonnée, et un champ `next` de l'énumération `Chapitre` (`COLONIE`, `DEFENSE`, `ATTAQUE`) permet au chantier n°2 d'ajouter ses étapes après `fin` sans toucher aux nôtres. Seul `COLONIE` est rempli ici.

### 2.6 Le hub ouvert pendant la fondation (rév. 1)

À la fondation, le serveur commande l'hôtel de ville niveau 1 puis ouvre aussitôt sa fenêtre (`CreateColonyMessageMixin`), que le mod remplace par le hub (`BOWindowMixin` → `ColonyHubScreen.open`). Le joueur se retrouve donc dans le hub pendant l'étape 1, chantier en cours. Plutôt que de lui faire refaire la même visite juste après :
- le guide de l'étape 2 (hub) s'active **dès que le chantier de l'hôtel de ville est lancé** (bâtiment présent dans la vue de colonie, `isBuilding()` ou niveau ≥ 1), avec une bulle « Pendant que ton hôtel de ville se construit, découvre le hub » ;
- le serveur accepte `VISIT(hub)` dans ce même cas : la règle de 5.3 devient « une visite est acceptée pour l'étape en cours, **ou pour `hub` quand l'étape en cours est 1 et que l'hôtel de ville de la colonie de référence existe** » ;
- quand l'hôtel de ville est fini, l'étape 2 est déjà faite et le joueur passe à l'Entrepôt ;
- le tuto de première ouverture `hub` n'est pas déclenché par cet écran (règle de priorité de la section 3 : le parcours passe avant). S'il ferme le hub sans finir la visite, il la reprend à l'étape 2, comme prévu.

### 2.7 Le bouton « Encaisser » du Dépôt (rév. 1)

La fenêtre du Dépôt place « Encaisser N » (sans jouer, `COMPTOIR_CASH`) à côté de « Récolter ». L'overlay ne bloque pas les clics (4.2). Si l'étape 5 n'acceptait que la Récolte, un clic sur « Encaisser » viderait la réserve (les 3 caisses offertes) et bloquerait le parcours au moins 300 s. Donc :
- l'objectif de l'étape 5 accepte **les deux** encaissements (avec ou sans Récolte) ;
- le guide éclaire « Récolter », et sa bulle dit « Récolter : un petit jeu qui ajoute un bonus. Encaisser : sans jeu, sans bonus » ;
- si le joueur a encaissé sans jouer, la bulle de validation dit « La prochaine fois, essaie Récolter pour le bonus ». La récompense de l'étape est la même.

---

## 3. Les tutos de première ouverture (lot 3)

Ils utilisent le même moteur (mêmes guides, même overlay). Un id par système, stocké par joueur :

(rév. 1) Deux sortes de sous-étapes, toutes deux validées par une action réelle, jamais par un bouton « Suivant » :
- **sous-étape d'action** : un clic qui change l'état de l'écran (onglet, carte, mode construction) ;
- **sous-étape de lecture** : le cadre éclaire un élément à comprendre (un prix, une barre d'XP). Elle est faite quand **la souris survole la cible** (survol réel, lu par l'overlay sur la zone de l'ancre), ou au bout de 8 s. Elle n'oblige jamais à acheter ni à dépenser.

| Id | Écran (détection) | Sous-étapes |
|---|---|---|
| `catalogue` | `CatalogueScreen`, puis `BuildModeScreen` | 1. Action : cliquer une autre catégorie (la catégorie affichée change). 2. Action : cliquer une carte (la sélection change). 3. Lecture : le prix et la durée de la carte. 4. Action : « Placer » (le mode construction devient actif). 5. `BuildModeScreen`, action : poser le fantôme (clic au sol, `BuildMode.hasBuilding()`). 6. Action : « Valider la construction », ou sortir par « Annuler ». (rév. 1 : la fiche demande d'apprendre à **poser** un bâtiment ; la première version s'arrêtait à « Placer ». Un 2ᵉ joueur, dont les constructions du parcours sont déjà faites, apprend ainsi à poser.) |
| `hub` | `ColonyHubScreen` | 1. Action : « Bâtiments » (la page change). 2. Action : « Intendance » (la page change). 3. Lecture : l'outil « Tutoriel ». (Pas de « recherche » : voir 0.1) |
| `arbre` | `net.puffish.skillsmod.client.gui.SkillsScreen`, détecté par le nom de sa classe (aucune dépendance de compilation) | (rév. 1) Les onglets de Puffish sont des **catégories** (`class_skills`, `weapon_skills`) ; les 8 classes RPG sont des **racines exclusives à l'intérieur de `class_skills`** (`docs/arene-pvp-et-progression.md` l.79). 1. Action : changer de catégorie (le champ privé `optActiveCategoryId` change, lu par réflexion). 2. Lecture, dans `class_skills` : « Chaque racine est une classe. En choisir une ferme les autres » (cible : la zone de l'arbre). 3. Lecture : les points et la barre d'XP, « comment gagner de l'XP ». Le texte des classes est tiré de la doc du projet, rien d'inventé |
| `hdv` | `ServiceScreen` en mode Hôtel des ventes | 1. Lecture : un bouton d'achat (le prix est dans le bouton, vert si payable). 2. Action : cliquer l'onglet « Vendre à l'Empire » (l'onglet change). 3. Lecture : la liste de vente |
| `boutique` | `ShopScreen` (n'importe quel marchand, une seule fois) | 1. Lecture : un bouton d'achat. 2. Action : changer de catégorie ou ouvrir « Revendre ». S'il n'y a ni l'un ni l'autre, le guide s'arrête après la lecture |

- **Le tuto ne se rejoue pas :** l'id est marqué « vu » quand son guide est fini, ou quand le joueur quitte le parcours guidé (retour au jeu sans écran du guide ouvert ; pour `catalogue`, sans mode construction actif), que le tuto soit allé au bout ou non. (rév. 1 : « à la fermeture du premier écran » ne marchait pas pour le catalogue, que « Placer » ferme lui-même.) Le client envoie aussitôt `TutorialActionPayload.SEEN`, et le serveur l'écrit dans `TutorialData`. La 2ᵉ ouverture ne déclenche donc rien, même après une reconnexion ou sur un autre PC.
- **Pendant le parcours :** le catalogue de l'étape 1 (jusqu'à la pose) et le hub de l'étape 2 sont guidés par le parcours lui-même, qui marque `catalogue` et `hub` comme vus. Un même écran n'a donc jamais deux guides en même temps. Règle de priorité : le parcours passe toujours avant un tuto de première ouverture.
- **La Table de Liaison est hors de ce chantier** (fiche) : rien n'est construit pour elle.

---

## 4. Le moteur d'overlay (lot 1)

### 4.1 Cibles : `client/tutorial/Anchors`

L'interface du mod se dessine en mode immédiat : `Ui.button`, `Ui.navItem`, `BodyKit.bigButton`… Les zones cliquables sont des `Hit` recalculés à chaque image. Il n'y a donc pas de widget stable à désigner. Le moteur utilise un registre de cibles par image :

- `Anchors.mark(String id, int x, int y, int w, int h)` est appelé **à la même ligne, avec les mêmes valeurs** que l'ajout du `Hit` correspondant, dans les écrans qui ont des `Hit` (hub, fenêtres de hutte, `BodyKit`).
- (rév. 1) **Ce n'est pas vrai partout.** `CatalogueScreen` n'a aucune liste de `Hit` : `clicked()` recalcule sa propre géométrie (`styleRect()`, cellules de catégorie, `actionY()` avec une hauteur 18 écrite en dur, alors que le rendu utilise `Ui.BUTTON_H`, qui vaut aussi 18 aujourd'hui). L'alignement ancre/clic n'y tient qu'à des calculs en double. Deux parades, les deux faites :
  1. **petit refactor ciblé** du catalogue : des méthodes de rectangle (`categoryRect(i)`, `cardRect(i)`, `placeRect()`) appelées à la fois par le rendu, par `clicked()` et par `Anchors.mark`. Seules les cibles du tuto sont concernées, le reste de l'écran ne bouge pas ;
  2. **vérification réelle en UiShot**, pour tous les écrans guidés : la cible `tuto:*` simule un clic au centre de l'ancre (`mouseClicked` sur l'écran) et vérifie que l'effet attendu a eu lieu (catégorie changée, carte sélectionnée, mode construction actif, page du hub changée…). Le rapport écrit `spotclick <ancre> ok` ou `! spotclick <ancre> raté`. C'est cette ligne, pas la construction, qui prouve « la cible tombe sur le bon bouton ».
- `Anchors` est vidé à `ScreenEvent.Render.Pre`. L'overlay le lit à `ScreenEvent.Render.Post`.
- Une cible dans une zone qui défile (`PageScreen`, **et la colonne de gauche du hub**, `navScroll`, rév. 1) n'est marquée que si elle est visible dans la zone de découpe. Sinon, l'overlay montre la flèche au bord de la zone avec « Fais défiler ». Ajouter l'outil « Tutoriel » allonge la colonne du hub, qui passe déjà en grille ou défile quand la hauteur manque (cas probable à `1553x1011@4`) : la cible `hub.outil.tutoriel` peut alors sortir de la zone, et ce cas est capturé exprès en UiShot. Les captures UiShot existantes du hub changeront (un outil de plus) : c'est attendu, et le rapport le dira.
- Ids prévus (liste fermée, constantes dans `Anchors`) :
  - `catalogue.categorie.<need>`, `catalogue.carte.<buildingId>`, `catalogue.placer` ;
  - `construction.valider` (`BuildModeScreen`) ;
  - `ferme.culture` (première culture de `CropChoiceScreen`) ;
  - `hub.page.<page>`, `hub.outil.tutoriel` ;
  - `depot.recolter` (dans `BodyKit.buttonPair`, qui reçoit un id facultatif) ;
  - (rév. 1) `mine.jouer` (le gros bouton « Ramasser » de `MineBody`, qui **lance** le jeu des Filons, dans `BodyKit.bigButton`) et `mine.encaisser` (le premier bouton de la paire de l'écran de résultat, qui envoie `COLLECT_BONUS`). Un seul id `mine.ramasser` était ambigu : le guide aurait cru l'étape faite après le premier clic, alors que « Retour » permet de sortir sans rien ramasser. L'étape 8 a donc deux sous-étapes ; un « Retour » ramène le guide à `mine.jouer` ;
  - `hdv.acheter`, `hdv.onglet.vendre`, `boutique.acheter`, `boutique.categorie` ;
  - `arbre.onglets`, `arbre.points` : calculés par réflexion à partir du champ `bounds` de `SkillsScreen` et de ses constantes. Si la réflexion échoue, il n'y a pas de projecteur, la bulle reste seule, et une ligne de journal le signale.

### 4.2 Rendu : `client/tutorial/Overlay`

Dessiné à `ScreenEvent.Render.Post`, au-dessus de l'écran, dans l'espace GUI déjà mis à l'échelle. Il suit donc l'échelle GUI sans calcul de plus.

- **Assombrissement :** quatre `fill` autour du trou (noir à 60 %). Un cadre doré de 2 px entoure la cible et pulse doucement, en opacité, sur environ 1,2 s.
- **Flèche de menu :** une grosse flèche dorée de 16 × 16 unités GUI, dessinée par code avec des `fill`, sans texture vanilla détournée. Elle se place du côté où la place est la plus grande autour de la cible et rebondit de 3 unités vers elle.
- **Bulle :** fond parchemin (`Palette.PAPER`, bord `Palette.EDGE`), largeur `min(180, largeur écran - 16)`, texte avec `Ui.wrapped`, hauteur calculée. Elle se place du côté opposé à la flèche et reste toujours entière à l'écran (repli : en haut ou en bas de l'écran). Elle montre une ligne « Étape n/15 » et le lien « Passer le tuto » en petit, en bas à droite, avec son propre `Hit`.
- **Survol :** l'overlay lit la position de la souris pour les sous-étapes de lecture (section 3).
- **Clics :** l'overlay **ne bloque pas** les clics hors du trou. Il assombrit et guide, mais n'enferme pas. Pourquoi : une cible mal calculée bloquerait sinon le joueur dans son menu. Échap ferme l'écran comme d'habitude. Seul le lien « Passer le tuto » est intercepté (`ScreenEvent.MouseButtonPressed.Pre`, annulé si le clic tombe dessus).
- **Sans cible ce cadre-ci** (catalogue encore en chargement, carte filtrée…) : pas d'assombrissement. La bulle seule dit quoi faire (par exemple « Choisis la catégorie Fondamentaux »).
- **UiShot :** l'overlay appelle `LayoutProbe.layer(2)` avant de dessiner. Ainsi, son texte n'est comparé qu'à lui-même, pas à celui de l'écran qu'il recouvre. Le chevauchement voulu de la bulle sur l'écran ne doit pas compter comme un défaut.

### 4.3 Dans le monde : `WorldArrows` et `TutorialHud`

- **Flèche au-dessus d'une cible :** `RenderLevelStageEvent`, étape `AFTER_TRANSLUCENT_BLOCKS`. C'est une grosse flèche 3D dorée, pointe en bas, faite de quadrilatères dessinés par code. Elle mesure 1,5 bloc de haut, se place 4 blocs au-dessus du toit de la cible (hauteur tirée de la boîte du bâtiment, sinon `y + 8`), tourne lentement et rebondit. Elle reste lisible de loin : sa taille est constante jusqu'à 48 blocs, puis grandit avec la distance jusqu'à ×3.
  - La position vient de la vue de colonie du client (`IColonyView` : premier bâtiment du type voulu). Aucune donnée serveur n'est nécessaire.
  - Ce n'est ni un bloc ni une entité : on ne parle donc pas d'un modèle Blockbench. Si Duncan veut une flèche modélisée, ce sera un ajout (question 7).
- **Flèche de bord d'écran :** une couche GUI enregistrée par `TutorialHud` (sa propre classe, pour ne pas toucher `InterregneHud`, que le chantier `influence-colonie` modifie aussi). Le calcul :
  1. passer la cible dans le repère de la caméra (lacet et tangage du joueur) ;
  2. si elle est derrière ou hors du champ, placer une flèche au bord de l'écran dans la direction de la cible ;
  3. afficher en dessous la distance en blocs.
  - Taille fixe en unités GUI : elle suit l'échelle.
- **Carte d'étape :** un rectangle compact au bord gauche, centré verticalement, sous la limite de 120 unités de large. Il porte l'icône de l'étape, « Étape n/15 » et une ligne d'action (par exemple « Construis l'Entrepôt »). Le texte passe par `Ui.fit` et ne déborde jamais.
- (rév. 1) **Passer le tuto hors écran.** Hors écran, la souris est capturée : la carte ne peut pas porter de lien cliquable. Elle porte une ligne discrète « Passer : /tuto passer ». La commande `/tuto` (`passer`, `reprendre`, `rejouer`), sans permission spéciale, marche pour tout joueur, **y compris sans colonie**, qui n'a pas encore accès au hub. Dans un écran, le lien de la bulle reste le moyen principal.
- **Mode construction** (`BuildMode` met `hideGui = true`) : la carte et la flèche de bord ne s'affichent pas, car les couches GUI sont masquées. L'overlay de `BuildModeScreen` prend alors le relais (c'est un écran, donc `ScreenEvent.Render.Post` passe), avec sa propre bulle « Clique sur le sol pour poser, puis Valider la construction ».

### 4.4 Guides (sous-étapes) : `client/tutorial/Guides`

Un guide est une liste ordonnée de `GuideStep(Predicate<Screen> écran, String ancre, String texte, BooleanSupplier fait)`. La sous-étape affichée est la première dont `fait` est faux, et seulement si l'écran courant lui correspond. `fait` lit un état réel : l'écran ouvert, la sélection du catalogue (`Signals.catalogueSelection`), la page du hub, `BuildMode.active()` / `hasBuilding()`, l'objet tenu en main… Les seuls ajouts dans le code existant sont des **signaux d'une ligne**, `Signals.fire("catalogue.select", id)`, aux endroits où l'état est privé (sélection du catalogue, page du hub, onglet d'un `ServiceScreen` / `ShopScreen`).

Exemple, étape 3 (Entrepôt) :
1. Hors écran, sans baguette en main : la carte HUD dit « Prends la baguette de construction (clic droit) » et la flèche 3D est au-dessus de l'hôtel de ville.
2. `CatalogueScreen` : la cible est `catalogue.categorie.fundamentals`, faite quand la catégorie affichée est Fondamentaux.
3. `CatalogueScreen` : la cible est `catalogue.carte.warehouse`, faite quand l'Entrepôt est sélectionné.
4. `CatalogueScreen` : la cible est `catalogue.placer`, faite quand le mode construction est actif.
5. `BuildModeScreen` : bulle « Pose-le près de l'hôtel de ville », puis la cible `construction.valider` quand un fantôme est posé.
6. (rév. 1) Après l'envoi, l'état ne vient **pas** de l'envoi : le serveur peut refuser la pose par le seul chat, sans paquet de retour (hôtel de ville trop près, hors colonie, chevauchement, hutte unique : `mod/docs/chantier-6-mode-construction.md` l.17), et `InstantBuilder` refuse aussi en silence côté client (TownHallCap, caisses manquantes, Couronnes insuffisantes, ferme qui empiète). La carte HUD dit « Chantier en cours… » **seulement si la vue de colonie contient un bâtiment du type voulu en chantier** (`isBuilding()`, ou niveau visé atteint). Sinon, 3 s après la sortie du mode construction, le guide revient à la sous-étape 1 avec la bulle « La pose n'a pas été acceptée : le message est dans le chat. Réessaie ». L'étape est validée par le serveur à la fin du chantier.

---

## 5. État, réseau, passer et rejouer

### 5.1 Données

`tutorial/TutorialData extends SavedData` (nom `interregne_tutorial`, overworld, même schéma que `RegionalTreasury`) :
- `colonies` : clé `RegionalTreasury.keyOf(colony)` → repère de création (2.2), objectifs atteints (ensemble d'ids), étapes récompensées, `caissesEnAttente` (2.4), `horsTuto` (5.4), « parcours fini » ;
- `players` : UUID → visites faites, tutos de première ouverture vus, `passe` (booléen), `fin_lue`.

Tout est écrit sur le thread serveur. Il n'y a ni accès concurrent ni double récompense.

### 5.2 Passer, reprendre, rejouer

- **Passer le tuto** (lien de la bulle, ou bouton de la page du hub) : `passe = true` pour ce joueur. Plus de bulle, de carte, de flèche ni de tuto de première ouverture. Les objectifs de colonie continuent à se cocher sans rien afficher, et les récompenses suivent la colonie (2.3, 2.4).
- **Page « Tutoriel » du hub :** un nouvel outil dans `ColonyHubScreen.tools()`. Il ouvre `TutorialScreen` (un `PageScreen` dans le cadre du hub, comme Permissions). Elle montre la liste des 15 étapes, cochées, avec l'étape en cours en surbrillance, et deux boutons :
  - **« Reprendre le tuto »** si le tuto a été passé (remet `passe = false`), sinon **« Passer le tuto »** ;
  - **« Rejouer les visites guidées »** : efface les visites et les tutos de première ouverture vus de ce joueur, et remet `passe = false` ; le parcours reprend à la première visite non faite. Les constructions déjà faites ne se refont pas : on ne démolit rien.
- La première connexion d'un joueur neuf lance le tuto d'office, sans demander : c'est le mot d'ordre « tenir par la main ».
- (rév. 1) Les mêmes actions existent en commande, `/tuto passer|reprendre|rejouer`, pour le joueur sans colonie et pour la carte HUD (4.3).

### 5.3 Paquets

- `TutorialSyncPayload` (serveur → client), envoyé à la connexion, au changement de colonie de référence (détecté par le recalcul périodique de 2.2) et à chaque changement d'état. Il contient : les objectifs de colonie atteints, les visites, les tutos vus, `passe`, la liste des (bâtiment, niveau) encore accélérés, et l'id de la colonie de référence. Il est enregistré par `Net.toClient` avec une lambda (règle du serveur dédié).
- `TutorialActionPayload` (client → serveur) : `VISIT(stepId)`, `SEEN(firstOpenId)`, `SKIP`, `RESUME`, `REPLAY`, `FIN_LUE`. Le serveur vérifie tout. Une visite n'est acceptée que pour l'étape en cours du joueur (avec l'exception du hub pendant la fondation, 2.6), ce qui évite qu'un paquet forgé saute des étapes. Une visite rapporte au plus une petite récompense, une seule fois par colonie (2.4) : un paquet forgé ne peut rien en tirer de plus.
- (rév. 1) **Point d'entrée testable.** Le gestionnaire de paquet ne fait que deux choses : résoudre la colonie de référence du joueur (`Tutorial.referenceColony(ServerPlayer)`, par `IColonyManager`), puis appeler `Tutorial.handle(ServerPlayer, @Nullable IColony, Action)`. C'est ce second point d'entrée, qui **reçoit la colonie**, que les GameTests appellent avec une colonie de remplacement. La résolution colonie-joueur, elle, est prouvée par le scénario `tutoriel` sur une vraie colonie (section 7).

### 5.4 Désactivation pour les outils de test et les mondes existants

- **UiShot, scénarios, PlayDriver, RouteShot et ShaderBench désactivent le tuto côté client** (rév. 1 : RouteShot et ShaderBench ajoutés ; le joueur `Dev` de SandboxV2 et de Routes_A a des visites en attente, et la carte HUD et la flèche 3D fausseraient leurs captures et les mesures de perf de ShaderBench), sauf pour les cibles `tuto*`. Sinon, toutes les captures existantes (catalogue, hub, boutiques) seraient recouvertes par un tuto de première ouverture, et les rapports `Layout problems` changeraient. `ClientTutorial.suspended` est levé par `UiShot.start` et rétabli à la fin.
- (rév. 1) **Côté serveur aussi.** `PlaytestBot` et `FarmGalleryScenario` postent `ColonyCreatedModEvent` : sans parade, toute colonie fondée par un outil de test recevrait l'accélération, les récompenses au trésor et à l'entrepôt et le stock de la Mine, et les scénarios qui mesurent un trésor (`WarScenario` l.97 et l.399) ou une durée de chantier changeraient de résultat sans raison visible. Donc `Tutorial.exempt(IColony)` met `horsTuto` sur l'entrée de la colonie : plus d'accélération, plus de récompense, plus de message. Il est appelé par `PlaytestBot` et `FarmGalleryScenario` juste après leur `ColonyCreatedModEvent`, et par `ScenarioRunner` sur toutes les colonies du monde au début de chaque scénario **sauf `tutoriel`**.
- Config serveur `tutorial.enabled` (par défaut `true`), écrite dans `mod/env/config/interregne-server.toml` par `captureConfig`, et dans le pack si on veut la couper sur un serveur.
- Le joueur `Dev` des mondes de test (SandboxV2…) a déjà une colonie au niveau 2 ou plus : ses objectifs de colonie sont cochés à la relecture (2.1), et il ne lui reste que les visites. C'est voulu : c'est ainsi qu'on vérifiera le comportement d'un 2ᵉ joueur. Pas de compatibilité de vieilles sauvegardes au-delà (`feedback-no-old-save-compat`).

---

## 6. Fichiers

### 6.1 Nouveaux

Commun / serveur (`mod/src/main/java/fr/kodistan/interregne/tutorial/`) :
- `Parcours.java` : étapes, chapitres, et calcul pur de « étape en cours » et « ce qui est accéléré ». Aucune classe MineColonies, donc testable en JUnit.
- `TutorialData.java` : le `SavedData`.
- `Tutorial.java` : la façade serveur. Elle contient les abonnements (`BuildingConstructionModEvent`, `ColonyCreatedModEvent`, `ColonyDeletedModEvent`, connexion, tick serveur pour le recalcul de 2.2 et la file de caisses), les gestionnaires de paquets, `handle(ServerPlayer, IColony, Action)`, `exempt(IColony)`, et les crochets `onRecolte(IColony, ServerPlayer, boolean bonus)` et `onFilons(IColony, ServerPlayer)`. Chaque point d'entrée prend la colonie explicitement : les GameTests passent une colonie de remplacement.
  - (rév. 1) **Filtre de l'événement de construction.** `BuildingConstructionModEvent` est aussi posté à la fin d'une démolition (`InstantBuilder.completeDemolition`, l.275) et après une réparation (même chemin `complete`, l.219). Le gestionnaire ne retient que les ordres de type `BUILD` ou `UPGRADE`, et lit le niveau atteint sur `building.getBuildingLevel()`, pas sur `order.getTargetLevel()`. Ce filtre vaut pour la validation des objectifs, pour les récompenses et pour l'accélération.
- `TutorialCommands.java` : `/tuto passer|reprendre|rejouer`.
- `TutorialRewards.java`, `TutorialSpeed.java`, `TutorialHooks.java`, `FirstOpen.java` (les ids).

Réseau : `network/TutorialSyncPayload.java`, `network/TutorialActionPayload.java`.

Client (`client/tutorial/`) : `ClientTutorial`, `Anchors`, `Signals`, `Guides`, `Overlay`, `WorldArrows`, `TutorialHud`, `TutorialScreen`, `SkillsTreeProbe` (la réflexion sur Puffish).

Tests et outils :
- `src/test/java/fr/kodistan/interregne/tutorial/ParcoursTest.java` : ordre fixe ; étape en cours ; objectif atteint en avance (sauté par le guidage) ; 2ᵉ joueur ; passer, reprendre, rejouer ; visite du hub acceptée pendant le chantier de l'hôtel de ville ; accélération ; aucune étape sans moyen d'être validée.
- `TutorialRewardsTest.java` : une récompense à chaque étape ; total des Couronnes au trésor ≤ 30 % de `foundingTreasury` ; caisses de l'étape 13 = besoin de `cratesLevel2`.
- `dev/gametest/TutorielTests.java` (voir 7).
- `dev/TutorielScenario.java`, ajouté à `ScenarioRunner.SCENARIOS` sous `tutoriel`.
- `tools/tuto_world.sh` (le monde de test, voir 7).

Docs : `mod/docs/tutoriel.md`. Ajouts à `mod/docs/outils-de-test.md` : les cibles UiShot `tuto*`, le scénario `tutoriel`, le monde.

### 6.2 Modifiés (petits crochets)

| Fichier | Changement |
|---|---|
| `colony/ConstructionSite.java` | `durationTicks` passe par `TutorialSpeed.seconds(colony, order, …)` |
| `colony/InstantBuilder.java` | durée du message « Chantier lancé » via `TutorialSpeed` |
| `region/DepotCollect.java` | une ligne après un encaissement réussi, avec ou sans bonus (2.7) : `Tutorial.onRecolte(colony, player, bonus)` |
| `economy/mine/MineCollect.java` | une ligne après un ramassage avec bonus réussi : `Tutorial.onFilons(colony, player)` ; (rév. 1) `onAction(payload, IPayloadContext)` délègue à une surcharge `onAction(payload, ServerPlayer)`, pour que le scénario l'appelle sans faux contexte |
| `dev/playtest/PlaytestBot.java`, `dev/FarmGalleryScenario.java` | (rév. 1) `Tutorial.exempt(colony)` après leur `ColonyCreatedModEvent` |
| `client/hut/ColonyHubScreen.java` | `Anchors.mark` sur les pages et les outils, outil « Tutoriel », signal de changement de page |
| `client/catalogue/CatalogueScreen.java` | rectangles partagés rendu/clic/ancre pour catégories, cartes et Placer (rév. 1, 4.1) ; ancres, signaux (catégorie, sélection), durée accélérée |
| `client/build/BuildModeScreen.java` | ancre `construction.valider` |
| `client/blocks/CropChoiceScreen.java` | ancre `ferme.culture` |
| `client/hut/BodyKit.java` | id d'ancre facultatif sur `bigButton` et `buttonPair` |
| `client/hut/DepotBody.java`, `client/hut/MineBody.java` | passent `depot.recolter`, `mine.jouer` et `mine.encaisser` |
| `client/hut/HutScreen.java`, `client/hut/UpgradeOffer.java`, `client/hut/HubOverviewPage.java`, `client/BuildWindowPricing.java` | durée affichée accélérée (rév. 1 : les deux derniers ajoutés) |
| `client/cite/ServiceScreen.java`, `client/cite/ShopScreen.java` | ancres et signal d'onglet ou de catégorie |
| `client/dev/UiScenarios.java`, `client/dev/UiShot.java` | cibles `tuto*`, `spotclick`, suspension du tuto hors de ces cibles |
| `client/dev/PlayDriver.java`, `client/dev/RouteShot.java`, `client/dev/ShaderBench.java` | suspension du tuto (rév. 1) |
| `dev/ScenarioRunner.java` | scénario `tutoriel` ; `Tutorial.exempt` sur les colonies de tous les autres scénarios (rév. 1) |
| `InterregneMod.java` | enregistrement des 2 paquets |
| `Config.java` | `tutorial.enabled` |

On ne touche **pas** à `Influence.java`, au stockage de l'Influence ni à `InterregneHud.java` (chantier parallèle `influence-colonie`).

---

## 7. Comment chaque critère de « fini » sera prouvé

| Critère de la fiche | Preuve |
|---|---|
| Build vert | `./gradlew build --console=plain -q` via `heavy.sh` |
| JUnit vert | `./gradlew test` : `ParcoursTest`, `TutorialRewardsTest`, plus la suite existante |
| Chaque étape se valide sur la vraie action (GameTest par étape) | `TutorielTests` : un test par étape 1 à 15. Construction : un vrai `BuildingConstructionModEvent` posté sur le bus de MineColonies avec un bâtiment de remplacement du bon type (`BuildingEntry` lu dans le vrai registre de MineColonies) et une colonie de remplacement (même modèle que `DepotTests`). Visites et fin : `Tutorial.handle(FakePlayer, colonie de remplacement, action)`, le point d'entrée qui suit la résolution de colonie (5.3 ; rév. 1 : le gestionnaire de paquet seul ne trouverait aucune colonie, le serveur de GameTests n'en a pas). Récolte et Filons : les crochets `Tutorial.onRecolte` et `onFilons`. Chaque test vérifie aussi qu'une **fausse** action ne valide pas l'étape (mauvais bâtiment, mauvais niveau, visite d'une étape qui n'est pas en cours, **événement de démolition ou de réparation** du bon bâtiment, rév. 1). Un test vérifie la remise à zéro par `ColonyCreatedModEvent` d'une entrée laissée sous le même numéro, et l'effacement par `ColonyDeletedModEvent`. Un test vérifie qu'une colonie `horsTuto` ne reçoit ni accélération ni récompense. **Et** le scénario `tutoriel` sur `runServer` (sans client), qui fonde une vraie colonie (comme `PlaytestBot`), joue chaque construction par le vrai `InstantBuilder` (comme `/playtest hutte`), appelle les vrais `DepotCollect.onAction` et `MineCollect.onAction` (surcharge `ServerPlayer`, 6.2) avec un `FakePlayer` placé dans la colonie, puis écrit PASS/FAIL par étape. (rév. 1) Ces deux voies jugent la partie en **temps réel** (`Util.getMillis`) : un encaissement avec bonus envoyé moins de `GAME_MIN_MS` après `GAME_START` est refusé (`DepotReserve` l.111, `MineStock` l.69). Le scénario envoie `GAME_START`, **attend `GAME_MIN_MS` + 500 ms en temps réel** (il compte les millisecondes, pas les ticks), puis envoie l'encaissement avec un nombre de prises plausible. Il joue aussi le cas « Encaisser » sans jeu (2.7). Voir 0.2 |
| Avancement par colonie (2ᵉ joueur) | GameTest `deuxiemeJoueur` : deux `FakePlayer`, une colonie de remplacement passée à `Tutorial.handle`. Le 1er fait les étapes 1 à 4. Le 2ᵉ est à l'étape 2 (visite du hub), puis passe à l'étape 5, qui ne lui demande que la visite du Dépôt. Les récompenses ne sont pas versées deux fois. (rév. 1) **La vraie résolution colonie-joueur** (propriétaire, puis membre ajouté dans `Permissions`, puis recalcul périodique qui change la colonie de référence sans reconnexion) est prouvée dans le scénario `tutoriel`, sur la vraie colonie : un 2ᵉ `FakePlayer` sans colonie est à l'étape 1, est ajouté dans les permissions, et sa colonie de référence change en 100 ticks au plus |
| Passer et relancer | GameTests `passer`, `reprendre`, `rejouer` : état après chaque paquet, les visites sont effacées, les objectifs de colonie gardés |
| Accélération appliquée | GameTest `acceleration` : `TutorialSpeed.seconds` donne 8 pour le premier Entrepôt niveau 1, 30 pour le deuxième, 30 pour une réparation, 30 une fois le parcours fini, 30 pour une colonie `horsTuto`. JUnit pour la règle pure. Dans le scénario, une ligne mesure la durée réelle du chantier (ticks entre le début et la fin) |
| Récompenses appliquées | GameTest `recompenses` : solde du trésor avant et après, une seule fois même si l'événement revient, rien pour un bâtiment présent avant le tuto. Caisses : dans le scénario, l'entrepôt réel est relu ; (rév. 1) un cas « entrepôt absent » montre que les caisses partent dans `caissesEnAttente`, puis sont stockées une fois l'entrepôt construit |
| Tuto de première ouverture non rejoué à la 2ᵉ ouverture | GameTest `premiereOuverture` (le paquet `SEEN` est persisté et resynchronisé) et JUnit (le guide ne s'active pas si l'id est vu). En UiShot, la cible `tuto-premiere-2e` rouvre le catalogue après `SEEN` et vérifie qu'aucune ancre ni bulle n'est dessinée (ligne `spots: 0` dans le rapport) |
| UiShot de l'overlay sur chaque écran guidé, 3 échelles dont la plus petite | Nouvelles cibles `tuto:<guide>:<sous-étape>` qui forcent l'état du client et ouvrent l'écran avec les données factices existantes : catalogue (catégorie, carte, Placer), mode construction (si `BuildMode.begin` marche en UiShot, sinon voir les risques), choix de culture, hub (Bâtiments, Intendance, outil Tutoriel), page Tutoriel, Dépôt (Récolter), Mine (Ramasser), Hôtel des ventes (acheter, vendre), boutique, arbre K, carte HUD, bulle de fin. Tailles : `1553x1011@4,1553x1011@2,854x480@2,1553x1011@1`. Pour chaque capture, le rapport ajoute `spot <ancre> x y w h` et des lignes `!` (`nospot` si l'ancre attendue n'a pas été marquée, `spot-offscreen`, `bubble-cut`). **« La cible tombe sur le bon bouton »** (rév. 1) : prouvé par la ligne `spotclick <ancre> ok` (clic simulé au centre de l'ancre, effet attendu constaté, 4.1), et par l'agent critique qui relit chaque planche. Une cible du hub hors de la colonne visible (`1553x1011@4`) est capturée exprès |
| Capture en jeu des flèches | Cibles UiShot `tuto-fleche-dessus` et `tuto-fleche-bord` sur une copie de SandboxV2 (sa colonie a un hôtel de ville). `commands=` pose un Dépôt (`/playtest hutte {colony} depot 1`). La cible force l'étape 5, fait regarder le joueur vers le Dépôt (flèche au-dessus), puis à l'opposé (flèche de bord). Écran fermé, capture du rendu du monde avec le HUD |
| Monde de test prêt à ouvrir | `tools/tuto_world.sh`, sur le modèle de `fermes_galerie_world.sh` : `runServer` avec un `server.properties` à lui (monde plat de plaine, survie, paisible), arrêté par le scénario `tuto-monde` une fois le point d'apparition fixé au centre d'un terrain libre de 64 × 64 ; `allowCommands` activé dans `level.dat` ; aucune donnée joueur (le joueur `Dev` arrive neuf et reçoit la baguette par `StarterKit`). Le dossier est copié dans `mod/run/client/saves/Tuto_premiere_connexion` du worktree. Vérification : le script relit `level.dat` (survie, commandes) et l'absence de `playerdata/` |
| `checkEnv` sans PROBLÈME | `./gradlew checkEnv` via `heavy.sh` avant le rapport |
| Doc `mod/docs/tutoriel.md` | Écrite au dernier lot : étapes, récompenses, facteur, comment ajouter une étape ou un tuto de première ouverture, ancres, cibles UiShot |
| Rapport | Ce qui marche ; facteur et récompenses (reprendre 2.3 et 2.4) ; ce que Duncan doit tester en jeu (parcours complet dans `Tuto_premiere_connexion`, ressenti des flèches, 2ᵉ joueur réel) ; pièges (6.2, section 8) ; points de conflit avec `influence-colonie` |

Ordre de travail proposé (vagues) :
1. Serveur : `Parcours`, `TutorialData`, `Tutorial`, récompenses, accélération, paquets, commande `/tuto`, crochets, exemptions, JUnit et GameTests.
2. Client, moteur : `Anchors`, `Overlay`, `Guides`, `TutorialHud`, `WorldArrows`, ancres du catalogue, du mode construction et du hub ; UiShot.
3. Tutos de première ouverture (arbre, Hôtel des ventes, boutique), `TutorialScreen`, fin et cité.
4. Scénario `tutoriel`, monde de test, captures des flèches, doc, `checkEnv`.

Charge lourde prévue : environ 4 builds, 3 passages de GameTests, 1 scénario serveur, 2 à 3 lancements UiShot (un par vague client, toutes cibles groupées), 1 génération de monde. Tout passe par `heavy.sh`.

---

## 8. Risques

1. **Ancres qui dérivent.** Une ancre marquée à côté du `Hit` au lieu de sa ligne, ou après un changement de mise en page ; dans le catalogue, une géométrie de clic recalculée à part. Parade : la règle « même ligne, mêmes variables », les rectangles partagés du catalogue, les lignes `nospot` et `spotclick` d'UiShot, et la relecture critique des planches.
2. **Catalogue chargé de façon asynchrone** (`CompletableFuture`) : pas de carte pendant quelques images. La bulle seule s'affiche en attendant (4.2), sans erreur.
3. **Arbre K, mod tiers :** la réflexion sur des champs privés (`optActiveCategoryId`, `bounds`) cassera si Puffish Skills change. Parade : lecture protégée, repli sur la bulle seule et validation à la fermeture, ligne de journal. La version est figée par le pack, ce qui limite le risque. La capture UiShot de `SkillsScreen` exige que le serveur envoie ses données (commande `/puffish_skills open` dans `commands=`). Si ça ne marche pas en UiShot, la capture se fera par PlayDriver, et le rapport le dira.
4. **Mode construction en UiShot :** il n'existe aucune cible UiShot pour `BuildModeScreen` aujourd'hui. `BuildMode.begin(entry, variant)` demande une entrée du catalogue chargée et met en route la caméra aérienne. Si une cible stable n'est pas possible en un essai, la capture de cet écran sera faite en jeu (PlayDriver), et ce sera dit.
5. **Couches GUI masquées en mode construction** (`hideGui`) : traité en 4.3.
6. **Mine sans mineur :** une Mine neuve sans citoyen libre ne produit pas. Le stock de 40 donné à l'étape 7 suffit pour ramasser quand même (le ramassage ne demande que du stock et une Banque). La colonie démarre avec 4 citoyens (`initialColonySize = 4`) : sinon le ramassage se fait sans bonus, et le guide le dit.
7. **Dépôt hors de la colonie, ou entrepôt plein :** `DepotCollect` refuse alors l'encaissement avec son propre message. L'étape 5 attend, et la bulle relaie ce message plutôt que d'en inventer un.
8. **Conflits de merge avec `influence-colonie`** (échéance 18:17Z) : `ColonyHubScreen.java` (outils, en-tête du hub qui montre Influence et or), `HubIntendancePage.java` (si l'Influence s'y affiche : nous n'y touchons pas, mais l'ancre `hub.page.intendance` est dans `ColonyHubScreen`), `InterregneMod.java` (deux lignes d'enregistrement de paquets de chaque côté), `Config.java` (ajouts voisins). Le tutoriel ne montre ni ne donne d'Influence. Le rapport listera ces fichiers.
9. **Captures existantes perturbées** si la suspension du tuto en UiShot manque : traité en 5.4, et vérifiable par une cible existante (`hub:overview`) qui ne doit montrer aucune bulle.
10. **Texte :** tout texte du tuto est pratique et en français, sans nom ni histoire inventés. La phrase sur la cité (2.5) et le texte d'XP de l'arbre (0.4) sont signalés comme brouillons.
11. **Joueur membre de plusieurs colonies :** la règle « propriétaire d'abord, sinon le plus petit numéro » est arbitraire. Elle est documentée et testée en JUnit.
12. (rév. 1) **Pose refusée en silence :** traité en 4.4 (état lu dans la vue de colonie, retour à la sous-étape 1).
13. (rév. 1) **Ordre fixe et joueur qui construit en avance :** le guidage saute l'étape déjà faite (2.1). Si Duncan voulait un ordre **imposé** (bâtiment suivant verrouillé tant que le précédent manque), ce serait un changement du catalogue : question posée.

---

## 9. Décisions prises ici (pas réservées à Duncan, mais à relire)

- Facteur d'accélération ×4, limité aux objectifs du parcours non encore atteints.
- Récompenses du tableau 2.4 : une à chaque étape, Couronnes au trésor de la colonie, caisses à l'entrepôt (avec file d'attente), stock de départ pour la Mine et le Dépôt.
- (rév. 1) Les cinq bâtiments de base suivent l'ordre fixe de la fiche (cinq étapes). Construire en avance n'est pas bloqué.
- (rév. 1) L'étape 5 accepte l'encaissement sans Récolte.
- (rév. 1) Le hub ouvert à la fondation compte pour l'étape 2.
- L'overlay ne bloque pas les clics hors de la cible.
- Passer le tuto coupe tout l'affichage pour ce joueur, pas la progression de la colonie.
- Un tuto de première ouverture est « vu » dès la fermeture de son premier écran, même s'il n'est pas allé au bout.

---

## 10. Révision 1 : critiques retenues et écartées

Deux relectures (conformité à la fiche, robustesse face au code). Chaque critique a été vérifiée dans le code avant d'être retenue.

| Critique | Verdict | Où c'est traité |
|---|---|---|
| Numéro de colonie réutilisé, état hérité | Retenue (`politics/ColonyGone` écoute déjà `ColonyDeletedModEvent`) | 2.2, 5.1, 7 |
| 2ᵉ joueur poussé à fonder ; aucun événement de permission | Retenue | 2.2 (texte de l'étape 1, recalcul toutes les 100 ticks), 7 ; question posée sur l'accueil d'un joueur qui rejoint |
| « Chantier en cours » dès l'envoi, alors que la pose peut être refusée | Retenue | 4.4 |
| Hub ouvert à la fondation pendant l'étape 1 | Retenue | 2.6, 5.3 |
| GameTests : le gestionnaire de paquet ne trouve aucune colonie (deux critiques) | Retenue | 5.3 (`Tutorial.handle`), 7 |
| Catalogue sans `Hit` : l'alignement ancre/clic n'est pas acquis | Retenue, **nuancée** : `Ui.BUTTON_H` vaut 18, comme la hauteur écrite en dur dans `clicked()`, donc « Placer » est aligné aujourd'hui. Mais la géométrie est bien calculée deux fois, et la preuve « par construction » était fausse pour cet écran | 4.1 (rectangles partagés + `spotclick`), 7 |
| Bouton « Encaisser » du Dépôt qui vide la réserve | Retenue | 2.7 |
| Événement de construction posté par la démolition et la réparation (deux critiques) | Retenue | 6.1, 7 |
| Durées affichées oubliées (hub, `BuildWindowPricing`) (deux critiques) | Retenue | 2.3, 6.2 |
| Caisses perdues si l'entrepôt les refuse | Retenue | 2.4 |
| Tuto actif sur les colonies des outils de test (serveur), et dans RouteShot et ShaderBench (client) (deux critiques) | Retenue | 5.4, 6.2 |
| Scénario : attente en temps réel de `GAME_MIN_MS` ; `MineCollect.onAction` prend un `IPayloadContext` (deux critiques) | Retenue | 6.2, 7 |
| Mine : deux écrans, un seul id d'ancre ambigu | Retenue | 4.1 |
| Bulle de fin non cliquable hors écran ; « Passer » impossible hors écran et sans colonie | Retenue | 2.5, 4.3, 5.2 (`/tuto`) |
| Étape 9 groupée « dans l'ordre que le joueur veut » : écart à l'ordre fixe | Retenue | 2.1 (15 étapes) ; question sur un ordre imposé (risque 13) |
| Pas de récompense aux étapes 1, 2 et 11 | Retenue | 2.4 |
| Sous-étapes sans prédicat « fait » | Retenue | 3 (sous-étapes de lecture validées par le survol, ou au bout de 8 s) |
| Colonne du hub qui défile, ancre hors écran, captures existantes changées | Retenue | 4.1 |
| Arbre K : onglets = catégories, pas classes | Retenue | 3 |
| Tuto du catalogue qui n'apprend pas à poser | Retenue | 3 |
| Distance dans la bulle de fin ; `CityZone` posée par la commande de musique, pas par `/cite` | Retenue | 0.5, 2.5 |

Aucune critique n'a été écartée ; une seule est nuancée (catalogue, hauteur de « Placer »). Le calcul d'attente de 2.3 avait aussi une erreur que les critiques n'avaient pas relevée (9 constructions de niveau 1 au lieu de 10) : corrigée.
