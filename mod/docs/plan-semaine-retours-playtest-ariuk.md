# Plan de la semaine : retours du playtest multi avec Ariuk

> **Document historique, à ne pas suivre comme consigne.** Il décrit l'état du projet à sa date. Les règles en vigueur sont dans `CLAUDE.md` (dont la fusion des PR, déléguée à Claude) ; l'état réel se lit dans git.

Écrit le 2026-11-27 à partir des 14 retours de Duncan. Chaque point dit : **ce qu'on a lu dans le code** (cause probable), **ce qu'on fait**, **taille** (S = moins d'une demi-journée, M = une journée, L = plusieurs jours) et **ce qui reste à trancher**.

Important : les causes ci-dessous viennent de la **lecture du code, pas d'une reproduction en jeu**. Chaque point commence donc par une reproduction (ou un test) avant de corriger. Quand une cause est une hypothèse, c'est écrit.

Aucune PR ouverte et aucun worktree actif ne traite l'un de ces points (vérifié avec `gh pr list` et `git worktree list` le 2026-11-27 : `mc-reliquats` concerne les troupes pillardes, `mc-hdv-fondation` la fondation directe de colonie).

## Ordre proposé

| Ordre | Points | Pourquoi |
|---|---|---|
| 1. Bloquants du jeu | 1, 2, 7 | Empêchent de jouer ou de tester le reste |
| 2. Défauts visibles | 5, 9, 10, 3 | Corrections bornées, un point = une PR |
| 3. Refonte du catalogue (une seule PR de fond) | 8, 11, 12, 13 | Les quatre touchent `CatalogueScreen` / `CatalogueIndex` : à faire ensemble pour ne pas se marcher dessus |
| 4. Gros chantiers à confirmer avec Duncan avant de coder | 6, 4, 14 | Choix d'architecture ou de direction artistique |

---

## 1. Impossible de tracer une route (entre colonies, et vers la cité impériale) — **bloquant**

**Ce qu'on a lu.**
- Une route entre deux colonies ne se crée **que** par le bloc *Poste commercial* ([PosteCommercialBlock.java](mod/src/main/java/fr/kodistan/interregne/routes/PosteCommercialBlock.java)). Ce bloc n'est **que** dans l'onglet créatif « routes (test) » ([Routes.java](mod/src/main/java/fr/kodistan/interregne/routes/Routes.java)) : pas de recette, pas dans le catalogue, aucun écran n'y renvoie. En survie, le joueur ne peut littéralement pas l'obtenir.
- L'onglet Diplomatie ([HubDiplomacyPage.java](mod/src/main/java/fr/kodistan/interregne/client/hut/HubDiplomacyPage.java)) affiche seulement « sans route » / « route en chantier » (ligne 262) : aucun bouton pour en ouvrir une. Le message du Relais dit « tracez la route avec le poste commercial » (RelaisBody ligne 240), ce qui renvoie vers un objet introuvable.
- Vers la cité impériale : le bouton « Ouvrir la route impériale » existe dans le Relais commercial (RelaisBody, ligne 163), mais il faut que le Relais soit construit **et** que les Entrepôts de la Couronne (alors « Marché ») existent. Sur un monde neuf il n'y en a aucun tant qu'un op n'a pas tapé `/commerce empire poser` (docs/plan-de-test-playtest.md, § 0 bis) : le bouton affiche alors « pas de route possible ». Il faut aussi 400 Couronnes dans le trésor.

**Ce qu'on fait.**
1. Bouton **« Tracer la route »** (prix dans le bouton, comme la convention du projet) sur chaque ligne d'allié de l'onglet Diplomatie, avec les états « étude en cours », « en chantier », « route de niveau N », « impossible : raison ». Côté serveur, réutiliser le chemin de [WarRoad.java](mod/src/main/java/fr/kodistan/interregne/routes/WarRoad.java) (même tracé et même chantier, sans bloc posé). Le Poste commercial reste pour l'amélioration des niveaux, mais devient un objet de la hutte/catalogue, plus un objet de test.
2. Corriger les textes qui renvoient au poste (Relais, messages du bloc).
3. Cité impériale : poser automatiquement les Entrepôts de la Couronne à la création du monde serveur (au lieu d'une commande op), et afficher dans le Relais *pourquoi* la route est impossible (Relais non construit, trésor insuffisant, aucun marché).
4. Test : GameTest « deux colonies alliées → bouton → route achevée », et même chose vers les Entrepôts de la Couronne sur un monde neuf.

**Taille** : M à L. **À trancher** : le prix d'une route entre colonies (aujourd'hui gratuite côté poste ?). On le lit dans la config avant de proposer.

## 2. Les arbres cassés « d'un coup », et une muraille en bois qui part avec

**Ce qu'on a lu.** Aucun code du mod ne casse un arbre entier (les `destroyBlock` du mod sont la démolition, la muraille et la guerre). Le pack contient **Tree Harvester** ([tree-harvester.pw.toml](launcher/pack/mods/tree-harvester.pw.toml)), dont le métier est exactement ça. Hypothèse forte : c'est lui, et il prend tout bloc de bûche pour un tronc, y compris les poutres de la muraille de style bois (`WallBlocks.java` lignes 39-40 : `SPRUCE_LOG`).

**Ce qu'on fait.** Reproduire (couper un arbre, puis une bûche de muraille), puis au choix :
- retirer Tree Harvester du pack (le plus simple, il n'a pas de rôle dans le jeu) ; ou
- le garder avec sa liste d'exclusion/« blocs posés par un joueur ».
Je recommande de le retirer, sauf si Duncan tient à l'abattage rapide. Vérifier aussi côté mod qu'aucune muraille ne se « descend » toute seule quand un bloc de bois saute.

**Taille** : S. **À trancher** : retirer ou configurer.

## 3. Reliquats dans le pack de mods

**Ce qu'on a lu.** Le pack ([launcher/pack/mods](launcher/pack/mods), 66 mods) contient des mods sans rapport avec le jeu : `simple-planes` (avions), `small-ships` (bateaux), `create`, `multi-piston`, `tree-harvester`, `gachaaddiction`, `what-are-they-up-to`, `towntalk`, `xaeros-*`. Je ne sais pas lequel est « le mod avec la hache en bois » : à confirmer avec Duncan.

**Ce qu'on fait.**
1. Dresser la liste, mod par mod : *utile / dépendance d'un autre mod / reliquat*. Les dépendances se lisent dans le `neoforge.mods.toml` de chaque jar, pour ne rien retirer qui fasse planter un mod voisin (Multi-Piston et TownTalk viennent de l'équipe MineColonies et sont probablement des dépendances : à vérifier avant de les toucher).
2. Retirer les reliquats du pack **et** de `mod/env/mods.txt` (règle « le repo est la seule source de vérité »), puis `launcher/scripts/refresh-index.ps1`.
3. Tester un démarrage client + serveur après retrait.

**Taille** : S à M. **À trancher** : la liste finale, par Duncan, avant retrait.

## 4. Distant Horizons

**Ce qu'on a lu.** Distant Horizons 2.4.5 est dans le pack, sans aucune config versionnée (pas de dossier `distanthorizons` dans `launcher/pack/config`) : chaque joueur a donc les réglages par défaut, y compris la génération de terrain lointain.

**Ce qu'on fait.** D'abord savoir ce qui a déplu (lag, rendu moche, chunks fantômes, crash ?). Ensuite : soit le régler et versionner sa config, soit le retirer et compenser par une distance de rendu serveur plus haute avec Sodium. Les remplaçants possibles sont à vérifier sur Modrinth pour NeoForge 1.21.1 en début de semaine : je ne les ai pas vérifiés.

**Taille** : S pour régler/retirer, M si on cherche un remplaçant. **À trancher** : la plainte exacte de Duncan et d'Ariuk.

## 5. Les bâtiments custom (banque, relais…) mangent le sol autour

**Ce qu'on a lu.** [pad_blueprints.py](mod/tools/pad_blueprints.py) donne la même emprise à tous les niveaux en complétant par de **l'air** (`out = [air] * ...`). Le bâtiment pose donc de l'air sur toute la boîte, y compris sous le niveau du sol : il creuse le terrain autour. Les blueprints MineColonies évitent ça avec le bloc `structurize:blocksubstitution` (que `check_blueprints.py` connaît déjà comme « vide »). C'est une hypothèse à confirmer en posant une banque sur un terrain en pente.

**Ce qu'on fait.** Faire remplir le script avec `structurize:blocksubstitution` sous le sol (et garder de l'air au-dessus pour dégager les arbres), régénérer Relais, Banque et Dépôt, puis ajouter un contrôle dans `check_blueprints.py` qui échoue si de l'air se trouve sous le niveau de la hutte. Test visuel : pente, falaise, bord d'eau.

**Taille** : M. **Note** : c'est la deuxième fois que ce défaut apparaît (« encore ») : ajouter au contrôle de [procedure-nouvelle-hutte.md](mod/docs/procedure-nouvelle-hutte.md) pour qu'il ne revienne pas.

## 6. Nouvelle caméra de pose : vue du dessus, routes et chemins tracés à la main — **gros chantier**

**Ce qu'on a lu.** Le mod a déjà une caméra aérienne libre : [WallPlanner.java](mod/src/main/java/fr/kodistan/interregne/client/walls/WallPlanner.java) + [CameraMixin.java](mod/src/main/java/fr/kodistan/interregne/mixin/client/CameraMixin.java), réutilisée pour l'attente d'assaut. La pose de bâtiments passe encore par la fenêtre `WindowExtendedBuildTool` de Structurize/MineColonies (caméra du joueur, ghost du blueprint).

**Ce qu'on propose.** Étendre la caméra aérienne en un « mode construction » commun : on y pose le fantôme du bâtiment du catalogue, on le tourne, on valide ; le même mode sert à tracer un chemin/route à la main (points au sol, prix à la taille, comme les murailles).
Découpage : (a) extraire la caméra du WallPlanner en composant réutilisable, (b) pose de bâtiment dans ce mode, (c) tracé de chemins à la main dans la colonie.

**Taille** : L. D'après CLAUDE.md, c'est un choix d'architecture à conséquence durable **et** une zone qui touche des internals Structurize : exploration d'abord, **confirmation de Duncan avant d'écrire** (et un sous-agent Opus ciblé pour l'exploration, selon la politique de routage). **À trancher** : garder la fenêtre Structurize comme secours, ou la remplacer complètement.

## 7. La touche K est déjà prise (arbre de compétences RPG Series)

**Ce qu'on a lu.** [DiplomacyKey.java](mod/src/main/java/fr/kodistan/interregne/client/hut/DiplomacyKey.java) ligne 25 : K par défaut. Même touche que Skill Tree (RPG Series). On a aussi **M** (carte du royaume, `MapKey.java`) qui est déjà la touche « miroir » de Structurize.

**Ce qu'on fait.** Passer la Diplomatie sur une touche libre (par exemple **G**, ni vanilla ni dans `options.txt`), idem à vérifier pour M. Ajouter un test (ou une vérification de démarrage) qui liste les conflits de touches entre mods, parce que ça reviendra à chaque mod ajouté. Mettre à jour l'aide en jeu, les docs, et le message « (K par défaut) ».

**Taille** : S.

## 8. Tracé des murailles : du Hôtel de ville vers le catalogue

**Ce qu'on a lu.** Le bouton « Tracer la muraille » est dans la page *Murailles* du hub de l'hôtel de ville ([HubWallsPage.java](mod/src/main/java/fr/kodistan/interregne/client/hut/HubWallsPage.java) ligne 46), et `ColonyHubScreen.WALLS` en est l'onglet.

**Ce qu'on fait.** Ajouter l'entrée dans le catalogue (catégorie Aménagements, où sont déjà routes, ponts et murs) qui ouvre `WallPlannerScreen`. Garder la page Murailles du hub pour l'**état** (niveaux, amélioration) avec un lien vers le catalogue, pour ne pas casser la mise à niveau. À regrouper avec 11-13.

**Taille** : S à M. **À trancher** : on garde ou on retire le bouton de l'hôtel de ville ? (je propose : un lien « Ouvrir dans le catalogue »).

## 9. Caméra des murailles trop proche du sol, qui « tombe » avec le relief

**Ce qu'on a lu.** Dans `WallPlanner.move` (lignes 138-160), la hauteur de la caméra suit le sol sous le point visé : `focusY += (ground + 1 - focusY) * ...`. Sur un relief qui change (falaise, trou, arbre), la caméra monte et descend avec lui. Distance minimale 12 et inclinaison jusqu'à 35° : à bas angle, la caméra frôle le sol. Un point de sol non chargé garde la dernière hauteur. Hypothèse : c'est ce que Luca a vu ; à confirmer en reproduisant sur un terrain accidenté.

**Ce qu'on fait.** Hauteur du point visé = **maximum** du sol sur un petit rayon, lissé lentement (pas de chute brusque), et altitude minimale de la caméra au-dessus du sol (au moins N blocs, jamais sous le sol le plus haut à portée). Test : un `UiShot` ou GameTest qui déplace la caméra au-dessus d'un ravin. À faire en même temps que le point 6, qui réutilise ce code.

**Taille** : S.

## 10. Muraille : liste des obstacles trop stricte (citrouilles, algues, flaques, petites butées)

**Ce qu'on a lu.** Dans [Terrain.java](mod/src/main/java/fr/kodistan/interregne/walls/Terrain.java) :
- `probe` s'arrête sur le premier bloc qui n'est pas « dégageable » ; si ce bloc n'est pas « naturel », la case est **bloquée** (`blocked = !water && !natural(ground)`). Les citrouilles, pastèques, balles de foin, algues hautes (varech : un bloc, pas un liquide), etc. ne sont ni dans `clearable` ni dans `natural` : elles bloquent.
- `WallLayout.statusOf` (ligne ~841) bloque aussi toute case à moins de `MARGIN = 2` d'une case bloquée : **une seule citrouille condamne un carré de 5×5**.
- Je n'ai pas trouvé la cause de la « simple flaque d'eau » ni de la « petite butée » : à reproduire d'abord (probablement la même marge, ou un calcul de plafond/rampe).

**Ce qu'on fait.**
1. Élargir `clearable` : cultures et décors naturels (citrouille, pastèque, foin si naturel, herbes marines, varech, lierre, vignes, neige poudreuse, etc.), et faire casser ces blocs au chantier comme les arbres.
2. Revoir la marge : ne propager le blocage qu'à partir d'**obstacles réels** (bâtiments, blocs de joueur), pas des cases dégageables.
3. Fixer le cas flaque/butée par un test sur terrain plat.
4. Tests JUnit sur `Terrain.clearable` avec tous les blocs ci-dessus, pour qu'une liste incomplète saute aux yeux.

**Taille** : M. **Tests** : `WallLayout` a déjà des scénarios (`WallRoadScenario`), les étendre.

## 11. Trop d'informations d'entrée de jeu : déblocage progressif

**Ce qu'on a lu.** Le catalogue ([CatalogueIndex.java](mod/src/main/java/fr/kodistan/interregne/client/catalogue/CatalogueIndex.java)) liste dès le début les 10 besoins (Institutions, Nourriture, Plantations, Bois et pierre, Vie citoyenne, Artisanat, Armée, Savoir, Aménagements, Décoration) et tous les bâtiments, avec un bouton « Verrouillé » quand on ne peut pas poser. Le projet a déjà acté « les bâtiments se débloquent par niveau d'hôtel de ville » (mémoire `townhall-unlocks-and-research`) et `TownHallCap` limite les niveaux.

**Ce qu'on fait.**
1. Table de déblocage unique (bâtiment → niveau d'hôtel de ville requis), lue par le catalogue.
2. Les bâtiments **non débloqués sont masqués ou réduits à une ligne grisée** « débloqué au niveau N de l'hôtel de ville », pas une carte complète ; les catégories vides n'apparaissent pas.
3. **Aménagements et Décoration** derrière un palier (proposition : niveau 2 de l'hôtel de ville).
4. Le premier écran du catalogue ne montre que ce dont une colonie neuve a besoin.

**Taille** : M. **À trancher** : la table de déblocage (quel bâtiment à quel niveau) et le palier exact. Je prépare un premier jet, Duncan corrige.

## 12. Bouton de style plus visible

**Ce qu'on a lu.** Le style est un petit encart « ◀ nom ▶ » en haut à gauche (`CatalogueScreen.renderLeft`, lignes 277-290), avec une infobulle « Voir tous les styles » seulement au survol : rien n'indique qu'on peut cliquer.

**Ce qu'on fait.** Un vrai bouton « Style » avec icône (palette/pinceau) et libellé, plus grand, une mini-vignette du style actif, un fond de couleur du bouton principal ; l'aperçu de chaque carte du catalogue change avec le style pour montrer l'effet ; une pastille « nouveau » la première fois. Vérifier à plusieurs échelles d'interface avec UiShot (règle « responsive »).

**Taille** : S à M.

## 13. Rangement du catalogue et un seul exemplaire pour la plupart des bâtiments

**Ce qu'on a lu.** Les catégories viennent d'une liste codée à la main (`CatalogueIndex` lignes ~69-76), classée par « besoins ». Seuls 6 bâtiments sont uniques (`UniqueHuts` : hôtel de ville, entrepôt, caserne, relais, banque, dépôt) : le reste se pose en autant d'exemplaires qu'on veut.

**Ce qu'on fait.**
1. Un atelier de tri avec Duncan : la liste des ~60 bâtiments sur une page, il les range par cartes (tri par cartes) avant qu'on recode quoi que ce soit.
2. Pour « un seul bâtiment pour la majorité » : c'est un **choix de game design**, à débattre (impact sur la production, sur la progression et sur MineColonies, dont l'IA suppose plusieurs huttes d'un métier). Je prépare un tableau « bâtiment → 1 seul / plusieurs / plafond lié au niveau de l'hôtel de ville » ; l'implémentation passe par `UniqueHuts` + `SurvivalHandlerMixin` (déjà en place pour les uniques) et par un plafond par niveau d'hôtel de ville pour les autres.

**Taille** : M pour le rangement, M à L pour les plafonds. **À trancher** : tout le point 13 est un débat avant d'être du code.

## 14. Le menu principal est horrible

**Ce qu'on a lu.** Il est fait avec FancyMenu ([fancymenu.md](mod/docs/fancymenu.md)) : logo « Surcharge arcanique » et coffre qui s'ouvre en vidéo (PR #117 ; la vidéo exige Watermedia). Les retours précédents de la mémoire disent aussi : logo et fond encore manquants à un moment. Ce qui est « horrible » n'est pas précisé.

**Ce qu'on fait.** D'abord une capture (UiShot `screen=menu`) à plusieurs tailles de fenêtre, et un retour concret de Duncan : disposition, boutons, couleurs, lisibilité, vidéo qui ne se lance pas chez Ariuk ? Ensuite une maquette (HTML, comme les maquettes de `mod/docs`) validée avant de toucher aux layouts. Rappel de la procédure : tout est copié dans `mod/env/config/fancymenu/` **et** `launcher/pack/config/fancymenu/`, puis `refresh-index.ps1`.

**Taille** : M. **À trancher** : ce qui déplaît précisément.

---

## Décisions dont j'ai besoin de Duncan en début de semaine

1. **Point 2** : retirer Tree Harvester, ou le configurer ?
2. **Point 3** : de quel mod parle-t-on pour « la hache en bois », et la liste des mods à retirer.
3. **Point 4** : la plainte exacte sur Distant Horizons.
4. **Point 6** : on remplace complètement la fenêtre de pose Structurize ? (Je ne code rien avant ton OK.)
5. **Points 11 et 13** : table de déblocage par niveau d'hôtel de ville, et qui devient « un seul exemplaire ».
6. **Point 14** : ce qui déplaît dans le menu.

## Découpage en PR (une PR = un sujet)

`fix/route-bouton-diplomatie` (1) · `fix/arbres-muraille-bois` (2) · `fix/touche-diplomatie` (7) · `fix/blueprints-sol` (5) · `fix/camera-muraille` (9) · `fix/obstacles-muraille` (10) · `chore/nettoyage-pack` (3, 4) · `feature/catalogue-refonte` (8, 11, 12, 13) · `feature/camera-construction` (6) · `feature/menu-principal` (14).
