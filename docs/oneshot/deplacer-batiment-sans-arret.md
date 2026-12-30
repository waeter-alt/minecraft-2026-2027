# Déplacer un bâtiment sans arrêter le serveur : conception, version 4

Remplace les § 2 et 4 de `deplacer-batiment-conception.md` (le reste tient). Décision de Duncan du 29/12/2026 : aucun joueur autre que celui qui déplace ne doit sentir un déplacement. La version 3 (journal écrit avant la bascule, marques dans chaque chunk) a été critiquée par un agent indépendant ; sa variante « retenir les écritures » est retenue (§ 9).

**Budget** : au plus 5 ms par tick pendant la préparation et après la bascule ; un seul tick plus chargé, la bascule, visé sous 20 ms ; jamais un tick au-delà de 50 ms à cause du déplacement. Aucun `saveEverything`, aucune attente du disque sur le fil du serveur.

Mesuré sur la version 2, hors disque : contrôle 30 à 460 ms, capture 10 à 120, retrait et ancien sol 16 à 120, nouveau sol et pose 7 à 180, ville 3 à 160 (grands chiffres : premier passage après le démarrage). Le disque n'était qu'une partie du problème.

## 1. Déroulé

| | Étape | Où | Coupure ici |
|---|---|---|---|
| 1 | **Préparer** dans une ombre du monde : contrôle, sols, pose, entités de bloc construites d'avance | par tranches | ancienne place |
| 2 | **Intention** : petit fichier (numéro, transformation) et place réservée sur le disque pour l'image | autre fil | ancienne place |
| 3 | **Basculer** en mémoire, en un tick ; les écritures des chunks et données concernés sont retenues | un tick | ancienne place : le disque n'a rien reçu |
| 4 | Montrer : lumière, envoi aux clients | par tranches | idem |
| 5 | **Image** de chaque chunk concerné (blocs, entités), un par tranche | par tranches | idem |
| 6 | **Journal** : toutes les images dans un fichier, forcé, relu, renommé | autre fil | avant le renommage : ancienne place ; après : nouvelle |
| 7 | Images écrites à leur place, forcées ; le journal est remplacé par sa version courte, sans images ; écritures relâchées | autre fil | nouvelle place : les images sont recopiées |
| 8 | La version courte attend que la ville et les données du mod soient enregistrées (5 min au plus), puis s'efface | autre fil | nouvelle place : ville et données remappées au démarrage |

Le renommage de l'étape 6 décide. Avant, le disque est entièrement à l'ancienne place ; après, tout peut être refait. L'enregistrement automatique n'écrit jamais une partie du nouvel état.

## 2. Tranches

Un fil dédié exécute la préparation **en alternance stricte** avec le fil du serveur : à chaque tick le serveur lui passe la main et la reprend quand le budget est consommé. Un seul des deux tourne à la fois. `Tranches.souffler()` dans les boucles rend la main ; sans effet hors de ce fil, donc les tests et la reprise appellent le même code d'un trait.

- Pendant sa tranche, `Level.thread`, `ServerChunkCache.mainThread` et `MinecraftServer.serverThread` désignent ce fil. Groupe `SidedThreadGroups.SERVER`, nom contenant « Server thread » (MineColonies choisit son gestionnaire au nom du fil).
- Aucun chargement de chunk dans une tranche : tous sont exigés présents avant, et leurs tickets renouvelés jusqu'à la fin de l'étape 7.
- Un seul travail à la fois pour tout le serveur ; les contrôles du fantôme passent par le même chemin.

## 3. Ombre

`Ombre extends ServerLevel`, créée sans constructeur, champs copiés. `getChunk` rend une copie du chunk : sections du vrai monde tant qu'on ne les écrit pas, copiées à la première écriture. Hauteurs, collisions et fluides passent donc par le code normal, sur la copie. `setBlock` écrit dans la copie sans `onRemove`/`onPlace`, et note la case. Ticks programmés, sons, particules, entités ajoutées : notés ou ignorés. Aucun accès aux entités.

Restent hors de l'ombre, donc dans la bascule : cadres et supports (relevés, retirés, remis), réveil des dormeurs, démontage des structures de Create et décor du Dépôt (avant la préparation, remontés si on abandonne).

## 4. Le monde bouge pendant la préparation

Un crochet dans `LevelChunk.setBlockState` et `BlockEntity.setChanged` note les cases changées dans les emprises suivies. À la bascule : une case du bâtiment changée est relue, avec son contenu ; un bloc de quelqu'un arrivé sur la place fait recommencer la préparation (trois fois, puis refus) ; terrain et végétation sont ignorés, l'état final est absolu. En plus, le contenu du bâtiment est compté avant et après.

Aucun verrou : la bascule lit l'état du tick même. Les coffres du bâtiment ouverts à cet instant se ferment.

## 5. Bascule

Retenue ouverte ; menus fermés, dormeurs, occupants et cadres relevés ; anciennes entités de bloc retirées ; cases écrites dans les sections, hauteurs à jour, sans `onRemove`/`onPlace` ; entités de bloc posées par les méthodes du chunk (tickers, écouteurs, capacités) ; cadres remis ; ville, données du mod, numéro ; occupants placés.

`RemappageColonie` : ne marque et n'envoie que les bâtiments et habitants réellement changés, ne recrée l'IA que des habitants concernés. Le contrôle qui réécrit toute la ville reste dans les tests. Si le parcours de la ville dépasse le budget sur une grande ville, il passe en préparation et la bascule n'applique que ses résultats.

## 6. Retenue

De la bascule à la fin de l'étape 7, pour les chunks concernés (deux emprises et partout où quelqu'un a été déplacé) : `ChunkMap.save` et `EntityStorage.storeEntities` ne font rien, le chunk reste « à enregistrer ». Les `data/*.dat` concernés aussi, jusqu'à l'étape 6. L'enregistrement automatique est repoussé de quelques secondes. Les tickets empêchent le déchargement. Lumière marquée incorrecte jusqu'à la fin de l'étape 4 : une reprise la recalcule. Points d'intérêt changés après l'étape 6 seulement ; une reprise les efface, le jeu les refait depuis les blocs.

Arrêt normal du serveur pendant la retenue : les étapes 5 à 7 sont finies d'un trait avant l'enregistrement final.
Journal impossible à écrire malgré la place réservée : nouvelles images et nouvel essai, retenue maintenue, erreur au journal du serveur ; le disque reste à l'ancienne place.

## 7. Ville, données du mod, joueurs

- **Marque** : `Colony.write` pose le numéro courant dans le NBT de la ville (si MineColonies avale une erreur, l'ancien NBT garde l'ancienne marque : elle ne peut pas mentir) ; `SavedData.save` le pose à la racine de chaque `.dat`. Tous les `.dat` suivis sont marqués « à enregistrer » à la bascule.
- **Reprise** : avant le chargement, journaux dans l'ordre, images recopiées, marques lues. Au premier rang de `ServerStarted`, avant tout tick : ville puis chaque fichier du mod **séparément**, seulement si sa marque est inférieure ; huttes lues dans le journal ; ancienne clé absente = ne rien faire. Un échec arrête le démarrage.
- **Numéros** : jamais réutilisés, toujours au-dessus de tout numéro rencontré.
- **Joueurs** : rattrapés par numéro à la connexion. Intention sans journal au démarrage = déplacement annulé : elle est gardée comme « annulé » et un joueur enregistré entre-temps reçoit la transformation inverse, une fois.

**Garantie** : bâtiment présent une seule fois, contenu, ville et données cohérents. Comme sans déplacement, Minecraft enregistre joueurs et chunks à des moments différents : ce qu'un joueur a pris ou posé dans les dernières minutes avant une coupure peut être perdu ou doublé. Le déplacement n'y ajoute rien.

## 8. Ce que voit celui qui déplace

Entrée : le bouton devient « Déplacement… », le fantôme reste en place, jusqu'à la réponse (2 à 4 s visés).

## 9. Suite donnée à la critique

Retenus : 1, 2, 3, 4, 7, 8, 9, 10, 11, 12, 13 et la variante. Sans objet avec elle : 5, 6. Le 14 (coupure ordinaire de Minecraft) est assumé et dit à Duncan.

## 10. Preuve

Tests existants rejoués ; ombre : vrai monde, entités et ville inchangés après une préparation ; reprise de chaque combinaison ville / données à jour ou non, deux déplacements en attente (aller-retour, rotation sur place), reprise coupée ; coupures réelles à chaque étape du § 1 ; durée de chaque tick sur serveur dédié avec deux clients, avec et sans déplacement, et sur « Routes test ».

## 11. Précisions après la seconde relecture

1. **Un seul fichier par numéro**, remplacé par renommage : intention, journal, version courte, « annulé » ; effacé quand tout est à jour, ou tout de suite si la préparation est abandonnée.
2. **Annulé** : seul un joueur enregistré avec exactement ce numéro reçoit la transformation inverse, position et lit chacun pour soi. Gardé sans limite de durée.
3. **Arrêt** : la retenue se termine en tête de `stopServer`, avant tout déchargement, plantage d'un tick compris. Une exception *pendant* la bascule ne termine rien : arrêt net, le disque est resté à l'ancienne place.
4. Un enregistrement retenu répond « rien enregistré ».
5. **Toutes les images d'entités sont prises dans le même tick**, comme le fait Minecraft ; celles des blocs s'étalent.
6. La liste des chunks d'entités vides de Minecraft est tenue à jour avec les images.
7. **Chunks retenus** : ceux de toutes les cases écrites (sol, arbres, sous-sol, décor), des cadres et des occupants, chacun avec un ticket sans expiration, retiré au relâchement.
8. **Marque** dans l'image de chaque chunk et fichier d'entités, et dans leurs enregistrements suivants : une image n'est recopiée que sur un contenu plus ancien qu'elle.
9. **Points d'intérêt** écrits et forcés avant la version courte.
10. **Lumière** : « correcte » seulement une fois le calcul fini sur son fil.
11. Une hutte de l'ombre n'est jamais interrogée ; ses entités de bloc n'ont pas de monde avant la bascule.
12. Hauteurs et lumière du ciel sont tenues à jour colonne par colonne dans le vrai chunk ; aucune section n'est remplacée.

## 12. Écarts, après mesures et relecture du code

1. **Le suivi s'ouvre avant la première lecture**, contrôle des règles compris : un coffre posé à l'arrivée pendant l'étude la fait recommencer, il n'est plus détruit.
2. **La bascule est répétée à blanc** pendant la préparation (chargement des classes, parcours de la ville), et attend un tick peu rempli, 40 ticks au plus. Le tout premier déplacement après un démarrage reste le plus long.
3. **Menus fermés et dormeurs réveillés avant la relecture**, sinon un lit arrive « occupé ».
4. **L'ancien chunk des cadres et des supports** est retenu comme les autres.
5. **La retenue s'arrête après la version courte**, pas avant. Les données que l'enregistrement automatique voulait écrire repartent ensuite, un fichier par tick.
6. **L'effacement du journal** relit les données dans la file d'écriture de NeoForge : sous Windows, un fichier en cours de lecture ne peut pas être remplacé.
7. **Arrêt avec un disque qui refuse** : 30 s d'essais, puis les joueurs sont enregistrés et le processus est coupé ; la reprise décide au démarrage.
8. **Attente des entités bornée** à 10 s, chunks tenus par un ticket.
9. **`DechargementMixin`** : Minecraft réessayait sans fin, dans le même tick, un chunk qu'on lui interdit d'enregistrer (jusqu'à 64 ms). Un seul essai par tick.
10. Seuls les habitants que le déplacement concerne reprennent leur tâche à zéro.
11. **Machines de Create du joueur** : démontées, elles restent arrêtées pendant toute l'étude et repartent à l'arrivée. Une machine en marche qui dépasse des murs refuse le déplacement, avec un message.
12. **L'enregistrement automatique est repoussé** tant que des chunks sont retenus (2 min au plus) ; si un enregistrement passe quand même, les entités de ces chunks sont écrites dès la fin.
13. **Avant de couper un serveur dont le disque refuse**, joueurs et chunks sont enregistrés ensemble.
14. **Rodage** : avant le premier déplacement d'une session, la bascule est jouée six fois à vide, un tour ensuite. Java exécute trois fois plus lentement du code qu'il n'a pas encore compilé.
15. **La part de l'étude prend la place libre du tick** : jusqu'à 5 ms, en visant 45 ms au total, 1 ms au moins. L'ancienne règle tombait à 1 ms dès 35 ms de tick et faisait durer l'étude plusieurs secondes sur un serveur chargé.
16. **Échap pendant l'attente rend la main au joueur** (« Retour au jeu ») ; le déplacement continue et un bandeau annonce le résultat, refus compris.
17. **Le fil d'étude a la priorité du fil du serveur** : le serveur l'attend, et à la priorité ordinaire une machine chargée le faisait passer après les autres programmes (jusqu'à 50 ms d'attente sans rien calculer).

## 13. Preuve à deux joueurs

`tools/deplacement_multi.sh` : serveur dédié sur la moitié des cœurs, deux clients cachés sur l'autre, deux villes. Luca combat pendant que Duncan promène le fantôme puis déplace une maison, une ferme et un entrepôt niveau 5 ; d'abord à 400 blocs, puis à côté.

| | Sans déplacement | Pendant |
|---|---|---|
| Tick moyen | 4,0 ms | 5,0 à 10,3 ms |
| Tick le plus long | 16,6 ms | 34,1 ms |
| Part du déplacement, au plus | | 26,7 ms (la bascule, un seul tick) |
| Images de Luca, par seconde | 30,0 | 30,0 (plafond du mode caché) |

Les parties précédentes ne comptent pas : la mémoire manquait, ou Distant Horizons (chemin trop long dans un worktree) saturait les clients.

Partie refaite le 30/12 avec Distant Horizons chez les deux joueurs, sous un nom de serveur plus court : aucune erreur de base, tick le plus long 38,6 ms, 31,4 ms ajoutées au plus, 30 images par seconde.
