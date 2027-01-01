# Assaut : règles du combat

Règles validées par Duncan le 2026-11-25. Code : `src/main/java/fr/kodistan/interregne/war/` (`WarAssaults`, `AssaultGoal`, `AssaultRangedGoal`). Les chiffres sont des valeurs de départ, à revoir à l'équilibrage (`equilibrage.md`, section « Guerre : assaut »).

## L'idée

Les défenseurs tuent, les attaquants détruisent. Un assaut est un duel entre la troupe d'assaut et la garnison du défenseur, et les bâtiments servent de score. La garnison est la défense qui tient quand les joueurs du défenseur ne sont pas connectés.

## Déroulé

1. **Approche** : les troupes apparaissent en rangs autour de leur étendard (voir « Point de départ ») et marchent vers la colonie.
2. **Brèche** : la muraille, s'il y en a une, est la première cible. On peut la frapper même si des gardes sont vivants.
3. **Combat** : un garde du défenseur qui se bat (il a donné ou reçu un coup d'une troupe d'assaut dans les 10 dernières secondes) et qui se trouve à 24 blocs ou moins du bâtiment visé **fige** ce bâtiment : il ne perd plus de points de structure, mais garde ses dégâts. Un garde emmuré ou hors d'atteinte ne se bat pas, donc il ne bloque rien.
4. **Destruction** : les bâtiments tombent du plus proche au plus éloigné du point de ralliement. Quand les gardes reviennent, on repasse en phase 3.
5. **Hôtel de ville** : dernière cible, pas verrouillée. Sa chute donne la victoire immédiate.
   - **En ruine** (jamais reconstruit après un assaut précédent) : il reste la dernière cible, mais on le **prend** au lieu de le démolir. Les troupes marchent au centre de la ruine ; la prise avance tant qu'au moins une troupe vivante se tient à moins de 6 blocs du centre (12 blocs de hauteur de tolérance), et il faut **60 s cumulées** (`warRuinCaptureSeconds`). Si la zone se vide, la prise se met en pause sans revenir à zéro. Elle s'affiche dans la barre de chrono (« prise des ruines n % », barre rouge). Une fois complète : butin plafonné payé une fois, victoire par le chemin habituel (Influence, bouclier du perdant). La ruine n'est pas re-détruite. Le chrono de départ gagne la durée de la prise (60 s) pour que les troupes aient le temps de s'y rendre.

## Qui les troupes ciblent

Par ordre de priorité :

1. les gardes du défenseur ;
2. les joueurs ennemis : membres de la colonie qui défend, ou d'une colonie en guerre ouverte contre l'attaquant ;
3. la muraille, puis les bâtiments, puis l'hôtel de ville.

- Les neutres, les alliés qui ne sont pas eux-mêmes en guerre et les civils ne sont jamais ciblés, **sauf celui qui frappe le premier**.
- **Aggro partagée** : une troupe frappée appelle les troupes de son assaut dans un rayon de 16 blocs.
- Le légionnaire va chercher ses cibles (16 blocs) et lâche une cible qui s'éloigne à plus de 32 blocs.
- L'archère cherche ses cibles à 24 blocs. Elle tire si la cible est à 16 blocs ou moins et visible, sinon elle se rapproche. Elle riposte contre qui la frappe.

## Chrono

- Départ : 8 minutes.
- Chaque bâtiment ou muraille tombé rajoute 90 secondes, chaque garde tué 30 secondes. Le temps restant ne dépasse jamais 12 minutes.
- À zéro, l'assaut est **repoussé** : les troupes survivantes rentrent aux tours, et l'attaquant perd la guerre (voir « Assaut repoussé »).
- Le chrono s'affiche dans une barre en haut de l'écran pour les membres des deux colonies connectés.

## Murs des joueurs (règles validées le 2026-12-19)

Un mur ou un labyrinthe posé par les joueurs donne du temps et un couloir où piéger les troupes, jamais de quoi annuler la guerre.

- Les troupes ne résolvent pas un labyrinthe : si le chemin pour contourner fait plus de 2 fois la ligne droite, ou s'il n'y en a pas, ou si elles n'avancent plus depuis 3 s, elles percent tout droit. Un détour plus court se contourne.
- Un seul couloir par cible, 1 bloc de large et 2 de haut ; le reste de la construction tient. Les troupes suivantes empruntent le même couloir.
- Elles cassent à coups visibles (fissures, coups, sons) : le bois, le verre, la laine cèdent vite (1 s + 0,5 s par point de dureté), ce qui demande une pioche tient plus longtemps (2 s + 1 s par point), 15 s au plus par bloc. Rien n'est imprenable, obsidienne comprise.
- Le chrono s'arrête pendant qu'elles cassent (« arrêté (mur attaqué) » dans la barre), 60 s au plus par assaut. Elles cassent de plus en plus vite (jusqu'à 4 fois), puis, les 60 s épuisées, une charge explosive (1 s de mèche) ouvre d'un coup le reste du couloir. La charge ne blesse personne et ne touche pas le terrain.
- Le terrain naturel (terre, pierre, arbres) n'est jamais touché : le couloir s'arrête devant, et la téléportation reste le dernier recours. Les bâtiments de la ville et sa muraille ne sont jamais coupés par un couloir (la muraille a sa propre brèche).
- Nos routes (de guerre, commerciales, impériales) ne sont jamais cassées : chaussée, parapets, lanternes, ponts, décor des côtés. `RouteRegistry` retient chaque bloc qu'un chantier de route pose (`roadBlock`) : un mur de joueur en travers de la route se perce donc toujours, même bâti dans la même pierre. Une route posée avant cette règle (R36, 2026-12-27) n'est pas retenue : elle reste cassable tant qu'elle n'est pas refaite.
- Vers la muraille, la troupe marche jusqu'au pied de la brèche, côté campagne. Viser la brèche elle-même menait au chemin de ronde : le chemin y monte par l'intérieur de la ville, passait pour un labyrinthe, et les troupes perçaient tout droit au lieu d'avancer.
- Les troupes ne partent pas du fond d'un ravin, étroit ou large, d'où aucun terrain praticable ne mène vers la ville (`PointDeDepart`) : elles n'en sortaient jamais.
- Un bloc cassé par les troupes ne lâche rien. Ce que contenait un coffre tombe sur place, comme quand un bâtiment s'effondre.
- « Tout reconstruire » (hôtel de ville) remet chaque bloc cassé, retenu avec sa position et son type, même après un redémarrage : les murs percés tout de suite (prix au tarif des décorations, ajouté au bouton), les blocs du joueur dans l'emprise d'un bâtiment tombé quand ce bâtiment est rebâti à son niveau, ceux de la brèche quand la muraille est réparée. Un endroit où le joueur a construit depuis reste tel quel ; un coffre revient vide.

Valeurs de départ, à régler après un essai en jeu (`WallPierce`). Code : `WallPierce` (règles), `PlayerWalls` (monde, couloir, reconstruction), `WallBreaker` (la troupe). Tests : `WallPierceTest` (JUnit), `PlayerWallTests` et `RouteAssautTests` (GameTests).

## Garnison

- Pas d'achat de garde pendant un assaut sur sa propre colonie : la garnison qui défend est celle qu'on avait avant.
- Le plafond de la garnison reste celui des tours (inchangé).

## Point de départ

Code : `war/PointDeDepart`, seule fonction qui choisit où commence un assaut. L'étendard et les troupes sortent du même calcul, contre une ville de joueur comme contre la rivale du tuto, dans les deux sens.

- **Où** : là où la route de guerre arrive à `siegeBannerDistance` (40) blocs de la bordure du défenseur, à 11 blocs sur le côté (distance à la ville, pas le long de la route : elle longe parfois la bordure avant d'entrer). Sans route : sur la droite attaquant → défenseur. Ville contre elle-même (`/war assault`) : au nord.
- **Conditions** : sol sec, plat (1 bloc de pente au plus), hors de toute colonie, et un chemin **à pied et au sec** jusqu'au pied du mur visé, ou jusqu'au bord de la ville sans mur (montée de 1, descente de 3, ni eau, ni lave, ni clôture).
- **Balayage** : plus près, plus loin, de l'autre côté de la route, puis autour de la ville. La lecture est plafonnée **par côté** (`COTE_MAX`, 50 000 cases), jamais pour l'ensemble : un grand terrain sans accès devant la ville n'empêche pas d'essayer les autres côtés. Rien ne convient : le moins mauvais endroit vu, avec un `WARN` au journal. Jamais de hasard.
- **Rangs** : troupes à 12 blocs de l'étendard au plus, tournées vers la ville, légionnaires devant.
- **Journal** : `[war] départ de <attaquant> vers <défenseur> : étendard x y z, <n> troupes à <d> blocs au plus, route=<oui|non|rivale|imposé>` (« imposé » : point donné par un test).
- Le calcul est étalé (`BUDGET` cases par tick) et ne lit que du terrain déjà chargé.

## Zone de bataille

Code : `war/ZoneDeBataille`. Garde chargés et vivants la ville visée (169 chunks et ceux de ses bâtiments), la fin de la route et le point de départ, même sans personne sur place. Aucun chunk n'est attendu sur le fil du serveur.

- **Demandée** 90 s avant l'arrivée (contre la rivale : au départ des troupes), 8 chunks par tick.
- **Pas prête à l'arrivée** : les troupes attendent. La zone a toujours ses 90 s pour se charger, puis le report est de 30 s au plus ; ensuite les troupes rentrent à la garnison.
- **Pendant l'assaut** : le chrono est suspendu tant que la ville ou l'étendard ne sont pas actifs.
- **Relâchée** par `ZoneDeBataille.fermer`, seul point de sortie, appelé par toute fin de marche ou d'assaut. Si un bâtiment finit de tomber, elle attend la fin de sa chute.
- **Commandes et tests** (`WarAssaults.launch`) : le départ est cherché tout de suite sur le terrain déjà chargé. Rien de chargé : refus, la zone se charge, on réessaie.

Tests : `PointDeDepartTests`, `VengeanceTests`, `RouteAssautTests` (GameTests).

## Étendard de siège

Code : `war/SiegeBanners` (règles), `war/SiegeBannerEntity` (modèle), `client/war/SiegeBannerFx` (rayon, cercle, repère), `client/war/SiegeBannerRenderer`. Modèle Blockbench : `art/etendard/etendard_siege.bbmodel`, texture régénérable par `mod/tools/gen_etendard_texture.py`.

- **Pose** : automatique au lancement d'un assaut entre deux colonies, au milieu de ses troupes (voir « Point de départ »). Position annoncée aux deux colonies.
- **Réapparition** : tant qu'il tient, les assaillants tombés dans l'assaut réapparaissent à son pied ; une fois tombé, chez eux. Défenseur et alliés : toujours à l'hôtel de ville.
- **Capture** : défenseurs (et alliés du défenseur) dans le cercle (`siegeBannerRadius` = 6) sans assaillant : le drapeau descend, `siegeBannerCaptureSeconds` (20 s) seul, plus vite à plusieurs (plafond 3). Un assaillant (joueur ou troupe) dans le cercle gèle la capture ; un cercle vide la fait remonter lentement (3× plus lent). À 100 % : cor de raid, annonce, l'étendard disparaît. **Pas de replantation** dans le même assaut.
- **Visible** : rayon aux couleurs de l'assaillant (vu au-delà de la distance d'affichage, clignote pendant une capture), cercle lumineux au sol qui se remplit comme une jauge, repère à l'écran (icône + distance, collé au bord, caché à moins de 32 m). Rendu additif « éclair » vanilla, aucun shader à nous ni passe post-process : n'interfère pas avec le shaderpack d'un joueur.
- **Indestructible** : entité non sauvegardée, ni frappable ni poussable ; elle est recréée quand son chunk se charge.
- **Tests** (op) : `/war assaut-de <attaquant> <défenseur> [légionnaires archers]` (la guerre doit être ouverte : `/diplomatie guerre <a> <b> true`), `/war etendard <défenseur>` (état), `/war etendard <défenseur> figer <pourcent> <état 0-3>` (fige un état pour le regarder ; `-1` rend la main au jeu, état 3 l'abat).

## Verrou d'assaut : une colonie à la fois

- Quand une colonie A lance un assaut contre D, **D est réservée à A pendant 2 h de temps de jeu** (`warAssaultLockMinutes` = 120), comptées depuis ce premier assaut. A peut relancer des assauts contre D pendant la fenêtre, mais elle ne se prolonge pas.
- Les autres colonies en guerre contre D sont refusées : « D est aux prises avec A : encore N min avant de pouvoir l'attaquer. » Le refus tombe au départ de la troupe (le bouton « Lancer l'assaut » est grisé dans la Diplomatie, la raison au survol) et à l'arrivée si la fenêtre s'est fermée entre-temps.
- La fenêtre expirée, le premier qui lance un assaut prend une nouvelle fenêtre de 2 h. Le verrou tombe aussitôt que la guerre A–D se termine (paix, capitulation, reddition, chute). Il est sauvegardé (`Wars`) et survit à un redémarrage.

## Assaut repoussé : l'attaquant perd la guerre (Duncan, 2026-12-24)

Un assaut fini sans prise de l'hôtel de ville parce que toutes les troupes sont tombées ou que le chrono a atteint zéro ferme aussitôt la guerre, perdue par l'attaquant, aux conditions de la reddition imposée ci-dessous : troupes en marche rappelées, tribut, Influence de victoire au défenseur, bouclier de 2 h à l'attaquant. Bilan de guerre des deux côtés, cause « Assaut repoussé ». Un rappel par l'attaquant ou un arrêt du serveur ne comptent pas.

Sans un coup porté pendant l'assaut (GUE-06), le défenseur ne gagne ni l'Influence de l'assaut repoussé ni celle de la victoire : la guerre se ferme quand même.

Tuto de la rivale : son assaut repoussé ferme sa guerre sans bouclier ni tribut (`Rivale.onAssautFini`), et la revanche du joueur est une autre guerre, déclarée par lui. Si l'assaut du joueur est repoussé pendant la revanche, il perd cette guerre comme n'importe quel attaquant et peut la redéclarer, gratuitement.

## Reddition imposée par le défenseur

Bouton « Exiger la reddition » de l'onglet Diplomatie, à côté de « Capituler » (deux clics). Disponible quand, dans cette guerre (un assaut repoussé, lui, ferme la guerre tout seul) :

- l'attaquant n'a lancé **aucun assaut depuis 6 h de temps de jeu** (`warIdleSurrenderHours`), comptées depuis la fin du préavis ou la fin de son dernier assaut. Troupes en marche ou sur le terrain : pas d'inaction, donc indisponible.

Effets : la guerre se ferme comme une défaite de l'attaquant (ses troupes rentrent). Un **tribut** est pris au trésor régional de l'attaquant et versé au défenseur : une part de ce trésor (`warTributePercent`, 25 % par défaut, comme pour la capitulation), sans jamais descendre sous la réserve inviolable du butin (`warTreasuryReserve`) ; il peut donc être partiel ou nul. Le défenseur gagne l'Influence de victoire (`warVictoryInfluence`). Le **bouclier de 2 h va à l'attaquant**, qui a perdu. Bilan de guerre des deux côtés, cause « Reddition imposée ». Indisponible : bouton grisé, le survol dit la condition manquante et le temps d'inaction restant.

## Fins d'assaut

- Hôtel de ville tombé : victoire de l'attaquant.
- Toutes les troupes mortes : repoussé, l'attaquant perd la guerre.
- Chrono à zéro : repoussé (idem).
- Rappel des troupes par l'attaquant, ou arrêt du serveur.

Les messages d'assaut vont aux membres connectés des deux colonies.
