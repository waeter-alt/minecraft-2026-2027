# Tutoriel (chantiers tutoriel-1 et tutoriel-1b)

Conceptions : `docs/oneshot/tutoriel-1-conception.md` (moteur, serveur), puis `docs/oneshot/tutoriel-1b-conception.md` (refonte après le test de Duncan : walkthroughs, clics bloqués, 21 étapes). Le serveur décide de ce qui est fait (paquet `tutorial/`) ; le client montre comment le faire (paquet `client/tutorial/`).

## Ce que voit le joueur

- **Une carte d'étape** à gauche du HUD (« Étape n/21 », titre, action, état du chantier) et une **flèche dans le monde** vers le bâtiment à aller voir.
- **Sur chaque écran qu'il découvre, un court walkthrough** : la zone présentée est désassombrie, une bulle explique à quoi elle sert, un bouton **« Suivant »** fait avancer. Il lit à son rythme : plus aucun encart ne disparaît tout seul.
- **Deux sortes de sous-étapes** :
  - *explication* : une bulle avec « Suivant ». Elle est faite par « Suivant », et seulement ainsi ;
  - *action* (cliquer sur un bouton, poser, valider, recruter) : pas de « Suivant ». Elle est faite quand l'état réel le dit (écran, signal, mode construction, serveur). Un « Suivant » ne valide jamais une action.
- **Seule la zone éclairée est cliquable.** Pendant une explication, seul « Suivant » (et « Passer le tuto ») prend un clic ; pendant une action, seule la cible. Échap ferme toujours l'écran, et le clavier de déplacement reste libre dans le monde.
- **Aucun écran ne s'ouvre seul.** Après chaque chantier, la flèche guide jusqu'au **bloc de hutte** du bâtiment ; c'est le joueur qui ouvre la fenêtre en cliquant dessus, et la visite se déroule alors. Deux exceptions acceptées, qui répondent à « Valider » : la fenêtre de fondation de MineColonies (sans elle on ne fonde pas) et le choix de culture de la Ferme.
- **La bulle ne couvre jamais sa cible**, à aucune échelle d'interface : elle se réduit, change de côté, et en dernier recours sort du cadre de l'écran guidé (`BubblePlacement`, prouvé par `BubblePlacementTest`).

## Client : le moteur

Tout est dans `mod/src/main/java/fr/kodistan/interregne/client/tutorial/`.

| Classe | Rôle |
|---|---|
| `ClientTutorial` | Copie de l'état envoyé par le serveur (`TutorialSyncPayload`). Étape en cours (`current()`), « Étape n/21 » (`number`, `total`), colonie de référence et ses bâtiments (vue de colonie), `placed(type)` (habitations posées), `freshCatalogue()` (catalogue ouvert sans présélection), envoi des actions (`visit`, `markSeen`, `finLue`, `skip`). `setSuspended(true)` cache tout pour les outils de test. |
| `Walkthrough` | Classe pure : la position dans une visite en cours (« Suivant » acquitté). `next()` ignore une action. JUnit `WalkthroughTest`. |
| `ClickGate` | Classe pure : le verdict d'un clic (`judge(frame, bouton, x, y)`) et d'une touche (`allowsKey`). Un seul verdict par clic : l'appui décide, le glisser et le relâchement du même bouton le suivent. Sans guide sur l'écran, tout passe ; cible attendue mais absente, rien n'est bloqué (une ancre fausse ne piège jamais le joueur). Mode construction : l'écran entier moins ce que le mode dessine par-dessus, plus Reprendre / Valider et Catalogue (un fantôme mal placé se corrige sans Échap). JUnit `ClickGateTest`. |
| `BubblePlacement` | Classe pure : où poser la bulle. Hors de la fenêtre d'abord, puis dans la fenêtre loin des voisins de la cible, puis réduite (180, 150, 120, 100 de large), puis de l'autre côté, puis n'importe où hors de la cible et de la flèche. Une grande zone (plus de 40 % de l'écran) déclare un **cœur** qui seul doit rester visible. JUnit `BubblePlacementTest` sur toutes les cibles réelles. |
| `Anchors` | Registre des cibles par image. Un écran appelle `Anchors.mark(id, x, y, w, h)` **à la même ligne et avec les mêmes valeurs** que le `Hit` du bouton (zone qui défile : `mark(..., hautClip, basClip)`). Vidé à `ScreenEvent.Render.Pre`, lu à `Render.Post`. Liste fermée de constantes ; les ancres propres aux bâtiments sont dans `walk/BuildingAnchors`. |
| `Signals` | Signaux d'une ligne là où l'état d'un écran est privé (`CATALOGUE_CATEGORY`, `CATALOGUE_SELECT`, `HUB_PAGE`, `SERVICE_TAB`, `SHOP_CATEGORY`, `SKILLS_CATEGORY`). |
| `Guides` | Le moteur des guides : quelle sous-étape montrer (la première non faite dont l'écran est ouvert), le parcours avant les tutos de première ouverture, la carte du HUD (`card()`), la cible des flèches (`worldTarget()`). Le contenu des bulles n'y est plus : il est dans `walk/`. |
| `walk/` | Le contenu, une classe par écran : `CatalogueWalk`, `BuildWalk`, `HubWalk`, `HutWalk` (visite commune d'une fenêtre de hutte), `WarehouseWalk`, `DepotWalk`, `MineWalk`, `GarrisonWalk`, `BuildingWalks` (Banque, Relais, Caserne, Tour, Taverne…), `SkillsWalk` (arbre K), `ShopWalks` (Hôtel des ventes, boutiques). Chacune s'enregistre dans `Walks` (`Walks.register(id, …)`). |
| `Overlay` | Dessiné à `ScreenEvent.Render.Post` : assombrissement autour de la zone, cadre doré, flèche, bulle (en-tête, texte, « Suivant », « Passer le tuto »). Branche `ClickGate` sur `MouseButtonPressed/Released/Dragged.Pre` et `KeyPressed.Pre`. Un clic refusé écrit `Tutoriel : clic hors zone refusé (<écran>, x, y)` dans le journal. « Suivant » et « Passer » sont pris par la bulle (appui **et** relâchement) et jamais transmis à l'écran dessous. `lastFrame(écran)` donne ce qui a été dessiné (zone, bulle, « Suivant ») aux outils de test. |
| `TutorialHud` | Carte d'étape (« Habitations posées : n / 5 », visite caduque…), flèche au bord de l'écran avec la distance quand la cible est hors champ. Cachée dès qu'un écran est ouvert et en mode construction. |
| `WorldArrows`, `ArrowAim` | Flèche 3D dorée dessinée par code. De loin, au-dessus du toit du bâtiment ; de près (moins de 10 blocs à l'horizontale et 6 en hauteur, ou sous un toit), petite (×0,4), la pointe à 1,2 bloc au-dessus du **bloc de hutte** (retour 6 de Duncan). JUnit `ArrowAimTest`. |
| `FirstOpenGuides` | Les tutos de première ouverture (catalogue, mode construction, hub, arbre K, Hôtel des ventes, boutiques, fenêtres de hutte), qui pointent vers les classes `walk/`. |

Ailleurs, pour le tuto :
- `client/catalogue/CatalogueScreen` : pendant le tuto, **rien n'est présélectionné** (ni catégorie ni bâtiment, retours 1 et 12) ; le joueur clique lui-même la catégorie, puis la carte. Hors tuto, le comportement d'avant reste.
- `client/build/PlacementClose` (classe pure, JUnit `PlacementCloseTest`) : après « Valider », dans le tuto, l'écran de pose et le catalogue se ferment, sauf entre deux habitations (il reste ouvert jusqu'à la 5ᵉ) ; hors tuto, ils se ferment après la pose d'un **bâtiment unique** (`UniqueHuts.isUnique`), et restent sinon.
- `client/build/BuildMode` : la **flèche verte de porte** sur le fantôme, pour tous les bâtiments et tous les styles, tuto ou pas (`colony/DoorSide`, doc `fleche-porte.md`).
- `mixin/CreateColonyMessageMixin` : à la fondation, le hub ne s'ouvre plus tout seul pendant le tuto.

### Ajouter une étape ou un écran

1. Étape du parcours : une ligne dans `tutorial/Parcours` (`building(id, type)` avec visite, ou `action(id, bâtiment)`), sa récompense dans `TutorialRewards`, et pour une action son crochet `Tutorial.on…`. Le guide générique fait le reste (catalogue, pose, chantier, bloc de hutte, visite commune de hutte).
2. Bulles propres à un écran : une classe `walk/` enregistrée dans `Walks`, son id ajouté à `FirstOpen.ALL` si la visite ne doit avoir lieu qu'une fois (sinon elle revient à chaque redémarrage du client).
3. Nouvelle cible : `Anchors.mark` à la ligne du `Hit` du bouton (une grande zone déclare son cœur).
4. **Pas de texte inventé** : une bulle n'explique que ce que le jeu fait vraiment ; vérifier chaque phrase dans le code. Toute phrase d'ambiance est un brouillon à signaler (texte réservé à Duncan).

## Serveur

Code : `mod/src/main/java/fr/kodistan/interregne/tutorial/`.

### Les 21 étapes du parcours

L'ordre est fixe. Chaque étape a un **objectif de colonie** (atteint une fois pour toute la colonie), une **visite** (faite par chaque joueur, en ouvrant lui-même la fenêtre du bâtiment puis en lisant sa visite), ou les deux.

| n° | Id | Objectif de colonie | Visite | Récompense |
|---|---|---|---|---|
| 1 | `hotel_de_ville` | `townhall` niveau 1 | — | 5 |
| 2 | `hub` | — | clic sur le bloc de l'hôtel de ville, visite du hub | 5 |
| 3 | `entrepot` | `warehouse` 1 | entrepôt (dotation visible) | 10 + dotation |
| 4 | `depot` | `depot_regional` 1 | Dépôt | 10 + 3 caisses de la région |
| 5 | `recolte` | premier encaissement du Dépôt | (faite par l'action) : bulle sur « Récolter », puis sur « Encaisser » du résultat (ancre `DEPOT_BONUS`), comme les Filons | 10 |
| 6 | `banque` | `banque_regionale` 1 | Banque | 10 |
| 7 | `mine` | `mine_couronnes` 1 | Mine | 10 + 40 Couronnes de stock |
| 8 | `filons` | premier ramassage avec les Filons | (faite par l'action) | 10 |
| 9 | `residence` | **5** habitations posées (chantier fini ou non) | une habitation finie | 5 |
| 10 | `restaurant` | `cook` 1 | Restaurant | 5 |
| 11 | `ferme` | `farmer` 1 | Ferme | 5 |
| 12 | `bucheron` | `lumberjack` 1 | Bûcheron | 5 |
| 13 | `poulailler` | `chickenherder` 1 | Poulailler | 5 + 1 caisse de bois + 1 de pierre |
| 14 | `hotel_de_ville_2` | `townhall` 2 | — (« Améliorer » dans le hub, éclairé et fléché) | 25 |
| 15 | `taverne` | `tavern` 1 | Taverne | 5 |
| 16 | `relais` | `relais_commercial` 1 | Relais commercial | 5 |
| 17 | `caserne` | `barracks` 1 | Caserne | 10 |
| 18 | `tour_de_garde` | `guardtower` 1 | Tour de garde | 5 |
| 19 | `academie` | `combatacademy` 1 | Académie de combat | 5 |
| 20 | `recrutement` | premier légionnaire acheté (`Garrison.buy`) | (faite par l'action) | 10 |
| 21 | `fin` | — | bulle de fin lue (« Suivant ») | 10 |

- Les étapes 15 à 19 demandent toutes l'hôtel de ville niveau 2 (`BuildingUnlocks`), aucune le niveau 3 : le parcours s'arrête au niveau 2. La Caserne porte ses quatre tours dans son blueprint ; la Tour de garde est un bâtiment à part. L'Académie de combat est l'école où l'on achète les légionnaires : sans elle, pas de recrutement.
- Le recrutement passe par le vrai `Garrison.buy` (garnison, 60 Couronnes pour un légionnaire de niveau 1). Le tuto ne crée lui-même aucun citoyen.
- **Fin** : une bulle avec « Suivant », sur la fenêtre de l'Académie juste après le recrutement, ou dans le hub si le joueur l'a fermée. **La phrase sur la cité impériale est un brouillon** (texte réservé à Duncan).
- Une visite d'une étape qui a un objectif n'est acceptée **qu'une fois l'objectif atteint** : un paquet forgé ne saute rien. Si la colonie n'a plus de bâtiment du type (démoli), la visite est **caduque** : tenue pour faite, la carte dit pourquoi.
- Un bâtiment construit en avance coche son objectif tout de suite, et le guidage saute l'étape quand il y arrive. Seule une construction ou une amélioration compte.
- La fin appelle `TutorialHooks.AFTER_PARCOURS` : l'accroche du chantier n°2 (défense, attaque). Rien n'y est branché.

### Par colonie, par joueur

- **Colonie de référence** : celle dont le joueur est propriétaire, sinon la première dont il est membre (`Tutorial.referenceColony`), recalculée toutes les 100 ticks, à la connexion et au changement de dimension.
- Un **2ᵉ joueur** ne refait pas les constructions, seulement les visites (n'importe quel bâtiment du type de l'étape), et une visite ne paie jamais une 2ᵉ fois. Pour le recrutement, ouvrir l'Académie suffit : on ne lui fait jamais redépenser 60 Couronnes du trésor.

### Récompenses et dotation

Versées une fois par colonie et par étape, au **trésor régional de la colonie**. Ni Influence ni objet rare (décision réservée à Duncan). Montants dans `TutorialRewards` : **170 Couronnes** au total, 34 % de la dotation de fondation (500) ; un test JUnit plafonne ce total à 35 %.

**Dotation de l'entrepôt** (étape 3, retour 7) : 2 caisses de bois, 2 de pierre, 16 pains, une pioche, une hache et une pelle en pierre, versées une seule fois. Le joueur arrive avec la seule baguette : de quoi s'outiller et manger avant le Restaurant et la Ferme, sans pile entière ni fer.

**Caisses refusées** (entrepôt manquant, non chargé ou plein) : elles attendent dans une file de la colonie, retentée à chaque événement du tuto, à chaque connexion d'un membre et toutes les 100 ticks.

### Accélération des premières constructions

Facteur **×4** (`TutorialSpeed.FACTOR`), arrondi au-dessus, minimum 5 s. Seul un ordre `BUILD` ou `UPGRADE` qui correspond à un objectif **pas encore atteint** est accéléré, nouveaux bâtiments du n°1b compris. Une fois le parcours de la colonie fini, plus rien ne l'est. Toutes les durées affichées passent par `TutorialSpeed.apply`.

### Données, commandes, réglages

- `TutorialData` (`SavedData` `interregne_tutorial`) : par colonie (repère de création = centre de la colonie, objectifs, étapes récompensées, caisses en attente, parcours fini) ; par joueur (visites, visites et tutos vus, tuto passé, fin lue).
- `/tuto passer`, `/tuto reprendre`, `/tuto rejouer` : les mêmes actions que la page « Tutoriel » du hub. « Rejouer » ne démolit rien et ne repaie rien.
- Config serveur `tutorial.enabled` (défaut `true`). Les colonies des outils de test sont **hors tuto** (`Tutorial.exempt`).

## Preuves

| Quoi | Où | Commande |
|---|---|---|
| Règles pures (étapes, récompenses, `Walkthrough`, `ClickGate`, `BubblePlacement`, `ArrowAim`, `PlacementClose`, `DoorSide` sur tout le catalogue, aucun `setScreen` dans `client/tutorial`) | JUnit | `./gradlew test --tests 'fr.kodistan.interregne.client.tutorial*' --tests 'fr.kodistan.interregne.tutorial*' --tests 'fr.kodistan.interregne.client.build.PlacementClose*' --tests 'fr.kodistan.interregne.colony.DoorSide*'` |
| Chaque étape validée au point d'entrée réel de son événement | GameTests `dev/gametest/TutorielTests` | `./gradlew runGameTestServer` ; contrôle final `bash tools/gametest_repete.sh 3` |
| La chaîne entière sur une vraie colonie, sans client | scénario `tutoriel` | `bash tools/tuto_world.sh --scenario` |
| Chaque écran guidé, état forcé, à chaque taille | UiShot `screen=tuto` | ci-dessous |
| **Le parcours joué comme un joueur**, captures 2, 3, 4 | UiShot `screen=tuto-rejeu` | ci-dessous |

Tout ce qui est lourd passe par `heavy.sh` pour un agent.

### Le scénario `tutoriel`

`bash tools/tuto_world.sh --scenario` fait tourner `runServer` sur un monde plat neuf (`run/server/Tuto_scenario`), où des faux joueurs fondent une colonie et passent par les vrais points d'entrée (`InstantBuilder`, `DepotCollect`, `MineCollect`, `Garrison.buy`). Le script échoue s'il manque une ligne PASS pour la fondation sans ouverture du hub, pour l'une des étapes 1 à 21, pour la dotation de l'entrepôt relue dans ses rayons, ou pour le 2ᵉ joueur (arrivée, Encaisser, une étape de bâtiment, recrutement sans achat).

### Les cibles UiShot `tuto*` (états forcés)

Mode d'emploi d'UiShot : `outils-de-test.md` section 3. `screen=tuto` les prend toutes ; `tuto:<guide>` un guide ; `tuto:<guide>:<sous-étape>` une seule. Chaque cible force son état du tuto côté client (rien n'est écrit dans le monde, sauf les cibles `pose:*`, à lancer sur une copie), clique comme un joueur jusqu'à sa sous-étape, puis écrit sous la capture :
- `tuto <guide> #<n> « texte »` ; `spot <ancre> x y l h`, `! nospot`, `spot-offscreen` ;
- `bubble x y l h`, `! bubble-cut`, `! bubble-over-spot` ;
- `clic hors zone refusé (…)` : un clic simulé loin de la cible, sur un vrai widget quand il y en a un, état de l'écran inchangé **et** ligne de l'overlay lue dans `latest.log` ; sinon `! clic hors zone non vu` ou `! clic hors zone accepté` ;
- `suivant #n ok` (explication passée par « Suivant ») ou `spotclick <ancre> ok` (action), `! … raté` sinon ; `spotclick … non cliqué : <raison>` pour un bouton qui parle au serveur.

Les cibles sont rangées par tâche, une classe chacune dans `client/dev/tuto/` : `PoseShots` (catalogue, mode construction, poses réelles), `HubShots` (hub, hutte commune, entrepôt), `BatimentShots` (Dépôt, Mine, Banque, Relais, Caserne, Tour, Académie, recrutement), `ArbreShots` (arbre K), `FlecheShots` (flèche sur le bloc de hutte, carte des habitations, visite caduque), `PorteShots` (flèche verte de porte dans 3 styles, et 5 désaccords tirés au hasard). Leurs javadocs donnent les noms et ce qu'il faut dans la colonie (`commands=`).

### Rejeu complet du parcours (`tuto-rejeu`)

Le parcours joué **pour de vrai**, depuis la première arrivée d'un joueur neuf, dans un client caché et muet. Rien n'est forcé : l'état du tuto vient du serveur ; chaque clic sur un écran passe par `SimulatedMouse`, qui poste les mêmes événements qu'une vraie souris (le tuto les juge donc comme ceux d'un joueur : « Suivant », clics refusés) ; la baguette et les blocs de hutte s'utilisent comme un clic droit (`gameMode.useItem`, `useItemOn`). **Le seul raccourci est `/tp`** : sur la place prévue par un plan fixe avant chaque pose (le point d'apparition pour l'hôtel de ville, puis une grille autour de lui, à l'ouest, au nord et au sud d'abord, le Marché impérial étant à l'est), et à 2 à 4 blocs d'un bloc de hutte, regard vers lui, avant de cliquer dessus (sous un toit de préférence). La fenêtre de fondation de MineColonies est validée par son bouton « create ».

**Lancer** (depuis `mod/`, client fermé, via `heavy.sh` pour un agent) :

1. `bash tools/tuto_world.sh` si le monde n'est plus neuf, puis une **copie** : `cp -r run/client/saves/Tuto_premiere_connexion run/client/saves/Tuto_rejeu` (sans `playerdata/`). Le rejeu joue dans la copie ; le monde de référence reste neuf.
2. Volume master à 0 dans `run/client/options.txt` (`soundCategory_master:0.0`).
3. `run/client/uishot/request.properties` :
   ```properties
   world=Tuto_rejeu
   screen=tuto-rejeu
   # optionnel : jusqu'à l'étape n seulement (tuto-rejeu:3 = hôtel de ville, hub, entrepôt)
   # dossier=tuto-rejeu
   ```
4. `./gradlew runClient --console=plain > run/client-session.log 2>&1`. Le client se ferme seul à la fin. Compter 12 à 15 min pour les 21 étapes.
5. Planches : `python -I -X utf8 tools/planche.py run/client/uishot/tuto-rejeu`.
6. Effacer la copie (`run/client/saves/Tuto_rejeu`) : sinon `checkEnv` la signale comme monde local non partagé.

**Ce qui sort**, dans `run/client/uishot/<dossier>/` (vidé à chaque lancement) :
- à chaque bulle nouvelle, trois captures 1553×1011 aux échelles 2, 3 et 4 : `<nnn>-<n° d'étape>_<étape>-<guide>-<index>_s<échelle>.png` ;
- dans le monde, une vue avant chaque pose (la carte du HUD) et une après chaque `/tp` vers un bloc de hutte (la flèche dessus) : guide `monde` ;
- `done.txt` (copié aussi dans `run/client/uishot/done.txt`), étape par étape (`--- étape n/21 id ---`, `étape n faite en s s`), et sous chaque capture : la sous-étape, `spot` ou `! nospot`, `bubble` ou `! bubble-cut` / `! bubble-over-spot`, `! explication sans « Suivant » dessiné`, puis `clic hors zone refusé (…)` (ou `! clic hors zone …`) ; pour une vue du monde, la carte et `flèche vers … dans le champ` ;
- `! écran ouvert seul : X` pour un écran apparu sans clic, usage ou Valider dans les 2 s d'avant (la fenêtre de fondation et le choix de culture sont notés comme exceptions acceptées) ;
- à la fin, `rejeu : n/<limite> étapes faites`, ou `! rejeu bloqué à l'étape n id : <raison>` (une sous-étape jamais passée après 15 essais, plus de 5 min sur une étape, une baguette ou un bloc de hutte qui n'ouvre rien) ;
- `planches/etape-<n>_<étape>.png` (une rangée par bulle, les trois échelles côte à côte, légende = lignes de `done.txt`, lignes `!` en rouge) et `planches/index.txt` (nombre de lignes `!` par étape).

**Limites connues** : une fenêtre sans guide (mini-jeu de la Récolte ou des Filons en cours, 10 s, réponse du serveur) est attendue 25 s puis fermée par Échap ; le résultat d'une partie a sa propre sous-étape (« Encaisser », ancres `DEPOT_BONUS` et `MINE_CASH`), cliquée par le rejeu comme une autre cible ; le plan de pose ne vérifie que l'écart aux autres huttes et le rayon de la colonie, pas la forme du terrain ni les emprises au niveau maximal : quand le serveur refuse « Valider » (« l'emprise touche … »), le rejeu quitte le mode construction (Échap, noté `pose refusée en …`) et reprend à la place suivante du plan ; entre deux habitations, le fantôme suivant est posé un peu à gauche du précédent. Une fois le plan épuisé, une grille de secours tous les 17 blocs prend le relais. Le rejeu pose tout en style « Fortress » : laissé au hasard, il s'arrêtait à la Ferme.

**Ferme refusée dans 7 styles** (constaté le 2026-12-14, pas corrigé) : Athènes antique, `sandstone`, `shire`, `colonial`, `truedwarven` et `cavern` (deux variantes) ont un épouvantail dans le plan de leur ferme, que `BuildingUnlocks` refuse. Un joueur dans ce style reste bloqué à l'étape 11 : il doit changer de style hors tuto ou passer le tuto.

**Relecture « avec l'œil de Duncan »** : un agent lit toutes les planches et note sur 20 : est-ce compris ? lisible ? la bonne zone est-elle éclairée ? la bulle couvre-t-elle la cible ? le clic hors zone est-il refusé ? Le rapport du chantier donne le chemin des planches et la note.

## Le monde de test `Tuto_premiere_connexion`

```
cd mod && bash tools/tuto_world.sh      (client Minecraft fermé ; via heavy.sh pour un agent)
```

Le script fabrique un monde plat neuf (herbe en Y -40, plaine, sans structures), **en survie et paisible**. Le scénario `tuto-monde` cherche, près du point d'apparition, un terrain de 64 × 64 libre et plat, puis y fixe le point d'apparition, au centre, avec un rayon de 0. Un monde neuf reçoit son premier Marché impérial juste à l'est du point d'apparition d'origine (`ImperialMarketSeed`) : le terrain libre est donc en général décalé de 48 blocs vers l'ouest, et le Marché reste à côté. Le monde est copié dans `run/client/saves/Tuto_premiere_connexion`, **sans `playerdata/`** (ni `stats/`, ni `advancements/`), et les commandes y sont activées. Le script relit ensuite `level.dat` : survie, commandes, paisible, aucun joueur enregistré, pas de `playerdata/`. Il échoue sinon.

Le joueur `Dev` y arrive donc neuf. Il reçoit la baguette de construction par le kit de départ, et le tuto démarre d'office à l'étape 1. Le parcours complet se fait en 20 min environ à la main.

### Où est ce monde, et ce qu'il faut faire avant d'effacer le worktree

Ce monde n'est **pas publié** (`publishSave`) : publier crée une release GitHub et modifie `mod/env/saves.json`, décision de Duncan.

- **Il n'existe qu'à un seul endroit** : `run/client/saves/Tuto_premiere_connexion` du worktree du chantier (`.claude/worktrees/tutoriel-810506/mod/`). `syncEnv` ne le reconstruit pas, et l'effacement du worktree le supprime.
- **`checkEnv` le signale** par un AVERTISSEMENT (« monde(s) local(aux) non partagé(s) »), attendu tant que le monde n'est pas publié.

Avant d'effacer le worktree, l'une de ces deux choses :
1. **Le garder sur sa machine** : copier le dossier dans `mod/run/client/saves/` du checkout principal (client fermé).
2. **Le partager** (si Duncan le décide) : depuis le checkout principal, après la copie, `./gradlew publishSave -Psave="Tuto_premiere_connexion"`, puis commit de `mod/env/saves.json`.

Le monde n'est neuf qu'une fois : dès que quelqu'un s'y connecte, il contient `playerdata/` et une colonie. Pour rejouer depuis zéro : `bash tools/tuto_world.sh` (l'ancien monde va dans `run/client/saves-old/`), ou, s'il est publié, `./gradlew syncEnv -PresetSave=Tuto_premiere_connexion`.

## Pièges connus

- L'état d'un écran lu par une ancre ne vaut qu'après son rendu : les guides sont lus à `Render.Post`.
- Sans `CityZone` définie sur le monde (`/interregne musique cite definir`), la bulle de fin ne donne aucune direction.
- Textes à revoir : l'origine de l'XP dans la visite de l'arbre K décrit le code de cette branche (à relire quand `feature/rpg-sorts-xp` arrivera dans `main`) ; la phrase de la cité impériale est un brouillon.
- L'écran « NIVEAU SUPÉRIEUR » vu par Duncan (retour 11) n'existe que sur `feature/rpg-sorts-xp` : analyse dans `docs/oneshot/tutoriel-1b-niveau-superieur.md`.
- L'Influence n'est ni donnée ni présentée par le tuto (chantier `feature/influence-colonie`).
