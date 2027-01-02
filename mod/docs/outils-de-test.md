# Outils de test du mod Interrègne

Ce guide explique comment vérifier un changement **sans jouer à la main** : tests de logique, captures d'écrans automatiques, scénarios de colonie accélérés. Il est écrit pour les contributeurs comme pour leurs agents (Claude Code ou autre).

Règle d'or : on ne dit pas « c'est fait » sur un changement de gameplay ou d'interface sans être passé par l'outil qui correspond (tableau ci-dessous). Ces outils ont trouvé des bugs que personne n'aurait vus avant de jouer : une quinzaine de textes qui débordaient ou se chevauchaient dans les écrans, des villageois affamés à côté de 517 plats cuisinés, un bouton « Tout régler » qui faisait payer le prix complet pour une seule livraison.

| Je change… | Outil | Durée |
|---|---|---|
| de la logique pure (prix, porte-monnaie, malus) | JUnit | ~20 s |
| de la logique serveur sans colonie (paiements, paquets) | GameTests | ~1 min |
| un écran, un HUD, un menu | UiShot | 1–3 min |
| un comportement de colonie (production, faim, guerre…) | Scénario | ~36 s par jour de jeu |
| le déplacement d'un bâtiment | GameTests `Deplacement*`, puis `tools/deplacement_coupure.sh` (section 4) | ~1 min, puis ~1 min par arrêt |
| un parcours joué par une personne (tuto, enchaînement d'écrans) | Jouer en direct (4 ter) | quelques s par geste |
| une arène : rendu, ou action d'un vrai combattant | RouteShot / PlayDriver (section 3 ter) | quelques minutes |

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

**Un client en arrière-plan est aussi muet.** La tâche Gradle (`runClient`, `runPilote1`, `runPilote2`) met `soundCategory_master:0.0` dans son `options.txt`, garde l'ancien volume dans `volume-avant-muet.txt` à côté, et le remet au lancement visible suivant. Rien à faire dans les scripts. Conséquence à connaître : à volume zéro, Minecraft ne lance aucun son (la lecture est sautée avant d'ouvrir le fichier), donc un client caché ne prouve pas qu'un son ou un flux audio se joue ; les clés de son restent interrogeables (`SoundManager`).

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
  - `InfluenceStoreTest` : stockage de l'Influence par colonie (gain, retrait plafonné, dépense atomique) ;
  - `MalusTest` : les malus des villageois malades ou affamés ;
  - `BuildingUnlocksTest` : la table de déblocage par niveau d'hôtel de ville (50 bâtiments, catégories, cohérence avec `TownHallCap`, aucun bâtiment décrit sans niveau).
  - `TerrainTest` et `WallObstaclesTest` (murailles) : ce que la muraille casse ou prend pour du sol, bloc par bloc, puis la muraille posée sur un terrain lu par le vrai `Terrain.probe` (citrouilles, algues, flaque, butée). Un bloc de décor naturel qui bloque la muraille se corrige en l'ajoutant à `Terrain.clearable` (ou à `Terrain.natural` si c'est du sol) **et** à la liste correspondante de `TerrainTest`. `FakeLevel` fournit un monde factice de vrais états de blocs, avec les tags vanilla chargés.
- Résultats : `build/test-results/test/*.xml`.

## 2. GameTests : la logique serveur

```bash
./gradlew runGameTestServer > run/gametest.log 2>&1
grep -a -E "required tests passed|tests failed|failed at" run/gametest.log
```

**Pour affirmer « GameTests verts »** (rapport, passation, PR) : un seul passage ne suffit pas, certains tests sont instables. Lance `./tools/gametest_repete.sh 3` : trois passages, chacun avec son journal dans `run/gametest-repete/`, et un bilan (`bilan.txt`) qui donne le commit testé, les fichiers non commités, et chaque test tombé avec son nombre d'échecs. On ne cite que ce bilan, jamais un `run/gametest.log` qu'un autre lancement a pu réécrire. Il sort en erreur si un passage est rouge ou si l'arbre n'est pas propre.

- Le serveur de GameTests tourne dans `run/gametest/` et **repart d'un monde neuf à chaque lancement** : `runGameTestServer` efface `run/gametest/world` avant de démarrer (des tests qui réutilisent les mêmes numéros de colonie, comme `ImperialTradeTests`, échouaient au second lancement sur un monde gardé). Il ne touche jamais `run/server` ni `run/client/saves`.
- **Un seul test, ou quelques-uns** : `./gradlew runGameTestServer -Ptests="coups|tablet"` (morceaux du nom des méthodes) : deux minutes au lieu de quinze. Pour mettre au point ; « GameTests verts » se dit toujours sur la suite entière.
- Tests dans `dev/gametest/EconomyTests`, structure vide `data/interregne/structure/empty.nbt`.
- Il n'y a **aucune colonie** sur ce serveur : pour tout ce qui en demande une, utilise un scénario (section 4), ou une colonie de remplacement (un `Proxy` d'`IColony` qui ne connaît que son numéro, sa dimension, son nom et son centre, voir `ImperialTradeTests`).
- Une vraie route se trace et se construit en GameTest : `RouteButtonTests` (« Tracer la route » entre deux alliés, et route impériale vers le Marché posé sur un monde neuf). Le monde de test est un vide où chaque test est enfermé dans des barrières : le test pose son propre sol de pierre et retire ses barrières, sinon l'étude ne trouve aucun tracé. Chacun a son `batch` pour tourner seul.
- La règle de mort est couverte par `DeathRuleTests` (GameTests : l'or porté tombe, tué par un monstre, une chute ou un joueur, avec et sans `keepInventory` ; il est détruit dans le vide et la lave, joueur en cause ou non ; une arène, une dimension « sans perte » et les donjons ouverts ne coûtent rien, accessoires et XP compris ; rien n'est dupliqué).
- Déplacer un bâtiment : `DeplacementTypesTests` prend **chaque type du registre** (un type ajouté est testé d'office, un type sans plan fait échouer), le remplit, l'habite, le règle, le déplace et compare tout ; la liste des types passe au journal (`grep -a "deplacement types"`). `DeplacementDerouleTests` : quatre rotations, un bloc de décalage, aller-retour, livraison en route, mineur qui creuse, coffre ouvert par un autre joueur, vingt déplacements sans rien coûter ni donner, route voisine, file d'attente, échecs. L'écriture sur le disque et l'arrêt du serveur y sont remplacés (`Deplacement.outils`), sauf dans `leVraiJournal`. Le sol rendu : `DeplacementMondeTests` (plat, pente, rive, sable, neige, terre nue sous les murs).
- L'Influence de colonie est couverte par `InfluenceColonyTests` (GameTests : deux membres voient la même valeur, un joueur sans colonie ne gagne ni ne dépense, la déclaration de guerre et l'intendance débitent la colonie, le classement liste des colonies, la mort en PvP ne retire plus d'Influence) et `InfluenceSourcesTests`.
- Champ des fermes : `FarmFieldTests`, `batch = "farmField"` (les 25 fermes servies portent leur champ et restent alignées sur la hutte, culture plantée mûre qui suit blé, riz puis maïs sur une pose tournée, résistance au piétinement et à la casse hors créatif, refus des plans à épouvantail même hors colonie).
- Joueur de test : `FakePlayerFactory` suffit pour un simple porteur d'objets. Dès qu'il faut un vrai joueur (mort, dégâts, changement de dimension, déconnexion puis reconnexion, fichier du joueur), prendre le joueur des `ArenaSessionTests` : construit comme `makeMockServerPlayerInLevel`, mais avec `NetworkRegistry.configureMockConnection` sur sa connexion (sans ça, nos paquets de synchronisation à la connexion font planter le test) et un profil choisi (même UUID à la reconnexion). Le monde de test est en créatif par défaut : le repasser en survie.
- Mods RPG (Spell Engine, Wizards, Pufferfish's Skills, Skill Tree et leurs dépendances) : `./gradlew syncEnv` les pose dans `run/gametest/mods` (lignes `gametest spell-engine`, `spell-power`, `cloth-config`, `playeranimator`, `wizards`, `armor-model-api`, `runes`, `structure-pool-api`, `puffish-skills`, `skill-tree`, `ranged-weapon-api` de `env/mods.txt` ; Ranged Weapon API n'est déclaré par aucun d'eux, mais Skill Tree charge ses classes au démarrage). Les GameTests de liaison de sorts et d'XP de colonie en ont besoin ; le JUnit, lui, tourne sans eux (ils sont facultatifs, voir `docs/rpg.md`). Après un `syncEnv` qui les ajoute, vérifier que `run/gametest.log` ne contient pas `Missing or unsupported mandatory dependencies`.
- Mods chargés par le serveur de GameTests : seulement ceux de la cible `gametest` de `mod/env/mods.txt` (Accessories, owo et la pile Spell Engine pour les tests d'arène), installés dans `run/gametest/mods` par `runGameTestServer` lui-même.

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

   Valeurs possibles pour `screen=` (séparées par des virgules) : le catalogue est dans [`outils-de-test-cibles.md`](outils-de-test-cibles.md), à chercher par nom d'écran. Les plus courantes : `hub:<page|all>`, `building:<type|all>`, `block:<nom|all>`, `hud`, `menu`, `list` (liste les types de bâtiments), `none` (ouvre seulement le monde). Une nouvelle cible s'ajoute dans ce catalogue.

   Tailles par défaut : `1553x1011@4,1553x1011@2,854x480@2`. **Vérifie toujours `1553x1011@4`** : c'est la configuration de jeu de Duncan, la plus serrée.

4. Lance le client : `./gradlew runClient --console=plain > run/client-session.log 2>&1`
5. Attends `run/client/uishot/done.txt`. Un client caché se ferme seul juste après : pas besoin de le tuer.

**Lire le résultat**

- La première ligne de `done.txt` est `Layout problems: N`. Sous chaque capture, les lignes qui commencent par `!` (`cut`, `cropped`, `offscreen`, `overlap`, `on item`) signalent un texte tronqué, rogné, hors écran ou qui chevauche autre chose. **Lis ces lignes d'abord** : c'est plus rapide que regarder les images, et ça attrape chaque texte coupé.
- **Textes** : sur chaque capture, passe chaque texte aux deux questions de `ui-textes.md` et coupe ce qui ne les passe pas avant de montrer l'écran.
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

Chaque ligne de `results.csv` donne aussi `cpu_ms` (temps CPU d'une image, de `RenderFrameEvent.Pre` à `Post` de la même image : ni l'attente du GPU ni le plafond d'images n'y entrent), `mspt` (temps moyen d'un tick du serveur intégré pendant la mesure) et les passants à moins de 128 blocs de la caméra : `passants_entites` (marcheurs de l'ancienne foule, en entités), `passants_foule` (foule hors entités), `foule_modele` et `foule_imposteurs` (dessinés sur la dernière image). Clés de requête en plus : `repeat=3` (toute la liste des réglages refaite 3 fois, `off#1`, `off#2`…, pour lire le bruit), `final=<fichier>` (un réglage de plus, mesuré une fois à la fin, par exemple Solas pour juger la foule sur ses captures), `foule_budget` et `foule_proche` (réglages de la foule pour ce lancement).

**Mesure avant/après de la foule de la cité** (mode d'emploi et chiffres : `mod/docs/cite-imperiale-foule.md`, section « Mesure ») :

```bash
bash tools/cite_test_world.sh Cite_perf_avant --foule-entites   # ancienne foule en entités, monde de mesure seulement
bash tools/cite_test_world.sh Cite_perf_apres                   # foule hors entités
# request.properties de ShaderBench (world=Cite_perf_avant, repeat=3, final=…solas.txt), puis :
./gradlew runClient -Pinterregne.fouleEntites=true              # le client du monde « avant » doit avoir l'interrupteur
# même requête avec world=Cite_perf_apres, puis ./gradlew runClient sans l'interrupteur
```

`--foule-entites` (script) et `-Pinterregne.fouleEntites=true` (Gradle, runs `server` et `client`) remettent l'ancienne foule en entités, marcheurs qui se promènent compris, et coupent l'envoi de la foule aux clients. Jamais pour un monde publié. Les deux mondes `Cite_perf_*` sont jetables : on les supprime de `run/server/` et `run/client/saves/` après la mesure.

## 3 quater. Banc de fluidité : FPS ressentis, outil de pose et jeu normal

`tools/fps_banc.sh` joue un trajet fixe dans une copie du monde, client caché, et mesure le temps réel entre deux images : FPS moyen, 1 % le plus lent, pire à-coup. Un passage = une minute de mesure environ, plus le lancement. Aucun autre Minecraft ne doit tourner (le script attend, puis refuse ; un parcours sans mesure n'attend pas) ; un build pendant le passage écrit `POLLUE` à côté du résultat.

```bash
ONESHOT_SLOTS=1 bash ~/.claude/skills/oneshot/heavy.sh "banc fps" -- bash tools/fps_banc.sh pose apres-pose
ONESHOT_SLOTS=1 bash ~/.claude/skills/oneshot/heavy.sh "banc fps" -- bash tools/fps_banc.sh monde apres-monde
```

- Scénario `amenagement` : une carrière avec un trésor trop maigre (ordre `tresor N`), elle doit être refusée puis payée. Scénario `acoup` : l'entrepôt déplacé pendant qu'un gros fantôme voisin apparaît.
- Sans `heavy.sh` : `bash tools/fps_banc.sh pose`. Résultats : `run/fps-banc/<nom>/mesures.csv` et les captures.
- Variables : `MONDE`, `MODESTE=1` (distance 8, 3 Go, 4 cœurs : une approximation, la carte graphique reste celle de la machine), `DH=0`, `DHRAYON=128`, `SHADERS=1`, `COUPER="motif de jar"`, `PROFIL=1` (piles d'appels, lues par `python tools/fpsbanc/piles.py run/fps-banc/<nom> <mesure>`).
- Scénarios : `tools/fpsbanc/*.txt`, un ordre par ligne (liste dans `client/dev/BancFps.java`). `deplacer` (à lancer avec `MONDE=Essai_creatif`, dont la ville a un entrepôt) compare l'outil « Déplacer » (entrepôt en main) à la vue de construction sans rien en main.
- `parcours` et `fondation` ne mesurent rien : ils jouent la pose à la souris (bâtiment unique, maison, pente ; hôtel de ville puis étapes du tuto avec `TUTO=true NEUF=1`, un joueur sans ville) et laissent une capture par étape, à regarder.
- `refus` (prix, manque d'argent, un seul Échap, outil ouvert loin de la ville), `pose2` (côté de l'entrée, R, choix de culture annulé, vue dézoomée ; `STYLE=Fortress`) et `casino` : captures à regarder aussi. Ordres utiles : `ecrire <texte>` dans la fenêtre ouverte, `hutte <type>` ouvre l'écran d'une hutte de la ville, `etat` écrit l'écran et la vue dans `done.txt`.
- Plusieurs passages sous un seul verrou : `bash tools/fps_lot.sh "DH=0 monde sans-dh" "PROFIL=1 pose apres-pose"`. Objets créés entre deux captures mémoire : `tools/fpsbanc/objets.py`.
- `pose` et `parcours` visent l'emplacement 262 72 2835. Avec `Couronne_vacante` (celui d'un clone) il n'y a pas de ville autour : on mesure le fantôme et le sol, pas les fantômes voisins. Pour ceux-ci : `MONDE=<une save avec une ville à cet endroit>`.

## 3 ter. Arènes : RouteShot et PlayDriver

Les deux ouvrent le monde `Arene Hub` (installé par `./gradlew syncEnv`), depuis `mod/`, client caché et muet, toujours sous le verrou machine (`heavy.sh`) quand un agent les lance. `SOLAS=1` active le shader Solas le temps du client (`run/client/config/iris.properties`, remis ensuite) : sans lui les shaders sont coupés dans le client de test, et un effet visuel n'est pas prouvé pour les joueurs.

**Écrans des arènes** (UiShot, section 3, sur `SandboxV2`) : `arene-builds` (choix du kit) et `arene-match` (écran de match), données inventées ; `arene-builds-tous` montre chaque sort et chaque bonus aux deux niveaux, pour relire les textes. Liste dans [`outils-de-test-cibles.md`](outils-de-test-cibles.md).

**Kits : essayer les règles en jeu** (elles sont dans `mode-pvp.md`, §4). Un kit se débloque une seule fois avec l'Influence de la ville, puis s'améliore une fois ; sans kit, on porte une copie de son équipement (« Mon équipement »). Sans ville ni Influence :

- `/arene dev builds debloquer [1|2]` : tous les kits acquis, au niveau 1 ou 2 ; `/arene dev builds oublier` efface ces achats ;
- `/arene dev guichet` : ouvre le choix du kit hors de la salle ;
- `/arene dev build <id> [1|2]` : porte ce kit tout de suite, débloqué ou non (perdu à la mort) ;
- `/arene dev match <état>` : `repos`, `preavis` (10 s, pour tous les événements), `actif`, `libre`, `moi`, `ennemi`, `pris`, `largage`, `coffre` ; `etat` écrit ce que le joueur reçoit.

GameTests (`-Ptests=` prend un morceau du nom de la méthode) : `ArenaBuildTests` (déblocage, amélioration, lieux, paiement), `ArenaOwnGearTests` (copie de l'équipement, rien de perdu ni de doublé), `ArenaBuildFichesTests` (chiffres des fiches), `ArenaBuildEssaisTests` (chaque sort et chaque bonus contre sa fiche ; mesures dans `run/gametest/arene-builds-essais/`), `ArenaMatchTests` (préavis et état du match).

**Décor et effets (caméra spectateur, poses fixes)** : `ARENES=feu SOLAS=1 bash ../atelier/scripts/controle-routeshot.sh`. Poses dans `tools/captures-arenes/<arène>.txt`, autres variables (`PASSES`, `POSES_FICHIER`, `OUT`, `SETTLE`) décrites en tête du script.

**Vrai combattant** (capture en cours, jauge, nage, ramassage, tout ce qu'un spectateur ne déclenche pas) : `SOLAS=1 ORDRES=<fichier> bash ../atelier/scripts/pilote-arene.sh`. Le script recopie `Arene Hub` dans `run/client1/saves` (neuf à chaque fois), ouvre le monde, puis envoie les ordres du fichier à PlayDriver (`client/dev/PlayDriver.java`, liste des ordres en tête de classe). La vue est en première personne (`EPAULE=1` garde la vue à l'épaule de ShoulderSurfing, où `look` tourne le joueur mais pas la caméra). Les ordres ne partent qu'environ 2 minutes après l'ouverture : le monde n'a pas de colonie, et UiShot, qui l'ouvre, ferme l'écran affiché quand il renonce à l'attendre. Exemple :

```
wait 100
say /execute in minecraft:overworld run tp @s 0.5 200 0.5
say /gamemode creative
say /essai arene feu
waitchat 7000 à l'abri
wait 300
state
shot arene-feu
quit
```

Les trois premières lignes après l'attente sont nécessaires : un monde sauvé en spectateur ou dans une dimension d'arène refuse l'entrée. On peut aussi lancer le script sans `ORDRES` et écrire au fur et à mesure dans `run/client1/playdriver/inbox.txt`, une fois `run/client1/uishot/done.txt` écrit (son « ERROR timed out » est normal). Réponses dans `playdriver/outbox.txt`, images dans `playdriver/out/`, journal dans `run/pilote-arene.log`. Finir par `quit`, sinon le client reste ouvert jusqu'au délai du verrou.

**Herses des murailles** : `bash tools/herses_captures.sh` (sous `heavy.sh`, `SOLAS=1` possible ; `MARCHE=1` : à la place, les troupes en marche au contour bleu puis rouge) refait une copie de `Fermes_galerie`, y bâtit une ville murée et son ennemie (`/herses_banc`, `dev/HersesBanc`) et capture en première personne la porte ouverte et fermée aux 5 niveaux dans les deux sens, de près, à 7 et à 20 blocs, le vrai clic droit à 7 blocs sceptre puis épée en main (l'écran ouvert se lit dans les lignes `state`), la chute et la remontée image par image, la bulle et le bandeau aux échelles 2 et 3, puis la bulle et le bandeau pendant le tuto (`/herses_banc tuto`, `bandeau`) et un étranger enfermé qui sort (`/herses_banc etranger`, avant/après dans les lignes `state` de `outbox.txt`). Images dans `run/client1/playdriver/out/`.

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

   **Déplacer un bâtiment pendant que le serveur est tué** (`deplacement-coupure`, `DeplacementCoupureScenario`). Le script crée lui-même un monde plat neuf dans `run/server/world` (rien à copier ni à préparer) : une ville, un entrepôt plein, un joueur dans l'arène, un autre à l'étage de l'entrepôt. Il relance `runServer` autant de fois qu'il faut ; chaque passage vérifie ce que le précédent a laissé, rejoue le même déplacement et tue la JVM à l'étape suivante, sans arrêt propre.

   ```bash
   ./tools/deplacement_coupure.sh                  # toutes les étapes, une ligne PASS / FAIL chacune
   ETAPES=7,12-chunks,fini ./tools/deplacement_coupure.sh   # seulement celles-là
   ```

   - `1` à `14` : la fin de cette étape. 1 à 5 : préparation dans une copie du monde ; 6 : journal annoncé ; 7 : bâtiment déplacé en mémoire ; 8 à 11 : montré, éclairé, photographié ; 12 : journal complet ; 13 : chunks à leur place ; 14 : il ne manque que la ville. Suffixes `-chunks`, `-donnees`, `-tout` : l'enregistrement automatique du jeu passe à ce moment-là, en partie ou en entier. `fini` : journal effacé. Jusqu'à la 10, le bâtiment doit être resté ; à partir de la 12, il doit être arrivé ; à la 11, l'un ou l'autre, jamais un mélange. Arrivé, il repart dans l'autre sens au passage suivant.
   - Vérifié à chaque fois : un seul entrepôt dans la ville et dans le monde, chaque case et chaque coffre comme avant, aucun objet en double, le sol de l'autre place intact, les deux joueurs à leur place avec leur inventaire.
   - Journaux : `run/deplacement-coupure-<passage>.log`. Les réglages de `run/server/server.properties` sont remis à la fin ; `run/server/world` est écrasé.

   **Ce qu'un déplacement ajoute à chaque tick** (`deplacement-mesure`) : déplace, par une vraie demande de joueur, les plus grands bâtiments de la plus grande ville d'un monde, puis un entrepôt niveau 5 et une carrière moyenne dans une ville qu'il fonde lui-même (un monde sans ville convient donc), et écrit la durée des ticks avec et sans déplacement, et la pire part de chaque phase. Le script travaille sur une copie, le monde donné n'est pas touché. `FAIL` si un déplacement ajoute plus de 50 ms à un tick.

   ```bash
   NOMBRE=4 ./tools/deplacement_coupure.sh mesure run/client/saves/SandboxV2
   ```

   **À deux vrais joueurs** (`deplacement-multi`) : serveur dédié et deux clients cachés, Luca se bat pendant que Duncan déplace une maison, une ferme et un entrepôt niveau 5, d'abord à 400 blocs puis à côté de lui. Verdict, durée de chaque tick et images par seconde de chaque client dans `run/deplacement-multi/`. Toute partie sur serveur dédié peut écrire ses ticks avec la variable `INTERREGNE_TICKS=<fichier>`.
   ```bash
   ONESHOT_SEUL=1 bash ~/.claude/skills/oneshot/heavy.sh "deplacer multi runPilote1+2" -- bash tools/deplacement_multi.sh run/client/saves/SandboxV2
   ```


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
/commerce empire marches        # les destinations connues : la porte sud s'il y a une cité, sinon les comptoirs des Entrepôts de la Couronne, du plus proche de toi au plus loin
/commerce empire porte          # où finissent les routes impériales dans un monde avec cité (porte sud, premier bloc hors des terres sur l'axe du pont sud)
/commerce empire porte recalculer   # recalcule ce point (après un changement de cite.marge) ; refusé dès qu'une route y mène, ouverte ou en chantier
/commerce empire 1 route        # la colonie 1 ouvre sa route impériale vers la porte sud (monde avec cité) ou les Entrepôts les plus proches (payée par son trésor)
/commerce empire 1 vendre bois 20   # une caravane de 20 caisses part vendre à l'Empire (route ouverte et Relais exigés)
/commerce empire 1 acheter brique 3 # la colonie 1 achète 3 caisses à l'Empire : payé tout de suite par son trésor, caravane à vide jusqu'à la porte puis retour chargé
```

Vente à l'Empire : les `ImperialTradeTests` (GameTests) couvrent la route payée par le trésor (et refusée sans fonds, remboursée si elle échoue), la caravane payée au prix du stock à l'arrivée et non au départ, son arrivée par le tick, son pillage, et la Lenteur selon le nombre de caisses (plafonnée). Le tracé et la construction d'une vraie route sont couverts par `RouteButtonTests` (section 2) ; en jeu : `/commerce relais 1 1`, `/commerce tresor 1 1000` (le comptoir des Entrepôts de la Couronne est posé tout seul au premier démarrage du monde), puis `/commerce empire 1 route` ; la route se construit seule et une caravane peut ensuite partir. Dans un monde avec Cité impériale (copie de `Cite_test_80`), la seule destination est la **porte sud** : un point enregistré au premier démarrage (ou au premier besoin), sans rien poser dans le monde ; les comptoirs ne servent alors plus de destination. `/commerce empire porte` le montre, et le vérifie avant toute preuve de route vers la cité. UiShot : `screen=block:relais-empire-ferme` (et `-pauvre`, `-ouvert`, `-chantier`, `-echec`, `-loin`, `-aucun`) et `screen=hud-caisses`.

Achat à l'Empire par la route : prix = prix du comptoir des Entrepôts pour ces caisses (`buyTotal`, qui suit le stock) × `imperialBuyMarkup` (1,5 par défaut), payé à la commande par le trésor régional seul ; le stock de l'Empire baisse à la commande. La caravane va à vide jusqu'à la destination (phase aller), y charge, revient par la même route (phase retour) et range les caisses à l'entrepôt ; le serveur écrit alors `[route impériale] achat livré` dans son log. Pillée à l'aller : rien ne tombe, le prix est rendu au trésor et les caisses à l'Empire. Pillée au retour : les caisses tombent au sol, rien n'est rendu. Annulée (entrepôt ou ville disparus) : prix des caisses non livrées rendu, ces caisses rendues à l'Empire. Couvert par `AchatImperialTest` (JUnit : prix, caisses portées selon la phase, sauvegarde) et `ImperialAchatTests` (GameTests : paiement, stock, aller puis retour, caisses à l'entrepôt, pillage à l'aller et au retour, sauvegarde en route, annulation).

Page Empire du Relais (`SuiviCaravaneTest`, `VenteRetourTests`, `OrPorteTests` pour l'or porté) : UiShot `screen=block:relais-suivi-achat-repos`, `-achat-aller`, `-achat-retour`, `-vente-repos`, `-vente-aller`, `-vente-retour`, `-deux`, `-pauvre`.

La marche d'une caravane vue d'un client, tick par tick (cheval, charrette, conducteur, escorte) : `bash ~/.claude/skills/oneshot/heavy.sh "caravane" -- bash tools/caravane_recul.sh tools/caravane_recul.txt releve`. L'ordre PlayDriver `caravane <ticks> <fichier>` écrit les positions, `tools/caravane_recul.py` compte les reculs et les à-coups.

**L'image de l'écran « Les caravanes »** (`textures/gui/tutoriel/caravanes.png`, 730x224) est une vraie prise en jeu. Pour la refaire, rien à préparer à la main :

```bash
ONESHOT_SEUL=1 bash ~/.claude/skills/oneshot/heavy.sh "image caravanes" -- bash tools/capture_caravanes.sh
PRISE=run/client1/playdriver/out/caravanes-2.png LIVRER=1 bash tools/capture_caravanes.sh   # redécoupe et met l'image dans le mod
```

- **Monde** : copie neuve de `ColoniesV2` sur un serveur dédié local, matin (`time set 3500`), temps clair. Deux clients cachés et muets : Duncan (ville 1) photographie en spectateur, Solas allumé, interface et noms masqués (F1) ; Luca (ville 2) joue l'ennemi, épée de fer en main. Environ 8 Go de mémoire : la prise s'arrête seule (code 3) si un jeu démarre ou si la mémoire manque, il suffit de relancer. Même monde, même mod Icy's Better Horses : sans lui, la caravane a sa mule de repli et le script refuse de partir.
- **Commandes** : `/commerce relais 1 3`, `/commerce tresor 1 20000`, `/commerce empire 1 route`, puis `/commerce empire 1 acheter bois 20`. C'est le **retour** de cette caravane, vers l'est, qu'on photographie, 115 s après l'achat : conducteur vers x 45, z 304,8, sur la ligne droite. `/tick rate 2` ralentit alors le jeu pour saisir chaque instant du coup d'épée.
- **Contour rouge** : c'est celui du jeu, rien n'est dessiné après coup. Il n'existe que pendant un assaut (`CampsSync`), d'où `/war assaut-de 2 1 1 0`, qui ouvre la guerre et la bataille. Hors assaut, un joueur ennemi n'a **pas** de contour, même en guerre.
- **Position**, par rapport au conducteur : caméra `~1.8 ~0.6 ~4.6`, lacet 145, inclinaison 4 ; ennemi `~-1.9 ~1.1 ~2.8`, lacet -120, inclinaison -20, poussé de 0,6 bloc entre deux prises pour que ses jambes courent. Les herbes et les fleurs du premier plan sont retirées.
- **Seule retouche de la scène** : la robe du cheval est mise à l'alezan de la maquette (`BH_Coat:4`) ; en jeu, le cheval d'une caravane est noir.
- **Découpe** : prise 2560x1440, cadre de 1380 px de large à partir de (620, 590), réduit à 730x224 (Lanczos). Trois prises sont faites, la deuxième est la bonne ; `run/caravanes/planche.png` les montre découpées. L'épée se lève au tick près : si la deuxième tombe mal, prendre une autre avec `PRISE=`, ou recadrer avec `DECOUPE="gauche haut largeur"`. `INTERACTIF=1` laisse la scène ouverte pour chercher un autre cadre.
- **Déroulé complet** : rejoué d'un bout à l'autre le 2026-12-29 (8 PASS, 0 FAIL). L'image livrée vient d'une séance précédente, menée ordre par ordre.

Vente à l'Hôtel des Ventes par la route : les `HdvCaravaneTests` (GameTests) couvrent la caravane de marchandises payée au prix fixe annoncé au départ, ses objets posés sur les étagères, la revente d'un objet plus cher avec la marge versée au Trésor impérial, l'arrivée par le tick, le pillage (les objets tombent) et la sauvegarde ; `ContractHdvTest` (JUnit) le prix fixe du contrat. UiShot : `screen=block:relais-hdv` (grille de l'entrepôt, deux objets chargés) et `relais-hdv-ferme` ; l'onglet Économie de `/admin` : `screen=admin:economie`.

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

`demarrer` part d'une **copie neuve** du monde `Tuto_premiere_connexion` (modèle gardé dans `run/joueur/modeles/`, pris dans `run/client/saves/` s'il y est encore neuf, sinon fabriqué par `tools/tuto_world.sh`), prépare le dossier de jeu `run/joueur` (mods et configs copiés de `run/client` par `prepareJoueur`, options d'un joueur qui découvre le jeu : français, échelle GUI auto, distance 10, souris et champ de vision par défaut, aucun shader, son coupé), lève `.claude/testing.flag` à la racine du dépôt, lance le client **caché et muet** par `heavy.sh` (`ONESHOT_TIMEOUT` 4 h par défaut, à rallonger si besoin), puis attend que le joueur soit en jeu (6 s de jeu pour charger le monde, puis le jeu se fige). Le tuto est visible, comme chez un joueur. Compte « Dev » (celui de `runClient`) au lieu de « Joueur » : `JOUEUR_NOM=Dev`. `arreter` passe par « Sauvegarder et quitter », attend la fin du processus, range le monde dans `run/joueur/archives/<partie>_<date>/` et baisse le drapeau. Un seul client joueur à la fois (verrou client de `heavy.sh`) ; pendant une partie, le worktree est occupé (pas de compilation).

**Joueur** : une seule commande, `bash mod/tools/joueur.sh <geste>` (liste complète et expliquée pour quelqu'un qui ne connaît pas le projet : `joueur.sh aide`). Elle envoie le geste, attend la fin, prend une capture et n'affiche **que** le chemin de l'image et « fait ». Plusieurs gestes en un appel s'enchaînent sans pause (`joueur.sh "clic 300 200" "attendre 0.2" "clic 340 200"`), utile pour un mini-jeu rapide. Gestes : `voir`, `clic [X Y] [maj|ctrl|alt]`, `clicdroit [X Y]`, `double X Y`, `survol X Y`, `molette [X Y] haut|bas [n]`, `glisser X1 Y1 X2 Y2 [droit] [maj|ctrl|alt] [en S] [images N]` (durée du glissé, touches tenues du début à la fin, N images `NNN-k.png` prises bouton tenu, par exemple pour voir la brosse agir), `maintenir [gauche|droit] S`, `viser X Y`, `regarder DX DY` (degrés, ou `10%` du champ de vision), `touche NOM… [pendant S]`, `ecrire texte`, `attendre S`.

- **Repère** : X Y sont des pixels de la capture (1280 × 720, la taille de la fenêtre ; autre taille : `JOUEUR_FENETRE=1920x1080` devant `demarrer`, nécessaire pour l'échelle 4 que Minecraft ramène à 3 en 1280 × 720). La capture est l'image du jeu, avec le pointeur de la souris dessiné par-dessus quand un menu est ouvert (une personne le voit ; il n'existe que dans le fichier).
- **Sans menu**, la souris tourne la tête, comme en jeu : `clic X Y` vise d'abord ce point de l'image puis clique ; `clic` seul clique sur ce que vise la croix. Le regard est calculé par la formule du jeu (sensibilité, `Entity.turn`) et passe par de vrais mouvements de souris.
- **Clavier** : les lettres sont prises par leur nom sur le clavier de ce PC (AZERTY : `touche Z` = avancer), les chiffres par la rangée du haut. F11 est refusé (plein écran = fenêtre visible).
- **Temps** : le jeu est **figé entre deux ordres**, client et serveur intégré (`JoueurHorloge` remplace `Util.timeSource` : ni tick, ni minuteur), il tourne pendant le geste et 1 s après, puis la capture est prise sur l'image figée. Tout ce qui compte avec `Util.getMillis()` s'arrête aussi (infobulles, double-clic, minuteurs du HUD et du tuto : les `System.currentTimeMillis()` du code client ont été remplacés par `Util.getMillis()` pour ça). **Nouveau code client : toujours `Util.getMillis()`, jamais `System.currentTimeMillis()`**, sinon un bandeau ou un minuteur file pendant que l'agent réfléchit. Restent en temps réel : ce qui lit `glfwGetTime` (`Blaze3D.getTime`, quelques animations vanilla) et le code des autres mods qui lirait l'horloge système.
- **Fenêtre cachée** : la fenêtre n'a jamais le focus et la souris n'est jamais capturée ; `JoueurDirect` répond à la place de GLFW : fenêtre active (`isWindowActive`), souris capturée simulée (`grabMouse`/`releaseMouse` sans mode curseur GLFW, d'où la tête qui tourne et le clic maintenu qui casse un bloc), touches tenues (`InputConstants.isKeyDown`, donc Maj-clic et Ctrl). Rien n'atteint le vrai curseur ni le clavier du PC. Échap ouvre le menu pause, comme chez un joueur.

**Journal d'arbitre**, jamais montré au joueur : `.claude/oneshot/tuto-refonte/parties/<partie>/journal.txt` (autre dossier : `JOUEUR_JOURNAUX`). Pour chaque appel : numéro de capture, heure, temps de jeu en ticks, gestes, écran et étape du tuto avant et après, position et regard ; pour chaque clic sur un menu, l'élément sous le curseur (bouton du mod par son libellé, panneau BlockUI, widget vanilla, case d'inventaire) et un verdict :

| Verdict | Méthode |
|---|---|
| `REFUSÉ` | l'événement `ScreenEvent.MouseButtonPressed.Pre` a été annulé (par un mod ; le tuto, lui, n'annule que les clics sur sa propre bulle) **et** l'image autour du clic (carré de 81 px) est identique avant et 0,45 s après |
| `ANNULÉ … mais l'écran a changé` | annulé mais quelque chose a bougé : typiquement le ✕, « Compris » ou le corps de la bulle du tuto, qui prennent le clic |
| `SANS EFFET` | ni annulé ni consommé par l'écran (`MouseButtonPressed.Post`), même écran, image identique autour du clic et partout |
| `SANS EFFET VISIBLE` | consommé par l'écran, mais aucune image ne change |
| `effet visible` | le reste (le pourcentage de pixels changés suit) |

Dans le monde : le bloc ou l'entité visé à chaque action (`InputEvent.InteractionKeyMappingTriggered`, annulée ou non), sinon « dans le vide ». Aussi : écrans ouverts et fermés, chat et barre d'action reçus, touches refusées. L'étape du tuto vient de `ArbitreTuto` : le tuto y branche sa description (`ArbitreTuto.brancher(() -> …)`), sans que l'outil dépende de ses classes ; un tuto réécrit n'a qu'à rappeler `brancher`.

Fichiers d'échange (`run/joueur/pilote/`) : `partie.txt` (écrit par l'arbitre), `ordre.txt` (écrit par `joueur.sh`, renommé d'un bloc), `reponse.txt`, `etat.txt`, `client.log`. Captures : `run/joueur/parties/<partie>/000.png` (entrée en jeu), `001.png`…

**Mesures et limites** (parties `preuve1` et `preuve2`, 2026-12-15) :

- Durée : `demarrer` ≈ 45 s (monde modèle déjà fait), un appel `joueur.sh` 2 à 5 s (geste + 1 s de jeu + capture), `reconnecter` ≈ 11 s, `arreter` ≈ 5 s. Un clic de menu dure environ 1,2 s de jeu : la main se pose 0,35 s sur la cible avant d'appuyer (l'infobulle et le survol sont déjà dessinés dans l'image « avant »), puis 0,45 s pour juger l'effet.
- Une touche tenue plus de 0,5 s se répète comme chez l'OS (`touche RETOUR pendant 2` efface un mot) ; avec Ctrl ou Alt tenu, aucune lettre n'est tapée (`touche CTRL+A` est un raccourci).
- **Caméra à l'épaule** (mod Shoulder Surfing, dans le pack) : `viser` calcule depuis la caméra, mais le jeu vise depuis les yeux du personnage. De près (moins de 5 blocs), le bloc visé peut être le voisin. Le joueur peut passer en première personne (`touche F5` deux fois : épaule → face → première personne) ; le journal donne toujours le bloc réellement visé.
- Le tuto ne refuse aucun clic destiné au jeu : un `REFUSÉ` ou un « ANNULÉ » hors de la bulle du tuto est un défaut à signaler. Un clic sur la bulle sort en « ANNULÉ … mais l'écran a changé » (elle change de côté ou se ferme) : l'événement n'a pas atteint l'écran, c'est voulu.
- Les notifications (progrès, recettes) et le chat sont figés en plein mouvement s'ils arrivent juste avant la capture ; un `attendre 2` les laisse finir.

## 4 quater. Terraformation : monde accidenté, mesures et captures

**L'outil de terraformation à la main** (vue aérienne, catalogue → Aménagements → Terraformation) : clic gauche tenu = la brosse agit (Aplanir : tout passe à la hauteur du premier clic, d'un coup, seul l'anneau autour se raccorde ; Lisser : chaque colonne va vers la moyenne de ses voisines), **Maj** à l'appui du clic = Lisser pour tout le geste ; `1` `2` = Aplanir, Lisser ; **Ctrl + molette**, flèches haut / bas ou `+` / `−` du pavé = taille (3 à 33, impaire) ; molette seule = zoom ; Ctrl+Z annuler, Ctrl+Y ou Ctrl+Maj+Z rétablir (par geste) ; Échap = quitter. Le clic droit rouvre le catalogue, il n'annule jamais un coup de pinceau. Pendant un geste, la colonne visée est celle où la souris coupe le plan horizontal du premier clic : un trou ou une faille se comble en cliquant sur son bord puis en glissant au-dessus.

**Gestes communs aux vues aériennes** (bâtiment, chemin, muraille, terrain ; table `client/build/GestesVue`) : le clic droit recule d'un cran dans ce qui est en prévisualisation (`client/build/ClicDroit`), puis ouvre le catalogue ; Ctrl+Z annule la dernière action et ne l'ouvre jamais. L'orientation donnée par le joueur (clic molette, ou clic droit glissé dans les murailles) est gardée dans `<dossier du jeu>/interregne/vue-aerienne.txt` (« lacet inclinaison »), pour toutes les vues et tous les mondes ; sans ce fichier, ou s'il est abîmé, nord en haut. Les captures UiShot l'ignorent ; `pilote_essai.sh` (sauf `GARDER_VUE=1`), `partie_finale.sh` et `joueur_arbitre.sh demarrer` l'effacent au départ. PlayDriver : `vue` dit l'orientation, `glisser … milieu` tourne la vue.

**Interdits de la brosse** (`terrain/RegleBrosse`, la même classe pour l'aperçu et le serveur) : les blocs d'un bâtiment debout et la colonne qui les touche, tout le plan d'un bâtiment en chantier, une route, un mur ou un bloc posé, une autre ville, la cité, un chunk pas chargé. L'aperçu les hachure en rouge avant le clic et dit lequel. Rien d'autre n'est refusé (demande de Duncan du 24/12/2026).

**Place nette à la fondation** (`terrain/TerritoireLisse`, calcul pur dans `Lissage`) : une fois le sol de l'hôtel de ville posé, disque plat de 32 blocs à sa hauteur, trous et mares bouchés, relief ramené dans un cône doux jusqu'à 78 blocs, tous les arbres abattus jusqu'à 76 ± 6, puis balayage de ce qui flotte. Réglages `territoirePlat` et `territoireRayon`. Le journal finit par une ligne « Territoire lissé : ville … » avec les comptes et les temps par tick.

**Rejouer un geste de joueur** : `bash ~/.claude/skills/oneshot/heavy.sh <étiquette> -- bash tools/pilote_essai.sh <monde> <ordres|main> <dossier d'images> [copie]` joue des ordres PlayDriver sur une copie d'un monde de `run/client/saves` (client `pilote1` caché) et garde la copie. Ordres utiles : `survol X Y` (souris sans clic, à faire avant un geste), `maintenir X Y ticks [droit] [nom]`, `glisser X1 Y1 X2 Y2 ticks [droit] [nom]`, `fps N` (moyenne, 1 % bas et pire image sur N ticks, plafond d'images levé), `say /fonder_ici` (commande d'op : fonde une ville là où l'on se tient, avec la vraie chaîne de fondation, même si le joueur en a déjà une).

**Touches, sorts et roulade** : les déroulés de `tools/essais_touches/` se jouent avec ce même script sur `SandboxV2` (une à trois minutes chacun) : `touches` (sorts, chiffres, Tab, chat, bouclier, selle, navire), `cheval` (ordres en selle), `epee` (épée avec et sans bouclier, pomme, arc, molette, cases vides), `kits` (sorts des kits d'arène, changement d'arme, barre d'action), `bascule` (touche tenue pendant qu'on monte, infobulles du donjon), `ecrans` (hutte, hôtel de ville), `champs` (enclume, créatif, mode construction), `bonus` (bonus de roulade de l'arbre), `kits_arene` (quatre builds à arme à deux mains pris à l'écran du guichet, leurs sorts un par un), `restes` (roulade dès l'appui, icône en selle, canon posé, Tab dans les écuries et les classes, épées hors du tag), `epees_table` (sorts posés à la souris sur les trois épées), `recherche` (saisie dans l'entrepôt), `consignes_arene` (écran de match du Feu et du Piège : objectif mortel pendant un événement, immunisé sur la trappe, noms des bonus, recettes, mort). Ils appuient sur les vraies touches (`tape <code GLFW> [ticks]`, `enfonce` / `relache`, `clicdroit on|off`), et l'ordre `sorts` écrit la case tenue, la barre avec ses touches et ses recharges, le sort en incantation et l'état de la roulade. À deux : `tools/partie_finale/roulade.txt` et `arene_kits.txt` (une partie d'arène entière, sur `Arene Hub` : guichetier, build équipé, mort, sorts, « Reprendre mon équipement » hors de la salle, sac rendu ; `CLIENTS=1` devant la joue avec Duncan seul) ; images/s : `tools/fpsbanc/roulade.txt`, et `roulade_marche.txt` en mouvement.

**Essais du lot playtest multi** : `tools/essais_multi/` (vue aérienne, casernes, mine et réparations, cité, éclair de la jungle ; la commande est en tête de chaque fichier) et, à deux joueurs, `MONDE=run/client/saves/SandboxV2 … tools/partie_finale.sh fichier tools/partie_finale/coups_assaut.txt` (coups en assaut entre deux villes). Une troupe d'assaut est invulnérable les 2 premières secondes où un joueur est près d'elle (MineColonies) : attendre avant de la frapper.

**Jouer le passage au niveau 2 du tuto** : dans une ville (`/fonder_ici` par exemple), `/interregne dev tuto niveau2` coche tout ce qui vient avant, sans récompense ; reste l'hôtel de ville à monter, puis « Ouvre la carte ». `/interregne dev tuto guerre` va jusqu'à la guerre.

**Carte du royaume** : `docs/carte-relief.md` (fond Diorama, ce qui est fermé, mesure).

**Mesurer le terrain d'un monde fermé** : `python -X utf8 tools/terrain_carte.py <dossier du monde> <x> <z> <rayon> [image.png] [--grille]` lit les régions et compte les colonnes seules (2 blocs ou plus au-dessus de leurs quatre voisines) et les feuilles sans tronc, dessine le relief, et avec `--grille` écrit les hauteurs. Les feuilles au bord du carré peuvent avoir leur tronc dehors.

Le sol automatique, le lissage du territoire et l'aperçu de pose se jugent sur un vrai relief : `tools/monde_accidente.sh` (Git Bash, depuis `mod/`, client fermé, sous `heavy.sh` pour un agent) fabrique tout lui-même, rien n'est supposé en place dans `run/`. **Ne pas modifier le script pendant qu'il tourne** : Bash le relit en cours de route.

| Commande | Ce qu'elle fait | Résultat |
|---|---|---|
| `bash tools/monde_accidente.sh` | monde `Terrain_accidente` (graine 20261221, `GRAINE=<n>` pour une autre), emplacements choisis par mesure du relief (`dev/TerrainAccidente`) | `run/client/saves/Terrain_accidente/interregne_terrain_accidente.txt` |
| `… avant` | ville fondée sur le plat, 7 poses sans préparer le sol, par le chemin serveur de la baguette, une à la fois (`dev/TerrainAvant`) | `Terrain_accidente_avant/terrain-avant-done.txt` et `terrain-avant-shots.txt` |
| `… essai` | monde `Essai_creatif` pour essayer en créatif : ville « Essai » de Dev, hôtel de ville niveau 2, entrepôt, deux résidences, bûcheron, ferme, restaurant, caserne et Relais finis, stock à l'entrepôt et 20 000 au trésor ; emplacements accidentés laissés nus (`dev/VilleEssai`). Publié par `publishSave` | `run/client/saves/Essai_creatif` |
| `… territoire` | ville fondée, lissage du territoire forcé et mesuré (`dev/TerritoireMesure`) | `Terrain_accidente_territoire/territoire-done.txt` |
| `… captures <dossier>` | RouteShot sur le monde « avant » : par emplacement 3 vues à hauteur d'yeux et 1 vue aérienne, 2 vues de la ville, 1 coupe de profil par bâtiment | `sol-<emplacement>-<vue>.png` |
| `… captures-territoire <dossier>` | RouteShot : 3 vues aériennes avant puis après le lissage (`/territoire_mesure` entre les deux) | `t8-avant-*.png`, `t8-apres-*.png` |
| `… captures-pose <dossier>` | l'aperçu de pose joué par PlayDriver (client `pilote1`) : fantôme de l'Entrepôt sur la pente forte vu des quatre côtés à 40 blocs, face avant à 15, 50 et 100 blocs (pente forte et forêt), emplacements `raide16` et `creux24` | `pose-*.png`, `pose-outbox.txt` |

**Emplacements** (centre d'un carré de 15 × 15, tous dans le premier territoire de la ville) : `plat`, `douce`, `forte`, `foret`, `rive`, `creux`, et pour la terraformation v2 `raide16` (16 blocs de dénivelé sur le carré : l'Entrepôt y lit 17 sur son emprise, la capture 7 de Duncan) et `creux24` (bord d'un trou de 25 blocs ; s'il porte moins de 6 troncs, des chênes y sont plantés par `/place feature`, et le journal le dit). Ces deux-là sont cherchés après les autres, qui ne bougent donc jamais ; `creux24` peut être à 72 blocs du plat au lieu de 56.

**Mesures par bâtiment** : `ControleBati` (commande d'op `/controlebati`, dans sa ville ; une ligne par bâtiment dans le chat et le journal, puis le total). De (a) à (f), un bâtiment bien posé donne 0 partout :

- (a) blocs du plan absents ou différents, cases d'air du plan prises par le terrain ; (b) colonnes de l'emprise sans sol dessous ; (c) pourtour où le terrain dépasse le sol du bâtiment ;
- (d) plus haute marche créée et (e) colonnes de la marge trop bougées : seulement si le terrain d'avant la pose a été lu (`ControleBati.avant`, ce que font les scénarios ; la commande ne les donne pas) ;
- (f) **terre nue en surface** : blocs de terre, terre stérile ou terre racinaire dont le dessus est à l'air ou sous une plante (ni sous un bloc plein, des feuilles, la neige ou l'eau), dans la boîte du plan (sauf là où le plan nomme lui-même de la terre) et sur le sol des 25 colonnes autour. Les bandeaux de deux bâtiments voisins se recouvrent : pour un total sans double compte, lire la mesure du territoire. `Mesure.sain()` ne l'exige pas encore.

**Mesures du territoire** : `terrain-avant-done.txt` donne la terre nue sur toutes les colonnes du territoire avant toute pose puis après les chantiers ; `territoire-done.txt` la donne avant et après le lissage (dont la part sur les colonnes que le lissage a changées), avec la plus haute marche créée par le lissage, les colonnes modifiées et le temps par tick. Pour ce compte, les chunks du territoire sont chargés d'office avant le lissage.

**Refus** : une pose refusée par le sol n'est pas un échec du scénario `terrain-avant` ; elle sort en ligne `REFUS <emplacement>` avec son diagnostic, et l'emplacement est photographié nu.

**Interrupteur de l'aperçu de pose** (client de dev seulement) : la propriété système `interregne.apercu`, posée au lancement (`-D`) ou en jeu par la commande client `/apercu_dev <jetons>` (PlayDriver : `say /apercu_dev v1,sansvoile`), `/apercu_dev` seule la vide. Jetons, séparés par des virgules : `v1` remet l'aperçu de la v1 (voile sur toute l'emprise, déblai sous le fantôme dans sa couleur vu à travers le sol, pas de fosse), avec `sansvoile`, `sanscreux` ou `sansterrain` (le relief au-dessus du sol futur coupé : la fosse dessinée) pour couper une couche à la fois : c'est le diagnostic de la capture 1 (conception 1.2) ; `sansporte` force le repli d'un plan sans porte trouvée (face du bloc de hutte) ; `journal` écrit une fois par seconde, pendant que la fosse est dessinée, l'état OpenGL réel trouvé juste avant elle et la taille du déblai (`grep -a "\[apercu_dev\] fosse"`). `/apercu_dev shaders true|false` allume Solas (premier `Solas*.zip` du dossier `shaderpacks`) ou coupe le shader, et réécrit `config/iris.properties` du client : toujours finir par `false`. Les ordres de T6 (diagnostic, quatre côtés, face avant, `raide16`, `creux24`, sans porte, deux images sous Solas) : `ORDRES=<fichier> bash tools/monde_accidente.sh captures-pose <dossier>` ; seules les images `pose-*` sont recopiées.

**Refaire les mêmes images après un changement** : les poses RouteShot du monde « avant » sont écrites par le scénario (`terrain-avant-shots.txt`) ; pour comparer à cadrage identique, garder ce fichier et le repasser tel quel (`shots=` de RouteShot). Les ordres de `captures-pose` sont écrits par la fonction `ordres_pose` du script (repères en tête de la fonction) ; `ORDRES=<fichier>` en passe d'autres, `ORDRES=main` n'en envoie aucun, pour chercher un cadrage à la main dans `run/client1/playdriver/inbox.txt`. Le champ de vision du client de test est large (96° en hauteur) : une caméra à plus de 10 blocs d'un mur rend le bâtiment minuscule.

## 4 quater. Routes et territoires des villes

Une route n'entre dans une ville que de sa frontière à sa porte. `routes/TerresRoutes` porte la règle, `routes/TerresVeille` la fait respecter quand une ville grandit (recul, détour, tunnel sous la ville, fermeture) et `routes/RouteMemoire` rend le terrain.

- JUnit : `./gradlew test --tests "*routes*"` (`TerresRoutesTest`, `TunnelVilleTest`).
- GameTests : `RouteTerresTests` (une route de chaque sorte, avec et sans murailles) et `RouteVeilleTests` (villes qui grandissent, caravane en route, redémarrage, embranchement, route de guerre du tuto). Ils se jouent sur `BancRoutes` : une plaine à eux, relue bloc par bloc avant et après.
- Images : `bash tools/routes_villes.sh captures <dossier>` crée le monde (terrain naturel, graine fixe), fait grandir une ville sur trois routes et photographie avant et après aux mêmes endroits, à hauteur de joueur. `bash tools/routes_villes.sh monde` s'arrête aux mondes `Routes_avant` et `Routes_apres`.

Une route enregistrée à la main par un test, sans chantier, n'a pas de mémoire du terrain : la veille l'ignore. Passer le `RouteBuilder` à `RouteRegistry.record` pour qu'elle la suive.

## 4 quinquies. Guerre : une bataille entière et ses preuves

`tools/guerre_simple.sh` joue une bataille entre deux villes sur un serveur dédié local. Il fabrique tout : monde neuf (graine fixe), deux villes sur relief naturel, mur, Académie, Archerie, caserne, garnison. Le monde bâti est gardé dans `run/guerre-simple/monde` ; `NEUF=1` le refait.

```bash
# sans client, environ 20 min : table des forces, positions, ticks
bash ~/.claude/skills/oneshot/heavy.sh "guerre réduit" -- bash tools/guerre_simple.sh reduit
# un ou deux clients cachés : en plus, les images du rassemblement, de la brèche et du repli
ONESHOT_TIMEOUT=5400 bash ~/.claude/skills/oneshot/heavy.sh "guerre images" -- bash tools/guerre_simple/clients.sh 2
# deux joueurs par les vrais écrans, environ 20 min : attaquer, se rendre, s'allier, piller, se venger, se battre
ONESHOT_TIMEOUT=7200 bash ~/.claude/skills/oneshot/heavy.sh "guerre à deux" -- bash tools/guerre_simple/clients.sh jeu
```

`jeu_a_deux.txt` joue Duncan (ville 1) et Luca (ville 2). `INTERACTIF=1` garde la séance ouverte après le déroulé : elle lit `run/guerre-simple/jeu_a_deux/suite.txt` jusqu'à une ligne `fin` ; `DEROULE=<fichier>` joue un autre déroulé. `DEROULE=tools/guerre_simple/redemarrage.txt` avec `reduit` arrête le serveur en plein assaut et vérifie que les gardes reprennent leurs rondes (environ 5 min). `DEROULE=tools/guerre_simple/absent.txt` avec `clients.sh 1` : le joueur est parti quand son attaque finit, et il l'apprend à son retour (environ 15 min). `DEROULE=tools/guerre_simple/repli.txt` avec `reduit` : combien de gardes se replient et combien arrivent, sans la table des forces (environ 6 min). `DEROULE=tools/guerre_simple/signaux_defense.txt` et `signaux_attaque.txt` avec `clients.sh 1` : les deux appels des gardes à hauteur de joueur, de chaque camp.

Par défaut 12 légionnaires et 8 archères de niveau 1 contre 8 légionnaires et 6 archères : `LEG`, `ARC`, `GARDES_LEG`, `GARDES_ARC`, `NIVEAU` changent cela. Avant la mesure, le banc relâche le terrain des deux villes et vérifie que celle visée n'est plus chargée : la bataille paie donc ce que le jeu paie pour charger son champ de bataille, et échoue s'il se charge mal. `TERRAIN=gardé` le tient chargé d'avance, comme si des joueurs y étaient : ses ticks ne disent rien du chargement. Le contrat de Minecraft (`run/server/eula.txt`) doit déjà être accepté : le script ne le fait pas. Un client demande 6 Go libres, deux en demandent 9.

Sorties dans `run/guerre-simple/<mode>/`, refaites à chaque passage (le script finit par leur liste datée) :

| Fichier | Contenu |
|---|---|
| `resultat.txt`, `deroule.log` | les PASS et FAIL, puis tout le déroulé |
| `mesure-troupes.txt`, `.csv` | la table des forces (mode réduit seulement) |
| `bataille-*.csv` | une ligne par seconde et par combattant : place, vie, état, durée sur place, distance au front |
| `bataille-*-resume.txt` | les moments de la bataille, les immobiles de plus de 15 s, les éparpillés à plus de 48 blocs du front |
| `ticks.txt`, `ticks.csv` | durée des ticks et temps réel entre deux fins de tick : 60 s sans bataille, le lancement seul, puis toute la bataille depuis l'ordre d'attaque ; dessous, chaque arrêt de plus de 100 ms avec son heure |
| `images/` | les prises des clients |

Les déroulés sont dans `tools/guerre_simple/*.txt` (ordres de `tools/partie_finale.py`, plus ceux décrits en tête de `pilote.py`).

Les mêmes outils à la main, sur n'importe quel monde de test (commandes de dev, absentes du jeu livré) :

```
/war mesure 1 2                   # table des forces dans releves/ : la ville 2 doit avoir Académie, Archerie et caserne ou tour
/war releve true                  # relève toutes les batailles qui suivent, dans releves/
/war banc fonder                  # deux villes sur un monde neuf ; « [banc] villes prêtes » au journal quand c'est fini
/war banc charger true            # garde les deux villes et la campagne entre elles chargées, même sans joueur
/war banc garnison 2 8 6 1        # 8 légionnaires et 6 archères de niveau 1 dans la ville 2
/war banc terrain 2                # dit si le terrain de la ville 2 est gardé ou froid (rien de chargé)
/war banc attaque 1 2 12 8 90      # 12 légionnaires et 8 archères attaquent par le chemin du jeu (marche, terrain, départ), là dans 90 s ; sans durée, tout de suite
/war banc gardes 2                 # gardes de la ville 2 : à un poste, en marche depuis la dernière demande
/war banc cadre Duncan breche     # ce joueur en spectateur devant : defense (les gardes), rassemblement (les troupes), breche, dedans (la brèche vue de la ville) ou repli
```

- **Table des forces** : de vrais duels en boîte fermée, au-dessus de la ville, 60 s par niveau, les deux camps soignés à chaque tick. « Coup » est le dégât avant l'armure, « perdu/coup » la vie vraiment ôtée, « cadence » les ticks entre deux coups (ou deux flèches), « écart » la dispersion des flèches dans l'unité de `AbstractArrow.shoot`. Les dernières lignes opposent des troupes de niveau 5 au contingent d'une alliée, dans une ville aux écoles de niveau 1.
- **Immobile** : resté dans 2 blocs sans coup donné ni reçu, sans bâtiment entamé à portée, et, pour un garde, à plus de 3 blocs du poste donné par la défense.
- **Front** : le milieu des troupes en vie ou la cible du moment, le plus proche des deux.
- **Ticks** : lire les deux mesures. La durée d'un tick ne contient pas ce que le serveur fait entre deux ticks (commande, paquets reçus, fin de chargement d'un terrain) ; l'écart entre deux fins de tick le contient, et vaut 50 ms quand tout va bien. Il contient aussi l'attente d'une machine chargée : comparer à la ligne « sans_bataille » du même passage. Sur terrain froid, cette ligne est celle d'un serveur sans ville éveillée.
- **Ticks et clients** : juger le mode réduit. Avec des clients, chaque image déplace une caméra, et les terrains qu'elle charge comptent dans la bataille.
- **Issue** : elle change d'un passage à l'autre, et peut-être aussi selon qu'un joueur est là ou non (MineColonies endort en partie une ville sans joueur). Un seul passage ne dit pas qui gagne.
- **« repli »** est la phase de repli de la défense ([defense-automatique.md](defense-automatique.md)) ; « entrée », le moment où le gros des troupes passe le mur. Une défense qui tient jusqu'au bout n'a pas de repli.

---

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
- Etat payable des interfaces à prix : chaque cible a une jumelle `-riche` (bourse factice de 500 000 Couronnes : boutons verts, prix en pièces) en plus de la cible à bourse vide : `boutique-achat-riche`, `boutique-<vendeur>-riche`, `services-<fenêtre>-riche`, `tir-libre-riche`. Une capture de boutique ou de service n'est « vérifiée » qu'avec les deux états. `screen=paiement-cite` photographie chaque fenêtre de paiement de la cité complétée par la Banque impériale (`-banque`), puis hors de portée (`-impossible`, et `ecurie-banque-frais` où seuls les frais manquent) ; y ajouter `liaison-banque`. Règle testée par `CitePurseTest` (JUnit) et `CitePaiementTests` (GameTests).

## RPG : sorts sur les armes, XP de colonie, montée de niveau

Index et règles : `docs/rpg.md`. Détail par lot : `docs/rpg-liaison.md`, `docs/rpg-xp.md`, `docs/rpg-niveau.md`.

- GameTests : ont besoin des lignes `gametest` des mods RPG (section 2) ; `./gradlew syncEnv` puis `./gradlew runGameTestServer`.
- UiShot de la Table de Liaison : `screen=liaison,liaison-riche,liaison-pleine,liaison-conflit,liaison-choix,liaison-vide,liaison-livre,liaison-hotbar` (et `liaison-hotbar-lance`, `-moitie`, `-epee`, `-bouclier`, `-arc`, `-hache`) ; l'écran d'origine de Spell Engine, pour comparer : `liaison-origine,liaison-origine-vide`.
- UiShot de l'écran de montée de niveau : `screen=niveau,niveau-plus3,niveau-double,niveau-badge,niveau-gaucher` (plus les instants de l'animation, `niveau-<secondes>`, listés dans `docs/rpg-niveau.md`).
- Ces cibles exigent un client où Spell Engine (`liaison*`) ou Pufferfish's Skills (`niveau*`) est chargé, ce qui est le cas du client de `syncEnv`. Toutes les échelles : `sizes=1553x1011@4,1553x1011@3,1553x1011@2,854x480@1`.

## Boutiques, raretés et jetons (cité impériale, B2c)

**Raretés.** La rareté de chaque objet vient de la data map `data/interregne/data_maps/item/rarete.json` (non communs seulement : un objet absent est commun). Elle est **générée**, jamais écrite à la main :

1. Corrections à la main, si besoin, dans `mod/tools/raretes/corrections.json` (elles gagnent toujours sur les règles de `RareteRegles`).
2. Build, puis UiShot avec `world=SandboxV2`, `screen=none` et `commands=interregne raretes generer` : le client de dev voit tous les objets du pack. La commande écrit la data map, `mod/docs/raretes/table.tsv` (une ligne par objet du registre : rareté, règle appliquée, prix, « douteux », « à classer ») et `mod/docs/raretes/resume.txt` (comptes par mod, liste des douteux et des objets à classer avec Duncan).
3. UiShot ne ferme pas le client après `done.txt` : arrête-le toi-même (seulement le client de ton dossier, jamais le démon Gradle).
4. Rebuild, puis `./gradlew test` : `RareteTableTest` vérifie que la table et la data map disent la même chose, `RareteDataMapTest` que la data map se lit (condition `neoforge:item_exists` sur chaque objet d'un autre mod que `minecraft` et `interregne`), `RareteReglesTest` les règles.
5. Les mods du pack absents du client de dev sont listés en tête de la table. Avant d'affirmer qu'ils n'ont pas d'objet, vérifie leur jar : `unzip -l <jar> | grep models/item` (0 ligne attendue).

Tests liés : `BoutiquesSansLegendaireTest` (aucune offre légendaire dans `cite_shops/`), `TraductionsBoutiquesTest` (aucun objet vendu sans nom `fr_fr` ; il lit les jars de `run/client/mods` et de `libs/`, donc `syncEnv` d'abord), `KirriJetonsConfigTest` (les trois `kirriscasino.json` du dépôt en jetons). GameTests : `JeuxTests` (10 Couronnes → 10 jetons → 10 Couronnes, l'HdV refuse les jetons), `ShopTests`, `ServicesTests` (lots, Tout vendre, rachat, une seule clé par vendeur).

**Cibles UiShot.**

- `boutique:<vendeur>` donne six captures : la boutique, `-riche`, `-categorie`, `-revente`, `-fiche` (un article sélectionné, sa fiche) et `-rachat` (bande de rachat remplie). Vendeurs à couvrir après un changement des écrans : `armurier`, `mage`, `enchanteur` (liste de livres), `apothicaire` (potions), `marchand_bazar` (sacs 3D), `forgeron` (services), `aubergiste`, `palefrenier` (le sellier), `croupier`, `maitre_archer`.
- `services` : l'HdV, `services-hdv-achat` et `services-hdv-vente`, chacun avec `-riche`, `-fiche` et `-rachat`.
- `casino` : le changeur en jetons (`casino-acheter`, `casino-encaisser`).
- `inventaire` (écran d'inventaire vanilla, objets de chaque rareté, survol du grappin : nom coloré et ligne « Rareté » dans l'infobulle) et `conteneur` (sac Sophisticated Backpacks, écran d'un autre mod : objets de chaque rareté rangés dans les cases du sac lui-même, souris hors des cases) : cadres de rareté dans les cases.
- Ces deux cibles passent le joueur en survie (sinon l'inventaire s'ouvre en créatif). Dès que le monde est chargé, UiShot rend le joueur **invulnérable** (et le fait réapparaître si la save l'a laissé mort), puis lui rend à la fin de la série son mode de jeu et son invulnérabilité d'origine : rien à préparer ni à réparer dans la save, même dans SandboxV2 et ses slimes. `creatif` fait de même pour le mode créatif.
- `done.txt` compte comme problème (ligne `!`) une capture où le joueur est mort (`DeathScreen`), et une capture de `hud`, `inventaire` ou `conteneur` qui ne montre pas l'écran attendu (`unexpected screen …`). Un « Layout problems: 0 » sur ces cibles veut donc dire que l'écran voulu est bien celui de l'image.
- `block:bank`, `block:market`, `tir` (`tir-libre`, `-occupe`, `-refus`, `-lance`, `tir-libre-riche`).

**Tailles.** `sizes=1553x1011@4,1553x1011@3,1553x1011@2,1024x768@3`. La dernière montre la disposition étroite (cadre de moins de 360 px, barre d'achat sous la grille) : `854x480@3` ne sert à rien, Minecraft y plafonne l'échelle à 2 et la capture retombe sur la disposition moyenne (ligne « (asked … ) » dans `done.txt`).

**Le jeton en main, au sol et dans l'inventaire.** `screen=hud,inventaire` avec ces commandes (le joueur regarde vers le bas, un tas de jetons à 2 blocs, une machine à sous de Kirri à côté) :

```properties
commands=item replace entity @p weapon.mainhand with interregne:jeton 32;execute as @p at @s run tp @s ~ ~ ~ ~ 25;execute as @p at @s rotated ~ 0 run summon item ^ ^ ^2 {Item:{id:"interregne:jeton",count:8},PickupDelay:32767};execute as @p at @s rotated ~ 0 run setblock ^1 ^ ^3 kirriscasino:slot_machine_gold
```

Le jeu réel (miser des jetons à une table de Kirri) reste un test à la main.
