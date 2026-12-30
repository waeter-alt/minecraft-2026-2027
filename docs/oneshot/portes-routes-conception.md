# Conception : herses des murailles, routes hors des villes, route de guerre du tuto

Fiche : `.claude/oneshot/portes-routes/fiche.md`. Racine Java : `mod/src/main/java/fr/kodistan/interregne`.

## A. Herses (`walls/`)

**Blocs.** `WallBlocks.gate` pose, à `across == 0`, une vraie herse MineColonies sur les 3 colonnes du passage : `gate_wood` au niveau 1, `gate_iron` ensuite, de `floor+1` à `min(crest-1, floor+5 ou +8)`. Au-dessus (niveau 5), le corps du mur. `FACING` = axe du passage. Posée ouverte (OPEN sur toutes les rangées sauf celle du haut, HINGE droite en haut = pointes). `isWallBlock` les reconnaît ; `Walls.already` ne compare que le bloc et l'orientation, donc une herse ouverte ou fermée n'est jamais « à réparer ».

**Qui commande.** `Herses` (nouvelle classe, serveur) est seule à changer l'état des herses d'une muraille. Un mixin sur `AbstractBlockGate` détourne, pour une herse de muraille seulement (index par position construit depuis `WallRegistry`) :
- `useItemOn` → `Herses.clic(joueur)` : membre de la ville seulement ; sinon refus ;
- `setOpen` (IA) et `neighborChanged` (redstone, mises à jour voisines) → rien. Sans cela, toute mise à jour voisine referme une herse ouverte (`powered != OPEN`).
- `playerWillDestroy` : la herse tombe d'un bloc sans objets.
Le clic par MineColonies (droits de ville) reste devant : un membre a `RIGHTCLICK_BLOCK`.

**État.** `HersesData` (SavedData) : par ville, l'état voulu de chaque porte (fermée ou non, par position) et le drapeau « en guerre ». Une fois par seconde, `Herses` lit `Wars.all()` : passage paix → guerre (déclarée, préavis compris, dans un sens ou l'autre) = toutes les portes se ferment + bandeau aux membres « Tes portes se ferment ! » / « X est en guerre contre toi. » ; plus aucune guerre = réouverture. Un membre peut rouvrir pendant la guerre. Couvre le tuto, l'admin, la capitulation et la suppression d'une ville sans toucher à leurs fichiers. Fin d'un chantier de muraille : les herses neuves prennent l'état voulu.

**Passants.** La collision d'une herse de muraille fermée dépend de l'entité (`getCollisionShape` avec `EntityCollisionContext`) : vide pour les habitants et visiteurs de la ville, ses troupes, les caravanes. Aucun d'eux ne peut donc rester coincé, quel que soit l'état. Pour l'œil, une herse voulue fermée se lève quand un passant est à moins de 3 blocs, retombe quand il n'y en a plus ; pas si un ennemi (troupe d'assaut contre la ville, joueur d'une ville en guerre avec elle) est à moins de 10 blocs.
Chemins : MineColonies traite déjà un `DoorBlock` fermé comme franchissable. Pour une `AssaultTroop` ennemie, mixin sur `AbstractPathJob.isPassable` : une herse de muraille fermée n'est pas franchissable, sinon la troupe se colle à la herse.
**Personne d'écrasé** : à l'impact, toute entité dans le plan est poussée du côté où elle se trouve déjà (membres et habitants : vers l'intérieur à égalité), puis les blocs deviennent solides.

**Ennemis.** La brèche vise la porte quand elle est à moins de 40 blocs du point de tracé le plus proche du ralliement : une ligne d'appel dans `WarAssaults.planWallBreach` (`Herses.viser`). Le balayage existant abat alors la herse avec le mur ; « Réparer » et la reconstruction la remettent.

**Animation.** `HersePayload(pos, axe, largeur, hauteur, bois/fer, sens)` aux joueurs proches. Fermeture : le client dessine le panneau qui tombe en 7 ticks (accéléré), le serveur ne pose l'état fermé qu'à l'impact, avec poussière, son et `ArenaShakePayload` (≤ 12 blocs). Ouverture : état ouvert tout de suite, panneau qui remonte en 26 ticks. Une rangée n'est dessinée que tant que son bas est sous le linteau (elle disparaît dans la pierre).

**Indication.** `client/walls/HerseHint` : bulle de la maquette sous le viseur, icône clic droit + « Ouvrir la porte » / « Fermer la porte », dès qu'un membre vise la herse à portée. Toujours, hors tuto compris. Le côté client sait les membres par `IColonyView`. S'efface devant `GesteHud` s'il dessine déjà.

## B. Routes et terres des villes (`routes/`)

**Règle, en un seul endroit** : `TerresRoutes` (pur, testable). Une cellule de route en surface ou en pont sur la terre d'une ville est permise seulement si la ville est un bout de la route, a une porte à ce bout, est hors de l'anneau de la muraille, et si toutes les cellules jusqu'à ce bout sont aussi sur sa terre (tronçon frontière → porte). Un tunnel sous une ville est permis.

**Tracé.** `RouteEnds.of` : porte, sinon frontière. L'arrivée à la porte de l'hôtel de ville (`atDoor`, `fallback`, `walledIn`, `wayOut`) est supprimée. `exclude` : toute terre de ville est `FOREIGN`, sauf pour un bout à porte un couloir de ±10 autour du plus court chemin porte → frontière (Dijkstra sur les colonnes, bâtiments et muraille exclus, sortie choisie par « 2 × pas dans la ville + distance à l'autre bout »). Vaut pour alliance, guerre, impériale, raccord et poste commercial.
**Filet permanent** : `RouteBuilder.slice` retire tout bloc hors du permis (colonne par colonne), reconstructions et décor compris. Les chemins tracés à la main restent dans leur ville (`HandPath.Claim`), test ajouté.

**Mémoire du terrain.** `RouteMemoire` (SavedData) : à chaque bloc posé par un chantier de route (`RouteSite.place`), l'état d'avant et l'état posé, rangés par cellule de la ligne centrale (position). Une reprise (niveau supérieur) garde le premier « avant » et met à jour l'« après ». Restauration d'un ensemble de cellules : seulement si le bloc est encore celui de la route (même bloc, ou sol naturel équivalent) ; colonnes d'une autre route debout laissées ; solides de bas en haut, puis plantes si `canSurvive` ; joueurs et bêtes remontés. Une construction de joueur n'est donc jamais touchée.

**Ville qui s'étend.** Toutes les 5 s, `TerresVeille` compare les cellules de chaque route debout aux revendications (par chunk, mis en cache).
1. Violation jusqu'au bout, ville à ce bout : **recul**. La route est raccourcie jusqu'à 2 blocs hors de la frontière (ou jusqu'à la nouvelle porte).
2. Violation au milieu : **détour**. Étude entre la dernière cellule saine d'avant et la première d'après (marge 24), bouts nus, terres interdites ; retenu si trouvé et ≤ 3 × la fenêtre + 200. Le détour est construit, puis raccordé dans le registre (cellules et plan recousus, `joinAt` des branches décalé).
3. Pas de détour : **tunnel sous la ville**, sous la ligne actuelle. `RoutePlanner.tunnel` : `ProfileSolver` avec un guide qui descend de 1 pour 2 hors de la ville, colonnes de la ville marquées `TOWN` = tunnel seulement, plafond 6 sous le point le plus bas des bâtiments et du sol. Vérification du volume : aucun bloc non naturel ; sinon 12 puis 24 plus bas. Mine de la ville : interdite.
4. Rien de possible : **route fermée**, effacée, les deux villes prévenues.
L'ancien tronçon n'est effacé que lorsqu'aucune caravane ni troupe en route ne l'emprunte (chemins gelés de `Contracts` et `WarMarches`) ; les chemins gelés d'`ImperialRoutes` sont mis à jour pour les départs suivants. Un court message aux villes concernées à chaque cas.
Le chemin des caravanes dans un tunnel suit le plan complet (`Shape`), plus la ligne droite d'un portail à l'autre.

## C. Route de guerre du tuto

`RouteTuto` (dans `routes/`) note, quand la route de guerre d'un couple ville / rivale (`Rivale.estRivaleDe`) est posée, son numéro, la ville et le lieu de la rivale. Combattants : membres venus à moins de 110 blocs de la rivale. Quand la guerre est finie (ou la rivale détruite), sans marche ni assaut entre elles, et que chaque combattant connecté est rentré sur la terre de sa ville : la route s'efface d'un coup, terrain rendu. Entre-temps, flèche vers la ville pour chaque combattant encore dehors (flèches existantes du client). Défaite : la route reste tant que la guerre dure. Entre joueurs : rien ne change.

## D. Preuves
JUnit : `TerresRoutes`, couloir, profil du tunnel, décisions des herses. GameTests : une route de chaque sorte n'entre pas dans une ville ; recul, détour, tunnel, fermeture ; terrain avant/après avec un bloc de joueur ; clic membre / étranger, guerre / paix, passants, troupe ennemie, mise à jour voisine, écrasement. Captures : 5 niveaux × ouverte/fermée, deux orientations, chute en séquence, bulle, bandeau, recul, détour, tunnel.

## E. Corrections après critique (elles priment sur ce qui précède)

**Herses**
1. Clic : côté client, le mixin rend `SUCCESS` sans rien changer ; seul le serveur décide (invisible en solo, visible sur un serveur dédié).
2. Index des herses : copie immuable dans un champ `volatile`, remplacée en entier. `getCollisionShape` et `isPassable` sont appelés hors du fil serveur : ils ne lisent ni `WallRegistry` ni `IColonyManager`.
3. `AssaultTroop.getColony()` est la ville **défendue** : tester `instanceof AssaultTroop` d'abord, toujours solide. Marches et caravanes sont déplacées par `setPos`, sans collision.
4. En guerre, la herse ne se lève jamais pour un passant : il traverse la herse fermée. En paix, elle se lève seulement si le chemin en cours de l'habitant la traverse.
5. `Herses.viser` rend un point décalé d'un bloc vers l'extérieur : le corps de porte va à ±4, la brèche suppose ±3.
6. Les blocs MineColonies sont résolus à l'usage, pas dans le `static` de `STYLES`.

**Routes**
7. Une seule fonction `recoudre(route, de, à, plan)` pour recul, détour, tunnel et raccord de porte. `RouteHooks.connect` passe par elle ; l'accroche ne change qu'à la fin. « Ville à ce bout » se lit dans `pairA/pairB`.
8. Embranchements (`joinRoad == r`) : `joinAt` retrouvé par position ; jonction supprimée → garder l'ancien bout hors des villes jusqu'à elle, sinon raccorder l'embranchement. `joinAt` indexe les cellules hors tunnel : table de correspondance avec `Shape`. `joinable()` refuse une route de guerre.
9. `RouteBuilder` : paramètre `ignorerRoute` (exclue d'`inBand`, ses blocs vus au travers) séparé du permis `TerresRoutes`, qui remplace le garde « cellule sur une terre de ville ». Détour et tunnel dans le style courant de la route.
10. `RouteMemoire` : table par **position de bloc** (premier avant, dernier après, propriétaires) ; un bloc n'est rendu qu'au départ de son dernier propriétaire. « Après » = air : un bloc remplaçable compte comme intact. Mémoriser aussi le bloc sous le plus bas posé. Pas les chemins à la main. Palette et tableaux `long[]`/`int[]`.
11. File d'effacement enregistrée dans `RouteMemoire`, traitée par la veille avec budget par tick et tickets de chunk (1 à 3 s), jamais un `Site` lancé depuis `onDone`. `RouteTuto` est une SavedData et note le chantier au lancement ; si une ville disparaît pendant le chantier, le terrain est rendu.
12. `ImperialRoutes` : numéro de route stocké, `pathThrough` recalculé après chaque recousage, entrée retirée à la fermeture.
13. La veille passe son tour pendant une amélioration ou un `makePeace` de la route, un chantier de muraille ou un assaut ; amélioration refusée pendant un recousage ; deux minutes d'attente après une démolition de muraille.
14. Tunnel : colonnes `TOWN` lues sur le relevé **sans** `overlay`, lit comme sol, eau et `BLOCKED` ignorés, volume vérifié à part. Profondeurs essayées : 6 puis 12.
15. Le mode « porte de l'hôtel de ville » disparaît en entier, avec les usages « rue étroite » de `TOWN`.
