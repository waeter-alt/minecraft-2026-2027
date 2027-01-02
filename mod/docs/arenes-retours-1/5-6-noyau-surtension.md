# Retours 1, points 5 et 6 : la Surcharge du Noyau et la Surtension refaite

Tâche T5 du chantier `arenes-retours-1`. Code : `arena/gimmick/PiegeGimmick.java` (Surcharge, Surtension), `PiegeParts.java` (écouteur de capture), `client/arena/gimmick/PiegeFx.java` et `PiegeClientParts.java` (grésillement d'écran, dalles allumées), `client/arena/ObjectiveHud.java` (ligne d'effet d'objectif). Tests : `dev/gametest/ArenaPiegeTests.java`.

## Point 5 : la Surcharge du Noyau

La clé du scientifique n'existe plus côté Piège : prendre le Noyau déclenche la **Surcharge**.

| Quoi | Comment |
|---|---|
| Annonce | titre « SURCHARGE DU NOYAU » à tous les joueurs de l'arène, sous-titre vert pour le camp du capteur (« Les pièges frappent l'ennemi »), rouge pour les autres (« Tous les pièges contre vous ! »), son `arene.noyau.surcharge`, éclair (visuel seul) au-dessus du Noyau, gerbe d'étincelles, secousse de caméra (1 s) |
| Les pièges | les 6 pièges du labo sont tirés d'un coup, signal rouge d'1 s compris, avec `FireOptions.force` : un piège déjà en cours (tiré par un ennemi ou par la Surtension) est arrêté proprement puis relancé avec les options de la Surcharge |
| Tireur | pour chaque piège, le capteur le plus proche du centre du volume de ce piège (crédit des kills par la règle des 10 s) |
| Immunité | **tout le camp** (les capteurs, et tout joueur de l'arène de la même colonie) est insensible aux pièges pendant `arena.piege.overloadImmunitySeconds` (15 s) : pièges à console, presses, arcs de la Surtension, ressort, et trappe : un immunisé qui y tombe est replacé au bord, même si c'est la Surtension ou une console ennemie qui l'ouvre |
| Trappe | si le Noyau est sur la trappe, les cases du plancher dont le centre est à moins de `rayon + 0,5` du centre de la zone restent en place : la plateforme sous le cercle. Le capteur ne tombe pas, tout ennemi autour si |
| Allié tombé | un joueur du camp qui était au-dessus du plancher et passe dessous pendant la Surcharge (jamais quelqu'un qui marchait déjà dans la salle d'en bas) est replacé sur la plateforme (téléportation, chute annulée, particules, son) |
| Emplacements secondaires | Noyau en `[-5,87,24]` ou `[-18,87,17]` : tout se déclenche pareil, la trappe s'ouvre en entier, un allié tombé est replacé sur la case praticable la plus proche du bord de la trappe (calculée une fois au déclenchement ; le Noyau lui-même en dernier recours) |

Commande de dev : `/arene dev gimmick surcharge` (Surcharge comme si les joueurs de l'arène venaient de prendre le Noyau à sa première place). La sous-commande `cle` n'existe plus.

### Texte au-dessus de la barre de capture

`ObjectiveHud` affiche une ligne courte et grise au-dessus de la ligne d'un objectif **que personne ne tient encore** (même pendant son attente avant ouverture), tant que le joueur n'est pas dans son cercle (la barre de capture parle alors). Le texte vient de `interregne.arena.objective.<id>.effect` ; tant que les fichiers de langue ne l'ont pas (T11), trois textes de repli : Noyau « Surcharge : tous les pièges contre l'ennemi », Forge « Lame en fusion et marche sur la lave », Relique « Bénédiction : vitesse, plané infini, régénération ». Une clé absente pour les autres objectifs n'affiche rien. La ligne entre dans la largeur du panneau (et donc dans la zone que marqueurs et flèches évitent) ; si elle ne tient pas, elle est réduite, jamais coupée.

## Point 6 : la Surtension refaite (15 s, préavis 5 s inchangés)

| Élément | Ce qui se passe |
|---|---|
| Presses | double cadence (`PiegePresses`, période divisée par 2, jamais sous 60 ticks) |
| Tapis | les moteurs créatifs de `gimmick.moteurs` passent à `arena.piege.surgeMotorRpm` (256, plafond de Create, signe d'origine gardé) ; tout joueur posé sur un `create:belt` est porté à au moins 0,12 bloc/tick le long du tapis, vers le moteur le plus proche (les tapis des couloirs portent vers l'extérieur, où sont leurs moteurs) |
| Retour des moteurs | vitesse d'origine à la fin de la Surtension, à la fermeture de l'arène (`onClose`) et donc à l'arrêt du serveur (qui ferme l'arène avant la sauvegarde) |
| Pièges tout seuls | 1 s après le début, puis toutes les `arena.piege.surgeAutoFireTicks` (40), le piège suivant d'un ordre mélangé à chaque Surtension est tiré, signal rouge compris, sans tireur (il touche tout le monde sauf les immunisés, ne crédite personne). Un piège déjà en cours est sauté. Les consoles restent utilisables (recharge de 2 s) |
| Arcs | toutes les 30 ticks, 2 dalles de `gimmick.dallesArc` au hasard (pas déjà marquées) : 1 s de préavis (grésillement aigu, étincelles, la dalle s'allume en cyan et pulse côté client), puis l'arc : ligne d'étincelles et de `end_rod` du plafond à la dalle, éclat, `arene.piege.arc`, **6 dégâts** (`arena.piege.arcDamage`) à tout combattant dont les pieds sont à moins de 1,2 bloc du centre de la dalle et au-dessus d'elle. Sans auteur, jamais un immunisé |
| Lampes | toutes les lampes `gimmick.lampes` basculent **ensemble** toutes les `arena.piege.strobeTicks` (5) ticks : 2 éclairs/s au plus |
| Alarme | `arene.piege.alarme` chez chaque joueur de l'arène toutes les 20 ticks, volume constant |
| Écran | côté client, pendant la phase active : voile cyan constant à 12 %, fines lignes sombres qui défilent, une bande claire qui descend toutes les 1,2 s, quelques points de bruit, et toutes les 0,5 à 1,5 s une bande « déchirée » décalée d'un pixel. Calque sous tous les autres (`registerBelowAll`) : jamais sur le viseur ni sur le HUD d'arène. Le brouillard garde ses éclairs bleus, et un arc proche (24 blocs) en donne un |

L'horloge de la Surtension se cale sur les ticks du serveur et ne tourne qu'une fois par tick, qui que soit l'appelant (l'arène ou un GameTest).

## Tests (`ArenaPiegeTests`)

Supprimé : `scientistKeyNoRecharge`. Nouveaux :

- `noyauOverloadKeepsTheCapturerUp` : plancher 9×9 au-dessus du vide, cercle de rayon 2 ; capture par le vrai chemin (`ArenaObjectives.trigger`). Le capteur reste à la même hauteur 40 ticks, l'ennemi à 3 blocs tombe, le coéquipier à 3 blocs de l'autre côté tombe puis est replacé sur la plateforme ;
- `overloadFiresEveryTrapAtTheEnemy` : les 6 pièges tournent juste après la Surcharge, dont un qu'un ennemi venait de tirer ; l'ennemi dans les fléchettes est touché, le capteur dans les mêmes fléchettes non ;
- `overloadImmunityLastsFifteenSeconds` : fléchettes tirées par un ennemi à 10 s, capteur et coéquipier intacts ; à 16 s, touchés ;
- `noyauTrapdoorOpensUnderTheCore` (gardé) : la trappe à console ouvre tout le plancher, sans plateforme ;
- `surgeFiresTrapsByItself` : au moins 3 pièges différents tirés seuls en 130 ticks ;
- `anArcHurtsOnItsSlab` : rien pendant le préavis, puis −6 sur la dalle, rien à 3 blocs ;
- `surgeDoublesThePressCadence` : 2 coups de presse en 130 ticks pendant la Surtension ;
- `surgeSpeedsTheBelts` : `ScrollValue` du moteur de test à 256 pendant, d'origine après ; joueur sur un tapis poussé vers le moteur ;
- `theMotorsAreResetOnClose` : fermeture en pleine Surtension, moteur revenu à sa vitesse.

`surgeLowersRecharges` et `surgeStillWaitsTwoSeconds` coupent les tirs automatiques (ils parlent des consoles seules).

## Écarts et limites

- **La clé reste dans `ArenaTraps`** (`KEYS`, `grantKey`, `hasKey`, marqués `@Deprecated(forRemoval = true)`) : ce fichier n'était pas dans le périmètre de T5. Plus personne ne l'appelle ; la clé de langue `interregne.arena.trap.key` aussi est orpheline. À retirer au passage suivant sur `ArenaTraps`.
- **`/arene dev gimmick cle`** est encore appelé par `mod/tools/captures-arenes/piege.txt` (passe `surtension`) et `atelier/scripts/arene_pvp_piege.py` (`GIMMICK_COMMANDES`) : la commande répond maintenant « inconnue », sans autre effet. À remplacer (ou retirer) avec la copie du script RouteShot (T11).
- Textes nouveaux en `translatableWithFallback` (titre et sous-titres de la Surcharge, lignes d'effet) : leurs clés sont à écrire dans `fr_fr.json` / `en_us.json` par T11.
- Sens de la poussée des tapis : déduit de la position des moteurs (bouts extérieurs des couloirs), pas lu dans Create. Si un tapis tournait vers l'intérieur, la poussée le contredirait : à vérifier en jeu.
- Le moteur est changé par le `setValue` du comportement de défilement de Create (réflexion) ; à défaut, le bloc est reposé avec la nouvelle `ScrollValue`. Le test ne prouve que la valeur enregistrée, pas la vitesse visible des tapis.

## Pas prouvé

- Rien de tout cela n'a été joué : lisibilité de la Surcharge, confort du grésillement et du stroboscope, rythme des arcs, vitesse réelle des tapis à 256 tr/min.
- Le joueur simulé des GameTests ne tombe pas seul : la chute est jouée par le test (déplacement vers le bas chaque tick).
- `noyauOverloadKeepsTheCapturerUp` échouait une fois sur 3 passages (« le capteur est tombé : Y 98,2 au lieu de 100 »). Cause trouvée : le joueur de test n'acquitte jamais une téléportation, donc son ticket de chunk restait au point d'apparition de l'arène ; le chunk sous `BASE` se chargeait et se déchargeait, et les collisions (qui ne chargent jamais un chunk) laissaient la chute simulée traverser la plateforme que `getBlockState` voyait pourtant, le capteur étant aussitôt replacé dessus par le secours, en boucle. Le test garde maintenant les chunks autour de `BASE` chargés (ticket `FORCED`, rendu à la fin) et `standAt` fait suivre le ticket du joueur. Preuve : 13 passages du test dans une même partie de GameTests (12 copies temporaires), 0 échec et plus aucune chute passagère, contre 3 chutes sur 13 et 1 échec avant ; puis un passage complet propre. Rien à changer dans `PiegeGimmick` : la plateforme et le secours étaient justes.
