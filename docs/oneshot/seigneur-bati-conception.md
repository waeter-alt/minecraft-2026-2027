# Conception : seigneur-bati (26/12, révisée après critique)

Référence : la fiche du chantier. Chemins Java relatifs à `mod/src/main/java/fr/kodistan/interregne/`. « Lu » = vu dans le code ou le jar ; « supposé » = à prouver en jeu.
Rien n'a été lancé pour écrire ce document. Le sort de chaque critique est au §10.

## 0. Ce que la fiche ne permet pas telle quelle

| # | Point | Ce que fait le chantier en attendant |
|---|---|---|
| C1 | **Ctrl+Z contre la caméra, en AZERTY.** Ctrl est aussi la touche de course de la caméra (`BuildModeScreen.steer`, `keySprint`) et Z la fait avancer : Ctrl+Z = « avancer vite ». La fiche veut Ctrl+Z partout ET une caméra inchangée. | Ctrl déjà tenu, puis Z **enfoncé** = annuler, sans bouger la vue. Z déjà tenu, puis Ctrl = avancer vite, comme avant. Seul geste perdu : partir vite en appuyant sur Ctrl en premier. Le terrain, lui, reste tel quel (il fige la caméra sous Ctrl). |
| C2 | **Gestes d'aujourd'hui absents de la table** : F (miroir), flèches (décaler), Ctrl+↑↓ (hauteur), P, H, G, F5, Retour arrière, Maj+R. | Voir §2 : flèches et Ctrl+↑↓ gardées et listées (aucun autre moyen de régler la hauteur) ; F devient un bouton « Retourner » ; les autres partent (P et H restent au terrain, C6). |
| C3 | **R11, « Solas inchangé ».** Atmospherics n'a qu'un fichier de réglages, lu avec ou sans shader : ses particules de brume passent aussi sous Solas. | Couper d'abord ce qui n'a pas d'effet sous Solas. Si un réglage nécessaire change Solas, le conditionner à « pas de shader » dans un mixin (§5), jamais livrer le changement en silence. |
| C4 | **Clic droit « dans toutes les vues ».** Au terrain il creuse. | Tranché par le manager : le terrain garde ses touches. |
| C5 | **R13, route automatique.** Une porte de route compte aujourd'hui comme porte (`gateCount()` = `withCrossings(...)`), donc une muraille neuve qui croise une route se bâtirait sans choix du joueur. | « Bâtir » attend une porte **du joueur** (`gates`). Exception : une porte de route existe et aucun pan ne peut plus prendre celle du joueur, **calculé comme la visée** (§4). Sinon « Bâtir » resterait gris pour toujours sur une muraille qui se bâtit aujourd'hui. |
| C6 | **« Les touches du terrain ne changent pas » contre « les autres sont retirées ».** P (tracer un chemin) et H (replier la carte) agissent aussi au terrain. | Au terrain, P et H restent. H, absente de la carte, y est ajoutée. Tab n'y fait rien aujourd'hui (`switchVariant` sans bâtiment) : elle ouvre le catalogue, comme partout. P et H partent des autres vues. Question posée à Duncan. |

## 1. Découpage et ordre

Neuf tâches. Deux tâches qui peuvent tourner en même temps n'ont aucun fichier commun.

| Tâche | Fichiers | Dépend de |
|---|---|---|
| `socle-touches` | neufs : `client/build/{GestesVue,Historique}.java`, leurs tests | rien |
| `chemin-instantane` (R1) | `routes/{HandPaths,HandPath}.java`, `colony/RouteSite.java`, `client/dev/EcransShots.java`, `dev/gametest/HandPathTests.java`, `HandPathTest` | rien |
| `vues-batiment-chemin` (R2, R3) | `client/build/{BuildModeScreen,BuildMode,PathTool,PathClicks}.java`, `PathClicksTest` | socle |
| `muraille` (R13, R3) | `client/walls/WallPlannerScreen.java`, `walls/{WallTrace,WallLayout}.java`, tests de `walls/` | socle |
| `aide-mecanique` (R10) | `client/hut/{HelpScreen,HutNav}.java`, `client/catalogue/CatalogueIndex.java`, `lang` MineColonies (54 clés retirées), `client/dev/UiScenarios.java`, `AideHuttesTest` | rien |
| `aide-textes` (R10) | `building_info.json`, `docs/oneshot/seigneur-bati-aide-preuves.md` | aide-mecanique |
| `rendu` (R11) | `mod/env/config/ambientfog/`, `launcher/pack/config/ambientfog/`, `DistantHorizons.toml` des deux côtés, index du pack, `mod/docs/distant-horizons.md`, au besoin un mixin client et `interregne.mixins.json` | rien |
| `objet-modele` (R12) | neuf : `client/SceptreModele.java` ; `mixin/client/BuildToolNameMixin.java` | rien |
| `objet-textes` (R12) | §6, `docs/tutoriel.md`, `docs/outils-de-test-cibles.md` | vues, muraille, aide-mecanique |

- `outils-de-test-cibles.md` décrit des cibles de trois tâches parallèles (`chemin`, `maq-mur-porte-seule`, `aide:`). Un seul écrivain : `objet-textes`, qui y porte les trois. Chaque tâche lui laisse la phrase exacte dans son message de commit.
- `CatalogueScreen` n'est touché par personne : le brouillon de la muraille vit dans `WallPlannerScreen` (§2).
- **Un seul client par dossier de jeu.** `run/client`, `run/joueur` et `run/gametest` sont partagés par les tâches parallèles, et le verrou laisse passer deux tâches lourdes. Avant de lancer : `mkdir mod/run/<dossier>.occupe` ; s'il existe, attendre ; `rmdir` à la fin, même en cas d'échec.

## 2. Une seule table de touches (R3)

`GestesVue` (Java pur, testable) : une énumération des gestes, et pour chaque vue (`BATIMENT`, `CHEMIN`, `MURAILLE`, `TERRAIN`) et chaque état la liste {touches affichées, effet}. Les deux cartes d'aide (`BuildModeScreen.helpRows`, la liste `help` de `WallPlannerScreen`) la lisent au lieu d'écrire leurs lignes. Le terrain y est recopié tel quel, avec en plus H et Tab (C6).

`Historique<T>` : deux piles d'états immuables, `noter`, `annuler`, `retablir`, `vider` ; un nouveau geste vide le rétablissement ; 50 états au plus.

| Geste | Bâtiment | Chemin | Muraille | Terrain |
|---|---|---|---|---|
| Clic gauche | poser ; reprendre le fantôme posé | début, fin de segment | tour, fermer, porte | façonner |
| Clic droit (R31) | fantôme posé : le reprendre ; fantôme en main : le lâcher et ouvrir le catalogue ; sinon catalogue | retirer le dernier point ; sinon catalogue | la tour ou la porte visée, sinon la dernière étape ; sinon catalogue | catalogue |
| Ctrl+Z / Ctrl+Y | position, rotation, variante, miroir, lâcher | segments | tours, fermeture, portes | geste (serveur) |
| 1, 2, 3 | variante | sans objet, non listé | pas 1, 2, 3 (remplace G) | 1, 2 : Aplanir, Lisser (R30) |
| R | tourner | sans objet | sans objet | sans objet |
| Entrée | construire | valider | bâtir, si le bouton est vert | sans objet |
| Tab | catalogue | catalogue | catalogue, brouillon gardé | catalogue (neuf : la touche n'y faisait rien) |
| P, H | retirées | retirées | H retirée | inchangées : chemin, replier la carte |
| Échap | posé → en main → quitter | segment ouvert → tout effacer → quitter | choix lâché → pas précédent → quitter | quitter |
| Flèches, Ctrl+↑↓ | décaler, hauteur (fantôme posé) | sans objet | sans objet | taille (↑↓) |

Règles d'implémentation :
- **Lettres lues par le nom de la touche**, comme `BuildModeScreen.touche` (à déplacer dans `GestesVue`). La muraille teste aujourd'hui `KEY_Z` ou `KEY_W` : en QWERTY, Ctrl+W annule aussi. Les chiffres restent des positions physiques (AZERTY sans Maj), comme au terrain.
- **C1**, pour Ctrl+Z et Ctrl+Y **seulement** : une action par appui, pas par répétition. Les autres touches gardent leur répétition (R, flèches), et `BancFps` appelle `keyPressed(R)` en boucle sans relâchement : une règle générale fausserait la mesure.
  - Ctrl se lit dans `modifiers`, pas dans `hasControlDown()`, dans les deux écrans.
  - L'ensemble des touches tenues est amorcé dans `init()` avec les touches déjà enfoncées (`isKeyDown`) : ouvrir la vue en marchant puis appuyer sur Ctrl n'annule rien. Il est vidé dans `removed()`.
  - La touche consommée est ignorée par `steer` tant que `isKeyDown` est vrai. À chaque image, toute touche que `isKeyDown` dit relâchée quitte l'ensemble : un relâchement perdu (catalogue, Alt+Tab, écran du serveur) ne laisse pas « avancer » morte.
- **Vidage de l'historique.** Ctrl+Z ne revient jamais sur ce qui est validé.

  | Vue | `vider()` |
  |---|---|
  | Bâtiment | `begin`, `beginPath`, `beginTerra`, `openSupplies`, `regarder` (l'ordre est parti), `reprendre` (« Poser encore », refus), `end` |
  | Chemin | `PathTool.reset()` et `PathTool.send()`. Si un refus rend le tracé (`refuse()`), l'historique reste vide : le clic droit retire les segments rendus, Ctrl+Z ne fait rien |
  | Muraille | `adopt()`, donc à chaque muraille renvoyée par le serveur |

  Sans le vidage de `send()`, Ctrl+Z puis Entrée ferait payer deux fois le même chemin : le serveur accepte un sol déjà en chemin (`HandPath.analyse`). Ouvrir puis fermer le catalogue garde l'historique. « Tout effacer » (Échap) est un geste comme un autre : il se note, donc s'annule.
- **Muraille en chantier** (`building()`) : Ctrl+Z, Ctrl+Y, 1, 2, 3, Entrée et le clic droit ne font rien ; `keyPressed` n'a pas cette garde aujourd'hui. Le glissé droit pivote toujours.
- **Fantôme lâché** : nouvel état « mains vides » de `BuildMode`. Aujourd'hui `!hasBuilding()` affiche « Chargement du plan… » : distinguer les deux, sinon la vue semble bloquée. Plaque : « Choisis un bâtiment (Tab) ». Ctrl+Z rend le fantôme. Vue du chantier qui monte : clic droit sans effet.
- **Camp et navire** (`forSupplies`) : pas de catalogue, donc ni Tab ni lâcher ; clic droit sur le camp posé = le reprendre.
- **Plus de trois variantes** : 1, 2, 3 prennent les trois premières ; les boutons `<` `>` restent pour les autres. Une touche sans variante derrière ne fait rien.
- **Miroir** : bouton « Retourner » dans la carte, à côté des variantes ; la touche F part.
- **H** : le repli reste sur ses boutons. Côté muraille, H bascule entre chiffres et commandes : le remplacer par un tiroir cliquable « Raccourcis », même mot que la vue bâtiments. **F5** : vérifier que `ClientRoads` et l'ouverture de l'écran suffisent à rafraîchir le terrain (`WallPlanner.forgetTerrain`), sinon l'appeler à l'ouverture.
- **Muraille, clic droit** : garder la distinction clic / glissé (`DRAG_SLOP`), le glissé pivote toujours. `WallTrace` gagne `remove(int)` (2 tours au moins en tracé ouvert fini, 3 en fermé, sinon rouvrir le tracé) et `etat()` / `reprendre(etat)`. L'état d'historique contient points, fermé, fini **et** portes ; un glissé de tour ne note qu'un état, à l'appui.
- **Muraille, Échap** : `onClose` renvoie à la page Murailles ; ne pas la court-circuiter. Le tracé non envoyé d'une muraille neuve n'est pas conservé aujourd'hui : au pas 1 avec des tours, Échap efface d'abord (Ctrl+Z le rend), puis quitte, comme au chemin.
- **Muraille, Tab** : ouvrir `CatalogueScreen` avec le planificateur pour parent. Trois sorties, un seul mécanisme : un **brouillon par ville**, écrit dans `WallPlannerScreen` quand Tab ouvre le catalogue (tracé, portes, pas, historique, muraille du serveur à cet instant, position, cap et recul de la caméra).
  - Catalogue fermé : même écran, tracé intact ; `init()` reprend la caméra du brouillon au lieu de recadrer.
  - Carte Murailles du catalogue, ou retour au planificateur après avoir posé un bâtiment : le nouvel écran reprend le brouillon dans `init()`.
  - Brouillon jeté : muraille envoyée, muraille du serveur différente de celle notée, Échap jusqu'à quitter, déconnexion. Les maquettes (`maquette`) ne l'écrivent ni ne le lisent.
- Ligne du bas du tuto (`keysLine`) : ne parle que de la caméra et de R, inchangée.

## 3. Chemins (R1, R2)

Lu : `HandPaths.onBuild` valide, fait payer, puis `RouteSite.launch` étale la pose sur `HandPath.seconds` (10 à 60 s). `RouteSite` sert aussi à `ImperialRoutes`, `AllianceRoad`, `WarRoad`, `RoadUpgrade`, `PosteCommercialBlock`, `RouteCite` : **leur comportement ne change pas**.

- `RouteSite.poser(level, travail, onDone)` : même classe, mode discret. 10 ticks (0,5 s), ni barre, ni blocs volants, ni enclume, ni cloche ; un son de pose et une bouffée de particules à la fin. On garde ce qui protège : `CiteGarde`, `liftPlayersAt`, tickets de chunks, `finishNow` à l'arrêt du serveur, `abandon` pour les GameTests.
- Pourquoi 10 ticks et pas un seul : 320 cases sur 3 de large, plus des arbres entiers abattus (`TreeFelling`), avec mise à jour des voisins. Tout dans un tick fige le serveur intégré, donc l'image. Le constructeur impose aujourd'hui 20 ticks au moins : ne lever ce plancher que pour ce mode.
- Le verrou `BUILDING` et son refus « Un chemin est déjà en chantier » : gardés le temps des 10 ticks. Libérer la clé si la pose échoue ou est abandonnée : un verrou resté fermé bloque tous les chemins de la ville jusqu'au redémarrage.
- Message : « Chemin posé, payé … », **en vert**, au lieu de « Chantier du chemin : 18 s ». `HandPath.seconds` et son test partent ; `EcransShots` ligne 102 suit. Dans `BuildModeScreen.bonneNouvelle`, le préfixe « Chantier du chemin » devient « Chemin posé » (tâche `vues-batiment-chemin`).
- Prix (`BuildCosts.forPath`), paiement et refus : aucune ligne touchée. `Tutorial.onChemin` reste au même endroit.
- La vue reste : `BuildModeScreen.confirm` ne ferme déjà pas l'écran pour un chemin.
- R2 : `mouseClicked` bouton 1 → `PathTool.undo()` si `forPath()` **et si la souris n'est pas sur un panneau** (`!overUi`, comme au terrain), et toujours `return true` : sans segment, rien ne s'ouvre. Même garde pour le clic droit qui lâche ou reprend un bâtiment. `PathClicks.undo` fait déjà le bon travail. Le bouton « Retirer le segment » du bas reste.

## 4. Première porte de la muraille (R13)

Lu : à la fin du tracé, `finDuTrace()` appelle `WallLayout.bestGate` et passe au pas 3. C'est la seule pose d'office côté joueur.

- `finDuTrace()` : tracé fermé sans porte du joueur → `gateMode = true`, rien n'est posé. Tracé ouvert → pas 3 sans porte (aucune n'est exigée).
- `aimGate` fait déjà suivre la souris et le clic pose. Mais `gateSpot` n'accroche qu'à environ 3 blocs du mur (distance au carré < 10) : vue de haut, le joueur ne verra rien. Tant qu'aucune porte n'est posée, viser le pan possible le plus proche de la souris (portée large, à passer en paramètre) et **éclairer les pans possibles**. Pas d'accroche élargie pour les portes suivantes, qui se paient.
- **Double clic.** Avec la portée large, le second clic d'un double clic sur la première tour poserait la porte et sauterait au pas 3 : la plainte R13 reviendrait. Après la fermeture (tour, « Entourer ma ville » ou « Finir le tracé »), un clic ne pose rien tant qu'il ne s'est pas écoulé 500 ms (`Util.getMillis`) **ou** que la souris n'a pas bougé de 8 pixels d'interface. L'aperçu, lui, suit la souris tout de suite.
- **Une seule règle, `porteAttendue`**, en méthode pure testée : muraille neuve, tracé fermé, `gates` vide, et (un pan libre existe **ou** aucune porte de route). `placePourPorte()` ne convient pas telle quelle : elle appelle `gateSpot(cellule, List.of())` et ignore les portes de route. Elle doit prendre le même appel que la visée, `committed.gateSpot(cellule, withCrossings(...))`, et sa clé de cache doit contenir les portes.

  | Muraille neuve et fermée, sans porte du joueur | « Bâtir » |
  |---|---|
  | un pan libre | attend la porte |
  | aucun pan libre, une porte de route | permis, passage au pas 3 |
  | aucun pan libre, aucune porte de route | refus `AUCUN_PAN`, comme aujourd'hui |

- Tous les endroits qui lisaient `gateCount()` suivent cette règle : `finDuTrace` (sortie anticipée comprise), raison du bouton gris, `etapeTuto`, `renderFil` et **`consigne()`**, qui dirait sinon « Glisse une porte… » à côté d'une porte de route qui ne se glisse ni ne se retire. « Glisse une porte pour la déplacer… » ne s'affiche que si `gates` n'est pas vide. Les textes « Clique un pan droit… » et `SANS_PORTE_ICI` existent.
- « Entourer ma ville » ferme le tracé : il passe par la même règle.
- Muraille existante : `adopt()` met `wasDone = true` et `gateMode = false`, donc `finDuTrace` n'est pas rappelé. Rouvrir puis refermer son tracé garde ses portes (`gates` non vide). `porteAttendue` ne vaut que si `existing == null`.
- `chemin()` et `versLaRivale()` ne servaient qu'au choix automatique : retirés, avec la surcharge longue de `bestGate` et ses tests. La version courte reste pour les captures de dev (lignes 576, 618, 636).
- `versLaRivale()` avait été ajouté (b764e585) pour éviter un détour pendant l'acte de guerre du tuto. Le choix revient au joueur, donc le détour peut revenir : prouver par `PorteMurailleTest` qu'avec une porte à l'opposé de la rivale la flèche mène à cette porte, puis hors des murs ; le pilote rejoue l'étape avec cette porte.
- Captures : `maq-mur-porte-seule` devient « la porte suit la souris »  ; corriger aussi son commentaire dans `WallPlannerScreen` (« lets the planner set the gate itself », ligne 501).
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

Solution préférée : le plus petit jeu de réglages qui enlève le voile en gardant ciel, nuages et étoiles d'Atmospherics. Chaque état a ses distances, à traiter toutes :
- jour et nuit de chaque biome (`startDistance`, `endDistance`, `nightStartDistance`, `nightEndDistance`) ;
- pluie et orage globaux (`weather.rain`, `weather.thunder`, `fogStart` / `fogEnd` ; pluie : 0 → 166) ;
- pluie et orage **propres** à savanna, savanna_plateau, windswept_savanna, desert, badlands, eroded_badlands, wooded_badlands (`weatherOverride`, pluie 50 → 150, orage 40 → 90 au désert). `sandstormWeather` ne règle que des particules, pas de distance.

**Biomes à ne pas toucher** : Nether (`nether_wastes`, `crimson_forest`, `warped_forest`, `basalt_deltas`, `soul_sand_valley`), que la fiche garde ; End (`the_end`, `end_highlands`, `end_midlands`, `end_barrens`, `small_end_islands`), `the_void` et grottes (`dripstone_caves`, `lush_caves`, `deep_dark`), hors de la demande, qui porte sur le lointain en surface. Un script de contrôle compare le fichier livré à l'original et échoue si l'un d'eux a changé.

**Drapeaux d'état.** Le fichier capturé après un lancement porte `sodiumFogOcclusionAutoDisabled` et `sodiumCloudDistanceAutoSet` à `true` : livré tel quel, `Atmospherics.tryApplySodiumOptionsOnce` sort aussitôt et un joueur neuf garde d'autres réglages Sodium que nous (vérifié par `javap`). Livrer ces deux drapeaux à `false`. Le mod n'agit que si `sodium-options.json` existe déjà, donc au second lancement : vérifier R11 sur un dossier `config` neuf (ni `ambientfog`, ni `sodium-options.json`), au premier puis au second lancement. `firstWorldHintShown` reste à `true` : il ne fait que taire un message du mod (supposé, à vérifier).
Le mod réécrit alors son fichier, et `checkEnv` signalera cette config comme modifiée : AVERTISSEMENT attendu, à dire dans `distant-horizons.md`. Ne jamais lancer `captureConfig` dessus sans remettre les deux drapeaux à `false`.
Repli si les réglages ne suffisent pas ou changent Solas : un mixin client qui rend la main à Distant Horizons quand aucun shader n'est actif et que la caméra n'est ni dans l'eau, ni dans la lave, ni dans la neige poudreuse, ni aveuglée, ni dans un des biomes à ne pas toucher.

Livraison : même fichier dans `mod/env/config/ambientfog/` et `launcher/pack/config/ambientfog/`, puis `launcher/scripts/refresh-index.ps1`, dans la branche seulement. `DistantHorizons.toml` a aujourd'hui les mêmes valeurs des deux côtés (seules les fins de ligne diffèrent) : toute modification se fait dans les deux. Mettre à jour `mod/docs/distant-horizons.md`.

## 6. Sceptre de bâtisseur (R12)

- **Identifiant gardé** : `structurize:sceptergold`. Nom : `BuildToolNameMixin` rend « Sceptre de bâtisseur ».
- **Modèle** : `sceptre_batisseur.json` et `.png` sont déjà dans `assets/interregne`, la source dans `art/sceptre/` (la fiche dit `art/`, sans conséquence). Aucun agent n'y touche. Branchement dans `client/SceptreModele.java` : `ModelEvent.RegisterAdditional` charge `interregne:item/sceptre_batisseur` en autonome, `ModelEvent.ModifyBakingResult` le met à la place de `structurize:sceptergold#inventory`. Précédents : `ShopRenderers.onModels`, `BatClientParts.standInModel`. Modèle absent : on garde l'ancien et on l'écrit dans le journal.
- Pourquoi pas un fichier `assets/structurize/...` dans notre jar : l'ordre entre mods pour une même ressource n'est pas garanti (déjà constaté pour le nom).
- Un seul remplacement couvre inventaire, mains, sol, cadre, autre joueur, et les icônes du tuto et du catalogue qui dessinent l'objet.
- **Textes joueur à changer** : `RegleBaguette` (« Tu ne peux pas utiliser le sceptre de bâtisseur en dehors de ta ville », seul le nom change), `conseils/Cartes.java` (133, 240, 624, 625), `conseils/Monde.java` (25, 26), `tutorial/Tutorial.java` (1255, « Voici une nouvelle baguette. »), `admin/AdminPilotage.java` (180, « sceptre de construction » : un troisième nom), `client/dev/MaquetteCarte.java`, et leurs tests (`RegleBaguetteTest`, `CartesConsigneTest`, `ConseilsChoixTest`). « Le sceptre » suffit après la première mention.
- **« Outil de construction »** : 51 lignes du fichier de langue MineColonies (fr). Changer celles qu'un joueur peut encore lire (réglage des limites, camp, avertissement de pose, progrès) ; les quêtes MineColonies seulement si elles s'affichent encore, à vérifier. Celles qu'on laisse sont listées dans le test, avec la raison.
- **Homonyme** : `SettingsScreen` ligne 238 dit « Clic droit avec le sceptre sur les blocs à garder » pour un autre outil (gardes MineColonies). Le renommer dans cette phrase d'après le vrai nom de l'objet.
- Ne pas toucher : « baguette » magique (sorts, Table de Liaison), le pain, `baguette_de_niveau`, les noms de classes et de faits internes.
- **Baguette de niveau** : elle existe toujours (`war/WarItems.java`), dans un onglet créatif. Aucune recette trouvée par recherche de l'identifiant ; un joueur en survie ne l'aurait donc pas. À confirmer en jeu, sans y toucher.
- Test `NomDuSceptreTest`, sur les chaînes littérales du code et des langues :
  - partout sauf `dev/`, `client/dev/` et les journaux : ni « baguette de construction », ni « outil de construction », ni « sceptre de construction », `admin/` et `lang` compris ;
  - dans `tutorial/`, `client/tutorial/` et `client/build/` : pas de « baguette » dans un texte affiché. Exceptions **nommées une à une** : clés internes (`"baguette"` dans `GesteHud`, `Monde`, `CarteHud`, `Cartes`), baguettes magiques, `baguette_de_niveau`.

## 7. Aide des huttes (R10)

Lu : `HelpScreen` affiche les clés `com.minecolonies.coremod.info.<hutte>.N`. Notre langue n'en redéfinit que 54, pour 19 huttes ; les 144 viennent du jar MineColonies. Aucune de nos huttes (banque, dépôt, relais, mine à couronnes, écurie) n'a d'aide.

- **Source** : `assets/interregne/building_info.json`, déjà lu par `CatalogueIndex` et qui a une description par bâtiment. On y ajoute `"aide": {"role", "besoin", "niveau"}` ou `"aide": false`. `HelpScreen` et `HutNav` ne lisent plus les clés MineColonies ; les 54 clés de notre langue partent.
- Trois paragraphes courts : à quoi elle sert, ce qu'il lui faut, ce qu'apporte le niveau suivant. Ne pas recopier la description du catalogue ni la colonne de droite de la fiche.
- **Liste** : `BuildingUnlocks.rules()`, y compris `barrackstower` ; plus les huttes masquées du catalogue si leur fiche s'ouvre encore.
- **Où vérifier** : `Yields` (vitesse et production par niveau ; les gardes gardent le rythme d'origine), `BuildCosts`, `TownHallCap`, `CrateRequirements`, `Config`, chaque `*Body` de `client/hut`, `BuildingUnlocks`, puis le jar MineColonies pour ce qu'on n'a pas changé. La recherche de l'Université et les Bâtisseurs n'existent plus tels quels : méfiance envers tout texte repris.
- Les valeurs réglables (`Config`) se disent sans chiffre, ou se lisent dans la config ; pas de nombre figé dans le texte.
- **Preuve écrite** : `docs/oneshot/seigneur-bati-aide-preuves.md`, une ligne par affirmation : hutte, phrase, fichier et ligne. Une phrase sans preuve est coupée.
- **Test** `AideHuttesTest` : chaque hutte de `BuildingUnlocks.rules()` a une aide complète ou `false` ; aucun texte ne contient « colonie », « citoyen », « baguette » ni « bâtisseur » hors nom du sceptre. Écrit par `aide-mecanique`, qui prouve la règle sur un exemple ; il passe au vert sur le vrai fichier à la fin de `aide-textes`.
- **Captures** : cible UiShot `aide:<type|all>` qui ouvre la page sans que le bâtiment existe dans la ville si possible, sinon un monde où les huttes sont posées par commande. `building:all` ne prend que les bâtiments présents.

## 8. Preuves par critère

| Critère | Automatique | Joué ou capturé |
|---|---|---|
| 1 R1 | GameTest **par `HandPaths.onBuild`** (le code modifié ; les tests actuels n'appellent que `HandPath.analyse`) : pose complète en moins de 20 ticks, débit égal à `BuildCosts.forPath`, refus faute d'argent sans débit ni bloc, second chemin accepté après la pose (verrou libéré). GameTest de `RouteSite.poser` : `onDone` une fois ; une route commerciale garde sa durée ; `finishNow` en cours de pose termine | PlayDriver : chemin proche de 320 blocs, avec arbres ; durée serveur et temps d'image max relevés à la pose |
| 2 R2 | `PathClicksTest` | PlayDriver : 3 segments, 4 clics droits, le catalogue ne s'ouvre pas ; un clic droit sur la carte et sur « Valider » ne retire rien |
| 3 R3 | `GestesVueTest` (chaque geste a un effet ou est déclaré sans objet, lettres AZERTY et QWERTY), `HistoriqueTest`, `WallTraceTest` | tableau vue × geste rempli avec **JoueurDirect** (voir dessous) ; joueur naïf : le pilote |
| 4 R10 | `AideHuttesTest` | une capture par page, tableau de preuves |
| 5 R11 | aucune | T0 à T5, puis avant / après à midi, au coucher, la nuit, sous la pluie ; mêmes vues avec Solas ; sous l'eau |
| 6 R12 | test des textes ; JUnit du nom | captures 1re et 3e personne, deux mains, sol, cadre, inventaire, second client qui le voit |
| 7 R13 | tests de la règle « porte du joueur attendue », extraite en méthode pure | trois tracés : à la main, « Entourer ma ville », avec route traversée ; double clic sur la première tour ; plus une muraille existante rouverte, portes identiques |
| 8 | build, JUnit, GameTests ×3, `checkEnv` | FPS, textes par Fable, tuto rejoué : le pilote |
| 9 | aucune | contre-visite : le pilote |

**Clavier : JoueurDirect, pas PlayDriver.** `key` de PlayDriver appelle `keyPressed` puis `keyReleased` au même instant, `tape` envoie zéro modificateur, et `isKeyDown` (caméra, course) n'y est jamais vrai : « Ctrl puis Z » et « Z puis Ctrl » y donneraient le même vert sans rien prouver. JoueurDirect simule les touches tenues : `JOUEUR_MONDE=SandboxV2 JOUEUR_NOM=Dev bash tools/joueur_arbitre.sh demarrer <partie>`, puis `tools/joueur.sh`. Lignes obligatoires, dans chaque vue : Ctrl tenu puis Z (annule, vue immobile), Z tenu puis Ctrl (avance vite, n'annule rien), Ctrl+Z tenu 2 s (une seule annulation), Tab puis retour (Z avance encore). PlayDriver reste bon pour les clics et les touches simples.
**QWERTY** : JoueurDirect prend les lettres du clavier de ce PC, en AZERTY. La preuve QWERTY est donc un JUnit de `GestesVue` avec les noms de touches fournis par le test, dont Ctrl+W qui ne doit plus annuler. Le rapport le dit : pas joué sur un vrai clavier QWERTY.

Pause à 19 h 30 locale : rien de lourd qui ne puisse finir avant 19 h 15. Ce qui n'est pas joué avant est écrit « non prouvé ».

## 9. Risques

1. **AZERTY et course** (C1) : le piège le plus probable pour Duncan, qui joue en AZERTY. À jouer dans les deux ordres.
2. **Clic droit destructeur en muraille** : un glissé trop court retire une tour. Ctrl+Z la rend ; `DRAG_SLOP` inchangé.
3. **`WallPlannerScreen` fait 3 200 lignes** avec un état dispersé (`selected`, `dragging`, `heldGate`, `retouche`) : reprendre un état de l'historique ou un brouillon doit remettre tout cela à zéro.
4. **Pose rapide** : lumière et maillage côté client peuvent coûter plus que la pose. Si l'image fige, étaler jusqu'à 20 ticks, pas au-delà d'une seconde.
5. **`RouteSite` partagé** : un mode discret mal isolé rendrait muettes les routes de guerre. Le GameTest de non-régression est obligatoire.
6. **Atmospherics** réécrit peut-être sa config (version 43, copies automatiques) : la relire après un lancement.
7. **Aide** : une cinquantaine de textes à vérifier dans le code. C'est le plus gros volume ; mieux vaut `false` qu'une phrase supposée.
8. **Brouillon de muraille** : rendu sur une ville dont la muraille a changé entre-temps, il écraserait la vraie. D'où la comparaison avec la muraille notée au départ.

## 10. Sort des critiques

Toutes ont été relues dans le code ; aucune n'est fausse, trois sont retenues avec une nuance.

| Critique | Suite |
|---|---|
| Impasse C5 (porte de route) | retenue, C5 et §4 |
| Historique jamais vidé (chemin, bâtiment, muraille), chantier | retenue, §2 |
| Double clic qui pose la porte | retenue, §4 |
| `consigne()` oubliée | retenue, §4 |
| Tab dans la muraille perd tracé et caméra (deux critiques) | retenue, brouillon §2. Nuance : `CatalogueScreen` n'a pas à changer, le brouillon est lu par le nouvel écran |
| Preuves clavier par PlayDriver (deux critiques) | retenue, §8 |
| Brouillard du Nether, pluie par biome | retenue, §5 |
| Suivi des touches bloqué ; `BancFps` et R | retenues, règle C1 limitée à Ctrl+Z et Ctrl+Y |
| Clic droit du chemin sur un panneau | retenue, §3 |
| `versLaRivale()` et l'acte de guerre | retenue comme effet à mesurer ; le retrait reste, R13 le demande |
| Drapeaux Atmospherics | retenue, §5. Nuance : même à `false`, ils n'agissent qu'au second lancement |
| P, H et Tab au terrain | retenue, C6 |
| GameTest par `HandPaths` | retenue, §8 |
| Préfixe « Chantier du chemin » (deux critiques) | retenue, §3 |
| Liste des textes et test trop étroits | retenue, §6 |
| Modes d'emploi sans tâche | retenue. Nuance : un seul écrivain, `objet-textes`, car trois tâches parallèles y touchent (§1) |
