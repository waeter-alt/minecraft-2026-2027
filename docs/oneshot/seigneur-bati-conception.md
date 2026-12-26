# Conception : seigneur-bati (26/12)

Référence : la fiche du chantier. Chemins Java relatifs à `mod/src/main/java/fr/kodistan/interregne/`. « Lu » = vu dans le code ou le jar ; « supposé » = à prouver en jeu.
Rien n'a été lancé pour écrire ce document.

## 0. Ce que la fiche ne permet pas telle quelle

| # | Point | Ce que fait le chantier en attendant |
|---|---|---|
| C1 | **Ctrl+Z contre la caméra, en AZERTY.** Ctrl est aussi la touche de course de la caméra (`BuildModeScreen.steer`, `keySprint`) et Z la fait avancer : Ctrl+Z = « avancer vite ». La fiche veut Ctrl+Z partout ET une caméra inchangée. | Ctrl déjà tenu, puis Z **enfoncé** = annuler, sans bouger la vue. Z déjà tenu, puis Ctrl = avancer vite, comme avant. Seul geste perdu : partir vite en appuyant sur Ctrl en premier. Le terrain, lui, reste tel quel (il fige la caméra sous Ctrl). |
| C2 | **Gestes d'aujourd'hui absents de la table** : F (miroir), flèches (décaler), Ctrl+↑↓ (hauteur), P, H, G, F5, Retour arrière, Maj+R. | Voir §2 : flèches et Ctrl+↑↓ gardées et listées (aucun autre moyen de régler la hauteur) ; F devient un bouton « Retourner » ; les autres partent. |
| C3 | **R11, « Solas inchangé ».** Atmospherics n'a qu'un fichier de réglages, lu avec ou sans shader : ses particules de brume passent aussi sous Solas. | Couper d'abord ce qui n'a pas d'effet sous Solas. Si un réglage nécessaire change Solas, le conditionner à « pas de shader » dans un mixin (§5), jamais livrer le changement en silence. |
| C4 | **Clic droit « dans toutes les vues ».** Au terrain il creuse. | Tranché par le manager : le terrain garde ses touches. |
| C5 | **R13, route automatique.** Une porte de route compte aujourd'hui comme porte (`gateCount()` = `withCrossings(...)`), donc une muraille neuve qui croise une route se bâtirait sans choix du joueur. | « Bâtir » attend une porte **du joueur** (`gates`), sauf si aucun pan libre ne peut en prendre une et qu'une porte de route existe. |

## 1. Découpage et ordre

Le socle passe d'abord ; ensuite A, B, C, D en parallèle (aucun fichier commun) ; E1 en parallèle, E2 à la fin.

| Tâche | Fichiers | Dépend de |
|---|---|---|
| 0. Socle des touches | neufs : `client/build/GestesVue.java`, `client/build/Historique.java` + leurs tests | rien |
| A. Bâtiments et chemins (R1, R2, R3) | `client/build/{BuildModeScreen,BuildMode,PathTool,PathClicks}.java`, `routes/{HandPaths,HandPath}.java`, `colony/RouteSite.java`, `client/dev/EcransShots.java`, tests liés | 0 |
| B. Muraille (R13, R3) | `client/walls/WallPlannerScreen.java`, `walls/{WallTrace,WallLayout}.java`, tests liés | 0 |
| C. Aide (R10) | `client/hut/{HelpScreen,HutNav}.java`, `client/catalogue/CatalogueIndex.java`, `building_info.json`, `lang` MineColonies, `client/dev/UiScenarios.java` | rien |
| D. Rendu (R11) | `mod/env/config/`, `launcher/pack/config/`, `launcher/pack/index.toml`, au besoin un mixin client | rien |
| E1. Objet : branchement | neuf : `client/SceptreModele.java` ; `mixin/client/BuildToolNameMixin.java` | rien |
| E2. Objet : textes | §6 ; touche `RegleBaguette`, le tuto, `docs/tutoriel.md` | A, B, C |

`interregne.mixins.json` n'est écrit que par D, et seulement si le mixin est nécessaire.

## 2. Une seule table de touches (R3)

`GestesVue` (Java pur, testable) : une énumération des gestes, et pour chaque vue (`BATIMENT`, `CHEMIN`, `MURAILLE`, `TERRAIN`) et chaque état la liste {touches affichées, effet}. Les deux cartes d'aide (`BuildModeScreen.helpRows`, la liste `help` de `WallPlannerScreen`) la lisent au lieu d'écrire leurs lignes. Le terrain y est recopié **à l'identique**.

`Historique<T>` : deux piles d'états immuables, `noter`, `annuler`, `retablir`, `vider` ; un nouveau geste vide le rétablissement ; 50 états au plus.

| Geste | Bâtiment | Chemin | Muraille | Terrain (inchangé) |
|---|---|---|---|---|
| Clic gauche | poser ; reprendre le fantôme posé | début, fin de segment | tour, fermer, porte | façonner, élever |
| Clic droit | fantôme posé : le reprendre ; fantôme en main : le lâcher | retirer le dernier segment ; sinon rien | la tour ou la porte visée, sinon le dernier élément | creuser |
| Ctrl+Z / Ctrl+Y | position, rotation, variante, miroir, lâcher | segments | tours, fermeture, portes | geste (serveur) |
| 1, 2, 3 | variante | sans objet, non listé | pas 1, 2, 3 (remplace G) | mode |
| R | tourner | sans objet | sans objet | sans objet |
| Entrée | construire | valider | bâtir, si le bouton est vert | sans objet |
| Tab | catalogue | catalogue | catalogue | catalogue |
| Échap | posé → en main → quitter | segment ouvert → tout effacer → quitter | choix lâché → pas précédent → quitter | quitter |
| Flèches, Ctrl+↑↓ | décaler, hauteur (fantôme posé) | sans objet | sans objet | taille (↑↓) |

Règles d'implémentation :
- **Lettres lues par le nom de la touche**, comme `BuildModeScreen.touche` (à déplacer dans `GestesVue`). La muraille teste aujourd'hui `KEY_Z` ou `KEY_W` : en QWERTY, Ctrl+W annule aussi. Les chiffres restent des positions physiques (AZERTY sans Maj), comme au terrain.
- **C1** : n'agir que sur l'appui, pas sur la répétition de la touche (garder l'ensemble des touches tenues dans `keyPressed`/`keyReleased`) ; la touche consommée est ignorée par `steer` jusqu'à son relâchement. Même règle dans la muraille.
- **Fantôme lâché** : nouvel état « mains vides » de `BuildMode`. Aujourd'hui `!hasBuilding()` affiche « Chargement du plan… » : distinguer les deux, sinon la vue semble bloquée. Plaque : « Choisis un bâtiment (Tab) ». Ctrl+Z rend le fantôme. Vue du chantier qui monte : clic droit sans effet.
- **Camp et navire** (`forSupplies`) : pas de catalogue, donc ni Tab ni lâcher ; clic droit sur le camp posé = le reprendre.
- **Plus de trois variantes** : 1, 2, 3 prennent les trois premières ; les boutons `<` `>` restent pour les autres. Une touche sans variante derrière ne fait rien.
- **Miroir** : bouton « Retourner » dans la carte, à côté des variantes ; la touche F part.
- **H** : le repli reste sur ses boutons. Côté muraille, H bascule entre chiffres et commandes : le remplacer par un tiroir cliquable « Raccourcis », même mot que la vue bâtiments. **F5** : vérifier que `ClientRoads` et l'ouverture de l'écran suffisent à rafraîchir le terrain (`WallPlanner.forgetTerrain`), sinon l'appeler à l'ouverture.
- **Muraille, clic droit** : garder la distinction clic / glissé (`DRAG_SLOP`), le glissé pivote toujours. `WallTrace` gagne `remove(int)` (2 tours au moins en tracé ouvert fini, 3 en fermé, sinon rouvrir le tracé) et `etat()` / `reprendre(etat)`. L'état d'historique contient points, fermé, fini **et** portes ; un glissé de tour ne note qu'un état, à l'appui.
- **Muraille, Échap** : `onClose` renvoie à la page Murailles ; ne pas la court-circuiter. Le tracé non envoyé d'une muraille neuve n'est pas conservé aujourd'hui : au pas 1 avec des tours, Échap efface d'abord (Ctrl+Z le rend), puis quitte, comme au chemin.
- **Muraille, Tab** : ouvrir `CatalogueScreen` avec le planificateur pour parent ; vérifier que le retour rend le tracé.
- Ligne du bas du tuto (`keysLine`) : ne parle que de la caméra et de R, inchangée.

## 3. Chemins (R1, R2)

Lu : `HandPaths.onBuild` valide, fait payer, puis `RouteSite.launch` étale la pose sur `HandPath.seconds` (10 à 60 s). `RouteSite` sert aussi à `ImperialRoutes`, `AllianceRoad`, `WarRoad`, `RoadUpgrade`, `PosteCommercialBlock`, `RouteCite` : **leur comportement ne change pas**.

- `RouteSite.poser(level, travail, onDone)` : même classe, mode discret. 10 ticks (0,5 s), ni barre, ni blocs volants, ni enclume, ni cloche ; un son de pose et une bouffée de particules à la fin. On garde ce qui protège : `CiteGarde`, `liftPlayersAt`, tickets de chunks, `finishNow` à l'arrêt du serveur, `abandon` pour les GameTests.
- Pourquoi 10 ticks et pas un seul : 320 cases sur 3 de large, plus des arbres entiers abattus (`TreeFelling`), avec mise à jour des voisins. Tout dans un tick fige le serveur intégré, donc l'image. Le constructeur impose aujourd'hui 20 ticks au moins : ne lever ce plancher que pour ce mode.
- Le verrou `BUILDING` et son refus « Un chemin est déjà en chantier » : gardés le temps des 10 ticks. Libérer la clé si la pose échoue.
- Message : « Chemin posé, payé … » au lieu de « Chantier du chemin : 18 s ». `HandPath.seconds` et son test partent ; `EcransShots` ligne 102 suit.
- Prix (`BuildCosts.forPath`), paiement et refus : aucune ligne touchée. `Tutorial.onChemin` reste au même endroit.
- La vue reste : `BuildModeScreen.confirm` ne ferme déjà pas l'écran pour un chemin.
- R2 : `mouseClicked` bouton 1 → `PathTool.undo()` si `forPath()`, et toujours `return true` : sans segment, rien ne s'ouvre. `PathClicks.undo` fait déjà le bon travail. Le bouton « Retirer le segment » du bas reste.

## 4. Première porte de la muraille (R13)

Lu : à la fin du tracé, `finDuTrace()` appelle `WallLayout.bestGate` et passe au pas 3. C'est la seule pose d'office côté joueur.

- `finDuTrace()` : tracé fermé sans porte du joueur → `gateMode = true`, rien n'est posé. Tracé ouvert → pas 3 sans porte (aucune n'est exigée).
- `aimGate` fait déjà suivre la souris et le clic pose. Mais `gateSpot` n'accroche qu'à environ 3 blocs du mur (distance au carré < 10) : vue de haut, le joueur ne verra rien. Tant qu'aucune porte n'est posée, viser le pan possible le plus proche de la souris (portée large) et **éclairer les pans possibles**. Pas d'accroche élargie pour les portes suivantes, qui se paient.
- Raison sous le bouton gris : `gates.isEmpty()` au lieu de `gateCount() == 0` (C5). `etapeTuto` et `renderFil` suivent la même règle. Les textes « Clique un pan droit… » et `SANS_PORTE_ICI` existent.
- « Entourer ma ville » ferme le tracé : il passe par la même règle.
- Muraille existante : `adopt()` met `wasDone = true` et `gateMode = false`, donc `finDuTrace` n'est pas rappelé. Rouvrir puis refermer son tracé garde ses portes (`gates` non vide). La règle C5 ne vaut que si `existing == null`.
- `chemin()` et `versLaRivale()` ne servaient qu'au choix automatique : retirés, avec la surcharge longue de `bestGate` et ses tests. La version courte reste pour les captures de dev (lignes 576, 618, 636).
- Captures : `maq-mur-porte-seule` devient « la porte suit la souris » ; corriger `outils-de-test-cibles.md`.
- Serveur inchangé : il ajoute seul les portes des routes (`Walls`, `accommodement.gates()`).

## 5. Voile bleuté (R11)

Cause probable, lue dans les jars, **à prouver en jeu** :
- Distant Horizons (`enableVanillaFog = false`) repousse le brouillard du jeu à l'infini en fin de `FogRenderer.setupFog`.
- Atmospherics 2.6.5 (`BackgroundRendererMixin`) réécrit début et fin au même endroit, avec ses valeurs par biome : plaine 15 → 350 blocs, océan 15 → 250, couleur `#20AFFF`. S'il passe après, les chunks chargés sont voilés en turquoise et les LOD non : exactement `screen-4`.
- `airHazeEnabled`, seul suspect nommé par la fiche, ne commande que des particules de brume : le couper seul ne suffira sans doute pas.

Son fichier est `config/ambientfog/biome_fog.json` (pas « atmospherics »). Absent de `mod/env/config` et de `launcher/pack/config` : chaque joueur a les valeurs d'usine.

Essais, un seul changement à la fois, même monde, même point de vue, sans shader :

| Essai | Changement |
|---|---|
| T0 | rien (référence, le voile doit être là) |
| T1 | `masterEnabled = false` (tout Atmospherics) |
| T2 | `airHazeEnabled = false` seul |
| T3 | brouillard des biomes seul repoussé (`startDistance`, `endDistance` et leurs versions de nuit) |
| T4 | `haze.enabled = false` seul (global et par biome) |
| T5 | `enableDhFog = false` seul (le lointain) |

Solution préférée : le plus petit jeu de réglages qui enlève le voile en gardant ciel, nuages et étoiles d'Atmospherics. Attention, la nuit et la pluie ont leurs propres distances (`night*Distance`, `weather`, `sandstormWeather`) : un réglage de midi peut laisser le voile sous la pluie. Vérifier aussi que le mod ne réécrit pas le fichier au lancement.
Repli si les réglages ne suffisent pas ou changent Solas : un mixin client qui rend la main à Distant Horizons quand aucun shader n'est actif et que la caméra n'est ni dans l'eau, ni dans la lave, ni dans la neige poudreuse, ni aveuglée, ni au Nether.

Livraison : même fichier dans `mod/env/config/ambientfog/` et `launcher/pack/config/ambientfog/`, puis `launcher/scripts/refresh-index.ps1`, dans la branche seulement. `DistantHorizons.toml` a aujourd'hui les mêmes valeurs des deux côtés (seules les fins de ligne diffèrent) : toute modification se fait dans les deux. Mettre à jour `mod/docs/distant-horizons.md`.

## 6. Sceptre de bâtisseur (R12)

- **Identifiant gardé** : `structurize:sceptergold`. Nom : `BuildToolNameMixin` rend « Sceptre de bâtisseur ».
- **Modèle** : `sceptre_batisseur.json` et `.png` sont déjà dans `assets/interregne`, la source dans `art/sceptre/`. Aucun agent n'y touche. Branchement dans `client/SceptreModele.java` : `ModelEvent.RegisterAdditional` charge `interregne:item/sceptre_batisseur` en autonome, `ModelEvent.ModifyBakingResult` le met à la place de `structurize:sceptergold#inventory`. Précédents : `ShopRenderers.onModels`, `BatClientParts.standInModel`. Modèle absent : on garde l'ancien et on l'écrit dans le journal.
- Pourquoi pas un fichier `assets/structurize/...` dans notre jar : l'ordre entre mods pour une même ressource n'est pas garanti (déjà constaté pour le nom).
- Un seul remplacement couvre inventaire, mains, sol, cadre, autre joueur, et les icônes du tuto et du catalogue qui dessinent l'objet.
- **Textes joueur à changer** : `RegleBaguette` (« Tu ne peux pas utiliser le sceptre de bâtisseur en dehors de ta ville », seul le nom change), `conseils/Cartes.java` (133, 240, 624, 625), `conseils/Monde.java` (25, 26), `tutorial/Tutorial.java` (1255), `client/dev/MaquetteCarte.java`, et leurs tests (`RegleBaguetteTest`, `CartesConsigneTest`, `ConseilsChoixTest`). « Le sceptre » suffit après la première mention.
- **« Outil de construction »** : le fichier de langue MineColonies (fr) l'emploie dans une trentaine de textes. Changer ceux qu'un joueur peut encore lire (réglage des limites, camp, avertissement de pose, progrès) ; les quêtes MineColonies seulement si elles s'affichent encore, à vérifier.
- **Homonyme** : `SettingsScreen` ligne 238 dit « Clic droit avec le sceptre sur les blocs à garder » pour un autre outil (gardes MineColonies). Le renommer dans cette phrase d'après le vrai nom de l'objet.
- Ne pas toucher : « baguette » magique (sorts, Table de Liaison), le pain, `baguette_de_niveau`, les noms de classes et de faits internes.
- **Baguette de niveau** : elle existe toujours (`war/WarItems.java`), dans un onglet créatif. Aucune recette trouvée par recherche de l'identifiant ; un joueur en survie ne l'aurait donc pas. À confirmer en jeu, sans y toucher.
- Test : aucune chaîne littérale de `client/`, `tutorial/` ni des langues ne contient « baguette de construction ».

## 7. Aide des huttes (R10)

Lu : `HelpScreen` affiche les clés `com.minecolonies.coremod.info.<hutte>.N`. Notre langue n'en redéfinit que 54, pour 19 huttes ; les 144 viennent du jar MineColonies. Aucune de nos huttes (banque, dépôt, relais, mine à couronnes, écurie) n'a d'aide.

- **Source** : `assets/interregne/building_info.json`, déjà lu par `CatalogueIndex` et qui a une description par bâtiment. On y ajoute `"aide": {"role", "besoin", "niveau"}` ou `"aide": false`. `HelpScreen` et `HutNav` ne lisent plus les clés MineColonies ; les 54 clés de notre langue partent.
- Trois paragraphes courts : à quoi elle sert, ce qu'il lui faut, ce qu'apporte le niveau suivant. Ne pas recopier la description du catalogue ni la colonne de droite de la fiche.
- **Liste** : `BuildingUnlocks.rules()`, y compris `barrackstower` ; plus les huttes masquées du catalogue si leur fiche s'ouvre encore.
- **Où vérifier** : `Yields` (vitesse et production par niveau ; les gardes gardent le rythme d'origine), `BuildCosts`, `TownHallCap`, `CrateRequirements`, `Config`, chaque `*Body` de `client/hut`, `BuildingUnlocks`, puis le jar MineColonies pour ce qu'on n'a pas changé. La recherche de l'Université et les Bâtisseurs n'existent plus tels quels : méfiance envers tout texte repris.
- Les valeurs réglables (`Config`) se disent sans chiffre, ou se lisent dans la config ; pas de nombre figé dans le texte.
- **Preuve écrite** : `docs/oneshot/seigneur-bati-aide-preuves.md`, une ligne par affirmation : hutte, phrase, fichier et ligne. Une phrase sans preuve est coupée.
- **Test** `AideHuttesTest` : chaque hutte de `BuildingUnlocks.rules()` a une aide complète ou `false` ; aucun texte ne contient « colonie », « citoyen », « baguette » ni « bâtisseur » hors nom du sceptre.
- **Captures** : cible UiShot `aide:<type|all>` qui ouvre la page sans que le bâtiment existe dans la ville si possible, sinon un monde où les huttes sont posées par commande. `building:all` ne prend que les bâtiments présents.

## 8. Preuves par critère

| Critère | Automatique | Joué ou capturé |
|---|---|---|
| 1 R1 | GameTest : `RouteSite.poser` sur un pré, tout est posé en moins de 20 ticks, aucun chantier restant, `onDone` une fois ; une route commerciale garde sa durée ; `finishNow` en cours de pose termine | PlayDriver : chemin proche de 320 blocs, avec arbres ; durée serveur et temps d'image max relevés à la pose |
| 2 R2 | `PathClicksTest` | PlayDriver : 3 segments, 4 clics droits, le catalogue ne s'ouvre pas |
| 3 R3 | `GestesVueTest` (chaque geste a un effet ou est déclaré sans objet, lettres AZERTY et QWERTY), `HistoriqueTest`, `WallTraceTest` | tableau vue × geste rempli par PlayDriver, dont Ctrl puis Z et Z puis Ctrl ; joueur naïf : le pilote |
| 4 R10 | `AideHuttesTest` | une capture par page, tableau de preuves |
| 5 R11 | aucune | T0 à T5, puis avant / après à midi, au coucher, la nuit, sous la pluie ; mêmes vues avec Solas ; sous l'eau |
| 6 R12 | test des textes ; JUnit du nom | captures 1re et 3e personne, deux mains, sol, cadre, inventaire, second client qui le voit |
| 7 R13 | tests de la règle « porte du joueur attendue », extraite en méthode pure | trois tracés : à la main, « Entourer ma ville », avec route traversée ; plus une muraille existante rouverte, portes identiques |
| 8 | build, JUnit, GameTests ×3, `checkEnv` | FPS, textes par Fable, tuto rejoué : le pilote |
| 9 | aucune | contre-visite : le pilote |

Pause à 19 h 30 locale : rien de lourd qui ne puisse finir avant 19 h 15. Ce qui n'est pas joué avant est écrit « non prouvé ».

## 9. Risques

1. **AZERTY et course** (C1) : le piège le plus probable pour Duncan, qui joue en AZERTY. À jouer dans les deux ordres.
2. **Clic droit destructeur en muraille** : un glissé trop court retire une tour. Ctrl+Z la rend ; `DRAG_SLOP` inchangé.
3. **`WallPlannerScreen` fait 3 200 lignes** avec un état dispersé (`selected`, `dragging`, `heldGate`, `retouche`) : reprendre un état de l'historique doit remettre tout cela à zéro.
4. **Pose rapide** : lumière et maillage côté client peuvent coûter plus que la pose. Si l'image fige, étaler jusqu'à 20 ticks, pas au-delà d'une seconde.
5. **`RouteSite` partagé** : un mode discret mal isolé rendrait muettes les routes de guerre. Le GameTest de non-régression est obligatoire.
6. **Atmospherics** réécrit peut-être sa config (version 43, copies automatiques) : la relire après un lancement.
7. **Aide** : une cinquantaine de textes à vérifier dans le code. C'est le plus gros volume ; mieux vaut `false` qu'une phrase supposée.
