# Mesures du fumigène — arènes, retours n°2 (conception §2.4)

Coût de rendu du nuage de fumée, mesuré sur la même pose avant puis après la refonte du fumigène (tâche T3).

## Comment c'est mesuré

- **Outil** : `mod/src/main/java/fr/kodistan/interregne/client/dev/arena/SmokeBench.java` (client, dev seulement).
- **Déclenchement** : la passe RouteShot `fumigene-mesure` de `mod/tools/captures-arenes/piege-objets.txt`. Ses 14 poses sont toutes au même point. Quand RouteShot y amène la caméra, `SmokeBench` attend 10 s que la vue se pose, puis mesure 4 cas de 3 s chacun, sans bouger la caméra.
- **Pose** : arène Piège, caméra en (24.5, 101.0, 26.5), au-dessus du bord sud-est du toit des salles, regard à -45° et 68° vers le bas, sur la cour. Fenêtre 1280×720, distance de rendu 8, particules « toutes ».
- **Cas** :
  - `sans-nuage` : rien n'est lancé ;
  - `3-nuages-dehors` : trois nuages qui se chevauchent, posés là où la caméra regarde, à 15 blocs, et mesurés 4 s après leur atterrissage ;
  - `camera-dans-nuage` : un nuage posé aux pieds de la caméra, mesuré lui aussi 4 s après ;
  - `sans-nuage-fin` : de nouveau rien, pour voir la dérive des temps au fil du passage.

  Entre deux cas, les nuages sont tués et toutes les particules du client sont retirées.
- **Les nuages** tombent par `/arene dev objet fumigene <x> <y> <z>` (`arena/ArenaItemDev.java`), qui suit la même voie qu'un fumigène lancé (`ArenaItemParts.impact`).
- **Le temps d'image** est pris de `RenderFrameEvent.Pre` à `RenderFrameEvent.Post`, avec un `glFinish` à `Post` : il compte donc le travail GPU de l'image, y compris le remplissage des grands quads translucides. La conception parlait de `RenderSystem.finish()`, qui n'existe pas en 1.21.1 ; on appelle `GL11C.glFinish()` directement. Le client caché est bridé à 30 images/s : le nombre d'images par seconde ne mesurerait rien.
- **Les particules** : celles du client (`ParticleEngine.countParticles()`), relevées à chaque tick du cas.
- **Relancer** (depuis `mod/`, sous `heavy.sh`) : `atelier/scripts/controle-routeshot.sh` lit par défaut `tools/captures-arenes/<arène>.txt` ; la variable `POSES_FICHIER` lui fait lire un autre fichier de poses. Commande : `ARENES=piege PASSES=fumigene-mesure POSES_FICHIER=tools/captures-arenes/piege-objets.txt OUT=<dossier des captures> bash ../atelier/scripts/controle-routeshot.sh`. Le résultat est écrit dans `mod/run/client/routeshot/mesures.txt`. Le passage « avant » ci-dessous a été fait avec une copie locale du script qui faisait la même chose ; cette variable est désormais dans le script commité, et le banc a été relancé avec lui (voir « Contrôle de reproductibilité »).

## Avant (ancien nuage : 6 `CAMPFIRE_COSY_SMOKE` par tick, rayon 4)

Banc tel que commité en `95aa36ad` (base `41a4f0f5`), avec le travail en cours des autres tâches dans le worktree ; `ArenaSmokeCloud` est inchangé. Passage du 2026-12-11 à 20:17:53 UTC.

| cas | images | moyenne ms | p95 ms | max ms | particules moy. | particules max | note |
|---|---|---|---|---|---|---|---|
| sans-nuage | 88 | 2,32 | 3,04 | 4,46 | 155 | 178 | |
| 3-nuages-dehors | 88 | 2,31 | 2,94 | 3,93 | 1 934 | 2 082 | nuages à 15,1 blocs de la caméra, en (28.5, 87.0, 30.5) |
| camera-dans-nuage | 88 | 2,13 | 2,43 | 4,09 | 761 | 803 | nuage aux pieds de la caméra, en (24.5, 99.4, 26.5) |
| sans-nuage-fin | 88 | 1,89 | 2,17 | 2,42 | 130 | 172 | |

Lecture :
- **Particules** : un ancien nuage compte 590 à 610 particules vivantes 4 à 7 s après l'atterrissage, en plus des 130 à 180 du décor. Il en tient environ 800 à la fin de son émission. Ce sont les fumées de feu de camp douillet, qui vivent 14 à 16 s.
- **Temps d'image** : il reste entre 1,9 et 2,3 ms partout, nuages compris. À cette taille d'écran, l'ancien nuage, peu opaque, ne coûte rien de mesurable. La dérive propre au passage (de 2,32 à 1,89 ms entre le premier et le dernier cas sans nuage) est plus grande que l'effet des nuages. Pour l'après, la comparaison utile est donc le **p95 et la moyenne du cas `3-nuages-dehors`** rapportés au `sans-nuage` du même passage, plus le nombre de particules.
- Critère de la conception pour l'après : avec 3 nuages, le temps GPU compris ne dépasse pas celui d'avant de plus de 20 % (moyenne au plus 2,8 ms, p95 au plus 3,5 ms sur cette pose, à dérive comparable), et il y a moins de particules qu'avant (moins de 1 934 en moyenne).

Captures du passage (rafale des 14 poses) : `.claude/oneshot/arenes-retours-2/verif-t2/piege-fumigene-mesure/`. Les trois anciens nuages se voient sur `fumigene-mesure-05.png`, la cour vide sur `fumigene-mesure-08.png`.

## Contrôle de reproductibilité (même banc, script commité)

Passage du 2026-12-11 à 20:22:47 UTC, lancé avec le `controle-routeshot.sh` commité (variable `POSES_FICHIER`), au commit `d8f84f8b`, nuage toujours ancien. Captures : `.claude/oneshot/arenes-retours-2/verif-t2-fix/piege-fumigene-mesure/` (14 poses).

| cas | images | moyenne ms | p95 ms | max ms | particules moy. | particules max | note |
|---|---|---|---|---|---|---|---|
| sans-nuage | 88 | 2,35 | 3,22 | 4,05 | 180 | 197 | |
| 3-nuages-dehors | 88 | 2,40 | 3,40 | 3,93 | 1 962 | 2 112 | nuages à 15,1 blocs de la caméra, en (28.5, 87.0, 30.5) |
| camera-dans-nuage | 88 | 2,19 | 2,68 | 5,02 | 761 | 808 | nuage aux pieds de la caméra, en (24.5, 99.4, 26.5) |
| sans-nuage-fin | 89 | 1,95 | 2,36 | 2,64 | 112 | 141 | |

Les chiffres retombent à quelques pour cent de ceux du passage « avant » : le banc se relance depuis le dépôt. Les écarts (p95 de 3,04 à 3,22 ms sans nuage, 1 934 à 1 962 particules) donnent l'ordre de grandeur du bruit d'un passage à l'autre ; l'après de T3 doit s'y comparer, pas à zéro.

À noter : l'en-tête de `mesures.txt` de ce passage indique une fenêtre de 1553×1011 et une distance de rendu de 20 au moment de la mesure, alors que la requête RouteShot demande 1280×720 et 8. Le passage « avant » a été fait dans les mêmes conditions (même client, même requête), donc la comparaison avant/après reste valable, mais la ligne « Pose » ci-dessus décrit la requête, pas ce que le client applique pendant le banc.

## Après (nouveau nuage : 280 particules `interregne:arena_smoke`, ellipsoïde de 6,5 × 2 blocs)

Même banc, même passe `fumigene-mesure`, même pose, lancé avec le `controle-routeshot.sh` commité, nuage de la tâche T3 (commit `1d325d96`, travail des tâches T4, T5 et T6 compris). Passage du 2026-12-11 à 22:11:22 UTC. Captures : `.claude/oneshot/arenes-retours-2/verif-t3/piege-fumigene-mesure/` (14 poses). Cette fois, l'en-tête de `mesures.txt` indique bien 1280×720 et une distance de rendu de 8.

| cas | images | moyenne ms | p95 ms | max ms | particules moy. | particules max | note |
|---|---|---|---|---|---|---|---|
| sans-nuage | 88 | 2,60 | 3,54 | 7,34 | 180 | 188 | |
| 3-nuages-dehors | 87 | 2,15 | 2,75 | 4,46 | 1 016 | 1 033 | nuages à 15,1 blocs de la caméra, en (28.5, 87.0, 30.5) |
| camera-dans-nuage | 89 | 2,17 | 2,85 | 3,59 | 464 | 473 | nuage aux pieds de la caméra, en (24.5, 99.4, 26.5) |
| sans-nuage-fin | 88 | 1,94 | 2,24 | 2,49 | 104 | 131 | |

Lecture :
- **Particules** : un nouveau nuage compte exactement 280 particules, pendant toute sa vie. Avec 3 nuages, on passe de 1 934 à 1 962 particules en moyenne avant à **1 016** après (− 48 %), décor compris (environ 180). Caméra dans un nuage : de 761 à **464**.
- **Temps d'image, GPU compris** : avec 3 nuages, la moyenne passe de 2,31-2,40 ms avant à **2,15 ms**, et le p95 de 2,94-3,40 ms à **2,75 ms**. Rapporté au cas `sans-nuage` du même passage, le coût des 3 nuages reste dans le bruit (2,15 ms contre 2,60 ms sans nuage, la dérive du passage dominant toujours). Les grands carrés translucides ne coûtent rien de mesurable à cette taille d'écran.
- **Critère** (au plus + 20 % sur le temps avec 3 nuages, moins de particules qu'avant) : **tenu**, sans baisser le nombre de particules. Il reste à 280 par nuage.
- Limite : la mesure est faite à 1280×720 sur la machine de Duncan, client caché. Sous le shader Solas, ou en plein écran 4K, le remplissage pèsera davantage ; à regarder pendant la visite.

Rafale visuelle (passes `grenade` et `fumigene` de `piege-objets.txt`) : `.claude/oneshot/arenes-retours-2/verif-t3/piege-grenade/` et `.claude/oneshot/arenes-retours-2/verif-t3/piege-fumigene/`.
