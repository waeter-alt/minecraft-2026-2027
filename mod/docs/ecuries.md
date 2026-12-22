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
- Le sellier ne vend que ce qui sert à un cheval acheté chez nous. Absents exprès : les selles (chaque cheval a déjà la sienne, et elles équiperaient un cheval sauvage), la carotte dorée et la pomme dorée (elles font naître des poulains gratuits), les armures et les tapis (dans les box), la roue. Il vend la **Charrette** (250) et le **Grand chariot** (600), le même objet du mod typé par ses données (voir « Charrettes »).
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
- **Ranger** (`Montures.ranger(joueur)`) : remet au box le cheval actif qui est dehors ; il reste la monture. Attelé, il est dételé et sa charrette (avec le coffre et la charrue posés dessus) va dans l'inventaire du joueur ; refusé tant que le coffre de la charrette contient quelque chose. Si son corps est introuvable, la dernière photo rentrée au box et `dehors` repasse à faux : ce corps est déjà périmé par sa génération, mais une charrette encore attelée à lui n'est pas récupérée.
- **`Monture.apparence`** (sauvegardée) : tout ce que Better Horses dessine (robe, sexe, lignée, espèce, tout le conteneur d'équipement, drapeaux d'équipement, coffre de l'Ender, armure, bannière, selle, nom ; inventaire détaillé en commentaire de `MontureEntites.apparence`). Calculée à chaque photographie du corps (achat, changement de style, rangement, déchargement), jamais en reconstruisant un cheval ; `MontureEntites.appliquer` la rejoue sur un cheval hors du monde.
- `EcurieData.trouver(joueur)` lit sans créer d'entrée (à utiliser partout où l'on ne fait que lire).

## Les box de l'écurie de la ville

- Le client envoie `EcurieOuvrirPayload(hutte)` (bouton de la fiche hutte). Le serveur (`EcurieService.ouvrir`) n'ouvre l'écran des box que si le joueur est membre de la ville de cette hutte, que la hutte est une écurie de niveau 1 ou plus, et qu'il est **à portée** : dans l'emprise du bâtiment gonflée de `PORTEE` = 4 blocs. Sinon il ne répond rien.
- L'écran porte l'identifiant sentinelle `EcurieService.VILLE` à la place d'un PNJ, `Contexte.ville = true` et le niveau de la hutte. Chaque action (`actionVille`) revérifie la portée (« Approche-toi de ton écurie. ») : depuis le hub, la fiche s'ouvre de loin, et un cheval sorti n'importe où contournerait les refus du sifflet.
- Actions : Partir en selle, Choisir, Style, Soigner et **Ranger** (`Montures.ranger`). Acheter et revendre restent aux écuries de la cité.
- **Partir en selle** : la place libre est cherchée autour de la sortie de la hutte (`EcurieAncres.sortie`, tournée et miroitée comme la hutte posée), face à la rue, **avant** de sortir le cheval. S'il n'y en a pas (un joueur a construit devant la porte) : « Pas de place devant ton écurie pour sortir ton cheval. », sans repli à côté du joueur (qui est dans la grange). Au niveau 3 et plus, le cheval sort ferré de frais.
- La ville du joueur passe par `EcurieService.villeDe` (par défaut `Membership.colonyOf`) : les GameTests y mettent une ville témoin.
- GameTests `EcurieVilleBoxTests` : refus loin de la hutte et sans ville, refus si la sortie est bouchée (aucun cheval dans le monde), départ sur la case de sortie face à la rue, ferré au niveau 3, puis rangement.

## Les chevaux exposés dans les box (côté serveur)

- Chaque membre de la ville voit **ses propres** chevaux dans les box de l'écurie de sa ville. Un visiteur d'une autre ville ne reçoit rien : il voit des box vides. Aucune entité n'est créée, ni côté serveur ni côté client : le serveur n'envoie que des données, le client dessine des chevaux hors du monde.
- `ecurie/EcurieVille` calcule ce qu'un joueur voit : `exposition(ServerPlayer)` délègue à `exposition(UUID, ville, EcurieData.Ecurie)`. Vide sans ville, sans écurie construite (niveau 1 ou plus) ou sans le mod des chevaux. S'il reste deux écuries, la plus haute compte.
  - `parRang(ecurie, places)` : le cheval du rang i (son index parmi les chevaux du joueur, l'ordre de l'écran des box) est dans son box si et seulement si i < places du niveau et qu'il n'est pas `dehors`. Un cheval au repos y est. Une revente décale les chevaux suivants d'un box.
  - Les places viennent de `EcurieAncres` (le json du générateur), tournées et miroitées comme la hutte posée : le paquet porte des coordonnées monde.
  - L'apparence est celle rangée dans `Monture.apparence` : aucun cheval n'est reconstruit pour la calculer.
- Paquet `EcurieExpositionPayload` : dimension, position du bloc de hutte, niveau (0 = rien à montrer), `total` (tous les chevaux du joueur, sortis compris, pour « Tes chevaux : n / places »), armes de la ville, et un `Box(rang, x, y, z, lacet, cheval)` par place ouverte, le cheval étant `Apparence(race, tag)` ou vide.
- **Envoi** :
  - tout de suite après une action des écuries (`EcurieService.onAction` : achat, départ, choix, style, soin, revente, rangement), le sifflet (`Montures.appeler`) et une blessure (`Montures.onDeath`, si le maître est en ligne), et après `/interregne ecurie donner` ;
  - un **filet** toutes les `EcurieVille.FILET` = 10 ticks par joueur (étalé sur les ticks) : il recalcule, compare un hash à la signature du dernier envoi et n'envoie que si elle a changé. Il couvre la hutte construite, améliorée, déplacée ou démolie, l'entrée ou la sortie d'une ville, et l'apparence changée à la main (photographiée quand le corps quitte le monde). Il ne lit qu'avec `EcurieData.trouver` : aucune entrée créée pour un joueur sans cheval.
  - La table des signatures est purgée à la déconnexion, au changement de dimension et à la réapparition : le passage suivant renvoie tout.
- Côté client, `client/ecurie/ExpositionClient` garde la dernière exposition reçue (données seulement), vidée à la déconnexion seulement. Le rendu des chevaux, la fiche hutte et le repère de la carte la lisent.
- Points d'injection pour les tests : `EcurieVille.villeDe` (par défaut la même que `EcurieService.villeDe`) et `EcurieVille.envoi` (par défaut le réseau), à remettre à `VILLE_DU_JOUEUR` et `RESEAU`.
- `/interregne ecurie donner <joueur> <race> [n]` (opérateur) : n chevaux de cette race, gratuits, dans la limite des places de son écurie (8 au niveau 5). Pour les captures et la mesure des fps.
- GameTest `EcurieExpositionTests` : ville témoin, paquets capturés à l'achat, au départ, au rangement, au changement de style, au fer posé à la main puis rangé, au sifflet et à la blessure ; le filet n'envoie rien sans changement et renvoie la même exposition après l'oubli de la signature ; aucune entrée d'écurie pour un membre sans cheval ; rien pour un visiteur ; aucun cheval dans le monde en trop ; la déconnexion oublie la signature. Vu seulement en jeu : `Membership` réel, la construction par MineColonies, le rendu.

## Repère sur la carte du monde de Xaero

- L'écurie de **sa** ville apparaît sur la carte du monde de Xaero (`xaeroworldmap-neoforge-1.21.1-1.47.0.jar`, celle du pack) avec l'icône 16×16 `textures/gui/carte/ecurie.png`, sur le bloc de la hutte ; au survol : « Écurie de ta ville · niv. N » (`interregne.ecurie.carte.survol`). Elle vient de l'exposition (`ExpositionClient.ecurie()`) : sans ville, sans écurie construite, ou sur la carte d'une autre dimension, rien.
- Xaero est **facultatif** : `compileOnly` dans `build.gradle` (1.47.0, la version du pack). Le jeu démarre sans lui.
- Version : 1.47.0 (Duncan l'a montée dans `jouer`, commit 03da91fc) parce que Create 6.0.10 refuse toute Xaero's World Map avant 1.40.2. Même version dans `launcher/pack/mods`, dans le `compileOnly` et dans `env/mods.txt` (`client xaeros-world-map`), donc le client de test a la pile des joueurs, Create compris. Depuis la 1.4x, `ElementReader.getTooltip` renvoie `xaero.lib.client.gui.widget.Tooltip` : notre `Lecteur` renvoie un `CursorBox` (qui l'étend) et doit être compilé contre la même version que celle du pack, sinon la méthode ne surcharge plus rien et le survol disparaît sans erreur. Ce `Tooltip` vit dans la xaerolib que la carte embarque (jar-in-jar) : `build.gradle` l'extrait du jar même de la carte (tâche `extraireXaeroLib`, configuration `xaeroCarte`) pour la mettre en `compileOnly`. Sans elle, javac échoue (« class file for xaero.lib.client.gui.widget.Tooltip not found »). À chaque montée de Xaero : changer l'identifiant Modrinth aux deux lignes de `build.gradle`, puis vérifier par `javap` que `XaeroEcurie$Lecteur` a un pont `getTooltip(Object,Object,boolean)` du même type de retour que celui de `ElementReader`.
- Preuve : d'abord avec 1.39.12 en retirant Create (repère vu, démarrage sans Xaero propre), à refaire avec 1.47.0 et la pile complète (cible de capture de la carte Xaero).
- Deux classes, pour que rien ne charge un type `xaero.*` sans Xaero :
  - `client/carte/XaeroCrochet` (abonné au bus, **aucun type `xaero.*`**) : à chaque tick client, si `ModList` dit `xaeroworldmap` chargé, appelle `XaeroEcurie.essayer()` jusqu'à ce que l'inscription passe, puis s'arrête. Une `LinkageError` ou une exception (une autre version de Xaero dont l'API a bougé) écrit un seul avertissement dans le log et coupe le repère, le jeu continue.
  - `client/carte/XaeroEcurie` (jamais abonné, appelé seulement par le crochet) : un `ElementRenderer`, son `ElementReader` et son `ElementRenderProvider`, inscrits par `WorldMap.mapElementRenderHandler.add`. API publique de Xaero, aucun mixin. On attend que `mapElementRenderHandler` existe (Xaero le crée pendant sa propre initialisation client, dans un ordre inconnu par rapport à la nôtre).
- À revoir à chaque mise à jour de Xaero : un avertissement « repère de l'écurie impossible sur la carte de Xaero » dans le log veut dire que son API a changé.

## Ferré de frais (proposition par défaut, en attente de l'accord de Duncan)

- `Montures.ferrer(cheval)` : +10 % de vitesse (modificateur transitoire `interregne:ferre_de_frais`) pendant `Ecuries.FERRE_MINUTES` minutes, fin notée dans les données persistantes du cheval. Un tick serveur (toutes les secondes) le retire à l'heure dite ; un corps rechargé le retrouve s'il reste du temps, le perd sinon. À appeler quand un cheval sort de l'écurie de la ville au niveau `Ecuries.NIVEAU_FERRE` ou plus. Tout le code est dans le bloc « Freshly shod » de `Montures` : s'il est refusé, on le retire d'un bloc.

## Charrettes

Lu dans le bytecode d'Icy's Better Horses 2.1.8 (`javap -c`, 2026-12-22) :

- **L'objet** : `icys-better-horses:horse_cart_gear` (`HorseCartItem`). Son type est dans ses données : `minecraft:custom_data` = `{Cart:{Type:"buggy"|"wagon"}}` (`HorseCartItem.setType` / `storedType`, ids de `CartType.BUGGY` / `WAGON`). Sans type, le mod prend `CartType.defaultFor(trait)` : un grand chariot pour un cheval de trait. Nos objets sont donc toujours typés.
- **Le harnais** : l'objet va dans l'emplacement `GearSlot.STABILIZER` du conteneur d'équipement (le même que le harnais planeur ; `GearSlot.accepts` prend les deux). L'écouteur du conteneur (`bh_onContainerChanged` → `bh_syncGearFlags`) en déduit aussitôt les attachements `CART` (vrai si l'emplacement tient l'objet) et `CART_TYPE` (`bh_syncCartType`). Un grand chariot sur un cheval qui n'est pas de trait devient **sans un mot** une petite charrette : il faut refuser avant (`bh_mayUseLargeCart` = l'archétype de la race autorise le grand chariot ; le Belge l'est, l'Islandais non, vérifié par GameTest).
- **L'entité** : `CartRig.tick` → `syncCartEntity`, au tick suivant du cheval. S'il a le harnais et pas de charrette vivante : il cherche `bh_getCartId` dans le niveau ; absente, il attend 100 ticks, puis `HorseCartEntity.spawnFor(cheval)` (crée l'entité, type pris au cheval, `bindTo` qui pose l'id de la charrette sur le cheval, place derrière lui, `addFreshEntity`). Sans harnais, il retire la charrette (sauf posée au sol) et vide l'id. `CartRig.bind` ne fait que garder l'entité.
- **Refus du mod** (`HorseCartEntity.switchRefusal`, énumération `Refusal`) : ils servent à **changer** une charrette déjà dans le monde (`DRAFT_ONLY`, `RIDERS`, `PLOUGH`, `CHEST`, `BLOCKED`) ; un nouvel attelage ne rencontre que `DRAFT_ONLY`. Leurs textes (`message.icys-better-horses.cart_size_*`) et ceux de son écran de charrette sont traduits dans notre `fr_fr.json`.
- **Mort du cheval** : `HorseCartEntity.strand(cheval)` pose une charrette autonome (pour les caravanes, voir la conception §2.3). Nos montures ne meurent pas.

Notre chemin (`MontureEntites`, seule classe qui nomme ces types) :

- `refusAttelage(cheval, charrette)` (le grand chariot refusé hors cheval de trait), `harnacher(cheval, objet)` (étape 1, cheval hors du monde possible), `atteler(cheval)` (étape 2, cheval dans un monde serveur : `spawnFor` puis `bh_bindCartEntity`, la charrette est là tout de suite ; rend l'entité). Réutilisable pour les caravanes : créer le cheval, `harnacher`, `addFreshEntity`, `atteler`.
- `charretteDe`, `retirerCharrette` (l'entité quitte le monde, le harnais reste), `coffreCharretteVide`, `deteler` (retire l'entité, vide le harnais par `setItem` pour que le mod le voie, rend le contenu du coffre de la charrette en le vidant, l'objet, le coffre et la charrue posés). Ranger refuse quand même un coffre plein : au maître d'écurie, on vide d'abord son coffre plutôt que de tout recevoir en vrac.
- `trait(niveau, race)` : cheval de trait pour le mod, mis en cache par race ; envoyé à l'écran (`EcurieStatePayload.Vue.trait`, 7e champ, `NeoForgeStreamCodecs.composite`).
- `EcurieStatePayload.Charrette` (AUCUNE, CHARRETTE, CHARIOT) lit le type d'un objet sans les classes du mod (écrans, notes du sellier). Les prix y sont et doivent rester ceux de `cite_shops/palefrenier.json`.

Règles :

- **Atteler** : dans la fiche de la monture (`BoxScreen`, écuries de la cité comme de la ville), une rangée Aucune / Charrette / Grand chariot au-dessus du bouton de départ. Le grand chariot est grisé (cadenas, « Réservé aux chevaux de trait. ») pour un cheval qui n'est pas de trait. Si le joueur porte la charrette choisie : « Partir attelé », elle est prise dans son inventaire ; sinon « Acheter et atteler » avec le prix dans le bouton (payée comme les écuries : bourse de la cité, jamais la banque régionale).
- **Paquet** : action `ATTELER` d'`EcurieActionPayload` (`race` = id de la charrette, `cout` = prix vu, 0 si elle vient de l'inventaire), traitée comme `PARTIR` par `EcurieService.agir` et `actionVille`, puis `Montures.partir(…, charrette, vu)`. Tout ce qui peut refuser (cheval attelé, race, prix changé, bourse) est vérifié avant de prendre ou payer la charrette ; un départ qui échoue ensuite rend l'objet.
- **Sifflet** : refusé tant que le cheval est attelé (`Montures.venir`, notre sifflet remplace celui du mod). Un cheval encore harnaché dans son box (blessé attelé) vient sans sa charrette, rendue au joueur avec tout ce que contenait son coffre (rien n'est perdu) ; de même au départ « Partir en selle ».
- **Rangement** : voir Ranger plus haut. Toute mise au box (`rentrer` : rangement, blessure, changement de monture) retire l'entité de la charrette avec le cheval : aucune charrette orpheline.
- Commande d'opérateur : `/interregne ecurie atteler <joueur> charrette|chariot` (la monture sort à côté du joueur, attelée, charrette offerte ; pour les captures en jeu). `EcurieBench` accepte `charrette=charrette|chariot` (photos `attele-cote`, `attele-trois-quarts`).
- GameTest `EcurieCharretteTests` (chaque étape par `EcurieService.onAction`) : refus du grand chariot pour l'Islandais sans rien payer, prix changé refusé, Belge attelé au grand chariot payé 600 avec l'entité liée tout de suite, sifflet refusé, rangement refusé coffre plein puis dételage qui rend le chariot, nouveau départ avec le chariot porté sans payer, cheval blessé attelé coffre plein puis « Partir en selle » après le repos (chariot et blé du coffre rendus, coffre vidé), aucune charrette restée au monde.
- UiShot : `ecurie:charrette` (Islandais, Charrette choisie, grand chariot verrouillé) et `ecurie:charrette-trait` (Belge, Grand chariot choisi).

## À brancher plus tard

- Le changement de monture partout (niveau 5) n'a pas de code serveur.

## Tester

- `EcurieTests` (GameTests) : achat, cadeau, sifflet, repos, apparence, revente, lien, robes.
- UiShot `screen=ecurie` (tout) ou `screen=ecurie:<page>`, pages dans `EcurieClient.CAPTURES`.
- `/interregne ecurie repos <joueur> <secondes>` met la monture au repos.
- `/interregne ecurie donner <joueur> <race> [n]` donne n chevaux gratuits (races : `islandais`, `appaloosa`, `belge`, `quarter`, `arabe`, `andalou`, `pursang`, `frison`).
