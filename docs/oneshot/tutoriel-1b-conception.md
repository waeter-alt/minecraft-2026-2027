# Conception : Tutoriel 1b (walkthroughs, clics bloqués, retours de Duncan)

Chantier `tutoriel-1b`, branche `feature/tutoriel-1b` (worktree `tutoriel-810506`), base `59868c84`. Référence : `.claude/oneshot/tutoriel-1b/fiche.md`. Ce document couvre toute la fiche : architecture, fichiers, points d'extension, risques, preuve de chaque critère de « fini », découpage en tâches.

## 0. À lire d'abord : ce qui est impossible ou contradictoire dans la fiche

1. **Point 11 (« NIVEAU SUPÉRIEUR »), impossible à corriger sur cette branche.** L'écran de montée de niveau (`client/rpg/niveau/MonteeNiveauHud`), l'XP de colonie (`rpg/xp/XpColonieEvents`) et la détection (`rpg/niveau/MonteeNiveauServeur`, `MonteesEnAttente`) n'existent que sur `feature/rpg-sorts-xp`. Ils ne sont ni sur `main` ni sur `feature/tutoriel-1b`. Duncan les a vus parce que le banc `test/banc-2026-12-12` fusionne les deux branches (`f29739f4`, `c2532dc5`). Corriger la cause, ou changer le texte de l'écran, veut dire écrire sur une autre branche, ou fusionner `feature/rpg-sorts-xp` ici : une PR mêlerait deux sujets (règle n°1 du `CLAUDE.md`).
   - **Piste trouvée par lecture, chiffres à prouver** (5.11, révisé) : deux arbres, deux courbes d'XP différentes, la même XP de colonie donnée aux deux, plus de grosses sources ponctuelles (hôtel de ville niveau 2 : 500 XP ; Relais : 200 XP). À quel bâtiment tombent les annonces dépend de l'indice de départ de la courbe Puffish et du niveau affiché ; ce n'est pas établi par la seule lecture, et une preuve exécutée est demandée avant d'écrire la cause dans le rapport.
   - Ce chantier livre : la cause et sa preuve dans le rapport, le correctif proposé (texte prêt à appliquer sur `feature/rpg-sorts-xp`) et, ici, le walkthrough de l'arbre K, qui dit que chaque onglet a son propre niveau, celui du personnage. **La correction elle-même attend la décision de Duncan** (question 1).
2. **`tools/gametest_repete.sh` n'existe pas sur cette branche.** La fiche le demande au dernier contrôle. Il n'existe que sur `feature/cite-b2c` (`4e0c39e8`). La tâche de contrôle le récupère sans rien écraser : `git show 4e0c39e8:mod/tools/gametest_repete.sh > mod/tools/gametest_repete.sh`. Le fichier est identique : aucun conflit au merge. Sinon, elle fait trois passages de `runGameTestServer` à la main.
3. **Bulle de fin avec « Suivant » et « aucun écran ne s'ouvre seul ».** Hors écran, la souris est capturée par le jeu, et une bulle du HUD n'est pas cliquable. Le seul moyen d'avoir un « Suivant » cliquable sans ouvrir d'écran est de montrer la bulle de fin **sur l'écran déjà ouvert** de la dernière action : la fenêtre de l'Académie, juste après le recrutement. Si le joueur ferme cette fenêtre avant d'avoir lu, la carte du HUD dit « Ouvre ton hôtel de ville pour lire la fin du tuto », et la bulle de fin s'affiche dans le hub, ouvert par le joueur. Aucun écran ne s'ouvre seul.
4. **Recrutement et « jamais de vrai citoyen MineColonies ».** Le seul recrutement réel du jeu, `Garrison.buy` puis `enlist`, crée un citoyen MineColonies : `createAndRegisterCivilianData`, un garde acheté inscrit dans `GarrisonRoster`. C'est le fonctionnement normal d'une garnison, pas un PNJ de mode de jeu : la règle visait les PNJ d'arène ou de cité. Le tuto appelle ce recrutement tel quel et ne crée lui-même aucun citoyen. Je le signale parce que la phrase de la fiche peut se lire autrement.
5. **Le recrutement demande un bâtiment que la fiche ne cite pas.** Un légionnaire s'achète à l'**Académie de combat** (`combatacademy`), une archère au **Champ de tir** (`archery`). Sans l'un d'eux, `Garrison.buy` répond « Construisez d'abord l'académie de combat. ». Le parcours ajoute donc l'Académie de combat (niveau d'hôtel de ville 2) avant le recrutement (question 8). Le Champ de tir demande le niveau 3 : il reste hors parcours.

Tout le reste de la fiche est réalisable sur cette branche. Les interprétations que je fais sont marquées « choix » et reprises dans les questions quand elles touchent une décision.

## 1. Ce qui existe (état du n°1, lu dans le code)

- **Serveur** (`tutorial/`) : `Parcours` (15 étapes, objectif de colonie et/ou visite par joueur, `acceptsVisit`, `accelerated`), `Tutorial` (événements de construction, `firstAction` pour Récolte et Filons, visites, récompenses, caisses en attente), `TutorialData`, `TutorialRewards` (130 Couronnes, plafond JUnit de 30 % de 500), `TutorialSpeed` (×4), `TutorialHooks.AFTER_PARCOURS`.
- **Client** (`client/tutorial/`) :
  - `Guides` : les sous-étapes `GuideStep(screen, anchor, text, done, reading)`. Une lecture est faite au survol ou au bout de 8 s (`READ_MS`), la fin dure 10 s (`FIN_MS`).
  - `Overlay` : assombrissement, cadre, flèche, bulle et lien « Passer le tuto ». Seul ce lien prend un clic.
  - `Anchors` et `Signals` : cibles et signaux marqués par les écrans.
  - `TutorialHud` : carte d'étape et flèche de bord.
  - `WorldArrows` : flèche 3D au-dessus du toit.
  - `FirstOpenGuides` : catalogue, hub, arbre K, Hôtel des ventes, boutique.
- **Défauts vus dans les captures de Duncan, et leur origine dans le code** :
  - 20, 28 : `CatalogueScreen` reprend `lastNeed` (statique) et sélectionne d'office la première carte (`tick()` au chargement, et le clic sur une catégorie : `visible().stream().findFirst().ifPresentOrElse(this::select…)`).
  - 21 et point 4 : à la fondation, `CreateColonyMessage` de MineColonies envoie `OpenBuildingUIMessage`. `CreateColonyMessageMixin` s'y accroche, et `BOWindowMixin` remplace la fenêtre par le hub. Le n°1 en a fait l'exception « hub pendant la fondation » (conception n°1, 2.6) : `Guides.courseGuide()` et `Parcours.acceptsVisit`.
  - 22 : `WorldArrows.arrowPoint` vise toujours 4 blocs au-dessus du toit le plus haut. À l'intérieur du bâtiment, la flèche de bord monte donc vers le plafond (« 11 blocs »).
  - 24 : rien ne montre le sens du fantôme dans `BuildMode`.
  - 25, 26 : le texte « près de l'hôtel de ville » est dans `Guides.buildingGuide` (sous-étape « Clique sur le sol ») et dans `Guides.card()` (`default ->`).
  - 27 : voir 0.1 et 5.11.
  - 29, 30 : l'étape 14 n'a pas d'ancre (`GuideStep.action(HUB, null, …)`). Sans cible, `Overlay.place` met la bulle en bas au centre, sur « Améliorer ».
  - Clics : `Overlay.onMouse` n'annule que « Passer le tuto ».
- **Règles déjà dans le code, réutilisées** :
  - unicité : `colony/UniqueHuts.isUnique(id)` (hôtel de ville, entrepôt, caserne, relais commercial, banque, dépôt) ;
  - déblocages : `colony/BuildingUnlocks` (taverne, relais commercial, tour de garde, caserne et académie de combat au niveau 2 ; champ de tir au niveau 3) ;
  - prix : `BuildCosts.forLevel` (8 Couronnes au niveau 1, ×3 pour la caserne) ;
  - garnison : `garrison/Garrison` (60 Couronnes pour un légionnaire de niveau 1 ; une place libre dans une tour de garde ou dans la caserne, 8 places au niveau 1) ;
  - caserne : `garrison/Caserne` (un seul bâtiment, ses quatre tours sont dans le blueprint) ;
  - porte : `routes/RouteEnds.atDoor` (porte dans le monde) et `tools/check_blueprints.py` `entrance()` / `colony/BlueprintEntranceTest` (baie de porte dans un blueprint).

## 2. Architecture

### 2.1 Deux sortes de sous-étapes, et plus aucun minuteur

`GuideStep` garde sa forme, mais `reading` devient `explain` :
- **Explication** (`explain = true`) : une zone éclairée (ou aucune), une bulle et un bouton **« Suivant »** dans la bulle. Elle est faite quand le joueur clique sur « Suivant », et seulement ainsi. Le survol et le délai de 8 s disparaissent.
- **Action** (`explain = false`) : pas de « Suivant ». Elle est faite quand l'état réel le dit (écran, signal, mode construction, serveur), comme dans le n°1.

L'état « Suivant cliqué » sort de `Guides` dans une classe pure, sans Minecraft : **`client/tutorial/Walkthrough`**. Elle porte les clés `guide#index` acquittées, `next(shown)` et `isDone(guideId, index, explain, actionDone)`. `next()` ignore une sous-étape d'action : un « Suivant » ne valide jamais une action. JUnit `WalkthroughTest`.

**Persistance (révision).** `Walkthrough` ne garde en mémoire que la position dans une visite en cours. Une visite entière qui ne doit avoir lieu qu'une fois (visite commune de hutte `HutWalk`, visites d'écran hors parcours) est mémorisée sur le serveur, comme les tutos de première ouverture du n°1 : le client envoie `SEEN <id>` quand la dernière bulle est lue. Le serveur ignore tout `SEEN` dont l'id n'est pas dans `FirstOpen.isKnown` (`Tutorial.java`, `case SEEN`) : **chaque nouvel id est ajouté à `FirstOpen.ALL`** (`hutte`, `entrepot`, `garnison`, `construction`, et ceux des bâtiments propres), sinon la visite reviendrait à chaque redémarrage du client. `FirstOpen` est à la tâche serveur S1.

**Minuteurs supprimés** :
- `Guides.READ_MS` ;
- `Guides.FIN_MS` : la fin devient une explication avec « Suivant » (0.3) ;
- `REFUSED_SHOW_MS` : la ligne « La pose n'a pas été acceptée » reste jusqu'à la prochaine ouverture du catalogue ;
- le fondu de la bulle au survol est gardé : ce n'est pas une disparition.

Il reste « Pose envoyée… » (3 s, `PLACE_WAIT_MS`) : c'est un état d'attente du serveur, pas un encart. Il est remplacé par l'état suivant (chantier, ou refus qui reste affiché).

### 2.2 Clics bloqués hors de la zone éclairée

Nouvelle classe pure **`client/tutorial/ClickGate`** : `allows(x, y, spot, nextButton, skipLink, explain)`, sans Minecraft, testée en JUnit (`ClickGateTest`). Règles :
- Pas de guide montré sur l'écran (`Guides.shown(screen) == null`) : tout passe. Le tuto n'enferme jamais un écran qu'il ne guide pas.
- Un clic sur « Suivant » ou sur « Passer le tuto » est **pris par la bulle et jamais transmis à l'écran** (révision) : `Overlay` annule l'appui **et** le relâchement correspondant, et fait l'action lui-même (avancer, ou passer). Sinon, la bulle pouvant se poser sur la fenêtre (placements 2 et 5 du 2.3), le widget sous « Suivant » recevrait le clic : une carte du catalogue, un onglet, ou un nœud de l'arbre Puffish qui s'achète au relâchement. Le n°1 n'annulait que l'appui sur « Passer » : c'est corrigé pour les deux.
- **Étape d'action** : un clic dans la zone éclairée passe, tout autre clic est refusé.
- **Étape d'explication** : seul « Suivant » passe, la zone éclairée comprise. Choix, sinon un clic sur un onglet éclairé pour être présenté changerait de page et casserait la visite (question 2).
- **Mode construction (révision)** : l'écran n'a pas de fenêtre, et un fantôme mal placé doit pouvoir se corriger sans tout refaire. Pendant les sous-étapes d'action du mode construction (« Clique sur le sol » **et** « Valider »), la zone autorisée est l'écran entier moins ce que le mode dessine par-dessus (`BuildModeScreen.occupied()`), **plus** la barre Reprendre / Valider (`construction.dock`) et le bouton Catalogue. Un nouveau clic au sol déplace le fantôme, « Reprendre » le reprend : une caserne qui déborde (`PlacementCheck` : « la caserne sera refusée ») se corrige sans Échap. Seule la carte des touches et les panneaux d'information restent non cliquables.

**Un seul verdict par clic (révision).** Appui, glisser et relâchement ne sont pas jugés chacun de leur côté. `ClickGate` rend son verdict à l'appui (`press(button, x, y, …)`) et le garde pour ce bouton : le `MouseDragged` et le `MouseButtonReleased` du même bouton suivent ce verdict, quel que soit l'état du tuto entre-temps, puis il est oublié au relâchement. Sinon, quand le clic sur la cible fait avancer la sous-étape entre l'appui et le relâchement, le relâchement serait refusé alors que l'appui est passé, et l'état de glisser de l'écran (`ContainerEventHandler.isDragging`, barre de défilement, panoramique de l'arbre K) resterait collé. `ClickGateTest` couvre ce cas (appui accepté, étape qui change, relâchement accepté ; appui refusé, relâchement refusé).
- **Cible attendue mais absente** (ancre non marquée par l'écran) : rien n'est bloqué. Une ancre fausse ne doit jamais piéger le joueur. UiShot le signale (`! nospot`).
- Cible hors de sa zone de défilement (« Fais défiler ») : la molette passe toujours.

Branchements dans `Overlay` :
- `ScreenEvent.MouseButtonPressed.Pre` : verdict de `ClickGate` ; annulé s'il refuse, avec une ligne de journal `Tutoriel : clic hors zone refusé (<écran>, x, y)`. Cette ligne sert de preuve au rejeu. Annulé aussi, sans ligne, quand le clic est pris par « Suivant » ou « Passer ».
- `ScreenEvent.MouseButtonReleased.Pre` et `MouseDragged.Pre` : annulés si et seulement si l'appui du même bouton l'a été (verdict gardé).
- `ScreenEvent.KeyPressed.Pre` :
  - Échap passe toujours, et ferme l'écran comme d'habitude ;
  - dans le mode construction, tout le clavier passe (caméra, rotation, « Entrée » = Valider) : « le clavier de déplacement reste libre dans le monde » ;
  - sur une fenêtre guidée, les autres touches sont refusées, sauf quand la cible est un champ de texte (ancre marquée `typing`, par exemple la recherche de l'entrepôt si on en fait une action). Pas de Tab ni d'Entrée pour activer un bouton hors zone.
- Hors écran (dans le monde), rien n'est bloqué.

### 2.3 Placement de la bulle qui ne couvre jamais sa cible

Le calcul sort d'`Overlay` dans une classe pure **`client/tutorial/BubblePlacement`**, sans Minecraft. Elle reçoit en entrée :
- la taille de l'écran en unités GUI ;
- la cible et la boîte de la flèche ;
- le cadre de la fenêtre (`panel`) ;
- les zones occupées (`busy`) ;
- une fonction « hauteur du texte pour une largeur donnée » (la police en jeu, une police à chasse fixe pire cas en test).

L'algorithme cherche dans l'ordre, la première position valable gagnant :
1. hors de la fenêtre, à côté, au-dessus ou au-dessous, à la largeur normale (180) ;
2. dans la fenêtre, au-delà de la flèche ou dans un coin bas, loin des voisins de la cible (règle du n°1) ;
3. **la bulle se réduit** : largeurs 150, 120, puis 100, le texte passe sur plus de lignes, et on reprend 1 et 2 ;
4. **de l'autre côté de la cible** : les quatre côtés, à chaque largeur ;
5. **dernier recours : n'importe où à l'écran**, sur une grille de pas 4, hors de la cible et de la flèche, même sur la fenêtre et même hors du cadre de l'écran guidé.

Une position n'est valable que si la bulle est entière à l'écran (marge 4) et ne touche ni la cible (élargie de 2) ni la boîte de la flèche. L'ancien repli `besideArrow`, qui pouvait recouvrir la cible, disparaît.

S'il n'existe aucune position (cible plus grande que l'écran moins la bulle minimale), la fonction rend `null`. La bulle se dessine alors en haut à gauche, réduite, et UiShot écrit `! bubble-over-spot`. Le test JUnit prouve que ce cas n'arrive pour aucune cible réelle (5.2).

La bulle gagne une ligne pour « Suivant », en bas à droite, avec « Passer le tuto » à gauche. Sa hauteur est calculée par la même fonction, pour que le test et le jeu mesurent la même chose.

**Grandes zones (révision).** Plusieurs ancres couvrent presque tout l'écran (`arbre.zone`, `catalogue.liste`, `catalogue.categories`, `hut.corps`, `entrepot.liste`, `construction.fantome`). À 388×252, une bulle de 100 de large avec « Suivant » ne tient nulle part hors d'elles : on retomberait sur `null`, donc sur une bulle posée sur la cible, ce que la fiche interdit. Règle :
- une ancre peut déclarer un **cœur** (`Anchors.mark(id, rect, core)`) : la sous-partie qui doit rester visible pour que la bulle ait un sens (la première rangée de cartes, le premier rayon de l'entrepôt, la zone centrale de l'arbre autour du nœud de départ, le titre et la première ligne du corps de hutte, le fantôme seul sans sa marge) ;
- la zone entière est éclairée, mais **la contrainte « ne couvre jamais » porte sur le cœur** quand la zone dépasse 40 % de la largeur ou de la hauteur de l'écran guidé. La bulle se pose alors de préférence collée au bord intérieur de la zone, du côté opposé au cœur ;
- pour une **étape d'action**, la cible cliquable est toujours petite (une carte, un bouton, un onglet) : elle n'a pas de cœur, la règle stricte s'applique ;
- sans cœur déclaré, une grande zone est une erreur de conception que `BubblePlacementTest` signale (cas réel sans position).

Le test affirme qu'une position existe pour chaque cible réelle à toutes les tailles du 5.2, avec ces cœurs. Les cœurs sont fixés par la tâche moteur (C2) dans `Anchors`, avant les tâches d'écran.

### 2.4 Les guides, rangés par écran

`Guides.java` (734 lignes) concentre tout le contenu. Pour que plusieurs tâches travaillent sans se marcher dessus, le contenu sort dans un paquet **`client/tutorial/walk/`**, une classe par écran ou par famille d'écrans. Chacune donne ses sous-étapes à `Guides` par un petit registre (`Walks.register(id, Supplier<List<GuideStep>>)`) :

| Classe | Écran | Contenu |
|---|---|---|
| `CatalogueWalk` | `CatalogueScreen` | visite du catalogue (1ʳᵉ fois), puis actions catégorie → carte → description (explication) → Placer |
| `BuildWalk` | `BuildModeScreen` | visite du mode construction (1ʳᵉ fois : commandes, fantôme et flèche verte, barre Reprendre/Valider), puis poser → Valider |
| `HubWalk` | `ColonyHubScreen` | visite du hub (5.5), étape HdV 2 (Améliorer) |
| `HutWalk` | `HutScreen` générique | visite commune d'une fenêtre de hutte (1ʳᵉ fois), puis une ou deux bulles propres au bâtiment |
| `WarehouseWalk` | `HutScreen` de l'entrepôt | liste, recherche, Tout ranger, dotation |
| `DepotWalk`, `MineWalk` | Dépôt et Mine | réserve, Récolter ou Encaisser ; Ramasser, Filons, Encaisser |
| `GarrisonWalk` | Académie de combat | places, niveau des recrues, prix dans le bouton, puis action « Recruter un légionnaire » |
| `SkillsWalk` | arbre de Puffish (K) | 5.15 |
| `ShopWalks` | Hôtel des ventes, boutiques | les tutos de première ouverture du n°1, passés en explication avec « Suivant » |

`Guides` garde le moteur :
- quelle sous-étape montrer (première non faite dont l'écran est ouvert) ;
- le parcours avant les tutos de première ouverture ;
- la carte du HUD, la cible des flèches, la fin.

`FirstOpenGuides` garde ses enregistrements, qui pointent vers les classes `walk/`.

**Toutes les constantes d'ancre sont ajoutées en une fois par la tâche moteur (C2)** dans `Anchors`, avant les tâches d'écran, pour éviter les conflits. Liste fermée :

| Ancre | Écran | Zone |
|---|---|---|
| `catalogue.style` | catalogue | bouton STYLE |
| `catalogue.categories` | catalogue | colonne des catégories entière |
| `catalogue.liste` | catalogue | grille des cartes |
| `catalogue.description` | catalogue | colonne de droite (nom, texte) |
| `catalogue.prix` | catalogue | bloc PRIX (Couronnes, durée) |
| `construction.commandes` | mode construction | carte des touches à gauche |
| `construction.dock` | mode construction | barre Reprendre / Valider |
| `construction.fantome` | mode construction | rectangle écran du fantôme et de sa flèche verte (projeté) |
| `hut.nav` | fenêtre de hutte | colonne de gauche (pages) |
| `hut.outils` | fenêtre de hutte | Coffre, Aide, Colonie, Carte |
| `hut.niveau` | fenêtre de hutte | colonne « Passer au niveau n » |
| `hut.reparer` | fenêtre de hutte | « Réparer, démolir… » |
| `hut.corps` | fenêtre de hutte | colonne du milieu |
| `entrepot.recherche` | entrepôt | champ « Rechercher… » (`typing`) |
| `entrepot.ranger` | entrepôt | « Tout ranger » |
| `entrepot.liste` | entrepôt | contenu des rayons |
| `hub.entete.tresor` | hub | Couronnes du trésor dans l'en-tête |
| `hub.niveau` | hub | bouton « Niveau n » de l'en-tête |
| `hub.aregler` | hub | bandeau « À régler » (seulement s'il est affiché) |
| `hub.amelioration` | hub | bloc « Passer au niveau n » |
| `hub.ameliorer` | hub | bouton « Améliorer (13 s) » |
| `hub.tuiles` | hub | tuiles Citoyens, Bonheur… |
| `hub.outils` | hub | outils du bas de la colonne |
| `depot.reserve`, `depot.encaisser` | Dépôt | réserve, bouton Encaisser |
| `garnison.places` | Académie | ligne des places |
| `garnison.recruter` | Académie | bouton « Recruter un légionnaire » |
| `arbre.zone` | arbre K | zone de l'arbre (calculée par `SkillsTreeProbe`) |
| `banque.*`, `relais.*`, `caserne.*`, `tour.*`, `taverne.*` | fenêtres propres (révision) | une ou deux zones par bâtiment, nommées par la tâche E3 après lecture de son `*Body` : la liste fermée réserve le préfixe, E3 ajoute les constantes dans **son** fichier `walk/BuildingAnchors.java`, jamais dans `Anchors.java` |

Les ancres du n°1 restent. Les grandes zones portent leur cœur (2.3). Chaque `Anchors.mark` se pose **à la ligne du `Hit` ou du dessin**, avec les mêmes valeurs (règle du n°1).

### 2.5 Étapes du parcours : ordre final

`Parcours.Etape` gagne un champ `count` (1 par défaut). Il vaut 5 pour les habitations. **Révision : on suit la fiche** (« compte les habitations posées et se valide à 5 ») : l'objectif est atteint quand la colonie compte au moins 5 habitations **posées**, c'est-à-dire 5 bâtiments du type enregistrés dans la colonie, chantier fini ou non. C'est le même compte que celui de la fermeture de l'écran de pose (`placedOfType`, 2.7) : le joueur n'a qu'un compteur, et la carte du HUD dit « Habitations posées : n / 5 ». La visite de l'étape (bloc de hutte d'une habitation) n'est proposée qu'une fois qu'une des 5 est finie. L'ancienne règle (5 chantiers finis) devient la variante de la question 6.

**Choix sur le point 4** (« même règle pour tous les bâtiments du parcours ») : chaque étape de construction devient **objectif + visite**. Après le chantier, la flèche guide jusqu'au bloc de hutte. Le joueur clique dessus, l'écran s'ouvre et sa visite se déroule. La visite part quand la dernière explication est lue. C'est le moyen le plus sûr de « prendre l'habitude d'entrer et de cliquer sur le bloc de hutte » (question 3).

| n° | Id | Objectif de colonie | Visite (écran ouvert par le joueur) | Récompense |
|---|---|---|---|---|
| 1 | `hotel_de_ville` | `townhall` 1 | — | 5 |
| 2 | `hub` | — | clic sur le bloc de l'hôtel de ville (chantier fini), visite du hub | 5 |
| 3 | `entrepot` | `warehouse` 1 | visite de l'entrepôt (dotation visible) | 10 + dotation (5.7) |
| 4 | `depot` | `depot_regional` 1 | visite du Dépôt (réserve) | 10 + 3 caisses de région |
| 5 | `recolte` | 1ʳᵉ récolte | (faite par l'action) | 10 |
| 6 | `banque` | `banque_regionale` 1 | visite de la Banque | 10 |
| 7 | `mine` | `mine_couronnes` 1 | visite de la Mine | 10 + 40 de stock |
| 8 | `filons` | 1ᵉʳ ramassage avec les Filons | (faite par l'action) | 10 |
| 9 | `residence` | `residence` 1, **×5** | visite d'une habitation | 5 |
| 10 | `restaurant` | `cook` 1 | visite | 5 |
| 11 | `ferme` | `farmer` 1 | visite | 5 |
| 12 | `bucheron` | `lumberjack` 1 | visite | 5 |
| 13 | `poulailler` | `chickenherder` 1 | visite | 5 + 1 bois + 1 pierre |
| 14 | `hotel_de_ville_2` | `townhall` 2 | — (l'action est dans le hub : « Améliorer ») | 25 |
| 15 | `taverne` | `tavern` 1 | visite | 5 |
| 16 | `relais` | `relais_commercial` 1 | visite | 5 |
| 17 | `caserne` | `barracks` 1 | visite | 10 |
| 18 | `tour_de_garde` | `guardtower` 1 | visite | 5 |
| 19 | `academie` | `combatacademy` 1 | visite (recrutement présenté) | 5 |
| 20 | `recrutement` | 1ᵉʳ légionnaire acheté (`Garrison.buy` réussi) | (faite par l'action) | 10 |
| 21 | `fin` | — | bulle de fin lue (« Suivant ») | 10 |

**Pourquoi cet ordre** :
- Les étapes 1 à 14 sont celles du n°1, dans le même ordre.
- Les cinq bâtiments ajoutés (Taverne, Relais commercial, Caserne, Tour de garde, Académie de combat) demandent tous l'hôtel de ville niveau 2 (`BuildingUnlocks` : taverne, relais commercial, tour de garde, caserne, académie de combat = 2). Aucun ne demande le niveau 3 : **le parcours n'a pas besoin d'aller au-delà du niveau 2**.
- La vie civile vient d'abord : la Taverne (Citoyens et services), puis le Relais commercial (Fondamentaux, commerce).
- Puis l'armée, dans l'ordre où le recrutement l'exige :
  - la Caserne donne les places (8 au niveau 1) ;
  - la Tour de garde, bâtiment distinct dans `BuildingUnlocks` (`guardtower`, catégorie Armée), donne d'autres places et tire seule (`Tourelle`) ;
  - l'Académie de combat est l'école où l'on achète les légionnaires (`Garrison.hut(LEGIONNAIRE)`) ;
  - enfin un vrai recrutement.
- Les tours de la caserne ne sont pas des bâtiments à guider : elles sont dans son blueprint (`Caserne`).
- La fin arrive après le recrutement, sur l'écran de l'Académie (0.3).

**Ce qui change sur le serveur** :
- `acceptsVisit` : l'exception « hub pendant la fondation » est supprimée. Une visite d'une étape qui a un objectif n'est acceptée **qu'une fois l'objectif atteint**. Le client n'envoie donc rien pendant le chantier, et un paquet forgé ne saute rien.
- `firstAction` reste le chemin des étapes faites par l'action (Récolte, Filons, et maintenant Recrutement) : celui qui agit fait aussi la visite.
- **2e joueur (révision).** L'avancement est par colonie, les visites par joueur (fiche). Pour un 2e joueur :
  - étape de bâtiment : sa visite = ouvrir la fenêtre de **n'importe quel** bâtiment du type de l'étape (clic sur son bloc de hutte), puis lire sa visite ;
  - Récolte, Filons : inchangé (ouvrir le Dépôt, la Mine) ;
  - **Recrutement** : sa visite = ouvrir la fenêtre de l'Académie de combat et lire `GarrisonWalk` jusqu'à la bulle du bouton, **sans action** : on ne lui fait jamais redépenser 60 Couronnes du trésor. `Parcours.acceptsVisit` accepte pour cette étape l'ouverture de l'Académie quand l'objectif de colonie est déjà atteint ;
  - coût chiffré : un 2e joueur qui arrive sur une colonie au bout du parcours a 17 visites de bâtiment (hub, 16 bâtiments ou actions) plus la visite commune de hutte, environ 45 bulles. C'est la conséquence directe de « un 2e joueur a les visites guidées » (fiche) et de la visite par bâtiment (question 3) ; la carte du HUD lui montre la liste, et « Passer le tuto » reste là. Signalé dans le rapport.
- **Visite caduque (révision).** Si, au moment de la visite, la colonie n'a plus aucun bâtiment du type (démoli par « Réparer, démolir… »), le serveur tient la visite pour faite (`Parcours.visitWaived(étape, colonie)`), la carte dit pourquoi, et on passe à l'étape suivante. Jamais de joueur bloqué sans autre issue que « Passer le tuto ». JUnit `ParcoursTest`.
- `Tutorial.onBuilt` calcule les objectifs sur **toute la colonie** (`Parcours.objectivesReachedBy(levels(colony, null))`) et plus sur le seul bâtiment construit, pour que le compte de 5 habitations marche.
- Nouveau crochet `Tutorial.onRecrutement(colony, player)` dans `Garrison.buy` (après `enlist` réussi), sur le modèle d'`onFilons`.
- Une colonie qui avait déjà fini le parcours du n°1 a `fini = true` dans ses données. Les nouvelles étapes ne la concernent pas. Pas de compatibilité de sauvegarde à gérer : rien n'est en production.

### 2.6 Aucun écran ne s'ouvre seul

- **Hub à la fondation** : `CreateColonyMessageMixin` reçoit une deuxième injection, une `@WrapWithCondition` sur l'envoi d'`OpenBuildingUIMessage`. L'envoi n'a pas lieu quand `Tutorial.holdsFoundingWindow(player)` est vrai : tuto actif pour ce joueur, non passé, config activée, colonie non exemptée. La décision est une fonction pure de `Tutorial` (JUnit sur ses entrées).
  - Hors tuto, le comportement actuel reste (question 5).
  - La fenêtre de **confirmation** de fondation de MineColonies (`TownHallPlacementMixin`) reste : c'est la réponse directe au clic sur « Valider la construction », sans elle on ne fonde pas.
- **Côté client**, aucune classe de `client/tutorial` n'appelle `setScreen`, sauf `TutorialScreen` (page « Tutoriel » du hub, ouverte par un clic). JUnit `NoAutoOpenTest` relit les sources du paquet et échoue sur tout autre `setScreen(`, `openOn(` ou `.open(`. C'est un test de garde, cru mais efficace.
- La fenêtre de choix de culture de la Ferme (`CropChoiceScreen`) s'ouvre après la pose : elle fait partie de la pose de la ferme et existait avant le tuto. Je la garde, et je le signale.

### 2.7 Fermer la pose après Valider

Nouvelle classe pure **`client/build/PlacementClose`** : `after(buildingId, tutoStepBuilding, tutoCount, placedOfType)`, qui rend `CLOSE` ou `STAY`. JUnit `PlacementCloseTest`.
- Hors tuto : `CLOSE` si `UniqueHuts.isUnique(buildingId)` (point 3, règle existante), sinon `STAY` (comportement actuel : le fantôme repart suivre la souris).
- Dans le tuto, quand le bâtiment posé est celui de l'étape : `CLOSE`.
- Étape des habitations : `STAY` tant que `placedOfType + 1 < 5`, `CLOSE` à la 5ᵉ (point 10).

`BuildModeScreen.confirm()` : après `BuildMode.send()`, si `CLOSE`, l'écran passe en **fermeture différée**.
- Il se ferme (`setScreen(null)`, le catalogue n'est plus ouvert puisque « Placer » l'a remplacé) dès que la vue de colonie montre le nouveau bâtiment, ou 2 s plus tard sans message de refus.
- Si un message de refus arrive par le chat (`BuildMode.onChat`), il reste ouvert et l'affiche, comme aujourd'hui.
- **Garde (révision)** : la fermeture n'a lieu que si `minecraft.screen` est **encore ce même** `BuildModeScreen` (comparaison d'identité). Si un autre écran l'a remplacé entre-temps, la fermeture différée est abandonnée sans rien toucher. Deux écrans légitimes le remplacent juste après Valider :
  - **hôtel de ville** : `TownHallPlacementMixin` (`interregne$openFounding`) ouvre aussitôt la fenêtre de fondation ; aucune colonie n'existe tant qu'elle n'est pas confirmée. Pour l'hôtel de ville, **le délai de 2 s n'est pas armé du tout** (`PlacementClose` rend `FOUNDING`) : la fenêtre de fondation fait la fermeture, le joueur la confirme ou l'annule ;
  - **ferme** : `FarmChoice.ask` envoie `OpenFarmCropPayload` et met le chantier en attente du choix de culture. `CropChoiceScreen` remplace le mode construction ; la garde d'identité le laisse ouvert. Le n°1 gérait déjà ce cas dans `Guides` (ligne `CropChoiceScreen`).
  - `PlacementCloseTest` couvre la règle pure (`FOUNDING` pour l'hôtel de ville) ; la garde d'identité est prouvée par la capture `pose-ferme` (écran de choix de culture encore ouvert 3 s après Valider).

Avantage : un refus n'est jamais caché par une fermeture trop rapide.

Le catalogue rouvert depuis le mode construction (touche Catalogue, parent = mode construction) suit la même règle, puisque « Placer » rouvre un `BuildModeScreen` neuf.

Ensuite, la carte du HUD dit « Le chantier de X avance : va le voir », et la flèche 3D est au-dessus du chantier (point 2). Chantier fini : « Entre dans X et clique sur son bloc de hutte » (point 4), avec la flèche proche (2.8).

### 2.8 Flèche proche : sur le bloc de hutte

Nouvelle fonction pure **`client/tutorial/ArrowAim.near(dx, dy, dz, underRoof)`**. Elle dit « proche » si :
- la distance horizontale au bloc de hutte est ≤ 10 blocs et l'écart vertical ≤ 6,
- **ou** si le joueur est sous un toit (`!level.canSeeSky(œil)`) à ≤ 16 blocs horizontaux.

JUnit `ArrowAimTest`.

`WorldArrows.arrowPoint` devient `arrowPoint(target, near)` :
- **proche** : la pointe est à 1,2 bloc au-dessus du bloc de hutte, l'échelle est fixe à 0,4 (petite flèche qui tourne juste au-dessus du bloc) ;
- **loin** : comme avant (au-dessus du toit).

La flèche de bord de `TutorialHud` vise le même point, avec la même distance.

Cible du monde (`Guides.worldTarget`) :
- étape de construction, chantier en cours ou fini sans visite : le bâtiment de l'étape ;
- étape d'action (Récolte, Filons, Recrutement) : le Dépôt, la Mine, l'Académie ;
- étape du hub : l'hôtel de ville.

### 2.9 Catalogue sans présélection

Dans `CatalogueScreen`, un drapeau `fresh` est mis à **chaque** ouverture quand `ClientTutorial.freshCatalogue()` est vrai. Révision : c'est le cas quand le tuto est actif et que **l'étape courante est une étape de pose dont l'objectif n'est pas atteint** (y compris l'étape des habitations tant que 5 ne sont pas posées, même si la 1ʳᵉ est déjà en chantier), ou que le tuto de première ouverture du catalogue n'est pas vu. L'ancienne condition « construction sans chantier » laissait la présélection revenir dès la 2ᵉ habitation (point 12). `ClientTutorial.freshCatalogue()` est écrit par la tâche moteur C2 ; `CatalogueScreen` par E1.
- `need` reste non nul (pour ne rien casser) mais n'est pas dessiné comme choisi : aucun onglet en surbrillance.
- `visible()` rend une liste vide.
- La colonne du milieu dit « Choisis une catégorie à gauche. », la colonne de droite « Choisis un bâtiment pour voir sa description et son prix. ».
- `Placer` est grisé.
- Le chargement (`tick()`) ne sélectionne rien.
- Le clic sur une catégorie lève `fresh` mais **ne sélectionne pas la première carte** tant que le tuto est actif (point 12).
- `lastNeed` n'est pas lu en mode `fresh`.

Hors tuto, rien ne change (question 4).

### 2.10 Flèche verte de porte (tous bâtiments, tous styles, tuto ou pas)

Nouvelle classe pure **`colony/DoorSide`**, sans Structurize, sur une interface `BlockGrid` (taille, nom et propriétés d'un bloc en x, y, z, et position et `facing` du bloc de hutte).

**Révision : la vraie porte d'abord.** La règle de la baie (`check_blueprints.py` `entrance()`, `BlueprintEntranceTest`) n'a été éprouvée que sur 4 de nos packs (relais, banque, dépôt, mine), où Duncan a tourné la hutte vers la porte. Dans les plans de MineColonies, le bloc de hutte est souvent contre un mur intérieur, tourné n'importe où, et presque toute case intérieure est « couverte et flanquée » : la règle trouverait presque toujours une baie, pas forcément la porte. Ordre retenu :
1. **Porte réelle** : les blocs `*_door` (moitié basse) dont le pied est à `hy - 1`, `hy` ou `hy + 1` (niveau de la hutte), et qui donnent **sur l'extérieur** : depuis la case de la porte, en ligne droite dans le sens de son `facing` ou à l'opposé, on atteint le bord de la boîte en ne traversant que des cases d'air ou non couvertes, à `y` et `y + 1`. Parmi elles, la plus proche du bloc de hutte (distance de Manhattan). Le côté est celui du bord atteint.
2. **Ouverture traversante** (plans sans porte, baie ouverte) : une ouverture de 1 à 3 cases de large, à `hy` et `hy + 1`, qui relie une case couverte de l'intérieur au bord de la boîte sans bloc plein. La règle de la baie d'`entrance()` n'est retenue que si sa case passe ce test d'ouverture.
3. Rien : `null`, et le blueprint est listé.

Résultat : le côté (N, S, E, O), la case de la porte ou de la baie, et la règle qui a conclu, dans le repère du blueprint **non tourné**.

Deux adaptateurs :
- `NbtGrid` (NBT du fichier `.blueprint`, palette lue par nom, comme `BlueprintEntranceTest` : Create n'est pas chargé en JUnit) ;
- `BlueprintGrid` côté client (`Blueprint.getStructure()`, `getPalette()`, `getTileEntities()`).

**Rendu** (`BuildMode.onRender`, à côté de l'empreinte colorée) :
- une flèche plate verte au sol (quads de `debugQuads`, comme `WorldArrows`), de 3 blocs, posée devant la baie, à l'extérieur de l'empreinte, pointant vers l'extérieur ;
- tournée et retournée selon le `RotationMirror` du fantôme, **une seule fois** (révision) : `BuildMode.load()` applique déjà la rotation au blueprint du `BlueprintPreviewData` (`data.setRotationMirror(rotation)`, et `switchVariant` garde la rotation courante). Le côté se calcule donc dans `load()`, sur le blueprint que `ref.load()` vient de rendre, **avant** `setBlueprint`/`setRotationMirror`, et se met en cache par variante. Au rendu, on ne tourne que ce côté non tourné. Un test JUnit sur la fonction de rotation du côté (les 8 `RotationMirror`) et une capture `porte:<style>` avec une rotation de 90° le prouvent ;
- verte (`0.30, 0.85, 0.30`) quel que soit l'état de l'empreinte, plus franche une fois le fantôme posé.

Le côté est calculé une fois par variante chargée et gardé en cache. Pour tous les bâtiments et tous les styles, dans le tuto comme hors tuto. Rien dans Blockbench.

### 2.11 Entrepôt : visite et dotation

- **Dotation** versée par la récompense de l'étape 3, une fois par colonie (même mécanisme `data.reward`). Proposition modeste, à justifier dans le rapport :
  - 2 caisses de bois et 2 caisses de pierre ;
  - 16 pains ;
  - 1 pioche, 1 hache et 1 pelle en pierre.
- Elle est rangée dans les rayons par une nouvelle méthode `CrateStores.storeStack(colony, ItemStack)`, sur le modèle de `storeInWarehouse` (`getRackForStack`, `insertItemStacked`).
- Ce qui ne rentre pas attend dans une file générale d'objets en attente (`TutorialData`, à côté de `caissesEnAttente`), retentée comme les caisses.
- Montants à vérifier par l'implémenteur avant de figer :
  - à quoi sert le pain dans l'entrepôt (`Hunger`, le Restaurant) ;
  - les outils ne servent pas aux ouvriers (`AutoTools` les leur donne) : ils sont pour le joueur, qui arrive avec la seule baguette ;
  - la valeur des caisses (prix du marché impérial).
  - Si une phrase du rapport ne peut pas être justifiée par le code, on retire l'objet.
- **Visite** (`WarehouseWalk`), toutes en explication :
  - « L'entrepôt est la salle des coffres de ta colonie : ce que tes citoyens produisent et ce que tu y ranges se retrouve ici. » (`entrepot.liste`, à vérifier : liste des rayons) ;
  - la barre de recherche (`entrepot.recherche`) ;
  - « Tout ranger », proposé seulement debout dans l'entrepôt (`HutScreen`, `DEPOSIT_RANGE`) ;
  - la colonne de niveau (`hut.niveau`).

### 2.12 Hub de l'hôtel de ville : vraie visite (point 5)

Le hub ne s'ouvre qu'au clic du joueur sur le bloc, chantier fini. Explications, dans l'ordre et une bulle chacune :
1. l'en-tête : nom, niveau, trésor (`hub.entete.tresor` : « les Couronnes du trésor de la colonie ; les chantiers se paient ici ») ;
2. la colonne de gauche : une bulle par page qui existe vraiment, sur sa propre ancre `hub.page.<page>` (Vue d'ensemble, Bâtiments, Citoyens, Intendance, Murailles si débloquée, Diplomatie) ;
3. les outils du bas (`hub.outils`) ;
4. le bandeau « À régler » (`hub.aregler`), seulement s'il est affiché ;
5. le bloc « Passer au niveau n » (`hub.amelioration`) : ce qu'il débloque et son prix ;
6. le bouton « Améliorer » (`hub.ameliorer`).

La dernière bulle envoie la visite. Le texte de chaque bulle est relu dans la page qu'il décrit (`Hub*Page`).

Étape 14 : action sur `hub.ameliorer` (points 13 et 14). Faite par le serveur (chantier lancé, puis niveau 2).

Le tuto de première ouverture du hub reste pour un joueur hors parcours (parcours fini ou colonie déjà avancée).

### 2.13 Arbre de compétences (point 15)

`SkillsWalk`, explications avec « Suivant », puis une action qui colle au texte. Chaque phrase est vérifiée dans le code ou les données de cette branche :
**Révision des textes** : Duncan joue sur le banc qui réunit cette branche et `feature/rpg-sorts-xp`, où `XpColonie` donne aussi de l'XP par bâtiment construit et par niveau d'hôtel de ville. Chaque phrase doit donc être **vraie sur les deux branches** : on ne dit que ce qui est commun, sans « seulement » ni « ne dépend pas de ».

1. `arbre.zone` : « L'arbre de compétences de ton personnage. Ses niveaux sont les tiens : ce n'est ni le niveau de ta colonie ni celui de ton hôtel de ville. » (vrai sur les deux : `getLevel(player)` est par joueur).
2. `arbre.onglets` : « Deux arbres, un par onglet : les classes et les armes. Chacun a son propre niveau. »
   - Vrai : deux catégories Puffish, `class_skills` et `weapon_skills`.
   - Courbes différentes dans `experience.json` : `(level*12)^1.6+100` et `(level*10)^1.6+100`.
3. `arbre.points` : « Tes points à dépenser et ta barre d'XP. » (`SkillsTreeProbe`). La phrase « Chaque niveau gagné rapporte un point » n'est **pas vérifiable dans ce dépôt** : seul `experience.json` y est surchargé, le `category.json` (points par niveau) vient du jar `skill_tree_rpgs`. L'implémenteur (E4) la lit dans le jar de `run/client/mods` ; si le jar ne le dit pas clairement, la phrase est retirée.
4. Sans ancre : « Battre des créatures te rapporte de l'XP. »
   - Vrai sur les deux branches : la source `puffish_skills:kill_entity` (XP lâchée + vie max / 40, partagée à 200 blocs) est dans `experience.json` ici et sur `feature/rpg-sorts-xp`.
   - Plus de « l'XP vient des créatures », qui devenait faux sur le banc. Une phrase sur l'XP de colonie s'ajoutera avec `feature/rpg-sorts-xp`, pas ici (le rapport le dit).
5. Action sur `arbre.onglets` : « Ouvre l'autre arbre. » Faite quand `SkillsTreeProbe.categoryChanged`. Le texte parle des deux arbres, l'action change d'arbre : c'est cohérent.

Plus aucune demande de cliquer sur une compétence d'arme. Les libellés anglais de Puffish (« Skills », « Points left ») ne sont pas à nous : on ne les traduit pas ici.

### 2.14 Les autres écrans

Visite commune d'une fenêtre de hutte (`HutWalk`, la première fois seulement, sur la première hutte visitée, en général l'entrepôt) :
- `hut.nav` (les pages du bâtiment) ;
- `hut.corps` ;
- `hut.niveau` (passer au niveau suivant, prix, condition du niveau d'hôtel de ville) ;
- `hut.reparer` ;
- `hut.outils` (Coffre, Aide, Colonie, Carte).

Ensuite, une ou deux bulles propres à chaque bâtiment, écrites après lecture de son code :
- Banque : `BankBody` ;
- Habitation : `HousingScreen` ou module ;
- Restaurant, Ferme, Bûcheron, Poulailler : modules MineColonies, production ;
- Taverne : fenêtre MineColonies de la taverne, à lire ;
- Relais commercial : `RelaisBody` ;
- Caserne : `GarrisonStats`, places ;
- Tour de garde : tir automatique, places ;
- Académie : `GarrisonBody`.

**Pas de texte inventé** : chaque phrase cite, dans le commentaire du code, la classe qui la rend vraie. Une phrase d'ambiance est marquée `// BROUILLON` et listée dans le rapport.

Recrutement (`GarrisonWalk`) :
- explication de `garnison.places` (« Places dans la garnison : n / m, données par la caserne et les tours ») ;
- explication du prix dans le bouton ;
- action sur `garnison.recruter`.

Faite par le serveur (`onRecrutement`). Refus (« Pas assez de couronnes », « Plus de place ») : le bandeau du `GarrisonBody` l'affiche déjà, et le guide reste sur l'action.

### 2.15 Accélération et récompenses

- **Accélération ×4** inchangée (`TutorialSpeed`). Elle s'étend d'elle-même aux nouveaux objectifs de construction (`Parcours.accelerated`). Les 5 premières habitations sont accélérées, une 6ᵉ posée pendant que les 5 sont encore en chantier l'est aussi (petit écart, assumé). La caserne niveau 1 passe de 30 s à 8 s.
- **Récompenses**, tableau du 2.5 : 40 Couronnes de plus (Taverne 5, Relais 5, Caserne 10, Tour 5, Académie 5, Recrutement 10). Total au trésor : 170, soit 34 % de 500.
  - Le plafond JUnit de 30 % passe à 35 %.
  - Justification : les nouvelles étapes coûtent 148 Couronnes (4 habitations de plus ×8, Taverne 8, Relais 8, Caserne 24, Tour 8, Académie 8, légionnaire 60). Le parcours coûte alors environ 236 Couronnes et rend 170 : il reste un coût net pour le joueur.
  - Ni Influence ni objet rare.

### 2.16 Influence

Rien n'est donné ni affiché. `Influence.java` n'est pas touché. Points de contact à lister dans le rapport :
- l'étoile ★ de l'en-tête du hub et du catalogue n'est **pas** présentée par la visite (le chantier `feature/influence-colonie` la change) ;
- `HubOverviewPage` ;
- le HUD.

## 3. Fichiers touchés

**Serveur** :
- `tutorial/Parcours.java` (étapes, `count`, visites, `acceptsVisit`) ;
- `tutorial/Tutorial.java` (`onBuilt` sur toute la colonie, `onRecrutement`, `holdsFoundingWindow`, dotation, file d'objets) ;
- `tutorial/TutorialData.java` (objets en attente) ;
- `tutorial/TutorialRewards.java` ;
- `tutorial/FirstOpen.java` (ids des nouvelles visites, révision) ;
- `garrison/Garrison.java` (crochet, une ligne) ;
- `region/CrateStores.java` (`storeStack`) ;
- `mixin/CreateColonyMessageMixin.java` (pas d'ouverture du hub en tuto) ;
- `colony/DoorSide.java` (nouveau, partagé avec le client) ;
- `dev/TutorielScenario.java` (nouvelles étapes, vraie dotation, vrai recrutement) ;
- `dev/gametest/TutorielTests.java`.

**Client** :
- `client/tutorial/` :
  - `Guides.java` (moteur seulement) ;
  - `Overlay.java` (Suivant, `ClickGate`, `BubblePlacement`) ;
  - `Anchors.java`, `Signals.java` ;
  - `TutorialHud.java` (textes, n/5, fin) ;
  - `WorldArrows.java` (proche/loin) ;
  - `FirstOpenGuides.java` ;
  - `SkillsTreeProbe.java` (`arbre.zone`) ;
  - nouveaux : `Walkthrough`, `ClickGate`, `BubblePlacement`, `ArrowAim`, `walk/*`.
- `client/catalogue/CatalogueScreen.java` (mode `fresh`, ancres).
- `client/build/BuildModeScreen.java` (fermeture différée, ancres), `client/build/BuildMode.java` (flèche verte), nouveau `client/build/PlacementClose.java`.
- `client/hut/` : `ColonyHubScreen.java`, `HubOverviewPage.java`, `UpgradeOffer.java`, `HutScreen.java`, `GarrisonBody.java`, `DepotBody.java`, `MineBody.java`, `RelaisBody.java` (ancres, une ligne chacune).
- `client/dev/UiScenarios.java`, `UiShot.java` (registre des cibles tuto par C3, puis rejeu par F1), nouveau `client/dev/SimulatedMouse.java`, nouveau paquet `client/dev/tuto/` (une classe de cibles par tâche, voir 6).
- `client/tutorial/ClientTutorial.java` (`freshCatalogue`, tâche C2).

**Tests JUnit** (`src/test/java/fr/kodistan/interregne/`) : `client/tutorial/WalkthroughTest`, `ClickGateTest`, `BubblePlacementTest`, `ArrowAimTest`, `NoAutoOpenTest` ; `client/build/PlacementCloseTest` ; `colony/DoorSideCatalogueTest` (+ ressource `doorside-sans-porte.txt`, remplie à la main) ; `colony/DoorSideRotationTest` ; `tutorial/ParcoursTest` et `TutorialRewardsTest` mis à jour.

**Outils et doc** :
- `mod/tools/planche.py` (planches de captures) ;
- `mod/tools/tuto_world.sh` (révision : `--scenario` exige une ligne PASS par étape **1 à 21**, plus le 2e joueur sur une étape de bâtiment et sur le recrutement sans achat ; sans cela le script restait vert avec les étapes 16 à 21 absentes) ;
- `mod/docs/fleche-porte.md` (nouveau, flèche verte) ;
- `mod/tools/gametest_repete.sh` (récupéré, 0.2) ;
- `mod/docs/tutoriel.md` ;
- `mod/docs/outils-de-test.md` (cibles nouvelles) ;
- ce document.

Aucun changement de `neo_version`, d'un mod, de `mod/env/`, ni de `launcher/`.

## 4. Points d'extension

- **Nouvelle étape** : une ligne dans `Parcours` (`building(id, type, niveau)` avec visite, ou `action(id)`), sa récompense dans `TutorialRewards`, et pour une action son crochet `Tutorial.on…`. Le guide générique fait le reste (catalogue, pose, chantier, bloc de hutte, `HutWalk`). Les bulles propres vont dans une classe `walk/`.
- **Nouvel écran** : `Anchors.mark` à la ligne du bouton, puis une classe `walk/` enregistrée.
- **Chantier n°2** (défense, attaque) : `Parcours.Chapitre.DEFENSE` et `TutorialHooks.AFTER_PARCOURS` restent tels quels. La fin (étape 21) reste la dernière étape du chapitre COLONIE.
- **Flèche de porte** : `DoorSide` sert aussi à RouteEnds, si un jour on veut aligner les routes sur le plan avant la pose.

## 5. Les retours de Duncan, un par un, et leur preuve

Légende des preuves : **J** = JUnit, **G** = GameTest, **S** = scénario serveur `tutoriel` (vraie colonie), **U** = capture UiShot (cible nommée), **R** = rejeu complet (5.17).

| # | Retour | Où | Preuve |
|---|---|---|---|
| 1 | Catalogue : visite STYLE → catégories → liste → description → prix → Placer, rien de présélectionné, clic Fondamentaux puis Hôtel de ville, description éclairée | `CatalogueWalk`, `CatalogueScreen` (`fresh`, ancres) | U `tuto:catalogue:*` (une capture par bulle, échelles 2, 3, 4) ; R ; `done.txt` lit `sélection: aucune` à l'ouverture |
| 2 | Après la pose : fermeture du mode construction et du catalogue, puis « va voir le chantier » | `PlacementClose`, `BuildModeScreen` | J `PlacementCloseTest` ; R (écran nul après Valider, carte « va voir ») |
| 3 | Hors tuto : un bâtiment unique ferme aussi la pose | `PlacementClose` + `UniqueHuts` | J `PlacementCloseTest` (les 6 uniques et un non-unique, hors tuto) ; U `pose-unique` (tuto suspendu : écran nul après Valider de l'entrepôt) |
| 4 | Attendre la fin du chantier, guider jusqu'au bloc de hutte, le joueur ouvre ; aucun écran seul | `CreateColonyMessageMixin`, `Parcours.acceptsVisit`, `Guides.worldTarget` | J `ParcoursTest` (visite refusée avant l'objectif), J `NoAutoOpenTest`, G (visite refusée pendant le chantier), S (aucune ouverture du hub après la fondation, lue par un compteur du mixin), R (`! écran ouvert seul` jamais écrit) |
| 5 | Visite du hub | `HubWalk` | U `tuto:hub:*` ; R |
| 6 | Flèche sur le bloc de hutte à l'intérieur | `ArrowAim`, `WorldArrows`, `TutorialHud` | J `ArrowAimTest` ; U `tuto-fleche-dedans` (joueur dans l'hôtel de ville, flèche dans le champ, ≤ 2 blocs au-dessus du bloc) |
| 7 | Visite de l'entrepôt et dotation | `WarehouseWalk`, `Tutorial`, `CrateStores.storeStack` | G (dotation à l'étape 3, une seule fois) ; S (rayons relus : caisses, pain, outils) ; U `tuto:entrepot:*` (écran avec la dotation) |
| 8 | Flèche verte de porte, tous bâtiments, tous styles | `DoorSide`, `BuildMode` | J `DoorSideCatalogueTest` (5.8 : justesse sur nos packs, porte réelle d'abord, désaccords listés, `SANS_PORTE` bornée et relue), J `DoorSideRotationTest` ; U `porte:<style>` sur 3 styles dont une rotation de 90° |
| 9 | Retirer « près de l'hôtel de ville » | `Guides`, `walk/*`, `TutorialHud` | J : `grep` de garde dans `NoAutoOpenTest` (le texte n'existe plus dans `client/tutorial`) ; R |
| 10 | 5 habitations **posées**, l'écran reste ouvert entre deux | `Parcours.count`, `PlacementClose` | J `ParcoursTest` (4 posées → pas atteint, 5 posées en chantier → atteint) ; G ; S (5 vraies habitations) ; R |
| 11 | « Niv. 2 » | analyse de `feature/rpg-sorts-xp` | 5.11 ; question 1 |
| 12 | Rien de présélectionné à chaque pose | `CatalogueScreen` | U `tuto:catalogue:categorie` sur l'étape du Bûcheron (`sélection: aucune`) ; R |
| 13 | Ancre et flèche sur « Améliorer » | `UpgradeOffer`/`HubOverviewPage`, `HubWalk` | U `tuto:hub:ameliorer` (`spot hub.ameliorer`, `spotclick … non cliqué : serveur`) |
| 14 | La bulle ne couvre jamais la cible | `BubblePlacement` | J `BubblePlacementTest` (5.2) ; U et R (`! bubble-over-spot` jamais écrit) |
| 15 | Arbre K en walkthrough | `SkillsWalk` | U `tuto:arbre:*` ; R |
| 16 | Taverne, Relais, Caserne, Tour, recrutement | `Parcours`, `Garrison` | G (une étape par test, au vrai point d'entrée) ; S (vrais chantiers, vrai `Garrison.buy`) ; R |

### 5.2 Bulle : la preuve JUnit

`BubblePlacementTest` balaie :
- les écrans en unités GUI des tailles demandées : 1553×1011 aux échelles 2, 3 et 4 (776×505, 517×337, 388×252) et 854×480 à l'échelle 2 (427×240) ;
- les cibles de toutes les ancres, aux positions relevées par UiShot ;
- une grille de cibles synthétiques (tailles 8 à 200, partout à l'écran) ;
- les textes réels les plus longs du tuto ;
- une police simulée à chasse fixe pire cas (6 par caractère).

Il affirme, pour chaque cas où une position existe : bulle entière à l'écran, aucune intersection avec la cible (marge 2) ni avec la boîte de la flèche. Et il affirme qu'une position existe pour toutes les cibles réelles. Le cas réel de la capture 30 (Améliorer à 388×252) est un cas nommé du test.

### 5.8 Flèche de porte : la preuve sur tout le catalogue

`DoorSideCatalogueTest` (JUnit, sans jeu) parcourt :
- tous les blueprints de hutte (bloc `minecolonies:colonybuilding` présent) de `blueprints/minecolonies/*` dans le jar de MineColonies (`libs/`, sur le classpath de test), sauf les styles exclus du catalogue (`StylePacks.EXCLUDED`, nom lu dans le `pack.json` de chaque dossier) ;
- nos packs `blueprints/interregne/**` ;
- les casernes fusionnées `interregne_caserne/`.

Il appelle `DoorSide` par l'adaptateur NBT. **Révision** : « un côté non nul » ne prouvait rien (une flèche fausse passait au vert), et la liste `SANS_PORTE` écrite par le test lui-même s'auto-validait. Le test vérifie désormais :
- **justesse sur la vérité connue** : pour nos 4 packs validés par Duncan (`commerce/relais`, `regions/banque`, `regions/depot`, `mine/mine`, ceux de `BlueprintEntranceTest`), le côté de `DoorSide` est celui d'`entrance()` à tous les niveaux. Échec sinon ;
- **justesse sur les plans de MineColonies** : le côté rendu vient d'une porte réelle (règle 1) ou d'une ouverture traversante (règle 2), jamais de la seule baie. Le test compare aussi la règle de la baie seule et écrit les **désaccords** (plan, côté porte, côté baie) dans `build/doorside-desaccords.txt` ; leur nombre est recopié dans le rapport, avec 5 désaccords tirés au hasard vérifiés par capture `porte:` (la porte est-elle bien de ce côté ?) ;
- **chaque blueprint a un côté**, ou il est dans `SANS_PORTE` (fichier de ressources de test, un chemin par ligne). Le test écrit les manquants dans `build/doorside-sans-porte.txt` **mais ne remplit jamais la liste lui-même** : l'implémenteur la recopie à la main après avoir ouvert au moins 3 de ces plans (capture ou lecture NBT), et la liste est **bornée** : le test échoue si elle dépasse 5 % des plans de hutte du catalogue, ou si un de nos packs (`interregne/**`) y figure. Une nouvelle hutte sans porte fait échouer le test.

Il vérifie aussi qu'un même bâtiment a la porte du même côté à tous ses niveaux, quand c'est le cas dans `check_blueprints.py` (sinon, ligne d'avertissement, pas un échec : ce sont les plans de MineColonies).

Captures : `porte:<style>` dans UiShot met le mode construction avec un bâtiment posé dans un style donné (sélection du pack comme la galerie des styles : `StructurePacks.selectedPack`), vu de dessus. Trois styles au moins (Savane urbaine, Calédonie, un style médiéval), et un bâtiment à porte latérale.

### 5.11 « NIVEAU SUPÉRIEUR » : la cause

Lu sur `feature/rpg-sorts-xp` (en lecture seule, `git show`) et sur cette branche :
- `XpColonie.montant(BATIMENT, 1)` = `batimentParNiveau × 1` = **30 XP** par bâtiment niveau 1. L'hôtel de ville niveau 1 ne donne rien (`niveau >= 2`) ; **niveau 2 : 250 × 2 = 500 XP** (`hotelDeVilleParNiveau`, `Config.java` de cette branche, l. 698-712). **Relais commercial niveau 1 : 200 XP** (`Source.RELAIS`, au lieu des 30 d'un bâtiment).
- `XpPuffish` donne cette XP à **chaque** catégorie débloquée : `class_skills` **et** `weapon_skills`.
- Courbes (cette branche, `data/skill_tree_rpgs/puffish_skills/categories/*/experience.json`) : classe `(level*12)^1.6 + 100`, arme `(level*10)^1.6 + 100`.
- **Indice de départ (révision, la 1ʳᵉ version l'avait omis)** : `ExperienceCurve.getRequired` de Puffish (0.19.2, lu par `javap`) remplit son cache depuis l'indice 0, donc le premier passage coûte `f(0) = 100 XP` **pour les deux arbres**, le deuxième `f(1)` = 140 (arme) ou 153 (classe). En cumul : 100 pour le 1ᵉʳ niveau gagné des deux arbres, puis 240 (arme) et 253 (classe). La 1ʳᵉ version (seuils 140 et 153 dès le départ, « Habitation 150, Restaurant 180 ») est donc **fausse ou au mieux non établie**.
- Ce que montre la capture 27 dépend aussi de la valeur affichée : `MonteeNiveauServeur` lit `getLevel(player)` et envoie `avant`/`apres` ; si Puffish part du niveau 0 et que l'écran affiche `apres` tel quel, « Niv. 2 » correspond au cumul 240 / 253 (8ᵉ et 9ᵉ bâtiment à 30 XP), pas au 5ᵉ et au 6ᵉ. Si l'écran affiche `apres + 1` ou si Puffish part de 1, c'est autre chose. **Non tranché par la lecture.**
- `MonteesEnAttente` ne fusionne que ce qui monte dans la même fenêtre : au 1ᵉʳ seuil (100), les deux arbres montent ensemble, une seule annonce fusionnée ; aux seuils suivants, les courbes divergent, deux annonces.
- Avec le nouveau parcours (21 étapes), il y a **plus** d'annonces que dans le n°1, pas autant : l'hôtel de ville niveau 2 (+500 XP d'un coup, étape 14) fait sauter plusieurs niveaux, et le Relais (+200, étape 16) en ajoute. « Le phénomène reste » était incomplet.

**Explication probable**, à confirmer : ce n'est pas la même montée affichée deux fois, mais deux arbres à courbes différentes nourris par une seule source, et des annonces qui tombent pendant que le joueur construit, sur un écran qui ne dit pas « ton personnage ».

**Preuve exécutée demandée (tâche E4)** avant que le rapport écrive la cause :
- relire dans le jar Puffish (`run/client/mods`, `javap -c`) `getLevel` et `getRequired` pour l'indice de départ, et dans `MonteeNiveauHud` (`git show feature/rpg-sorts-xp:…`) la valeur affichée ;
- rejouer le parcours en XP par un petit calcul exécuté (script Python `-I` dans le scratch, avec les courbes de `experience.json`, les montants de `Config` et l'ordre du 2.5), sortie recopiée dans `.claude/oneshot/tutoriel-1b/niv2.md` : à quelle étape chaque arbre monte, combien d'annonces ;
- si le journal « XP de colonie » du banc est disponible en lecture (`run/` du banc, sans y écrire), le citer en plus.
Si les deux lectures ne concordent pas, le rapport dit « cause probable » et non « cause prouvée ».

Correctifs possibles, tous sur `feature/rpg-sorts-xp` (question 1) :
- (a) même courbe pour les deux arbres ;
- (b) la bannière nomme l'arbre en gros et dit « Ton personnage » (« Arme : Niv. 2 ») ;
- (c) retenir l'annonce d'un arbre quelques secondes si l'autre est proche de monter.

Preuve à fournir dans le rapport : la sortie du calcul exécuté ci-dessus, avec les fichiers et lignes cités. Et, si Duncan l'autorise sur sa branche, un test `MonteesEnAttenteTest` qui rejoue la suite d'XP du parcours.

### 5.17 Rejeu complet du parcours, captures 2, 3, 4

Nouvelle cible UiShot **`tuto-rejeu`**, sur une copie neuve de `Tuto_premiere_connexion` refaite par `tools/tuto_world.sh`, client caché et muet (volume master à 0 dans `run/client/options.txt` avant le lancement). Elle joue le parcours **comme un joueur**, sans forcer d'état :
- la baguette est utilisée (clic droit simulé, `gameMode.useItem`) ;
- les clics vont au centre de la cible éclairée, ou au centre de « Suivant », **par un clic simulé qui poste les événements d'une vraie souris** (révision). L'ancien `UiShot.click` appelle `screen.mouseClicked` puis `mouseReleased` directement ; or `ScreenEvent.MouseButtonPressed.Pre`, sur lequel `Overlay` branche « Suivant », « Passer » et `ClickGate`, n'est posté que par `MouseHandler` via `ClientHooks.onScreenMouseClickedPre` : un clic du rejeu n'aurait jamais vu `ClickGate`, « Suivant » n'aurait jamais avancé, et la preuve « clic hors zone refusé » aurait été un faux positif. Nouvelle classe **`client/dev/SimulatedMouse`** : `click(screen, x, y)` appelle `ClientHooks.onScreenMouseClickedPre(screen, x, y, 0)` ; si l'événement n'est pas annulé, `screen.mouseClicked`, puis `ClientHooks.onScreenMouseClickedPost` ; même chose pour le relâchement (`onScreenMouseReleasedPre/Post`). Les cibles tutoriel l'utilisent. L'ancien `UiShot.click` et `PlayDriver` (l. 551) restent tels quels pour les autres cibles, pour ne rien changer hors tuto ;
- le fantôme est posé par un clic sur le sol, à une place prévue par un plan fixe : une grille autour du point d'apparition, une case par bâtiment, assez grande pour la caserne ;
- les chantiers accélérés sont attendus ;
- pour entrer dans un bâtiment, une commande `/tp` met le joueur à 2 blocs du bloc de hutte, regard vers lui. **C'est le seul raccourci** : on ne simule pas la marche. Puis un clic droit simulé sur le bloc (`gameMode.useItemOn`) ;
- Récolte et Filons : vrai « Récolter » / « Ramasser », puis attente de `GAME_MIN_MS` et « Encaisser » ;
- recrutement : vrai clic sur « Recruter un légionnaire ».

À chaque bulle nouvelle (changement de `Shown`), la capture se fait aux **échelles 2, 3 et 4** (`options.guiScale`, puis deux images de rendu) sur 1553×1011. Les fichiers s'écrivent dans `run/client/uishot/tuto-rejeu/<nn>-<étape>-<guide>-<index>_s<échelle>.png`, dans le propre sous-dossier de la tâche.

À chaque bulle, `done.txt` écrit :
- `spot` ;
- `bubble` ;
- `! bubble-over-spot` ou `! bubble-cut` ;
- `! nospot` ;
- `clic hors zone refusé` : un clic simulé (`SimulatedMouse`) loin de la cible, sur un widget réel de l'écran choisi hors zone, avec l'état de l'écran relu avant et après, qui doit être inchangé, **et** la ligne de journal `Tutoriel : clic hors zone refusé` lue dans `latest.log`. Les deux sont exigés : un état inchangé sans ligne de journal est écrit `! clic hors zone non vu`, pas compté comme preuve ;
- `! écran ouvert seul` : un écran apparu sans clic simulé dans les 20 ticks d'avant ;
- en fin de rejeu, la ligne `rejeu : 21/21 étapes faites` (ou la première bloquée).

Les captures à part demandées par la fiche sont aussi dans ce rejeu :
- la flèche sur le bloc de hutte dans l'hôtel de ville, vue à la première personne juste après le `/tp` ;
- l'écran de l'entrepôt avec sa dotation.

Les fantômes dans 3 styles sont des cibles `porte:<style>`, parce que le rejeu ne garde qu'un style.

**Planches** : `tools/planche.py` (Python, `-I`, Pillow comme les `render_*.py`) assemble une planche par étape (les trois échelles côte à côte, légende = texte de la bulle et lignes `!`). Elles vont dans `run/client/uishot/tuto-rejeu/planches/`, et le rapport donne ce chemin.

**Relecture avec l'œil de Duncan** : un agent critique lit toutes les planches, note sur 20 et argumente :
- est-ce compris ?
- est-ce lisible ?
- la bonne zone est-elle éclairée ?
- la bulle couvre-t-elle la cible ?
- le clic hors zone est-il refusé (ligne `clic hors zone refusé`) ?

Objectif ≥ 17. Une note plus basse se dit, avec ce qui manque.

Durée estimée : 21 étapes, environ 70 bulles, ×3 échelles ≈ 210 captures, environ 12 à 15 min de client (chantiers de 8 s compris).

## 6. Découpage en tâches (révisé)

Révision : la 1ʳᵉ version affirmait que T3, T5 et T6 ne touchaient pas les mêmes fichiers, alors que leurs preuves U ajoutaient toutes des cibles dans `UiShot.java` et `UiScenarios.java` (attribués au seul T8), et que `ClientTutorial.freshCatalogue()` n'était à personne. Les tâches tournent en parallèle dans le même worktree : un fichier = une tâche, ou un lien de dépendance.

**Cibles UiShot sans conflit.** La tâche C3 crée une fois pour toutes un paquet `client/dev/tuto/` avec une classe de cibles **par tâche**, vides au départ, déjà branchées dans `UiScenarios` : `PoseShots` (E1), `HubShots` (E2), `BatimentShots` (E3), `ArbreShots` (E4), `FlecheShots` (E5), `PorteShots` (D2). Chaque tâche n'écrit que dans la sienne. `UiShot.java` et `UiScenarios.java` ne sont modifiés que par C3, puis par F1 (rejeu), qui vient après toutes les autres.

| Id | Tâche | Fichiers (propriétaire unique) | Après |
|---|---|---|---|
| S1 | Parcours et règles serveur pures | `tutorial/Parcours`, `TutorialRewards`, `FirstOpen` ; tests `ParcoursTest`, `TutorialRewardsTest` | — |
| S2 | Événements serveur | `tutorial/Tutorial`, `TutorialData`, `garrison/Garrison`, `region/CrateStores`, `mixin/CreateColonyMessageMixin` | S1 |
| S3 | Scénario, GameTests, script | `dev/TutorielScenario`, `dev/gametest/TutorielTests`, `tools/tuto_world.sh` | S2 |
| C1 | Moteur pur | `client/tutorial/Walkthrough`, `ClickGate`, `BubblePlacement` + tests | — |
| C2 | Branchement du moteur | `client/tutorial/Guides`, `Overlay`, `Anchors`, `Signals`, `ClientTutorial`, `FirstOpenGuides`, `walk/Walks` ; `NoAutoOpenTest` | C1, S1 |
| C3 | Outillage UiShot | `client/dev/UiShot`, `UiScenarios`, `SimulatedMouse`, squelettes `client/dev/tuto/*Shots` | C2 |
| D1 | Porte : règle et test catalogue | `colony/DoorSide`, `colony/NbtGrid`, `DoorSideCatalogueTest`, ressource `doorside-sans-porte.txt` | — |
| D2 | Porte : flèche verte en jeu | `client/build/BuildMode`, `client/build/BlueprintGrid`, `client/dev/tuto/PorteShots`, `mod/docs/fleche-porte.md` | D1, C3 |
| E1 | Catalogue et pose | `client/catalogue/CatalogueScreen`, `client/build/BuildModeScreen`, `PlacementClose` + test, `walk/CatalogueWalk`, `walk/BuildWalk`, `client/dev/tuto/PoseShots` | C3, S1 |
| E2 | Hub, hutte commune, entrepôt | `client/hut/ColonyHubScreen`, `HubOverviewPage`, `UpgradeOffer`, `HutScreen`, `walk/HubWalk`, `HutWalk`, `WarehouseWalk`, `client/dev/tuto/HubShots` | C3 |
| E3 | Bâtiments, garnison, boutiques | `client/hut/DepotBody`, `MineBody`, `RelaisBody`, `GarrisonBody`, `BankBody`, écrans de boutique, `walk/DepotWalk`, `MineWalk`, `GarrisonWalk`, `BuildingWalks`, `BuildingAnchors`, `ShopWalks`, `client/dev/tuto/BatimentShots` | C3 |
| E4 | Arbre K et analyse Niv. 2 | `client/tutorial/SkillsTreeProbe`, `walk/SkillsWalk`, `client/dev/tuto/ArbreShots`, `.claude/oneshot/tutoriel-1b/niv2.md` | C3 |
| E5 | Flèches et carte du HUD | `client/tutorial/ArrowAim` + test, `WorldArrows`, `TutorialHud`, `Guides` (`card`, `worldTarget` seulement) , `client/dev/tuto/FlecheShots` | C3 |
| F1 | Outil de rejeu et doc | `client/dev/UiShot`, `UiScenarios` (cible `tuto-rejeu`), `tools/planche.py`, `tools/gametest_repete.sh`, `mod/docs/tutoriel.md`, `mod/docs/outils-de-test.md` | S3, D2, E1, E2, E3, E4, E5 |

Règles :
- E1 ne modifie pas `BuildMode.java` (à D2) : ce dont la fermeture différée a besoin se lit par les accesseurs existants ou s'ajoute dans `BuildModeScreen`.
- `Guides.java` : C2 (moteur), puis E5 seul (`card`, `worldTarget`). Aucune autre tâche d'écran n'y touche : les visites passent par `walk/Walks`.
- `Anchors.java` : C2 seul (constantes et cœurs). Les ancres propres aux bâtiments vont dans `walk/BuildingAnchors.java` (E3).
- La doc d'une fonction est dans sa tâche (javadoc, `fleche-porte.md` pour D2). `mod/docs/tutoriel.md` et `outils-de-test.md` sont à F1 seul, qui reprend ce que chaque tâche a écrit dans son message de commit.
- Un seul client à la fois par le verrou : chaque tâche fait **au plus un** lancement UiShot avec toutes ses cibles, dans son sous-dossier.
- Le rejeu complet, la régénération du monde `Tuto_premiere_connexion` après le dernier commit qui touche le parcours, les planches et la relecture « œil de Duncan » relèvent du contrôle d'intégration, pas d'une tâche.

## 7. Risques

1. **Blocage des clics trop strict.** Une ancre mal placée enfermerait le joueur. Parades :
   - rien n'est bloqué quand l'ancre attendue manque ;
   - Échap et « Passer le tuto » passent toujours ;
   - `ClickGateTest` ;
   - le rejeu clique par `SimulatedMouse`, qui poste les mêmes événements NeoForge qu'une vraie souris (`ClientHooks.onScreenMouseClickedPre`) : il passe par `ClickGate` et trouverait une cible inatteignable (révision : l'appel direct à `screen.mouseClicked` l'aurait contourné).
2. **Fenêtres qui ne sont pas à nous** (taverne, tour de garde : fenêtres BlockUI de MineColonies possibles). On ne peut pas y poser d'ancre précise. Le walkthrough y est en bulle sans zone, et on le dit dans le rapport. À vérifier en premier par E3 : `BOWindowMixin` ne remplace que certaines fenêtres (`WindowHutWorkerModulePlaceholder`, `WindowHutLiving`, et cas nommés).
3. **Recrutement refusé.** `enlist` rend null si la colonie ne peut pas prendre un citoyen de plus (`createAndRegisterCivilianData`). La capture 29 montre « Citoyens 4 / 3 ». À vérifier dans le scénario sur une vraie colonie, avant d'écrire le texte. Si le plafond bloque, le parcours doit garantir la place (habitations suffisantes, ou explication « construis une habitation »).
4. **Caserne hors colonie.** `CaserneRules` refuse une caserne dont l'empreinte, tours comprises, dépasse la colonie (rayon de revendication au niveau 2). Le plan de pose du rejeu et le texte de l'étape (« pose-la près du centre ») doivent en tenir compte. Le scénario le prouve.
5. **Fermeture différée et refus par le chat.** On compte sur la vue de colonie (déjà utilisée par le n°1 pour « Pose envoyée »). Le délai de 2 s sans refus peut fermer avant un refus très tardif. La carte du HUD dit alors « La pose n'a pas été acceptée », comme au n°1.
6. **Visite à chaque bâtiment** : plus long pour le joueur (environ 15 bulles de plus). Les explications propres à chaque bâtiment sont courtes (1 ou 2), et la visite commune de la hutte n'a lieu qu'une fois.
7. **Portes non détectées.** Certains plans de MineColonies n'ont ni baie ni porte au niveau de la hutte. Ils sont listés, pas devinés.
8. **Budget de temps** (8 h). Ordre de repli si le temps manque :
   - garder : 1, 2, 4, 7, 10, 12, 13, 14, 16, le blocage des clics, « Suivant », le rejeu ;
   - réduire d'abord les bulles propres aux bâtiments du n°1 (Banque, Restaurant, Ferme, Bûcheron, Poulailler : visite commune seule) ;
   - le rapport dit ce qui a été réduit.
9. **Effets de bord hors tuto** :
   - la fermeture des bâtiments uniques et la flèche verte touchent tous les joueurs (voulu par la fiche) ;
   - la fenêtre de fondation retenue seulement en tuto.
10. **Banc** : sur `test/banc-2026-12-12`, les 6 bâtiments de plus donnent plus d'XP de colonie, donc plus d'annonces de montée pendant le parcours. Hors de cette branche, signalé.
11. **Merge avec `feature/influence-colonie`** : en-tête du hub et `HubOverviewPage` touchés des deux côtés (ancres seulement ici, une ligne par ancre).

## 8. Ce qui reste fixe

- NeoForge et les versions de mods : rien n'est touché.
- Pas de Blockbench : la flèche verte et la flèche proche sont dessinées par code.
- Pas d'Influence, pas d'objet rare. La phrase sur la cité à la fin reste un brouillon signalé (texte d'ambiance réservé).
- Avancement par colonie, accélération ×4, accroche du chantier n°2 : inchangés.
- Rien de poussé, pas de PR, pas de `publishSave`.

## 9. Questions pour Duncan

Reprises dans le retour du chantier.

1. Niv. 2 (point 11) : sur quelle branche corriger, et comment (même courbe pour les deux arbres, bannière qui nomme l'arbre et dit « ton personnage », ou annonce regroupée) ?
2. Pendant une explication, la zone éclairée n'est pas cliquable (seul « Suivant »), pour qu'un clic ne casse pas la visite. D'accord ?
3. Une visite guidée (bloc de hutte, puis walkthrough) pour **chaque** bâtiment du parcours, ou seulement pour ceux de la fiche ?
4. Catalogue sans présélection : seulement pendant le tuto, ou pour tout le monde ?
5. Hub qui s'ouvre seul après la fondation : supprimé seulement pendant le tuto. Hors tuto, on le garde ?
6. Étape des 5 habitations : validée à la 5ᵉ **pose**, comme le dit la fiche (révision), avec un seul compteur « posées : n / 5 ». Préférez-vous qu'elle attende la fin des 5 chantiers ?
7. Fermeture après la pose (point 3) : aussi pour un bâtiment dont le quota est atteint (Mine à couronnes, une seule au niveau 1), ou seulement pour les bâtiments uniques ?
8. Le recrutement demande l'Académie de combat, absente de la fiche : on l'ajoute au parcours. D'accord ? L'archère (Champ de tir, niveau 3) reste hors parcours ?
9. Récompenses : 170 Couronnes au total (plafond passé de 30 % à 35 % de la fondation). D'accord ?
10. Dotation de l'entrepôt : 2 caisses de bois, 2 de pierre, 16 pains, une pioche, une hache et une pelle en pierre. D'accord ?

## 10. Révision après critique (2026-12-12)

21 critiques reçues, dont 4 en double (rejeu et `ClickGate` deux fois, porte deux fois, découpage deux fois, 2e joueur deux fois). Chacune a été relue contre le code avant d'être retenue. **Aucune n'est écartée** : toutes sont vérifiées exactes. Nuances seulement :

| Critique | Vérifié dans | Verdict | Où c'est corrigé |
|---|---|---|---|
| Le rejeu contourne `ClickGate` (`screen.mouseClicked` direct) | `UiShot.java:631-635`, `Overlay.java:95-105` ; `ClientHooks.onScreenMouseClickedPre/ReleasedPre` présents dans NeoForge 21.1.216 (`javap`) | retenue | 5.17 (`SimulatedMouse`), 7.1. `PlayDriver` n'est pas changé : il ne sert pas au tuto |
| « Suivant »/« Passer » transmis à l'écran dessous | `Overlay.java:96-105` (appui sur « Passer » seul annulé, pas de relâchement) | retenue | 2.2 (appui et relâchement pris par la bulle) |
| Appui et relâchement jugés séparément | conception 2.2 | retenue | 2.2 (« un seul verdict par clic ») |
| Règle de la baie non éprouvée sur MineColonies ; test creux ; `SANS_PORTE` auto-validée | `BlueprintEntranceTest` (4 packs), `check_blueprints.py` `entrance()` | retenue | 2.10 (porte réelle d'abord), 5.8 (justesse, désaccords, liste bornée relue à la main) |
| Bulle impossible hors des grandes zones à 388×252 | table des ancres | retenue | 2.3 (cœur de zone), 2.4 |
| UiShot/UiScenarios édités en parallèle ; `ClientTutorial` sans propriétaire ; ancres propres manquantes | §6 et §3 de la 1ʳᵉ version | retenue | 6 (une classe de cibles par tâche, propriétaires uniques), 2.4 (`BuildingAnchors`) |
| Valider : impossible de corriger un fantôme mal placé | `PlacementCheck.java:61` | retenue | 2.2 (zone du mode construction élargie au dock et au Catalogue) |
| Visite impossible après démolition ; recrutement d'un 2e joueur | `Parcours.java:111-117`, `Tutorial.java:278-312` | retenue | 2.5 (visite caduque, recrutement sans achat, coût chiffré) |
| Visites communes non persistées | `Tutorial.java:337-343`, `FirstOpen.isKnown` | retenue | 2.1 (ids ajoutés à `FirstOpen.ALL`) |
| Présélection revenue dès la 2ᵉ habitation | 2.9 | retenue | 2.9 |
| Niv. 2 : indice de départ, HdV 2 (500 XP) et Relais (200 XP) oubliés ; « un point par niveau » invérifiable | `Config.java` et `XpColonie.java` de `feature/rpg-sorts-xp` (relus), `experience.json` seul ici | retenue | 0.1, 5.11 (preuve exécutée exigée, cause dite « probable » sinon), 2.13 |
| Fermeture différée qui ferme la fondation ou le choix de culture | `TownHallPlacementMixin` (`interregne$openFounding`), `FarmChoice.java:52-68` | retenue | 2.7 (garde d'identité, pas de délai pour l'hôtel de ville) |
| `tuto_world.sh --scenario` figé à 15 étapes | `tuto_world.sh:22, 98-104` | retenue | 3, tâche S3 |
| Habitations : posées (fiche) contre finies (conception) | fiche point 10 | retenue : on suit la fiche | 2.5, 5, question 6 |
| Double rotation de la flèche de porte | `BuildMode.java:337-339, 354` | retenue | 2.10 |
| Textes de l'arbre K faux sur le banc | `XpColonie.java:60-66` ; `kill_entity` encore présent sur `feature/rpg-sorts-xp` | retenue | 2.13 (phrases vraies sur les deux branches) |
