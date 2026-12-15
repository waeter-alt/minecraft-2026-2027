# Procédure : créer une nouvelle hutte (bâtiment MineColonies à nous)

À suivre **à chaque nouvelle hutte** (Relais commercial, Banque régionale, Dépôt Régional, et les suivantes). Chaque point est né d'un défaut trouvé en jeu sur ces trois-là ; on ne les redécouvre pas hutte après hutte.

## 1. Blueprints : cinq niveaux, **une seule emprise**

- Cinq fichiers `<nom>1.blueprint` à `<nom>5.blueprint` dans `mod/src/main/resources/blueprints/interregne/interregne/<dossier>/`, pack partagé « Couronne Vacante » (hors de tout style).
- **Tous les niveaux ont la même taille, comme les blueprints de MineColonies** (l'entrepôt fait 21×22×29 du niveau 1 au niveau 5, les niveaux bas sont complétés par de l'air au-dessus du sol, par `structurize:blocksubstitution` en dessous). La hutte est au **même endroit** dans tous les fichiers.
- Pourquoi : la prévisualisation du niveau 1 montre alors déjà la place que le bâtiment prendra au niveau 5. Sans ça, un petit bâtiment posé près d'une route l'avale en grandissant (constaté avec le Relais).
- Comment : après avoir généré les blueprints, lancer `python -I -X utf8 mod/tools/pad_blueprints.py <dossier> <nom>` (`pip install nbtlib`). Il cale chaque niveau sur la hutte, calcule la boîte qui contient tous les niveaux et la complète (air au-dessus du niveau de la hutte, substitution en dessous). Il peut être relancé sans danger ; `--check` n'écrit rien.
- **Pas d'air sous le niveau de la hutte** : la couche du sol (et tout ce qui est plus bas) ne contient que des blocs du bâtiment ou `structurize:blocksubstitution`, que la pose laisse tel quel. De l'air y est posé comme de l'air : le bâtiment creuse le terrain tout autour de lui. Au-dessus du niveau de la hutte, l'air est voulu (il dégage arbres et talus, comme les huttes d'origine). Les générateurs (`empty_cells()` de `gen_relais_blueprints.py`) et `pad_blueprints.py` remplissent déjà ainsi ; `check_blueprints.py` échoue sinon. Défaut rencontré **deux fois**, la dernière au playtest du 2026-11-29 (Relais, Banque, Dépôt). Seule exception : un trou **voulu** sous le sol (le puits de la Mine à couronnes, ses biefs où l'eau coule) s'écrit `minecraft:cave_air`, que `check_blueprints.py` et `BlueprintGroundTest` acceptent : la pose le creuse comme de l'air, mais il ne peut pas venir d'une case oubliée.
- **Porte au bord de l'emprise, au même endroit à tous les niveaux** (point 5b du playtest Ariuk, 2026-11-29) : la porte est sur la façade « rue », dans l'axe de la hutte, avec devant elle **une seule rangée de parvis** (pavé, `parvis()` de `gen_relais_blueprints.py`) qui est le bord avant de la boîte. Rien ne dépasse devant ce bord, à aucun niveau : un niveau plus grand s'étend **vers l'arrière et sur les côtés** (cour, quai de chargement, ailes, tours derrière ou à côté), jamais vers la rue. Pourquoi : sinon la porte tombe au milieu de l'emprise niveau 5 (aucune route ne peut s'y aligner) et chaque amélioration l'éloigne de la route que le joueur avait tracée. Dans les générateurs : la hutte à l'origine, `FRONT` (rangée de parvis) commun aux cinq niveaux, `SHIFT` pour reculer un niveau dessiné ailleurs, `assert_front()` et `place_hut()` dans `build()`. `check_blueprints.py` le vérifie (`entrance()` : en sortant de la hutte du côté où elle regarde, la baie de porte est à au plus 2 blocs du bord, avec un sol jusqu'au bord ; `same_entrance()` : même place à tous les niveaux) et chaque générateur l'appelle avant d'écrire. `render_plans.py` dessine les cinq niveaux vus de dessus, rue en bas, porte en jaune.
- **Toits et escaliers** : `python -I -X utf8 mod/tools/check_blueprints.py` (sans argument = tous les blueprints du mod) doit répondre `OK`. Il refuse un shingle MineColonies ou un escalier de toit orienté contre la pente (règle : le `facing` pointe vers le faîtage, vérifiée sur les huttes d'origine) et un shingle sans tile entity (non texturé en jeu). Chaque `gen_*_blueprints.py` l'appelle avant d'écrire : un générateur qui le saute est un bug. Il refuse aussi un shingle sans bloc dessous ou devant (côté faîtage) : le générateur y pose un escalier retourné, comme les huttes d'origine, sinon le toit est troué. Défaut rencontré le 2026-11-26 : toits du Relais, de la Banque et du Dépôt posés à l'envers, invisibles sur les rendus isométriques parce que `render_relais.py` inversait lui aussi les escaliers.
- **Toits : blocs de toit MineColonies (shingles de Domum Ornamentum), jamais des escaliers/dalles vanilla** (constaté en jeu : le toit en briques vanilla faisait des bandes avec des trous, très loin des huts d'origine). `Grid.gable()` de `gen_relais_blueprints.py` les pose, et `shingle_tile_entities()` écrit la tile entity qui porte leur texture : sans elle le bloc est invisible/sans texture. Un nouveau générateur doit mettre `+ R.shingle_tile_entities(g, x0, y0, z0)` dans `tile_entities` (voir les trois existants).
- Le test JUnit du bâtiment doit vérifier : une seule hutte à l'ancre, **même taille à tous les niveaux**, même décalage de l'ancre, de plus en plus de blocs (voir `RelaisBlueprintTest`), pas d'air sous le niveau de la hutte (`BlueprintGroundTest`) et la porte au bord, même place à tous les niveaux (`BlueprintEntranceTest`). Ajouter le dossier du nouveau bâtiment à `PACKS` dans ces deux tests.

**Cas à part : les fermes de MineColonies.** On ne crée pas de hutte, on réécrit les fermes du jar pour leur ajouter un champ (et retirer leurs épouvantails : il n'y a plus de champ de ferme séparé). Les 110 plans (`farmer`, `altfarmer`, `alfarmer` de Caledonia, `farm` d'Ancient Athens, Colonial, Desert Oasis et Shire : 22 variantes des 17 styles du catalogue, 5 niveaux ; les styles de `StylePacks.EXCLUDED` gardent la ferme du jar, table `EXCLUDED` du script) sont **produits par `python -I -X utf8 mod/tools/merge_farms.py`** dans `mod/src/main/resources/interregne_fermes/` (avec `index.txt` et `fields.json`), puis servis à la place de ceux du jar par `StructurePacksMixin` (comme la caserne de `merge_barracks.py`). **Ne jamais les retoucher à la main** : on change le script (tables `SIDE` et `GROUND`) et on le relance, puis `check_blueprints.py --baseline`, `FarmBlueprintTest`, `BlueprintGroundTest`, `BlueprintEntranceTest` et les GameTests `farmField` et `farmStyles` (la ferme se pose dans tous les styles proposés). Les cases du champ sont étiquetées `interregne_champ` ; `FarmFields` y plante la culture choisie après chaque construction. Rendus : `mod/tools/render_fermes.py` vers `screenshots/fermes/`.

## 2. Pose depuis le catalogue

- Le catalogue ajoute le pack partagé à tous les styles. La pose passe par `SharedPackOrigin` et `WindowExtendedBuildToolPackMixin`, qui envoient le pack d'origine du plan et non le style choisi. À **vérifier en jeu** pour chaque nouvelle hutte : poser depuis la baguette, dans un style quelconque, doit donner un chantier et pas « plan introuvable ».
- La hutte doit être dans `CatalogueIndex` (catégorie, nom, description) et dans `building_info.json`.

## 3. Fantôme du niveau maximum des voisins

MineColonies dessine, quand on prévisualise un blueprint à côté d'un bâtiment existant, ce bâtiment à son **niveau maximum** (`NearBuildPreview` dans `ColonyBlueprintRenderer`). Il faut pour cela :

- `getMaxBuildingLevel()` à 5 sur la classe du bâtiment ;
- un chemin de blueprint qui finit par un chiffre (`relais1.blueprint`) : MineColonies remplace ce chiffre par le niveau max ;
- le plan du niveau max dans le pack partagé ;
- l'outil de construction de MineColonies en main.

À vérifier avec `/voisins` (commande client de dev) : le plan du niveau max doit se charger et la ligne du bâtiment doit apparaître avec son temps de chargement. Puis en jeu : approcher un blueprint du bâtiment, le fantôme niveau 5 doit apparaître.

## 4. Fiche hutte : pas d'écran à part

- Une hutte s'ouvre dans la **fiche hutte commune** (`HutScreen`) : en-tête avec le niveau, navigation à gauche, colonne d'amélioration à droite (niveau, ce qu'il débloque, prix, « Améliorer », « Réparer, démolir… »). Jamais un écran indépendant : le joueur ne doit pas être dépaysé.
- Le contenu propre au bâtiment est un `HutBody` (`client/hut/`), enregistré dans `HutBodies`. Les blocs communs (carte héros, bouton principal, panneau de montants, sélecteurs) viennent de `BodyKit`. Pages supplémentaires = `tabs()` du corps.
- Les réponses du serveur mettent à jour un cache côté client (`HutBodies.receive`), elles ne remplacent pas l'écran : la fiche s'ouvre tout de suite et se remplit.
- Contrôle visuel obligatoire : UiShot aux trois tailles par défaut, **0 problème de mise en page** (`docs/outils-de-test.md`, section 3), et ajouter les scénarios du bâtiment dans `UiScenarios`.
- Règles d'interface : `docs/refonte-ui.md` (responsive sans coupure, prix dans le bouton, icônes qui ont du sens).

## 5. Un bâtiment par colonie

Si la hutte est unique par colonie (c'est le cas du Relais, de la Banque et du Dépôt) :

- l'ajouter à `UniqueHuts` (`colony/`) : un **deuxième exemplaire est refusé à la pose** (`SurvivalHandlerMixin`), avec un message qui dit où est le premier. On n'empêche pas seulement l'usage, on empêche la construction ;
- un doublon déjà là (monde ancien, commande de test) doit quand même recevoir un message qui le dit et nomme celui qui est actif, pas « pas encore construit » : le serveur ne sert que le plus haut niveau.

Si la hutte a un **nombre d'exemplaires plafonné par le niveau de l'hôtel de ville** (la Mine à couronnes : 1, puis 2 au niveau 3, 3 au niveau 5) : une ligne dans `HutQuotas` (`colony/`). Le refus à la pose (`SurvivalHandlerMixin`, chantiers compris), la carte grisée du catalogue (cadenas et « Améliorer au niveau N pour en rajouter ») et la ligne rouge du mode construction en découlent ; à photographier avec UiShot `catalogue:plafond`.

## 6. Tests avant de dire « c'est fait »

- JUnit des blueprints (point 1) et des règles du bâtiment. Le GameTest `BlueprintGroundTests` pose le Relais niveau 1 avec Structurize sur une pente au bord de l'eau et vérifie que le terrain autour du sol reste en place : à copier pour une hutte dont le sol diffère.
- UiShot (point 4).
- **En jeu avec un vrai client** : poser depuis la baguette (une fois sur une pente ou au bord de l'eau : le terrain autour du sol ne doit pas être creusé), ouvrir la fiche, améliorer du niveau 1 au niveau 5 en regardant l'emprise (la porte ne bouge pas et reste au bout de la route posée devant), approcher un autre blueprint pour voir le fantôme, poser un deuxième exemplaire si la hutte est unique.
- Outils : `/playtest hutte <colonie> <banque|depot|relais|mine> <niveau>` pose une hutte sans passer par le catalogue (pour voir sa fiche) ; `/playtest hutte <colonie> ferme ["pack"] ["variante"] [niveau] [culture]` construit une ferme niveau après niveau avec son champ ; `/playtest inspecter <colonie>` liste les bâtiments d'une colonie ; `/voisins` (client) contrôle le fantôme niveau max.
