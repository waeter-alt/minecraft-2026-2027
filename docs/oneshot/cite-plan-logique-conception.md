# Conception — chantier A « cite-plan-logique » (révision 1)

Document de conception du chantier A de la fiche `.claude/oneshot/cite-finition/fiche.md` (citadelle impériale, refonte de la lisibilité). Il dit **quoi produire, où, comment, et comment chaque critère de « fini » sera prouvé**. Les agents d'implémentation du chantier A le suivent tel quel.

Révision 1 (2026-12-03) : elle intègre les deux critiques (conformité et robustesse). Le §11 dit, critique par critique, ce qui a été retenu, corrigé ou écarté.

Rappel du périmètre :
- **A ne construit rien.** Pas de régénération du monde, pas de modification du générateur Java, pas de Blockbench.
- A produit des données inertes, des scripts Python de contrôle et de rendu, des images et deux documents.
- A s'arrête pour validation par Duncan.

Worktree `side-projects/mc-cite-imperiale`, branche `feature/cite-imperiale`. Coordonnées : celles de `plan.json` (origine = centre de la fontaine, x vers l'est, z vers le sud).

---

## 1. Ce que l'exploration a établi

### 1.1 Le générateur aujourd'hui (lecture seule)

- **Données** : `mod/src/main/resources/interregne/cite_imperiale/plan.json` plus ses annexes `plan-*.json`. Seules les annexes listées dans `plan.json › annexes` sont chargées par `CitePlan.load()`, et une annexe absente est ignorée.
- **Eau** : `CitePlan.addAnnex` ne garde comme canaux que les eaux qui ont une `line`. Le **Bassin haut** (`circle [0,-140,12]`) n'est pas un canal pour le générateur : il est posé à part. Le contrôleur Python doit donc le lire lui-même comme une surface d'eau.
- **Liaison plan → structure** : `build/CiteRegistry.java`. On passe par le champ `structure`, par l'id d'élément, par le `kind`, ou par une passe sur tout le plan (`pass`).
- **Orientation des bâtiments** : `build/Site.entrance()` renvoie une **direction**, jamais une position. Elle lit `entree` (direction ou point). Si `entree` vaut null, la façade se tourne vers le côté du rectangle le plus proche d'une route (`Site.java:288-324`, repli `roadDistance`).
  - **Presque toutes les boutiques du centre ont `entree: null`** : banque, HdV, taverne, casino, enchanteur, apothicaire, tour du mage, atelier d'armes, bazar, bijouterie, forge, écuries, stand de tir.
  - Leur orientation est donc un effet de bord de la géométrie des routes, jamais une intention.
  - La structure place ensuite sa porte où elle veut sur ce côté : la position réelle de la porte n'est écrite nulle part dans le JSON.
  - `Frame.footprint` échange largeur et profondeur quand l'entrée est à l'est ou à l'ouest : la largeur de façade est toujours la longueur du côté qui porte l'entrée. Tourner un bâtiment de 90° change donc la largeur de sa façade.
- **Couches** : `terrain`, `remparts`, `rues`, `batiments`, `decor`, `pnj`.
  - Le décor est posé **après** les rues.
  - Il ne connaît que des distances aux lignes de route. Il ignore les escaliers, les paliers, les portes et les parvis.
- **Contrôles existants** (`src/test/.../cite/build/CiteChecks.java`) : `insidePlot`, `roofsClimb`, `nothingFloats`, `doorOnEntrance`.
  - Aucun ne vérifie qu'un chemin est dégagé, qu'il est relié au réseau, qu'une façade est tournée vers la rue, ni qu'un pignon est fermé.
- **Kinds d'éléments de `plan.json`** : `batiment` (18), `parcelle` (10), `zone_libre` (6, ce sont les quartiers 26 et 27), `maisons` (3 groupes en polygone), `place` (2), `plateforme`, `escalier`, `porte`, `pont`, `marche`. `fleuve` et `enceinte` (remparts, tours) sont des clés à part, pas des éléments.

### 1.2 Le réseau de rues actuel, en chiffres

| Fait | Source | Conséquence |
|---|---|---|
| La Grand-rue sud (x = 0, z 14→150, largeur 10) porte en son milieu le **Canal sud** (`line [[0,30],[0,140]]`, largeur 3, plus 1 de rebord, plus un quai de 3,5 de chaque côté, soit ±6 blocs). | `plan.json › eau`, `rues/Rues.QUAY` | L'axe principal n'est plus une rue mais un canal avec ses quais. |
| `decor/Allees` plante un peuplier tous les 13 blocs **« sur le pavé juste au-delà du quai »** de chaque canal qui traverse une rue ou une place. | `decor/Allees.java`, en-tête | Des arbres sont plantés sur la chaussée même de l'axe (captures 01 et 08). |
| Les rues diagonales SO et SE partent de (±22, 48). | `plan.json › routes` | Il reste 16 blocs d'herbe entre leur départ et le quai : elles ne touchent jamais l'axe (capture 08). |
| `decor/Verdure` remplit tout le sol « que personne ne possède » : bosquets, prés, sentiers au bruit, et **une haie partout où le sol libre touche une rue ou un mur**. | `decor/Verdure.java`, en-tête | Entre une porte et la rue, le sol est « libre » : il reçoit une haie ou un pré au lieu d'un parvis (captures 05 et 07). |
| Le Bassin haut (cercle de rayon 12 en (0, -140)) et le Canal du palais s'intercalent entre le haut du Grand escalier (z -130) et l'Avenue du palais (z -153). | `plan.json › eau`, `plan-palais.json` | Le chemin de l'escalier vers le palais débouche dans un bassin (capture 04). |
| Le **Canal de l'escalier** (`line [[0,-128],[0,-24]]`) occupe l'axe x = 0 de l'escalier ; le **Canal du Croissant** coupe x = 0 en z ≈ -21, à l'intérieur de la place du croissant. | `plan.json › eau` | Un chemin tracé en x = 0 dans l'escalier longerait l'eau sur 104 blocs ; l'axe fontaine → escalier franchit le Canal du Croissant. |
| Le Grand escalier pose du décor **sur les bandes de marche** : massifs (palier A), deux pavillons (B), orangers en bacs (C), piliers-portail (D, x local 2-3 et 27-28), et des lampadaires en x local 2 et 27 sur chaque palier (`lamps()`). En travers : x local 0 et 29 = parapets, 1…11 et 18…28 = marches, 12 et 17 = rebords des bassins, 13…16 = eau. | `palais/GrandEscalier.java:24`, `:447`, `:492-500` | Obstacles sur l'escalier (captures 02 et 03). |
| Les abords de l'axe sud sont la parcelle colonie A, un verger, un puits, la cour au linge, la parcelle colonie B, les maisons SE et SO, puis plus loin les écuries et le stand de tir. | `plan.json`, `plan-jardins.json`, `plan-vie.json`, `plan-decor.json` | Le joueur qui entre par la porte sud longe des maisons et des parcelles vides, pas des boutiques : la ville « ne va nulle part » (critère 3). |
| Défauts déjà présents dans les données : les maisons SO (`poly` jusqu'à (-9,141)) empiètent sur `porte_principale_et_barbacane_pont` (`rect [-20,138,20,246]`) ; le Sentier du puits finit dans le rect du puits. | `plan.json`, `plan-rues.json`, `plan-decor.json` | Le contrôleur doit distinguer un défaut préexistant d'une extrémité voulue (§4). |

### 1.3 Les toits (capture 06)

Toits concernés :
- maisons : `maisons/MaisonColombages`, via `Brush.roof` ;
- bâtiments à ailes : `centre/Toiture`, utilisé par la banque, l'HdV et la taverne ;
- 15 autres structures : `Brush.roof` (sud, jeux, église, péages…).

`Toiture.build` donne à chaque colonne **la plus haute des ailes qui la couvrent**, et chaque aile a son propre débord `over` sur ses quatre côtés. `Toiture.insideWalls` (`:229-243`) supprime déjà le débord d'une aile basse **à l'intérieur des murs** d'une aile plus haute.

Hypothèses à confirmer en A (§5.4) :
- **H1, l'aile qui dépasse** : le débord d'une aile basse n'est supprimé qu'à l'intérieur des murs d'une aile plus haute. **Hors de ces murs** (au ras du plan d'un pignon, dans l'angle rentrant de deux ailes), la bande de débord reste et dépasse du pignon.
- **H2, le pignon coupé** (confirmé par lecture du code) : `fillGables` (`:245-266`) travaille aile par aile, jusqu'à la hauteur de cette aile, en `setIfAir`. Là où une aile plus basse coupe le plan du pignon d'une aile plus haute, le pignon s'arrête à la hauteur de l'aile basse. Il reste un trou ou une marche dans le crépi.
- **H3, propre aux maisons** : pente `pitch = 2` avec encorbellement `j`. Le toit couvre `zb - j … zf + j`, alors que `gables()` ne décore que du crépi déjà posé. À vérifier sur l'échantillon `haute` et sur les paires de maisons de `ZonesLibres`.
- **H4, les structures en `Brush.roof`** (église, rangée et ruelles du sud, péages, jeux…) : `Brush.roof(..., gable)` remplit le pignon de la boîte qu'on lui passe ; si une structure appelle `roof` sur deux boîtes accolées de hauteurs différentes, on retrouve H1/H2 sans passer par `Toiture`. À vérifier sur au moins 4 d'entre elles (§5.4).

---

## 2. Livrables de A (fichiers touchés)

Tous dans le worktree. **Aucun fichier Java de `src/main` n'est modifié.**

| # | Fichier | Nature | Critère servi |
|---|---|---|---|
| L1 | `mod/src/main/resources/interregne/cite_imperiale/plan-circulation.json` | **Nouvelle annexe, inerte** : volontairement absente de `plan.json › annexes`, donc ignorée par le générateur tant que B ne l'y ajoute pas. Elle est sous `src/main/resources`, donc emballée dans le jar : sans effet tant que non listée, mais c'est une raison de plus pour lancer `checkEnv` et le build en vérification finale (§7). | 1, 2, 3 |
| L2 | `mod/tools/cite_imperiale/check_plan_logique.py` | Contrôle automatique du plan | 1 (preuve), 2, 3 |
| L3 | `mod/tools/cite_imperiale/test_check_plan_logique.py` | Tests du contrôleur sur de petits plans fabriqués exprès (`unittest`, léger) | 1 (preuve que la preuve marche) |
| L4 | `mod/tools/cite_imperiale/render_plan_logique.py` | Rendus vus du ciel | 1 |
| L5 | `mod/docs/img/cite-plan-logique.png`, `cite-plan-logique-centre.png`, `cite-plan-logique-avant.png` | Images produites par L4 | 1, 2 |
| L6 | `mod/tools/cite_imperiale/croquis_iso.py` + `mod/tools/cite_imperiale/concepts.json` | Croquis isométriques des concepts (PIL), un volume simple par concept | 4 |
| L6b | `mod/tools/cite_imperiale/check_concepts.py` | Vérifie pages, rubriques et images des concepts (§7, critère 4) | 4 |
| L7 | `mod/docs/img/concepts/<id>.png` | Un croquis par boutique ou service | 4 |
| L8 | `mod/docs/cite-imperiale-plan-logique.md` | Document principal : plan, anomalies, centre-ville, toits, liste chiffrée de B | 1, 2, 3, 5, 6 |
| L9 | `mod/docs/cite-imperiale-concepts.md` | Une page par boutique ou service | 4 |
| L10 | `mod/docs/img/cite-toits/*.png` | Vues de côté des échantillons de toits fautifs, copiées depuis `build/cite-shots/` **après vérification de leur date** (§5.4) | 5 |
| L10b | `docs/oneshot/cite-toits-diagnostic.md` | Notes brutes du diagnostic des toits, reprises dans L8 | 5 |
| L11 | `mod/docs/img/retours-duncan/01…08-*.png` | Copie des captures 01 à 08 de Duncan depuis `.claude/oneshot/cite-finition/retours-duncan/` du dépôt principal (lecture seule là-bas), pour que L8 ne pointe pas hors du dépôt | 2 |

Pourquoi une annexe séparée plutôt qu'une modification de `plan.json` :
- Toucher `entree`, `routes`, `eau` ou une emprise dans `plan.json` changerait **immédiatement** la génération et les tests JUnit qui lisent le plan (`CiteStructuresTest`, `RuesDecorTest`…).
- La fiche interdit de modifier le générateur en A, et un plan non validé ne doit rien casser.
- Le contrôleur lit `plan.json`, ses annexes **et** `plan-circulation.json` : c'est bien « le plan » qui est contrôlé.
- En B, la première étape consiste à ajouter l'annexe à `annexes` et à apprendre à `CitePlan` à lire ses champs (§6).
- Conséquence assumée : **aucune autre annexe n'est modifiée en A**, `plan-palais.json` compris. Tout ce qui doit être dit sur un élément d'une autre annexe (traversable, déplacé, remplacé) se dit dans L1.

---

## 3. Le format de `plan-circulation.json` (L1)

```jsonc
{
  "_doc": "Plan logique (chantier A). Inerte tant qu'il n'est pas listé dans plan.json › annexes. Lu par check_plan_logique.py et render_plan_logique.py.",
  "hub": [[x, z], ...],                    // polygone du centre-ville (§5.3)
  "chemins": [
    {"id": "axe_sud", "rang": 1, "line": [[0,138],[0,30]], "largeur": 12,
     "remplace": "Grand-rue sud"},         // nom exact d'une route (plan.json ou annexe) qu'il remplace ; sinon : ajout
    {"id": "volee_ouest", "rang": 1, "line": [[-9,-24],[-9,-130]], "largeur": 11,
     "escalier": true, "existant": true},  // existant : décrit une géométrie déjà construite (lue aussi par --avant)
    {"id": "allee_tour_mage", "rang": 3, "line": [[104,90],[112,88]], "largeur": 3,
     "fin": "entree:tour_du_mage"}         // extrémité qui ne rejoint aucun chemin : impasse voulue, avec sa raison
  ],
  "places": [                              // surfaces piétonnes ; nœuds du graphe
    {"id": "fontaine", "circle": [0,0,30], "existant": true},
    {"id": "croissant", "ref": "place_du_croissant_marche", "existant": true},
    {"id": "palier_a", "rect": [...], "degagee": true, "existant": true}  // degagee : toute la surface doit être libre
  ],
  "ponts": [{"id": "pont_palais_o", "line": [[-15,-136],[-15,-148]], "largeur": 4}],
  "degages": [{"id": "parvis_tour_mage", "rect": [...]}],   // zones sans obstacle en plus des bandes de chemin
  "eaux": {                                // modifications de plan.json › eau, PAR VARIANTE (décision réservée)
    "variantes": {
      "rigole":      [{"remplace": "Canal sud", "line": [[8,30],[8,138]], "largeur": 1, "nature": "rigole"}],
      "suppression": [{"supprime": "Canal sud"}],
      "actuel":      []
    },
    "defaut": "rigole"                     // celle que rend le rendu principal ; NE VAUT PAS décision
  },
  "traversables": [                        // éléments d'autres annexes qui sont un sol pavé, donc traversables
    {"id": "avenue_du_palais", "pourquoi": "sol de l'avenue"},
    {"id": "terrasse_du_grand_escalier", "pourquoi": "sol de la terrasse"}
  ],
  "batiments": {                           // par id d'élément (plan.json ou annexe)
    "banque_imperiale": {"categorie": "service", "porte": [78.5, 0], "facade": "nord",
                          "regarde": "anneau_fontaine", "deplace": null},
    "forge":            {"categorie": "boutique", "porte": [...], "facade": "est",
                          "regarde": "axe_sud", "deplace": {"rect": [...], "y": 78}},
    "maisons_a_colombages_sud_ouest": {"categorie": "maison", "deplace": {"poly": [...], "y": 74}},
    "fontaine_x":       {"categorie": "decor", "pourquoi": "..."}
  },
  "hors_centre": [{"id": "parcelle_maisons_colonie_a", "vers": "...", "pourquoi": "..."}],
  "ne_pas_toucher": {
    "ids": ["palais_imperial", "plateforme_du_palais", "...tous les éléments de plan-palais.json",
            "...les 6 zone_libre ref 26/27 (quartier_residentiel_*_tes_huttes_terrasse_y78/82/86)"],
    "cles": ["fleuve", "enceinte"]          // géométries hors éléments : tracé du fleuve, remparts, tours
  }
}
```

Règles du format :
- `rang` : 1 = axe porte sud → fontaine → croissant → escalier → palais ; 2 = rues secondaires ; 3 = allées (portes, sentiers, coins jolis).
- **L'escalier** est représenté par **ses deux volées, chemins de rang 1** (`volee_ouest` x -9, `volee_est` x 8, largeur 11, z -24 → -130, `escalier: true`), et par ses paliers A à D, places `degagee: true`. Jamais un chemin en x = 0 : c'est le Canal de l'escalier. Les volées sont à la fois des nœuds du graphe et des zones dégagées.
- `existant: true` marque un chemin ou une place qui décrit une géométrie **déjà construite** (volées, paliers, places de la fontaine et du croissant, terrasse, avenue). Le mode `--avant` les lit ; il ignore tous les autres.
- `categorie` : `boutique`, `service`, `maison`, `parcelle_hutte`, `porte_ville`, `decor`. Seules `boutique` et `service` comptent comme « gameplay » au critère 3. `decor` n'est admis que pour un élément dont le `kind` n'est ni `batiment`, ni `maisons`, ni `parcelle`, ni `zone_libre`, et exige un `pourquoi`.
- `porte` est un point **sur le bord** de l'emprise (à 0,5 bloc près). `facade` est le côté qui le porte (pour un cercle : la direction centre → porte ; pour un polygone : l'arête qui porte la porte, normale sortante). `regarde` nomme le chemin ou la place visés.
- `porte` est une **intention** : en A rien ne la relie à la porte réellement générée (`Site` ne fixe que le côté). B devra la rendre exacte (§6, `doorOnEntrance` étendu à la position, ±1 bloc).
- `porte_decentree` (texte) : obligatoire si la porte n'est pas centrée sur la façade (règle « centred on the façade » de Duncan, contrôle 4).
- `deplace` accepte `rect` ou `poly` (les groupes `maisons` sont des polygones), plus `y`. **Interdit** sur tout ce qui est dans `ne_pas_toucher`.
- `remplace` (routes) et `eaux.*.remplace/supprime` (eau) : correspondance **exacte** sur le nom, après lecture en UTF-8.
- `eaux` : les variantes du Canal sud sont la **question 2 réservée à Duncan**. Le contrôleur les contrôle **toutes** ; aucune n'est choisie en A.

---

## 4. Le contrôleur `check_plan_logique.py` (L2) : la preuve du critère 1

Python 3 et la bibliothèque standard seulement. **Tous les `open()` passent `encoding="utf-8"`**, la sortie console est forcée en UTF-8 (`sys.stdout.reconfigure(encoding="utf-8")`).

Usage : `python mod/tools/cite_imperiale/check_plan_logique.py [--avant] [--variante rigole|suppression|actuel|toutes] [--json out.json]`.
- Sans `--avant`, il contrôle le plan logique : `plan.json`, puis les annexes chargées, puis `plan-circulation.json`, avec déplacements, remplacements, traversables et la variante d'eau appliqués. `--variante` vaut `toutes` par défaut : le code de sortie est 0 seulement si **chaque** variante passe, sauf `actuel`, qui sert de témoin et doit échouer au contrôle 3 sur l'axe sud.
- `--avant` contrôle le plan **actuel** (§4.2).
- Code de sortie 0 si aucune erreur, 1 sinon. Le rapport liste une ligne par défaut, avec contrôle, id et coordonnées, puis une section « À VALIDER PAR DUNCAN » (contrôle 7) et une section « Préexistant » (défauts présents dans `--avant` et toujours là).

### 4.1 Géométrie

- Formes : `rect`, `circle`, `poly`, `arc` (`Shape` arc de `CitePlan` : centre, rayons, angles ; `render_plan.py › arc_poly` sert de modèle, test sur 4 points connus), `line` + largeur (bande).
- **Toutes les intersections se font par rastérisation au bloc**, fidèle au générateur : une case (x, z) appartient à une forme si son centre (x + 0,5, z + 0,5) est dedans (bande : distance au segment ≤ largeur/2). Deux formes se coupent si elles partagent une case. Plus de « seule intersection de segments ».
- Distance d'un point à une forme : distance au plus proche de ses cases.
- Eau : bandes des `eau` avec `line` (largeur du JSON + 1 de rebord de chaque côté), **plus** les eaux en `circle` (Bassin haut) en surface, **plus** la bande du fleuve (`fleuve.points`, `fleuve.largeur`).

### 4.2 Le mode `--avant`

Il doit **reproduire le plan d'aujourd'hui**, sans rien inventer :
- chemins : toutes les `routes` de `plan.json` et des annexes chargées (dont `plan-rues.json`), **plus** les chemins de L1 marqués `existant: true` (volées de l'escalier) ;
- places : les éléments `kind: place` du plan, **plus** les places de L1 marquées `existant: true` (fontaine, croissant, paliers, terrasse, avenue) ;
- eau : `plan.json › eau` tel quel ;
- portes : aucun bâtiment n'a de porte déclarée. Le contrôleur porte en Python le repli de `Site.entrance()` : si `entree` est une direction ou un point, il l'utilise ; sinon il prend le côté de l'emprise dont le milieu est le plus proche d'une route (tolérance d'égalité 0,5, même ordre de départage que le Java). La porte supposée est **le milieu de ce côté** ; le rapport l'écrit « porte déduite ».

Ce qu'il **doit** trouver (sinon l'agent le dit dans L8, sans retoucher les règles pour l'obtenir) :
- les diagonales SO et SE non reliées à la Grand-rue (contrôle 1) ;
- la Grand-rue sud qui longe le Canal sud sans pont (contrôle 3) ;
- l'avenue du palais non reliée à la terrasse de l'escalier, séparées par le Bassin haut et le Canal du palais (contrôles 1 et 3) ;
- les portes déduites sans chemin, dont la tour du mage (contrôle 4) ;
- les obstacles de décor connus du JSON sur les chemins et paliers (contrôle 6).

Comme la Grand-rue et la Rue du Croissant ne se rejoignent que par les places, l'inclusion des places existantes est indispensable : sans elles, le constat « déconnecté » ne prouverait rien.

### 4.3 Les contrôles

| # | Contrôle | Règle exacte | Défaut visé |
|---|---|---|---|
| 1 | **Graphe connexe** | Nœuds : chemins, places, ponts. Deux nœuds sont reliés s'ils partagent au moins une case (§4.1). Union-find : **une seule composante**. La porte sud (`porte_principale…`, catégorie `porte_ville`) et l'avenue du palais en font partie. | Chemins non reliés (04, 08) |
| 2 | **Pas d'impasse involontaire** | Toute extrémité de chemin qui ne touche aucun autre chemin ni aucune place porte un `fin` valide : `entree:<id>` (la porte de cet élément est à ≤ 1 bloc de l'extrémité), `porte_ville:<id>`, ou `coin:<id>` (un élément de décor existant, à ≤ 1 bloc). | Chemins qui ne mènent nulle part (08) |
| 3 | **L'eau se franchit par un pont** | Toute case de chemin, de place `degagee` ou de pont qui est aussi une case d'eau (§4.1) doit appartenir à un `pont` déclaré. Les places non dégagées (fontaine, croissant) peuvent contenir de l'eau, mais un chemin qui les traverse et coupe l'eau doit avoir son pont (ex. Canal du Croissant en (0,-21)). | Allées coupées par le canal (08), escalier → palais (04) |
| 4 | **Chaque entrée touche un chemin** | Pour chaque élément de catégorie boutique, service ou maison **en emprise individuelle** (`rect`/`circle`), et pour chaque parcelle de hutte : `porte` est sur le bord de l'emprise (0,5 près), elle est à ≤ 1 bloc d'une case de chemin ou de place, et elle est centrée sur sa façade à max(1, 25 % de la largeur de façade) près, sauf `porte_decentree`. Les groupes `maisons` (polygones) et les `zone_libre` : voir §5.3, ils sont contrôlés comme groupes (un bord à ≤ 1 bloc d'un chemin de rang 2 ou 3). | Bâtiment sans accès (05, 07) |
| 5 | **La façade regarde le chemin le plus proche** (lettre de la fiche) | Soit C la cible : le chemin (bande) ou la place **le plus proche** de l'emprise, en distance de cases, **en excluant les allées dont le `fin` vise ce bâtiment** (sinon tracer une allée vers l'arrière suffirait). Égalité à 2 blocs près : toutes les cibles à égalité sont admises. Règle : le point porte + 3 × normale sortante de `facade` est dans C, ou à ≤ 1 bloc de C ; et `regarde` = C. Pour une place, c'est donc le **point le plus proche** de la place qui compte, jamais son centre (le centre de l'arc du croissant est (0,-140), côté palais). Pas de limite de portée. | Bâtiments tournés à l'envers |
| 6 | **Zones dégagées** | Les cases des chemins, des ponts, des places `degagee` et des `degages` ne doivent être couvertes par **aucune** emprise d'élément de décor ou de bâtiment. Sont visés `plan-decor`, `plan-jardins`, `plan-vie`, les décors de `plan-boutiques` et de `plan-palais`, et les bâtiments. Exceptions, toutes listées dans le rapport : (a) un id de `traversables` ; (b) **la tolérance d'extrémité** : pour un chemin dont un `fin` vise l'élément E, les cases de ce chemin à ≤ largeur/2 + 1 de cette extrémité ne comptent pas contre E (l'allée entre dans la porte) ; (c) les places non dégagées (croissant, fontaine) ne sont contrôlées que là où une bande de chemin les traverse : les étals du marché sont légitimes dans la place, pas sur l'axe. | Arbres, jardins, kiosques, piliers sur les chemins (01, 02, 03) |
| 7 | **Décisions réservées** | (a) **Erreur** : tout `deplace`, `remplace`, `supprime` ou `traversables` qui vise un id ou une clé de `ne_pas_toucher`. (b) **À valider par Duncan** (liste imprimée, non bloquante) : toute géométrie de L1 (chemin, pont, place, dégagé) dont une case tombe dans une zone réservée : emprises des ids réservés, bande du fleuve, remparts et tours de `enceinte`, quartiers 26/27. Le contrôle ne compare plus `plan.json` à lui-même. | Garde-fou : décision de Duncan |
| 8 | **Centre-ville = gameplay** | (a) **Complétude** : tout élément de `kind` `batiment`, `maisons`, `parcelle` ou `zone_libre` dont une case est dans `hub` doit figurer dans `batiments` avec une catégorie ; un oubli est une erreur. (b) Pourcentage = (boutique + service) / (boutique + service + maison + parcelle_hutte) parmi eux, **≥ 80 %** ; `decor` et `porte_ville` ne comptent pas, et sont listés avec leur `pourquoi`. (c) Aucune `maison` ni `parcelle_hutte` dont l'emprise est à ≤ 3 blocs de l'axe de rang 1 dans le hub. Le rapport imprime la liste et le pourcentage. | Critère 3 |
| 9 | **Recouvrements** | Après déplacements, aucune case partagée entre deux éléments de catégorie boutique, service, maison ou parcelle_hutte, ni entre l'un d'eux et un chemin (tolérance d'extrémité du contrôle 6 incluse). Les `porte_ville` et les décors relèvent du contrôle 6, pas du 9. Un recouvrement déjà présent dans `--avant` est signalé « préexistant » ; il doit être résolu par L1 ou expliqué dans L8. | Déplacements mal faits |
| 10 | **Rotation** (avertissement) | Si `facade` n'est pas sur le même axe (N/S ou E/O) que l'entrée déduite actuelle, le rapport signale « rotation 90° : largeur de façade X → Y, structure à reprendre en B » (`Frame.footprint`). | Façade étroite inattendue en B |

Le contrôle 6 vérifie le **plan**. Les obstacles posés par le **code**, comme les peupliers d'`Allees`, le décor des paliers de `GrandEscalier` ou les haies de `Verdure`, ne se voient pas dans le JSON. Ils relèvent de la règle « générateur » du §6, et B les prouvera par un test JUnit.

### 4.4 Les tests du contrôleur (L3)

Ils fabriquent un mini-plan en mémoire par défaut et vérifient que le contrôle correspondant échoue, puis qu'il passe une fois le défaut corrigé :
- deux chemins disjoints ;
- une impasse sans `fin` ;
- un chemin qui coupe un canal sans pont, puis avec ;
- un chemin qui traverse un bassin circulaire ;
- une porte à 5 blocs d'une rue ; une porte décentrée sans `porte_decentree` ;
- une façade tournée vers un mur ; une façade qui ne vise que sa propre allée arrière (doit échouer) ;
- un bâtiment à l'intérieur d'un arc de place, façade vers la place (doit passer) ;
- un kiosque sur un chemin ; une allée qui entre dans la porte de son bâtiment (doit passer) ;
- un `deplace` sur le palais ; un chemin sur le fleuve (doit apparaître dans « À valider ») ;
- un centre à 50 % de maisons ; un bâtiment du hub absent de `batiments` ;
- une variante d'eau qui supprime un canal.

Le fichier de test ajoute lui-même son dossier à `sys.path`. Commande, depuis la racine du worktree :
`python -m unittest discover -s mod/tools/cite_imperiale -p "test_*.py"`

### 4.5 Preuve attendue du critère 1, à coller dans L8

1. La sortie de `--avant` : elle trouve les défauts listés au §4.2.
2. La sortie sans option (`--variante toutes`) : 0 erreur pour `rigole` et pour `suppression`, la liste « À valider par Duncan », la liste « Préexistant » avec sa résolution.
3. La sortie des tests unitaires : tous verts.

Si une variante ne peut pas passer sans assouplir une règle, l'agent ne l'assouplit pas : il le note dans L8 et dans les questions.

---

## 5. Le contenu à produire

### 5.1 Le plan de circulation, proposition de départ

C'est le point de départ pour l'agent qui remplit L1. Il l'affine jusqu'à ce que le contrôleur passe. Tout reste soumis à Duncan.

**Axe de rang 1 : porte sud → fontaine → croissant → escalier → palais.**
1. **Porte sud (z 138) → place de la fontaine (z 30)** : `axe_sud` remplace la Grand-rue sud, 12 blocs de chaussée **libre** (x -6…6).
   - Canal sud : deux variantes dans `eaux`, contrôlées toutes les deux. **Rigole** d'un bloc en x = 8, hors de la chaussée, avec un pont-dalle déclaré à chaque croisement (diagonales en z 48, traverse). **Suppression** : l'eau reste dans la fontaine et l'escalier. Le choix est la question 2.
   - Aucun arbre sur la chaussée : les peupliers d'`Allees` passent en retrait, derrière la bordure (règle générateur, B).
2. **Fontaine → croissant → pied de l'escalier** : chemin de rang 1 `axe_croissant` de l'anneau de la fontaine (z ≈ -30) au palier D (z -25), largeur 12, avec un **pont déclaré sur le Canal du Croissant** en (0,-21). Il se divise au palier D vers les deux volées.
3. **Palier D** : place `degagee`. Ses piliers-portail passent sur les parapets.
4. **Escalier** : `volee_ouest` (x -9, plan x -14…-4) et `volee_est` (x 8, plan x 3…13), rang 1, largeur 11, z -24 → -130, plus les paliers A à D en places `degagee` :
   - A z -108…-95, B -82…-69, C -56…-43, D -34…-25 (repère local z0 = -130, x0 = -15).
   - Le décor des paliers va **sur les parapets (x local 0 et 29) ou sur la bande centrale (x local 12…17, rebords et bassins)**, jamais en x local 1…11 ni 18…28. Cela vise les massifs (A), pavillons (B), orangers (C), piliers (D, aujourd'hui x 2-3 et 27-28) **et les lampadaires de `lamps()` (x 2 et 27 sur chaque palier)**. Ce qui ne tient pas sur un parapet d'un bloc disparaît ou va sur la bande centrale. Règle du générateur, prouvée en B par `pathsClear`.
5. **Haut de l'escalier → Avenue du palais** : deux bras de rang 1, ouest et est, partent du haut de chaque volée sur la terrasse, contournent le Bassin haut (rayon 12) par x ≈ ±15, franchissent le Canal du palais sur **deux ponts déclarés**, puis rejoignent l'avenue (x -10…10, z -153).
   - `traversables` : `avenue_du_palais`, `terrasse_du_grand_escalier` (sols pavés de `plan-palais.json`, non modifiés).
   - Les piliers à urnes de la terrasse dans la bande des bras : ils sortent de la bande en B.
   - C'est la capture 04. Ni le palais ni la plateforme ne bougent, mais ces bras, ponts et traversables sont **sur la zone palais** : le contrôle 7 les liste « À valider par Duncan » (question 7).

**Rang 2.**
- **Rue du Croissant** et ses prolongements vers les portes ouest et est : inchangés, mais contrôlés.
- **Diagonales SO et SE** : `remplace` avec un départ prolongé jusqu'au bord de l'axe sud (x ±6, z 48), et un carrefour pavé, la « croix des échoppes » (place `degagee`).
- **Traverse** vers z ≈ 95 : elle relie, de part et d'autre de l'axe, les écuries, le stand de tir et l'atelier d'armes. À créer si les déplacements du §5.3 la rendent utile.
- **`anneau_fontaine`** : un anneau autour de la fontaine, jusqu'au droit des façades de la banque, de l'HdV, du casino et de la taverne, qui ouvrent dessus.

**Rang 3.**
- Une **allée de porte par bâtiment** qui n'ouvre pas directement sur une rue, terminée par `fin: entree:<id>`, avec un `degages` de parvis devant la porte. C'est le cas de la tour du mage (05) et de la banque côté étals (07).
- Les sentiers existants (`plan-rues.json`) vers les coins jolis, avec `fin: coin:<id>` (ex. Sentier du puits → `coin:puits_de_la_grand_rue`, couvert par la tolérance d'extrémité).

### 5.2 Les anomalies 01 à 08 (critère 2)

Les captures sont d'abord copiées dans `mod/docs/img/retours-duncan/` (L11), puis citées dans L8 à côté de la ligne correspondante. Le tableau est à recopier et compléter dans L8 : capture, ce qu'on voit, cause dans le code ou les données, règle qui l'empêche, preuve.

| Capture | Cause trouvée | Règle du plan (prouvée en A par le contrôleur) | Règle du générateur (à faire en B, prouvée par JUnit) |
|---|---|---|---|
| 01 arbres sur les chemins près du canal | `Allees` plante sur le pavé au-delà du quai ; `Verdure` boise les bandes libres au bord de l'axe | Contrôle 6 : aucune emprise de décor dans une bande de chemin | **Masque de dégagement** commun (§6) : `Allees`, `Verdure`, `Lampadaires`, `ZonesLibres`, `Trees` n'y posent rien |
| 02 obstacles sur l'escalier | `GrandEscalier` : pavillons (B), orangers (C), piliers (D, x 2-3/27-28), lampadaires (x 2/27) sur les marches | Contrôle 6 avec les volées et les paliers `degagee` | Décor des paliers limité aux parapets (x 0/29) et à la bande centrale (12…17) |
| 03 jardinières sur l'escalier | `GrandEscalier.landingA` : massifs au milieu du palier | idem | idem |
| 04 fontaine du palais, chemins à relier | Le Bassin haut est entre le haut de l'escalier et l'avenue ; pas de pont sur le Canal du palais | Contrôles 1 et 3 | `Rues`/`Canaux` posent les ponts déclarés |
| 05 tour du mage sans accès | `entree` null, donc côté « le plus proche d'une route » ; aucun parvis ; `Verdure` met une haie au contact | Contrôle 4 : porte reliée à un chemin ; allée de porte de rang 3 | Allée de porte pavée, tracée **avant** le décor ; `Verdure` ne met pas de haie dans un parvis |
| 06 défaut de toit | §1.3 et §5.4 | — | §5.4 |
| 07 entrée sans chemin | Banque (ou HdV, à confirmer sur la capture) : porte vers les étals, avec du pré entre la porte et la rue | Contrôles 4 et 5 | idem 05 |
| 08 allées coupées par le canal | Diagonales arrêtées à x ±22 ; quais du Canal sud sans croisement ; `Verdure` comble le vide | Contrôles 1, 2 et 3 | Pont à chaque croisement déclaré (et non plus seulement tous les 24 blocs) |

La localisation exacte de chaque capture se confirme avec les coordonnées du plan et, au besoin, avec les vues `build/cite-shots/ville.png` du test `CiteStructuresTest` (§5.4). Toute localisation non confirmée est écrite « probable ».

### 5.3 Le centre-ville sert le gameplay (critère 3)

`hub` est un polygone qui contient, au minimum :
- la place de la fontaine et l'anneau ;
- les emprises entières de la banque (`[65,0,92,25]`), de l'HdV (`[28,12,61,42]`), du casino (`[-63,12,-28,42]`) et de la taverne (`[-92,0,-65,25]`) ;
- le croissant ;
- une bande de 40 blocs de part et d'autre de l'axe sud, de z 30 à z 138, élargie pour contenir le stand de tir (centre (48.5, 76)).

Un test de L3 vérifie que ces centres sont dans le `hub` de L1.

Proposition à affiner, toujours soumise à Duncan :

**Sortent du centre** (liste `hors_centre`) :
- parcelle colonie A (-45…-20, 62…87) et parcelle colonie B (20…45, 120…131) ;
- maisons à colombages SO (au bord de l'axe, collées à la porte sud : ce déplacement résout aussi le recouvrement préexistant avec la porte) et SE ;
- cour au linge ;
- verger (décor qui borde l'axe).

Ils partent vers les poches résidentielles déjà prévues : maisons ouest (-140…-71, 76…106), bords des diagonales, terrasses basses. **Jamais dans les quartiers 26/27**, sauf accord de Duncan, car ce sont ses parcelles.

**Entrent dans le centre**, en façade sur l'axe ou sur la croix des échoppes, pour que le joueur passe devant en montant :
- la forge, l'apothicaire, le bazar et la bijouterie, aujourd'hui à 80-120 blocs de l'axe ;
- les écuries et le stand de tir restent près de la porte, mais leur façade se tourne vers l'axe ;
- l'atelier d'armes et la tour du mage restent sur la diagonale SE : le contrôleur exige qu'ils la regardent.

Contraintes :
- Un bâtiment déplacé garde sa taille. Une rotation se fait par `facade`, mais **elle change la largeur de façade** (`Frame.footprint`) : le contrôle 10 la signale, et B la compte comme une structure à reprendre.
- Pas de chevauchement (contrôle 9).
- Pas de pente impossible : vérifier que le `y` de la nouvelle emprise est compatible avec `CiteTerrain` (paliers de 72 à 80 dans le sud), sinon le noter pour B.

**Limite de la preuve pour les maisons.** Les groupes `maisons` et les paires de maisons des `ZonesLibres` n'ont aucune porte individuelle dans le JSON : leurs maisons sont posées par le code. En A, la preuve se limite aux groupes (contrôles 4 groupe, 8, 9). La porte de chaque maison se prouve en B par `doorsReachPath`. L8 le dit explicitement.

### 5.4 Les toits (critère 5)

**Diagnostic.** Il passe par la tâche lourde `CiteStructuresTest`, qui écrit des vues de côté et isométriques de chaque structure et de ses échantillons dans `mod/build/cite-shots/<structure>/`.
- **Attention aux vues périmées** : `mod/build/cite-shots/` existe déjà, daté du 2026-12-03 00:56, donc d'avant la fusion Blockbench et d'avant ce chantier. Avant de copier une vue, comparer sa date à l'heure de lancement de la tâche lourde. Si la tâche a échoué ou n'a pas pu tourner (code 75 deux fois), les vues anciennes peuvent servir, mais le diagnostic est écrit « sur vues du 2026-12-03 00:56, non reconfirmé ».
- Localiser d'abord la capture 06 (structure et côté), et l'écrire.
- Regarder ensuite : taverne, banque, HdV (Toiture, H1/H2), `maison_colombages` (échantillons `haute`, `balcon`, `profonde`), `rangee`, `zone_libre_verte` (H3), et **au moins 4 structures en `Brush.roof`** : église, `sud_rangee`, `sud_ruelle`, un péage (H4).
- Pour chaque défaut, noter la structure, la vue, la cause confirmée (H1 à H4 ou autre) et la ligne de code, dans `docs/oneshot/cite-toits-diagnostic.md` (L10b).
- Copier 3 à 6 vues probantes dans `mod/docs/img/cite-toits/`.

**Correction décrite pour B**, sans l'écrire en A :
- `Toiture.Aile` reçoit un débord **par côté**. Il vaut 0 sur un côté qui arrive au plan d'un pignon d'une autre aile ou dans un angle rentrant, **en complément** de `insideWalls`, qui couvre déjà l'intérieur des murs (corrige H1).
- Le remplissage des pignons se fait **après** la fusion des ailes, sur la carte de hauteur finale : toute colonne de mur de pignon monte jusqu'à la surface du toit au-dessus d'elle (corrige H2).
- Le faîtage d'une aile plus basse s'arrête au plan du mur de l'aile plus haute.
- `MaisonColombages` : le pignon couvre la boîte encorbellement compris (corrige H3 si confirmé).
- Structures en `Brush.roof` : même règle de pignon sur hauteur finale, à factoriser si H4 est confirmé.

**Preuve en B** : un nouveau contrôle `CiteChecks.roofsClosed`, appelé partout où `roofsClimb` l'est déjà. Il vérifie deux choses :
- aucune tuile hors de l'union « boîtes de murs + débord autorisé » ;
- aucune colonne de pignon dont le crépi s'arrête sous la surface du toit voisin, ou dépasse au-dessus.

### 5.5 Les concepts (critère 4) : liste et première intention

Il y a une page par boutique ou service, soit **16 pages**. L'hôtel de ville (7) est exclu : c'est une hutte posée par Duncan.

Chaque page suit le même gabarit de **10 rubriques** :
1. Le rôle, repris de `cite-imperiale-batiments.md`, **sans lore inventé**.
2. « Ce qui le fait reconnaître de loin », en une phrase.
3. La silhouette.
4. Les couleurs et matériaux. Jamais de tuile rouge : les palettes sont nommées depuis `Palettes`/`KitCatalog` quand elles existent, et « à modéliser » sinon.
5. L'enseigne, avec sa taille en blocs. Elle est grande : c'est souvent l'élément principal de la façade.
6. L'entrée.
7. L'effet éventuel.
8. Le croquis (L7).
9. « Ce qui existe déjà » : la devanture `devanture_<métier>`, le vendeur, le catalogue.
10. « Ce qu'il faut en B » : blocs à modéliser, structure à refaire.

Les ids sont les slugs réels des éléments (`etals_du_marche`, pas « marche »).

| id | Bâtiment | Intention caricaturale (à développer) |
|---|---|---|
| banque_imperiale | Banque | Temple romain caricatural : podium à marches sur toute la largeur, 6 colonnes blanches, fronton avec une pièce d'or géante, toit de pierre claire peu pentu ; marbre blanc et or ; porte de bronze centrale ; particules de repère (la mémoire `landmark-particles` prévoit une couleur propre à la banque, **non encore choisie** : question à Duncan, pas de couleur proposée comme acquise) |
| hotel_des_ventes | Hôtel des Ventes | Grande halle ouverte : charpente apparente sur piliers, marteau de commissaire-priseur géant en enseigne, horloge ; bleu nuit et laiton ; grande arche ouverte sur la place |
| casino | Casino (Kirri's) | Façade « moderne » caricaturale : lettres géantes cerclées d'ampoules qui clignotent, dés géants, auvent lumineux ; noir, violet et or ; dais lumineux à l'entrée |
| taverne_auberge | Taverne | Tonneau géant couché qui forme le porche, chope géante en enseigne ; bois sombre, toit de bardeaux bruns, lanternes ; fumée |
| forge | Forge | Bâtiment bas et massif, très grande cheminée de briques sombres qui fume et crache des étincelles, enclume et marteau géants au-dessus d'une baie ouverte où l'on voit le feu ; pierre noire, fer et braise |
| ecuries | Écuries | Longue grange, tête de cheval géante en enseigne, fer à cheval doré sur la grande porte, enclos visible côté rue ; bois clair et foin |
| atelier_d_armes | Atelier d'armes | Épées croisées géantes sur un bouclier en fronton, mannequins armés en vitrine ; acier, cuir, ardoise gris-acier |
| tour_du_mage | Tour du mage | Tour violette légèrement torse, chapeau pointu étoilé, cristaux en lévitation ; porte en ogive avec une rune lumineuse et une allée directe (corrige 05) |
| enchanteur | Enchanteur | Livre géant ouvert en façade, pages lumineuses ; bleu nuit et or ; particules de glyphes |
| apothicaire | Apothicaire | Énorme fiole ou chaudron bouillonnant sur le toit, verre coloré vert, herbes suspendues ; bulles |
| bazar | Bazar | Tentes rayées multicolores qui débordent sur la rue, ballots, sac à dos géant en enseigne ; ocre et turquoise |
| bijouterie | Bijouterie | Gemme géante taillée sur le toit, façade étroite de verre et d'or ; scintillement |
| stand_de_tir_a_l_arc | Stand de tir | **Pas** la cible géante transpercée de la référence 10 : un portique en arc bandé géant, flèche encochée, au-dessus de l'entrée, avec bottes de paille et fanions ; vert forêt et bois |
| etals_du_marche | Marché impérial | Arche d'entrée de marché aux deux pointes du croissant, auvents rayés existants, caisses empilées |
| eglise_et_clocher_portails | Église, salle des portails | Garder la silhouette actuelle (jugée réussie) ; rendre visibles les portails : rosace lumineuse, particules de portail sur le parvis |
| tableau_des_groupes | Tableau des groupes | Grand panneau d'affichage couvert d'affiches et de blasons, avec une cloche d'appel |

L'agent vérifie chaque id contre les slugs réels du plan avant d'écrire (`check_concepts.py` échoue sinon).

Règles de rédaction :
- Les références 09 à 11 de Duncan sont citées comme **inspiration**. Aucune page ne reprend une façade-visage, une cible traversée ou une maison-coffre.
- La rangée de boutiques SO et les ruelles (`sud_rangee`, `sud_ruelle`) n'ont pas de vendeur identifié. Le dire dans les questions plutôt que leur inventer un métier.
- Aucune couleur de particules, aucun nom de lieu, aucune mécanique qui ne soit pas dans la mémoire ou les docs.

**Croquis (L6/L7).** `concepts.json` décrit chaque concept en une douzaine de primitives au plus : boîte, cylindre, cône, prisme de toit, plaque d'enseigne, chacune avec sa couleur. `croquis_iso.py` les rend en isométrie, éclairés par face, avec la porte marquée et l'enseigne en couleur saturée.
- C'est un **croquis de volume et de couleur**, pas un modèle : il ne remplace pas Blockbench, hors périmètre.
- Échelle commune pour tous, avec un personnage de 2 blocs dessiné à côté, pour lire la taille de l'enseigne.

### 5.6 La liste chiffrée de B (critère 6)

À écrire dans L8, en tableau : poste, éléments comptés, fichiers ou classes, durée agent estimée.

Ordre de grandeur issu de l'exploration, à recompter après L1 :
- **Plan appliqué dans le générateur** (annexe chargée, `entree` depuis `facade` et `porte`, chemins de rang 3, ponts, variante d'eau retenue, masque de dégagement, allées de porte avant le décor, `Allees`/`Verdure`/`GrandEscalier` corrigés) : ≈ 2 h 30.
- **Déplacements et rotations** : ≈ 8 à 10 éléments, ≈ 1 h, plus les structures à reprendre pour cause de rotation (contrôle 10).
- **Reconstruction des 16 boutiques et services** selon leur concept : ≈ 20 à 30 min chacun, soit ≈ 6 à 8 h.
- **Toits** (Toiture, Brush, MaisonColombages, `roofsClosed`) : ≈ 1 h 30.
- **15 blocs sans modèle en jeu** (cause à trouver) : ≈ 1 h.
- **Blockbench** :
  - les 15 palettes encore en vanilla listées dans `passation-cite-imperiale.md §7` (recompter dans le fichier) ;
  - une à trois pièces d'enseigne géante par concept, soit environ 30 à 40 blocs ;
  - total ≈ 4 à 5 h.
- **Services** (stock initial de l'HdV, 5 textures de chevaux, catalogues du sud et `SudShopsTest`) : ≈ 1 h 30.
- **Monde `Cite_test` propre et `publishSave`** : ≈ 45 min.
- **Captures au regard du joueur et 2 tours de vérification** : ≈ 3 h.
- **Build, JUnit, GameTests, `checkEnv`** : ≈ 1 h.
- **Total ≈ 22 à 26 h d'agent, contre 10 h proposées dans la fiche.** L8 le dit, et propose de couper B en deux :
  - **B1** : plan, chemins, toits, modèles manquants, monde propre ;
  - **B2** : boutiques refaites et Blockbench.

---

## 6. Points d'extension pour B (décrits, non codés en A)

- **`CitePlan`** : lire `plan-circulation.json` (`chemins` avec `rang` et `remplace`, `places`, `ponts`, `degages`, `eaux` de la variante retenue, `traversables`, `batiments.*.facade/porte/deplace`). Exposer un **masque de dégagement**, une grille booléenne en coordonnées plan, construite une fois.
- **`Site.entrance()`** : `facade` prime sur `entree`, et le calcul « route la plus proche » ne sert plus que de repli, avec un avertissement. **La structure pose sa porte à la position `porte`** (projetée sur la façade), et `doorOnEntrance` vérifie la position à ±1 bloc, pas seulement le côté.
- **Couche `rues`** : paver les chemins de rang 3 et les allées de porte, puis poser les ponts déclarés **en plus** de `BRIDGE_EVERY`.
- **Couche `decor`** : `Allees`, `Verdure`, `Lampadaires`, `ZonesLibres`, `Trees` (dans `CiteGenerator.clearOfTrees`), `Jardins` et le décor des paliers de `GrandEscalier` (dont `lamps()`) interrogent le masque. Rien de non traversable ne s'y pose.
- **Nouveaux contrôles JUnit dans `CiteChecks`** :
  - `pathsClear` : sur la ville entière en mémoire, aucune case de masque n'a de bloc à collision à hauteur de marche, sauf une marche d'escalier ou une dalle ;
  - `doorsReachPath` : une marche à pied, avec la logique de `walkOut`, de chaque porte (maisons des groupes comprises) jusqu'à une case de chemin ;
  - `roofsClosed` (§5.4).
- **Enseignes géantes** : un modèle de bloc Minecraft tient dans 3 × 3 × 3 blocs au plus. Une enseigne de 5 × 4 blocs demande donc :
  - soit un **assemblage de blocs-tuiles**, des blocs `devanture_<métier>_<partie>` posés en grille par une `Devanture.grande(...)` ;
  - soit un rendu de block entity.
  - Ce choix d'architecture durable est **à faire valider par Duncan** avant B (questions).

---

## 7. Comment chaque critère de « fini » sera prouvé

| Critère de la fiche | Preuve | Où elle est montrée |
|---|---|---|
| 1. Plan de circulation + rendu vu du ciel | (a) `check_plan_logique.py` sort 0 pour les variantes `rigole` et `suppression`, avec les contrôles 1, 2, 4 et 5 ; (b) les tests du contrôleur sont verts ; (c) `--avant` trouve les défauts du §4.2 ; (d) `cite-plan-logique.png` et `-centre.png` montrent la hiérarchie (rang 1 épais et doré, rang 2 moyen, rang 3 fin), une flèche de façade et un point de porte par bâtiment, les zones dégagées hachurées, la variante `rigole` en trait plein et la `suppression` en encart | L8 : sorties collées, images incluses |
| 2. Anomalies 01-08 expliquées | Tableau du §5.2 complété : cause dans le code (fichier et méthode), règle du plan avec son contrôle, règle du générateur à faire en B avec son test. Captures copiées (L11) et affichées à côté ; `cite-plan-logique-avant.png` marque d'une croix rouge chaque défaut trouvé par `--avant` | L8 |
| 3. Centre = gameplay | Contrôle 8 : complétude, pourcentage ≥ 80 % imprimé, liste `hors_centre` avec destination et raison ; limite de la preuve pour les maisons dite (§5.3) | L8 |
| 4. Fiche concept par boutique et service | 16 pages au gabarit complet ; 16 croquis présents. `check_concepts.py` vérifie que chaque id de `batiments` de catégorie boutique ou service a sa page et son image, que les **10 rubriques** sont présentes et qu'aucune page ne propose de tuile rouge | L9, `img/concepts/` |
| 5. Toits diagnostiqués | Capture 06 localisée ; vues fautives (L10) datées, avec la cause confirmée (H1 à H4) et la ligne de code ; correction décrite ; contrôle `roofsClosed` spécifié | L8, section « Toits » |
| 6. Liste chiffrée de B | Tableau poste par poste, comptes issus de L1 et de L9, total et proposition B1/B2 | L8, dernière section |

**Vérification finale de A** :
- en léger : contrôleur (`--variante toutes` et `--avant`), tests du contrôleur, `check_concepts.py`, `git status` propre ;
- en lourd, via `heavy.sh` : `./gradlew checkEnv --console=plain` (critère toujours valable du profil, aucun `PROBLÈME`) et `./gradlew build --console=plain -q`, puisque L1 entre dans les ressources du jar.

Le rapport dit que rien n'a été testé en jeu par un humain.

---

## 8. Découpage en vagues pour l'implémentation de A

| Vague | Tâche | Lourd ? | Dépend de |
|---|---|---|---|
| 1a | L2 + L3 : contrôleur et ses tests sur mini-plans | Non | — |
| 1b | L6, L6b, L7, L9 : concepts, croquis, script de présence | Rendu de 16 PNG : par `heavy.sh` par prudence | — |
| 1c | Diagnostic des toits : `./gradlew test --tests "fr.kodistan.interregne.cite.build.CiteStructuresTest"` via `heavy.sh`, en arrière-plan, puis lecture des vues datées, L10 et L10b | **Oui** | — |
| 2 | L1 : remplir et itérer jusqu'à ce que le contrôleur passe | Non | 1a |
| 2b | L4 et L5 : rendus | Non | 2 |
| 3 | L11 + L8 : copie des captures, assemblage, tableau des anomalies, centre, toits, liste chiffrée | Non | 1b, 1c, 2, 2b |
| Vérif. | 2 tours : relire contre la fiche, relancer le contrôleur et ses tests, `check_concepts.py`, `checkEnv` et build | Lourd pour `checkEnv`/build | 3 |

Commits : un par vague, en français, avec seulement les fichiers de la vague.

---

## 9. Risques

| Risque | Parade |
|---|---|
| Modifier `plan.json` en A changerait la génération et ferait échouer des tests JUnit | Annexe séparée, non listée ; `plan.json` et les autres annexes ne sont pas touchés en A |
| Le contrôleur est réglé pour « passer » (seuils complaisants) | Tests sur défauts fabriqués, `--avant` qui **doit** échouer sur les défauts connus, variante `actuel` témoin ; seuils écrits ici, à ne pas assouplir sans le dire |
| L'agent tranche lui-même le Canal sud | Les deux variantes sont dans L1 et contrôlées toutes les deux ; aucune n'est retenue en A |
| La géométrie de l'arc du croissant est mal portée en Python, d'où de faux défauts | Reprendre `CitePlan.Shape` (arc) ligne à ligne, et la tester sur 4 points connus |
| Un déplacement envoie un bâtiment sur un palier de terrain incompatible | Comparer le `y` à `plan.json › terrain` ; sinon le noter pour B, sans le masquer |
| Un déplacement touche une décision réservée | Contrôle 7 : erreur sur tout `deplace`/`remplace`/`supprime`/`traversables` réservé, liste « À valider » pour toute géométrie dans une zone réservée |
| La porte déclarée ne correspond pas à la porte générée | Dit en §3 ; B rend la position exacte et l'étend à `doorOnEntrance` |
| Une rotation rend une façade étroite | Contrôle 10, compté dans la liste de B |
| La capture est mal localisée | Écrire « probable » et donner les coordonnées supposées ; vérifier sur `ville.png` |
| Vues de toits périmées présentées comme confirmées | Comparer les dates à l'heure de la tâche lourde ; sinon « non reconfirmé » |
| Les enseignes géantes dépassent la limite de taille d'un modèle de bloc (3 blocs) | Signalé comme décision d'architecture pour B (questions) |
| Lore ou spécification inventés dans les concepts | Rôles repris mot pour mot de `cite-imperiale-batiments.md` ; pas de nom de lieu, de couleur de repère ou de mécanique nouveaux |
| Le diagnostic des toits demande une tâche lourde, avec risque de verrou occupé | Lancer tôt (vague 1c), en arrière-plan ; au code 75, avancer sur autre chose et réessayer une fois ; sans résultat, diagnostic « sur code » marqué non confirmé |
| L'estimation de B dépasse l'échéance de 10 h | Le dire, et proposer B1/B2 |
| Accents mal lus sous Windows | `encoding="utf-8"` partout, sortie console UTF-8 |

---

## 10. Questions pour Duncan (décisions réservées ou ambiguës)

1. Validation du plan de circulation et de chaque concept : c'est le point d'arrêt du chantier A.
2. **Canal sud** : rigole latérale ou suppression ? Les deux variantes sont dans le plan et passent le contrôleur ; garder le canal au milieu de l'axe (variante `actuel`) empêche d'en faire une rue lisible.
3. Les **parcelles colonie A et B** (ref 30, ses huttes) quittent l'axe sud : vers où ? Dans les poches résidentielles du sud, ou dans les quartiers 26/27 (qui sont à lui) ?
4. La **rangée de boutiques SO** et les **ruelles** n'ont pas de vendeur : leur donner des métiers existants, ou les traiter comme des maisons, donc hors du centre ?
5. **Enseignes géantes** : assemblage de blocs-tuiles (simple, reste dans le kit) ou rendu de block entity (plus libre, plus de code) ?
6. B estimé à environ 22-26 h au lieu de 10 h : accepter, ou couper en B1/B2 ?
7. **Zone palais** : les deux bras qui contournent le Bassin haut, leurs ponts sur le Canal du palais, l'avenue et la terrasse déclarées traversables, et le retrait des piliers à urnes de la bande touchent la zone réservée **sans déplacer** le palais ni la plateforme. Le contrôle 7 les liste : faut-il son accord explicite sur chacun ?
8. **Lecture du critère « la façade regarde le chemin le plus proche »** : le contrôleur applique la lettre de la fiche (le plus proche, en excluant l'allée propre du bâtiment). Une autre lecture, plus proche de sa règle « ceux qui bordent la rue sud la regardent », ferait primer le chemin de rang le plus faible à portée. Laquelle veut-il ?
9. **Couleur des particules de la banque** (mémoire `landmark-particles` : une couleur propre, non choisie).

---

## 11. Suite donnée aux critiques (révision 1)

| Critique | Suite |
|---|---|
| Canal sud inexprimable dans L1, contrôle 3 impossible à passer sans trancher la question 2 (bloquant, deux fois) | **Retenue.** Clé `eaux` avec variantes ; le contrôleur contrôle toutes les variantes ; `actuel` sert de témoin (§3, §4) |
| `traversable` sans emplacement ; avenue, terrasse, étals | **Retenue.** Liste `traversables` dans L1, aucune autre annexe modifiée ; les étals restent légitimes dans la place non dégagée, le contrôle 6 ne vise que les bandes qui la traversent (§4.3) |
| Décor des paliers « sur les joues x 1 et 28 », qui sont des marches ; lampadaires et piliers omis (deux fois) | **Retenue, c'était une erreur.** Parapets x 0/29 et bande centrale 12…17 ; `lamps()` et piliers cités (§1.2, §5.1) |
| Aucun chemin de rang 1 dans l'escalier ; canal en x = 0 (deux fois) | **Retenue.** Deux volées en chemins de rang 1, paliers en places dégagées, règle écrite (§3, §5.1) |
| Contrôle 5 : rang ≠ « le plus proche », portée 12, allée arrière, centre de l'arc (deux fois) | **Retenue.** Lettre de la fiche, allée propre exclue, point le plus proche de la place, plus de portée ; l'écart d'interprétation part en question 8. Centrage de la porte ajouté au contrôle 4 |
| `--avant` mal défini (places, escalier, bassin circulaire, porte déduite) (deux fois) | **Retenue.** §4.2 : places et volées `existant`, eaux en cercle, repli de `Site.entrance()` porté en Python, porte = milieu du côté |
| Contrôle 7 tautologique ; fleuve et enceinte hors éléments ; ids 26/27 | **Retenue.** Erreur sur toute modification réservée, liste « À valider » par intersection, `ne_pas_toucher` en `ids` + `cles` |
| Hub qui exclut banque, HdV, casino, taverne, stand de tir ; dénominateur contournable | **Retenue.** Hub défini par les emprises à contenir, test associé ; complétude obligatoire ; `decor` et `porte_ville` hors dénominateur, justifiés |
| Porte déclarative non liée à la porte générée ; rotation qui inverse largeur et profondeur | **Retenue.** Dit en §1.1 et §3 ; B pose la porte à la position déclarée ; contrôle 10 d'avertissement. La phrase « le cadre sait tourner une structure » est corrigée |
| `checkEnv` exclu à tort (deux fois) | **Retenue.** `checkEnv` et build en vérification finale, via `heavy.sh`. L'argument « ne touche pas l'environnement » est retiré : L1 part dans le jar |
| Contrôle 9 et recouvrement préexistant maisons SO / porte sud | **Retenue.** Catégories visées précisées, `porte_ville` exclue, défauts préexistants signalés à part |
| Formes non rectangulaires | **Retenue.** Rastérisation au bloc pour toutes les formes, façade définie pour cercle et polygone (§4.1, §3) |
| Extrémités d'allée en `entree`/`coin` toujours signalées par 6 et 9 | **Retenue.** Tolérance d'extrémité (§4.3, contrôle 6 b) |
| Eau : Canal du Croissant sur l'axe, Bassin haut circulaire | **Retenue.** Contrôle 3 étendu aux places dégagées et aux eaux en cercle ; pont déclaré en (0,-21) |
| Maisons en groupe non prouvables ; `deplace` limité aux rect | **Retenue.** Preuve limitée aux groupes en A, dite ; porte individuelle en B (`doorsReachPath`) ; `deplace` accepte `poly` |
| Id « marche » ≠ `etals_du_marche` (deux fois) | **Retenue.** Corrigé |
| Toits : `insideWalls` ignoré ; `Brush.roof` sans hypothèse ; capture 06 non localisée ; vues périmées | **Retenue.** H1 précisée, H4 ajoutée avec 4 échantillons, localisation de 06 demandée, contrôle des dates |
| Python : import du test, encodage | **Retenue.** `unittest discover`, `sys.path` ajouté par le test, UTF-8 partout |
| Particules dorées inventées ; « 7 rubriques » contre 10 ; banque qui « regarde la fontaine » ; « 17 palettes » | **Retenue.** Couleur en question 9, 10 rubriques, banque → `anneau_fontaine`, 15 palettes à recompter |
| Captures hors du dépôt, liens morts dans L8 | **Retenue.** L11 copie les captures 01 à 08 dans `mod/docs/img/retours-duncan/` |
| Critiques écartées | **Aucune n'est fausse sur le fond.** Une nuance : « A touche l'environnement » est exagéré, L1 est inerte tant qu'il n'est pas listé ; on lance quand même `checkEnv`, puisque le profil l'exige sans exception |
