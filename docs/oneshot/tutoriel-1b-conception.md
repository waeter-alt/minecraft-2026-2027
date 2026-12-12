# Conception : Tutoriel 1b (walkthroughs, clics bloqués, retours de Duncan)

Chantier `tutoriel-1b`, branche `feature/tutoriel-1b` (worktree `tutoriel-810506`), base `59868c84`. Référence : `.claude/oneshot/tutoriel-1b/fiche.md`. Ce document couvre toute la fiche : architecture, fichiers, points d'extension, risques, preuve de chaque critère de « fini », découpage en tâches.

## 0. À lire d'abord : ce qui est impossible ou contradictoire dans la fiche

1. **Point 11 (« NIVEAU SUPÉRIEUR »), impossible à corriger sur cette branche.** L'écran de montée de niveau (`client/rpg/niveau/MonteeNiveauHud`), l'XP de colonie (`rpg/xp/XpColonieEvents`) et la détection (`rpg/niveau/MonteeNiveauServeur`, `MonteesEnAttente`) n'existent que sur `feature/rpg-sorts-xp`. Ils ne sont ni sur `main` ni sur `feature/tutoriel-1b`. Duncan les a vus parce que le banc `test/banc-2026-12-12` fusionne les deux branches (`f29739f4`, `c2532dc5`). Corriger la cause, ou changer le texte de l'écran, veut dire écrire sur une autre branche, ou fusionner `feature/rpg-sorts-xp` ici : une PR mêlerait deux sujets (règle n°1 du `CLAUDE.md`).
   - **La cause est trouvée par lecture** (preuve chiffrée au 5.11) : deux arbres, deux courbes d'XP différentes, la même XP de colonie donnée aux deux. L'arbre d'arme passe niveau 2 au 5ᵉ bâtiment, l'arbre de classe au 6ᵉ. Ce sont donc deux annonces « Niv. 2 » à un bâtiment d'écart, chacune pour un arbre différent. Ce n'est pas la même montée affichée deux fois.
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

**Minuteurs supprimés** :
- `Guides.READ_MS` ;
- `Guides.FIN_MS` : la fin devient une explication avec « Suivant » (0.3) ;
- `REFUSED_SHOW_MS` : la ligne « La pose n'a pas été acceptée » reste jusqu'à la prochaine ouverture du catalogue ;
- le fondu de la bulle au survol est gardé : ce n'est pas une disparition.

Il reste « Pose envoyée… » (3 s, `PLACE_WAIT_MS`) : c'est un état d'attente du serveur, pas un encart. Il est remplacé par l'état suivant (chantier, ou refus qui reste affiché).

### 2.2 Clics bloqués hors de la zone éclairée

Nouvelle classe pure **`client/tutorial/ClickGate`** : `allows(x, y, spot, nextButton, skipLink, explain)`, sans Minecraft, testée en JUnit (`ClickGateTest`). Règles :
- Pas de guide montré sur l'écran (`Guides.shown(screen) == null`) : tout passe. Le tuto n'enferme jamais un écran qu'il ne guide pas.
- Un clic sur « Suivant » ou sur « Passer le tuto » passe toujours.
- **Étape d'action** : un clic dans la zone éclairée passe, tout autre clic est refusé.
- **Étape d'explication** : seul « Suivant » passe, la zone éclairée comprise. Choix, sinon un clic sur un onglet éclairé pour être présenté changerait de page et casserait la visite (question 2).
- **Action sans ancre sur un écran sans fenêtre** (mode construction, « Clique sur le sol ») : la zone autorisée est l'écran entier moins ce que le mode dessine par-dessus (`BuildModeScreen.occupied()`).
- **Cible attendue mais absente** (ancre non marquée par l'écran) : rien n'est bloqué. Une ancre fausse ne doit jamais piéger le joueur. UiShot le signale (`! nospot`).
- Cible hors de sa zone de défilement (« Fais défiler ») : la molette passe toujours.

Branchements dans `Overlay` :
- `ScreenEvent.MouseButtonPressed.Pre` et `MouseButtonReleased.Pre` : annulés si `ClickGate` refuse, avec une ligne de journal `Tutoriel : clic hors zone refusé (<écran>, x, y)`. Cette ligne sert de preuve au rejeu.
- `ScreenEvent.MouseDragged.Pre` : même règle.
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

**Toutes les constantes d'ancre sont ajoutées en une fois par la tâche moteur (T2)** dans `Anchors`, avant les tâches d'écran, pour éviter les conflits. Liste fermée :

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

Les ancres du n°1 restent. Chaque `Anchors.mark` se pose **à la ligne du `Hit` ou du dessin**, avec les mêmes valeurs (règle du n°1).

### 2.5 Étapes du parcours : ordre final

`Parcours.Etape` gagne un champ `count` (1 par défaut). Il vaut 5 pour les habitations : l'objectif est atteint quand la colonie a au moins 5 bâtiments du type au niveau voulu.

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

Dans `CatalogueScreen`, un drapeau `fresh` est mis à l'ouverture quand `ClientTutorial.freshCatalogue()` est vrai. C'est le cas quand le tuto est actif et que l'étape courante est une construction sans chantier, ou que le tuto de première ouverture du catalogue n'est pas vu.
- `need` reste non nul (pour ne rien casser) mais n'est pas dessiné comme choisi : aucun onglet en surbrillance.
- `visible()` rend une liste vide.
- La colonne du milieu dit « Choisis une catégorie à gauche. », la colonne de droite « Choisis un bâtiment pour voir sa description et son prix. ».
- `Placer` est grisé.
- Le chargement (`tick()`) ne sélectionne rien.
- Le clic sur une catégorie lève `fresh` mais **ne sélectionne pas la première carte** tant que le tuto est actif (point 12).
- `lastNeed` n'est pas lu en mode `fresh`.

Hors tuto, rien ne change (question 4).

### 2.10 Flèche verte de porte (tous bâtiments, tous styles, tuto ou pas)

Nouvelle classe pure **`colony/DoorSide`**, sans Structurize, sur une interface `BlockGrid` (taille, nom et propriétés d'un bloc en x, y, z, et position et `facing` du bloc de hutte). Elle reprend la règle déjà éprouvée de `check_blueprints.py` `entrance()` et de `BlueprintEntranceTest` :
- partir du bloc de hutte dans le sens de son `facing`, au niveau de la hutte ;
- la baie de porte est la dernière case couverte avec un mur ou un pilier des deux côtés.

Résultat : le côté (N, S, E, O) et la case de la baie, dans le repère du blueprint.

Si cette règle ne trouve rien, un repli : la porte (`*_door`, moitié basse) la plus proche du bord de la boîte, au niveau de la hutte, côté vers l'extérieur (règle de `RouteEnds.atDoor`). Rien du tout : `null`, et le blueprint est listé.

Deux adaptateurs :
- `NbtGrid` (NBT du fichier `.blueprint`, palette lue par nom, comme `BlueprintEntranceTest` : Create n'est pas chargé en JUnit) ;
- `BlueprintGrid` côté client (`Blueprint.getStructure()`, `getPalette()`, `getTileEntities()`).

**Rendu** (`BuildMode.onRender`, à côté de l'empreinte colorée) :
- une flèche plate verte au sol (quads de `debugQuads`, comme `WorldArrows`), de 3 blocs, posée devant la baie, à l'extérieur de l'empreinte, pointant vers l'extérieur ;
- tournée et retournée selon le `RotationMirror` du fantôme ;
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
1. `arbre.zone` : « L'arbre de compétences de ton personnage : il ne dépend pas de ta colonie ni de son hôtel de ville. »
2. `arbre.onglets` : « Deux arbres, un par onglet : les classes et les armes. Chacun a son propre niveau. »
   - Vrai : deux catégories Puffish, `class_skills` et `weapon_skills`.
   - Courbes différentes dans `experience.json` : `(level*12)^1.6+100` et `(level*10)^1.6+100`.
3. `arbre.points` : « Tes points à dépenser et ta barre d'XP. Chaque niveau gagné rapporte un point. » (`SkillsTreeProbe`).
4. Sans ancre : « Sur ce serveur, l'XP vient des créatures que tu bats. »
   - Vrai sur cette branche : source `puffish_skills:kill_entity`, XP lâchée + vie max / 40, partagée à 200 blocs.
   - Elle sera fausse au merge de `feature/rpg-sorts-xp` : le rapport le dit, comme au n°1.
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
- `client/dev/UiScenarios.java`, `UiShot.java` (rejeu, cibles porte et flèche dedans).

**Tests JUnit** (`src/test/java/fr/kodistan/interregne/`) : `client/tutorial/WalkthroughTest`, `ClickGateTest`, `BubblePlacementTest`, `ArrowAimTest`, `NoAutoOpenTest` ; `client/build/PlacementCloseTest` ; `colony/DoorSideCatalogueTest` ; `tutorial/ParcoursTest` et `TutorialRewardsTest` mis à jour.

**Outils et doc** :
- `mod/tools/planche.py` (planches de captures) ;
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
| 8 | Flèche verte de porte, tous bâtiments, tous styles | `DoorSide`, `BuildMode` | J `DoorSideCatalogueTest` (5.8) ; U `porte:<style>` sur 3 styles |
| 9 | Retirer « près de l'hôtel de ville » | `Guides`, `walk/*`, `TutorialHud` | J : `grep` de garde dans `NoAutoOpenTest` (le texte n'existe plus dans `client/tutorial`) ; R |
| 10 | 5 habitations, l'écran reste ouvert entre deux | `Parcours.count`, `PlacementClose` | J `ParcoursTest` (4 → pas atteint, 5 → atteint) ; G ; S (5 vraies habitations) ; R |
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

Il appelle `DoorSide` par l'adaptateur NBT. Le test passe si :
- chaque blueprint a un côté ;
- ou il est dans une liste figée `SANS_PORTE` (fichier de ressources de test, un chemin par ligne).

Cette liste est écrite par le test au premier passage dans `build/doorside-sans-porte.txt` et recopiée dans le rapport. Une nouvelle hutte sans porte fait échouer le test.

Il vérifie aussi qu'un même bâtiment a la porte du même côté à tous ses niveaux, quand c'est le cas dans `check_blueprints.py` (sinon, ligne d'avertissement, pas un échec : ce sont les plans de MineColonies).

Captures : `porte:<style>` dans UiShot met le mode construction avec un bâtiment posé dans un style donné (sélection du pack comme la galerie des styles : `StructurePacks.selectedPack`), vu de dessus. Trois styles au moins (Savane urbaine, Calédonie, un style médiéval), et un bâtiment à porte latérale.

### 5.11 « NIVEAU SUPÉRIEUR » : la cause

Lu sur `feature/rpg-sorts-xp` (en lecture seule, `git show`) et sur cette branche :
- `XpColonie.montant(BATIMENT, 1)` = `batimentParNiveau × 1` = **30 XP** par bâtiment niveau 1. L'hôtel de ville niveau 1 ne donne rien (`niveau >= 2`).
- `XpPuffish` donne cette XP à **chaque** catégorie débloquée : `class_skills` **et** `weapon_skills`.
- Courbes (cette branche, `data/skill_tree_rpgs/puffish_skills/categories/*/experience.json`) :
  - classe : `(level*12)^1.6 + 100` → **153 XP** pour passer niveau 2 ;
  - arme : `(level*10)^1.6 + 100` → **140 XP**.
- Dans le parcours : Entrepôt 30, Dépôt 60, Banque 90, Mine 120, **Habitation 150 → arme niveau 2** (≥ 140), **Restaurant 180 → classe niveau 2** (≥ 153).
- Deux constructions de suite donnent deux annonces, dans deux fenêtres de détection différentes. Le gros chiffre est « Niv. 2 » les deux fois. Seule la ligne sous le filet change (« Compétences d'arme », puis « Compétences de classe »). C'est la capture 27.
- `MonteesEnAttente` ne fusionne que ce qui monte dans la même fenêtre.

Ce n'est pas un bug de détection : c'est la combinaison de deux courbes et d'une seule source. La confusion avec le niveau de l'hôtel de ville vient de ce que les deux annonces tombent pendant que le joueur construit et que l'écran ne dit pas « ton personnage ».

Correctifs possibles, tous sur `feature/rpg-sorts-xp` (question 1) :
- (a) même courbe pour les deux arbres ;
- (b) la bannière nomme l'arbre en gros et dit « Ton personnage » (« Arme : Niv. 2 ») ;
- (c) retenir l'annonce d'un arbre quelques secondes si l'autre est proche de monter.

Preuve à fournir dans le rapport : le calcul ci-dessus, avec les fichiers et lignes cités. Et, si Duncan l'autorise sur sa branche, un test `MonteesEnAttenteTest` qui rejoue 6 × 30 XP.

Avec 5 habitations dans le parcours, les seuils tombent sur Habitation n°1 (150) et Habitation n°2 (180) : le phénomène reste.

### 5.17 Rejeu complet du parcours, captures 2, 3, 4

Nouvelle cible UiShot **`tuto-rejeu`**, sur une copie neuve de `Tuto_premiere_connexion` refaite par `tools/tuto_world.sh`, client caché et muet (volume master à 0 dans `run/client/options.txt` avant le lancement). Elle joue le parcours **comme un joueur**, sans forcer d'état :
- la baguette est utilisée (clic droit simulé, `gameMode.useItem`) ;
- les clics vont au centre de la cible éclairée, ou au centre de « Suivant », par `screen.mouseClicked` / `mouseReleased`, en passant par `ClickGate` comme une vraie souris ;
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
- `clic hors zone refusé` : un clic simulé loin de la cible, avec l'état de l'écran relu avant et après, qui doit être inchangé ;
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

## 6. Découpage en tâches et vagues

| Vague | Tâche | Contenu | Fichiers principaux | Preuve ciblée |
|---|---|---|---|---|
| 1 | **T1 Serveur** | étapes, `count`, visites après objectif, `onRecrutement`, dotation, fenêtre de fondation retenue, récompenses, scénario, GameTests | `tutorial/*`, `Garrison`, `CrateStores`, `CreateColonyMessageMixin`, `TutorielScenario`, `TutorielTests` | J `ParcoursTest`/`TutorialRewardsTest`, G, S |
| 1 | **T2 Moteur client** | `Walkthrough`, « Suivant », `ClickGate`, `BubblePlacement`, suppression des minuteurs, registre `walk/`, **toutes les constantes d'ancre** | `client/tutorial/{Guides,Overlay,Anchors,TutorialHud}` + nouveaux | J `WalkthroughTest`, `ClickGateTest`, `BubblePlacementTest`, `NoAutoOpenTest` |
| 1 | **T4 Porte** | `DoorSide`, adaptateurs, flèche verte, test catalogue | `colony/DoorSide`, `client/build/BuildMode` | J `DoorSideCatalogueTest`, U `porte:*` |
| 1 | **T7 Niv. 2** | analyse écrite (lecture seule) pour le rapport | aucun code | 5.11 |
| 2 | **T3 Catalogue et pose** | `fresh`, ancres catalogue et mode construction, `CatalogueWalk`, `BuildWalk`, `PlacementClose`, fermeture différée, 5 habitations | `CatalogueScreen`, `BuildModeScreen`, `PlacementClose`, `walk/CatalogueWalk`, `walk/BuildWalk` | J `PlacementCloseTest`, U `tuto:catalogue:*`, `tuto:construction:*`, `pose-unique` |
| 2 | **T5 Écrans** | hub, hutte générique, entrepôt, Dépôt, Mine, Académie, Taverne, Relais, Caserne, Tour, arbre K, HdV et boutiques en « Suivant » ; textes vérifiés | `client/hut/*` (ancres), `walk/*` | U `tuto:hub:*`, `tuto:entrepot:*`, `tuto:arbre:*`… |
| 2 | **T6 Flèches et carte** | `ArrowAim`, proche/loin, flèche de bord, textes de la carte (« va voir », « entre et clique », n/5, fin) | `WorldArrows`, `TutorialHud`, `Guides.card/worldTarget` | J `ArrowAimTest`, U `tuto-fleche-dedans`, `tuto-fleche-dessus`, `tuto-fleche-bord` |
| 3 | **T8 Rejeu et livraison** | `tuto-rejeu`, `planche.py`, monde régénéré, doc, `gametest_repete.sh` | `UiShot`, `UiScenarios`, `tools/*`, `docs/tutoriel.md` | R complet, planches |

Règles de vague :
- En vague 2, T3, T5 et T6 ne touchent pas les mêmes fichiers. Les ancres sont déjà déclarées par T2. Chaque `walk/` est à une seule tâche. `Guides.java` n'est modifié que par T2 (moteur) et T6 (`card`, `worldTarget`), dans des méthodes distinctes.
- Un seul client à la fois par le verrou : chaque tâche fait **au plus un** lancement UiShot avec toutes ses cibles, dans son sous-dossier.
- T8 vient en dernier : le monde `Tuto_premiere_connexion` est régénéré **après le dernier commit qui touche le parcours**.

## 7. Risques

1. **Blocage des clics trop strict.** Une ancre mal placée enfermerait le joueur. Parades :
   - rien n'est bloqué quand l'ancre attendue manque ;
   - Échap et « Passer le tuto » passent toujours ;
   - `ClickGateTest` ;
   - le rejeu clique toujours à travers la vraie porte d'entrée (`ClickGate`), il trouverait une cible inatteignable.
2. **Fenêtres qui ne sont pas à nous** (taverne, tour de garde : fenêtres BlockUI de MineColonies possibles). On ne peut pas y poser d'ancre précise. Le walkthrough y est en bulle sans zone, et on le dit dans le rapport. À vérifier en premier par T5 : `BOWindowMixin` ne remplace que certaines fenêtres (`WindowHutWorkerModulePlaceholder`, `WindowHutLiving`, et cas nommés).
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
6. Étape des 5 habitations : validée quand les 5 chantiers sont finis (pas à la 5ᵉ pose). D'accord ?
7. Fermeture après la pose (point 3) : aussi pour un bâtiment dont le quota est atteint (Mine à couronnes, une seule au niveau 1), ou seulement pour les bâtiments uniques ?
8. Le recrutement demande l'Académie de combat, absente de la fiche : on l'ajoute au parcours. D'accord ? L'archère (Champ de tir, niveau 3) reste hors parcours ?
9. Récompenses : 170 Couronnes au total (plafond passé de 30 % à 35 % de la fondation). D'accord ?
10. Dotation de l'entrepôt : 2 caisses de bois, 2 de pierre, 16 pains, une pioche, une hache et une pelle en pierre. D'accord ?
