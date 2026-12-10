# Chantier B1 « une ville lisible » : conception

Slug `cite-b1`, branche `feature/cite-imperiale`, worktree `side-projects/mc-cite-imperiale`. Référence : `.claude/oneshot/cite-b1/fiche.md` (Duncan, 2026-12-03). Ce document couvre toute la fiche. Il dit ce qu'on change, où, dans quel ordre, et comment chaque critère de « fini » sera prouvé. Il a été écrit après une exploration en lecture seule, sans build ni client.

Sources lues : `mod/docs/cite-imperiale-plan-logique.md` (§1 à §9), `plan-circulation.json`, `check_plan_logique.py`, `cite-imperiale-concepts.md`, la fiche et le rapport du chantier A, `passation-cite-imperiale.md §7`, et le code du générateur (`CitePlan`, `CiteGenerator`, `CiteTerrain`, `CiteWalls`, `build/Site`, `build/Brush`, `centre/Toiture`, `rues/Rues`, `decor/*`, `palais/GrandEscalier`, `palais/Canaux`, `maisons/QuartierMaisons`, `sud/Rangee`, `place/Marche`, `services/*`, `kit/*`). Les tests lus : `CiteChecks`, `CiteScene`, `CiteStructuresTest`, `SudShopsTest`, `KitResourcesTest`.

---

## 0. Ce que l'exploration a déjà établi

1. **Le plan logique n'est pas lu par le générateur.** `plan-circulation.json` n'est pas listé dans `plan.json › annexes`. De toute façon, `CitePlan.addAnnex` ne lit que `routes`, `eau` et `elements`. Les clés `chemins`, `places`, `ponts`, `degages`, `batiments` et `eaux.variantes` lui sont inconnues.
2. **Les murailles s'ouvrent toutes seules sur une route.** `CiteWalls.openings` perce un passage partout où une ligne de `plan.roads` croise un segment de rempart, ou s'arrête à moins de 5 blocs d'un segment. Une fois les chemins `diagonale_so` et `liaison_route_se` versés dans `plan.roads`, les deux poternes de la question 10 apparaissent donc sans code neuf (passage de 7 blocs de haut). C'est un avantage, mais aussi un risque (§7, R4).
3. **La cause des 15 blocs sans modèle est trouvée et confirmée par le journal.** `mod/run/client/logs/latest.log` du worktree (client du 2026-12-03 à 14:02) contient, pour chacun des 15, `Failed to load model interregne:models/block/<id>.json`. Deux exceptions de Minecraft 1.21.1 (`BlockElement$Deserializer`) :
   - `Invalid rotation 22.0 found, only -45/-22.5/0/22.5/45 allowed` : 13 modèles ont des rotations d'élément libres (6°, 10°, 12°, 17°, 22°, 38°…) ;
   - `Missing axis, expected to find a string` : `devanture_joaillier` et `devanture_enchanteur` utilisent la rotation à trois axes (`{"x":0,"y":0,"z":135}`). C'est le format des versions récentes de Minecraft, que 1.21.1 ne lit pas. Elles ont en plus des angles hors de la liste (72°, 135°…).

   Un balayage hors jeu de `models/block/*.json` retrouve exactement ces 15 modèles : `banniere_imperiale`, `caisse_marchandises_{pommes,poissons,legumes}`, `cible_tir`, `devanture_{armurier,casino,enchanteur,forgeron,hotel_des_ventes,joaillier}`, `etal_marche`, `livre_flottant`, `mannequin_armure` et `table_jeu`. La « table de jeu » de la fiche est `table_jeu`. `caisse_marchandises_tissus` est saine, c'est la quatrième caisse. Les blockstates, les textures et le catalogue sont corrects. Les modèles viennent des scripts Blockbench `art/cite-kit/blockbench-scripts/build*.js`, exportés sans contrainte de version.
4. **Services** :
   - `ResaleStock` démarre vide : rien ne remplit les étagères ;
   - les chevaux sont des `Horse` vanilla (`Variant` et `Markings` lus dans `cite_services/chevaux.json`) ;
   - `SudShopsTest` a vu son seuil passer de 10 offres hors mods (commit `72d9b225`) à 1. Entre-temps, les catalogues `armurier`, `mage` et `joaillier` ont perdu leurs lignes vanilla à la fusion `e93864f0` : 29 → 18, 20 → 8 et 16 → 10 objets `minecraft:`/`interregne:`.
5. **La colline striée** est le terrain d'origine du monde `Cite_test` actuel, hors de la zone générée. Seul un monde neuf la fait disparaître.

---

## 1. Architecture : le plan logique devient la source du générateur

### 1.1 Activation

- On ajoute `"plan-circulation.json"` en **dernier** dans `plan.json › annexes`. C'est l'interrupteur documenté (« inerte tant qu'il n'est pas listé »). Le contrôleur l'exclut déjà des annexes génériques (`load_sources`), sa sortie ne change donc pas.
- `plan-circulation.json › eaux › defaut` passe à `"rigole"` (décision de Duncan). Le `_doc` de `eaux` est réécrit pour retirer « aucune variante n'est retenue ». La variante `suppression` reste dans le JSON, puisque le contrôleur la teste avec `--variante toutes`, mais elle n'est plus « à porter ».

### 1.2 Nouvelle classe `fr.kodistan.interregne.cite.CiteCirculation` (Java pur, comme `CitePlan`)

Elle est chargée par `CitePlan.load()`, après toutes les annexes, quand la liste des annexes contient le fichier. `CitePlan` reçoit un champ `@Nullable public CiteCirculation circulation` et une méthode `applyCirculation(json, variante)`. Celle-ci fait, dans l'ordre et une seule fois :

| Clé du JSON | Effet sur `CitePlan` |
|---|---|
| `chemins` (sans `escalier`, sans `ref`) | `remplace` retire la route de ce nom exact de `plan.roads`. Le chemin est ajouté à `plan.roads` comme `Line(id, line, largeur)`. Son rang et sa `fin` sont gardés dans `circulation.chemins` (id → rang, fin). `Line` n'est pas modifié (record utilisé partout). Le JSON compte 36 chemins : 2 volées, 3 ruelles à `ref` et **31** chemins versés dans `plan.roads` (révision : la première version disait 33). |
| `chemins` avec `ref` (3 ruelles) | Rien dans `plan.roads` : les ruelles restent des structures (`sud/Ruelle`) qui pavent leur passage. Le chemin sert au masque et aux tests. |
| `chemins` avec `escalier: true` | Rien dans `plan.roads` : les volées appartiennent à `GrandEscalier`. On les garde dans `circulation` pour le masque (§1.3) et pour les tests. |
| `eaux.variantes[defaut]` | `remplace` ou `supprime` sur `plan.canals`, par nom exact. La rigole est ajoutée (`Rigole sud`, largeur 1). Son nom va dans `circulation.rigoles`, ce qui change la façon dont `Rues` la creuse (§2.2). |
| `places` avec `rect` | Elles ne deviennent **pas** des `Element` : `place` fait partie de `CiteTerrain.LEVELLING`, et une place neuve sans `y` changerait le relief. Elles restent dans `circulation.places` et `Rues` les pave sur le sol du terrain. |
| `places` avec `ref` | Rien : ce sont des éléments existants. On garde leur id pour le masque. |
| `ponts`, `degages` | Gardés tels quels (rectangles) dans `circulation`. |
| `traversables` | Ids gardés : le masque ne les compte pas comme obstacles. Le décor du palais les respecte (§2.4). |
| `batiments.<id>.deplace` | On remplace l'`Element` dans `plan.elements` (le record est immuable : copie avec la nouvelle `Shape` et le nouveau `y`). La forme suit `CitePlan.shape` (`rect`, `circle`, `poly`). **24 des 38 `deplace` valent `null`** (`JsonNull`) : le chargeur teste `isJsonObject()` avant toute lecture. La copie reçoit aussi un **`data()` réécrit** (nouveau `rect`/`poly`/`y`), parce que `palais/Jardins` et d'autres lisent `data()` directement. |
| `batiments.<id>.facade` et `porte` | Copie de l'`Element` avec une `entree`. Si une `porte` est déclarée, `entree = [x, z]` (la porte elle-même : `Site.entrance()` gère déjà un point). Sinon `entree = JsonPrimitive(facade)`. **Aucune modification de `Site.entrance()`.** Révision : la première version posait toujours la porte au milieu de la façade, or l'HdV (porte (28, 21), milieu en z 27) et le casino (porte (-28, 21)) ont une porte décentrée de 6 blocs que `doorsReachPath` (±1) aurait refusée. 19 bâtiments ont une `facade`, dont 13 sans `entree` aujourd'hui : ce ne sont pas que les 6 rotations. |
| Orientations implicites | **Avant** de remplacer les routes, `applyCirculation` calcule `Site.entrance()` sur l'ancien réseau pour chaque élément **sans `entree` et sans `facade` déclarée**, et la fige comme `entree` cardinale. Révision : sans ce gel, 6 éléments basculaient (simulation de la critique), dont les quartiers 26/27, hors périmètre, qui auraient été entièrement retirés au sort, et les péages SO/SE et parcelles hors les murs auraient pu tourner sans test. `CiteCirculationTest` vérifie qu'aucune orientation implicite ne change. |
| `batiments.<id>.porte` | Gardée dans `circulation.portes` (id → x, z), pour `doorsReachPath` (position à ±1). |
| `batiments.<id>.lots` | Gardés dans `circulation.lots` (parent → liste {id, forme, facade, porte, regarde}). La `facade` d'un lot est gardée **en texte brut** : certaines valent « vers le croissant », qui ne passe pas dans le `switch` de `Site.entrance()` (exception « unknown entree »). C'est la structure (T8) qui l'interprète (direction vers le centre du croissant). `QuartierMaisons`, `Rangee` et `Marche` les lisent par `site.plan().circulation` (§2.5). |

Un test JUnit `CiteCirculationTest`, léger et sans monde, vérifie l'application :
- la Grand-rue sud, les rues diagonales et les 5 sentiers ont disparu de `plan.roads`, remplacés par les 31 chemins versés (§1.2) ;
- aucune orientation implicite ne change (gel ci-dessus) ;
- le plan se charge malgré les `deplace` nuls et les façades de lot en texte libre ;
- le Canal sud a disparu de `plan.canals`, la rigole y est ;
- les 14 éléments `deplace` ont leur nouvelle emprise et leur nouveau `y` ;
- les 6 rotations donnent la bonne `Site.entrance()` ;
- aucun id de `batiments` n'est inconnu.

### 1.3 Masque de dégagement commun : `fr.kodistan.interregne.cite.CiteClearance`

- Une grille de booléens sur la zone du générateur (x -520…560, z -440…470, comme `Rues`). Elle est construite **une fois par `CitePlan`** (cache paresseux dans `CitePlan`, comme `CiteTerrain` est recréé aujourd'hui).
- Une case est **réservée** si son centre est dans :
  - la bande d'un chemin, escaliers compris ;
  - une place de `circulation.places` ;
  - un pont ;
  - un dégagé (les 11 parvis) ;
  - un palier (`palier_*`, ce sont des places `degagee`).

  Les places à `ref` non dégagées (fontaine, croissant, terrasse, avenue) ne sont réservées que **sous les bandes de chemin qui les traversent** : la fontaine et les étals y restent légitimes.
- API :
  - `boolean reserved(int x, int z)` ;
  - `boolean reservedNear(int x, int z, int r)`, pour les arbres, qui exigent une marge ;
  - `Kind kind(int x, int z)` (CHEMIN, PLACE, PONT, PARVIS, PALIER), pour les messages des tests.
- **Points d'extension** : chaque passe de décor appelle le masque **à l'endroit où elle décide de poser** (pied d'arbre, poteau de lampadaire, haie, banc), pas après coup. Un arbre à moitié coupé serait pire qu'un arbre absent.

| Passe | Où elle consulte le masque |
|---|---|
| `decor/Allees` | Le pied du peuplier (`:127`, `:150`) : rejeté si `reservedNear(x, z, 1)`. Plus de peuplier le long de la rigole, qui n'a ni quai ni allée (§2.2). |
| `decor/Verdure` | `isFree` renvoie faux sur une case réservée ou à 2 blocs au plus (haies comprises : une haie ne va jamais dans un parvis). |
| `decor/Lampadaires` | Le lampadaire n'est plus posé sur la bordure, **dans** la bande (`off = width/2 - 0.5`). Il va juste **à l'extérieur** (`off = width/2 + 0.5`), seulement si cette case n'est ni réservée, ni dans un bâtiment, ni sur l'eau. Sinon le lampadaire suivant prend le relais : pas de décalage forcé. Révision : la condition `Rues.onRoad` (distance ≤ width/2) est **retirée** pour ce point, sinon presque aucun lampadaire ne serait posé. Les lampadaires ne suivent que les routes et les chemins de **rang 1 et 2** : ni les allées de rang 3 (allées de 2 blocs des quartiers), ni les bras de la plateforme du palais (emprise du palais), qui ont leurs propres lampes. |
| `decor/ZonesLibres` | Les venelles, les haies, les bancs et les maisons de parcelle évitent les cases réservées, c'est-à-dire les 4 allées d'accès aux quartiers 26/27 (question 11, choix du plan). |
| `decor/Trees` et `CiteGenerator.clearOfTrees` | `clearOfTrees` lit déjà `plan.roads`, qui contient maintenant les chemins. On ajoute `reservedNear(x, z, 3)` pour les places, les ponts et les parvis. |
| `decor/Jardins`, `decor/Coin` | Un coin ne pose rien sur une case réservée. Les sentiers finissent `coin:<id>` au bord de l'emprise : on garde l'emprise, seul le bord touché par le sentier reste libre. |
| `palais/GrandEscalier` | Voir §2.4 : c'est du code de structure, pas un filtre. |

Filet de sécurité, pas solution : `CiteRegistry.Job.build` enveloppe dans un `ClearanceCanvas` le canevas **des seules passes de décor libre** de la liste ci-dessus (`Allees`, `Verdure`, `Lampadaires`, `ZonesLibres`, `Trees`, `Jardins`, `Coin`), par id de structure. Il refuse tout `set` **d'un bloc non-air** au-dessus du sol sur une case réservée, et **compte** les refus. Les `AIR` (de `clear()`) passent sans être comptés. `pathsClear` (§4) échoue si ce compteur n'est pas nul.

Révision : la première version enveloppait toute la couche `decor`. Or cette couche contient aussi des structures qui **doivent** bâtir sur des cases réservées : `canaux_palais` (les ponts du palais sont des cases PONT), `Fontaine`, `Marche`, `Abords.Parvis` (cases PARVIS), `ParcelleHotelDeVille`, `Ouvrages` (puits, kiosque, pigeonnier au bout d'un sentier `fin=coin:…`), `PuitsVoeux` et `jardin_palais`. Elles ne sont pas enveloppées : soit les ponts et parvis auraient été amputés en silence, soit le compteur n'aurait jamais été nul. Leur respect des bandes de marche est vérifié par `pathsClear` lui-même (blocs qui gênent la marche), pas par le filet.

---

## 2. Ce que fait chaque couche

### 2.1 Couche `rues` (`rues/Rues.java`)

- **Les chemins** sont déjà pavés par la boucle existante, puisqu'ils sont dans `plan.roads`. Le matériau suit le rang :
  - rang 1 : pavé large, caniveau central si largeur ≥ 9, comme aujourd'hui ;
  - rang 2 : pavé sans caniveau ;
  - rang 3 : dalles (`Mats.DALLE_QUAI` et `PAVE_B`), plus claires, pour qu'une allée se lise comme une allée.

  `street()` reçoit le rang par `circulation`.
- **Les places neuves et les dégagés** (`rect`) deviennent des cases `PLACE` pavées en `plain`, ce qui est déjà la branche sans cercle de `square()`. Les parvis sont pavés dans la même boucle. Comme les bâtiments (`OWN_GROUND`) gardent leur sol, un parvis qui mord sur une emprise ne la recouvre pas.
- **L'ordre « allées de porte et parvis pavés avant le décor » est garanti par les couches** : `rues` est construite avant `batiments` et `decor` (`CiteRegistry.LAYERS`). Rien à ajouter.
- **Les rampes** : `ramp()` traite déjà la marche d'un bloc entre deux cases pavées. Les allées de porte en bénéficient sans changement.

### 2.2 La rigole et les ponts déclarés

- **La rigole** (`circulation.rigoles`) est creusée à part. Une seule rangée d'eau en x 7, encadrée de pierre en x 6 et 8, au niveau de la rue moins un. Pas de quai : `quay()` l'ignore. Ni bornes, ni peupliers, ni ponts tous les 24 blocs. Le palier d'eau suit `waterLevels` par tronçons. Là où le niveau change, le seuil est posé sous un pont-dalle, ou à défaut c'est une marche d'eau visible (R6).
- **Les ponts déclarés** : sur une case `CANAL` couverte par un `pont` de `circulation`, `canal()` pose le tablier (`DALLE_QUAI`) au niveau de la rue, comme `bridge` aujourd'hui, et ne pose de garde-corps que sur les bords **parallèles au chemin**. Les ponts tous les 24 blocs restent sur les canaux qui ne sont pas des rigoles. La fiche dit « un pont à chaque croisement déclaré », pas « seulement ».
- **Les ponts de la zone palais** (`pont_volee_*_1`, `pont_bras_palais_*_1`) tombent sur la plateforme, qui appartient à `palais` (`OWN_GROUND`). C'est donc `palais/Canaux` qui les pose : tablier en quartz sur le Canal du palais et sur le rebord du Bassin haut, aux rectangles déclarés. Ni le bassin ni le palais ne bougent (décision de Duncan).

### 2.3 Remparts : les poternes

Rien à coder pour les ouvrir (§0.2). Il faut au contraire **empêcher les ouvertures non voulues** : dans `CiteWalls.openings`, la règle « une route qui s'arrête à moins de 5 blocs d'un mur le traverse » ne s'applique pas aux chemins de rang 3 ni aux chemins qui portent une `fin`. Seuls `diagonale_so` et `liaison_route_se` percent le rempart, aux endroits que le contrôle 7 a listés (17 et 8 cases).

Révision : aujourd'hui, seuls ces deux chemins finissent à moins de 5 blocs d'un mur. Le garde-fou ne change donc rien au plan actuel ; on le garde parce qu'il coûte trois lignes et protège d'un chemin ajouté plus tard. **Attention** : `axe_sud` remplace la Grand-rue sud mais s'arrête en z 138, à 12 blocs du mur (z 150). L'ouverture de la porte sud ne vient donc plus d'une route : elle vient de la boîte du châtelet (`Rempart.GATE`, {-20, 138, 19, 160}), qui reste ouverte. Le test d'ouvertures (R4) attend : routes est et ouest, `diagonale_so`, `liaison_route_se` côté `openings`, et la porte sud côté `GATE`.

### 2.4 Zone palais et Grand escalier (`palais/GrandEscalier.java`, `palais/Decor`, `palais/Canaux`)

Ce qui est accepté par Duncan : les bras sur le rebord du Bassin haut, leurs ponts, l'avenue et la terrasse traversables, le retrait des piliers à urnes.
- **Paliers A à D** : tout le décor sort des bandes de marche (x local 1…11 et 18…28) et va sur les parapets (x local 0 et 29) ou dans la bande centrale (12…17, rebords et bassins) :
  - `landingA` : les massifs ;
  - `pavilions` (palier B) : les deux pavillons ;
  - `landingC` : les orangers en bacs ;
  - `piers` (palier D) : les piliers-portail en x 2-3 et 27-28 ;
  - `lamps()` : les lampadaires en x 2 et 27, qui vont sur le parapet.

  Ce qui ne tient pas dans ces bandes **disparaît** (§4 du plan, ligne 02), sans être déplacé ailleurs.
- **`topTerrace`** : les piliers à urnes qui tombent sur la bande des bras ou des volées sont retirés. Les deux lampes restent, sur le parapet.
- **Bras sur la plateforme** : le sol de la plateforme est déjà pavé. Le décor du palais (jardins, `palais/Decor`) ne pose rien sur une case réservée (§1.3). Les éléments `ne_pas_toucher` (parterres, labyrinthe…) ne sont ni déplacés ni supprimés : seuls les blocs posés sur la bande des bras sont évités. C'est l'interprétation du contrôle 7 (« rien n'est déplacé ni supprimé »).

### 2.5 Couche `batiments` : déplacements, rotations, lots

- **Les 14 déplacements** passent seuls par §1.2 : `Site.of` lit la nouvelle emprise et le nouveau `y`, `CiteTerrain` aplanit la nouvelle parcelle (`LEVELLING`), l'ancienne place redevient du terrain de ville, et `Verdure` ou la parcelle d'arrivée l'occupe.
- **Les 6 rotations** passent par `entree` (§1.2). Elles changent la largeur de la façade :
  - HdV 33 → 30, casino 35 → 30, enchanteur 14 → 18 : les structures sont dessinées par rapport à `site.width()` et `site.depth()`. Il faut vérifier, structure par structure, qu'aucune constante ne suppose l'ancienne largeur, et corriger le minimum pour qu'elles **gardent leur apparence** (B2 les refera) ;
  - **stand de tir** (45 × 20, façade sur le petit côté) : `jeux/StandDeTir` utilise des constantes `X0` et `Z1`, c'est le cas à risque (R3). Le minimum : rendre la longueur des pas de tir proportionnelle à `site.depth()`, pour que les cibles s'éloignent de la rue. Le comptoir et la porte vont sur la façade de 20 blocs. Il existe aussi un `sud/StandDeTir.java`, enregistré par `Sud` mais lié à aucun élément : c'est `jeux/StandDeTir` qui est bâti, on ne touche pas l'autre ;
  - révision : **les 19 bâtiments à `facade`** sont audités de la même façon, pas seulement les 4 ci-dessus. Forge, écuries, bazar et atelier changent aussi d'emprise ou d'`entree`. L'audit liste, pour chacun, si l'axe de la façade change et si une constante en dépend ;
  - parcelle de l'hôtel de ville et parcelle colonie A : seul le côté d'entrée change (question 12, choix du plan appliqué).
- **Les lots** :
  - `maisons/QuartierMaisons` : si `circulation.lots` a des lots pour l'élément, une `MaisonColombages` est posée **par lot** (`site.lot(...)`, façade déclarée, porte au milieu de la façade, donc à la position `porte`). Le reste du polygone devient jardin, selon la logique de jardin existante. Sans lots déclarés, la logique aléatoire actuelle reste (quartiers 26/27, question 11) ;
  - `sud/Rangee` : 4 boutiques sur les 4 lots de 7 × 13, façade ouest vers `diagonale_so`. Pas de vendeur (question 4, choix du plan : sans catégorie, pas de vendeur) ;
  - `place/Marche` : un étal n'est posé que si son lot est déclaré (les 14 de `etal_01` à `etal_19`, sans 08 à 12). Plus d'étal écorné par la fontaine.
- **Les ruelles** (`sud/Ruelle`) restent des structures : elles pavent leur passage, et le chemin à `ref` sert au masque et aux tests (pas versé dans `plan.roads`, §1.2). La ruelle de la Bijouterie est prolongée de 5 blocs au sud, par sa forme (`plan.json` ou `deplace`). L'allée `allee_ruelle_bijouterie` n'existe plus. En vague 2, **T8 est la seule tâche qui édite `plan.json` et `plan-circulation.json`** ; T6 et T7 n'y touchent pas et notent dans leur rapport l'ajustement qu'il leur faudrait (pont, parvis), traité au tour de vérification.
- **Hauteurs confrontées au relief** : le `y` déclaré d'un élément déplacé est comparé, en JUnit, au sol fini de la case devant sa porte (`CiteTerrain.ground`). Un écart de plus d'un bloc est une erreur, sauf si `Rues` y pose une rampe et que `doorsReachPath` la franchit. Cas signalé en A : écuries (y 72) contre apothicaire (y 77). Si l'écart est réel, on corrige le `y` dans `plan-circulation.json` (`deplace.y`), puis on relance le contrôleur.

### 2.6 Tableau des groupes : retiré

- Dans `plan.json`, l'élément `Tableau des groupes` est supprimé (ligne 1023). Il est aussi retiré de `plan-circulation.json › batiments`, et le `pourquoi` de `parvis_eglise` est corrigé.
- Dans `eglise/Eglise.java`, la ligne `r.element("tableau_des_groupes", …)` sort. Sans élément, il n'y a de toute façon plus de job. **Le bloc `GroupBoardBlock`, le service et l'écran restent enregistrés** : les retirer casserait les mondes existants et `EgliseTests`, et la fiche ne le demande pas.
- Sa place devient une zone dégagée : révision, laisser la case à `Verdure` comme du terrain libre y aurait planté des haies et des arbres, contraire à la fiche (« une zone dégagée ou une place »). On **étend `parvis_eglise`** dans `plan-circulation.json › degages` (ou on ajoute un dégagé à sa place) : le masque la réserve, `Rues` la pave. Le contrôleur doit rester à 0 erreur.
- `EgliseBuildTest.theBoardIsMadeOfTheWorkingPanel` cherche le job du tableau par `orElseThrow()` : sans élément, il lève une exception et le build est rouge. T1 le **remplace** par un test qui vérifie qu'aucun job `TABLEAU_GROUPES` n'est lié à un élément (le bloc et l'écran, eux, restent enregistrés). `EgliseBuildTest` entre dans la zone de T1.
- Outils et documents :
  - `check_concepts.py` attend 15 ids ;
  - `concepts.json` perd l'entrée ;
  - `render_plan_logique.py` perd `PETITS` et sa légende ;
  - `CiteVendorPoses` perd sa vérification du tableau ;
  - `cite-imperiale-concepts.md` perd le §16 et son entrée au sommaire ;
  - le document du plan retire la ligne du §1.5 et les mentions des §5.1 et §9 question 15.

  Le contrôleur doit rester à 0 erreur.
- **HdV** : dans `cite-imperiale-concepts.md §2` et dans `concepts.json`, le marteau de commissaire-priseur devient une **bourse géante**. On met à jour la fiche (phrase d'accroche, paragraphe de l'enseigne, liste des blocs Blockbench) et on régénère le croquis (`croquis_iso.py`). Aucune construction : c'est B2.

---

## 3. Toits (`build/Brush.java`, `centre/Toiture.java`)

Diagnostic du §6 du plan, lignes au commit `ba499846` (à revérifier, le fichier a pu bouger).
1. **H5** dans `Brush.roof` (`:431-442`) et `Toiture.build` (`:189-202`) : le voisin hors toit ne vaut `yBase - 1` (ou `base - 1`) que **dans le sens de la pente**. Côté pignon, il prend la hauteur de la colonne elle-même. Le pignon ne se remplit plus en tuiles pleines : la rive se réduit à une marche et sa contremarche. Le crépi du pignon, déjà posé par `fillGables` et `setIfAir`, redevient visible, avec ses colombages (`Toiture.pignon`). Pour `over = 0` (rangée du sud, ruelles), le pignon est rempli **avant** le toit. Il faut aussi vérifier le cône de `Brush` (`:552-561`).
2. **Variante de H1 (banque)** : `insideWalls` (`Toiture.java:234-244`) écarte le débord d'une aile sur les murs d'une autre aile **quelle que soit sa hauteur**. On coupe donc le débord arrière, comme le demande Duncan. Si le rendu montre une rive trop nette contre la pente principale, on le signale avec une capture, sans passer à la vraie noue.
3. **H2, par précaution** : `fillGables` est appliqué sur la carte de hauteur fusionnée (`top[][]`), après la fusion des ailes, et non sur la hauteur propre de chaque aile.
4. **Preuve** : `CiteChecks.roofsClosed(MemoryCanvas)` est appelé partout où `roofsClimb` l'est (`CiteStructuresTest`, `PalaisTest`, `SudBuildTest`). Pour qu'il connaisse les tuiles pleines, `Canvas` reçoit `roofFill(x, y, z)` (sans effet par défaut, enregistré par `MemoryCanvas`, comme `roof()`). `Brush` et `Toiture` l'appellent sur chaque bloc plein de remplissage. Le test vérifie trois choses :
   - aucune case de toit hors de l'emprise des murs plus le débord autorisé ;
   - aucune colonne de rive pleine sur plus de 2 blocs de haut ;
   - sur une colonne de pignon, le crépi monte jusqu'au dessous du toit, sans s'arrêter en dessous ni le dépasser.

   Les captures en jeu de près, de face et de dos (§5) complètent la preuve.

---

## 4. Les preuves automatiques (JUnit, hors jeu)

Les tests de chemins sont dans une nouvelle classe `cite/build/CitePathsTest`. Ils lisent **`CiteScene`**, la ville entière en mémoire (tous les jobs, le terrain, les remparts). `CiteChecks` reste à la tâche des toits (§6, zones de fichiers).

Révision : `CiteScene.solidState` ne compte comme plein que ce qui **occulte** (`canOcclude`). Poteaux de lampadaire (mur de deepslate), lanternes, clôtures, rambardes, feuilles, haies, pots et bacs n'occultent pas : le test les aurait vus libres, exactement les obstacles qu'il doit attraper. Et `CiteChecks.walkOut` (privé, zone de T3) marche en ligne droite sur un seul `MemoryCanvas`. T2 ajoute donc, en test :
- `CiteScene.collision(x, y, z)` : la hauteur de la forme de collision (`getCollisionShape(EmptyBlockGetter.INSTANCE, pos).max(Y)`, 0 si vide). Un bloc au niveau des pieds est franchissable si sa collision est ≤ 0,5 (tapis, plaque, dalle, marche que le joueur monte seul) ; un bloc au niveau de la tête doit être sans collision ;
- `SceneWalker` : une recherche en largeur sur toute la scène, avec ces règles, ±1 bloc de hauteur par pas, 2 blocs libres au-dessus du sol. `doorsReachPath` et `southGateToPalace` l'utilisent tous les deux, sans dépendre de `CiteChecks`.

| Test | Ce qu'il vérifie | Critère |
|---|---|---|
| `pathsClear` | Sur chaque case réservée (§1.3), hors volées d'escalier : les deux blocs au-dessus du sol de marche sont franchissables (air, tapis, plaque, rampe de `Rues`). Ni tronc, ni feuille, ni lampadaire, ni haie, ni bac, ni pilier. Le compteur de refus du `ClearanceCanvas` est à 0. Sur les volées et les paliers, la même chose dans les bandes de marche. Le message donne la case, sa nature (`CiteClearance.Kind`) et le bloc qui gêne. | 1 |
| `doorsReachPath` | Pour chaque bâtiment et chaque lot qui a une `porte` dans `circulation` : une porte (`DoorBlock`, moitié basse) existe à ±1 bloc de la position déclarée, sur la façade déclarée. Une marche, au sens de `SceneWalker` (±1 bloc par pas, 2 blocs de hauteur libre, collisions réelles), mène depuis la case devant elle jusqu'à une case du chemin ou de la place qu'elle `regarde`, en 40 pas au plus. Pour un étal, c'est le côté comptoir qui compte, pas une porte. | 1, 2 |
| `bridgesAtCrossings` | Chaque pont déclaré a un tablier franchissable sur toutes ses cases d'eau. | 1 |
| `southGateToPalace` | Une recherche en largeur sur `CiteScene` part du milieu de la porte sud (0, 138) et atteint la porte du palais (0, -190) par l'axe, la fontaine, le croissant, une volée, un bras et l'avenue, avec les mêmes règles de marche. Le chemin trouvé et sa longueur sont écrits dans `build/cite-shots/marche-sud-palais.png` (vue du ciel, trajet en rouge). | Objectif de la fiche |
| `movedPlotsMeetTheirStreet` | §2.5, hauteurs. | 2 |
| `roofsClosed` | §3. | 3 |
| `kitModelsLoadIn1211` (dans `KitResourcesTest`) | Chaque `models/block/*.json` n'a que des rotations d'élément avec `axis` et `angle` ∈ {-45, -22,5, 0, 22,5, 45}, et des coordonnées dans [-16, 32]. C'est exactement la règle de `BlockElement$Deserializer` en 1.21.1. Révision : le test porte une liste explicite `CASSES_CONNUS` des 15 ids. Il échoue si un modèle **hors de la liste** viole la règle, ou si un modèle **de la liste** est devenu sain sans en être retiré. Le build reste vert même si Blockbench reste injoignable, et la liste dit exactement ce qui reste à réparer (une liste non vide = critère 4 non atteint, dit au rapport). | 4 |
| `CiteCirculationTest` | §1.2. | 1, 2 |
| `SudShopsTest` | Seuil remis à 10 offres hors mods (valeur du commit `72d9b225`). | 5 |

### 4.1 Le contrôleur sur le plan réellement généré

Le critère 2 demande le contrôleur « sur le plan réellement généré, pas seulement sur le JSON ». Un test JUnit `CitePlanExport` écrit `mod/build/cite-plan-effectif/`, un dossier au format des ressources :
- `plan.json` : les éléments **effectifs** (emprises et `y` déplacés, `entree` appliquée), mais les **routes et les canaux d'origine** (avant `remplace` et avant la variante d'eau) ;
- `plan-circulation.json` : une copie dont les `deplace` sont vidés (déjà appliqués dans `plan.json`) et dont chaque `porte` est remplacée par la porte **trouvée dans le canevas généré**. Les `remplace` et `eaux.variantes` sont gardés : c'est le contrôleur qui les applique, comme sur le JSON source.

Révision : la première version exportait un `plan.json` où la circulation était déjà appliquée. Le contrôleur relit les `remplace` et la variante rigole : il aurait sorti l'erreur 0 « aucune route de ce nom exact » / « ne correspond à aucune eau », et les 31 chemins auraient été comptés deux fois (comme route et comme chemin). La preuve échouait par construction.

On lance ensuite :

```
python mod/tools/cite_imperiale/check_plan_logique.py --res mod/build/cite-plan-effectif --variante rigole
```

Il doit sortir 0 erreur. `--res` existe déjà (argument caché). Une porte générée décalée, une façade tournée du mauvais côté ou un chemin oublié par le générateur feraient donc tomber le contrôleur lui-même. Le test `test_check_plan_logique.py` reçoit un cas de plus : sur un export où l'on a faussé une porte, le contrôleur doit échouer. La preuve doit pouvoir échouer.

Le contrôleur sur le JSON source (`--variante toutes`, sortie 0) et ses 45 tests (plus ceux qu'on ajoute) restent obligatoires après chaque modification du plan.

---

## 5. Les preuves en jeu

### 5.1 Monde `Cite_test` neuf

- **Scénario serveur** `cite` (`dev/CiteScenario`), avec `stop=true`. Révision, trois corrections :
  1. `ScenarioRunner.warmup` exige une colonie MineColonies chargée et s'arrête sur « ERROR no loaded colony » dans un monde neuf. Le scénario `cite` déclare qu'il n'a pas besoin de colonie (`needsColony() = false`) et `ScenarioRunner` saute alors la recherche de colonie ;
  2. `generer … sync` fait toute la génération dans un seul tick : le watchdog d'un serveur dédié (`max-tick-time=60000`) tue le processus. Le scénario lance la génération **asynchrone** (`/interregne cite generer tout 3000 -42 0`, sans `sync` : le `Job` avance par tick) et attend que `CiteGenerator.job` repasse à `null`, avec un plafond de temps. Par sécurité, `server.properties` fixe aussi `max-tick-time=-1` ;
  3. `SCENARIOS` est un `Map.of` qui contient déjà 10 paires : il passe à `Map.ofEntries`.

  Le scénario fixe ensuite les règles du monde de test : pas de cycle jour/nuit (midi), pas de météo, pas d'apparition de monstres, point d'apparition devant la porte sud. Il écrit `done.txt` puis arrête le serveur.
- **Le monde est créé de rien** par le serveur du worktree, sans état local supposé (règle du `CLAUDE.md`). Le script de la tâche :
  - écrit `run/server/server.properties` avec `level-name=Cite_test`, `level-type=minecraft:flat`, `generate-structures=false`, `spawn-protection=0`, `max-tick-time=-1`, et des `generator-settings` plats sans structures **dont la surface tombe en Y -40** (couches : bedrock 1, pierre 20, terre 3, herbe 1, de Y -64 à -40) ;
  - écrit `eula.txt` et `scenario/request.properties`.

  Le `LevelName` de `level.dat` vaut donc « Cite_test ». Le dossier est copié vers `run/client/saves/Cite_test`, en écrasant l'ancien. L'ancien est d'abord **déplacé** vers `run/client/saves-old/Cite_test_avant_b1` (convention du dépôt ; un dossier dans `saves/` aurait déclenché l'avertissement checkEnv « monde local non partagé »). `session.lock` est retiré.
- **Pourquoi un monde plat, et pourquoi cette hauteur** : la colline striée était le relief d'origine hors de la zone générée. Avec un monde plat, le fondu de `CiteGenerator` (`FADE`, 140 blocs) raccorde la ville à un sol uniforme. Révision : avec le monde plat par défaut (herbe en Y -61), `outsideGround` vaudrait 43 en coordonnées du plan (`off = -104`), 19 blocs sous le fleuve (`riverY` 62). `terrainColumn` y aurait posé un mur d'eau de près de 19 blocs au bord de la zone, avec des sources qui se déversent sur le monde. Avec la surface en Y -40, le sol extérieur vaut 64 en coordonnées du plan, juste au-dessus du fleuve. **Preuve ajoutée** : une capture du bord de zone (là où le fleuve sort) et une vue du ciel du pourtour, sans eau répandue.
- **Publication** : `./gradlew publishSave -Psave="Cite_test"` (client fermé), puis commit de `mod/env/saves.json`. Si `gh auth status` échoue, on le signale et le monde reste prêt dans `run/client/saves/`.

### 5.2 Captures RouteShot au regard du joueur

- Les poses sont dans un fichier texte versionné `mod/docs/oneshot/cite-b1-poses.txt`, au format de RouteShot `shots=` (« name x y z yaw pitch [time] », une pose par ligne), copié dans le dossier du jeu au lancement. Révision : la première version disait `posts`, qui **pose un Poste commercial** sur chaque colonne ; comme `quit=true` sauvegarde le monde, `Cite_test` aurait été sali après sa publication. La `request.properties` des captures ne contient ni `posts=`, ni `routes=`, ni `clicks=`. Hauteur d'yeux : sol + 1,62. Tangage de 0 à -10°. Les captures se prennent sur une **copie jetable** de `Cite_test` (comme `Cite_vitrine`), jamais sur le monde publié.
  - **axe sud** : de la porte (z 138) à la fontaine (z 30), une pose tous les 20 blocs, dans le sens de la marche, soit 6 poses ;
  - **place et fontaine** : 4 poses, une par côté, regard vers le centre ;
  - **montée de l'escalier** : pied, paliers A, B, C et D, haut des volées, bras, soit 6 poses ;
  - **terrasse du palais** : 1 pose vers le sud ;
  - **vue du ciel** : 1 pose à la verticale, à comparer avec `img/cite-plan-logique.png` ;
  - **toits** : de près, de face et de dos, pour les maisons SE et SO, la taverne, la banque, la rangée sud et le péage, soit 18 poses ;
  - **anomalies 01 à 08** : 8 poses « après », au même endroit que la capture de Duncan. Les lieux sont ceux identifiés au §4 du plan. La pose est déduite de l'image (cadrage, repères) et du plan. Pour 06 et 07, ce sont des lieux probables : on le dit dans le rapport.
- **Les 15 blocs** : une copie jetable `Cite_vitrine`, ni publiée ni commitée, sur laquelle RouteShot (`commands`) pose les 15 blocs en rangée devant le joueur, de face. Une capture par bloc, plus une vue en situation sur `Cite_test` (devantures en façade, étals, caisses du péage). Ensuite `grep "Failed to load model\|Unable to load model" latest.log` ne doit rien donner pour `interregne:`.
- **Règles RouteShot** :
  - `quit=true` par défaut ;
  - à la fin ou à l'arrêt, on supprime toute `request.properties` en attente et on rend le mode créatif ;
  - on ne déclare jamais « fini » sur une vue du ciel seule ;
  - chaque lot de captures est relu (vue proche, de dos, cohérence) avant d'être cité.

### 5.3 Build, tests, environnement

- `./gradlew build`, `./gradlew test`, `./gradlew runGameTestServer`, puis `./gradlew checkEnv` : aucun `PROBLÈME`. Tout passe par `heavy.sh`, une tâche lourde à la fois, `testing.flag` levé pendant client, serveur et GameTests.
- GameTest neuf : l'HdV a un stock initial au premier chargement du monde, et seulement au premier (§6.2).

---

## 6. Services

### 6.1 Catalogues du sud

- `armurier`, `mage` et `joaillier` retrouvent les lignes `minecraft:` et `interregne:` de `72d9b225` qui manquent. On fusionne : on garde les catégories et les lignes de mods de la version actuelle, on ajoute les lignes vanilla absentes, sans doublon (même objet).
- `SudShopsTest` remet son seuil à `>= 10`. Le test vérifie les 9 vendeurs du sud et doit passer au vert.

### 6.2 Stock initial de l'Hôtel des Ventes

- Nouveau fichier `data/interregne/cite_services/stock_initial.json` : des lots d'objets vanilla courants, que l'Empire revendrait. On reprend le barème de `rachat.json` pour les prix : ce sont des **objets** et des **quantités**, aucun texte joueur.
- `ResaleStock` reçoit un drapeau `seeded`, sauvegardé avec le monde. Révision : la première version remplissait par `add()` dès que le drapeau était faux. Or un monde existant (playtest, serveur) n'a pas ce drapeau, et `add()` applique `MAX_LOTS` par `removeFirst()` : de vrais objets vendus par des joueurs auraient été évincés au profit du stock gratuit. Règles retenues :
  - on ne remplit **que si `lots` est vide** et que le drapeau est faux. Un monde qui a déjà des lots reçoit le drapeau sans aucun ajout ;
  - le remplissage n'évince jamais : il s'arrête à `MAX_LOTS`, sans `removeFirst()` ;
  - le drapeau ne passe à vrai **qu'une fois le remplissage réussi** (fichier lu, au moins un lot posé). Un `stock_initial.json` vide ou illisible laisse le drapeau faux et écrit un avertissement : le monde sera rempli au prochain démarrage une fois le fichier corrigé.

  Le GameTest couvre les trois cas : monde vide (rempli), monde avec des lots (rien d'ajouté, rien d'évincé), second chargement (pas de re-remplissage).
- `ServiceData` charge le fichier comme les autres (`chevaux`, `forge`, `rachat`), et une ligne illisible est rejetée avec un avertissement. Preuve : GameTest et capture UiShot de l'écran de l'HdV.

### 6.3 Textures des 5 chevaux

C'est un point d'architecture durable : on le propose ici et on le remonte en question. **Révision : rien n'est implémenté en B1 tant que Duncan n'a pas répondu** (règle du `CLAUDE.md` : confirmation avant un choix d'architecture durable). La première version le faisait faire à T5 dès la vague 1, ce qui contredisait la règle. Les textures dépendent en plus de Blockbench, injoignable, et T4 aurait piloté le même Blockbench en parallèle. Le critère 5 « textures des 5 chevaux » est donc **réservé** et dit comme tel au rapport.

Ce que la réponse de Duncan devra couvrir, relevé par la critique :
- **deux chemins de code vendent des chevaux** : `services/Stables` (lit `chevaux.json`) et `sud/SudShops.Stable.deliver → spawn()` (5 `HorseSpec` codés en dur, `Variant` vanilla). Une nouvelle entité devrait remplacer les deux, sinon elle n'apparaîtrait que chez un vendeur ;
- une sous-classe de `Horse` exige l'enregistrement de ses attributs (`EntityAttributeCreationEvent`), sans quoi le jeu plante à l'apparition ;
- `MAX_HORSES` compte par `getEntitiesOfClass(AbstractHorse)`, la sous-classe est donc bien comptée ;
- un poulain né de deux chevaux impériaux redeviendrait un cheval vanilla (`getBreedOffspring`), sauf code en plus.
- **Proposition** : une entité `interregne:cheval_imperial`, sous-classe de `Horse`. Elle garde l'IA, la selle et l'inventaire vanilla, et porte une donnée synchronisée `robe` (l'id du cheval dans `chevaux.json`). Son rendu est une sous-classe de `HorseRenderer` qui choisit `textures/entity/cheval/<robe>.png`. `Stables` fait apparaître cette entité à la place de `EntityType.HORSE`. Ce sont nos propres entités, pas des citoyens MineColonies.
- **Les 5 textures** (64 × 64, sur le gabarit du cheval vanilla) sont peintes dans **Blockbench** : source `.bbmodel` dans `art/cite-chevaux/`, export dans `assets/interregne/textures/entity/cheval/`. Si le MCP de Blockbench ne répond pas, la tâche s'arrête sur ce point et le signale.
- **Alternative moins invasive**, si Duncan refuse une nouvelle entité : une couche de rendu sur les chevaux vanilla qui portent une étiquette. Mais l'étiquette n'est pas synchronisée au client sans code réseau : c'est plus fragile.

---

## 7. Les 15 blocs sans modèle : la correction

La cause est établie (§0.3). La correction se fait **dans Blockbench**, à la source :
1. Dans `art/cite-kit/blockbench-scripts/kb.js`, `KB.cube` n'accepte plus que les angles de 1.21.1 : un angle hors de la liste fait échouer le script, au lieu de produire un modèle que le jeu refuse. Le projet Blockbench est réglé sur le format Java Block/Item 1.21.1, rotation sur un seul axe.
2. Dans `build2.js` à `build4.js`, chacun des 15 blocs est repris :
   - les petits angles décoratifs (1° à 17°) passent à 0° ou ±22,5° ;
   - les 22° passent à 22,5° ;
   - les 28° à 38° passent à ±22,5° ou ±45°, selon ce qui garde la silhouette ;
   - les anneaux du joaillier (pas de 45° jusqu'à 405°) sont décomposés : un quart de tour se fait par l'échange des coordonnées de l'élément, et le reste par une rotation de 45° sur un seul axe ;
   - l'étoile à 5 branches de l'enchanteur (72°) ne s'écrit pas en 1.21.1. Elle est redessinée en 4 ou 8 branches, dans Blockbench, et on le signale.
3. On réexporte depuis Blockbench par `KB.make("<id>")` : le modèle JSON, le `.bbmodel` et les textures. On vérifie dans Blockbench, de face, que la silhouette tient.
4. Preuves : `kitModelsLoadIn1211` au vert, `latest.log` sans erreur de modèle `interregne:`, une capture en jeu de chacun des 15 (§5.2).

**Si le MCP de Blockbench ne répond pas** au moment de la tâche (il était injoignable, `ECONNREFUSED`, pendant cette conception et pendant la critique), la tâche s'arrête, le dit dans `questions`, et **n'édite pas les JSON à la main ou par script** (règle de la fiche et du dépôt). Le test `kitModelsLoadIn1211` est quand même ajouté, avec sa liste `CASSES_CONNUS` des 15 (§4) : le build reste vert, et la liste dit ce qui reste. Révision : la première version ajoutait un test rouge exprès, qui aurait bloqué `./gradlew build` (il lance les JUnit, `build.gradle:202`), donc T9 et le critère 8.

---

## 8. Découpage en tâches et en vagues

Au plus 10 tâches. Deux tâches sans lien de dépendance ne touchent jamais le même fichier (elles tournent en même temps dans le même worktree). Le dossier de captures et `run/` appartiennent au détenteur du verrou `heavy.sh`. Chemins Java relatifs à `mod/src/main/java/fr/kodistan/interregne/cite/` (ou `mod/src/test/java/…/cite/` pour les tests).

| # | Tâche | Zone de fichiers (exclusive) | Lourd ? | Dépend de |
|---|---|---|---|---|
| T1 | Données du plan : tableau retiré (dont `parvis_eglise` étendu à sa place), bourse de l'HdV (fiche et croquis), annexe activée, `defaut: rigole`, contrôleur à 0 et tests Python (dont le cas d'export faussé), `EgliseBuildTest` adapté | `mod/src/main/resources/interregne/cite_imperiale/*.json`, `mod/tools/cite_imperiale/*`, `mod/docs/cite-imperiale-concepts.md`, `mod/docs/img/concepts/`, `eglise/Eglise.java` (1 ligne), `CiteVendorPoses`, test `eglise/EgliseBuildTest.java` | non | — |
| T2 | `CiteCirculation`, `CitePlan.applyCirculation` (gel des orientations implicites, `entree` point, `deplace` nuls, `data()` réécrit), `CiteClearance`, `ClearanceCanvas` (passes de décor libre seulement), `CiteScene.collision`, `SceneWalker`, `CiteCirculationTest`, `CitePlanExport` (routes d'origine) | `CitePlan.java`, `CiteCirculation.java`, `CiteClearance.java`, `build/CiteRegistry.java`, `build/ClearanceCanvas.java`, tests `build/CiteScene.java`, `build/SceneWalker.java`, `CiteCirculationTest.java`, `CitePlanExport.java` | `compileJava` isolé | T1 |
| T3 | Toits H5, H1 variante, H2, `roofsClosed`, `Canvas.roofFill` | `build/Brush.java`, `centre/Toiture.java`, `build/Canvas.java`, `build/MemoryCanvas.java`, tests `CiteChecks.java`, `CiteStructuresTest.java`, `PalaisTest.java`, `SudBuildTest.java` | non (JUnit à la vague 3) | — |
| T4 | 15 blocs via Blockbench ; `kitModelsLoadIn1211` avec la liste `CASSES_CONNUS` (ajouté même sans Blockbench) | `art/cite-kit/**`, `assets/interregne/models/block/*`, textures `mat_*` réexportées, test `KitResourcesTest` | non (Blockbench) | — (Blockbench pour la réparation) |
| T5 | Services : catalogues du sud, `SudShopsTest` à 10, stock initial de l'HdV (sans éviction, drapeau après succès) et son GameTest. **Pas de chevaux** (réservé, §6.3) | `services/ResaleStock.java`, `services/ServiceData.java`, `mod/src/main/resources/data/interregne/cite_shops/*`, `…/cite_services/stock_initial.json`, test `SudShopsTest`, `dev/gametest/` (nouveau fichier) | non | — |
| T6 | Couche `rues` : rangs, places et parvis (dont la place du tableau), rigole, ponts déclarés, garde-fou des ouvertures `CiteWalls` et test des ouvertures (porte sud par `GATE`) ; ponts du palais dans `Canaux` | `rues/Rues.java`, `CiteWalls.java`, `palais/Canaux.java`, test `CiteWallsOpeningsTest.java` (nouveau) | non | T2 |
| T7 | Décor sous masque : `Allees`, `Verdure`, `Lampadaires` (hors bande, sans `onRoad`, rangs 1-2), `ZonesLibres`, `clearOfTrees`, `Jardins`, `Coin`, `GrandEscalier`, `palais/Decor` ; `pathsClear`, `bridgesAtCrossings`, `southGateToPalace` | `decor/*`, `palais/GrandEscalier.java`, `palais/Decor.java`, `palais/Jardins.java`, `CiteGenerator.java`, test `CitePathsTest.java` | non | T2 |
| T8 | Bâtiments : lots (`QuartierMaisons`, `Rangee`, `Marche`, façades « vers le croissant »), audit des 19 façades (HdV, casino, enchanteur, stand de tir, forge, écuries, bazar, atelier…), ruelles, hauteurs ; seul éditeur de `plan.json` et `plan-circulation.json` en vague 2 ; `doorsReachPath`, `movedPlotsMeetTheirStreet` | `maisons/*`, `sud/*` **sauf** `sud/SudShops.java`, `place/Marche.java`, `centre/HotelDesVentes.java`, `jeux/CasinoImperial.java`, `jeux/StandDeTir.java`, `boutiques/*`, `plan.json`, `plan-circulation.json`, test `CiteDoorsTest.java` | non | T1, T2 |
| T9 | Intégration : build, JUnit complet, export et contrôleur sur le plan généré, GameTests, scénario `cite` (sans colonie, génération asynchrone, `Map.ofEntries`, `max-tick-time=-1`, surface plate en Y -40), monde `Cite_test` neuf (ancien vers `saves-old/`), `publishSave`, `saves.json` | `dev/ScenarioRunner.java`, `dev/CiteScenario.java`, `mod/env/saves.json`, `run/` | **oui** (une étape à la fois) | T1 à T8 |
| T10 | Captures RouteShot (`shots=` sur une copie jetable, jamais `posts=`), bord de zone, relecture, mise à jour du document du plan, fiche de passation, `checkEnv` final | `mod/docs/oneshot/cite-b1-poses.txt`, `mod/docs/cite-imperiale-plan-logique.md`, `mod/docs/passation-cite-b1.md`, `mod/docs/img/cite-b1/` | **oui** | T9 |

- **Vague 1**, en parallèle, sur des zones disjointes : T1, T3, T4, T5. T2 démarre dès que T1 est commité.
- **Vague 2** : T6, T7 et T8, en parallèle après T2 (T8 aussi après T1, qui lui laisse les JSON). Zones disjointes : `palais/Canaux` à T6, `palais/Decor`, `palais/Jardins` et `GrandEscalier` à T7 ; `CiteChecks` reste à T3 ; T7 et T8 écrivent leurs propres classes de test et partagent `SceneWalker` (écrit par T2, lu seulement).
- **Vague 3** : T9 puis T10, en série, toutes deux lourdes.
- **2 tours de vérification** : chacun relit les captures de T10 et les sorties de T9, corrige dans la zone de la tâche fautive (un seul agent), puis relance T9 et T10, strictement bornés.
- **Commits** : un par tâche au moins, en français, avec le pourquoi. Pas de push.

**Budget, révisé.** La critique additionnait toutes les tâches (13 h) comme si elles tournaient en série, et concluait qu'il ne restait rien pour la vérification. C'est faux pour le temps écoulé : les tâches d'une même vague tournent en parallèle, seules les tâches lourdes passent l'une après l'autre. En revanche, la phrase « le reste va aux tours de vérification » ne chiffrait rien : on la remplace par un chemin critique.
- Vague 1 : T1 0 h 30, puis T2 1 h 15 (T3, T4, T5 tournent pendant ce temps, 1 h 15 au plus chacune) : **1 h 45** ;
- Vague 2 : T6, T7, T8 en parallèle, 1 h 30 au plus : **1 h 30** ;
- Vague 3 : T9 1 h 30, T10 1 h 30 : **3 h** ;
- soit **6 h 15** de chemin critique, plus **2 × 1 h 30** de tours de vérification bornés (correction + relance de T9/T10) = **9 h 15**. Lancé à 13:20Z, échéance 02:20Z : il reste environ **2 h 45** de marge, dont les 45 min réservées avant l'échéance. Si une vague dépasse de plus d'1 h, le second tour de vérification est réduit à la relecture des captures, et on le dit au rapport.

---

## 9. Comment chaque critère de « fini » sera prouvé

| # | Critère | Preuve |
|---|---|---|
| 1 | Plan appliqué, masque, allées et parvis avant le décor, ponts | `CiteCirculationTest`, `pathsClear` (compteur de refus à 0), `doorsReachPath`, `bridgesAtCrossings`, `southGateToPalace`. Contrôleur sur le JSON (`--variante toutes`, sortie 0) **et** sur le plan généré (`--res build/cite-plan-effectif --variante rigole`, 0 erreur). |
| 2 | 14 déplacements, 6 rotations, hauteurs | `CiteCirculationTest` (emprises, `y`, `Site.entrance()`), `movedPlotsMeetTheirStreet`, contrôleur sur le plan généré (portes réelles). |
| 3 | Toits fermés | `roofsClosed` dans les trois suites de structures, plus les 18 captures RouteShot de près, de face et de dos (maisons SE et SO, taverne, banque, rangée sud, péage). |
| 4 | 15 blocs | `kitModelsLoadIn1211` au vert avec `CASSES_CONNUS` vide, `latest.log` sans `Failed to load model interregne:`, une capture par bloc sur `Cite_vitrine`, des vues en situation sur `Cite_test`. |
| 5 | Services | GameTest du stock initial (3 cas), capture UiShot de l'HdV, `SudShopsTest` au seuil de 10. Textures des chevaux : **réservées à Duncan** (§6.3), dit au rapport. |
| 6 | `Cite_test` propre | `level.dat › LevelName` = « Cite_test » (lu par un petit script Python NBT, ou par la liste des mondes en jeu), une vue du ciel sans la colline, la sortie de `publishSave` et le commit de `saves.json` (ou le signalement `gh` non authentifié). |
| 7 | Captures au regard du joueur | Les 6 + 4 + 6 + 1 + 1 poses du §5.2, et les 8 « après » des anomalies 01 à 08, rangées dans `mod/docs/img/cite-b1/` avec un tableau avant/après dans la fiche de passation. |
| 8 | Build, JUnit, GameTests, `checkEnv` | Sorties de `heavy.sh` citées dans le rapport, aucun `PROBLÈME`. |
| 9 | Document du plan et passation | `cite-imperiale-plan-logique.md` : un nouveau §10 « Appliqué en B1 » (ce qui est fait, écarts, reste pour B2) et les sorties du contrôleur recollées avec leur date. `mod/docs/passation-cite-b1.md` : où entrer (`Cite_test`, spawn, commande `/tp` vers la porte sud), quoi regarder, dans l'ordre de la marche, et les questions ouvertes. |

Ce que ces preuves ne couvrent pas : **personne n'aura marché dans la ville**. Le ressenti de la marche, la largeur des rues et la hauteur des ponts se jugent en jeu par Duncan, sur les captures et lors de sa visite.

---

## 10. Questions encore ouvertes du §9 : le choix du plan validé, appliqué tel quel

On n'invente rien : on applique ce que le plan écrit, et le rapport le liste.
- **Q3, parcelles colonie** : au bord est, derrière l'`allee_colonies`, hors du hub. Le groupe SE perd environ 60 % de ses maisons (2 lots).
- **Q4, rangée SO et ruelles** : la rangée a 4 lots, façade ouest, sans catégorie et sans vendeur. Les ruelles sont des chemins.
- **Q8, règle de façade** : la lettre de la fiche (le chemin le plus proche).
- **Q9, couleur des particules de la banque** : aucune n'est posée.
- **Q10, poternes** : percées par les deux chemins du plan (§2.3).
- **Q11, quartiers 26/27** : les 4 allées d'accès sont tracées, les maisons sont laissées à `ZonesLibres`, sans lots.
- **Q12, hôtel de ville** : façade ouest vers la volée est.
- **Q13, église en ardoise** et **Q14, portes décentrées** : ce sont des concepts, donc B2. Rien en B1.
- **Q15, limite nord du centre** : la place seule (lecture appliquée par le contrôle 8).
- **Couleurs** : aucune décision neuve en B1. Les boutiques gardent leur apparence.

---

## 11. Risques

| # | Risque | Parade |
|---|---|---|
| R1 | Le MCP de Blockbench est injoignable (c'était le cas pendant la conception et la critique). Cela bloque les 15 blocs. | T4 s'arrête sur la réparation et le signale ; `kitModelsLoadIn1211` garde le build vert par sa liste. Aucun repli par script. Le reste de B1 n'en dépend pas. Les chevaux sont réservés (§6.3). |
| R2 | Les éléments déplacés aplanissent le terrain à leur nouvelle place (`LEVELLING`), et le relief des voisins change : marches imprévues sur l'axe. | `movedPlotsMeetTheirStreet` et `doorsReachPath` sur `CiteScene`. Correction par `deplace.y`, puis contrôleur relancé. |
| R3 | Le stand de tir, l'HdV et le casino utilisent des constantes qui supposent l'ancienne largeur (`StandDeTir` : `X0`, `Z1`). | T8 rend paramétrique le strict minimum. `insidePlot` et `doorOnEntrance` existent déjà. On signale toute dégradation d'apparence (B2 refait ces structures). |
| R4 | `CiteWalls.openings` perce le rempart pour tout chemin qui finit à moins de 5 blocs d'un mur. | Garde-fou par rang et par `fin` (§2.3), et une vérification JUnit : les passages percés par `openings` sont exactement les routes est et ouest et les 2 poternes ; la porte sud reste ouverte par `Rempart.GATE`, vérifiée à part (`axe_sud` s'arrête à 12 blocs du mur). |
| R5 | Déplacer les lampadaires hors de la bande laisse des tronçons sans lumière, là où des bâtiments bordent la rue. | Accepté (la fiche interdit le chemin). On le mesure : nombre de lampadaires avant et après, cité dans le rapport. Une capture de nuit si le temps le permet. |
| R6 | La rigole change de niveau d'eau entre deux tronçons, et un seuil est visible hors d'un pont-dalle. | On aligne les tronçons sur les pont-dalles déclarés. Sinon la marche d'eau reste, et on la signale avec une capture. |
| R7 | Bras sur le rebord du Bassin haut : il ne reste qu'une colonne libre (§7.1 du plan). Le rebord de quartz pourrait dépasser du sol de marche. | `southGateToPalace` le prouve ou échoue. La correction ne touche que le rebord sous la bande du bras (zone acceptée par Duncan). On ne réduit pas le bassin (question 7, réservée). |
| R8 | `CiteScene` charge toute la ville en mémoire : les tests de chemins sont longs et gourmands. | Les tests partagent l'instance unique (`CiteScene.get()`), et ils passent par `heavy.sh` comme tout `./gradlew test`. |
| R9 | Le monde plat neuf n'a pas les réglages de l'ancien `Cite_test` (règles, heure, point d'apparition). | Le scénario `cite` les fixe (§5.1). Le point d'apparition se place devant la porte sud, en (3000, sol, 138), pour que la visite commence par l'entrée. |
| R10 | Duncan teste le client PvP en parallèle : collision de JVM lourdes. | Tout passe par `heavy.sh`. On ne touche jamais au worktree `mode-pvp`. |
| R11 | Les numéros de ligne cités (`Brush:436`, `Toiture:194`…) datent du commit `ba499846`. | Chaque tâche relocalise avant de modifier. |

---

## 12. Hors périmètre (rappel de la fiche)

- La refonte des 16 boutiques selon leurs concepts (15 après le retrait du tableau), les enseignes géantes (dont la bourse de l'HdV), le clignotement du casino, les palettes et les pièces Blockbench des concepts : tout cela, c'est B2.
- Les destinations des portails, l'enchère interactive, l'orbe d'Oblivion et le shader.
- Le palais, les remparts (hors poternes du plan validé), le fleuve et les quartiers 26/27 ne bougent pas.
- Ni push, ni PR, ni merge.

---

## 13. Révision après critique (2026-12-03)

Deux relectures (conformité, robustesse) ont produit 21 critiques. Chacune a été vérifiée dans le code avant d'être retenue.

| Critique | Verdict | Où c'est traité |
|---|---|---|
| Scénario `cite` : colonie exigée, watchdog sur `sync`, `Map.of` plein | Retenue (vérifiée : `ScenarioRunner:39-49`, `:145-155`, `max-tick-time=60000`) | §5.1 |
| Orientations implicites qui basculent (6 éléments, dont quartiers 26/27) | Retenue | §1.2 (gel), `CiteCirculationTest` |
| Filet `ClearanceCanvas` sur toute la couche `decor` | Retenue | §1.3 (passes de décor libre seulement, air toléré) |
| `CiteScene` ne voit que les blocs qui occultent ; `walkOut` inutilisable | Retenue (vérifiée : `CiteScene:85-90`) | §4 (`collision`, `SceneWalker`) |
| Monde plat par défaut : mur d'eau au bord de zone | Retenue | §5.1 (surface en Y -40, capture du bord) |
| Export du contrôleur cassé par construction (signalé deux fois) | Retenue | §4.1 (routes et canaux d'origine dans l'export) |
| Stock initial qui évince de vrais lots ; drapeau posé sur échec | Retenue (vérifiée : `ResaleStock:88-104`) | §6.2 |
| Deux chemins de vente de chevaux, attributs, poulain | Retenue, versée dans la question à Duncan | §6.3 |
| Entité cheval implémentée sans l'accord de Duncan | Retenue | §6.3 (réservée), T5 sans chevaux |
| Lampadaires : `onRoad` jamais vrai hors bande ; lampadaires sur les 31 chemins | Retenue | §1.3 |
| Format JSON : `deplace` nuls, façade « vers le croissant », `data()` périmé | Retenue (vérifiée : 24 `deplace` nuls) | §1.2 |
| `EgliseBuildTest` rouge après le retrait du tableau (signalé deux fois) | Retenue (vérifiée : `orElseThrow` ligne 113) | §2.6, zone de T1 |
| Sauvegarde de l'ancien monde dans `saves/` (avertissement checkEnv) | Retenue | §5.1 (`saves-old/`) |
| Portes décentrées de l'HdV et du casino refusées par `doorsReachPath` | Retenue | §1.2 (`entree = porte`) |
| `kitModelsLoadIn1211` rouge exprès bloque le build | Retenue | §4, §7 (`CASSES_CONNUS`) |
| RouteShot : `posts` pose des Postes commerciaux | Retenue (vérifiée : `RouteShot:40-43`) | §5.2 (`shots=`, copie jetable) |
| Budget de 13 h sans place pour la vérification | **En partie écartée** : la somme suppose des tâches en série, or les vagues sont parallèles. Le chemin critique fait 6 h 15. Retenue sur le fond : la marge n'était pas chiffrée | §8 (budget révisé) |
| Chiffres : 31 chemins versés et non 33, 19 façades et non 6, éléments sans façade | Retenue (vérifiée : 36 chemins, 2 volées, 3 `ref`, 19 `facade`) | §1.2, §2.5 |
| Place du tableau laissée à `Verdure` | Retenue | §2.6 (`parvis_eglise` étendu) |
| R4 : `axe_sud` ne touche plus le mur, la porte sud vient de `GATE` | Retenue | §2.3, R4 |
| Zones de fichiers : JSON sans propriétaire en vague 2, `walkOut` privé, deux `StandDeTir` | Retenue (vérifiée : `jeux/` et `sud/StandDeTir.java`) | §2.5, §4, §8 |

Aucune critique n'a été jugée entièrement fausse. Seule la conclusion du budget est écartée, pour la raison donnée ci-dessus.
