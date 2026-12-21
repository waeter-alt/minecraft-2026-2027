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
- GameTests `EcurieHutteTests` : l'entrée (5 niveaux, plans `ecurie`, Fondamentaux niveau 1, unique), la pose Structurize des 5 niveaux sur terrain plat et sur pente sans creuser autour, le refus de la seconde, le niveau de la ville et ses places, le rangement d'un cheval dont le corps a disparu.

## Le niveau, « dehors », l'apparence rangée

- **Niveau** : `Montures.niveau(ville)` = le plus haut niveau construit parmi les écuries de la ville (0 sans ville ni écurie ; s'il en reste deux, la meilleure compte). `Montures.niveauEcurie(server, joueur)` passe par `Membership.colonyOf`, qui marche hors ligne : un cheval blessé pendant l'absence de son maître se repose selon l'écurie de sa ville. Il règle les places (3, 4, 5, 6, 8 aux niveaux 1 à 5) et le repos.
- **`Monture.dehors`** (sauvegardé) : vrai quand son corps a été mis dans le monde (`partir`, sifflet), faux quand `rentrer` le reprend. Le cheval d'un box est exposé si et seulement s'il n'est pas dehors.
  - **Limite** : un corps qui quitte le monde par un autre chemin que `rentrer` (retiré par un autre mod ou un nettoyage d'entités, laissé dans un chunk jamais rechargé) laisse `dehors` vrai : le box reste vide jusqu'au sifflet ou à **Ranger**. `onLeave` ne fait que photographier, il ne distingue pas un déchargement de chunk d'une disparition.
- **Ranger** (`Montures.ranger(joueur)`) : remet au box le cheval actif qui est dehors ; il reste la monture. Refusé s'il est attelé. Si son corps est introuvable, la dernière photo rentrée au box et `dehors` repasse à faux : ce corps est déjà périmé par sa génération, mais une charrette encore attelée à lui n'est pas récupérée.
- **`Monture.apparence`** (sauvegardée) : tout ce que Better Horses dessine (robe, sexe, lignée, espèce, tout le conteneur d'équipement, drapeaux d'équipement, coffre de l'Ender, armure, bannière, selle, nom ; inventaire détaillé en commentaire de `MontureEntites.apparence`). Calculée à chaque photographie du corps (achat, changement de style, rangement, déchargement), jamais en reconstruisant un cheval ; `MontureEntites.appliquer` la rejoue sur un cheval hors du monde.
- `EcurieData.trouver(joueur)` lit sans créer d'entrée (à utiliser partout où l'on ne fait que lire).

## Les box de l'écurie de la ville

- Le client envoie `EcurieOuvrirPayload(hutte)` (bouton de la fiche hutte). Le serveur (`EcurieService.ouvrir`) n'ouvre l'écran des box que si le joueur est membre de la ville de cette hutte, que la hutte est une écurie de niveau 1 ou plus, et qu'il est **à portée** : dans l'emprise du bâtiment gonflée de `PORTEE` = 4 blocs. Sinon il ne répond rien.
- L'écran porte l'identifiant sentinelle `EcurieService.VILLE` à la place d'un PNJ, `Contexte.ville = true` et le niveau de la hutte. Chaque action (`actionVille`) revérifie la portée (« Approche-toi de ton écurie. ») : depuis le hub, la fiche s'ouvre de loin, et un cheval sorti n'importe où contournerait les refus du sifflet.
- Actions : Partir en selle, Choisir, Style, Soigner et **Ranger** (`Montures.ranger`). Acheter et revendre restent aux écuries de la cité.
- **Partir en selle** : la place libre est cherchée autour de la sortie de la hutte (`EcurieAncres.sortie`, tournée et miroitée comme la hutte posée), face à la rue, **avant** de sortir le cheval. S'il n'y en a pas (un joueur a construit devant la porte) : « Pas de place devant ton écurie pour sortir ton cheval. », sans repli à côté du joueur (qui est dans la grange). Au niveau 3 et plus, le cheval sort ferré de frais.
- La ville du joueur passe par `EcurieService.villeDe` (par défaut `Membership.colonyOf`) : les GameTests y mettent une ville témoin.
- GameTests `EcurieVilleBoxTests` : refus loin de la hutte et sans ville, refus si la sortie est bouchée (aucun cheval dans le monde), départ sur la case de sortie face à la rue, ferré au niveau 3, puis rangement.

## Ferré de frais (proposition par défaut, en attente de l'accord de Duncan)

- `Montures.ferrer(cheval)` : +10 % de vitesse (modificateur transitoire `interregne:ferre_de_frais`) pendant `Ecuries.FERRE_MINUTES` minutes, fin notée dans les données persistantes du cheval. Un tick serveur (toutes les secondes) le retire à l'heure dite ; un corps rechargé le retrouve s'il reste du temps, le perd sinon. À appeler quand un cheval sort de l'écurie de la ville au niveau `Ecuries.NIVEAU_FERRE` ou plus. Tout le code est dans le bloc « Freshly shod » de `Montures` : s'il est refusé, on le retire d'un bloc.

## À brancher plus tard

- Le changement de monture partout (niveau 5) n'a pas de code serveur.

## Tester

- `EcurieTests` (GameTests) : achat, cadeau, sifflet, repos, apparence, revente, lien, robes.
- UiShot `screen=ecurie` (tout) ou `screen=ecurie:<page>`, pages dans `EcurieClient.CAPTURES`.
- `/interregne ecurie repos <joueur> <secondes>` met la monture au repos.
