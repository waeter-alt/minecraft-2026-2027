# Cité impériale — plan logique (chantier A)

Chantier A (`cite-plan-logique`) de la refonte de la lisibilité, après la visite de Duncan du 2026-12-03. **Rien de ce document n'est construit.** C'est une proposition soumise à Duncan : le chantier B (reconstruction) ne démarre qu'après son go.

**Mise à jour du 2026-12-03 (chantier B1)** : Duncan a validé le plan, et B1 l'a appliqué au générateur et au monde `Cite_test`. Ce qui est fait, les écarts et ce qui reste pour B2 sont au [§10](#10-appliqué-en-b1). Les §1 à §9 restent le plan tel que validé.

**Mise à jour du 2026-12-07 (chantier `cite-reduction`)** : une version de la cité réduite à 80 % de sa surface est construite sur la branche `feature/cite-reduction`, dans un monde à part (`Cite_test_80`), pour que Duncan la compare à la version 100 %, laissée intacte. Enceinte, entorses et preuves au [§11](#11-réduction-à-80--chantier-cite-reduction). Les lignes des §1 à §8 qui citent la rangée du sud-ouest ou la maison `m3` portent la mention « cité 80 % » ou « retirée le 2026-12-07 ».

Ce qu'il contient :
1. [Le réseau de chemins hiérarchisé et ses rendus](#1-le-réseau-de-chemins) (critère 1 de la fiche)
2. [La preuve : sorties du contrôleur du jour](#2-la-preuve--sorties-du-contrôleur) (critère 1)
3. [À valider par Duncan, et ce qui était déjà là](#3-à-valider-par-duncan-et-préexistant)
4. [Les anomalies 01 à 08 de la visite](#4-les-anomalies-01-à-08) (critère 2)
5. [Le centre-ville sert le gameplay](#5-le-centre-ville-sert-le-gameplay) (critère 3)
6. [Les toits](#6-les-toits) (critère 5)
7. [Les entorses et limites connues du plan](#7-entorses-et-limites-connues)
8. [La liste chiffrée du chantier B, avec B1 et B2](#8-liste-chiffrée-du-chantier-b) (critère 6)
9. [Les questions pour Duncan](#9-questions-pour-duncan)
10. [Appliqué en B1](#10-appliqué-en-b1) : fait, écarts, reste pour B2, sorties du contrôleur datées
11. [Réduction à 80 %](#11-réduction-à-80--chantier-cite-reduction) : enceinte, entorses, preuves datées

Les concepts de chaque boutique et service (critère 4) sont dans [`cite-imperiale-concepts.md`](cite-imperiale-concepts.md).

Fichiers du chantier A :

| Quoi | Fichier |
|---|---|
| Plan logique (annexe **active** depuis le chantier B1 : listée en dernier dans `plan.json › annexes`, variante d'eau « rigole ») | `mod/src/main/resources/interregne/cite_imperiale/plan-circulation.json` |
| Contrôleur et ses tests | `mod/tools/cite_imperiale/check_plan_logique.py`, `test_check_plan_logique.py` |
| Rendus vus du ciel | `mod/tools/cite_imperiale/render_plan_logique.py` → `mod/docs/img/cite-plan-logique*.png` |
| Concepts | `mod/docs/cite-imperiale-concepts.md`, `mod/tools/cite_imperiale/concepts.json`, `croquis_iso.py`, `check_concepts.py`, `mod/docs/img/concepts/` |
| Toits | `docs/oneshot/cite-toits-diagnostic.md` (notes brutes), `mod/docs/img/cite-toits/` |
| Captures de Duncan | `mod/docs/img/retours-duncan/` (copie des captures 01 à 08) |

Coordonnées : celles de `plan.json`. L'origine est le centre de la fontaine, x va vers l'est, z vers le sud.

---

## 1. Le réseau de chemins

### 1.1 Le parcours du joueur

Le joueur entre par la porte sud. Il remonte la rue sud jusqu'à la fontaine et à la place du marché, puis il monte l'escalier vers le palais. Tout le plan suit ce trajet.

![Plan logique, vue entière (variante d'eau « rigole », encart « suppression »)](img/cite-plan-logique.png)

![Plan logique, le centre-ville jusqu'à l'église et l'hôtel de ville](img/cite-plan-logique-centre.png)

![Plan logique, la zone palais (question 7)](img/cite-plan-logique-palais.png)

Lecture des rendus :
- **Vue entière** : chaque bâtiment porte un numéro, la liste à droite donne son nom et sa catégorie. Deux cadres noirs renvoient aux vues zoomées : le centre-ville (noms écrits, de la rue sud jusqu'à l'église et à la parcelle de l'hôtel de ville) et la zone palais (bras, ponts, Bassin haut, avenue, terrasse).
- **Rang 1**, bande dorée épaisse : l'axe porte sud → fontaine → croissant → escalier → palais. Les places qu'il traverse (fontaine, terrasse, avenue) ont un liseré doré : le parcours se suit d'un bout à l'autre.
- **Rang 2**, bande blanche cernée de gris foncé : les rues secondaires.
- **Rang 3**, bande blanche fine cernée de gris clair : les allées de porte et les sentiers.
- **Route gardée** telle quelle : gris-bleu, trait central tireté. **Place** : sable. **Pont** : bois sombre cerné de clair.
- **Bâtiments** : orange = boutique, violet = service, brun = maisons, blanc = parcelle de huttes, rose = sans catégorie (péages ; la rangée de boutiques SO, retirée le 2026-12-07, l'était aussi).
- Pour chaque bâtiment, **une flèche part de la façade** vers la rue ou la place qu'il regarde, et **un point marque la porte**.
- **Hachures** : les zones sans obstacle (paliers, parvis, croix des échoppes).
- **Eau** peinte par-dessus les sols : canaux, rigole et ponts restent visibles.
- Le rendu principal montre la variante d'eau `rigole`, l'encart la variante `suppression`. **Ce n'est pas un choix** : c'est la question 2.

### 1.2 Rang 1 : l'axe

| Chemin | De → à | Largeur | Ce qui change |
|---|---|---|---|
| `axe_sud` | porte sud (0, 138) → fontaine (0, 30) | 12 | Remplace la Grand-rue sud. La chaussée x -6…5 est **libre** : plus de canal au milieu, plus d'arbres sur le pavé. |
| `axe_croissant` | fontaine (0, -8) → palier D (0, -23) | 12 | Nouveau. Pont déclaré sur le Canal du Croissant (`pont_axe_croissant_1`). |
| `volee_ouest`, `volee_est` | z -24 → -130, en x -8,5 et 8,5 | 11 | Les deux volées **existantes** du Grand escalier. Jamais de chemin en x = 0 : c'est le Canal de l'escalier. |
| `bras_palais_ouest`, `bras_palais_est` | haut des volées → avenue du palais | 4 | Nouveaux. Ils contournent le Bassin haut et franchissent le Canal du palais sur des ponts déclarés. C'est la réponse à la capture 04, sur la zone palais : à valider (§3). |

Les paliers A à D de l'escalier sont des places **dégagées**, toute leur surface doit être libre : A z -108…-95, B -82…-69, C -56…-43, D -34…-25.

### 1.3 Rang 2 : les rues secondaires

| Chemin | Rôle |
|---|---|
| `anneau_fontaine` | Un **fer à cheval** au sud de l'arc des étals, de la pointe ouest du croissant (-82, -16) à la pointe est (82, -16). La taverne et la banque ouvrent dessus. Ce n'est pas un anneau complet : l'arc `etals_du_marche` traverse la place de la fontaine dans le JSON (§7). |
| `diagonale_so` | Remplace la Rue diagonale SO. Elle part maintenant **du bord de l'axe** (-6, 48), au lieu de s'arrêter à x -22 dans l'herbe, et rejoint la Route SO en (-125, 112), entre les maisons à colombages et le rempart. |
| `diagonale_se` | Remplace la Rue diagonale SE. Même départ au bord de l'axe (6, 48). Elle s'arrête à l'allée de l'atelier d'armes (102, 104), au lieu de buter sur le rempart. |
| `liaison_route_se` | De la diagonale SE (94, 75) à la Route SE (125, 112), en contournant la tour du mage par le nord et l'arbre du mage par l'est. |
| `traverse_est` | Traverse en z 80,5, de l'axe vers l'est, jusqu'au pigeonnier. |
| `rue_des_ruelles` | Dessert l'îlot sud-ouest devenu résidentiel. |

Au départ des diagonales, la **croix des échoppes** (place dégagée en z ≈ 48) fait le carrefour avec l'axe.

### 1.4 Rang 3 : les allées

24 allées. Chacune finit soit sur une porte (`fin: entree:<id>`), soit sur un coin de décor (`fin: coin:<id>`), soit sur un autre chemin.
- **Allées de porte** : stand de tir, bijouterie et bazar (côté est de l'axe, avec un pont-dalle sur la rigole), atelier d'armes, hôtel de ville, et les quatre accès aux quartiers 26/27.
- **Sentiers vers les coins jolis**, repris de `plan-rues.json` et terminés proprement : puits, kiosque, pigeonnier, tonnelles ouest et est.
- **Nouvelles allées** : `rue_des_jardins` (l'enchanteur ouvre dessus), `allee_colonies`, `allee_puits_des_voeux`, `venelle_taverne`, `passage_eglise`.
- **Ruelles et venelles** : les trois ruelles du sud sont des chemins, plus des bâtiments (§1.6). `venelle_des_colombages` traverse les maisons ouest de l'allée du puits des vœux à la diagonale SO ; `boucle_des_colombages` dessert le fond du groupe et rejoint la diagonale SO. Aucune des deux n'est une impasse.

Devant chaque porte qui n'ouvre pas directement sur une rue, un **parvis dégagé** : 11 parvis (`parvis_tour_du_mage`, `parvis_banque`, `parvis_forge`…).

### 1.5 Chaque bâtiment : façade, porte, rue visée

Le tableau des groupes est retiré du plan pour l'instant (Duncan, 2026-12-03). Son emprise (-46…-36, -52…-49) devient le dégagé `parvis_eglise_est`, pavé avec le parvis de l'église. Le bloc et son écran restent dans le mod, mais aucun élément du plan ne le pose. Les sorties du contrôleur du §2 datent d'avant ce retrait.

| Bâtiment | Catégorie | Façade | Regarde | Porte | Déplacé ? |
|---|---|---|---|---|---|
| Banque impériale | service | nord | `anneau_fontaine` | (78,5, 0) | non |
| Hôtel des Ventes | service | ouest | `parvis_hdv` | (28, 27) | non, **tourné** |
| Casino | service | est | `parvis_casino` | (-28, 21) | non, **tourné** |
| Taverne-auberge | service | nord | `anneau_fontaine` | (-78,5, 0) | non |
| Église et clocher | service | sud | `parvis_eglise` | (-32, -56) | non |
| Étals du marché | service, **14 étals** (§1.6) | comptoir vers l'intérieur de l'arc | `croissant` | une par étal | non |
| Forge | boutique | est | `axe_sud` | (-7, 66,5) | **oui**, à l'ouest de l'axe |
| Apothicaire | boutique | est | `axe_sud` | (-7, 87) | **oui**, à l'ouest de l'axe |
| Écuries | service | est | `axe_sud` | (-7, 112) | **oui**, à l'ouest de l'axe |
| Stand de tir à l'arc | service | ouest | `axe_sud` | (9, 67) | **oui**, à l'est de l'axe, **tourné** |
| Bijouterie | boutique | ouest | `axe_sud` | (9, 90,5) | **oui**, à l'est de l'axe |
| Bazar | boutique | ouest | `axe_sud` | (9, 109) | **oui**, à l'est de l'axe |
| Enchanteur | boutique | ouest | `rue_des_jardins` | (94, 41) | non, **tourné** |
| Tour du mage | boutique | ouest | `diagonale_se` | (104, 88) | **oui**, 8 blocs vers l'ouest |
| Atelier d'armes | boutique | est | `diagonale_se` | (96, 103,5) | **oui**, 2 blocs vers l'est |
| Parcelle de l'hôtel de ville | parcelle de hutte | ouest | `volee_est` | (17, -72) | non, **tourné** |
| Parcelles colonie A et B | parcelle de hutte | ouest | `allee_colonies` | (38, 95) et (38, 114,5) | **oui**, bloc à l'est derrière les boutiques, hors du hub |
| Maisons à colombages SO | maison, **2 lots** (§1.6) | sud | `allee_puits_des_voeux` | (-92, 73) et (-80, 73) | **oui**, hors du centre (§5) |
| Maisons à colombages SE | maison, **2 lots** | sud | `ruelle_bazar` | (-99, 50) et (-87, 50) | **oui**, hors du centre (§5) |
| Maisons à colombages ouest | maison, **2 lots** (3 avant la cité 80 %) | est ; sud | `venelle_des_colombages` ; `boucle_des_colombages` | (-98, 83) ; (-117,5, 89) | non ; `m3` en sort |
| Maisons à colombages (ancienne rangée) | maison, **1 lot** (`m3`) | ouest | `diagonale_so` | (-59, 67) | **oui** : cité 80 %, `m3` quitte le groupe ouest, trop près de la nouvelle tour SO, pour l'emprise de la rangée |
| ~~Rangée de boutiques du sud-ouest~~ | **retirée le 2026-12-07** (cité 80 %) : elle n'avait pas de vendeur. Ses 4 lots ouvraient à l'ouest sur `diagonale_so`. | — | — | — | — |
| Ruelles du Bazar, de la Bijouterie, de l'Enchanteur | **chemins** de rang 3 (§1.6), plus des bâtiments | — | — | — | la ruelle de la Bijouterie est prolongée de 5 blocs au sud |

### 1.6 Les lots : une porte par maison, par étal, par boutique

Un groupe de maisons ou l'arc des étals (ou la rangée du sud-ouest, retirée le 2026-12-07) ne peuvent pas porter **une** porte : ils en contiennent plusieurs. Chacun est donc découpé en **lots** (`plan-circulation.json › batiments › <id> › lots`). Un lot a son emprise, sa façade, sa porte et la rue qu'il regarde, comme un bâtiment, et le contrôleur le vérifie comme un bâtiment : porte au bord de l'emprise, centrée sur la façade et à 1 bloc au plus d'un chemin (C4), façade vers le chemin le plus proche (C5), aucun recouvrement (C9). Un lot doit en plus tenir dans l'emprise de son parent. Un groupe ou un arc **sans** lots est une erreur C4 ; seuls les quartiers 26/27, réservés, en sont dispensés et listés « À valider » (question 11).

![Plan logique, l'îlot résidentiel sud-ouest : une flèche et un point par maison et par boutique](img/cite-plan-logique-lots.png)

| Parent | Lots | Emprise de chaque lot | Façade → chemin | Ce qui change |
|---|---|---|---|---|
| Maisons à colombages SE (25 × 20) | 2 maisons, 12 × 14 | x -105…-93 et -93…-81, z 36…50 | sud → `ruelle_bazar` | Jardins derrière, côté nord. |
| Maisons à colombages SO (25 × 16) | 2 maisons, 12 × 14 | x -98…-86 et -86…-74, z 59…73 | sud → `allee_puits_des_voeux` | — |
| Maisons à colombages ouest (polygone) | 2 maisons : 13 × 12, 13 × 12 | (-111…-98, 77…89), (-124…-111, 77…89) | est → `venelle_des_colombages` ; sud → `boucle_des_colombages` | Deux venelles neuves traversent le groupe (§1.4). Le reste est jardin. Jusqu'à la cité 80 %, une troisième maison `m3` (10 × 12, porte au nord) y tenait en (-133…-123, 91…103) : la nouvelle tour SO l'en chasse. |
| Maisons à colombages (ancienne rangée) | 1 maison `m3`, 12 × 10 | (-59…-47, 62…72) | ouest → `diagonale_so` | Cité 80 % : `m3` passe sur l'emprise de la rangée retirée, façade tournée du nord à l'ouest, la seule rue à cet endroit. Le reste de l'emprise devient le dégagé pavé `place_de_l_ancienne_rangee`. |
| ~~Rangée de boutiques du sud-ouest (13 × 28)~~ | **retirée le 2026-12-07** | x -59…-46, z 62…90 | — | Ses 4 boutiques sans vendeur (7 × 13, porte à l'ouest) sortent du plan, du générateur (`sud/Rangee.java` supprimé) et des tests. |
| Étals du marché (arc) | 14 étals, cercle de rayon 2,5 | sur l'arc r 144…149, un tous les 8 blocs (`place/Marche.java`) | comptoir vers l'intérieur → `croissant` | Les étals 08 à 12, écornés ou effacés par la fontaine (`FOUNTAIN_CLEAR = 19`), ne sont pas déclarés : B ne doit poser aucun étal partiel. |

Portes des étals : `etal_01` (68,57, -13,37) · `etal_02` (61,56, -9,82) · `etal_03` (54,36, -6,65) · `etal_04` (47, -3,89) · `etal_05` (39,5, -1,52) · `etal_06` (31,88, 0,43) · `etal_07` (24,17, 1,96) · `etal_13` (-22,8, 2,18) · `etal_14` (-30,53, 0,73) · `etal_15` (-38,16, -1,15) · `etal_16` (-45,68, -3,44) · `etal_17` (-53,07, -6,14) · `etal_18` (-60,3, -9,23) · `etal_19` (-67,34, -12,72).

Les trois **ruelles** (`sud/Ruelle.java`) ne sont plus des bâtiments avec une porte inventée : ce sont des chemins de rang 3 qui portent la `ref` de leur élément, et passent les contrôles 1 et 2 comme les autres.
- `ruelle_bazar` relie la rue des Ruelles à la ruelle de la Bijouterie, entre les deux groupes de maisons ; les maisons SE y ouvrent.
- `ruelle_bijouterie` est prolongée de 5 blocs au sud, jusqu'à l'allée du puits des vœux : elle traverse l'îlot au lieu de finir dans l'herbe. L'ancienne allée `allee_ruelle_bijouterie` est supprimée.
- `ruelle_enchanteur` va de la rue des Jardins au portillon du verger (`fin: coin:verger_du_boulevard`).

**Ce que B doit faire** : `QuartierMaisons`, `Rangee` (supprimée le 2026-12-07 avec la rangée) et `Marche` posent leurs maisons, boutiques et étals **sur les lots déclarés**, porte à la position `porte`, au lieu de les tirer au hasard. Le test `doorsReachPath` le vérifiera dans le monde généré.

« Tourné » veut dire que la façade n'est plus sur le côté que le générateur choisit aujourd'hui. Le contrôle 10 le signale, parce qu'une rotation de 90° change la largeur de la façade (§2.2).

Un rendu du plan **actuel**, avec une croix rouge sur chacun des 77 défauts trouvés par `--avant` :

![Plan actuel, défauts du contrôleur marqués d'une croix rouge](img/cite-plan-logique-avant.png)

---

## 2. La preuve : sorties du contrôleur

Le contrôleur `check_plan_logique.py` vérifie le plan (`plan.json`, ses annexes chargées et `plan-circulation.json`) case par case. Ses dix contrôles :

| # | Contrôle |
|---|---|
| C1 | Tous les chemins, places et ponts forment **un seul graphe connexe**. |
| C2 | Pas d'impasse involontaire : toute extrémité libre porte une `fin` justifiée (porte, coin de décor, sortie de ville). |
| C3 | L'eau se franchit par un pont déclaré. |
| C4 | Chaque porte est sur le bord de son emprise, à 1 bloc au plus d'un chemin, et centrée sur sa façade. |
| C5 | La façade regarde le chemin ou la place **le plus proche** (lettre de la fiche), sans compter l'allée propre du bâtiment. |
| C6 | Aucun décor ni bâtiment sur un chemin, un pont, un palier ou un parvis. |
| C7 | Décisions réservées : erreur si on déplace ou supprime un élément réservé ; liste « À valider » pour toute géométrie neuve qui touche le palais, les remparts, le fleuve ou les quartiers 26/27. |
| C8 | Centre-ville : au moins 80 % de boutiques et services. |
| C9 | Aucun recouvrement entre bâtiments, ni entre un bâtiment et un chemin. |
| C10 | Avertissement en cas de rotation de façade. |

Ces sorties datent d'avant la cité 80 % : la rangée `rangee_grand_rue_ouest` y figure encore (25 lots), elle est retirée le 2026-12-07 (21 lots depuis).

Sorties collées telles quelles, exécution du **2026-12-03 à 06:06:48Z** (commit `75d4bd8a`), depuis la racine du worktree. Seul le bloc « Centre-ville (contrôle 8) » du §2.2 a été recollé le **2026-12-03 à 08:34:57Z**, après la sortie des parcelles colonie du hub (§5.2), et sa ligne « sans catégorie » le **2026-12-03 à 08:52:09Z**, après le passage des ruelles en chemins (§1.6) : le reste de la sortie n'a pas changé.

### 2.1 Le plan actuel : `--avant` (doit échouer, et échoue)

Le mode `--avant` reproduit le plan d'aujourd'hui sans rien inventer. Il retrouve tous les défauts attendus :
- les diagonales SO et SE non reliées à la Grand-rue (C1, C2) ;
- la Grand-rue qui longe le Canal sud sans pont (C3, 676 cases) ;
- l'avenue du palais isolée, coupée par le Bassin haut (C1, C3) ;
- les portes sans chemin, dont la tour du mage (C4) ;
- les décors posés sur les sentiers (C6) ;
- le recouvrement des maisons SO avec la porte sud (C9).

```
$ python mod/tools/cite_imperiale/check_plan_logique.py --avant
=== Plan actuel (--avant) ===
ERREURS (77)
  [C1] avenue : non relié au réseau principal (composante isolée : avenue) (0, -171.5)
  [C1] route_se : non relié au réseau principal (composante isolée : route_se) (342.5, 231)
  [C1] route_so : non relié au réseau principal (composante isolée : route_so) (-322.5, 231)
  [C1] rue_diagonale_se : non relié au réseau principal (composante isolée : rue_diagonale_se, sentier_du_pigeonnier) (63, 81)
  [C1] rue_diagonale_so : non relié au réseau principal (composante isolée : rue_diagonale_so, sentier_du_kiosque) (-61, 82)
  [C1] sentier_du_puits : non relié au réseau principal (composante isolée : sentier_du_puits) (-10.5, 35)
  [C2] route_se : impasse sans « fin » (125, 112)
  [C2] route_so : impasse sans « fin » (-125, 112)
  [C2] rue_diagonale_se : impasse sans « fin » (22, 48)
  [C2] rue_diagonale_se : impasse sans « fin » (104, 114)
  [C2] rue_diagonale_so : impasse sans « fin » (-22, 48)
  [C2] rue_diagonale_so : impasse sans « fin » (-100, 116)
  [C2] sentier_de_la_tonnelle_est : impasse sans « fin » (58, -47)
  [C2] sentier_de_la_tonnelle_ouest : impasse sans « fin » (-57, -48)
  [C2] sentier_du_kiosque : impasse sans « fin » (-61, 101)
  [C2] sentier_du_pigeonnier : impasse sans « fin » (88, 82)
  [C2] sentier_du_puits : impasse sans « fin » (-8, 35)
  [C2] sentier_du_puits : impasse sans « fin » (-13, 35)
  [C3] grand_rue_sud : coupe l'eau « Canal sud » sans pont déclaré (676 cases) (-3, 30)
  [C3] sentier_de_la_tonnelle_est : coupe l'eau « Canal du Croissant » sans pont déclaré (14 cases) (58, -39)
  [C3] sentier_de_la_tonnelle_ouest : coupe l'eau « Canal du Croissant » sans pont déclaré (13 cases) (-62, -38)
  [C3] volee_est : coupe l'eau « Bassin haut » sans pont déclaré (3 cases) (3, -130)
  [C3] volee_ouest : coupe l'eau « Bassin haut » sans pont déclaré (3 cases) (-6, -130)
  [C4] apothicaire : porte déduite côté ouest : aucun chemin ni place à ≤ 1 bloc (100, 64)
  [C4] atelier_d_armes : porte déduite côté est : aucun chemin ni place à ≤ 1 bloc (94, 103.5)
  [C4] banque_imperiale : porte déduite côté nord : aucun chemin ni place à ≤ 1 bloc (78.5, 0)
  [C4] bazar : porte déduite côté est : aucun chemin ni place à ≤ 1 bloc (-80, 40)
  [C4] bijouterie : porte déduite côté est : aucun chemin ni place à ≤ 1 bloc (-103, 62.5)
  [C4] casino : porte déduite côté sud : aucun chemin ni place à ≤ 1 bloc (-45.5, 42)
  [C4] ecuries : porte déduite côté est : aucun chemin ni place à ≤ 1 bloc (-14, 112)
  [C4] eglise_et_clocher_portails : porte déduite côté sud : aucun chemin ni place à ≤ 1 bloc (-32, -56)
  [C4] enchanteur : porte déduite côté sud : aucun chemin ni place à ≤ 1 bloc (101, 50)
  [C4] forge : porte déduite côté est : aucun chemin ni place à ≤ 1 bloc (-73, 64.5)
  [C4] hotel_des_ventes : porte déduite côté sud : aucun chemin ni place à ≤ 1 bloc (44.5, 42)
  [C4] maisons_a_colombages_ouest : groupe sans chemin de rang 2 ou 3 à ≤ 1 bloc de son bord
  [C4] maisons_a_colombages_sud_est : groupe sans chemin de rang 2 ou 3 à ≤ 1 bloc de son bord
  [C4] maisons_a_colombages_sud_ouest : groupe sans chemin de rang 2 ou 3 à ≤ 1 bloc de son bord
  [C4] parcelle_hotel_de_ville : porte déduite côté sud : aucun chemin ni place à ≤ 1 bloc (33.5, -52)
  [C4] parcelle_maisons_colonie_a : porte déduite côté nord : aucun chemin ni place à ≤ 1 bloc (-32.5, 62)
  [C4] parcelle_maisons_colonie_b : porte déduite côté ouest : aucun chemin ni place à ≤ 1 bloc (20, 125.5)
  [C4] quartier_residentiel_est_tes_huttes_terrasse_y78 : groupe sans chemin de rang 2 ou 3 à ≤ 1 bloc de son bord
  [C4] quartier_residentiel_est_tes_huttes_terrasse_y86 : groupe sans chemin de rang 2 ou 3 à ≤ 1 bloc de son bord
  [C4] quartier_residentiel_ouest_tes_huttes_terrasse_y78 : groupe sans chemin de rang 2 ou 3 à ≤ 1 bloc de son bord
  [C4] quartier_residentiel_ouest_tes_huttes_terrasse_y86 : groupe sans chemin de rang 2 ou 3 à ≤ 1 bloc de son bord
  [C4] ruelle_bazar : porte déduite côté ouest : aucun chemin ni place à ≤ 1 bloc (-105, 52.5)
  [C4] ruelle_bijouterie : porte déduite côté sud : aucun chemin ni place à ≤ 1 bloc (-100.5, 70)
  [C4] ruelle_enchanteur : porte déduite côté ouest : aucun chemin ni place à ≤ 1 bloc (94, 52.5)
  [C4] stand_de_tir_a_l_arc : porte déduite côté nord : aucun chemin ni place à ≤ 1 bloc (48.5, 66)
  [C4] tableau_des_groupes : porte déduite côté sud : aucun chemin ni place à ≤ 1 bloc (-41, -49)
  [C4] taverne_auberge : porte déduite côté nord : aucun chemin ni place à ≤ 1 bloc (-78.5, 0)
  [C4] tour_du_mage : porte déduite côté ouest : aucun chemin ni place à ≤ 1 bloc (112, 88)
  [C5] apothicaire : la façade ouest ne regarde pas le chemin le plus proche (rue_diagonale_se) (97, 64)
  [C5] atelier_d_armes : la façade est ne regarde pas le chemin le plus proche (rue_diagonale_se) (97, 103.5)
  [C5] banque_imperiale : la façade nord ne regarde pas le chemin le plus proche (croissant) (78.5, -3)
  [C5] bazar : la façade est ne regarde pas le chemin le plus proche (rue_diagonale_so) (-77, 40)
  [C5] bijouterie : la façade est ne regarde pas le chemin le plus proche (rue_diagonale_so) (-100, 62.5)
  [C5] casino : la façade sud ne regarde pas le chemin le plus proche (fontaine) (-45.5, 45)
  [C5] ecuries : la façade est ne regarde pas le chemin le plus proche (grand_rue_sud, sentier_du_kiosque) (-11, 112)
  [C5] eglise_et_clocher_portails : la façade sud ne regarde pas le chemin le plus proche (palier_a_ouest, palier_b_ouest, palier_c_ouest, volee_ouest) (-32, -53)
  [C5] enchanteur : la façade sud ne regarde pas le chemin le plus proche (rue_diagonale_se) (101, 53)
  [C5] forge : la façade est ne regarde pas le chemin le plus proche (rue_diagonale_so) (-70, 64.5)
  [C5] hotel_des_ventes : la façade sud ne regarde pas le chemin le plus proche (fontaine) (44.5, 45)
  [C5] parcelle_hotel_de_ville : la façade sud ne regarde pas le chemin le plus proche (palier_a_est, palier_b_est, palier_c_est, volee_est) (33.5, -49)
  [C5] parcelle_maisons_colonie_a : la façade nord ne regarde pas le chemin le plus proche (rue_diagonale_so) (-32.5, 59)
  [C5] parcelle_maisons_colonie_b : la façade ouest ne regarde pas le chemin le plus proche (grand_rue_sud) (17, 125.5)
  [C5] ruelle_bazar : la façade ouest ne regarde pas le chemin le plus proche (rue_diagonale_so) (-108, 52.5)
  [C5] ruelle_bijouterie : la façade sud ne regarde pas le chemin le plus proche (rue_diagonale_so) (-100.5, 73)
  [C5] ruelle_enchanteur : la façade ouest ne regarde pas le chemin le plus proche (rue_diagonale_se) (91, 52.5)
  [C5] stand_de_tir_a_l_arc : la façade nord ne regarde pas le chemin le plus proche (rue_diagonale_se) (48.5, 63)
  [C5] tableau_des_groupes : la façade sud ne regarde pas le chemin le plus proche (sentier_de_la_tonnelle_ouest) (-41, -46)
  [C5] taverne_auberge : la façade nord ne regarde pas le chemin le plus proche (croissant) (-78.5, -3)
  [C5] tour_du_mage : la façade ouest ne regarde pas le chemin le plus proche (rue_diagonale_se) (109, 88)
  [C6] kiosque_a_musique : posé sur chemin « sentier_du_kiosque » (2 cases) (-62, 101)
  [C6] pigeonnier_de_l_est : posé sur chemin « sentier_du_pigeonnier » (2 cases) (87, 81)
  [C6] puits_de_la_grand_rue : posé sur chemin « sentier_du_puits » (2 cases) (-14, 34)
  [C6] tonnelle_ouest : posé sur chemin « sentier_de_la_tonnelle_ouest » (2 cases) (-58, -49)
  [C9] maisons_a_colombages_sud_ouest : recouvre « porte_principale_et_barbacane_pont » (16 cases) (-18, 138)
À VALIDER PAR DUNCAN (0)
  rien
Préexistant (0) : défauts déjà présents dans --avant et toujours là (bloquants)
  rien
  Contrôle 1 : 7 composante(s) pour 32 nœuds
  Contrôle 2 : extrémité de route_imperiale_sud hors les murs (0, 470), admise (vers la campagne)
  Contrôle 2 : extrémité de route_vers_le_hameau_ouest hors les murs (-520, -60), admise (vers la campagne)
  Contrôle 2 : extrémité de route_vers_le_hameau_est hors les murs (390, -75), admise (vers la campagne)
  Contrôle 2 : extrémité de route_so hors les murs (-520, 350), admise (vers la campagne)
  Contrôle 2 : extrémité de route_se hors les murs (560, 350), admise (vers la campagne)
  Contrôle 6 : « sol_de_la_plateforme » déclaré traversable
  Contrôle 8 : non applicable à --avant (aucune catégorie déclarée aujourd'hui)
RÉSULTAT : ÉCHEC (77 erreur(s))

SORTIE : 1
```

Remarque : en `--avant`, les portes sont **déduites** comme le fait le générateur (`Site.entrance()` : côté le plus proche d'une route, porte au milieu). Dans le jeu, la porte réelle peut être ailleurs sur ce côté.

### 2.2 Le plan logique : `--variante toutes` (doit passer, et passe)

Les variantes `rigole` et `suppression` passent avec 0 erreur. La variante `actuel`, qui garde le Canal sud au milieu de l'axe, sert de **témoin** : elle doit échouer au contrôle 3, et elle échoue. Le code de sortie global est 0.

Les 33 lignes « À VALIDER PAR DUNCAN » sont identiques dans les trois variantes ; elles ne sont recopiées qu'une fois ci-dessous, et commentées au §3.

```
$ python mod/tools/cite_imperiale/check_plan_logique.py --variante toutes
=== Plan logique — variante rigole ===
ERREURS (0)
  aucune
AVERTISSEMENTS (6)
  [C10] hotel_des_ventes : rotation 90° (sud → ouest) : largeur de façade 33 → 30, structure à reprendre en B
  [C10] casino : rotation 90° (sud → est) : largeur de façade 35 → 30, structure à reprendre en B
  [C10] parcelle_hotel_de_ville : rotation 90° (sud → ouest) : largeur de façade 33 → 40, structure à reprendre en B
  [C10] enchanteur : rotation 90° (sud → ouest) : largeur de façade 14 → 18, structure à reprendre en B
  [C10] parcelle_maisons_colonie_a : rotation 90° (nord → ouest) : largeur de façade 25 → 25, structure à reprendre en B
  [C10] stand_de_tir_a_l_arc : rotation 90° (nord → ouest) : largeur de façade 45 → 20, structure à reprendre en B
À VALIDER PAR DUNCAN (33)
  [C7] avenue_du_palais : déclaré traversable, élément réservé
  [C7] sol_de_la_plateforme : déclaré traversable, élément réservé
  [C7] terrasse_du_grand_escalier : déclaré traversable, élément réservé
  [C7] bras_palais_ouest : chemin sur la zone réservée « avenue_du_palais » (14 cases) (-9, -156)
  [C7] bras_palais_ouest : chemin sur la zone réservée « plateforme_du_palais » (116 cases) (-17, -140)
  [C7] bras_palais_ouest : chemin sur la zone réservée « sol_de_la_plateforme » (116 cases) (-17, -140)
  [C7] bras_palais_ouest : chemin sur la zone réservée « terrasse_du_grand_escalier » (69 cases) (-17, -140)
  [C7] bras_palais_est : chemin sur la zone réservée « avenue_du_palais » (14 cases) (5, -156)
  [C7] bras_palais_est : chemin sur la zone réservée « plateforme_du_palais » (116 cases) (5, -156)
  [C7] bras_palais_est : chemin sur la zone réservée « sol_de_la_plateforme » (116 cases) (5, -156)
  [C7] bras_palais_est : chemin sur la zone réservée « terrasse_du_grand_escalier » (69 cases) (8, -146)
  [C7] diagonale_so : chemin sur la zone réservée « enceinte » (17 cases) (-128, 111)
  [C7] liaison_route_se : chemin sur la zone réservée « enceinte » (8 cases) (123, 113)
  [C7] acces_quartier_ouest_haut : chemin sur la zone réservée « quartier_residentiel_ouest_tes_huttes_terrasse_y82 » (66 cases) (-182, -75)
  [C7] acces_quartier_ouest_haut : chemin sur la zone réservée « quartier_residentiel_ouest_tes_huttes_terrasse_y86 » (34 cases) (-182, -83)
  [C7] acces_quartier_ouest_bas : chemin sur la zone réservée « quartier_residentiel_ouest_tes_huttes_terrasse_y78 » (30 cases) (-182, 20)
  [C7] acces_quartier_ouest_bas : chemin sur la zone réservée « quartier_residentiel_ouest_tes_huttes_terrasse_y82 » (306 cases) (-182, -56)
  [C7] acces_quartier_est_haut : chemin sur la zone réservée « quartier_residentiel_est_tes_huttes_terrasse_y82 » (66 cases) (178, -75)
  [C7] acces_quartier_est_haut : chemin sur la zone réservée « quartier_residentiel_est_tes_huttes_terrasse_y86 » (34 cases) (178, -83)
  [C7] acces_quartier_est_bas : chemin sur la zone réservée « quartier_residentiel_est_tes_huttes_terrasse_y78 » (30 cases) (178, 20)
  [C7] acces_quartier_est_bas : chemin sur la zone réservée « quartier_residentiel_est_tes_huttes_terrasse_y82 » (306 cases) (178, -56)
  [C7] pont_volee_ouest_1 : pont sur la zone réservée « plateforme_du_palais » (48 cases) (-14, -132)
  [C7] pont_volee_ouest_1 : pont sur la zone réservée « sol_de_la_plateforme » (48 cases) (-14, -132)
  [C7] pont_volee_ouest_1 : pont sur la zone réservée « terrasse_du_grand_escalier » (37 cases) (-14, -132)
  [C7] pont_volee_est_1 : pont sur la zone réservée « plateforme_du_palais » (48 cases) (3, -132)
  [C7] pont_volee_est_1 : pont sur la zone réservée « sol_de_la_plateforme » (48 cases) (3, -132)
  [C7] pont_volee_est_1 : pont sur la zone réservée « terrasse_du_grand_escalier » (37 cases) (3, -132)
  [C7] pont_bras_palais_ouest_1 : pont sur la zone réservée « plateforme_du_palais » (81 cases) (-17, -140)
  [C7] pont_bras_palais_ouest_1 : pont sur la zone réservée « sol_de_la_plateforme » (81 cases) (-17, -140)
  [C7] pont_bras_palais_ouest_1 : pont sur la zone réservée « terrasse_du_grand_escalier » (52 cases) (-17, -140)
  [C7] pont_bras_palais_est_1 : pont sur la zone réservée « plateforme_du_palais » (81 cases) (6, -153)
  [C7] pont_bras_palais_est_1 : pont sur la zone réservée « sol_de_la_plateforme » (81 cases) (6, -153)
  [C7] pont_bras_palais_est_1 : pont sur la zone réservée « terrasse_du_grand_escalier » (52 cases) (8, -146)
Préexistant (0) : défauts déjà présents dans --avant et toujours là (bloquants)
  rien
Centre-ville (contrôle 8)
  apothicaire : boutique
  banque_imperiale : service
  bazar : boutique
  bijouterie : boutique
  casino : service
  cour_au_linge : decor
  ecuries : service
  etals_du_marche : service
  forge : boutique
  hotel_des_ventes : service
  puits_de_la_grand_rue : decor
  stand_de_tir_a_l_arc : service
  taverne_auberge : service
  gameplay = 11/11 = 100% (seuil 80%)
  hors centre : maisons_a_colombages_sud_ouest → ancienne place de la forge (-98…-73, 57…73) (collée à la porte sud et recouvrant la barbacane)
  hors centre : maisons_a_colombages_sud_est → ancienne place du bazar (-105…-80, 30…50) (bordait l'axe sud)
  hors centre : verger_du_boulevard → ancienne place de l'apothicaire (100…117, 55…72) (laisse l'axe aux boutiques)
  hors centre : parcelle_maisons_colonie_a → bord est du centre (38…63, 83…108), derrière l'allée des colonies, hors du hub (huttes à habitants : quittent le bord de l'axe ; aucune place libre plus loin dans l'enceinte hors zones réservées (question 3))
  hors centre : parcelle_maisons_colonie_b → bord est du centre (38…63, 109…120), derrière l'allée des colonies, hors du hub (huttes à habitants : quittent le bord de l'axe ; aucune place libre plus loin dans l'enceinte hors zones réservées (question 3))
  marge = 2 maison(s) ou parcelle(s) de plus avant de passer sous le seuil
  sans catégorie (hors du hub, sinon erreur) : palais_imperial, quartier_residentiel_est_tes_huttes_terrasse_y78, quartier_residentiel_est_tes_huttes_terrasse_y86, quartier_residentiel_ouest_tes_huttes_terrasse_y78, quartier_residentiel_ouest_tes_huttes_terrasse_y86, rangee_grand_rue_ouest
  Contrôle 1 : 1 composante(s) pour 71 nœuds
  Contrôle 2 : extrémité de route_imperiale_sud hors les murs (0, 470), admise (vers la campagne)
  Contrôle 2 : extrémité de route_vers_le_hameau_ouest hors les murs (-520, -60), admise (vers la campagne)
  Contrôle 2 : extrémité de route_vers_le_hameau_est hors les murs (390, -75), admise (vers la campagne)
  Contrôle 2 : extrémité de route_so hors les murs (-520, 350), admise (vers la campagne)
  Contrôle 2 : extrémité de route_se hors les murs (560, 350), admise (vers la campagne)
  Contrôle 6 : « avenue_du_palais » déclaré traversable
  Contrôle 6 : « sol_de_la_plateforme » déclaré traversable
  Contrôle 6 : « terrasse_du_grand_escalier » déclaré traversable
RÉSULTAT : OK

=== Plan logique — variante suppression ===
ERREURS (0)
  aucune
AVERTISSEMENTS (6)
  [mêmes 6 lignes C10 que la variante rigole]
À VALIDER PAR DUNCAN (33)
  [mêmes 33 lignes C7 que la variante rigole]
Préexistant (0) : défauts déjà présents dans --avant et toujours là (bloquants)
  rien
Centre-ville (contrôle 8)
  [même liste que la variante rigole]
  gameplay = 11/11 = 100% (seuil 80%)
  [mêmes 5 lignes « hors centre », même marge, même liste « sans catégorie »]
  Contrôle 1 : 1 composante(s) pour 71 nœuds
  [mêmes lignes C2 et C6 que la variante rigole]
RÉSULTAT : OK

=== Plan logique — variante actuel ===
ERREURS (2)
  [C3] axe_sud : coupe l'eau « Canal sud » sans pont déclaré (676 cases) (-3, 30)
  [C3] croix_des_echoppes : coupe l'eau « Canal sud » sans pont déclaré (78 cases) (-3, 42)
AVERTISSEMENTS (6)
  [mêmes 6 lignes C10 que la variante rigole]
À VALIDER PAR DUNCAN (33)
  [mêmes 33 lignes C7 que la variante rigole]
Préexistant (0) : défauts déjà présents dans --avant et toujours là (bloquants)
  rien
Centre-ville (contrôle 8)
  [même liste que la variante rigole]
  gameplay = 11/11 = 100% (seuil 80%)
  [mêmes 5 lignes « hors centre », même marge, même liste « sans catégorie »]
  Contrôle 1 : 1 composante(s) pour 71 nœuds
  [mêmes lignes C2 et C6 que la variante rigole]
  Témoin « actuel » : échoue bien au contrôle 3 sur l'axe de rang 1, sur l'eau que les variantes changent
RÉSULTAT : ÉCHEC (2 erreur(s))

SORTIE : 0
```

Les passages entre crochets abrègent des blocs **strictement identiques** à ceux de la variante `rigole` ; la sortie complète se reproduit avec la commande ci-dessus.

### 2.3 Les tests du contrôleur (doivent passer, et passent)

45 tests fabriquent de petits plans défectueux (deux chemins disjoints, impasse, canal sans pont, porte à 5 blocs, façade vers un mur, kiosque sur un chemin, déplacement du palais, centre à 50 % de maisons, etc.). Chacun vérifie que le contrôle échoue, puis qu'il passe une fois le défaut corrigé. C'est la preuve que la preuve marche.

```
$ python -m unittest discover -s mod/tools/cite_imperiale -p "test_*.py"
.............................................
----------------------------------------------------------------------
Ran 45 tests in 11.228s

OK
```

Et la présence des 16 fiches concept (critère 4) :

```
$ python mod/tools/cite_imperiale/check_concepts.py
ids attendus : 16 (plan-circulation.json)
OK    banque_imperiale
OK    hotel_des_ventes
OK    etals_du_marche
OK    casino
OK    taverne_auberge
OK    eglise_et_clocher_portails
OK    tableau_des_groupes
OK    enchanteur
OK    tour_du_mage
OK    atelier_d_armes
OK    forge
OK    apothicaire
OK    ecuries
OK    stand_de_tir_a_l_arc
OK    bijouterie
OK    bazar
16 ids, 0 erreur(s)
```

### 2.4 Portes et façades, lot par lot (doit passer, et passe)

Exécution du **2026-12-03 à 08:52:09Z**, sur le commit `332000cf` et les fichiers du worktree, depuis sa racine. Extrait de `--variante toutes` : la ligne qui compte les lots, et les 6 nouvelles lignes « À valider ». Les trois variantes donnent les mêmes lignes ; `rigole` et `suppression` passent avec 0 erreur, le témoin `actuel` échoue au seul contrôle 3, et la sortie globale vaut 0.

```
$ python mod/tools/cite_imperiale/check_plan_logique.py --variante toutes
=== Plan logique — variante rigole ===
ERREURS (0)
À VALIDER PAR DUNCAN (39)
  [C4] quartier_residentiel_est_tes_huttes_terrasse_y78 : zone réservée : les maisons que ZonesLibres y pose ne sont pas déclarées lot par lot (question 11)
  [C4] quartier_residentiel_est_tes_huttes_terrasse_y82 : (idem)
  [C4] quartier_residentiel_est_tes_huttes_terrasse_y86 : (idem)
  [C4] quartier_residentiel_ouest_tes_huttes_terrasse_y78 : (idem)
  [C4] quartier_residentiel_ouest_tes_huttes_terrasse_y82 : (idem)
  [C4] quartier_residentiel_ouest_tes_huttes_terrasse_y86 : (idem)
  [les 33 lignes C7 du §3.1]
  Contrôle 1 : 1 composante(s) pour 75 nœuds
  Contrôle 4 : 25 lots contrôlés un par un (porte, façade, recouvrement) : etals_du_marche 14, maisons_a_colombages_ouest 3, maisons_a_colombages_sud_est 2, maisons_a_colombages_sud_ouest 2, rangee_grand_rue_ouest 4
RÉSULTAT : OK
[...]
SORTIE : 0
```

**La preuve mord.** Sonde du même instant, sur une copie du plan en mémoire (rien n'est écrit) : on retire ou on fausse un lot, et le contrôleur tombe. Le témoin, sans rien changer, donne 0 erreur. Pour chaque essai, le nombre d'erreurs et les premières lignes :

```
témoin (rien changé) -> 0 erreur(s)
sans les lots du groupe ouest -> 3 erreur(s)
    [C4] maisons_a_colombages_ouest : maisons (poly) sans « lots » : aucune façade ni porte pour ce qu'il contient
    [C9] maisons_a_colombages_ouest : empiète sur chemin « venelle_des_colombages » (54 cases) (-98, 77)
    [C9] maisons_a_colombages_ouest : empiète sur chemin « boucle_des_colombages » (120 cases) (-136, 94)
sans les lots des étals -> 1 erreur(s)
    [C4] etals_du_marche : marche (arc) sans « lots » : aucune façade ni porte pour ce qu'il contient
sans les lots de la rangée -> 1 erreur(s)
    [C4] rangee_grand_rue_ouest : pas de « porte » déclarée
maison SE m1 tournée vers le nord -> 2 erreur(s)
    [C4] maisons_a_colombages_sud_est.m1 : porte : aucun chemin ni place à ≤ 1 bloc (-99, 36)
    [C5] maisons_a_colombages_sud_est.m1 : la façade nord ne regarde pas le chemin le plus proche (ruelle_bazar, ruelle_bijouterie) (-99, 33)
sans le chemin ruelle_bazar -> 7 erreur(s)
    [C2] ruelle_bijouterie : impasse sans « fin » (-100.5, 52.5)
    [C4] ruelle_bazar : pas de « porte » déclarée
    [C4] maisons_a_colombages_sud_est.m2 : porte : aucun chemin ni place à ≤ 1 bloc (-87, 50)
    [C5] maisons_a_colombages_sud_est.m1 : regarde « ruelle_bazar » ≠ chemin le plus proche (ruelle_bijouterie)
```

Sept tests de plus (classe `Lots` de `test_check_plan_logique.py`) font la même chose sur des mini-plans : groupe sans lots, porte loin du chemin, lot tourné vers le mur, lot hors de son groupe, lots qui se recouvrent, arc d'étals sans lots, ruelle déclarée comme chemin.

```
$ python -m unittest test_check_plan_logique.Lots -v
test_arc_sans_lots ... ok
test_groupe_sans_lots ... ok
test_lot_hors_du_groupe ... ok
test_lot_porte_loin_du_chemin ... ok
test_lot_tourne_vers_le_mur ... ok
test_lots_qui_se_recouvrent ... ok
test_ruelle_est_un_chemin ... ok
Ran 7 tests in 0.326s
OK
```

---

## 3. À valider par Duncan, et préexistant

### 3.1 À valider par Duncan (39 lignes, 5 sujets)

Le contrôle 7 ne bloque pas ces lignes, mais il les liste : elles touchent des zones dont la décision revient à Duncan. **Rien n'y est déplacé ni supprimé** ; il s'agit de chemins neufs qui passent dessus.

| Sujet | Lignes | Ce qui est proposé | Pourquoi |
|---|---|---|---|
| **Zone palais** | 23 lignes : `avenue_du_palais`, `terrasse_du_grand_escalier` et `sol_de_la_plateforme` déclarés traversables ; `bras_palais_ouest/est` ; ponts `pont_volee_*_1` et `pont_bras_palais_*_1` | Deux bras qui partent du haut des volées, passent sur le rebord du Bassin haut et franchissent le Canal du palais sur des ponts, puis rejoignent l'avenue. Les piliers à urnes de la terrasse qui gênent sortent de la bande en B. | C'est la capture 04 : aujourd'hui, le joueur qui monte l'escalier tombe dans le bassin. Ni le palais, ni la plateforme, ni le bassin ne bougent. Question 7. |
| **Remparts** | 2 lignes : `diagonale_so` (17 cases de muraille), `liaison_route_se` (8 cases) | Une **poterne** dans le rempart à chacun des deux départs de route, SO et SE. | Les Routes SO et SE commencent dans `plan.json` à 2 blocs à l'intérieur du rempart, **sans porte dessinée** : aujourd'hui elles sont isolées (C1 de `--avant`). Toute liaison doit franchir la muraille. Question 10. |
| **Quartiers 26/27** | 8 lignes : `acces_quartier_{ouest,est}_{haut,bas}` | Quatre allées de 4 blocs qui partent des rues du Croissant vers une porte par zone (y78 et y86), sans rien déplacer. | Le contrôle 4 de groupe exige qu'une zone touche un chemin de rang 2 ou 3. Ce sont les parcelles de Duncan. Question 11. |
| **Maisons des quartiers 26/27** | 6 lignes C4 : une par zone `quartier_residentiel_*` | Rien : les maisons que `ZonesLibres` pose dans ces zones (deux par parcelle, porte sur la venelle sud de la parcelle) ne sont pas déclarées lot par lot. | Ce sont les parcelles de Duncan : y tracer des lots, c'est décider à sa place. Tout autre groupe ou arc sans lots est une erreur C4. Question 11. |
| **Fleuve** | 0 ligne | — | Aucun chemin neuf ne touche le fleuve. |

### 3.2 Préexistant

La section « Préexistant » du contrôleur est **vide dans les trois variantes** : aucun défaut de `--avant` ne survit dans le plan logique. En particulier, le seul recouvrement déjà présent (C9 : les maisons SO sur la barbacane de la porte sud, 16 cases) disparaît, parce que ce groupe sort du centre (§5).

---

## 4. Les anomalies 01 à 08

Pour chaque capture : ce qu'on voit, la cause trouvée dans le code ou dans les données, la règle du **plan** (prouvée en A par le contrôleur) et la règle du **générateur** (à faire en B, prouvée par un test JUnit). Les captures sont de Duncan, visite du 2026-12-03.

Une limite à garder en tête : **le contrôleur vérifie le plan, pas le code**. Les peupliers d'`Allees`, le décor des paliers de `GrandEscalier` ou les haies de `Verdure` sont posés par le générateur, ils ne figurent dans aucun JSON. Le contrôleur prouve que le plan réserve la place ; B prouvera que le générateur la respecte, avec le nouveau test `pathsClear`.

| Capture | Ce qu'on voit | Cause | Règle du plan (A) | Règle du générateur (B) |
|---|---|---|---|---|
| ![01](img/retours-duncan/01-arbres-sur-chemins-canal.webp) **01** | Arbres plantés sur la chaussée de l'axe sud, au bord du canal. | `decor/Allees` plante un peuplier tous les 13 blocs « sur le pavé juste au-delà du quai » de chaque canal qui traverse une rue. `decor/Verdure` boise les bandes libres au bord de l'axe. Le Canal sud occupe le milieu de la Grand-rue (±6 blocs avec les quais). | C6 : aucune emprise de décor dans une bande de chemin. L'axe sud a 12 blocs de chaussée libre ; le canal devient une rigole en x 7,5 ou disparaît (question 2). | **Masque de dégagement** commun, construit une fois depuis le plan : `Allees`, `Verdure`, `Lampadaires`, `ZonesLibres`, `Trees` (`CiteGenerator.clearOfTrees`) et `Jardins` n'y posent rien. Les peupliers passent derrière la bordure. Test `pathsClear`. |
| ![02](img/retours-duncan/02-escalier-palais-obstacles.webp) **02** | Obstacles sur les marches du grand escalier qui monte au palais. | `palais/GrandEscalier` pose son décor sur les bandes de marche : pavillons (palier B), orangers en bacs (C), piliers-portail en x local 2-3 et 27-28 (D), lampadaires de `lamps()` en x local 2 et 27 sur chaque palier. En travers, les marches sont en x local 1…11 et 18…28. | C6 avec les deux volées en chemins de rang 1 et les paliers A à D en places dégagées. | Décor des paliers limité aux parapets (x local 0 et 29) et à la bande centrale (12…17, rebords et bassins). Ce qui n'y tient pas disparaît. Test `pathsClear`. |
| ![03](img/retours-duncan/03-jardinieres-sur-escalier.webp) **03** | Jardinières au milieu d'un palier de l'escalier. | `GrandEscalier.landingA` : massifs posés au milieu du palier A. | Idem 02 : le palier A est une place dégagée. | Idem 02. |
| ![04](img/retours-duncan/04-fontaine-palais-chemins-a-relier.webp) **04** | Le haut de l'escalier débouche sur la fontaine du palais ; les chemins vers le palais ne sont pas reliés. | Le Bassin haut (cercle de rayon 12 en (0, -140)) et le Canal du palais occupent tout le passage entre la terrasse (z -130) et l'avenue (z -153). Aucun pont sur le Canal du palais. `--avant` : l'avenue est une composante isolée (C1), et la dernière marche de chaque volée tombe dans le bassin (C3, 3 cases). | C1 (un seul graphe, avenue comprise) et C3 (ponts déclarés). Bras ouest et est par le rebord du bassin, ponts sur le canal. Zone palais : à valider (§3.1). | Couche `rues` : poser les ponts déclarés **en plus** de ceux posés tous les 24 blocs. La vraie correction (bassin plus petit ou avenue raccourcie) touche la zone palais : question 7. |
| ![05](img/retours-duncan/05-tour-mage-sans-acces.webp) **05** | La tour du mage n'a aucun chemin d'accès. | `entree` vaut `null` : le générateur tourne la porte vers « le côté le plus proche d'une route » (`Site.java:288-324`). Aucun parvis. `Verdure` met une haie au contact. `--avant` : C4 et C5 sur la tour. | C4 : porte à 1 bloc au plus d'un chemin. La tour se décale de 8 blocs vers l'ouest et ouvre directement sur la diagonale SE, avec `parvis_tour_du_mage`. | Allées de porte et parvis pavés **avant** le décor ; `Verdure` ne met pas de haie dans un parvis. `Site.entrance()` lit `facade` et pose la porte à la position `porte`. Test `doorsReachPath`. |
| ![06](img/retours-duncan/06-defaut-toit-pignon.webp) **06** | Toit qui dépasse du pignon, pignon coupé. | Voir §6 : rive de pignon remplie en tuiles pleines (`Brush.java:436`, `:441` ; `Toiture.java:194`, `:199-201`). Capture localisée : une maison à colombages des groupes SE ou SO, côté pignon. | — (hors plan) | Correction H5 du §6. Test `roofsClosed`. |
| ![07](img/retours-duncan/07-entree-sans-chemin.webp) **07** | Une porte ouvre sur du pré, sans chemin vers la rue. | **Probable : la banque** (couverture d'ardoise, volets bleus, pièce d'or au-dessus de la porte, étals au premier plan). Sa porte est au nord, vers l'arc des étals, avec du pré entre les deux. `--avant` : C4 et C5 sur la banque. | C4 et C5 : la banque ouvre au nord sur l'`anneau_fontaine`, avec `parvis_banque`. | Idem 05. |
| ![08](img/retours-duncan/08-allees-coupees-canal.webp) **08** | Allées coupées par le canal, qui ne mènent nulle part. | Les diagonales SO et SE s'arrêtent à x ±22, à 16 blocs d'herbe des quais du Canal sud. Aucun pont sur les quais. `Verdure` comble le vide. `--avant` : C1, C2 et C3. | C1, C2 et C3 : les diagonales partent du bord de l'axe, la croix des échoppes fait le carrefour, un pont est déclaré à chaque croisement d'eau. | Pont posé à chaque croisement déclaré, et non plus seulement tous les 24 blocs. Test `pathsClear`. |

Captures en grand : [01](img/retours-duncan/01-arbres-sur-chemins-canal.webp) · [02](img/retours-duncan/02-escalier-palais-obstacles.webp) · [03](img/retours-duncan/03-jardinieres-sur-escalier.webp) · [04](img/retours-duncan/04-fontaine-palais-chemins-a-relier.webp) · [05](img/retours-duncan/05-tour-mage-sans-acces.webp) · [06](img/retours-duncan/06-defaut-toit-pignon.webp) · [07](img/retours-duncan/07-entree-sans-chemin.webp) · [08](img/retours-duncan/08-allees-coupees-canal.webp)

---

## 5. Le centre-ville sert le gameplay

### 5.1 Le hub

Le centre-ville est le polygone `hub` de `plan-circulation.json`. Il couvre la place de la fontaine et la place du croissant **en entier**, les emprises entières de la banque, de l'Hôtel des Ventes, du casino et de la taverne, et une bande de x -44 à x 37,5 le long de l'axe sud, de z 30 à la porte sud (z 138,5), élargie à l'est pour contenir le stand de tir. À l'est, la bande s'arrête juste derrière l'`allee_colonies` (x 35-36), l'allée de service de la rangée bijouterie-bazar : la rue sud et sa première rangée sont dedans, les parcelles colonie, de l'autre côté de l'allée, sont dehors (§5.2).

Au nord, le polygone suit le croissant (anneau de rayon 115 à 150 autour de (0, -140), de 55° à 125°) et le bord nord de la fontaine, un sommet tous les 2°. Il couvre donc ce que la fiche appelle « place, rue sud, abords de la fontaine » et ce que la conception (§5.3) exige « au minimum » : la fontaine entière et le croissant, la place du marché.

**Preuve** (2026-12-03, corrigé après le commit `db67afe8`, où le polygone s'arrêtait en z -5) :
- `test_hub_couvre_fontaine_et_croissant` vérifie, case par case, que chaque case des places `fontaine` et `croissant` est dans le hub. Sur l'ancien polygone, il manquait 1 114 cases de la fontaine et 4 338 du croissant : ce test aurait échoué.
- Le test L3 `test_hub_contient_le_centre` vérifie aussi sept points du croissant et du nord de la fontaine : (0, -28), (±60, -20), (±75, -25) et (±62, -42). Aucun n'était dans l'ancien hub.
- Le polygone n'ajoute que 2 cases hors de ces deux places, au raccord de la fontaine et du bord intérieur du croissant. Aucune emprise de bâtiment n'y touche.

**Un seul bâtiment de plus entre** : l'arc `etals_du_marche`, un service. Le croissant et la moitié nord de la fontaine ne portent rien d'autre que la place elle-même. Le contrôle 8 ignorait les étals (kind `marche`, absent de `HUB_KINDS`) ; il les compte désormais (§5.2). L'église n'est pas sur le croissant : son emprise est à 20 blocs de la place. Une version précédente de ce document disait le contraire.

La lecture large (« la place et ses abords », avec l'église et l'hôtel de ville) reste une décision de Duncan : question 15.

### 5.2 Le pourcentage

Contrôle 8, sortie du jour : **11 boutiques et services sur 11 bâtiments du hub, soit 100 %, marge 2** (seuil fixé à 80 % avant le travail, non assoupli). Ce chiffre porte sur le hub complet du §5.1, fontaine et croissant compris, étals du marché comptés, parcelles colonie sorties. Avant leur sortie, il valait 11 sur 13, soit 85 %, marge 0.

| Dans le hub | Catégorie |
|---|---|
| Banque, Hôtel des Ventes, casino, taverne, écuries, stand de tir, étals du marché | service (7) |
| Forge, apothicaire, bazar, bijouterie | boutique (4) |
| Puits de la Grand-rue, cour au linge | décor : hors du compte |
| Maisons ordinaires, parcelles de hutte | aucune |

**Le seuil seul ne suffit pas, le contrôle 8 dit donc aussi ce qui le rend solide :**
- **Aucune maison ordinaire dans le hub.** C'est une règle à part entière, plus seulement une part du pourcentage. Une maison qui entre dans le hub est une erreur du contrôle 8, même si le centre reste au-dessus de 80 % (test `test_maison_refusee_dans_le_hub_meme_au_seuil`). La fiche le demande en toutes lettres : « les maisons ordinaires vont aux bords ».
- **La marge est affichée.** Le contrôle 8 écrit combien de maisons ou parcelles de plus le hub supporte avant de passer sous le seuil (test `test_marge_du_centre`). Aujourd'hui : **marge = 2**. Avec les parcelles colonie dans le hub, elle valait 0 : à 11 sur 13, une parcelle de plus faisait 11 sur 14, soit 79 %. Leur sortie rend la réserve.
- **Tout ce qui entre dans le hub doit avoir une catégorie**, sinon c'est une erreur. Les onze coins de décor proches du centre (grand arbre à lanternes, bassin aux nénuphars, tonnelles, jardin à la française, kiosque, parvis, cimetière, pigeonnier, belvédère, statue) ont reçu la catégorie `decor`, avec leur raison. Ils restent hors du ratio si le hub s'élargit (question 15), au lieu de faire échouer le contrôle.
- **Les entrées sans catégorie sont listées** par le contrôle 8 : le palais (réservé) et les quatre terrasses des quartiers 26/27 (question 11). Elles étaient six avec la rangée de la Grand-rue ouest (question 4), retirée le 2026-12-07. Les trois ruelles n'y sont plus : ce sont des chemins (§1.6). Toutes sont hors du hub. Leur catégorie est une décision de Duncan ; tant qu'elle manque, aucune ne peut entrer dans le hub sans faire échouer le contrôle.

**Les deux parcelles colonie sortent du hub.** Ce sont des huttes à habitants : la fiche veut les habitations aux bords. Elles occupent le bloc x 38…63, z 83…120, de l'autre côté de l'`allee_colonies`, à 33 blocs de l'axe, derrière la bijouterie et le bazar, entre le centre et le rempart sud-est (10 à 22 blocs). Le polygone `hub` s'arrêtait en x 40,5 et mordait sur leurs trois premières colonnes (x 38 à 40). Il s'arrête maintenant en x 37,5, juste derrière l'allée, qui reste dans le hub avec la rangée de boutiques qu'elle dessert. Les deux parcelles sont listées dans `hors_centre` (§5.3).

**Preuve** : le contrôle 8 ne les liste plus, dans les deux variantes. `test_parcelles_colonie_au_bord_du_hub` vérifie, case par case, qu'aucune case des deux parcelles n'est dans le hub, que la bijouterie, le bazar, le stand de tir et l'allée y sont entiers, et que les deux parcelles figurent dans `hors_centre`.

**Pourquoi pas plus loin** : une sonde du même jour cherche, dans toute l'enceinte, un emplacement de 25 × 37 blocs (ou 37 × 25) libre de tout bâtiment, chemin, place, eau, rempart et zone réservée, en acceptant de recouvrir un décor. Elle ne trouve que leur bloc actuel. Les envoyer plus loin demande l'une des décisions de la question 3 : les quartiers 26/27, le faubourg sud-est hors les murs (avec la poterne de la question 10), ou des parcelles plus petites.

### 5.3 Ce qui sort du centre (`hors_centre`)

| Élément | Va vers | Pourquoi |
|---|---|---|
| Maisons à colombages SO | ancienne place de la forge (-98…-73, 57…73) | collées à la porte sud, et recouvrant la barbacane |
| Maisons à colombages SE | ancienne place du bazar (-105…-80, 30…50) | bordaient l'axe sud |
| Verger du boulevard | ancienne place de l'apothicaire (100…117, 55…72) | laisse l'axe aux boutiques |
| Parcelles colonie A et B (huttes à habitants) | bord est du centre (38…63, 83…120), derrière l'`allee_colonies`, hors du hub | quittent le bord de l'axe ; aucune place libre plus loin dans l'enceinte hors zones réservées (question 3) |

L'îlot sud-ouest, où se trouvaient le bazar, la bijouterie et la forge, devient résidentiel. Il est desservi par `rue_des_ruelles` et `allee_puits_des_voeux`. Les trois ruelles restent en place.

En échange, **six boutiques et services viennent border l'axe sud**, façade vers lui :
- à l'ouest (porte en x -7) : forge, apothicaire, écuries ;
- à l'est (porte en x 9, avec une allée et un pont-dalle sur la rigole) : stand de tir, bijouterie, bazar.

**Cité 80 % (2026-12-07)** : la rangée de boutiques du sud-ouest, sans vendeur, est retirée. Sur son emprise (x -59…-46, z 62…90) se posent la maison `m3`, chassée du groupe ouest par la nouvelle tour SO, et le dégagé `place_de_l_ancienne_rangee`. L'îlot sud-ouest en devient un peu plus résidentiel ; rien n'entre ni ne sort du hub.

**Surface des groupes de maisons déplacés** : le groupe SE passe de 1 320 à 500 blocs², soit environ 60 % de maisons en moins ; le groupe SO passe de 291 à 400 blocs². Le générateur remplit le polygone, il y aura donc moins de maisons SE (question 3).

### 5.4 Limite de la preuve pour les maisons

Chaque maison des trois groupes de maisons à colombages a maintenant **sa** porte dans le JSON, comme chaque étal (et chaque boutique de la rangée, retirée le 2026-12-07) (§1.6) : la preuve se fait **porte par porte** dès A (C4, C5 et C9 sur chacun des lots : 25 en A, 21 depuis la cité 80 %, §2.4). Le groupe, lui, reste compté une fois au centre-ville (C8).

Restent hors de cette preuve : les maisons que `ZonesLibres` pose dans les quartiers 26/27, réservés à Duncan (6 lignes « À valider », question 11). En B, `doorsReachPath` vérifiera en plus que la porte **générée** est bien à la position déclarée et qu'on rejoint un chemin à pied.

---

## 6. Les toits

Repris de `docs/oneshot/cite-toits-diagnostic.md`. Le diagnostic repose sur des vues **régénérées pendant ce chantier** : `CiteStructuresTest` lancé le 2026-12-03 à 05:08:01Z, BUILD SUCCESSFUL, vues datées de 05:08Z. Il n'utilise pas les vues anciennes de 00:56. Aucun fichier Java n'a été modifié. Les numéros de ligne correspondent au commit `ba499846`.

### 6.1 La capture 06

C'est une **maison à colombages** (`maisons/MaisonColombages`, deux étages, pente à 45°), très probablement des groupes SE ou SO près de la porte sud. On la voit côté gouttereau, le pignon à droite. Le crépi du pignon s'arrête à peu près au niveau de l'avant-toit ; au-dessus, un triangle plein de tuiles rouges d'un bloc d'épaisseur avance d'un bloc devant le mur. C'est à la fois « le pignon coupé » et « l'aile qui dépasse ».

Le même défaut se retrouve sur **toutes** les vues de toits à pignon régénérées : maisons, taverne, banque, HdV, rangée (retirée le 2026-12-07) et ruelles du sud, péage.

### 6.2 La cause principale : la rive de pignon en tuiles pleines (H5)

Sur un toit à deux pentes, la rangée de colonnes au bout du faîtage a un voisin « hors toit ». Le code donne à ce voisin la hauteur `yBase - 1`, puis remplit la colonne **en blocs pleins depuis `yBase` jusqu'au toit**. Chaque bout de faîtage devient un triangle massif de tuiles :
- `build/Brush.java:436` : `lowest = … ? yBase - 1 : top[ni][nk]` ;
- `build/Brush.java:441` : `for (int y = Math.max(yBase, lowest + 1); y < t; y++) c.set(…, m.full())` ;
- même logique dans `centre/Toiture.java:194` et `:199-201`.

Conséquences :
- avec un débord `over = 1` (maisons, taverne, banque, HdV, péage, forge, écuries…), le triangle de tuiles est **un bloc devant** le mur de pignon. Le crépi existe derrière, mais il est caché, avec les colombages et la fenêtre ;
- avec `over = 0` (rangée du sud, ruelles, façades du palais), le triangle de tuiles **est** le plan du pignon : `setIfAir` trouve des tuiles et ne pose aucun crépi.

### 6.3 Les hypothèses de départ

| | Verdict |
|---|---|
| **H1** — l'aile basse qui déborde hors des murs d'une aile haute | **Infirmée telle que formulée, variante confirmée sur la banque** : les ailes en croix, plus raides que le corps principal, ont leur rangée de débord arrière qui tombe dans les murs du corps, au-dessus de son toit. `insideWalls` ne l'écarte que si elle est plus basse (`Toiture.java:238`). Cela fait des « dents » en escalier qui sortent de la pente principale. |
| **H2** — pignon arrêté à la hauteur d'une aile plus basse | **Non observée**, possible en code (`Toiture.java:246-266`). Ce n'est pas la cause de la capture 06. |
| **H3** — maisons : encorbellement hors du pignon | **Infirmée** : toit, pignon et murs reçoivent la même boîte. Le crépi est posé, mais caché par H5. |
| **H4** — `Brush.roof` sur boîtes accolées de hauteurs différentes | **Confirmée à la marge** pour la rangée du sud (retirée le 2026-12-07) ; ailleurs (péage, ruelles, église), H5 seule. |

### 6.4 Vues probantes

| Vue | Ce qu'elle montre |
|---|---|
| ![maison haute](img/cite-toits/maison-haute-iso.png) | Maison à colombages, pente 2 : pignon entièrement en tuiles pleines (H5 ; H3 infirmée). |
| ![maisons SE](img/cite-toits/maisons-sud-est-iso.png) | Le groupe probable de la capture 06 : tous les pignons en tuiles pleines. |
| ![taverne est](img/cite-toits/taverne-est.png) | Pignon est de l'auberge : triangle de tuiles, aucun crépi (H5 via `Toiture`). |
| ![banque](img/cite-toits/banque-iso.png) | Ailes en croix qui sortent de la pente principale (variante de H1). |
| ![rangée du sud, retirée le 2026-12-07](img/cite-toits/sud-rangee-iso.png) | `over = 0` : pignons en tuiles, ressauts entre maisons (H4 + H5). |
| ![péage](img/cite-toits/peage-iso.png) | `Brush.roof` simple : rive en tuiles pleines (H5). |

Ce sont des rendus de test, pas le jeu.

### 6.5 La correction, décrite pour B

1. **H5, prioritaire** : elle corrige la capture 06 et presque tous les toits. Pour une colonne de bord, ne prendre `yBase - 1` (`base - 1` dans `Toiture`) que pour le voisin hors toit **dans le sens de la pente**, côté égout. Côté pignon, prendre la hauteur de la colonne elle-même. La rive se réduit alors à une marche et sa contremarche renversée, et le pignon de crépi en retrait devient visible, avec ses colombages et sa fenêtre. Quand `over = 0`, remplir le pignon **avant** le toit, ou en `set` jusqu'à `t - 1`. Fichiers : `Brush.roof` (`:431-442`), `Toiture.build` (`:189-202`), et le cône de `Brush` (`:552-561`) si le cas s'y présente.
2. **Variante de H1** : dans `Toiture.build`, ignorer le débord arrière d'une aile en croix là où il tombe dans les murs d'une autre aile, **quelle que soit sa hauteur** (étendre `insideWalls`, `:234-244`). Sinon, prolonger l'aile en croix jusqu'à la pente principale (vraie noue).
3. **H2** : remplir les pignons après la fusion des ailes, sur la carte de hauteur finale (`Toiture.java:220-226`), par précaution.
4. **H3** : rien à corriger. **H4** : la correction H5 suffit.
5. **Preuve en B** : nouveau contrôle `CiteChecks.roofsClosed`, appelé partout où `roofsClimb` l'est déjà : aucune tuile hors des murs et du débord autorisé, aucune colonne de pignon dont le crépi s'arrête sous le toit ou le dépasse, aucune colonne de rive pleine sur plus de 2 blocs de haut.

La banque, l'HdV et le casino sortent de `Toiture` avec leur concept (temple à fronton, halle, cube à toit plat) : leurs défauts de pignon disparaissent avec la structure.

---

## 7. Entorses et limites connues

Ce qui passe le contrôleur, mais au prix d'une entorse ou d'une approximation. Rien n'a été assoupli dans le contrôleur pour y arriver.

**Le plan :**
1. **Bassin haut et haut de l'escalier.** Le cercle du bassin empiète sur la dernière marche des deux volées (3 cases chacune, déjà vues par `--avant`) et occupe tout le passage vers l'avenue. Entre les parterres d'honneur et le bassin, il ne reste qu'une colonne libre. Les bras passent donc **sur le rebord du bassin**, par des ponts déclarés. La vraie correction touche la zone palais (question 7).
2. **Rigole en x 7,5, pas en x 8** : elle occupe les cases 6 à 8, juste derrière la chaussée. En x 8, les bâtiments de l'est seraient à 5 blocs de l'axe, et la traverse deviendrait « le chemin le plus proche » au contrôle 5. Elle va de z 42 à z 134 : elle naît à la croix des échoppes, pas dans la fontaine.
3. **`anneau_fontaine` est un fer à cheval.** L'arc `etals_du_marche` (r 144…149 autour de (0, -140)) traverse la place de la fontaine dans le JSON. Le générateur n'y pose pas d'étal (`place/Marche.java`, `FOUNTAIN_CLEAR = 19`), mais le JSON ne le dit pas : un anneau complet tombait au contrôle 6.
4. **Le stand de tir garde son emprise de 45 × 20**, façade sur le petit côté (20) vers l'axe : la structure est à reprendre (C10).
5. **Hauteurs des emprises déplacées** : reprises des voisins (y 72 à 80), sans comparaison à `CiteTerrain`. Les écuries (y 72) jouxtent l'apothicaire (y 77) : à vérifier en B.
6. **Peu de maisons dans les groupes.** Avec des maisons de 10 à 16 blocs sur 12 à 18 (`MaisonColombages`), le groupe ouest n'en tient que 3, les groupes SO et SE 2 chacun (§1.6). Le reste devient jardin. Plus de maisons demanderait des lots plus petits que ceux du générateur.
7. **Portes déclarées = intentions.** En A, rien ne relie le point `porte` à la porte réellement générée : `Site` ne fixe que le côté. B doit poser la porte à cette position, et `doorOnEntrance` vérifiera la position à ±1 bloc.

**Le contrôleur (non modifié, limites relevées pendant le travail) :**
1. **Les ruelles sont des chemins** (corrigé le 2026-12-03, §1.6) : un chemin peut porter la `ref` d'un élément, qui cesse alors d'être un bâtiment. Plus de porte ni d'allée inventées pour elles.
2. **L'arc des étals est vu comme continu**, alors que le générateur laisse un passage de 3 blocs tous les 8 blocs. Aucun chemin ne peut donc traverser le marché dans le plan, même là où le jeu le permet.
3. **Un pont n'a aucun contrôle d'extrémité** (C2) : rien n'empêche un « pont » de servir d'allée. Ce n'est pas exploité ici : les ponts ne couvrent que l'eau, plus 1,5 bloc de part et d'autre.
4. **Contrôle 10** : le message garde la largeur de l'emprise d'origine, même si un `deplace` la tourne. Il est juste pour les six cas actuels, aucune emprise n'ayant été tournée.
5. **Le hub contient désormais la fontaine et le croissant** (corrigé le 2026-12-03, §5.1). Le contrôle 8 porte sur ce hub complet ; le test L3 et `test_hub_couvre_fontaine_et_croissant` le vérifient.

---

## 8. Liste chiffrée du chantier B

Recomptée depuis `plan-circulation.json` (L1) et `cite-imperiale-concepts.md` (L9). Durées : temps d'agent estimé, hors attente de Duncan.

### 8.1 Les comptes

| Poste | Compté dans L1 / L9 |
|---|---|
| Chemins | **36** : 6 de rang 1, 6 de rang 2, 24 de rang 3. 2 existent déjà (les volées) ; 8 remplacent une route actuelle ; 3 sont les ruelles existantes, devenues chemins ; 23 sont neufs. |
| Lots (§1.6) | **21** : 14 étals, 7 maisons (dont `m3`, autonome depuis la cité 80 %), chacun avec sa porte. 25 avant le retrait des 4 boutiques de la rangée le 2026-12-07. |
| Places | 16, dont 12 existantes (fontaine, croissant, terrasse, avenue, 8 paliers) et 4 neuves (croix des échoppes, parvis de l'HdV, du casino, de l'église). |
| Ponts déclarés | **13**, dont 4 sur la zone palais. |
| Parvis dégagés | **11**. |
| Éléments déplacés (`deplace`) | **14** : 8 boutiques et services (forge, apothicaire, écuries, stand de tir, bijouterie, bazar, tour du mage, atelier d'armes), 2 parcelles colonie, 2 groupes de maisons, 2 décors (verger, cour au linge). |
| Rotations de façade (C10) | **6** : HdV, casino, enchanteur, stand de tir (structures à reprendre) ; parcelle de l'hôtel de ville et parcelle colonie A (parcelles de hutte : seul le côté d'entrée change, question 12). |
| Concepts à construire | **15** (le tableau des groupes est retiré le 2026-12-03). Refonte de la structure : banque, HdV, casino (enveloppe), forge, tour du mage, bijouterie (façade) = 6. Ajouts sur la structure existante : taverne, écuries, atelier d'armes, enchanteur, apothicaire, bazar, stand de tir, étals, église = 9. |
| Blocs Blockbench des concepts | **53** entrées « Blocs Blockbench » des 15 pages (56 avant le retrait du tableau des groupes ; la bourse de l'HdV remplace le marteau, sans changer le compte) (le crépi bleu nuit, commun à l'HdV et à l'enchanteur, compté une fois). Plusieurs sont des **pièces géantes** qui seront des assemblages de plusieurs tuiles (pièce d'or, bourse, marteau, livre, gemme, fiole, arc…) : le nombre de fichiers de modèle sera plus élevé, selon la réponse à la question 5. |
| Palettes encore en vanilla | **15** (`passation-cite-imperiale.md §7`) : `tuile_rouge_sombre`, `tuile_brune`, `crepi_blanc`, `crepi_ocre`, `colombage_brun`, `plancher`, `pierre_taillee`, `pierre_chainage`, volets, portes, vitres, rambarde, cheminée, haie, lanterne suspendue. |
| Blocs sans modèle en jeu | **15** (fiche §B) : cause à trouver avant tout nouveau modèle. |

La conception estimait 30 à 40 blocs d'enseigne ; le recompte en donne **53** (56 avant le retrait du tableau des groupes), d'où le poste Blockbench revu à la hausse.

### 8.2 Les durées

| Poste | Contenu | Fichiers ou classes | Durée |
|---|---|---|---|
| Plan appliqué au générateur | Annexe chargée ; `CitePlan` lit chemins, places, ponts, dégagés, variante d'eau retenue, traversables, façades et portes ; masque de dégagement ; 22 chemins neufs et 8 remplacés pavés ; 13 ponts ; allées de porte avant le décor ; `Allees`, `Verdure`, `Lampadaires`, `ZonesLibres`, `Trees`, `Jardins`, décor des paliers de `GrandEscalier` (dont `lamps()`) ; `QuartierMaisons`, `Rangee` (retirée le 2026-12-07) et `Marche` posés sur les 25 lots déclarés ; tests `pathsClear` et `doorsReachPath` | `CitePlan`, `Site`, `rues/*`, `decor/*`, `maisons/QuartierMaisons`, `sud/Rangee`, `place/Marche`, `palais/GrandEscalier`, `CiteChecks` | ≈ 4 h |
| Déplacements et rotations | 14 éléments déplacés, 6 rotations, hauteurs à confronter à `CiteTerrain` | `plan.json` et annexes | ≈ 1 h 30 |
| Toits | H5, variante de H1, H2 par précaution, `roofsClosed` | `Brush`, `Toiture`, `CiteChecks` | ≈ 1 h 30 |
| 15 blocs sans modèle | Trouver la cause, corriger | ressources `assets/`, enregistrement | ≈ 1 h |
| Services | Stock initial de l'HdV, 5 textures de chevaux, catalogues du sud et `SudShopsTest` | — | ≈ 1 h 30 |
| Monde `Cite_test` propre | Nom affiché « Cite_test », sans la colline striée, `publishSave` | `mod/env/saves.json` | ≈ 45 min |
| 16 concepts construits | 6 refontes (≈ 40 min) + 10 ajouts (≈ 20 min) + clignotement du casino (code, ≈ 30 min) | structures `centre/*`, `sud/*`, `jeux/*`, `eglise/*` | ≈ 7 h 30 |
| Blockbench | 15 palettes + 53 pièces de concept, export, intégration au kit | `art/*.bbmodel`, `assets/` | ≈ 7 à 8 h |
| Captures au regard du joueur et 2 tours de vérification | Marche sur l'axe sud, sur la place, depuis le palais | — | ≈ 3 h |
| Build, JUnit, GameTests, `checkEnv` | — | — | ≈ 1 h |
| **Total** | | | **≈ 29 à 30 h d'agent** |

C'est **près de trois fois les 10 h** proposées par la fiche pour B. D'où la proposition de couper B en deux, avec un point de validation entre les deux.

### 8.3 Proposition B1 / B2

| | Contenu | Durée | Ce que Duncan voit à la fin |
|---|---|---|---|
| **B1 — une ville lisible** | Plan appliqué, déplacements et rotations, toits, 15 blocs sans modèle, services, monde `Cite_test` propre, captures au regard du joueur, build et tests | ≈ 13 h | Une ville où l'on marche de la porte sud au palais sans obstacle, chaque porte reliée à un chemin, les boutiques en bord d'axe, des toits fermés. Les boutiques ont encore leur ancienne apparence, à leur nouvelle place. |
| **B2 — des boutiques qui disent ce qu'elles sont** | 16 concepts construits, Blockbench (palettes et pièces d'enseigne), captures et vérification | ≈ 17 h | Chaque boutique reconnaissable de loin, enseignes en grand, plus aucune palette vanilla. |

B1 ne dépend d'aucune modélisation Blockbench, sauf si la cause des 15 blocs sans modèle l'exige. B2 démarre sur un plan déjà construit et vérifié, donc sans risque de régénération complète pour une erreur de plan.

---

## 9. Questions pour Duncan

Décisions réservées ou ambiguës. Aucune n'a été tranchée par le chantier A.

1. **Validation du plan de circulation et de chaque concept.** C'est le point d'arrêt du chantier A.
2. **Canal sud** : rigole latérale (x 7,5) ou suppression ? Les deux variantes passent le contrôleur. Garder le canal au milieu de l'axe (variante `actuel`) empêche d'en faire une rue lisible : le contrôle 3 échoue.
3. **Parcelles colonie A et B** (ses huttes) : elles quittent le bord de l'axe et sortent du hub, au bord est du centre, derrière l'allée des colonies (§5.2). Aucune place libre plus loin dans l'enceinte hors zones réservées. Les envoyer plus loin (quartiers 26/27, qui sont à lui ; faubourg sud-est hors les murs, avec une poterne ; ou parcelles plus petites) ? Et accepter que le groupe de maisons SE perde environ 60 % de ses maisons en changeant de place ?
4. **Rangée de boutiques SO et ruelles** (`sud_rangee`, `sud_ruelle`) : elles n'ont pas de vendeur. *Réglé en partie : la rangée est retirée le 2026-12-07 (cité 80 %) ; les ruelles sont des chemins.* Leur donner des métiers existants, ou les traiter comme des maisons, donc hors du centre ?
5. **Enseignes géantes** : un modèle de bloc tient dans 3 × 3 × 3 blocs au plus. Assemblage de blocs-tuiles (simple, reste dans le kit) ou rendu de block entity (plus libre, plus de code) ? C'est un choix d'architecture durable.
6. **Durée de B** : environ 29 h au lieu de 10 h. Accepter, ou couper en B1 (≈ 13 h) puis B2 (≈ 17 h) ?
7. **Zone palais** : les deux bras sur le rebord du Bassin haut, leurs ponts sur le Canal du palais, l'avenue, la terrasse et la plateforme déclarées traversables, le retrait des piliers à urnes de la bande. Rien ne déplace le palais ni la plateforme. Accord sur chacun ? Ou préfère-t-il réduire le bassin ou raccourcir l'avenue ?
8. **« La façade regarde le chemin le plus proche »** : le contrôleur applique la lettre de la fiche (le plus proche, sans compter l'allée propre du bâtiment). Une autre lecture, plus proche de sa règle « ceux qui bordent la rue sud la regardent », ferait primer le chemin de rang le plus faible à portée. Laquelle veut-il ?
9. **Couleur des particules de la banque** (mémoire `landmark-particles` : une couleur propre, pas encore choisie). Aucune n'est proposée.
10. **Poternes** : les Routes SO et SE commencent à l'intérieur du rempart, sans porte. Les relier au réseau demande une poterne à chacun des deux départs. Accepte-t-il de percer le rempart, ou faut-il laisser ces routes isolées ?
11. **Quartiers 26/27** : quatre allées d'accès y sont tracées, avec une porte par zone, pour que chaque zone touche un chemin. Veut-il ces allées dans ses parcelles ? Sinon, le contrôle de groupe doit ignorer ces zones. Et les maisons que `ZonesLibres` y pose : faut-il les déclarer lot par lot, comme celles des groupes (§1.6), ou les laisser au générateur ?
12. **Parcelle de l'hôtel de ville** : sa façade passe du sud à l'ouest, vers la volée est de l'escalier. C'est sa hutte : accepte-t-il ce changement de côté ?
13. **Couverture de l'église** : passer en ardoise, ou garder ? (fiche concept 15.)
14. **Portes décentrées** de l'atelier d'armes et de l'apothicaire : vitrine des deux côtés de la porte, ou exception justifiée ?
15. **Jusqu'où va le centre-ville au nord ?** Le hub contrôlé contient la fontaine entière et le croissant (§5.1). Deux lectures :
    - **la place seule** : la fontaine entière et la place du croissant. Seul l'arc des étals entre ; avec les parcelles colonie sorties (§5.2), le centre est à 11 sur 11, soit 100 %. C'est la lecture de la conception, appliquée au polygone et prouvée par le contrôle 8 ;
    - **la place et ses abords** : les bâtiments à 14 à 20 blocs de la place. L'église compte comme service. La parcelle de l'hôtel de ville compte comme parcelle de hutte. Le compte passe alors à 12 sur 13, soit 92 % (13 sur 14 avec le tableau des groupes, retiré depuis) (il était à 12 sur 15, soit 80 %, quand les parcelles colonie étaient dans le hub). Les quartiers 26/27, à 7 blocs du croissant, entreraient eux aussi. Ce sont ses parcelles, et ils n'ont pas de catégorie : il faudrait lui demander laquelle leur donner. S'ils comptent comme parcelles de hutte, le centre passe sous le seuil. Les décors (grand arbre à lanternes, bassin aux nénuphars, tonnelles) devraient aussi recevoir une catégorie.

    Laquelle veut-il ?

**Ce qui n'a pas été fait** : rien de ce plan n'a été vu en jeu. Les preuves sont celles du contrôleur, de ses tests et des rendus vus du ciel. Le test en jeu par un humain vient avec B.

---

## 10. Appliqué en B1

Chantier B1 « une ville lisible », workflow `cite-b1`, branche `feature/cite-imperiale`, du 2026-12-03 13:20Z au 2026-12-03 18:40Z (deux tours de vérification). Rien n'est poussé. La visite guidée et le tableau avant/après sont dans [`passation-cite-b1.md`](passation-cite-b1.md). Les captures sont dans `mod/docs/img/cite-b1/`, et leurs poses dans `mod/docs/oneshot/cite-b1-poses.txt`. Les heures sont en UTC ; `git log` les affiche en heure de Paris (+1 h).

### 10.1 Ce qui est fait

| Point de la fiche | Fait | Commits |
|---|---|---|
| Données du plan | Le tableau des groupes est retiré (plan, générateur, documents) : sa place devient `parvis_eglise_est`. La bourse remplace le marteau dans la fiche de l'HdV. L'annexe `plan-circulation.json` est active, avec la variante `rigole` par défaut. | `bc3c29e2` |
| Plan lu par le générateur | `CiteCirculation` lit chemins, places, ponts, dégagés, traversables, façades et portes. Il applique les 14 déplacements et les 6 rotations, ainsi qu'un masque de dégagement commun (`Allees`, `Verdure`, `Lampadaires`, `ZonesLibres`, `Trees`, `Jardins`, paliers du `GrandEscalier`). | `00691d9e`, `64dc0062` |
| Rues | Pavage par rang, places et parvis pavés avant le décor, rigole sans quai en x 7,5, un pont à chaque croisement déclaré. Les remparts ne sont percés que là où passent les rues voulues. Les chemins se nivellent en marches d'un bloc, et les ponts gardent toute leur largeur (rambardes hors du tablier). | `0e32f6ad`, `8596322e` |
| Décor sous masque | Plus rien n'est posé sur un chemin, une place, un parvis ou un palier : ni massif ni marche au pied des courtines, ni margelle, ni étal. Le parapet du palier B est refermé côté hôtel de ville. La cour au linge passe en 11 x 11 et ne touche plus le rempart. Le pied du grand escalier est dégagé (grand arbre, saule, peupliers). | `76674511`, `4d9fef41`, `386d2c4e`, `d17d4f2d`, `d37e1d80` |
| Portes | Chaque porte de boutique et de maison donne sur sa rue. Les cours de l'HdV et du casino sont rouvertes. Banque, taverne, palais et église ont un portail au bord de leur emprise, au point déclaré. Le portail de l'HdV rejoint la porte de la halle par un porche couvert. L'allée de la parcelle de l'hôtel de ville part du palier C, de plain-pied. | `19db7db8`, `f1bff2ab`, `0a120a45`, `6f54babb`, `386d2c4e` |
| Entrée de la place | Le muret qui barrait l'axe sud vers z 30 a disparu : l'axe monte vers la place d'un bloc tous les 4 blocs (`CiteTerrain.rampToSquare`). | `b1e65445`, `7f7e4b1a` |
| Toits | H5 : la rive de pignon n'a plus qu'une marche, et le pignon en crépi monte jusqu'au toit. La contremarche des toits raides reste en tuiles. Variante de H1 : le débord arrière des ailes de la banque est coupé. H2 est traité par précaution. Test `roofsClosed`. | `c4d80f40`, `5a07fe8b` |
| 15 blocs sans modèle | **Réparés.** Cause : Blockbench exportait pour la dernière version (angles libres), que 1.21.1 refuse. Les 15 projets sont repassés en cible 1.9-1.21.5 et réexportés depuis Blockbench : les quarts de tour sont reportés dans la géométrie, et le reste est ramené à l'angle permis le plus proche. `kb.js` le fait à chaque export. Le test `kitModelsLoadIn1211` ne tolère plus aucun modèle. Le `latest.log` du client de captures (17:52Z à 18:09Z) ne contient aucun « Failed to load model ». Les captures `bloc_01` à `bloc_15`, `blocs_rangee*`, `situ_*` et `blocs_repares_*` ont été reprises à 18:10Z. | `2b61164b`, `9b167a1a`, `21437a29` |
| Services | Les catalogues du sud sont rétablis (`SudShopsTest` au seuil 10), et les offres ajoutées ont leur catégorie. L'HdV a un stock de départ. Les 5 chevaux portent leur robe : une couche de rendu sur le cheval vanilla, sans nouvelle entité (§10.3). | `cebd0c04`, `d17d4f2d`, `79f11000` |
| Tests remis d'aplomb | Quatre tests visaient encore le plan d'avant B1 (stand de tir, porte sud, sentiers), et deux GameTests échouaient à tort (butte du palais, stock de l'HdV). | `6b629a6e`, `38a06dcd`, `0dd94292` |
| `Cite_test` | Le scénario `cite` le régénère de rien, sur un monde plat dont la surface est en Y -40. Son nom affiché est « Cite_test », la colline striée a disparu et le spawn est devant la porte sud. Sa recette est versionnée dans `mod/tools/cite_test_world.sh`. Il est republié après les correctifs du tour 1 (2026-12-03 18:46Z). | `948e5723`, `8cbe4b6a`, `83c84787` |
| Captures au regard du joueur | Les captures RouteShot sont prises sur une copie jetable de `Cite_test`, supprimée ensuite : axe sud, place, escalier, terrasse, ciel, bords de zone, toits, les « après » des anomalies 01 à 08, les 15 blocs et les blocs en situation, les chevaux. Plusieurs lots sont antérieurs aux correctifs du tour 1 (§10.3). | `ff3ccae2`, `7f7e4b1a`, `79f11000`, `21437a29` |

**Choix du plan validé appliqués tels qu'écrits** (questions du §9, rien d'autre n'a été inventé) :
- Q3 : les parcelles colonie A et B sont au bord est du centre, derrière l'allée des colonies.
- Q4 : la rangée SO et les ruelles sont sans catégorie, découpées en lots (rangée retirée le 2026-12-07).
- Q8 : la façade regarde le chemin le plus proche.
- Q10 : seules les rues voulues percent le rempart.
- Q11 : les quatre allées d'accès aux quartiers 26/27 sont tracées.
- Q12 : la parcelle de l'hôtel de ville a sa façade à l'ouest.
- Q15 : le hub, c'est la place seule.
- Q13 (ardoise de l'église) et Q14 (portes décentrées) touchent des structures : elles relèvent de B2. Q9 (couleur des particules de la banque) n'est pas tranchée.

### 10.2 Preuves, datées

`check_plan_logique.py --variante rigole`, relancé le 2026-12-03 à 18:31Z :

| Source | Erreurs | À valider | Préexistant | Résultat |
|---|---|---|---|---|
| Le JSON du plan (`src/main/resources/.../cite_imperiale`) | **0** | 39 | 0 | OK |
| Le plan réellement généré (`--res build/cite-plan-effectif`, export `CitePlanExport` du 2026-12-03 18:12Z, postérieur au dernier commit de code) | **0** | 39 | 0 | OK |

Avant le tour 1, le plan généré donnait 8 erreurs : `allee_hotel_de_ville` en impasse (C2), aucune porte trouvée pour 6 éléments, et la porte de la taverne décalée (C4). Elles sont levées par les portails au bord (banque, taverne, palais, église), par le point déclaré gardé pour les parcelles nues (hôtel de ville, colonies A et B) et par l'allée de l'hôtel de ville tirée depuis le palier C (`0a120a45`, `386d2c4e`). Les portails se jugent en jeu, et leur apparence sera reprise en B2.

Tests, sur le code de `7f7e4b1a` (dernier commit de code) :
- **JUnit** : 438 tests, 0 échec et 0 erreur au passage de 18:22Z. Repassé à 18:35Z-18:46Z pour cette mise à jour (`./gradlew test`, BUILD SUCCESSFUL) : 439 tests, 0 échec, le 439e étant `PoteauSondeTest`, ajouté non commité par un autre agent du tour 2. Ce passage a refait l'export `CitePlanExport` (18:36Z), et le contrôleur y reste à 0 erreur. En particulier, `CitePathsTest.pathsClear` donne 0 case bloquée sur 9 927, et `CiteDoorsTest.doorsReachPath` est vert sur toutes les portes. `CitePreviewTest`, `CoinsVueTest`, `RuesDecorTest`, `ShopCatalogTest`, `SudShopsTest`, `KitResourcesTest` (dont `kitModelsLoadIn1211`), `RobesTest`, `CiteAxeSudTest` et `PiedEscalierTest` sont verts.
- **GameTests** : « All 119 required tests passed », passage de 18:23Z (`run/gametest.log`).

### 10.3 Écarts et ce qui n'est pas fini

- **`Cite_test` republié.** La première publication (15:50Z, `948e5723`) précédait le tour 1. Le monde a été régénéré puis republié à 18:46Z (`83c84787`), avec les rues nivelées, la rampe de la place, les portails, l'allée de l'hôtel de ville, le pied d'escalier dégagé et les robes des chevaux. Les 15 blocs sont réparés dans les ressources du mod : ils s'affichent dès que le mod est à jour.
- **Captures antérieures aux correctifs.** Les 48 captures de 17:03Z (axe sud 1 à 4, porte sud, place, escalier, terrasse, ciel, bords, toits, « après » 01 à 08, `muret_avant_z34`) ont été prises avant les correctifs du tour 1 : elles ne montrent ni les rues nivelées, ni les portails au bord, ni le pied d'escalier dégagé, et les blocs du kit y sont encore violet et noir. Seuls sont postérieurs : `axe_sud_5_z48`, `axe_sud_6_z34` et `muret_apres_z40` (17:52Z), les 3 vues des chevaux (17:46Z) et les 29 vues des blocs réparés (18:10Z). Toutes ont été prises sur une copie régénérée localement, pas sur le monde publié.
- **Chevaux** : la robe passe par une couche de rendu sur le cheval vanilla, pas par une entité `cheval_imperial` (`79f11000`). La sauvegarde ne garde qu'une chaîne dans les données du cheval. Les robes ont été générées par un script sur le patron du modèle vanilla, pas peintes à la main ; leur source à retoucher dans Blockbench est `art/cite-ecuries/chevaux.bbmodel`. Le choix de cette solution, à la place de l'entité de la conception, est à confirmer par Duncan.
- **`checkEnv`** (2026-12-03 17:07Z, worktree `mc-cite-imperiale`) : aucun `PROBLÈME`, mods conformes à `env/mods.txt`. Deux avertissements : 7 configs modifiées par rapport à `env/config` (`donjon-common.toml`, `interregne-server.toml`, les trois `minecolonies-*.toml`, `shouldersurfing-client.toml`, `fabric/indigo-renderer.properties`) et 27 fichiers locaux absents de `env/config` (FancyMenu surtout). Ce sont des réglages écrits dans le `run/` du worktree par les clients et serveurs de test du chantier ; ils ne sont pas recapturés, car `captureConfig` publierait ces réglages de test dans l'environnement partagé.
- **Vu sur les captures de 17:03Z, à confirmer en marchant** :
  - **Bras ouest du palais** : des bornes de pierre et une trappe sombre sont au bord du bassin, sur le bras (`escalier_7_bras_ouest`).
  - **Haut des volées** : un pilier à pommeau reste au bord gauche (`escalier_6_haut`), et deux piliers à pommeau jaune sont au pied de l'escalier (`apres_02_escalier`). Ils semblent sur les têtes de parapet, hors des bandes de marche.
  - **Vue du ciel** (`ciel_vertical`, à 183 blocs au-dessus de la place) : elle est voilée par le brouillard de distance. On y lit l'axe, la place, le croissant et l'escalier, pas le détail.
- **Bords de zone** : aucune eau répandue. Le fleuve finit dans sa tranchée, et le sol plat (Y -40) la ferme à l'ouest comme à l'est (`bord_ouest_sortie_fleuve`, `bord_est_sortie_fleuve`).
- **Rien n'a été testé en jeu par un humain.** Les preuves sont le contrôleur, les tests et les captures.

### 10.4 Ce qui reste pour B2

Inchangé par rapport au §8.3 : les 15 concepts de boutiques et de services construits (dont la bourse géante de l'HdV), les enseignes géantes (question 5), le clignotement du casino, les 15 palettes vanilla et les 53 pièces Blockbench. S'ajoutent, venus de B1 :
- l'apparence des portails au bord (banque, taverne, palais, église) et du porche de l'HdV ;
- Q13 et Q14, qui touchent les structures.

Les 15 blocs sans modèle, le muret de l'entrée de la place, les tests rouges et les 8 erreurs du contrôleur sur le plan généré ne partent pas en B2 : ils sont levés dans B1 (§10.1 et §10.2).

---

## 11. Réduction à 80 % (chantier `cite-reduction`)

Chantier `cite-reduction`, workflow lancé le 2026-12-07 à 13:02Z, branche `feature/cite-reduction` tirée de `feature/cite-imperiale` au commit `4b118d3e`. Ce commit est la **référence 100 %** : la branche `feature/cite-imperiale`, le worktree `mc-cite-imperiale` et le monde `Cite_test` n'ont pas été modifiés, pour que Duncan puisse comparer (demande du 2026-12-07). Rien n'est poussé. La visite des deux mondes et les questions ouvertes sont dans [`passation-cite-reduction.md`](passation-cite-reduction.md) ; la conception est `docs/oneshot/cite-reduction-conception.md`. Les heures sont en UTC ; `git log` les affiche en heure de Paris (+1 h).

### 11.1 L'enceinte

```
hexagone 100 % : (0,-300) (245,-175) (245,80)  (0,150) (-245,80)  (-245,-175)   aire 172 725 blocs²
hexagone  80 % : (0,-300) (224,-175) (140,115) (0,150) (-140,115) (-224,-175)   aire 138 460 blocs²  (80,16 %)
```

- **Aire** : 80,2 % de la référence, dans la marge de la fiche (80 % ±3). Emprise 448 × 450 blocs, au lieu des « environ 440 × 400 » annoncés au cadrage : la profondeur est tenue par la chaîne fixe du nord (croissant, escalier, Bassin haut, canal, avenue, palais, jardin secret), d'un seul tenant de la fontaine à z -277. Seule l'aire est le critère mesuré.
- **Sommets gardés** : le nord (0, -300), pour que le bastion reste à 23,5 blocs du jardin secret, et le sud (0, 150), pour que la porte sud, la barbacane, le pont et le point d'apparition ne bougent pas.
- **Coins nord** (±224, -175) : la tour d'angle reste à 25,7 blocs du centre des belvédères (seuil 24). **Coins sud** (±140, 115) : aucun bâtiment de la ville ne touche le nouveau mur. Les murs latéraux deviennent obliques.
- **Points recalculés** par le script : portes ouest et est en (±189,24, -55), poternes SO et SE en (∓95, 126,25), pied du V coupé au mur latéral en (±145,23, 96,94), bouts du canal du palais en (±209, -168), à 15 blocs du coin comme avant.
- **La méthode** : `mod/tools/cite_imperiale/reduire_plan.py` recalcule tout le plan 80 % depuis l'instantané versionné `reference_100/` (copie à l'octet du plan de `4b118d3e`). Chaque pièce y est fixe, mobile (translation seule), enveloppe (recalculée sur les murs) ou retirée ; le détail chiffré est dans `mod/docs/img/cite-reduction/rapport-reduction.txt` (187 pièces fixes « forme identique au bloc près », 42 changées ou retirées, 7 ajoutées). `--verifier` prouve que les JSON du dépôt sont exactement sa sortie.
- **Les bornes de génération** sont lues dans `plan.json › bornes` (`CiteBounds`) au lieu d'être recopiées dans trois classes. Leurs valeurs restent -520, 560, -440, 470 : la forêt NO, les roches NE et les champs, qui les fixent, ne bougent pas (question 9 de la conception).

### 11.2 Entorses

Ce qui passe le contrôleur et les tests, mais au prix d'un écart à la fiche ou à la conception. Aucune n'est tranchée pour Duncan : la version 100 % intacte permet de les juger.

1. **Quartiers 26/27 à environ 55 %.** Ils font 41 % de l'hexagone, et le nord est fixe : sans eux, pas de 80 %. Ils suivent le nouveau mur (enveloppe). Surface gardée par terrasse : Y86 74 %, Y82 57 %, Y78 21 %. Parcelles de 30 × 22 possibles par côté : 14 → 9, 18 → 8, 8 → 1 ; aucune terrasse n'est vide. Les portes des deux terrasses basses passent de x ±180 à ±155, à 10,4 blocs de l'axe du mur. Ces quartiers étaient dans la liste « fixe » de la fiche (point 3) : c'est la question 1 de la passation.
2. **Plateforme, jardins, canal du palais.** Pour la même raison, la plateforme du palais garde 93 % de sa surface (coins NE et NO coupés, marge de 7 blocs au rempart), les belvédères passent de 17,6 à 9,4 blocs du mur, et les bouts du canal du palais suivent les coins nord. Au nord, la fente de 7 blocs restée entre la plateforme et le rempart est comblée en terre-plein, pour que les escaliers du chemin de ronde s'ouvrent sur la plateforme (`d3177719`).
3. **Péages translatés.** Les péages SO et SE, pièces fixes « rapprochées par homothétie si besoin », sont translatés de (±30, 14,25) avec leur poterne et le premier tronçon de leur route, sans être redessinés. Le script vérifie que chaque route coupe son péage par les mêmes côtés qu'avant. Les rues qui finissent aux poternes (`diagonale_so`, `liaison_route_se`) y arrivent à angle droit du rempart : en biais, elles butaient sur le jambage (`b2cab299`).
4. **Façade de `m3`.** La maison `m3` du groupe ouest était à 14,6 blocs du centre de la nouvelle tour SO. Elle passe sur l'emprise de la rangée retirée, en (-59…-47, 62…72), et **sa façade tourne du nord à l'ouest**, vers `diagonale_so`, la seule rue à cet endroit. Pour garder la même maison une fois tournée, l'emprise passe de 10 × 12 à 12 × 10 : même taille, sens inversé, car une profondeur de 10 était sous le minimum de `MaisonColombages` (`ec787308`). Le reste de l'emprise devient le dégagé pavé `place_de_l_ancienne_rangee`. C'est la seule façade qui change.
5. **Autres déplacements sans changement de taille** : l'arbre du mage (pré au nord du pigeonnier, translation (-51, -38)), les groupes de campagne ouest (+32,6 en x) et est (-39,8 en x), translatés de la plus petite avancée du mur sur leur plage de z, et le premier point des routes des hameaux, recalé sur les portes recalculées.
6. **Hourds sur les murs obliques.** Aucun mur n'est plus parallèle à un axe : l'ancien critère de pente retirait tous les hourds. Ils sont maintenant posés par rôle (murs latéraux, de tour d'angle à tour d'angle), et décidés rangée par rangée sur un mur oblique pour que leur toit ne pende pas au-dessus d'un parapet nu (`1ce8a4f6`). Sur l'hexagone 100 %, le rôle choisit les mêmes murs qu'avant. Rendu en escalier : à juger sur la vue `hourd_mur_ouest`.
7. **Kiosque du fond des jardins.** Il n'était jamais posé, ni en 100 % ni avant ce chantier : sa place (0, -286) tombait dans le bastion et sur la pointe de la plateforme. Il se pose maintenant au premier endroit libre plus au sud, et un test le vérifie. Ce déplacement n'était pas dans la conception : il est signalé, pas décidé.
8. **Choix pour `CiteTerrain`.** La pente latérale du sol de la ville (`cityBase`) est normalisée par la demi-largeur de l'hexagone lue dans le plan (224 en 80 %, au lieu de 245 en dur). La parade de repli prévue par la conception (une constante de forme qui vaudrait 245 au même endroit, pour garder le sol identique) **n'a pas été nécessaire** : `pathsClear`, `doorsReachPath`, `CiteAxeSudTest`, `PiedEscalierTest` sont verts avec la pente dérivée. Hors de l'axe, le sol du 80 % peut donc différer de quelques dixièmes de bloc de celui du 100 % ; sur l'axe, la place et l'escalier, il est identique (les hauteurs des poses du comparatif, relues dans les deux mondes, y tombent au même bloc).
9. **Une seule rangée retirée.** La fiche parle de deux rangées sans vendeur ; les données n'en contiennent qu'une, sous deux noms (`rangee_grand_rue_ouest`, « rue du Sud-Ouest », `[-59,62,-46,90]`). Elle sort du plan, du générateur (`sud/Rangee.java` supprimé, `lane()` déplacé dans `Ruelle`), des tests et des documents. Les trois ruelles pavées, sans vendeur elles aussi, restent : ce sont des chemins depuis B1.

### 11.3 Le reste du chantier

- **Un seul vendeur de chevaux** (`ab6ef427`, `c436e8c0`) : `services/Stables.java` et `cite_services/chevaux.json` sont retirés, `SudShops` fait foi pour les noms et les prix. Il reprend l'apparition sur une case libre au-dessus d'un sol solide, l'armure d'or de l'étalon de parade, le nom « <cheval> de <joueur> » et le refus « trop loin ». **Le refus « le prix vient de changer » de l'ancien palefrenier n'est pas porté.** Le GameTest `onlyOneHorseVendor` vérifie qu'il n'en reste qu'un.
- **Un seul forgeron** : `services/Forge.java` et `cite_services/forge.json` sont retirés, `SudShops.Smith` fait foi. Le plancher anti-revente est porté : le forgeron ne demande jamais moins que ce que la réparation ajoute au rachat de l'Empire, plus une Couronne (GameTest `repairingThenSellingNeverMakesMoney`). **Non porté** : la réparation des objets du sac, le prix par rareté et le refus « le prix vient de changer ». Le GameTest `onlyOneSmith` vérifie qu'il n'en reste qu'un.
- **Étoile à 8 branches** (`24764573`) : 4 barres à 0° et ±45° dans `art/cite-kit/bbmodel/devanture_enchanteur.bbmodel`, faites dans Blockbench par son MCP, exportées en cible 1.21.1. Vue de près dans `Cite_test_80` (`mod/docs/img/cite-reduction/enchanteur_80/`), sans « Failed to load model » dans le `latest.log` du client de captures.
- **`Cite_test_80`** : généré par `bash tools/cite_test_world.sh Cite_test_80` (le script exige maintenant un nom et refuse `Cite_test` sans option explicite), publié en release (`d2606ecb`). `mod/env/saves.json` garde les deux mondes, et l'entrée `Cite_test` est inchangée.
- **Comparatif** (`502a8417`, `2cdc2763`, `f880bc24`) : les mêmes 26 poses RouteShot sur des copies jetables des deux mondes, et deux cartes du ciel au même cadre (-520…560, -440…470, 1 pixel par bloc, le cadre du 100 % gardé pour comparer pixel à pixel) lues dans les mondes par le scénario serveur `citemap`. `planche_comparatif.py` les assemble dans `mod/docs/img/cite-reduction/planche.jpg` ; captures et planche en JPG qualité 88 depuis le 2026-12-07 (les PNG pesaient plus de 20 Mo). La carte du 80 % et la planche ont été refaites le 2026-12-07 sur le `Cite_test_80` régénéré après le rapprochement de la campagne ; les captures à hauteur d'yeux, elles, datent d'avant (seul l'arrière-plan hors les murs peut différer).
- **Campagne rapprochée** : `reduire_plan.py` fait glisser en x la forêt NO (+21), les roches NE (-21) et les champs par moitié (+34 à l'ouest, -25 à l'est) jusqu'à leur distance au rempart du 100 % ; le fleuve est fixe. Bornes de génération : x -499…539 (au lieu de -520…560), z -440…470 inchangé. Les routes SO et SE s'arrêtent au nouveau bord.
- **Rendus du plan.** `render_plan_logique.py` tourne sans erreur sur le plan 80 % (2026-12-07, 17:30Z) : enceinte réduite, `m3` sur l'ancienne rangée (n° 11), péages et poternes rapprochés. Les images `mod/docs/img/cite-plan-logique*.png` du dépôt **n'ont pas été remplacées** dans ce chantier : elles montrent encore le plan de B1 (100 %). Pour les refaire : `python mod/tools/cite_imperiale/render_plan_logique.py`.

### 11.4 Preuves, datées

Le dernier commit de code est `c436e8c0` (2026-12-07 15:31Z, GameTest de l'étalon). Les commits suivants ne portent que des images, `saves.json` et des documents. Tout ce qui suit a été lancé sur `502a8417`, après lui.

| Preuve | Heure (UTC) | Résultat |
|---|---|---|
| `check_plan_logique.py --variante toutes`, sur le JSON | 2026-12-07 17:31Z | « rigole » et « suppression » : **0 erreur**, 42 à valider, 6 avertissements C10 (rotations de B1) ; le témoin « actuel » échoue comme prévu. Sortie 0. C11 (emprise réelle du rempart, 25 tours) compris. |
| `check_plan_logique.py --res build/cite-plan-effectif` (export `CitePlanExport` du 17:30:56Z) | 2026-12-07 17:43Z | **0 erreur**, 42 à valider. Sortie 0. |
| `test_check_plan_logique.py` | 2026-12-07 17:31Z | 59 tests, OK. |
| `reduire_plan.py --verifier` | 2026-12-07 17:31Z | ratio 0,8016 ; « les JSON et le rapport du dépôt sont ceux du script ». |
| `audit_reduction.py` | 2026-12-07 17:31Z | 209 fichiers, 0 littéral de l'enceinte 100 % sans justification. |
| `./gradlew build` (JUnit compris) | 2026-12-07 17:30Z → 17:43Z | BUILD SUCCESSFUL ; **443 tests, 0 échec, 0 erreur**. Dont `pathsClear`, `doorsReachPath`, `roofsClosed` (par `CiteStructuresTest`), `movedPlotsMeetTheirStreet`, `CiteCirculationTest`, `CiteBoundsTest`, `CourtinesTest`, `CiteAxeSudTest`, `PiedEscalierTest`, `RobesTest`, `kitModelsLoadIn1211`. |
| `./gradlew runGameTestServer` | 2026-12-07 17:43Z → 17:44Z | « All 120 required tests passed » (`run/gametest.log`), dont `onlyOneHorseVendor` et les GameTests des écuries sur `SudShops`. |
| `./gradlew checkEnv` | 2026-12-07 17:44Z | Aucun `PROBLÈME`, mods conformes à `env/mods.txt`. Deux avertissements, les mêmes qu'en B1 : 6 configs modifiées et 27 fichiers locaux (FancyMenu surtout) écrits dans le `run/` du worktree par les clients et serveurs de test ; non recapturés, `captureConfig` publierait ces réglages de test. |

**Rien n'a été testé en jeu par un humain.** Les preuves sont le contrôleur, les tests et les captures.

## 12. B2a : urbanisme et vie de la cité (chantier `cite-b2a`)

Chantier `cite-b2a`, workflow lancé le 2026-12-08 à 16:10Z, branche `feature/cite-b2a` tirée de `origin/main` (`a461e537`, cité 80 % mergée en PR #139). Il traite les retours 1 à 4, 8 à 16 et 22 de Duncan du 2026-12-08. La conception est `docs/oneshot/cite-b2a-conception.md`, la visite et les questions sont dans [`passation-cite-b2a.md`](passation-cite-b2a.md). Rien n'est poussé, aucune PR n'est ouverte. Les heures sont en UTC.

**Rien n'a été testé en jeu par un humain.** Les preuves sont le contrôleur, les tests (JUnit, GameTests) et des captures RouteShot et UiShot sur une copie jetable du monde `Cite_b2a`, qui n'est pas publié (c'est B2b qui publie).

### 12.1 Ce qui est fait

| Critère de la fiche | Ce qui change | Commits |
|---|---|---|
| 1. Remparts | Tours au double de leur hauteur, du pied au deck (`Tour.ECHELLE_HAUTEUR`), vis ou échelles à paliers, courtines travaillées ; sortie sud refaite (tours à bec, corps en 3 plans, salle de garde, revers, abords). Détail : `cite-imperiale-murailles.md`, section B2a. | `16af6af9`, `87b6d099` |
| 2. Transitions | Tour-porte carrée à chaque percement d'un mur intérieur (`PortesDeVille`), seuils en escalier large calculés dans `Rues.level`, habillés par `Seuils`. | `69349b6a`, `ec518514` |
| 3. HdV et casino | Façade nord, porte (±44,5…45,5, 12), parvis entre l'anneau et la façade ; les anciens parvis deviennent `abords_sud_fontaine`. | `b4e72d0d` |
| 4. Marché | 8 étals sur l'anneau `etals_de_la_fontaine` (`ring [0, 0, 18, 25]`), 3 + 3 au sud, 1 + 1 au nord (la Rue du Croissant et le canal n'en laissent qu'un par arc), comptoir vers la fontaine ; le croissant garde son décor, hors du cercle r 31. 8 marchands et leurs catalogues, 7 caisses de marchandises et 8 peaux faites dans Blockbench. | `b4e72d0d`, `ead7bd5a`, `66f3585c`, `b8a509fa`, `2c5f1d54` |
| 5. Crieur | En (4, 16), hors de la fontaine ; `CiteSpawnsClearTest` sur toutes les apparitions, filet à l'exécution dans `CiteSpawns`. | `66f3585c`, `2c5f1d54` |
| 6. Quartiers | 1 parcelle de maisons sur 3 gardée en serpentin, terrasse par terrasse ; les autres deviennent des parcelles de hutte (`HUT_PLOT`), herbe à plat, sans arbre. | `56d8cc74`, `cb1253d4` |
| 7. Auberge | Aucun objet `minecraft:`, plats et boissons MineColonies avec les effets reportés. | `56d8cc74` |
| 8. Portails | 4 portails (arène 0, donjons 7 à 9, index gardés), l'arène du jour en heure de Paris, file liée à son jour. | `b1657ea8`, `5b97f16d` |
| 9. Bancs | Clic droit = assis sur un siège invisible non sauvegardé, Maj relève. | `eeb7344f` |
| 10. Bornes | `borne` à lumière 9. | `eeb7344f` |
| 11. Onglet | Un seul onglet « Cité impériale » : kit, église et portails, guichet, trône, tableau des intendants. | `eeb7344f` |
| 12. Environnement | `syncEnv` installe les shaderpacks du pack (`launcher/pack/shaderpacks/*.pw.toml`) dans `run/client/shaderpacks/`, et `mod/env/config/iris.properties` active Complementary Unbound. | `a21cefe8` |

**Le piège de l'anneau.** `CitePlan.Shape.inAngle` (Java) et `Shape._in_angle` (Python) comparent l'angle brut d'`atan2`, de -180 à 180, aux bornes d'un arc. Un arc de 0 à 360 ne couvre donc que la moitié sud, et un quart de 180 à 270 doit s'écrire de -180 à -90. C'est pour cela que le marché est un `ring` et pas un arc complet.

**`reduire_plan.py --verifier`** compare le plan à la sortie du script de la réduction du 2026-12-07. Après B2a il signale forcément un écart (étals, parvis, façades) : le script et `reference_100/` sont figés à la réduction et ne servent plus à vérifier le plan courant.

### 12.2 Intégration (T10)

Le premier build complet (JUnit compris) a trouvé trois tests rouges, que les tâches n'avaient pas lancés en entier. Ils sont corrigés dans `ec518514` :
1. `CiteStructuresTest › portes_de_ville` : 122 blocs « flottants » sur les toits des deux tours-portes du V. Sur un mur en diagonale, les rangs d'un toit tramé en biais ne se touchent que par les coins. Pas d'avant-toit sur une diagonale, et chaque marche est remplie jusqu'à sa voisine du dessous. Le toit d'une tour-porte sur un mur droit ne change pas.
2. `CiteStructuresTest › seuils` : 38 marches posées sur une rue relevée reposaient sur le remblai de `Rues`, une autre structure. `Seuils` pose maintenant son propre remblai, la même pierre, sous chaque marche, talus pavé et mur de soutènement.
3. `CiteDoorsTest › doorsReachPath` : `etal_viande`, « rien où poser le pied devant ». Le test prenait le premier bloc de comptoir trouvé, qui était parfois le bout du comptoir, derrière un poteau d'angle de l'étal tourné. Il essaie maintenant les blocs de comptoir du plus proche au plus loin de l'entrée déclarée, et marche depuis le premier qui a de la place devant. Un étal dont aucun bloc de comptoir n'a de place devant échoue toujours.

### 12.3 Preuves, datées

Tout ce qui suit a été lancé sur `ec518514`, le dernier commit de code.

| Preuve | Heure (UTC) | Résultat |
|---|---|---|
| `./gradlew syncEnv` | 2026-12-08 18:24Z | Mods, configs, mondes, musiques ; `↓ + shaderpacks/ComplementaryUnbound_r5.6.1.zip`, hash SHA-512 vérifié. |
| `./gradlew build` (JUnit compris) | 18:50Z → 19:08Z | BUILD SUCCESSFUL ; **518 tests, 0 échec, 0 erreur**. Dont `CiteWallsOpeningsTest`, `MurailleTest`, `PorteSudTest`, `PortesDeVilleTest`, `SeuilsTest`, `CitePathsTest` (`pathsClear`), `CiteDoorsTest` (`doorsReachPath`), `MarcheEtalsTest`, `CiteSpawnsClearTest`, `AubergisteSansVanillaTest`, `ArenaDuJourTest`, `QuartiersResidentielsTest`, `CiteItemsTest`, `CiteVieTest`, `KitResourcesTest`. |
| `check_plan_logique.py --variante toutes`, sur le JSON | 19:09Z | « rigole » et « suppression » : **0 erreur**, 4 avertissements, 42 à valider ; le témoin « actuel » échoue comme prévu. Sortie 0. C11 (25 tours, percements des portes de ville) compris. |
| `check_plan_logique.py --res build/cite-plan-effectif` (export `CitePlanExport` du build ci-dessus) | 19:09Z | **0 erreur**, 42 à valider. Sortie 0. |
| `test_check_plan_logique.py` | 18:47Z | 62 tests, OK. |
| `./gradlew runGameTestServer` | 19:08Z → 19:10Z | « **All 125 required tests passed** » (`run/gametest.log`), dont `KitTests.sitOnBenchThenStandUp`, `KitTests.citeTabHoldsEveryCiteItem`, `BoutiquesTests.everyInnDishIsEdible` et les GameTests des portails. |
| `bash tools/cite_test_world.sh Cite_b2a` (sans `publishSave`) | 19:10Z → 19:12Z | Tous les PASS ; 83 structures, 332 PNJ, animaux et comptoirs, fontaine en 3000 -26 0. Monde jetable, non publié. |
| Relevé de lumière de bloc (lecture des `.mca` de `Cite_b2a`) | 19:14Z | Voir §12.4. |
| RouteShot « après », copie jetable de `Cite_b2a`, client du worktree, Complementary Unbound actif | 19:13Z → 19:56Z | 73 poses (dont 3 de chauffe), 35 de jour et les mêmes à minuit : `img/cite-b2a/Cite_b2a/`. Chaque pose signale « TIMEOUT : 128 chunks missing » (distance 20 au-delà de ce que le serveur intégré envoie) ; les images, regardées une à une, montrent la ville entière. |
| RouteShot « avant », copie jetable de `Cite_test_80` publié | 19:57Z → 20:03Z | 8 poses aux mêmes points : `img/cite-b2a/Cite_test_80/`. |
| Vues hors jeu `MurailleVueTest` (build ci-dessus) | 19:08Z | 13 vues et coupes : `img/cite-b2a/murailles/`. |
| UiShot (copie jetable de `SandboxV2`) : `boutique:aubergiste`, `portails`, échelles GUI 2, 3, 4 | 20:04Z | 15 captures, « Layout problems: 0 » : `img/cite-b2a/uishot/`. |
| `./gradlew checkEnv` | 20:06Z | Aucun PROBLÈME. Avertissements : configs de `run/` modifiées par les clients de test (dont `iris.properties`, qu'Iris réécrit avec une ligne de date à chaque lancement), configs locales FancyMenu non versionnées, monde local `Cite_b2a` non partagé (c'est B2b qui le publie). |

### 12.4 Lumière, doutes, trous

**Lumière de bloc**, lue dans les `.mca` de `Cite_b2a` (8 410 tronçons, lumière calculée sur 3 878) :

- `interregne:lanterne_rue` : 273 dans la save ; sur 20 relevées réparties dans la ville, chacune émet 15 et sa voisine la plus claire est à **14, partout** (moyenne 14,0, min 14). Dans `Cite_test_80` publié, les lampadaires étaient déjà à 14.
- `interregne:borne` : 30 dans la save ; sur 20 relevées, chacune émet 9 (10 ou 11 là où deux lumières se cumulent), voisine la plus claire en moyenne 8,1, max 12, **min 0** : la borne de `2794 -13 -165` est emmurée (briques de deepslate tout autour, au-dessus d'une `dalle_quai`, sous un soubassement). Elle l'était déjà avant B2a. Dans `Cite_test_80`, les bornes donnaient 0 (sans lumière).

Le moteur calcule donc bien la lumière : aucune correction de calcul n'a été faite. Si les rues paraissent noires la nuit chez Duncan (capture 06), c'est le rendu sous son shader ; les vues `_nuit` montrent le rendu sous Complementary Unbound (nuit sombre, façades et rues éclairées autour des lampadaires).

**Doutes visuels** (détail dans `passation-cite-b2a.md`) : le seuil en escalier sur le mur en biais du V (`porte_ville_ouest_place`), le revers plat de la porte sud (`porte_sud_dos`), les toits sans avant-toit des tours-portes en biais, la lisibilité des caisses des étals de près, l'intérieur sombre de la vis (`vis_dessous`).

**Pas capturé** : l'onglet créatif (UiShot n'ouvre pas l'inventaire créatif vanilla) et un joueur assis sur un banc (RouteShot ne fait que la vue du joueur). Les preuves sont les GameTests `KitTests.citeTabHoldsEveryCiteItem` et `KitTests.sitOnBenchThenStandUp`.

**Rien n'a été testé en jeu par un humain.**

## 13. B2b : des boutiques qui disent ce qu'elles sont (chantier `cite-b2b`)

Branche `feature/cite-b2b`, tirée de la fin de B2a. Fiche : `.claude/oneshot/cite-b2b/fiche.md`. Passation pour Duncan : [`passation-cite-b2b.md`](passation-cite-b2b.md). Ce qui est construit, concept par concept : §9 de [`cite-imperiale-concepts.md`](cite-imperiale-concepts.md) (puces « Depuis B2b »). Les blocs : [`cite-imperiale-kit.md`](cite-imperiale-kit.md), régénéré par `art/cite-kit/gen_kit.py` (153 blocs, sections « Blocs en Java » et « Pièces géantes »).

### 13.1 Ce qui est fait

- **Entrées** : chaque bâtiment du plan déclare son entrée de parcelle (`porte`), sa vraie porte (`porte_batiment`) ou une entrée ouverte (`entree_ouverte` : Hôtel des Ventes, forge). Plus aucun portail de parcelle : `sud/Portail.java` est supprimé (T10). Le seul portail restant est celui de la cour d'honneur du palais. Il est écrit directement dans `palais/Cour.java` : les mêmes 4 vantaux, mais posés depuis le correctif en deux paires `Brush.doubleDoor` (voir §13.5).
- **Portes** : les doubles portes passent par `Brush.doubleDoor` (charnières aux bords). La reproduction (`build/cite-portes-reproduction.txt`) a montré que les portes simples étaient déjà dans le bon sens et que les fautes des captures 02 à 04 venaient des charnières des doubles portes (14 paires fautives mesurées avant correction).
- **Enseignes, pièces géantes, auvents, becs, horloge, bannières** : voir la passation §1 et les puces concept par concept.
- **Garde `CITE_B2B_STRICT` retirée** (T10) : `CiteDoorsTest`, `CiteKitDecorTest` et `CiteSignsTest` s'exécutent sans condition sur la ville entière.

### 13.2 Preuves, datées (2026-12-09, heures UTC)

| Preuve | Heure | Résultat |
|---|---|---|
| `./gradlew syncEnv` | 01:51Z | OK. |
| `./gradlew build` (JUnit complet, sans la garde) | 02:04Z | **Rouge** : 293 tests exécutés, 20 en échec, 1 ignoré, et l'exécuteur de tests « Gradle Test Executor » est mort en cours de route (sortie 2, sans `hs_err`) : 37 classes n'ont pas tourné. Détail au §13.3. |
| `./gradlew test --tests …` sur les 37 classes non exécutées | 03:30Z | **Rouge** : 245 tests, 5 en échec, tous dans `SudBuildTest.sudBuildings` (apothicaire, atelier d'armes, bijouterie, forge, écuries), même cause que `nothingFloats` (§13.3). Toutes les autres classes (palais, place, rues, services, colonie, économie, routes, murailles, musique…) sont vertes. Au total : 538 tests JUnit, 25 en échec. |
| `check_plan_logique.py --res build/cite-plan-effectif` | 02:05Z | Variantes rigole et suppression : **0 erreur**, 42 à valider ; le témoin « actuel » échoue comme prévu. Sortie 0. (`build/t10/controleur.txt`) |
| `test_check_plan_logique.py` | 02:05Z | 64 tests, OK. |
| `check_concepts.py` | 02:06Z | 15 concepts, **0 erreur**. |
| `check_blueprints.py` | 02:06Z | OK. |
| `./gradlew runGameTestServer` | 02:06Z | **Rouge** : 129 GameTests, « 1 required tests failed » : `everykitblockisregisteredandplaceable`, « neon_cyan should give light 15 ». |
| `bash tools/cite_test_world.sh Cite_b2b` (jetable, non publié) | 02:08Z | Tous les PASS ; 83 structures, 333 PNJ ; apparition en 3000 -5 138. |
| Relevé de lumière de bloc dans les 14 bâtiments (lecture des `.mca`) | 02:12Z | 1 160 cases à lumière 0, détail au §13.4. |
| RouteShot lot A (copie jetable `_shot_b2b`) | 02:13Z → 02:57Z | 76 poses : 45 de jour (face à 30 blocs, près, dos), 15 de nuit, et les vues particulières. `img/cite-b2b/vues/`. Chaque pose signale « TIMEOUT : 54 chunks missing » ; les images, regardées, montrent la ville. `latest.log` : 0 « Failed to load model ». |
| RouteShot lot B (copie jetable `_shot_b2b_coupe`, datapack qui retire la moitié de chaque bâtiment et ouvre la porte de la banque) | 02:58Z → 03:10Z | 14 coupes et la porte ouverte (rue, dedans) : `img/cite-b2b/coupes/`. 0 « Failed to load model ». |
| RouteShot lot C (vues particulières refaites de jour) | 03:11Z → 03:18Z | 10 images (captures 07 et 13, porte du palais, bannières, horloge à deux heures, porte de la banque fermée). 0 « Failed to load model ». |
| PlayDriver (copie jetable `_shot_b2b_pd`) | 03:19Z → 03:23Z, puis 03:25Z → 03:29Z | Premier passage raté : `Cite_b2b` sort d'un serveur dédié, `allowCommands` = 0, toutes les commandes refusées. Second passage sur une copie dont le `level.dat` a reçu `allowCommands` = 1 : 115 images, aucune commande refusée, 0 « Failed to load model ». Casino gelé (`/tick freeze`) à t0, t10, t20 ; porte de la banque fermée, ouverte à la main, refermée ; planches de chaque objet nouveau du kit (en main, posé, au sol) ; pièces géantes ensemble ; onglet « Cité impériale » ; les 14 coupes, prises dans la moitié vidée (`img/cite-b2b/coupes/`). |
| `bash tools/cite_test_world.sh Cite_test_80` | 03:31Z → 03:32Z | Tous les PASS (83 structures, 333 PNJ, apparition en 3000 -5 138). Monde prêt dans `run/client/saves/` du worktree. **Non publié** : `publishSave` envoie le monde sur une release du dépôt public, ce qui attend l'accord de Duncan ; `mod/env/saves.json` n'est donc pas modifié (`gh` est connecté). Son `level.dat` a `allowCommands` = 0, comme tout monde sorti du serveur dédié. |
| `./gradlew checkEnv` | 03:32Z | Aucun PROBLÈME. Avertissements : 7 configs de `run/` modifiées par les clients de test, 26 configs locales FancyMenu non versionnées, monde local `Cite_b2b` non partagé (jetable). |

### 13.3 Ce qui restait rouge à l'intégration (corrigé, voir §13.5)

À la fin de l'intégration (03:33Z), il restait 25 JUnit et 1 GameTest en rouge. Ils avaient été laissés en l'état au motif que les fichiers en cause sortaient du périmètre. Or le mandat de T10 comprenait « toute retouche demandée par un test rouge ». Tous sont corrigés au §13.5 :

- `CiteDoorsTest.noDoubleEntry` : une porte devant rien en `-50 101 -270`, dans `courtine_5`.
- `CiteDoorsTest.doorsOpenInward` : une porte de `courtine_6` à l'envers (`-56 85 -88`), et 3 paires de charnières fautives au palais. Il s'agit de la porte du trésor (`-28 103 -221`) et des deux paires du portail de la cour d'honneur (y 101, z -191).
- `CiteKitDecorTest.bigBannersHaveRoomInTheWholeCity` : la grande bannière de la cathédrale en `-33 92 -98` n'avait pas de mur derrière elle.
- `CiteSignsTest.giantPiecesFreeAndSeenFromTheStreet` : la rosace, `nom_casino`, `enclume_geante` et `marteau_geant`.
- `nothingFloats` : 16 cas dans `CiteStructuresTest` et 5 dans `SudBuildTest`.
- Le GameTest `everyKitBlockIsRegisteredAndPlaceable` : `neon_cyan` n'émettait aucune lumière.
- L'exécuteur de tests mourait en cours de route, et 37 classes ne tournaient pas : c'était un `OutOfMemoryError` (tas de 512 Mo par défaut).

### 13.4 Lumière

Relevé grossier (cases sous le sommet de la colonne dans chaque parcelle, combles compris) : **1 160 cases à lumière de bloc 0**. Banque 25, Hôtel des Ventes 7, casino 47, taverne 143, église 309, enchanteur 67, tour du mage 132, atelier d'armes 117, forge 0, apothicaire 16, écuries 154, stand de tir 13, bijouterie 0, bazar 130. Une partie est dans des combles où l'on ne va pas ; aucun luminaire n'a été ajouté en T10 (générateurs hors périmètre).

Depuis `c4f70633`, `Bati.eclairer` (dans `sud/Bati.java`) calcule la lumière de bloc sur le canevas et pose des lanternes jusqu'à ce qu'aucune case couverte où un monstre tient ne reste à 0 ; `Bati.releverObscurite` en donne le relevé. Elle compile (build du contrôle du tour 2, §13.6) mais n'était pas branchée à ce commit : le branchement d'une ligne dans `CiteRegistry.Job.build` relève d'une autre zone du tour 2. Tant qu'il n'est pas commité et prouvé, le relevé ci-dessus reste valable.

### 13.5 Correctifs des rouges (2026-12-09, après l'intégration)

Tous ces correctifs sont dans un seul commit (`a106a147`). Chacun traite la cause, aucun ne pose de garde. Les contrôles portes, bannières et enseignes tournent toujours sur la ville entière.

| Rouge | Cause | Correctif |
|---|---|---|
| `nothingFloats` : 21 cas sur 25 | Une tuile ancrée dans une case vide de sa pièce (coin de fiole, de gemme…) ne touche aucune autre case. | `CiteChecks.nothingFloats` relie toutes les cases d'une même pièce géante, à l'aide de `Geant.poseOf`. Le contrôle a alors trouvé deux pièces qui flottaient vraiment : l'arc du stand (posé 1 bloc au-dessus de ses poteaux, la colonne du second poteau n'ayant aucune case de l'arc) et la tête des écuries (à côté du faîtage). Les poteaux du stand montent désormais jusqu'à la flèche, et le second est avancé d'un bloc, sous l'empennage. La tête est décalée de 2 blocs : son encolure repose sur le faîtage. |
| Portail de la cour d'honneur, charnières ouest/ouest | Les 4 vantaux étaient posés par `Brush.door(..., false)`. | Deux paires `Brush.doubleDoor`. |
| Porte du trésor du palais (`-28 103 -221`), charnières inversées | Le côté de la charnière était choisi à la main. | `Brush.doubleDoor`. |
| `courtine_6`, porte à l'envers (`-56 85 -88`) | Sur un mur en biais, la couche de façade fait 2 blocs à l'entrée de l'escalier : deux portes l'une derrière l'autre, la seconde vue à l'envers. | `Escaliers.carve` ne pose la porte que dans la case qui donne sur la rue. L'autre devient le vestibule. |
| `courtine_5`, porte devant rien (`-50 101 -270`) | Là où le chemin de ronde n'est qu'à 3 blocs au-dessus de la rue, le vestibule (3 de haut) perçait le sol du chemin : il y avait du ciel des deux côtés de la porte. | Le vestibule ne monte plus jamais jusqu'au sol du chemin de ronde (2 de haut à cet endroit). L'escalier reste en place, c'est le seul de ce mur (`MurailleTest`). |
| Grande bannière de la cathédrale (`-33 92 -98`) | Elle était posée devant le vitrail de l'abside, que le contrôle ne compte pas comme un mur. | Une grande bannière se pose seulement si ses 3 rangs ont un mur plein derrière. Celle du milieu disparaît. |
| Rosace vue d'un seul point | Le parvis est une place déclarée par `ref` (`parvis_de_l_eglise`) : `CiteSignsTest.onStreet` ne la reconnaissait pas, et 3 des 4 points de rue n'avaient « nulle part où se tenir ». | `onStreet` lit la forme de l'élément référencé. La rosace est vue depuis le parvis. |
| `nom_casino` caché depuis l'entrée | Le dais de 4 rangs couvrait tout le regard levé vers le panneau. | Le dais passe à 3 rangs. |
| Enclume et marteau cachés depuis l'entrée | Ils étaient posés sur une console de 4 rangs, à l'aplomb de l'entrée : depuis la rue, on ne voit que le dessous de la console. | La console passe à 2 rangs et monte au niveau de l'égout du toit. L'enclume est posée de l'égout jusqu'à un rang au-delà de la console, et le marteau dépasse l'enclume d'un rang vers la rue. |
| GameTest `neon_cyan` | `KitBlocks.create` n'appliquait `light` qu'aux blocs décorés, pas aux blocs `full`. | La lumière déclarée s'applique à tous les genres de blocs. |
| Exécuteur de tests mort | `OutOfMemoryError: Java heap space` dans `MemoryCanvas` (scène de la ville entière). | `maxHeapSize = "4g"` pour la tâche `test` (`mod/build.gradle`). |

Preuves (heures UTC) :

| Preuve | Heure | Résultat |
|---|---|---|
| `./gradlew build` (JUnit complet, sans garde) | 04:15Z | **Vert** : 79 classes, 551 tests, 0 échec, 0 ignoré. |
| `./gradlew runGameTestServer` | 04:16Z | **Vert** : « All 129 required tests passed ». |
| `check_plan_logique.py --res build/cite-plan-effectif` | 04:02Z | Variantes rigole et suppression : **0 erreur**. Le témoin « actuel » échoue comme prévu. |
| `test_check_plan_logique.py`, `check_concepts.py`, `check_blueprints.py` | 04:02Z | 64 tests OK. 15 concepts, 0 erreur. Blueprints OK. |
| `bash tools/cite_test_world.sh Cite_test_80` | 04:18Z | Tous les PASS. Le monde est prêt dans `run/client/saves/` du worktree, **non publié** (§13.2, question 15 de la passation). |
| RouteShot lot D (copie jetable `_shot_b2b_t11` du monde ci-dessus, supprimée ensuite) | 04:19Z → 04:30Z | 16 images `img/cite-b2b/vues/*_t11.jpg` : forge (dont la vue levée depuis l'entrée, enclume et marteau visibles), casino, stand de tir (l'arc sur ses poteaux), écuries (la tête sur le faîtage), église et rosace depuis le parvis, portail du palais, deux portes de rempart. Chaque pose signale « TIMEOUT : chunks missing », comme aux lots A à C ; les images, regardées, montrent la ville. `latest.log` : 0 « Failed to load model ». Poses : `docs/oneshot/cite-b2b-poses.txt`, lot D. |
| `./gradlew checkEnv` | 04:31Z | Aucun PROBLÈME. Les avertissements sont ceux du §13.2 (configs de `run/` modifiées par les clients de test, configs FancyMenu locales, monde jetable `Cite_b2b`). |

### 13.6 Après le contrôle du tour 1 (2026-12-09)

| Commit | Ce qui change |
|---|---|
| `cc77f06c` | Solas V3.9 déclaré dans `launcher/pack/shaderpacks/solas-shader.pw.toml` (hash SHA-512 du fichier essayé par Duncan, Modrinth `IsqhVpb8`). `syncEnv` l'installe ; `mod/env/config/iris.properties` garde `enableShaders=false`, le client de test démarre donc sans shader. |
| `12a7b5ed` | `HorlogeRenderer.SENS` passe de -1 à 1 : les aiguilles montraient le reflet de l'heure (5 h à 7 h, 9 h à 15 h), au clocher comme au lanternon de l'Hôtel des Ventes. `AiguillesTest.theTwoCaptureHours` fixe 1000 → 7 h et 9000 → 15 h. |
| `c4f70633` | `Bati.eclairer` et `Bati.releverObscurite` (§13.4), non branchés à ce commit. |
| `f6830c00` | Lot E de `docs/oneshot/cite-b2b-poses.txt` : `face30` recalculées avec une ligne de vue dégagée, capture 13 tournée vers le nord, vues rapprochées des auvents, becs et grandes bannières, bannière en tissu à deux instants, coupes des étals et de l'Hôtel des Ventes. |
| `b5784c7a` | Planches PlayDriver refaites sans le chat, pièces géantes posées en entier, 22 planches ajoutées. |

Preuves (heures UTC) :

| Preuve | Heure | Résultat |
|---|---|---|
| RouteShot sous Solas (copie jetable de `Cite_test_80`, Iris actif) | 05:16Z → 05:36Z | 36 images, jour et nuit des 15 concepts, 3 vues rapprochées de nuit, 3 de chauffe. PNG hors git : `run/client/routeshot/out_solas/`, poses `run/client/routeshot/shots_solas.txt`. |
| `./gradlew test` (contrôle du tour 2) | 07:03Z → 07:15Z | **Vert** : 79 classes, **552 tests** (les 551 du §13.5 et `theTwoCaptureHours`), 0 échec, 0 ignoré (`build/test-results/test/*.xml`). |
| `./gradlew runGameTestServer` (contrôle du tour 2) | 07:16Z | **Vert** : « All 129 required tests passed » (`run/gametest-ctl3.log`). |
| RouteShot du contrôle du tour 2 | 07:45Z | 47 images `c3_*` dans `run/client/routeshot/out_ctl3/`, hors git. `c3_horloge_pres_1000` montre 7 h et `c3_horloge_pres_9000` 15 h. Les `img/cite-b2b/vues/horloge_*` (lot C, avant `12a7b5ed`) montrent encore l'ancien sens. `latest.log` : 0 « Failed to load model ». |
