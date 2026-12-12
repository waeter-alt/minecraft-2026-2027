# Tutoriel n°1 : document de conception

Chantier `tutoriel-1`, branche `feature/tutoriel`, base `278fa3cd` (origin/main du 2026-12-12). Référence : `.claude/oneshot/tutoriel-1/fiche.md`.
Ce document a été écrit après une lecture seule du code. Aucune tâche lourde n'a été lancée.

---

## 0. Ce que la fiche demande et que le code de `main` ne permet pas (à lire d'abord)

Points où un critère de la fiche est impossible, ou ambigu, face à ce qui est sur `main`. Aucun n'est contourné en silence. Chacun est repris dans les questions du résultat.

1. **« Hub de l'hôtel de ville : onglets, recherche, Intendance » : il n'y a pas de recherche sur `main`.**
   L'Université a été retirée. `ResearchManagerMixin` neutralise les recherches, et le menu de recherche promis dans l'hôtel de ville (mémoire `townhall-unlocks-and-research`) n'a jamais été construit. Le hub (`ColonyHubScreen`) a ces pages : Vue d'ensemble, Bâtiments, Citoyens, Intendance, Murailles, Diplomatie. Il a aussi ces outils : Carte, Statistiques, Réglages, Permissions, Apparence. Il n'a ni recherche ni champ de recherche.
   Le tuto du hub couvrira donc les onglets et l'Intendance. L'étape « recherche » n'est pas construite. Elle s'ajoutera dans le même moteur (une étape de guide de plus) quand le menu existera.

2. **« GameTest par étape, validée sur la vraie action » : le serveur de GameTests n'a aucune colonie MineColonies** (`outils-de-test.md` §2, et tous les tests existants travaillent sur des colonies de remplacement `Proxy`).
   Les GameTests valident donc chaque étape à partir du **point d'entrée réel de l'événement** :
   - pour une construction, un vrai `BuildingConstructionModEvent` posté sur le bus de MineColonies, comme le fait `InstantBuilder.complete` ;
   - pour une visite ou un tuto de première ouverture, le vrai gestionnaire de paquet ;
   - pour la Récolte et les Filons, le crochet appelé par `DepotCollect` et `MineCollect`.
   La chaîne complète (vrai chantier `InstantBuilder`, vrai `DepotCollect.onAction`, vrai `MineCollect.onAction`, sur une vraie colonie) est prouvée à part, par un scénario `tutoriel` sur `runServer`. C'est la seule façon d'avoir une vraie colonie sans client. Je le signale comme un écart de forme : ce sont deux preuves complémentaires, pas une seule.

3. **« Monde de test déposé dans les saves » : quelles saves ?**
   La règle du lancement interdit d'écrire dans le dépôt principal, sauf `.claude/testing.flag`. Le monde sera donc déposé dans `mod/run/client/saves/Tuto_premiere_connexion/` **du worktree**. Le client du worktree peut l'ouvrir tel quel. Le copier dans les saves du client de Duncan (dépôt principal) demande son accord ou celui du manager.

4. **Arbre de compétences : « comment gagner de l'XP ».**
   Sur `main`, les points de Puffish Skills viennent de `kill_entity` (`docs/arene-pvp-et-progression.md`, l.81). Le système d'XP maison est sur `feature/rpg-sorts-xp`, qui n'est pas mergée. Le texte du tuto décrira `main` : on gagne de l'XP en battant des créatures. Ce texte sera faux dès que le RPG sera mergé. Il est donc marqué « à revoir au merge du RPG » dans le code et dans `mod/docs/tutoriel.md`.

5. **Nudge vers la cité impériale : la direction n'existe que si la cité est connue du monde.**
   La position vient de `CityZone`, déjà synchronisée au client pour la musique (`ClientMusic.setCityZone`). Un monde neuf (dont le monde de test du tuto) n'a pas de cité tant que `/cite` n'a pas été lancé. Dans ce cas, le message donne envie d'y aller sans donner de direction. On n'invente aucune géographie (`feedback-no-invented-lore`).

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
| 2 | `hub` | — | parcours du hub : cliquer « Bâtiments », puis « Intendance » | au-dessus de l'hôtel de ville |
| 3 | `entrepot` | `warehouse` niveau ≥ 1 | — | hôtel de ville (« pose-le près de l'hôtel de ville ») |
| 4 | `depot` | `depot_regional` niveau ≥ 1 | — | hôtel de ville |
| 5 | `recolte` | premier encaissement avec la Récolte (`COMPTOIR_CASH_BONUS`, au moins une caisse envoyée) | ouvrir la fenêtre du Dépôt (pour un joueur qui n'a pas fait l'encaissement) | au-dessus du Dépôt |
| 6 | `banque` | `banque_regionale` niveau ≥ 1 | — | hôtel de ville |
| 7 | `mine` | `mine_couronnes` niveau ≥ 1 | — | hôtel de ville |
| 8 | `filons` | premier ramassage avec les Filons (`COLLECT_BONUS`, montant > 0) | ouvrir la fenêtre de la Mine | au-dessus de la Mine |
| 9 | `base` | `residence`, `cook`, `farmer`, `lumberjack`, `chickenherder`, chacun niveau ≥ 1, **dans l'ordre que le joueur veut** | — | hôtel de ville |
| 10 | `hotel_de_ville_2` | `townhall` niveau ≥ 2 | — | au-dessus de l'hôtel de ville |
| 11 | `fin` | — | message de fin lu (bulle fermée, ou 10 s passées) | aucune |

Pourquoi les cinq bâtiments de l'étape 9 sont groupés : la fiche les cite dans un même segment, et les imposer un par un ne ferait que ralentir le joueur. La carte du HUD les montre cochés un par un, dans l'ordre de la fiche. Le guidage propose toujours le premier qui manque.

Pour la visite des étapes 5 et 8 : celui qui fait la Récolte ou les Filons a aussi fait la visite. Un 2ᵉ joueur, pour qui l'objectif de colonie est déjà atteint, n'a qu'à ouvrir la fenêtre du Dépôt (ou de la Mine) pour voir la visite guidée du bouton « Récolter » (ou « Ramasser »). Cela suit la décision de la fiche : un 2ᵉ joueur ne refait pas les constructions, mais il a les visites des menus.

Une étape dont l'objectif est déjà atteint quand le joueur y arrive (bâtiment construit hors tuto, ou par un autre membre) est validée sans attendre. Au premier passage du serveur sur une colonie qu'il ne connaît pas encore, il relit les bâtiments existants de la colonie (`IColony.getBuildingManager()`) et coche les objectifs déjà atteints. Conséquence : une colonie déjà au niveau 2 d'hôtel de ville (SandboxV2, ColoniesV2…) n'a plus que des visites à faire. Ses récompenses ne sont jamais versées pour des constructions faites avant le tuto (voir 2.4).

### 2.2 Quelle colonie pour un joueur

- Avant d'avoir une colonie, le joueur est à l'étape 1. Cet état est purement joueur : rien n'est stocké côté colonie.
- Colonie de référence d'un joueur : celle dont il est propriétaire (`IColonyManager.getIColonyByOwner`). Sinon, la première colonie dont il est membre (`Permissions`), par ordre de numéro.
- `ColonyCreatedModEvent` (déjà utilisé par `ColonyColors`) crée l'entrée de la colonie dans `TutorialData`.
- Colonie supprimée : son entrée est oubliée au premier accès qui ne la trouve plus.

### 2.3 Accélération des premières constructions

**Facteur proposé : ×4** (la durée est divisée par 4, arrondie au-dessus, minimum 5 s).

- Durées actuelles (`interregne-server.toml`) : niveau 1 = 30 s, niveau 2 = 52 s. Le parcours compte 9 constructions de niveau 1 et l'hôtel de ville niveau 2, soit 9 × 30 + 52 = **322 s d'attente**, plus de 5 min sur un parcours visé de 15 min.
- Avec ×4 : 9 × 8 + 13 = **85 s**. Le spectacle du chantier (blocs qui volent, barre de progression) reste visible 8 s, ce qui suffit pour comprendre qu'on construit. À ×6 ou plus, le chantier ne durerait que 5 s : le joueur ne verrait plus le spectacle et n'apprendrait pas que les vraies constructions prennent du temps.
- **Ce qui est accéléré :** seul un ordre de construction (pas une réparation, pas une décoration) qui correspond à un objectif de colonie **pas encore atteint** du parcours : même type de bâtiment, même niveau visé. Par exemple, le premier Entrepôt niveau 1. Un deuxième Entrepôt, ou un Entrepôt niveau 2, n'est pas accéléré. Une fois le parcours de la colonie fini, plus rien n'est accéléré.
- Passer le tuto (5.2) n'arrête pas l'accélération des objectifs de la colonie : elle est attachée à la colonie, pas au joueur. Cela évite qu'un joueur qui passe le tuto pénalise ses co-équipiers qui le suivent.
- **Où :** `TutorialSpeed.seconds(IColony, IServerWorkOrder, int base)` est appelée dans le constructeur de `ConstructionSite` (`durationTicks`) et dans le message « Chantier lancé (durée …) » d'`InstantBuilder.proceed`. Côté client, la durée affichée par le catalogue (`CatalogueScreen` l.899) et la fenêtre de hutte (`HutScreen` l.1305, `UpgradeOffer`) passe par la même fonction pure `TutorialSpeed.apply(base, accéléré)`. Le drapeau « accéléré » vient du paquet de synchronisation : la liste des (bâtiment, niveau) encore accélérés pour la colonie du joueur. Sans ce passage, le catalogue annoncerait 30 s pour un chantier de 8 s.

### 2.4 Récompenses

Elles sont versées **une fois par colonie et par étape**, au moment où l'objectif de colonie est atteint **pendant le tuto** : pas pour un bâtiment qui existait avant (2.1), et pas deux fois si deux joueurs sont dans la colonie. Les Couronnes vont au **trésor régional de la colonie** (`RegionalTreasury.credit`, qui n'est pas plafonné, comme un remboursement), pas dans la bourse d'un joueur. Ainsi, aucun joueur ne peut les récolter en boucle. Les caisses vont à l'entrepôt (`CrateStores.storeInWarehouse`). Pas d'Influence ni d'objet rare : ces deux cas sont réservés à Duncan (fiche).

| Étape | Récompense proposée | Pourquoi |
|---|---|---|
| 1 Hôtel de ville | rien de plus | il est gratuit, et la fondation verse déjà 500 Couronnes au trésor (`foundingTreasury`) |
| 3 Entrepôt | 10 Couronnes | à peu près son prix (8), l'étape ne coûte rien au joueur |
| 4 Dépôt | 10 Couronnes **+ 3 caisses du type de la région déposées dans la réserve du Dépôt** | sans ce dépôt, la réserve d'un Dépôt neuf est vide (1 caisse toutes les 300 s au niveau 1) : la Récolte de l'étape 5 répondrait « Réserve vide » |
| 5 Récolte | 10 Couronnes | |
| 6 Banque | 10 Couronnes | |
| 7 Mine | 10 Couronnes **+ 40 Couronnes de stock déposées dans la Mine** (`setStockMilli`) | une Mine neuve produit 100 Couronnes/h au niveau 1 : sans ce stock, le premier ramassage des Filons porterait sur 1 ou 2 Couronnes, et un bonus sur un montant aussi faible ne montre rien |
| 8 Filons | 10 Couronnes | |
| 9 Base (5 bâtiments) | 15 Couronnes **+ 1 caisse de bois + 1 caisse de pierre** à l'entrepôt | ce sont exactement les caisses demandées pour passer l'hôtel de ville au niveau 2 (`cratesLevel2 = bois:1,pierre:1`). Le Dépôt ne produit qu'un seul type de caisse, celui de la région : sans ce don, l'étape 10 pourrait être bloquée, faute de route ou de marché |
| 10 Hôtel de ville niveau 2 | 25 Couronnes | marque la fin du parcours |

Bilan, comparé à l'économie actuelle :
- Couronnes versées au trésor : 100, plus 40 en stock de mine, soit **140**. C'est 28 % de la dotation de fondation (500), ou 1 h 24 de production d'une Mine niveau 1.
- Le parcours coûte 9 × 8 + 16 = 88 Couronnes. Il rapporte donc à peu près ce qu'il coûte, avec un peu de marge. Ces récompenses n'ouvrent rien qu'un joueur n'aurait pas eu en une à deux heures de jeu.
- Les caisses données : 3 (type de la région) + 2. Au prix de rachat du Marché (25 l'une), cela vaut 125 Couronnes, et c'est le strict nécessaire pour que le parcours ne bloque pas.

Les montants sont des constantes dans `TutorialRewards` (comme `MineTuning`), et un test JUnit plafonne leur total (6.1).

### 2.5 Fin du parcours, cité impériale et accroche du chantier n°2

- **Étape 11 :** une bulle (sur l'écran de jeu, sans assombrir) félicite le joueur. Elle donne envie d'aller voir la cité impériale, avec **seulement la direction** : un point cardinal parmi 8 et une distance arrondie, calculés depuis `CityZone` côté client. Elle ne montre aucune flèche vers la cité et ne décrit pas ce qu'on y trouve (décision de Duncan du 2026-12-11). Le texte est pratique. La seule phrase d'ambiance possible reste un brouillon signalé (question 3). Sans `CityZone` connue, la phrase de direction est omise.
- **Accroche du chantier n°2 :** `TutorialHooks.afterParcours(ServerPlayer, IColony)`, une liste de `BiConsumer` appelés à la validation de l'étape 11, vide dans ce chantier. Côté données, `Parcours` garde ses étapes dans une liste ordonnée, et un champ `next` de l'énumération `Chapitre` (`COLONIE`, `DEFENSE`, `ATTAQUE`) permet au chantier n°2 d'ajouter ses étapes après `fin` sans toucher aux nôtres. Seul `COLONIE` est rempli ici.

---

## 3. Les tutos de première ouverture (lot 3)

Ils utilisent le même moteur (mêmes guides, même overlay). Un id par système, stocké par joueur :

| Id | Écran (détection) | Sous-étapes (chacune validée par une action réelle) |
|---|---|---|
| `catalogue` | `CatalogueScreen` | 1. Cliquer une autre catégorie (la catégorie affichée change). 2. Cliquer une carte (la sélection change). 3. Le cadre éclaire le prix et « Placer ». L'étape se valide quand le joueur clique « Placer » ou ferme le catalogue |
| `hub` | `ColonyHubScreen` | 1. « Bâtiments » (la page change). 2. « Intendance » (la page change). 3. L'outil « Tutoriel » est éclairé, et l'étape se valide à la fermeture. (Pas de « recherche » : voir 0.1) |
| `arbre` | `net.puffish.skillsmod.client.gui.SkillsScreen`, détecté par le nom de sa classe (aucune dépendance de compilation) | 1. Changer d'onglet de classe (le champ privé `optActiveCategoryId` change, lu par réflexion). 2. Les points et la barre d'XP sont expliqués, et l'étape se valide à la fermeture (Échap) |
| `hdv` | `ServiceScreen` en mode Hôtel des ventes | 1. Le cadre éclaire un bouton d'achat (le prix est dans le bouton, vert si payable). 2. Cliquer l'onglet « Vendre à l'Empire » (l'onglet change) |
| `boutique` | `ShopScreen` (n'importe quel marchand, une seule fois) | 1. Le cadre éclaire un bouton d'achat. 2. Changer de catégorie ou ouvrir « Revendre » (s'il n'y en a pas, l'étape se valide à la fermeture) |

- **Le tuto ne se rejoue pas :** l'id est marqué « vu » dès la fermeture du premier écran ouvert, que le tuto soit allé au bout ou non. Le client envoie aussitôt `TutorialActionPayload.SEEN`, et le serveur l'écrit dans `TutorialData`. La 2ᵉ ouverture ne déclenche donc rien, même après une reconnexion ou sur un autre PC.
- **Pendant le parcours :** le catalogue de l'étape 1 et le hub de l'étape 2 sont guidés par le parcours lui-même, qui marque `catalogue` et `hub` comme vus. Un même écran n'a donc jamais deux guides en même temps. Règle de priorité : le parcours passe toujours avant un tuto de première ouverture.
- **La Table de Liaison est hors de ce chantier** (fiche) : rien n'est construit pour elle.

---

## 4. Le moteur d'overlay (lot 1)

### 4.1 Cibles : `client/tutorial/Anchors`

L'interface du mod se dessine en mode immédiat : `Ui.button`, `Ui.navItem`, `BodyKit.bigButton`… Les zones cliquables sont des `Hit` recalculés à chaque image. Il n'y a donc pas de widget stable à désigner. Le moteur utilise un registre de cibles par image :

- `Anchors.mark(String id, int x, int y, int w, int h)` est appelé **à la même ligne, avec les mêmes valeurs** que l'ajout du `Hit` correspondant. C'est ce qui garantit, par construction, que la cible éclairée est bien le bouton cliquable.
- `Anchors` est vidé à `ScreenEvent.Render.Pre`. L'overlay le lit à `ScreenEvent.Render.Post`.
- Une cible dans une zone qui défile (`PageScreen`) n'est marquée que si elle est visible dans la zone de découpe. Sinon, l'overlay montre la flèche au bord de la zone avec « Fais défiler ».
- Ids prévus (liste fermée, constantes dans `Anchors`) :
  - `catalogue.categorie.<need>`, `catalogue.carte.<buildingId>`, `catalogue.placer` ;
  - `construction.valider` (`BuildModeScreen`) ;
  - `ferme.culture` (première culture de `CropChoiceScreen`) ;
  - `hub.page.<page>`, `hub.outil.tutoriel` ;
  - `depot.recolter`, `mine.ramasser` (dans `BodyKit.bigButton` / `buttonPair`, qui reçoivent un id facultatif) ;
  - `hdv.acheter`, `hdv.onglet.vendre`, `boutique.acheter`, `boutique.categorie` ;
  - `arbre.onglets`, `arbre.points` : calculés par réflexion à partir du champ `bounds` de `SkillsScreen` et de ses constantes. Si la réflexion échoue, il n'y a pas de projecteur, la bulle reste seule, et une ligne de journal le signale.

### 4.2 Rendu : `client/tutorial/Overlay`

Dessiné à `ScreenEvent.Render.Post`, au-dessus de l'écran, dans l'espace GUI déjà mis à l'échelle. Il suit donc l'échelle GUI sans calcul de plus.

- **Assombrissement :** quatre `fill` autour du trou (noir à 60 %). Un cadre doré de 2 px entoure la cible et pulse doucement, en opacité, sur environ 1,2 s.
- **Flèche de menu :** une grosse flèche dorée de 16 × 16 unités GUI, dessinée par code avec des `fill`, sans texture vanilla détournée. Elle se place du côté où la place est la plus grande autour de la cible et rebondit de 3 unités vers elle.
- **Bulle :** fond parchemin (`Palette.PAPER`, bord `Palette.EDGE`), largeur `min(180, largeur écran - 16)`, texte avec `Ui.wrapped`, hauteur calculée. Elle se place du côté opposé à la flèche et reste toujours entière à l'écran (repli : en haut ou en bas de l'écran). Elle montre une ligne « Étape n/11 » et le lien « Passer le tuto » en petit, en bas à droite, avec son propre `Hit`.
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
- **Carte d'étape :** un rectangle compact au bord gauche, centré verticalement, sous la limite de 120 unités de large. Il porte l'icône de l'étape, « Étape n/11 » et une ligne d'action (par exemple « Construis l'Entrepôt »). À l'étape 9, une ligne de 5 icônes est cochée une à une. Le texte passe par `Ui.fit` et ne déborde jamais.
- **Mode construction** (`BuildMode` met `hideGui = true`) : la carte et la flèche de bord ne s'affichent pas, car les couches GUI sont masquées. L'overlay de `BuildModeScreen` prend alors le relais (c'est un écran, donc `ScreenEvent.Render.Post` passe), avec sa propre bulle « Clique sur le sol pour poser, puis Valider la construction ».

### 4.4 Guides (sous-étapes) : `client/tutorial/Guides`

Un guide est une liste ordonnée de `GuideStep(Predicate<Screen> écran, String ancre, String texte, BooleanSupplier fait)`. La sous-étape affichée est la première dont `fait` est faux, et seulement si l'écran courant lui correspond. `fait` lit un état réel : l'écran ouvert, la sélection du catalogue (`Signals.catalogueSelection`), la page du hub, `BuildMode.active()` / `hasBuilding()`, l'objet tenu en main… Les seuls ajouts dans le code existant sont des **signaux d'une ligne**, `Signals.fire("catalogue.select", id)`, aux endroits où l'état est privé (sélection du catalogue, page du hub, onglet d'un `ServiceScreen` / `ShopScreen`).

Exemple, étape 3 (Entrepôt) :
1. Hors écran, sans baguette en main : la carte HUD dit « Prends la baguette de construction (clic droit) » et la flèche 3D est au-dessus de l'hôtel de ville.
2. `CatalogueScreen` : la cible est `catalogue.categorie.fundamentals`, faite quand la catégorie affichée est Fondamentaux.
3. `CatalogueScreen` : la cible est `catalogue.carte.warehouse`, faite quand l'Entrepôt est sélectionné.
4. `CatalogueScreen` : la cible est `catalogue.placer`, faite quand le mode construction est actif.
5. `BuildModeScreen` : bulle « Pose-le près de l'hôtel de ville », puis la cible `construction.valider` quand un fantôme est posé.
6. Après l'envoi, la carte HUD dit « Chantier en cours… ». L'étape est validée par le serveur à la fin du chantier.

---

## 5. État, réseau, passer et rejouer

### 5.1 Données

`tutorial/TutorialData extends SavedData` (nom `interregne_tutorial`, overworld, même schéma que `RegionalTreasury`) :
- `colonies` : clé `RegionalTreasury.keyOf(colony)` → objectifs atteints (ensemble d'ids, dont les 5 de `base`), étapes récompensées, « parcours fini » ;
- `players` : UUID → visites faites, tutos de première ouverture vus, `passe` (booléen), `fin_lue`.

Tout est écrit sur le thread serveur. Il n'y a ni accès concurrent ni double récompense.

### 5.2 Passer, reprendre, rejouer

- **Passer le tuto** (lien de la bulle, ou bouton de la page du hub) : `passe = true` pour ce joueur. Plus de bulle, de carte, de flèche ni de tuto de première ouverture. Les objectifs de colonie continuent à se cocher sans rien afficher, et les récompenses suivent la colonie (2.3, 2.4).
- **Page « Tutoriel » du hub :** un nouvel outil dans `ColonyHubScreen.tools()`. Il ouvre `TutorialScreen` (un `PageScreen` dans le cadre du hub, comme Permissions). Elle montre la liste des 11 étapes, cochées, avec l'étape en cours en surbrillance, et deux boutons :
  - **« Reprendre le tuto »** si le tuto a été passé (remet `passe = false`), sinon **« Passer le tuto »** ;
  - **« Rejouer les visites guidées »** : efface les visites et les tutos de première ouverture vus de ce joueur, et remet `passe = false` ; le parcours reprend à la première visite non faite. Les constructions déjà faites ne se refont pas : on ne démolit rien.
- La première connexion d'un joueur neuf lance le tuto d'office, sans demander : c'est le mot d'ordre « tenir par la main ».

### 5.3 Paquets

- `TutorialSyncPayload` (serveur → client), envoyé à la connexion, au changement de colonie et à chaque changement d'état. Il contient : les objectifs de colonie atteints, les visites, les tutos vus, `passe`, la liste des (bâtiment, niveau) encore accélérés, et l'id de la colonie de référence. Il est enregistré par `Net.toClient` avec une lambda (règle du serveur dédié).
- `TutorialActionPayload` (client → serveur) : `VISIT(stepId)`, `SEEN(firstOpenId)`, `SKIP`, `RESUME`, `REPLAY`, `FIN_LUE`. Le serveur vérifie tout. Une visite n'est acceptée que pour l'étape en cours du joueur, ce qui évite qu'un paquet forgé saute des étapes ; de toute façon, une visite ne rapporte rien.

### 5.4 Désactivation pour les outils de test et les mondes existants

- **UiShot, scénarios et PlayDriver désactivent le tuto côté client**, sauf pour les cibles `tuto*`. Sinon, toutes les captures existantes (catalogue, hub, boutiques) seraient recouvertes par un tuto de première ouverture, et les rapports `Layout problems` changeraient. `ClientTutorial.suspended` est levé par `UiShot.start` et rétabli à la fin.
- Config serveur `tutorial.enabled` (par défaut `true`), écrite dans `mod/env/config/interregne-server.toml` par `captureConfig`, et dans le pack si on veut la couper sur un serveur.
- Le joueur `Dev` des mondes de test (SandboxV2…) a déjà une colonie au niveau 2 ou plus : ses objectifs de colonie sont cochés à la relecture (2.1), et il ne lui reste que les visites. C'est voulu : c'est ainsi qu'on vérifiera le comportement d'un 2ᵉ joueur. Pas de compatibilité de vieilles sauvegardes au-delà (`feedback-no-old-save-compat`).

---

## 6. Fichiers

### 6.1 Nouveaux

Commun / serveur (`mod/src/main/java/fr/kodistan/interregne/tutorial/`) :
- `Parcours.java` : étapes, chapitres, et calcul pur de « étape en cours » et « ce qui est accéléré ». Aucune classe MineColonies, donc testable en JUnit.
- `TutorialData.java` : le `SavedData`.
- `Tutorial.java` : la façade serveur. Elle contient les abonnements (`BuildingConstructionModEvent`, `ColonyCreatedModEvent`, connexion), les gestionnaires de paquets, et les crochets `onRecolte(IColony, ServerPlayer)` et `onFilons(IColony, ServerPlayer)`. Chaque point d'entrée prend la colonie explicitement : les GameTests passent une colonie de remplacement.
- `TutorialRewards.java`, `TutorialSpeed.java`, `TutorialHooks.java`, `FirstOpen.java` (les ids).

Réseau : `network/TutorialSyncPayload.java`, `network/TutorialActionPayload.java`.

Client (`client/tutorial/`) : `ClientTutorial`, `Anchors`, `Signals`, `Guides`, `Overlay`, `WorldArrows`, `TutorialHud`, `TutorialScreen`, `SkillsTreeProbe` (la réflexion sur Puffish).

Tests et outils :
- `src/test/java/fr/kodistan/interregne/tutorial/ParcoursTest.java` : ordre ; étape en cours ; 2ᵉ joueur ; passer, reprendre, rejouer ; groupe `base` dans un ordre quelconque ; accélération ; aucune étape sans moyen d'être validée.
- `TutorialRewardsTest.java` : total des Couronnes ≤ 30 % de `foundingTreasury`, caisses de `base` = besoin de `cratesLevel2`.
- `dev/gametest/TutorielTests.java` (voir 7).
- `dev/TutorielScenario.java`, ajouté à `ScenarioRunner.SCENARIOS` sous `tutoriel`.
- `tools/tuto_world.sh` (le monde de test, voir 7).

Docs : `mod/docs/tutoriel.md`. Ajouts à `mod/docs/outils-de-test.md` : les cibles UiShot `tuto*`, le scénario `tutoriel`, le monde.

### 6.2 Modifiés (petits crochets)

| Fichier | Changement |
|---|---|
| `colony/ConstructionSite.java` | `durationTicks` passe par `TutorialSpeed.seconds(colony, order, …)` |
| `colony/InstantBuilder.java` | durée du message « Chantier lancé » via `TutorialSpeed` |
| `region/DepotCollect.java` | une ligne après un encaissement avec bonus réussi : `Tutorial.onRecolte(colony, player)` |
| `economy/mine/MineCollect.java` | une ligne après un ramassage avec bonus réussi : `Tutorial.onFilons(colony, player)` |
| `client/hut/ColonyHubScreen.java` | `Anchors.mark` sur les pages et les outils, outil « Tutoriel », signal de changement de page |
| `client/catalogue/CatalogueScreen.java` | ancres (catégories, cartes, Placer), signaux (catégorie, sélection), durée accélérée |
| `client/build/BuildModeScreen.java` | ancre `construction.valider` |
| `client/blocks/CropChoiceScreen.java` | ancre `ferme.culture` |
| `client/hut/BodyKit.java` | id d'ancre facultatif sur `bigButton` et `buttonPair` |
| `client/hut/DepotBody.java`, `client/hut/MineBody.java` | passent `depot.recolter` et `mine.ramasser` |
| `client/hut/HutScreen.java`, `client/hut/UpgradeOffer.java` | durée affichée accélérée |
| `client/cite/ServiceScreen.java`, `client/cite/ShopScreen.java` | ancres et signal d'onglet ou de catégorie |
| `client/dev/UiScenarios.java`, `client/dev/UiShot.java` | cibles `tuto*`, suspension du tuto hors de ces cibles |
| `dev/ScenarioRunner.java` | scénario `tutoriel` |
| `InterregneMod.java` | enregistrement des 2 paquets |
| `Config.java` | `tutorial.enabled` |

On ne touche **pas** à `Influence.java`, au stockage de l'Influence ni à `InterregneHud.java` (chantier parallèle `influence-colonie`).

---

## 7. Comment chaque critère de « fini » sera prouvé

| Critère de la fiche | Preuve |
|---|---|
| Build vert | `./gradlew build --console=plain -q` via `heavy.sh` |
| JUnit vert | `./gradlew test` : `ParcoursTest`, `TutorialRewardsTest`, plus la suite existante |
| Chaque étape se valide sur la vraie action (GameTest par étape) | `TutorielTests` : un test par étape 1 à 11. Construction : un vrai `BuildingConstructionModEvent` posté sur le bus de MineColonies avec un bâtiment de remplacement du bon type (`BuildingEntry` lu dans le vrai registre de MineColonies) et une colonie de remplacement (même modèle que `DepotTests`). Visites et fin : le vrai gestionnaire de `TutorialActionPayload` avec un `FakePlayer`. Récolte et Filons : les crochets `Tutorial.onRecolte` et `onFilons`. Chaque test vérifie aussi qu'une **fausse** action ne valide pas l'étape (mauvais bâtiment, mauvais niveau, visite d'une étape qui n'est pas en cours). **Et** le scénario `tutoriel` sur `runServer` (sans client), qui fonde une vraie colonie (comme `PlaytestBot`), joue chaque construction par le vrai `InstantBuilder` (comme `/playtest hutte`), appelle les vrais `DepotCollect.onAction` et `MineCollect.onAction` avec un `FakePlayer` placé dans la colonie, puis écrit PASS/FAIL par étape. Voir 0.2 |
| Avancement par colonie (2ᵉ joueur) | GameTest `deuxiemeJoueur` : deux `FakePlayer`, une colonie. Le 1er fait les étapes 1 à 4. Le 2ᵉ est à l'étape 2 (visite du hub), puis passe à l'étape 5, qui ne lui demande que la visite du Dépôt. Les récompenses ne sont pas versées deux fois |
| Passer et relancer | GameTests `passer`, `reprendre`, `rejouer` : état après chaque paquet, les visites sont effacées, les objectifs de colonie gardés |
| Accélération appliquée | GameTest `acceleration` : `TutorialSpeed.seconds` donne 8 pour le premier Entrepôt niveau 1, 30 pour le deuxième, 30 une fois le parcours fini. JUnit pour la règle pure. Dans le scénario, une ligne mesure la durée réelle du chantier (ticks entre le début et la fin) |
| Récompenses appliquées | GameTest `recompenses` : solde du trésor avant et après, une seule fois même si l'événement revient, rien pour un bâtiment présent avant le tuto. Caisses : dans le scénario, l'entrepôt réel est relu |
| Tuto de première ouverture non rejoué à la 2ᵉ ouverture | GameTest `premiereOuverture` (le paquet `SEEN` est persisté et resynchronisé) et JUnit (le guide ne s'active pas si l'id est vu). En UiShot, la cible `tuto-premiere-2e` rouvre le catalogue après `SEEN` et vérifie qu'aucune ancre ni bulle n'est dessinée (ligne `spots: 0` dans le rapport) |
| UiShot de l'overlay sur chaque écran guidé, 3 échelles dont la plus petite | Nouvelles cibles `tuto:<guide>:<sous-étape>` qui forcent l'état du client et ouvrent l'écran avec les données factices existantes : catalogue (catégorie, carte, Placer), mode construction (si `BuildMode.begin` marche en UiShot, sinon voir les risques), choix de culture, hub (Bâtiments, Intendance, outil Tutoriel), page Tutoriel, Dépôt (Récolter), Mine (Ramasser), Hôtel des ventes (acheter, vendre), boutique, arbre K, carte HUD, bulle de fin. Tailles : `1553x1011@4,1553x1011@2,854x480@2,1553x1011@1`. Pour chaque capture, le rapport ajoute `spot <ancre> x y w h` et des lignes `!` (`nospot` si l'ancre attendue n'a pas été marquée, `spot-offscreen`, `bubble-cut`). **« La cible tombe sur le bon bouton »** : vrai par construction, puisque l'ancre est marquée avec les mêmes valeurs que le `Hit`. C'est vérifié par la ligne `spot` (non vide, dans la fenêtre) et par l'agent critique qui relit chaque planche |
| Capture en jeu des flèches | Cibles UiShot `tuto-fleche-dessus` et `tuto-fleche-bord` sur une copie de SandboxV2 (sa colonie a un hôtel de ville). `commands=` pose un Dépôt (`/playtest hutte {colony} depot 1`). La cible force l'étape 5, fait regarder le joueur vers le Dépôt (flèche au-dessus), puis à l'opposé (flèche de bord). Écran fermé, capture du rendu du monde avec le HUD |
| Monde de test prêt à ouvrir | `tools/tuto_world.sh`, sur le modèle de `fermes_galerie_world.sh` : `runServer` avec un `server.properties` à lui (monde plat de plaine, survie, paisible), arrêté par le scénario `tuto-monde` une fois le point d'apparition fixé au centre d'un terrain libre de 64 × 64 ; `allowCommands` activé dans `level.dat` ; aucune donnée joueur (le joueur `Dev` arrive neuf et reçoit la baguette par `StarterKit`). Le dossier est copié dans `mod/run/client/saves/Tuto_premiere_connexion` du worktree. Vérification : le script relit `level.dat` (survie, commandes) et l'absence de `playerdata/` |
| `checkEnv` sans PROBLÈME | `./gradlew checkEnv` via `heavy.sh` avant le rapport |
| Doc `mod/docs/tutoriel.md` | Écrite au dernier lot : étapes, récompenses, facteur, comment ajouter une étape ou un tuto de première ouverture, ancres, cibles UiShot |
| Rapport | Ce qui marche ; facteur et récompenses (reprendre 2.3 et 2.4) ; ce que Duncan doit tester en jeu (parcours complet dans `Tuto_premiere_connexion`, ressenti des flèches, 2ᵉ joueur réel) ; pièges (6.2, section 8) ; points de conflit avec `influence-colonie` |

Ordre de travail proposé (vagues) :
1. Serveur : `Parcours`, `TutorialData`, `Tutorial`, récompenses, accélération, paquets, crochets, JUnit et GameTests.
2. Client, moteur : `Anchors`, `Overlay`, `Guides`, `TutorialHud`, `WorldArrows`, ancres du catalogue, du mode construction et du hub ; UiShot.
3. Tutos de première ouverture (arbre, Hôtel des ventes, boutique), `TutorialScreen`, fin et cité.
4. Scénario `tutoriel`, monde de test, captures des flèches, doc, `checkEnv`.

Charge lourde prévue : environ 4 builds, 3 passages de GameTests, 1 scénario serveur, 2 à 3 lancements UiShot (un par vague client, toutes cibles groupées), 1 génération de monde. Tout passe par `heavy.sh`.

---

## 8. Risques

1. **Ancres qui dérivent.** Une ancre marquée à côté du `Hit` au lieu de sa ligne, ou après un changement de mise en page. Parade : la règle « même ligne, mêmes variables », les lignes `nospot` d'UiShot, et la relecture critique des planches.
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

---

## 9. Décisions prises ici (pas réservées à Duncan, mais à relire)

- Facteur d'accélération ×4, limité aux objectifs du parcours non encore atteints.
- Récompenses du tableau 2.4 : Couronnes au trésor de la colonie, caisses à l'entrepôt, stock de départ pour la Mine et le Dépôt.
- Les cinq bâtiments de base dans l'ordre que le joueur veut.
- L'overlay ne bloque pas les clics hors de la cible.
- Passer le tuto coupe tout l'affichage pour ce joueur, pas la progression de la colonie.
- Un tuto de première ouverture est « vu » dès la fermeture de son premier écran, même s'il n'est pas allé au bout.
