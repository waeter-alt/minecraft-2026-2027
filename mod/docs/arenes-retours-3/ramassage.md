# Ramasser : flash, nom et orbes (critère 10, animation du 7)

**Personne n'a joué.** Conception : `docs/oneshot/arenes-retours-3-conception.md`, §10 et §7.

## Ce que voit le preneur

| Effet | Détail |
|---|---|
| Flash | les bords de l'écran à la couleur de la famille, 0,3 s, sous tout le HUD ; le centre reste net |
| Icône et nom | une plaque sous le viseur (30 pixels GUI, jamais à moins de 16 du viseur), qui jaillit avec 8 traits puis s'efface en 1 s ; elle s'écarte des autres éléments du HUD |
| Orbes (cœurs seulement) | douze orbes partent de l'endroit du cœur, six vers la barre de vie, six vers la barre de faim (0,75 s de vol), puis les deux barres grossissent de 22 % pendant 8 ticks |

Un cœur pris à ses pieds en première personne est sous la vue : les orbes partent alors du bas de l'écran (62 % de la hauteur), sinon le vol ne se verrait pas.

| Famille | Couleur | Son |
|---|---|---|
| Cœur rouge / doré | rouge / jaune | `arene.coeur` / `arene.coeur_or` |
| Bonus | rose | `arene.ramassage.bonus` |
| Grand bonus | violet | `arene.ramassage.grand_bonus` |
| Objet d'arène | vert | `arene.ramassage.objet` |
| Socle doré | or | `arene.ramassage.dore` |
| Relique, Flamme | turquoise | `arene.ramassage.relique` (en plus du son d'annonce) |

Le son est joué à l'endroit de la prise : les voisins l'entendent aussi. Les coffres gardent leur propre révélation.

Les quatre sons de rareté (`arene.socle.courant`, `rare`, `epique`, `legendaire`) et `ArenaSounds.pedestal` ne sont plus joués nulle part.

## Code

- Serveur : `ArenaPickups.tell` envoie `ArenaFxPayload` sur le canal `ramassage` au preneur seul (socle, socle doré), appelé aussi par `ArenaLifeShards` (cœur au sol ; son « +N PV » reste) et `ArenaObjectives` (relique).
- Client : `PickupFlashHud` (flash et plaque), `HeartOrbs` (orbes et barres, trajectoire en fonction pure). Les deux s'inscrivent seuls.

## Preuves

- JUnit `HeartOrbsTest` : départ au socle, arrivée dans la bonne barre aux trois tailles d'écran, pas de saut, gonflement de 8 ticks, départ ramené à l'écran, durées du flash et de la plaque.
- UiShot `arene-ramassage` (9 instants et familles, aux trois échelles) : chaque capture passe par le vrai message du serveur intégré, puis fige l'animation à un âge donné.

- Captures regardées : 0 problème de mise en page. Les orbes passent un instant par-dessus la plaque, le nom reste lisible. À l'échelle 4 la plaque est petite (la taille des autres petits éléments du HUD d'arène).
- GameTests : 378 sur 379 ; `killingthedummyisaplayerkill` échoue avant tout kill (garde anti-farm après l'apparition d'un mannequin), un chemin que ce critère ne touche pas. Cause non cherchée ; l'arbre contenait le travail non commité d'autres tâches.

## Non prouvé

Le mouvement en vrai (seulement des instants figés), le goût du résultat, les sons à l'oreille (encore des sons du jeu), une prise réelle en marchant sur un socle avec la vue à l'épaule.
