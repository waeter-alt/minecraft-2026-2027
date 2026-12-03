# Conception — chantier A « cite-plan-logique »

Document de conception du chantier A de la fiche `.claude/oneshot/cite-finition/fiche.md` (citadelle impériale, refonte de la lisibilité). Il dit **quoi produire, où, comment, et comment chaque critère de « fini » sera prouvé**. Les agents d'implémentation du chantier A le suivent tel quel.

Rappel du périmètre :
- **A ne construit rien.** Pas de régénération du monde, pas de modification du générateur Java, pas de Blockbench.
- A produit des données inertes, des scripts Python de contrôle et de rendu, des images et deux documents.
- A s'arrête pour validation par Duncan.

Worktree `side-projects/mc-cite-imperiale`, branche `feature/cite-imperiale`. Coordonnées : celles de `plan.json` (origine = centre de la fontaine, x vers l'est, z vers le sud).

---

## 1. Ce que l'exploration a établi

### 1.1 Le générateur aujourd'hui (lecture seule)

- **Données** : `mod/src/main/resources/interregne/cite_imperiale/plan.json` plus ses annexes `plan-*.json`. Seules les annexes listées dans `plan.json › annexes` sont chargées par `CitePlan.load()`, et une annexe absente est ignorée.
- **Liaison plan → structure** : `build/CiteRegistry.java`. On passe par le champ `structure`, par l'id d'élément, par le `kind`, ou par une passe sur tout le plan (`pass`).
- **Orientation des bâtiments** : `build/Site.entrance()`. Elle lit `entree`, qui vaut une direction ou un point. Si `entree` vaut null, la façade se tourne vers le côté du rectangle le plus proche d'une route.
  - **Presque toutes les boutiques du centre ont `entree: null`** : banque, HdV, taverne, casino, enchanteur, apothicaire, tour du mage, atelier d'armes, bazar, bijouterie, forge, écuries, stand de tir.
  - Leur orientation est donc un effet de bord de la géométrie des routes, jamais une intention.
- **Couches** : `terrain`, `remparts`, `rues`, `batiments`, `decor`, `pnj`.
  - Le décor est posé **après** les rues.
  - Il ne connaît que des distances aux lignes de route. Il ignore les escaliers, les paliers, les portes et les parvis.
- **Contrôles existants** (`src/test/.../cite/build/CiteChecks.java`) : `insidePlot`, `roofsClimb`, `nothingFloats`, `doorOnEntrance`.
  - Aucun ne vérifie qu'un chemin est dégagé, qu'il est relié au réseau, qu'une façade est tournée vers la rue, ni qu'un pignon est fermé.

### 1.2 Le réseau de rues actuel, en chiffres

| Fait | Source | Conséquence |
|---|---|---|
| La Grand-rue sud (x = 0, z 14→150, largeur 10) porte en son milieu le **Canal sud** (largeur 3, plus 1 de rebord, plus un quai de 3,5 de chaque côté, soit ±6 blocs). | `plan.json › eau`, `rues/Rues.QUAY` | L'axe principal n'est plus une rue mais un canal avec ses quais. |
| `decor/Allees` plante un peuplier tous les 13 blocs **« sur le pavé juste au-delà du quai »** de chaque canal qui traverse une rue ou une place. | `decor/Allees.java`, en-tête | Des arbres sont plantés sur la chaussée même de l'axe (captures 01 et 08). |
| Les rues diagonales SO et SE partent de (±22, 48). | `plan.json › routes` | Il reste 16 blocs d'herbe entre leur départ et le quai : elles ne touchent jamais l'axe (capture 08). |
| `decor/Verdure` remplit tout le sol « que personne ne possède » : bosquets, prés, sentiers au bruit, et **une haie partout où le sol libre touche une rue ou un mur**. | `decor/Verdure.java`, en-tête | Entre une porte et la rue, le sol est « libre » : il reçoit une haie ou un pré au lieu d'un parvis (captures 05 et 07). |
| Le Bassin haut (cercle de rayon 12 en (0, -140)) et le Canal du palais s'intercalent entre le haut du Grand escalier (z -130) et l'Avenue du palais (z -153). | `plan.json › eau`, `plan-palais.json` | Le chemin de l'escalier vers le palais débouche dans un bassin (capture 04). |
| Le Grand escalier pose du décor **sur les paliers mêmes** : massifs (palier A), deux pavillons (B), orangers en bacs (C), piliers-portail (D). | `palais/GrandEscalier.java` (z 22-35, 48-61, 74-87, 96-105) | Obstacles sur l'escalier (captures 02 et 03). |
| Les abords de l'axe sud sont la parcelle colonie A, un verger, un puits, la cour au linge, la parcelle colonie B, les maisons SE et SO, puis plus loin les écuries et le stand de tir. | `plan.json`, `plan-jardins.json`, `plan-vie.json`, `plan-decor.json` | Le joueur qui entre par la porte sud longe des maisons et des parcelles vides, pas des boutiques : la ville « ne va nulle part » (critère 3). |

### 1.3 Les toits (capture 06)

Toits concernés :
- maisons : `maisons/MaisonColombages`, via `Brush.roof` ;
- bâtiments à ailes : `centre/Toiture`, utilisé par la banque, l'HdV et la taverne ;
- 15 autres structures : `Brush.roof` (sud, jeux, église, péages…).

`Toiture.build` donne à chaque colonne **la plus haute des ailes qui la couvrent**, et chaque aile a son propre débord `over` sur ses quatre côtés.

Hypothèses à confirmer en A (§5) :
- **H1, l'aile qui dépasse** : une aile secondaire (aile avant ou arrière de la taverne, pavillon de la banque) dont la boîte arrive au plan d'un pignon de l'aile principale garde son débord `over` au-delà de ce plan. La bande de tuiles dépasse alors du pignon.
- **H2, le pignon coupé** : le remplissage des pignons se calcule **aile par aile**, avec `Brush.roof(..., gable)` ou `Toiture.pignon`, et non sur la hauteur finale combinée. Là où une aile plus basse coupe le plan du pignon d'une aile plus haute, le pignon s'arrête à la hauteur de l'aile basse. Il reste un trou ou une marche dans le crépi.
- **H3, propre aux maisons** : pente `pitch = 2` (toit « raide ») avec encorbellement `j`. Le toit couvre `zb - j … zf + j`, alors que `gables()` ne décore que du crépi déjà posé. À vérifier sur l'échantillon `haute` et sur les paires de maisons de `ZonesLibres`.

---

## 2. Livrables de A (fichiers touchés)

Tous dans le worktree. **Aucun fichier Java de `src/main` n'est modifié.**

| # | Fichier | Nature | Critère servi |
|---|---|---|---|
| L1 | `mod/src/main/resources/interregne/cite_imperiale/plan-circulation.json` | **Nouvelle annexe, inerte** : volontairement absente de `plan.json › annexes`, donc ignorée par le générateur tant que B ne l'y ajoute pas. | 1, 2, 3 |
| L2 | `mod/tools/cite_imperiale/check_plan_logique.py` | Contrôle automatique du plan | 1 (preuve), 2, 3 |
| L3 | `mod/tools/cite_imperiale/test_check_plan_logique.py` | Tests du contrôleur sur de petits plans fabriqués exprès (`unittest`, léger) | 1 (preuve que la preuve marche) |
| L4 | `mod/tools/cite_imperiale/render_plan_logique.py` | Rendus vus du ciel | 1 |
| L5 | `mod/docs/img/cite-plan-logique.png`, `cite-plan-logique-centre.png`, `cite-plan-logique-avant.png` | Images produites par L4 | 1, 2 |
| L6 | `mod/tools/cite_imperiale/croquis_iso.py` + `mod/tools/cite_imperiale/concepts.json` | Croquis isométriques des concepts (PIL), un volume simple par concept | 4 |
| L7 | `mod/docs/img/concepts/<id>.png` | Un croquis par boutique ou service | 4 |
| L8 | `mod/docs/cite-imperiale-plan-logique.md` | Document principal : plan, anomalies, centre-ville, toits, liste chiffrée de B | 1, 2, 3, 5, 6 |
| L9 | `mod/docs/cite-imperiale-concepts.md` | Une page par boutique ou service | 4 |
| L10 | `mod/docs/img/cite-toits/*.png` | Vues de côté des échantillons de toits fautifs, copiées depuis `build/cite-shots/` | 5 |

Pourquoi une annexe séparée plutôt qu'une modification de `plan.json` :
- Toucher `entree`, `routes` ou une emprise dans `plan.json` changerait **immédiatement** la génération et les tests JUnit qui lisent le plan (`CiteStructuresTest`, `RuesDecorTest`…).
- La fiche interdit de modifier le générateur en A, et un plan non validé ne doit rien casser.
- Le contrôleur lit `plan.json`, ses annexes **et** `plan-circulation.json` : c'est bien « le plan » qui est contrôlé.
- En B, la première étape consiste à ajouter l'annexe à `annexes` et à apprendre à `CitePlan` à lire ses champs (§7).

---

## 3. Le format de `plan-circulation.json` (L1)

```jsonc
{
  "_doc": "Plan logique (chantier A). Inerte tant qu'il n'est pas listé dans plan.json › annexes. Lu par check_plan_logique.py et render_plan_logique.py.",
  "hub": [[x, z], ...],                    // polygone du centre-ville : place, rue sud, abords de la fontaine
  "chemins": [                             // réseau hiérarchisé ; remplace ou complète les routes de plan.json
    {"id": "axe_sud", "rang": 1, "line": [[0,138],[0,30]], "largeur": 12,
     "remplace": "Grand-rue sud"},         // nom d'une route de plan.json qu'il remplace (sinon : ajout)
    {"id": "diag_so", "rang": 2, "line": [[-5,48],[-62,56],...], "largeur": 7, "remplace": "Rue diagonale SO"},
    {"id": "allee_tour_mage", "rang": 3, "line": [[104,90],[112,88]], "largeur": 3,
     "fin": "entree:tour_du_mage"}         // extrémité qui ne rejoint aucun chemin : impasse voulue, avec sa raison
  ],
  "places": [                              // surfaces piétonnes ; nœuds du graphe
    {"id": "fontaine", "circle": [0,0,30]}, {"id": "croissant", "ref": "place_du_croissant_marche"},
    {"id": "terrasse_palais", "poly": [...]}, {"id": "palier_a", "rect": [...], "escalier": true}
  ],
  "ponts": [{"line": [[-14,-148],[-14,-160]], "largeur": 4}],   // un chemin ne franchit l'eau que par un pont déclaré
  "degages": [{"id": "escalier_volees_ouest", "rect": [-12,-130,-6,-24]}],  // zones sans obstacle en plus des chemins
  "batiments": {                           // par id d'élément (plan.json ou annexe)
    "banque_imperiale": {"categorie": "service", "porte": [78.5, 0], "facade": "nord",
                          "regarde": "fontaine", "deplace": null},
    "forge":            {"categorie": "boutique", "porte": [...], "facade": "est",
                          "regarde": "axe_sud", "deplace": {"rect": [...], "y": 78}}
  },
  "hors_centre": [{"id": "parcelle_maisons_colonie_a", "vers": "...", "pourquoi": "..."}],
  "ne_pas_toucher": ["palais_imperial", "plateforme_du_palais", "...remparts, fleuve, quartiers 26/27"]
}
```

Règles du format :
- `rang` : 1 = axe porte sud → fontaine → croissant → escalier → palais ; 2 = rues secondaires ; 3 = allées (portes, sentiers, coins jolis).
- `categorie` : `boutique`, `service`, `maison`, `parcelle_hutte`, `decor`. Seules les deux premières comptent comme « gameplay » au critère 3.
- `porte` est un point **sur le bord** du rectangle (à 0,5 bloc près), `facade` est le côté qui le porte, et `regarde` nomme le chemin ou la place visés.
- `deplace` porte la nouvelle emprise. **Interdit** sur tout id de `ne_pas_toucher` : le contrôleur le vérifie (§4, contrôle 7).

---

## 4. Le contrôleur `check_plan_logique.py` (L2) : la preuve du critère 1

Python 3 et la bibliothèque standard seulement. Usage : `python mod/tools/cite_imperiale/check_plan_logique.py [--avant] [--json out.json]`.
- Sans option, il contrôle le plan logique : `plan.json`, puis les annexes, puis `plan-circulation.json`, avec les déplacements et remplacements appliqués.
- `--avant` contrôle le plan **actuel**, routes de `plan.json` et `plan-rues.json` seules. Ce rapport doit trouver les défauts de la visite.
- Code de sortie 0 si aucune erreur, 1 sinon. Le rapport liste une ligne par défaut, avec id et coordonnées.

Géométrie à reprendre de `CitePlan.Geo`, portée en Python : distance point-polyligne, point dans un polygone, intersection de segments. Il faut aussi l'arc du croissant (`Shape` de type `arc` : centre, rayons, angles). Le code de `render_plan.py › arc_poly` sert de modèle.

| # | Contrôle | Règle exacte | Défaut visé |
|---|---|---|---|
| 1 | **Graphe connexe** | Nœuds : chemins, places, ponts. Deux chemins sont reliés si l'extrémité de l'un tombe dans la bande de l'autre (distance ≤ largeur/2 de l'autre + 0,5). Un chemin et une place sont reliés si une extrémité ou un point du chemin est dans la place. Union-find : **une seule composante**. La porte sud (`porte_principale…`) et le palais en font partie. | Chemins non reliés (04, 08) |
| 2 | **Pas d'impasse involontaire** | Toute extrémité de chemin qui ne touche aucun autre chemin ni aucune place porte un `fin` valide : `entree:<id>` (la porte de cet élément est à ≤ 1 bloc), `porte_ville:<id>`, ou `coin:<id>` (un élément de décor existant). | Chemins qui ne mènent nulle part (08) |
| 3 | **L'eau se franchit par un pont** | Un segment de chemin qui coupe la bande d'un canal ou du fleuve doit croiser un `pont` déclaré à cet endroit. | Allées coupées par le canal (08) |
| 4 | **Chaque entrée touche un chemin** | Pour chaque bâtiment de catégorie boutique, service ou maison, et pour chaque parcelle de hutte : `porte` est sur le bord du rectangle, et elle est à ≤ largeur/2 + 1 d'un chemin, ou dans une place. | Bâtiment sans accès (05, 07) |
| 5 | **La façade regarde le bon côté** | (a) Si le bâtiment est à ≤ 6 blocs d'une place, la normale sortante de `facade` doit pointer vers le centre de la place (produit scalaire ≥ 0,5). (b) Sinon, `facade` doit être le côté dont le milieu est le plus proche du chemin de rang le plus faible à portée (≤ 12 blocs), avec 2 blocs de tolérance d'égalité. (c) `regarde` doit être ce chemin ou cette place. | Bâtiments tournés à l'envers |
| 6 | **Zones dégagées** | Les bandes de tous les chemins, les places, les ponts et les `degages` (volées et paliers de l'escalier) ne doivent intersecter **aucune** emprise d'élément de décor ou de bâtiment. Sont visés `plan-decor`, `plan-jardins`, `plan-vie`, les décors de `plan-boutiques` et les décors de `plan-palais` hors sol de plateforme. Seule exception : un élément marqué `"traversable": true` (un sol pavé). | Arbres, jardins, kiosques, piliers sur les chemins (01, 02, 03) |
| 7 | **Décisions réservées intactes** | Les éléments de `ne_pas_toucher` (palais, plateforme, remparts et tours, fleuve, quartiers 26/27) ont exactement la géométrie de `plan.json`, et aucun `deplace` ne les vise. | Garde-fou : décision de Duncan |
| 8 | **Centre-ville = gameplay** | Bâtiments dont le centre est dans `hub` : la part de `boutique` et `service` doit être **≥ 80 %**, et aucune `maison` ni `parcelle_hutte` ne doit border l'axe de rang 1. Le rapport imprime la liste et le pourcentage. | Critère 3 |
| 9 | **Recouvrements** | Deux bâtiments, ou un bâtiment et un chemin, ne se chevauchent pas après les déplacements. | Déplacements mal faits |

Le contrôle 6 vérifie le **plan**. Les obstacles posés par le **code**, comme les peupliers d'`Allees`, le décor des paliers de `GrandEscalier` ou les haies de `Verdure`, ne se voient pas dans le JSON. Ils relèvent de la règle « générateur » du §6, et B les prouvera par un test JUnit (§7).

**Les tests du contrôleur (L3)** fabriquent un mini-plan en mémoire par défaut et vérifient que le contrôle correspondant échoue, puis qu'il passe une fois le défaut corrigé :
- deux chemins disjoints ;
- une impasse sans `fin` ;
- un chemin qui coupe un canal sans pont ;
- une porte à 5 blocs d'une rue ;
- une façade tournée vers un mur ;
- un kiosque sur un chemin ;
- un `deplace` sur le palais ;
- un centre à 50 % de maisons.

Commande : `python -m unittest mod/tools/cite_imperiale/test_check_plan_logique.py`.

**Preuve attendue du critère 1, à coller dans L8** :
1. La sortie de `--avant` : elle **doit** trouver au moins les diagonales non reliées à l'axe, l'escalier coupé par le bassin et les portes sans chemin.
2. La sortie sans option : 0 erreur.
3. La sortie des tests unitaires : tous verts.

---

## 5. Le contenu à produire

### 5.1 Le plan de circulation, proposition de départ

C'est le point de départ pour l'agent qui remplit L1. Il l'affine jusqu'à ce que le contrôleur passe. Tout reste soumis à Duncan.

**Axe de rang 1 : porte sud → fontaine → croissant → escalier → palais.**
1. **Porte sud (z 138) → place de la fontaine (z 30)** : la Grand-rue sud devient « l'axe sud ».
   - Elle a 12 blocs de chaussée **libre**.
   - Le Canal sud n'occupe plus le milieu. Proposition principale : une rigole d'un bloc, latérale ou en caniveau sous dalles, franchie à chaque croisement.
   - Variante, à soumettre à Duncan : supprimer le Canal sud et garder l'eau dans la fontaine et l'escalier.
   - Aucun arbre sur la chaussée : les peupliers d'`Allees` passent en retrait, derrière la bordure.
2. **Fontaine → croissant** : l'anneau de la fontaine est relié à la Rue du Croissant (z ≈ -7,5) par la chaussée centrale.
3. **Croissant → pied de l'escalier** (z -24) : le palier D devient un parvis dégagé. Les piliers vont sur les joues, hors de la bande de marche.
4. **Escalier** : les deux demi-volées sont des bandes `degages` (x -14…-4 et 3…13 dans le plan, soit x 1…11 et 18…28 en local).
   - Le décor des paliers passe **sur les joues uniquement** (x local 1 et 28, une case), ou disparaît.
   - Rappel des paliers (repère local, z0 = -130) : A z 22-35 (plan -108…-95), B 48-61 (-82…-69), C 74-87 (-56…-43), D 96-105 (-34…-25).
5. **Haut de l'escalier → Avenue du palais** : deux bras contournent le Bassin haut, à l'ouest et à l'est, et franchissent le Canal du palais par **deux ponts déclarés** (vers x ±15).
   - Ils rejoignent l'avenue (z -153).
   - La terrasse le long du canal est dégagée de ses piliers à urnes, ou les piliers passent hors de la bande.
   - C'est la capture 04. Ni le palais ni la plateforme ne bougent : seuls des chemins et des ponts sont ajoutés.

**Rang 2.**
- **Rue du Croissant** et ses prolongements vers les portes ouest et est : inchangés, mais contrôlés.
- **Diagonales SO et SE** : leur départ est **prolongé jusqu'au bord de l'axe sud** (x ±6, z 48), avec un carrefour pavé, la « croix des échoppes ».
- **Traverse** vers z ≈ 95 : elle relie, de part et d'autre de l'axe, les écuries, le stand de tir et l'atelier d'armes. Elle est à créer si les déplacements du §5.3 la rendent utile.
- Un **anneau** autour de la fontaine, sur lequel ouvrent banque, HdV, casino et taverne.

**Rang 3.**
- Une **allée de porte par bâtiment** qui n'ouvre pas directement sur une rue, terminée par `fin: entree:<id>`. C'est le cas de la tour du mage (05) et de la banque côté étals (07).
- Les sentiers existants (`plan-rues.json`) vers les coins jolis, avec `fin: coin:<id>`.

### 5.2 Les anomalies 01 à 08 (critère 2)

Le tableau est à recopier et compléter dans L8. Chaque ligne donne la capture, ce qu'on voit, la cause dans le code ou les données, la règle qui l'empêche et sa preuve.

| Capture | Cause trouvée | Règle du plan (prouvée en A par le contrôleur) | Règle du générateur (à faire en B, prouvée par JUnit) |
|---|---|---|---|
| 01 arbres sur les chemins près du canal | `Allees` plante sur le pavé au-delà du quai ; `Verdure` boise les bandes libres au bord de l'axe | Contrôle 6 : aucune emprise de décor dans une bande de chemin | **Masque de dégagement** commun (§6) : `Allees`, `Verdure`, `Lampadaires`, `ZonesLibres`, `Trees` n'y posent rien |
| 02 obstacles sur l'escalier | `GrandEscalier` : pavillons (palier B), orangers (C), piliers (D) sur la bande de marche | Contrôle 6 avec les `degages` de l'escalier | Décor des paliers limité aux joues |
| 03 jardinières sur l'escalier | `GrandEscalier.landingA` : massifs au milieu du palier | idem | idem |
| 04 fontaine du palais, chemins à relier | Le Bassin haut est entre le haut de l'escalier et l'avenue ; pas de pont sur le Canal du palais | Contrôles 1 et 3 : graphe connexe, eau franchie par pont | `Rues`/`Canaux` posent les ponts déclarés |
| 05 tour du mage sans accès | `entree` null, donc côté « le plus proche d'une route » ; aucun parvis ; `Verdure` met une haie au contact | Contrôle 4 : porte reliée à un chemin ; allée de porte de rang 3 | Allée de porte pavée, tracée **avant** le décor ; `Verdure` ne met pas de haie dans un parvis |
| 06 défaut de toit | §1.3 et §5.4 | — | §5.4 |
| 07 entrée sans chemin | Banque (ou HdV, à confirmer sur la capture) : porte vers les étals, avec du pré entre la porte et la rue | Contrôles 4 et 5 | idem 05 |
| 08 allées coupées par le canal | Diagonales arrêtées à x ±22 ; quais du Canal sud sans croisement ; `Verdure` comble le vide | Contrôles 1, 2 et 3 | Pont à chaque croisement déclaré (et non plus seulement tous les 24 blocs) |

La localisation exacte de chaque capture se confirme avec les coordonnées du plan et, au besoin, avec les vues `build/cite-shots/ville.png` du test `CiteStructuresTest` (tâche lourde, §8). Toute localisation non confirmée est écrite « probable ».

### 5.3 Le centre-ville sert le gameplay (critère 3)

`hub` = l'anneau de la fontaine, le croissant, et une bande de 40 blocs de part et d'autre de l'axe sud, de z 30 à z 138.

Proposition à affiner, toujours soumise à Duncan :

**Sortent du centre** (liste `hors_centre`) :
- parcelle colonie A (-45…-20, 62…87) et parcelle colonie B (20…45, 120…131) ;
- maisons à colombages SO (au bord de l'axe, près de la porte) et SE ;
- cour au linge ;
- verger (décor qui borde l'axe).

Ils partent vers les poches résidentielles déjà prévues : maisons ouest (-140…-71, 76…106), bords des diagonales, terrasses basses. **Jamais dans les quartiers 26/27**, sauf accord de Duncan, car ce sont ses parcelles.

**Entrent dans le centre**, en façade sur l'axe ou sur la croix des échoppes, pour que le joueur passe devant en montant :
- la forge, l'apothicaire, le bazar et la bijouterie, aujourd'hui à 80-120 blocs de l'axe ;
- les écuries et le stand de tir restent près de la porte, mais leur façade se tourne vers l'axe ;
- l'atelier d'armes et la tour du mage restent sur la diagonale SE : le contrôleur exige qu'ils la regardent.

Contraintes :
- Un bâtiment déplacé garde sa taille. Une rotation se fait par `facade`, car le cadre `Site`/`Frame` sait tourner une structure.
- Pas de chevauchement (contrôle 9).
- Pas de pente impossible : vérifier que le `y` de la nouvelle emprise est compatible avec `CiteTerrain` (paliers de 72 à 80 dans le sud), sinon le noter pour B.

### 5.4 Les toits (critère 5)

**Diagnostic.** Il passe par la tâche lourde `CiteStructuresTest`, qui écrit des vues de côté et isométriques de chaque structure et de ses échantillons dans `build/cite-shots/<structure>/`.
- Regarder en priorité : taverne, banque, HdV, `maison_colombages` (échantillons `haute`, `balcon`, `profonde`), `rangee`, `zone_libre_verte` (paires de maisons).
- Pour chaque défaut, noter la structure, la vue, la cause confirmée (H1, H2, H3 ou autre) et la ligne de code.
- Copier 3 à 6 vues probantes dans `mod/docs/img/cite-toits/`.

**Correction décrite pour B**, sans l'écrire en A :
- `Toiture.Aile` reçoit un débord **par côté**. Il vaut 0 sur un côté qui touche ou traverse une aile plus haute, ou qui arrive au plan d'un pignon d'une autre aile (corrige H1).
- Le remplissage des pignons se fait **après** la fusion des ailes, sur la carte de hauteur finale : toute colonne de mur de pignon monte jusqu'à la surface du toit au-dessus d'elle (corrige H2).
- Le faîtage d'une aile plus basse s'arrête au plan du mur de l'aile plus haute.
- `MaisonColombages` : le pignon couvre la boîte encorbellement compris (corrige H3 si confirmé).

**Preuve en B** : un nouveau contrôle `CiteChecks.roofsClosed`, appelé partout où `roofsClimb` l'est déjà. Il vérifie deux choses :
- aucune tuile hors de l'union « boîtes de murs + débord autorisé » ;
- aucune colonne de pignon dont le crépi s'arrête sous la surface du toit voisin, ou dépasse au-dessus.

### 5.5 Les concepts (critère 4) : liste et première intention

Il y a une page par boutique ou service, soit **16 pages**. L'hôtel de ville (7) est exclu : c'est une hutte posée par Duncan.

Chaque page suit le même gabarit :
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

| id | Bâtiment | Intention caricaturale (à développer) |
|---|---|---|
| banque_imperiale | Banque | Temple romain caricatural : podium à marches sur toute la largeur, 6 colonnes blanches, fronton avec une pièce d'or géante, toit de pierre claire peu pentu ; marbre blanc et or ; porte de bronze centrale ; particules dorées (repère déjà décidé pour la banque) |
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
| marche (étals) | Marché impérial | Arche d'entrée de marché aux deux pointes du croissant, auvents rayés existants, caisses empilées |
| eglise_et_clocher_portails | Église, salle des portails | Garder la silhouette actuelle (jugée réussie) ; rendre visibles les portails : rosace lumineuse, particules de portail sur le parvis |
| tableau_des_groupes | Tableau des groupes | Grand panneau d'affichage couvert d'affiches et de blasons, avec une cloche d'appel |

Règles de rédaction :
- Les références 09 à 11 de Duncan sont citées comme **inspiration**. Aucune page ne reprend une façade-visage, une cible traversée ou une maison-coffre.
- La rangée de boutiques SO et les ruelles (`sud_rangee`, `sud_ruelle`) n'ont pas de vendeur identifié. Le dire dans les questions plutôt que leur inventer un métier.

**Croquis (L6/L7).** `concepts.json` décrit chaque concept en une douzaine de primitives au plus : boîte, cylindre, cône, prisme de toit, plaque d'enseigne, chacune avec sa couleur. `croquis_iso.py` les rend en isométrie, éclairés par face, avec la porte marquée et l'enseigne en couleur saturée.
- C'est un **croquis de volume et de couleur**, pas un modèle : il ne remplace pas Blockbench, hors périmètre.
- Échelle commune pour tous, avec un personnage de 2 blocs dessiné à côté, pour lire la taille de l'enseigne.

### 5.6 La liste chiffrée de B (critère 6)

À écrire dans L8, en tableau : poste, éléments comptés, fichiers ou classes, durée agent estimée.

Ordre de grandeur issu de l'exploration, à recompter après L1 :
- **Plan appliqué dans le générateur** (annexe chargée, `entree` depuis `facade`, chemins de rang 3, ponts, masque de dégagement, allées de porte avant le décor, `Allees`/`Verdure`/`GrandEscalier` corrigés) : ≈ 2 h 30.
- **Déplacements** : ≈ 8 à 10 éléments, ≈ 1 h.
- **Reconstruction des 16 boutiques et services** selon leur concept : ≈ 20 à 30 min chacun, soit ≈ 6 à 8 h.
- **Toits** (Toiture, Brush, MaisonColombages, `roofsClosed`) : ≈ 1 h 30.
- **15 blocs sans modèle en jeu** (cause à trouver) : ≈ 1 h.
- **Blockbench** :
  - environ 17 palettes encore en vanilla (liste dans `passation-cite-imperiale.md §7`) ;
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

- **`CitePlan`** : lire `plan-circulation.json` (`chemins` avec `rang` et `remplace`, `places`, `ponts`, `degages`, `batiments.*.facade/porte/deplace`). Exposer un **masque de dégagement**, une grille booléenne en coordonnées plan, construite une fois.
- **`Site.entrance()`** : `facade` prime sur `entree`, et le calcul « route la plus proche » ne sert plus que de repli, avec un avertissement.
- **Couche `rues`** : paver les chemins de rang 3 et les allées de porte, puis poser les ponts déclarés **en plus** de `BRIDGE_EVERY`.
- **Couche `decor`** : `Allees`, `Verdure`, `Lampadaires`, `ZonesLibres`, `Trees` (dans `CiteGenerator.clearOfTrees`), `Jardins` et le décor des paliers de `GrandEscalier` interrogent le masque. Rien de non traversable ne s'y pose.
- **Nouveaux contrôles JUnit dans `CiteChecks`** :
  - `pathsClear` : sur la ville entière en mémoire, aucune case de masque n'a de bloc à collision à hauteur de marche, sauf une marche d'escalier ou une dalle ;
  - `doorsReachPath` : une marche à pied, avec la logique de `walkOut`, de chaque porte jusqu'à une case de chemin ;
  - `roofsClosed` (§5.4).
- **Enseignes géantes** : un modèle de bloc Minecraft tient dans 3 × 3 × 3 blocs au plus. Une enseigne de 5 × 4 blocs demande donc :
  - soit un **assemblage de blocs-tuiles**, des blocs `devanture_<métier>_<partie>` posés en grille par une `Devanture.grande(...)` ;
  - soit un rendu de block entity.
  - Ce choix d'architecture durable est **à faire valider par Duncan** avant B (questions).

---

## 7. Comment chaque critère de « fini » sera prouvé

| Critère de la fiche | Preuve | Où elle est montrée |
|---|---|---|
| 1. Plan de circulation + rendu vu du ciel | (a) `check_plan_logique.py` sort 0, avec les contrôles 1 (connexe), 2 (pas d'impasse involontaire), 4 (entrées reliées) et 5 (façades) ; (b) les tests du contrôleur sont verts ; (c) `--avant` trouve les défauts connus ; (d) `cite-plan-logique.png` et `-centre.png` montrent la hiérarchie (rang 1 épais et doré, rang 2 moyen, rang 3 fin), une flèche de façade et un point de porte par bâtiment, les zones dégagées hachurées | L8 : sorties collées, images incluses |
| 2. Anomalies 01-08 expliquées | Tableau du §5.2 complété : cause dans le code (fichier et méthode), règle du plan avec son contrôle, règle du générateur à faire en B avec son test. `cite-plan-logique-avant.png` marque d'une croix rouge chaque défaut trouvé par `--avant`, à côté de la capture correspondante | L8 |
| 3. Centre = gameplay | Contrôle 8 : pourcentage ≥ 80 % imprimé, liste `hors_centre` avec destination et raison | L8 |
| 4. Fiche concept par boutique et service | 16 pages au gabarit complet ; 16 croquis présents. Une vérification par script s'assure que chaque id de `batiments` de catégorie boutique ou service a sa page et son image, que les 7 rubriques sont présentes et qu'aucune page ne propose de tuile rouge | L9, `img/concepts/` |
| 5. Toits diagnostiqués | Vues fautives (L10) avec la cause confirmée et la ligne de code ; correction décrite ; contrôle `roofsClosed` spécifié | L8, section « Toits » |
| 6. Liste chiffrée de B | Tableau poste par poste, comptes issus de L1 et de L9, total et proposition B1/B2 | L8, dernière section |

Vérification finale de A, en léger : contrôleur, tests du contrôleur, script de présence des pages et images, `git status` propre. **A ne lance ni build, ni `checkEnv`** : il ne touche ni Java ni l'environnement. Le rapport le dit.

---

## 8. Découpage en vagues pour l'implémentation de A

| Vague | Tâche | Lourd ? | Dépend de |
|---|---|---|---|
| 1a | L1 (première version) + L2 + L3 ; faire tourner `--avant` | Non | — |
| 1b | L9 + L6 + L7 (concepts et croquis) | Rendu de 16 PNG : par `heavy.sh` par prudence | — |
| 1c | Diagnostic des toits : `./gradlew test --tests "fr.kodistan.interregne.cite.build.CiteStructuresTest"` via `heavy.sh`, en arrière-plan, puis lecture des vues et copie dans L10 | **Oui** | — |
| 2 | Itérer L1 jusqu'à ce que le contrôleur passe ; L4 et L5 | Non | 1a |
| 3 | L8 : assemblage, tableau des anomalies, centre, toits, liste chiffrée | Non | 1a, 1b, 1c, 2 |
| Vérif. | 2 tours : relire contre la fiche, relancer le contrôleur et ses tests, vérifier la présence des pages | Non | 3 |

Commits : un par vague, en français, avec seulement les fichiers de la vague.

---

## 9. Risques

| Risque | Parade |
|---|---|
| Modifier `plan.json` en A changerait la génération et ferait échouer des tests JUnit | Annexe séparée, non listée ; `plan.json` n'est pas touché en A |
| Le contrôleur est réglé pour « passer » (seuils complaisants) | Tests sur défauts fabriqués et exécution `--avant`, qui **doit** échouer sur les défauts connus ; seuils écrits dans ce document, à ne pas assouplir sans le dire |
| La géométrie de l'arc du croissant est mal portée en Python, d'où de faux défauts | Reprendre `CitePlan.Shape` (arc) ligne à ligne, et la tester sur 4 points connus |
| Un déplacement envoie un bâtiment sur un palier de terrain incompatible | Comparer le `y` à `plan.json › terrain` ; sinon le noter pour B, sans le masquer |
| Un déplacement touche une décision réservée | Contrôle 7 automatique ; jamais de `deplace` sur palais, plateforme, remparts, fleuve, 26/27 |
| La capture est mal localisée | Écrire « probable » et donner les coordonnées supposées ; vérifier sur `ville.png` |
| Les enseignes géantes dépassent la limite de taille d'un modèle de bloc (3 blocs) | Signalé comme décision d'architecture pour B (questions) |
| Lore inventé dans les concepts | Rôles repris mot pour mot de `cite-imperiale-batiments.md` ; pas de nom de lieu nouveau |
| Le diagnostic des toits demande une tâche lourde, avec risque de verrou occupé | Lancer tôt (vague 1c), en arrière-plan ; au code 75, avancer sur 1a/1b et réessayer une fois ; sans résultat, diagnostic « sur code » marqué non confirmé |
| L'estimation de B dépasse l'échéance de 10 h | Le dire, et proposer B1/B2 |

---

## 10. Questions pour Duncan (décisions réservées ou ambiguës)

1. Validation du plan de circulation et de chaque concept : c'est le point d'arrêt du chantier A.
2. **Canal sud** : rigole latérale (proposé), ou suppression ? Garder un canal au milieu de l'axe empêche d'en faire une rue lisible.
3. Les **parcelles colonie A et B** (ref 30, ses huttes) quittent l'axe sud : vers où ? Dans les poches résidentielles du sud, ou dans les quartiers 26/27 (qui sont à lui) ?
4. La **rangée de boutiques SO** et les **ruelles** n'ont pas de vendeur : leur donner des métiers existants, ou les traiter comme des maisons, donc hors du centre ?
5. **Enseignes géantes** : assemblage de blocs-tuiles (simple, reste dans le kit) ou rendu de block entity (plus libre, plus de code) ?
6. B estimé à environ 22-26 h au lieu de 10 h : accepter, ou couper en B1/B2 ?
7. Les deux bras qui contournent le Bassin haut et leurs ponts sur le Canal du palais ajoutent des chemins sur la plateforme du palais **sans la déplacer**. Faut-il quand même son accord explicite, puisque la plateforme fait partie des éléments figés ?
