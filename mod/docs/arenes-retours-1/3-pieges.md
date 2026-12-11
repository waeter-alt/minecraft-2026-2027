# Retours 1, point 3 (et socle des points 4 et 5) : le moteur de pièges

Tâche T3 du chantier `arenes-retours-1`. Fichier : `arena/ArenaTraps.java`. Tests : `dev/gametest/ArenaTrapTests.java`.

## Ce qui change en jeu

Dans **le Piège seulement** (une fois que son gimmick inscrit ses valeurs, voir « Branchement ») :

| Piège | Avant | Maintenant | Réglage |
|---|---|---|---|
| Fléchettes | 4 par volée | **8 par volée** (3 volées) | `arena.piege.dartDamage` |
| Gaz | lenteur + nausée | lenteur + nausée + **Poison II** (4 s, renouvelé) + **2 dégâts toutes les 10 ticks** | `arena.piege.gasPoisonLevel`, `arena.piege.gasDamage` |
| Ressort | projette | projette, puis **10 dégâts** : au choc contre le plafond en montant, une seule fois, crédités au tireur (l'atterrissage ne blesse plus dans le Piège) | `arena.piege.springCeilingDamage` |
| Trappe | mortelle | inchangée | — |

Les dégâts du ressort épargnent le camp du tireur (comme les pièges qui blessent) ; la projection, elle, prend toujours tout le monde. L'atterrissage compte aussi dans l'eau. Ce sont nos dégâts, calculés au choc : les dégâts de chute du jeu s'y ajoutent si la chute est haute.

Le puits 3×3 qui s'ouvrait au-dessus du ressort est fermé dans `piege.nbt` (cuivre taillé ciré à y=93, comme son bord ; décision de Duncan du 2026-12-11) : le joueur projeté bute contre le plafond 5 blocs plus haut et prend le choc. Le ressort ne mène donc plus au toit, qui reste accessible par son échelle. `PiegeSpringCeilingTest` (JUnit) vérifie dans le vrai `.nbt` qu'un bloc plein couvre chaque colonne du ressort.

**Les Portes ne changent pas** : elles n'inscrivent aucun réglage, leurs pièges gardent les valeurs de leur type (fléchettes 4, gaz sans poison ni dégâts, ressort sans dégâts). Un `degats` écrit dans le fichier d'arène l'emporte toujours sur le réglage.

## Ce que le moteur offre aux autres tâches

- `ArenaTraps.setTuning(typeDeGimmick, Tuning)` : valeurs par arène (`damage(type, défaut)`, `gasDamage`, `gasPoison`, `ceilingDamage`, `landingDamage`). Sans inscription : `Tuning.DEFAULT`, les valeurs des types.
- `ArenaTraps.setHammerHandler(typeDeGimmick, handler)` : ce que fait une console de marteaux une fois le signal passé (les vraies presses, T4). Sans gestionnaire, les marteaux abstraits d'avant (segments), qui ne servent plus qu'aux tests.
- `ArenaTraps.fire(level, arène, piège, tireur, ignoreRecharge, FireOptions)` :
  - `spared` : joueurs que le piège ne touche jamais (ni dégâts, ni projection, ni crédit) ;
  - `keepFloor` : cases du plancher de la trappe qui restent en place (la plateforme sous le Noyau) ;
  - `rescue` : ce qu'on fait d'un joueur épargné ou immunisé tombé quand même sous le plancher ouvert ;
  - `force` : un passage en cours est arrêté (plancher rendu) et le piège repart aussitôt, recharge ou pas. Réservé à la Surcharge.
- `grantTrapImmunity(joueur, ticks)` / `trapImmune(joueur)` : aucun piège ne touche ce joueur pendant ce temps (le camp qui prend le Noyau). Les presses et les arcs de T4/T5 doivent consulter `trapImmune`.

## Branchement restant (autres tâches)

- **T4** inscrit le `Tuning` du Piège dans `PiegeParts` (lecture de `Config.ARENA_PIEGE_*` à chaque usage, comme le fait `tunePiege()` dans les tests) et le gestionnaire de marteaux. Tant que ce n'est pas fait, le Piège garde les anciennes valeurs en jeu.
- **T5** remplace `giveKey` par la Surcharge et la sous-commande `cle` par `/arene dev gimmick surcharge` (dans `PiegeGimmick`), et supprime le test `scientistKeyNoRecharge` (`ArenaPiegeTests`). **La clé du scientifique (`KEYS`, `grantKey`, `hasKey`) est encore dans `ArenaTraps`, marquée `@Deprecated(forRemoval = true)`** : ses derniers appelants sont dans des fichiers hors de T3, et la retirer ici aurait cassé la compilation. T5 la supprime avec eux.

## Tests (`ArenaTrapTests`)

Nouveaux : `piegeDartsHitForEight`, `portesKeepTheirTrapValues` (8 dans le Piège, 4 ailleurs même avec le réglage du Piège inscrit), `piegeGasPoisonsAndHurts`, `theSpringCrushesAgainstTheCeiling` (plafond 3 blocs au-dessus, −10 une fois, kill au tireur), `theSpringLandingDoesNotHurt` (sans plafond, l'atterrissage ne retire rien), `aForcedFireRestartsABusyTrap` (refus sans `force`, plancher rendu puis rouvert avec la plateforme gardée), `anImmunePlayerIsSpared`.

Le joueur simulé des GameTests ne bouge pas seul : les tests du ressort le déplacent eux-mêmes à chaque tick (vitesse, gravité et frottement du jeu, dégâts de chute du jeu mis à part). Le test d'atterrissage projette à 0,8 au lieu de 1,6 pour rester dans la boîte de l'arène.

## Pas prouvé

- Le ressort sur un vrai client : la position serveur arrive par paquets, la détection (positions successives, bloc au-dessus de la tête, `onGround` du client) n'a pas été vue en jeu.
- Le ressenti des nouveaux dégâts : personne n'a joué.
