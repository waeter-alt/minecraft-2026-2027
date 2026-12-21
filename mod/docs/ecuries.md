# Écuries et montures

Les chevaux viennent du mod Icy's Better Horses (huit races, robes, lien, capacités). Nous décidons de tout ce qui touche au joueur : l'achat, les box, le repos, le sifflet. Maquettes validées par Duncan : `maquette-achat-cheval.html` et `maquette-box.html`.

| Quoi | Où |
|---|---|
| Races, prix, textes | `ecurie/Race` |
| Places, repos, soin, armures | `ecurie/Ecuries` |
| Règles (achat, sifflet, repos, revente) | `ecurie/Montures` |
| Sauvegarde, par joueur | `ecurie/EcurieData` (`data/interregne_ecurie.dat`) |
| Seul code qui touche aux classes du mod de chevaux, côté serveur | `ecurie/MontureEntites` |
| Vendeurs, paquets, commandes | `ecurie/EcurieService` |
| Écrans | `client/ecurie/` : `AchatScreen`, `BoxScreen`, base commune `EcranEcurie`, aperçus `Chevaux` |
| Vue en selle, touches | `client/ecurie/EnSelleClient` |

## Règles

- Trois PNJ aux écuries de la cité. Le **marchand de chevaux** (`marchand_chevaux`) vend les chevaux. Le **palefrenier** (`garde_ecuries`), dehors à côté de la porte, ouvre les box. Le **sellier**, derrière le comptoir, vend l'équipement ; il garde l'identifiant `palefrenier`, celui des mondes déjà bâtis, et son catalogue est `cite_shops/palefrenier.json`.
- Dans une cité déjà bâtie, le marchand et le palefrenier apparaissent seuls quand le sellier se charge (`EcurieService.poser`), une seule fois, là où l'éditeur de PNJ les a mis s'il les a déplacés.
- Le sellier ne vend que ce qui sert à un cheval acheté chez nous. Absents exprès : les selles (chaque cheval a déjà la sienne, et elles équiperaient un cheval sauvage), la carotte dorée et la pomme dorée (elles font naître des poulains gratuits), les armures et les tapis (dans les box), la charrette et la roue.
- Une seule monture active. Le sifflet (P, la touche du mod) la fait venir ; il refuse en arène, pendant un assaut et hors des trois mondes du jeu.
- Un cheval ne meurt pas : il se repose au box, 10 min sans écurie de ville. Le soin met fin au repos.
- Le lien donne au plus +15 % (`MontureLienMixin`). La Seconde chance de l'Andalou et le cabrage du Frison ne marchent ni en arène ni en assaut (`MontureSecondeChanceMixin`, `MontureCabrageMixin`).
- En selle, la vue passe derrière le cavalier, et revient à la descente.
- **Premier cheval offert** : le tutoriel montre « Va chercher ton cheval » avant « Fonde ta ville », à un joueur sans ville, dans les murs de la cité (`ecurie/PremierCheval`, carte dans `client/tutorial/conseils/Cartes`). L'étape s'efface dès qu'il monte, passe le pont-levis, ou si le marchand manque. Cadeau à la main : `/interregne ecurie cadeau <joueur>`.

## La hutte de la ville

- Hutte MineColonies `interregne:ecurie` (paquet `ecurie/hutte` : `EcurieHutte` enregistre le bloc, l'objet et le bâtiment ; `EcurieHutBlock`, nom de hutte `blockhutecurie` ; `BuildingEcurie`, 5 niveaux, plans `ecurie/ecurie1..5` du pack partagé « Couronne Vacante »). Aucun citoyen n'y travaille.
- Le bloc est une écurie miniature (Blockbench, `art/ecurie/ecurie_hutte.bbmodel`) ; c'est aussi l'icône de sa carte au catalogue.
- Débloquée dès l'Hôtel de ville niveau 1, catégorie Fondamentaux (`BuildingUnlocks`). **Une seule par ville** (`UniqueHuts`) : la seconde est refusée à la pose (« Une ville n'a qu'une écurie : celle de … ») et grisée au catalogue. Son prix suit la règle commune des huttes (`BuildCosts`).
- Textes : `building_info.json` (`ecurie`), langues (`block.`, `item.`, `com.interregne.building.ecurie[.desc]`, survol du repère Xaero `interregne.ecurie.carte.survol`).
- Construire pour tester : `/playtest hutte <ville> ecurie <niveau>` pose la hutte dans une place libre de la ville (ou reprend celle qui existe) et la construit niveau après niveau par le chantier instantané, en relevant l'Hôtel de ville s'il le faut.
- GameTests `EcurieHutteTests` : l'entrée (5 niveaux, plans `ecurie`, Fondamentaux niveau 1, unique), la pose Structurize des 5 niveaux sur terrain plat et sur pente sans creuser autour, le refus de la seconde.

## À brancher plus tard

- La hutte « écurie » de la ville : `Montures.niveauEcurie` renvoie 0 tant qu'elle n'existe pas. L'écran des box sait déjà l'afficher (`contexte.ville`). Le « ferré de frais » et le changement de monture partout n'ont pas de code serveur.

## Tester

- `EcurieTests` (GameTests) : achat, cadeau, sifflet, repos, apparence, revente, lien, robes.
- UiShot `screen=ecurie` (tout) ou `screen=ecurie:<page>`, pages dans `EcurieClient.CAPTURES`.
- `/interregne ecurie repos <joueur> <secondes>` met la monture au repos.
