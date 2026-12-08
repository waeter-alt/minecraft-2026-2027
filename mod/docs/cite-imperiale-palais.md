# Cité impériale : le chantier « palais »

Palais impérial, grand escalier, jardins de la plateforme (n° 1, 2, 4, 5 de `cite-imperiale-batiments.md`). Code : `cite/palais/`, plan : `plan.json` (palais, plateforme, escalier) + `plan-palais.json` (jardins), tests : `PalaisTest`, `PalaisFeaturesTest`.

À lire avec `cite-imperiale-architecture.md` : tout passe par `CiteStructure`, un dessin en mémoire, des tests sans lancer le jeu.

## Ce qui est livré

| Structure | Élément du plan | Couche | Taille |
|---|---|---|---|
| `palais_imperial` | `palais_imperial` (Y100) | bâtiments | 100 × 60, jusqu'à 50 de haut |
| `grand_escalier` | `grand_escalier` (Y100 → Y78) | bâtiments | 30 × 106 |
| `jardin_palais` | 10 éléments de `plan-palais.json` | décor | toute la plateforme |
| `canaux_palais` | aucun (passe) | décor | canal du palais et bassin haut |

`plan.json` n'a reçu que deux lignes : `"entree": "sud"` sur le palais et sur l'escalier, pour que leur façade regarde toujours le sud (sinon le sens dépendait de la route la plus proche).

## Le palais

Dessiné de face au sud, en masses pleines que l'on habille de l'extérieur (pierre au pied, crépi blanc au-dessus, ceintures, pilastres tous les 9 blocs, chaînages d'angle), couvre, puis creuse en salles. Les fenêtres sont repérées **avant** le creusement (sinon on perce les cloisons intérieures) et coupées après.

```
z 2…39    donjon x 34…65, quatre tourelles à escalier en colimaçon, toit en croupe, girouettes d'or
z 12…57   deux ailes x 0…23 et 76…99, une tour ronde à chaque angle (cône rouge), lucarnes, cheminées
z 12…35   deux annexes entre ailes et donjon, terrasse fleurie au-dessus
z 36…55   cour d'honneur : deux fontaines, orangers, bancs, perron et portique à quatre colonnes
z 56…58   mur de la porte : arche à herse, quatre arcatures aveugles, chemin de ronde, deux tours d'ardoise
z 0…10    jardinets derrière les ailes
```

Niveaux : sol `fl` = Y102, galerie et premier étage `f1` = Y112, salle du conseil `f2` = Y120, plafond du donjon `f3` = Y129.

| Salle | Où | Contenu |
|---|---|---|
| Salle du trône | donjon, deux étages | colonnade, galeries, estrade à trois degrés, `trone_imperial`, vitraux, lustres, armures du kit |
| **Salle du Trésor** (n° 4) | aile ouest, 20 × 20 | mont d'or en quatre paliers (voir plus bas), porte de fer, gardes |
| **Salle des Intendants** (n° 5) | au-dessus de la salle du trône | table de cartes 16 × 14 (un relief de tapis, des bougies pour les villes), 16 pupitres, livres flottants et gemmes |
| Salons, banquet, cuisine, bibliothèque, chapelle, armurerie, chambre impériale, cabinet de curiosités, chambres d'hôtes | ailes et annexes | meubles légers, lanternes partout |

**Le mont d'or** est en quatre rectangles emboîtés (`Tresor.TIERS`, coordonnées locales de la salle) : de l'extérieur, les pièces ; les lingots sur un lit d'or ; l'or sur deux blocs ; la couronne, avec des coffres débordants et des gemmes. Il utilise les blocs `tresor_de_la_banque` de la banque régionale (type et stade). **Il suit le Trésor impérial** (`Empire.treasury()`) : `Tresor.stateAt(paliers, x, z, dy)` dit ce que contient chaque colonne, et sert aussi bien au dessin du palais (tous les paliers, pour les images hors jeu) qu'à `ImperialHoard`, qui toutes les deux secondes recale le mont sur le solde : palier 1 dès 1 Couronne, 2 dès 1 000, 3 dès 10 000, 4 dès 100 000 (`Tresor.THRESHOLDS`). Le mont est retrouvé par un bloc d'ancrage posé par la couche « pnj » (marqueur `tresor_de_la_banque` en x 5, z 28 de la salle) ; son orientation dit comment le palais est tourné. Seuls l'air et les blocs du mont sont remplacés ; un palier gagné fait résonner une améthyste. Un chunk non chargé attend son tour. Tests : `TresorTest` (JUnit : seuils, colonnes, dessin = mont complet, rotation) et `PalaisTests` (GameTests : le mont grandit, rétrécit, ne touche pas aux blocs étrangers, tourne avec le palais).

**Le tableau de bord des Intendants** (n° 5) est le bloc `tableau_intendants`, un pupitre au pied de la table de cartes de la salle des Intendants (marqueur « comptoir » de `Conseil`). Clic droit : classement des colonies (par Influence de leur propriétaire, avec habitants et bâtiments), banques régionales (jauges), et, pour les Intendants seulement, l'or que chaque joueur en ligne porte. La fenêtre redemande une image au serveur toutes les deux secondes. Il ne modifie rien. Modèle de bloc provisoire (pupitre vanille aux textures du trône) : à refaire dans Blockbench.

**La table de cartes** est prête à recevoir le tableau de bord vivant des Intendants (classement des colonies, banques, or transporté) : ses pupitres sont des `minecraft:lectern` posés autour de `Conseil.X0…X1 × Z0…Z1`.

Circulation : cour → portique → salle du trône ; salons ↔ salle du trône ↔ ailes ; escaliers droits dans les salons jusqu'aux terrasses, de là portes vers les galeries et les bibliothèques ; les quatre tourelles montent à la salle du conseil (colimaçon, sorties alignées avec les portes) ; les tours d'angle montent à leur chambre haute.

## Le grand escalier

Quatre volées en demi-marches (dalles puis blocs), de 6, 6, 6 et 4 blocs de dénivelé, séparées par des paliers de 14 blocs ; au milieu, un canal de quatre blocs en bassins qui se déversent par un seuil et une nappe d'eau (becs de fontaine du kit). Paliers : parterres, deux pavillons à toit rouge, orangers, piliers à bannières au pied. Un test (`theStairCanBeWalkedDown`) vérifie qu'on marche du haut au bas sans marche de plus d'un bloc.

## Les jardins et l'eau

Huit styles, un par élément de `plan-palais.json` (`"style"`) : `sol` (le fond commun : allée pavée autour du palais, pelouse et arbres), `avenue`, `parterres` (lits brodés de 20 × 20, un bassin ou un cône taillé au centre), `labyrinthe` (haies de deux blocs, un kiosque au cœur), `verger` (cerisiers, pommiers, étang, ruches), `belvedere`, `secret` (cercle de roses autour d'un cadran solaire), `terrasse`. Tout est calculé colonne par colonne en coordonnées du plan, donc symétrique, et **seulement sur la plateforme** (le test `gardensStayOnThePlatform` le garantit) ; le bord de la plateforme reçoit un garde-corps.

`Canaux` creuse le canal du palais (5 de large, jusqu'à trois passerelles de chaque côté, fermé par un mur avant le bord de la plateforme) et le bassin haut, d'où part le canal de l'escalier. La passe des rues ignore la plateforme, d'où cette passe. `waterStaysInItsBasin` vérifie que l'eau a partout des flancs solides.

## La vie

Des chats (trône, galeries, bibliothèque, jardin), des perroquets dans le jardin secret, des lapins, des moutons et une poule dans le verger. Un animal demandé dans une haie est déplacé sur une case libre (`Vie`).

## Regarder

```bash
./gradlew test --tests "fr.kodistan.interregne.cite.palais.*" --console=plain -q --no-daemon     # ≈ 30 s
```

Images dans `build/cite-shots/palais/` : `palais_imperial-*.png` (façades, dessus, isométrique), `coupe-plan0…3.png` (le palais tranché à quatre hauteurs), `coupe-nordsud.png`, `coupe-estouest.png`, `grand_escalier-*.png`, une série par jardin, et `plateforme-dessus.png` (tout ensemble). Les blocs du kit n'ont pas de couleur de carte : `PalaisTest` dessine une copie avec des équivalents vanilla de la même couleur.

En jeu : `/interregne cite generer tout <x> <y> <z> sync` puis marcher de la porte du palais jusqu'au pied de l'escalier.

## Pas encore fait

- Le rendu en jeu (lumières, modèles du kit, PNJ, spawn des animaux) n'a pas été vu dans un client, seulement dans les images et les tests.
- Le mur de soutènement au pied de la plateforme (la falaise qui descend vers les quartiers) appartient au chantier murailles.
- Le modèle du pupitre `tableau_intendants` est provisoire (Blockbench indisponible lors du chantier).
- Pas de bloc Blockbench nouveau : tout le palais s'appuie sur les 55 blocs du kit et sur `trone_imperial`, `tresor_de_la_banque`. Un lustre et un lit à baldaquin dédiés seraient les deux ajouts qui apporteraient le plus (aujourd'hui : chaîne et lanterne, lit vanilla).
