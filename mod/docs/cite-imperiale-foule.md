# Cité impériale : la foule hors entités

*Chantier cite-retouches-1, tâche T11a (2026-12-11) : logique, données, dialogues. Le rendu côté client, le renvoi des zones après une édition de PNJ et la mesure avant/après viennent avec T11b.*

## En bref

Les passants de la cité ne sont plus des entités Minecraft. Le serveur dessine une fois des **voies** (les chemins que la foule peut prendre) quand la couche « pnj » est générée, les garde avec le monde, et les envoie aux joueurs qui entrent dans la cité. Chaque client fait marcher la foule lui-même, sans entité, sans réseau et sans coût serveur.

Ce qui reste en entités : les marchands (on interagit avec eux), les gardes de rue, les courtisans, le ménestrel, le prêtre, le crieur. Les quatre rôles de marcheurs (`passant`, `passante`, `bourgeois`, `ouvrier`) sont **remplacés** par la foule client, bien plus nombreuse : 1 passant pour 9 blocs de voie, contre 1 marcheur pour 38 blocs de rue avant.

## Les pièces (`cite/foule/`)

| Classe | Rôle |
|---|---|
| `FouleVoies` | `build(plan, terrain, sol)` : graphe **brut**, deux couloirs le long de chaque rue dans l'enceinte (un seul au milieu sous 6 blocs de large) et une boucle dans chaque place. Exclus : éléments `batiment`, `porte`, `pont`, `marche`, `escalier`, `plateforme`, `parcelle`, marches de seuil, eau et bord des canaux. Ce que le plan ignore (lampadaire, banc, charrette) est jugé par un `Sol` qui lit le monde (`FouleSol`) ou la scène des tests. `clip(brut, zones)` coupe le graphe par les zones ; pure. |
| `FouleZones` | Disques interdits de **R = 4** autour de chaque vendeur et de chaque comptoir. Centre = case du marqueur **plus l'écart enregistré par l'éditeur de PNJ** (interface `Ecarts`, branchée par l'éditeur ; aucun écart tant qu'il ne l'est pas). Une case de voie à moins de R + 0,5 est coupée, ce qui garde aussi les pas en diagonale hors de R. |
| `FouleSim` | Fait marcher N passants, de façon déterministe (une graine par passant : rôle, vitesse de 0,035 à 0,06 bloc par tick, arrêts de 2 à 6 s, choix aux carrefours). Deux règles à chaque pas : jamais dans une zone (un pas qui y entrerait est refusé, le passant fait demi-tour, compté dans `refus()`) ; à moins de 0,8 bloc derrière quelqu'un qui va dans le même sens sur la même voie, on ralentit. `step(actif, lointains)` : les passants loin des joueurs avancent par paquets de ticks. |
| `FouleGraphe` | Les voies : cases successives voisines, codées en un octet par case. |
| `CiteFoule` | SavedData du monde : graphe brut en coordonnées du monde, vendeurs et comptoirs (clé, case). Écrit par `CiteGenerator` à la couche « pnj » (`CiteFoule.poser`). Les zones sont calculées **à l'envoi**, avec les écarts du moment. |
| `FoulePayload` | Graphe brut + zones, en morceaux de 256 ko au plus. Zéro morceau = « pas de foule ici ». |
| `FouleEntree` | Abonné propre : toutes les 20 ticks, regarde si le joueur est dans la zone de la cité (`CityZone` de la musique, en lecture seule ; à défaut, les bornes des voies), et envoie la foule à l'entrée ou à la connexion dans la cité. `renvoyer(server)` la renvoie à tous ceux qui sont dedans (après une régénération). |
| `FouleReception` | Côté client, sans classe client : recolle les morceaux et passe le résultat à `FouleReception.ecouteur` (branché par le rendu, T11b). |
| `Dialogues` | Lit `interregne/cite_imperiale/dialogues.json` (des deux côtés). `Figurants` y prend ses répliques. |

## Clés stables des gardes de rue

Les gardes de rue (`decor/Foule`) avaient pour clé `rue<n>`, `n` étant leur rang dans le parcours de toutes les rues : retracer une rue décalait toute la numérotation, et l'éditeur de PNJ range ses écarts par clé. Leur clé est maintenant leur place dans le plan : `rue:<x>:<z>` (`b` en plus pour le second d'une paire, avec l'interrupteur). Chaque rue compte ses propres emplacements et alterne ses propres côtés : une rue redessinée ne change rien aux autres (`FouleVoiesTest`).

## Interrupteur de mesure (dev seulement)

`-Dinterregne.fouleEntites=true` (`FouleMode`) :
- remet les marcheurs en entités dans `decor/Foule` (un emplacement sur neuf reste un garde, les autres retrouvent leurs passants, seuls ou à deux) ;
- rétablit `Vendors.WALKERS` (les marcheurs se promènent à nouveau autour de leur point) ;
- coupe l'envoi de la foule aux clients.

Il sert à reproduire le coût serveur de l'ancienne foule pour la mesure avant/après (T11b : option `--foule-entites` de `tools/cite_test_world.sh`). Un monde de joueurs ne le met jamais.

## Preuves

- JUnit `FouleVoiesTest` (plan entier, marqueurs réels) : aucune case de voie dans une zone ni entre deux cases ; aucune case dans un élément exclu ni sans place pour un corps ; 20 000 ticks de `FouleSim` sans entrée en zone et sans pas refusé ; un vendeur décalé de 10 blocs emporte sa zone et libère l'ancienne ; clés des gardes indépendantes de l'ordre des rues ; au moins 4 fois plus de passants que de marcheurs de l'ancienne foule (comptés avec l'interrupteur) ; envoi en morceaux recollé à l'identique ; même graine, même marche ; ralentissement derrière un autre.
- JUnit `DialoguesTest` : chaque astuce nomme un fichier du dépôt qui existe, aucune réplique vide ou en double, au moins 15 astuces, au moins 8 répliques par rôle de passant, aucune astuce sur l'arène.
- GameTest `FouleTests.aucunPassantDansLaZoneDUnVendeur` : une rue en L d'une trentaine de blocs, un vendeur posé par `CiteSpawns.apply`, un comptoir, un poteau sur la voie ; voies tirées des blocs du test, 2 400 ticks : aucun passant à moins de R du vendeur (à sa vraie place) ni du comptoir, aucun passant en entité.

## Dialogues et astuces

Fichier `mod/src/main/resources/interregne/cite_imperiale/dialogues.json`. Une astuce porte `"astuce": true` et `"feature"`, le fichier qui fait ce qu'elle dit. Chacune a été vérifiée dans ce fichier ; aucune ne parle de l'arène, aucune n'invente un lieu ou une mécanique, aucune ne cite le prix d'une partie de tir ni la récompense d'un record (décisions réservées à Duncan).

Les répliques déjà présentes (gardes, passants, courtisans, ménestrel, prêtre) sont reprises telles quelles. Chaque rôle de passant a maintenant 8 ou 9 répliques ; 20 astuces en tout.

| Rôle | Astuce | Feature | Ce que le code fait |
|---|---|---|---|
| passant | Déposer ses Couronnes à la Banque impériale ne coûte rien. C'est le retrait qui se paie. | `mod/src/main/java/fr/kodistan/interregne/economy/ImperialBank.java` | « Deposits are free, withdrawals cost a fee » (`feeFor`). |
| passant | Mon compte à la Banque, je n'y touche qu'à ses guichets, ici, dans la cité. | `mod/src/main/java/fr/kodistan/interregne/economy/ImperialBank.java` | Compte personnel « reached only at its counters in the citadel ». |
| passant | Les tables du casino ne prennent que des jetons. Le changeur vous les vend une Couronne pièce, et vous les rachète au même prix. | `mod/src/main/java/fr/kodistan/interregne/cite/jeux/ChangeurBehaviour.java` | Le croupier vend et rachète les jetons au pair ; les tables ne prennent que des jetons. |
| passant | Un portail qui ne mène encore nulle part vous inscrit dans sa file. On part dans l'ordre, dès qu'il s'ouvre. | `mod/src/main/java/fr/kodistan/interregne/cite/eglise/PortalService.java` | Portail sans destination : file d'attente, vidée dans l'ordre quand la destination existe. |
| passant | Le maître du tir tient le tableau des dix meilleurs tireurs. Un jour, mon nom y sera. | `mod/src/main/java/fr/kodistan/interregne/cite/jeux/ArcheryScores.java` | Tableau des meilleurs scores gardé avec le monde, `BOARD = 10`. |
| passante | Payez sans compter vos pièces : la monnaie vous revient d'elle-même, dans le moins de pièces possible. | `mod/src/main/java/fr/kodistan/interregne/economy/Wallet.java` | Le paiement prend les pièces et rend la monnaie « in the fewest pieces ». |
| passante | Dix Couronnes font une bourse, et chaque pièce en vaut dix de la précédente, jusqu'au Trésor du dragon. | `mod/src/main/java/fr/kodistan/interregne/economy/Couronnes.java` | Six paliers ×10 : couronne 1, bourse 10 … trésor du dragon 100 000. |
| passante | Les jetons du casino ne comptent pas dans la bourse : n'espérez pas payer le boulanger avec. | `mod/src/main/java/fr/kodistan/interregne/cite/jeux/Jetons.java` | « the Wallet never counts it » ; le rachat de l'Empire le refuse. |
| passante | Regardez le cadre des objets : vert, c'est peu commun, bleu rare, violet épique, et l'or, légendaire. | `mod/src/main/java/fr/kodistan/interregne/rarete/Rarete.java` | Couleurs des raretés (vert, bleu, violet, or) ; infobulle, cadre des cases et boutiques via `Raretes.of`. |
| passante | Au tableau des groupes, c'est une annonce par tête, et elle s'efface au bout de vingt minutes. | `mod/src/main/java/fr/kodistan/interregne/cite/eglise/GroupBoardService.java` | « one announcement per player, twenty minutes each ». |
| bourgeois | À l'Hôtel des Ventes, c'est l'Empire qui fixe le prix. Il rachète tout ce qui a de la valeur et le revend plus cher. | `mod/src/main/java/fr/kodistan/interregne/cite/services/AuctionHouse.java` | Rachat à prix fixe, revente plus chère, jamais d'ordre entre joueurs. |
| bourgeois | « Tout vendre » ne prend que le sac, jamais ce que vous gardez sous la main dans la barre. | `mod/src/main/java/fr/kodistan/interregne/cite/services/AuctionHouse.java` | « Tout vendre only sells the bag (never the hotbar) ». |
| bourgeois | Vendu trop vite ? Le marchand vous la rend au prix qu'il vous a payé, si vous revenez dans les dix minutes. | `mod/src/main/java/fr/kodistan/interregne/cite/shop/RecentSales.java` | Ventes récentes rachetables au prix reçu, `TTL_TICKS` = 10 min. |
| bourgeois | Aux Entrepôts de la Couronne, plus on achète de caisses, plus elles coûtent ; plus on en vend, moins on en tire. | `mod/src/main/java/fr/kodistan/interregne/region/ImperialMarket.java` | Acheter vide le stock et monte le prix, vendre le remplit et le baisse. |
| bourgeois | Laissés tranquilles, les stocks des Entrepôts reviennent peu à peu à leur niveau. Il suffit d'attendre son heure. | `mod/src/main/java/fr/kodistan/interregne/region/ImperialMarket.java` | « Left alone, each stock drifts back to its base » (une caisse par période). |
| ouvrier | Une colonie ouvre sa route vers l'Empire depuis son Relais commercial, sur son trésor. Une fois bâtie, la route reste. | `mod/src/main/java/fr/kodistan/interregne/commerce/ImperialRoutes.java` | Ouverte depuis le Relais commercial, payée par le trésor, « it stays for good ». |
| ouvrier | Les caravanes qui montent vers l'Empire prennent la route impériale de leur colonie. | `mod/src/main/java/fr/kodistan/interregne/commerce/ImperialRoutes.java` | « Caravans to the Empire (Contracts#sellImperial) walk it ». |
| ouvrier | Pour commercer avec une colonie, il faut une alliance, et une route entre les deux. | `mod/docs/boucle-de-jeu-colonies.md` | Tableau « Commerce (contrats, caravanes) : exige une alliance et une route ». |
| ouvrier | Une alliance signée trace d'elle-même la route entre les deux colonies. | `mod/docs/boucle-de-jeu-colonies.md` | « La signature trace cette route toute seule, gratuitement (AllianceRoad) ». |
| ouvrier | Le banquier n'ouvre votre compte que s'il a un guichet à côté de lui. | `mod/src/main/java/fr/kodistan/interregne/cite/centre/Banquier.java` | Ouvre le compte depuis le guichet le plus proche ; sans guichet, simple PNJ. |

## Limites connues

- La couche « pnj » seule (sans « tout ») ne reconstruit pas les remparts en mémoire : un vendeur posé par les remparts n'aurait pas de zone après un `generer pnj`. Aucun vendeur n'y est posé aujourd'hui.
- Le passage d'une voie à l'autre à un carrefour est un saut d'au plus 1,4 bloc ; le rendu (T11b) peut le lisser.
