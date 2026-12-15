# Cité impériale — liste des bâtiments et services (étape 1, version 2)

> **À toi, Duncan :** raye ce qui ne te va pas, corrige les zones et les tailles, ajoute ce qui manque. Tant que cette liste n'est pas validée, on ne passe pas au plan chiffré (étape 4).

Références :
- plan dessiné : [`art/inspiration/cite-imperiale/plan-dessine-duncan.png`](../../art/inspiration/cite-imperiale/plan-dessine-duncan.png) ;
- 14 captures pour la direction artistique : `art/inspiration/cite-imperiale/zelda-oot-01…14.webp`.

**Colonne « Source »** : **D** = tu l'as demandé ; **M** = existe déjà dans le mod, il lui faut juste un bâtiment ; **P** = c'est moi qui l'ai proposé et tu l'as gardé.
**Colonne « Mécanique »** : **décor** = rien à coder ; **existe** = déjà codé ; **à coder** = nouvelle fonctionnalité de jeu.

## Repères d'échelle

- **1 bloc = 1 mètre.** Un joueur mesure 1,8 bloc, marche à environ 4,3 blocs/s et sprinte à environ 5,6 blocs/s.
- Une maison de village vanilla fait 5 × 5 à 9 × 9 : c'est minuscule, et c'est pour ça que les villages vanilla ont l'air pauvres.
- En construction Minecraft, on agrandit tout d'environ **1,5 à 2 fois** par rapport à la réalité, sinon les détails ne rentrent pas. Un étage à colombages, avec plancher et poutres, fait 4 à 5 blocs de haut. Une tour ronde qui ait l'air ronde demande un rayon d'au moins 6 blocs. Un toit conique pointu sur cette tour monte encore de 10 à 15 blocs.
- Ordre de grandeur pour toute la ville : une citadelle de **450 blocs de large**, c'est environ 80 secondes de sprint d'un rempart à l'autre. La largeur exacte se fixe à l'étape 4.

Toutes les tailles ci-dessous ont été revues à la hausse par rapport à la version 1. Elles donnent l'emprise au sol en blocs (largeur × profondeur) et restent des ordres de grandeur.

## Règle pour les huttes MineColonies

**Je ne pose aucune hutte.** C'est toi qui les poses. Je réserve seulement des **parcelles vides, plates et assez grandes** pour qu'une hutte de niveau 5 y tienne confortablement avec ses abords. Une hutte de niveau 5 fait en gros 15 à 30 blocs de côté selon le bâtiment et le style : je compte large.

## Nord — palais (plateforme surélevée, rouge sombre)

| # | Bâtiment | Rôle | Taille | Source | Mécanique | Blocs / entités custom |
|---|---|---|---|---|---|---|
| 1 | **Palais impérial / donjon** | Siège des Intendants, cœur visuel de la silhouette vue de loin | 100 × 60, 40 à 60 de haut | D | décor (+ salle du trône pour le combat contre l'Empereur, plus tard) | tuiles rouges, tourelles coniques, girouette |
| 2 | **Grand escalier blanc + canal** | Descente du palais vers la place, en paliers | 30 × 106 | D | décor | balustrades, bassins en cascade |
| 3 | **Muraille intérieure en V** | Sépare le centre (palais, place, boutiques) des quartiers résidentiels | — | D | décor | créneaux custom |
| 4 | Salle du Trésor impérial | Montre le Trésor des Intendants (tas d'or qui grossit) | 20 × 20, dans le palais | P | codé : 4 paliers d'or selon le Trésor impérial (1 / 1 000 / 10 000 / 100 000 Couronnes), `ImperialHoard` | tas d'or par paliers |
| 5 | Bloc tableau de bord des Intendants | Classement en direct des colonies, banques, or transporté | dans le palais | P (ton idée du 14/11) | codé : classement des colonies, banques, or porté (Intendants seulement), rafraîchi en direct | `tableau_intendants` (pupitre ; modèle provisoire à refaire dans Blockbench) |

## Centre — place du marché, le hub du serveur

| # | Bâtiment | Rôle | Taille | Source | Mécanique | Blocs / entités custom |
|---|---|---|---|---|---|---|
| 6 | **Place du Croissant + fontaine à étages** | Grand marché en sourire sous l'escalier, la fontaine au creux ; ses deux pointes filent en rues vers les quartiers résidentiels | croissant de 162 × 35, fontaine ∅ 60 | D | décor (+ particules de repère) | fontaine sculptée, pavage irrégulier |
| 7 | **Parcelle de l'hôtel de ville (MineColonies)** | Tu y poses la hutte de la colonie impériale (niveau 3 à l'ouverture) | parcelle de 45 × 45 | D | existe (MineColonies) | — |
| 8 | **Banque impériale** | Guichets pour déposer / retirer des Couronnes | 30 × 25 | D / M (`guichet_imperial`) | existe | coffre-fort visible, guichets |
| 9 | **Hôtel des Ventes** | L'Empire rachète n'importe quel objet à prix fixe et le revend plus cher | 35 × 30 | D | à coder | comptoir, étals |
| 10 | **Entrepôts de la Couronne** (nom choisi par Duncan le 2026-12-10) | Achat / vente de caisses, prix selon le stock ; le commis ouvre le comptoir | 18 × 18, bâtiment sur l'axe sud, à l'avant du lot du stand de tir (les étals du croissant restent les étals du marché) | D / M (`comptoir_entrepots`, qui n'est pas un quai des caravanes ; `marche_imperial`, posé au spawn, reste leur quai) | existe | enseigne énorme, caisses empilées en façade, palan, comptoir |
| 11 | **Église / cathédrale avec clocher — salle des portails** | Un seul bâtiment : un petit portail par arène (7) et par donjon (3). Le clocher est le repère le plus haut de la ville après le palais | 50 × 30, clocher de 60 à 70 de haut | D | à coder (téléportation + file d'attente) | cadres de portail, cloches, vitraux, horloge |
| 13 | **Écuries** | 5 chevaux à acheter en Couronnes, chacun avec ses stats et son skin ; le cheval de parade est le plus fort | 45 × 30, enclos compris | D | à coder | 5 skins de cheval, mangeoires |
| 14 | **Forge** | Réparation payante en Couronnes **et** forges en libre-service | 25 × 20 | D | à coder (réparation payante) | enclume, soufflet, grosse enseigne |
| 15 | **Taverne-auberge** | Lieu de rendez-vous, plats à effets, lits | 30 × 25, 3 à 4 étages | D | en partie à coder (plats) | tonneaux, enseigne, chandeliers |
| 16 | Tableau des groupes | Panneau pour trouver un groupe (arène, donjons) | 5 × 2, devant l'église ou sur la place | P | à coder ou décor | panneau d'affichage |

## Quartier des classes (RPG Series) — les deux boutiques côte à côte, deux ambiances opposées

| # | Bâtiment | Rôle | Taille | Source | Mécanique | Blocs / entités custom |
|---|---|---|---|---|---|---|
| 17 | **Atelier d'armes (le « tangible »)** | Vend le stuff des classes physiques : guerrier, assassin, paladin, archer… Atelier d'artisan : mannequins, cuir, métal, forge, armures exposées | 30 × 25 | D | à coder (boutique) | mannequins d'armure, peaux tendues, râteliers |
| 18 | **Tour du mage (l'« intangible »)** | Vend le stuff des différentes classes de magie. Ambiance tailleur fantastique : tissus, bois, dominante violette | tour ∅ 20, 45 de haut | D | à coder (boutique) | rouleaux de tissu, mannequins de robe, lumières violettes, livres flottants |
| 19 | Orbe d'Oblivion | Réinitialiser son arbre de compétences | vendu par le mage : l'objet `skill_tree_rpgs:orb_of_oblivion` existe déjà dans le mod Skill Tree (2 500 Couronnes) | D (16/11) | **fait** (catalogue du mage) | — |

## Boutiques spécialisées (autour de la place et dans les rues qui en partent)

| # | Bâtiment | Rôle | Taille | Source | Mécanique | Blocs / entités custom |
|---|---|---|---|---|---|---|
| 20 | **Enchanteur** | Vend des enchantements vanilla ; tables d'enchantement utilisables | 20 × 20, 2 étages | D | à coder (boutique) | bibliothèques, grimoires, emblème géant |
| 21 | **Apothicaire** | Vend potions et ingrédients ; alambics utilisables | 20 × 18 | D | à coder (boutique) | énorme pot sur la façade (comme dans les captures), fioles, herbes séchées |
| 22 | **Bazar** | Articles courants : sacs à dos (Sophisticated Backpacks, déjà dans le pack), objets moddés, objets utiles | 25 × 20 | D | à coder (boutique) | étals encombrés, caisses, sacs |
| 23 | **Bijouterie** | Pierres et bijoux du mod Jewelry (RPG Series, déjà dans le pack) | 15 × 15 | D | à coder (boutique) | vitrines, gemmes géantes en enseigne |
| 24 | **Casino** | Parier ses Couronnes, avec un gros lot : du stuff très rare (objets uniques de RPG Series) | 35 × 30 | D | mod à trouver (NeoForge 1.21.1) + tables de lots à écrire | machines, tables de jeu, lustres |
| 25 | **Stand de tir à l'arc** | Mini-jeu : tirer sur des cibles mouvantes, avec un tableau des scores | 45 × 20 (pas de tir de 30 blocs) | D | à coder (cibles mobiles + scores) | cibles custom, tableau des scores |

## Ouest et est — quartiers résidentiels (de part et d'autre du V)

| # | Bâtiment | Rôle | Taille | Source | Mécanique | Blocs / entités custom |
|---|---|---|---|---|---|---|
| 26 | **Quartier résidentiel ouest (tes huttes)** | Vide, en trois terrasses plates : tu y poses les bâtiments MineColonies que tu veux (production, logements…) | ≈ 35 000 blocs² | D | existe (huttes MineColonies) | — |
| 27 | **Quartier résidentiel est (tes huttes)** | Pareil, en miroir | ≈ 35 000 blocs² | D | existe | — |
| 28 | ~~Parcelles vides~~ | Fondues dans les quartiers résidentiels 26 et 27 (2026-12-02) | — | — | — | — |

## Sud de la place — logements denses

| # | Bâtiment | Rôle | Taille | Source | Mécanique | Blocs / entités custom |
|---|---|---|---|---|---|---|
| 29 | **Maisons à colombages** | Remplissage organique, rues en pente, canaux | 10 × 12 à 16 × 18, 3 étages (15 de haut avec le toit) | D | décor | colombages, encorbellements, balcons fleuris |
| 30 | Parcelles pour les maisons de la colonie impériale | Tu y poses les logements MineColonies (citoyens qui circulent) | parcelles de 25 × 25 | P | existe | — |

## Entrée sud

| # | Bâtiment | Rôle | Taille | Source | Mécanique | Blocs / entités custom |
|---|---|---|---|---|---|---|
| 31 | **Porte principale + ponts-levis** | Entrée d'honneur, le tunnel cadre la vue sur la place | 40 × 25, 2 à 4 tours rondes de rayon 7 | D | décor (pont-levis animé ?) | herse, chaînes, blason de l'Empire |
| 32 | **Postes de péage** SO et SE | Sur les 2 ponts en diagonale | 15 × 12 chacun | D | décor | barrière, guérite |
| 33 | **4 tours d'angle rondes + remparts hexagonaux** | Enceinte | tours de rayon 10, remparts de 15 à 20 de haut | D | décor | créneaux, bannières |

## Hors les murs

| # | Bâtiment | Rôle | Taille | Source | Mécanique | Blocs / entités custom |
|---|---|---|---|---|---|---|
| 34 | **Campagne de l'Empire au sud** | Grands champs, fermes, immersion sur la route d'arrivée | très grande | D | décor (champs non utilisés par MineColonies) | — |
| 35 | **Faubourgs** | Parcelles pour tes huttes MineColonies hors les murs, zone sans PvP | — | D | existe | — |
| 36 | **Forêt NO** | Parcelles pour tes huttes (bûcheron ?) | — | D | existe | — |
| 37 | **Zone rocheuse NE** | Parcelle pour ta hutte de mine | — | D | existe | — |
| 38 | **Exploitations sur le fleuve** | Pêcheur, moulin ? | — | D | existe / décor | roue à aubes |
| 39 | **Routes est / ouest vers des hameaux** | Hameaux décoratifs | — | D | décor | — |
| 40 | Route impériale sud | Départ des routes commerciales vers les colonies | — | M (routes) | existe | bornes |

## Décisions prises (2026-12-02)

- Arène et donjons : **une seule salle des portails**, dans l'église / le clocher.
- Forge : réparation payante **et** forges en libre-service.
- Péages : **simple décor**.
- Huttes MineColonies : **je n'en pose aucune** ; je réserve des parcelles confortables.
- Toutes les propositions de la version 1 sont gardées.
- Les deux boutiques de classe (lignes 17 et 18) sont distinctes des kits de l'arène PvP. Ces kits se vendent **dans l'arène**, aux points de respawn : hors du périmètre de la cité.

## Ce qui reste à trancher plus tard (pas bloquant pour l'étape 4)

- **Casino** : choisir un mod compatible NeoForge 1.21.1 ; aucun n'est dans le pack pour l'instant.
- **Emplacements exacts** du quartier des classes, du casino et du stand de tir sur ton plan : à placer sur le plan chiffré.
