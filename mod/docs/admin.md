# /admin : l'Intendance du serveur

`/admin` (opérateurs, niveau 2) donne la **tablette d'administration** et ouvre l'écran de l'Intendance : tests, villes, joueurs, arène, guerres, donjons, journal, serveur. Ensuite, un clic droit avec la tablette ouvre l'écran ; la commande reste le secours.

## Règles communes

- Le serveur revérifie à chaque paquet que le joueur est opérateur. Sinon : refus « Réservé aux opérateurs. », une ligne WARN au log, rien ne change.
- Huit actions par seconde au plus par admin. Chaque nombre est borné côté serveur (dons, durée de bouclier…).
- Chaque action réussie s'écrit au journal (type « Admin »), avec le nom de l'admin.
- Code : `admin/` (serveur), `admin/net/` (paquets), `client/admin/` (écran).

## Points à connaître

- **Finir un chantier** : bâtiments, démolitions et murailles. Les routes sont exclues, parce qu'une route appartient à deux villes ou au calendrier d'une guerre. Refusé si la ville subit un assaut en cours.
- **Fin de guerre forcée** : marches et assauts rappelés, retours d'assaut oubliés. « Sans vainqueur » ne verse rien. Avec un vainqueur, c'est le règlement normal : bouclier au perdant, Influence au vainqueur, tribut nul.
- **Dons** : couronnes plafonnées à la capacité du trésor ; caisses déposées à l'entrepôt (pas d'entrepôt, pas de don) ; Influence directe.
- **Téléports** : refusés en partie d'arène (« Quitte d'abord la partie ») et sur l'écran de mort. Un admin monté descend de sa monture. Une visite d'arène en cours se termine d'elle-même avant le départ.
- **Joueur de test** : l'admin quitte l'Intendance, passe en survie et peut fonder une seconde ville, qui devient sa ville de référence. « Redevenir Intendant » rend tout.

## Dans l'arène

« Entrer » (onglet Arène), « Arène ouverte » (onglet Tests) et « Y aller » vers un joueur en arène y mettent l'admin **en créatif et invisible**, jamais en spectateur. Code : `arena/ArenaIncognito`.

- **Vraie partie** : même mise à l'abri de l'inventaire, même kit, mêmes sorties qu'un joueur (« Sortir » sur la carte de l'arène, portail de retour de n'importe quelle salle, autre téléport de la tablette, fermeture, déconnexion, arrêt). Mode et inventaire d'avant rendus, aucun objet d'arène ne sort. Après un crash, la réconciliation de connexion rend tout, comme pour un joueur.
- **Invisible** : ni corps, ni nom, ni objet en main, ni ligne dans la liste des joueurs (Tab) ; les sons, particules, flèches et potions qu'il provoque n'arrivent qu'à lui ; un objet jeté disparaît, une flèche plantée aussi quand il sort ; il ne gagne aucun progrès (annoncé à tous). Une plaque « Invisible » reste à son écran. Ce qui trahit quand même une présence : un socle qui se vide, un coffre qui s'ouvre, un piège qui part, ses soldats de renfort ou sa tourelle, un bloc cassé ou posé en créatif, ce qu'il écrit dans le chat, et sa voix (Simple Voice Chat).
- **Hors du jeu** : sans camp (`ArenaCamps.hasSession` faux), donc ni score, ni prime, ni objectif capturé, ni adversaire ; personne ne le vise et il ne blesse personne, dans les deux sens. Un piège qu'il tire fonctionne sans toucher personne, et refuse de partir si un joueur est dessus.
- **Ce qui lui répond** : tremplins, socles, coffres, comptoir de kits (gratuit), consoles, courants, portails, cheminées, tapis roulants, glace. Dans le code : `ArenaTargets.isPresent` / `present` (contre `isFighter` / `fighters` pour ce qui vise).
- **Arène fermée** : il y entre aussi, mais ses mécanismes dorment tant qu'elle n'est pas ouverte. Une arène jamais installée est refusée.
- Perdre le rang d'opérateur le fait sortir dans la seconde.

## Pilotage d'une partie à plusieurs villes

Ajouté pour le test multijoueur V1 (26/12). Tout est gratuit et passe outre les règles des joueurs (coûts, rangs), sauf ce qui casserait l'état du jeu.

- **Guerres** (onglet Guerres, « Entre deux villes ») : deux villes choisies (attaquant, défenseur). « Attaquer » envoie toute la garnison de l'attaquant (refusé si elle est vide), « Bataille immédiate » ouvre la guerre et l'assaut d'un coup avec 4 légionnaires et 2 archers neufs, sans marche. Ni Influence ni couronnes, une route de guerre gratuite si les villes n'en ont pas, une alliance entre elles rompue ; un bouclier ne l'empêche pas. Sur chaque guerre, le bouton d'étape suit son état : « Faire arriver » pendant la marche, puis « Finir l'assaut » (le chrono tombe à zéro : assaut repoussé, l'attaquant perd). Fin de guerre : avec un vainqueur, ou « Sans vainqueur », qui l'annule et rend l'Influence payée.
- **Alliances** : « Allier » signe tout de suite, avec l'Influence d'une première signature et la route d'alliance, comme en jeu (la commande `/diplomatie allier` ne donne pas l'Influence). Refusé entre deux villes en guerre. « Rompre » agit comme une rupture par l'une d'elles : la route reste.
- **Influence** (onglet Tests) : « Retirer ★ », jamais sous zéro. Il en faut 20 pour qu'un joueur attaque une ville.
- **Un joueur** (onglet Joueurs, menu déroulant ou clic sur sa ligne) : Y aller, Faire venir (refusé en partie d'arène ou s'il est mort), Équipement de départ (le kit de première connexion, en plus de ce qu'il porte), Retirer de sa ville (sans préavis ni attente ; refusé s'il en est le seul membre ou si la ville est en guerre), Ajouter à la ville choisie (comme une invitation acceptée ; refusé si elle est pleine), Lever l'attente de 24 h après un départ.
- **Une ville** (onglet Villes) : niveau de l'hôtel de ville de 1 à 5 en un clic (chaque niveau franchi est validé comme par un bâtisseur, donc ses déblocages suivent ; le bâtiment garde son apparence), habitants avec malades et affamés, membres avec « Retirer ».
- **Vitesse** (onglet Tests) : le serveur tourne ×1, ×2, ×5 ou ×10. Tout accélère (villes, chantiers, marches, assauts) ; un serveur chargé ne suit pas. Revient à ×1 au redémarrage.

## Tablette

- Liée à l'UUID de l'opérateur qui l'a reçue (`/admin` n'en donne qu'une). Elle n'est qu'une clé : chaque action derrière reste revérifiée par le serveur.
- Supprimée (et journalisée) dans l'inventaire de quiconque n'est pas son opérateur : non-opérateur, autre opérateur, opérateur déopé. Balayage toutes les secondes et à la connexion.
- Ne se jette pas (elle revient dans l'inventaire), n'existe jamais au sol, ne reste dans aucun conteneur (coffre, ender, shulker, établi… : elle revient chez son opérateur, supprimée chez un autre ; contrôle à chaque tick, avant les entonnoirs). Ne se pose pas dans un cadre ni sur un support d'armure ; tablette en main, un bloc à inventaire (pot, pupitre…) ne s'ouvre pas.
- Jamais lâchée à la mort : rendue au réapparaître.
- « Ranger la tablette » (onglet Serveur) la retire de l'inventaire ; `/admin` la rend.
- Modèle : `art/tablette_admin/tablette_admin.bbmodel` (Blockbench), export dans `assets/interregne/models/item/` et `textures/item/`.
- Code : `admin/tablette/`.

## Public assis

- Onglet Serveur : « Coin 1 ici » puis « Coin 2 ici » (deux coins opposés de l'estrade, là où se tient l'admin ; 64 × 64 × 24 blocs au plus). Sont des sièges : les bancs du kit de la cité et les escaliers posés à l'endroit, avec de la place au-dessus. Remplis du rang le plus bas au plus haut.
- « Asseoir le public » (confirmé) : tous les joueurs en ligne non opérateurs et non spectateurs sont téléportés sur un siège, tournés vers l'avant du siège, et ne peuvent plus se lever (Maj), ni monter ailleurs, ni utiliser perle ou chorus. Un joueur qui se connecte ou réapparaît pendant ce temps est assis à son tour. Trop peu de sièges : le reste reste debout, le message le dit.
- « Libérer le public » rend la main à tous. Un redémarrage libère tout le monde (rien n'est sauvé, sauf l'estrade).
- API pour l'inauguration : `PublicAssis.seat(level, joueurs, sièges)`, `release(server)`, `isSeated(joueur)`, `active()`, `audience(server)` ; `Estrade.get(server).seats(level)`.

## Pause

- Les échéances persistées glissent de la durée de la pause, une fois par seconde : boucliers, dîme (en temps réel), alliances, marchés et boutiques de la cité. Ce qui reste d'une échéance ne bouge pas pendant la pause et ne recule jamais, quel que soit le nombre de pauses.
- À l'activation : toutes les guerres sont annulées (`Guerres.annuler` : troupes rentrées, Influence payée rendue). Pendant la pause, pas d'attaque, d'assaut, de nouvelle partie de mini-jeu, d'immigration, de production ni de gain d'Influence ; les chantiers et les files des portails attendent.
- Deux pauses de suite : la seconde est refusée (« déjà en pause »). Les paquets sont traités un par un sur le fil du serveur : deux admins ne peuvent rien casser.
- La pause survit à un redémarrage ; le temps serveur éteint pendant la pause est rattrapé pour la dîme.
- **Ne gèle pas** : l'arène (calendrier réel, mais sans gain d'Influence en pause ; pour l'arrêter, la fermer) et MineColonies (faim, maladie, naissances). C'est écrit dans l'écran.

## Tests

- JUnit `mod/src/test/java/fr/kodistan/interregne/admin/` : journal (borne, sauvegarde, regroupement par heure, pages), glissement de la pause, ids figés des actions, paquets à leur taille maximale.
- GameTests `dev/gametest/TabletteTests.java` : tablette retirée à un non-opérateur et au déop, `/admin` n'en donne qu'une, jamais dans un coffre, jamais jetée ni perdue à la mort ; public assis qui ne peut pas se lever, sièges lus, libération.
- GameTests `dev/gametest/AdminTests.java` : chaque action refusée à un non-opérateur sans rien changer, chaque action acceptée pour un opérateur avec son effet (pilotage compris : guerre, alliance, Influence, hôtel de ville, vitesse, joueur), assaut lancé puis fini depuis la tablette, chantier fini une seule fois, fin de guerre en plein assaut, pause, joueur de test, journal, arène.

## Limites connues

- Les compteurs affichés par le client peuvent dériver d'une seconde ou deux pendant la pause.
- Les noms de bâtiments viennent du serveur : sur un serveur dédié, ils peuvent sortir en anglais.
- Une file de portail ne vieillit pas pendant la pause, mais le temps d'attente affiché inclut la pause.
