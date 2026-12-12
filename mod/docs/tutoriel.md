# Tutoriel (chantier tutoriel-1)

Conception complète : `docs/oneshot/tutoriel-1-conception.md`. Le serveur décide de ce qui est fait (paquet `tutorial/`) ; le client montre comment le faire (paquet `client/tutorial/`).

## Client : le moteur

Tout est dans `mod/src/main/java/fr/kodistan/interregne/client/tutorial/`.

| Classe | Rôle |
|---|---|
| `ClientTutorial` | Copie de l'état envoyé par le serveur (`TutorialSyncPayload`, reçu par `clientSink`, branché au `FMLClientSetupEvent`). Étape en cours (`current()`), « Étape n/15 », colonie de référence et ses bâtiments (vue de colonie), envoi des actions (`visit`, `markSeen`, `finLue`, `skip`), sans renvoi à chaque image (5 s au plus tôt). `setSuspended(true)` cache tout pour les outils de test. `isAccelerated(bâtiment, niveau)` sert aux durées affichées. |
| `Anchors` | Registre des cibles par image. Un écran appelle `Anchors.mark(id, x, y, w, h)` **à la même ligne et avec les mêmes valeurs** que le `Hit` du bouton. Dans une zone qui défile : `mark(id, x, y, w, h, hautClip, basClip)`, la cible ne compte comme visible que si elle est entière dans la bande. Vidé à `ScreenEvent.Render.Pre`, lu à `Render.Post`. Ids fermés : constantes et `category(need)`, `card(bâtiment)`, `hubPage(page)` ; un id inconnu est ignoré avec une ligne de journal. |
| `Signals` | Signaux d'une ligne là où l'état d'un écran est privé : `Signals.fire(Signals.HUB_PAGE, page.name())`, `CATALOGUE_CATEGORY` (nom du `Need`), `CATALOGUE_SELECT` (id du bâtiment), `SERVICE_TAB`, `SHOP_CATEGORY`, `SKILLS_CATEGORY`. Un signal appartient à l'écran ouvert quand il est parti : `current(clé)`, `seen(clé, valeur)`. |
| `Guides` | Les sous-étapes. `GuideStep(écran, ancre, texte, fait, lecture)` : la sous-étape montrée est la première qui n'est pas faite **et** dont l'écran est ouvert. « Fait » lit un état réel (écran, signal, `BuildMode.active()`, ancre visible), jamais un bouton « Suivant ». Une sous-étape de **lecture** est faite au survol de sa cible ou au bout de 8 s. Aussi : la carte HUD (`card()`), la cible des flèches dans le monde (`worldTarget()`), la bulle de fin (`finShowing()`). |
| `Overlay` | Dessiné à `ScreenEvent.Render.Post` (priorité la plus basse), en unités GUI : assombrissement autour de la cible, cadre doré pulsé, flèche dorée de 16 unités qui rebondit du côté où il y a le plus de place, bulle parchemin (« Étape n/15 », texte, lien « Passer le tuto »). Sans cible : bulle seule en bas. Cible hors de sa zone de défilement : flèche au bord et « Fais défiler ». Les clics ne sont **jamais** bloqués, sauf sur « Passer le tuto » (`MouseButtonPressed.Pre`, annulé). Appelle `LayoutProbe.layer(2)` : son texte n'est comparé qu'à lui-même dans UiShot. |
| `TutorialHud` | Couche GUI à part (pas dans `InterregneHud`) : carte d'étape à gauche (icône, « Étape n/15 », titre, action, état du chantier, caisses en attente, « Passer : /tuto passer »), flèche au bord de l'écran avec la distance quand la cible est hors champ, bulle de fin. Cachée dès qu'un écran est ouvert, et en mode construction (`hideGui`). |
| `WorldArrows` | Flèche 3D dorée (quads dessinés par code, ni bloc ni entité), pointe en bas, 1,5 bloc, 4 blocs au-dessus du toit le plus haut autour du bâtiment (carte des hauteurs chargée, sinon hutte + 8), tourne et rebondit ; même taille jusqu'à 48 blocs, puis grandit jusqu'à ×3. |

### Les guides du parcours

- **Constructions** (hôtel de ville, Entrepôt, Dépôt, Banque, Mine, Habitation, Restaurant, Ferme, Bûcheron, Poulailler) : catalogue → catégorie du bâtiment (`BuildingUnlocks.groupOf`, puis `CatalogueIndex.Need.of`) → carte → Placer → mode construction : poser au sol (faite quand l'ancre `construction.valider` est visible) → Valider. Ferme : en plus, la première culture de `CropChoiceScreen`.
- **Chantier en cours** : lu dans la vue de colonie (bâtiment du type voulu en chantier, ou posé au niveau 0 pour une étape de niveau 1, ou déjà au niveau visé), jamais déduit du clic sur Valider : le serveur peut refuser la pose par le seul chat. Si rien n'apparaît 3 s après la sortie du mode construction, la carte dit « La pose n'a pas été acceptée : le message est dans le chat. Réessaie » (8 s) et le guide repart du catalogue.
- **Hub** (étape 2) : Bâtiments puis Intendance, puis la visite part. Actif dès que l'hôtel de ville existe dans la vue de colonie, pendant son chantier (le hub s'ouvre tout seul à la fondation).
- **Récolte** (étape 5) : éclaire `depot.recolter`, la bulle explique Récolter et Encaisser. Pour un joueur dont la colonie a déjà encaissé : lecture, puis visite.
- **Filons** (étape 8) : deux sous-étapes, `mine.jouer` puis `mine.encaisser`. Un « Retour » sur l'écran de résultat fait disparaître `mine.encaisser` et ramène le guide à `mine.jouer`. Même règle de lecture pour un 2ᵉ joueur.
- **Hôtel de ville niveau 2** (étape 14) : bulle seule dans le hub (pas d'ancre sur le bouton d'amélioration pour l'instant).
- **Fin** (étape 15) : bulle en haut de l'écran 10 s, non cliquable, fermée plus tôt par l'ouverture d'un écran ; dans les deux cas `FIN_LUE` part. Direction de la cité : un des 8 points cardinaux depuis la zone musicale de la cité (`ClientMusic.cityZone()`, lue par réflexion), sans distance ; omise si la zone n'est pas définie. **La phrase sur la cité est un brouillon** (texte réservé à Duncan).
- **Flèches dans le monde** : au-dessus de l'hôtel de ville (pose les bâtiments près de lui), du chantier en cours, du Dépôt (étape 5), de la Mine (étape 8). Aucune à l'étape 1 sans colonie, ni à la fin.

### Tutos de première ouverture

Le moteur les fait tourner, ils sont déclarés ailleurs : `Guides.registerFirstOpen(id, titre, déclencheur, sous-étapes, maintien)`. Un tuto démarre quand un écran qui correspond à son déclencheur s'ouvre, que l'id n'est pas vu et que le parcours n'a pas de guide sur cet écran (le parcours passe toujours avant). Il est marqué vu (`SEEN`) quand ses sous-étapes sont faites, ou quand le joueur quitte ses écrans (le `maintien` le garde en vie hors écran, par exemple pendant le mode construction pour le catalogue). Quand le parcours guide le catalogue, le mode construction ou le hub, il marque lui-même `catalogue` ou `hub` comme vus.

### Ajouter une étape ou un tuto

1. Étape du parcours : l'ajouter dans `tutorial/Parcours` (serveur), puis son guide dans `Guides.courseGuide()` (un cas de plus, ou rien si c'est une construction : le guide générique la prend).
2. Nouvelle cible : une constante dans `Anchors` (ou un préfixe), puis `Anchors.mark` dans l'écran, à la ligne de son `Hit`.
3. État privé d'un écran à suivre : une constante dans `Signals`, puis `Signals.fire` à la ligne où le champ change.

### Les ancres

Liste fermée, constantes de `Anchors`. Chaque ancre est marquée par son écran à la ligne du bouton qu'elle désigne.

| Ancre | Écran | Bouton |
|---|---|---|
| `catalogue.categorie.<need>` | `CatalogueScreen` | onglet de catégorie (`fundamentals`, `food`…) |
| `catalogue.carte.<bâtiment>` | `CatalogueScreen` | carte d'un bâtiment (zone qui défile) |
| `catalogue.placer` | `CatalogueScreen` | « Placer » |
| `construction.valider` | `BuildModeScreen` | « Valider la construction », une fois le fantôme posé |
| `ferme.culture` | `CropChoiceScreen` | première culture (zone qui défile) |
| `depot.recolter` | fenêtre du Dépôt | « Récolter » |
| `mine.jouer` | fenêtre de la Mine | gros bouton « Ramasser », qui lance les Filons |
| `mine.encaisser` | résultat des Filons | premier bouton de la paire (encaisse avec le bonus) |
| `hub.page.<page>` | `ColonyHubScreen` | page de la colonne de gauche (`buildings`, `intendance`…), marquée même hors de la zone visible |
| `hub.outil.tutoriel` | `ColonyHubScreen` | outil « Tutoriel » (même règle de défilement) |
| `hdv.acheter`, `hdv.onglet.vendre` | `ServiceScreen` (Hôtel des ventes) | premier bouton d'achat, onglet « Vendre à l'Empire » |
| `boutique.acheter`, `boutique.categorie` | `ShopScreen` | premier bouton d'achat, catégorie ou « Revendre » |
| `arbre.onglets`, `arbre.points` | arbre de Puffish Skills (touche K) | rangée d'onglets, points et barre d'XP (calculés par `SkillsTreeProbe`) |

### Les cibles UiShot `tuto*`

Elles prouvent, à chaque taille, que la cible éclairée tombe sur le bon bouton et que la bulle tient à l'écran. Mode d'emploi d'UiShot : `outils-de-test.md` section 3.

```properties
world=SandboxV2
screen=tuto,hub:overview
commands=playtest hutte {colony} mine 1
sizes=1553x1011@4,1553x1011@2,854x480@2,1553x1011@1
```

`screen=tuto` les prend toutes ; `tuto:<guide>` un guide ; `tuto:<guide>:<sous-étape>` une seule. Les fichiers s'appellent `tuto-<guide>-<sous-étape>_<taille>.png`.

| Guide | Sous-étapes | État forcé | Clic après la capture |
|---|---|---|---|
| `catalogue` | `categorie`, `carte`, `placer` | étape du parcours d'un bâtiment que la colonie n'a pas encore (sinon le chantier est trouvé et le guide se tait) | oui |
| `construction` | `poser` (bulle seule), `valider` | idem, après « Placer » ; le fantôme se pose par un clic au milieu de la vue | non pour Valider (envoie la pose au serveur) |
| `culture` | `choix` | étape 11, la Ferme | non (envoie le choix au serveur) |
| `hub` | `fondation` (hub pendant le chantier de l'hôtel de ville), `batiments`, `intendance` | étape 1 avec hôtel de ville, puis étape 2 | oui |
| `page` | `tutoriel` | étape 6 : la page Tutoriel du hub, aucun guide attendu | — |
| `depot` | `recolter`, `lecture` (2ᵉ joueur : objectif déjà atteint) | étape 5 | oui (clic, ou survol pour la lecture) |
| `mine` | `jouer`, `encaisser` | étape 8 | `jouer` oui (sauf réglage de visée, qui capturerait la souris), `encaisser` non |
| `premiere-catalogue` | `categorie`, `carte`, `prix`, `placer`, `construction` | parcours fini, tuto du catalogue pas vu | oui |
| `premiere-hub` | `batiments`, `intendance`, `outil` | idem pour le hub | oui ; l'outil peut être hors de la colonne (« Fais défiler ») |
| `hdv` | `acheter`, `vendre`, `liste` | idem pour l'Hôtel des ventes | oui |
| `boutique` | `acheter`, `categorie` | idem pour les boutiques | oui |
| `arbre` | `onglets`, `classes`, `points` | idem pour l'arbre de compétences ; ouvert comme sa touche le fait | oui (le clic des onglets vise l'onglet qui n'est pas ouvert : Puffish garde le dernier d'une ouverture à l'autre) |
| `carte-hud` | `etape` | comme `catalogue`, sans écran : la carte du HUD | — |
| `fin` | `bulle` | tout fait sauf la fin : la bulle de fin | — |

Et trois cibles à part, aussi dans `screen=tuto` :
- `tuto-premiere-2e` : le catalogue ouvert, refermé (le tuto est alors marqué vu), puis rouvert. Aucun guide ne doit s'afficher (`spots: 0`).
- `tuto-fleche-dessus` : étape 5, sans écran, vue à la première personne, le joueur tourné vers le Dépôt : la flèche 3D est dans le champ.
- `tuto-fleche-bord` : même étape, le joueur dos au Dépôt : la cible est hors champ, la flèche de bord et la distance s'affichent.

Pour atteindre sa sous-étape, une cible clique la cible éclairée de chaque sous-étape d'avant (ou la survole pour une lecture), comme un joueur ; une cible sortie de sa zone (« Fais défiler ») est d'abord ramenée à la molette. Sous chaque capture, `done.txt` écrit :
- `tuto <guide> #<n> « texte »` : la sous-étape montrée ;
- `spot <ancre> x y l h` : la cible éclairée, en unités GUI ; `! nospot <ancre>` si le guide en voulait une que l'écran n'a pas marquée ; `spot-offscreen <ancre>` si elle est hors de sa zone de défilement (`!` sauf pour l'outil Tutoriel du hub, où « Fais défiler » est la bonne réponse) ;
- `bubble x y l h`, ou `! bubble-cut` (la bulle sort de l'écran) ou `! bubble-over-spot` (elle couvre la cible) ;
- `spotclick <ancre> ok (…)` : clic simulé au centre de la cible, puis le guide est passé à la suite, avec l'état réel lu (catégorie, sélection, page du hub, mode construction, onglet) ; `! spotclick <ancre> raté` sinon ; `spotclick <ancre> non cliqué : <raison>` pour un bouton qui parle au serveur ;
- `! sous-étape « … » non atteinte` si les clics d'avant n'y ont pas mené ;
- pour les flèches : `flèche vers x, y, z à n blocs, a° de la visée : dans le champ` ou `hors champ, flèche de bord` ; `! caméra détachée du joueur` si la vue n'est pas celle du joueur (caméra aérienne restée levée, vue à la troisième personne).

Une cible `tuto*` ne change rien au monde de test : l'état est forcé côté client seulement, les synchronisations du serveur sont mises de côté pendant la capture, et les visites et « vu » que les guides envoient sont retenus. Seuls « Récolter » et « Ramasser » envoient leur début de partie, comme en jeu. Tout est remis à la fin du lancement.

**Le tuto est suspendu** dans UiShot (hors cibles `tuto*`), RouteShot, ShaderBench et PlayDriver (`tuto on` le remontre dans un client piloté) : sinon la carte, les flèches et les tutos de première ouverture recouvriraient leurs captures et leurs mesures. Une capture ordinaire où quelque chose du tuto s'afficherait quand même écrit `! tuto visible hors d'une cible tuto`.

### Pièges connus

- L'état d'un écran détecté par une ancre (`Anchors.present(Anchors.DEPOT_HARVEST)` = fenêtre du Dépôt ouverte) ne vaut qu'après le rendu de l'écran : c'est pour ça que les guides sont lus à `Render.Post`.
- Sans `CityZone` définie sur le monde (`/interregne musique cite definir`), la bulle de fin ne donne aucune direction.
- Le texte de l'XP de l'arbre et la phrase de la cité seront à revoir (RPG pas sur `main`, texte d'ambiance réservé).

## Serveur

Code : `mod/src/main/java/fr/kodistan/interregne/tutorial/`. Étapes, récompenses, accélération, données, scénario de preuve et monde de test.

### Les 15 étapes du parcours

L'ordre est fixe. Chaque étape a un **objectif de colonie** (atteint une fois pour toute la colonie), une **visite** (faite par chaque joueur), ou les deux. Pour un joueur, une étape est faite quand l'objectif de la colonie est atteint et que sa propre visite est faite. Son étape en cours est la première qui n'est pas faite.

| n° | Id | Objectif de colonie | Visite par joueur |
|---|---|---|---|
| 1 | `hotel_de_ville` | `townhall` niveau 1 | — |
| 2 | `hub` | — | parcours du hub. Acceptée dès que l'hôtel de ville est posé, même pendant son chantier |
| 3 | `entrepot` | `warehouse` niveau 1 | — |
| 4 | `depot` | `depot_regional` niveau 1 | — |
| 5 | `recolte` | premier encaissement du Dépôt, avec la Récolte (« Récolter ») ou sans (« Encaisser ») | ouvrir la fenêtre du Dépôt |
| 6 | `banque` | `banque_regionale` niveau 1 | — |
| 7 | `mine` | `mine_couronnes` niveau 1 | — |
| 8 | `filons` | premier ramassage de la Mine avec les Filons | ouvrir la fenêtre de la Mine |
| 9 | `residence` | `residence` niveau 1 | — |
| 10 | `restaurant` | `cook` niveau 1 | — |
| 11 | `ferme` | `farmer` niveau 1 | — |
| 12 | `bucheron` | `lumberjack` niveau 1 | — |
| 13 | `poulailler` | `chickenherder` niveau 1 | — |
| 14 | `hotel_de_ville_2` | `townhall` niveau 2 | — |
| 15 | `fin` | — | message de fin lu (10 s, ou un écran ouvert) |

- L'ordre guide le joueur, mais ne bloque rien. Un bâtiment construit en avance coche son objectif tout de suite (récompense comprise), et le guidage saute l'étape quand il y arrive.
- Seule une construction ou une amélioration (`BUILD`, `UPGRADE`) compte. Une réparation ou une démolition du même bâtiment ne compte pas. Le niveau lu est celui du bâtiment, pas celui de l'ordre.
- Pour les étapes 5 et 8, celui qui encaisse ou ramasse fait aussi la visite. Un 2ᵉ joueur, pour qui l'objectif est déjà atteint, n'a qu'à ouvrir la fenêtre pour voir la visite guidée du bouton.
- Une visite n'est acceptée que pour l'étape en cours du joueur, sauf celle du hub pendant la fondation. Un paquet forgé ne peut donc pas sauter d'étapes.
- La fin appelle `TutorialHooks.AFTER_PARCOURS` : c'est l'accroche du chantier n°2 (défense, puis attaque). La liste est vide pour l'instant.

### Par colonie, par joueur

- **Colonie de référence d'un joueur** : celle dont il est propriétaire. Sinon, la première dont il est membre, par numéro (`Tutorial.referenceColony`). Sans colonie, il est à l'étape 1. Le texte l'invite alors à fonder ou à se faire ajouter dans une colonie amie.
- MineColonies ne prévient pas quand un joueur est ajouté dans les permissions d'une colonie. Le serveur recalcule donc la colonie de référence de chaque joueur connecté **toutes les 100 ticks** (5 s). Il la recalcule aussi à la connexion et au changement de dimension.
- Un 2ᵉ joueur de la même colonie ne refait pas les constructions. Il ne refait que les visites, et une visite ne paie jamais une 2ᵉ fois.

### Récompenses

Une récompense est versée une fois par colonie et par étape, au moment où l'étape est faite pour la première fois **pendant le tuto**. Les Couronnes vont au **trésor régional de la colonie**, pas dans la bourse d'un joueur. Pas d'Influence ni d'objet rare : c'est une décision réservée à Duncan. Les montants sont dans `TutorialRewards`.

| Étapes | Récompense |
|---|---|
| 1 Hôtel de ville, 2 Hub | 5 Couronnes chacune |
| 3 Entrepôt | 10 Couronnes |
| 4 Dépôt | 10 Couronnes + 3 caisses du type de la région, dans la réserve du Dépôt (sans elles, la première Récolte trouverait la réserve vide) |
| 5 Récolte, 6 Banque | 10 Couronnes chacune |
| 7 Mine | 10 Couronnes + 40 Couronnes de stock dans la Mine (sans elles, le premier ramassage des Filons porterait sur 1 ou 2 Couronnes) |
| 8 Filons | 10 Couronnes |
| 9 à 12 Habitation, Restaurant, Ferme, Bûcheron | 5 Couronnes chacune |
| 13 Poulailler | 5 Couronnes + 1 caisse de bois + 1 caisse de pierre à l'entrepôt (ce que demande l'hôtel de ville niveau 2) |
| 14 Hôtel de ville niveau 2 | 25 Couronnes |
| 15 Fin | 10 Couronnes |

Total au trésor : **130 Couronnes**, soit 26 % de la dotation de fondation (500). Un test JUnit plafonne ce total à 30 %. Le parcours coûte 88 Couronnes de chantiers.

**Caisses refusées.** Si l'entrepôt manque, si son bloc n'est pas chargé ou si ses rayons sont pleins, les caisses ne se perdent pas. Elles attendent dans une file de la colonie (`caissesEnAttente`). La file est retentée à chaque événement du tuto, à chaque connexion d'un membre, et toutes les 100 ticks pour les colonies de joueurs connectés. Les 3 caisses du Dépôt attendent aussi que la colonie ait sa région, attribuée peu après la fondation.

### Accélération des premières constructions

Facteur **×4** (`TutorialSpeed.FACTOR`). La durée est divisée par 4, arrondie au-dessus, avec un minimum de 5 s : 30 s deviennent 8 s, et 52 s deviennent 13 s. Les 11 chantiers du parcours passent de 352 s à 93 s d'attente. Le chantier reste visible 8 s, assez pour comprendre qu'on construit.

- Seul un ordre `BUILD` ou `UPGRADE` qui correspond à un objectif **pas encore atteint** est accéléré : le premier Entrepôt niveau 1, pas un 2ᵉ, ni un Entrepôt niveau 2. Une fois le parcours de la colonie fini, plus rien n'est accéléré.
- L'accélération appartient à la colonie. Un joueur qui passe le tuto ne ralentit donc pas les autres membres.
- Toutes les durées affichées (catalogue, fenêtre de hutte, hub, prix de MineColonies) passent par la même fonction `TutorialSpeed.apply`.

### Données

`TutorialData` (`SavedData` nommé `interregne_tutorial`, dans l'overworld) :
- par colonie (clé `RegionalTreasury.keyOf`, soit dimension et numéro) : repère de création, objectifs atteints, étapes récompensées, caisses en attente, `horsTuto`, parcours fini ;
- par joueur (UUID) : visites, tutos de première ouverture vus, tuto passé, fin lue.

**Repère de création de colonie.** MineColonies redonne le numéro d'une colonie supprimée. Le numéro ne suffit donc pas à reconnaître une colonie. Le repère est le **centre de la colonie** (`IColony.getCenter()`, posé à la fondation et jamais déplacé), écrit `x,y,z`. Si une entrée porte un autre repère, elle est remise à zéro. Une colonie neuve (`ColonyCreatedModEvent`) remet aussi son entrée à zéro, et une colonie supprimée (`ColonyDeletedModEvent`) efface la sienne. Au premier passage sur une colonie inconnue, ses bâtiments existants sont relus : les objectifs qu'ils remplissent sont cochés, **sans récompense**.

### Commandes et réglages

- `/tuto passer`, `/tuto reprendre`, `/tuto rejouer` : les mêmes actions que la page « Tutoriel » du hub. « Rejouer » efface les visites et les tutos vus du joueur. Il ne démolit rien, et ne verse aucune récompense une 2ᵉ fois.
- Config serveur `tutorial.enabled` (`interregne-server.toml`, défaut `true`). Coupée : plus de guide, de récompense ni d'accélération.
- Les colonies des outils de test sont **hors tuto** (`Tutorial.exempt`) : `PlaytestBot`, `FarmGalleryScenario`, et toutes les colonies du monde au début de chaque scénario de `ScenarioRunner`, sauf `tutoriel`. Leurs durées de chantier et leurs trésors restent donc comparables d'une version à l'autre.

### Preuve serveur : le scénario `tutoriel`

Le serveur de GameTests n'a aucune colonie MineColonies. Les GameTests (`dev/gametest/TutorielTests`) valident donc chaque étape au point d'entrée réel de son événement. Le scénario `tutoriel` (`dev/TutorielScenario`) prouve, lui, la chaîne entière sur une **vraie colonie**, sans client :

```
cd mod && bash tools/tuto_world.sh --scenario      (via heavy.sh pour un agent)
```

Il fait tourner `runServer` sur un monde plat neuf (`run/server/Tuto_scenario`, refait à chaque fois), puis :
1. un faux joueur en survie fonde une colonie au point d'apparition. Le trésor de fondation est versé, comme le fait la vraie fondation ;
2. chaque construction passe par le vrai `InstantBuilder`, payée par ce joueur : hutte posée, demande de niveau comme le bouton Construire. La ferme passe par la fenêtre de choix de culture. Le chantier est mesuré en ticks, de son premier à son dernier tick, et comparé à la durée accélérée attendue ;
3. la Récolte (étape 5) passe par le vrai `DepotCollect.onAction`. Le scénario lance la partie, attend `GAME_MIN_MS` + 500 ms **en temps réel** (le serveur juge la partie à l'horloge), puis encaisse avec bonus. Pendant la partie, le jeu tourne à vitesse normale, comme pour un joueur : accéléré, il ferait environ 200 000 ticks et le Dépôt se remplirait pendant ce temps. L'entrepôt réel est relu ;
4. un 2ᵉ faux joueur, sans colonie (étape 1), est ajouté dans les permissions. Sa colonie de référence doit changer en 100 ticks au plus. Il est alors à l'étape 2 (constructions déjà faites), fait la visite du hub sans 2ᵉ récompense, puis encaisse le Dépôt **sans jeu** (« Encaisser ») quand la réserve a refait une caisse ;
5. les Filons (étape 8) passent par le vrai `MineCollect.onAction`, avec le stock de 40 donné à l'étape 7 et la même attente en temps réel ;
6. après le Poulailler, l'entrepôt est relu (+1 bois, +1 pierre), puis l'hôtel de ville niveau 2 consomme ces caisses ;
7. la fin valide l'étape 15, finit le parcours de la colonie et appelle l'accroche du chantier n°2.

Résultat dans `run/server/scenario/done.txt` : une ligne PASS ou FAIL par étape (`PASS étape N id : …`), une pour le 2ᵉ joueur, une pour son Encaisser, une pour la récompense du Dépôt, puis le total. Le script échoue s'il manque une ligne PASS pour l'une des 15 étapes ou pour le 2ᵉ joueur.

Deux limites, assumées :
- les faux joueurs ne sont pas dans la liste des joueurs connectés. Le passage des 100 ticks ne les voit donc pas. Le scénario appelle lui-même `Tutorial.flushCrates` pour les caisses du Dépôt (ce que ce passage fait pour un membre connecté), et vérifie la colonie de référence par `Tutorial.referenceColony`, la même fonction que ce passage ;
- autour de l'hôtel de ville, le scénario force le chargement des chunks et les donne à la colonie (rayon 96 blocs), pour que les chantiers tournent sans joueur à côté.

### Le monde de test `Tuto_premiere_connexion`

```
cd mod && bash tools/tuto_world.sh      (client Minecraft fermé ; via heavy.sh pour un agent)
```

Le script fabrique un monde plat neuf (herbe en Y -40, plaine, sans structures), **en survie et paisible**. Le scénario `tuto-monde` cherche, près du point d'apparition, un terrain de 64 × 64 libre et plat, puis y fixe le point d'apparition, au centre, avec un rayon de 0. Un monde neuf reçoit son premier Marché impérial juste à l'est du point d'apparition d'origine (`ImperialMarketSeed`) : le terrain libre est donc en général décalé de 48 blocs vers l'ouest, et le Marché reste à côté. Le monde est copié dans `run/client/saves/Tuto_premiere_connexion`, **sans `playerdata/`** (ni `stats/`, ni `advancements/`), et les commandes y sont activées. Le script relit ensuite `level.dat` : survie, commandes, paisible, aucun joueur enregistré, pas de `playerdata/`. Il échoue sinon.

Le joueur `Dev` y arrive donc neuf. Il reçoit la baguette de construction par le kit de départ, et le tuto démarre d'office à l'étape 1. Le parcours complet se fait en 15 min environ.

#### Où est ce monde aujourd'hui, et ce qu'il faut faire avant d'effacer le worktree

Ce monde n'est **pas publié** (`publishSave`) : la fiche du chantier l'a voulu ainsi (« déposé dans les saves, sans `publishSave` »). Publier, c'est créer une release GitHub et modifier `mod/env/saves.json` : cette décision revient à Duncan. Conséquences, à connaître :

- **Il n'existe qu'à un seul endroit** : `run/client/saves/Tuto_premiere_connexion` du worktree du chantier (`.claude/worktrees/tutoriel-810506/mod/`), environ 4 Mo. Il n'est ni dans les saves du checkout principal ni dans `mod/env/saves.json`. Les agents du chantier n'ont pas le droit d'écrire dans le checkout principal, ils ne l'y ont donc pas copié.
- **`syncEnv` ne le reconstruit pas.** Un clone neuf ne l'a pas, et l'effacement du worktree en fin de chantier le supprime.
- **`checkEnv` le signale** par un AVERTISSEMENT (« 1 monde(s) local(aux) non partagé(s) : Tuto_premiere_connexion »). Ce n'est pas un PROBLÈME, et l'avertissement est attendu tant que le monde n'est pas publié.

Pour que Duncan ait le monde prêt à ouvrir, **avant d'effacer le worktree**, il faut faire l'une de ces deux choses :

1. **Le garder sur sa machine** : copier le dossier `run/client/saves/Tuto_premiere_connexion` du worktree dans `mod/run/client/saves/` du checkout principal (client Minecraft fermé). C'est une simple copie, sans commande de jeu. Le monde reste neuf : aucun `playerdata/`, donc `Dev` y arrive comme un nouveau joueur.
2. **Le partager avec tout le monde** (Luca compris), si Duncan le décide : depuis le checkout principal, après la copie du point 1, `./gradlew publishSave -Psave="Tuto_premiere_connexion"`, puis commit de `mod/env/saves.json`. `syncEnv` l'installe alors partout, et l'avertissement de `checkEnv` disparaît.

Attention : le monde n'est neuf qu'une fois. Dès que quelqu'un s'y connecte, il contient `playerdata/` et une colonie. Pour rejouer le parcours depuis zéro, relancer `bash tools/tuto_world.sh` (il range l'ancien monde dans `run/client/saves-old/`), ou, si le monde est publié, `./gradlew syncEnv -PresetSave=Tuto_premiere_connexion` (il range l'ancien dans `run/client/saves-old/` et réinstalle le monde publié). Avant une publication, vérifier qu'il n'a pas de `playerdata/`.

Sans copie ni publication, la seule façon de le retrouver est `bash tools/tuto_world.sh` (client fermé ; il lance un serveur de test).
