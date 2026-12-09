# Conception : citadelle impériale à 80 % (chantier `cite-reduction`)

**Révision 2 (2026-12-07), après deux critiques.** Le §10 reprend chaque critique et dit ce qui en a été fait. Le changement principal est une nouvelle enceinte : le sommet nord ne bouge plus, et les coins sud descendent au lieu de rentrer. Avec elle, aucun bâtiment de la ville ne touche plus le mur. Les mesures de cette révision sont refaites au bloc sur `check_plan_logique.Model` (distance à l'axe du mur, et au centre des tours).

Branche `feature/cite-reduction`, tirée de `feature/cite-imperiale` au commit `4b118d3e`. Ce commit est la **référence 100 %** du chantier. La branche `feature/cite-imperiale`, le worktree `mc-cite-imperiale` et le monde `Cite_test` ne sont jamais modifiés.

Coordonnées : celles du plan. L'origine est la fontaine, x va vers l'est, z vers le sud. Dans les mondes de test, x monde = x plan + 3000 et z monde = z plan.

---

## 0. En bref

1. **Ce qu'on mesure.** L'hexagone actuel fait 172 725 blocs². Les quartiers 26/27 en font 41 %, la plateforme du palais 22 %, la ville dans le V 29 %. Le reste, ce sont les murs et les bandes.
2. **Ce qui bloque.** De la fontaine au dos du palais, tout est fixe et d'un seul tenant : le croissant, l'escalier, le bassin, le canal, l'avenue, le palais et le jardin secret. Le nord ne peut donc pas raccourcir. **Les 80 % ne s'obtiennent qu'en réduisant les quartiers 26/27**, des zones vides bornées par les murs : ils gardent environ 55 % de leur surface. C'est la question n° 1 pour Duncan (§9). Le chantier la prend comme **hypothèse de travail** : sans elle, il n'y a pas de monde 80 % à comparer, et la version 100 % reste intacte.
3. **La nouvelle enceinte** a pour sommets (0, -300), (±224, -175), (±140, 115) et (0, 150). Elle fait **80,2 %** de l'aire actuelle (138 460 blocs²) et mesure 448 × 450 blocs. Le sommet nord, la porte sud, l'axe, la place, l'escalier, le palais et le jardin secret ne bougent pas. Les côtés rentrent de 21 blocs aux coins nord, de 56 aux portes ouest et est, et de 105 aux coins sud. **Aucun bâtiment de la ville ne touche le nouveau mur.** Seuls bougent la maison `m3`, l'arbre du mage, les deux poternes avec leurs péages, et le bout de trois chemins.
4. **La méthode.** Un script déterministe, `reduire_plan.py`, recalcule le plan 80 % à partir d'un **instantané versionné** du plan 100 %. Chaque élément reçoit l'un de ces traitements : fixe, mobile, enveloppe ou retiré (§2). Les placements faits à la main sont écrits dans le script, pas dans les JSON : le plan 80 % se reconstruit en une commande, sur n'importe quel clone.
5. **La loi.** Le contrôleur `check_plan_logique.py` reçoit un contrôle C11 : aucune emprise sur le rempart réel (épaisseur, bastion, jonctions, tours) ni hors de l'enceinte. Il doit finir à 0 erreur sur le JSON comme sur le plan généré.
6. **Le reste.**
   - La rangée SO est retirée.
   - Il ne reste qu'un vendeur de chevaux, celui de `SudShops`, qui reprend les comportements utiles de `Stables`.
   - Les hourds sont posés sur les deux murs latéraux, devenus obliques.
   - L'étoile à 8 branches est faite dans Blockbench.
   - Le monde `Cite_test_80` est généré et publié à côté de `Cite_test`.
   - Une planche compare les mêmes vues, et une vue du ciel de chaque version est rendue à la même échelle et dans le même cadre, par une carte calculée sur le serveur.

---

## 1. Mesures sur le plan 100 %

Calculées le 2026-12-07 sur `4b118d3e` (rastérisation au bloc, comme le contrôleur).

| Zone | Aire (blocs²) | Part de l'hexagone | Gardé avec l'enceinte du §2.2 |
|---|---|---|---|
| Hexagone entier | 172 725 | 100 % | **80,2 %** |
| Quartiers 26/27 (6 terrasses `zone_libre`, marge 7) | 70 237 | 41 % | **≈ 55 %**. Terrasse Y86 : 74 % ; Y82 : 57 % ; **Y78 : 21 %** |
| Plateforme du palais | 37 575 | 22 % | **93 %** avec une marge de 7, 96 % avec une marge de 5 (coins NE et NO coupés) |
| Ville dans le V | 50 530 | 29 % | Aucun bâtiment perdu. Les pointes sud du V, côté quartiers, finissent dans la tour d'angle. |

**Les jardins du palais (fixes) se rapprochent du mur**, sans le toucher :

| Pièce | Distance à l'axe du mur, 100 % → 80 % | Distance au centre de la tour d'angle |
|---|---|---|
| Belvédères ouest et est | 17,6 → 9,4 | 46,6 → 25,7 (seuil 24) |
| Labyrinthe ouest, verger est | 17,8 → 12,1 | 118,8 → 98,1 |
| Jardin secret | 20,3 → 17,7 | Bastion nord : 23,5 du centre (rayon 14), inchangé |
| Sol de la plateforme | 6,1 → coupé (enveloppe) | — |

**La chaîne fixe du nord.** La place du croissant et l'arc des étals sont des anneaux centrés sur le Bassin haut, en (0, -140). Viennent ensuite le grand escalier (z -24 à -130), le bassin (rayon 12), le canal du palais, l'avenue (z -190 à -153), le palais (z -250 à -190) et le jardin secret, qui descend jusqu'à z -277. Toutes ces pièces sont fixes (fiche, point 3) et collées les unes aux autres. **Aucune ne peut se rapprocher de la fontaine sans être redessinée.** La première version reculait le sommet nord à -290 : le bastion (rayon 14) mordait alors le jardin secret (13 blocs). **Le sommet nord reste donc à -300.**

**Le sens de cette réduction.** Elle retire surtout du vide : les quartiers 26/27 et les bords. **La marche de la porte sud au palais garde sa longueur**, et les vues à hauteur d'yeux sur l'axe et la place changeront peu. La planche doit le montrer franchement. Raccourcir la marche demanderait de toucher l'escalier ou le croissant, deux pièces réservées, ou de reculer la porte sud (option S2, §9 question 2). Le chantier ne fait ni l'un ni l'autre.

---

## 2. Architecture

### 2.1 Quatre traitements

| Traitement | Ce qui arrive à la forme | Éléments |
|---|---|---|
| **Fixe** | Rien. Mêmes coordonnées, au bloc près. | Palais, avenue, Bassin haut, canal de l'escalier, canal du croissant, fontaine, place du croissant, arc des étals, grand escalier et ses paliers, terrasse, jardins du palais (`plan-palais.json` : parterres, labyrinthe, verger, belvédères, jardin secret), sommet nord et bastion, porte sud, barbacane et pont (`PorteSud`, `PontLevis`, `Rempart.GATE`), toute la ville qui tient dans la nouvelle enceinte (kiosque, tour du mage, atelier d'armes, cour au linge, parcelles de colonie compris). Campagne : forêt NO, roches NE, parcelle de la mine, champs, fleuve, moulin, faubourgs. |
| **Mobile** | Translation seule : même taille, même forme. La façade ne tourne que si la nouvelle rue est d'un autre côté (cas de `m3`, déclaré). | `m3` (lot des maisons à colombages), `arbre_du_mage`, les péages SO et SE (fixes « rapprochés », fiche point 3 : translation sans redessin), le groupe ouest de la campagne (parcelles de la forêt, hameau ouest, route vers le hameau ouest) et le groupe est (hameau est, route vers le hameau est). |
| **Enveloppe** | Forme recalculée à partir des murs. | Hexagone, tours d'angle (centre au nouveau coin, rayon 22 inchangé), murs intérieurs (V et palais), quartiers 26/27 et leurs allées d'accès, plateforme et sol de la plateforme, extrémités du canal du palais, bout des rues du Croissant vers les portes ouest et est, premier point des routes vers les hameaux, premier tronçon des routes SO et SE, chemins qui finissent à une poterne, bornes de génération. |
| **Retiré** | Supprimé du plan, du générateur et des documents. | `rangee_grand_rue_ouest` (`sud_rangee`) et son parvis `parvis_rangee_grand_rue_ouest`. |

Le classement « enveloppe » s'applique aux pièces **bornées par les murs par nature**. Pour celles de la liste du point 3 (quartiers 26/27, extrémités du canal du palais, bord de la plateforme), c'est **une hypothèse de travail**, listée au §9. Les routes vers les hameaux n'ont qu'un traitement (révision 2) : le groupe est translaté (mobile), et seul le premier point est recalculé sur la porte (enveloppe).

### 2.2 La nouvelle enceinte

```
hexagone 100 % : (0,-300) (245,-175) (245,80)  (0,150) (-245,80)  (-245,-175)   aire 172 725
hexagone  80 % : (0,-300) (224,-175) (140,115) (0,150) (-140,115) (-224,-175)   aire 138 460  (80,2 %)
```

Pourquoi ces sommets :
- **Sud (0, 150) inchangé** : la porte sud, la barbacane, le pont, le point d'apparition (`CiteScenario.SPAWN_Z = 138`) et les 12 constantes de `PorteSud`, `PontLevis` et `Rempart` restent tels quels.
- **Nord (0, -300) inchangé** : le bastion (rayon 14) reste à 23,5 blocs du jardin secret, et le kiosque du fond des jardins (`Jardins`, (0, -286)) garde sa place. À -290, le bastion mordait le jardin secret (révision 1, erreur relevée par la critique).
- **Coins nord (±224, -175)** : la tour d'angle (rayon 22) reste à 25,7 blocs du belvédère (seuil 24). En dessous de 224, elle le mord ; le belvédère est une pièce réservée.
- **Coins sud (±140, 115)** : c'est ce qui donne 80 % ±3 **sans qu'aucun bâtiment de la ville ne touche le mur**. Les coins de la révision 1, (±172, 80), coupaient l'atelier d'armes (3 blocs dehors), la cour au linge, le kiosque, la tour du mage et la parcelle colonie B, et l'atelier n'avait aucune place valide sans changer de taille. Une recherche sur une grille (coins sud de x 130 à 180 et de z 85 à 130, sommet nord à -300) a retenu (±140, 115). Seuls `m3`, l'arbre du mage, le contour du groupe des colombages et le bout de trois chemins sont à moins de 6 blocs du mur ou de 24 du centre d'une tour.

Points qui en découlent, à recalculer par le script et non à recopier :
- les portes ouest et est en (±189,2, -55) ;
- le V rejoint le mur latéral en (±145,2, 96,9), à l'intérieur de la tour d'angle sud (à 18,8 de son centre) : le pied du V finit dans la tour ;
- l'intersection du canal du palais avec les murs du palais ;
- les sommets intérieurs des quartiers.

Les côtés latéraux, (±224, -175) → (±140, 115), sont obliques (|tx| ≈ 0,28). C'était déjà le cas des coins de la révision 1, et aucune enceinte à 80 % ne garde des côtés verticaux sans mordre le belvédère. Conséquence sur les hourds : §2.5.

### 2.3 Le script `mod/tools/cite_imperiale/reduire_plan.py`

Python standard (`json`, `math`), sans dépendance et sans `git`.

- **Entrée.** Un **instantané versionné** du plan 100 % : `mod/tools/cite_imperiale/reference_100/` contient une copie à l'octet de `plan.json` et de chaque annexe telles qu'elles sont au commit `4b118d3e`, avec un `LISEZ-MOI.txt` d'une ligne (commit d'origine, date). Le script ne lit que ce dossier, jamais `git show` : `4b118d3e` n'est sur aucune branche distante, et l'outil doit marcher depuis un simple clone (règle du dépôt). Un test du script vérifie que l'instantané est complet (toutes les annexes listées dans `plan.json._annexes` présentes). Le script ne relit jamais le plan 80 % : il peut être relancé à volonté, et ses sorties sont toujours les mêmes.
- **Sortie.**
  - Il réécrit `plan.json` et les annexes concernées, dans le même format et avec la même indentation, pour garder des diffs lisibles. Il ajoute une clé `_reduction` (référence, enceinte, traitement) et une clé `bornes` dans `plan.json` (§2.5).
  - Il écrit `mod/docs/img/cite-reduction/rapport-reduction.txt` : l'aire avant et après, la liste des éléments par traitement, le vecteur de translation de chaque élément mobile, et pour chaque pièce fixe « forme identique, translation (0, 0) ». Il compte aussi les terrasses des quartiers qui ne peuvent plus loger une parcelle de 30 × 22 (`PX`, `PZ` de `ZonesLibres`).
- **Placements à la main.** Un dictionnaire `PLACEMENTS = {id: {"rect": …, "porte": …, "facade": …, "y": …}}` en tête de script donne la position finale des éléments mobiles de la ville. C'est le seul endroit où l'implémenteur tranche une position.
- **D'où vient le `y`.** Python ne peut pas appeler `CiteTerrain`. Règle : un élément mobile prend le `y` de l'élément qu'il remplace sur la même emprise (`m3` prend celui de la rangée retirée, qui était posée au même endroit). Sinon, la valeur est saisie à la main dans `PLACEMENTS` d'après l'export `CitePlanExport` du premier build 80 % (`build/cite-plan-effectif`), avec la source en commentaire. Dans les deux cas, `movedPlotsMeetTheirStreet` tranche après le build.
- **Enveloppes.** Les polygones sont découpés par l'hexagone 80 % rétréci d'une marge (Sutherland-Hodgman, l'hexagone étant convexe). Les marges sont celles d'aujourd'hui : 7 pour les quartiers, environ 7 au nord et 5 le long des murs du palais pour la plateforme. Les extrémités ancrées sur une tour d'angle suivent leur tour, avec le même décalage : le canal du palais passe de (∓230, -168) à (∓209, -168), à 15 blocs du coin comme avant. Les murs intérieurs du V sont coupés à leur rencontre avec le mur latéral.
- **Campagne** (hors les murs, à l'ouest et à l'est). La révision 1 translatait tout de 19 blocs. C'était faux : à z = -55, les murs rentrent de 56 blocs, et la campagne se serait éloignée du mur. Règle de la révision 2 :
  - **Groupe ouest** (parcelles de la forêt, hameau ouest, route vers le hameau ouest) et **groupe est** (hameau est, route vers le hameau est) : chaque groupe est translaté en x, d'un seul bloc, de la **plus petite** avancée du mur sur la plage de z du groupe. Ainsi, aucun écart au mur ne diminue, et les écarts internes au groupe restent ceux d'aujourd'hui. Valeurs attendues : 32,6 vers l'est pour l'ouest (avancée du mur à z = -135), 39,8 vers l'ouest pour l'est (avancée à z = -110).
  - **Premier point des routes vers les hameaux** : recalé sur la porte recalculée (±189,2, -55). La route part donc de la porte, sans bout de campagne sans chemin. Le **dernier point des rues du Croissant** vers les portes ouest et est est recalé au même endroit : la rue et la route se touchent dans la porte, et `CiteWalls` y perce le mur.
  - **Routes SO et SE** : voir §2.4 (poternes).
  - **Inchangés** : forêt NO, roches NE, parcelle de la mine (au nord, où le mur avance de 0 à 21 blocs), champs, fleuve, moulin, faubourgs, pont de la porte.
  - Le rapport du script donne, pour chaque élément de campagne, l'écart au mur avant et après.
- **Option `--verifier`.** Elle ne fait que recalculer et comparer. Son code de sortie vaut 1 si les JSON du dépôt diffèrent de ce que le script produirait. C'est la preuve que le plan livré est bien celui du script.

`plan-circulation.json` passe par le même script. `hub`, chemins, places, ponts et dégagés y reçoivent le même traitement. Le hub ne change pas, puisque le centre est fixe. Les chemins qui finissent sur un mur ou une poterne sont recalés (§2.4). Les portes des quartiers sont rentrées à au moins 10 blocs du mur ; une allée d'accès dont la terrasse ne peut plus loger de parcelle finit sur la terrasse gardée la plus proche, et le rapport le dit.

### 2.4 Les conflits à résoudre

Mesurés sur les emprises effectives (après les `deplace` de B1), en distance signée à l'axe du nouveau mur (positive dedans). Seuils : 6 blocs de l'axe du rempart, 24 du centre d'une tour.

| Élément | Mesure | Proposition (à affiner sous le contrôleur) |
|---|---|---|
| `maisons_a_colombages_ouest`, lot `m3` [-133,91,-123,103] | 10,7 du mur, mais **14,6 du centre de la tour SO** | Il passe sur l'emprise de la rangée retirée : [-56,62,-46,74], 60 blocs du mur. **Sa façade passe du nord à l'ouest**, pour donner sur `diagonale_so` comme la rangée : à cet endroit, la seule rue est à l'ouest. C'est la seule entorse à « même façade » ; `MaisonColombages` prend déjà la façade en paramètre (m1 est, m2 sud). `m3` devient un lot autonome. |
| Contour du groupe `maisons_a_colombages_ouest` | 4,0 du mur | Réduit à la boîte de `m1` + `m2` ([-124,77,-98,89]), qui ne sont pas en conflit. |
| `boucle_des_colombages` | 7,8 du mur, 12,3 de la tour | Elle ne dessert plus que `m2`. Tracé raccourci qui finit sur `diagonale_so` ou `venelle_des_colombages` sans passer par l'ancien `m3`. |
| `arbre_du_mage` (décor) | 9,3 du mur, **21 de la tour SE** | Il va dans le pré au nord du pigeonnier, ou sur le reste du dégagé de l'ancienne rangée, au choix de l'implémenteur, sans aucun chemin dessus. |
| `diagonale_so` (fin) et poterne SO | Fin à 3,5 du mur et 11,6 de la tour | La poterne SO va en **(-95, 126,25)**, sur le mur SO, à 37 blocs de la tour. Fin de `diagonale_so` : … (-64, 92), (-100, 107), (-96, 126). |
| Route SO et péage SO | Le péage [-150,118,-135,130] est dans la nouvelle tour SO | Le premier tronçon de la Route SO, (-125, 112) → (-140, 135), et le péage sont translatés **ensemble** du vecteur v = poterne neuve − poterne ancienne = (30, 14,25). Le péage passe en [-120,132,25,-105,144,25] (8,5 blocs dehors, 26,4 du centre de la tour) et la route devient (-95, 126,25), (-110, 149,25), puis rejoint son tracé d'aujourd'hui en (-185, 250). **La route passe devant le péage exactement comme aujourd'hui** (même position relative, barrière en travers) : le script le vérifie (la route coupe le même côté du rectangle). |
| `liaison_route_se` et poterne SE | Fin à 4,7 du mur ; le coude (128, 102) est à 17,7 de la tour SE | Symétrique : poterne SE en (95, 126,25), péage SE en [105,132,25,120,144,25], Route SE (95, 126,25), (110, 149,25), (185, 255)… La liaison devient la suite de `diagonale_se` : (102, 104), (100, 118), (95, 126,25). Le détour (94, 75) → (128, 75) → (128, 102), qui contournait la tour du mage et l'arbre, n'a plus d'objet et sort. |
| Quartiers 26/27 : portes et allées d'accès basses | Jusqu'à 15 blocs dehors | Portes rentrées. Les allées suivent (§2.3). |

**Ce qui ne bouge plus** par rapport à la révision 1 : le kiosque, la tour du mage, l'atelier d'armes, la cour au linge et la parcelle colonie B restent à leur place. Ils sont tous à plus de 6 blocs du nouveau mur. La critique a montré que l'atelier et la cour n'avaient pas de place valide avec l'ancienne enceinte ; la nouvelle évite la question.

L'espace libéré par la rangée (x -59…-46, z 62…90, 13 × 28) accueille `m3` au nord. Le reste devient le dégagé `place_de_l_ancienne_rangee`, pavé, qui sert de respiration sur `diagonale_so`. C'est ce que permet la fiche (point 4).

### 2.5 Le générateur Java

**Une seule source pour les bornes.** Une classe `cite/CiteBounds.java` porte `MIN_X`, `MAX_X`, `MIN_Z` et `MAX_Z`. Elle les lit dans la clé `bornes` de `plan.json`, que le script calcule comme la boîte de la campagne plus les marges d'aujourd'hui. `CiteGenerator`, `CiteClearance` et `rues/Rues.java`, qui dupliquent tous trois `-520/560/-440/470`, s'y réfèrent. Comme la forêt NO, les roches NE et les champs ne bougent pas, **les valeurs restent -520, 560, -440, 470** : elles « suivent la nouvelle taille » au sens où elles sont dérivées du plan, mais la campagne qui les fixe ne rétrécit pas (§9, question 9). Un test vérifie que la campagne du plan tient dans ces bornes, avec le `FADE` de 140 blocs.

**Constantes à dériver de l'enceinte** (lue dans `CitePlan`), au lieu de les écrire en dur :

| Fichier | Aujourd'hui | Demain |
|---|---|---|
| `CiteTerrain.cityBase` (l. 229) | `Math.abs(x) / 245` | `Math.abs(x) / plan.halfWidth()` (max \|x\| de l'hexagone, soit 224) |
| `decor/Verdure` | `X0..Z1 = ±252, -302..152` | Boîte de l'hexagone + 7 (en x) et + 2 (en z), comme aujourd'hui |
| `decor/Ceinture` | `X0..Z1 = ±330, -380..230` | Boîte de l'hexagone + 85 en x, z0 = sommet nord − 80, z1 inchangé à 230 |
| `palais/Jardins.backBand`, `rearPromenade` | Ligne `-280 + \|x\| × 102/205`, bornes 212 et 205, haie à t = 11..12, kiosque en (0, -286) | Voir ci-dessous |
| `murailles/Courtines` (l. 100) | Hourds seulement si `\|tx\| < 0,05 ou \|tz\| < 0,05` | Voir ci-dessous |
| `CiteTerrain.cityBase` | `160/150`, `125`, `175` en z | **Inchangés** : ils décrivent la pente porte sud → fontaine → palais, qui ne bouge pas |
| `palais/Canaux.BASSIN_Z`, `GrandEscalier`, `PorteSud`, `PontLevis`, `Rempart.GATE` | Fixes | **Inchangés** (chaîne fixe et porte sud) |

**La promenade arrière des jardins (`Jardins`).** La bande entre la plateforme et le rempart nord est calée en dur sur l'ancien bord de plateforme. Demain :
- le bord de la bande est le bord nord **de la plateforme enveloppée** (lu dans le plan), et non plus la ligne `-280 + |x| × 102/205` ;
- la haie, « contre le mur », est posée à **8 à 9 blocs de l'axe du rempart** (ce que donnait t = 11..12 au centre), et non plus à un rang fixe depuis la plateforme ;
- les lampes (t = 5) et les bancs (t = 9) restent comptés depuis le bord de la plateforme, mais ne sont posés que si la case est à plus de 10 blocs de l'axe du rempart. Vers les coins, où la bande s'amincit (de 20 blocs au centre à moins de 8 près des tours), il n'y a plus que la haie ;
- le kiosque du fond reste en (0, -286), puisque le sommet nord et le bastion ne bougent pas. Un test vérifie qu'il est bien posé : aujourd'hui, `x.room` l'omet en silence s'il n'a pas la place.

**Les hourds (`Courtines`).** Les hourds ne vont aujourd'hui que sur un mur parallèle à un axe, c'est-à-dire sur les deux murs latéraux, verticaux en 100 %. Dans l'enceinte 80 %, aucun mur n'est droit, et tous les hourds disparaîtraient sans qu'un test le signale. La planche attribuerait cette perte à la réduction. Demain, le critère n'est plus la pente mais **le rôle** : un mur extérieur reçoit des hourds s'il relie deux tours d'angle (les deux côtés latéraux). Sur l'hexagone 100 %, ce critère choisit exactement les mêmes murs, et donc les mêmes hourds. La pose sur un mur en escalier est à regarder de près : une vue « hourd du mur ouest » est ajoutée au comparatif, et la question est posée à Duncan (§9, question 10).

**Audit des valeurs résiduelles.** `mod/tools/cite_imperiale/audit_reduction.py` passe sur `mod/src/main/java/.../cite/**` et `mod/src/test/java/.../cite/**`. Il recherche les littéraux de l'ancienne enceinte et des pièces calées sur elle : 245, -245, 252, 302, 238, 330, 380, 230 au sens du canal, **280, 205, 212, 102 (Jardins)**, (±150, 107), (±250, -55), (±245, -55), (±125, 112), (±172, 80) et les coordonnées de vue `232`, `236`, `258`, `266` de `MurailleVueTest`. Il échoue si l'un d'eux reste sans le commentaire `// reduction: inchangé, <raison>`. Ce marqueur ne vaut que pour une constante qui ne dépend pas de l'enceinte (par exemple `TourDuMage`, où 245 est un angle, ou `CiteBounds`, dont les valeurs viennent du plan). 520 et 560 restent cherchés, mais seulement hors de `CiteBounds` et de son test.

**Tests qui portent des coordonnées de mur ou des comptes :**
- `CitePreviewTest` (l. 64 et 69, colonnes en x ±245 ; l. 77-80, x0 = -520, w = 1080/1081) ;
- `CiteStructuresTest.drawTheCity` (l. 143-146, même cadre) ;
- `CiteWallsOpeningsTest` (l. 108, coin (-245, 80)) ;
- `MurailleVueTest` (l. 82 à 91 et 118-123 : coupes en x 232…266 et vue « est-hourd » en x 236-258, qui ne montreraient plus que la campagne) ;
- `CiteCirculationTest.movedPlotsHaveTheirNewShapeAndHeight` (l. 137-140 : 14 `deplace` et 23 `deplace` null ; `rangee_grand_rue_ouest` est l'un des null, `m3` et les péages changent le compte) et l. 193-194 (rangée).

Les coordonnées sont lues dans `plan.hexagon` (coin, portes, murs) et dans `CiteBounds` ; les comptes sont recalculés sur le plan livré.

`CiteWalls`, `Rempart` et `Tour` lisent déjà l'hexagone, les tours et les murs intérieurs dans `CitePlan`, et les portes ouest et est se trouvent là où les routes croisent le mur. Ils ne demandent pas de changement de code. `Courtines` et `Jardins`, eux, en demandent (ci-dessus). `ZonesLibres` pose ses maisons dans les polygones des quartiers. Il s'adapte seul, mais le nombre de maisons posées baissera ; on le relève dans le rapport.

### 2.6 Le contrôleur : contrôle C11

Dans `check_plan_logique.py`, le contrôle `ctrl11_enceinte` vérifie que chaque bâtiment, lot, place, dégagé et chemin de l'intérieur ne pose aucune case sur l'emprise réelle du rempart. Il fait exception pour :
- la porte sud et la barbacane ;
- les poternes déclarées ;
- les ponts.

**L'emprise du rempart est celle du Java**, pas la bande de 4 d'aujourd'hui (`WALL_WIDTH = 4`, alors que `Rempart` a `OUTER = 6`) :
- en mode JSON, le contrôleur reconstruit l'emprise avec les mesures de `Rempart` : épaisseur réelle, tours d'angle (rayon 22), **bastion nord (rayon 14)**, jonctions (rayon 8) et flancs (rayon 6). Les constantes sont recopiées avec, en commentaire, le fichier et la ligne Java d'origine ;
- en mode `--res build/cite-plan-effectif`, il lit l'emprise exportée par `CitePlanExport` (fichier `murs.json`, à ajouter à l'export), ce qui sert de juge de paix : un test compare les deux emprises et échoue si l'écart dépasse une case.

Il vérifie aussi qu'aucun élément dont le centre est dans l'enceinte ne déborde hors de l'hexagone. Une erreur vaut **C11**.

Tests à ajouter dans `test_check_plan_logique.py` :
- un bâtiment poussé de 3 blocs sur le rempart donne une erreur C11 ;
- un bâtiment posé contre le sommet nord, dans le bastion mais hors de la bande, donne une erreur C11 ;
- le plan livré en donne 0.

Aujourd'hui, C9 ne regarde que les recouvrements entre bâtiments, et rien ne vérifiait qu'un bâtiment restait dans les murs. C'était sans risque tant que l'enceinte ne bougeait pas, ce qui n'est plus le cas.

### 2.7 Retrait de la rangée

- **Plan :**
  - l'entrée `rangee_grand_rue_ouest` sort de `plan-boutiques.json` ;
  - son bloc `batiments` et son dégagé `parvis_rangee_grand_rue_ouest` sortent de `plan-circulation.json`.
- **Générateur :**
  - l'enregistrement `Rangee.ID` sort de `sud/Sud.java` ;
  - `Rangee.lane()`, que seule `Ruelle` utilise, est déplacé dans `Ruelle` ;
  - `Rangee.java` est supprimé, avec ses échantillons de `CitePreviewTest` s'il y en a.
- **Tests :** `CiteCirculationTest` (l. 137-140 et 193-194) et `test_check_plan_logique.py`. Le compte des lots passe de 25 à 21, et `m3` y est un lot autonome. Les comptes de `deplace` sont recalculés sur le plan livré.
- **Documents :**
  - `cite-imperiale-plan-logique.md` : lignes des §1.5, §1.6, §5.3 et §8.1, avec un nouveau §11 ;
  - `cite-imperiale-concepts.md`, question 5 ;
  - `passation-cite-b1.md` (toit de la rangée) ;
  - les légendes de `render_plan_logique.py`.
- **Ce qui reste.** Les mentions **historiques** restent dans les comptes rendus datés (§10 du plan logique, rapport B1), avec une note « retirée le 2026-12-07 ».

**Une seule rangée existe dans les données.** La fiche parle de « deux rangées » : celle de la Grand-rue ouest et celle du sud-ouest `[-59,62,-46,90]`. Or c'est **le même élément** : son id est `rangee_grand_rue_ouest` et son nom « Rangée de boutiques de la rue du Sud-Ouest ». Aucun autre `sud_rangee` n'est posé, ni par le JSON ni par le Java. Les trois ruelles sont des chemins depuis B1 et restent en place. On le signale au §9 (question 4).

### 2.8 Un seul vendeur de chevaux

C'est `SudShops` qui fait foi pour **les noms et les prix** (Bai, Alezan, Pie, Noir de jais, Étalon de parade). La fiche ne parle que des noms et des prix ; or `Stables` fait aussi des choses que `SudShops.Stable` ne fait pas (critique). **On ne les perd pas en silence : on les porte dans `SudShops.Stable`**, puisqu'elles existent et marchent aujourd'hui. Ce n'est pas une spécification nouvelle, et la question est posée à Duncan (§9, question 7).

- **Porté de `Stables` (l. 110-150) dans `SudShops.Stable` :**
  - l'apparition sûre : chercher une case libre sur sol solide (`noCollision`) autour du vendeur, au lieu de x + 1,5 du joueur à sa hauteur, qui peut tomber dans un comptoir ou une stalle ;
  - l'armure d'or de l'étalon de parade ;
  - les marques de robe (`marks`) ;
  - le nom « <cheval> de <joueur> » et le propriétaire ;
  - les refus « trop loin » et « prix périmé », en plus du refus au-delà de `MAX_HORSES`.
- **Ce qui part :**
  - `services/Stables.java` ;
  - l'entrée `"palefrenier", new Stables()` de `services/Services.java` (l. 47) ;
  - `data/interregne/cite_services/chevaux.json` ;
  - `ServiceData.parseHorses` et `ServiceData.horses()`, avec leur ligne de journal.
- **`Robes` :** `COATS` reste la liste des textures (roncin, alezan, palefroi, destrier, parade), associée **par rang** aux `SudShops.HORSES`, comme `SudShops.spawn` le fait déjà. On corrige la javadoc, qui dit « ids de chevaux.json ».
- **Client :** dans `client/cite/ServiceScreen.java`, les cas `ecuries` (faux état UiShot) et `palefrenier` (action `BUY_HORSE`) sortent si plus rien ne les ouvre. `UiScenarios` suit.
- **Tests (`dev/gametest/ServicesTests.java`) :**
  - `serviceDataLoadsWithoutWarnings` (l. 139) : la ligne « 5 chevaux » lit `SudShops.HORSES` ;
  - `paradeHorseBeatsTheOthersOnEveryNumber` (l. 147) : passe sur `SudShops.HORSES` (`HorseSpec`) ;
  - `stablesGiveATamedSaddledNamedHorseForItsPrice`, `paradeHorseWearsItsLookAndItsGold` et `stablesSellNothingToAPoorOrDistantOrStaleBuyer` (l. 396-470) : passent sur `SudShops.Stable`, **après** le portage ci-dessus ;
  - nouveau GameTest `onlyOneHorseVendor` : `Services.BY_VENDOR` ne contient plus `palefrenier`, et le comportement enregistré sous `palefrenier` est celui de `SudShops` ;
  - `RobesTest` suit.
- **Preuve :** le GameTest `onlyOneHorseVendor`. Le grep de la révision 1 ne prouvait rien : `Services` enregistre ses vendeurs par une boucle sur `BY_VENDOR`, sans le littéral.

**Hors périmètre, signalé :** `forgeron` est enregistré deux fois de la même façon (`Services.Forge` et `SudShops.Smith`), et le dernier enregistré gagne (`ShopBehaviour` est une `HashMap`). §9, question 11.

Rien ne change pour le monde `Cite_test` : son PNJ porte la clé `palefrenier`, et il prend le comportement `SudShops`, qui gagnait déjà une fois sur deux.

### 2.9 L'étoile à 8 branches

**Le modèle.** Dans `art/cite-kit/bbmodel/devanture_enchanteur.bbmodel`, les cubes `etoile_0` à `etoile_4` (5 branches, angles arrondis par B1) sont remplacés par 4 barres qui passent par le même centre (8, 21,4, 5) :
- une verticale et une horizontale, longues, à 0° ;
- deux diagonales, plus courtes, à ±45° autour de z.

Ces deux angles sont permis en 1.21.1 : il n'y a donc plus aucun arrondi. Le cube `etoile_coeur` et les éclats restent.

**La fabrication.** Le modèle est fait dans **Blockbench par son MCP** (`risky_eval`), comme en B1. Format `java_block`, cible 1.9-1.21.5. L'export va dans `mod/src/main/resources/assets/interregne/models/block/devanture_enchanteur.json` du **worktree**.
- `kb.js` garde `KB.ROOT` en dur sur `mc-cite-blockbench`, une règle du dépôt non respectée (rapport B1, point 8). L'export se fait donc en donnant le chemin du worktree de façon explicite. Le chemin de `kb.js` n'est pas corrigé dans ce chantier : c'est un autre sujet, qu'on signale.
- Si le MCP ne répond pas, on n'a aucun repli par script : on l'écrit dans « questions ».

**La preuve.** `KitResourcesTest.kitModelsLoadIn1211` doit être vert, et une capture en jeu de près de la devanture doit être prise dans `Cite_test_80`. **Cette vue n'est pas dans le comparatif** : le modèle est une ressource du mod, et le client du worktree montrerait l'étoile à 8 branches dans les deux mondes (§2.11).

### 2.10 Le monde `Cite_test_80`

Le script `mod/tools/cite_test_world.sh <nom>` prend désormais **un nom obligatoire** et n'en a aucun par défaut. Ainsi, un appel sans argument ne peut plus régénérer `Cite_test` par erreur.
- **Garde-fous sur le nom**, avant tout `rm -rf "$SERVER/$NOM"` : il refuse un nom vide, un nom qui ne respecte pas `^[A-Za-z0-9_]+$` (donc tout `/`, `..` ou espace), et le nom `Cite_test` sans `--ecraser-cite-test` explicite. Cette option sert de garde-fou ; elle n'est pas utilisée dans ce chantier.
- `level-name` et `motd` prennent le nom donné. Le dossier serveur et le rangement dans `saves-old` portent ce nom.
- `server.properties` est sauvegardé au début et rétabli à la fin, même en cas d'échec (`trap`). Cela répond au point 17 du rapport B1 : les autres scénarios ne tournent plus sur le monde plat.
- `CiteScenario` ne dépend pas du nom.

Ensuite :
- on lance `./gradlew publishSave -Psave="Cite_test_80"` depuis le worktree ;
- on commite `mod/env/saves.json`. **Le diff ne doit montrer qu'un bloc ajouté** : l'entrée `Cite_test` (url, sha256, taille) reste identique à l'octet près ;
- `./gradlew syncEnv` puis `checkEnv` dans le worktree doivent installer les deux mondes dans `run/client/saves/`.

Le monde 80 % est généré après le retrait de la borne (`7c90fa74`). **La borne du pied d'escalier est donc absente de `Cite_test_80` et reste dans `Cite_test`**, qu'on ne republie pas (§9, question 6).

### 2.11 Le comparatif

**On ne travaille que sur des copies jetables.** Ouvrir un monde dans le client réécrit `level.dat` et les données du joueur. Les captures se font donc sur `run/client/saves/_cmp_100` (copie de `Cite_test`) et `_cmp_80` (copie de `Cite_test_80`), supprimées à la fin. La méthode RouteShot est celle de B1 (`docs/oneshot/cite-b1-conception.md`, `mod/docs/oneshot/cite-b1-poses.txt`), avec 3 poses de chauffe à jeter.

**Les poses.** Elles sont écrites dans `mod/docs/oneshot/cite-reduction-poses.txt`, une liste par monde. Le centre ne bouge pas : la plupart des poses sont donc **identiques dans les deux mondes**, et les hauteurs y sont relues séparément.

| Vue (fiche, point 8) | Pose |
|---|---|
| Porte sud | `porte_sud_depuis_barbacane` et `axe_sud_1_z128` de B1 |
| Axe jusqu'à la fontaine | `axe_sud_2` à `axe_sud_6` de B1 |
| Place | `place_sud`, `place_est` et `place_ouest` de B1. Les deux dernières montent légèrement en pitch pour qu'on voie le rempart, plus proche en 80 %. |
| Montée au palais | `escalier_1_pied`, `escalier_3_palier_C` et `escalier_6_haut` de B1 |
| Emplacement de la rangée | Nouvelle pose sur `diagonale_so`, en (-40, 76), regard vers l'ouest. Le 100 % montre la rangée, le 80 % la maison `m3` et le dégagé. |
| Écuries | Nouvelle pose sur l'axe, en (2, 112), regard vers l'ouest |
| ~~Devanture de l'enchanteur~~ | **Retirée du comparatif** : le client du worktree montre l'étoile à 8 branches dans les deux mondes. La preuve du critère 6 est la capture de près dans `Cite_test_80` seul, légendée comme telle. |
| **En plus** : les coins qui changent | Coin SO (poterne, péage, mur), coin SE (atelier, poterne), quartier 26 vu depuis le palier B, et **hourd du mur ouest** de près (§2.5) : c'est là que la différence se voit. |

**La vue du ciel.** Une capture à 180 blocs d'altitude est voilée par le brouillard (rapport B1, §4). À la place, on ajoute le scénario serveur `citemap` à `dev/ScenarioRunner`. Pour chaque colonne d'une boîte donnée autour de (3000, 0), il lit le bloc le plus haut et sa `MapColor`, ombrée selon la hauteur comme une carte vanilla. Il écrit un PNG à **1 pixel par bloc**, dans `run/server/scenario/cite-map.png`.
- **Même cadre pour les deux mondes.** La boîte est passée en argument par `cite_map.sh`, et c'est **la même** pour les deux : les bornes 100 % (-520…560, -440…470). Ainsi, aucune carte ne coupe sa propre campagne, et les deux images ont le même nombre de pixels.
- **Par morceaux, sur plusieurs ticks.** La boîte fait environ 1 080 × 910 colonnes, soit environ 3 800 chunks. Le scénario les traite par rangées de chunks (une rangée par tick, ou un budget de quelques dizaines de chunks par tick), en relâchant les tickets de chargement au fur et à mesure. Rien n'est fait dans un seul tick : le watchdog ne se déclenche pas, et la mémoire reste bornée (`runServer` n'a pas de `-Xmx`).
- **Par précaution**, `cite_map.sh` écrit aussi `max-tick-time=-1` dans `server.properties` pendant le passage, et rétablit le fichier à la fin (`trap`).

Le script `mod/tools/cite_map.sh <monde>` fait tout le passage, avec les mêmes garde-fous de nom que `cite_test_world.sh` :
1. il copie le monde dans `run/server/_carte_<monde>` ;
2. il lance le scénario ;
3. il range l'image dans `mod/docs/img/cite-reduction/ciel_<monde>.png` ;
4. il supprime la copie et rétablit `server.properties`.

**Pourquoi pas `CiteStructuresTest.drawTheCity`** (suggestion de la critique) : ce test dessine le **modèle** du code présent dans le worktree. Il ne peut pas dessiner la version 100 % sans son code, et il ne montre pas ce que contient le monde. La carte du serveur lit les deux mondes tels qu'ils sont. `drawTheCity` reste utile pour l'implémenteur, comme contrôle rapide du plan 80 %, sans client.

**La planche.** `mod/tools/cite_imperiale/planche_comparatif.py` (PIL, déjà présent) écrit `mod/docs/img/cite-reduction/planche.png` :
- une ligne par vue, « 100 % » à gauche et « 80 % » à droite, chaque ligne légendée ;
- en bas, les deux cartes du ciel côte à côte, à la même échelle, avec une barre de 50 blocs et le contour de l'hexagone 100 % en pointillé sur la carte 80 % ;
- en légende de la ligne du pied d'escalier : « borne présente seulement dans le 100 % » (§2.10).

La planche est **une image**, pas un document à lire (mémoire `feedback-no-md-to-read`). Le rapport final la décrit dans le chat.

---

## 3. Fichiers touchés

| Fichier | Changement |
|---|---|
| `mod/tools/cite_imperiale/reduire_plan.py` | **Nouveau.** Transformation 100 % → 80 %, placements, `--verifier`, rapport |
| `mod/tools/cite_imperiale/reference_100/` | **Nouveau.** Instantané du plan 100 % (copie de `4b118d3e`) |
| `mod/tools/cite_imperiale/audit_reduction.py` | **Nouveau.** Audit des littéraux de l'ancienne enceinte |
| `mod/tools/cite_imperiale/planche_comparatif.py` | **Nouveau.** La planche |
| `mod/tools/cite_imperiale/check_plan_logique.py`, `test_check_plan_logique.py` | C11 (emprise réelle du rempart), compte des lots (21) |
| `mod/tools/cite_imperiale/render_plan_logique.py` | Légendes (rangée retirée) ; rendu refait sur le plan 80 % |
| `mod/src/main/resources/interregne/cite_imperiale/plan.json`, `plan-palais.json`, `plan-boutiques.json`, `plan-decor.json`, `plan-vie.json`, `plan-rues.json`, `plan-circulation.json` | Réécrits par le script |
| `cite/CiteBounds.java` | **Nouveau.** Bornes de génération, lues dans le plan |
| `cite/CiteGenerator.java`, `CiteClearance.java`, `rues/Rues.java` | Bornes lues dans `CiteBounds` |
| `cite/CitePlan.java` | `halfWidth()`, boîte de l'hexagone, `bornes` |
| `cite/CiteTerrain.java`, `decor/Verdure.java`, `decor/Ceinture.java` | Constantes dérivées de l'enceinte |
| `cite/palais/Jardins.java` | Promenade arrière dérivée de la plateforme et du rempart |
| `cite/murailles/Courtines.java` | Hourds sur les murs latéraux (critère de rôle) |
| `cite/sud/Sud.java`, `sud/Ruelle.java`, `sud/Rangee.java` (supprimé) | Retrait de la rangée |
| `cite/maisons/QuartierMaisons.java` | Seulement si le lot `m3` autonome l'exige (un groupe à un seul lot) |
| `cite/sud/SudShops.java` | Portage des comportements de `Stables` |
| `cite/services/Services.java`, `Stables.java` (supprimé), `ServiceData.java`, `Robes.java`, `data/.../cite_services/chevaux.json` (supprimé) | Un seul vendeur |
| `client/cite/ServiceScreen.java`, `client/dev/UiScenarios.java` | Cas des écuries |
| `dev/gametest/ServicesTests.java`, `RobesTest` | Suivent, plus `onlyOneHorseVendor` |
| Tests `CiteCirculationTest`, `CitePreviewTest`, `CiteStructuresTest`, `CiteWallsOpeningsTest`, `MurailleVueTest`, nouveaux `CiteBoundsTest` et `CourtinesTest` | Suivent |
| `dev/CitePlanExport` (ou là où vit l'export) | Ajout de `murs.json` (emprise réelle du rempart) |
| `dev/ScenarioRunner.java` + nouveau `dev/CiteMapScenario.java` | Carte vue du ciel, par morceaux |
| `art/cite-kit/bbmodel/devanture_enchanteur.bbmodel`, `assets/.../models/block/devanture_enchanteur.json` | Étoile à 8 branches (Blockbench) |
| `mod/tools/cite_test_world.sh`, nouveau `mod/tools/cite_map.sh` | Nom en paramètre et vérifié, `server.properties` rétabli |
| `mod/env/saves.json` | Ajout de `Cite_test_80` |
| `mod/docs/cite-imperiale-plan-logique.md` (§11 neuf), `cite-imperiale-concepts.md`, `passation-cite-b1.md`, nouvelle `mod/docs/passation-cite-reduction.md`, `mod/docs/oneshot/cite-reduction-poses.txt`, `mod/docs/img/cite-reduction/` | Documents et preuves |

---

## 4. Points d'extension

- **`reduire_plan.py` est paramétré par l'enceinte et `PLACEMENTS`.** Si Duncan veut 85 % ou 75 %, il suffit de changer les quatre sommets, de relancer le script et le contrôleur, puis de régénérer.
- **L'option S2**, une porte sud reculée pour raccourcir la marche, se brancherait sur ce même script, avec une translation de la porte, de la barbacane et du pont. Il faudrait alors convertir en dérivées les constantes de `PorteSud`, `PontLevis`, `Rempart.GATE` et `CiteScenario.SPAWN_Z`, qu'on laisse en dur tant qu'elles ne bougent pas. On ne l'implémente pas.
- **`citemap`** servira à toute future comparaison de génération : B2, ou les colonies.

---

## 5. Risques

| Risque | Parade |
|---|---|
| `CiteTerrain` : passer de `/245` à `/224` relève le sol de la ville de quelques dixièmes de bloc. Un arrondi peut alors changer une marche, une rampe (`rampToSquare`) ou une hauteur de parcelle. | `pathsClear`, `doorsReachPath`, `CiteAxeSudTest`, `PiedEscalierTest` et le marcheur le voient. Si un défaut apparaît, la parade est de normaliser la pente latérale par une constante de forme qui vaut 245 au même endroit, ce qui garde la ville identique. Le choix est à noter dans le §11. |
| Les quartiers 26/27 perdent 45 %. La terrasse Y78 n'en garde que 21 % et peut ne plus loger aucune parcelle de 30 × 22. | Le rapport du script compte les maisons posées avant et après et nomme les terrasses vides. Rien n'est forcé. C'est dans la question 1. |
| Le mur SO et le mur SE changent d'angle près de la porte sud (pente 0,25 au lieu de 0,29). Les jonctions de `PorteSud`/`Rempart.GATE` pourraient supposer l'ancien angle. | Capture `porte_sud_depuis_barbacane` dans les deux mondes ; `CiteAxeSudTest`. Si la jonction casse, c'est signalé, pas redessiné (pièce fixe). |
| Hourds sur un mur en escalier : rendu possiblement moins net qu'en ligne droite. | Vue de près dans le comparatif, question 10. |
| Les poternes déplacées. Le perçage du rempart suit la rue (Q10 de B1). | Le péage et le premier tronçon de route sont translatés ensemble, et le script vérifie que la route coupe le péage du même côté qu'avant. Le contrôle 2 (impasses) et C11 voient le reste. |
| Un élément mobile déplacé change de hauteur de terrain (`y` des emprises, entorse 5 du §7 du plan). | Règle du `y` au §2.3. `movedPlotsMeetTheirStreet` le vérifie. |
| Modifier `Cite_test` par mégarde : captures, carte, script du monde. | Uniquement des copies `_cmp_*` et `_carte_*`. Les deux scripts refusent `Cite_test` et tout nom hors `[A-Za-z0-9_]`. `git diff mod/env/saves.json` ne montre qu'un ajout. On vérifie aussi que le `sha256` du zip `Cite_test` déjà téléchargé n'a pas changé. |
| La carte du ciel : 3 800 chunks à lire. | Traitement par rangées de chunks sur plusieurs ticks, `max-tick-time=-1` pendant le passage, tickets relâchés (§2.11). |
| Gradle et clients en parallèle : en B1, des tests ont échoué pour cette raison. | Toutes les tâches lourdes passent par `heavy.sh`, une à la fois, dans l'ordre du §7. Un seul agent écrit à la fois dans le même fichier. |
| Blockbench MCP absent. | On le dit dans « questions », sans repli par script (fiche, point 6). |
| L'écart avec la fiche : celle-ci annonçait environ 440 × 400 blocs, et l'enceinte proposée fait 448 × 450. | Le critère mesuré est l'aire (80 % ±3), et elle est tenue. La profondeur ne peut pas descendre sans redessiner une pièce fixe (§1). On l'écrit dans le §11 et le rapport. |

---

## 6. Comment chaque critère de « fini » sera prouvé

| # | Critère | Preuve |
|---|---|---|
| 1 | Enceinte et plan réduits, aire à 80 % ±3 | `python mod/tools/cite_imperiale/reduire_plan.py --verifier` : aire 100 % (lue dans `reference_100/`) et aire 80 %, ratio entre 0,77 et 0,83, code de sortie 0, JSON du dépôt identiques à la sortie du script. `audit_reduction.py` : zéro littéral restant sans justification. Bornes : `CiteBounds` et son test. |
| 2 | Le plan reste la loi | `check_plan_logique.py --variante toutes` à **0 erreur** sur le JSON, puis sur le plan généré (`--res build/cite-plan-effectif`, export `CitePlanExport` du jour, emprise réelle des murs comprise) ; C11 compris. JUnit : `pathsClear`, `doorsReachPath`, `movedPlotsMeetTheirStreet`, `roofsClosed`, `CiteCirculationTest` (dont `movedPlotsHaveTheirNewShapeAndHeight`), `CiteAxeSudTest`, `PiedEscalierTest`, `CourtinesTest`, test du kiosque des jardins, marcheur (`SceneWalker`) porte sud → palais. Recouvrements : C9. Débords hors de l'enceinte : C11. |
| 3 | Le fixe reste fixe | Rapport du script : liste des pièces fixes, avec « forme identique, translation (0, 0) » pour chacune. Le contrôle 7 du contrôleur est inchangé. Les pièces de la liste de la fiche que le script a recalculées (enveloppes) ou translatées (péages) figurent au §9 et dans le rapport. |
| 4 | Rangée retirée | `grep -rn "rangee_grand_rue_ouest\|sud_rangee\|Rangee\b"` : aucun résultat dans `plan*.json`, `cite/**/*.java` et les tests. Dans les documents, seules restent les mentions historiques datées. Capture de l'emplacement dans les deux mondes. |
| 5 | Un seul vendeur de chevaux | Les fichiers `chevaux.json` et `Stables.java` n'existent plus. GameTest `onlyOneHorseVendor` vert. GameTests des écuries verts sur `SudShops.Stable` (dont armure d'or et refus), `RobesTest` vert. |
| 6 | Étoile à 8 branches | Diff du `.bbmodel` (4 barres, angles 0 et ±45). Export dans `assets/`. `kitModelsLoadIn1211` vert. Capture de près dans `Cite_test_80` seul, et aucun « Failed to load model » dans le `latest.log` du client de captures. |
| 7 | `Cite_test_80` généré et publié | `done.txt` du scénario en `PASS génération terminée sans échec`. `publishSave` réussi. `git diff mod/env/saves.json` ne montre qu'un bloc ajouté. Après `syncEnv`, `run/client/saves/Cite_test` et `Cite_test_80` sont présents tous les deux, et `checkEnv` ne signale aucun `PROBLÈME`. |
| 8 | Comparatif | `mod/docs/img/cite-reduction/` contient les captures 100 % et 80 % de chaque pose, `ciel_Cite_test.png` et `ciel_Cite_test_80.png` (même boîte, même taille en pixels, vérifié par le script de la planche) et `planche.png`. Visite décrite dans `passation-cite-reduction.md` et dans le rapport. |
| 9 | Tout est vert | `./gradlew build`, `test` (JUnit), `runGameTestServer` (« All N required tests passed »), `checkEnv` sans `PROBLÈME`, tous lancés **après le dernier commit de code**. Heures en UTC dans le §11 et le rapport. Passation écrite. **Rien n'est testé en jeu par un humain**, et le rapport le dit. |

---

## 7. Ordre de travail

Une tâche lourde à la fois, par `heavy.sh`. **`testing.flag` est levé** dans `<racine>/.claude/testing.flag` pendant tout client, serveur ou GameTest (étapes 5, 6, 7 et 8), et pas seulement pendant les captures : `heavy.sh` ne le gère pas. On ne le crée que s'il n'existe pas déjà, et on ne supprime que le sien, même en cas d'échec (`trap`).

1. **Lourd** : `./gradlew syncEnv` dans le worktree neuf. Ce passage télécharge aussi `Cite_test`, qui servira au comparatif.
2. **Léger, vague A, en parallèle par zone** (le découpage précis est la liste des tâches du workflow) :
   - **zone plan** : instantané, `reduire_plan.py`, JSON ;
   - **zone contrôleur** : C11 ;
   - **zone Java enceinte** : `CiteBounds`, constantes, audit ;
   - **zone murailles et jardins** : `Courtines`, `Jardins`, tests de murs ;
   - **zone rangée** : retrait Java et documents ;
   - **zone vendeur** : chevaux ;
   - **zone Blockbench** : étoile, par le MCP ;
   - **zone outillage** : scripts du monde et de la carte, scénario `citemap`, planche.

   Une seule zone écrit dans un fichier donné.
3. **Léger** : `check_plan_logique.py` à 0, puis `reduire_plan.py --verifier` et `audit_reduction.py`.
4. **Lourd** : `./gradlew build`, puis `./gradlew test` (dont l'export `CitePlanExport`). Ensuite contrôleur sur `--res build/cite-plan-effectif`, en léger.
5. **Lourd, flag levé** : `runGameTestServer`.
6. **Lourd, flag levé** : `bash tools/cite_test_world.sh Cite_test_80`.
7. **Lourd, flag levé** : `cite_map.sh Cite_test`, puis `cite_map.sh Cite_test_80`.
8. **Lourd, flag levé** : client de captures sur `_cmp_100`, puis sur `_cmp_80`.
9. **Léger** : planche et documents. **Lourd** : `publishSave -Psave="Cite_test_80"`, puis `checkEnv`.
10. **Deux tours de vérification** (fiche). Tout correctif de code relance les étapes 4, 5 et 6, ainsi que les captures concernées.

---

## 8. Hors périmètre, rappel

- B2 : les boutiques selon leurs concepts, la bourse de l'HdV, et tout modèle Blockbench autre que l'étoile.
- Les prix et les catalogues, sauf l'alignement des chevaux.
- `kb.js` (chemin absolu), la double clé `forgeron`, et la republication de `Cite_test`.

---

## 9. Questions pour Duncan

Ce sont des décisions réservées ou des ambiguïtés. Aucune n'est tranchée ici : chaque fois, le chantier applique une hypothèse de travail, que la version 100 % intacte permet de juger.

1. **Quartiers 26/27, plateforme, canal et péages.** Sans réduire les quartiers 26/27, les 80 % sont impossibles (§1) : ils font 41 % de la surface, et le nord est fixe. Le chantier les fait suivre le nouveau mur : ils gardent environ 55 % de leur surface (Y86 74 %, Y82 57 %, Y78 21 %), avec moins de maisons posées par `ZonesLibres`, et peut-être aucune sur la terrasse Y78. Pour la même raison, la plateforme du palais perd ses coins NE et NO (elle garde 93 %), le bout du canal du palais suit les coins nord, déplacés de 21 blocs, et les jardins se retrouvent à 9 à 12 blocs du mur au lieu de 18 (belvédères à 25,7 du centre de la tour, seuil 24). Les péages SO et SE sont translatés de (±30, 14) avec leur poterne. Accepte-t-il que ces pièces de la liste « fixe » soient ainsi réduites ou déplacées ? Sinon, il faut renoncer aux 80 % ou redessiner les jardins du palais.
2. **La marche porte sud → palais garde sa longueur.** La réduction retire surtout du vide sur les côtés. Veut-il en plus un axe sud plus court (option S2 : porte, barbacane et pont reculés d'une douzaine de blocs, environ 2 h) ? Ou un croissant et un escalier resserrés ? Ces pièces sont réservées.
3. **L'enceinte proposée** fait 448 × 450 au lieu des « environ 440 × 400 » de la fiche. L'aire de 80,2 % est tenue, mais la profondeur est bloquée par la chaîne fixe du nord. Sa forme change aussi : les coins sud descendent (de z 80 à z 115) et se resserrent (de x ±245 à ±140), ce qui donne une ville plus en pointe vers le sud. Ça lui va ?
4. **« Deux rangées »** : les données n'en contiennent qu'une (`rangee_grand_rue_ouest`, « rue du Sud-Ouest », `[-59,62,-46,90]`), sous deux noms. Le chantier retire celle-là seulement. Pensait-il aussi aux trois ruelles, qui sont des chemins pavés sans vendeur ? Elles restent.
5. **Les déplacements imposés par le nouveau mur** (§2.4) : la maison `m3` passe sur l'ancienne emprise de la rangée **et sa porte passe du nord à l'ouest**, pour donner sur `diagonale_so`. L'arbre du mage déménage. Les poternes SO et SE et leurs péages se déplacent d'environ 33 blocs vers la porte sud. Aucun bâtiment ne change de taille. Ils sont à valider en jeu.
6. **La borne du pied d'escalier.** Elle est absente de `Cite_test_80`, mais reste dans `Cite_test`, qu'on ne republie pas. La comparaison du pied d'escalier montre donc cette différence. Faudra-t-il republier `Cite_test` plus tard, une fois son choix fait ?
7. **Chevaux.** Les noms et les prix de `SudShops` font foi. Le chantier y porte aussi ce que faisait le palefrenier retiré : apparition sur une case libre, armure d'or de l'étalon de parade, marques de robe, nom « <cheval> de <joueur> », refus « trop loin » et « prix périmé ». Les garde-t-il ? Par ailleurs, les robes sont associées par rang : « Pie » porte la robe grise pommelée du palefroi, et « Étalon de parade », en gris vanilla, porte la robe blanche caparaçonnée. On garde cette association, ou il faut renommer ou repeindre ?
8. **Toujours ouvertes depuis B1**, non traitées ici : l'allée de l'hôtel de ville depuis le palier C, le prix des armures en diamant, la marge du joaillier, Q9 (particules de la banque), Q13 (ardoise de l'église), Q14 (portes décentrées).
9. **Bornes de génération.** Elles sont maintenant lues dans le plan, mais leurs valeurs ne changent pas : la forêt NO, les roches NE et les champs, qui les fixent, restent en place. Seuls les hameaux, les parcelles de la forêt et leurs routes se rapprochent (de 33 à 40 blocs). Veut-il aussi rapprocher la forêt, les roches et les champs, pour que la vue du ciel rétrécisse elle aussi ?
10. **Hourds sur des murs obliques.** Les deux murs latéraux, qui portaient les hourds, sont obliques en 80 %. Le chantier y garde les hourds (vue de près dans la planche). S'ils rendent mal en escalier, préfère-t-il les retirer, ou un autre emplacement ?
11. **Hors périmètre, signalé** : la clé `forgeron` est enregistrée deux fois (`Services.Forge` et `SudShops.Smith`), et le dernier enregistré gagne. À traiter dans B2 ?

---

## 10. Critiques reçues et suite donnée (révision 2)

Deux critiques ont relu la révision 1 (journal, 13:22 et 13:23 UTC). Aucune n'a été jugée fausse. Pour plusieurs, la parade retenue est différente de celle que la critique proposait ; la raison est donnée.

| # | Critique | Suite |
|---|---|---|
| 1 | Le sommet nord à -290 fait mordre le bastion (rayon 14) sur le jardin secret ; C11 ignore bastion, jonctions et épaisseur réelle. | **Acceptée.** Le sommet nord reste à -300 (bastion à 23,5 du jardin secret) au lieu de descendre à -292/-295. Cela règle aussi le kiosque des jardins. C11 utilise l'emprise réelle du Java (§2.6). Le calcul exact donne 13 blocs, pas 13,5 : la conclusion est la même. |
| 2 | `Jardins.java` porte la promenade arrière et le kiosque en dur (280, 205, 212, 102, 286), absents de l'audit et des fichiers. | **Acceptée.** Promenade dérivée de la plateforme et du rempart, kiosque inchangé (sommet nord fixe) mais testé, littéraux ajoutés à l'audit (§2.5). |
| 3 | La route du hameau ouest, translatée de 19, part à 25 blocs de la porte recalculée et ne perce plus le mur. | **Acceptée.** Premier point de chaque route recalé sur la porte, rues du Croissant recalées au même point (§2.3). |
| 4 | Tableau des conflits SE faux et remèdes infaisables (atelier dehors, colonie B, cour au linge, `diagonale_se`, façade de `m3`). | **Acceptée, autre parade.** Nouvelle enceinte (coins sud en (±140, 115)) : aucun de ces éléments ne touche plus le mur, mesuré au bloc (§2.2, §2.4). Pas de changement de taille à demander. La façade de `m3` change toujours ; c'est déclaré comme entorse et mis en question 5. |
| 5 | Retirer `Stables` perd l'apparition sûre, l'armure d'or, les marques, le nom, les refus ; deux GameTests oubliés. | **Acceptée.** Ces comportements sont portés dans `SudShops.Stable`, les cinq GameTests sont nommés (§2.8). La critique demandait de remonter la décision : c'est fait (question 7), mais le chantier ne supprime rien en attendant. |
| 6 | `git show 4b118d3e` casse sur un clone : le commit n'est sur aucune branche distante. | **Acceptée.** Instantané versionné `reference_100/`, plus de `git` dans le script (§2.3). |
| 7 | La plateforme garde 88 %, pas 98 % ; les jardins se rapprochent du mur. | **Acceptée.** Avec la nouvelle enceinte : 93 % (marge 7), distances des jardins chiffrées (§1) et reprises dans la question 1. |
| 8 | Tests à coordonnées ou comptes en dur oubliés ; `drawTheCity` pourrait remplacer `citemap`. | **Acceptée pour les tests** (§2.5). **Écartée pour `drawTheCity`** : il dessine le modèle du code du worktree, pas les mondes, et ne peut pas dessiner le 100 % (§2.11). |
| 9 | Garde-fous des scripts lourds : nom non vérifié avant `rm -rf`, 3 700 chunks en un tick, carte 100 % coupée. | **Acceptée.** Nom vérifié par `^[A-Za-z0-9_]+$`, carte par rangées de chunks et `max-tick-time=-1`, même boîte (bornes 100 %) pour les deux cartes (§2.10, §2.11). |
| 10 | Les hourds disparaissent : aucun mur n'est plus parallèle à un axe. | **Acceptée.** Critère de rôle (murs entre deux tours d'angle), test `CourtinesTest`, vue de près, question 10 (§2.5). |
| 11 | Routes des hameaux : deux traitements contradictoires, et la translation de 19 éloigne la campagne. | **Acceptée.** Un seul traitement : groupes translatés de la plus petite avancée du mur sur leur plage de z, premier point sur la porte (§2.1, §2.3). |
| 12 | L'atelier d'armes n'a peut-être aucune place valide ; la tour du mage tomberait sur `diagonale_se`. | **Acceptée, autre parade** : la nouvelle enceinte les laisse en place (voir 4). |
| 13 | Le grep du critère 5 ne prouve rien ; `ServicesTests` l. 139 et 147 oubliées ; `forgeron` en double. | **Acceptée.** GameTest `onlyOneHorseVendor`, tests nommés, `forgeron` signalé (question 11). |
| 14 | La Route SO redessinée ne passe plus devant le péage. | **Acceptée.** Péage et premier tronçon translatés ensemble, avec vérification par le script (§2.4). |
| 15 | Le `y` des placements ne peut pas venir de `CiteTerrain` en Python. | **Acceptée.** Règle explicite (§2.3) : `y` de l'élément remplacé, sinon saisi d'après l'export Java, `movedPlotsMeetTheirStreet` tranche. |
| 16 | `testing.flag` seulement à l'étape 8. | **Acceptée.** Levé aux étapes 5 à 8 (§7). |
| 17 | La vue de la devanture de l'enchanteur ne compare rien (même client). | **Acceptée.** Retirée du comparatif ; preuve par la capture dans `Cite_test_80` seul (§2.9, §2.11). |
