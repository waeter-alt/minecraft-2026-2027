# Outils de test du mod Interrègne

Ce guide explique comment vérifier un changement **sans jouer à la main** : tests de logique, captures d'écrans automatiques, scénarios de colonie accélérés. Il est écrit pour les contributeurs comme pour leurs agents (Claude Code ou autre).

Règle d'or : on ne dit pas « c'est fait » sur un changement de gameplay ou d'interface sans être passé par l'outil qui correspond (tableau ci-dessous). Ces outils ont trouvé des bugs que personne n'aurait vus avant de jouer : une quinzaine de textes qui débordaient ou se chevauchaient dans les écrans, des villageois affamés à côté de 517 plats cuisinés, un bouton « Tout régler » qui faisait payer le prix complet pour une seule livraison.

| Je change… | Outil | Durée |
|---|---|---|
| de la logique pure (prix, porte-monnaie, malus) | JUnit | ~20 s |
| de la logique serveur sans colonie (paiements, paquets) | GameTests | ~1 min |
| un écran, un HUD, un menu | UiShot | 1–3 min |
| un comportement de colonie (production, faim, guerre…) | Scénario | ~36 s par jour de jeu |
| un parcours joué par une personne (tuto, enchaînement d'écrans) | Jouer en direct (4 ter) | quelques s par geste |

Toutes les commandes se lancent depuis `mod/`, en **Git Bash** (pas PowerShell).

---

## 0. Avant tout test

**Ferme le client Minecraft avant de builder.** Windows verrouille les fichiers tant que le jeu tourne, et Gradle échoue.

```bash
./gradlew build --console=plain -q
```

**Les mondes de test ne sont pas dans git** (`mod/run/` est ignoré) mais ils s'installent tout seuls : `./gradlew syncEnv` (ou simplement `runClient`) télécharge `SandboxV2` (le monde de test par défaut : superflat, colonie montée par Duncan), `ColoniesV2`, `Routes_A`, `Arene Hub` et `rpgtest` dans `mod/run/client/saves/`. Pour en partager un nouveau : `./gradlew publishSave -Psave="Nom"` (voir « Environnement partagé » dans `CLAUDE.md`).

**Signale qu'un test tourne.** Pendant qu'un build, un serveur ou un client de test tourne, crée le fichier `.claude/testing.flag` à la racine du repo, et supprime-le dès que c'est fini (règle du `CLAUDE.md`). Si ton agent affiche une barre de statut, il peut s'en servir pour indiquer « tests en cours ».

**Client de test en arrière-plan.** Un client lancé avec `INTERREGNE_ARRIERE_PLAN=1` (`INTERREGNE_ARRIERE_PLAN=1 ./gradlew runClient`) s'ouvre caché et ne prend jamais le premier plan ni la souris : il ne capture jamais le curseur, ne se met pas en pause, il est limité à 30 images/s, et il est **muet** : aucun son ni musique (`OptionsArrierePlanMixin` fait lire un volume nul au moteur son, sans toucher aux volumes enregistrés dans `options.txt`, que le prochain client visible retrouve tels quels ; le log du client le confirme par une ligne « Client caché : son coupé » avec le gain OpenAL à 0). Les captures (UiShot, RouteShot, PlayDriver) lisent l'image en mémoire, elles marchent pareil. Elles changent la taille de la fenêtre sans jamais la montrer (`ArrierePlan.redimensionner` : jamais de `glfwRestoreWindow` sur une fenêtre cachée, qui sous Windows la rendait visible et pouvait voler le focus) ; tout nouvel outil de capture qui redimensionne passe par là. La tâche Gradle coupe pour l'occasion l'écran de chargement de NeoForge (`earlyWindowControl` dans `run/client/config/fml.toml`), car il s'ouvre au premier plan avant que le mod ne soit chargé, et le remet au lancement normal suivant. Tout client lancé automatiquement par un agent pendant qu'on utilise le PC doit passer par ce mode : un client de test a déjà pris la souris de Duncan en pleine partie d'un autre jeu en plein écran.

**Lire les logs de Minecraft** : grep les prend pour du binaire, utilise toujours `grep -a`. Lis le log une seule fois à la fin, ne le suis pas en continu.

---

## 1. JUnit : la logique pure

```bash
./gradlew test
```

- Le jeu est chargé (`unitTest` de ModDevGradle), donc on peut utiliser les classes Minecraft et la config du mod. Les valeurs par défaut de la config sont chargées par `Defaults.load()`.
- Tests existants (`mod/src/test/`) :
  - `WalletTest` : aucune pièce n'est jamais créée ni perdue ;
  - `PricesTest` : le marché ne peut pas être exploité, une amélioration coûte toujours plus cher que la précédente, frais, Influence ;
  - `MalusTest` : les malus des villageois malades ou affamés ;
  - `BuildingUnlocksTest` : la table de déblocage par niveau d'hôtel de ville (50 bâtiments, catégories, cohérence avec `TownHallCap`, aucun bâtiment décrit sans niveau).
  - `TerrainTest` et `WallObstaclesTest` (murailles) : ce que la muraille casse ou prend pour du sol, bloc par bloc, puis la muraille posée sur un terrain lu par le vrai `Terrain.probe` (citrouilles, algues, flaque, butée). Un bloc de décor naturel qui bloque la muraille se corrige en l'ajoutant à `Terrain.clearable` (ou à `Terrain.natural` si c'est du sol) **et** à la liste correspondante de `TerrainTest`. `FakeLevel` fournit un monde factice de vrais états de blocs, avec les tags vanilla chargés.
- Résultats : `build/test-results/test/*.xml`.

## 2. GameTests : la logique serveur

```bash
./gradlew runGameTestServer > run/gametest.log 2>&1
grep -a -E "required tests passed|tests failed|failed at" run/gametest.log
```

- **Plusieurs passages d'affilée** (contrôle final d'un chantier, test qu'on soupçonne instable) : `bash tools/gametest_repete.sh 3`. Chaque passage a son journal (`run/gametest-repete/passage-<n>.log`), et `run/gametest-repete/bilan.txt` donne le commit testé, si l'arbre avait des changements non commités, `verts : n/N` et le nombre d'échecs par test. Le script ne sort en 0 que si tous les passages sont verts sur un arbre propre.
- Le serveur de GameTests tourne dans `run/gametest/` et **repart d'un monde neuf à chaque lancement** : `runGameTestServer` efface `run/gametest/world` avant de démarrer (des tests qui réutilisent les mêmes numéros de colonie, comme `ImperialTradeTests`, échouaient au second lancement sur un monde gardé). Il ne touche jamais `run/server` ni `run/client/saves`.
- Tests dans `dev/gametest/EconomyTests`, structure vide `data/interregne/structure/empty.nbt`.
- Il n'y a **aucune colonie** sur ce serveur : pour tout ce qui en demande une, utilise un scénario (section 4), ou une colonie de remplacement (un `Proxy` d'`IColony` qui ne connaît que son numéro, sa dimension, son nom et son centre, voir `ImperialTradeTests`).
- Une vraie route se trace et se construit en GameTest : `RouteButtonTests` (« Tracer la route » entre deux alliés, et route impériale vers le Marché posé sur un monde neuf). Le monde de test est un vide où chaque test est enfermé dans des barrières : le test pose son propre sol de pierre et retire ses barrières, sinon l'étude ne trouve aucun tracé. Chacun a son `batch` pour tourner seul.
- Champ des fermes : `FarmFieldTests`, `batch = "farmField"` (les 25 fermes servies portent leur champ et restent alignées sur la hutte, culture plantée mûre qui suit blé, riz puis maïs sur une pose tournée, résistance au piétinement et à la casse hors créatif, refus des plans à épouvantail même hors colonie).
- Joueur de test : `FakePlayerFactory`, **pas** `makeMockServerPlayerInLevel` (nos paquets de synchronisation à la connexion le font planter).

## 3. UiShot : les écrans photographiés automatiquement

Le client ouvre le monde, affiche chaque écran demandé avec des données factices, le photographie à plusieurs tailles et échelles d'interface, puis écrit un rapport. Personne au clavier.

**Étapes**

1. Build (client fermé).
2. Supprime `run/client/uishot/done.txt` s'il existe (un vieux rapport ferait croire que c'est fini).
3. Écris `run/client/uishot/request.properties` :

   ```properties
   world=SandboxV2
   screen=hub:all,building:farmer
   # optionnel :
   only=farmer-overview
   sizes=1553x1011@4,1553x1011@2
   hover=120,80
   # commandes serveur jouées une fois la colonie chargée, avant les captures ({colony} = id de la colonie) :
   commands=garnison poser {colony} academie 3;garnison poser {colony} tir 2
   ```

   `quit=` ferme le client une fois `done.txt` écrit. Par défaut : oui pour un client caché (lancé par `heavy.sh`), sauf avec `screen=none` qui ouvre un monde pour la suite (PlayDriver) ; non pour un client visible, qu'on garde ouvert pour enchaîner les demandes. `quit=true` ou `quit=false` force le choix.

   `commands=` sert à préparer l'état voulu sans toucher à la save (ex. `/garnison poser` pose une académie, un champ de tir, une caserne ou une tour de garde finie au niveau demandé, pour les cibles `block:garnison*`).

   Valeurs possibles pour `screen=` (liste séparée par des virgules) :
   - `hub:<page|all>`
   - `hubtool:<clipboard|permissions|alliances|appearance|mercenary|stats|all>`
   - `building:<type|all>` : vue d'ensemble + chaque page de la colonne de gauche, nommées `<type>-<page>` (ex. `farmer-overview` pour la vue d'ensemble)
   - `citizen:<n>`, `hud`
   - `catalogue` : le catalogue de construction tel que la colonie l'a ; `catalogue:<niveau>[:<catégorie>]` fait croire à un hôtel de ville de ce niveau (cadenas, bannières, page Murailles), catégories `fundamentals`, `food`, `wood_stone`, `mines`, `services`, `army`, `walls`, `knowledge`, `grounds`, `decoration` ; `catalogue:locks` = niveaux 1, 2 et 5 ; `catalogue:plafond` = la carte de la Mine à couronnes sous son plafond (niveau 3, 1 mine), au plafond (niveau 2, 1 mine) et au maximum (niveau 5, 3 mines), sans poser de mine
   - `banner:<bois|pierre|ble|brique|minerai|all>` : le panneau de la colonie (celui qui descend en haut de l'écran à l'entrée d'une colonie), posé en position de repos avec le nom « Brumeval »
   - `block:<bank|regionalbank|comptoir|market|throne|all>` ; fenêtre du choix de culture d'une ferme : `block:crops-ferme` ; Mine à couronnes : `block:mine`, `mine-pleine`, `mine-ralentie`, `mine-sans-banque`, `mine-sans-mineur`, le mini-jeu Les filons figé `mine-filons` (curseur), `mine-filons-viseur` (viseur Valorant), `mine-filons-record`, `mine-filons-resultat`, et l'onglet `mine-reglages` (sensibilité, DPI, record) (il faut une mine dans la colonie : `/playtest hutte <colonie> mine <niveau>`). Une ferme avec son champ se pose par le même chemin qu'un joueur (choix de culture puis chantier, niveau après niveau) avec `/playtest hutte <colonie> ferme ["pack"] ["variante"] [niveau] [culture]` (par défaut Medieval Oak, `farmer`, niveau 1) : c'est ce qui a servi aux captures en jeu de `screenshots/fermes/jeu/`. La capture de souris et la visée réelle ne se testent qu'à la main, avec une vraie souris
   - Dépôt régional (il faut un Dépôt dans la colonie : `/playtest hutte <colonie> depot <niveau>`), données fausses jamais remplacées par le serveur, niveau 2 (réserve 60) : `block:comptoir` (réserve à moitié), `comptoir-pleine` (« production arrêtée »), `comptoir-nowarehouse` (boutons grisés « Pas d'entrepôt »), `comptoir-horsportee` (« Entrepôt hors de portée »), `comptoir-entrepot-plein`, `comptoir-assaut`, `comptoir-butin` (34 caisses pillées hors plafond), `comptoir-caisses` (onglet Caisses). Le mini-jeu La récolte figé : `depot-recolte-debut` (compte à rebours), `depot-recolte-milieu` (22 prises, bannière « Beau tas ! »), `depot-recolte-max` (45 prises : rayons dorés, jauge arc-en-ciel), `depot-recolte-recul` (tas forcé à 120 pour voir le recul de caméra), `depot-recolte-fin` (résultat : entrepôt trop petit, report) ; skins de caisse sur l'état « milieu » : `depot-recolte-ble`, `depot-recolte-brique`, `depot-recolte-pierre`, `depot-recolte-minerai` (une seule échelle suffit). La caisse qui suit la souris, le rythme et les sons ne se testent qu'à la main
   - `tuto` : le tutoriel sur chaque écran guidé (`tuto:<guide>[:<sous-étape>]` pour en prendre une partie), plus `tuto-premiere-2e` (2ᵉ ouverture du catalogue : aucun guide), `tuto-fleche-dessus` et `tuto-fleche-bord` (flèches dans le monde). Il faut une Mine : `commands=playtest hutte {colony} mine 1`. Chaque cible force son état du tuto, clique comme un joueur jusqu'à sa sous-étape, puis écrit sous la capture `spot`, `! nospot`, `spot-offscreen`, `! bubble-cut` et `spotclick … ok` ou `! spotclick … raté` (clic simulé au centre de la cible, effet constaté). Liste des cibles et lecture du rapport : `tutoriel.md`, « Les cibles UiShot `tuto*` ». Taille à ajouter pour ces cibles : `1553x1011@1` (la plus petite échelle). **Hors de ces cibles, le tuto est suspendu** dans UiShot (comme dans RouteShot, ShaderBench et PlayDriver) : une capture ordinaire qui en montrerait quelque chose écrit `! tuto visible hors d'une cible tuto`
   - `tuto-rejeu[:<n>]` : **le parcours du tuto joué pour de vrai**, comme un joueur neuf, jusqu'à l'étape `n` (les 21 par défaut), sur une copie neuve de `Tuto_premiere_connexion` (`world=` du nom de la copie, jamais le monde de référence : il ne serait plus neuf). Rien n'est forcé : l'état vient du serveur, les clics passent par `SimulatedMouse` (le tuto les juge comme ceux d'une vraie souris), la baguette et les blocs de hutte s'utilisent par un clic droit simulé ; le seul raccourci est `/tp`. Chaque bulle est capturée aux échelles 2, 3 et 4 dans `run/client/uishot/<dossier>/` (`dossier=`, défaut `tuto-rejeu`), puis `python -I -X utf8 tools/planche.py run/client/uishot/<dossier>` en fait une planche par étape. Mode d'emploi et lecture du rapport : `tutoriel.md`, « Rejeu complet du parcours »
   - `menu` : écran titre (`title`) et, si on est dans un monde, menu pause (`pause`) ; c'est ainsi qu'on vérifie un layout FancyMenu (voir `fancymenu.md`)
   - `list` : liste juste les types de bâtiments ; `none` : ouvre seulement le monde

   Tailles par défaut : `1553x1011@4,1553x1011@2,854x480@2`. **Vérifie toujours `1553x1011@4`** : c'est la configuration de jeu de Duncan, la plus serrée.

4. Lance le client : `./gradlew runClient --console=plain > run/client-session.log 2>&1`
5. Attends `run/client/uishot/done.txt`. Un client caché se ferme seul juste après : pas besoin de le tuer.

**Lire le résultat**

- La première ligne de `done.txt` est `Layout problems: N`. Sous chaque capture, les lignes qui commencent par `!` (`cut`, `cropped`, `offscreen`, `overlap`, `on item`) signalent un texte tronqué, rogné, hors écran ou qui chevauche autre chose. **Lis ces lignes d'abord** : c'est plus rapide que regarder les images, et ça attrape chaque texte coupé.
- Les images sont dans `run/client/uishot/out/` : regarde-les pour l'aspect général. Astuce : assemble-les en planches de 4 (un petit script Python + PIL) plutôt que de les ouvrir une par une.
- `BOScreen` dans le nom de classe = écran encore dans l'ancien style MineColonies.

**Pièges**

- `out/` est **vidé au début de chaque lancement** : copie ailleurs ce que tu veux garder avant de relancer.
- Un client déjà lancé consomme `request.properties` tout de suite : écris le fichier avant de lancer le client, ou une fois que c'est bien le client qui doit le lire qui tourne.
- Hover, clics et ressenti restent à tester à la main.
- **Conflits de touches entre mods** : à chaque lancement le client écrit dans le log `[Touches] Conflit sur X : a et b` pour chaque paire de touches qui se marchent dessus (`KeyConflictCheck`), puis un récapitulatif `[Touches] n touche(s) configurable(s), m conflit(s)`. `grep -a "\[Touches\]" run/client-session.log` après l'ajout d'un mod ou d'une touche. Les cibles `hud` et `hud-war` montrent la pile d'aides de touches du bord droit (Diplomatie, Arbre de compétences).

**Code** : `client/dev/UiShot` (déroulé), `UiScenarios` (cibles et données factices : **ajoute une cible pour chaque nouvel écran**), `DevOverrides` (valeurs factices), `LayoutProbe` + mixin `GuiGraphicsProbeMixin` (détection des débordements), `mixin/client/MouseHandlerMixin` (souris figée).

## 3 bis. ShaderBench : coût et rendu des réglages du shader

Mesure le temps GPU de chaque jeu de réglages de Solas sur quelques vues de la cité, avec une capture par vue. Mode d'emploi et derniers résultats : `mod/docs/shader-solas.md`. Pour essayer le profil automatique avec une autre carte graphique : `INTERREGNE_SHADER_GPU="<nom de la carte>" ./gradlew runClient`.

## 4. Scénarios : une colonie qui tourne en accéléré

Pour tout ce qui a besoin d'une vraie colonie. Le jeu tourne aussi vite que la machine le permet (~36 s par journée de jeu), prend des mesures à intervalles réguliers, et finit par des lignes PASS / FAIL.

1. **Copie le monde** (le scénario le modifie) :

   ```bash
   rm -rf run/client/saves/Scenario_sandbox
   cp -r run/client/saves/SandboxV2 run/client/saves/Scenario_sandbox
   rm -f run/client/saves/Scenario_sandbox/session.lock
   ```

2. Écris `run/client/scenario/request.properties` :

   ```properties
   scenario=restaurant
   ticks=24000
   every=2400
   ```

   (`24000` ticks = un jour Minecraft ; `every` = intervalle entre deux lignes de mesures.)

   Scénarios disponibles : `restaurant`, `restaurant-healthy`, `intendance`, `apiary`, `production`, `war`, `war-archers`, `wall-spawn`, `mur-route` (route posée, muraille tracée dessus puis construite, route tracée ensuite vers la colonie murée ; `ticks=24000`, `every=2000`, tourne aussi sur `runServer` sans joueur), `tourelles` (voir plus bas), `ferme-champ` (`FarmFieldScenario`, ~30000 ticks, tourne aussi sur `runServer` sans joueur : ferme Medieval Oak construite au blé par le vrai chemin `FarmChoice` puis `InstantBuilder`, améliorée au riz, amélioration refusée faute de couronnes sans effet sur la culture, réparation qui replante, ferme du jar à épouvantail d'un vieux monde améliorée sans erreur, démolition qui lève la protection). `fermes-galerie` (`FarmGalleryScenario`, lancé par `bash tools/fermes_galerie_world.sh`, client fermé) : refait de rien le monde `Fermes_galerie` (plat, créatif, commandes, midi fixe, sans monstres) avec toutes les fermes servies, une rangée par variante et les niveaux 1 à 5 d'ouest en est, chacune construite comme par un joueur niveau après niveau, une culture par rangée, un panneau devant chaque ferme ; refuse de copier le monde si une ferme manque, n'est pas au bon niveau, ou si son champ n'est pas entier, mûr et au ras du sol.

   `stop=true` (optionnel) : sur `runServer`, le serveur s'arrête tout seul une fois `done.txt` écrit.

   **Tourelles sur `runServer`, sans client** (tour de garde niveau 3 et caserne niveau 5 construites par un vrai chantier, sommeil sans joueur, `gardeRequise`, tirs sur des husks, plafonds de flèches, flèches enflammées, vrai assaut, attribution des morts à la garnison, tour en ruine) :

   ```bash
   rm -rf run/server/world
   cp -r run/client/saves/SandboxV2 run/server/world
   rm -f run/server/world/session.lock
   mkdir -p run/server/scenario
   echo eula=true > run/server/eula.txt
   printf 'scenario=tourelles\nticks=16000\nevery=2000\nstop=true\n' > run/server/scenario/request.properties
   ./gradlew runServer --console=plain -q
   cat run/server/scenario/done.txt
   ```

3. Pour que le client ouvre le monde tout seul, écris aussi `run/client/uishot/request.properties` :

   ```properties
   world=Scenario_sandbox
   screen=none
   ```

4. Lance `./gradlew runClient`, attends `run/client/scenario/done.txt` : mise en place, mesures dans le temps, puis PASS / FAIL.

**Ajouter un scénario** : une classe qui implémente `Scenario` dans `dev/`, puis une ligne dans la table `SCENARIOS` de `ScenarioRunner`. Une classe par chaîne de production ou par mécanique.

---

## 4 bis. Commerce : commandes d'admin sur un vrai monde

Pour tester contrats et caravanes sans client, sur un serveur de test (`./gradlew runServer` avec un monde à deux colonies reliées par une route, par exemple `ColoniesV2` copié dans `run/server/world`), via rcon ou la console. Les colonies sont données par numéro (`/mc colony list`).

```
/diplomatie allier 1 2          # alliance, requise pour commercer
/commerce relais 1 2            # pose un Relais niveau 2 dans la colonie 1 (idem colonie 2)
/commerce caisses 1 bois 40     # range 40 caisses de bois à l'entrepôt de la colonie 1
/commerce tresor 2 1000         # 1000 Couronnes au trésor régional de la colonie 2
/commerce offre 1 2 bois 10 5   # la colonie 1 propose 10 caisses de bois à 5 pièce à la colonie 2
/commerce offre 1 2 bois 10 5 3 # idem avec une escorte de palier 3 (0 à 5), payée au trésor régional du vendeur
/commerce accepter 2 1          # la colonie 2 accepte le contrat n° 1 : la caravane part
/commerce retirer 1 2           # la colonie 1 retire son offre n° 2 (l'escorte payée est rendue)
/commerce etat                  # stocks, trésors et contrats (progression sur la route)
/commerce chantier 1 [niveau]   # pose un Relais non construit et construit le niveau voulu (1 par défaut, hôtel de ville relevé si besoin)
/commerce empire marches        # les Marchés impériaux connus, du plus proche de toi au plus loin
/commerce empire 1 route        # la colonie 1 ouvre sa route impériale vers le Marché le plus proche (payée par son trésor)
/commerce empire 1 vendre bois 20   # une caravane de 20 caisses part vendre à l'Empire (route ouverte et Relais exigés)
```

Vente à l'Empire : les `ImperialTradeTests` (GameTests) couvrent la route payée par le trésor (et refusée sans fonds, remboursée si elle échoue), la caravane payée au prix du stock à l'arrivée et non au départ, son arrivée par le tick, son pillage, et la Lenteur selon le nombre de caisses (plafonnée). Le tracé et la construction d'une vraie route sont couverts par `RouteButtonTests` (section 2) ; en jeu : `/commerce relais 1 1`, `/commerce tresor 1 1000` (le Marché impérial est posé tout seul au premier démarrage du monde), puis `/commerce empire 1 route` ; la route se construit seule et une caravane peut ensuite partir. UiShot : `screen=block:relais-empire-ferme` (et `-pauvre`, `-ouvert`, `-chantier`, `-echec`, `-loin`, `-aucun`) et `screen=hud-caisses`.

Route entre alliés (onglet Diplomatie) : UiShot `screen=hub:diplomacy` avec `only=hub-diplomacy-road-todo,hub-diplomacy-road-todo-short,hub-diplomacy-road-done` (« Tracer la route » payable puis trop cher, étude, chantier ; route de niveau 3, « Réessayer » après un échec, allié trop loin). Prix : `allianceRoadCost` (200), la route posée à la signature de l'alliance reste gratuite.

Une caravane parcourt la route à `caravanBlocksPerSecond` (3 par défaut). Sans joueur à moins de `caravanShowDistance` blocs, elle n'avance que sur le papier ; l'animal n'apparaît que près d'un joueur (couvert par `CommerceTests`, lancés avec `runGameTestServer`). `/diplomatie rompre 1 2` pendant le trajet rend les caisses au vendeur et le prix à l'acheteur.

Le Relais commercial se construit depuis un pack de blueprints à nous, `Couronne Vacante`, ajouté à tous les styles du catalogue. Ses blueprints sont générés par `python -I -X utf8 mod/tools/gen_relais_blueprints.py` (`pip install nbtlib`), rendus en PNG isométriques (voxels, pas des captures en jeu) par `mod/tools/render_relais.py` vers `screenshots/relais/` ; `RelaisBlueprintTest` (JUnit) vérifie qu'ils se chargent et contiennent la hutte. Écran : `screen=block:relais` dans UiShot. Écran des routes (clic sur un Poste commercial dont la route est à améliorer) : `screen=block:route` (variantes `-pauvre`, `-travaux`, `-max`).

Caravane : une mule avec coffre et son conducteur (citoyen MineColonies générique) à un bloc d'elle, plus les soldats de l'escorte quand le contrat en a. `GameTests` : mule + conducteur, mort du conducteur, soldats qui suivent et ne reviennent pas une fois morts, entités orphelines retirées, et un duel palier 1 contre un joueur en fer (le palier 1 doit le laisser à moins de 8 PV ou le tuer). `EscortTest` (JUnit) couvre les paliers et la sauvegarde. Touche `M` en jeu : carte du royaume.

---

## 4 ter. Jouer en direct : un agent joue comme une personne

Pour faire jouer un agent (un « joueur naïf » qui ne voit que des captures) à notre vrai client : chaque geste passe par **le même chemin qu'une vraie souris et un vrai clavier** (les rappels GLFW de `MouseHandler.onMove/onPress/onScroll` et `KeyboardHandler.keyPress/charTyped`), donc par les événements NeoForge, le tuto et les écrans eux-mêmes. Aucun raccourci par libellé de bouton ni par coordonnée de bloc. Code : `client/dev/JoueurDirect.java` et `Geste.java`, actifs seulement avec `-Dinterregne.joueur=true` (tâche Gradle `runPiloteJoueur`).

**Arbitre** (celui qui organise la partie), en Git Bash :

```
bash mod/tools/joueur_arbitre.sh demarrer <partie> [échelle GUI]   # 0 = auto (3 en 1280×720), sinon 1 à 4
bash mod/tools/joueur_arbitre.sh reconnecter <partie>              # quitte le monde (enregistré) et y revient
bash mod/tools/joueur_arbitre.sh arreter <partie>                  # enregistre, ferme le jeu, range le monde
bash mod/tools/joueur_arbitre.sh etat
```

`demarrer` part d'une **copie neuve** du monde `Tuto_premiere_connexion` (modèle gardé dans `run/joueur/modeles/`, pris dans `run/client/saves/` s'il y est encore neuf, sinon fabriqué par `tools/tuto_world.sh`), prépare le dossier de jeu `run/joueur` (mods et configs copiés de `run/client` par `prepareJoueur`, options d'un joueur qui découvre le jeu : français, échelle GUI auto, distance 10, souris et champ de vision par défaut, aucun shader, son coupé), lève `.claude/testing.flag` à la racine du dépôt, lance le client **caché et muet** par `heavy.sh` (`ONESHOT_TIMEOUT` 4 h par défaut, à rallonger si besoin), puis attend que le joueur soit en jeu (6 s de jeu pour charger le monde, puis le jeu se fige). Le tuto est visible, comme chez un joueur. `arreter` passe par « Sauvegarder et quitter », attend la fin du processus, range le monde dans `run/joueur/archives/<partie>_<date>/` et baisse le drapeau. Un seul client joueur à la fois (verrou client de `heavy.sh`) ; pendant une partie, le worktree est occupé (pas de compilation).

**Joueur** : une seule commande, `bash mod/tools/joueur.sh <geste>` (liste complète et expliquée pour quelqu'un qui ne connaît pas le projet : `joueur.sh aide`). Elle envoie le geste, attend la fin, prend une capture et n'affiche **que** le chemin de l'image et « fait ». Plusieurs gestes en un appel s'enchaînent sans pause (`joueur.sh "clic 300 200" "attendre 0.2" "clic 340 200"`), utile pour un mini-jeu rapide. Gestes : `voir`, `clic [X Y] [maj|ctrl|alt]`, `clicdroit [X Y]`, `double X Y`, `survol X Y`, `molette [X Y] haut|bas [n]`, `glisser X1 Y1 X2 Y2 [droit]`, `maintenir [gauche|droit] S`, `viser X Y`, `regarder DX DY` (degrés, ou `10%` du champ de vision), `touche NOM… [pendant S]`, `ecrire texte`, `attendre S`.

- **Repère** : X Y sont des pixels de la capture (1280 × 720, la taille de la fenêtre). La capture est l'image du jeu, avec le pointeur de la souris dessiné par-dessus quand un menu est ouvert (une personne le voit ; il n'existe que dans le fichier).
- **Sans menu**, la souris tourne la tête, comme en jeu : `clic X Y` vise d'abord ce point de l'image puis clique ; `clic` seul clique sur ce que vise la croix. Le regard est calculé par la formule du jeu (sensibilité, `Entity.turn`) et passe par de vrais mouvements de souris.
- **Clavier** : les lettres sont prises par leur nom sur le clavier de ce PC (AZERTY : `touche Z` = avancer), les chiffres par la rangée du haut. F11 est refusé (plein écran = fenêtre visible).
- **Temps** : le jeu est **figé entre deux ordres**, client et serveur intégré (`JoueurHorloge` remplace `Util.timeSource` : ni tick, ni minuteur), il tourne pendant le geste et 1 s après, puis la capture est prise sur l'image figée. Tout ce qui compte avec `Util.getMillis()` s'arrête aussi (infobulles, double-clic, minuteurs du HUD et du tuto : les `System.currentTimeMillis()` du code client ont été remplacés par `Util.getMillis()` pour ça). **Nouveau code client : toujours `Util.getMillis()`, jamais `System.currentTimeMillis()`**, sinon un bandeau ou un minuteur file pendant que l'agent réfléchit. Restent en temps réel : ce qui lit `glfwGetTime` (`Blaze3D.getTime`, quelques animations vanilla) et le code des autres mods qui lirait l'horloge système.
- **Fenêtre cachée** : la fenêtre n'a jamais le focus et la souris n'est jamais capturée ; `JoueurDirect` répond à la place de GLFW : fenêtre active (`isWindowActive`), souris capturée simulée (`grabMouse`/`releaseMouse` sans mode curseur GLFW, d'où la tête qui tourne et le clic maintenu qui casse un bloc), touches tenues (`InputConstants.isKeyDown`, donc Maj-clic et Ctrl). Rien n'atteint le vrai curseur ni le clavier du PC. Échap ouvre le menu pause, comme chez un joueur.

**Journal d'arbitre**, jamais montré au joueur : `.claude/oneshot/tuto-refonte/parties/<partie>/journal.txt` (autre dossier : `JOUEUR_JOURNAUX`). Pour chaque appel : numéro de capture, heure, temps de jeu en ticks, gestes, écran et étape du tuto avant et après, position et regard ; pour chaque clic sur un menu, l'élément sous le curseur (bouton du mod par son libellé, panneau BlockUI, widget vanilla, case d'inventaire) et un verdict :

| Verdict | Méthode |
|---|---|
| `REFUSÉ` | l'événement `ScreenEvent.MouseButtonPressed.Pre` a été annulé (le tuto, ou un autre mod) **et** l'image autour du clic (carré de 81 px) est identique avant et 0,45 s après |
| `ANNULÉ … mais l'écran a changé` | annulé mais quelque chose a bougé : typiquement « Suivant » du tuto, qui consomme le clic |
| `SANS EFFET` | ni annulé ni consommé par l'écran (`MouseButtonPressed.Post`), même écran, image identique autour du clic et partout |
| `SANS EFFET VISIBLE` | consommé par l'écran, mais aucune image ne change |
| `effet visible` | le reste (le pourcentage de pixels changés suit) |

Dans le monde : le bloc ou l'entité visé à chaque action (`InputEvent.InteractionKeyMappingTriggered`, annulée ou non), sinon « dans le vide ». Aussi : écrans ouverts et fermés, chat et barre d'action reçus, touches refusées. L'étape du tuto vient de `ArbitreTuto` : le tuto y branche sa description (`ArbitreTuto.brancher(() -> …)`), sans que l'outil dépende de ses classes ; un tuto réécrit n'a qu'à rappeler `brancher`.

Fichiers d'échange (`run/joueur/pilote/`) : `partie.txt` (écrit par l'arbitre), `ordre.txt` (écrit par `joueur.sh`, renommé d'un bloc), `reponse.txt`, `etat.txt`, `client.log`. Captures : `run/joueur/parties/<partie>/000.png` (entrée en jeu), `001.png`…

**Mesures et limites** (parties `preuve1` et `preuve2`, 2026-12-15) :

- Durée : `demarrer` ≈ 45 s (monde modèle déjà fait), un appel `joueur.sh` 2 à 5 s (geste + 1 s de jeu + capture), `reconnecter` ≈ 11 s, `arreter` ≈ 5 s. Un clic de menu dure environ 1,2 s de jeu : la main se pose 0,35 s sur la cible avant d'appuyer (l'infobulle et le survol sont déjà dessinés dans l'image « avant »), puis 0,45 s pour juger l'effet.
- Une touche tenue plus de 0,5 s se répète comme chez l'OS (`touche RETOUR pendant 2` efface un mot) ; avec Ctrl ou Alt tenu, aucune lettre n'est tapée (`touche CTRL+A` est un raccourci).
- **Caméra à l'épaule** (mod Shoulder Surfing, dans le pack) : `viser` calcule depuis la caméra, mais le jeu vise depuis les yeux du personnage. De près (moins de 5 blocs), le bloc visé peut être le voisin. Le joueur peut passer en première personne (`touche F5` deux fois : épaule → face → première personne) ; le journal donne toujours le bloc réellement visé.
- Un clic refusé par le tuto peut sortir en « ANNULÉ … mais l'écran a changé » plutôt que `REFUSÉ` quand le tuto réagit à l'écran (surbrillance, flèche) : le mot qui compte est « ANNULÉ », l'événement n'a pas atteint l'écran.
- Les notifications (progrès, recettes) et le chat sont figés en plein mouvement s'ils arrivent juste avant la capture ; un `attendre 2` les laisse finir.

## 5. Outils de routes (à venir)

RouteBench (tracé de route testé hors du jeu en ~2 s), TerrainDump (copie d'un vrai terrain) et RouteShot (captures des routes en jeu) sont sur la branche `feature/route-commerciale-test`, pas encore sur `main`. Leur mode d'emploi sera ajouté ici avec la PR des routes.

## 6. Contenu de test : des mondes prêts, pas des scripts

Si ta PR apporte un monde ou une structure (donjon, arène…), livre un **dossier de sauvegarde prêt à copier** dans `mod/run/client/saves/`. Personne ne doit avoir à créer un monde ou taper une commande pour tester, même « juste une minute ».

## Bot de playtest (`/playtest`)

Pour jouer ta colonie face à une colonie pilotée par le serveur, sans second client. Le bot n'est pas un joueur : il passe par les mêmes chemins admin que `/commerce` et `/diplomatie`, donc il **ne teste pas** les règles que ces chemins sautent (coût en Influence, rang requis) : ça reste un test à la main.

- `/playtest start <humain> <bot>` (op) : pose l'alliance, un Relais niveau 1 et 5000 au trésor aux deux colonies, puis le bot joue la colonie `<bot>`. Il faut un monde qui a déjà une route entre les deux (ex. `ColoniesV2`).
- Toutes les 5 s le bot accepte les offres qui lui sont faites et garde **une** offre ouverte vers toi (bois, blé, pierre en rotation, 5 caisses à 10).
- `/playtest etat` : contrats du bot et derniers événements ; les événements s'affichent aussi dans le chat des ops. `/playtest stop` l'arrête.
- Pilotable par Claude avec le MCP `playtest` (`mod/tools/playtest_mcp`).

## Musiques (`/musique`)

Commande **client** : `/musique` dit quelle source décide de la musique (cité impériale, colonie, survie), la pool et la piste actives, la zone de la cité et la distance au bord, l'état de la musique de Minecraft. `/musique pistes` liste les pools (placeholders marqués), `/musique forcer cite|colonie|survie|auto` fait comme si on était dans une zone, pour entendre une pool sans y aller. La logique pure est couverte par JUnit (`music/`) ; la lecture réelle ne l'est pas : liste des quatre cas à vérifier en jeu dans `mod/docs/musiques.md`.

## Église, portails et tableau des groupes

Détail dans `cite-imperiale-eglise.md`. Pour tester :

- `./gradlew test --tests "fr.kodistan.interregne.cite.eglise.*"` : logique (config des portails, files, tableau), blocs et fichiers, **marcheur** (tout l'intérieur se parcourt à pied) et images dans `build/cite-shots/cathedrale/` (`apercu-*` vues d'ensemble, `coupe-*` et `crypte-*` coupes pour voir dedans) ;
- `./gradlew runGameTestServer` : `EgliseTests` (files d'attente, tableau, portée du portier) ;
- UiShot : `screen=portails` (fenêtre du portier) et `screen=tableau` (tableau des groupes). Le changeur du casino est une boutique ordinaire : `screen=boutique:croupier`. Les GameTests des jeux du casino (`JeuxTests`) ont besoin du jar de Kirri's Casino dans `run/gametest/mods` : `./gradlew syncEnv` l'y met (ligne `gametest kirris-casino` de `env/mods.txt`).
- Etat payable des interfaces à prix : chaque cible a une jumelle `-riche` (bourse factice de 500 000 Couronnes : boutons verts, prix en pièces) en plus de la cible à bourse vide : `boutique-achat-riche`, `boutique-<vendeur>-riche`, `services-<fenêtre>-riche`, `tir-libre-riche`. Une capture de boutique ou de service n'est « vérifiée » qu'avec les deux états.
